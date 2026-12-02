-- Hub admin: analytics and stall management.

-- Report for an inclusive range of local dates.
-- Sales = non-cancelled tickets + finished bookings.
create or replace function admin_report(p_token uuid, p_from date, p_to date) returns jsonb
language plpgsql stable security definer set search_path = public, pg_temp as $$
declare
  v record;
  v_from timestamptz := p_from::timestamp at time zone 'Asia/Manila';
  v_to   timestamptz := (p_to + 1)::timestamp at time zone 'Asia/Manila';
  r jsonb;
begin
  select * into v from hub_auth(p_token, 'admin');

  with t as (
    select t.*, o.channel, (t.created_at at time zone 'Asia/Manila') as local_at
    from tickets t join orders o on o.id = t.order_id
    where t.created_at >= v_from and t.created_at < v_to and t.status <> 'cancelled'
  ),
  b as (
    select b.*, (b.starts_at at time zone 'Asia/Manila') as local_at
    from bookings b
    where b.starts_at >= v_from and b.starts_at < v_to and b.status = 'done'
  ),
  days as (
    select d::date as day from generate_series(p_from, p_to, interval '1 day') d
  )
  select jsonb_build_object(
    'kpis', jsonb_build_object(
      'gross', (select coalesce(sum(subtotal_cents), 0) from t) + (select coalesce(sum(price_cents), 0) from b),
      'orders', (select count(distinct order_id) from t),
      'tickets', (select count(*) from t),
      'bookings', (select count(*) from b),
      'avgWaitMin', (select round(avg(extract(epoch from ready_at - created_at)) / 60.0, 1)
                     from t where ready_at is not null),
      'avgPrepMin', (select round(avg(extract(epoch from ready_at - started_at)) / 60.0, 1)
                     from t where ready_at is not null and started_at is not null),
      'cancelled', (select count(*) from tickets x
                    where x.created_at >= v_from and x.created_at < v_to and x.status = 'cancelled')),
    'byHour', (
      select jsonb_agg(jsonb_build_object('hour', h, 'orders', coalesce(c.n, 0)) order by h)
      from generate_series(9, 22) h
      left join (select extract(hour from local_at)::int as hr, count(distinct order_id) as n
                 from t group by 1) c on c.hr = h),
    'byDay', (
      select jsonb_agg(jsonb_build_object(
        'day', to_char(d.day, 'YYYY-MM-DD'),
        'label', to_char(d.day, 'Mon FMDD'),
        'gross', coalesce((select sum(subtotal_cents) from t where t.local_at::date = d.day), 0)
               + coalesce((select sum(price_cents) from b where b.local_at::date = d.day), 0),
        'orders', (select count(distinct order_id) from t where t.local_at::date = d.day)
      ) order by d.day)
      from days d),
    'byStall', (
      select jsonb_agg(jsonb_build_object(
        'stallId', s.id, 'stall', s.name, 'color', s.color, 'kind', s.kind,
        'gross', case when s.kind = 'service'
                   then (select coalesce(sum(price_cents), 0) from b where b.stall_id = s.id)
                   else (select coalesce(sum(subtotal_cents), 0) from t where t.stall_id = s.id) end,
        'count', case when s.kind = 'service'
                   then (select count(*) from b where b.stall_id = s.id)
                   else (select count(*) from t where t.stall_id = s.id) end,
        'avgPrepMin', (select round(avg(extract(epoch from ready_at - started_at)) / 60.0, 1)
                       from t where t.stall_id = s.id and ready_at is not null and started_at is not null)
      ) order by s.sort)
      from stalls s),
    'topItems', coalesce((
      select jsonb_agg(x order by (x->>'qty')::int desc)
      from (
        select jsonb_build_object('item', i.name, 'stall', s.name, 'color', s.color,
                                  'qty', sum(i.qty), 'gross', sum(i.qty * i.unit_price_cents)) as x
        from t join ticket_items i on i.ticket_id = t.id join stalls s on s.id = t.stall_id
        group by i.name, s.name, s.color
        order by sum(i.qty) desc
        limit 8) q), '[]'::jsonb),
    'channels', coalesce((
      select jsonb_agg(jsonb_build_object('channel', channel, 'orders', n, 'gross', g) order by n desc)
      from (select channel, count(distinct order_id) as n, sum(subtotal_cents) as g from t group by channel) c),
      '[]'::jsonb),
    'daily', coalesce((
      select jsonb_agg(jsonb_build_object('day', to_char(day, 'YYYY-MM-DD'), 'stall', stall,
                                          'count', n, 'gross', g) order by day, sort)
      from (
        select t.local_at::date as day, s.name as stall, s.sort, count(*) as n, sum(t.subtotal_cents) as g
        from t join stalls s on s.id = t.stall_id group by 1, 2, 3
        union all
        select b.local_at::date, s.name, s.sort, count(*), sum(b.price_cents)
        from b join stalls s on s.id = b.stall_id group by 1, 2, 3
      ) d), '[]'::jsonb)
  ) into r;
  return r;
end $$;

-- Stalls with their accounts and today's numbers.
create or replace function admin_stalls(p_token uuid) returns jsonb
language plpgsql stable security definer set search_path = public, pg_temp as $$
declare v record;
begin
  select * into v from hub_auth(p_token, 'admin');
  return coalesce((
    select jsonb_agg(jsonb_build_object(
      'id', s.id, 'name', s.name, 'kind', s.kind, 'color', s.color, 'tagline', s.tagline,
      'open', s.is_open, 'prefix', s.queue_prefix,
      'hours', to_char(s.opens_at, 'FMHH12:MI AM') || ' to ' || to_char(s.closes_at, 'FMHH12:MI AM'),
      'items', case when s.kind = 'service'
                 then (select count(*) from services where stall_id = s.id)
                 else (select count(*) from menu_items where stall_id = s.id) end,
      'soldOut', (select count(*) from menu_items where stall_id = s.id and not is_available),
      'active', (select count(*) from tickets where stall_id = s.id and status in ('new', 'preparing', 'ready')
                 and created_at >= hub_day_start(now())),
      'salesToday', case when s.kind = 'service'
                 then (select coalesce(sum(price_cents), 0) from bookings where stall_id = s.id
                       and status = 'done' and starts_at >= hub_day_start(now()))
                 else (select coalesce(sum(subtotal_cents), 0) from tickets where stall_id = s.id
                       and status <> 'cancelled' and created_at >= hub_day_start(now())) end,
      'staff', coalesce((select jsonb_agg(jsonb_build_object('id', f.id, 'username', f.username,
                                                             'name', f.display_name) order by f.id)
                         from staff f where f.stall_id = s.id), '[]'::jsonb)
    ) order by s.sort)
    from stalls s), '[]'::jsonb);
end $$;

create or replace function admin_set_stall_open(p_token uuid, p_stall int, p_open boolean) returns void
language plpgsql volatile security definer set search_path = public, pg_temp as $$
declare v record;
begin
  select * into v from hub_auth(p_token, 'admin');
  update stalls set is_open = p_open where id = p_stall;
end $$;

create or replace function admin_reset_password(p_token uuid, p_staff int, p_password text) returns void
language plpgsql volatile security definer set search_path = public, pg_temp as $$
declare v record;
begin
  select * into v from hub_auth(p_token, 'admin');
  if length(coalesce(p_password, '')) < 8 then
    raise exception 'Use at least 8 characters for the new password.';
  end if;
  update staff set password_hash = crypt(p_password, gen_salt('bf')), failed_logins = 0, locked_until = null
   where id = p_staff;
  if not found then raise exception 'That account no longer exists.'; end if;
  delete from staff_sessions where staff_id = p_staff;
end $$;
