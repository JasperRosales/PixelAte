package com.pixelate.data

import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** The hub office: reports across every stall, stall switches and accounts. */
object Office {
    private data class T(
        val order: Long, val stall: Int, val sub: Long, val created: Long, val queued: Long,
        val started: Long?, val ready: Long?, val channel: String,
    )
    private data class B(val stall: Int, val price: Long, val starts: Long)

    private val labelFmt = DateTimeFormatter.ofPattern("MMM d", Locale.US)

    /**
     * Report for an inclusive range of local dates. Sales are paid tickets that weren't cancelled
     * plus bookings marked done; kiosk orders still waiting at the counter or released unpaid don't count.
     */
    fun report(token: String, from: LocalDate, to: LocalDate): Report {
        Auth.require(token, "admin")
        val db = HubDb.db
        val a = Clock.startOf(from)
        val z = Clock.startOf(to.plusDays(1))
        val t = db.query(
            """select t.order_id, t.stall_id, t.subtotal_cents, t.created_at, t.queued_at, t.started_at, t.ready_at, o.channel
               from tickets t join orders o on o.id = t.order_id
               where t.created_at >= ? and t.created_at < ? and t.status not in ('cancelled', 'hold', 'void')""", a, z,
        ) { T(it.long("order_id"), it.int("stall_id"), it.long("subtotal_cents"), it.long("created_at"), it.long("queued_at"),
            it.longOrNull("started_at"), it.longOrNull("ready_at"), it.string("channel")) }
        val b = db.query("select stall_id, price_cents, starts_at from bookings where starts_at >= ? and starts_at < ? and status = 'done'", a, z) {
            B(it.int("stall_id"), it.long("price_cents"), it.long("starts_at"))
        }
        val stalls = db.query("select id, name, color, kind from stalls order by sort") {
            listOf(it.int("id"), it.string("name"), it.string("color"), it.string("kind"))
        }
        fun avgMin(xs: List<Long>) = if (xs.isEmpty()) null else (xs.average() / 60_000.0 * 10).roundToInt() / 10.0
        val waits = t.mapNotNull { x -> x.ready?.let { it - x.queued } }
        val preps = t.mapNotNull { x -> if (x.ready != null && x.started != null) x.ready - x.started else null }
        val days = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()
        val tByDay = t.groupBy { Clock.localDate(it.created) }
        val bByDay = b.groupBy { Clock.localDate(it.starts) }

        val top = db.query(
            """select i.name as item, s.name as stall, s.color, sum(i.qty) as qty, sum(i.qty * i.unit_price_cents) as gross
               from ticket_items i join tickets t on t.id = i.ticket_id join stalls s on s.id = t.stall_id
               where t.created_at >= ? and t.created_at < ? and t.status not in ('cancelled', 'hold', 'void')
               group by i.name, s.name, s.color order by qty desc limit 8""", a, z,
        ) { TopItem(it.string("item"), it.string("stall"), it.string("color"), it.int("qty"), it.long("gross")) }

        return Report(
            kpis = Kpis(
                gross = t.sumOf { it.sub } + b.sumOf { it.price },
                orders = t.map { it.order }.distinct().size,
                tickets = t.size,
                bookings = b.size,
                avgWaitMin = avgMin(waits),
                avgPrepMin = avgMin(preps),
                cancelled = db.int("select count(*) as n from tickets where created_at >= ? and created_at < ? and status = 'cancelled'", a, z),
            ),
            byHour = (9..22).map { h -> HourCount(h, t.filter { Clock.hour(it.created) == h }.map { it.order }.distinct().size) },
            byDay = days.map { d ->
                val dt = tByDay[d].orEmpty()
                DayTotal(d.toString(), d.format(labelFmt), dt.sumOf { it.sub } + bByDay[d].orEmpty().sumOf { it.price },
                    dt.map { it.order }.distinct().size)
            },
            byStall = stalls.map { s ->
                val id = s[0] as Int
                val service = s[3] == "service"
                val st = t.filter { it.stall == id }
                val bs = b.filter { it.stall == id }
                StallTotal(id, s[1] as String, s[2] as String, s[3] as String,
                    if (service) bs.sumOf { it.price } else st.sumOf { it.sub }, if (service) bs.size else st.size,
                    avgMin(st.mapNotNull { x -> if (x.ready != null && x.started != null) x.ready - x.started else null }))
            },
            topItems = top,
            channels = t.groupBy { it.channel }.map { (c, xs) -> ChannelTotal(c, xs.map { it.order }.distinct().size, xs.sumOf { it.sub }) }
                .sortedByDescending { it.orders },
            daily = days.flatMap { d ->
                stalls.mapNotNull { s ->
                    val id = s[0] as Int
                    val dt = tByDay[d].orEmpty().filter { it.stall == id }
                    val db2 = bByDay[d].orEmpty().filter { it.stall == id }
                    if (dt.isEmpty() && db2.isEmpty()) null
                    else DailyRow(d.toString(), s[1] as String, dt.size + db2.size, dt.sumOf { it.sub } + db2.sumOf { it.price })
                }
            },
        )
    }

    /** Stalls with their accounts and today's numbers. */
    fun stalls(token: String): List<AdminStall> {
        Auth.require(token, "admin")
        val db = HubDb.db
        val today = Clock.dayStart()
        return db.query("select * from stalls order by sort") { s ->
            val id = s.int("id")
            val service = s.string("kind") == "service"
            AdminStall(
                id, s.string("name"), s.string("kind"), s.string("color"), s.string("tagline"), s.bool("is_open"), s.string("queue_prefix"),
                Clock.time(LocalTime.parse(s.string("opens_at"))) + " to " + Clock.time(LocalTime.parse(s.string("closes_at"))),
                items = 0, soldOut = 0, active = 0, salesToday = 0,
            ) to service
        }.map { (s, service) ->
            s.copy(
                items = db.int("select count(*) as n from ${if (service) "services" else "menu_items"} where stall_id = ?", s.id),
                soldOut = db.int("select count(*) as n from menu_items where stall_id = ? and not is_available", s.id),
                active = db.int("select count(*) as n from tickets where stall_id = ? and status in ('new', 'preparing', 'ready') and created_at >= ?", s.id, today),
                salesToday = if (service) {
                    db.long("select coalesce(sum(price_cents), 0) as n from bookings where stall_id = ? and status = 'done' and starts_at >= ?", s.id, today)
                } else {
                    db.long("select coalesce(sum(subtotal_cents), 0) as n from tickets where stall_id = ? and status not in ('cancelled', 'hold', 'void') and created_at >= ?", s.id, today)
                },
                staff = db.query("select id, username, display_name, role from staff where stall_id = ? order by id", s.id) { account(it) },
            )
        }
    }

    /** Accounts that don't belong to a stall: the cashier counter and the admins. */
    fun hubStaff(token: String): List<StaffAccount> {
        Auth.require(token, "admin")
        return HubDb.db.query("select id, username, display_name, role from staff where stall_id is null order by role desc, id") { account(it) }
    }

    private fun account(r: Row) = StaffAccount(r.int("id"), r.string("username"), r.string("display_name"), r.string("role"))

    fun setStallOpen(token: String, stall: Int, open: Boolean) {
        Auth.require(token, "admin")
        HubDb.write { it.update("update stalls set is_open = ? where id = ?", open, stall) }
    }

    fun resetPassword(token: String, staffId: Int, password: String) {
        Auth.require(token, "admin")
        Auth.resetPassword(staffId, password)
    }

    /** Copies the whole database to [dir] and returns the file. */
    fun backup(token: String, dir: File): File {
        Auth.require(token, "admin")
        val file = File(dir, "pixelate-backup-${Clock.today()}-${System.currentTimeMillis() % 100000}.db")
        HubDb.db.backupTo(file)
        return file
    }

    fun loadSamples(token: String): Int { Auth.require(token, "admin"); return SampleData.load(HubDb.db).also { HubDb.changed() } }

    fun clearSamples(token: String) { Auth.require(token, "admin"); SampleData.clear(HubDb.db); HubDb.changed() }
}
