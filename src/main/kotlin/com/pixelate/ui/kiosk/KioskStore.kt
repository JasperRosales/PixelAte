package com.pixelate.ui.kiosk

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pixelate.data.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** State of the self-order kiosk: one shared tray for every stall in the hub. */
class KioskStore(private val scope: CoroutineScope) {
    var stalls by mutableStateOf<List<Stall>>(emptyList())
    var items by mutableStateOf<List<MenuItem>>(emptyList())
    var services by mutableStateOf<List<Service>>(emptyList())
    var loaded by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    /** Stall picked on the left; null shows every stall. */
    var focus by mutableStateOf<Int?>(null)

    /** itemId -> quantity */
    val tray = mutableStateMapOf<Int, Int>()

    var checkingOut by mutableStateOf(false)
    var placing by mutableStateOf(false)
    var ticket by mutableStateOf<OrderStatus?>(null)
    var tracking by mutableStateOf(false)
    var booking by mutableStateOf<Service?>(null)

    /** The "Tap to start your order" screen shown while nobody is using the kiosk. */
    var welcome by mutableStateOf(false)

    suspend fun refresh() {
        try {
            val s = HubApi.stalls()
            val m = HubApi.menu()
            val v = HubApi.services()
            stalls = s; items = m; services = v
            loaded = true
            // Anything that sold out or closed while it sat in the tray drops out.
            tray.keys.toList().forEach { id -> if (sellable().none { it.id == id }) tray.remove(id) }
        } catch (e: HubException) {
            error = e.message
        }
    }

    fun stall(id: Int) = stalls.firstOrNull { it.id == id }

    /** What the kiosk offers: available items from open stalls. Sold-out items hide themselves. */
    fun sellable(): List<MenuItem> {
        val open = stalls.filter { it.isOpen }.map { it.id }.toSet()
        return items.filter { it.available && it.stallId in open && (it.stock == null || it.stock > 0) }
    }

    fun add(item: MenuItem) {
        val now = tray[item.id] ?: 0
        if (item.stock != null && now >= item.stock) {
            error = "That's all the ${item.name} left today."
            return
        }
        tray[item.id] = now + 1
    }

    fun remove(item: MenuItem) {
        val now = tray[item.id] ?: return
        if (now <= 1) tray.remove(item.id) else tray[item.id] = now - 1
    }

    /** Tray grouped by stall, in the hub's stall order. */
    fun trayByStall(): List<Pair<Stall, List<Pair<MenuItem, Int>>>> {
        val lines = tray.mapNotNull { (id, qty) -> items.firstOrNull { it.id == id }?.let { it to qty } }
        return stalls.mapNotNull { s -> lines.filter { it.first.stallId == s.id }.takeIf { it.isNotEmpty() }?.let { s to it } }
    }

    val trayCount get() = tray.values.sum()
    val trayTotal get() = tray.entries.sumOf { (id, qty) -> (items.firstOrNull { it.id == id }?.priceCents ?: 0) * qty }

    fun place(name: String, table: String?, payment: String) {
        if (placing) return
        placing = true
        scope.launch {
            try {
                ticket = HubApi.placeOrder(
                    tray.map { (id, qty) -> CartLine(id, qty) }, name.trim(), table?.trim()?.takeIf { it.isNotEmpty() }, payment,
                )
                tray.clear()
                checkingOut = false
                refresh()
            } catch (e: HubException) {
                error = e.message
                refresh()
            } finally {
                placing = false
            }
        }
    }

    suspend fun refreshTicket() {
        val code = ticket?.code ?: return
        try {
            HubApi.orderStatus(code)?.let { ticket = it }
        } catch (_: HubException) {
            // Keep showing the last known status; the next poll tries again.
        }
    }

    fun track(code: String, onNotFound: () -> Unit) {
        scope.launch {
            try {
                val found = HubApi.orderStatus(code.trim())
                if (found == null) onNotFound() else { ticket = found; tracking = false }
            } catch (e: HubException) {
                error = e.message
            }
        }
    }

    /** Back to a clean menu for the next customer. */
    fun reset() {
        ticket = null
        tray.clear()
        focus = null
        checkingOut = false
        booking = null
        tracking = false
    }

    /** Nobody has touched the kiosk for a while: clear it and show the welcome screen. */
    fun idle() {
        reset()
        welcome = true
    }
}
