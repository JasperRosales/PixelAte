package com.pixelate.ui.vendor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import com.pixelate.data.Service
import com.pixelate.data.VendorBooking
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*
import java.time.format.DateTimeFormatter

/** The service stall's day: who is coming when, with one tap to start, finish or mark a no-show. */
@Composable
fun BookingsBoard(store: VendorStore) {
    val p = LocalPalette.current
    var walkIn by remember { mutableStateOf(false) }
    val today = remember { store.day }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Segmented(
                    (0..3L).map { today.plusDays(it) }.map { d ->
                        d to when (d) { today -> "Today"; today.plusDays(1) -> "Tomorrow"; else -> d.format(DateTimeFormatter.ofPattern("EEE d")) }
                    },
                    store.day, { store.day = it; store.bookings = null },
                )
                Spacer(Modifier.weight(1f))
                if (store.day == today) HubButton("Add walk-in", { walkIn = true }, icon = Icons.Rounded.Add)
            }
            Spacer(Modifier.height(14.dp))
            val b = store.bookings
            when {
                b == null -> Loading(text = "Loading bookings")
                b.bookings.isEmpty() -> EmptyState("No bookings on this day", "Customers book from the kiosk. Walk-ins can be added from Today.")
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(b.bookings, key = { it.id }) { BookingRow(it, store) }
                }
            }
        }
        if (walkIn) WalkInDialog(store) { walkIn = false }
    }
    LaunchedEffect(store.day) { if (store.bookings == null) previewLoad { store.refreshBookings() } }
    @Suppress("UNUSED_EXPRESSION") p
}

@Composable
private fun BookingRow(b: VendorBooking, store: VendorStore) {
    val p = LocalPalette.current
    val (label, color) = statusLook(b.status)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (b.status == "in_service") p.raised else p.surface)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(130.dp)) {
            Text(b.time, style = Type.H3, color = p.text)
            Text("to ${b.until}", style = Type.Small, color = p.muted)
        }
        Column(Modifier.weight(1f)) {
            Text(b.name, style = Type.Title, color = p.text)
            Text("${b.service}   ${peso(b.price)}   ${b.phone.ifBlank { "no number" }}   ${b.code}", style = Type.Small, color = p.muted)
        }
        Pill(label, color)
        Spacer(Modifier.width(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (b.status) {
                "booked" -> {
                    HubButton("No-show", { store.setBooking(b, "no_show") }, kind = ButtonKind.Quiet, height = 44.dp)
                    HubButton("Start", { store.setBooking(b, "in_service") }, height = 44.dp)
                }
                "in_service" -> HubButton("Done", { store.setBooking(b, "done") }, kind = ButtonKind.Success, height = 44.dp)
                else -> HubButton("Undo", { store.setBooking(b, "booked") }, kind = ButtonKind.Quiet, height = 44.dp)
            }
        }
    }
}

private fun statusLook(status: String): Pair<String, Color> = when (status) {
    "booked" -> "Booked" to Color(0xFF7FB2E5)
    "in_service" -> "In the chair" to Hub.Mango
    "done" -> "Done" to Hub.Calamansi
    "no_show" -> "No-show" to Hub.Gumamela
    else -> "Cancelled" to Hub.Slate
}

@Composable
private fun WalkInDialog(store: VendorStore, onClose: () -> Unit) {
    var service by remember { mutableStateOf(store.services.firstOrNull { it.available }) }
    var name by remember { mutableStateOf("") }
    Modal("Add a walk-in", onClose, width = 560.dp, subtitle = "Starts now if a chair is free.") {
        Text("Service", style = Type.Label, color = LocalPalette.current.muted)
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            store.services.filter { it.available }.forEach { s ->
                val on = s == service
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) Hub.Ink else Hub.White)
                        .clickable { service = s }.pointerHoverIcon(PointerIcon.Hand).padding(14.dp),
                ) {
                    Text(s.name, style = Type.Strong, color = if (on) Hub.White else Hub.Ink, modifier = Modifier.weight(1f))
                    Text("${s.minutes} min   ${peso(s.priceCents)}", style = Type.Small, color = if (on) Hub.MangoWash else Hub.Slate)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        HubField(name, { name = it.take(40) }, "Customer name")
        Spacer(Modifier.height(20.dp))
        HubButton("Start now", { service?.let { store.walkIn(it, name, onClose) } }, Modifier.fillMaxWidth(),
            enabled = service != null && name.isNotBlank())
    }
}

/** Service stall's price list: switch services on or off for the day. */
@Composable
fun ServicesList(store: VendorStore) {
    val p = LocalPalette.current
    Column {
        Text("Services", style = Type.H2, color = p.text)
        Text("Switched-off services disappear from the kiosk. Existing bookings stay.", style = Type.Body, color = p.muted)
        Spacer(Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            store.services.forEach { s: Service ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Toggle(s.available, { store.toggleService(s, it) })
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.name, style = Type.Title, color = if (s.available) p.text else p.muted)
                        Text(s.description, style = Type.Small, color = p.muted)
                    }
                    Text("${s.minutes} min", style = Type.Strong, color = p.muted, modifier = Modifier.width(80.dp))
                    Text(peso(s.priceCents), style = Type.H3, color = p.text)
                }
            }
        }
    }
}
