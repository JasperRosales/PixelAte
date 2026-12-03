package com.pixelate.ui.kiosk

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelate.data.OrderStatus
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*
import kotlinx.coroutines.delay

private const val RESET_SECONDS = 90

/** After ordering: what to do next, then the live ticket. Goes back to the menu for the next person. */
@Composable
fun TicketScreen(store: KioskStore, order: OrderStatus) {
    Polling(order.code, 4_000) { store.refreshTicket() }
    var left by remember(order.code) { mutableStateOf(RESET_SECONDS) }
    LaunchedEffect(order.code) {
        if (Env.preview) return@LaunchedEffect
        while (left > 0) { delay(1_000); left-- }
        store.reset()
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(
            if (order.waiting) "Take your code to the counter" else if (order.allDone) "All picked up" else "You're in line",
            subtitle = "Order ${order.code} for ${order.name.ifBlank { "you" }}",
            lead = { PixelMark(40.dp) },
        )
        Row(Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, bottom = 28.dp)) {
            Column(Modifier.weight(0.85f).fillMaxHeight()) {
                AnimatedContent(order.waiting, transitionSpec = { fadeIn() + scaleIn(initialScale = 0.96f) togetherWith fadeOut() }) { waiting ->
                    if (waiting) PayCard(order) else PaidCard(order)
                }
                Spacer(Modifier.height(24.dp))
                // A real sequence, so numbered steps.
                Step(1, "Pay at the counter", if (order.waiting) "Show the code above. Cash or GCash." else "Paid. Thank you!", done = !order.waiting)
                Step(2, "Find a seat and watch the pickup screen", "Each stall cooks its part at the same time. Your numbers turn mango when ready.")
                Step(3, "Collect at each stall", "Show the queue number on your ticket.")
                Spacer(Modifier.weight(1f))
                HubButton("Start a new order", { store.reset() }, Modifier.fillMaxWidth(), height = 62.dp, style = Type.Title)
                Spacer(Modifier.height(8.dp))
                Text("This screen goes back to the menu in $left s.", style = Type.Small, color = Hub.Slate,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.width(36.dp))
            Box(Modifier.weight(1.15f).fillMaxHeight().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                OrderTicket(order, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PayCard(order: OrderStatus) {
    Column(
        Modifier.fillMaxWidth().lifted(16.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp)).background(Hub.Mango).padding(28.dp)
    ) {
        Text("Your order code", style = Type.Strong, color = Hub.Ink.copy(alpha = 0.75f))
        Text(order.code, style = Type.Hero.copy(fontSize = 120.sp, lineHeight = 112.sp, letterSpacing = 0.08.sp), color = Hub.Ink)
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("Pay at the counter", style = Type.H3, color = Hub.Ink)
                Text(
                    if (order.payment == "gcash") "GCash: pay the hub QR, show your receipt" else "Cash: the cashier gives your change",
                    style = Type.Body, color = Hub.Ink.copy(alpha = 0.8f),
                )
            }
            Text(peso(order.total), style = Type.H1, color = Hub.Ink)
        }
        Spacer(Modifier.height(10.dp))
        Text("Unpaid orders are released after 30 minutes.", style = Type.Small, color = Hub.Ink.copy(alpha = 0.7f))
    }
}

@Composable
private fun PaidCard(order: OrderStatus) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Hub.CalamansiWash).padding(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(Hub.Calamansi), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, null, tint = Hub.White, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.width(18.dp))
        Column {
            Text(if (order.released) "This order was released" else "Paid${order.paidAt?.let { " at $it" } ?: ""}", style = Type.H2, color = Hub.Ink)
            Text(
                if (order.released) "It wasn't paid within 30 minutes. Place it again at the kiosk."
                else "The stalls have your order. Your queue numbers are on the ticket.",
                style = Type.Body, color = Hub.Slate,
            )
        }
    }
}

@Composable
private fun Step(n: Int, title: String, body: String, done: Boolean = false) {
    Row(Modifier.padding(bottom = 18.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (done) Hub.Calamansi else Hub.Ink), contentAlignment = Alignment.Center) {
            if (done) Icon(Icons.Rounded.Check, null, tint = Hub.White) else Text("$n", style = Type.H3, color = Hub.Mango)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.Title, color = Hub.Ink)
            Spacer(Modifier.height(2.dp))
            Text(body, style = Type.Body, color = Hub.Slate)
        }
    }
}
