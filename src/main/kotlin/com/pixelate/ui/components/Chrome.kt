package com.pixelate.ui.components

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.MaskFilter
import androidx.compose.animation.*
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelate.ui.LocalApp
import com.pixelate.ui.theme.Hub
import com.pixelate.ui.theme.LocalPalette
import com.pixelate.ui.theme.Type

/** Soft, ink-tinted elevation: how surfaces separate from the background instead of hairline borders. */
fun Modifier.lifted(elevation: Dp = 10.dp, shape: Shape = RoundedCornerShape(24.dp)): Modifier = composed {
    val dark = LocalPalette.current.dark
    val contact = if (dark) Color(0x55000000) else Color(0x1A13293D)
    val key = if (dark) Color(0x66000000) else Color(0x2413293D)
    drawBehind {
        val e = elevation.toPx()
        if (e <= 0.5f) return@drawBehind
        val outline = shape.createOutline(size, layoutDirection, this)
        drawIntoCanvas { canvas ->
            // A tight contact shadow plus a soft key shadow below it, both blurred, so rounded
            // corners stay clean (Skia's built-in shadow leaves a light gap under them).
            listOf(Triple(contact, e * 0.18f, e * 0.12f), Triple(key, e * 0.55f, e * 0.45f)).forEach { (c, blur, dy) ->
                val paint = Paint().apply {
                    color = c
                    asFrameworkPaint().maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, blur.coerceAtLeast(0.5f))
                }
                canvas.save()
                canvas.translate(0f, dy)
                canvas.drawOutline(outline, paint)
                canvas.restore()
            }
        }
    }
}

/** Pressing shrinks a control slightly, so a tap visibly lands. */
fun Modifier.pressable(source: MutableInteractionSource): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.96f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessHigh))
    scale(s)
}

/** Round Back button, top-left on every screen. Uses the window's Back, same as Esc. */
@Composable
fun BackButton(modifier: Modifier = Modifier, label: String = "Back", onClick: (() -> Unit)? = null) {
    val app = LocalApp.current
    if (onClick == null && !app.canGoBack) return
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Row(
        modifier.pressable(source).height(48.dp).clip(RoundedCornerShape(50))
            .background(if (hovered) p.raised else p.surface)
            .then(if (p.dark) Modifier else Modifier.border(1.dp, p.line, RoundedCornerShape(50)))
            .hoverable(source)
            .clickable(source, indication = null) { (onClick ?: app::back)() }
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(start = 12.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(Hub.Mango), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Hub.Ink, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(label, style = Type.Strong, color = p.text)
    }
}

/** Square icon button with a tooltip-like label underneath on hover. */
@Composable
fun IconAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color? = null) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Row(
        modifier.pressable(source).height(44.dp).clip(RoundedCornerShape(14.dp))
            .background(if (hovered) p.raised else p.surface)
            .hoverable(source).clickable(source, indication = null, onClick = onClick).pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint ?: p.text, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = Type.Strong, color = p.text)
    }
}

/**
 * The bar across the top of every screen: Back, the title, and the screen's own actions on the right.
 */
@Composable
fun TopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accent: Color? = null,
    showBack: Boolean = true,
    lead: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val p = LocalPalette.current
    Row(modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (showBack) { BackButton(); Spacer(Modifier.width(18.dp)) }
        lead?.let { it(); Spacer(Modifier.width(16.dp)) }
        if (accent != null) {
            Box(Modifier.size(10.dp, 40.dp).clip(RoundedCornerShape(5.dp)).background(accent))
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.H2, color = p.text, maxLines = 1)
            if (subtitle != null) Text(subtitle, style = Type.Small, color = p.muted, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), content = actions)
    }
}

/** Money that rolls to its new value, so a changing total is noticed. */
@Composable
fun RollingText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    AnimatedContent(
        text, modifier,
        transitionSpec = {
            (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut()) using SizeTransform(clip = false)
        },
    ) { Text(it, style = style, color = color, maxLines = 1) }
}

/** Shows [content] with a short rise-and-fade the first time it appears. */
@Composable
fun Appear(delayMs: Int = 0, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = remember { MutableTransitionState(Env.preview) }
    LaunchedEffect(Unit) { state.targetState = true }
    AnimatedVisibility(
        state, modifier,
        enter = fadeIn(androidx.compose.animation.core.tween(360, delayMs)) +
            slideInVertically(androidx.compose.animation.core.tween(420, delayMs)) { it / 8 },
    ) { content() }
}
