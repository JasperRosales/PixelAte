package com.pixelate

import com.pixelate.data.*
import com.pixelate.ui.kiosk.KioskScreen
import com.pixelate.ui.kiosk.KioskStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

private fun kiosk(): KioskStore {
    val store = KioskStore(CoroutineScope(Dispatchers.Unconfined))
    load { store.refresh() }
    return store
}

private fun KioskStore.fillTray() {
    val sell = sellable()
    sell.filter { it.name.startsWith("Iced Spanish") || it.name.startsWith("Chicken Shawarma") }.forEach { add(it) }
    sell.firstOrNull { it.name.startsWith("Chicken Shawarma") }?.let { add(it) }
    sell.firstOrNull { it.name.startsWith("Classic Carbonara") }?.let { add(it) }
}

val sampleTicket = OrderStatus(
    code = "K7QA", name = "Ana", table = "T07", payment = "cash", total = 51300, placedAt = "12:41 PM", paidAt = null,
    tickets = listOf(
        TicketStatus(1, 1, "Kape at Keso", "#B7791F", "K-031", "ready", 12000, true, 0, listOf(Line("Iced Spanish Latte", 1))),
        TicketStatus(2, 2, "Trattoria Pagi", "#2370CD", "T-018", "preparing", 16500, true, 0, listOf(Line("Classic Carbonara", 1))),
        TicketStatus(3, 3, "Grilliant Shawarma Station", "#D64545", "G-044", "new", 22800, true, 2,
            listOf(Line("Chicken Shawarma Wrap", 2), Line("Cucumber Mint Cooler", 1))),
    ),
)

fun kioskShots() {
    val store = kiosk()
    store.fillTray()
    shot("kiosk") { KioskScreen(store) }

    val focused = kiosk().apply { fillTray(); focus = stalls.first { it.slug == "trattoria-pagi" }.id }
    shot("kiosk-stall") { KioskScreen(focused) }

    val checkout = kiosk().apply { fillTray(); checkingOut = true }
    shot("checkout") { KioskScreen(checkout) }

    val waiting = kiosk().apply {
        ticket = sampleTicket.copy(waiting = true, expiresInSec = 1700, tickets = sampleTicket.tickets.map { it.copy(status = "hold", ahead = 0, paid = false) })
    }
    shot("ticket-waiting") { KioskScreen(waiting) }
    val ticket = kiosk().apply { this.ticket = sampleTicket.copy(paidAt = "12:43 PM") }
    shot("ticket") { KioskScreen(ticket) }
    shot("welcome", dark = true) { KioskScreen(kiosk().apply { welcome = true }) }

    val booking = kiosk().apply { focus = stalls.first { it.isService }.id; this.booking = services.first() }
    shot("booking") { KioskScreen(booking) }
}
