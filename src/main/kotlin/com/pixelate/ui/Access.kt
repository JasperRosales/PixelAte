package com.pixelate.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import com.pixelate.data.HubApi
import com.pixelate.data.HubException
import com.pixelate.data.Seed
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*
import kotlinx.coroutines.launch

/** Vendors, the cashier and the hub admin sign in here; the account decides which station opens. */
@OptIn(ExperimentalLayoutApi::class)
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
    Column(Modifier.fillMaxSize().background(Hub.Paper)) {
        TopBar("Staff sign-in", subtitle = "The account decides which station opens")
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(Modifier.width(540.dp).lifted(16.dp, RoundedCornerShape(30.dp)).clip(RoundedCornerShape(30.dp)).background(Hub.White).padding(40.dp)) {
                Wordmark(style = Type.H2, markSize = 30.dp)
                Spacer(Modifier.height(24.dp))
                Text("Who's signing in?", style = Type.H1, color = Hub.Ink)
                Spacer(Modifier.height(6.dp))
                Text("Tap an account to fill in its username.", style = Type.Body, color = Hub.Slate)
                Spacer(Modifier.height(14.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Seed.accounts.forEach { a ->
                        val on = username.equals(a.username, ignoreCase = true)
                        Text(
                            a.name, style = Type.Strong, color = if (on) Hub.White else Hub.Ink,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Hub.Ink else Hub.Paper)
                                .clickable { username = a.username; problem = null }.pointerHoverIcon(PointerIcon.Hand)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                HubField(username, { username = it.trim().take(40); problem = null }, "Username", placeholder = "e.g. kape")
                Spacer(Modifier.height(14.dp))
                HubField(password, { password = it.take(64); problem = null }, "Password", password = true, onDone = ::submit)
                problem?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, style = Type.Strong, color = Hub.Gumamela)
                }
                Spacer(Modifier.height(22.dp))
                HubButton("Sign in", ::submit, Modifier.fillMaxWidth(), enabled = username.isNotBlank() && password.isNotEmpty(),
                    busy = busy, height = 58.dp, style = Type.Title)
                Spacer(Modifier.height(14.dp))
                Text("Forgot a password? The hub admin can set a new one under Stalls and accounts.", style = Type.Small, color = Hub.Slate)
            }
        }
    }
}
