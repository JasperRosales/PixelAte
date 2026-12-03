package com.pixelate.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Time-slot booking for service stalls, such as a nail studio with two chairs. */
object Bookings {
    private val slotKey = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")

    private data class Svc(val id: Int, val stall: Int, val name: String, val minutes: Int, val price: Int, val available: Boolean)
    private data class St(val id: Int, val name: String, val chairs: Int, val opens: LocalTime, val closes: LocalTime, val open: Boolean)

    private fun service(db: Database, id: Int) = db.single("select * from services where id = ?", id) {
        Svc(it.int("id"), it.int("stall_id"), it.string("name"), it.int("duration_minutes"), it.int("price_cents"), it.bool("is_available"))
    } ?: fail("That service is no longer offered.")

    private fun stall(db: Database, id: Int) = db.single("select * from stalls where id = ?", id) {
        St(it.int("id"), it.string("name"), it.int("chairs"), LocalTime.parse(it.string("opens_at")),
            LocalTime.parse(it.string("closes_at")), it.bool("is_open"))
    }!!

    private fun taken(db: Database, stall: Int, from: Long, to: Long) = db.int(
        "select count(*) as n from bookings where stall_id = ? and status in ('booked', 'in_service') and starts_at < ? and ends_at > ?",
        stall, to, from,
    )

    /** Slots every 30 minutes within opening hours. A slot is free while fewer bookings overlap it than the stall has chairs. */
    fun slots(serviceId: Int, day: LocalDate): List<Slot> {
        val db = HubDb.db
        val sv = service(db, serviceId)
        val st = stall(db, sv.stall)
        val now = Clock.now()
        val out = mutableListOf<Slot>()
        var t = day.atTime(st.opens)
        val last = day.atTime(st.closes).minusMinutes(sv.minutes.toLong())
        while (!t.isAfter(last)) {
            val start = t.atZone(Clock.zone).toInstant().toEpochMilli()
            val used = taken(db, st.id, start, start + sv.minutes * 60_000L)
            out += Slot(
                t.format(slotKey), Clock.time(t.toLocalTime()), (st.chairs - used).coerceAtLeast(0),
                used < st.chairs && start > now + 10 * 60_000L && st.open && sv.available,
            )
            t = t.plusMinutes(30)
        }
        return out
    }

    fun status(code: String): Booking? = HubDb.db.single(
        "select b.*, s.name as stall, s.color from bookings b join stalls s on s.id = b.stall_id where b.code = ?",
        code.trim().uppercase(),
    ) {
        Booking(
            it.string("code"), it.string("stall"), it.string("color"), it.string("service_name"), it.int("price_cents"),
            it.string("customer_name"), Clock.day(it.long("starts_at")), Clock.time(it.long("starts_at")),
            Clock.time(it.long("ends_at")), it.string("status"),
        )
    }

    /** Books [start] ("yyyy-MM-ddTHH:mm" or "now"). "now" adds a walk-in and needs the stall's vendor token. */
    fun book(serviceId: Int, start: String, name: String, phone: String, token: String? = null): Booking {
        val code = HubDb.write { db ->
            val sv = service(db, serviceId)
            val st = stall(db, sv.stall)
            if (name.isBlank()) fail("Enter a name for the booking.")
            val now = Clock.now()
            val from = if (start == "now") {
                val who = Auth.require(token, "vendor")
                if (who.stallId != st.id) fail("That service belongs to another stall.")
                now / 60_000 * 60_000
            } else {
                val at = LocalDateTime.parse(start, slotKey).atZone(Clock.zone).toInstant().toEpochMilli()
                if (at < now) fail("That time has passed. Pick a later slot.")
                if (!st.open) fail("${st.name} isn't taking bookings right now.")
                if (!sv.available) fail("${sv.name} isn't available right now.")
                at
            }
            val to = from + sv.minutes * 60_000L
            val startT = Clock.localTime(from)
            val endT = Clock.localTime(to)
            if (startT < st.opens || endT > st.closes || Clock.localDate(to) != Clock.localDate(from)) {
                fail("${st.name} is open ${Clock.time(st.opens)} to ${Clock.time(st.closes)}.")
            }
            if (taken(db, st.id, from, to) >= st.chairs) fail("Someone just took that slot. Pick another time.")
            val c = Orders.newCode(db, "B", "bookings")
            db.update(
                """insert into bookings (code, stall_id, service_id, service_name, price_cents, customer_name, phone, starts_at, ends_at, status, created_at)
                   values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                c, st.id, sv.id, sv.name, sv.price, name.trim().take(40), phone.trim().take(20), from, to,
                if (start == "now") "in_service" else "booked", now,
            )
            c
        }
        return status(code)!!
    }

    fun forVendor(token: String, day: LocalDate): VendorBookings {
        val stall = Auth.require(token, "vendor").stallId!!
        val db = HubDb.db
        val (open, chairs) = db.single("select is_open, chairs from stalls where id = ?", stall) { it.bool("is_open") to it.int("chairs") }!!
        val from = Clock.startOf(day)
        val list = db.query(
            "select * from bookings where stall_id = ? and starts_at >= ? and starts_at < ? order by starts_at",
            stall, from, Clock.startOf(day.plusDays(1)),
        ) {
            VendorBooking(
                it.long("id"), it.string("code"), it.string("service_name"), it.int("price_cents"), it.string("customer_name"),
                it.string("phone"), it.string("status"), Clock.time(it.long("starts_at")), Clock.time(it.long("ends_at")),
                ((it.long("ends_at") - it.long("starts_at")) / 60_000).toInt(),
            )
        }
        val today = Clock.dayStart()
        val totals = db.single(
            """select sum(status = 'done') as done, coalesce(sum(case when status = 'done' then price_cents end), 0) as sales,
                      sum(status = 'booked') as upcoming
               from bookings where stall_id = ? and starts_at >= ? and starts_at < ?""",
            stall, today, today + 86_400_000L,
        ) { BookingToday(it.int("done"), it.long("sales"), it.int("upcoming")) } ?: BookingToday()
        return VendorBookings(open, chairs, list, totals)
    }

    /** booked -> in_service -> done; booked -> no_show | cancelled; any -> back to booked. */
    fun setStatus(token: String, booking: Long, status: String) {
        val stall = Auth.require(token, "vendor").stallId!!
        if (status !in setOf("booked", "in_service", "done", "cancelled", "no_show")) fail("Unknown booking status $status.")
        HubDb.write { db ->
            if (db.update("update bookings set status = ? where id = ? and stall_id = ?", status, booking, stall) == 0) {
                fail("That booking isn't yours.")
            }
        }
    }

    fun saveService(token: String, s: Service, available: Boolean, priceCents: Int) {
        val stall = Auth.require(token, "vendor").stallId!!
        if (s.name.isBlank()) fail("Give the service a name.")
        if (s.minutes < 5) fail("A service takes at least 5 minutes.")
        if (priceCents < 0) fail("Enter a price of 0 or more.")
        HubDb.write { db ->
            val n = db.update(
                "update services set name = ?, description = ?, duration_minutes = ?, price_cents = ?, is_available = ? where id = ? and stall_id = ?",
                s.name.trim(), s.description.trim(), s.minutes, priceCents, available, s.id, stall,
            )
            if (n == 0) fail("That service isn't yours.")
        }
    }
}
