package com.pixelate.ui.vendor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.pixelate.data.MenuItem
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

/** Daily availability: switch items off, count stock, edit prices. Stock at 0 hides an item by itself. */
@Composable
fun MenuEditor(store: VendorStore) {
    val p = LocalPalette.current
    var editing by remember { mutableStateOf<MenuItem?>(null) }
    var adding by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Today's menu", style = Type.H2, color = p.text)
                    Text("Customers only see items that are on. Counted items switch off when they reach 0.", style = Type.Body, color = p.muted)
                }
                HubButton("Add item", { adding = true }, icon = Icons.Rounded.Add)
            }
            Spacer(Modifier.height(14.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(store.menu, key = { it.id }) { item -> ItemRow(item, store) { editing = item } }
            }
        }
        if (adding || editing != null) {
            ItemEditor(editing, store) { adding = false; editing = null }
        }
    }
}

@Composable
private fun ItemRow(item: MenuItem, store: VendorStore, onEdit: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Toggle(item.available, { store.toggle(item, it) })
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, style = Type.Title, color = if (item.available) p.text else p.muted)
            Text("${item.category}   ${item.prepMinutes} min to prepare", style = Type.Small, color = p.muted)
        }
        Text(peso(item.priceCents), style = Type.H3, color = p.text, modifier = Modifier.width(90.dp))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.width(210.dp)) {
            if (item.stock == null) {
                HubButton("Count stock", { store.restock(item, 10) }, kind = ButtonKind.Quiet, height = 40.dp)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    QtyStepper(item.stock, { store.restock(item, (item.stock - 1).coerceAtLeast(0)) }, { store.restock(item, item.stock + 1) })
                    Spacer(Modifier.width(8.dp))
                    Text(if (item.stock == 0) "sold out" else "left", style = Type.Small, color = if (item.stock == 0) Hub.Gumamela else p.muted)
                }
            }
        }
        HubButton("Edit", onEdit, kind = ButtonKind.Quiet, height = 40.dp)
    }
}

@Composable
private fun ItemEditor(item: MenuItem?, store: VendorStore, onClose: () -> Unit) {
    var name by remember { mutableStateOf(item?.name ?: "") }
    var description by remember { mutableStateOf(item?.description ?: "") }
    var category by remember { mutableStateOf(item?.category ?: "") }
    var price by remember { mutableStateOf(item?.priceCents?.let { if (it % 100 == 0) "${it / 100}" else "%.2f".format(it / 100.0) } ?: "") }
    var stock by remember { mutableStateOf(item?.stock?.toString() ?: "") }
    var prep by remember { mutableStateOf((item?.prepMinutes ?: 10).toString()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val cents = price.toBigDecimalOrNull()?.movePointRight(2)?.toInt()
    val valid = name.isNotBlank() && cents != null && cents >= 0

    Modal(if (item == null) "Add an item" else "Edit ${item.name}", onClose, width = 600.dp) {
        HubField(name, { name = it.take(60) }, "Name", placeholder = "e.g. Iced Barako")
        Spacer(Modifier.height(12.dp))
        HubField(description, { description = it.take(120) }, "Short description", placeholder = "One line customers will read")
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HubField(category, { category = it.take(20) }, "Category", Modifier.weight(1f), placeholder = "e.g. Coffee")
            HubField(price, { price = it.filter { c -> c.isDigit() || c == '.' }.take(8) }, "Price (₱)", Modifier.weight(1f), numeric = true)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HubField(stock, { stock = it.filter(Char::isDigit).take(4) }, "Stock today", Modifier.weight(1f),
                placeholder = "Leave empty if you don't count it", numeric = true)
            HubField(prep, { prep = it.filter(Char::isDigit).take(3) }, "Minutes to prepare", Modifier.weight(1f), numeric = true)
        }
        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (item != null) {
                if (confirmDelete) HubButton("Remove for good", { store.delete(item, onClose) }, kind = ButtonKind.Danger)
                else HubButton("Remove item", { confirmDelete = true }, kind = ButtonKind.Quiet)
            }
            Spacer(Modifier.weight(1f))
            HubButton(
                if (item == null) "Add to menu" else "Save changes",
                {
                    store.saveItem(item, name.trim(), description.trim(), category.trim(), cents ?: 0, stock.toIntOrNull(),
                        // Restocking a sold-out item brings it back on the menu.
                        item == null || item.available || (item.stock == 0 && (stock.toIntOrNull() ?: 1) > 0),
                        prep.toIntOrNull() ?: 10, onClose)
                },
                enabled = valid,
            )
        }
    }
}
