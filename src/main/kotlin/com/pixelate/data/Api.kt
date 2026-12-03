package com.pixelate.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/** Runs database work off the UI thread. */
suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

/** What a customer (or the kiosk and boards) can do. */
object HubApi {
    suspend fun stalls(): List<Stall> = io { Catalog.stalls() }
    suspend fun menu(): List<MenuItem> = io { Catalog.menu() }
    suspend fun services(): List<Service> = io { Catalog.services() }
    suspend fun photo(itemId: Int): ByteArray? = io { Catalog.photo(itemId) }

    suspend fun placeOrder(lines: List<CartLine>, name: String, table: String?, payment: String): OrderStatus =
        io { Orders.place(OrderRequest(lines, name, table, payment)) }

    suspend fun orderStatus(code: String): OrderStatus? = io { Orders.status(code) }
    suspend fun board(): List<BoardStall> = io { Orders.board() }
    suspend fun slots(serviceId: Int, day: LocalDate): List<Slot> = io { Bookings.slots(serviceId, day) }
    suspend fun book(serviceId: Int, start: String, name: String, phone: String): Booking = io { Bookings.book(serviceId, start, name, phone) }
    suspend fun login(username: String, password: String): Session = io { Auth.login(username, password) }
    suspend fun unlock(token: String, password: String) = io { Auth.unlock(token, password) }
    suspend fun logout(token: String) { runCatching { io { Auth.logout(token) } } }
}

/** A signed-in vendor's station. Every call carries the session token. */
class VendorApi(private val token: String) {
    suspend fun queue(): VendorQueue = io { Stations.queue(token) }
    suspend fun ticket(id: Long, action: String) = io { Stations.setTicket(token, id, action) }
    suspend fun setOpen(open: Boolean) = io { Stations.setOpen(token, open) }

    suspend fun saveItem(item: MenuItem?, name: String, description: String, category: String, priceCents: Int,
                         stock: Int?, available: Boolean, prepMinutes: Int, art: String? = item?.art): Int =
        io { Stations.saveItem(token, item, name, description, category, priceCents, stock, available, prepMinutes, art) }

    suspend fun deleteItem(id: Int) = io { Stations.deleteItem(token, id) }
    suspend fun setPhoto(id: Int, jpeg: ByteArray?) = io { Stations.setPhoto(token, id, jpeg) }
    suspend fun bookings(day: LocalDate): VendorBookings = io { Bookings.forVendor(token, day) }
    suspend fun setBooking(id: Long, status: String) = io { Bookings.setStatus(token, id, status) }
    suspend fun saveService(s: Service, available: Boolean, priceCents: Int = s.priceCents) = io { Bookings.saveService(token, s, available, priceCents) }
    suspend fun walkIn(serviceId: Int, name: String) = io { Bookings.book(serviceId, "now", name, "", token) }

    suspend fun ring(lines: List<CartLine>, name: String, payment: String, ref: String?) =
        io { Orders.place(OrderRequest(lines, name, null, payment, ref, channel = "pos", token = token)) }
}

/** The cashier counter. */
class CounterApi(private val token: String) {
    suspend fun pending(): CounterQueue = io { Counter.pending(token) }
    suspend fun settle(code: String, payment: String, received: Int?, ref: String?): OrderStatus =
        io { Counter.settle(token, code, payment, received, ref) }
    suspend fun void(code: String) = io { Counter.void(token, code) }

    suspend fun ring(lines: List<CartLine>, name: String, payment: String, received: Int?, ref: String?): OrderStatus =
        io { Orders.place(OrderRequest(lines, name, null, payment, ref, channel = "counter", token = token, received = received)) }
}

/** The hub admin's office. */
class AdminApi(private val token: String) {
    suspend fun report(from: LocalDate, to: LocalDate): Report = io { Office.report(token, from, to) }
    suspend fun stalls(): List<AdminStall> = io { Office.stalls(token) }
    suspend fun hubStaff(): List<StaffAccount> = io { Office.hubStaff(token) }
    suspend fun setStallOpen(id: Int, open: Boolean) = io { Office.setStallOpen(token, id, open) }
    suspend fun resetPassword(staffId: Int, password: String) = io { Office.resetPassword(token, staffId, password) }
    suspend fun backup(dir: File): File = io { Office.backup(token, dir) }
    suspend fun loadSamples(): Int = io { Office.loadSamples(token) }
    suspend fun clearSamples() = io { Office.clearSamples(token) }
}
