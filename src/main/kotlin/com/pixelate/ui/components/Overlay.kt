package com.pixelate.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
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
import androidx.compose.runtime.getValue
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
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** Set while rendering headless screenshots: no polling loops, no timers. */
object Env {
    @Volatile var preview = false
}

/**
 * Runs [block] now, then every [everyMs], and also right after any write from this app (another
 * window taking a payment, say), so screens side by side stay in step. Once only in previews.
 */
@Composable
fun Polling(key: Any?, everyMs: Long, block: suspend () -> Unit) {
    LaunchedEffect(key) {
        if (Env.preview) { runCatching { previewLoad { block() } }; return@LaunchedEffect }
        launch { com.pixelate.data.HubDb.changes.drop(1).collect { delay(120); runCatching { block() } } }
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

/**
 * In-window modal: dims the screen and centres a panel that springs in. Tapping outside does
 * nothing on purpose; Back (the button, Esc) closes it.
 */
@Composable
fun Modal(
    title: String,
    onClose: () -> Unit,
    width: Dp = 560.dp,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    com.pixelate.ui.BackHandler(onBack = onClose)
    val shown = remember { MutableTransitionState(Env.preview) }
    LaunchedEffect(Unit) { shown.targetState = true }
    val dim by animateFloatAsState(if (shown.targetState) 0.8f else 0f, tween(220))
    Box(
        Modifier.fillMaxSize().background(Color(0xFF0B1826).copy(alpha = dim))
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            shown,
            enter = fadeIn(tween(200)) + scaleIn(spring(dampingRatio = 0.75f, stiffness = 500f), initialScale = 0.92f),
        ) {
        Column(
            Modifier.width(width).heightIn(max = 760.dp).lifted(24.dp).clip(RoundedCornerShape(28.dp)).background(p.bg)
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
}
