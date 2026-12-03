package com.pixelate.ui.board

import androidx.compose.animation.core.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelate.data.*
import com.pixelate.ui.LocalApp
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*
import kotlinx.coroutines.delay

/**
 * The menu board over the counter: every stall's dishes with their pictures and prices, so
 * people can decide before they reach the kiosk. Sold-out dishes stay listed but dimmed.
 */
@Composable
fun MenuBoard(preload: Triple<List<Stall>, List<MenuItem>, List<Service>>? = null) {
    var stalls by remember { mutableStateOf(preload?.first.orEmpty()) }
    var items by remember { mutableStateOf(preload?.second.orEmpty()) }
    var services by remember { mutableStateOf(preload?.third.orEmpty()) }
    Polling(Unit, 20_000) {
        try { stalls = HubApi.stalls(); items = HubApi.menu(); services = HubApi.services() } catch (_: HubException) {}
    }
    val p = NightPalette
    Column(Modifier.fillMaxSize().background(p.bg).padding(horizontal = 28.dp, vertical = 20.dp)) {
        BoardHeader("Menu", "Order at the kiosk or the cashier counter")
        Spacer(Modifier.height(18.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            stalls.forEach { s ->
                StallMenu(s, items.filter { it.stallId == s.id }, services.filter { it.stallId == s.id }, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

/** Shared top line of the TV boards. Back fades away when nobody is using the mouse, so the TV stays clean. */
@Composable
fun BoardHeader(title: String, note: String) {
    val app = LocalApp.current
    var clock by remember { mutableStateOf(Clock.time(Clock.now())) }
    var chrome by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        if (Env.preview) return@LaunchedEffect
        while (true) {
            delay(1_000)
            clock = Clock.time(Clock.now())
            chrome = System.currentTimeMillis() - app.lastInput < 8_000
        }
    }
    val fade by animateFloatAsState(if (chrome) 1f else 0f, tween(500))
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (fade > 0.01f) {
            Box(Modifier.alpha(fade)) { BackButton() }
            Spacer(Modifier.width(20.dp * fade))
        }
        Wordmark(dark = true)
        Spacer(Modifier.width(22.dp))
        Text(title, style = Type.H1, color = NightPalette.muted)
        Spacer(Modifier.width(22.dp))
        Text(note, style = Type.Title, color = NightPalette.muted, modifier = Modifier.weight(1f))
        Text(clock, style = Type.H1, color = NightPalette.text)
    }
}

@Composable
private fun StallMenu(stall: Stall, items: List<MenuItem>, services: List<Service>, modifier: Modifier) {
    val p = NightPalette
    val color = stallColor(stall.color)
    val scroll = rememberScrollState()
    AutoScroll(scroll)
    Column(modifier.clip(RoundedCornerShape(26.dp)).background(p.surface)) {
        Column(Modifier.fillMaxWidth().background(color).padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(stall.name, style = Type.H2, color = onColor(color), maxLines = 2)
            Text(if (stall.isOpen) "${stall.tagline}. ${stall.hours}" else "Closed now. Open ${stall.hours}",
                style = Type.Small, color = onColor(color).copy(alpha = 0.85f), maxLines = 1)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll, enabled = false).padding(14.dp).alpha(if (stall.isOpen) 1f else 0.45f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (stall.isService) {
                services.filter { it.available }.forEach { s ->
                    BoardRow(s.name, "${s.minutes} min. ${s.description}", s.priceCents, true) {
                        ServicePicture(s, color, Modifier.fillMaxSize(), spritePadding = 6.dp)
                    }
                }
                Text("Book a time at the kiosk", style = Type.Strong, color = Hub.Mango, modifier = Modifier.padding(top = 4.dp))
            } else {
                // Available first, then what's sold out today.
                items.sortedBy { !(it.available && (it.stock ?: 1) > 0) }.groupBy { it.category }.forEach { (category, list) ->
                    Text(category, style = Type.Title, color = p.muted, modifier = Modifier.padding(top = 2.dp))
                    list.forEach { item ->
                        val on = item.available && (item.stock ?: 1) > 0
                        BoardRow(item.name, item.description, item.priceCents, on) {
                            ItemPicture(item, color, Modifier.fillMaxSize(), spritePadding = 6.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoardRow(name: String, detail: String, price: Int, available: Boolean, picture: @Composable () -> Unit) {
    val p = NightPalette
    Row(Modifier.fillMaxWidth().alpha(if (available) 1f else 0.4f), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp))) { picture() }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = Type.Title.copy(fontSize = 19.sp), color = p.text, maxLines = 1)
            Text(if (available) detail else "Sold out today", style = Type.Small, color = if (available) p.muted else Hub.Gumamela, maxLines = 1)
        }
        Spacer(Modifier.width(10.dp))
        Text(peso(price), style = Type.H2.copy(fontSize = 30.sp), color = if (available) Hub.Mango else p.muted)
    }
}

/** Long lists glide down and back up slowly, so a TV with no mouse still shows everything. */
@Composable
private fun AutoScroll(state: ScrollState) {
    LaunchedEffect(state.maxValue) {
        if (Env.preview || state.maxValue == 0) return@LaunchedEffect
        while (true) {
            delay(6_000)
            state.animateScrollTo(state.maxValue, tween(state.maxValue * 25, easing = LinearEasing))
            delay(4_000)
            state.animateScrollTo(0, tween(900))
        }
    }
}
