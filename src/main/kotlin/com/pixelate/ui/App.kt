package com.pixelate.ui

import androidx.compose.runtime.*
import com.pixelate.data.Config
import com.pixelate.data.Db
import com.pixelate.data.Session
import com.pixelate.ui.admin.AdminScreen
import com.pixelate.ui.admin.AdminStore
import com.pixelate.ui.board.PickupBoard
import com.pixelate.ui.kiosk.KioskScreen
import com.pixelate.ui.kiosk.KioskStore
import com.pixelate.ui.theme.PixelAteTheme
import com.pixelate.ui.vendor.VendorScreen
import com.pixelate.ui.vendor.VendorStore
import kotlinx.coroutines.CoroutineScope

sealed interface Screen {
    data object Setup : Screen
    data object Home : Screen
    data object Kiosk : Screen
    data object Board : Screen
    data object SignIn : Screen
    data class Vendor(val session: Session) : Screen
    data class Admin(val session: Session) : Screen
}

/** Which screen is showing, and what this PC remembers between launches. */
class AppState(private val scope: CoroutineScope) {
    var screen by mutableStateOf<Screen>(Screen.Home)

    init { start() }

    private fun start() {
        val url = Config.databaseUrl()
        if (url == null) { screen = Screen.Setup; return }
        runCatching { Db.connect(url) }.onFailure { screen = Screen.Setup; return }
        screen = when (Config.deviceMode) {
            "kiosk" -> Screen.Kiosk
            "board" -> Screen.Board
            "staff" -> restoredSession() ?: Screen.SignIn
            else -> Screen.Home
        }
    }

    private fun restoredSession(): Screen? = Config.savedSession
        ?.let { runCatching { Db.json.decodeFromString<Session>(it) }.getOrNull() }
        ?.let { signedIn(it, save = false) }

    fun open(mode: String, rememberIt: Boolean) {
        Config.deviceMode = if (rememberIt) mode else null
        screen = when (mode) { "kiosk" -> Screen.Kiosk; "board" -> Screen.Board; else -> Screen.SignIn }
    }

    fun signedIn(session: Session, save: Boolean = true): Screen {
        if (save) Config.savedSession = Db.json.encodeToString(Session.serializer(), session)
        val next = if (session.role == "admin") Screen.Admin(session) else Screen.Vendor(session)
        screen = next
        return next
    }

    fun signedOut() {
        Config.savedSession = null
        screen = Screen.SignIn
    }

    /** Ctrl+Shift+M from anywhere, and Back on the sign-in screen. */
    fun home() {
        screen = if (Config.databaseUrl() == null) Screen.Setup else Screen.Home
    }

    fun connected() { screen = Screen.Home }

    fun changeDatabase() { screen = Screen.Setup }
}

@Composable
fun App(state: AppState) {
    val scope = rememberCoroutineScope()
    when (val s = state.screen) {
        Screen.Setup -> PixelAteTheme { SetupScreen(state) }
        Screen.Home -> PixelAteTheme { HomeScreen(state) }
        Screen.SignIn -> PixelAteTheme { SignInScreen(state) }
        Screen.Kiosk -> PixelAteTheme {
            val store = remember { KioskStore(scope) }
            KioskScreen(store)
        }
        Screen.Board -> PixelAteTheme(dark = true) { PickupBoard() }
        is Screen.Vendor -> PixelAteTheme(dark = true) {
            val store = remember(s.session.token) { VendorStore(s.session, scope) { state.signedOut() } }
            VendorScreen(store)
        }
        is Screen.Admin -> PixelAteTheme {
            val store = remember(s.session.token) { AdminStore(s.session, scope) { state.signedOut() } }
            AdminScreen(store)
        }
    }
}
