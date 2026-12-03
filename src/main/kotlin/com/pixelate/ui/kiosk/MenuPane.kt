package com.pixelate.ui.kiosk

import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import com.pixelate.data.MenuItem
import com.pixelate.data.Service
import com.pixelate.data.Stall
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

@Composable
fun MenuPane(store: KioskStore, modifier: Modifier) {
    val shown = store.stalls.filter { store.focus == null || it.id == store.focus }
    val sellable = store.sellable()
    val grid = rememberLazyGridState()
    LaunchedEffect(store.focus) { grid.scrollToItem(0) }

    LazyVerticalGrid(
        GridCells.Adaptive(220.dp), modifier, state = grid,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 24.dp),
    ) {
        shown.forEachIndexed { index, stall ->
            item(key = "head-${stall.id}", span = { GridItemSpan(maxLineSpan) }) {
                StallHeader(stall, first = index == 0)
            }
            if (!stall.isOpen) {
                item(key = "closed-${stall.id}", span = { GridItemSpan(maxLineSpan) }) {
                    Text("${stall.name} is closed right now. Its menu comes back when it opens (${stall.hours}).",
                        style = Type.Body, color = Hub.Slate)
                }
            } else if (stall.isService) {
                val list = store.services.filter { it.stallId == stall.id && it.available }
                list.forEach { s -> item(key = "svc-${s.id}") { ServiceCard(s, stall) { store.booking = s } } }
            } else {
                val list = sellable.filter { it.stallId == stall.id }
                if (list.isEmpty()) {
                    item(key = "none-${stall.id}", span = { GridItemSpan(maxLineSpan) }) {
                        Text("Everything here is sold out for now.", style = Type.Body, color = Hub.Slate)
                    }
                }
                list.forEach { item -> item(key = "item-${item.id}") { ItemCard(item, stall, store) } }
            }
        }
    }
}

@Composable
private fun StallHeader(stall: Stall, first: Boolean) {
    Row(Modifier.fillMaxWidth().padding(top = if (first) 0.dp else 18.dp), verticalAlignment = Alignment.Bottom) {
        Text(stall.name, style = Type.H2, color = stallColor(stall.color).darker(0.85f))
        Spacer(Modifier.width(14.dp))
        Text(stall.tagline, style = Type.Body, color = Hub.Slate, modifier = Modifier.padding(bottom = 3.dp).weight(1f))
        Text(stall.hours, style = Type.Small, color = Hub.Slate, modifier = Modifier.padding(bottom = 4.dp))
    }
}

@Composable
private fun ItemCard(item: MenuItem, stall: Stall, store: KioskStore) {
    val qty = store.tray[item.id] ?: 0
    val color = stallColor(stall.color)
    val shape = RoundedCornerShape(22.dp)
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val ring by animateColorAsState(if (qty > 0) color else Color.Transparent)
    val lift by animateDpAsState(if (hovered || qty > 0) 14.dp else 4.dp)
    Column(
        Modifier.fillMaxWidth().height(268.dp).pressable(source).lifted(lift, shape).clip(shape).background(Hub.White)
            .border(3.dp, ring, shape)
            .hoverable(source).clickable(source, indication = null) { store.add(item) }.pointerHoverIcon(PointerIcon.Hand)
    ) {
        Box(Modifier.fillMaxWidth().height(124.dp)) {
            ItemPicture(item, color, Modifier.fillMaxSize(), spritePadding = 16.dp)
            Row(Modifier.align(Alignment.TopStart).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(item.category, style = Type.Label, color = color.darker(0.7f),
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Hub.White.copy(alpha = 0.92f)).padding(horizontal = 9.dp, vertical = 3.dp))
                if (item.stock != null && item.stock <= 5) Pill("${item.stock} left", Hub.Gumamela, filled = true)
            }
            QtyBadge(qty, Modifier.align(Alignment.TopEnd).padding(10.dp))
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).weight(1f)) {
            Text(item.name, style = Type.Title, color = Hub.Ink, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(item.description, style = Type.Small, color = Hub.Slate, maxLines = 2)
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(peso(item.priceCents), style = Type.H2, color = Hub.Ink, modifier = Modifier.weight(1f))
                if (qty == 0) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(Hub.Mango)
                            .clickable { store.add(item) }.pointerHoverIcon(PointerIcon.Hand),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Add, "Add ${item.name}", tint = Hub.Ink) }
                } else {
                    QtyStepper(qty, { store.remove(item) }, { store.add(item) }, plusEnabled = item.stock == null || qty < item.stock)
                }
            }
        }
    }
}

/** How many are in the tray; pops each time the number changes. */
@Composable
private fun QtyBadge(qty: Int, modifier: Modifier) {
    AnimatedVisibility(qty > 0, modifier, enter = scaleIn(spring(0.5f)) + fadeIn(), exit = scaleOut() + fadeOut()) {
        val pop = remember { Animatable(1f) }
        LaunchedEffect(qty) { if (!Env.preview) { pop.snapTo(1.25f); pop.animateTo(1f, spring(0.45f, 600f)) } }
        Box(
            Modifier.scale(pop.value).size(36.dp).clip(CircleShape).background(Hub.Ink),
            contentAlignment = Alignment.Center,
        ) { Text("$qty", style = Type.H3, color = Hub.Mango) }
    }
}

@Composable
private fun ServiceCard(service: Service, stall: Stall, onBook: () -> Unit) {
    val color = stallColor(stall.color)
    val shape = RoundedCornerShape(22.dp)
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val lift by animateDpAsState(if (hovered) 14.dp else 4.dp)
    Column(
        Modifier.fillMaxWidth().height(268.dp).pressable(source).lifted(lift, shape).clip(shape).background(Hub.White)
            .hoverable(source).clickable(source, indication = null, onClick = onBook).pointerHoverIcon(PointerIcon.Hand)
    ) {
        Box(Modifier.fillMaxWidth().height(124.dp)) {
            ServicePicture(service, color, Modifier.fillMaxSize(), spritePadding = 16.dp)
            Row(Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(50)).background(Hub.White.copy(alpha = 0.92f))
                .padding(horizontal = 9.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Schedule, null, tint = color.darker(0.7f), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text("${service.minutes} min", style = Type.Label, color = color.darker(0.7f))
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).weight(1f)) {
            Text(service.name, style = Type.Title, color = Hub.Ink, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(service.description, style = Type.Small, color = Hub.Slate, maxLines = 2)
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(peso(service.priceCents), style = Type.H2, color = Hub.Ink, modifier = Modifier.weight(1f))
                Box(Modifier.clip(RoundedCornerShape(14.dp)).background(color).padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text("Book a time", style = Type.Strong, color = onColor(color))
                }
            }
        }
    }
}
