package com.pixelate.ui.admin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelate.ui.theme.Hub
import com.pixelate.ui.theme.Type
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.pow

// Chart rules: thin marks, 4px rounded data ends square at the baseline, hairline
// solid grid, text in ink (never the series colour), one selective direct label,
// and a hover tooltip for every other value.

private val Grid = Color(0xFFE3E9E6)
private val Baseline = Color(0xFFC6D0CC)
private val AxisText = TextStyle(fontFamily = Type.Small.fontFamily, fontSize = Type.Label.fontSize, color = Hub.Slate)

/** Axis scale: a step of 1, 2 or 5 × 10ⁿ giving about four gridlines, and the top that covers [v]. */
data class Scale(val step: Double, val ticks: Int) { val max get() = step * ticks }

fun niceScale(v: Double): Scale {
    if (v <= 0) return Scale(1.0, 4)
    val raw = v / 4
    val mag = 10.0.pow(kotlin.math.floor(log10(raw)))
    val step = listOf(1.0, 2.0, 5.0, 10.0).first { it * mag >= raw } * mag
    return Scale(step, ceil(v / step).toInt().coerceAtLeast(1))
}

/** ₱1,234 → "₱1.2K" for axis ticks. */
fun compactPeso(cents: Double): String {
    val p = cents / 100
    return when {
        p >= 1_000_000 -> "₱%.1fM".format(p / 1_000_000).replace(".0M", "M")
        p >= 10_000 -> "₱%.0fK".format(p / 1000)
        p >= 1_000 -> "₱%.1fK".format(p / 1000).replace(".0K", "K")
        else -> "₱%.0f".format(p)
    }
}

private fun DrawScope.label(m: TextMeasurer, text: String, x: Float, y: Float, style: TextStyle = AxisText, alignEnd: Boolean = false, center: Boolean = false) {
    val r = m.measure(text, style)
    val dx = when { alignEnd -> -r.size.width.toFloat(); center -> -r.size.width / 2f; else -> 0f }
    drawText(r, topLeft = Offset(x + dx, y - r.size.height / 2f))
}

private fun DrawScope.tooltip(m: TextMeasurer, lines: List<String>, anchor: Offset) {
    val styles = listOf(Type.Strong.copy(color = Hub.White), Type.Small.copy(color = Color(0xFFC9D6E0)))
    val measured = lines.mapIndexed { i, t -> m.measure(t, styles[minOf(i, 1)]) }
    val pad = 10.dp.toPx()
    val w = measured.maxOf { it.size.width } + pad * 2
    val h = measured.sumOf { it.size.height } + pad * 2
    val x = (anchor.x - w / 2).coerceIn(0f, size.width - w)
    val y = (anchor.y - h - 8.dp.toPx()).coerceAtLeast(0f)
    drawRoundRect(Hub.Ink, Offset(x, y), Size(w, h), CornerRadius(10.dp.toPx()))
    var ty = y + pad
    measured.forEach { drawText(it, topLeft = Offset(x + pad, ty)); ty += it.size.height }
}

private fun columnPath(left: Float, top: Float, right: Float, bottom: Float, r: Float) = Path().apply {
    addRoundRect(RoundRect(left, top, right, bottom, CornerRadius(r), CornerRadius(r), CornerRadius.Zero, CornerRadius.Zero))
}

/** One series of columns (orders by hour). The tallest column carries the only direct label. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ColumnChart(
    labels: List<String>, values: List<Int>, color: Color,
    tooltipFor: (Int) -> List<String>, height: Dp = 270.dp, modifier: Modifier = Modifier,
) {
    val m = rememberTextMeasurer()
    var hover by remember { mutableStateOf<Int?>(null) }
    val density = LocalDensity.current
    val left = with(density) { 36.dp.toPx() }
    Canvas(
        modifier.fillMaxWidth().height(height)
            .onPointerEvent(PointerEventType.Move) { e ->
                val x = e.changes.first().position.x
                val band = (size.width - left) / values.size.coerceAtLeast(1)
                hover = ((x - left) / band).toInt().takeIf { x >= left && it in values.indices }
            }
            .onPointerEvent(PointerEventType.Exit) { hover = null }
    ) {
        if (values.isEmpty()) return@Canvas
        val bottom = size.height - 24.dp.toPx()
        val top = 18.dp.toPx()
        val scale = niceScale(values.max().toDouble())
        val max = scale.max
        for (i in 0..scale.ticks) {
            val y = bottom - (bottom - top) * (i / scale.ticks.toFloat())
            drawLine(if (i == 0) Baseline else Grid, Offset(left, y), Offset(size.width, y), 1f)
            label(m, "%,.0f".format(scale.step * i), left - 8.dp.toPx(), y, alignEnd = true)
        }
        val band = (size.width - left) / values.size
        val w = minOf(24.dp.toPx(), band * 0.62f)
        val peak = values.indices.maxBy { values[it] }
        values.forEachIndexed { i, v ->
            val cx = left + band * i + band / 2
            if (hover == i) drawRect(Grid.copy(alpha = 0.6f), Offset(left + band * i, top), Size(band, bottom - top))
            val h = ((bottom - top) * (v / max)).toFloat()
            if (v > 0) drawPath(columnPath(cx - w / 2, bottom - h, cx + w / 2, bottom, minOf(4.dp.toPx(), h)), color)
            if (i % 2 == 0 || values.size <= 8) label(m, labels[i], cx, bottom + 12.dp.toPx(), center = true)
            if (i == peak && v > 0 && hover == null) label(m, "$v", cx, bottom - h - 10.dp.toPx(), Type.Label.copy(color = Hub.Ink), center = true)
        }
        hover?.let { i ->
            val h = ((bottom - top) * (values[i] / max)).toFloat()
            tooltip(m, tooltipFor(i), Offset(left + band * i + band / 2, bottom - h))
        }
    }
}

/** Daily sales line with a light wash. The last day is labelled; hover shows any day. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TrendChart(
    labels: List<String>, values: List<Long>, color: Color,
    tooltipFor: (Int) -> List<String>, height: Dp = 220.dp, modifier: Modifier = Modifier,
) {
    val m = rememberTextMeasurer()
    var hover by remember { mutableStateOf<Int?>(null) }
    val density = LocalDensity.current
    val left = with(density) { 52.dp.toPx() }
    val right = with(density) { 56.dp.toPx() }
    Canvas(
        modifier.fillMaxWidth().height(height)
            .onPointerEvent(PointerEventType.Move) { e ->
                val x = e.changes.first().position.x
                val step = (size.width - left - right) / (values.size - 1).coerceAtLeast(1)
                hover = Math.round((x - left) / step).coerceIn(0, (values.size - 1).coerceAtLeast(0))
            }
            .onPointerEvent(PointerEventType.Exit) { hover = null }
    ) {
        if (values.size < 2) return@Canvas
        val bottom = size.height - 24.dp.toPx()
        val top = 16.dp.toPx()
        val scale = niceScale(values.max().toDouble())
        val max = scale.max
        for (i in 0..scale.ticks) {
            val y = bottom - (bottom - top) * (i / scale.ticks.toFloat())
            drawLine(if (i == 0) Baseline else Grid, Offset(left, y), Offset(size.width - right, y), 1f)
            label(m, compactPeso(scale.step * i), left - 8.dp.toPx(), y, alignEnd = true)
        }
        val step = (size.width - left - right) / (values.size - 1)
        fun pt(i: Int) = Offset(left + step * i, bottom - ((bottom - top) * (values[i] / max)).toFloat())
        val line = Path().apply { values.indices.forEach { if (it == 0) moveTo(pt(it).x, pt(it).y) else lineTo(pt(it).x, pt(it).y) } }
        val area = Path().apply { addPath(line); lineTo(pt(values.lastIndex).x, bottom); lineTo(left, bottom); close() }
        drawPath(area, color.copy(alpha = 0.10f))
        drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val every = ceil(values.size / 7.0).toInt()
        labels.forEachIndexed { i, l -> if (i % every == 0 || i == labels.lastIndex) label(m, l, pt(i).x, bottom + 12.dp.toPx(), center = true) }
        val focus = hover ?: values.lastIndex
        val p = pt(focus)
        if (hover != null) drawLine(Baseline, Offset(p.x, top), Offset(p.x, bottom), 1f)
        drawCircle(Color.White, 6.dp.toPx(), p)
        drawCircle(color, 4.dp.toPx(), p)
        if (hover == null) label(m, compactPeso(values.last().toDouble()), p.x + 10.dp.toPx(), p.y, Type.Label.copy(color = Hub.Ink))
        else tooltip(m, tooltipFor(focus), p)
    }
}
