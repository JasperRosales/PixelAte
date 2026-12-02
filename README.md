<p align="center"><img src="docs/pixelate-512.png" width="112" alt="PixelAte logo: a block of mango pixels with a bite taken out"></p>

<h1 align="center">PixelAte</h1>

<p align="center">One tray for every stall at City Hub, Poblacion 4, Calaca.</p>

PixelAte is a Windows desktop app for a shared food and services hub. Customers order from every stall
at once on a self-order kiosk and follow a single ticket with one queue number per stall. Each stall runs its own queue
and walk-in register, the beauty studio takes time-slot bookings, a TV shows ready numbers, and the
hub office sees sales, peak hours and preparation times across all tenants.

Built with Kotlin and Compose for Desktop. Data lives in a [Neon](https://neon.tech) Postgres database.

![The self-order kiosk](docs/screenshots/kiosk.png)

## What each screen does

| Screen | Who uses it | What it's for |
|---|---|---|
| **Self-order kiosk** | Customers | Browse every stall, mix items from several stalls in one tray, pay cash per stall or GCash, get one ticket. Book a time at a service stall. Track an order by its code. |
| **Stall station** | Each vendor (own sign-in) | Live queue in three lanes (New, Preparing, Ready), one tap to move a ticket along, a walk-in register that feeds the same queue, and daily availability and stock. Service stalls get a bookings day view instead. |
| **Pickup screen** | The TV by the counters | Ready and preparing numbers per stall in large type, refreshed every 3 seconds. |
| **Hub office** | Hub admin | Gross sales, orders, average wait and bookings against the previous period; busiest hours; sales by stall; best sellers; CSV export; open/close stalls; reset vendor passwords. |

| | |
|---|---|
| ![Customer ticket with one strip per stall](docs/screenshots/ticket.png) | ![Vendor queue board](docs/screenshots/vendor-queue.png) |
| ![Hub office analytics](docs/screenshots/admin.png) | ![Pickup screen](docs/screenshots/board.png) |
| ![Booking a time at the nail studio](docs/screenshots/booking.png) | ![Walk-in register](docs/screenshots/vendor-register.png) |

## Install on Windows

1. Open [Releases](../../releases) and download the newest **PixelAte-1.0.N.msi**.
2. Run it. It installs for the current user, so no admin rights are needed. Windows may warn that the publisher is unknown,
   because the installer isn't code-signed: choose **More info**, then **Run anyway**.
3. Start **PixelAte** from the Start menu and pick what this PC is for. Turn on *Open this screen every time*
   for kiosk and TV PCs.

Keys: **F11** toggles full screen. **Ctrl+Shift+M** goes back to the screen chooser from anywhere.

A new MSI is built and published by GitHub Actions on every push to `main` (see
[`.github/workflows/release.yml`](.github/workflows/release.yml)). Installing a newer MSI upgrades the old one in place.

## How it works

```
Kiosk PC ─┐
Stall PCs ─┼─ JDBC over TLS ──► Neon pooled endpoint ──► Postgres
TV PC ─────┤   as role pixelate_app                     tables + hub_/vendor_/admin_ functions
Office PC ─┘
```

* **One order, many stalls.** `hub_place_order` splits a tray into one ticket per stall. Each ticket takes
  that stall's next queue number for the day (`K-014`, `G-031`), under an advisory lock so two kiosks never get
  the same number. Stock is checked and taken under row locks; an item that reaches 0 hides itself from the kiosk.
* **Least privilege.** The app signs in as `pixelate_app`. That role can read the public menu and call the
  functions in [`db/functions/90_grants.sql`](db/functions/90_grants.sql), nothing else: it can't read orders or
  write any table directly. Vendor and admin functions also need a session token from `hub_login`
  (bcrypt passwords via pgcrypto, 5 wrong tries lock an account for 5 minutes, sessions last 16 hours).
* **Live updates by polling.** Queues refresh every 4 seconds, the pickup screen every 3, the kiosk menu every 30.
* **Money in centavos.** All amounts are integers; the UI formats them as pesos.

The schema and every function are in [`db/`](db/). [`docs/architecture.md`](docs/architecture.md) walks through them.

## Set up your own database

You need JDK 17 and a Neon project (the free plan is enough).

1. Copy the project's **owner** connection string from the Neon console into a file named `.env` at the repo root:
   ```
   OWNER_DATABASE_URL=postgresql://neondb_owner:...@ep-....neon.tech/neondb?sslmode=require
   ```
2. Create the tables, functions and the app role, then add the stalls and staff accounts:
   ```
   ./gradlew dbMigrate dbSeed
   ```
   `dbMigrate` writes the restricted app connection string to `.env` as `PIXELATE_DATABASE_URL`.
   `dbSeed` writes the new staff passwords to `staff-logins.local.txt`. Both files are git-ignored. Keep them private.
3. Optional: `./gradlew dbSample` loads 60 days of sample orders and bookings for demos. `./gradlew dbSample -Pclear` removes only those.
4. `./gradlew dbCheck` places an order, walks it through a vendor queue, books a slot, opens the report and confirms
   the app role can't touch tables directly, then cleans up after itself.
5. `./gradlew run` starts the app against that database.

For release builds, add the value of `PIXELATE_DATABASE_URL` as a repository secret with the same name. The workflow
bakes it into the installer. Without the secret, the installed app asks for a connection string on first launch instead.

> **Sample content.** The stall names are City Hub's tenants. The menus, prices, services and colours in
> [`db/seed/10_hub.sql`](db/seed/10_hub.sql) are placeholders. Replace them with each stall's real list after
> the owner interviews.

## Project layout

```
db/migrations/         tables (applied once each)
db/functions/          all business rules as Postgres functions (re-applied on every migrate)
db/seed/               stalls, sample menus, sample history
src/main/kotlin/…/data/      connection, models, API calls
src/main/kotlin/…/ui/kiosk/  self-order kiosk, ticket, booking
src/main/kotlin/…/ui/vendor/ stall station: queue, register, menu, bookings
src/main/kotlin/…/ui/admin/  hub office: dashboard, charts, stalls
src/main/kotlin/…/ui/board/  pickup screen
src/tools/             dbMigrate, dbSeed, dbSample, dbCheck
src/preview/           headless screenshots (./gradlew preview) and icon generator (./gradlew icons)
```

## Credits

Type: [Big Shoulders Display](https://github.com/xotypeco/big_shoulders) and [Figtree](https://github.com/erikdkennedy/figtree),
both under the SIL Open Font License (licences in `src/main/resources/fonts`).
