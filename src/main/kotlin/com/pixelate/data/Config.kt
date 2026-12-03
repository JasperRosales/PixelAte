package com.pixelate.data

import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Properties

/**
 * Where the hub database lives and what this PC remembers between launches.
 * The folder is PIXELATE_HOME if set, else %APPDATA%\PixelAte on Windows, else ~/.pixelate.
 */
object Config {
    val dir: File by lazy {
        val override = System.getenv("PIXELATE_HOME")
        val appData = System.getenv("APPDATA")
        when {
            !override.isNullOrBlank() -> File(override)
            !appData.isNullOrBlank() -> File(appData, "PixelAte")
            else -> File(System.getProperty("user.home"), ".pixelate")
        }.apply { mkdirs() }
    }

    /** The hub's SQLite file. Every screen on this PC, in every window, uses the same one. */
    val databaseFile: File get() = File(dir, "pixelate.db")

    private val deviceFile get() = File(dir, "device.properties")

    /** The screen this PC opens to: kiosk, menu, board or staff. Null shows the chooser. */
    var deviceMode: String?
        get() = get("mode")
        set(value) = put("mode", value)

    /** A staff session kept across restarts of a stall's PC (it ends after 16 hours anyway). */
    var savedSession: String?
        get() = get("session")
        set(value) = put("session", value)

    /** Customer screens (kiosk, boards) need this PIN to leave when one is set. Stored as a salted hash. */
    val hasExitPin: Boolean get() = get("pin") != null

    fun setExitPin(pin: String?) {
        if (pin.isNullOrBlank()) { put("pin", null); return }
        val salt = ByteArray(8).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        put("pin", salt + ":" + digest(salt, pin))
    }

    fun checkExitPin(pin: String): Boolean {
        val stored = get("pin") ?: return true
        val (salt, hash) = stored.split(":").takeIf { it.size == 2 } ?: return false
        return MessageDigest.isEqual(digest(salt, pin).toByteArray(), hash.toByteArray())
    }

    private fun digest(salt: String, pin: String) =
        MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }

    private fun load() = Properties().apply { if (deviceFile.exists()) deviceFile.inputStream().use { load(it) } }

    private fun get(key: String): String? = load().getProperty(key)

    @Synchronized private fun put(key: String, value: String?) {
        val props = load()
        if (value == null) props.remove(key) else props.setProperty(key, value)
        deviceFile.outputStream().use { props.store(it, "PixelAte") }
    }
}
