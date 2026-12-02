package com.pixelate.ui.kiosk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pixelate.data.OrderStatus
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*
import kotlinx.coroutines.delay

private const val RESET_SECONDS = 90

/** After ordering: the live ticket, refreshed every few seconds, then back to the menu for the next person. */
@Composable
fun TicketScreen(store: KioskStore, order: OrderStatus) {
    Polling(order.code, 4_000) { store.refreshTicket() }
    var left by remember(order.code) { mutableStateOf(RESET_SECONDS) }
    LaunchedEffect(order.code) {
        if (Env.preview) return@LaunchedEffect
        while (left > 0) { delay(1_000); left-- }
        store.reset()
    }

    Row(Modifier.fillMaxSize().padding(32.dp)) {
        Box(Modifier.weight(1.15f).fillMaxHeight().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            OrderTicket(order, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.width(36.dp))
        Column(Modifier.weight(0.85f).fillMaxHeight()) {
            Text(if (order.allDone) "All picked up" else "You're in line", style = Type.H1, color = Hub.Ink)
            Spacer(Modifier.height(6.dp))
            Text(
                "Take a photo of your code, or type it in Track my order on any kiosk.",
                style = Type.Body, color = Hub.Slate,
            )
            Spacer(Modifier.height(28.dp))
            // A real sequence, so numbered steps.
            Step(1, "Find a seat", "Each stall works on its part at the same time.")
            Step(2, "Watch the pickup screen", "Your numbers move to Ready, and the strip on this ticket turns mango.")
            Step(3, "Collect at each stall",
                if (order.payment == "cash") "Show your queue number and pay that stall its part." else "Show your queue number. GCash orders are already paid.")
            Spacer(Modifier.weight(1f))
            HubButton("Start a new order", { store.reset() }, Modifier.fillMaxWidth(), height = 64.dp, style = Type.Title)
            Spacer(Modifier.height(10.dp))
            Text(
                "This screen goes back to the menu in $left s.",
                style = Type.Small, color = Hub.Slate, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Step(n: Int, title: String, body: String) {
    Row(Modifier.padding(bottom = 22.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Hub.Ink), contentAlignment = Alignment.Center) {
            Text("$n", style = Type.H3, color = Hub.Mango)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.Title, color = Hub.Ink)
            Spacer(Modifier.height(2.dp))
            Text(body, style = Type.Body, color = Hub.Slate)
        }
    }
}

