package com.reelwrapped.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val CharcoalBg = Color(0xFF0E0E12)
val CharcoalSurface = Color(0xFF16161E)
val CharcoalElevated = Color(0xFF1F1F2B)
val ElectricPurple = Color(0xFF8B5CF6)
val MagentaAccent = Color(0xFFEC4899)
val OrangeHighlight = Color(0xFFF97316)
val TextPrimary = Color(0xFFF4F4F8)
val TextMuted = Color(0xFF9CA3AF)

private val ReelWrappedDarkScheme = darkColorScheme(
    primary = ElectricPurple,
    secondary = MagentaAccent,
    tertiary = OrangeHighlight,
    background = CharcoalBg,
    surface = CharcoalSurface,
    surfaceVariant = CharcoalElevated,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextMuted
)

@Composable
fun ReelWrappedTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ReelWrappedDarkScheme,
        content = content
    )
}
