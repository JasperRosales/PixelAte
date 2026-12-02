package com.pixelate

import com.pixelate.data.*
import com.pixelate.ui.*
import com.pixelate.ui.admin.AdminScreen
import com.pixelate.ui.admin.AdminStore
import com.pixelate.ui.board.PickupBoard
import com.pixelate.ui.vendor.VendorScreen
import com.pixelate.ui.vendor.VendorStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.File

private val scope = CoroutineScope(Dispatchers.Unconfined)
private val logins by lazy {
    File("staff-logins.local.txt").readLines().filter { '\t' in it }.associate { it.substringBefore('\t') to it.substringAfter('\t') }
}
private val sessions = mutableListOf<String>()

private fun signIn(user: String): Session = load { HubApi.login(user, logins.getValue(user)) }.also { sessions += it.token }

private fun vendor(user: String, tab: String? = null) = VendorStore(signIn(user), scope) {}.apply {
    tab?.let { this.tab = it }
    load { refreshQueue(); refreshMenu(); if (stall.isService) refreshBookings() }
}

fun staffShots() {
    shot("home") { HomeScreen(AppState(scope)) }
    shot("signin") { SignInScreen(AppState(scope)) }
    shot("setup") { SetupScreen(AppState(scope)) }

    shot("vendor-queue", dark = true) { VendorScreen(vendor("grilliant")) }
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

    val board = load { HubApi.board() }
    shot("board", w = 1600, h = 900, dark = true) { PickupBoard(board) }

    sessions.forEach { load { HubApi.logout(it) } }
}
