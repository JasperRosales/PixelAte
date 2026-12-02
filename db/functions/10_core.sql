-- Shared helpers. Every function file is re-applied on each `./gradlew dbMigrate`.
-- The app's database role may only call the functions granted in 90_grants.sql,
-- so all writes go through these checks instead of raw table access.

-- Midnight in Calaca for the day that `ts` falls on. Queue numbers restart then.
create or replace function hub_day_start(ts timestamptz) returns timestamptz
language sql stable as $$
  select date_trunc('day', ts at time zone 'Asia/Manila') at time zone 'Asia/Manila'
$$;

-- "K" + 14 -> "K-014"
create or replace function hub_queue_label(prefix text, n int) returns text
language sql immutable as $$
  select prefix || '-' || lpad(n::text, 3, '0')
$$;

-- Short codes customers can read out or type: no 0/O, 1/I/L, 2/Z, 5/S, 8/B lookalikes.
create or replace function hub_new_code(kind text) returns text
language plpgsql volatile as $$
declare
  alphabet text := 'ACDEFHJKMNPRTUVWXY34679';
  c text;
begin
  loop
    c := '';
    for i in 1..4 loop
      c := c || substr(alphabet, 1 + floor(random() * length(alphabet))::int, 1);
    end loop;
    if kind = 'booking' then
      c := 'B' || c;
      exit when not exists (select 1 from bookings where code = c);
    else
      exit when not exists (select 1 from orders where code = c);
    end if;
  end loop;
  return c;
end $$;

-- Resolves a session token to the signed-in staff member.
-- SQLSTATE HUB01 tells the app to send the user back to sign-in.
create or replace function hub_auth(p_token uuid, p_role text default null)
returns table (staff_id int, role text, stall_id int, display_name text)
language plpgsql stable security definer set search_path = public, pg_temp as $$
begin
  return query
    select s.id, s.role, s.stall_id, s.display_name
    from staff_sessions ss join staff s on s.id = ss.staff_id
    where ss.token = p_token and ss.expires_at > now();
  if not found then
    raise exception 'Your session has ended. Sign in again.' using errcode = 'HUB01';
  end if;
  if p_role is not null and not exists (
    select 1 from staff_sessions ss join staff s on s.id = ss.staff_id
    where ss.token = p_token and s.role = p_role
  ) then
    raise exception 'This account can''t do that.' using errcode = 'HUB01';
  end if;
end $$;

-- Everything a customer needs to follow one order: one strip per stall.
create or replace function hub_order_status(p_code text) returns jsonb
language sql stable security definer set search_path = public, pg_temp as $$
  select jsonb_build_object(
    'code', o.code,
    'name', o.customer_name,
    'table', o.table_label,
    'payment', o.payment_method,
    'total', o.total_cents,
    'placedAt', to_char(o.created_at at time zone 'Asia/Manila', 'FMHH12:MI AM'),
    'tickets', coalesce((
      select jsonb_agg(jsonb_build_object(
        'id', t.id,
        'stallId', s.id,
        'stall', s.name,
        'color', s.color,
        'number', hub_queue_label(s.queue_prefix, t.queue_no),
        'status', t.status,
        'subtotal', t.subtotal_cents,
        'paid', t.is_paid,
        'ahead', (select count(*) from tickets x
                  where x.stall_id = t.stall_id and x.status in ('new', 'preparing')
                    and x.created_at < t.created_at and x.created_at >= hub_day_start(now())),
        'items', (select jsonb_agg(jsonb_build_object('name', i.name, 'qty', i.qty, 'note', i.note) order by i.id)
                  from ticket_items i where i.ticket_id = t.id)
      ) order by s.sort)
      from tickets t join stalls s on s.id = t.stall_id
      where t.order_id = o.id), '[]'::jsonb)
  )
  from orders o
  where o.code = upper(trim(p_code))
$$;
