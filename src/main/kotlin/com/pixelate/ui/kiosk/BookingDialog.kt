package com.pixelate.ui.kiosk

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pixelate.data.*
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val manila = ZoneId.of("Asia/Manila")

/** Pick a day and a free time for a service, then get a booking code. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookingDialog(store: KioskStore, service: Service) {
    val stall = store.stall(service.stallId) ?: return
    val color = stallColor(stall.color)
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now(manila) }
    var day by remember { mutableStateOf(today) }
    var slots by remember { mutableStateOf<List<Slot>?>(null) }
    var picked by remember { mutableStateOf<Slot?>(null) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<Booking?>(null) }

    LaunchedEffect(day) {
        slots = null; picked = null
        slots = try { previewLoad { HubApi.slots(service.id, day) } } catch (e: HubException) { store.error = e.message; emptyList() }
    }

    val confirmed = done
    if (confirmed != null) {
        Modal("You're booked", { store.booking = null }, width = 520.dp) {
            BookingStub(confirmed, color)
            Spacer(Modifier.height(16.dp))
            Text("Show this code at ${confirmed.stall} a few minutes before your time. You pay at the studio after.",
                style = Type.Body, color = Hub.Slate)
            Spacer(Modifier.height(20.dp))
            HubButton("Done", { store.booking = null }, Modifier.fillMaxWidth(), height = 56.dp)
        }
        return
    }

    Modal(service.name, { store.booking = null }, width = 680.dp,
        subtitle = "${stall.name}   ${service.minutes} min   ${peso(service.priceCents)}") {
        Text("Day", style = Type.Label, color = Hub.Slate)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (0..6L).map { today.plusDays(it) }.forEach { d ->
                val label = when (d) {
                    today -> "Today"
                    today.plusDays(1) -> "Tomorrow"
                    else -> d.format(DateTimeFormatter.ofPattern("EEE d"))
                }
                Chip(label, selected = d == day, color = Hub.Ink) { day = d }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("Time", style = Type.Label, color = Hub.Slate)
        Spacer(Modifier.height(6.dp))
        val list = slots
        when {
            list == null -> Text("Checking free times…", style = Type.Body, color = Hub.Slate)
            list.none { it.free } -> Text(
                if (!stall.isOpen) "${stall.name} isn't taking bookings right now." else "No free times left on this day. Try the next one.",
                style = Type.Body, color = Hub.Slate,
            )
            else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                list.forEach { s -> SlotChip(s, s == picked, color) { picked = s } }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            HubField(name, { name = it.take(40) }, "Your name", Modifier.weight(1f), placeholder = "e.g. Bea")
            HubField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' }.take(13) }, "Mobile number", Modifier.weight(1f),
                placeholder = "09XX XXX XXXX", hint = "So the studio can text you if they run late.")
        }
        Spacer(Modifier.height(22.dp))
        val chosen = picked
        HubButton(
            if (chosen == null) "Pick a time" else "Book ${chosen.label}",
            {
                if (chosen != null) scope.launch {
                    busy = true
                    try { done = HubApi.book(service.id, chosen.start, name, phone) }
                    catch (e: HubException) {
                        store.error = e.message
                        slots = runCatching { HubApi.slots(service.id, day) }.getOrNull() ?: slots
                    } finally { busy = false }
                }
            },
            Modifier.fillMaxWidth(), enabled = chosen != null && name.isNotBlank(), busy = busy, height = 60.dp, style = Type.Title,
        )
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, color: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.clip(shape).background(if (selected) color else Hub.White)
            .border(1.dp, if (selected) color else PaperPalette.line, shape)
            .clickable(onClick = onClick).pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) { Text(text, style = Type.Strong, color = if (selected) onColor(color) else Hub.Ink) }
}

@Composable
private fun SlotChip(slot: Slot, selected: Boolean, color: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.width(104.dp).clip(shape)
            .background(when { selected -> color; slot.free -> Hub.White; else -> PaperPalette.raised })
            .border(1.dp, if (selected) color else PaperPalette.line, shape)
            .clickable(enabled = slot.free, onClick = onClick)
            .pointerHoverIcon(if (slot.free) PointerIcon.Hand else PointerIcon.Default)
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val fg = when { selected -> onColor(color); slot.free -> Hub.Ink; else -> Hub.Slate.copy(alpha = 0.6f) }
        Text(slot.label, style = Type.Strong, color = fg, textAlign = TextAlign.Center)
        Text(if (slot.free) (if (slot.left == 1) "1 chair left" else "Open") else "Taken", style = Type.Label, color = fg.copy(alpha = 0.8f))
    }
}

/** Booking confirmation styled like the order ticket, in the stall's colour. */
@Composable
fun BookingStub(b: Booking, color: Color) {
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().clip(TicketPieceShape(false, true)).background(color).padding(24.dp)) {
            Text("Booking code", style = Type.Strong, color = onColor(color).copy(alpha = 0.85f))
            Text(b.code, style = Type.Hero, color = onColor(color))
        }
        val shape = TicketPieceShape(true, false)
        Column(Modifier.fillMaxWidth().clip(shape).background(Hub.White).border(1.dp, PaperPalette.line, shape)) {
            Perforation(PaperPalette.line)
            Column(Modifier.padding(24.dp)) {
                Text(b.service, style = Type.H3, color = Hub.Ink)
                Spacer(Modifier.height(4.dp))
                Text("${b.day}, ${b.time} to ${b.until}", style = Type.Title, color = Hub.Ink)
                Spacer(Modifier.height(4.dp))
                Text("${b.stall}   for ${b.name}   ${peso(b.price)}", style = Type.Body, color = Hub.Slate)
            }
        }
    }
}
