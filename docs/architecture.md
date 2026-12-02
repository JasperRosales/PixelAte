# PixelAte architecture

PixelAte is one Compose for Desktop app with four screens (kiosk, stall station, pickup screen, hub office)
talking to one Neon Postgres database. There is no separate API server: the rules that would live in one
are Postgres functions, and the app's database role may only call those functions.

## Data model

| Table | One row per | Notes |
|---|---|---|
| `stalls` | tenant in the hub | `kind` is `food` or `service`; `queue_prefix` is the letter on its numbers; `chairs` is how many customers a service stall serves at once |
| `staff` | vendor or admin account | vendors belong to one stall, the admin to none; bcrypt `password_hash`; lockout counters |
| `staff_sessions` | signed-in station | random UUID token, 16-hour expiry |
| `menu_items` | food item | `stock` is null when not counted; `is_available` false hides it from the kiosk |
| `services` | bookable service | duration and price |
| `orders` | customer order | short `code` the customer tracks; `channel` is `kiosk`, `pos` (walk-in) or `qr` (reserved for a phone menu) |
| `tickets` | stall's part of an order | own `queue_no` per stall per day; status `new → preparing → ready → served` or `cancelled`; timestamps for each step |
| `ticket_items` | line on a ticket | copies name and price so history survives menu edits |
| `bookings` | service appointment | status `booked → in_service → done`, or `no_show` / `cancelled` |

All money is integer centavos. "Today" means the calendar day in Asia/Manila (`hub_day_start`).

## Functions

Every function the app can call is `SECURITY DEFINER` with a fixed `search_path`, and is granted to
`pixelate_app` in `db/functions/90_grants.sql`. Helpers (`hub_auth`, `hub_new_code`, `hub_day_start`,
`hub_queue_label`) are not granted.

**Customers and the kiosk**

| Function | Does |
|---|---|
| `hub_place_order(jsonb)` | Validates every line (stall open, item available, enough stock), takes stock under row locks, creates the order, splits it into one ticket per stall with that stall's next queue number (advisory lock per stall), returns the ticket JSON |
| `hub_order_status(code)` | The ticket: one strip per stall with number, status, items, subtotal, paid flag and how many orders are ahead |
| `hub_board()` | Preparing and ready numbers per food stall for the pickup screen |
| `hub_slots(service, day)` | 30-minute slots in opening hours with free chairs left |
| `hub_book(jsonb)` | Books a slot (capacity re-checked under an advisory lock); `start = "now"` with a vendor token adds a walk-in |
| `hub_booking_status(code)` | A booking's confirmation |

**Staff**

| Function | Does |
|---|---|
| `hub_login(user, password)` | Checks the bcrypt hash; 5 wrong tries lock the account for 5 minutes; returns a session token and the stall |
| `hub_logout(token)` | Ends the session |
| `vendor_queue(token)` | Active tickets for the vendor's stall plus today's totals |
| `vendor_set_ticket(token, id, action)` | `start`, `ready`, `serve`, `back` (undo a step), `cancel` (puts counted stock back), `paid`, `unpaid` |
| `vendor_save_item` / `vendor_delete_item` | Edit the stall's own menu; stock at 0 switches an item off |
| `vendor_set_open(token, open)` | Closed stalls disappear from the kiosk |
| `vendor_bookings` / `vendor_set_booking` / `vendor_save_service` | The service stall's day and price list |
| `admin_report(token, from, to)` | Everything on the hub office dashboard (see below) |
| `admin_stalls` / `admin_set_stall_open` / `admin_reset_password` | Stall management |

A vendor token only ever reaches its own stall's rows, and only an admin token opens the admin functions.
`./gradlew dbCheck` tests these rules against the live database.

## Report definitions

| Figure | Definition |
|---|---|
| Gross sales | Sum of non-cancelled ticket subtotals, plus prices of bookings marked done |
| Orders | Distinct orders with at least one non-cancelled ticket |
| Average wait | Mean of `ready_at − created_at` over tickets that reached Ready (what the customer feels) |
| Cooking alone | Mean of `ready_at − started_at` (what the stall controls) |
| Busiest hours | Distinct orders by the local hour they were placed |
| vs previous | Same figure over the same number of days just before the chosen range |
| CSV export | One row per day per stall: count and gross |

## Why this design

* **Kiosk instead of personal phones** for v1: it needs no app install and no customer accounts, and the hub controls
  the hardware. The `qr` channel is reserved for a phone menu later.
* **Functions instead of an API server**: no extra server to host, and the rules sit next to the data, inside
  the same transaction as the writes they guard.
* **Polling instead of push**: a few small queries every few seconds is well within Neon's free plan and keeps
  working through flaky Wi-Fi without reconnect logic.
* **Restricted role in the installer**: the connection string inside the MSI can't be used to read or change
  tables directly. To rotate it, set a new `APP_DB_PASSWORD` in `.env`, run `./gradlew dbMigrate`, and update the
  repository secret.
