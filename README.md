<p align="center"><img src="docs/pixelate-512.png" width="112" alt="PixelAte logo: a mango point-of-sale screen showing a rising chart, with a bite taken out of its corner"></p>

<h1 align="center">PixelAte</h1>

<p align="center">Order at the kiosk. Pay at the counter. Wait for your number.<br>Food-hub ordering for City Hub, Poblacion 4, Calaca.</p>

PixelAte is a Windows desktop app for a shared food and services hub. Customers order from every stall at once
on a self-order kiosk, take their order code to the cashier counter to pay, then wait for their numbers on the
pickup screen. Each stall cooks its part in its own queue, the beauty studio takes time-slot bookings, a menu board
shows every dish with its price, and the hub office sees sales, peak hours and preparation times across all tenants.

Built with Kotlin and Compose for Desktop. Everything is stored in one SQLite file on the PC, so it needs no internet
connection and no database server.

![The self-order kiosk](docs/screenshots/kiosk.png)

## How an order flows

1. **Kiosk.** The customer fills one tray from any stalls, gives a name to call out, says cash or GCash and gets an
   order code such as `K7QA`. The order is held: no stall sees it yet, and its stock is set aside.
2. **Cashier counter.** The customer shows the code. The cashier picks it from *To pay*, takes the cash (bill keys
   and the change in big type) or checks the GCash receipt and types its reference, then sends it to the stalls.
   Orders nobody pays for within 30 minutes are released and their stock goes back on sale.
3. **Stalls.** Each stall gets its own ticket with its own queue number (`K-014`, `G-031`) in the order customers
   paid. The vendor moves it from New to Preparing to Ready.
4. **Pickup screen.** Ready numbers turn mango. The customer collects at each stall.

The counter can also ring up a walk-up customer's order for any stall (paid on the spot, straight to the stalls),
and each stall keeps its own walk-in register.

## Screens

| Screen | Who uses it | What it's for |
|---|---|---|
| **Self-order kiosk** | Customers | Every stall's menu in pictures, one tray, an order code to pay with. Book a time at the service stall. Track an order. Shows a *Tap anywhere to order* screen when idle. |
| **Cashier counter** | The cashier | Orders waiting to pay, oldest first; cash with change or GCash reference; release unpaid orders; ring up counter orders. |
| **Menu board** | The TV over the counter | Every dish and service with its picture and price. Sold-out dishes stay listed, dimmed. Long menus scroll by themselves. |
| **Pickup screen** | The TV by the stalls | Preparing and ready numbers per stall in large type. Only paid orders appear. |
| **Stall station** | Each vendor | Live queue in three lanes, walk-in register, daily availability and stock, item photos or pixel pictures. The service stall gets a bookings day view. |
| **Hub office** | Hub admin | Sales, orders, average wait and bookings against the previous period; busiest hours; sales by stall; best sellers; CSV export; open/close stalls; passwords; backups and sample data. |

| | |
|---|---|
| ![Cashier counter, orders waiting to pay](docs/screenshots/counter-pay.png) | ![Payment taken, with change and queue numbers](docs/screenshots/counter-paid.png) |
| ![Menu board with every dish and price](docs/screenshots/menu-board.png) | ![Pickup screen](docs/screenshots/board.png) |
| ![Kiosk ticket waiting for payment](docs/screenshots/ticket-waiting.png) | ![Stall queue](docs/screenshots/vendor-queue.png) |
| ![Hub office analytics](docs/screenshots/admin.png) | ![Kiosk idle screen](docs/screenshots/welcome.png) |

## Install on Windows

1. Open [Releases](../../releases) and download the newest **PixelAte-1.0.N.msi**.
2. Run it. It installs for the current user, so no admin rights are needed. Windows may warn that the publisher is unknown,
   because the installer isn't code-signed: choose **More info**, then **Run anyway**.
3. Start **PixelAte** from the Start menu and pick what the window is for.

First sign-ins (the sign-in screen lists the accounts). Change the passwords in the hub office before real use:

| Station | Sign-in | Password |
|---|---|---|
| Cashier counter | `counter` | `counter1234` |
| Hub office | `hubadmin` | `admin1234` |
| Stalls | `kape`, `trattoria`, `grilliant`, `nailrina` | `stall1234` |

For a demo, open the hub office, go to **Hub & data** and choose **Add sample orders**: two months of history, a few
live tickets and two orders waiting at the counter. **Remove sample orders** takes only those away again.

### Running the whole hub on one PC

Every window shares the same database, so one PC with a few monitors (or one projector) can run the whole hub:
press **Ctrl+N** for another window, pick the kiosk in one, the counter in another, a stall and the pickup screen in
the rest, and an order placed in one shows up in the others straight away.

| Key | Does |
|---|---|
| **Esc** or **Alt+←**, or the Back button | Back to the previous screen |
| **Ctrl+Shift+M** | Straight to the screen chooser |
| **Ctrl+L** | Lock a staff screen |
| **Ctrl+N** | Open another window |
| **F11** | Full screen |

### Locks

* **Staff screens** lock after 3 minutes without a touch, or with **Ctrl+L** or the Lock button. The account's
  password unlocks it; five wrong tries sign the station out.
* **Customer screens** (kiosk, menu board, pickup screen) can have an **exit PIN**, set on the screen chooser.
  With one set, leaving those screens asks for it, so customers can't wander into staff screens. Without one, Back
  always works, which is handier for presentations.
* Turn on *Open the chosen screen every time on this PC* for a kiosk or TV that should start straight into its screen.

### Where the data lives

`%APPDATA%\PixelAte\pixelate.db` (on Linux and macOS, `~/.pixelate/`). Set `PIXELATE_HOME` to use another folder.
The hub office's **Back up now** saves a copy to Documents; to restore, close PixelAte and put the copy in place of
`pixelate.db`.

A new MSI is built by GitHub Actions on every push to `main` (see
[`.github/workflows/release.yml`](.github/workflows/release.yml)). The workflow runs the tests, builds the MSI, installs it on
the runner and runs the installed app's `--self-test` (an order through the kiosk, counter and a stall on a fresh
database) before publishing. Installing a newer MSI upgrades the old one in place and keeps the data.

## Develop

You need JDK 17.

```
./gradlew run        # the app, with its data in ~/.pixelate
./gradlew test       # the hub's rules on an in-memory database
./gradlew preview    # headless screenshots of every screen -> build/shots/
./gradlew icons      # regenerate the app icon from the pixel mark
```

> **Sample content.** The stall names are City Hub's tenants. The menus, prices, services and colours in
> [`Seed.kt`](src/main/kotlin/com/pixelate/data/Seed.kt) are placeholders. Replace them with each stall's real list
> after the owner interviews.

[`docs/architecture.md`](docs/architecture.md) covers the data model, the rules and the report definitions.

## Project layout

```
src/main/kotlin/…/data/        SQLite schema, seed data, and every hub rule (orders, counter, stations, office)
src/main/kotlin/…/ui/kiosk/    self-order kiosk, idle screen, checkout, ticket, booking
src/main/kotlin/…/ui/counter/  cashier counter: pay queue, tender pad, counter orders
src/main/kotlin/…/ui/vendor/   stall station: queue, walk-in register, menu and pictures, bookings
src/main/kotlin/…/ui/admin/    hub office: dashboard, charts, stalls, hub accounts and data
src/main/kotlin/…/ui/board/    menu board and pickup screen
src/main/kotlin/…/ui/          splash, screen chooser, sign-in, locks, navigation
src/test/                      rule tests
src/preview/                   headless screenshots and the icon generator
```

## Credits

Type: [Big Shoulders Display](https://github.com/xotypeco/big_shoulders) and [Figtree](https://github.com/erikdkennedy/figtree),
both under the SIL Open Font License (licences in `src/main/resources/fonts`).
