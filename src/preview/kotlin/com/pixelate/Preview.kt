package com.pixelate

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.pixelate.data.*
import com.pixelate.ui.AppState
import com.pixelate.ui.LocalApp
import com.pixelate.ui.components.Env
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import com.pixelate.ui.theme.PixelAteTheme
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

/*
 * Headless screenshots of every screen, against a throwaway SQLite database with sample orders:
 *   ./gradlew preview            all shots -> build/shots/
 *   ./gradlew preview -Pshots=kiosk,ticket
 */
val outDir = File("build/shots")
lateinit var only: Set<String>

/** Stands in for a window: screens read Back, lock and idle time from it. */
val previewApp by lazy { AppState(CoroutineScope(Dispatchers.Unconfined), splash = false).apply { go(com.pixelate.ui.Screen.Kiosk) } }

fun shot(
    name: String, w: Int = 1360, h: Int = 860, dark: Boolean = false, hover: androidx.compose.ui.geometry.Offset? = null,
    app: AppState = previewApp, content: @Composable () -> Unit,
) {
    if (only.isNotEmpty() && name !in only) return
    ImageComposeScene(w, h, Density(1f), content = {
        CompositionLocalProvider(LocalApp provides app) { PixelAteTheme(dark) { content() } }
    }).use { sc ->
        var t = 0L
        while (t <= 1200) { sc.render(t * 1_000_000); t += 16 }
        if (hover != null) {
            sc.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Enter, hover)
            for (k in 0..4) {
                sc.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move, hover + androidx.compose.ui.geometry.Offset(k.toFloat(), 0f))
                sc.render((1216 + k * 16) * 1_000_000L)
            }
        }
        File(outDir, "$name.png").apply { parentFile.mkdirs() }
            .writeBytes(sc.render(1400 * 1_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }
    println("shot $name")
}

fun main(args: Array<String>) {
    only = args.flatMap { it.split(",") }.filter { it.isNotBlank() }.toSet()
    Env.preview = true
    // A fresh throwaway database (PIXELATE_HOME points into build/) with the same sample history every run.
    Config.dir.mkdirs()
    listOf("", "-wal", "-shm").forEach { File(Config.databaseFile.path + it).delete() }
    HubDb.open(Database.file(Config.databaseFile))
    SampleData.load(HubDb.db, kotlin.random.Random(7))
    kioskShots()
    counterShots()
    navShots()
    staffShots()
    kotlin.system.exitProcess(0)
}

fun <T> load(block: suspend () -> T): T = runBlocking { block() }
