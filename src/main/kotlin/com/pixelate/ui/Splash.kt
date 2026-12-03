package com.pixelate.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

/**
 * The one orchestrated moment: the terminal builds itself pixel by pixel, the name rises under
 * it, and a thin mango bar runs while the hub database opens.
 */
@Composable
fun SplashScreen(state: AppState) {
    LaunchedEffect(Unit) { state.boot(holdMs = 2300) }
    val glow = rememberInfiniteTransition()
    val pulse by glow.animateFloat(0.25f, 0.45f, infiniteRepeatable(tween(1400), RepeatMode.Reverse))

    Box(Modifier.fillMaxSize().background(NightPalette.bg), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                Brush.radialGradient(listOf(Hub.Mango.copy(alpha = pulse * 0.35f), Color.Transparent), center = center, radius = size.minDimension * 0.55f),
                radius = size.minDimension * 0.55f, center = center,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedMark(150.dp, durationMs = 1200)
            Spacer(Modifier.height(30.dp))
            Appear(delayMs = 900) {
                Text("PixelAte", style = Type.Hero.copy(fontSize = 96.sp, lineHeight = 92.sp), color = Hub.White)
            }
            Appear(delayMs = 1150) {
                Text("Order, pay, wait for your number, eat.", style = Type.Title, color = NightPalette.muted)
            }
            Spacer(Modifier.height(38.dp))
            val err = state.bootError
            if (err != null) {
                Text(err, style = Type.Strong, color = Hub.Gumamela, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 560.dp))
            } else {
                LoadingBar(Modifier.width(220.dp))
            }
        }
        Text("City Hub, Poblacion 4, Calaca", style = Type.Small, color = NightPalette.muted,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp))
    }
}

/** A short mango segment sliding along a track. */
@Composable
private fun LoadingBar(modifier: Modifier) {
    val t = rememberInfiniteTransition()
    val x by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing)))
    Box(modifier.height(4.dp).clip(RoundedCornerShape(50)).background(NightPalette.raised)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width * 0.32f
            val left = (size.width + w) * x - w
            drawRoundRect(Hub.Mango, Offset(left, 0f), androidx.compose.ui.geometry.Size(w, size.height),
                androidx.compose.ui.geometry.CornerRadius(size.height))
        }
    }
}
