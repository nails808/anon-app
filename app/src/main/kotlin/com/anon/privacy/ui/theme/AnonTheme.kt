package com.anon.privacy.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Brand palette (dark-first privacy console). Mapped into Material 3 roles.
object AnonPalette {
    val Bg = Color(0xFF08070E)
    val Surface = Color(0xFF100C1B)
    val SurfaceVariant = Color(0xFF1A1626)
    val Purple = Color(0xFFA34CFF)
    val PurpleDeep = Color(0xFF6E25BD)
    val PurpleSoft = Color(0xFFD8B7FF)
    val OnPurple = Color(0xFFFFFFFF)
    val Text = Color(0xFFF6F1FF)
    val Muted = Color(0xFFAAA2B9)
    val Outline = Color(0x33FFFFFF)
    val Green = Color(0xFF5DF18B)
    val Danger = Color(0xFFFF6B8A)
}

// Legacy aliases used by older call sites during migration.
object AnonColors {
    val bg = 0xFF08070E.toInt()
    val bgMid = 0xFF100C1B.toInt()
    val purple = 0xFFA34CFF.toInt()
    val purpleDeep = 0xFF6E25BD.toInt()
    val purpleSoft = 0xFFD8B7FF.toInt()
    val text = 0xFFF6F1FF.toInt()
    val muted = 0xFFAAA2B9.toInt()
    val card = 0xE8171421.toInt()
    val border = 0x33FFFFFF.toInt()
    val green = 0xFF5DF18B.toInt()
    val danger = 0xFFFF6B8A.toInt()
}

private val DarkColors = darkColorScheme(
    primary = AnonPalette.Purple,
    onPrimary = AnonPalette.OnPurple,
    primaryContainer = AnonPalette.PurpleDeep,
    onPrimaryContainer = AnonPalette.PurpleSoft,
    secondary = AnonPalette.PurpleSoft,
    onSecondary = AnonPalette.Bg,
    secondaryContainer = AnonPalette.SurfaceVariant,
    onSecondaryContainer = AnonPalette.Text,
    tertiary = AnonPalette.Green,
    onTertiary = AnonPalette.Bg,
    background = AnonPalette.Bg,
    onBackground = AnonPalette.Text,
    surface = AnonPalette.Surface,
    onSurface = AnonPalette.Text,
    surfaceVariant = AnonPalette.SurfaceVariant,
    onSurfaceVariant = AnonPalette.Muted,
    outline = AnonPalette.Outline,
    outlineVariant = AnonPalette.Outline,
    error = AnonPalette.Danger,
    onError = AnonPalette.OnPurple,
    errorContainer = Color(0xFF3B1520),
    onErrorContainer = AnonPalette.Danger,
)

private val LightColors = lightColorScheme(
    primary = AnonPalette.PurpleDeep,
    onPrimary = AnonPalette.OnPurple,
    primaryContainer = AnonPalette.PurpleSoft,
    onPrimaryContainer = AnonPalette.PurpleDeep,
    secondary = AnonPalette.Purple,
    onSecondary = AnonPalette.OnPurple,
    background = Color(0xFFF7F4FF),
    onBackground = Color(0xFF1A1228),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1228),
    surfaceVariant = Color(0xFFEDE6F8),
    onSurfaceVariant = Color(0xFF5A5168),
    outline = Color(0xFFB0A8C0),
    error = AnonPalette.Danger,
    onError = AnonPalette.OnPurple,
)

private val AnonType = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 48.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
    ),
)

@Composable
fun AnonTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AnonType,
        content = content,
    )
}
