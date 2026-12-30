package com.scanner.obd.ui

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
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

@Immutable
data class CockpitColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    /** buttons, icons and selection: white on dark, black on light */
    val accent: Color,
    val accentSoft: Color,
    /** text and icons drawn on top of [accent] */
    val onAccent: Color,
    val emerald: Color,
    val emeraldSoft: Color,
    val amber: Color,
    val amberSoft: Color,
    val red: Color,
    val redSoft: Color,
    val gaugeTrack: Color,
    val navBar: Color,
)

private val DarkCockpitColors = CockpitColors(
    isDark = true,
    background = Color(0xFF0E0F10),
    surface = Color(0xFF17181A),
    surfaceElevated = Color(0xFF212225),
    border = Color(0xFF2E3033),
    textPrimary = Color(0xFFF4F4F5),
    textSecondary = Color(0xFF9A9CA1),
    accent = Color(0xFFF4F4F5),
    accentSoft = Color(0x1FFFFFFF),
    onAccent = Color(0xFF111213),
    emerald = Color(0xFF22C55E),
    emeraldSoft = Color(0x1F22C55E),
    amber = Color(0xFFF59E0B),
    amberSoft = Color(0x1FF59E0B),
    red = Color(0xFFEF4444),
    redSoft = Color(0x1FEF4444),
    gaugeTrack = Color(0xFF2A2C2F),
    navBar = Color(0xFF0B0C0D),
)

private val LightCockpitColors = CockpitColors(
    isDark = false,
    background = Color(0xFFF2F2F3),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFE9E9EB),
    border = Color(0xFFD4D4D8),
    textPrimary = Color(0xFF18181B),
    textSecondary = Color(0xFF52525B),
    accent = Color(0xFF18181B),
    accentSoft = Color(0x14000000),
    onAccent = Color(0xFFFFFFFF),
    emerald = Color(0xFF15803D),
    emeraldSoft = Color(0x1A15803D),
    amber = Color(0xFFD97706),
    amberSoft = Color(0x1AD97706),
    red = Color(0xFFDC2626),
    redSoft = Color(0x1ADC2626),
    gaugeTrack = Color(0xFFE4E4E7),
    navBar = Color(0xFFFFFFFF),
)

val LocalCockpitColors = staticCompositionLocalOf { DarkCockpitColors }

object CockpitTokens {
    val colors: CockpitColors
        @Composable get() = LocalCockpitColors.current
}

private val CockpitTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 56.sp,
        lineHeight = 60.sp,
        fontFeatureSettings = "tnum",
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 40.sp,
        fontFeatureSettings = "tnum",
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    // every Text starts from this one: in em, so that small sizes do not inherit the lines of a 16 sp text
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 1.3.em,
        letterSpacing = 0.2.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontFeatureSettings = "tnum",
    ),
)

@Composable
fun CockpitTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkCockpitColors else LightCockpitColors
    val m3Scheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.red,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.red,
        )
    }

    CompositionLocalProvider(LocalCockpitColors provides palette) {
        MaterialTheme(colorScheme = m3Scheme, typography = CockpitTypography, content = content)
    }
}
