package com.anon.privacy.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.sideEffects.rememberUpdatedState
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.Color

// Colors (spec section 1-2)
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

// Typography: Orbitron (display/headline/title), DM Sans (body/label).
// NOTE: Add Orbitron/DM Sans TTF files to app/src/main/res/font/ and wire them
// into orbitronFamily / dmSansFamily below. Fallback to system sans keeps the
// project buildable until the font assets are committed.
object AnonTypography {
    // Display / headline / title -> Orbitron
    val orbitronFamily = FontFamily.Default

    // Body / label -> DM Sans
    val dmSansFamily = FontFamily.Default

    val displayLarge = TextStyle(
        fontFamily = orbitronFamily,
        fontSize = 40.sp,
        fontWeight = FontWeight.W700,
        letterSpacing = 0.6.sp,
        color = AnonColors.text,
    )
    val headlineSmall = TextStyle(
        fontFamily = orbitronFamily,
        fontSize = 24.sp,
        fontWeight = FontWeight.W600,
        letterSpacing = 0.4.sp,
        color = AnonColors.text,
    )
    val titleLarge = TextStyle(
        fontFamily = orbitronFamily,
        fontSize = 16.sp,
        fontWeight = FontWeight.W600,
        letterSpacing = 0.2.sp,
        color = AnonColors.text,
    )
    val bodyLarge = TextStyle(
        fontFamily = dmSansFamily,
        fontSize = 16.sp,
        fontWeight = FontWeight.W400,
        color = AnonColors.text,
    )
    val bodyMedium = TextStyle(
        fontFamily = dmSansFamily,
        fontSize = 14.sp,
        fontWeight = FontWeight.W400,
        color = AnonColors.text,
    )
    val labelMedium = TextStyle(
        fontFamily = dmSansFamily,
        fontSize = 12.sp,
        fontWeight = FontWeight.W500,
        color = AnonColors.text,
    )
    val labelSmall = TextStyle(
        fontFamily = dmSansFamily,
        fontSize = 11.sp,
        fontWeight = FontWeight.W500,
        color = AnonColors.muted,
    )
}

private const val BASE_DARK = 0xFF08070E.toInt()

@Composable
fun AnonTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = rememberUpdatedState(
        if (darkTheme)
            dynamicDarkColorScheme(Color(BASE_DARK))
        else
            dynamicLightColorScheme(Color(BASE_DARK))
    ).value
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(
            displayLarge = AnonTypography.displayLarge,
            headlineSmall = AnonTypography.headlineSmall,
            titleLarge = AnonTypography.titleLarge,
            bodyLarge = AnonTypography.bodyLarge,
            bodyMedium = AnonTypography.bodyMedium,
            labelMedium = AnonTypography.labelMedium,
            labelSmall = AnonTypography.labelSmall,
        ),
        content = content
    )
}

@Composable
fun AnonDensity(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalDensity provides Density(density = 1f, layoutDirection = androidx.compose.ui.layout.LayoutDirection.Ltr)
    ) {
        content()
    }
}
