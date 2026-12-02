package com.pixelate.tools

import com.pixelate.data.DbUrl
import java.io.File
import java.security.SecureRandom
import java.sql.Connection
import java.sql.DriverManager

/*
 * Sets up the Neon database. Runs with the OWNER connection string from .env;
 * the app itself only ever gets the restricted pixelate_app role.
 *
 *   ./gradlew dbMigrate   tables (once each), functions + grants (every time), app role
 *   ./gradlew dbSeed      stalls, sample menus, staff accounts (logins go to staff-logins.local.txt)
 *   ./gradlew dbSample    60 days of sample orders; -Pclear removes them
 */

private const val APP_ROLE = "pixelate_app"
private val envFile = File(".env")
private val random = SecureRandom()

fun main(args: Array<String>) {
    val env = readEnv()
    val ownerRaw = System.getenv("OWNER_DATABASE_URL") ?: env["OWNER_DATABASE_URL"]
        ?: error("Put OWNER_DATABASE_URL=postgresql://... (the Neon owner connection string) in .env first.")
    val owner = DbUrl.parse(ownerRaw)
    DriverManager.getConnection(owner.jdbc("&preferQueryMode=simple"), owner.user, owner.password).use { c ->
        when (args.firstOrNull()) {
            "migrate" -> migrate(c, owner, env)
            "seed" -> seed(c)
            "sample" -> sample(c, clear = args.getOrNull(1) == "clear")
            else -> error("Use migrate, seed or sample.")
        }
    }
}

private fun migrate(c: Connection, owner: DbUrl, env: Map<String, String>) {
    c.createStatement().use {
        it.execute("create table if not exists schema_migrations (name text primary key, applied_at timestamptz not null default now())")
    }
    val applied = c.createStatement().use { st ->
        st.executeQuery("select name from schema_migrations").use { rs -> buildSet { while (rs.next()) add(rs.getString(1)) } }
    }
    sqlFiles("db/migrations").filter { it.name !in applied }.forEach { f ->
        inTransaction(c) {
            c.createStatement().use { it.execute(f.readText()) }
            c.prepareStatement("insert into schema_migrations (name) values (?)").use { it.setString(1, f.name); it.executeUpdate() }
        }
        println("applied ${f.name}")
    }

    // The app's own role: login only, no table rights beyond 90_grants.sql.
    val password = env["APP_DB_PASSWORD"] ?: List(32) { ALPHANUM[random.nextInt(ALPHANUM.length)] }.joinToString("")
    val exists = c.createStatement().use { st ->
        st.executeQuery("select 1 from pg_roles where rolname = '$APP_ROLE'").use { it.next() }
    }
    c.createStatement().use {
        it.execute("${if (exists) "alter" else "create"} role $APP_ROLE with login password '$password'")
    }
    sqlFiles("db/functions").forEach { f ->
        inTransaction(c) { c.createStatement().use { it.execute(f.readText()) } }
        println("loaded ${f.name}")
    }

    val appUrl = owner.withLogin(APP_ROLE, password).pooled().asUri()
    writeEnv(mapOf("APP_DB_PASSWORD" to password, "PIXELATE_DATABASE_URL" to appUrl))
    println("\nThe app's connection string (role $APP_ROLE) is saved in .env as PIXELATE_DATABASE_URL.")
    println("Add the same value as the PIXELATE_DATABASE_URL secret on GitHub so release builds can connect.")
}

private fun seed(c: Connection) {
    inTransaction(c) { c.createStatement().use { it.execute(File("db/seed/10_hub.sql").readText()) } }
    println("stalls and sample menus are in")

    val accounts = mutableListOf<Pair<String, String>>()
    fun ensure(username: String, display: String, role: String, stallId: Int?, password: String) {
        val has = c.prepareStatement("select 1 from staff where username = ?").use { st ->
            st.setString(1, username); st.executeQuery().use { it.next() }
        }
        if (has) return
        c.prepareStatement(
            "insert into staff (stall_id, username, display_name, role, password_hash) values (?, ?, ?, ?, crypt(?, gen_salt('bf')))"
        ).use { st ->
            if (stallId == null) st.setNull(1, java.sql.Types.INTEGER) else st.setInt(1, stallId)
            st.setString(2, username); st.setString(3, display); st.setString(4, role); st.setString(5, password)
            st.executeUpdate()
        }
        accounts += username to password
    }
    c.createStatement().use { st ->
        st.executeQuery("select id, slug, name from stalls order by sort").use { rs ->
            while (rs.next()) {
                val word = rs.getString("slug").substringBefore('-')
                ensure(word, rs.getString("name"), "vendor", rs.getInt("id"), "$word-${digits(6)}")
            }
        }
    }
    ensure("hubadmin", "Hub admin", "admin", null, "hub-${List(10) { ALPHANUM[random.nextInt(ALPHANUM.length)] }.joinToString("")}")

    if (accounts.isEmpty()) {
        println("staff accounts already exist; nothing new to write")
        return
    }
    val out = File("staff-logins.local.txt")
    out.appendText(accounts.joinToString("\n", postfix = "\n") { (u, p) -> "$u\t$p" })
    println("created ${accounts.size} staff accounts; their passwords are in ${out.name} (keep it private)")
}

private fun sample(c: Connection, clear: Boolean) {
    inTransaction(c) {
        c.createStatement().use { st ->
            if (clear) {
                st.execute("delete from orders where is_sample; delete from bookings where is_sample;")
            } else {
                st.execute(File("db/seed/sample_history.sql").readText())
            }
        }
    }
    val (orders, bookings) = c.createStatement().use { st ->
        st.executeQuery("select (select count(*) from orders where is_sample), (select count(*) from bookings where is_sample)")
            .use { it.next(); it.getInt(1) to it.getInt(2) }
    }
    println(if (clear) "sample data removed" else "sample data loaded: $orders orders, $bookings bookings")
}

private fun inTransaction(c: Connection, block: () -> Unit) {
    c.autoCommit = false
    try { block(); c.commit() } catch (e: Exception) { c.rollback(); throw e } finally { c.autoCommit = true }
}

private fun sqlFiles(dir: String) =
    File(dir).listFiles { f -> f.extension == "sql" }.orEmpty().sortedBy { it.name }

private fun readEnv(): Map<String, String> = if (!envFile.exists()) emptyMap() else
    envFile.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") && '=' in it }
        .associate { it.substringBefore('=').trim() to it.substringAfter('=').trim().removeSurrounding("\"") }

private fun writeEnv(values: Map<String, String>) {
    val lines = if (envFile.exists()) envFile.readLines().toMutableList() else mutableListOf()
    values.forEach { (k, v) ->
        val i = lines.indexOfFirst { it.substringBefore('=').trim() == k }
        if (i >= 0) lines[i] = "$k=$v" else lines += "$k=$v"
    }
    envFile.writeText(lines.joinToString("\n", postfix = "\n"))
}

private fun digits(n: Int) = List(n) { random.nextInt(10) }.joinToString("")

private const val ALPHANUM = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
