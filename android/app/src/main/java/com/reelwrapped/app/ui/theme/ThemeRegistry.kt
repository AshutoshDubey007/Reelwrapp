package com.reelwrapped.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reelwrapped.app.analytics.AudioEraSummary
import com.reelwrapped.app.analytics.MetadataCoverageSummary
import com.reelwrapped.app.analytics.ScrollDnaSummary
import com.reelwrapped.app.analytics.WrappedRecapSummary
import com.reelwrapped.app.data.local.DailyStatEntity
import java.time.LocalDate

object ThemeRegistry {

    val defaultThemeId: ThemeId = ThemeId.SUNSET_SOCIAL

    private fun buildTypography(
        id: ThemeId,
        heroFontSize: TextUnit = 60.sp,
        heroLetterSpacing: TextUnit = (-1.5).sp,
        uppercaseLabels: Boolean = true,
        fontKind: String = "sans"
    ): ThemeTypography {
        val spec = FontRegistry.specFor(id)
        return ThemeTypography(
            brandFontFamily = FontRegistry.bricolageGrotesque,
            heroFontFamily = spec.display,
            displayFontFamily = spec.display,
            headlineFontFamily = spec.display,
            titleFontFamily = spec.display,
            bodyFontFamily = spec.body,
            labelFontFamily = spec.body,
            navigationFontFamily = spec.body,
            buttonFontFamily = spec.body,
            statisticsFontFamily = spec.stats,
            wrappedHeadlineFontFamily = spec.display,
            wrappedStatisticsFontFamily = spec.stats,
            overlayFontFamily = spec.overlay,
            heroFontSize = heroFontSize,
            heroLetterSpacing = heroLetterSpacing,
            uppercaseLabels = uppercaseLabels,
            fontKind = fontKind,
            displayCanvasFontRes = spec.displayCanvasRes,
            bodyCanvasFontRes = spec.bodyCanvasRes,
            statsCanvasFontRes = spec.statsCanvasRes,
            overlayCanvasFontRes = spec.overlayCanvasRes
        )
    }

    val allThemes: List<ThemeDefinition> = listOf(
        // 1. Sunset Social (#FFF8F3 bg, #E96649 primary, #FFDCC8 hero, #30201D text) - Official Default
        ThemeDefinition(
            id = ThemeId.SUNSET_SOCIAL,
            signatureIsDark = false,
            followSystemForcesLight = true,
            lightColors = ThemeColors(
                background = Color(0xFFFFF8F3),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFFFDCC8),
                primary = Color(0xFFE96649),
                onPrimary = Color.White,
                secondary = Color(0xFFF47752),
                onSecondary = Color.White,
                accent = Color(0xFFFFBA94),
                textPrimary = Color(0xFF30201D),
                textSecondary = Color(0xFF7D5F53),
                success = Color(0xFF34805D),
                divider = Color(0xFFECDDD3),
                border = Color(0xFFECDDD3),
                shadow = Color(0x1AE96649),
                heroBackground = Color(0xFFFFDCC8),
                accentText = Color(0xFFB74C35),
                wrappedBackground = Color(0xFFF8EBCB),
                wrappedAccent = Color(0xFFD18D36),
                error = Color(0xFFC84444)
            ),
            darkColors = ThemeColors(
                background = Color(0xFF1F1613),
                surface = Color(0xFF2B1F1B),
                surfaceElevated = Color(0xFF3B2A23),
                primary = Color(0xFFF47752),
                onPrimary = Color(0xFF1F1613),
                secondary = Color(0xFFFFBA94),
                onSecondary = Color(0xFF1F1613),
                accent = Color(0xFFE96649),
                textPrimary = Color(0xFFFFF8F3),
                textSecondary = Color(0xFFD6BEB3),
                success = Color(0xFF52B788),
                divider = Color(0xFF47332B),
                border = Color(0xFF594036),
                shadow = Color(0x33000000),
                heroBackground = Color(0xFF3B2A23),
                accentText = Color(0xFFFFBA94),
                wrappedBackground = Color(0xFF362A1B),
                wrappedAccent = Color(0xFFF5B759),
                error = Color(0xFFF87171)
            ),
            typography = buildTypography(
                id = ThemeId.SUNSET_SOCIAL,
                heroFontSize = 68.sp,
                heroLetterSpacing = (-2.2).sp,
                uppercaseLabels = true,
                fontKind = "sans"
            ),
            shapes = ThemeShapes(26.dp, 28.dp, 20.dp, 1.dp, 1.dp),
            motion = ThemeMotion(240, 240, true),
            chartStyle = ThemeChartStyle(ChartVisualStyle.PILL_ROUNDED, 14.dp, showGridLines = false),
            heroStyle = HeroStyle.SUNSET_LAYERED,
            backgroundStyle = BackgroundStyle.SUNSET_HORIZON,
            navigationStyle = NavigationStyle.CLEAN_FLUSH,
            iconStyle = IconVisualStyle.CRISP_OUTLINE,
            badgeTag = "DEFAULT · LIFESTYLE"
        ),

        // 2. Soft Minimalism (#F0F3F8 bg, #6189E8 accent) - Optional Theme
        ThemeDefinition(
            id = ThemeId.SOFT_MINIMALISM,
            signatureIsDark = false,
            lightColors = ThemeColors(
                background = Color(0xFFF0F3F8),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFE5ECF6),
                primary = Color(0xFF6189E8),
                onPrimary = Color.White,
                secondary = Color(0xFF3E63C9),
                onSecondary = Color.White,
                accent = Color(0xFFEE7B54),
                textPrimary = Color(0xFF141B29),
                textSecondary = Color(0xFF56637A),
                success = Color(0xFF1E9E63),
                divider = Color(0xFFDCE3EF),
                border = Color(0xFFD6DFED),
                shadow = Color(0x1A6189E8)
            ),
            darkColors = ThemeColors(
                background = Color(0xFF101521),
                surface = Color(0xFF192133),
                surfaceElevated = Color(0xFF222D45),
                primary = Color(0xFF7CA1F5),
                onPrimary = Color(0xFF0A101D),
                secondary = Color(0xFF9FB8FA),
                onSecondary = Color(0xFF0A101D),
                accent = Color(0xFFF49876),
                textPrimary = Color(0xFFF1F4FA),
                textSecondary = Color(0xFFA0AEC7),
                success = Color(0xFF4ADE80),
                divider = Color(0xFF2A3650),
                border = Color(0xFF2E3C59),
                shadow = Color(0x33000000)
            ),
            typography = buildTypography(ThemeId.SOFT_MINIMALISM, 58.sp, (-1.5).sp, fontKind = "sans"),
            shapes = ThemeShapes(22.dp, 26.dp, 18.dp, 1.dp, 2.dp),
            motion = ThemeMotion(220, 220, true),
            chartStyle = ThemeChartStyle(ChartVisualStyle.PILL_ROUNDED, 12.dp, showGridLines = false),
            heroStyle = HeroStyle.AIRY_MINIMAL,
            backgroundStyle = BackgroundStyle.SOFT_HALO,
            navigationStyle = NavigationStyle.CLEAN_FLUSH,
            iconStyle = IconVisualStyle.CRISP_OUTLINE,
            badgeTag = "AIRY · LIFESTYLE"
        ),

        // 2. Electric Lime (#111111 bg, #D4FF3F accent)
        ThemeDefinition(
            id = ThemeId.ELECTRIC_LIME,
            signatureIsDark = true,
            lightColors = ThemeColors(
                background = Color(0xFFF4F6EE),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFE7ECD9),
                primary = Color(0xFF4B6600),
                onPrimary = Color.White,
                secondary = Color(0xFF111111),
                onSecondary = Color(0xFFD4FF3F),
                accent = Color(0xFFFF5238),
                textPrimary = Color(0xFF111111),
                textSecondary = Color(0xFF4D5440),
                success = Color(0xFF2E7D32),
                divider = Color(0xFFD2DAC3),
                border = Color(0xFF111111),
                shadow = Color(0x22000000)
            ),
            darkColors = ThemeColors(
                background = Color(0xFF111111),
                surface = Color(0xFF1B1C18),
                surfaceElevated = Color(0xFF262821),
                primary = Color(0xFFD4FF3F),
                onPrimary = Color(0xFF111111),
                secondary = Color(0xFF9DF227),
                onSecondary = Color(0xFF111111),
                accent = Color(0xFFFF5F42),
                textPrimary = Color(0xFFFAFCF2),
                textSecondary = Color(0xFFA7B099),
                success = Color(0xFFD4FF3F),
                divider = Color(0xFF2C2F24),
                border = Color(0xFFD4FF3F),
                shadow = Color(0x33D4FF3F)
            ),
            typography = buildTypography(ThemeId.ELECTRIC_LIME, 68.sp, (-2.5).sp, fontKind = "sans"),
            shapes = ThemeShapes(14.dp, 8.dp, 8.dp, 1.5.dp, 0.dp),
            motion = ThemeMotion(160, 180, true),
            chartStyle = ThemeChartStyle(ChartVisualStyle.SHARP_BLOCK, 4.dp, showGridLines = true),
            heroStyle = HeroStyle.OVERSIZED_CONDENSED,
            backgroundStyle = BackgroundStyle.ELECTRIC_RAYS,
            navigationStyle = NavigationStyle.SHARP_RULED,
            iconStyle = IconVisualStyle.BOLD_FILL,
            badgeTag = "OVERSIZED · KINETIC"
        ),

        // 3. Retro Editorial (#F5F0E6 bg, #F5C84C accent)
        ThemeDefinition(
            id = ThemeId.RETRO_EDITORIAL,
            signatureIsDark = false,
            lightColors = ThemeColors(
                background = Color(0xFFF5F0E6),
                surface = Color(0xFFFFFCF6),
                surfaceElevated = Color(0xFFEDE4D2),
                primary = Color(0xFFB37D07),
                onPrimary = Color.White,
                secondary = Color(0xFFC2492D),
                onSecondary = Color.White,
                accent = Color(0xFFF5C84C),
                textPrimary = Color(0xFF1F1B16),
                textSecondary = Color(0xFF5F564A),
                success = Color(0xFF2D7A4F),
                divider = Color(0xFFDCD2C0),
                border = Color(0xFF2D261E),
                shadow = Color(0x181F1B16)
            ),
            darkColors = ThemeColors(
                background = Color(0xFF1D1A15),
                surface = Color(0xFF28231D),
                surfaceElevated = Color(0xFF342D25),
                primary = Color(0xFFF5C84C),
                onPrimary = Color(0xFF1D1A15),
                secondary = Color(0xFFE07A5F),
                onSecondary = Color(0xFF1D1A15),
                accent = Color(0xFFF5C84C),
                textPrimary = Color(0xFFF5F0E6),
                textSecondary = Color(0xFFBAAFA0),
                success = Color(0xFF6BCB77),
                divider = Color(0xFF3E362D),
                border = Color(0xFFF5C84C),
                shadow = Color(0x33000000)
            ),
            typography = buildTypography(ThemeId.RETRO_EDITORIAL, 62.sp, (-1).sp, fontKind = "serif"),
            shapes = ThemeShapes(8.dp, 6.dp, 6.dp, 1.dp, 0.dp),
            motion = ThemeMotion(260, 260, true),
            chartStyle = ThemeChartStyle(ChartVisualStyle.ZEN_THIN, 2.dp, showGridLines = true),
            heroStyle = HeroStyle.EDITORIAL_ISSUE,
            backgroundStyle = BackgroundStyle.EDITORIAL_MARGIN,
            navigationStyle = NavigationStyle.SHARP_RULED,
            iconStyle = IconVisualStyle.CRISP_OUTLINE,
            badgeTag = "EDITORIAL · SERIF"
        ),

        // 4. Neo-Brutalism (#F7F7F2 bg, #3448FF accent)
        ThemeDefinition(
            id = ThemeId.NEO_BRUTALISM,
            signatureIsDark = false,
            lightColors = ThemeColors(
                background = Color(0xFFF7F7F2),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFFFEE63),
                primary = Color(0xFF3448FF),
                onPrimary = Color.White,
                secondary = Color(0xFFFF4D8D),
                onSecondary = Color.White,
                accent = Color(0xFFFFD600),
                textPrimary = Color(0xFF111111),
                textSecondary = Color(0xFF333338),
                success = Color(0xFF00A859),
                divider = Color(0xFF111111),
                border = Color(0xFF111111),
                shadow = Color(0xFF111111)
            ),
            darkColors = ThemeColors(
                background = Color(0xFF151621),
                surface = Color(0xFF1F2233),
                surfaceElevated = Color(0xFF2B2F47),
                primary = Color(0xFF5D6EFF),
                onPrimary = Color.White,
                secondary = Color(0xFFFF66A1),
                onSecondary = Color(0xFF111111),
                accent = Color(0xFFFFE14D),
                textPrimary = Color(0xFFF7F7F2),
                textSecondary = Color(0xFFC0C4D6),
                success = Color(0xFF4ADE80),
                divider = Color(0xFFF7F7F2),
                border = Color(0xFFF7F7F2),
                shadow = Color(0xFF5D6EFF)
            ),
            typography = buildTypography(ThemeId.NEO_BRUTALISM, 64.sp, (-2).sp, fontKind = "sans"),
            shapes = ThemeShapes(10.dp, 10.dp, 8.dp, 2.5.dp, 0.dp, hardOffsetShadowDp = 4.dp),
            motion = ThemeMotion(150, 180, true),
            chartStyle = ThemeChartStyle(ChartVisualStyle.OUTLINED_BRUTAL, 4.dp, showGridLines = false),
            heroStyle = HeroStyle.BRUTAL_STICKER,
            backgroundStyle = BackgroundStyle.BRUTAL_HALFTONE,
            navigationStyle = NavigationStyle.SHARP_RULED,
            iconStyle = IconVisualStyle.HIGH_CONTRAST_STICKER,
            badgeTag = "POP · HARD OUTLINE"
        ),

        // 5. Nothing OS (#0B0B0B bg, #FF4747 accent)
        ThemeDefinition(
            id = ThemeId.NOTHING_OS,
            signatureIsDark = true,
            lightColors = ThemeColors(
                background = Color(0xFFF2F2F0),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFE5E5E0),
                primary = Color(0xFFD92B2B),
                onPrimary = Color.White,
                secondary = Color(0xFF1A1A1A),
                onSecondary = Color.White,
                accent = Color(0xFFFF4747),
                textPrimary = Color(0xFF0B0B0B),
                textSecondary = Color(0xFF555555),
                success = Color(0xFF1B8A4E),
                divider = Color(0xFFD5D5CE),
                border = Color(0xFF202020),
                shadow = Color(0x14000000)
            ),
            darkColors = ThemeColors(
                background = Color(0xFF0B0B0B),
                surface = Color(0xFF141414),
                surfaceElevated = Color(0xFF1E1E1E),
                primary = Color(0xFFFF4747),
                onPrimary = Color.White,
                secondary = Color(0xFFE5E5E5),
                onSecondary = Color(0xFF0B0B0B),
                accent = Color(0xFFFF4747),
                textPrimary = Color(0xFFFAFAFA),
                textSecondary = Color(0xFF949494),
                success = Color(0xFF4ADE80),
                divider = Color(0xFF262626),
                border = Color(0xFF333333),
                shadow = Color(0x33FF4747)
            ),
            typography = buildTypography(ThemeId.NOTHING_OS, 58.sp, 1.sp, fontKind = "mono"),
            shapes = ThemeShapes(18.dp, 26.dp, 20.dp, 1.dp, 0.dp),
            motion = ThemeMotion(180, 180, true),
            chartStyle = ThemeChartStyle(ChartVisualStyle.DOT_MATRIX, 8.dp, showGridLines = true),
            heroStyle = HeroStyle.DOT_MATRIX_LED,
            backgroundStyle = BackgroundStyle.NOTHING_DOTS,
            navigationStyle = NavigationStyle.PILL_DARK,
            iconStyle = IconVisualStyle.MONOSPACE_BADGE,
            badgeTag = "DOT-MATRIX · TECH"
        ),

        // 6. Y2K Digital Pop (#EDE9FF bg, #B9A4FF accent)
        ThemeDefinition(
            id = ThemeId.Y2K_DIGITAL_POP,
            signatureIsDark = false,
            lightColors = ThemeColors(
                background = Color(0xFFEDE9FF),
                surface = Color(0xFFFAF8FF),
                surfaceElevated = Color(0xFFDCD2FF),
                primary = Color(0xFF7B57F5),
                onPrimary = Color.White,
                secondary = Color(0xFFFF59B4),
                onSecondary = Color.White,
                accent = Color(0xFFB9A4FF),
                textPrimary = Color(0xFF1F1640),
                textSecondary = Color(0xFF56497F),
                success = Color(0xFF1FA67A),
                divider = Color(0xFFCBBDFC),
                border = Color(0xFF8F74F7),
                shadow = Color(0x28B9A4FF)
            ),
            darkColors = ThemeColors(
                background = Color(0xFF161129),
                surface = Color(0xFF221A3D),
                surfaceElevated = Color(0xFF302454),
                primary = Color(0xFFB9A4FF),
                onPrimary = Color(0xFF161129),
                secondary = Color(0xFFFF79C6),
                onSecondary = Color(0xFF161129),
                accent = Color(0xFF72F2EB),
                textPrimary = Color(0xFFF6F2FF),
                textSecondary = Color(0xFFC3B5E8),
                success = Color(0xFF5CE0A8),
                divider = Color(0xFF3B2E66),
                border = Color(0xFFB9A4FF),
                shadow = Color(0x33B9A4FF)
            ),
            typography = buildTypography(ThemeId.Y2K_DIGITAL_POP, 58.sp, (-1.5).sp, fontKind = "sans"),
            shapes = ThemeShapes(16.dp, 24.dp, 14.dp, 2.dp, 2.dp),
            motion = ThemeMotion(220, 220, true),
            chartStyle = ThemeChartStyle(ChartVisualStyle.GRADIENT_GLOW, 10.dp, showGridLines = true),
            heroStyle = HeroStyle.Y2K_WINDOW,
            backgroundStyle = BackgroundStyle.Y2K_SPARKLES,
            navigationStyle = NavigationStyle.FLOATING_BORDERED,
            iconStyle = IconVisualStyle.BOLD_FILL,
            badgeTag = "Y2K · DIGITAL POP"
        ),

        // 7. Swiss Typography (#FAFAF8 bg, #FF492E accent)
        ThemeDefinition(
            id = ThemeId.SWISS_TYPOGRAPHY,
            signatureIsDark = false,
            lightColors = ThemeColors(
                background = Color(0xFFFAFAF8),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFF0EFEA),
                primary = Color(0xFFFF492E),
                onPrimary = Color.White,
                secondary = Color(0xFF141414),
                onSecondary = Color.White,
                accent = Color(0xFFFF492E),
                textPrimary = Color(0xFF141414),
                textSecondary = Color(0xFF5A5A56),
                success = Color(0xFF167F4B),
                divider = Color(0xFF141414),
                border = Color(0xFF141414),
                shadow = Color(0x00000000)
            ),
            darkColors = ThemeColors(
                background = Color(0xFF141412),
                surface = Color(0xFF1E1E1B),
                surfaceElevated = Color(0xFF2B2B27),
                primary = Color(0xFFFF5E45),
                onPrimary = Color(0xFF141412),
                secondary = Color(0xFFFAFAF8),
                onSecondary = Color(0xFF141412),
                accent = Color(0xFFFF5E45),
                textPrimary = Color(0xFFFAFAF8),
                textSecondary = Color(0xFFB4B4AC),
                success = Color(0xFF4ADE80),
                divider = Color(0xFF474740),
                border = Color(0xFFEAEAE4),
                shadow = Color(0x00000000)
            ),
            typography = buildTypography(ThemeId.SWISS_TYPOGRAPHY, 64.sp, (-2.5).sp, fontKind = "sans"),
            shapes = ThemeShapes(2.dp, 2.dp, 2.dp, 1.dp, 0.dp),
            motion = ThemeMotion(160, 160, false),
            chartStyle = ThemeChartStyle(ChartVisualStyle.SHARP_BLOCK, 0.dp, showGridLines = true),
            heroStyle = HeroStyle.SWISS_GRID,
            backgroundStyle = BackgroundStyle.SWISS_GRID_LINES,
            navigationStyle = NavigationStyle.SHARP_RULED,
            iconStyle = IconVisualStyle.CRISP_OUTLINE,
            badgeTag = "SWISS · ARCHITECTURAL"
        ),

        // 8. Aurora Glass (#090D1C bg, #81E9E1 accent)
        ThemeDefinition(
            id = ThemeId.AURORA_GLASS,
            signatureIsDark = true,
            lightColors = ThemeColors(
                background = Color(0xFFEAF7F7),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFDDF1F3),
                primary = Color(0xFF0E8E87),
                onPrimary = Color.White,
                secondary = Color(0xFF6B4EFF),
                onSecondary = Color.White,
                accent = Color(0xFF81E9E1),
                textPrimary = Color(0xFF0B1C24),
                textSecondary = Color(0xFF3D5B66),
                success = Color(0xFF179C66),
                divider = Color(0xFFC5E3E6),
                border = Color(0xFF7FDAD3),
                shadow = Color(0x2681E9E1)
            ),
            darkColors = ThemeColors(
                background = Color(0xFF090D1C),
                surface = Color(0xFF121A33),
                surfaceElevated = Color(0xFF1B274A),
                primary = Color(0xFF81E9E1),
                onPrimary = Color(0xFF090D1C),
                secondary = Color(0xFFA78BFA),
                onSecondary = Color(0xFF090D1C),
                accent = Color(0xFF56CCF2),
                textPrimary = Color(0xFFF0FBFC),
                textSecondary = Color(0xFF9EB5CA),
                success = Color(0xFF5CF2B8),
                divider = Color(0xFF23325A),
                border = Color(0xFF3E637D),
                shadow = Color(0x3881E9E1)
            ),
            typography = buildTypography(ThemeId.AURORA_GLASS, 58.sp, (-1.5).sp, fontKind = "sans"),
            shapes = ThemeShapes(24.dp, 28.dp, 20.dp, 1.dp, 4.dp),
            motion = ThemeMotion(260, 240, true),
            chartStyle = ThemeChartStyle(ChartVisualStyle.GRADIENT_GLOW, 10.dp, showGridLines = false),
            heroStyle = HeroStyle.AURORA_GLOW,
            backgroundStyle = BackgroundStyle.AURORA_WASH,
            navigationStyle = NavigationStyle.FLOATING_BORDERED,
            iconStyle = IconVisualStyle.CRISP_OUTLINE,
            badgeTag = "AURORA · LUMINOUS"
        ),

        // 9. Pixel Arcade (#181B24 bg, #F7D66D accent)
        ThemeDefinition(
            id = ThemeId.PIXEL_ARCADE,
            signatureIsDark = true,
            lightColors = ThemeColors(
                background = Color(0xFFF3EFE0),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFE7E0C5),
                primary = Color(0xFFA66F00),
                onPrimary = Color.White,
                secondary = Color(0xFF2F6FED),
                onSecondary = Color.White,
                accent = Color(0xFFF7D66D),
                textPrimary = Color(0xFF181B24),
                textSecondary = Color(0xFF4F5464),
                success = Color(0xFF1E9B54),
                divider = Color(0xFF181B24),
                border = Color(0xFF181B24),
                shadow = Color(0x22000000)
            ),
            darkColors = ThemeColors(
                background = Color(0xFF181B24),
                surface = Color(0xFF222634),
                surfaceElevated = Color(0xFF2D3346),
                primary = Color(0xFFF7D66D),
                onPrimary = Color(0xFF181B24),
                secondary = Color(0xFF5BE0A8),
                onSecondary = Color(0xFF181B24),
                accent = Color(0xFFFF6B9D),
                textPrimary = Color(0xFFFFF8DF),
                textSecondary = Color(0xFFB3BBD0),
                success = Color(0xFF5BE0A8),
                divider = Color(0xFF394057),
                border = Color(0xFFF7D66D),
                shadow = Color(0x33F7D66D)
            ),
            typography = buildTypography(ThemeId.PIXEL_ARCADE, 54.sp, 1.sp, fontKind = "mono"),
            shapes = ThemeShapes(4.dp, 4.dp, 4.dp, 2.dp, 0.dp, hardOffsetShadowDp = 3.dp),
            motion = ThemeMotion(140, 140, true),
            chartStyle = ThemeChartStyle(ChartVisualStyle.PIXEL_STACK, 2.dp, showGridLines = true),
            heroStyle = HeroStyle.ARCADE_SCOREBOARD,
            backgroundStyle = BackgroundStyle.PIXEL_SCANLINES,
            navigationStyle = NavigationStyle.SHARP_RULED,
            iconStyle = IconVisualStyle.MONOSPACE_BADGE,
            badgeTag = "8-BIT · ARCADE"
        ),

        // 10. Liquid Chrome (#101114 bg, #C5CDDA accent)
        ThemeDefinition(
            id = ThemeId.LIQUID_CHROME,
            signatureIsDark = true,
            lightColors = ThemeColors(
                background = Color(0xFFE7EBEF),
                surface = Color(0xFFF7F9FB),
                surfaceElevated = Color(0xFFD7DEE6),
                primary = Color(0xFF3E4A5E),
                onPrimary = Color.White,
                secondary = Color(0xFF6B7B93),
                onSecondary = Color.White,
                accent = Color(0xFFC5CDDA),
                textPrimary = Color(0xFF101114),
                textSecondary = Color(0xFF4D5666),
                success = Color(0xFF288E68),
                divider = Color(0xFFC0CAD6),
                border = Color(0xFF7B879B),
                shadow = Color(0x223E4A5E)
            ),
            darkColors = ThemeColors(
                background = Color(0xFF101114),
                surface = Color(0xFF191C22),
                surfaceElevated = Color(0xFF262B35),
                primary = Color(0xFFC5CDDA),
                onPrimary = Color(0xFF101114),
                secondary = Color(0xFF8E9BB0),
                onSecondary = Color(0xFF101114),
                accent = Color(0xFFE2E8F0),
                textPrimary = Color(0xFFF4F6FA),
                textSecondary = Color(0xFF9EA7B8),
                success = Color(0xFF6EE7B7),
                divider = Color(0xFF2E3440),
                border = Color(0xFF5A6475),
                shadow = Color(0x33C5CDDA)
            ),
            typography = buildTypography(ThemeId.LIQUID_CHROME, 56.sp, (-1.5).sp, fontKind = "sans"),
            shapes = ThemeShapes(20.dp, 24.dp, 16.dp, 1.2.dp, 3.dp),
            motion = ThemeMotion(240, 240, true),
            chartStyle = ThemeChartStyle(ChartVisualStyle.GRADIENT_GLOW, 8.dp, showGridLines = false),
            heroStyle = HeroStyle.CHROME_MONO,
            backgroundStyle = BackgroundStyle.CHROME_BEAMS,
            navigationStyle = NavigationStyle.FLOATING_BORDERED,
            iconStyle = IconVisualStyle.CRISP_OUTLINE,
            badgeTag = "METALLIC · CHROME"
        ),

        // 11. Japanese Zen (#F2EFE8 bg, #82957C accent)
        ThemeDefinition(
            id = ThemeId.JAPANESE_ZEN,
            signatureIsDark = false,
            lightColors = ThemeColors(
                background = Color(0xFFF2EFE8),
                surface = Color(0xFFFAF8F3),
                surfaceElevated = Color(0xFFE6E1D6),
                primary = Color(0xFF54684F),
                onPrimary = Color.White,
                secondary = Color(0xFF82957C),
                onSecondary = Color.White,
                accent = Color(0xFFB36A5E),
                textPrimary = Color(0xFF232520),
                textSecondary = Color(0xFF5D6157),
                success = Color(0xFF54684F),
                divider = Color(0xFFDAD4C8),
                border = Color(0xFFC5BEB0),
                shadow = Color(0x0D000000)
            ),
            darkColors = ThemeColors(
                background = Color(0xFF171A16),
                surface = Color(0xFF20251F),
                surfaceElevated = Color(0xFF2B3229),
                primary = Color(0xFF9DB496),
                onPrimary = Color(0xFF171A16),
                secondary = Color(0xFF82957C),
                onSecondary = Color(0xFF171A16),
                accent = Color(0xFFD69185),
                textPrimary = Color(0xFFF2EFE8),
                textSecondary = Color(0xFFACB3A6),
                success = Color(0xFF9DB496),
                divider = Color(0xFF333B31),
                border = Color(0xFF495446),
                shadow = Color(0x22000000)
            ),
            typography = buildTypography(ThemeId.JAPANESE_ZEN, 56.sp, (-0.5).sp, uppercaseLabels = false, fontKind = "serif"),
            shapes = ThemeShapes(14.dp, 20.dp, 14.dp, 1.dp, 0.dp),
            motion = ThemeMotion(300, 280, true),
            chartStyle = ThemeChartStyle(ChartVisualStyle.ZEN_THIN, 6.dp, showGridLines = false),
            heroStyle = HeroStyle.ZEN_FRAME,
            backgroundStyle = BackgroundStyle.ZEN_WASHI_RINGS,
            navigationStyle = NavigationStyle.CLEAN_FLUSH,
            iconStyle = IconVisualStyle.CRISP_OUTLINE,
            badgeTag = "WASHI · CALM"
        ),

        // 12. Urban Streetwear (#191919 bg, #FF682B accent)
        ThemeDefinition(
            id = ThemeId.URBAN_STREETWEAR,
            signatureIsDark = true,
            lightColors = ThemeColors(
                background = Color(0xFFF2EFE9),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFE5DFD5),
                primary = Color(0xFFD94A11),
                onPrimary = Color.White,
                secondary = Color(0xFF191919),
                onSecondary = Color.White,
                accent = Color(0xFFFF682B),
                textPrimary = Color(0xFF191919),
                textSecondary = Color(0xFF57524C),
                success = Color(0xFF1F8A50),
                divider = Color(0xFF191919),
                border = Color(0xFF191919),
                shadow = Color(0xFF191919)
            ),
            darkColors = ThemeColors(
                background = Color(0xFF191919),
                surface = Color(0xFF232323),
                surfaceElevated = Color(0xFF2F2E2C),
                primary = Color(0xFFFF682B),
                onPrimary = Color(0xFF191919),
                secondary = Color(0xFFFACC15),
                onSecondary = Color(0xFF191919),
                accent = Color(0xFFFF682B),
                textPrimary = Color(0xFFF7F4EE),
                textSecondary = Color(0xFFB3ADA4),
                success = Color(0xFF4ADE80),
                divider = Color(0xFF3B3936),
                border = Color(0xFFFF682B),
                shadow = Color(0x33FF682B)
            ),
            typography = buildTypography(ThemeId.URBAN_STREETWEAR, 66.sp, (-2).sp, fontKind = "sans"),
            shapes = ThemeShapes(6.dp, 6.dp, 4.dp, 2.dp, 0.dp, hardOffsetShadowDp = 3.dp),
            motion = ThemeMotion(170, 180, true),
            chartStyle = ThemeChartStyle(ChartVisualStyle.SHARP_BLOCK, 3.dp, showGridLines = true),
            heroStyle = HeroStyle.STREETWEAR_POSTER,
            backgroundStyle = BackgroundStyle.STREETWEAR_STRIPES,
            navigationStyle = NavigationStyle.SHARP_RULED,
            iconStyle = IconVisualStyle.BOLD_FILL,
            badgeTag = "POSTER · STREET"
        ),

        // 13. Fluid Gradient (#F7F5FF bg, #B9A4FF accent)
        ThemeDefinition(
            id = ThemeId.FLUID_GRADIENT,
            signatureIsDark = false,
            lightColors = ThemeColors(
                background = Color(0xFFF7F5FF),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFEEE8FF),
                primary = Color(0xFF7B5CFA),
                onPrimary = Color.White,
                secondary = Color(0xFFEC5EA8),
                onSecondary = Color.White,
                accent = Color(0xFFB9A4FF),
                textPrimary = Color(0xFF1C1633),
                textSecondary = Color(0xFF5D547D),
                success = Color(0xFF18A16E),
                divider = Color(0xFFE0D7FC),
                border = Color(0xFFD5C8FF),
                shadow = Color(0x26B9A4FF)
            ),
            darkColors = ThemeColors(
                background = Color(0xFF141122),
                surface = Color(0xFF1F1A36),
                surfaceElevated = Color(0xFF2D254D),
                primary = Color(0xFFB9A4FF),
                onPrimary = Color(0xFF141122),
                secondary = Color(0xFFF472B6),
                onSecondary = Color(0xFF141122),
                accent = Color(0xFF7DD3FC),
                textPrimary = Color(0xFFF7F5FF),
                textSecondary = Color(0xFFC2B7E8),
                success = Color(0xFF4ADE80),
                divider = Color(0xFF342B59),
                border = Color(0xFF4D4080),
                shadow = Color(0x33B9A4FF)
            ),
            typography = buildTypography(ThemeId.FLUID_GRADIENT, 60.sp, (-1.5).sp, fontKind = "sans"),
            shapes = ThemeShapes(28.dp, 28.dp, 22.dp, 1.dp, 4.dp),
            motion = ThemeMotion(260, 260, true),
            chartStyle = ThemeChartStyle(ChartVisualStyle.GRADIENT_GLOW, 14.dp, showGridLines = false),
            heroStyle = HeroStyle.FLUID_ORGANIC,
            backgroundStyle = BackgroundStyle.FLUID_BLOBS,
            navigationStyle = NavigationStyle.FLOATING_BORDERED,
            iconStyle = IconVisualStyle.BOLD_FILL,
            badgeTag = "ORGANIC · FLUID"
        )
    )

    private val byId: Map<ThemeId, ThemeDefinition> = allThemes.associateBy { it.id }

    fun get(id: ThemeId): ThemeDefinition = byId[id] ?: byId.getValue(defaultThemeId)

    fun get(key: String?): ThemeDefinition = get(ThemeId.fromKey(key))

    /**
     * Clearly labelled illustrative preview dataset shown in theme previews when a user has 0 tracked Reels.
     * Never persisted into Room or mixed with real analytics.
     */
    fun illustrativePreviewRecap(): WrappedRecapSummary = WrappedRecapSummary(
        totalTransitions = 148,
        uniqueMetadataRecords = 112,
        repeatedAppearances = 14,
        totalDurationMinutes = 62,
        activeDaysCount = 7,
        averageDailyReels = 21,
        consistencyPercent = 100,
        uniqueCategoriesCount = 5,
        topCreator = "sample_creator",
        topGenre = "TECHNOLOGY",
        reelPersonality = "Night-Owl TECHNOLOGY Explorer",
        scrollDna = ScrollDnaSummary(
            peakHour24 = 22,
            peakWeekday = "Sunday",
            avgSessionDurationMinutes = 14,
            totalSessions = 6,
            repeatRatePercent = 9
        ),
        audioEra = AudioEraSummary(
            topAudioLabel = "Lo-Fi Midnight Beat",
            originalAudioPercent = 42,
            namedAudioCount = 68
        ),
        coverage = MetadataCoverageSummary(84, 72, 61, 79),
        algorithmEvolutionNote = "Shifted from COMEDY to TECHNOLOGY",
        monthOverMonthNote = "Illustrative sample preview data",
        trackedDateRange = "Sample 7-Day Preview"
    )

    fun illustrativePreviewDailyStats(): List<DailyStatEntity> {
        val today = LocalDate.now()
        val counts = listOf(14, 22, 18, 31, 16, 26, 21)
        return counts.mapIndexed { idx, count ->
            val dateIso = today.minusDays((6 - idx).toLong()).toString()
            DailyStatEntity(
                scopeKey = "PREVIEW|$dateIso",
                profileId = null,
                dateIso = dateIso,
                totalTransitions = count,
                totalDurationMs = count * 25_000L,
                dataQualityFlag = "ILLUSTRATIVE_PREVIEW"
            )
        }
    }
}
