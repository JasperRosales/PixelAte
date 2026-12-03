package com.pixelate

import com.pixelate.data.*
import java.io.File
import java.nio.file.Files
import kotlin.test.*

/** The hub's rules against a fresh in-memory database for every test. */
class HubRulesTest {
    private val realNow = Clock.now

    @BeforeTest fun fresh() { HubDb.open(Database.inMemory()) }
    @AfterTest fun restoreClock() { Clock.now = realNow }

    private fun password(user: String) = Seed.accounts.first { it.username == user }.password

    @Test fun `every end-to-end check passes`() {
        val failed = HubCheck.run().filterNot { it.ok }
        assertTrue(failed.isEmpty(), failed.joinToString("\n") { "${it.name} ${it.detail}" })
    }

    @Test fun `unpaid kiosk orders are released after the hold time and give their stock back`() {
        val item = Catalog.menu().first { it.stock != null }
        val order = Orders.place(OrderRequest(listOf(CartLine(item.id, 2)), "Late"))
        assertEquals(item.stock!! - 2, Catalog.menu().first { it.id == item.id }.stock)

        val start = Clock.now()
        Clock.now = { start + (Orders.HOLD_MINUTES + 1) * 60_000L }
        val counter = Auth.login("counter", password("counter"))
        assertTrue(Counter.pending(counter.token).waiting.none { it.code == order.code })
        val status = assertNotNull(Orders.status(order.code))
        assertTrue(status.released)
        assertEquals(item.stock, Catalog.menu().first { it.id == item.id }.stock)
        val late = runCatching { Counter.settle(counter.token, order.code, "cash", status.total, null) }
        assertTrue(late.isFailure)
    }

    @Test fun `queue numbers count up per stall and paying sets the queue order`() {
        val counter = Auth.login("counter", password("counter"))
        val kape = Catalog.menu().first { it.name == "Kapeng Barako" }
        val first = Orders.place(OrderRequest(listOf(CartLine(kape.id, 1)), "A"))
        val second = Orders.place(OrderRequest(listOf(CartLine(kape.id, 1)), "B"))
        assertEquals("K-001", first.tickets.single().number)
        assertEquals("K-002", second.tickets.single().number)
        // B pays first, so B is ahead of A in the stall's queue.
        Counter.settle(counter.token, second.code, "gcash", null, "1234567890123")
        Counter.settle(counter.token, first.code, "cash", first.total, null)
        assertEquals(0, Orders.status(second.code)!!.tickets.single().ahead)
        assertEquals(1, Orders.status(first.code)!!.tickets.single().ahead)
    }

    @Test fun `five wrong passwords lock an account for a while`() {
        repeat(5) { runCatching { Auth.login("kape", "wrong-password") } }
        val locked = runCatching { Auth.login("kape", password("kape")) }
        assertTrue(locked.isFailure, "the right password should be refused while locked")
    }

    @Test fun `sample history loads, reports and clears without touching real orders`() {
        val admin = Auth.login("hubadmin", password("hubadmin"))
        val kape = Catalog.menu().first { it.name == "Kapeng Barako" }
        val real = Orders.place(OrderRequest(listOf(CartLine(kape.id, 1)), "Real"))
        assertTrue(Office.loadSamples(admin.token) > 100)
        val report = Office.report(admin.token, Clock.today().minusDays(29), Clock.today())
        assertTrue(report.kpis.gross > 0)
        Office.clearSamples(admin.token)
        assertNotNull(Orders.status(real.code))
        assertEquals(0, HubDb.db.int("select count(*) as n from orders where is_sample = 1"))
    }

    @Test fun `a database file reopens with the same data, and backs up`() {
        val dir = Files.createTempDirectory("pixelate-test").toFile()
        val file = File(dir, "hub.db")
        HubDb.open(Database.file(file))
        val code = Orders.place(OrderRequest(listOf(CartLine(Catalog.menu().first().id, 1)), "Keep")).code
        val admin = Auth.login("hubadmin", password("hubadmin"))
        val backup = Office.backup(admin.token, dir)
        assertTrue(backup.length() > 0)
        HubDb.db.close()
        HubDb.open(Database.file(file))
        assertNotNull(Orders.status(code))
        HubDb.db.close()
        HubDb.open(Database.file(backup))
        assertNotNull(Orders.status(code))
        dir.deleteRecursively()
    }
}
