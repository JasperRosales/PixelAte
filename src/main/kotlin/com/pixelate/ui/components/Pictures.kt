package com.pixelate.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelate.data.HubApi
import com.pixelate.data.MenuItem
import com.pixelate.data.Service
import java.awt.FileDialog
import java.awt.Frame
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

/** Decoded item photos, keyed by item and upload revision, so a new upload shows at once everywhere. */
private object PhotoCache {
    val images = mutableMapOf<Pair<Int, Int>, ImageBitmap?>()
}

@Composable
private fun rememberPhoto(itemId: Int, rev: Int): ImageBitmap? {
    if (rev <= 0) return null
    val key = itemId to rev
    val photo by produceState(PhotoCache.images[key], key) {
        if (PhotoCache.images.containsKey(key)) return@produceState
        val img = runCatching {
            previewLoad { HubApi.photo(itemId) }?.let { org.jetbrains.skia.Image.makeFromEncoded(it).toComposeImageBitmap() }
        }.getOrNull()
        PhotoCache.images[key] = img
        value = img
    }
    return photo
}

/**
 * A menu item's picture: the uploaded photo if there is one, otherwise its pixel-art sprite on
 * a tile washed in the stall's colour.
 */
@Composable
fun ItemPicture(item: MenuItem, tint: Color, modifier: Modifier = Modifier, spritePadding: Dp = 14.dp) {
    val photo = rememberPhoto(item.id, item.photoRev)
    Box(modifier.background(tileBrush(tint)), contentAlignment = Alignment.Center) {
        Crossfade(photo) { img ->
            if (img != null) Image(img, item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else PixelFood(FoodArt.pick(item.art, item.name, item.category), Modifier.fillMaxSize().padding(spritePadding))
        }
    }
}

@Composable
fun ServicePicture(service: Service, tint: Color, modifier: Modifier = Modifier, spritePadding: Dp = 14.dp) {
    Box(modifier.background(tileBrush(tint)), contentAlignment = Alignment.Center) {
        PixelFood(FoodArt.pick(service.art, service.name), Modifier.fillMaxSize().padding(spritePadding))
    }
}

/** A sprite tile for anything that only has a name, such as a line on a ticket. */
@Composable
fun ArtTile(art: String, tint: Color, modifier: Modifier = Modifier, spritePadding: Dp = 6.dp) {
    Box(modifier.background(tileBrush(tint)), contentAlignment = Alignment.Center) {
        PixelFood(art, Modifier.fillMaxWidth().fillMaxSize().padding(spritePadding))
    }
}

/** Light wash of the stall colour, a little deeper at the bottom, like a lit display case. */
fun tileBrush(tint: Color) = Brush.verticalGradient(
    listOf(Color.White.mix(tint, 0.10f), Color.White.mix(tint, 0.24f)),
)

fun Color.mix(tint: Color, amount: Float) = Color(
    red * (1 - amount) + tint.red * amount, green * (1 - amount) + tint.green * amount, blue * (1 - amount) + tint.blue * amount,
)

/**
 * Lets a vendor pick a photo file, then shrinks it to at most 640 px on the long side as a JPEG,
 * small enough to keep in the database. Returns null if they cancel or the file isn't a picture.
 */
fun choosePhoto(): ByteArray? {
    val dialog = FileDialog(null as Frame?, "Choose a photo of the item", FileDialog.LOAD).apply {
        setFilenameFilter { _, name -> name.lowercase().substringAfterLast('.') in setOf("jpg", "jpeg", "png", "bmp", "gif") }
        isVisible = true
    }
    val file = dialog.file?.let { File(dialog.directory, it) } ?: return null
    val src = runCatching { ImageIO.read(file) }.getOrNull() ?: return null
    val scale = minOf(1.0, 640.0 / maxOf(src.width, src.height))
    val w = (src.width * scale).toInt().coerceAtLeast(1)
    val h = (src.height * scale).toInt().coerceAtLeast(1)
    val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
    out.createGraphics().apply {
        setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        color = java.awt.Color.WHITE
        fillRect(0, 0, w, h)
        drawImage(src, 0, 0, w, h, null)
        dispose()
    }
    val bytes = ByteArrayOutputStream()
    val writer = ImageIO.getImageWritersByFormatName("jpg").next()
    ImageIO.createImageOutputStream(bytes).use { stream ->
        writer.output = stream
        val param = writer.defaultWriteParam.apply { compressionMode = ImageWriteParam.MODE_EXPLICIT; compressionQuality = 0.85f }
        writer.write(null, IIOImage(out, null, null), param)
        writer.dispose()
    }
    return bytes.toByteArray()
}
