package com.pixelate.data

/**
 * The cashier counter, the way a fast-food counter works: kiosk orders wait here until the
 * customer pays, and only then reach the stalls. The cashier can also ring up an order for any
 * stall (channel "counter", see [Orders.place]).
 */
object Counter {
    /** Kiosk orders waiting to be paid, oldest first, plus what the counter took today. */
    fun pending(token: String): CounterQueue {
        Auth.require(token, "cashier")
        Orders.expireHolds()
        val db = HubDb.db
        val waiting = db.query(
            """select distinct o.code from orders o join tickets t on t.order_id = o.id
               where t.status = 'hold' order by o.created_at""",
        ) { it.string("code") }.mapNotNull { Orders.status(it) }
        val today = db.single(
            """select count(*) as n,
                      coalesce(sum(case when payment_method = 'cash' then total_cents end), 0) as cash,
                      coalesce(sum(case when payment_method = 'gcash' then total_cents end), 0) as gcash
               from orders where cashier_id is not null and paid_at >= ?""",
            Clock.dayStart(),
        ) { CounterToday(it.int("n"), it.long("cash"), it.long("gcash")) } ?: CounterToday()
        return CounterQueue(waiting, today)
    }

    /**
     * Takes payment for a waiting kiosk order and sends it to the stalls. The customer may switch
     * method at the counter, so [payment] overrides what they picked at the kiosk.
     */
    fun settle(token: String, code: String, payment: String, received: Int?, ref: String?): OrderStatus {
        val who = Auth.require(token, "cashier")
        if (payment !in setOf("cash", "gcash")) fail("Choose cash or GCash.")
        val order = HubDb.write { db ->
            val c = code.trim().uppercase()
            val id = db.single("select id from orders where code = ?", c) { it.long("id") } ?: fail("No order has the code $c.")
            val due = db.int("select coalesce(sum(subtotal_cents), 0) as n from tickets where order_id = ? and status = 'hold'", id)
            if (due == 0) {
                if (db.int("select count(*) as n from tickets where order_id = ? and status = 'void'", id) > 0) {
                    fail("Order $c wasn't paid within ${Orders.HOLD_MINUTES} minutes, so it was released. Place it again.")
                }
                fail("Order $c is already paid.")
            }
            val oldRef = db.single("select payment_ref from orders where id = ?", id) { it.stringOrNull("payment_ref") }
            val gcashRef = ref?.trim()?.take(40)?.ifBlank { null } ?: oldRef
            if (payment == "cash" && (received ?: 0) < due) fail("The cash received is short by ${pesoText((due - (received ?: 0)).toLong())}.")
            if (payment == "gcash" && gcashRef == null) fail("Enter the GCash reference number from the customer's receipt.")
            val now = Clock.now()
            db.update("update tickets set status = 'new', is_paid = 1, queued_at = ? where order_id = ? and status = 'hold'", now, id)
            db.update(
                """update orders set paid_at = ?, cashier_id = ?, payment_method = ?, payment_ref = ?, cash_received_cents = ?
                   where id = ?""",
                now, who.staffId, payment, if (payment == "gcash") gcashRef else null, if (payment == "cash") received else null, id,
            )
            c
        }
        return Orders.status(order)!!
    }

    /** Releases a waiting kiosk order the customer won't pay for. Its stock goes back on the menu. */
    fun void(token: String, code: String) {
        Auth.require(token, "cashier")
        HubDb.write { db ->
            val c = code.trim().uppercase()
            val held = db.query(
                "select t.id from tickets t join orders o on o.id = t.order_id where o.code = ? and t.status = 'hold'", c,
            ) { it.long("id") }
            if (held.isEmpty()) fail("Order $c isn't waiting for payment.")
            held.forEach { db.update("update tickets set status = 'void' where id = ?", it); Orders.restock(db, it) }
        }
    }
}
