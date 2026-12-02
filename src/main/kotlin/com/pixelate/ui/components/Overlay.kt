package com.pixelate.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelate.ui.theme.LocalPalette
import com.pixelate.ui.theme.Type
import kotlinx.coroutines.delay

/** Set while rendering headless screenshots: no polling loops, no timers. */
object Env {
    @Volatile var preview = false
}

/** Runs [block] now and then every [everyMs] while on screen (once only in previews). */
@Composable
fun Polling(key: Any?, everyMs: Long, block: suspend () -> Unit) {
    LaunchedEffect(key) {
        if (Env.preview) { runCatching { previewLoad { block() } }; return@LaunchedEffect }
        runCatching { block() }
        while (true) {
            delay(everyMs)
            runCatching { block() }
        }
    }
}

/**
 * Headless previews pump frames on one thread, so a coroutine that hops to IO and
 * back would never resume. There, run the load to completion right away instead.
 */
suspend fun <T> previewLoad(block: suspend () -> T): T =
    if (Env.preview) kotlinx.coroutines.runBlocking { block() } else block()

/** In-window modal: dims the screen and centres a panel. Tapping outside does nothing on purpose. */
@Composable
fun Modal(
    title: String,
    onClose: () -> Unit,
    width: Dp = 560.dp,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    Box(
        Modifier.fillMaxSize().background(Color(0xCC0B1826))
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.width(width).heightIn(max = 760.dp).clip(RoundedCornerShape(24.dp)).background(p.bg)
                .verticalScroll(rememberScrollState()).padding(28.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = Type.H2, color = p.text)
                    if (subtitle != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(subtitle, style = Type.Body, color = p.muted)
                    }
                }
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(p.raised)
                        .clickable(onClick = onClose).pointerHoverIcon(PointerIcon.Hand),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, "Close", tint = p.text) }
            }
            Spacer(Modifier.height(20.dp))
            content()
        }
    }
}
