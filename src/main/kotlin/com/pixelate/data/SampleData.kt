package com.pixelate.data

import java.time.DayOfWeek
import java.time.LocalTime
import kotlin.math.floor
import kotlin.random.Random

/**
 * Sample activity for demos and the hub office charts: 60 days of orders and bookings, a few
 * live tickets today and two kiosk orders waiting at the counter. Every row is marked is_sample,
 * so [clear] removes only these.
 */
object SampleData {
    private val names = listOf("Ana", "Migs", "Bea", "Carlo", "Joy", "Paolo", "Kat", "Renz", "Mae", "Jed",
        "Trish", "Nico", "Gab", "Lea", "Vince", "Ella", "Rica", "Toff", "Isay", "Jun")

    fun clear(db: Database) = db.transaction {
        db.update("delete from orders where is_sample = 1")
        db.update("delete from bookings where is_sample = 1")
    }

    /** Replaces any earlier sample rows. Returns how many sample orders exist afterwards. */
    fun load(db: Database, rnd: Random = Random.Default): Int = db.transaction {
        clear(db)
        val now = Clock.now()
        val today = Clock.today()
        val food = db.query("select id, queue_prefix from stalls where kind = 'food' order by sort") { it.int("id") }
        val menu = food.associateWith { s ->
            db.query("select id, name, price_cents, sort from menu_items where stall_id = ? order by sort", s) {
                Triple(it.int("id"), it.string("name"), it.int("price_cents"))
            }
        }
        val queue = mutableMapOf<Pair<Int, java.time.LocalDate>, Int>()
        fun nextNo(stall: Int, at: Long): Int {
            val key = stall to Clock.localDate(at)
            val n = queue.getOrPut(key) {
                db.int("select coalesce(max(queue_no), 0) as n from tickets where stall_id = ? and created_at >= ? and created_at < ?",
                    stall, Clock.startOf(key.second), Clock.startOf(key.second.plusDays(1)))
            } + 1
            queue[key] = n
            return n
        }
        fun ref() = (1..13).map { rnd.nextInt(10) }.joinToString("")
        fun order(at: Long, channel: String, pay: String, name: String, table: String?, paidAt: Long?): Long = db.insert(
            """insert into orders (code, channel, customer_name, table_label, payment_method, payment_ref, is_sample, created_at, paid_at)
               values (?, ?, ?, ?, ?, ?, 1, ?, ?)""",
            Orders.newCode(db), channel, name, table, pay, if (pay == "gcash" && paidAt != null) ref() else null, at, paidAt,
        )
        fun ticket(order: Long, stall: Int, status: String, paid: Boolean, at: Long, queued: Long, started: Long?, ready: Long?, served: Long?, lines: Int, offset: Int = -1): Int {
            val id = db.insert(
                """insert into tickets (order_id, stall_id, queue_no, status, is_paid, created_at, queued_at, started_at, ready_at, served_at)
                   values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                order, stall, nextNo(stall, at), status, paid, at, queued, started, ready, served,
            )
            val items = menu.getValue(stall)
            // Earlier menu items sell more often.
            val picked = if (offset >= 0) items.drop(offset % items.size).take(lines)
            else items.withIndex().sortedBy { (i, _) -> rnd.nextDouble() * (1 + i * 0.6) }.map { it.value }.take(lines)
            var sub = 0
            picked.forEach { (item, name, price) ->
                val qty = 1 + floor(rnd.nextDouble() * rnd.nextDouble() * 3).toInt()
                db.update("insert into ticket_items (ticket_id, item_id, name, unit_price_cents, qty) values (?, ?, ?, ?, ?)", id, item, name, price, qty)
                sub += price * qty
            }
            db.update("update tickets set subtotal_cents = ? where id = ?", sub, id)
            return sub
        }

        for (back in 60 downTo 0) {
            val day = today.minusDays(back.toLong())
            val weekend = day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY
            // Lunch and after-work peaks, busier weekends.
            for (h in 10..21) {
                val base = when (h) { 12 -> 9; 11, 13 -> 6; 18, 19 -> 8; 17, 20 -> 5; 15, 16 -> 4; else -> 2 }
                val n = floor(base * (if (weekend) 1.4 else 1.0) * (0.6 + rnd.nextDouble() * 0.7)).toInt()
                repeat(n) {
                    val at = Clock.at(day, LocalTime.of(h, rnd.nextInt(60)))
                    if (at > now - 25 * 60_000L) return@repeat
                    val channel = when { rnd.nextDouble() < 0.55 -> "kiosk"; rnd.nextDouble() < 0.6 -> "counter"; else -> "pos" }
                    val pay = if (rnd.nextDouble() < 0.6) "cash" else "gcash"
                    val paidAt = at + if (channel == "kiosk") 60_000L + rnd.nextLong(180_000) else 0
                    val o = order(at, channel, pay, names.random(rnd), if (rnd.nextDouble() < 0.7) "T" + (1 + rnd.nextInt(20)).toString().padStart(2, '0') else null, paidAt)
                    val stalls = if (channel == "pos") listOf(food.random(rnd)) else food.shuffled(rnd).take(1 + floor(rnd.nextDouble() * rnd.nextDouble() * 3).toInt())
                    var total = 0
                    stalls.forEach { s ->
                        val wait = (4 + rnd.nextDouble() * 10) * 60_000
                        val started = paidAt + 30_000 + rnd.nextLong(90_000)
                        val ready = paidAt + (2.5 * 60_000 + wait).toLong()
                        val status = if (rnd.nextDouble() < 0.03) "cancelled" else "served"
                        total += ticket(o, s, status, true, at, paidAt, started, ready, ready + 60_000 + rnd.nextLong(240_000), 1 + floor(rnd.nextDouble() * 2.2).toInt())
                    }
                    db.update("update orders set total_cents = ? where id = ?", total, o)
                }
            }
            bookings(db, rnd, day, now)
        }

        // A few live tickets so the stall queues and the pickup screen have something on them.
        for (i in 1..8) {
            val stall = food[i % food.size]
            val at = maxOf(now - (26 - i * 3) * 60_000L, Clock.dayStart(now) + i * 20_000L)
            val status = when { i <= 3 -> "ready"; i <= 6 -> "preparing"; else -> "new" }
            val pay = if (i % 2 == 0) "gcash" else "cash"
            val o = order(at, if (i % 3 == 0) "counter" else "kiosk", pay, names[i + 3], "T" + (i * 2).toString().padStart(2, '0'), at)
            val sub = ticket(o, stall, status, true, at, at, if (status != "new") at + 60_000 else null,
                if (status == "ready") at + 9 * 60_000 else null, null, 2, offset = i)
            db.update("update orders set total_cents = ? where id = ?", sub, o)
        }

        // Two kiosk orders still waiting at the counter, so the cashier has something to take.
        for (i in 1..2) {
            val at = now - (2 + i * 3) * 60_000L
            val o = order(at, "kiosk", if (i == 2) "gcash" else "cash", names[i + 12], "T" + (i + 10), null)
            var total = 0
            food.take(1 + i).forEach { s -> total += ticket(o, s, "hold", false, at, at, null, null, null, 2, offset = i) }
            db.update("update orders set total_cents = ? where id = ?", total, o)
        }
        db.int("select count(*) as n from orders where is_sample = 1")
    }

    /** Bookings at the service stall, never more than its chairs at once. */
    private fun bookings(db: Database, rnd: Random, day: java.time.LocalDate, now: Long) {
        val nail = db.single("select id, chairs from stalls where kind = 'service' order by sort") { it.int("id") to it.int("chairs") } ?: return
        val services = db.query("select id, name, duration_minutes, price_cents from services where stall_id = ? order by sort", nail.first) {
            listOf(it.int("id"), it.string("name"), it.int("duration_minutes"), it.int("price_cents"))
        }
        if (services.isEmpty()) return
        val weekend = day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY
        var slot = LocalTime.of(10, 0)
        while (!slot.isAfter(LocalTime.of(18, 30))) {
            repeat(nail.second) {
                if (rnd.nextDouble() > (if (weekend) 0.42 else 0.26)) return@repeat
                val sv = services[floor(rnd.nextDouble() * rnd.nextDouble() * services.size).toInt()]
                val start = Clock.at(day, slot)
                val end = start + (sv[2] as Int) * 60_000L
                val overlap = db.int(
                    "select count(*) as n from bookings where stall_id = ? and status <> 'cancelled' and starts_at < ? and ends_at > ?",
                    nail.first, end, start,
                )
                if (overlap >= nail.second) return@repeat
                val status = when { start > now -> "booked"; rnd.nextDouble() < 0.06 -> "no_show"; else -> "done" }
                db.update(
                    """insert into bookings (code, stall_id, service_id, service_name, price_cents, customer_name, phone, starts_at, ends_at, status, is_sample, created_at)
                       values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?)""",
                    Orders.newCode(db, "B", "bookings"), nail.first, sv[0], sv[1], sv[3], names.random(rnd),
                    "09" + (1..9).map { rnd.nextInt(10) }.joinToString(""), start, end, status, start - 86_400_000L,
                )
            }
            slot = slot.plusMinutes(30)
        }
    }
}
