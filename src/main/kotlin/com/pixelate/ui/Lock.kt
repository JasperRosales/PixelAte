package com.pixelate.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelate.data.*
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A locked staff station: the clock, whose station it is, and the account's password to
 * get back in. The queue keeps running underneath; only the controls are covered.
 */
@Composable
fun StaffLock(state: AppState, session: Session) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var clock by remember { mutableStateOf(Clock.time(Clock.now())) }
    LaunchedEffect(Unit) { if (!Env.preview) while (true) { delay(5_000); clock = Clock.time(Clock.now()) } }
    fun unlock() {
        if (busy || password.isEmpty()) return
        busy = true
        scope.launch {
            try { HubApi.unlock(session.token, password); state.locked = false; state.touch() }
            catch (e: HubException) { problem = e.message; password = ""; if (e.sessionEnded) state.signedOut() }
            finally { busy = false }
        }
    }
    val p = LocalPalette.current
    Box(
        Modifier.fillMaxSize().background(p.bg.copy(alpha = 0.97f))
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(440.dp)) {
            Text(clock, style = Type.Hero.copy(fontSize = 120.sp, lineHeight = 110.sp), color = p.text)
            Text(Clock.day(Clock.now()), style = Type.Title, color = p.muted)
            Spacer(Modifier.height(36.dp))
            Box(Modifier.size(64.dp).clip(CircleShape).background(Hub.Mango), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Lock, null, tint = Hub.Ink, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(session.stall?.name ?: session.name, style = Type.H2, color = p.text, textAlign = TextAlign.Center)
            Text("Locked. Enter the password for this station to carry on.", style = Type.Body, color = p.muted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            HubField(password, { password = it.take(64); problem = null }, "Password", password = true, onDone = ::unlock)
            problem?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = Type.Strong, color = Hub.Gumamela)
            }
            Spacer(Modifier.height(16.dp))
            HubButton("Unlock", ::unlock, Modifier.fillMaxWidth(), enabled = password.isNotEmpty(), busy = busy, height = 56.dp, style = Type.Title)
            Spacer(Modifier.height(10.dp))
            HubButton("Sign out instead", {
                scope.launch { HubApi.logout(session.token); state.signedOut() }
            }, Modifier.fillMaxWidth(), kind = ButtonKind.Quiet, height = 46.dp)
        }
    }
}

/** Customer screens on a locked-down PC ask for the exit PIN before leaving. */
@Composable
fun PinPrompt(state: AppState) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    fun check() {
        if (Config.checkExitPin(pin)) state.leaveWithPin() else { wrong = true; pin = "" }
    }
    Modal("Staff only", { state.askingPin = false }, width = 420.dp,
        subtitle = "This PC is set to stay on this screen. Enter the exit PIN to leave.") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            repeat(6) { i ->
                Box(
                    Modifier.padding(6.dp).size(16.dp).clip(CircleShape)
                        .background(if (i < pin.length) Hub.Ink else LocalPalette.current.line)
                )
            }
        }
        if (wrong) {
            Spacer(Modifier.height(6.dp))
            Text("That PIN isn't right. Try again.", style = Type.Strong, color = Hub.Gumamela,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(16.dp))
        Keypad(
            onDigit = { if (pin.length < 6) { pin += it; wrong = false } },
            onDelete = { pin = pin.dropLast(1) },
            onDone = ::check,
            doneLabel = "Leave",
            doneEnabled = pin.length >= 4,
        )
    }
}

/** 3×4 number pad for touch screens: digits, delete, and one action key. */
@Composable
fun Keypad(
    onDigit: (String) -> Unit, onDelete: () -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier,
    doneLabel: String = "OK", doneEnabled: Boolean = true, extra: String? = null, keyHeight: androidx.compose.ui.unit.Dp = 60.dp,
) {
    val p = LocalPalette.current
    // With an extra key (such as "00" for cash), Delete takes the action key's place.
    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"),
        if (extra != null) listOf(extra, "0", "del") else listOf("del", "0", "done"))
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    val source = remember { MutableInteractionSource() }
                    val isDone = key == "done"
                    Box(
                        Modifier.weight(1f).height(keyHeight).pressable(source).clip(RoundedCornerShape(16.dp))
                            .background(if (isDone) (if (doneEnabled) Hub.Mango else p.raised) else p.surface)
                            .clickable(source, indication = null, enabled = !isDone || doneEnabled) {
                                when (key) { "del" -> onDelete(); "done" -> onDone(); else -> onDigit(key) }
                            }.pointerHoverIcon(PointerIcon.Hand),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (key) {
                            "del" -> Icon(Icons.AutoMirrored.Rounded.Backspace, "Delete", tint = p.text)
                            "done" -> Text(doneLabel, style = Type.Title, color = if (doneEnabled) Hub.Ink else p.muted)
                            else -> Text(key, style = Type.H2, color = p.text)
                        }
                    }
                }
            }
        }
    }
}
