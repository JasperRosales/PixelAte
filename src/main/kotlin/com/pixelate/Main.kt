package com.pixelate

import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.pixelate.ui.App
import com.pixelate.ui.AppState
import com.pixelate.ui.WindowControl
import java.awt.Dimension
import kotlin.system.exitProcess

/**
 * PixelAte. Every window shares one SQLite database, so a presenter can run the kiosk, the
 * cashier counter, a stall and the boards side by side on one PC (Ctrl+N opens another window).
 * `--self-test <file>` checks the installed app can create and use its database, for CI.
 */
fun main(args: Array<String>) {
    if (args.firstOrNull() == "--self-test") exitProcess(SelfTest.run(args.getOrNull(1)))
    application {
        var windows by remember { mutableStateOf(listOf(0)) }
        var next by remember { mutableStateOf(1) }
        windows.forEach { id ->
            key(id) {
                HubWindow(
                    first = id == 0,
                    onNew = { windows = windows + next; next++ },
                    onClose = {
                        windows = windows - id
                        if (windows.isEmpty()) exitApplication()
                    },
                )
            }
        }
    }
}

@Composable
private fun HubWindow(first: Boolean, onNew: () -> Unit, onClose: () -> Unit) {
    val window = rememberWindowState(size = DpSize(1360.dp, 860.dp))
    val toggleFullscreen = {
        window.placement = if (window.placement == WindowPlacement.Fullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen
    }
    val scope = rememberCoroutineScope()
    val app = remember { AppState(scope, WindowControl(onNew, onClose, toggleFullscreen), splash = first) }
    // Later windows skip the splash, but still need the database open.
    LaunchedEffect(Unit) { if (!first) app.boot(pickStart = false) }
    Window(
        onCloseRequest = onClose,
        title = "PixelAte",
        icon = painterResource("pixelate.png"),
        state = window,
        onPreviewKeyEvent = { e ->
            when {
                e.type != KeyEventType.KeyDown -> false
                e.key == Key.F11 -> { toggleFullscreen(); true }
                e.key == Key.Escape || (e.key == Key.DirectionLeft && e.isAltPressed) -> { app.back(); true }
                e.key == Key.M && e.isCtrlPressed && e.isShiftPressed -> { app.home(); true }
                e.key == Key.L && e.isCtrlPressed -> { app.lock(); true }
                e.key == Key.N && e.isCtrlPressed -> { onNew(); true }
                else -> { app.touch(); false }
            }
        },
    ) {
        this.window.minimumSize = Dimension(1180, 760)
        App(app)
    }
}
