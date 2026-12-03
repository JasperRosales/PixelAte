package com.pixelate.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.pixelate.data.OrderStatus
import com.pixelate.data.TicketStatus
import com.pixelate.ui.theme.Hub
import com.pixelate.ui.theme.Type
import com.pixelate.ui.theme.stallColor

/**
 * One piece of a paper ticket. Where two pieces meet, each has a half-circle
 * bite at the corners, so stacked pieces read as one perforated stub.
 */
class TicketPieceShape(
    private val notchTop: Boolean,
    private val notchBottom: Boolean,
    private val radius: Dp = 18.dp,
    private val notch: Dp = 12.dp,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { radius.toPx() }
        val n = with(density) { notch.toPx() }
        val top = CornerRadius(if (notchTop) 0f else r)
        val bottom = CornerRadius(if (notchBottom) 0f else r)
        val base = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, top, top, bottom, bottom)) }
        val bites = Path().apply {
            fun bite(x: Float, y: Float) = addOval(androidx.compose.ui.geometry.Rect(Offset(x, y), n))
            if (notchTop) { bite(0f, 0f); bite(size.width, 0f) }
            if (notchBottom) { bite(0f, size.height); bite(size.width, size.height) }
        }
        return Outline.Generic(Path.combine(PathOperation.Difference, base, bites))
    }
}

/** Dashed tear line between two ticket pieces. */
@Composable
fun Perforation(color: Color, inset: Dp = 18.dp) {
    Canvas(Modifier.fillMaxWidth().height(2.dp).padding(horizontal = inset)) {
        drawLine(
            color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())), cap = StrokeCap.Round,
        )
    }
}

/** The customer's ticket: the order code on top, then one tear-off strip per stall. */
@Composable
fun OrderTicket(order: OrderStatus, modifier: Modifier = Modifier) {
    val strips = order.tickets
    Column(modifier.widthIn(max = 600.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(TicketPieceShape(false, true)).background(Hub.Ink)
                .padding(start = 32.dp, end = 32.dp, top = 26.dp, bottom = 24.dp)
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("Your order code", style = Type.Strong, color = Color(0xFFB8C7D4))
                    Text(order.code, style = Type.Hero, color = Hub.Mango)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(peso(order.total), style = Type.H2, color = Hub.White)
                    Text(
                        when {
                            order.waiting -> "To pay at the counter"
                            order.released -> "Released unpaid"
                            order.payment == "gcash" -> "Paid with GCash"
                            else -> "Paid in cash"
                        },
                        style = Type.Small, color = if (order.waiting) Hub.Mango else Color(0xFFB8C7D4),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            val who = listOfNotNull(
                order.name.takeIf { it.isNotBlank() }?.let { "For $it" },
                order.table?.let { "Table ${it.removePrefix("T")}" },
                order.placedAt.takeIf { it.isNotBlank() }?.let { "Placed $it" },
            ).joinToString("   ")
            Text(who, style = Type.Strong, color = Hub.White)
        }
        strips.forEachIndexed { i, t ->
            Box(Modifier.fillMaxWidth().background(Color.Transparent)) {
                TicketStrip(t, last = i == strips.lastIndex)
            }
        }
    }
}

private fun stepOf(status: String) = when (status) { "new" -> 0; "preparing" -> 1; "ready" -> 2; "served" -> 3; else -> -1 }

/** The art for a ticket line: the item's own choice when it still exists, else a guess from its name. */
private fun lineArt(name: String) = FoodArt.pick(null, name)

@Composable
private fun TicketStrip(t: TicketStatus, last: Boolean) {
    val color = stallColor(t.color)
    val ready = t.status == "ready"
    val bg by animateColorAsState(if (ready) Hub.MangoWash else Hub.White, tween(600))
    val shape = TicketPieceShape(notchTop = true, notchBottom = !last)
    Column(Modifier.fillMaxWidth().clip(shape).background(bg).border(1.dp, Color(0xFFDDE5E1), shape)) {
        Perforation(Color(0xFFC9D3CF))
        Row(Modifier.padding(start = 22.dp, end = 26.dp, top = 18.dp, bottom = 20.dp), verticalAlignment = Alignment.Top) {
            // The stall's own number, in the stall's colour.
            Column(
                Modifier.width(132.dp).clip(RoundedCornerShape(14.dp)).background(color).padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(t.number, style = Type.Number, color = com.pixelate.ui.theme.onColor(color))
                Text("queue number", style = Type.Label, color = com.pixelate.ui.theme.onColor(color).copy(alpha = 0.85f))
            }
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                Text(t.stall, style = Type.H3, color = Hub.Ink)
                Spacer(Modifier.height(2.dp))
                Text(headline(t), style = Type.Title, color = if (ready) Hub.MangoDeep else Hub.Ink)
                Spacer(Modifier.height(12.dp))
                StatusSteps(stepOf(t.status), color)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    t.items.take(4).forEach { line ->
                        ArtTile(lineArt(line.name), color, Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)), spritePadding = 3.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(t.items.joinToString(", ") { "${it.qty}× ${it.name}" }, style = Type.Small, color = Hub.Slate, maxLines = 2)
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(peso(t.subtotal), style = Type.Money, color = Hub.Ink)
                    Spacer(Modifier.width(10.dp))
                    when {
                        t.status == "cancelled" -> Pill("Cancelled by the stall", Hub.Gumamela)
                        t.status == "void" -> Pill("Released unpaid", Hub.Gumamela)
                        t.paid -> Pill("Paid", Hub.Calamansi)
                        else -> Pill("Pay at the counter", Hub.MangoDeep)
                    }
                }
            }
        }
    }
}

private fun headline(t: TicketStatus) = when (t.status) {
    "hold" -> "Starts once you've paid at the counter"
    "void" -> "Not paid in time, so it was released"
    "new" -> if (t.ahead > 0) "In line: ${t.ahead} ahead of you" else "Received, you're next"
    "preparing" -> "Being prepared now"
    "ready" -> "Ready! Pick it up at the stall"
    "served" -> "Picked up. Enjoy!"
    else -> "This part was cancelled"
}

/** Received → Preparing → Ready → Picked up, filled up to the current step. */
@Composable
fun StatusSteps(step: Int, color: Color, modifier: Modifier = Modifier, onDark: Boolean = false) {
    val labels = listOf("Received", "Preparing", "Ready", "Picked up")
    val off = if (onDark) Color(0xFF2A4967) else Color(0xFFE1E8E5)
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            labels.indices.forEach { i ->
                val fill = when {
                    step < 0 -> off
                    i == 2 && step == 2 -> Hub.Mango
                    i <= step -> color
                    else -> off
                }
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(50)).background(fill))
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            labels.forEachIndexed { i, l ->
                Text(l, style = Type.Label, color = if (i == step) (if (onDark) Hub.White else Hub.Ink) else Hub.Slate, modifier = Modifier.weight(1f))
            }
        }
    }
}
