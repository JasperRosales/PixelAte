package com.pixelate.data

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.postgresql.util.PSQLException
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import java.sql.SQLException

/** A message that can be shown to the person as is. */
class HubException(message: String, val sessionEnded: Boolean = false) : Exception(message)

/**
 * The Neon connection. The app signs in as the restricted pixelate_app role, so it
 * can read the menu and call the hub_/vendor_/admin_ functions, and nothing else.
 */
object Db {
    @Volatile private var pool: HikariDataSource? = null

    val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false }

    val isConnected get() = pool != null

    fun connect(raw: String) {
        val url = DbUrl.parse(raw)
        val cfg = HikariConfig().apply {
            jdbcUrl = url.jdbc()
            username = url.user
            password = url.password
            maximumPoolSize = 4
            minimumIdle = 0              // Neon suspends idle computes; don't hold connections open
            idleTimeout = 60_000
            maxLifetime = 300_000
            connectionTimeout = 20_000   // first query after a suspend wakes the compute
            poolName = "pixelate"
            isAutoCommit = true
        }
        pool?.close()
        pool = HikariDataSource(cfg)
    }

    /** Tries a connection string without keeping it. Returns null when it works, else what went wrong. */
    fun test(raw: String): String? = try {
        val url = DbUrl.parse(raw)
        DriverManager.setLoginTimeout(20)
        DriverManager.getConnection(url.jdbc(), url.user, url.password).use { c ->
            c.createStatement().use { st ->
                st.executeQuery("select count(*) from stalls").use { rs -> rs.next() }
            }
        }
        null
    } catch (e: IllegalArgumentException) {
        e.message
    } catch (e: SQLException) {
        when {
            e.sqlState == "28P01" -> "The password in that connection string was rejected."
            e.sqlState == "42P01" -> "Connected, but this database isn't set up yet. Run ./gradlew dbMigrate dbSeed first."
            e.sqlState?.startsWith("08") == true -> "Couldn't reach that database. Check the host name and your internet connection."
            else -> e.message ?: "Couldn't connect."
        }
    }

    suspend fun <T> use(block: (Connection) -> T): T = withContext(Dispatchers.IO) {
        val ds = pool ?: throw HubException("The app isn't connected to the hub database yet.")
        try {
            ds.connection.use(block)
        } catch (e: PSQLException) {
            throw explain(e)
        } catch (e: SQLException) {
            throw explain(e)
        }
    }

    /** Runs a query whose single column is jsonb (or void) and returns its text. */
    suspend fun call(sql: String, vararg args: Any?): String? = use { c ->
        c.prepareStatement(sql).use { st ->
            args.forEachIndexed { i, a -> st.setObject(i + 1, a?.toString()) }
            st.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
        }
    }

    suspend inline fun <reified T> decode(sql: String, vararg args: Any?): T {
        val text = call(sql, *args) ?: throw HubException("Nothing found.")
        return json.decodeFromString(text)
    }

    suspend fun <T> rows(sql: String, map: (ResultSet) -> T): List<T> = use { c ->
        c.prepareStatement(sql).use { st -> st.executeQuery().use { rs -> buildList { while (rs.next()) add(map(rs)) } } }
    }

    private fun explain(e: SQLException): HubException {
        val server = (e as? PSQLException)?.serverErrorMessage?.message
        return when {
            e.sqlState == "HUB01" -> HubException(server ?: "Your session has ended. Sign in again.", sessionEnded = true)
            e.sqlState == "P0001" -> HubException(server ?: "That didn't go through.")
            e.sqlState?.startsWith("08") == true || e.message?.contains("timed out", true) == true ->
                HubException("Can't reach the hub database. Check the internet connection, then try again.")
            else -> HubException("The database refused that (${e.sqlState ?: "error"}). ${server ?: e.message ?: ""}".trim())
        }
    }
}
