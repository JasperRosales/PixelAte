package com.pixelate.data

import java.time.LocalDate

/**
 * End-to-end walk through the hub's rules on an open database: a kiosk order waits at the
 * counter, the cashier takes the money, the stall cooks it, the pickup screen shows it, plus a
 * counter order, a booking, the office report and the lockouts. Used by the unit tests and by
 * the installed app's `--self-test` in CI. Returns one line per check.
 */
object HubCheck {
    data class Check(val name: String, val ok: Boolean, val detail: String = "")

    fun run(): List<Check> {
        val out = mutableListOf<Check>()
        fun check(name: String, ok: Boolean, detail: Any? = null) { out += Check(name, ok, detail?.toString() ?: "") }
        fun <T> attempt(block: () -> T): kotlin.Result<T> = runCatching(block)

        val pw = Seed.accounts.associate { it.username to it.password }
        val menu = Catalog.menu()
        val kape = menu.first { it.name == "Kapeng Barako" }
        val gril = menu.first { it.name == "Chicken Shawarma Wrap" }

        // Kiosk: one tray, two stalls, held until paid.
        val order = Orders.place(OrderRequest(listOf(CartLine(kape.id, 2), CartLine(gril.id, 1, "no onions")), "Check", "T99", "cash"))
        check("tray split into one ticket per stall", order.tickets.size == 2, order.tickets.joinToString { it.number })
        check("kiosk order waits at the counter", order.waiting && order.tickets.all { it.status == "hold" })

        val grilliant = Auth.login("grilliant", pw.getValue("grilliant"))
        val before = Stations.queue(grilliant.token).tickets.map { it.number }
        check("stall doesn't see it before payment", order.tickets.none { it.number in before })

        val counter = Auth.login("counter", pw.getValue("counter"))
        check("cashier sees it waiting", Counter.pending(counter.token).waiting.any { it.code == order.code })
        val short = attempt { Counter.settle(counter.token, order.code, "cash", order.total - 100, null) }
        check("short cash is refused", short.exceptionOrNull()?.message?.contains("short") == true)
        val paid = Counter.settle(counter.token, order.code, "cash", order.total + 5000, null)
        check("cash payment gives change", paid.change == 5000 && !paid.waiting, "change ${paid.change}")
        val again = attempt { Counter.settle(counter.token, order.code, "cash", order.total, null) }
        check("an order can't be paid twice", again.exceptionOrNull()?.message?.contains("already paid") == true)

        val grilTicket = paid.tickets.first { it.stallId == gril.stallId }
        check("stall sees it once paid", Stations.queue(grilliant.token).tickets.any { it.id == grilTicket.id })
        Stations.setTicket(grilliant.token, grilTicket.id, "start")
        Stations.setTicket(grilliant.token, grilTicket.id, "ready")
        check("customer ticket shows Ready", Orders.status(order.code)!!.tickets.first { it.id == grilTicket.id }.status == "ready")
        check("pickup screen lists it", Orders.board().any { grilTicket.number in it.ready }, grilTicket.number)
        val other = attempt { Stations.setTicket(grilliant.token, paid.tickets.first { it.stallId == kape.stallId }.id, "start") }
        check("a stall can't move another stall's ticket", other.exceptionOrNull()?.message?.contains("isn't in your queue") == true)

        // Counter order for a walk-up customer: paid at once, straight to the stalls.
        val rung = Orders.place(OrderRequest(listOf(CartLine(kape.id, 1)), "Walk-up", null, "cash", null, "counter", counter.token, 10000))
        check("counter order goes straight to the stall", !rung.waiting && rung.tickets.all { it.status == "new" }, "change ${rung.change}")
        val gcash = attempt { Orders.place(OrderRequest(listOf(CartLine(kape.id, 1)), "", null, "gcash", null, "counter", counter.token)) }
        check("counter GCash needs a reference", gcash.exceptionOrNull()?.message?.contains("reference") == true)

        // Released orders put their stock back.
        val counted = menu.first { it.stock != null }
        val held = Orders.place(OrderRequest(listOf(CartLine(counted.id, 2)), "Check"))
        Counter.void(counter.token, held.code)
        check("voiding returns stock", Catalog.menu().first { it.id == counted.id }.stock == counted.stock)

        // Bookings.
        val service = Catalog.services().first()
        val slot = Bookings.slots(service.id, LocalDate.now(Clock.zone).plusDays(1)).firstOrNull { it.free }
        check("tomorrow has free slots", slot != null)
        if (slot != null) {
            val b = Bookings.book(service.id, slot.start, "Check", "09170000000")
            check("booking confirmed", b.status == "booked", "${b.day} ${b.time}")
        }

        // Office and access rules.
        val admin = Auth.login("hubadmin", pw.getValue("hubadmin"))
        val report = Office.report(admin.token, Clock.today().minusDays(6), Clock.today())
        check("office report counts paid sales", report.kpis.gross > 0, pesoText(report.kpis.gross))
        check("vendors can't open the office report", attempt { Office.report(grilliant.token, Clock.today(), Clock.today()) }.isFailure)
        check("cashiers can't move stall tickets", attempt { Stations.setTicket(counter.token, grilTicket.id, "serve") }.isFailure)
        check("wrong password is refused", attempt { Auth.login("kape", "nope") }.isFailure)
        check("unlock needs the right password", attempt { Auth.unlock(counter.token, "nope") }.isFailure &&
            attempt { Auth.unlock(counter.token, pw.getValue("counter")) }.isSuccess)
        listOf(grilliant, counter, admin).forEach { Auth.logout(it.token) }
        return out
    }
}
