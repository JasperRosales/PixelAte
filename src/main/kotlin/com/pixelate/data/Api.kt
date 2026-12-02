package com.pixelate.data

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate

/** What a customer (or the kiosk) can do. */
object HubApi {
    suspend fun stalls(): List<Stall> = Db.rows(
        """select id, slug, name, kind, tagline, color, queue_prefix, is_open,
                  to_char(opens_at, 'FMHH12:MI AM') || ' to ' || to_char(closes_at, 'FMHH12:MI AM')
           from stalls order by sort"""
    ) { Stall(it.getInt(1), it.getString(2), it.getString(3), it.getString(4), it.getString(5), it.getString(6), it.getString(7), it.getBoolean(8), it.getString(9)) }

    suspend fun menu(): List<MenuItem> = Db.rows(
        """select id, stall_id, name, description, category, price_cents, stock, is_available, prep_minutes
           from menu_items order by stall_id, sort, id"""
    ) {
        MenuItem(it.getInt(1), it.getInt(2), it.getString(3), it.getString(4), it.getString(5), it.getInt(6),
            it.getObject(7)?.let { s -> (s as Number).toInt() }, it.getBoolean(8), it.getInt(9))
    }

    suspend fun services(): List<Service> = Db.rows(
        "select id, stall_id, name, description, duration_minutes, price_cents, is_available from services order by stall_id, sort, id"
    ) { Service(it.getInt(1), it.getInt(2), it.getString(3), it.getString(4), it.getInt(5), it.getInt(6), it.getBoolean(7)) }

    data class CartLine(val itemId: Int, val qty: Int, val note: String = "")

    suspend fun placeOrder(
        lines: List<CartLine>, name: String, table: String?, payment: String, ref: String?,
        channel: String = "kiosk", token: String? = null,
    ): OrderStatus {
        val body = buildJsonObject {
            put("channel", channel)
            token?.let { put("token", it) }
            put("name", name)
            table?.let { put("table", it) }
            put("payment", payment)
            ref?.let { put("ref", it) }
            put("items", buildJsonArray {
                lines.forEach { l -> add(buildJsonObject { put("itemId", l.itemId); put("qty", l.qty); put("note", l.note) }) }
            })
        }
        return Db.decode("select hub_place_order(?::jsonb)", body.toString())
    }

    suspend fun orderStatus(code: String): OrderStatus? =
        Db.call("select hub_order_status(?)", code)?.let { Db.json.decodeFromString(it) }

    suspend fun board(): List<BoardStall> = Db.decode("select hub_board()")

    suspend fun slots(serviceId: Int, day: LocalDate): List<Slot> =
        Db.decode("select hub_slots(?::int, ?::date)", serviceId, day)

    suspend fun book(serviceId: Int, start: String, name: String, phone: String, token: String? = null): Booking {
        val body = buildJsonObject {
            put("serviceId", serviceId); put("start", start); put("name", name); put("phone", phone)
            token?.let { put("token", it) }
        }
        return Db.decode("select hub_book(?::jsonb)", body.toString())
    }

    suspend fun login(username: String, password: String): Session {
        val s: Session = Db.decode("select hub_login(?, ?)", username, password)
        s.error?.let { throw HubException(it) }
        return s
    }

    suspend fun logout(token: String) { runCatching { Db.call("select hub_logout(?::uuid)", token) } }
}

/** A signed-in vendor's station. Every call carries the session token. */
class VendorApi(private val token: String) {
    suspend fun queue(): VendorQueue = Db.decode("select vendor_queue(?::uuid)", token)

    suspend fun ticket(id: Long, action: String) { Db.call("select vendor_set_ticket(?::uuid, ?::bigint, ?)", token, id, action) }

    suspend fun setOpen(open: Boolean) { Db.call("select vendor_set_open(?::uuid, ?::boolean)", token, open) }

    suspend fun saveItem(item: MenuItem?, name: String, description: String, category: String, priceCents: Int,
                         stock: Int?, available: Boolean, prepMinutes: Int): Int {
        val body = buildJsonObject {
            item?.let { put("id", it.id) }
            put("name", name); put("description", description); put("category", category)
            put("price", priceCents); put("stock", stock?.let { JsonPrimitive(it) } ?: JsonPrimitive(""))
            put("available", available); put("prepMinutes", prepMinutes)
        }
        return Db.call("select vendor_save_item(?::uuid, ?::jsonb)", token, body.toString())!!.toInt()
    }

    suspend fun deleteItem(id: Int) { Db.call("select vendor_delete_item(?::uuid, ?::int)", token, id) }

    suspend fun bookings(day: LocalDate): VendorBookings = Db.decode("select vendor_bookings(?::uuid, ?::date)", token, day)

    suspend fun setBooking(id: Long, status: String) { Db.call("select vendor_set_booking(?::uuid, ?::bigint, ?)", token, id, status) }

    suspend fun saveService(s: Service, available: Boolean, priceCents: Int = s.priceCents) {
        val body = buildJsonObject {
            put("id", s.id); put("name", s.name); put("description", s.description)
            put("minutes", s.minutes); put("price", priceCents); put("available", available)
        }
        Db.call("select vendor_save_service(?::uuid, ?::jsonb)", token, body.toString())
    }

    suspend fun walkIn(serviceId: Int, name: String) = HubApi.book(serviceId, "now", name, "", token)

    suspend fun ring(lines: List<HubApi.CartLine>, name: String, payment: String, ref: String?) =
        HubApi.placeOrder(lines, name, null, payment, ref, channel = "pos", token = token)
}

/** The hub admin's office. */
class AdminApi(private val token: String) {
    suspend fun report(from: LocalDate, to: LocalDate): Report = Db.decode("select admin_report(?::uuid, ?::date, ?::date)", token, from, to)

    suspend fun stalls(): List<AdminStall> = Db.decode("select admin_stalls(?::uuid)", token)

    suspend fun setStallOpen(id: Int, open: Boolean) { Db.call("select admin_set_stall_open(?::uuid, ?::int, ?::boolean)", token, id, open) }

    suspend fun resetPassword(staffId: Int, password: String) {
        Db.call("select admin_reset_password(?::uuid, ?::int, ?)", token, staffId, password)
    }
}
