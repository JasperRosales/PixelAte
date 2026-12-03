package com.pixelate

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.pixelate.ui.*
import com.pixelate.ui.theme.PixelAteTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

/**
 * Drives the whole app shell the way a presenter would: home, kiosk, Back, sign in to the
 * counter, lock, unlock, Back to home. Renders frames between steps so transitions run, and
 * saves the last frame of each step. Fails loudly if Back lands somewhere unexpected.
 */
fun navShots() {
    if (only.isNotEmpty() && "nav" !in only) return
    val state = AppState(scope, splash = false)
    ImageComposeScene(1360, 860, Density(1f), content = { PixelAteTheme { App(state) } }).use { sc ->
        var t = 0L
        fun frames(ms: Long = 900) { val end = t + ms; while (t <= end) { sc.render(t * 1_000_000); t += 16 } }
        fun save(name: String) {
            frames()
            File(outDir, "nav-$name.png").writeBytes(sc.render(t * 1_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            println("shot nav-$name (${state.screen::class.simpleName})")
        }
        fun expect(screen: Screen) = check(state.screen == screen) { "expected $screen, on ${state.screen}" }

        save("home"); expect(Screen.Home)
        state.open("kiosk", rememberIt = false); save("kiosk"); expect(Screen.Kiosk)
        state.back(); save("back-home"); expect(Screen.Home)
        state.open("menu", rememberIt = false); frames(); state.back(); frames(); expect(Screen.Home)
        state.go(Screen.SignIn); frames()
        val counter = signIn("counter")
        state.signedIn(counter); save("counter"); check(state.screen is Screen.Counter)
        state.lock(); save("locked"); check(state.locked)
        state.back(); frames(); check(state.locked) { "Back must not get past the lock" }
        state.locked = false
        state.back(); save("back-from-counter"); expect(Screen.Home)
    }
}
