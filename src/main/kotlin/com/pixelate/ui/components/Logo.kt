package com.pixelate.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelate.ui.theme.Hub
import com.pixelate.ui.theme.Type

/**
 * The PixelAte mark: a 5×5 block of pixels with a bite taken out of its right
 * edge and one crumb left behind. Shared by the in-app mark and the icon generator (./gradlew icons).
 */
object LogoGeometry {
    const val GRID = 5
    /** The bite: a notch out of the right edge, deepest in the middle, the way a pixel-art cookie gets bitten. */
    val bitten = setOf(1 to 4, 2 to 4, 3 to 4, 2 to 3)
    /** Gap between pixels as a fraction of one cell. */
    const val GAP = 0.16f
    /** Corner rounding as a fraction of one pixel. */
    const val ROUND = 0.24f
    /** One crumb left in the bite: (row, column) of its cell, drawn at [CRUMB] of a pixel. */
    val crumb = 2 to 4
    const val CRUMB = 0.42f

    fun cells(): List<Pair<Int, Int>> =
        (0 until GRID).flatMap { r -> (0 until GRID).map { c -> r to c } }.filter { it !in bitten }
}

@Composable
fun PixelMark(size: Dp, color: Color = Hub.Mango, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val cell = this.size.width / LogoGeometry.GRID
        val gap = cell * LogoGeometry.GAP
        val px = cell - gap
        LogoGeometry.cells().forEach { (r, c) ->
            drawRoundRect(
                color, Offset(c * cell + gap / 2, r * cell + gap / 2), Size(px, px),
                CornerRadius(px * LogoGeometry.ROUND),
            )
        }
        val (cr, cc) = LogoGeometry.crumb
        val small = px * LogoGeometry.CRUMB
        drawRoundRect(
            color, Offset(cc * cell + gap / 2 + (px - small) / 2, cr * cell + gap / 2 + (px - small) / 2), Size(small, small),
            CornerRadius(small * LogoGeometry.ROUND),
        )
    }
}

/** "PixelAte" set like signage, with the bitten pixel block. */
@Composable
fun Wordmark(dark: Boolean = false, style: TextStyle = Type.H1, markSize: Dp = 34.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PixelMark(markSize)
        Spacer(Modifier.width(markSize * 0.32f))
        Text("PixelAte", style = style, color = if (dark) Hub.White else Hub.Ink)
    }
}
