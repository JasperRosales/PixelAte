package com.pixelate.data

import kotlinx.serialization.Serializable

// What the screens work with. Money is always in centavos.

data class Stall(
    val id: Int, val slug: String, val name: String, val kind: String, val tagline: String,
    val color: String, val prefix: String, val isOpen: Boolean, val hours: String,
) {
    val isService get() = kind == "service"
}

/** [art] names the pixel picture drawn for it; [photoRev] above 0 means a photo was uploaded. */
data class MenuItem(
    val id: Int, val stallId: Int, val name: String, val description: String, val category: String,
    val priceCents: Int, val stock: Int?, val available: Boolean, val prepMinutes: Int,
    val art: String? = null, val photoRev: Int = 0,
)

data class Service(
    val id: Int, val stallId: Int, val name: String, val description: String,
    val minutes: Int, val priceCents: Int, val available: Boolean, val art: String? = null,
)

@Serializable data class Line(val name: String, val qty: Int, val note: String = "", val itemId: Int? = null, val price: Int = 0)

/**
 * One customer order and its strips. [waiting] is true while it still has to be paid at the
 * counter; [released] when it wasn't paid in time. [received]/[change] come back from a cash payment.
 */
@Serializable
data class OrderStatus(
    val code: String, val name: String = "", val table: String? = null, val payment: String = "cash",
    val ref: String? = null, val total: Int = 0, val placedAt: String = "", val paidAt: String? = null,
    val waiting: Boolean = false, val released: Boolean = false, val channel: String = "kiosk",
    val tickets: List<TicketStatus> = emptyList(),
    val received: Int? = null, val change: Int? = null, val ageSec: Int = 0, val expiresInSec: Int = 0,
) {
    val allDone get() = tickets.all { it.status in setOf("served", "cancelled", "void") }
}

@Serializable
data class TicketStatus(
    val id: Long, val stallId: Int, val stall: String, val color: String, val number: String,
    val status: String, val subtotal: Int, val paid: Boolean, val ahead: Int = 0,
    val items: List<Line> = emptyList(),
)

@Serializable
data class BoardStall(
    val stallId: Int, val stall: String, val color: String, val open: Boolean = true,
    val preparing: List<String> = emptyList(), val ready: List<String> = emptyList(),
)

@Serializable data class Slot(val start: String, val label: String, val left: Int, val free: Boolean)

@Serializable
data class Booking(
    val code: String, val stall: String, val color: String, val service: String, val price: Int,
    val name: String, val day: String, val time: String, val until: String, val status: String,
)

// ---- Staff ----

@Serializable
data class StaffStall(val id: Int, val name: String, val color: String, val kind: String, val tagline: String = "") {
    val isService get() = kind == "service"
}

@Serializable
data class Session(
    val token: String = "", val role: String = "", val name: String = "",
    val stall: StaffStall? = null, val error: String? = null,
)

@Serializable
data class VendorQueue(val open: Boolean = true, val tickets: List<VendorTicket> = emptyList(), val today: VendorToday = VendorToday())

@Serializable data class VendorToday(val served: Int = 0, val sales: Long = 0, val unpaid: Long = 0, val atCounter: Int = 0)

// ---- Cashier counter ----

data class CounterQueue(val waiting: List<OrderStatus> = emptyList(), val today: CounterToday = CounterToday())

data class CounterToday(val orders: Int = 0, val cash: Long = 0, val gcash: Long = 0)

@Serializable
data class VendorTicket(
    val id: Long, val number: String, val status: String, val name: String = "", val table: String? = null,
    val channel: String = "kiosk", val payment: String = "cash", val ref: String? = null, val paid: Boolean = false,
    val subtotal: Int = 0, val ageSec: Int = 0, val prepMinutes: Int = 10, val items: List<Line> = emptyList(),
)

@Serializable
data class VendorBookings(
    val open: Boolean = true, val chairs: Int = 1, val bookings: List<VendorBooking> = emptyList(),
    val today: BookingToday = BookingToday(),
)

@Serializable data class BookingToday(val done: Int = 0, val sales: Long = 0, val upcoming: Int = 0)

@Serializable
data class VendorBooking(
    val id: Long, val code: String, val service: String, val price: Int, val name: String, val phone: String = "",
    val status: String, val time: String, val until: String, val minutes: Int,
)

// ---- Admin ----

@Serializable
data class Report(
    val kpis: Kpis = Kpis(), val byHour: List<HourCount> = emptyList(), val byDay: List<DayTotal> = emptyList(),
    val byStall: List<StallTotal> = emptyList(), val topItems: List<TopItem> = emptyList(),
    val channels: List<ChannelTotal> = emptyList(), val daily: List<DailyRow> = emptyList(),
)

@Serializable
data class Kpis(
    val gross: Long = 0, val orders: Int = 0, val tickets: Int = 0, val bookings: Int = 0,
    val avgWaitMin: Double? = null, val avgPrepMin: Double? = null, val cancelled: Int = 0,
)

@Serializable data class HourCount(val hour: Int, val orders: Int)
@Serializable data class DayTotal(val day: String, val label: String, val gross: Long, val orders: Int)
@Serializable
data class StallTotal(
    val stallId: Int, val stall: String, val color: String, val kind: String,
    val gross: Long, val count: Int, val avgPrepMin: Double? = null,
)
@Serializable data class TopItem(val item: String, val stall: String, val color: String, val qty: Int, val gross: Long)
@Serializable data class ChannelTotal(val channel: String, val orders: Int, val gross: Long)
@Serializable data class DailyRow(val day: String, val stall: String, val count: Int, val gross: Long)

@Serializable
data class AdminStall(
    val id: Int, val name: String, val kind: String, val color: String, val tagline: String = "",
    val open: Boolean, val prefix: String, val hours: String, val items: Int, val soldOut: Int,
    val active: Int, val salesToday: Long, val staff: List<StaffAccount> = emptyList(),
)

@Serializable data class StaffAccount(val id: Int, val username: String, val name: String, val role: String = "vendor")
