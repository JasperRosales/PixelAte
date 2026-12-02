-- Time-slot booking for service stalls (e.g. a nail studio with N chairs).

-- Slots every 30 minutes within opening hours. A slot is free while fewer
-- bookings overlap it than the stall has chairs.
create or replace function hub_slots(p_service int, p_day date) returns jsonb
language plpgsql stable security definer set search_path = public, pg_temp as $$
declare
  sv services;
  st stalls;
  v jsonb := '[]'::jsonb;
  t timestamptz;
  t_end timestamptz;
  last_start timestamptz;
  taken int;
begin
  select * into sv from services where id = p_service;
  if not found then raise exception 'That service is no longer offered.'; end if;
  select * into st from stalls where id = sv.stall_id;
  t := (p_day + st.opens_at) at time zone 'Asia/Manila';
  last_start := (p_day + st.closes_at) at time zone 'Asia/Manila' - make_interval(mins => sv.duration_minutes);
  while t <= last_start loop
    t_end := t + make_interval(mins => sv.duration_minutes);
    select count(*) into taken from bookings b
     where b.stall_id = st.id and b.status in ('booked', 'in_service')
       and b.starts_at < t_end and b.ends_at > t;
    v := v || jsonb_build_object(
      'start', to_char(t at time zone 'Asia/Manila', 'YYYY-MM-DD"T"HH24:MI'),
      'label', to_char(t at time zone 'Asia/Manila', 'FMHH12:MI AM'),
      'left', greatest(st.chairs - taken, 0),
      'free', taken < st.chairs and t > now() + interval '10 minutes' and st.is_open and sv.is_available);
    t := t + interval '30 minutes';
  end loop;
  return v;
end $$;

create or replace function hub_booking_status(p_code text) returns jsonb
language sql stable security definer set search_path = public, pg_temp as $$
  select jsonb_build_object(
    'code', b.code,
    'stall', s.name,
    'color', s.color,
    'service', b.service_name,
    'price', b.price_cents,
    'name', b.customer_name,
    'day', to_char(b.starts_at at time zone 'Asia/Manila', 'FMDay, FMMonth FMDD'),
    'time', to_char(b.starts_at at time zone 'Asia/Manila', 'FMHH12:MI AM'),
    'until', to_char(b.ends_at at time zone 'Asia/Manila', 'FMHH12:MI AM'),
    'status', b.status)
  from bookings b join stalls s on s.id = b.stall_id
  where b.code = upper(trim(p_code))
$$;

-- p = {serviceId, start: "YYYY-MM-DDTHH:MI" | "now", name, phone, token?}
-- "now" (a walk-in) needs a vendor token from the same stall.
create or replace function hub_book(p jsonb) returns jsonb
language plpgsql volatile security definer set search_path = public, pg_temp as $$
declare
  sv services;
  st stalls;
  v record;
  v_start timestamptz;
  v_end timestamptz;
  v_code text;
  taken int;
begin
  select * into sv from services where id = (p->>'serviceId')::int;
  if not found then raise exception 'That service is no longer offered.'; end if;
  select * into st from stalls where id = sv.stall_id;
  if coalesce(trim(p->>'name'), '') = '' then raise exception 'Enter a name for the booking.'; end if;

  if p->>'start' = 'now' then
    select * into v from hub_auth((p->>'token')::uuid, 'vendor');
    if v.stall_id <> st.id then raise exception 'That service belongs to another stall.'; end if;
    v_start := date_trunc('minute', now());
  else
    v_start := (p->>'start')::timestamp at time zone 'Asia/Manila';
    if v_start < now() then raise exception 'That time has passed. Pick a later slot.'; end if;
    if not st.is_open then raise exception '% isn''t taking bookings right now.', st.name; end if;
    if not sv.is_available then raise exception '% isn''t available right now.', sv.name; end if;
  end if;
  v_end := v_start + make_interval(mins => sv.duration_minutes);
  if (v_start at time zone 'Asia/Manila')::time < st.opens_at
     or (v_end at time zone 'Asia/Manila')::time > st.closes_at
     or (v_end at time zone 'Asia/Manila')::date <> (v_start at time zone 'Asia/Manila')::date then
    raise exception '% is open % to %.', st.name,
      to_char(st.opens_at, 'FMHH12:MI AM'), to_char(st.closes_at, 'FMHH12:MI AM');
  end if;

  perform pg_advisory_xact_lock(hashtext('booking'), st.id);
  select count(*) into taken from bookings b
   where b.stall_id = st.id and b.status in ('booked', 'in_service')
     and b.starts_at < v_end and b.ends_at > v_start;
  if taken >= st.chairs then
    raise exception 'Someone just took that slot. Pick another time.';
  end if;

  v_code := hub_new_code('booking');
  insert into bookings (code, stall_id, service_id, service_name, price_cents, customer_name, phone,
                        starts_at, ends_at, status)
  values (v_code, st.id, sv.id, sv.name, sv.price_cents, left(trim(p->>'name'), 40),
          left(trim(coalesce(p->>'phone', '')), 20), v_start, v_end,
          case when p->>'start' = 'now' then 'in_service' else 'booked' end);
  return hub_booking_status(v_code);
end $$;

create or replace function vendor_bookings(p_token uuid, p_day date) returns jsonb
language plpgsql stable security definer set search_path = public, pg_temp as $$
declare v record;
begin
  select * into v from hub_auth(p_token, 'vendor');
  return jsonb_build_object(
    'open', (select is_open from stalls where id = v.stall_id),
    'chairs', (select chairs from stalls where id = v.stall_id),
    'bookings', coalesce((
      select jsonb_agg(jsonb_build_object(
        'id', b.id, 'code', b.code, 'service', b.service_name, 'price', b.price_cents,
        'name', b.customer_name, 'phone', b.phone, 'status', b.status,
        'time', to_char(b.starts_at at time zone 'Asia/Manila', 'FMHH12:MI AM'),
        'until', to_char(b.ends_at at time zone 'Asia/Manila', 'FMHH12:MI AM'),
        'minutes', extract(epoch from b.ends_at - b.starts_at)::int / 60
      ) order by b.starts_at)
      from bookings b
      where b.stall_id = v.stall_id
        and (b.starts_at at time zone 'Asia/Manila')::date = p_day), '[]'::jsonb),
    'today', (
      select jsonb_build_object(
        'done', count(*) filter (where status = 'done'),
        'sales', coalesce(sum(price_cents) filter (where status = 'done'), 0),
        'upcoming', count(*) filter (where status = 'booked'))
      from bookings
      where stall_id = v.stall_id and starts_at >= hub_day_start(now())
        and starts_at < hub_day_start(now()) + interval '1 day'));
end $$;

-- booked -> in_service -> done; booked -> no_show | cancelled; any -> back to booked
create or replace function vendor_set_booking(p_token uuid, p_booking bigint, p_status text) returns void
language plpgsql volatile security definer set search_path = public, pg_temp as $$
declare
  v record;
  b bookings;
begin
  select * into v from hub_auth(p_token, 'vendor');
  select * into b from bookings where id = p_booking for update;
  if not found or b.stall_id <> v.stall_id then raise exception 'That booking isn''t yours.'; end if;
  if p_status not in ('booked', 'in_service', 'done', 'cancelled', 'no_show') then
    raise exception 'Unknown booking status %.', p_status;
  end if;
  update bookings set status = p_status where id = b.id;
end $$;

-- Edits a service. p = {id?, name, description, minutes, price, available}
create or replace function vendor_save_service(p_token uuid, p jsonb) returns int
language plpgsql volatile security definer set search_path = public, pg_temp as $$
declare
  v record;
  v_id int := nullif(p->>'id', '')::int;
begin
  select * into v from hub_auth(p_token, 'vendor');
  if coalesce(trim(p->>'name'), '') = '' then raise exception 'Give the service a name.'; end if;
  if coalesce((p->>'minutes')::int, 0) < 5 then raise exception 'A service takes at least 5 minutes.'; end if;
  if coalesce((p->>'price')::int, -1) < 0 then raise exception 'Enter a price of 0 or more.'; end if;
  if v_id is null then
    insert into services (stall_id, name, description, duration_minutes, price_cents, is_available, sort)
    values (v.stall_id, trim(p->>'name'), coalesce(trim(p->>'description'), ''), (p->>'minutes')::int,
            (p->>'price')::int, coalesce((p->>'available')::boolean, true),
            coalesce((select max(sort) + 1 from services where stall_id = v.stall_id), 0))
    returning id into v_id;
  else
    update services
       set name = trim(p->>'name'), description = coalesce(trim(p->>'description'), ''),
           duration_minutes = (p->>'minutes')::int, price_cents = (p->>'price')::int,
           is_available = coalesce((p->>'available')::boolean, true)
     where id = v_id and stall_id = v.stall_id;
    if not found then raise exception 'That service isn''t yours.'; end if;
  end if;
  return v_id;
end $$;
