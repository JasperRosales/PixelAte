package com.pixelate

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import java.awt.Dimension

fun main() = application {
    val window = rememberWindowState(size = DpSize(1360.dp, 860.dp))
    Window(
        onCloseRequest = ::exitApplication,
        title = "PixelAte",
        icon = painterResource("pixelate.png"),
        state = window,
        onPreviewKeyEvent = { e ->
            when {
                e.type != KeyEventType.KeyDown -> false
                e.key == Key.F11 -> {
                    window.placement = if (window.placement == WindowPlacement.Fullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen
                    true
                }
                e.key == Key.M && e.isCtrlPressed && e.isShiftPressed -> { state?.home(); true }
                else -> false
            }
        },
    ) {
        this.window.minimumSize = Dimension(1180, 760)
        val scope = rememberCoroutineScope()
        val app = remember { AppState(scope).also { state = it } }
        App(app)
    }
}

/** Set once the window is up, so the key handler can reach it. */
private var state: AppState? = null
