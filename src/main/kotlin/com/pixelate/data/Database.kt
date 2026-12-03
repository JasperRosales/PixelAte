package com.pixelate.data

import org.sqlite.SQLiteConfig
import java.io.File
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** A message that can be shown to the person as is. */
class HubException(message: String, val sessionEnded: Boolean = false) : Exception(message)

/** Stops the current action with a message for the person using the screen. */
fun fail(message: String, sessionEnded: Boolean = false): Nothing = throw HubException(message, sessionEnded)

/** A read-only view of the current result row. */
class Row(private val rs: ResultSet) {
    fun int(column: String): Int = rs.getInt(column)
    fun long(column: String): Long = rs.getLong(column)
    fun intOrNull(column: String): Int? = rs.getInt(column).takeUnless { rs.wasNull() }
    fun longOrNull(column: String): Long? = rs.getLong(column).takeUnless { rs.wasNull() }
    fun string(column: String): String = rs.getString(column) ?: ""
    fun stringOrNull(column: String): String? = rs.getString(column)
    fun bool(column: String): Boolean = rs.getInt(column) != 0
    fun bytes(column: String): ByteArray? = rs.getBytes(column)
}

/**
 * The hub's SQLite file. One connection for the whole app (every window shares it), with
 * calls serialised by a re-entrant lock so a transaction can call other queries on the same
 * thread. Transactions start IMMEDIATE, so a second PixelAte process on the same file waits
 * its turn instead of handing out the same queue number twice.
 */
class Database private constructor(url: String, memory: Boolean) : AutoCloseable {
    private val connection: Connection = SQLiteConfig().apply {
        enforceForeignKeys(true)
        setBusyTimeout(8000)
        setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE)
        if (!memory) setJournalMode(SQLiteConfig.JournalMode.WAL)
    }.createConnection(url)
    private val lock = ReentrantLock()

    fun execute(sql: String) = lock.withLock { connection.createStatement().use { it.executeUpdate(sql) } }

    /** Runs a script of statements separated by semicolons at line ends. */
    fun script(sql: String) = sql.split(Regex(";\\s*\\n")).map { it.trim() }.filter { it.isNotEmpty() }.forEach { execute(it) }

    fun <T> query(sql: String, vararg args: Any?, map: (Row) -> T): List<T> = lock.withLock {
        connection.prepareStatement(sql).use { st ->
            bind(st, args)
            st.executeQuery().use { rs ->
                val row = Row(rs)
                buildList { while (rs.next()) add(map(row)) }
            }
        }
    }

    fun <T> single(sql: String, vararg args: Any?, map: (Row) -> T): T? = query(sql, *args, map = map).firstOrNull()

    fun int(sql: String, vararg args: Any?): Int = single(sql, *args) { it.int("n") } ?: 0

    fun long(sql: String, vararg args: Any?): Long = single(sql, *args) { it.long("n") } ?: 0

    fun update(sql: String, vararg args: Any?): Int = lock.withLock {
        connection.prepareStatement(sql).use { st -> bind(st, args); st.executeUpdate() }
    }

    /** Runs an INSERT and returns the new row id. */
    fun insert(sql: String, vararg args: Any?): Long = lock.withLock {
        update(sql, *args)
        connection.createStatement().use { st -> st.executeQuery("select last_insert_rowid()").use { it.next(); it.getLong(1) } }
    }

    /** All or nothing: rolls back if [block] throws. Nested calls join the outer transaction. */
    fun <T> transaction(block: () -> T): T = lock.withLock {
        if (!connection.autoCommit) return block()
        connection.autoCommit = false
        try {
            val result = block()
            connection.commit()
            result
        } catch (e: Throwable) {
            connection.rollback()
            throw e
        } finally {
            connection.autoCommit = true
        }
    }

    var userVersion: Int
        get() = lock.withLock { connection.createStatement().use { st -> st.executeQuery("pragma user_version").use { it.next(); it.getInt(1) } } }
        set(value) { execute("pragma user_version = $value") }

    /** A consistent copy of the whole database, safe to take while the app is running. */
    fun backupTo(file: File) = lock.withLock {
        file.parentFile?.mkdirs()
        file.delete()
        connection.prepareStatement("vacuum into ?").use { it.setString(1, file.absolutePath); it.execute() }
    }

    override fun close() = lock.withLock { connection.close() }

    private fun bind(st: PreparedStatement, args: Array<out Any?>) {
        args.forEachIndexed { i, arg ->
            val index = i + 1
            when (arg) {
                null -> st.setObject(index, null)
                is Boolean -> st.setInt(index, if (arg) 1 else 0)
                is Int -> st.setInt(index, arg)
                is Long -> st.setLong(index, arg)
                is Double -> st.setDouble(index, arg)
                is ByteArray -> st.setBytes(index, arg)
                else -> st.setString(index, arg.toString())
            }
        }
    }

    companion object {
        fun file(file: File): Database {
            file.parentFile?.mkdirs()
            return Database("jdbc:sqlite:${file.absolutePath}", memory = false)
        }

        fun inMemory(): Database = Database("jdbc:sqlite::memory:", memory = true)
    }
}
