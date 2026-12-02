package com.pixelate.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.pixelate.data.AdminStall
import com.pixelate.data.StaffAccount
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter

@Composable
fun AdminScreen(store: AdminStore) {
    Polling(store.tab to store.range, 60_000) { if (store.tab == "overview") store.refreshReport() else store.refreshStalls() }
    LaunchedEffect(store.notice) { if (store.notice != null && !Env.preview) { delay(4000); store.notice = null } }
    val fmt = DateTimeFormatter.ofPattern("MMM d")

    Box(Modifier.fillMaxSize().background(Hub.Paper)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Wordmark(style = Type.H2, markSize = 28.dp)
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text("Hub office", style = Type.Title, color = Hub.Ink)
                    Text("City Hub, Poblacion 4, Calaca", style = Type.Small, color = Hub.Slate)
                }
                Segmented(listOf("overview" to "Overview", "stalls" to "Stalls"), store.tab, { store.tab = it })
                Spacer(Modifier.width(16.dp))
                HubButton("Sign out", { store.signOut() }, kind = ButtonKind.Quiet, icon = Icons.AutoMirrored.Rounded.Logout, height = 44.dp)
            }
            if (store.tab == "overview") {
                Row(Modifier.padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (store.range == 1) "Today, ${store.to.format(fmt)}" else "${store.from.format(fmt)} to ${store.to.format(fmt)}",
                        style = Type.H2, color = Hub.Ink, modifier = Modifier.weight(1f),
                    )
                    Segmented(listOf(1 to "Today", 7 to "7 days", 30 to "30 days"), store.range, { store.pickRange(it) })
                    Spacer(Modifier.width(12.dp))
                    HubButton("Export CSV", { store.export() }, kind = ButtonKind.Quiet, icon = Icons.Rounded.Download, height = 46.dp,
                        enabled = store.report != null)
                }
                Box(Modifier.weight(1f).padding(bottom = 20.dp)) { Dashboard(store) }
            } else {
                StallsAdmin(store, Modifier.weight(1f).padding(bottom = 20.dp))
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            store.notice?.let {
                Text(it, style = Type.Strong, color = Hub.White,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Hub.Ink).padding(horizontal = 20.dp, vertical = 12.dp))
                Spacer(Modifier.height(10.dp))
            }
            ErrorBar(store.error, { store.error = null })
        }
    }
}

@Composable
private fun StallsAdmin(store: AdminStore, modifier: Modifier) {
    var resetting by remember { mutableStateOf<StaffAccount?>(null) }
    Box(modifier) {
        if (store.stalls.isEmpty()) Loading(text = "Loading stalls")
        LazyVerticalGrid(GridCells.Adaptive(560.dp), horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            items(store.stalls, key = { it.id }) { s -> StallCard(s, store) { resetting = it } }
        }
        resetting?.let { acct -> ResetDialog(acct, store) { resetting = null } }
    }
}

@Composable
private fun StallCard(s: AdminStall, store: AdminStore, onReset: (StaffAccount) -> Unit) {
    val color = stallColor(s.color)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Hub.White)) {
        Box(Modifier.fillMaxWidth().height(8.dp).background(color))
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.name, style = Type.H2, color = Hub.Ink)
                    Text("${if (s.kind == "service") "Service stall" else "Food stall"}, ${s.hours}. Queue letter ${s.prefix}.",
                        style = Type.Small, color = Hub.Slate)
                }
                Toggle(s.open, { store.setOpen(s, it) }, label = if (s.open) "Open" else "Closed")
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Stat("Sales today", peso(s.salesToday))
                if (s.kind == "food") Stat("In the queue now", "${s.active}")
                Stat(if (s.kind == "service") "Services" else "Menu items", "${s.items}")
                if (s.kind == "food") Stat("Switched off", "${s.soldOut}")
            }
            Spacer(Modifier.height(16.dp))
            s.staff.forEach { a ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Hub.Paper).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Sign-in: ${a.username}", style = Type.Strong, color = Hub.Ink)
                        Text(a.name, style = Type.Small, color = Hub.Slate)
                    }
                    HubButton("Reset password", { onReset(a) }, kind = ButtonKind.Quiet, height = 38.dp)
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(value, style = Type.H2, color = Hub.Ink)
        Text(label, style = Type.Small, color = Hub.Slate)
    }
}

@Composable
private fun ResetDialog(account: StaffAccount, store: AdminStore, onClose: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    Modal("New password for ${account.username}", onClose, width = 500.dp,
        subtitle = "They'll be signed out everywhere and use this from now on.") {
        HubField(pw, { pw = it.take(64) }, "New password", password = true, hint = "At least 8 characters")
        Spacer(Modifier.height(20.dp))
        HubButton("Save new password", { store.resetPassword(account, pw, onClose) }, Modifier.fillMaxWidth(), enabled = pw.length >= 8)
    }
}
