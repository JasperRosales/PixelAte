package com.pixelate.ui.counter

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelate.data.OrderStatus
import com.pixelate.ui.LocalApp
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

/** The cashier counter. Dark like the stall stations, with money in large type. */
@Composable
fun CounterScreen(store: CounterStore) {
    val p = LocalPalette.current
    val app = LocalApp.current
    Polling(Unit, 3_000) { store.refresh() }
    Polling(store.tab, 30_000) { store.refreshMenu() }
    Box(Modifier.fillMaxSize().background(p.bg)) {
        Column(Modifier.fillMaxSize()) {
            TopBar("Cashier counter", subtitle = "Signed in as ${store.session.name}", accent = Hub.Mango) {
                val waiting = store.waiting.size
                Segmented(listOf("pay" to if (waiting > 0) "To pay ($waiting)" else "To pay", "order" to "New order"), store.tab, { store.tab = it })
                Spacer(Modifier.width(8.dp))
                store.queue?.today?.let { t ->
                    Column(horizontalAlignment = Alignment.End) {
                        Text(peso(t.cash + t.gcash), style = Type.H3, color = p.text)
                        Text("${t.orders} paid today", style = Type.Label, color = p.muted)
                    }
                }
                Spacer(Modifier.width(8.dp))
                IconAction(Icons.Rounded.Lock, "Lock", app::lock)
                IconAction(Icons.AutoMirrored.Rounded.Logout, "Sign out", store::signOut)
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 20.dp)) {
                if (store.tab == "pay") PayQueue(store) else CounterOrder(store)
            }
        }
        store.receipt?.let { PaidStamp(it) { store.receipt = null } }
        ErrorBar(store.error, { store.error = null }, Modifier.align(Alignment.BottomCenter).padding(24.dp))
    }
}

/**
 * After payment: the change to hand back and the customer's queue numbers, big enough to read
 * out. The check mark lands with a bounce so the cashier knows it went through.
 */
@Composable
private fun PaidStamp(order: OrderStatus, onNext: () -> Unit) {
    val stamp = remember { Animatable(if (Env.preview) 1f else 0.3f) }
    LaunchedEffect(order.code) { stamp.animateTo(1f, spring(0.45f, 380f)) }
    Modal("Paid. Order ${order.code} is with the stalls", onNext, width = 620.dp,
        subtitle = "Tell ${order.name.ifBlank { "the customer" }} to find a seat and watch the pickup screen.") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.scale(stamp.value).size(84.dp).clip(CircleShape).background(Hub.Calamansi), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, tint = Hub.White, modifier = Modifier.size(52.dp))
            }
            Spacer(Modifier.width(22.dp))
            Column {
                Text(if (order.change != null) "Change" else "Paid by GCash", style = Type.Title, color = LocalPalette.current.muted)
                Text(order.change?.let { peso(it) } ?: peso(order.total), style = Type.Hero.copy(fontSize = 84.sp), color = Hub.Mango)
                order.received?.let { Text("Received ${peso(it)} for ${peso(order.total)}", style = Type.Strong, color = LocalPalette.current.text) }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Queue numbers", style = Type.Label, color = LocalPalette.current.muted)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            order.tickets.forEach { t ->
                val c = stallColor(t.color)
                Column(Modifier.clip(RoundedCornerShape(16.dp)).background(c).padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t.number, style = Type.Number, color = onColor(c))
                    Text(t.stall, style = Type.Label, color = onColor(c).copy(alpha = 0.85f), maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        HubButton("Next customer", onNext, Modifier.fillMaxWidth(), height = 58.dp, style = Type.Title)
    }
}
