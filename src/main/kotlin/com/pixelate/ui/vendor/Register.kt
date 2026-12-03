package com.pixelate.ui.vendor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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

/** Walk-in register: ring up a counter order; it lands in the same queue as kiosk orders. */
@Composable
fun Register(store: VendorStore) {
    val p = LocalPalette.current
    val items = store.menu.filter { it.available && (it.stock == null || it.stock > 0) }
    var name by remember { mutableStateOf("") }
    var payment by remember { mutableStateOf("cash") }
    var ref by remember { mutableStateOf("") }
    var cash by remember { mutableStateOf("") }
    val total = store.register.entries.sumOf { (id, q) -> (store.menu.firstOrNull { it.id == id }?.priceCents ?: 0) * q }
    val received = cash.toIntOrNull()?.times(100)
    val change = received?.minus(total)

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        LazyVerticalGrid(
            GridCells.Adaptive(250.dp), Modifier.weight(1f).fillMaxHeight(),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { it.id }) { item -> RegisterKey(item, store.register[item.id] ?: 0, stallColor(store.stall.color)) { add(store, item) } }
        }
        Column(Modifier.width(380.dp).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(p.surface).padding(20.dp)) {
            Text("Walk-in order", style = Type.H2, color = p.text)
            Spacer(Modifier.height(12.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (store.register.isEmpty()) Text("Tap items on the left to ring them up.", style = Type.Body, color = p.muted)
                store.register.toList().forEach { (id, q) ->
                    val item = store.menu.firstOrNull { it.id == id } ?: return@forEach
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.name, style = Type.Strong, color = p.text)
                            Text(peso(item.priceCents * q), style = Type.Small, color = p.muted)
                        }
                        QtyStepper(q, { if (q <= 1) store.register.remove(id) else store.register[id] = q - 1 }, { add(store, item) },
                            plusEnabled = item.stock == null || q < item.stock)
                    }
                }
                Spacer(Modifier.height(6.dp))
                HubField(name, { name = it.take(40) }, "Customer name", placeholder = "Optional")
                Spacer(Modifier.height(4.dp))
                Segmented(listOf("cash" to "Cash", "gcash" to "GCash"), payment, { payment = it })
                if (payment == "cash") {
                    HubField(cash, { cash = it.filter(Char::isDigit).take(6) }, "Cash received", placeholder = "Amount in pesos", numeric = true)
                    if (change != null) Text(
                        if (change >= 0) "Change: ${peso(change)}" else "Short by ${peso(-change)}",
                        style = Type.H3, color = if (change >= 0) Hub.Mango else Hub.Gumamela,
                    )
                } else {
                    HubField(ref, { ref = it.filter(Char::isDigit).take(13) }, "GCash reference", placeholder = "13 digits")
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Total", style = Type.Title, color = p.muted, modifier = Modifier.weight(1f))
                Text(peso(total), style = Type.H1, color = p.text)
            }
            Spacer(Modifier.height(12.dp))
            HubButton(
                "Charge and send to queue",
                {
                    store.ring(name, payment, ref.takeIf { payment == "gcash" && it.isNotBlank() })
                    name = ""; cash = ""; ref = ""
                },
                Modifier.fillMaxWidth(), height = 60.dp, style = Type.Title, busy = store.charging,
                enabled = store.register.isNotEmpty() && (payment == "gcash" || change == null || change >= 0),
            )
        }
    }
}

private fun add(store: VendorStore, item: MenuItem) {
    val q = store.register[item.id] ?: 0
    if (item.stock != null && q >= item.stock) { store.error = "Only ${item.stock} ${item.name} left."; return }
    store.register[item.id] = q + 1
}

@Composable
private fun RegisterKey(item: MenuItem, qty: Int, tint: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    val p = LocalPalette.current
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().height(116.dp).pressable(source).clip(RoundedCornerShape(18.dp))
            .background(if (qty > 0) p.raised else p.surface)
            .clickable(source, indication = null, onClick = onClick).pointerHoverIcon(PointerIcon.Hand).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemPicture(item, tint, Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)), spritePadding = 8.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.fillMaxHeight().weight(1f)) {
            Text(item.name, style = Type.Title, color = p.text, maxLines = 2)
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(peso(item.priceCents), style = Type.H3, color = p.text, modifier = Modifier.weight(1f))
                if (qty > 0) Text("$qty", style = Type.H3, color = Hub.Ink,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Hub.Mango).padding(horizontal = 10.dp, vertical = 2.dp))
                else if (item.stock != null) Text("${item.stock} left", style = Type.Label, color = p.muted)
            }
        }
    }
}
