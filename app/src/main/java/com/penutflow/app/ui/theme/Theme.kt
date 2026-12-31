package com.penutflow.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object PenutColors {
    val Background = Color(0xFF0C0C0E)
    val Surface = Color(0xFF141418)
    val SurfaceElevated = Color(0xFF1C1C22)
    val Hairline = Color(0xFF26262E)
    val InkPrimary = Color(0xFFF4F4F6)
    val InkSecondary = Color(0xFF91919C)
    val InkTertiary = Color(0xFF5E5E68)
    val Accent = Color(0xFFD4A373)
    val AccentMuted = Color(0x28D4A373)
    val AccentBorder = Color(0x66D4A373)
    val Danger = Color(0xFFE07A5F)
    val DangerMuted = Color(0x24E07A5F)
    val OnAccent = Color(0xFF111114)
}

private val PenutColorScheme = darkColorScheme(
    primary = PenutColors.Accent,
    onPrimary = PenutColors.OnAccent,
    secondary = PenutColors.InkSecondary,
    onSecondary = PenutColors.InkPrimary,
    background = PenutColors.Background,
    onBackground = PenutColors.InkPrimary,
    surface = PenutColors.Surface,
    onSurface = PenutColors.InkPrimary,
    surfaceVariant = PenutColors.SurfaceElevated,
    onSurfaceVariant = PenutColors.InkSecondary,
    outline = PenutColors.Hairline,
    error = PenutColors.Danger,
    onError = PenutColors.InkPrimary
)

private val PenutTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.4).sp,
        color = PenutColors.InkPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp,
        color = PenutColors.InkPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = PenutColors.InkPrimary
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = PenutColors.InkSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum",
        color = PenutColors.InkSecondary
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.6.sp,
        fontFeatureSettings = "tnum",
        color = PenutColors.InkSecondary
    )
)

@Composable
fun PenutFlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PenutColorScheme,
        typography = PenutTypography,
        content = content
    )
}
