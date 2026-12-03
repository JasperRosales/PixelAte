package com.pixelate

import com.pixelate.data.*
import com.pixelate.ui.*
import com.pixelate.ui.admin.AdminScreen
import com.pixelate.ui.admin.AdminStore
import com.pixelate.ui.board.MenuBoard
import com.pixelate.ui.board.PickupBoard
import com.pixelate.ui.vendor.VendorScreen
import com.pixelate.ui.vendor.VendorStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

val scope = CoroutineScope(Dispatchers.Unconfined)
val sessions = mutableListOf<String>()

/** Signs in with the default password every new database starts with. */
fun signIn(user: String): Session =
    load { HubApi.login(user, Seed.accounts.first { it.username == user }.password) }.also { sessions += it.token }

private fun vendor(user: String, tab: String? = null) = VendorStore(signIn(user), scope) {}.apply {
    tab?.let { this.tab = it }
    load { refreshQueue(); refreshMenu(); if (stall.isService) refreshBookings() }
}

fun staffShots() {
    shot("splash") { SplashScreen(AppState(scope)) }
    shot("home") { HomeScreen(previewApp) }
    shot("signin") { SignInScreen(previewApp) }
    shot("pin", dark = true) { com.pixelate.ui.kiosk.KioskScreen(com.pixelate.ui.kiosk.KioskStore(scope).apply { load { refresh() } }); PinPrompt(previewApp) }

    val grilliant = vendor("grilliant")
    shot("vendor-queue", dark = true) { VendorScreen(grilliant) }
    shot("lock", dark = true) { VendorScreen(grilliant); StaffLock(previewApp, grilliant.session) }
    val register = vendor("kape", "register").apply {
        menu.take(3).forEachIndexed { i, item -> register[item.id] = i + 1 }
    }
    shot("vendor-register", dark = true) { VendorScreen(register) }
    shot("vendor-menu", dark = true) { VendorScreen(vendor("trattoria", "menu")) }
    shot("vendor-bookings", dark = true) { VendorScreen(vendor("nailrina")) }

    val admin = AdminStore(signIn("hubadmin"), scope) {}.apply { range = 30; load { refreshReport(); refreshStalls() } }
    shot("admin") { AdminScreen(admin) }
    shot("admin-full", h = 1240) { AdminScreen(admin) }
    shot("admin-hover", h = 1240, hover = androidx.compose.ui.geometry.Offset(600f, 960f)) { AdminScreen(admin) }
    val today = AdminStore(admin.session, scope) {}.apply { range = 7; load { refreshReport() } }
    shot("admin-week") { AdminScreen(today) }
    val stalls = AdminStore(admin.session, scope) {}.apply { tab = "stalls"; load { refreshStalls() } }
    shot("admin-stalls") { AdminScreen(stalls) }
    val hub = AdminStore(admin.session, scope) {}.apply { tab = "hub"; load { refreshStalls() } }
    shot("admin-hub") { AdminScreen(hub) }

    val board = load { HubApi.board() }
    shot("board", w = 1600, h = 900, dark = true) { PickupBoard(board) }
    val menu = load { Triple(HubApi.stalls(), HubApi.menu(), HubApi.services()) }
    shot("menu-board", w = 1600, h = 900, dark = true) { MenuBoard(menu) }

    sessions.forEach { load { HubApi.logout(it) } }
}
