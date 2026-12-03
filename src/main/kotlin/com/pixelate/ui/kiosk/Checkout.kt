package com.pixelate.ui.kiosk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

@Composable
fun CheckoutDialog(store: KioskStore) {
    var name by remember { mutableStateOf("") }
    var table by remember { mutableStateOf("") }
    var payment by remember { mutableStateOf("cash") }
    val groups = store.trayByStall()
    val ready = name.isNotBlank()

    Modal("Almost done", { store.checkingOut = false }, width = 640.dp,
        subtitle = "Pay at the counter next. Each stall starts cooking once you've paid.") {
        // Summary per stall, so the customer sees the split before paying.
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Hub.White).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            groups.forEach { (stall, lines) ->
                val color = stallColor(stall.color)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ItemPicture(lines.first().first, color, Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)), spritePadding = 5.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stall.name, style = Type.Strong, color = Hub.Ink)
                        Text(lines.joinToString(", ") { "${it.second}× ${it.first.name}" }, style = Type.Small, color = Hub.Slate, maxLines = 1)
                    }
                    Text(peso(lines.sumOf { it.first.priceCents * it.second }), style = Type.Money, color = Hub.Ink)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            HubField(name, { name = it.take(40) }, "Name to call out", Modifier.weight(1.6f), placeholder = "e.g. Ana")
            HubField(table, { table = it.filter(Char::isLetterOrDigit).take(4) }, "Table number", Modifier.weight(1f),
                placeholder = "Optional")
        }
        Spacer(Modifier.height(18.dp))
        Text("How will you pay at the counter?", style = Type.Label, color = Hub.Slate)
        Spacer(Modifier.height(6.dp))
        Segmented(listOf("cash" to "Cash", "gcash" to "GCash"), payment, { payment = it })
        Spacer(Modifier.height(10.dp))
        Text(
            if (payment == "cash") "Show your order code at the counter and pay ${peso(store.trayTotal)}. The cashier gives your change."
            else "Show your order code at the counter, pay ${peso(store.trayTotal)} to the City Hub GCash QR, and show the cashier your receipt.",
            style = Type.Body, color = Hub.Slate,
        )
        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            HubButton("Back to menu", { store.checkingOut = false }, kind = ButtonKind.Quiet)
            Spacer(Modifier.weight(1f))
            HubButton(
                "Place order  ${peso(store.trayTotal)}",
                { store.place(name, table.takeIf { it.isNotBlank() }?.let { "T" + it.padStart(2, '0') }, payment) },
                enabled = ready, busy = store.placing, height = 60.dp, style = Type.Title,
            )
        }
        if (!ready) {
            Spacer(Modifier.height(10.dp))
            Text("Add a name so the stalls can call you.", style = Type.Small, color = Hub.Slate, modifier = Modifier.align(Alignment.End))
        }
    }
}

@Composable
fun TrackDialog(store: KioskStore) {
    var code by remember { mutableStateOf("") }
    var notFound by remember { mutableStateOf(false) }
    Modal("Track my order", { store.tracking = false }, width = 480.dp,
        subtitle = "Type the 4-letter code at the top of your ticket.") {
        HubField(code, { code = it.uppercase().filter(Char::isLetterOrDigit).take(5); notFound = false }, "Order code",
            placeholder = "e.g. K7QA", onDone = { store.track(code) { notFound = true } })
        if (notFound) {
            Spacer(Modifier.height(8.dp))
            Text("No order has that code. Check the letters and try again.", style = Type.Small, color = Hub.Gumamela)
        }
        Spacer(Modifier.height(20.dp))
        HubButton("Show my ticket", { store.track(code) { notFound = true } }, Modifier.fillMaxWidth(), enabled = code.length >= 4)
    }
}
