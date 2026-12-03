package com.pixelate.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelate.ui.theme.Hub
import com.pixelate.ui.theme.Type

/**
 * The PixelAte mark: a pixel point-of-sale terminal whose screen shows a rising sales chart,
 * with a bite taken out of its corner and one crumb left behind. Order (POS), see how it went
 * (dashboard), eat. Shared by the in-app mark, the splash and the icon generator (./gradlew icons).
 */
object LogoGeometry {
    /** M = mango body, D = screen, C = chart bars, '.' = empty. 14 × 14. */
    val rows = listOf(
        ".MMMMMMMMMM...",
        "MMMMMMMMMM....",
        "MMDDDDDDDM....",
        "MMDDDDDDDM....",
        "MMDDDDDDDDM...",
        "MMDDDDDDDCCM..",
        "MMDDDDCCDCCDMM",
        "MMDCCDCCDCCDMM",
        "MMDCCDCCDCCDMM",
        "MMDDDDDDDDDDMM",
        "MMMMMMMMMMMMMM",
        ".MMMMMMMMMMMM.",
        "......MM......",
        "....MMMMMM....",
    )
    const val GRID = 14

    /** The crumb in the bite: (column, row), drawn at [CRUMB] of a cell. */
    val crumb = 13 to 0
    const val CRUMB = 0.55f

    val screen = Color(0xFF0B1B2B)
    val bars = Color(0xFFFFF0C7)

    fun cells(): List<Triple<Int, Int, Char>> =
        rows.flatMapIndexed { r, line -> line.mapIndexedNotNull { c, ch -> if (ch == '.') null else Triple(c, r, ch) } }
}

/**
 * Draws the mark. [reveal] from 0 to 1 builds it pixel by pixel from the bottom up (the splash);
 * 1 draws it whole.
 */
@Composable
fun PixelMark(size: Dp, color: Color = Hub.Mango, modifier: Modifier = Modifier, reveal: Float = 1f) {
    val cells = remember { LogoGeometry.cells() }
    Canvas(modifier.size(size)) {
        val cell = this.size.width / LogoGeometry.GRID
        val total = cells.size
        cells.forEachIndexed { i, (c, r, ch) ->
            // Bottom rows first, so the terminal rises onto the counter.
            val order = ((LogoGeometry.GRID - 1 - r) * LogoGeometry.GRID + c).toFloat() / (LogoGeometry.GRID * LogoGeometry.GRID)
            val local = ((reveal * 1.6f - order) / 0.6f).coerceIn(0f, 1f)
            if (local <= 0f) return@forEachIndexed
            val fill = when (ch) { 'D' -> LogoGeometry.screen; 'C' -> LogoGeometry.bars; else -> color }
            val s = cell * local
            drawRect(fill, Offset(c * cell + (cell - s) / 2, r * cell + (cell - s) / 2), Size(s + 0.6f, s + 0.6f))
        }
        if (reveal >= 1f) {
            val (cc, cr) = LogoGeometry.crumb
            val small = cell * LogoGeometry.CRUMB
            drawRect(color, Offset(cc * cell + (cell - small) / 2, cr * cell + (cell - small) / 2), Size(small, small))
        }
    }
}

/** The mark building itself once, used by the splash. */
@Composable
fun AnimatedMark(size: Dp, durationMs: Int = 1100, modifier: Modifier = Modifier) {
    val p = remember { Animatable(if (Env.preview) 1f else 0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing)) }
    PixelMark(size, modifier = modifier, reveal = p.value)
}

/** "PixelAte" set like signage, beside the mark. */
@Composable
fun Wordmark(dark: Boolean = false, style: TextStyle = Type.H1, markSize: Dp = 34.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PixelMark(markSize)
        Spacer(Modifier.width(markSize * 0.3f))
        Text("PixelAte", style = style, color = if (dark) Hub.White else Hub.Ink)
    }
}
