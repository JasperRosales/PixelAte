package com.pixelate.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color

/**
 * Pixel-art pictures of the food, true to the name PixelAte. Each sprite is a 16×16 map of
 * palette letters ('.' is empty); an art entry is a sprite plus colour swaps, so one bowl
 * becomes carbonara, bolognese or a rice bowl. Vendors pick one per item in their menu editor.
 */
object FoodArt {
    private val palette = mapOf(
        'k' to 0xFF2B1D14, 'w' to 0xFFFFFFFF, 'c' to 0xFFFFF3D6, 'b' to 0xFF6B3E26, 'B' to 0xFF3A2418,
        'l' to 0xFFB8743A, 't' to 0xFFE8A64A, 'y' to 0xFFF5D88A, 'o' to 0xFFE89A2E, 'r' to 0xFFD9412B,
        'R' to 0xFFA32A1C, 'g' to 0xFF4FAF4A, 'q' to 0xFFFFC93C, 's' to 0xFFC9D2D8, 'S' to 0xFF8696A3,
        'i' to 0xFFD8F1FF, 'x' to 0xFFE8B060, 'z' to 0xFFA0673A, 'p' to 0xFF8E5BC8, 'P' to 0xFF5E3790,
        'n' to 0xFFF27BA8, 'e' to 0xFFF1D3A1, 'E' to 0xFFD9AE6E, 'u' to 0xFFFAF7EE, 'D' to 0xFF13293D,
    ).mapValues { Color(it.value) }

    private val sprites = mapOf(
        "cup" to listOf(
            "................", "......s...s.....", ".....s...s......", "......s...s.....", "................",
            "...kkkkkkkkkk...", "...kbbcbbbbbk...", "...kwwwwwwwwkkk.", "...kwwwwwwwwk.k.", "...kwwwwwwwwk.k.",
            "...kwwwwwwwwkkk.", "....kwwwwwwk....", "....kkkkkkkk....", "..kkkkkkkkkkkk..", "..kssssssssssk..",
            "...kkkkkkkkkk...",
        ),
        "glass" to listOf(
            "..........rr....", ".........r......", ".........r......", "...kkkkkkrkkk...", "...kiixiirxik...",
            "...kxixxxrxxk...", "...kxxxixrxxk...", "...kxxxxxrxxk...", "...kzxxxxrxzk...", "...kzzzxzrzzk...",
            "...kzzzzzrzzk...", "...kzzzzzzzzk...", "....kzzzzzzk....", "....kkkkkkkk....", "................",
            "................",
        ),
        "buns" to listOf(
            "................", "................", "................", "......kkkk......", "....kkcqqlkk....",
            "...kcttqqttlk...", "...kttttttllk...", "..kkkkkkkkkkkk..", ".kcttlk..kcttlk.", "kcttttlkkcttttlk",
            "kttttllkkttttllk", "kttttllkkttttllk", ".kllllk..kllllk.", "..kkkk....kkkk..", "................",
            "................",
        ),
        "toast" to listOf(
            "................", "....kkkkkkkk....", "...kllllllllk...", "..kllttttttllk..", "..klttttttttlk..",
            "..klttqqqqttlk..", "..kltqgqqqqtlk..", "..kltqqqqgqtlk..", "..klttqqqqqtlk..", "..kltttqqtttlk..",
            "..klttttttttlk..", "..klttttttttlk..", "..kllllllllllk..", "..kkkkkkkkkkkk..", "................",
            "................",
        ),
        "roll" to listOf(
            "................", ".....kkkkkk.....", "...kkppppppkk...", "..kppppppppppk..", ".kppccccccccppk.",
            ".kpcPPPPPPPPcpk.", "kppcPccccccPcppk", "kpcPcPPPPPPcPcpk", "kpcPcPccccPcPcpk", "kpcPcPcPPcPcPcpk",
            "kpcPcPcccPPcPcpk", "kppcPPPPPPPPcppk", ".kppccccccccppk.", ".kppppppppppppk.", "..kkppppppppkk..",
            "....kkkkkkkk....",
        ),
        "bowl" to listOf(
            "................", "................", "................", "................", ".....kkkkkk.....",
            "...kkyyxyyykk...", "..kyyxxxyyxyyk..", ".kyxxgxxyxxgyyk.", "kkkkkkkkkkkkkkkk", "kwwwwwwwwwwwwwwk",
            ".kwwwwwwwwwwwwk.", ".kSwwwwwwwwwwSk.", "..kSwwwwwwwwSk..", "...kkSSSSSSkk...", ".....kkkkkk.....",
            "................",
        ),
        "pizza" to listOf(
            "................", ".kkkkkkkkkkkkkk.", ".kllllllllllllk.", ".kqqqqqqqqqqqqk.", "..kqrrqqqqgqqk..",
            "..kqrrqqqqqqqk..", "...kqqqgqrrqk...", "...kqqqqqrrqk...", "....kqrrqqqk....", "....kqrrqgqk....",
            ".....kqqqqk.....", ".....kqqgqk.....", "......kqqk......", "......kqqk......", ".......kk.......",
            "................",
        ),
        "wrap" to listOf(
            "................", ".....kkkkkk.....", "....kgxgxxgk....", "...kxxgxxgxxk...", "...keeeeeeeek...",
            "...keEeeeEeek...", "..kkkkkkkkkkkk..", "..kwwwwwwwwwwk..", "..krrrrrrrrrrk..", "...kwwwwwwwwk...",
            "...kwwwwwwwwk...", "....kwwwwwwk....", "....kwwwwwwk....", ".....kwwwwk.....", "......kkkk......",
            "................",
        ),
        "fries" to listOf(
            "................", "....k..k.k..k...", "...kyk.kyk.kyk..", "..kkykkkykkkykk.", "..kyyyoyyyyoyyk.",
            "..kyoyyyyoyyyyk.", ".kkkkkkkkkkkkkkk", ".krrrrrrrrrrrrk.", ".krrrwwwwwwrrrk.", "..krrwwwwwwrrk..",
            "..krrrwwwwrrrk..", "..krrrrrrrrrrk..", "...krrrrrrrrk...", "...krrrrrrrrk...", "...kkkkkkkkkk...",
            "................",
        ),
        "sauce" to listOf(
            "................", "................", "................", "................", "................",
            "....kkkkkkkk....", "...kccwccccck...", "..kkkkkkkkkkkk..", "..kssssssssssk..", "..kswwwwwwwwsk..",
            "...kssssssssk...", "...kssssssssk...", "....kkkkkkkk....", "................", "................",
            "................",
        ),
        "polish" to listOf(
            "................", "......kkkk......", "......kBBk......", "......kBBk......", "......kBBk......",
            ".....kkkkkk.....", ".....kssssk.....", "...kkkkkkkkkk...", "...kxwxxxxxxk...", "..kxwxxxxxxxxk..",
            "..kxwxxxxxxxxk..", "..kxxxxxxxxxxk..", "..kxxxxxxxxxxk..", "...kxxxxxxxxk...", "....kkkkkkkk....",
            "................",
        ),
        "spa" to listOf(
            "................", "................", "................", ".......kk.......", "......knnk......",
            "...kk.knnk.kk...", "..knnkknnkknnk..", "..knnnknnknnnk..", "...knnnnnnnnk...", "....knnnnnnk....",
            ".kk..kkkkkk..kk.", "kggkk......kkggk", ".kgggkkkkkkgggk.", "..kkkiiiiiikkk..", "...kkkkkkkkkk...",
            "................",
        ),
        "plate" to listOf(
            "................", "................", "................", ".......kk.......", "......kSSk......",
            "....kkkkkkkk....", "...kswwsssssk...", "..kswssssssssk..", "..kssssssssssk..", ".kkkkkkkkkkkkkk.",
            "kSSSSSSSSSSSSSSk", ".kkkkkkkkkkkkkk.", "................", "................", "................",
            "................",
        ),
    )

    private class Art(val sprite: String, val swaps: Map<Char, Long> = emptyMap())

    private val arts = linkedMapOf(
        "coffee" to Art("cup"),
        "iced-latte" to Art("glass", mapOf('x' to 0xFFF6E7CF, 'z' to 0xFFA0673A)),
        "calamansi" to Art("glass", mapOf('x' to 0xFFEAF59A, 'z' to 0xFFC8DC4A, 'r' to 0xFF3FA34D)),
        "iced-tea" to Art("glass", mapOf('x' to 0xFFF0B75E, 'z' to 0xFFB86A1E)),
        "mint-cooler" to Art("glass", mapOf('x' to 0xFFD4F7E0, 'z' to 0xFF8FD9A8, 'r' to 0xFF2F8A3A)),
        "pandesal" to Art("buns"),
        "toast" to Art("toast", mapOf('g' to 0xFFFFC93C)),
        "garlic-bread" to Art("toast", mapOf('q' to 0xFFF7E7A8)),
        "ube-roll" to Art("roll"),
        "carbonara" to Art("bowl", mapOf('x' to 0xFFFFF5DC, 'g' to 0xFFB5523B)),
        "bolognese" to Art("bowl", mapOf('x' to 0xFFC8402A)),
        "mushroom-pasta" to Art("bowl", mapOf('x' to 0xFF8A6142, 'g' to 0xFFF5EBD8)),
        "rice-bowl" to Art("bowl", mapOf('y' to 0xFFFAF7EE, 'x' to 0xFFE8B060)),
        "flatbread" to Art("pizza"),
        "wrap" to Art("wrap"),
        "beef-wrap" to Art("wrap", mapOf('x' to 0xFF7A3B22)),
        "fries" to Art("fries"),
        "sauce" to Art("sauce"),
        "polish" to Art("polish", mapOf('x' to 0xFFF27BA8)),
        "gel-polish" to Art("polish", mapOf('x' to 0xFFD9412B)),
        "nail-art" to Art("polish", mapOf('x' to 0xFF8E5BC8)),
        "pedicure" to Art("spa", mapOf('n' to 0xFFF7A6C4)),
        "spa" to Art("spa"),
        "plate" to Art("plate"),
    )

    /** Every picture a vendor can choose, in a sensible order. */
    val names: List<String> get() = arts.keys.toList()

    /** The stored choice, else a guess from the item's name and category, else a covered plate. */
    fun pick(art: String?, name: String, category: String = ""): String {
        if (art != null && art in arts) return art
        val t = "$name $category".lowercase()
        return listOf(
            "latte" to "iced-latte", "calamansi" to "calamansi", "iced tea" to "iced-tea", "mint" to "mint-cooler",
            "cooler" to "calamansi", "coffee" to "coffee", "barako" to "coffee", "pandesal" to "pandesal", "toast" to "toast",
            "garlic" to "garlic-bread", "ube" to "ube-roll", "roll" to "ube-roll", "carbonara" to "carbonara",
            "bolognese" to "bolognese", "mushroom" to "mushroom-pasta", "pasta" to "carbonara", "spaghetti" to "bolognese",
            "rice" to "rice-bowl", "bowl" to "rice-bowl", "flatbread" to "flatbread", "pizza" to "flatbread",
            "beef" to "beef-wrap", "wrap" to "wrap", "shawarma" to "wrap", "fries" to "fries", "sauce" to "sauce",
            "gel" to "gel-polish", "art" to "nail-art", "pedicure" to "pedicure", "spa" to "spa", "manicure" to "polish",
            "polish" to "polish", "nail" to "polish", "drink" to "iced-tea", "tea" to "iced-tea", "bake" to "pandesal",
        ).firstOrNull { it.first in t }?.second ?: "plate"
    }

    /** The cells of [art]: (column, row, colour), cropped to what's drawn. */
    fun cells(art: String): List<Triple<Int, Int, Color>> {
        val a = arts[art] ?: arts.getValue("plate")
        val rows = sprites.getValue(a.sprite)
        return rows.flatMapIndexed { r, line ->
            line.padEnd(16, '.').take(16).mapIndexedNotNull { c, ch ->
                if (ch == '.') null
                else Triple(c, r, a.swaps[ch]?.let { Color(it) } ?: palette[ch] ?: Color.Magenta)
            }
        }
    }
}

/** Draws [art] centred in its box, with a soft shadow one pixel down so it sits on the tile. */
@Composable
fun PixelFood(art: String, modifier: Modifier = Modifier, shadow: Color = Color(0x22000000)) {
    val cells = androidx.compose.runtime.remember(art) { FoodArt.cells(art) }
    Canvas(modifier) {
        if (cells.isEmpty()) return@Canvas
        val minC = cells.minOf { it.first }; val maxC = cells.maxOf { it.first }
        val minR = cells.minOf { it.second }; val maxR = cells.maxOf { it.second }
        val unit = minOf(size.width, size.height) / 17f
        val ox = (size.width - (maxC - minC + 1) * unit) / 2f - minC * unit
        val oy = (size.height - (maxR - minR + 1) * unit) / 2f - minR * unit
        cells.forEach { (c, r, _) ->
            drawRect(shadow, Offset(ox + c * unit + unit * 0.5f, oy + r * unit + unit * 0.9f), Size(unit + 0.6f, unit + 0.6f))
        }
        cells.forEach { (c, r, color) ->
            drawRect(color, Offset(ox + c * unit, oy + r * unit), Size(unit + 0.6f, unit + 0.6f))
        }
    }
}
