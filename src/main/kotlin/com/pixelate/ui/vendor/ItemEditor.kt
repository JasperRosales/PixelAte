package com.pixelate.ui.vendor

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import com.pixelate.data.MenuItem
import com.pixelate.ui.components.*
import com.pixelate.ui.theme.*

/** Add or edit one menu item, including its picture: a photo of the real dish, or a pixel sprite. */
@Composable
fun ItemEditor(item: MenuItem?, store: VendorStore, onClose: () -> Unit) {
    val p = LocalPalette.current
    val color = stallColor(store.stall.color)
    var name by remember { mutableStateOf(item?.name ?: "") }
    var description by remember { mutableStateOf(item?.description ?: "") }
    var category by remember { mutableStateOf(item?.category ?: "") }
    var price by remember { mutableStateOf(item?.priceCents?.let { if (it % 100 == 0) "${it / 100}" else "%.2f".format(it / 100.0) } ?: "") }
    var stock by remember { mutableStateOf(item?.stock?.toString() ?: "") }
    var prep by remember { mutableStateOf((item?.prepMinutes ?: 10).toString()) }
    var art by remember { mutableStateOf(item?.art) }
    var confirmDelete by remember { mutableStateOf(false) }
    val cents = price.toBigDecimalOrNull()?.movePointRight(2)?.toInt()
    val valid = name.isNotBlank() && cents != null && cents >= 0
    // The photo can change while this is open, so read the live copy.
    val live = item?.let { i -> store.menu.firstOrNull { it.id == i.id } } ?: item
    val preview = (live ?: MenuItem(0, 0, name, description, category, 0, null, true, 10)).copy(name = name, category = category, art = art)

    Modal(if (item == null) "Add an item" else "Edit ${item.name}", onClose, width = 720.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.width(200.dp)) {
                ItemPicture(preview, color, Modifier.size(200.dp, 150.dp).clip(RoundedCornerShape(20.dp)), spritePadding = 22.dp)
                Spacer(Modifier.height(10.dp))
                if (live != null) {
                    HubButton(if (live.photoRev > 0) "Change photo" else "Add a photo", { store.pickPhoto(live) },
                        Modifier.fillMaxWidth(), kind = ButtonKind.Quiet, height = 42.dp, icon = Icons.Rounded.AddAPhoto)
                    if (live.photoRev > 0) {
                        Spacer(Modifier.height(6.dp))
                        HubButton("Use pixel picture", { store.removePhoto(live) }, Modifier.fillMaxWidth(), kind = ButtonKind.Quiet, height = 42.dp)
                    }
                } else {
                    Text("Add the item first, then you can give it a photo.", style = Type.Small, color = p.muted)
                }
            }
            Column(Modifier.weight(1f)) {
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
                        placeholder = "Empty if not counted", numeric = true)
                    HubField(prep, { prep = it.filter(Char::isDigit).take(3) }, "Minutes to prepare", Modifier.weight(1f), numeric = true)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(if (live?.photoRev ?: 0 > 0) "Pixel picture (shown if the photo is removed)" else "Pixel picture",
            style = Type.Label, color = p.muted)
        Spacer(Modifier.height(8.dp))
        ArtPicker(art, color) { art = it }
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
                        prep.toIntOrNull() ?: 10, art, onClose)
                },
                enabled = valid,
            )
        }
    }
}

/** Every sprite in one strip; "Auto" guesses from the item's name. */
@Composable
private fun ArtPicker(selected: String?, tint: Color, onPick: (String?) -> Unit) {
    val choices = listOf<String?>(null) + FoodArt.names
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        choices.chunked(13).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { a ->
                    val on = a == selected
                    val ring by animateColorAsState(if (on) Hub.Mango else Color.Transparent)
                    Box(
                        Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).border(3.dp, ring, RoundedCornerShape(10.dp))
                            .clickable { onPick(a) }.pointerHoverIcon(PointerIcon.Hand),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (a == null) Box(Modifier.fillMaxSize().background(LocalPalette.current.raised), contentAlignment = Alignment.Center) {
                            Text("Auto", style = Type.Label, color = LocalPalette.current.text)
                        } else ArtTile(a, tint, Modifier.fillMaxSize(), spritePadding = 5.dp)
                    }
                }
            }
        }
    }
}
