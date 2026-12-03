package com.reelwrapped.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object RWColors {
    val Background = Color(0xFF0D0D10)
    val Surface = Color(0xFF17171C)
    val SurfaceElevated = Color(0xFF202028)
    val Primary = Color(0xFFA78BFA)
    val Secondary = Color(0xFFEC4899)
    val Accent = Color(0xFFFB923C)
    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xFF92929F)
    val Success = Color(0xFF4ADE80)
    val Divider = Color(0xFF24242E)
}

object RWSpacing {
    val xs = 6.dp
    val sm = 12.dp
    val md = 18.dp
    val lg = 24.dp
    val xl = 32.dp
}

private val RWTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 56.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = (-2).sp,
        color = RWColors.TextPrimary
    ),
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        color = RWColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = RWColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = RWColors.TextSecondary
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.2.sp,
        color = RWColors.TextSecondary
    )
)

private val ReelWrappedColorScheme = darkColorScheme(
    primary = RWColors.Primary,
    secondary = RWColors.Secondary,
    tertiary = RWColors.Accent,
    background = RWColors.Background,
    surface = RWColors.Surface,
    surfaceVariant = RWColors.SurfaceElevated,
    onPrimary = Color(0xFF0D0D10),
    onSecondary = Color.White,
    onBackground = RWColors.TextPrimary,
    onSurface = RWColors.TextPrimary,
    onSurfaceVariant = RWColors.TextSecondary
)

@Composable
fun ReelWrappedTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ReelWrappedColorScheme,
        typography = RWTypography,
        content = content
    )
}
