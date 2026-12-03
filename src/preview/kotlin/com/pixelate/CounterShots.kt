package com.pixelate

import com.pixelate.ui.counter.CounterScreen
import com.pixelate.ui.counter.CounterStore

/** The cashier counter: the pay queue, a counter order being rung up, and the paid confirmation. */
fun counterShots() {
    val session = signIn("counter")
    val pay = CounterStore(session, scope) {}.apply { load { refresh(); refreshMenu() } }
    shot("counter-pay", dark = true) { CounterScreen(pay) }

    val ring = CounterStore(session, scope) {}.apply {
        tab = "order"
        load { refresh(); refreshMenu() }
        sellable(focus).take(3).forEachIndexed { i, item -> repeat(i % 2 + 1) { add(item) } }
    }
    shot("counter-order", dark = true) { CounterScreen(ring) }
    ring.tendering = true
    shot("counter-tender", dark = true) { CounterScreen(ring) }

    // Pay one of the waiting kiosk orders for real, then show the confirmation.
    val paid = CounterStore(session, scope) {}.apply {
        load { refresh() }
        val order = waiting.firstOrNull()
        if (order != null) {
            receipt = load { api.settle(order.code, "cash", ((order.total / 100) + 100) / 100 * 100 * 100, null) }
            load { refresh() }
        }
    }
    shot("counter-paid", dark = true) { CounterScreen(paid) }
}
