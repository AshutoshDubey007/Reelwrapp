package com.reelwrapped.app.ui.theme

import androidx.annotation.FontRes
import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reelwrapped.app.R

enum class ThemeId(val storageKey: String, val displayName: String, val tagline: String) {
    SUNSET_SOCIAL("SUNSET_SOCIAL", "Sunset Social", "Warm peach & Bricolage editorial"),
    ELECTRIC_LIME("ELECTRIC_LIME", "Electric Lime", "Bold, oversized typography"),
    RETRO_EDITORIAL("RETRO_EDITORIAL", "Retro Editorial", "Magazine-inspired layouts"),
    NEO_BRUTALISM("NEO_BRUTALISM", "Neo-Brutalism", "Bold outlines, stickers & pop"),
    NOTHING_OS("NOTHING_OS", "Monolith Matrix", "Dot-matrix industrial minimalism"),
    SOFT_MINIMALISM("SOFT_MINIMALISM", "Soft Minimalism", "Clean, airy lifestyle UI"),
    Y2K_DIGITAL_POP("Y2K_DIGITAL_POP", "Y2K Digital Pop", "Retro internet & chrome pop"),
    SWISS_TYPOGRAPHY("SWISS_TYPOGRAPHY", "Swiss Typography", "Architectural grids & type"),
    AURORA_GLASS("AURORA_GLASS", "Aurora Glass", "Atmospheric luminous hues"),
    PIXEL_ARCADE("PIXEL_ARCADE", "Pixel Arcade", "Retro console telemetry"),
    LIQUID_CHROME("LIQUID_CHROME", "Liquid Chrome", "Metallic futuristic fashion"),
    JAPANESE_ZEN("JAPANESE_ZEN", "Japanese Zen", "Natural tones & calm balance"),
    URBAN_STREETWEAR("URBAN_STREETWEAR", "Urban Streetwear", "Bold streetwear poster graphics"),
    FLUID_GRADIENT("FLUID_GRADIENT", "Fluid Gradient", "Organic blobs & soft gradients");

    companion object {
        fun fromKey(key: String?): ThemeId =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: SUNSET_SOCIAL
    }
}

enum class ThemeVariant(val storageKey: String, val label: String) {
    SIGNATURE("SIGNATURE", "Signature"),
    LIGHT("LIGHT", "Light"),
    DARK("DARK", "Dark"),
    FOLLOW_SYSTEM("FOLLOW_SYSTEM", "System");

    companion object {
        fun fromKey(key: String?): ThemeVariant =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: SIGNATURE
    }
}

enum class HeroStyle {
    SUNSET_LAYERED,
    OVERSIZED_CONDENSED,
    EDITORIAL_ISSUE,
    BRUTAL_STICKER,
    DOT_MATRIX_LED,
    AIRY_MINIMAL,
    Y2K_WINDOW,
    SWISS_GRID,
    AURORA_GLOW,
    ARCADE_SCOREBOARD,
    CHROME_MONO,
    ZEN_FRAME,
    STREETWEAR_POSTER,
    FLUID_ORGANIC
}

enum class ChartVisualStyle {
    PILL_ROUNDED,
    SHARP_BLOCK,
    DOT_MATRIX,
    OUTLINED_BRUTAL,
    GRADIENT_GLOW,
    PIXEL_STACK,
    ZEN_THIN
}

enum class BackgroundStyle {
    SUNSET_HORIZON,
    ELECTRIC_RAYS,
    EDITORIAL_MARGIN,
    BRUTAL_HALFTONE,
    NOTHING_DOTS,
    SOFT_HALO,
    Y2K_SPARKLES,
    SWISS_GRID_LINES,
    AURORA_WASH,
    PIXEL_SCANLINES,
    CHROME_BEAMS,
    ZEN_WASHI_RINGS,
    STREETWEAR_STRIPES,
    FLUID_BLOBS
}

enum class NavigationStyle {
    FLOATING_BORDERED,
    CLEAN_FLUSH,
    SHARP_RULED,
    PILL_DARK
}

enum class IconVisualStyle {
    BOLD_FILL,
    CRISP_OUTLINE,
    MONOSPACE_BADGE,
    HIGH_CONTRAST_STICKER
}

data class ThemeColors(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val onSecondary: Color,
    val accent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val success: Color,
    val divider: Color,
    val border: Color,
    val shadow: Color,
    val heroBackground: Color = surfaceElevated,
    val accentText: Color = primary,
    val wrappedBackground: Color = surfaceElevated,
    val wrappedAccent: Color = secondary,
    val error: Color = Color(0xFFC84444)
)

data class ThemeTypography(
    val brandFontFamily: FontFamily = FontRegistry.bricolageGrotesque,
    val heroFontFamily: FontFamily,
    val displayFontFamily: FontFamily = heroFontFamily,
    val headlineFontFamily: FontFamily = heroFontFamily,
    val titleFontFamily: FontFamily,
    val bodyFontFamily: FontFamily,
    val labelFontFamily: FontFamily,
    val navigationFontFamily: FontFamily = bodyFontFamily,
    val buttonFontFamily: FontFamily = bodyFontFamily,
    val statisticsFontFamily: FontFamily = heroFontFamily,
    val wrappedHeadlineFontFamily: FontFamily = heroFontFamily,
    val wrappedStatisticsFontFamily: FontFamily = statisticsFontFamily,
    val overlayFontFamily: FontFamily = statisticsFontFamily,
    val heroFontSize: TextUnit = 62.sp,
    val heroLetterSpacing: TextUnit = (-2).sp,
    val uppercaseLabels: Boolean = true,
    val fontKind: String = "sans",
    @FontRes val displayCanvasFontRes: Int = R.font.bricolage_grotesque_extrabold,
    @FontRes val bodyCanvasFontRes: Int = R.font.bricolage_grotesque_regular,
    @FontRes val statsCanvasFontRes: Int = R.font.bricolage_grotesque_extrabold,
    @FontRes val overlayCanvasFontRes: Int = R.font.bricolage_grotesque_semibold
) {
    fun resolveBodyFont(sampleText: String?): FontFamily =
        if (FontRegistry.containsDevanagari(sampleText)) FontRegistry.notoSansDevanagari else bodyFontFamily

    fun toMaterialTypography(colors: ThemeColors): Typography = Typography(
        displayLarge = TextStyle(
            fontFamily = heroFontFamily,
            fontSize = heroFontSize,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = heroLetterSpacing,
            fontFeatureSettings = "tnum",
            color = colors.textPrimary
        ),
        headlineMedium = TextStyle(
            fontFamily = headlineFontFamily,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
            color = colors.textPrimary
        ),
        titleMedium = TextStyle(
            fontFamily = titleFontFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.Normal,
            lineHeight = 20.sp,
            color = colors.textSecondary
        ),
        labelSmall = TextStyle(
            fontFamily = labelFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 1.1.sp,
            color = colors.textSecondary
        )
    )
}

data class ThemeShapes(
    val cardCornerDp: Dp,
    val buttonCornerDp: Dp,
    val chipCornerDp: Dp,
    val borderWidthDp: Dp,
    val elevationDp: Dp,
    val hardOffsetShadowDp: Dp = 0.dp
)

data class ThemeMotion(
    val themeCrossfadeMs: Int = 220,
    val countAnimMs: Int = 220,
    val decorativePulseDefault: Boolean = true
)

data class ThemeChartStyle(
    val visualStyle: ChartVisualStyle,
    val barCornerDp: Dp,
    val showGridLines: Boolean = false
)

data class ThemeOverlayStyle(
    val bgHex: String,
    val borderHex: String,
    val accentHex: String,
    val textHex: String,
    val mutedTextHex: String,
    val borderWidthPx: Int = 2,
    val cornerRadiusPx: Float = 60f,
    val isMonospace: Boolean = false,
    @FontRes val canvasFontRes: Int = R.font.bricolage_grotesque_semibold
)

data class ThemeDefinition(
    val id: ThemeId,
    val signatureIsDark: Boolean,
    val followSystemForcesLight: Boolean = false,
    val supportsLightAndDark: Boolean = true,
    val lightColors: ThemeColors,
    val darkColors: ThemeColors,
    val typography: ThemeTypography,
    val shapes: ThemeShapes,
    val motion: ThemeMotion,
    val chartStyle: ThemeChartStyle,
    val heroStyle: HeroStyle,
    val backgroundStyle: BackgroundStyle,
    val navigationStyle: NavigationStyle,
    val iconStyle: IconVisualStyle,
    val badgeTag: String
) {
    fun resolveIsDark(variant: ThemeVariant, systemIsDark: Boolean): Boolean = when (variant) {
        ThemeVariant.SIGNATURE -> signatureIsDark
        ThemeVariant.LIGHT -> false
        ThemeVariant.DARK -> true
        ThemeVariant.FOLLOW_SYSTEM -> if (followSystemForcesLight) false else systemIsDark
    }

    fun resolveColors(isDark: Boolean): ThemeColors = if (isDark) darkColors else lightColors

    fun toOverlayStyle(isDark: Boolean): ThemeOverlayStyle {
        val c = resolveColors(isDark)
        val overlayBg = if (!isDark && id == ThemeId.SUNSET_SOCIAL) Color(0xFFFFF8F3) else c.surface
        val overlayBorder = if (!isDark && id == ThemeId.SUNSET_SOCIAL) c.border else c.primary
        return ThemeOverlayStyle(
            bgHex = overlayBg.toHexRgb(alpha = 0xF5),
            borderHex = overlayBorder.toHexRgb(alpha = 0xFF),
            accentHex = c.primary.toHexRgb(alpha = 0xFF),
            textHex = c.textPrimary.toHexRgb(alpha = 0xFF),
            mutedTextHex = c.textSecondary.toHexRgb(alpha = 0xFF),
            borderWidthPx = if (shapes.borderWidthDp >= 2.dp) 4 else 2,
            cornerRadiusPx = (shapes.cardCornerDp.value * 2.4f).coerceIn(14f, 68f),
            isMonospace = typography.fontKind == "mono",
            canvasFontRes = typography.overlayCanvasFontRes
        )
    }
}

fun Color.toHexRgb(alpha: Int = 0xFF): String {
    val r = (red * 255f).toInt().coerceIn(0, 255)
    val g = (green * 255f).toInt().coerceIn(0, 255)
    val b = (blue * 255f).toInt().coerceIn(0, 255)
    val a = alpha.coerceIn(0, 255)
    return if (a == 0xFF) {
        String.format("#%02X%02X%02X", r, g, b)
    } else {
        String.format("#%02X%02X%02X%02X", a, r, g, b)
    }
}
