-- Sample activity for demos and the analytics screens: 60 days of orders and
-- bookings, plus a few live tickets today. Every row is marked is_sample.
-- `./gradlew dbSample` reloads it; `./gradlew dbSample -Pclear` only deletes it.

delete from orders where is_sample;
delete from bookings where is_sample;

do $$
declare
  today date := (now() at time zone 'Asia/Manila')::date;
  names text[] := array['Ana','Migs','Bea','Carlo','Joy','Paolo','Kat','Renz','Mae','Jed',
                        'Trish','Nico','Gab','Lea','Vince','Ella','Rica','Toff','Isay','Jun'];
  d date; h int; n int; ts timestamptz; pay text;
  o_id bigint; t_id bigint; st record; sv record; qno int; wait numeric; status text;
  slot timestamptz; nail int := (select id from stalls where slug = 'nailrina');
begin
  for d in select generate_series(today - 60, today, interval '1 day')::date loop
    -- Orders: lunch and after-work peaks, busier weekends.
    for h in 10..21 loop
      n := case when h = 12 then 9 when h in (11, 13) then 6 when h in (18, 19) then 8
                when h in (17, 20) then 5 when h in (15, 16) then 4 else 2 end;
      n := floor(n * (case when extract(isodow from d) >= 6 then 1.4 else 1 end) * (0.6 + random() * 0.7))::int;
      for i in 1..n loop
        ts := (d + make_time(h, floor(random() * 60)::int, 0)) at time zone 'Asia/Manila';
        continue when ts > now() - interval '25 minutes';
        pay := case when random() < 0.6 then 'cash' else 'gcash' end;
        insert into orders (code, channel, customer_name, table_label, payment_method, payment_ref, is_sample, created_at)
        values (hub_new_code('order'), case when random() < 0.68 then 'kiosk' else 'pos' end,
                names[1 + floor(random() * array_length(names, 1))::int],
                case when random() < 0.7 then 'T' || lpad((1 + floor(random() * 20))::text, 2, '0') end,
                pay, case when pay = 'gcash' then lpad((floor(random() * 1e13))::bigint::text, 13, '0') end,
                true, ts)
        returning id into o_id;

        for st in select s.id from stalls s where s.kind = 'food'
                  order by random() limit (1 + floor(random() * random() * 3))::int loop
          select coalesce(max(queue_no), 0) + 1 into qno from tickets
           where stall_id = st.id and created_at >= hub_day_start(ts) and created_at < hub_day_start(ts) + interval '1 day';
          wait := 4 + random() * 10;
          status := case when random() < 0.03 then 'cancelled' else 'served' end;
          insert into tickets (order_id, stall_id, queue_no, status, is_paid, created_at, started_at, ready_at, served_at)
          values (o_id, st.id, qno, status, true, ts,
                  ts + make_interval(secs => 30 + random() * 120),
                  ts + make_interval(secs => (2.5 + wait) * 60),
                  ts + make_interval(secs => (4 + wait + random() * 4) * 60))
          returning id into t_id;
          -- Earlier menu items sell more often.
          insert into ticket_items (ticket_id, item_id, name, unit_price_cents, qty)
          select t_id, m.id, m.name, m.price_cents, 1 + floor(random() * random() * 3)::int
            from menu_items m where m.stall_id = st.id
           order by random() * (1 + m.sort * 0.6)
           limit (1 + floor(random() * 2.2))::int;
          update tickets set subtotal_cents = (select sum(unit_price_cents * qty) from ticket_items where ticket_id = t_id)
           where id = t_id;
        end loop;
        update orders set total_cents = coalesce((select sum(subtotal_cents) from tickets where order_id = o_id), 0)
         where id = o_id;
      end loop;
    end loop;

    -- Bookings at the service stall, never more than its chairs at once.
    if nail is not null then
      slot := (d + time '10:00') at time zone 'Asia/Manila';
      while slot <= (d + time '18:30') at time zone 'Asia/Manila' loop
        for chair in 1..2 loop
          continue when random() > (case when extract(isodow from d) >= 6 then 0.42 else 0.26 end);
          select * into sv from services where stall_id = nail order by random() * (1 + sort * 0.4) limit 1;
          continue when (select count(*) from bookings b where b.stall_id = nail and b.status <> 'cancelled'
                          and b.starts_at < slot + make_interval(mins => sv.duration_minutes) and b.ends_at > slot) >= 2;
          insert into bookings (code, stall_id, service_id, service_name, price_cents, customer_name, phone,
                                starts_at, ends_at, status, is_sample, created_at)
          values (hub_new_code('booking'), nail, sv.id, sv.name, sv.price_cents,
                  names[1 + floor(random() * array_length(names, 1))::int],
                  '09' || lpad((floor(random() * 1e9))::bigint::text, 9, '0'),
                  slot, slot + make_interval(mins => sv.duration_minutes),
                  case when slot > now() then 'booked' when random() < 0.06 then 'no_show' else 'done' end,
                  true, slot - interval '1 day');
        end loop;
        slot := slot + interval '30 minutes';
      end loop;
    end if;
  end loop;

  -- A few live tickets so the vendor board and pickup screen have something on them.
  for i in 1..8 loop
    select id, kind into st from stalls where kind = 'food' order by sort offset (i % 3) limit 1;
    -- Keep them inside today, even right after midnight, so they land on today's board.
    ts := greatest(now() - make_interval(mins => 26 - i * 3), hub_day_start(now()) + make_interval(secs => i * 20));
    pay := case when i % 2 = 0 then 'gcash' else 'cash' end;
    insert into orders (code, channel, customer_name, table_label, payment_method, payment_ref, is_sample, created_at)
    values (hub_new_code('order'), case when i % 3 = 0 then 'pos' else 'kiosk' end,
            names[i + 3], 'T' || lpad((i * 2)::text, 2, '0'), pay,
            case when pay = 'gcash' then lpad((floor(random() * 1e13))::bigint::text, 13, '0') end, true, ts)
    returning id into o_id;
    select coalesce(max(queue_no), 0) + 1 into qno from tickets where stall_id = st.id and created_at >= hub_day_start(now());
    status := case when i <= 3 then 'ready' when i <= 6 then 'preparing' else 'new' end;
    insert into tickets (order_id, stall_id, queue_no, status, is_paid, created_at, started_at, ready_at)
    values (o_id, st.id, qno, status, i % 3 = 0, ts,
            case when status <> 'new' then ts + interval '1 minute' end,
            case when status = 'ready' then ts + interval '9 minutes' end)
    returning id into t_id;
    insert into ticket_items (ticket_id, item_id, name, unit_price_cents, qty, note)
    select t_id, m.id, m.name, m.price_cents, 1 + (i % 2), case when i = 4 then 'Less ice please' else '' end
      from menu_items m where m.stall_id = st.id order by m.sort offset (i % 4) limit 2;
    update tickets set subtotal_cents = (select sum(unit_price_cents * qty) from ticket_items where ticket_id = t_id)
     where id = t_id;
    update orders set total_cents = (select sum(subtotal_cents) from tickets where order_id = o_id) where id = o_id;
  end loop;
end $$;
