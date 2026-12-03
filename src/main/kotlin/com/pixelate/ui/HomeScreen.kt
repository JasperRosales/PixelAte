package com.pixelate.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelate.data.Config
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

/** The chooser: what this screen is for. A presenter can open each one in its own window. */
@Composable
fun HomeScreen(state: AppState) {
    var keep by remember { mutableStateOf(Config.deviceMode != null) }
    var settingPin by remember { mutableStateOf(false) }
    var hasPin by remember { mutableStateOf(Config.hasExitPin) }
    Box(Modifier.fillMaxSize().background(Hub.Paper)) {
        Row(Modifier.fillMaxSize().padding(48.dp)) {
            Column(Modifier.weight(0.9f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                PixelMark(92.dp)
                Spacer(Modifier.height(26.dp))
                Text("PixelAte", style = Type.Hero.copy(fontSize = 120.sp, lineHeight = 108.sp), color = Hub.Ink)
                Spacer(Modifier.height(12.dp))
                Text("Order at the kiosk. Pay at the counter. Wait for your number.", style = Type.H3, color = Hub.Ink,
                    modifier = Modifier.widthIn(max = 520.dp))
                Spacer(Modifier.height(10.dp))
                Text(
                    "One tray for every stall at City Hub. Each stall runs its own queue, and the hub office sees how the day went.",
                    style = Type.Body.copy(fontSize = 17.sp, lineHeight = 26.sp), color = Hub.Slate, modifier = Modifier.widthIn(max = 500.dp),
                )
                Spacer(Modifier.weight(1f))
                Text("Esc or the Back button goes back. F11 switches full screen. Ctrl+N opens another window.",
                    style = Type.Small, color = Hub.Slate)
            }
            Spacer(Modifier.width(40.dp))
            Column(Modifier.weight(1.1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                Text("What is this screen for?", style = Type.H2, color = Hub.Ink)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Choice(Icons.Rounded.TouchApp, "Self-order kiosk", "Customers order from every stall, then pay at the counter.",
                        Hub.Mango, Hub.Ink, "carbonara", Modifier.weight(1f)) { state.open("kiosk", keep) }
                    Choice(Icons.Rounded.RestaurantMenu, "Menu board", "Every dish and its price, on the TV above the counter.",
                        Hub.Ink, Hub.White, "wrap", Modifier.weight(1f)) { state.open("menu", keep) }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Choice(Icons.Rounded.Tv, "Pickup screen", "Preparing and ready numbers in big type.",
                        NightPalette.surface, Hub.White, "fries", Modifier.weight(1f)) { state.open("board", keep) }
                    Choice(Icons.Rounded.Badge, "Staff sign-in", "Stalls, the cashier counter and the hub office.",
                        Hub.White, Hub.Ink, "coffee", Modifier.weight(1f)) { state.open("staff", keep) }
                }
                Spacer(Modifier.height(22.dp))
                Toggle(keep, { keep = it; if (!it) Config.deviceMode = null }, label = "Open the chosen screen every time on this PC")
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    IconAction(Icons.Rounded.Lock, if (hasPin) "Change exit PIN" else "Set an exit PIN", { settingPin = true })
                    if (hasPin) IconAction(Icons.Rounded.LockOpen, "Remove PIN", { Config.setExitPin(null); hasPin = false })
                    IconAction(Icons.Rounded.AddToQueue, "Open another window", state.window.newWindow)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (hasPin) "Customer screens ask for the PIN before anyone can leave them."
                    else "With a PIN, customers can't leave the kiosk or the boards. Without one, Back always works.",
                    style = Type.Small, color = Hub.Slate,
                )
            }
        }
        if (settingPin) SetPinDialog({ settingPin = false }) { Config.setExitPin(it); hasPin = true; settingPin = false }
    }
}

@Composable
private fun Choice(
    icon: ImageVector, title: String, body: String, bg: Color, fg: Color, art: String, modifier: Modifier, onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val lift by animateDpAsState(if (hovered) 18.dp else 6.dp)
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier.height(210.dp).pressable(source).lifted(lift, shape).clip(shape).background(bg)
            .hoverable(source).clickable(source, indication = null, onClick = onClick).pointerHoverIcon(PointerIcon.Hand)
    ) {
        PixelFood(art, Modifier.size(96.dp).align(Alignment.TopEnd).padding(top = 14.dp, end = 14.dp), shadow = Color(0x33000000))
        Column(Modifier.fillMaxSize().padding(22.dp)) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(fg.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = fg, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(title, style = Type.H2, color = fg)
            Spacer(Modifier.height(4.dp))
            Text(body, style = Type.Body, color = fg.copy(alpha = 0.78f), maxLines = 2)
        }
    }
}

@Composable
private fun SetPinDialog(onClose: () -> Unit, onSave: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    Modal("Set an exit PIN", onClose, width = 420.dp, subtitle = "4 to 6 digits. Staff type it to leave a customer screen.") {
        Text(if (pin.isEmpty()) "Type the new PIN" else "•".repeat(pin.length), style = Type.H1, color = Hub.Ink,
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
        Spacer(Modifier.height(12.dp))
        Keypad({ if (pin.length < 6) pin += it }, { pin = pin.dropLast(1) }, { onSave(pin) }, doneLabel = "Save", doneEnabled = pin.length >= 4)
    }
}
