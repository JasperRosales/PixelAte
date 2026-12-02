-- City Hub schema. Applied once by `./gradlew dbMigrate`.
-- Money is stored in centavos (int) so sums never drift.

create extension if not exists pgcrypto;

-- One row per tenant in the hub: food stalls and service stalls.
create table stalls (
  id           serial primary key,
  slug         text not null unique,
  name         text not null,
  kind         text not null check (kind in ('food', 'service')),
  tagline      text not null default '',
  color        text not null,                 -- '#RRGGBB', used on every screen
  queue_prefix text not null,                 -- letter in front of queue numbers, e.g. K-014
  chairs       int  not null default 1,       -- service stalls: customers served at the same time
  opens_at     time not null default '10:00',
  closes_at    time not null default '21:00',
  is_open      boolean not null default true,
  sort         int  not null default 0
);

-- Vendor and admin accounts. Vendors belong to exactly one stall; admins to none.
create table staff (
  id            serial primary key,
  stall_id      int references stalls(id) on delete cascade,
  username      text not null unique,
  display_name  text not null,
  role          text not null check (role in ('vendor', 'admin')),
  password_hash text not null,               -- pgcrypto bcrypt
  failed_logins int  not null default 0,
  locked_until  timestamptz,
  check ((role = 'admin') = (stall_id is null))
);

create table staff_sessions (
  token      uuid primary key default gen_random_uuid(),
  staff_id   int not null references staff(id) on delete cascade,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null default now() + interval '16 hours'
);

create table menu_items (
  id           serial primary key,
  stall_id     int  not null references stalls(id) on delete cascade,
  name         text not null,
  description  text not null default '',
  category     text not null default 'Mains',
  price_cents  int  not null check (price_cents >= 0),
  stock        int  check (stock >= 0),       -- null = not counted
  is_available boolean not null default true, -- false hides it from the kiosk
  prep_minutes int  not null default 10,
  sort         int  not null default 0
);

create table services (
  id               serial primary key,
  stall_id         int  not null references stalls(id) on delete cascade,
  name             text not null,
  description      text not null default '',
  duration_minutes int  not null check (duration_minutes > 0),
  price_cents      int  not null check (price_cents >= 0),
  is_available     boolean not null default true,
  sort             int  not null default 0
);

-- A customer order. It can hold items from several stalls.
create table orders (
  id             bigserial primary key,
  code           text not null unique,        -- short code the customer tracks, e.g. K7QA
  channel        text not null check (channel in ('kiosk', 'pos', 'qr')),
  customer_name  text not null default '',
  table_label    text,
  payment_method text not null check (payment_method in ('cash', 'gcash')),
  payment_ref    text,
  total_cents    int  not null default 0,
  is_sample      boolean not null default false,
  created_at     timestamptz not null default now()
);

-- The part of an order one stall prepares. Each has that stall's own queue number.
create table tickets (
  id             bigserial primary key,
  order_id       bigint not null references orders(id) on delete cascade,
  stall_id       int    not null references stalls(id),
  queue_no       int    not null,
  status         text   not null default 'new'
                 check (status in ('new', 'preparing', 'ready', 'served', 'cancelled')),
  subtotal_cents int    not null default 0,
  is_paid        boolean not null default false,
  created_at     timestamptz not null default now(),
  started_at     timestamptz,
  ready_at       timestamptz,
  served_at      timestamptz
);
create index tickets_stall_day on tickets (stall_id, created_at);
create index tickets_order on tickets (order_id);
create index tickets_active on tickets (stall_id, status) where status in ('new', 'preparing', 'ready');

-- Line items keep their own name and price, so history survives menu edits.
create table ticket_items (
  id               bigserial primary key,
  ticket_id        bigint not null references tickets(id) on delete cascade,
  item_id          int references menu_items(id) on delete set null,
  name             text not null,
  unit_price_cents int  not null,
  qty              int  not null check (qty > 0),
  note             text not null default ''
);
create index ticket_items_ticket on ticket_items (ticket_id);

create table bookings (
  id            bigserial primary key,
  code          text not null unique,
  stall_id      int  not null references stalls(id),
  service_id    int  references services(id) on delete set null,
  service_name  text not null,
  price_cents   int  not null,
  customer_name text not null,
  phone         text not null default '',
  starts_at     timestamptz not null,
  ends_at       timestamptz not null,
  status        text not null default 'booked'
                check (status in ('booked', 'in_service', 'done', 'cancelled', 'no_show')),
  is_sample     boolean not null default false,
  created_at    timestamptz not null default now()
);
create index bookings_stall_time on bookings (stall_id, starts_at);
