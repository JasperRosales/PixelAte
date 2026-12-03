package com.pixelate.ui.board

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelate.data.BoardStall
import com.pixelate.data.HubApi
import com.pixelate.data.HubException
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

/** The TV by the counters: big ready numbers per stall, readable from across the hall. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PickupBoard(preload: List<BoardStall>? = null) {
    var stalls by remember { mutableStateOf(preload.orEmpty()) }
    Polling(Unit, 3_000) {
        try { stalls = HubApi.board() } catch (_: HubException) {}
    }
    val p = NightPalette

    Column(Modifier.fillMaxSize().background(p.bg).padding(horizontal = 28.dp, vertical = 20.dp)) {
        BoardHeader("Pickup", "Paid orders only. Your number turns mango when it's ready.")
        Spacer(Modifier.height(22.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            stalls.forEach { s -> StallColumn(s, Modifier.weight(1f).fillMaxHeight()) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StallColumn(s: BoardStall, modifier: Modifier) {
    val p = NightPalette
    val color = stallColor(s.color)
    Column(modifier.clip(RoundedCornerShape(26.dp)).background(p.surface)) {
        Box(Modifier.fillMaxWidth().background(color).padding(horizontal = 22.dp, vertical = 16.dp)) {
            Text(s.stall, style = Type.H2, color = onColor(color), maxLines = 2)
        }
        Column(Modifier.padding(22.dp)) {
            if (!s.open) {
                Text("Closed", style = Type.H2, color = p.muted)
                return@Column
            }
            Text("Ready", style = Type.Title, color = Hub.Mango)
            Spacer(Modifier.height(8.dp))
            if (s.ready.isEmpty()) Text("Nothing waiting", style = Type.Body, color = p.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                s.ready.forEach { n -> key(n) { ReadyNumber(n) } }
            }
            Spacer(Modifier.height(26.dp))
            Text("Preparing", style = Type.Title, color = p.muted)
            Spacer(Modifier.height(8.dp))
            if (s.preparing.isEmpty()) Text("All caught up", style = Type.Body, color = p.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                s.preparing.forEach { n -> Text(n, style = Type.H2.copy(fontSize = 34.sp), color = p.text) }
            }
        }
    }
}

/** A number that just turned ready lands with one small bounce, so eyes find it. */
@Composable
private fun ReadyNumber(n: String) {
    var landed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { landed = true }
    val scale by animateFloatAsState(if (landed) 1f else 1.4f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
    Text(n, style = Type.Hero.copy(fontSize = 64.sp, lineHeight = 66.sp), color = Hub.Mango, modifier = Modifier.scale(scale))
}
