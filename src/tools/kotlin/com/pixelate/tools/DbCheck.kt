package com.pixelate.tools

import com.pixelate.data.DbUrl
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import kotlinx.serialization.json.*

/*
 * End-to-end check of the database rules, run as the app's own restricted role:
 *   ./gradlew dbCheck
 * Places a two-stall order, walks it through a vendor queue, books a slot, reads
 * the admin report, and confirms the role can't touch tables directly.
 * Everything it creates is deleted afterwards with the owner role.
 */
fun main() {
    val env = File(".env").readLines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
    val logins = File("staff-logins.local.txt").readLines().filter { '\t' in it }
        .associate { it.substringBefore('\t') to it.substringAfter('\t') }
    val app = DbUrl.parse(env.getValue("PIXELATE_DATABASE_URL"))
    val owner = DbUrl.parse(env.getValue("OWNER_DATABASE_URL"))
    var failures = 0
    fun check(name: String, ok: Boolean, detail: Any? = null) {
        println((if (ok) "  ok   " else "  FAIL ") + name + (detail?.let { "  ($it)" } ?: ""))
        if (!ok) failures++
    }
    val created = mutableListOf<String>()

    DriverManager.getConnection(app.jdbc(), app.user, app.password).use { c ->
        val items = c.rows("select m.id, s.slug from menu_items m join stalls s on s.id = m.stall_id where m.is_available order by m.id")
        val kape = items.first { it[1] == "kape-at-keso" }[0]
        val gril = items.first { it[1] == "grilliant" }[0]
        val order = c.json("select hub_place_order(?::jsonb)",
            """{"channel":"kiosk","name":"Check","table":"T99","payment":"cash","items":[{"itemId":$kape,"qty":2},{"itemId":$gril,"qty":1,"note":"no onions"}]}""")
        val code = order.str("code")
        created += code
        val tickets = order["tickets"]!!.jsonArray.map { it.jsonObject }
        check("order split into two stall tickets", tickets.size == 2, tickets.joinToString { it.str("number") })
        val grilTicket = tickets.first { it.str("stall").startsWith("Grilliant") }.str("id")
        val kapeTicket = tickets.first { it.str("stall").startsWith("Kape") }.str("id")

        val bad = runCatching { c.json("select hub_place_order(?::jsonb)", """{"channel":"kiosk","payment":"gcash","items":[{"itemId":$kape,"qty":1}]}""") }
        check("GCash without a reference is refused", bad.exceptionOrNull()?.message?.contains("reference") == true)

        check("wrong password is refused", "error" in c.json("select hub_login('grilliant', 'nope')"))
        val token = c.json("select hub_login('grilliant', ?)", logins.getValue("grilliant")).str("token")
        val queue = c.json("select vendor_queue(?::uuid)", token)["tickets"]!!.jsonArray.map { it.jsonObject }
        check("vendor sees the new ticket", queue.any { it.str("id") == grilTicket })
        c.one("select vendor_set_ticket(?::uuid, ?::bigint, 'start')", token, grilTicket)
        c.one("select vendor_set_ticket(?::uuid, ?::bigint, 'ready')", token, grilTicket)
        val status = c.json("select hub_order_status(?)", code)["tickets"]!!.jsonArray.map { it.jsonObject }
        check("customer sees Ready", status.first { it.str("id") == grilTicket }.str("status") == "ready")
        val board = Json.parseToJsonElement(c.one("select hub_board()")!!).jsonArray.map { it.jsonObject }
        val number = status.first { it.str("id") == grilTicket }.str("number")
        check("pickup screen lists it", board.any { s -> s["ready"]!!.jsonArray.any { it.jsonPrimitive.content == number } }, number)
        val other = runCatching { c.one("select vendor_set_ticket(?::uuid, ?::bigint, 'start')", token, kapeTicket) }
        check("vendor can't move another stall's ticket", other.exceptionOrNull()?.message?.contains("isn't in your queue") == true)

        val service = c.rows("select id from services order by id").first()[0]
        val slots = Json.parseToJsonElement(c.one("select hub_slots(?::int, (now() at time zone 'Asia/Manila')::date + 1)", service)!!).jsonArray
        val start = slots.map { it.jsonObject }.firstOrNull { it["free"]!!.jsonPrimitive.boolean }?.str("start")
        check("tomorrow has free slots", start != null, "${slots.size} slots")
        val booking = c.json("select hub_book(?::jsonb)", """{"serviceId":$service,"start":"$start","name":"Check","phone":"09170000000"}""")
        created += booking.str("code")
        check("booking confirmed", booking.str("status") == "booked", "${booking.str("day")} ${booking.str("time")}")

        val adminToken = c.json("select hub_login('hubadmin', ?)", logins.getValue("hubadmin")).str("token")
        val report = c.json("select admin_report(?::uuid, (now() at time zone 'Asia/Manila')::date - 6, (now() at time zone 'Asia/Manila')::date)", adminToken)
        val gross = report["kpis"]!!.jsonObject.str("gross").toLong()
        check("admin report has sales", gross > 0, "PHP ${gross / 100} over 7 days")
        val vendorReport = runCatching { c.json("select admin_report(?::uuid, current_date, current_date)", token) }
        check("vendors can't open the admin report", vendorReport.isFailure)

        val direct = runCatching { c.one("select count(*) from orders") }
        check("app role can't read orders directly", direct.exceptionOrNull() is SQLException)
        val write = runCatching { c.one("update menu_items set price_cents = 0 where id = ?::int", kape) }
        check("app role can't write tables directly", write.exceptionOrNull() is SQLException)
        c.one("select hub_logout(?::uuid)", token)
        c.one("select hub_logout(?::uuid)", adminToken)
    }

    DriverManager.getConnection(owner.jdbc(), owner.user, owner.password).use { c ->
        // Also sweeps up anything left by an earlier run that stopped halfway.
        c.one("delete from orders where customer_name = 'Check' and table_label = 'T99'")
        c.one("delete from bookings where customer_name = 'Check' and phone = '09170000000'")
        created.forEach { code ->
            c.one("with o as (delete from orders where code = ? returning 1), b as (delete from bookings where code = ? returning 1) select 1", code, code)
        }
    }
    println(if (failures == 0) "\nAll checks passed." else "\n$failures check(s) failed.")
    if (failures > 0) kotlin.system.exitProcess(1)
}

private fun Connection.one(sql: String, vararg args: Any?): String? = prepareStatement(sql).use { st ->
    args.forEachIndexed { i, a -> st.setObject(i + 1, a?.toString()) }
    if (!st.execute()) return null
    st.resultSet.use { rs -> if (rs.next()) rs.getString(1) else null }
}

private fun Connection.json(sql: String, vararg args: Any?): JsonObject =
    Json.parseToJsonElement(one(sql, *args) ?: "null").jsonObject

private fun JsonObject.str(key: String): String = this[key]!!.jsonPrimitive.content

private fun Connection.rows(sql: String): List<List<String>> = prepareStatement(sql).use { st ->
    st.executeQuery().use { rs -> buildList { while (rs.next()) add((1..rs.metaData.columnCount).map { rs.getString(it) }) } }
}
