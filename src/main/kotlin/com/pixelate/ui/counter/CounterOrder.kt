package com.pixelate.ui.counter

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import com.pixelate.data.MenuItem
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

/**
 * Ringing up a walk-up customer, POS style: stall tabs on the left, a picture key per item,
 * the order on the right, then the tender pad.
 */
@Composable
fun CounterOrder(store: CounterStore) {
    val p = LocalPalette.current
    var name by remember { mutableStateOf("") }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.width(200.dp).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            store.stalls.forEach { s ->
                val color = stallColor(s.color)
                val on = store.focus == s.id
                val bg by animateColorAsState(if (on) color else p.surface)
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(bg)
                        .clickable { store.focus = s.id }.pointerHoverIcon(PointerIcon.Hand).padding(14.dp)
                ) {
                    Text(s.name, style = Type.H3, color = if (on) onColor(color) else p.text, maxLines = 2)
                    Text(if (s.isOpen) "${store.sellable(s.id).size} items" else "Closed", style = Type.Small,
                        color = if (on) onColor(color).copy(alpha = 0.8f) else p.muted)
                }
            }
        }
        val stall = store.stalls.firstOrNull { it.id == store.focus }
        val color = stall?.let { stallColor(it.color) } ?: Hub.Mango
        LazyVerticalGrid(
            GridCells.Adaptive(170.dp), Modifier.weight(1f).fillMaxHeight(),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(store.sellable(store.focus), key = { it.id }) { item -> ItemKey(item, store.cart[item.id] ?: 0, color) { store.add(item) } }
        }
        Column(Modifier.width(360.dp).fillMaxHeight().clip(RoundedCornerShape(26.dp)).background(p.surface).padding(20.dp)) {
            Text("Counter order", style = Type.H2, color = p.text)
            Text("Paid here, so it goes straight to the stalls.", style = Type.Small, color = p.muted)
            Spacer(Modifier.height(12.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (store.cart.isEmpty()) Text("Tap items on the left to ring them up. You can mix stalls.", style = Type.Body, color = p.muted)
                store.cart.toList().forEach { (id, q) ->
                    val item = store.menu.firstOrNull { it.id == id } ?: return@forEach
                    val c = store.stalls.firstOrNull { it.id == item.stallId }?.let { stallColor(it.color) } ?: Hub.Mango
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ItemPicture(item, c, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)), spritePadding = 4.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.name, style = Type.Strong, color = p.text, maxLines = 1)
                            Text(peso(item.priceCents * q), style = Type.Small, color = p.muted)
                        }
                        QtyStepper(q, { store.remove(item) }, { store.add(item) }, plusEnabled = item.stock == null || q < item.stock)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            HubField(name, { name = it.take(40) }, "Name to call out", placeholder = "Optional")
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Total", style = Type.Title, color = p.muted, modifier = Modifier.weight(1f))
                RollingText(peso(store.cartTotal), Type.H1, p.text)
            }
            Spacer(Modifier.height(12.dp))
            HubButton("Take payment", { store.tendering = true }, Modifier.fillMaxWidth(), height = 60.dp, style = Type.Title,
                enabled = store.cart.isNotEmpty())
            if (store.cart.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                HubButton("Clear order", { store.cart.clear() }, Modifier.fillMaxWidth(), kind = ButtonKind.Quiet, height = 42.dp)
            }
        }
    }
    if (store.tendering) {
        Modal("Take payment", { store.tendering = false }, width = 860.dp, subtitle = "${store.cart.values.sum()} items for ${name.ifBlank { "a walk-up customer" }}") {
            Tender(store.cartTotal, "cash", null, store.busy, Modifier.fillMaxWidth().height(470.dp), wide = true) { pay, received, ref ->
                store.ring(name, pay, received, ref); name = ""
            }
        }
    }
}

@Composable
private fun ItemKey(item: MenuItem, qty: Int, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (qty > 0) p.raised else p.surface)
    Column(
        Modifier.fillMaxWidth().height(190.dp).pressable(source).clip(RoundedCornerShape(20.dp)).background(bg)
            .clickable(source, indication = null, onClick = onClick).pointerHoverIcon(PointerIcon.Hand)
    ) {
        Box(Modifier.fillMaxWidth().height(96.dp)) {
            ItemPicture(item, color, Modifier.fillMaxSize(), spritePadding = 12.dp)
            if (qty > 0) Text("$qty", style = Type.H3, color = Hub.Ink,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(10.dp)).background(Hub.Mango)
                    .padding(horizontal = 10.dp, vertical = 2.dp))
        }
        Column(Modifier.padding(12.dp)) {
            Text(item.name, style = Type.Strong, color = p.text, maxLines = 2)
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(peso(item.priceCents), style = Type.H3, color = p.text, modifier = Modifier.weight(1f))
                if (item.stock != null) Text("${item.stock} left", style = Type.Label, color = p.muted)
            }
        }
    }
}
