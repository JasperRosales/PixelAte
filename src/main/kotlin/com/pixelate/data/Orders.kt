package com.pixelate.data

import kotlin.random.Random

data class CartLine(val itemId: Int, val qty: Int, val note: String = "")

/**
 * One order from any screen. channel: kiosk (paid later at the counter), counter (the cashier,
 * any stall, paid now), pos (a vendor's walk-in, own stall, paid now). [received] is the cash
 * handed over at the counter, in centavos.
 */
data class OrderRequest(
    val items: List<CartLine>, val name: String = "", val table: String? = null, val payment: String = "cash",
    val ref: String? = null, val channel: String = "kiosk", val token: String? = null, val received: Int? = null,
)

/**
 * Orders across stalls. A tray is split into one ticket per stall; each takes that stall's next
 * queue number for the day. Stock is checked and taken inside the same transaction, so two
 * screens can't sell the last item twice.
 */
object Orders {
    const val HOLD_MINUTES = 30

    fun place(req: OrderRequest): OrderStatus = HubDb.write { db ->
        val now = Clock.now()
        if (req.channel !in setOf("kiosk", "counter", "pos", "qr")) fail("Unknown order channel ${req.channel}.")
        if (req.payment !in setOf("cash", "gcash")) fail("Choose cash or GCash.")
        if (req.items.isEmpty()) fail("Your tray is empty.")
        if (req.items.any { it.qty < 1 }) fail("Each item needs a quantity of at least 1.")
        val ref = req.ref?.trim()?.take(40)?.ifBlank { null }
        // The kiosk takes GCash references at the counter now, so only the counter needs one up front.
        if (req.payment == "gcash" && req.channel == "counter" && ref == null) fail("Enter the GCash reference number.")

        var vendorStall: Int? = null
        var cashier: Int? = null
        when (req.channel) {
            "pos" -> vendorStall = Auth.require(req.token, "vendor").stallId
            "counter" -> cashier = Auth.require(req.token, "cashier").staffId
        }
        val paid = req.channel == "pos" || req.channel == "counter"

        // 1. Check every line and take stock.
        req.items.groupBy { it.itemId }.forEach { (itemId, lines) ->
            val qty = lines.sumOf { it.qty }
            val row = db.single(
                """select m.*, s.is_open as stall_open, s.name as stall_name from menu_items m
                   join stalls s on s.id = m.stall_id where m.id = ?""", itemId,
            ) { Triple(Catalog.item(it), it.bool("stall_open"), it.string("stall_name")) }
                ?: fail("An item in your tray was taken off the menu. Remove it and try again.")
            val (item, open, stallName) = row
            if (qty > 50) fail("That's a lot of ${item.name}. Order at most 50 at a time.")
            if (!open) fail("$stallName is closed right now.")
            if (vendorStall != null && item.stallId != vendorStall) fail("${item.name} belongs to another stall.")
            if (!item.available) fail("${item.name} just sold out.")
            if (item.stock != null) {
                if (item.stock < qty) fail("Only ${item.stock} left of ${item.name}.")
                db.update("update menu_items set stock = stock - ?, is_available = (stock - ?) > 0 where id = ?", qty, qty, itemId)
            }
        }

        // 2. The order itself.
        val code = newCode(db)
        val orderId = db.insert(
            """insert into orders (code, channel, customer_name, table_label, payment_method, payment_ref, created_at, paid_at, cashier_id)
               values (?, ?, ?, ?, ?, ?, ?, ?, ?)""",
            code, req.channel, req.name.trim().take(40), req.table?.trim()?.take(12)?.ifBlank { null },
            req.payment, ref, now, if (paid) now else null, cashier,
        )

        // 3. One ticket per stall, each with that stall's next number for today.
        val stallOf = db.query("select id, stall_id from menu_items where id in (${req.items.joinToString { "${it.itemId}" }})") {
            it.int("id") to it.int("stall_id")
        }.toMap()
        var total = 0
        req.items.groupBy { stallOf.getValue(it.itemId) }.toSortedMap().forEach { (stall, lines) ->
            val queueNo = db.int(
                "select coalesce(max(queue_no), 0) + 1 as n from tickets where stall_id = ? and created_at >= ?",
                stall, Clock.dayStart(now),
            )
            val ticket = db.insert(
                "insert into tickets (order_id, stall_id, queue_no, status, is_paid, created_at, queued_at) values (?, ?, ?, ?, ?, ?, ?)",
                orderId, stall, queueNo, if (paid) "new" else "hold", paid, now, now,
            )
            lines.forEach { l ->
                db.update(
                    """insert into ticket_items (ticket_id, item_id, name, unit_price_cents, qty, note)
                       select ?, id, name, price_cents, ?, ? from menu_items where id = ?""",
                    ticket, l.qty, l.note.trim().take(120), l.itemId,
                )
            }
            val sub = db.int("select sum(unit_price_cents * qty) as n from ticket_items where ticket_id = ?", ticket)
            db.update("update tickets set subtotal_cents = ? where id = ?", sub, ticket)
            total += sub
        }
        db.update("update orders set total_cents = ? where id = ?", total, orderId)

        if (req.channel == "counter" && req.payment == "cash") {
            val got = req.received ?: 0
            if (got < total) fail("The cash received is short by ${pesoText((total - got).toLong())}.")
            db.update("update orders set cash_received_cents = ? where id = ?", got, orderId)
            status(code)!!.copy(received = got, change = got - total)
        } else {
            status(code)!!
        }
    }

    /** Everything a customer needs to follow one order: one strip per stall. */
    fun status(code: String): OrderStatus? {
        val db = HubDb.db
        val now = Clock.now()
        return db.single("select * from orders where code = ?", code.trim().uppercase()) { o ->
            val created = o.long("created_at")
            OrderStatus(
                code = o.string("code"), name = o.string("customer_name"), table = o.stringOrNull("table_label"),
                payment = o.string("payment_method"), ref = o.stringOrNull("payment_ref"), total = o.int("total_cents"),
                placedAt = Clock.time(created), paidAt = o.longOrNull("paid_at")?.let(Clock::time), channel = o.string("channel"),
                received = o.intOrNull("cash_received_cents"),
                ageSec = ((now - created) / 1000).toInt(),
                expiresInSec = ((created + HOLD_MINUTES * 60_000L - now) / 1000).toInt().coerceAtLeast(0),
            ) to o.long("id")
        }?.let { (order, id) ->
            val tickets = tickets(db, id, now)
            order.copy(
                tickets = tickets,
                waiting = tickets.any { it.status == "hold" },
                released = tickets.any { it.status == "void" },
                change = order.received?.let { it - order.total },
            )
        }
    }

    private fun tickets(db: Database, orderId: Long, now: Long): List<TicketStatus> = db.query(
        """select t.*, s.name as stall, s.color, s.queue_prefix,
                  (select count(*) from tickets x where x.stall_id = t.stall_id and x.status in ('new', 'preparing')
                     and x.queued_at < t.queued_at and x.queued_at >= ?) as ahead
           from tickets t join stalls s on s.id = t.stall_id where t.order_id = ? order by s.sort""",
        Clock.dayStart(now), orderId,
    ) { t ->
        TicketStatus(
            t.long("id"), t.int("stall_id"), t.string("stall"), t.string("color"), label(t.string("queue_prefix"), t.int("queue_no")),
            t.string("status"), t.int("subtotal_cents"), t.bool("is_paid"), t.int("ahead"),
        )
    }.map { it.copy(items = lines(db, it.id)) }

    fun lines(db: Database, ticket: Long): List<Line> = db.query(
        "select * from ticket_items where ticket_id = ? order by id", ticket,
    ) { Line(it.string("name"), it.int("qty"), it.string("note"), it.intOrNull("item_id"), it.int("unit_price_cents")) }

    /** The pickup screen: what each food stall is preparing and what is ready. */
    fun board(): List<BoardStall> {
        val db = HubDb.db
        val today = Clock.dayStart()
        return db.query("select * from stalls where kind = 'food' order by sort") { s ->
            BoardStall(s.int("id"), s.string("name"), s.string("color"), s.bool("is_open")) to s.string("queue_prefix")
        }.map { (stall, prefix) ->
            fun numbers(where: String, order: String) = db.query(
                "select queue_no from tickets where stall_id = ? and created_at >= ? and $where order by $order",
                stall.stallId, today,
            ) { label(prefix, it.int("queue_no")) }
            stall.copy(
                preparing = numbers("status in ('new', 'preparing')", "queued_at"),
                ready = numbers("status = 'ready'", "ready_at desc"),
            )
        }
    }

    /** "K" + 14 -> "K-014" */
    fun label(prefix: String, n: Int) = prefix + "-" + n.toString().padStart(3, '0')

    // Codes people can read out or type: no 0/O, 1/I/L, 2/Z, 5/S, 8/B lookalikes.
    private const val ALPHABET = "ACDEFHJKMNPRTUVWXY34679"

    fun newCode(db: Database, prefix: String = "", table: String = "orders"): String {
        while (true) {
            val c = prefix + (1..4).map { ALPHABET[Random.nextInt(ALPHABET.length)] }.joinToString("")
            if (db.int("select count(*) as n from $table where code = ?", c) == 0) return c
        }
    }

    /** Puts a ticket's counted stock back; re-shows items that had sold out (not ones switched off by hand). */
    fun restock(db: Database, ticket: Long) {
        db.query("select item_id, qty from ticket_items where ticket_id = ? and item_id is not null", ticket) {
            it.int("item_id") to it.int("qty")
        }.forEach { (item, qty) ->
            db.update(
                "update menu_items set is_available = (is_available or stock = 0), stock = stock + ? where id = ? and stock is not null",
                qty, item,
            )
        }
    }

    /** Kiosk orders nobody paid for within 30 minutes are released, and their stock goes back. */
    fun expireHolds() {
        val cutoff = Clock.now() - HOLD_MINUTES * 60_000L
        val stale = HubDb.db.query("select id from tickets where status = 'hold' and created_at < ?", cutoff) { it.long("id") }
        if (stale.isEmpty()) return
        HubDb.write { db ->
            stale.forEach { id ->
                if (db.update("update tickets set status = 'void' where id = ? and status = 'hold'", id) > 0) restock(db, id)
            }
        }
    }
}
