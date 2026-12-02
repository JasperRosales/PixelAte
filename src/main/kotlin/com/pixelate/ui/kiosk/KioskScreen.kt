package com.pixelate.ui.kiosk

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

/** The self-order kiosk: stalls on the left, menu in the middle, the shared tray on the right. */
@Composable
fun KioskScreen(store: KioskStore) {
    Polling(Unit, 30_000) { store.refresh() }

    val ticket = store.ticket
    Box(Modifier.fillMaxSize().background(Hub.Paper)) {
        if (ticket != null) {
            TicketScreen(store, ticket)
        } else {
            Column(Modifier.fillMaxSize()) {
                KioskHeader(store)
                if (!store.loaded) Loading(text = "Opening the menu")
                else Row(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
                    StallRail(store, Modifier.width(250.dp).fillMaxHeight())
                    Spacer(Modifier.width(20.dp))
                    MenuPane(store, Modifier.weight(1f).fillMaxHeight())
                    Spacer(Modifier.width(20.dp))
                    TrayPane(store, Modifier.width(350.dp).fillMaxHeight())
                }
            }
        }
        store.booking?.let { BookingDialog(store, it) }
        if (store.checkingOut) CheckoutDialog(store)
        if (store.tracking) TrackDialog(store)
        ErrorBar(store.error, { store.error = null }, Modifier.align(Alignment.BottomCenter).padding(24.dp))
    }
}

@Composable
private fun KioskHeader(store: KioskStore) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Wordmark()
        Spacer(Modifier.width(24.dp))
        Text(
            "Order from every stall at City Hub. One tray, one ticket.",
            style = Type.Title, color = Hub.Slate, modifier = Modifier.weight(1f),
        )
        HubButton("Track my order", { store.tracking = true }, kind = ButtonKind.Quiet, icon = Icons.Rounded.ConfirmationNumber)
    }
}

@Composable
private fun StallRail(store: KioskStore, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RailEntry("Every stall", "See all menus together", Hub.Ink, store.focus == null, open = true) { store.focus = null }
        store.stalls.forEach { s ->
            RailEntry(
                s.name,
                if (s.isService) "Book a time" else s.tagline,
                stallColor(s.color), store.focus == s.id, s.isOpen,
            ) { store.focus = s.id }
        }
    }
}

@Composable
private fun RailEntry(title: String, subtitle: String, color: androidx.compose.ui.graphics.Color, selected: Boolean, open: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (selected) color else Hub.White)
            .then(if (selected) Modifier else Modifier.border(1.dp, PaperPalette.line, shape))
            .clickable(onClick = onClick).pointerHoverIcon(PointerIcon.Hand)
            .height(IntrinsicSize.Min),
    ) {
        Box(Modifier.width(8.dp).fillMaxHeight().background(color))
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            val fg = if (selected) onColor(color) else Hub.Ink
            Text(title, style = Type.H3, color = fg)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = Type.Small, color = if (selected) fg.copy(alpha = 0.85f) else Hub.Slate)
            if (!open) {
                Spacer(Modifier.height(6.dp))
                Pill("Closed now", Hub.Gumamela, filled = selected)
            }
        }
    }
}
