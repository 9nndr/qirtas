package com.anir.qirtas.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF101013)
val Slate = Color(0xFF17171C)
val Card = Color(0xFF1D1D23)
val CardHigh = Color(0xFF26262E)
val Line = Color(0xFF30303A)
val Coral = Color(0xFFE5484D)
val CoralSoft = Color(0xFFF2705F)
val Sand = Color(0xFFF7F3EC)
val PaperCard = Color(0xFFFFFFFF)
val PaperLine = Color(0xFFE2DCD1)
val Muted = Color(0xFF9A9AA6)
val MutedPaper = Color(0xFF6E6A62)
val Mint = Color(0xFF3DBE8B)
val Amber = Color(0xFFE2A33C)

private val dark = darkColorScheme(
    primary = Coral,
    onPrimary = Color.White,
    secondary = CoralSoft,
    background = Ink,
    onBackground = Color(0xFFF1F1F4),
    surface = Slate,
    onSurface = Color(0xFFF1F1F4),
    surfaceVariant = Card,
    onSurfaceVariant = Muted,
    outline = Line,
    error = Color(0xFFFF6B6B),
)

private val light = lightColorScheme(
    primary = Coral,
    onPrimary = Color.White,
    secondary = CoralSoft,
    background = Sand,
    onBackground = Color(0xFF1A1A1E),
    surface = PaperCard,
    onSurface = Color(0xFF1A1A1E),
    surfaceVariant = Color(0xFFF1ECE2),
    onSurfaceVariant = MutedPaper,
    outline = PaperLine,
    error = Color(0xFFC0392B),
)

/** Compact, dense typography so more of the document fits on a phone screen. */
private val typography = Typography(
    headlineLarge = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.SemiBold, lineHeight = 30.sp),
    headlineMedium = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold, lineHeight = 25.sp),
    titleLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    titleMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 19.sp),
    bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    bodySmall = TextStyle(fontSize = 11.5.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 11.5.sp),
    labelSmall = TextStyle(fontSize = 10.5.sp),
)

data class Palette(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val card: Color,
    val cardHigh: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
)

val LocalPalette = staticCompositionLocalOf {
    Palette(false, Ink, Slate, Card, CardHigh, Line, Color.White, Muted, Coral, Color.White)
}

val LocalLang = staticCompositionLocalOf { Lang.AR }

@Composable
fun QirtasTheme(paperTheme: Boolean, content: @Composable () -> Unit) {
    val palette = if (paperTheme) {
        Palette(
            dark = false,
            bg = Sand,
            surface = PaperCard,
            card = Color(0xFFF4EFE6),
            cardHigh = Color(0xFFEDE6DA),
            line = PaperLine,
            text = Color(0xFF1A1A1E),
            muted = MutedPaper,
            accent = Coral,
            onAccent = Color.White,
        )
    } else {
        Palette(
            dark = true,
            bg = Ink,
            surface = Slate,
            card = Card,
            cardHigh = CardHigh,
            line = Line,
            text = Color(0xFFF1F1F4),
            muted = Muted,
            accent = Coral,
            onAccent = Color.White,
        )
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(
            colorScheme = if (paperTheme) light else dark,
            typography = typography,
            content = content,
        )
    }
}

/** Compact spacing scale: the whole interface runs at roughly 80% of a stock Material layout. */
object Space {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 7.dp
    val md = 11.dp
    val lg = 15.dp
    val xl = 22.dp
}
