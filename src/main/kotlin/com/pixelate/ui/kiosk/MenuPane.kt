package com.pixelate.ui.kiosk

import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
        GridCells.Adaptive(232.dp), modifier, state = grid,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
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
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().height(186.dp).clip(shape).background(Hub.White)
            .border(if (qty > 0) 2.dp else 1.dp, if (qty > 0) color else PaperPalette.line, shape)
            .clickable { store.add(item) }.pointerHoverIcon(PointerIcon.Hand)
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item.category, style = Type.Label, color = color.darker(0.8f), modifier = Modifier.weight(1f))
            if (item.stock != null && item.stock <= 5) Pill("${item.stock} left", Hub.Gumamela)
        }
        Spacer(Modifier.height(6.dp))
        Text(item.name, style = Type.Title, color = Hub.Ink, maxLines = 2)
        Spacer(Modifier.height(4.dp))
        Text(item.description, style = Type.Small, color = Hub.Slate, maxLines = 2)
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(peso(item.priceCents), style = Type.H3, color = Hub.Ink, modifier = Modifier.weight(1f))
            if (qty == 0) {
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(Hub.Mango)
                        .clickable { store.add(item) }.pointerHoverIcon(PointerIcon.Hand),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Add, "Add ${item.name}", tint = Hub.Ink) }
            } else {
                QtyStepper(qty, { store.remove(item) }, { store.add(item) }, plusEnabled = item.stock == null || qty < item.stock)
            }
        }
    }
}

@Composable
private fun ServiceCard(service: Service, stall: Stall, onBook: () -> Unit) {
    val color = stallColor(stall.color)
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().height(186.dp).clip(shape).background(Hub.White).border(1.dp, PaperPalette.line, shape)
            .clickable(onClick = onBook).pointerHoverIcon(PointerIcon.Hand).padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Schedule, null, tint = color, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("${service.minutes} min", style = Type.Label, color = color.darker(0.8f))
        }
        Spacer(Modifier.height(6.dp))
        Text(service.name, style = Type.Title, color = Hub.Ink, maxLines = 2)
        Spacer(Modifier.height(4.dp))
        Text(service.description, style = Type.Small, color = Hub.Slate, maxLines = 2)
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(peso(service.priceCents), style = Type.H3, color = Hub.Ink, modifier = Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(color).padding(horizontal = 14.dp, vertical = 9.dp)
            ) { Text("Book a time", style = Type.Strong, color = onColor(color)) }
        }
    }
}

