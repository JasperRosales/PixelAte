package com.pixelate.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.pixelate.ui.admin.AdminScreen
import com.pixelate.ui.admin.AdminStore
import com.pixelate.ui.board.MenuBoard
import com.pixelate.ui.board.PickupBoard
import com.pixelate.ui.components.Env
import com.pixelate.ui.counter.CounterScreen
import com.pixelate.ui.counter.CounterStore
import com.pixelate.ui.kiosk.KioskScreen
import com.pixelate.ui.kiosk.KioskStore
import com.pixelate.ui.theme.PixelAteTheme
import com.pixelate.ui.vendor.VendorScreen
import com.pixelate.ui.vendor.VendorStore
import kotlinx.coroutines.delay

/** Staff stations lock themselves after this long without a touch. */
private const val LOCK_AFTER_MS = 3 * 60_000L

/** One window: the current screen, sliding in from the side it came from, plus the lock and PIN overlays. */
@Composable
fun App(state: AppState) {
    CompositionLocalProvider(LocalApp provides state) {
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); state.touch() } }
            }
        ) {
            AnimatedContent(
                state.screen,
                transitionSpec = {
                    val dir = if (state.forward) 1 else -1
                    if (initialState == Screen.Splash) {
                        fadeIn(tween(500)) + scaleIn(tween(500), initialScale = 1.04f) togetherWith fadeOut(tween(400))
                    } else {
                        (slideInHorizontally(tween(380)) { dir * it / 5 } + fadeIn(tween(300))) togetherWith
                            (slideOutHorizontally(tween(380)) { -dir * it / 5 } + fadeOut(tween(220)))
                    }
                },
                contentKey = { it::class to it.session?.token },
            ) { s -> ScreenContent(s, state) }

            state.screen.session?.let { session ->
                AnimatedVisibility(state.locked, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
                    PixelAteTheme(dark = true) { StaffLock(state, session) }
                }
            }
            if (state.askingPin) PixelAteTheme { PinPrompt(state) }
        }
        // Staff stations lock when left alone, like a phone.
        LaunchedEffect(state.screen) {
            if (state.screen.session == null || Env.preview) return@LaunchedEffect
            while (true) {
                delay(5_000)
                if (!state.locked && System.currentTimeMillis() - state.lastInput > LOCK_AFTER_MS) state.locked = true
            }
        }
    }
}

@Composable
private fun ScreenContent(s: Screen, state: AppState) {
    val scope = rememberCoroutineScope()
    when (s) {
        Screen.Splash -> PixelAteTheme(dark = true) { SplashScreen(state) }
        Screen.Home -> PixelAteTheme { HomeScreen(state) }
        Screen.SignIn -> PixelAteTheme { SignInScreen(state) }
        Screen.Kiosk -> PixelAteTheme { KioskScreen(remember { KioskStore(scope) }) }
        Screen.Menu -> PixelAteTheme(dark = true) { MenuBoard() }
        Screen.Board -> PixelAteTheme(dark = true) { PickupBoard() }
        is Screen.Vendor -> PixelAteTheme(dark = true) {
            VendorScreen(remember(s.session.token) { VendorStore(s.session, scope) { state.signedOut() } })
        }
        is Screen.Counter -> PixelAteTheme(dark = true) {
            CounterScreen(remember(s.session.token) { CounterStore(s.session, scope) { state.signedOut() } })
        }
        is Screen.Admin -> PixelAteTheme {
            AdminScreen(remember(s.session.token) { AdminStore(s.session, scope) { state.signedOut() } })
        }
    }
}
