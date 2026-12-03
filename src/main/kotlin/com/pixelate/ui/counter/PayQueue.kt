package com.pixelate.ui.counter

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelate.data.OrderStatus
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

/** Kiosk orders waiting to pay: pick one on the left, check it in the middle, take the money on the right. */
@Composable
fun PayQueue(store: CounterStore) {
    val q = store.queue ?: return Loading(text = "Loading the counter")
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.width(330.dp).fillMaxHeight()) {
            Text("Waiting to pay", style = Type.H3, color = LocalPalette.current.text)
            Text("Oldest first. Ask for the code on their screen.", style = Type.Small, color = LocalPalette.current.muted)
            Spacer(Modifier.height(10.dp))
            if (q.waiting.isEmpty()) {
                EmptyState("No one waiting", "Kiosk orders show up here the moment they're placed. For a walk-up customer, use New order.")
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(q.waiting, key = { it.code }) { o -> WaitingCard(o, o.code == store.selected, Modifier.animateItem()) { store.selected = o.code } }
            }
        }
        val order = store.current
        if (order == null) {
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                EmptyState("Pick an order", "Its items and total appear here, with the pad to take payment.")
            }
        } else {
            OrderDetail(order, store, Modifier.weight(1f).fillMaxHeight())
            Tender(order.total, order.payment, order.ref, store.busy, Modifier.width(400.dp).fillMaxHeight()) { pay, received, ref ->
                store.settle(order, pay, received, ref)
            }
        }
    }
}

@Composable
private fun WaitingCard(o: OrderStatus, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val bg by animateColorAsState(if (selected) Hub.Mango else p.surface)
    val fg = if (selected) Hub.Ink else p.text
    val urgent = o.expiresInSec < 5 * 60
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(bg)
            .clickable(onClick = onClick).pointerHoverIcon(PointerIcon.Hand).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(o.code, style = Type.H1.copy(letterSpacing = 2.sp), color = fg, modifier = Modifier.weight(1f))
            Text(peso(o.total), style = Type.H2, color = fg)
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(listOfNotNull(o.name.ifBlank { null }, o.table?.let { "Table ${it.removePrefix("T")}" }).joinToString(", "),
                style = Type.Strong, color = fg, modifier = Modifier.weight(1f), maxLines = 1)
            Pill(if (o.payment == "gcash") "GCash" else "Cash", if (selected) Hub.Ink else Hub.Mango, filled = selected)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Placed ${o.placedAt}. " + if (urgent) "Released in ${o.expiresInSec / 60 + 1} min" else "${o.ageSec / 60} min ago",
            style = Type.Small, color = if (urgent && !selected) Hub.Gumamela else fg.copy(alpha = 0.75f),
        )
    }
}

@Composable
private fun OrderDetail(order: OrderStatus, store: CounterStore, modifier: Modifier) {
    val p = LocalPalette.current
    var confirmRelease by remember(order.code) { mutableStateOf(false) }
    Column(modifier.clip(RoundedCornerShape(26.dp)).background(p.surface).padding(24.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("Order code", style = Type.Strong, color = p.muted)
                Text(order.code, style = Type.Hero.copy(letterSpacing = 4.sp), color = Hub.Mango)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(order.name.ifBlank { "No name" }, style = Type.H2, color = p.text)
                Text(order.table?.let { "Table ${it.removePrefix("T")}" } ?: "No table", style = Type.Small, color = p.muted)
            }
        }
        Spacer(Modifier.height(16.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            order.tickets.forEach { t ->
                val color = stallColor(t.color)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.raised).padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StallDot(color)
                        Spacer(Modifier.width(8.dp))
                        Text(t.stall, style = Type.Strong, color = p.text, modifier = Modifier.weight(1f))
                        Text(t.number, style = Type.H3, color = p.muted)
                    }
                    t.items.forEach { line ->
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val item = store.menu.firstOrNull { it.id == line.itemId }
                            val pic = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
                            if (item != null) ItemPicture(item, color, pic, spritePadding = 4.dp)
                            else ArtTile(FoodArt.pick(null, line.name), color, pic, spritePadding = 4.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("${line.qty}×", style = Type.Title, color = Hub.Mango, modifier = Modifier.width(34.dp))
                            Column(Modifier.weight(1f)) {
                                Text(line.name, style = Type.Title, color = p.text)
                                if (line.note.isNotBlank()) Text(line.note, style = Type.Small, color = p.muted)
                            }
                            Text(peso(line.price * line.qty), style = Type.Money, color = p.text)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (confirmRelease) {
                Text("Release ${order.code}? Its items go back on sale.", style = Type.Strong, color = p.text, modifier = Modifier.weight(1f))
                HubButton("Keep it", { confirmRelease = false }, kind = ButtonKind.Quiet, height = 44.dp)
                Spacer(Modifier.width(8.dp))
                HubButton("Release", { store.release(order) }, kind = ButtonKind.Danger, height = 44.dp, busy = store.busy)
            } else {
                Text("Total", style = Type.Title, color = p.muted, modifier = Modifier.weight(1f))
                HubButton("Release unpaid", { confirmRelease = true }, kind = ButtonKind.Quiet, height = 44.dp)
                Spacer(Modifier.width(14.dp))
                Text(peso(order.total), style = Type.H1, color = p.text)
            }
        }
    }
}
