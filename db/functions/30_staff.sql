-- Staff sign-in and the vendor station: queue, items, open/closed.

-- Returns {token, role, name, stall} or {error}. It returns instead of raising
-- so the failed-attempt counter is saved: 5 wrong passwords lock the account
-- for 5 minutes.
create or replace function hub_login(p_username text, p_password text) returns jsonb
language plpgsql volatile security definer set search_path = public, pg_temp as $$
declare
  s staff;
  v_token uuid;
begin
  delete from staff_sessions where expires_at < now();
  select * into s from staff where lower(username) = lower(trim(p_username)) for update;
  if not found then
    return jsonb_build_object('error', 'Wrong username or password.');
  end if;
  if s.locked_until is not null and s.locked_until > now() then
    return jsonb_build_object('error', format('Too many wrong tries. Try again in %s min.',
      ceil(extract(epoch from s.locked_until - now()) / 60)::int));
  end if;
  if s.password_hash <> crypt(p_password, s.password_hash) then
    update staff
       set failed_logins = failed_logins + 1,
           locked_until = case when failed_logins + 1 >= 5 then now() + interval '5 minutes' end
     where id = s.id;
    return jsonb_build_object('error', 'Wrong username or password.');
  end if;

  update staff set failed_logins = 0, locked_until = null where id = s.id;
  insert into staff_sessions (staff_id) values (s.id) returning token into v_token;
  return jsonb_build_object(
    'token', v_token,
    'role', s.role,
    'name', s.display_name,
    'stall', (select jsonb_build_object('id', st.id, 'name', st.name, 'color', st.color,
                                        'kind', st.kind, 'tagline', st.tagline)
              from stalls st where st.id = s.stall_id));
end $$;

create or replace function hub_logout(p_token uuid) returns void
language sql volatile security definer set search_path = public, pg_temp as $$
  delete from staff_sessions where token = p_token
$$;

-- The vendor's live queue: active tickets plus ones served in the last 20 minutes.
create or replace function vendor_queue(p_token uuid) returns jsonb
language plpgsql stable security definer set search_path = public, pg_temp as $$
declare
  v record;
begin
  select * into v from hub_auth(p_token, 'vendor');
  return jsonb_build_object(
    'open', (select is_open from stalls where id = v.stall_id),
    'tickets', coalesce((
      select jsonb_agg(jsonb_build_object(
        'id', t.id,
        'number', hub_queue_label(s.queue_prefix, t.queue_no),
        'status', t.status,
        'name', o.customer_name,
        'table', o.table_label,
        'channel', o.channel,
        'payment', o.payment_method,
        'ref', o.payment_ref,
        'paid', t.is_paid,
        'subtotal', t.subtotal_cents,
        'ageSec', extract(epoch from now() - t.created_at)::int,
        'prepMinutes', coalesce((select max(m.prep_minutes) from ticket_items i
                                 join menu_items m on m.id = i.item_id where i.ticket_id = t.id), 10),
        'items', (select jsonb_agg(jsonb_build_object('name', i.name, 'qty', i.qty, 'note', i.note) order by i.id)
                  from ticket_items i where i.ticket_id = t.id)
      ) order by t.created_at)
      from tickets t
      join orders o on o.id = t.order_id
      join stalls s on s.id = t.stall_id
      where t.stall_id = v.stall_id
        and t.created_at >= now() - interval '18 hours'
        and (t.status in ('new', 'preparing', 'ready')
             or (t.status = 'served' and t.served_at > now() - interval '20 minutes'))
    ), '[]'::jsonb),
    'today', (
      select jsonb_build_object(
        'served', count(*) filter (where status = 'served'),
        'sales', coalesce(sum(subtotal_cents) filter (where status <> 'cancelled'), 0),
        'unpaid', coalesce(sum(subtotal_cents) filter (where status <> 'cancelled' and not is_paid), 0))
      from tickets
      where stall_id = v.stall_id and created_at >= hub_day_start(now()))
  );
end $$;

-- Moves a ticket along: start, ready, serve, back (undo one step), cancel, paid.
create or replace function vendor_set_ticket(p_token uuid, p_ticket bigint, p_action text) returns void
language plpgsql volatile security definer set search_path = public, pg_temp as $$
declare
  v record;
  t tickets;
begin
  select * into v from hub_auth(p_token, 'vendor');
  select * into t from tickets where id = p_ticket for update;
  if not found or t.stall_id <> v.stall_id then
    raise exception 'That ticket isn''t in your queue.';
  end if;

  if p_action = 'start' and t.status = 'new' then
    update tickets set status = 'preparing', started_at = now() where id = t.id;
  elsif p_action = 'ready' and t.status in ('new', 'preparing') then
    update tickets set status = 'ready', started_at = coalesce(started_at, now()), ready_at = now()
     where id = t.id;
  elsif p_action = 'serve' and t.status = 'ready' then
    update tickets set status = 'served', served_at = now() where id = t.id;
  elsif p_action = 'back' and t.status = 'preparing' then
    update tickets set status = 'new', started_at = null where id = t.id;
  elsif p_action = 'back' and t.status = 'ready' then
    update tickets set status = 'preparing', ready_at = null where id = t.id;
  elsif p_action = 'back' and t.status = 'served' then
    update tickets set status = 'ready', served_at = null where id = t.id;
  elsif p_action = 'cancel' and t.status in ('new', 'preparing', 'ready') then
    update tickets set status = 'cancelled' where id = t.id;
    -- Put counted stock back; re-show items that had sold out.
    update menu_items m
       set stock = m.stock + i.qty,
           is_available = m.is_available or m.stock = 0
      from ticket_items i
     where i.ticket_id = t.id and m.id = i.item_id and m.stock is not null;
  elsif p_action = 'paid' then
    update tickets set is_paid = true where id = t.id;
  elsif p_action = 'unpaid' then
    update tickets set is_paid = false where id = t.id;
  else
    raise exception 'Ticket is already %. Refresh to see the latest.', t.status;
  end if;
end $$;

-- Adds or edits a menu item. p = {id?, name, description, category, price, stock, available, prepMinutes}
create or replace function vendor_save_item(p_token uuid, p jsonb) returns int
language plpgsql volatile security definer set search_path = public, pg_temp as $$
declare
  v record;
  v_id int := nullif(p->>'id', '')::int;
  v_stock int := nullif(p->>'stock', '')::int;
  v_avail boolean := coalesce((p->>'available')::boolean, true) and (v_stock is null or v_stock > 0);
begin
  select * into v from hub_auth(p_token, 'vendor');
  if coalesce(trim(p->>'name'), '') = '' then raise exception 'Give the item a name.'; end if;
  if coalesce((p->>'price')::int, -1) < 0 then raise exception 'Enter a price of 0 or more.'; end if;
  if v_stock is not null and v_stock < 0 then raise exception 'Stock can''t be negative.'; end if;

  if v_id is null then
    insert into menu_items (stall_id, name, description, category, price_cents, stock, is_available, prep_minutes, sort)
    values (v.stall_id, trim(p->>'name'), coalesce(trim(p->>'description'), ''),
            coalesce(nullif(trim(p->>'category'), ''), 'Mains'), (p->>'price')::int, v_stock, v_avail,
            greatest(coalesce((p->>'prepMinutes')::int, 10), 1),
            coalesce((select max(sort) + 1 from menu_items where stall_id = v.stall_id), 0))
    returning id into v_id;
  else
    update menu_items
       set name = trim(p->>'name'),
           description = coalesce(trim(p->>'description'), ''),
           category = coalesce(nullif(trim(p->>'category'), ''), 'Mains'),
           price_cents = (p->>'price')::int,
           stock = v_stock,
           is_available = v_avail,
           prep_minutes = greatest(coalesce((p->>'prepMinutes')::int, 10), 1)
     where id = v_id and stall_id = v.stall_id;
    if not found then raise exception 'That item isn''t on your menu.'; end if;
  end if;
  return v_id;
end $$;

create or replace function vendor_delete_item(p_token uuid, p_item int) returns void
language plpgsql volatile security definer set search_path = public, pg_temp as $$
declare v record;
begin
  select * into v from hub_auth(p_token, 'vendor');
  delete from menu_items where id = p_item and stall_id = v.stall_id;
end $$;

create or replace function vendor_set_open(p_token uuid, p_open boolean) returns void
language plpgsql volatile security definer set search_path = public, pg_temp as $$
declare v record;
begin
  select * into v from hub_auth(p_token, 'vendor');
  update stalls set is_open = p_open where id = v.stall_id;
end $$;
