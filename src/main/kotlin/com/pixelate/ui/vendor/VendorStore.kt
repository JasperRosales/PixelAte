package com.pixelate.ui.vendor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pixelate.data.*
import com.pixelate.ui.components.Env
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/** One stall's station: its queue, walk-in register, menu and (for service stalls) bookings. */
class VendorStore(val session: Session, private val scope: CoroutineScope, private val onSignedOut: () -> Unit) {
    val api = VendorApi(session.token)
    val stall: StaffStall = session.stall ?: error("Vendor session without a stall")

    var tab by mutableStateOf(if (stall.isService) "bookings" else "queue")
    var error by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)

    var queue by mutableStateOf<VendorQueue?>(null)
    var open by mutableStateOf(true)
    val busy = mutableStateListOf<Long>()
    private var seenNew = -1

    var menu by mutableStateOf<List<MenuItem>>(emptyList())
    var services by mutableStateOf<List<Service>>(emptyList())

    var day by mutableStateOf(LocalDate.now(ZoneId.of("Asia/Manila")))
    var bookings by mutableStateOf<VendorBookings?>(null)

    /** Walk-in register: itemId -> qty */
    val register = mutableStateMapOf<Int, Int>()
    var charging by mutableStateOf(false)

    private fun fail(e: HubException) {
        if (e.sessionEnded) onSignedOut() else error = e.message
    }

    private fun launch(block: suspend () -> Unit) = scope.launch {
        try { block() } catch (e: HubException) { fail(e) }
    }

    suspend fun refreshQueue() {
        try {
            val q = api.queue()
            val newCount = q.tickets.count { it.status == "new" }
            if (seenNew in 0 until newCount && !Env.preview) java.awt.Toolkit.getDefaultToolkit().beep()
            seenNew = newCount
            queue = q
            open = q.open
        } catch (e: HubException) { fail(e) }
    }

    suspend fun refreshMenu() {
        try {
            menu = HubApi.menu().filter { it.stallId == stall.id }
            services = HubApi.services().filter { it.stallId == stall.id }
        } catch (e: HubException) { fail(e) }
    }

    suspend fun refreshBookings() {
        try {
            val b = api.bookings(day)
            bookings = b
            open = b.open
        } catch (e: HubException) { fail(e) }
    }

    fun act(ticket: VendorTicket, action: String) {
        if (ticket.id in busy) return
        busy += ticket.id
        launch {
            try { api.ticket(ticket.id, action); refreshQueue() } finally { busy -= ticket.id }
        }
    }

    fun switchOpen(value: Boolean) {
        open = value
        launch { api.setOpen(value) }
    }

    fun saveItem(item: MenuItem?, name: String, description: String, category: String, price: Int, stock: Int?,
                 available: Boolean, prep: Int, art: String?, after: () -> Unit) = launch {
        api.saveItem(item, name, description, category, price, stock, available, prep, art)
        refreshMenu()
        notice = if (item == null) "$name added to your menu" else "$name saved"
        after()
    }

    fun toggle(item: MenuItem, available: Boolean) = launch {
        api.saveItem(item, item.name, item.description, item.category, item.priceCents, item.stock, available, item.prepMinutes)
        refreshMenu()
    }

    fun restock(item: MenuItem, stock: Int?) = launch {
        api.saveItem(item, item.name, item.description, item.category, item.priceCents, stock,
            available = item.available || (stock ?: 1) > 0, prepMinutes = item.prepMinutes)
        refreshMenu()
    }

    /** Opens a file picker, shrinks the chosen photo and saves it for [item]. */
    fun pickPhoto(item: MenuItem) {
        val jpeg = com.pixelate.ui.components.choosePhoto() ?: return
        launch {
            api.setPhoto(item.id, jpeg)
            refreshMenu()
            notice = "Photo saved for ${item.name}"
        }
    }

    fun removePhoto(item: MenuItem) = launch {
        api.setPhoto(item.id, null)
        refreshMenu()
        notice = "${item.name} shows its pixel picture again"
    }

    fun delete(item: MenuItem, after: () -> Unit) = launch {
        api.deleteItem(item.id)
        refreshMenu()
        notice = "${item.name} removed"
        after()
    }

    fun ring(name: String, payment: String, ref: String?) {
        if (charging || register.isEmpty()) return
        charging = true
        launch {
            try {
                val order = api.ring(register.map { (id, q) -> CartLine(id, q) }, name.ifBlank { "Walk-in" }, payment, ref)
                register.clear()
                notice = "${order.tickets.firstOrNull()?.number ?: order.code} is in your queue"
                refreshQueue()
                refreshMenu()
            } finally { charging = false }
        }
    }

    fun setBooking(b: VendorBooking, status: String) = launch {
        api.setBooking(b.id, status)
        refreshBookings()
    }

    fun walkIn(service: Service, name: String, after: () -> Unit) = launch {
        val b = api.walkIn(service.id, name)
        notice = "${b.name} started: ${b.service} until ${b.until}"
        refreshBookings()
        after()
    }

    fun toggleService(s: Service, available: Boolean) = launch {
        api.saveService(s, available)
        refreshMenu()
    }

    fun signOut() {
        scope.launch { HubApi.logout(session.token); onSignedOut() }
    }
}
