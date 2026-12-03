package com.pixelate.data

/** A vendor's station: the live queue, the stall's own menu and open/closed. */
object Stations {
    /** Active tickets plus ones picked up in the last 20 minutes, and today's totals. */
    fun queue(token: String): VendorQueue {
        val stall = Auth.require(token, "vendor").stallId!!
        val db = HubDb.db
        val now = Clock.now()
        val prefix = db.single("select queue_prefix from stalls where id = ?", stall) { it.string("queue_prefix") }!!
        val tickets = db.query(
            """select t.*, o.customer_name, o.table_label, o.channel, o.payment_method, o.payment_ref
               from tickets t join orders o on o.id = t.order_id
               where t.stall_id = ? and t.created_at >= ?
                 and (t.status in ('new', 'preparing', 'ready') or (t.status = 'served' and t.served_at > ?))
               order by t.queued_at""",
            stall, now - 18 * 3_600_000L, now - 20 * 60_000L,
        ) { t ->
            VendorTicket(
                t.long("id"), Orders.label(prefix, t.int("queue_no")), t.string("status"), t.string("customer_name"),
                t.stringOrNull("table_label"), t.string("channel"), t.string("payment_method"), t.stringOrNull("payment_ref"),
                t.bool("is_paid"), t.int("subtotal_cents"), ((now - t.long("queued_at")) / 1000).toInt(),
            )
        }.map { t ->
            val prep = db.int(
                "select coalesce(max(m.prep_minutes), 10) as n from ticket_items i join menu_items m on m.id = i.item_id where i.ticket_id = ?", t.id,
            )
            t.copy(prepMinutes = prep, items = Orders.lines(db, t.id))
        }
        val today = db.single(
            """select sum(status = 'served') as served,
                      coalesce(sum(case when status not in ('cancelled', 'hold', 'void') then subtotal_cents end), 0) as sales,
                      coalesce(sum(case when status not in ('cancelled', 'hold', 'void') and not is_paid then subtotal_cents end), 0) as unpaid,
                      sum(status = 'hold') as at_counter
               from tickets where stall_id = ? and created_at >= ?""",
            stall, Clock.dayStart(now),
        ) { VendorToday(it.int("served"), it.long("sales"), it.long("unpaid"), it.int("at_counter")) } ?: VendorToday()
        val open = db.single("select is_open from stalls where id = ?", stall) { it.bool("is_open") } ?: true
        return VendorQueue(open, tickets, today)
    }

    /** Moves a ticket along: start, ready, serve, back (undo one step), cancel, paid, unpaid. */
    fun setTicket(token: String, ticket: Long, action: String) {
        val stall = Auth.require(token, "vendor").stallId!!
        HubDb.write { db ->
            val status = db.single("select status from tickets where id = ? and stall_id = ?", ticket, stall) { it.string("status") }
            if (status == null || status == "hold" || status == "void") fail("That ticket isn't in your queue.")
            val now = Clock.now()
            fun set(sql: String, vararg args: Any?) = db.update("update tickets set $sql where id = ?", *args, ticket)
            when {
                action == "start" && status == "new" -> set("status = 'preparing', started_at = ?", now)
                action == "ready" && status in setOf("new", "preparing") ->
                    set("status = 'ready', started_at = coalesce(started_at, ?), ready_at = ?", now, now)
                action == "serve" && status == "ready" -> set("status = 'served', served_at = ?", now)
                action == "back" && status == "preparing" -> set("status = 'new', started_at = null")
                action == "back" && status == "ready" -> set("status = 'preparing', ready_at = null")
                action == "back" && status == "served" -> set("status = 'ready', served_at = null")
                action == "cancel" && status in setOf("new", "preparing", "ready") -> {
                    set("status = 'cancelled'")
                    Orders.restock(db, ticket)
                }
                action == "paid" -> set("is_paid = 1")
                action == "unpaid" -> set("is_paid = 0")
                else -> fail("That ticket is already $status. Refresh to see the latest.")
            }
        }
    }

    /** Adds ([item] null) or edits one of the stall's menu items. */
    fun saveItem(
        token: String, item: MenuItem?, name: String, description: String, category: String, priceCents: Int,
        stock: Int?, available: Boolean, prepMinutes: Int, art: String?,
    ): Int {
        val stall = Auth.require(token, "vendor").stallId!!
        if (name.isBlank()) fail("Give the item a name.")
        if (priceCents < 0) fail("Enter a price of 0 or more.")
        if (stock != null && stock < 0) fail("Stock can't be negative.")
        val on = available && (stock == null || stock > 0)
        return HubDb.write { db ->
            if (item == null) {
                db.insert(
                    """insert into menu_items (stall_id, name, description, category, price_cents, stock, is_available, prep_minutes, sort, art)
                       values (?, ?, ?, ?, ?, ?, ?, ?, (select coalesce(max(sort), 0) + 1 from menu_items where stall_id = ?), ?)""",
                    stall, name.trim(), description.trim(), category.trim().ifBlank { "Mains" }, priceCents, stock, on,
                    prepMinutes.coerceAtLeast(1), stall, art,
                ).toInt()
            } else {
                val n = db.update(
                    """update menu_items set name = ?, description = ?, category = ?, price_cents = ?, stock = ?,
                         is_available = ?, prep_minutes = ?, art = ? where id = ? and stall_id = ?""",
                    name.trim(), description.trim(), category.trim().ifBlank { "Mains" }, priceCents, stock, on,
                    prepMinutes.coerceAtLeast(1), art, item.id, stall,
                )
                if (n == 0) fail("That item isn't on your menu.")
                item.id
            }
        }
    }

    fun deleteItem(token: String, item: Int) {
        val stall = Auth.require(token, "vendor").stallId!!
        HubDb.write { it.update("delete from menu_items where id = ? and stall_id = ?", item, stall) }
    }

    fun setOpen(token: String, open: Boolean) {
        val stall = Auth.require(token, "vendor").stallId!!
        HubDb.write { it.update("update stalls set is_open = ? where id = ?", open, stall) }
    }

    /** Sets or removes ([jpeg] null) the photo of one of the stall's items. */
    fun setPhoto(token: String, item: Int, jpeg: ByteArray?) {
        val stall = Auth.require(token, "vendor").stallId!!
        HubDb.write { db ->
            if (db.int("select count(*) as n from menu_items where id = ? and stall_id = ?", item, stall) == 0) {
                fail("That item isn't on your menu.")
            }
            if (jpeg == null) db.update("delete from item_photos where item_id = ?", item)
            else {
                if (jpeg.size > 600_000) fail("That photo is too large even after shrinking. Try another one.")
                db.update(
                    "insert into item_photos (item_id, jpeg, updated_at) values (?, ?, ?) on conflict (item_id) do update set jpeg = excluded.jpeg, updated_at = excluded.updated_at",
                    item, jpeg, Clock.now(),
                )
            }
            db.update("update menu_items set photo_rev = photo_rev + 1 where id = ?", item)
        }
    }
}
