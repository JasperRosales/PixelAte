package com.pixelate.data

import org.mindrot.jbcrypt.BCrypt

/**
 * What a new installation starts with: City Hub's four tenants, sample menus and the staff
 * accounts. Stall names are the hub's tenants; menus, prices and services are SAMPLES to
 * replace after the owner interviews. Runs on every launch but only fills what's missing.
 */
object Seed {
    /** Built-in accounts. Change each password from the hub office after the first sign-in. */
    val accounts = listOf(
        Account("kape", "Kape at Keso", "vendor", "kape-at-keso", "stall1234"),
        Account("trattoria", "Trattoria Pagi", "vendor", "trattoria-pagi", "stall1234"),
        Account("grilliant", "Grilliant Shawarma Station", "vendor", "grilliant", "stall1234"),
        Account("nailrina", "Nailrina Beauty Studio", "vendor", "nailrina", "stall1234"),
        Account("counter", "Cashier counter", "cashier", null, "counter1234"),
        Account("hubadmin", "Hub admin", "admin", null, "admin1234"),
    )

    data class Account(val username: String, val name: String, val role: String, val stall: String?, val password: String)

    private data class StallRow(
        val slug: String, val name: String, val kind: String, val tagline: String, val color: String,
        val prefix: String, val chairs: Int, val opens: String, val closes: String, val sort: Int,
    )

    private val stalls = listOf(
        StallRow("kape-at-keso", "Kape at Keso", "food", "Barako coffee and cheesy bakes", "#B7791F", "K", 1, "08:00", "21:00", 1),
        StallRow("trattoria-pagi", "Trattoria Pagi", "food", "Pasta and flatbreads", "#2370CD", "T", 1, "10:00", "21:00", 2),
        StallRow("grilliant", "Grilliant Shawarma Station", "food", "Shawarma off the spit", "#D64545", "G", 1, "10:00", "22:00", 3),
        StallRow("nailrina", "Nailrina Beauty Studio", "service", "Nails, spa and polish", "#1F8A70", "N", 2, "10:00", "20:00", 4),
    )

    // stall slug, name, description, category, price (pesos), stock, prep minutes, art
    private val menu = listOf(
        listOf("kape-at-keso", "Kapeng Barako", "Brewed Batangas barako, strong and smooth", "Coffee", 75, null, 4, "coffee"),
        listOf("kape-at-keso", "Iced Spanish Latte", "Espresso, milk and condensed milk over ice", "Coffee", 120, null, 5, "iced-latte"),
        listOf("kape-at-keso", "Calamansi Cooler", "Fresh calamansi, honey and soda", "Drinks", 70, null, 3, "calamansi"),
        listOf("kape-at-keso", "Cheese Pandesal (3)", "Warm pandesal with melted queso", "Bakes", 60, 24, 3, "pandesal"),
        listOf("kape-at-keso", "Keso de Bola Toast", "Thick toast, butter and Edam", "Bakes", 95, null, 6, "toast"),
        listOf("kape-at-keso", "Ube Cheese Roll", "Soft ube roll with cheese filling", "Bakes", 65, 12, 2, "ube-roll"),
        listOf("trattoria-pagi", "Classic Carbonara", "Creamy sauce, bacon and parmesan", "Pasta", 165, null, 12, "carbonara"),
        listOf("trattoria-pagi", "Spaghetti Bolognese", "Slow-cooked beef and tomato ragu", "Pasta", 150, null, 12, "bolognese"),
        listOf("trattoria-pagi", "Truffle Mushroom Pasta", "Mushrooms, cream and truffle oil", "Pasta", 185, 10, 14, "mushroom-pasta"),
        listOf("trattoria-pagi", "Margherita Flatbread", "Tomato, mozzarella and basil", "Flatbreads", 199, null, 15, "flatbread"),
        listOf("trattoria-pagi", "Garlic Bread", "Toasted with garlic butter", "Sides", 70, null, 6, "garlic-bread"),
        listOf("trattoria-pagi", "House Iced Tea", "Brewed and lightly sweet", "Drinks", 55, null, 2, "iced-tea"),
        listOf("grilliant", "Chicken Shawarma Wrap", "Garlic sauce, pickles and fries inside", "Wraps", 89, null, 7, "wrap"),
        listOf("grilliant", "Beef Overload Wrap", "Double beef with cheese sauce", "Wraps", 135, null, 8, "beef-wrap"),
        listOf("grilliant", "Shawarma Rice Bowl", "Java rice, chicken shawarma and veggies", "Bowls", 119, null, 8, "rice-bowl"),
        listOf("grilliant", "Shawarma Fries", "Fries topped with beef and garlic sauce", "Sides", 99, null, 6, "fries"),
        listOf("grilliant", "Extra Garlic Sauce", "Our house white sauce", "Sides", 20, null, 1, "sauce"),
        listOf("grilliant", "Cucumber Mint Cooler", "Cold, fresh and not too sweet", "Drinks", 55, null, 2, "mint-cooler"),
    )

    // stall slug, name, description, minutes, price (pesos), art
    private val services = listOf(
        listOf("nailrina", "Classic Manicure", "Shape, cuticle care and regular polish", 45, 150, "polish"),
        listOf("nailrina", "Classic Pedicure", "Soak, scrub, shape and regular polish", 60, 200, "pedicure"),
        listOf("nailrina", "Gel Polish", "Long-lasting gel colour, hands", 60, 450, "gel-polish"),
        listOf("nailrina", "Nail Art Set", "Gel base with hand-painted designs", 90, 550, "nail-art"),
        listOf("nailrina", "Foot Spa", "Soak, scrub, massage and mask", 45, 300, "spa"),
    )

    fun ensure(db: Database) = db.transaction {
        stalls.forEach { s ->
            db.update(
                """insert into stalls (slug, name, kind, tagline, color, queue_prefix, chairs, opens_at, closes_at, sort)
                   values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) on conflict (slug) do nothing""",
                s.slug, s.name, s.kind, s.tagline, s.color, s.prefix, s.chairs, s.opens, s.closes, s.sort,
            )
        }
        val ids = db.query("select id, slug from stalls") { it.string("slug") to it.int("id") }.toMap()
        // A stall's list is only filled while it is still empty, so vendor edits are never overwritten.
        menu.groupBy { it[0] as String }.forEach { (slug, rows) ->
            val stall = ids[slug] ?: return@forEach
            if (db.int("select count(*) as n from menu_items where stall_id = ?", stall) > 0) return@forEach
            rows.forEachIndexed { i, r ->
                db.update(
                    """insert into menu_items (stall_id, name, description, category, price_cents, stock, prep_minutes, sort, art)
                       values (?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                    stall, r[1], r[2], r[3], (r[4] as Int) * 100, r[5], r[6], i + 1, r[7],
                )
            }
        }
        services.groupBy { it[0] as String }.forEach { (slug, rows) ->
            val stall = ids[slug] ?: return@forEach
            if (db.int("select count(*) as n from services where stall_id = ?", stall) > 0) return@forEach
            rows.forEachIndexed { i, r ->
                db.update(
                    "insert into services (stall_id, name, description, duration_minutes, price_cents, sort, art) values (?, ?, ?, ?, ?, ?, ?)",
                    stall, r[1], r[2], r[3], (r[4] as Int) * 100, i + 1, r[5],
                )
            }
        }
        accounts.forEach { a ->
            if (db.int("select count(*) as n from staff where username = ?", a.username) > 0) return@forEach
            db.update(
                "insert into staff (stall_id, username, display_name, role, password_hash) values (?, ?, ?, ?, ?)",
                a.stall?.let { ids[it] }, a.username, a.name, a.role, BCrypt.hashpw(a.password, BCrypt.gensalt(10)),
            )
        }
    }
}
