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

// Palette taken from the upstream studio stylesheet: the same surfaces, borders, text and accent.
val Ink = Color(0xFF111114)          // --bg-canvas
val Slate = Color(0xFF151518)        // --bg-chrome
val Card = Color(0xFF1A1A1F)         // --bg-card
val CardHigh = Color(0xFF23232A)     // --bg-panel-elevated
val Line = Color(0xFF30303A)         // --border
val Accent = Color(0xFF1473E6)       // --accent / --blue
val AccentSoft = Color(0xFF0D66D0)   // --blue-hover
val TextMain = Color(0xFFF3F3F7)     // --text
val TextSecondary = Color(0xFFD4D4DE) // --text-secondary
val Muted = Color(0xFF9393A3)        // --text-muted
val Danger = Color(0xFFE11D48)       // --crimson
val Mint = Color(0xFF22C55E)         // --green
val Amber = Color(0xFFF59E0B)        // --amber

val PaperBg = Color(0xFFE4E7EE)      // light --bg-canvas
val PaperChrome = Color(0xFFF0F2F6)  // light --bg-chrome
val PaperCard = Color(0xFFFFFFFF)    // light --bg-card
val PaperCardHigh = Color(0xFFF7F8FB)
val PaperLine = Color(0xFFD5DAE5)    // light --border
val PaperText = Color(0xFF141720)    // light --text
val PaperMuted = Color(0xFF5D6577)   // light --text-muted

// Older names kept so the rest of the UI does not need to change.
val Coral = Accent
val CoralSoft = AccentSoft
val Sand = PaperBg
val MutedPaper = PaperMuted

private val dark = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    secondary = AccentSoft,
    background = Ink,
    onBackground = TextMain,
    surface = Slate,
    onSurface = TextMain,
    surfaceVariant = Card,
    onSurfaceVariant = Muted,
    outline = Line,
    error = Color(0xFFFF6B6B),
)

private val light = lightColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    secondary = AccentSoft,
    background = PaperBg,
    onBackground = PaperText,
    surface = PaperCard,
    onSurface = PaperText,
    surfaceVariant = PaperCardHigh,
    onSurfaceVariant = PaperMuted,
    outline = PaperLine,
    error = Danger,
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
    Palette(false, Ink, Slate, Card, CardHigh, Line, TextMain, Muted, Accent, Color.White)
}

val LocalLang = staticCompositionLocalOf { Lang.AR }

@Composable
fun QirtasTheme(paperTheme: Boolean, content: @Composable () -> Unit) {
    val palette = if (paperTheme) {
        Palette(
            dark = false,
            bg = PaperBg,
            surface = PaperChrome,
            card = PaperCard,
            cardHigh = PaperCardHigh,
            line = PaperLine,
            text = PaperText,
            muted = PaperMuted,
            accent = Accent,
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
            text = TextMain,
            muted = Muted,
            accent = Accent,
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
