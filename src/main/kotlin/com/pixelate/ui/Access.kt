package com.pixelate.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.pixelate.data.Config
import com.pixelate.data.Db
import com.pixelate.data.HubApi
import com.pixelate.data.HubException
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shown when no database is configured, or from "Change database". */
@Composable
fun SetupScreen(state: AppState) {
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    Centered {
        Wordmark()
        Spacer(Modifier.height(28.dp))
        Text("Connect to the hub database", style = Type.H1, color = Hub.Ink)
        Spacer(Modifier.height(8.dp))
        Text(
            "Paste the app connection string for the hub's Neon database. It starts with postgresql:// and uses the pixelate_app role. Whoever set up the database has it.",
            style = Type.Body, color = Hub.Slate,
        )
        Spacer(Modifier.height(22.dp))
        HubField(url, { url = it.trim(); problem = null }, "Connection string", password = true,
            placeholder = "postgresql://pixelate_app:…@…neon.tech/neondb?sslmode=require")
        problem?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = Type.Strong, color = Hub.Gumamela)
        }
        Spacer(Modifier.height(22.dp))
        Row {
            if (Config.databaseUrl() != null) {
                HubButton("Back", { state.home() }, kind = ButtonKind.Quiet)
                Spacer(Modifier.width(12.dp))
            }
            HubButton("Test and connect", {
                testing = true
                scope.launch {
                    val error = withContext(Dispatchers.IO) { Db.test(url) }
                    testing = false
                    if (error != null) problem = error
                    else { Config.saveDatabaseUrl(url); Db.connect(url); state.connected() }
                }
            }, Modifier.weight(1f), enabled = url.isNotBlank(), busy = testing)
        }
    }
}

/** Vendors and the hub admin sign in here; the account decides which station opens. */
@Composable
fun SignInScreen(state: AppState) {
    val scope = rememberCoroutineScope()
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun submit() {
        if (busy || username.isBlank() || password.isEmpty()) return
        busy = true
        scope.launch {
            try { state.signedIn(HubApi.login(username, password)) }
            catch (e: HubException) { problem = e.message; password = "" }
            finally { busy = false }
        }
    }
    Centered {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Wordmark()
            Spacer(Modifier.weight(1f))
            HubButton("Back", { state.home() }, kind = ButtonKind.Quiet, icon = Icons.AutoMirrored.Rounded.ArrowBack, height = 44.dp)
        }
        Spacer(Modifier.height(28.dp))
        Text("Staff sign-in", style = Type.H1, color = Hub.Ink)
        Spacer(Modifier.height(6.dp))
        Text("Stall accounts open their queue. The hub admin account opens the office.", style = Type.Body, color = Hub.Slate)
        Spacer(Modifier.height(22.dp))
        HubField(username, { username = it.trim().take(40); problem = null }, "Username", placeholder = "e.g. kape")
        Spacer(Modifier.height(14.dp))
        HubField(password, { password = it.take(64); problem = null }, "Password", password = true, onDone = ::submit)
        problem?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = Type.Strong, color = Hub.Gumamela)
        }
        Spacer(Modifier.height(22.dp))
        HubButton("Sign in", ::submit, Modifier.fillMaxWidth(), enabled = username.isNotBlank() && password.isNotEmpty(),
            busy = busy, height = 56.dp, style = Type.Title)
        Spacer(Modifier.height(14.dp))
        Text("Forgot the password? The hub admin can set a new one under Stalls.", style = Type.Small, color = Hub.Slate)
    }
}

@Composable
private fun Centered(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Hub.Paper), contentAlignment = Alignment.Center) {
        Column(Modifier.width(520.dp).clip(RoundedCornerShape(28.dp)).background(Hub.White).padding(40.dp), content = content)
    }
}
