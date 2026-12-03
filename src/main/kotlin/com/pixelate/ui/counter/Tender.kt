package com.pixelate.ui.counter

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import com.pixelate.ui.Keypad
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

/**
 * The tender pad: what's due, what the customer handed over (bill keys or the keypad), and the
 * change, in big type both the cashier and the customer can read. GCash takes the reference instead.
 * [wide] puts the figures and the pad side by side, for the take-payment dialog.
 */
@Composable
fun Tender(
    due: Int, initialPayment: String, initialRef: String?, busy: Boolean, modifier: Modifier = Modifier, wide: Boolean = false,
    onConfirm: (payment: String, received: Int?, ref: String?) -> Unit,
) {
    val p = LocalPalette.current
    var payment by remember(due, initialPayment) { mutableStateOf(initialPayment) }
    var pesos by remember(due) { mutableStateOf("") }
    var ref by remember(due, initialRef) { mutableStateOf(initialRef.orEmpty()) }
    val received = pesos.toLongOrNull()?.times(100)?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt()
    val change = received?.minus(due)
    val ok = if (payment == "cash") received != null && received >= due else ref.count(Char::isDigit) >= 8

    val figures: @Composable ColumnScope.() -> Unit = {
        Segmented(listOf("cash" to "Cash", "gcash" to "GCash"), payment, { payment = it }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(14.dp))
        Figure("Amount due", peso(due), p.text)
        if (payment == "cash") {
            Figure("Cash received", received?.let { peso(it) } ?: "₱0", if (received == null) p.muted else p.text)
            val changeColor by animateColorAsState(when { change == null -> p.muted; change >= 0 -> Hub.Mango; else -> Hub.Gumamela })
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.Bottom) {
                Text(if (change != null && change < 0) "Short by" else "Change", style = Type.Title, color = p.muted, modifier = Modifier.weight(1f))
                RollingText(change?.let { peso(kotlin.math.abs(it)) } ?: "₱0", Type.Hero, changeColor)
            }
        }
    }
    val pad: @Composable ColumnScope.() -> Unit = {
        if (payment == "cash") {
            // Bill keys add up, the way a customer hands over several bills.
            val bills = listOf(20, 50, 100, 200, 500, 1000)
            val add = { b: Int -> pesos = ((pesos.toLongOrNull() ?: 0) + b).toString() }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BillKey("Exact", Modifier.weight(1.2f), highlight = true) { pesos = ((due + 99) / 100).toString() }
                bills.take(3).forEach { b -> BillKey("₱$b", Modifier.weight(1f)) { add(b) } }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BillKey("Clear", Modifier.weight(1.2f)) { pesos = "" }
                bills.drop(3).forEach { b -> BillKey("₱$b", Modifier.weight(1f)) { add(b) } }
            }
            Spacer(Modifier.height(8.dp))
            Keypad(
                onDigit = { d -> if (pesos.length < 6) pesos = (pesos + d).trimStart('0') },
                onDelete = { pesos = pesos.dropLast(1) }, onDone = {}, extra = "00", keyHeight = 44.dp,
            )
        } else {
            Text("Check the payment in the City Hub GCash app, then type the reference from the customer's receipt.",
                style = Type.Body, color = p.muted)
            Spacer(Modifier.height(12.dp))
            HubField(ref, { ref = it.filter(Char::isDigit).take(13) }, "GCash reference number", placeholder = "13 digits", numeric = true)
        }
    }
    val confirm: @Composable () -> Unit = {
        HubButton(
            if (payment == "cash") "Take ${received?.let { peso(it) } ?: "cash"} and send to stalls" else "Confirm GCash and send to stalls",
            { onConfirm(payment, if (payment == "cash") received else null, ref.takeIf { payment == "gcash" }) },
            Modifier.fillMaxWidth(), height = 60.dp, style = Type.Title, busy = busy, enabled = ok,
        )
    }

    if (wide) {
        Row(modifier.clip(RoundedCornerShape(26.dp)).background(p.surface).padding(20.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(1f)) {
                figures()
                Spacer(Modifier.weight(1f))
                confirm()
            }
            Column(Modifier.width(320.dp)) { pad() }
        }
    } else {
        Column(modifier.clip(RoundedCornerShape(26.dp)).background(p.surface).padding(20.dp)) {
            figures()
            Spacer(Modifier.height(12.dp))
            pad()
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(14.dp))
            confirm()
        }
    }
}

@Composable
private fun Figure(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Bottom) {
        Text(label, style = Type.Title, color = LocalPalette.current.muted, modifier = Modifier.weight(1f))
        RollingText(value, Type.H1, color)
    }
}

@Composable
private fun BillKey(label: String, modifier: Modifier, highlight: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.height(46.dp).pressable(source).clip(RoundedCornerShape(14.dp))
            .background(if (highlight) Hub.Calamansi else p.raised)
            .clickable(source, indication = null, onClick = onClick).pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = Type.Title, color = if (highlight) Hub.White else p.text) }
}
