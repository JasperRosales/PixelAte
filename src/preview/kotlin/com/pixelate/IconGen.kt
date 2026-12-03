package com.pixelate

import com.pixelate.ui.components.FoodArt
import com.pixelate.ui.components.LogoGeometry
import org.jetbrains.skia.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/*
 * ./gradlew icons: renders the POS-with-a-bite mark (LogoGeometry) on an ink tile and writes
 * src/main/resources/pixelate.png, packaging/pixelate.ico (multi-size), docs/pixelate-512.png,
 * and a contact sheet of every food picture to build/shots/food-art.png. Skia draws it all.
 */
private const val INK = 0xFF13293D.toInt()
private const val MANGO = 0xFFFFB000.toInt()

fun render(size: Int): ByteArray {
    val surface = Surface.makeRasterN32Premul(size, size)
    val c = surface.canvas
    c.clear(0x00000000)
    val s = size.toFloat()
    c.drawRRect(RRect.makeXYWH(0f, 0f, s, s, s * 0.22f), Paint().apply { color = INK; isAntiAlias = true })
    // Small sizes get a tighter inset so the bars stay readable at 16 px.
    val inset = s * if (size <= 32) 0.1f else 0.17f
    val cell = (s - inset * 2) / LogoGeometry.GRID
    fun paint(argb: Int) = Paint().apply { color = argb; isAntiAlias = false }
    val body = paint(MANGO)
    val screen = paint(LogoGeometry.screen.toArgbInt())
    val bars = paint(LogoGeometry.bars.toArgbInt())
    LogoGeometry.cells().forEach { (col, r, ch) ->
        val p = when (ch) { 'D' -> screen; 'C' -> bars; else -> body }
        c.drawRect(Rect.makeXYWH(inset + col * cell, inset + r * cell, cell + 0.5f, cell + 0.5f), p)
    }
    val (cc, cr) = LogoGeometry.crumb
    val small = cell * LogoGeometry.CRUMB
    c.drawRect(Rect.makeXYWH(inset + cc * cell + (cell - small) / 2, inset + cr * cell + (cell - small) / 2, small, small), body)
    return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
}

private fun androidx.compose.ui.graphics.Color.toArgbInt(): Int =
    ((alpha * 255).toInt() shl 24) or ((red * 255).toInt() shl 16) or ((green * 255).toInt() shl 8) or (blue * 255).toInt()

/** Every food picture in a grid, to check the sprites by eye. */
fun foodSheet(): ByteArray {
    val names = FoodArt.names
    val tile = 160
    val cols = 6
    val surface = Surface.makeRasterN32Premul(cols * tile, ((names.size + cols - 1) / cols) * tile)
    val c = surface.canvas
    c.clear(0xFFF4F7F5.toInt())
    val font = Font(null, 14f)
    names.forEachIndexed { i, name ->
        val x = (i % cols) * tile.toFloat()
        val y = (i / cols) * tile.toFloat()
        c.drawRRect(RRect.makeXYWH(x + 8, y + 8, tile - 16f, tile - 16f, 16f), Paint().apply { color = 0xFFFFF7E0.toInt() })
        val unit = 7f
        FoodArt.cells(name).forEach { (col, r, color) ->
            c.drawRect(Rect.makeXYWH(x + 24 + col * unit, y + 14 + r * unit, unit, unit), Paint().apply { this.color = color.toArgbInt() })
        }
        c.drawString(name, x + 16, y + tile - 14f, font, Paint().apply { color = INK })
    }
    return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
}

fun main() {
    File("src/main/resources/pixelate.png").writeBytes(render(256))
    File("docs").mkdirs()
    File("docs/pixelate-512.png").writeBytes(render(512))
    File("build/shots").mkdirs()
    File("build/shots/food-art.png").writeBytes(foodSheet())
    File("build/shots/icon-small.png").writeBytes(render(32))
    val sizes = listOf(16, 24, 32, 48, 64, 128, 256)
    val images = sizes.map { render(it) }
    val out = ByteArrayOutputStream()
    val header = ByteBuffer.allocate(6 + 16 * sizes.size).order(ByteOrder.LITTLE_ENDIAN)
    header.putShort(0).putShort(1).putShort(sizes.size.toShort())
    var offset = 6 + 16 * sizes.size
    sizes.forEachIndexed { i, sz ->
        header.put((if (sz >= 256) 0 else sz).toByte()).put((if (sz >= 256) 0 else sz).toByte())
        header.put(0).put(0).putShort(1).putShort(32).putInt(images[i].size).putInt(offset)
        offset += images[i].size
    }
    out.write(header.array())
    images.forEach { out.write(it) }
    File("packaging").mkdirs()
    File("packaging/pixelate.ico").writeBytes(out.toByteArray())
    println("icons written")
}
