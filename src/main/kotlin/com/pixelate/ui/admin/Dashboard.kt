package com.pixelate.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.pixelate.data.Report
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

/** Overview: headline numbers, when the hub is busiest, how each stall is doing, what sells. */
@Composable
fun Dashboard(store: AdminStore) {
    val r = store.report ?: return Loading(text = "Adding up the numbers")
    val prev = store.previous
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val channels = r.channels.associate { it.channel to it.orders }
            Kpi("Gross sales", peso(r.kpis.gross), change(r.kpis.gross.toDouble(), prev?.kpis?.gross?.toDouble()), store, Modifier.weight(1f))
            Kpi("Orders", "%,d".format(r.kpis.orders), change(r.kpis.orders.toDouble(), prev?.kpis?.orders?.toDouble()), store, Modifier.weight(1f),
                note = "Kiosk ${channels["kiosk"] ?: 0}, counter ${channels["counter"] ?: 0}, stall walk-in ${channels["pos"] ?: 0}")
            Kpi("Average wait", r.kpis.avgWaitMin?.let { "%.1f min".format(it) } ?: "No data",
                change(r.kpis.avgWaitMin, prev?.kpis?.avgWaitMin, lowerIsBetter = true), store, Modifier.weight(1f),
                note = r.kpis.avgPrepMin?.let { "Paid to ready. Cooking alone: %.1f min".format(it) })
            Kpi("Bookings done", "%,d".format(r.kpis.bookings), change(r.kpis.bookings.toDouble(), prev?.kpis?.bookings?.toDouble()), store, Modifier.weight(1f),
                note = "${r.kpis.cancelled} food tickets cancelled")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
            Card("Busiest hours", "Orders placed in each hour, all stalls", Modifier.weight(1.25f).fillMaxHeight()) {
                val hours = r.byHour.filter { it.hour in 9..22 }
                ColumnChart(
                    hours.map { hourLabel(it.hour) }, hours.map { it.orders }, Hub.Ink,
                    tooltipFor = { i -> listOf(hourRange(hours[i].hour), "${hours[i].orders} orders") },
                )
            }
            Card("Sales by stall", "Food is tickets; the studio is finished bookings", Modifier.weight(1f).fillMaxHeight()) {
                StallBars(r)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
            Card("Daily sales", if (store.range == 1) "Pick 7 or 30 days to see a trend" else "Gross sales per day", Modifier.weight(1.25f).fillMaxHeight()) {
                if (r.byDay.size >= 2) TrendChart(
                    r.byDay.map { it.label }, r.byDay.map { it.gross }, Hub.Ink,
                    tooltipFor = { i ->
                        val d = r.byDay[i]
                        listOf(if (i == r.byDay.lastIndex) "${d.label} (today so far)" else d.label, "${peso(d.gross)} from ${d.orders} orders")
                    },
                ) else Text("Today so far: ${peso(r.kpis.gross)} from ${r.kpis.orders} orders.", style = Type.Body, color = Hub.Slate)
            }
            Card("Best sellers", "By quantity sold", Modifier.weight(1f).fillMaxHeight()) {
                TopItems(r)
            }
        }
    }
}

private fun hourLabel(h: Int) = when { h == 12 -> "12pm"; h > 12 -> "${h - 12}pm"; else -> "${h}am" }
private fun hourRange(h: Int) = "${hourLabel(h)} to ${hourLabel(h + 1)}"

private data class Change(val text: String, val good: Boolean, val up: Boolean)

private fun change(now: Double?, before: Double?, lowerIsBetter: Boolean = false): Change? {
    if (now == null || before == null || before == 0.0) return null
    val pct = (now - before) / before * 100
    if (kotlin.math.abs(pct) < 0.5) return Change("Same as before", true, true)
    val up = pct > 0
    return Change("%+.0f%% vs previous".format(pct), up != lowerIsBetter, up)
}

@Composable
private fun Kpi(label: String, value: String, change: Change?, store: AdminStore, modifier: Modifier, note: String? = null) {
    Panel(modifier, padding = 20.dp) {
        Text(label, style = Type.Strong, color = Hub.Slate)
        Spacer(Modifier.height(4.dp))
        Text(value, style = Type.H1, color = Hub.Ink, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        if (change != null) Row(verticalAlignment = Alignment.CenterVertically) {
            val c = if (change.good) Hub.CalamansiDeep else Hub.Gumamela
            Icon(if (change.up) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown, null,
                tint = c, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(change.text.replace("previous", "previous ${if (store.range == 1) "day" else "${store.range} days"}"),
                style = Type.Small, color = if (change.good) Hub.CalamansiDeep else Color(0xFFB3263F))
        }
        if (note != null) Text(note, style = Type.Small, color = Hub.Slate)
    }
}

@Composable
private fun Card(title: String, subtitle: String, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Panel(modifier, padding = 22.dp) {
        Text(title, style = Type.H3, color = Hub.Ink)
        Text(subtitle, style = Type.Small, color = Hub.Slate)
        Spacer(Modifier.height(16.dp))
        content()
    }
}

/** One labelled bar per stall in the stall's colour; names and values stay in ink. */
@Composable
private fun StallBars(r: Report) {
    val max = r.byStall.maxOfOrNull { it.gross }?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        r.byStall.forEach { s ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StallDot(stallColor(s.color), 10.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(s.stall, style = Type.Strong, color = Hub.Ink, modifier = Modifier.weight(1f), maxLines = 1)
                    Text(peso(s.gross), style = Type.Money, color = Hub.Ink)
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(20.dp)) {
                    Box(
                        Modifier.fillMaxWidth((s.gross.toFloat() / max).coerceIn(0.005f, 1f)).fillMaxHeight()
                            .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)).background(stallColor(s.color))
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    if (s.kind == "service") "${s.count} bookings done"
                    else "${s.count} tickets" + (s.avgPrepMin?.let { ", %.1f min average prep".format(it) } ?: ""),
                    style = Type.Small, color = Hub.Slate,
                )
            }
        }
    }
}

@Composable
private fun TopItems(r: Report) {
    if (r.topItems.isEmpty()) { Text("No sales in this period yet.", style = Type.Body, color = Hub.Slate); return }
    val max = r.topItems.maxOf { it.qty }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        r.topItems.take(6).forEachIndexed { i, t ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", style = Type.H3, color = Hub.Slate, modifier = Modifier.width(26.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.item, style = Type.Strong, color = Hub.Ink, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StallDot(stallColor(t.color), 8.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(t.stall, style = Type.Small, color = Hub.Slate, maxLines = 1)
                    }
                }
                Box(Modifier.width(90.dp).height(8.dp).clip(RoundedCornerShape(50)).background(PaperPalette.raised)) {
                    Box(Modifier.fillMaxWidth(t.qty.toFloat() / max).fillMaxHeight().clip(RoundedCornerShape(50)).background(Hub.Ink))
                }
                Spacer(Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(84.dp)) {
                    Text("${t.qty} sold", style = Type.Strong, color = Hub.Ink)
                    Text(peso(t.gross), style = Type.Small, color = Hub.Slate)
                }
            }
        }
    }
}
