package com.pixelate.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/*
 * City Hub's look: a night-market ink, ticket paper, and mango for anything you
 * can act on or pick up. Each stall keeps its own colour everywhere it appears,
 * so customers and staff can tell at a glance which stall something belongs to.
 */
object Hub {
    val Ink = Color(0xFF13293D)
    val Paper = Color(0xFFF4F7F5)
    val Mango = Color(0xFFFFB000)
    val MangoDeep = Color(0xFF9A6A00)   // mango-family text that passes contrast on paper
    val MangoWash = Color(0xFFFFF0C7)
    val Calamansi = Color(0xFF3FA34D)
    val CalamansiDeep = Color(0xFF2B7A37)
    val CalamansiWash = Color(0xFFE2F3E4)
    val Gumamela = Color(0xFFE5446D)
    val GumamelaWash = Color(0xFFFDE4EA)
    val Slate = Color(0xFF5B6B7A)
    val White = Color(0xFFFFFFFF)
}

@Immutable
data class Palette(
    val bg: Color, val surface: Color, val raised: Color, val line: Color,
    val text: Color, val muted: Color, val dark: Boolean,
)

val PaperPalette = Palette(
    bg = Hub.Paper, surface = Hub.White, raised = Color(0xFFE9EFEC), line = Color(0xFFD9E2DE),
    text = Hub.Ink, muted = Hub.Slate, dark = false,
)

val NightPalette = Palette(
    bg = Color(0xFF0E2032), surface = Color(0xFF172F47), raised = Color(0xFF1F3B57), line = Color(0xFF2A4967),
    text = Color(0xFFEEF3F6), muted = Color(0xFF9EB2C4), dark = true,
)

val LocalPalette = staticCompositionLocalOf { PaperPalette }

object Fonts {
    val Display = FontFamily(
        Font("fonts/BigShoulders-600.ttf", FontWeight.SemiBold),
        Font("fonts/BigShoulders-800.ttf", FontWeight.ExtraBold),
        Font("fonts/BigShoulders-900.ttf", FontWeight.Black),
    )
    val Body = FontFamily(
        Font("fonts/Figtree-400.ttf", FontWeight.Normal),
        Font("fonts/Figtree-500.ttf", FontWeight.Medium),
        Font("fonts/Figtree-600.ttf", FontWeight.SemiBold),
        Font("fonts/Figtree-700.ttf", FontWeight.Bold),
        Font("fonts/Figtree-800.ttf", FontWeight.ExtraBold),
    )
}

/** Type scale. Big Shoulders is for signage: queue numbers, stall names, screen titles. */
object Type {
    val Hero = TextStyle(fontFamily = Fonts.Display, fontWeight = FontWeight.Black, fontSize = 76.sp, lineHeight = 70.sp, letterSpacing = 0.01.em)
    val Number = TextStyle(fontFamily = Fonts.Display, fontWeight = FontWeight.Black, fontSize = 46.sp, lineHeight = 44.sp)
    val H1 = TextStyle(fontFamily = Fonts.Display, fontWeight = FontWeight.ExtraBold, fontSize = 40.sp, lineHeight = 40.sp, letterSpacing = 0.01.em)
    val H2 = TextStyle(fontFamily = Fonts.Display, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 30.sp, letterSpacing = 0.01.em)
    val H3 = TextStyle(fontFamily = Fonts.Display, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 24.sp, letterSpacing = 0.02.em)
    val Title = TextStyle(fontFamily = Fonts.Body, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 22.sp)
    val Body = TextStyle(fontFamily = Fonts.Body, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp)
    val Strong = TextStyle(fontFamily = Fonts.Body, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp)
    val Small = TextStyle(fontFamily = Fonts.Body, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp)
    val Label = TextStyle(fontFamily = Fonts.Body, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp)
    val Money = TextStyle(fontFamily = Fonts.Body, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, lineHeight = 20.sp)
}

private val material = Typography(
    bodyLarge = Type.Body, bodyMedium = Type.Body, bodySmall = Type.Small,
    labelLarge = Type.Strong, labelMedium = Type.Label, labelSmall = Type.Label,
    titleLarge = Type.Title, titleMedium = Type.Strong, titleSmall = Type.Small,
)

@Composable
fun PixelAteTheme(dark: Boolean = false, content: @Composable () -> Unit) {
    val palette = if (dark) NightPalette else PaperPalette
    val scheme = if (dark) darkColorScheme(
        primary = Hub.Mango, onPrimary = Hub.Ink, secondary = Hub.Mango, background = palette.bg,
        surface = palette.surface, onSurface = palette.text, onBackground = palette.text,
        outline = palette.line, error = Hub.Gumamela, surfaceVariant = palette.raised, onSurfaceVariant = palette.muted,
    ) else lightColorScheme(
        primary = Hub.Ink, onPrimary = Hub.White, secondary = Hub.Mango, background = palette.bg,
        surface = palette.surface, onSurface = palette.text, onBackground = palette.text,
        outline = palette.line, error = Hub.Gumamela, surfaceVariant = palette.raised, onSurfaceVariant = palette.muted,
    )
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme, typography = material, content = content)
    }
}

/** "#B7791F" -> Color. Falls back to ink for anything malformed. */
fun stallColor(hex: String): Color = runCatching {
    Color(0xFF000000 or hex.removePrefix("#").toLong(16))
}.getOrDefault(Hub.Ink)

/** Readable text colour on top of [c]. */
fun onColor(c: Color): Color {
    val l = 0.2126 * c.red + 0.7152 * c.green + 0.0722 * c.blue
    return if (l > 0.55) Hub.Ink else Hub.White
}
