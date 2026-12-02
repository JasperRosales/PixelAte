-- Places one order that may span several stalls.
-- The cart is split into one ticket per stall; each ticket takes that stall's
-- next queue number for the day. Stock is checked and taken under row locks,
-- so two kiosks can't sell the last item twice.
--
-- p = {
--   "channel": "kiosk" | "pos" | "qr",
--   "token":   "<staff session>"         (pos only: the vendor ringing it up),
--   "name":    "Ana", "table": "T07",
--   "payment": "cash" | "gcash", "ref": "<GCash reference>",
--   "items":   [{"itemId": 3, "qty": 2, "note": "less ice"}]
-- }
create or replace function hub_place_order(p jsonb) returns jsonb
language plpgsql volatile security definer set search_path = public, pg_temp as $$
declare
  v_channel  text := coalesce(p->>'channel', 'kiosk');
  v_pay      text := coalesce(p->>'payment', 'cash');
  v_staff_stall int;  -- pos: the signed-in vendor's stall
  v_paid     boolean := false;
  v_line     record;
  v_item     record;
  v_order_id bigint;
  v_code     text;
  v_stall    int;
  v_ticket   bigint;
  v_queue    int;
  v_sub      int;
  v_total    int := 0;
begin
  if v_channel not in ('kiosk', 'pos', 'qr') then
    raise exception 'Unknown order channel %.', v_channel;
  end if;
  if v_pay not in ('cash', 'gcash') then
    raise exception 'Choose cash or GCash.';
  end if;
  if v_pay = 'gcash' and v_channel <> 'pos' and coalesce(trim(p->>'ref'), '') = '' then
    raise exception 'Enter the GCash reference number.';
  end if;
  if jsonb_typeof(p->'items') is distinct from 'array' or jsonb_array_length(p->'items') = 0 then
    raise exception 'Your cart is empty.';
  end if;
  if exists (select 1 from jsonb_to_recordset(p->'items') as l(qty int) where l.qty is null or l.qty < 1) then
    raise exception 'Each item needs a quantity of at least 1.';
  end if;
  if v_channel = 'pos' then
    select a.stall_id into v_staff_stall from hub_auth((p->>'token')::uuid, 'vendor') a;
    v_paid := true;  -- walk-ins pay at the counter before the ticket prints
  end if;

  -- 1. Check every line and take stock.
  for v_line in
    select l."itemId" as item_id, sum(l.qty)::int as qty
    from jsonb_to_recordset(p->'items') as l("itemId" int, qty int)
    group by l."itemId"
  loop
    select m.id, m.name, m.stall_id, m.stock, m.is_available, s.is_open, s.name as stall_name, s.kind
      into v_item
      from menu_items m join stalls s on s.id = m.stall_id
      where m.id = v_line.item_id
      for update of m;
    if not found then
      raise exception 'An item in your cart was taken off the menu. Remove it and try again.';
    end if;
    if v_line.qty is null or v_line.qty < 1 then
      raise exception 'Quantity for % must be at least 1.', v_item.name;
    end if;
    if v_line.qty > 50 then
      raise exception 'That''s a lot of %. Order at most 50 at a time.', v_item.name;
    end if;
    if not v_item.is_open then
      raise exception '% is closed right now.', v_item.stall_name;
    end if;
    if v_channel = 'pos' and v_item.stall_id <> v_staff_stall then
      raise exception '% belongs to another stall.', v_item.name;
    end if;
    if not v_item.is_available then
      raise exception '% just sold out.', v_item.name;
    end if;
    if v_item.stock is not null then
      if v_item.stock < v_line.qty then
        raise exception 'Only % left of %.', v_item.stock, v_item.name;
      end if;
      update menu_items
         set stock = stock - v_line.qty,
             is_available = (stock - v_line.qty) > 0
       where id = v_line.item_id;
    end if;
  end loop;

  -- 2. The order itself.
  v_code := hub_new_code('order');
  insert into orders (code, channel, customer_name, table_label, payment_method, payment_ref)
  values (v_code, v_channel,
          left(trim(coalesce(p->>'name', '')), 40),
          nullif(left(trim(coalesce(p->>'table', '')), 12), ''),
          v_pay,
          nullif(left(trim(coalesce(p->>'ref', '')), 40), ''))
  returning id into v_order_id;

  -- 3. One ticket per stall.
  for v_stall in
    select distinct m.stall_id
    from jsonb_to_recordset(p->'items') as l("itemId" int)
    join menu_items m on m.id = l."itemId"
    order by 1
  loop
    perform pg_advisory_xact_lock(hashtext('queue'), v_stall);
    select coalesce(max(queue_no), 0) + 1 into v_queue
      from tickets
     where stall_id = v_stall and created_at >= hub_day_start(now());

    insert into tickets (order_id, stall_id, queue_no, is_paid)
    values (v_order_id, v_stall, v_queue, v_paid)
    returning id into v_ticket;

    insert into ticket_items (ticket_id, item_id, name, unit_price_cents, qty, note)
    select v_ticket, m.id, m.name, m.price_cents, l.qty, left(trim(coalesce(l.note, '')), 120)
      from jsonb_to_recordset(p->'items') as l("itemId" int, qty int, note text)
      join menu_items m on m.id = l."itemId"
     where m.stall_id = v_stall;

    select sum(unit_price_cents * qty) into v_sub from ticket_items where ticket_id = v_ticket;
    update tickets set subtotal_cents = v_sub where id = v_ticket;
    v_total := v_total + v_sub;
  end loop;

  update orders set total_cents = v_total where id = v_order_id;
  return hub_order_status(v_code);
end $$;

-- The pickup screen: what each food stall is preparing and what is ready.
create or replace function hub_board() returns jsonb
language sql stable security definer set search_path = public, pg_temp as $$
  select coalesce(jsonb_agg(jsonb_build_object(
    'stallId', s.id,
    'stall', s.name,
    'color', s.color,
    'kind', s.kind,
    'open', s.is_open,
    'preparing', coalesce((
      select jsonb_agg(hub_queue_label(s.queue_prefix, t.queue_no) order by t.created_at)
      from tickets t
      where t.stall_id = s.id and t.status in ('new', 'preparing')
        and t.created_at >= hub_day_start(now())), '[]'::jsonb),
    'ready', coalesce((
      select jsonb_agg(hub_queue_label(s.queue_prefix, t.queue_no) order by t.ready_at desc)
      from tickets t
      where t.stall_id = s.id and t.status = 'ready'
        and t.created_at >= hub_day_start(now())), '[]'::jsonb)
  ) order by s.sort), '[]'::jsonb)
  from stalls s
  where s.kind = 'food'
$$;
