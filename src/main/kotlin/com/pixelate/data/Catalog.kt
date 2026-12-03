package com.pixelate.data

import java.time.LocalTime

/** What every screen reads: stalls, menus, services and item photos. */
object Catalog {
    fun stalls(): List<Stall> = HubDb.db.query("select * from stalls order by sort") {
        Stall(
            it.int("id"), it.string("slug"), it.string("name"), it.string("kind"), it.string("tagline"), it.string("color"),
            it.string("queue_prefix"), it.bool("is_open"),
            Clock.time(LocalTime.parse(it.string("opens_at"))) + " to " + Clock.time(LocalTime.parse(it.string("closes_at"))),
        )
    }

    fun menu(): List<MenuItem> = HubDb.db.query("select * from menu_items order by stall_id, sort, id") { item(it) }

    fun item(r: Row) = MenuItem(
        r.int("id"), r.int("stall_id"), r.string("name"), r.string("description"), r.string("category"),
        r.int("price_cents"), r.intOrNull("stock"), r.bool("is_available"), r.int("prep_minutes"),
        r.stringOrNull("art"), r.int("photo_rev"),
    )

    fun services(): List<Service> = HubDb.db.query("select * from services order by stall_id, sort, id") {
        Service(
            it.int("id"), it.int("stall_id"), it.string("name"), it.string("description"), it.int("duration_minutes"),
            it.int("price_cents"), it.bool("is_available"), it.stringOrNull("art"),
        )
    }

    fun photo(itemId: Int): ByteArray? = HubDb.db.single("select jpeg from item_photos where item_id = ?", itemId) { it.bytes("jpeg") }
}
