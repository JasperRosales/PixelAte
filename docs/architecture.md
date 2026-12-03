# PixelAte architecture

PixelAte is one Compose for Desktop app. Its screens (kiosk, cashier counter, stall station, menu board, pickup
screen, hub office) all read and write one SQLite file on the PC. There is no server: the hub's rules are Kotlin
functions in `com.pixelate.data`, each running inside one database transaction.

## Storage

* **One file**, `pixelate.db` in `%APPDATA%\PixelAte` (or `PIXELATE_HOME`), opened through the xerial `sqlite-jdbc`
  driver in WAL mode with foreign keys on and an 8-second busy timeout.
* **One connection per app**, guarded by a lock. Every window in the process shares it, so the kiosk, counter and
  stall windows on one PC always agree. `HubDb.write` runs a block in a transaction and then bumps `HubDb.changes`,
  which every polling screen also listens to, so a payment at the counter shows on the stall's queue at once.
* **Schema versions** by `pragma user_version` in [`Schema.kt`](../src/main/kotlin/com/pixelate/data/Schema.kt).
  A newer app adds steps; an existing file is migrated when it opens.
* **Seed** ([`Seed.kt`](../src/main/kotlin/com/pixelate/data/Seed.kt)) adds the four stalls, their menus and services,
  and the six accounts, only when they're missing.
* **Backups** use `vacuum into`, which writes a consistent copy while the hub keeps running.

## Data model

| Table | One row per | Notes |
|---|---|---|
| `stalls` | tenant in the hub | `kind` is `food` or `service`; `queue_prefix` is the letter on its numbers; opening hours as `HH:mm`; `chairs` is how many customers a service stall serves at once |
| `staff` | account | `role` is `vendor` (belongs to one stall), `cashier` or `admin`; bcrypt `password_hash`; lockout counters |
| `staff_sessions` | signed-in station | random token, 16-hour expiry |
| `menu_items` | food item | `stock` is null when not counted; `is_available` false hides it; `art` picks its pixel picture; `photo_rev` changes when its photo does |
| `item_photos` | uploaded photo | JPEG, at most 640 px and 600 KB |
| `services` | bookable service | duration, price, pixel picture |
| `orders` | customer order | short `code` the customer pays and tracks with; `channel` is `kiosk`, `counter`, `pos` (stall walk-in) or `qr` (reserved); `paid_at`, `cashier_id`, cash received |
| `tickets` | stall's part of an order | own `queue_no` per stall per day; `queued_at` is when it joined the stall's queue (payment, for kiosk orders) |
| `ticket_items` | line on a ticket | copies name and price so history survives menu edits |
| `bookings` | service appointment | status `booked → in_service → done`, or `no_show` / `cancelled` |

Timestamps are epoch milliseconds. All money is integer centavos. "Today" means the calendar day in Asia/Manila
(`Clock`).

### Ticket status

```
kiosk order:   hold ──(paid at the counter)──► new ─► preparing ─► ready ─► served
                 └──(30 min unpaid, or released by the cashier)──► void
counter / stall walk-in orders start at new.   Any active ticket can be cancelled by its stall.
```

`hold` and `void` tickets never reach a stall's queue, the pickup screen or the report. Holding and voiding both
keep stock right: a kiosk order sets its counted stock aside when placed, and gets it back when released.

## Rules

| Object | Does |
|---|---|
| `Orders.place` | Validates every line (stall open, item available, enough stock), takes stock, splits the tray into one ticket per stall with that stall's next queue number. Kiosk orders are held; `counter` orders need a cashier token and are paid on the spot (cash must cover the total, GCash needs a reference); `pos` orders need the stall's own token |
| `Orders.status` / `Orders.board` | The customer's ticket (with how many paid orders are ahead) and the pickup screen's numbers |
| `Counter.pending` | Releases holds older than 30 minutes, then lists what's waiting, oldest first, with today's takings |
| `Counter.settle` | Checks the cash or GCash reference against what's due and moves every ticket of the order from `hold` to `new` |
| `Counter.void` | Releases an unpaid order and returns its stock |
| `Stations.*` | The stall's queue, `start` / `ready` / `serve` / `back` / `cancel` / `paid` / `unpaid` on its own tickets only, its menu, photos, open/closed |
| `Bookings.*` | 30-minute slots with free chairs, booking, walk-ins, the service stall's day |
| `Office.*` | The report, stalls, accounts and password resets, backups, sample data. Admin token only |
| `Auth.*` | Sign-in (5 wrong tries lock an account for 5 minutes), sessions, unlocking a locked screen (5 wrong tries end the session) |

Every staff call takes a session token and checks its role and stall first, so a vendor can only ever touch their
own stall and only the hub admin opens the office. [`HubCheck`](../src/main/kotlin/com/pixelate/data/HubCheck.kt) walks
an order through all of this; the tests and the installed app's `--self-test` both run it.

## Report definitions

| Figure | Definition |
|---|---|
| Gross sales | Subtotals of tickets that reached a stall and weren't cancelled, plus prices of bookings marked done |
| Orders | Distinct orders with at least one such ticket |
| Average wait | Mean of `ready_at − queued_at`: from payment to ready, what the customer feels |
| Cooking alone | Mean of `ready_at − started_at`: what the stall controls |
| Busiest hours | Distinct orders by the local hour they were placed |
| vs previous | Same figure over the same number of days just before the chosen range |
| CSV export | One row per day per stall: count and gross |

## Screens and navigation

Each window has its own `AppState`: a stack of screens with Back (button, Esc, Alt+←). Dialogs and sub-views
register a `BackHandler`, so Back closes the innermost thing first. Staff screens lock after 3 minutes idle; customer
screens ask for the exit PIN (a salted hash in `device.properties`) before leaving, when one is set.

## Why this design

* **Pay at a counter, not at the kiosk**: the hub has no card terminal, and most customers pay cash. Holding the
  order until the cashier confirms means stalls never cook for someone who walked away, and every stall's queue is in
  the order people actually paid.
* **Kiosk instead of personal phones** for v1: no app install and no customer accounts, and the hub controls the
  hardware. The `qr` channel is reserved for a phone menu later.
* **SQLite on the PC**: no internet, no hosting bill, nothing to set up, and a backup is one file. The trade-off is
  that every screen runs on the same computer, as windows on one or more monitors. Sharing the hub across several
  PCs would need a server database again.
* **Polling plus change signals**: screens refresh every few seconds, and immediately after any write in the app.
