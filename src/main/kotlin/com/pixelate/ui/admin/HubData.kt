package com.pixelate.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.pixelate.data.Config
import com.pixelate.data.StaffAccount
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

/** Hub-level accounts (cashier, office) and the database itself: where it lives, backups, demo data. */
@Composable
fun HubData(store: AdminStore, modifier: Modifier) {
    var resetting by remember { mutableStateOf<StaffAccount?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    Row(modifier.verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(Modifier.weight(1f)) {
            Text("Hub accounts", style = Type.H2, color = Hub.Ink)
            Text("The cashier counter and this office. Stall sign-ins are on the Stalls tab.", style = Type.Body, color = Hub.Slate)
            Spacer(Modifier.height(16.dp))
            store.hubStaff.forEach { a ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp)).background(Hub.Paper)
                    .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Sign-in: ${a.username}", style = Type.Strong, color = Hub.Ink)
                        Text(if (a.role == "cashier") "${a.name}. Takes payments" else "${a.name}. Reports, stalls, backups", style = Type.Small, color = Hub.Slate)
                    }
                    HubButton("Reset password", { resetting = a }, kind = ButtonKind.Quiet, height = 38.dp)
                }
            }
        }
        Card(Modifier.weight(1f)) {
            Text("Data on this computer", style = Type.H2, color = Hub.Ink)
            Text("Everything is kept in one file. Every window and screen on this computer shares it.", style = Type.Body, color = Hub.Slate)
            Spacer(Modifier.height(12.dp))
            Text(Config.databaseFile.path, style = Type.Strong, color = Hub.Ink,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Hub.Paper).padding(12.dp))
            Spacer(Modifier.height(12.dp))
            HubButton("Back up now", store::backup, icon = Icons.Rounded.Backup, busy = store.working)
            Spacer(Modifier.height(6.dp))
            Text("Saves a copy to your Documents folder. Do this at closing time.", style = Type.Small, color = Hub.Slate)
            Spacer(Modifier.height(24.dp))
            Text("Sample orders", style = Type.H3, color = Hub.Ink)
            Text("Two months of made-up orders, plus a few live tickets and two orders waiting at the counter, for demos and training.",
                style = Type.Body, color = Hub.Slate)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                HubButton("Add sample orders", store::loadSamples, kind = ButtonKind.Quiet, enabled = !store.working)
                Spacer(Modifier.width(10.dp))
                if (confirmClear) {
                    HubButton("Remove them", { confirmClear = false; store.clearSamples() }, kind = ButtonKind.Danger)
                    Spacer(Modifier.width(8.dp))
                    HubButton("Keep", { confirmClear = false }, kind = ButtonKind.Quiet)
                } else HubButton("Remove sample orders", { confirmClear = true }, kind = ButtonKind.Quiet, enabled = !store.working)
            }
        }
    }
    resetting?.let { acct -> ResetDialog(acct, store) { resetting = null } }
}

@Composable
private fun Card(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.lifted(6.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(Hub.White).padding(24.dp), content = content)
}
