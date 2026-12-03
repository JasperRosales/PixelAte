package com.pixelate.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelate.ui.theme.Hub
import com.pixelate.ui.theme.LocalPalette
import com.pixelate.ui.theme.Type
import java.text.NumberFormat
import java.util.Locale

private val pesoFormat = NumberFormat.getNumberInstance(Locale.US).apply { maximumFractionDigits = 2; minimumFractionDigits = 0 }

/** 12550 -> "₱125.50", 12500 -> "₱125". */
fun peso(cents: Number): String {
    val v = cents.toLong()
    val text = if (v % 100 == 0L) pesoFormat.format(v / 100) else String.format(Locale.US, "%,.2f", v / 100.0)
    return "₱$text"
}

enum class ButtonKind { Primary, Dark, Quiet, Danger, Success }

/** Buttons say what they do. Primary (mango) is the one next step on a screen. */
@Composable
fun HubButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Primary,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 52.dp,
    busy: Boolean = false,
    style: TextStyle = Type.Strong,
) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val (bg, fg) = when (kind) {
        ButtonKind.Primary -> Hub.Mango to Hub.Ink
        ButtonKind.Dark -> (if (p.dark) p.raised else Hub.Ink) to Hub.White
        ButtonKind.Quiet -> (if (p.dark) p.surface else Hub.White) to p.text
        ButtonKind.Danger -> Hub.Gumamela to Hub.White
        ButtonKind.Success -> Hub.Calamansi to Hub.White
    }
    val fill = when {
        !enabled -> p.raised
        hovered && kind == ButtonKind.Primary -> Color(0xFFFFC233)
        hovered && kind == ButtonKind.Quiet -> p.raised
        else -> bg
    }
    Row(
        modifier
            .pressable(source)
            .height(height)
            .clip(RoundedCornerShape(16.dp))
            .background(fill)
            .then(if (kind == ButtonKind.Quiet) Modifier.border(1.dp, p.line, RoundedCornerShape(16.dp)) else Modifier)
            .hoverable(source)
            .clickable(enabled = enabled && !busy, interactionSource = source, indication = null, onClick = onClick)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val color = if (enabled) fg else p.muted
        if (busy) {
            CircularProgressIndicator(Modifier.size(18.dp), color = color, strokeWidth = 2.5.dp)
            Spacer(Modifier.width(10.dp))
        } else if (icon != null) {
            Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = style, color = color, maxLines = 1)
    }
}

/** Small rounded label: payment state, status, stock. */
@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, filled: Boolean = false) {
    val p = LocalPalette.current
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (filled) color else color.copy(alpha = if (p.dark) 0.22f else 0.13f))
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(text, style = Type.Label, color = if (filled) com.pixelate.ui.theme.onColor(color) else if (p.dark) color else color.darker())
    }
}

fun Color.darker(f: Float = 0.62f) = Color(red * f, green * f, blue * f, alpha)

@Composable
fun StallDot(color: Color, size: Dp = 12.dp) =
    Box(Modifier.size(size).clip(RoundedCornerShape(size / 3)).background(color))

@Composable
fun QtyStepper(qty: Int, onMinus: () -> Unit, onPlus: () -> Unit, plusEnabled: Boolean = true) {
    val p = LocalPalette.current
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, p.line, RoundedCornerShape(12.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepButton(Icons.Rounded.Remove, onMinus)
        Text("$qty", style = Type.Title, color = p.text, textAlign = TextAlign.Center, modifier = Modifier.width(30.dp))
        StepButton(Icons.Rounded.Add, onPlus, plusEnabled)
    }
}

@Composable
private fun StepButton(icon: ImageVector, onClick: () -> Unit, enabled: Boolean = true) {
    val p = LocalPalette.current
    Box(
        Modifier.size(38.dp).clickable(enabled = enabled, onClick = onClick).pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (enabled) p.text else p.line, modifier = Modifier.size(18.dp)) }
}

/** Plain bordered panel. Most structure in the app is panels, not floating cards. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    padding: Dp = 20.dp,
    radius: Dp = 20.dp,
    color: Color? = null,
    border: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    Column(
        modifier
            .clip(RoundedCornerShape(radius))
            .background(color ?: p.surface)
            .then(if (border) Modifier.border(BorderStroke(1.dp, p.line), RoundedCornerShape(radius)) else Modifier)
            .padding(padding),
        content = content,
    )
}

@Composable
fun Loading(modifier: Modifier = Modifier, text: String = "Loading") {
    val p = LocalPalette.current
    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CircularProgressIndicator(color = Hub.Mango, strokeWidth = 3.dp)
        Spacer(Modifier.height(14.dp))
        Text(text, style = Type.Small, color = p.muted)
    }
}

/** An empty screen says what to do next. */
@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val p = LocalPalette.current
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = Type.H3, color = p.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, style = Type.Body, color = p.muted, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 380.dp))
        if (action != null) { Spacer(Modifier.height(16.dp)); action() }
    }
}

/** Error strip pinned to the bottom of a screen. */
@Composable
fun ErrorBar(message: String?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    if (message == null) return
    Row(
        modifier
            .widthIn(max = 640.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Hub.Ink)
            .border(2.dp, Hub.Gumamela, RoundedCornerShape(16.dp))
            .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(Hub.Gumamela))
        Spacer(Modifier.width(12.dp))
        Text(message, style = Type.Strong, color = Hub.White, modifier = Modifier.weight(1f, fill = false))
        Spacer(Modifier.width(12.dp))
        HubButton("Dismiss", onDismiss, kind = ButtonKind.Dark, height = 38.dp)
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = Type.Strong, color = LocalPalette.current.muted, modifier = modifier)
}
