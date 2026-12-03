package com.pixelate.ui

import androidx.compose.runtime.*
import com.pixelate.data.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    /** Customer-facing screens: leaving them asks for the exit PIN when one is set. */
    val customer: Boolean get() = false
    val session: Session? get() = null

    data object Splash : Screen
    data object Home : Screen
    data object SignIn : Screen
    data object Kiosk : Screen { override val customer = true }
    data object Menu : Screen { override val customer = true }
    data object Board : Screen { override val customer = true }
    data class Vendor(override val session: Session) : Screen
    data class Counter(override val session: Session) : Screen
    data class Admin(override val session: Session) : Screen
}

/** What the window can do for the app: open another window, close this one, full screen. */
class WindowControl(
    val newWindow: () -> Unit = {},
    val close: () -> Unit = {},
    val toggleFullscreen: () -> Unit = {},
)

val LocalApp = staticCompositionLocalOf<AppState> { error("No AppState") }

private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

/**
 * One window's navigation: a stack of screens with Back, the lock, and idle tracking.
 * Every window has its own, so a presenter can show the kiosk, the counter and a stall side by side.
 */
class AppState(private val scope: CoroutineScope, val window: WindowControl = WindowControl(), splash: Boolean = true) {
    private val stack = mutableStateListOf(if (splash) Screen.Splash else Screen.Home)
    val screen: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1 || (screen != Screen.Home && screen != Screen.Splash)

    /** Direction of the last move, for the slide transition. */
    var forward by mutableStateOf(true)
        private set

    var askingPin by mutableStateOf(false)
    var locked by mutableStateOf(false)
    var bootError by mutableStateOf<String?>(null)

    /** When someone last touched this window; drives the staff lock and the kiosk's welcome screen. */
    @Volatile var lastInput: Long = System.currentTimeMillis()
        private set

    fun touch() { lastInput = System.currentTimeMillis() }

    internal val handlers = mutableListOf<() -> Boolean>()

    /** Opens the database (first window only), then the screen this PC is set up for. */
    fun boot(holdMs: Long = 0, pickStart: Boolean = true) = scope.launch {
        val started = System.currentTimeMillis()
        val failure = withContext(Dispatchers.IO) {
            runCatching { synchronized(HubDb) { if (!HubDb.isOpen) HubDb.open(Database.file(Config.databaseFile)) } }.exceptionOrNull()
        }
        if (failure != null) { bootError = "Couldn't open the hub database at ${Config.databaseFile}: ${failure.message}"; return@launch }
        kotlinx.coroutines.delay((holdMs - (System.currentTimeMillis() - started)).coerceAtLeast(0))
        if (!pickStart) return@launch
        val start = when (Config.deviceMode) {
            "kiosk" -> Screen.Kiosk
            "menu" -> Screen.Menu
            "board" -> Screen.Board
            "staff" -> restoredSession() ?: Screen.SignIn
            else -> Screen.Home
        }
        forward = true
        stack.clear()
        // Home stays underneath, so Back from a remembered screen lands on the chooser.
        if (start != Screen.Home) stack.add(Screen.Home)
        stack.add(start)
    }

    private fun restoredSession(): Screen? = Config.savedSession
        ?.let { runCatching { json.decodeFromString<Session>(it) }.getOrNull() }
        ?.let { s -> runCatching { Auth.require(s.token) }.getOrNull()?.let { station(s) } }

    fun go(next: Screen) { forward = true; touch(); stack.add(next) }

    private fun replaceTop(next: Screen) { forward = true; stack[stack.lastIndex] = next }

    /** Back: closes whatever is open on the screen first, then leaves the screen. */
    fun back() {
        touch()
        if (askingPin) { askingPin = false; return }
        if (locked) return
        for (h in handlers.asReversed().toList()) if (h()) return
        if (screen.customer && Config.hasExitPin) { askingPin = true; return }
        pop()
    }

    /** Leaves the screen without asking (after the PIN was right). */
    fun pop() {
        askingPin = false
        forward = false
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
        else if (screen != Screen.Home) stack[0] = Screen.Home
    }

    /** After the right exit PIN: back to the chooser. */
    fun leaveWithPin() {
        askingPin = false
        forward = false
        stack.clear()
        stack.add(Screen.Home)
    }

    /** Ctrl+Shift+M: straight to the chooser, still behind the PIN on customer screens. */
    fun home() {
        if (screen.customer && Config.hasExitPin) { askingPin = true; return }
        forward = false
        stack.clear()
        stack.add(Screen.Home)
    }

    fun open(mode: String, rememberIt: Boolean) {
        if (rememberIt) Config.deviceMode = mode else if (Config.deviceMode == mode) Config.deviceMode = null
        go(when (mode) {
            "kiosk" -> Screen.Kiosk
            "menu" -> Screen.Menu
            "board" -> Screen.Board
            else -> restoredSession() ?: Screen.SignIn
        })
    }

    private fun station(s: Session): Screen = when (s.role) {
        "admin" -> Screen.Admin(s)
        "cashier" -> Screen.Counter(s)
        else -> Screen.Vendor(s)
    }

    fun signedIn(session: Session) {
        Config.savedSession = json.encodeToString(Session.serializer(), session)
        locked = false
        replaceTop(station(session))
    }

    fun signedOut() {
        Config.savedSession = null
        locked = false
        if (screen.session != null) replaceTop(Screen.SignIn)
    }

    fun lock() { if (screen.session != null) locked = true }
}

/** Registers what Back should do while this is on screen (close a dialog, leave a sub-view). */
@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val app = LocalApp.current
    val action by rememberUpdatedState(onBack)
    val on by rememberUpdatedState(enabled)
    DisposableEffect(app) {
        val h: () -> Boolean = { if (on) { action(); true } else false }
        app.handlers += h
        onDispose { app.handlers -= h }
    }
}
