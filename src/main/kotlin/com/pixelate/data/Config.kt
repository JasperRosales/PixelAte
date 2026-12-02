package com.pixelate.data

import java.io.File
import java.util.Properties

/**
 * Where the app finds its database and what this PC is used for.
 *
 * Database connection string, first match wins:
 *  1. PIXELATE_DATABASE_URL environment variable (development)
 *  2. the one saved from the "Connect to the hub database" screen
 *  3. the one baked into the installer at build time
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

    private val dbFile get() = File(dir, "database.properties")
    private val deviceFile get() = File(dir, "device.properties")

    fun databaseUrl(): String? =
        System.getenv("PIXELATE_DATABASE_URL")?.takeIf { it.isNotBlank() }
            ?: load(dbFile).getProperty("url")?.takeIf { it.isNotBlank() }
            ?: bundledUrl()

    fun saveDatabaseUrl(url: String) = save(dbFile, "url", url.trim())

    fun forgetDatabaseUrl() { dbFile.delete() }

    private fun bundledUrl(): String? =
        Config::class.java.getResourceAsStream("/pixelate-db.properties")?.use { stream ->
            Properties().apply { load(stream) }.getProperty("url")?.takeIf { it.isNotBlank() }
        }

    /** The screen this PC opens to: kiosk, board or staff. Null shows the chooser. */
    var deviceMode: String?
        get() = load(deviceFile).getProperty("mode")
        set(value) {
            val props = load(deviceFile)
            if (value == null) props.remove("mode") else props.setProperty("mode", value)
            deviceFile.outputStream().use { props.store(it, "PixelAte") }
        }

    /** A staff session kept across restarts of a stall's PC (expires on the server after 16 hours). */
    var savedSession: String?
        get() = load(deviceFile).getProperty("session")
        set(value) {
            val props = load(deviceFile)
            if (value == null) props.remove("session") else props.setProperty("session", value)
            deviceFile.outputStream().use { props.store(it, "PixelAte") }
        }

    private fun load(file: File) = Properties().apply { if (file.exists()) file.inputStream().use { load(it) } }

    private fun save(file: File, key: String, value: String) {
        val props = load(file)
        props.setProperty(key, value)
        file.outputStream().use { props.store(it, "PixelAte") }
    }
}
