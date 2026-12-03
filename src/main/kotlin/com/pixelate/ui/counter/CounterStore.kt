package com.pixelate.ui.counter

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pixelate.data.*
import com.pixelate.ui.components.Env
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The cashier counter, like the front counter of a fast-food place: kiosk orders queue here
 * until the customer pays, and the cashier can ring up an order for any stall.
 */
class CounterStore(val session: Session, private val scope: CoroutineScope, private val onSignedOut: () -> Unit) {
    val api = CounterApi(session.token)

    var tab by mutableStateOf("pay")
    var error by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)

    var queue by mutableStateOf<CounterQueue?>(null)
    /** Code of the waiting order on the tender pad. */
    var selected by mutableStateOf<String?>(null)
    /** The order just paid, shown as a confirmation until the next customer. */
    var receipt by mutableStateOf<OrderStatus?>(null)
    private var seen = -1

    var stalls by mutableStateOf<List<Stall>>(emptyList())
    var menu by mutableStateOf<List<MenuItem>>(emptyList())
    var focus by mutableStateOf<Int?>(null)
    /** Counter order being rung up: itemId -> qty */
    val cart = mutableStateMapOf<Int, Int>()
    var tendering by mutableStateOf(false)

    val waiting: List<OrderStatus> get() = queue?.waiting.orEmpty()
    val current: OrderStatus? get() = waiting.firstOrNull { it.code == selected }

    private fun fail(e: HubException) { if (e.sessionEnded) onSignedOut() else error = e.message }

    suspend fun refresh() {
        try {
            val q = api.pending()
            if (seen in 0 until q.waiting.size && !Env.preview) java.awt.Toolkit.getDefaultToolkit().beep()
            seen = q.waiting.size
            queue = q
            if (selected == null || q.waiting.none { it.code == selected }) selected = q.waiting.firstOrNull()?.code
        } catch (e: HubException) { fail(e) }
    }

    suspend fun refreshMenu() {
        try {
            stalls = HubApi.stalls().filter { !it.isService }
            menu = HubApi.menu()
            if (focus == null) focus = stalls.firstOrNull { it.isOpen }?.id ?: stalls.firstOrNull()?.id
        } catch (e: HubException) { fail(e) }
    }

    fun sellable(stall: Int?): List<MenuItem> {
        val open = stalls.filter { it.isOpen }.map { it.id }.toSet()
        return menu.filter { (stall == null || it.stallId == stall) && it.available && it.stallId in open && (it.stock == null || it.stock > 0) }
    }

    fun add(item: MenuItem) {
        val q = cart[item.id] ?: 0
        if (item.stock != null && q >= item.stock) { error = "Only ${item.stock} ${item.name} left."; return }
        cart[item.id] = q + 1
    }

    fun remove(item: MenuItem) {
        val q = cart[item.id] ?: return
        if (q <= 1) cart.remove(item.id) else cart[item.id] = q - 1
    }

    val cartTotal: Int get() = cart.entries.sumOf { (id, q) -> (menu.firstOrNull { it.id == id }?.priceCents ?: 0) * q }

    private fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { block() } catch (e: HubException) { fail(e) } finally { busy = false }
        }
    }

    /** Takes the money for the selected kiosk order and sends it to the stalls. */
    fun settle(order: OrderStatus, payment: String, received: Int?, ref: String?) = run {
        receipt = api.settle(order.code, payment, received, ref)
        selected = null
        refresh()
    }

    fun release(order: OrderStatus) = run {
        api.void(order.code)
        selected = null
        refresh()
    }

    /** Rings up a walk-up customer's order; it is paid now and goes straight to the stalls. */
    fun ring(name: String, payment: String, received: Int?, ref: String?) = run {
        receipt = api.ring(cart.map { (id, q) -> CartLine(id, q) }, name.ifBlank { "Counter" }, payment, received, ref)
        cart.clear()
        tendering = false
        refreshMenu()
        refresh()
    }

    fun signOut() { scope.launch { HubApi.logout(session.token); onSignedOut() } }
}
