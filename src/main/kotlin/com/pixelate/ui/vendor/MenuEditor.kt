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
                    Text("Customers only see items that are on. Counted items switch off when they reach 0. Edit an item to change its picture.",
                        style = Type.Body, color = p.muted)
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
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.surface).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Toggle(item.available, { store.toggle(item, it) })
        Spacer(Modifier.width(14.dp))
        ItemPicture(item, stallColor(store.stall.color), Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)), spritePadding = 5.dp)
        Spacer(Modifier.width(14.dp))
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
