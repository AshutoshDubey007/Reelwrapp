package com.reelwrapped.app.ui.theme

import android.animation.ValueAnimator
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Backward-compatible fallback spacing & colors for any legacy references
object RWColors {
    val Background = Color(0xFFFFF8F3)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceElevated = Color(0xFFFFDCC8)
    val Primary = Color(0xFFE96649)
    val Secondary = Color(0xFFF47752)
    val Accent = Color(0xFFFFBA94)
    val TextPrimary = Color(0xFF30201D)
    val TextSecondary = Color(0xFF7D5F53)
    val Success = Color(0xFF34805D)
    val Divider = Color(0xFFECDDD3)
}

object RWSpacing {
    val xs = 6.dp
    val sm = 12.dp
    val md = 18.dp
    val lg = 24.dp
    val xl = 32.dp
}

@Immutable
data class ThemeRenderKey(
    val themeId: ThemeId,
    val isDark: Boolean,
    val decorativeAnimations: Boolean
)

val LocalWrappizTheme = staticCompositionLocalOf { ThemeRegistry.get(ThemeRegistry.defaultThemeId) }
val LocalThemeColors = staticCompositionLocalOf { ThemeRegistry.get(ThemeRegistry.defaultThemeId).lightColors }
val LocalThemeTypography = staticCompositionLocalOf { ThemeRegistry.get(ThemeRegistry.defaultThemeId).typography }
val LocalThemeShapes = staticCompositionLocalOf { ThemeRegistry.get(ThemeRegistry.defaultThemeId).shapes }
val LocalThemeMotion = staticCompositionLocalOf { ThemeRegistry.get(ThemeRegistry.defaultThemeId).motion }
val LocalThemeChartStyle = staticCompositionLocalOf { ThemeRegistry.get(ThemeRegistry.defaultThemeId).chartStyle }
val LocalThemeOverlayStyle = staticCompositionLocalOf { ThemeRegistry.get(ThemeRegistry.defaultThemeId).toOverlayStyle(false) }
val LocalThemeIsDark = staticCompositionLocalOf { false }
val LocalDecorativeAnimationsEnabled = staticCompositionLocalOf { true }

object WrappizTheme {
    val definition: ThemeDefinition
        @Composable @ReadOnlyComposable get() = LocalWrappizTheme.current
    val colors: ThemeColors
        @Composable @ReadOnlyComposable get() = LocalThemeColors.current
    val typography: ThemeTypography
        @Composable @ReadOnlyComposable get() = LocalThemeTypography.current
    val shapes: ThemeShapes
        @Composable @ReadOnlyComposable get() = LocalThemeShapes.current
    val motion: ThemeMotion
        @Composable @ReadOnlyComposable get() = LocalThemeMotion.current
    val chartStyle: ThemeChartStyle
        @Composable @ReadOnlyComposable get() = LocalThemeChartStyle.current
    val overlayStyle: ThemeOverlayStyle
        @Composable @ReadOnlyComposable get() = LocalThemeOverlayStyle.current
    val isDark: Boolean
        @Composable @ReadOnlyComposable get() = LocalThemeIsDark.current
    val decorativeAnimations: Boolean
        @Composable @ReadOnlyComposable get() = LocalDecorativeAnimationsEnabled.current
}

@Composable
fun WrappizTheme(
    themeId: ThemeId = ThemeRegistry.defaultThemeId,
    variant: ThemeVariant = ThemeVariant.SIGNATURE,
    decorativeAnimations: Boolean = true,
    animateTransition: Boolean = true,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val def = ThemeRegistry.get(themeId)
    val isDark = def.resolveIsDark(variant, systemDark)
    val animEnabled = decorativeAnimations && runCatching { ValueAnimator.areAnimatorsEnabled() }.getOrDefault(true)
    val key = ThemeRenderKey(def.id, isDark, animEnabled)

    if (animateTransition && animEnabled) {
        Crossfade(
            targetState = key,
            animationSpec = tween(durationMillis = def.motion.themeCrossfadeMs),
            label = "wrappizThemeCrossfade"
        ) { target ->
            ProvideThemeTokens(
                def = ThemeRegistry.get(target.themeId),
                isDark = target.isDark,
                decorativeAnimations = target.decorativeAnimations,
                content = content
            )
        }
    } else {
        ProvideThemeTokens(def = def, isDark = isDark, decorativeAnimations = animEnabled, content = content)
    }
}

@Composable
private fun ProvideThemeTokens(
    def: ThemeDefinition,
    isDark: Boolean,
    decorativeAnimations: Boolean,
    content: @Composable () -> Unit
) {
    val colors = def.resolveColors(isDark)
    val materialScheme = if (isDark) {
        darkColorScheme(
            primary = colors.primary,
            onPrimary = colors.onPrimary,
            secondary = colors.secondary,
            onSecondary = colors.onSecondary,
            tertiary = colors.accent,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.surface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceElevated,
            onSurfaceVariant = colors.textSecondary
        )
    } else {
        lightColorScheme(
            primary = colors.primary,
            onPrimary = colors.onPrimary,
            secondary = colors.secondary,
            onSecondary = colors.onSecondary,
            tertiary = colors.accent,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.surface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceElevated,
            onSurfaceVariant = colors.textSecondary
        )
    }

    CompositionLocalProvider(
        LocalWrappizTheme provides def,
        LocalThemeColors provides colors,
        LocalThemeTypography provides def.typography,
        LocalThemeShapes provides def.shapes,
        LocalThemeMotion provides def.motion,
        LocalThemeChartStyle provides def.chartStyle,
        LocalThemeOverlayStyle provides def.toOverlayStyle(isDark),
        LocalThemeIsDark provides isDark,
        LocalDecorativeAnimationsEnabled provides decorativeAnimations
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = def.typography.toMaterialTypography(colors),
            content = content
        )
    }
}

@Composable
fun ReelWrappedTheme(
    themeId: ThemeId = ThemeRegistry.defaultThemeId,
    variant: ThemeVariant = ThemeVariant.SIGNATURE,
    decorativeAnimations: Boolean = true,
    content: @Composable () -> Unit
) {
    WrappizTheme(
        themeId = themeId,
        variant = variant,
        decorativeAnimations = decorativeAnimations,
        content = content
    )
}
