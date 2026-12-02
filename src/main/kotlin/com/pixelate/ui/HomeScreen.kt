package com.pixelate.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.TouchApp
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
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

/** First screen on a new PC: pick what this machine is for. */
@Composable
fun HomeScreen(state: AppState) {
    var keep by remember { mutableStateOf(true) }
    Row(Modifier.fillMaxSize().background(Hub.Paper).padding(48.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            PixelMark(96.dp)
            Spacer(Modifier.height(28.dp))
            Text("PixelAte", style = Type.Hero.copy(fontSize = 112.sp, lineHeight = 100.sp), color = Hub.Ink)
            Spacer(Modifier.height(14.dp))
            Text("One tray for every stall at City Hub.", style = Type.H2, color = Hub.Ink)
            Spacer(Modifier.height(8.dp))
            Text(
                "Customers order from all the stalls at once and follow one ticket. Each stall runs its own queue, and the hub sees how the day went.",
                style = Type.Body.copy(fontSize = 17.sp, lineHeight = 26.sp), color = Hub.Slate, modifier = Modifier.widthIn(max = 520.dp),
            )
            Spacer(Modifier.weight(1f))
            Text("City Hub, Poblacion 4, Calaca, Batangas", style = Type.Small, color = Hub.Slate)
        }
        Spacer(Modifier.width(48.dp))
        Column(Modifier.width(500.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            Text("What is this PC for?", style = Type.H2, color = Hub.Ink)
            Spacer(Modifier.height(16.dp))
            Choice(Icons.Rounded.TouchApp, "Self-order kiosk", "Customers browse every stall, order once and get one ticket.",
                Hub.Mango, Hub.Ink) { state.open("kiosk", keep) }
            Spacer(Modifier.height(12.dp))
            Choice(Icons.Rounded.Tv, "Pickup screen", "For the TV by the counters. Ready numbers in big type.",
                Hub.Ink, Hub.White) { state.open("board", keep) }
            Spacer(Modifier.height(12.dp))
            Choice(Icons.Rounded.Badge, "Staff sign-in", "Stalls run their queue and register. The hub admin sees reports.",
                Hub.White, Hub.Ink) { state.open("staff", keep) }
            Spacer(Modifier.height(20.dp))
            Toggle(keep, { keep = it }, label = "Open this screen every time on this PC")
            Spacer(Modifier.height(6.dp))
            Text("Press Ctrl+Shift+M on any screen to come back here. F11 switches full screen.",
                style = Type.Small, color = Hub.Slate, modifier = Modifier.padding(start = 56.dp))
            Spacer(Modifier.height(28.dp))
            Text("Change database", style = Type.Strong, color = Hub.Slate,
                modifier = Modifier.clickable { state.changeDatabase() }.pointerHoverIcon(PointerIcon.Hand))
        }
    }
}

@Composable
private fun Choice(icon: ImageVector, title: String, body: String, bg: Color, fg: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(bg)
            .then(if (bg == Hub.White) Modifier.border(1.dp, PaperPalette.line, shape) else Modifier)
            .clickable(onClick = onClick).pointerHoverIcon(PointerIcon.Hand)
            .padding(22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(fg.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.width(18.dp))
        Column {
            Text(title, style = Type.H3, color = fg)
            Spacer(Modifier.height(2.dp))
            Text(body, style = Type.Body, color = fg.copy(alpha = 0.8f))
        }
    }
}
