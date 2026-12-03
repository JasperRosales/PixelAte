package com.pixelate.ui.kiosk

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

/** The shared tray. Items are grouped by the stall that will prepare them. */
@Composable
fun TrayPane(store: KioskStore, modifier: Modifier) {
    val groups = store.trayByStall()
    Column(
        modifier.lifted(18.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp)).background(Hub.Ink).padding(22.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Your tray", style = Type.H2, color = Hub.White, modifier = Modifier.weight(1f))
            if (store.trayCount > 0) Text(
                "${store.trayCount} item${if (store.trayCount == 1) "" else "s"} from ${groups.size} stall${if (groups.size == 1) "" else "s"}",
                style = Type.Small, color = Color9DB,
            )
        }
        Spacer(Modifier.height(16.dp))
        if (groups.isEmpty()) {
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
                Text("Nothing here yet", style = Type.H3, color = Hub.White)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Tap anything on the menu to add it. You can mix stalls: each one gets its own queue number on your ticket.",
                    style = Type.Body, color = Color9DB,
                )
            }
        } else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                groups.forEach { (stall, lines) ->
                    val color = stallColor(stall.color)
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(NightPalette.surface)
                        .animateContentSize(spring(stiffness = 500f)).padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StallDot(color)
                            Spacer(Modifier.width(8.dp))
                            Text(stall.name, style = Type.Strong, color = Hub.White, modifier = Modifier.weight(1f))
                            Text(peso(lines.sumOf { it.first.priceCents * it.second }), style = Type.Money, color = Hub.White)
                        }
                        lines.forEach { (item, qty) ->
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ItemPicture(item, color, Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)), spritePadding = 6.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, style = Type.Strong, color = Hub.White, maxLines = 2)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(peso(item.priceCents) + " each", style = Type.Small, color = Color9DB, modifier = Modifier.weight(1f))
                                        NightTheme {
                                            QtyStepper(qty, { store.remove(item) }, { store.add(item) },
                                                plusEnabled = item.stock == null || qty < item.stock)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Total", style = Type.Title, color = Color9DB, modifier = Modifier.weight(1f))
            RollingText(peso(store.trayTotal), Type.H1, Hub.White)
        }
        Spacer(Modifier.height(14.dp))
        NightTheme {
            HubButton(
                "Review order", { store.checkingOut = true }, Modifier.fillMaxWidth(),
                enabled = store.trayCount > 0, height = 64.dp, style = Type.Title,
            )
            if (store.trayCount > 0) {
                Spacer(Modifier.height(8.dp))
                HubButton("Empty the tray", { store.tray.clear() }, Modifier.fillMaxWidth(), kind = ButtonKind.Dark, height = 44.dp)
            }
        }
    }
}

private val Color9DB = NightPalette.muted

/** Renders [content] with the night palette (for controls sitting on the ink tray). */
@Composable
fun NightTheme(content: @Composable () -> Unit) =
    androidx.compose.runtime.CompositionLocalProvider(LocalPalette provides NightPalette, content = content)
