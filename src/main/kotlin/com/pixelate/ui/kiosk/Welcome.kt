package com.pixelate.ui.kiosk

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

/**
 * The kiosk's resting screen, like the "touch to order" screen at a fast-food counter: a slow
 * parade of the hub's food in pixels, and one instruction. Any tap starts an order.
 */
@Composable
fun Welcome(onStart: () -> Unit) {
    val t = rememberInfiniteTransition()
    val drift by t.animateFloat(0f, 1f, infiniteRepeatable(tween(24_000, easing = LinearEasing)))
    val breathe by t.animateFloat(1f, 1.04f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse))
    val parade = FoodArt.names.filter { it !in setOf("plate", "polish", "gel-polish", "nail-art", "pedicure", "spa") }

    Box(
        Modifier.fillMaxSize().background(NightPalette.bg)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onStart),
    ) {
        Parade(parade, drift, Modifier.align(Alignment.TopStart).padding(top = 36.dp))
        Parade(parade.reversed(), 1f - drift, Modifier.align(Alignment.BottomStart).padding(bottom = 36.dp))
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            PixelMark(84.dp)
            Spacer(Modifier.height(24.dp))
            Text(
                "Tap anywhere to order", style = Type.Hero.copy(fontSize = 92.sp, lineHeight = 90.sp), color = Hub.White,
                textAlign = TextAlign.Center, modifier = Modifier.graphicsLayer { scaleX = breathe; scaleY = breathe },
            )
            Spacer(Modifier.height(14.dp))
            Text("Pick from every stall at City Hub, pay at the counter, then watch the screen for your number.",
                style = Type.Title, color = NightPalette.muted, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 640.dp))
            Spacer(Modifier.height(36.dp))
            Text(
                "Start", style = Type.H2, color = Hub.Ink,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Hub.Mango).padding(horizontal = 64.dp, vertical = 18.dp),
            )
        }
    }
}

/** A row of the hub's food drifting sideways, repeated so the loop never shows an edge. */
@Composable
private fun Parade(arts: List<String>, drift: Float, modifier: Modifier) {
    val tile = 124.dp
    Row(
        modifier.wrapContentWidth(Alignment.Start, unbounded = true)
            .graphicsLayer { translationX = -(tile.toPx() * arts.size * drift) },
    ) {
        repeat(3) { arts.forEach { PixelFood(it, Modifier.size(tile).padding(16.dp), shadow = Color(0x55000000)) } }
    }
}
