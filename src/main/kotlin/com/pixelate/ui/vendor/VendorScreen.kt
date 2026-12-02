package com.pixelate.ui.vendor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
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
import kotlinx.coroutines.delay

/** A stall's station. Dark like a kitchen display so numbers stand out from across the counter. */
@Composable
fun VendorScreen(store: VendorStore) {
    val p = LocalPalette.current
    val color = stallColor(store.stall.color)
    Polling(store.tab, 4_000) {
        when (store.tab) {
            "queue" -> store.refreshQueue()
            "bookings" -> store.refreshBookings()
            else -> { store.refreshMenu(); if (store.stall.isService) store.refreshBookings() else store.refreshQueue() }
        }
    }
    LaunchedEffect(Unit) { previewLoad { store.refreshMenu() } }
    LaunchedEffect(store.notice) {
        if (store.notice != null && !Env.preview) { delay(3500); store.notice = null }
    }

    Box(Modifier.fillMaxSize().background(p.bg)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp, 44.dp).clip(RoundedCornerShape(5.dp)).background(color))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(store.stall.name, style = Type.H2, color = p.text)
                    Text(if (store.session.name == store.stall.name) store.stall.tagline.ifBlank { "Stall station" } else "Signed in as ${store.session.name}",
                        style = Type.Small, color = p.muted)
                }
                Spacer(Modifier.width(28.dp))
                Tabs(store)
                Spacer(Modifier.weight(1f))
                TodayStats(store)
                Spacer(Modifier.width(20.dp))
                Toggle(store.open, { store.switchOpen(it) }, label = if (store.open) "Open" else "Closed")
                Spacer(Modifier.width(16.dp))
                HubButton("Sign out", { store.signOut() }, kind = ButtonKind.Quiet, icon = Icons.AutoMirrored.Rounded.Logout, height = 44.dp)
            }
            if (!store.open) {
                Text(
                    "Your stall is closed: customers can't see your menu on the kiosk. Switch to Open when you're ready.",
                    style = Type.Strong, color = Hub.Ink,
                    modifier = Modifier.fillMaxWidth().background(Hub.Mango).padding(horizontal = 24.dp, vertical = 10.dp),
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 20.dp, top = 8.dp)) {
                when (store.tab) {
                    "queue" -> QueueBoard(store)
                    "register" -> Register(store)
                    "menu" -> MenuEditor(store)
                    "bookings" -> BookingsBoard(store)
                    "services" -> ServicesList(store)
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            store.notice?.let {
                Text(it, style = Type.Title, color = Hub.Ink,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Hub.Mango).padding(horizontal = 22.dp, vertical = 14.dp))
                Spacer(Modifier.height(10.dp))
            }
            ErrorBar(store.error, { store.error = null })
        }
    }
}

@Composable
private fun Tabs(store: VendorStore) {
    val tabs = if (store.stall.isService) listOf("bookings" to "Bookings", "services" to "Services")
    else listOf("queue" to "Queue", "register" to "Walk-in", "menu" to "Menu")
    val p = LocalPalette.current
    Row(Modifier.clip(RoundedCornerShape(14.dp)).background(p.surface).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        tabs.forEach { (key, label) ->
            val on = store.tab == key
            val count = if (key == "queue") store.queue?.tickets?.count { it.status == "new" } ?: 0 else 0
            Row(
                Modifier.clip(RoundedCornerShape(11.dp)).background(if (on) Hub.Mango else p.surface)
                    .clickable { store.tab = key }.pointerHoverIcon(PointerIcon.Hand)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = Type.Strong, color = if (on) Hub.Ink else p.text)
                if (count > 0) {
                    Spacer(Modifier.width(8.dp))
                    Text("$count", style = Type.Label, color = Hub.White,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Hub.Gumamela).padding(horizontal = 7.dp, vertical = 1.dp))
                }
            }
        }
    }
}

@Composable
private fun TodayStats(store: VendorStore) {
    val p = LocalPalette.current
    val stats = if (store.stall.isService) store.bookings?.today?.let {
        listOf("Done today" to "${it.done}", "Booked ahead" to "${it.upcoming}", "Sales" to peso(it.sales))
    } else store.queue?.today?.let {
        listOf("Picked up" to "${it.served}", "Sales" to peso(it.sales), "Not paid yet" to peso(it.unpaid))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        stats.orEmpty().forEach { (label, value) ->
            Column(horizontalAlignment = Alignment.End) {
                Text(value, style = Type.H3, color = p.text)
                Text(label, style = Type.Label, color = p.muted)
            }
        }
    }
}
