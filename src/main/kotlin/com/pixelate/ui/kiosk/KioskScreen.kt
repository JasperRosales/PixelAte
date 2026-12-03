package com.pixelate.ui.kiosk

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import com.pixelate.ui.BackHandler
import com.pixelate.ui.LocalApp
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*
import kotlinx.coroutines.delay

/** After this long untouched, the kiosk clears itself and shows the welcome screen. */
private const val IDLE_MS = 90_000L

/** The self-order kiosk: stalls on the left, the menu in pictures in the middle, the shared tray on the right. */
@Composable
fun KioskScreen(store: KioskStore) {
    Polling(Unit, 30_000) { store.refresh() }
    val app = LocalApp.current
    // Back steps out of the ticket, then out of a single stall, before leaving the kiosk.
    BackHandler(enabled = store.ticket != null) { store.reset() }
    BackHandler(enabled = store.ticket == null && store.focus != null) { store.focus = null }
    LaunchedEffect(Unit) {
        if (Env.preview) return@LaunchedEffect
        while (true) {
            delay(3_000)
            val idle = System.currentTimeMillis() - app.lastInput
            if (!store.welcome && !store.placing && idle > IDLE_MS && (store.trayCount == 0 || idle > IDLE_MS * 2)) store.idle()
        }
    }

    Box(Modifier.fillMaxSize().background(Hub.Paper)) {
        AnimatedContent(store.ticket != null, transitionSpec = {
            (fadeIn(tween(320)) + slideInVertically(tween(380)) { it / 10 }) togetherWith fadeOut(tween(200))
        }) { showingTicket ->
            val ticket = store.ticket
            if (showingTicket && ticket != null) TicketScreen(store, ticket)
            else Column(Modifier.fillMaxSize()) {
                TopBar(
                    "Order from every stall", subtitle = "One tray, one ticket. Pay at the counter, then watch for your number.",
                    lead = { PixelMark(40.dp) },
                ) {
                    HubButton("Track my order", { store.tracking = true }, kind = ButtonKind.Quiet, icon = Icons.Rounded.ConfirmationNumber)
                }
                if (!store.loaded) Loading(text = "Opening the menu")
                else Row(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
                    StallRail(store, Modifier.width(240.dp).fillMaxHeight())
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
        AnimatedVisibility(store.welcome, enter = fadeIn(tween(500)), exit = fadeOut(tween(300)) + scaleOut(targetScale = 1.04f)) {
            Welcome { store.welcome = false; app.touch() }
        }
    }
}

@Composable
private fun StallRail(store: KioskStore, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RailEntry("Every stall", "All menus together", Hub.Ink, null, store.focus == null, open = true) { store.focus = null }
        store.stalls.forEach { s ->
            val first = if (s.isService) null else store.items.firstOrNull { it.stallId == s.id }
            RailEntry(s.name, if (s.isService) "Book a time" else s.tagline, stallColor(s.color),
                first?.let { FoodArt.pick(it.art, it.name, it.category) } ?: if (s.isService) "polish" else null,
                store.focus == s.id, s.isOpen) { store.focus = s.id }
        }
    }
}

@Composable
private fun RailEntry(title: String, subtitle: String, color: Color, art: String?, selected: Boolean, open: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val bg by androidx.compose.animation.animateColorAsState(if (selected) color else if (hovered) Hub.White.mix(color, 0.08f) else Hub.White)
    Row(
        Modifier.fillMaxWidth().pressable(source).then(if (selected) Modifier.lifted(10.dp, shape) else Modifier)
            .clip(shape).background(bg)
            .hoverable(source).clickable(source, indication = null, onClick = onClick).pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (selected) onColor(color) else Hub.Ink
        if (art != null) {
            ArtTile(art, color, Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)))
            Spacer(Modifier.width(12.dp))
        } else {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(if (selected) Hub.White.copy(alpha = 0.16f) else Hub.Paper),
                contentAlignment = Alignment.Center) { PixelMark(28.dp) }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.H3, color = fg, maxLines = 2)
            Text(subtitle, style = Type.Small, color = if (selected) fg.copy(alpha = 0.85f) else Hub.Slate, maxLines = 1)
            if (!open) {
                Spacer(Modifier.height(4.dp))
                Pill("Closed now", Hub.Gumamela, filled = selected)
            }
        }
    }
}
