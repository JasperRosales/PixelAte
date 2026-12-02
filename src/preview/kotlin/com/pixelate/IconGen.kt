package com.pixelate

import com.pixelate.ui.components.LogoGeometry
import org.jetbrains.skia.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/*
 * ./gradlew icons: renders the bitten pixel block (LogoGeometry) on an ink tile and
 * writes src/main/resources/pixelate.png, packaging/pixelate.ico (multi-size) and
 * docs/pixelate-512.png. No image tools needed; Skia draws it.
 */
private const val INK = 0xFF13293D.toInt()
private const val MANGO = 0xFFFFB000.toInt()

fun render(size: Int): ByteArray {
    val surface = Surface.makeRasterN32Premul(size, size)
    val c = surface.canvas
    c.clear(0x00000000)
    val s = size.toFloat()
    c.drawRRect(RRect.makeXYWH(0f, 0f, s, s, s * 0.22f), Paint().apply { color = INK; isAntiAlias = true })
    val inset = s * 0.2f
    val cell = (s - inset * 2) / LogoGeometry.GRID
    val gap = cell * LogoGeometry.GAP
    val px = cell - gap
    val mango = Paint().apply { color = MANGO; isAntiAlias = true }
    LogoGeometry.cells().forEach { (r, col) ->
        c.drawRRect(RRect.makeXYWH(inset + col * cell + gap / 2, inset + r * cell + gap / 2, px, px, px * LogoGeometry.ROUND), mango)
    }
    val (cr, cc) = LogoGeometry.crumb
    val small = px * LogoGeometry.CRUMB
    c.drawRRect(RRect.makeXYWH(inset + cc * cell + gap / 2 + (px - small) / 2, inset + cr * cell + gap / 2 + (px - small) / 2,
        small, small, small * LogoGeometry.ROUND), mango)
    return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
}

fun main() {
    File("src/main/resources/pixelate.png").writeBytes(render(256))
    File("docs").mkdirs()
    File("docs/pixelate-512.png").writeBytes(render(512))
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
