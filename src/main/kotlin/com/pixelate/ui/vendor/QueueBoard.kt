package com.pixelate.ui.vendor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.pixelate.data.VendorTicket
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

/** New → Preparing → Ready, left to right. One big button moves a ticket to the next column. */
@Composable
fun QueueBoard(store: VendorStore) {
    val q = store.queue ?: return Loading(text = "Loading your queue")
    val color = stallColor(store.stall.color)
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Lane("New", "Tap Start when you begin", Hub.White, q.tickets.filter { it.status == "new" }, store, Modifier.weight(1f))
        Lane("Preparing", "Mark ready when it's at the counter", color, q.tickets.filter { it.status == "preparing" }, store, Modifier.weight(1f))
        Lane("Ready for pickup", "Hand over, then tap Picked up", Hub.Mango,
            q.tickets.filter { it.status == "ready" }, store, Modifier.weight(1f),
            served = q.tickets.filter { it.status == "served" }.takeLast(4).reversed())
    }
}

@Composable
private fun Lane(
    title: String, hint: String, accent: Color, tickets: List<VendorTicket>, store: VendorStore, modifier: Modifier,
    served: List<VendorTicket> = emptyList(),
) {
    val p = LocalPalette.current
    Column(modifier.fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(p.surface)) {
        Box(Modifier.fillMaxWidth().height(5.dp).background(accent))
        Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = Type.H3, color = p.text)
                Text(hint, style = Type.Small, color = p.muted)
            }
            Text("${tickets.size}", style = Type.H1, color = if (tickets.isEmpty()) p.line else accent)
        }
        LazyColumn(
            Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(tickets, key = { it.id }) { TicketCard(it, store) }
            if (tickets.isEmpty() && served.isEmpty()) item {
                Text("Nothing here right now.", style = Type.Body, color = p.muted, modifier = Modifier.padding(8.dp))
            }
            if (served.isNotEmpty()) {
                item { Text("Just picked up", style = Type.Label, color = p.muted, modifier = Modifier.padding(top = 8.dp, start = 4.dp)) }
                items(served, key = { "s${it.id}" }) { t ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.raised).padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(t.number, style = Type.H3, color = p.muted)
                        Spacer(Modifier.width(10.dp))
                        Text(t.name.ifBlank { "Walk-in" }, style = Type.Small, color = p.muted, modifier = Modifier.weight(1f))
                        HubButton("Undo", { store.act(t, "back") }, kind = ButtonKind.Quiet, height = 34.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun TicketCard(t: VendorTicket, store: VendorStore) {
    val p = LocalPalette.current
    val minutes = t.ageSec / 60
    val late = t.status != "ready" && minutes > t.prepMinutes + 5
    var confirmCancel by remember(t.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(p.raised)
            .then(if (late) Modifier.border(2.dp, Hub.Gumamela, shape) else Modifier)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t.number, style = Type.Number, color = if (t.status == "ready") Hub.Mango else p.text)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t.name.ifBlank { "Walk-in" }, style = Type.Title, color = p.text, maxLines = 1)
                Text(
                    listOfNotNull(t.table?.let { "Table ${it.removePrefix("T")}" }, when (t.channel) { "pos" -> "Walk-in"; "counter" -> "Counter"; else -> "Kiosk" })
                        .joinToString("   "),
                    style = Type.Small, color = p.muted,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(if (minutes < 1) "now" else "$minutes min", style = Type.H3, color = if (late) Hub.Gumamela else p.text)
                Text(if (late) "running late" else "waiting", style = Type.Label, color = if (late) Hub.Gumamela else p.muted)
            }
        }
        Spacer(Modifier.height(10.dp))
        t.items.forEach { line ->
            Row(Modifier.padding(vertical = 2.dp)) {
                Text("${line.qty}×", style = Type.Title, color = Hub.Mango, modifier = Modifier.width(34.dp))
                Column {
                    Text(line.name, style = Type.Title, color = p.text)
                    if (line.note.isNotBlank()) Text(line.note, style = Type.Small.copy(fontStyle = FontStyle.Italic), color = Hub.Mango)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(peso(t.subtotal), style = Type.Money, color = p.text)
            Spacer(Modifier.width(10.dp))
            when {
                t.paid -> Pill(if (t.payment == "gcash") "Paid by GCash" else "Paid", Hub.Calamansi)
                t.payment == "gcash" -> Pill("GCash ref ${t.ref ?: "missing"}", Hub.Mango)
                else -> Pill("Cash, collect on pickup", Hub.Mango)
            }
        }
        Spacer(Modifier.height(14.dp))
        val busy = t.id in store.busy
        if (confirmCancel) {
            Text("Cancel ${t.number}? Counted stock goes back on the menu.", style = Type.Strong, color = p.text)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HubButton("Keep it", { confirmCancel = false }, Modifier.weight(1f), kind = ButtonKind.Quiet, height = 44.dp)
                HubButton("Cancel ticket", { store.act(t, "cancel") }, Modifier.weight(1f), kind = ButtonKind.Danger, height = 44.dp, busy = busy)
            }
        } else {
            val (label, action, kind) = when (t.status) {
                "new" -> Triple("Start preparing", "start", ButtonKind.Primary)
                "preparing" -> Triple("Mark ready", "ready", ButtonKind.Primary)
                else -> Triple("Picked up", "serve", ButtonKind.Success)
            }
            HubButton(label, { store.act(t, action) }, Modifier.fillMaxWidth(), kind = kind, height = 56.dp, busy = busy, style = Type.Title)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t.status != "new") HubButton("Back a step", { store.act(t, "back") }, Modifier.weight(1f), kind = ButtonKind.Quiet, height = 40.dp)
                if (!t.paid) HubButton("Mark paid", { store.act(t, "paid") }, Modifier.weight(1f), kind = ButtonKind.Quiet, height = 40.dp)
                HubButton("Cancel", { confirmCancel = true }, Modifier.weight(1f), kind = ButtonKind.Quiet, height = 40.dp)
            }
        }
    }
}
