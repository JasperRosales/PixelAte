package com.pixelate.data

/**
 * The hub's tables. Money is in centavos and times are epoch milliseconds, so sums never drift
 * and "today" is worked out in Calaca time by [Clock]. `pragma user_version` records which
 * steps have run; add a new step to [steps] instead of editing an old one.
 */
object Schema {
    private val steps: List<String> = listOf(
        """
        create table stalls (
          id           integer primary key,
          slug         text not null unique,
          name         text not null,
          kind         text not null check (kind in ('food', 'service')),
          tagline      text not null default '',
          color        text not null,                 -- '#RRGGBB', used on every screen
          queue_prefix text not null,                 -- letter in front of queue numbers, e.g. K-014
          chairs       integer not null default 1,    -- service stalls: customers served at once
          opens_at     text not null default '10:00', -- HH:mm, Calaca time
          closes_at    text not null default '21:00',
          is_open      integer not null default 1,
          sort         integer not null default 0
        );

        -- Vendors belong to one stall; the cashier counter and admins to none.
        create table staff (
          id            integer primary key,
          stall_id      integer references stalls(id) on delete cascade,
          username      text not null unique collate nocase,
          display_name  text not null,
          role          text not null check (role in ('vendor', 'cashier', 'admin')),
          password_hash text not null,                -- bcrypt
          failed_logins integer not null default 0,
          locked_until  integer,
          check ((role = 'vendor') = (stall_id is not null))
        );

        create table staff_sessions (
          token      text primary key,
          staff_id   integer not null references staff(id) on delete cascade,
          created_at integer not null,
          expires_at integer not null
        );

        -- art names the pixel picture drawn for the item; null lets the app pick one from the name.
        create table menu_items (
          id           integer primary key,
          stall_id     integer not null references stalls(id) on delete cascade,
          name         text not null,
          description  text not null default '',
          category     text not null default 'Mains',
          price_cents  integer not null check (price_cents >= 0),
          stock        integer check (stock >= 0),    -- null = not counted
          is_available integer not null default 1,    -- 0 hides it from customers
          prep_minutes integer not null default 10,
          sort         integer not null default 0,
          art          text,
          photo_rev    integer not null default 0     -- changes on every photo upload
        );

        create table item_photos (
          item_id    integer primary key references menu_items(id) on delete cascade,
          jpeg       blob not null,
          updated_at integer not null
        );

        create table services (
          id               integer primary key,
          stall_id         integer not null references stalls(id) on delete cascade,
          name             text not null,
          description      text not null default '',
          duration_minutes integer not null check (duration_minutes > 0),
          price_cents      integer not null check (price_cents >= 0),
          is_available     integer not null default 1,
          sort             integer not null default 0,
          art              text
        );

        -- A customer order. It can hold items from several stalls.
        -- Kiosk orders are paid at the counter later (paid_at, cashier_id, cash_received_cents).
        create table orders (
          id                  integer primary key,
          code                text not null unique,   -- short code the customer shows, e.g. K7QA
          channel             text not null check (channel in ('kiosk', 'counter', 'pos', 'qr')),
          customer_name       text not null default '',
          table_label         text,
          payment_method      text not null check (payment_method in ('cash', 'gcash')),
          payment_ref         text,
          total_cents         integer not null default 0,
          is_sample           integer not null default 0,
          created_at          integer not null,
          paid_at             integer,
          cash_received_cents integer,
          cashier_id          integer references staff(id) on delete set null
        );

        -- The part of an order one stall prepares, with that stall's own queue number.
        -- hold = waiting to be paid at the counter; void = released unpaid.
        create table tickets (
          id             integer primary key,
          order_id       integer not null references orders(id) on delete cascade,
          stall_id       integer not null references stalls(id),
          queue_no       integer not null,
          status         text not null default 'new'
                         check (status in ('hold', 'new', 'preparing', 'ready', 'served', 'cancelled', 'void')),
          subtotal_cents integer not null default 0,
          is_paid        integer not null default 0,
          created_at     integer not null,
          queued_at      integer not null,           -- joined the stall's queue (paid)
          started_at     integer,
          ready_at       integer,
          served_at      integer
        );
        create index tickets_stall_day on tickets (stall_id, created_at);
        create index tickets_order on tickets (order_id);
        create index tickets_status on tickets (status, stall_id);

        -- Line items keep their own name and price, so history survives menu edits.
        create table ticket_items (
          id               integer primary key,
          ticket_id        integer not null references tickets(id) on delete cascade,
          item_id          integer references menu_items(id) on delete set null,
          name             text not null,
          unit_price_cents integer not null,
          qty              integer not null check (qty > 0),
          note             text not null default ''
        );
        create index ticket_items_ticket on ticket_items (ticket_id);

        create table bookings (
          id            integer primary key,
          code          text not null unique,
          stall_id      integer not null references stalls(id),
          service_id    integer references services(id) on delete set null,
          service_name  text not null,
          price_cents   integer not null,
          customer_name text not null,
          phone         text not null default '',
          starts_at     integer not null,
          ends_at       integer not null,
          status        text not null default 'booked'
                        check (status in ('booked', 'in_service', 'done', 'cancelled', 'no_show')),
          is_sample     integer not null default 0,
          created_at    integer not null
        );
        create index bookings_stall_time on bookings (stall_id, starts_at);
        """,
    )

    fun migrate(db: Database) {
        val at = db.userVersion
        steps.drop(at).forEachIndexed { i, sql ->
            db.transaction {
                db.script(sql.trimIndent().lines().filterNot { it.trimStart().startsWith("--") }.joinToString("\n") + "\n")
                db.userVersion = at + i + 1
            }
        }
    }
}
