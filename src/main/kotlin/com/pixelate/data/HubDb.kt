package com.pixelate.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The open hub database, shared by every window of the app. Writes bump [changes], so other
 * windows on this PC refresh at once instead of waiting for their next poll.
 */
object HubDb {
    @Volatile private var opened: Database? = null

    val db: Database get() = opened ?: fail("The hub database isn't open yet.")

    val isOpen get() = opened != null

    private val _changes = MutableStateFlow(0L)
    val changes: StateFlow<Long> = _changes

    /** Opens (and on first launch creates and fills) the database file. */
    fun open(database: Database) {
        Schema.migrate(database)
        Seed.ensure(database)
        opened?.close()
        opened = database
    }

    fun changed() { _changes.value++ }

    /** Runs a write in one transaction and tells every window something changed. */
    fun <T> write(block: (Database) -> T): T = db.transaction { block(db) }.also { changed() }
}

/** Calaca time. Timestamps are stored as epoch milliseconds; "today" is the day in Asia/Manila. */
object Clock {
    val zone: ZoneId = ZoneId.of("Asia/Manila")

    /** Swappable for tests and sample data. */
    @Volatile var now: () -> Long = System::currentTimeMillis

    fun today(): LocalDate = LocalDate.ofInstant(Instant.ofEpochMilli(now()), zone)

    fun dayStart(ms: Long = now()): Long =
        LocalDate.ofInstant(Instant.ofEpochMilli(ms), zone).atStartOfDay(zone).toInstant().toEpochMilli()

    fun startOf(day: LocalDate): Long = day.atStartOfDay(zone).toInstant().toEpochMilli()

    fun at(day: LocalDate, time: LocalTime): Long = day.atTime(time).atZone(zone).toInstant().toEpochMilli()

    fun localDate(ms: Long): LocalDate = LocalDate.ofInstant(Instant.ofEpochMilli(ms), zone)

    fun localTime(ms: Long): LocalTime = LocalTime.ofInstant(Instant.ofEpochMilli(ms), zone)

    fun hour(ms: Long): Int = localTime(ms).hour

    private val clockFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    private val dayFmt = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)

    /** 1:05 PM */
    fun time(ms: Long): String = localTime(ms).format(clockFmt)

    fun time(t: LocalTime): String = t.format(clockFmt)

    /** Friday, December 4 */
    fun day(ms: Long): String = localDate(ms).format(dayFmt)
}

/** 12550 -> "₱125.50", 12500 -> "₱125". Used in messages; screens use the same rule. */
fun pesoText(cents: Long): String =
    if (cents % 100 == 0L) "₱" + "%,d".format(Locale.US, cents / 100) else "₱" + "%,.2f".format(Locale.US, cents / 100.0)
