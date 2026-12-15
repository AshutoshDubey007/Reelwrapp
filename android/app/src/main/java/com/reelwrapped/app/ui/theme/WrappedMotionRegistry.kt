package com.reelwrapped.app.ui.theme

enum class WrappedMotionStyle(val label: String) {
    SUNSET_ORBIT_EXPAND("Expanding sunset circles"),
    ELECTRIC_KINETIC_PULSE("Neon pulses & kinetic type"),
    EDITORIAL_PAGE_TURN("Magazine page turn & printed reveal"),
    BRUTAL_STICKER_BOUNCE("Bouncing stickers & hard slide"),
    DOT_MATRIX_SCAN("Dot-matrix counters & scan sweep"),
    MINIMAL_FADE_GROW("Gentle fades & smooth chart growth"),
    Y2K_ORBIT_SPARKLE("Orbiting chrome shapes & sparkles"),
    SWISS_GRID_SLIDE("Architectural grid & sliding type"),
    AURORA_RIBBON_WAVE("Flowing aurora & atmospheric reveal"),
    PIXEL_ARCADE_STEP("Pixel steps & segmented retro counters"),
    CHROME_METALLIC_SHEEN("Metallic sheen & flowing liquid"),
    ZEN_WASHI_RIPPLE("Expanding ripples & calm reveals"),
    STREETWEAR_POSTER_SLAM("Bold poster transitions & stripes"),
    FLUID_MORPH_BLOB("Morphing blobs & flowing gradients")
}

data class ThemeMotionProfile(
    val themeId: ThemeId,
    val motionStyle: WrappedMotionStyle,
    val title: String,
    val description: String,
    val countEasePower: Float,
    val barStaggerSpan: Float,
    val sharpTransitions: Boolean,
    val quantizedSteps: Int = 0
)

/**
 * Deterministic motion identity registry mapping all 14 WrappiZ themes
 * to distinct visual animations shared across preview Canvas and MP4 export.
 */
object WrappedMotionRegistry {

    private val profiles: Map<ThemeId, ThemeMotionProfile> = mapOf(
        ThemeId.SUNSET_SOCIAL to ThemeMotionProfile(
            themeId = ThemeId.SUNSET_SOCIAL,
            motionStyle = WrappedMotionStyle.SUNSET_ORBIT_EXPAND,
            title = "Warm Horizon",
            description = "Expanding sunset circles, rolling Bricolage numerals & soft rounded bars",
            countEasePower = 3.0f,
            barStaggerSpan = 0.35f,
            sharpTransitions = false
        ),
        ThemeId.ELECTRIC_LIME to ThemeMotionProfile(
            themeId = ThemeId.ELECTRIC_LIME,
            motionStyle = WrappedMotionStyle.ELECTRIC_KINETIC_PULSE,
            title = "Kinetic Neon",
            description = "High-contrast neon pulse rings, fast kinetic typography & punchy bars",
            countEasePower = 4.0f,
            barStaggerSpan = 0.22f,
            sharpTransitions = true
        ),
        ThemeId.RETRO_EDITORIAL to ThemeMotionProfile(
            themeId = ThemeId.RETRO_EDITORIAL,
            motionStyle = WrappedMotionStyle.EDITORIAL_PAGE_TURN,
            title = "Print Issue",
            description = "Magazine page fold transitions, serif headline reveals & hairline rules",
            countEasePower = 2.6f,
            barStaggerSpan = 0.42f,
            sharpTransitions = false
        ),
        ThemeId.NEO_BRUTALISM to ThemeMotionProfile(
            themeId = ThemeId.NEO_BRUTALISM,
            motionStyle = WrappedMotionStyle.BRUTAL_STICKER_BOUNCE,
            title = "Sticker Pop",
            description = "Bouncing offset sticker badges, hard-edged slides & bold halftone pops",
            countEasePower = 3.6f,
            barStaggerSpan = 0.28f,
            sharpTransitions = true
        ),
        ThemeId.NOTHING_OS to ThemeMotionProfile(
            themeId = ThemeId.NOTHING_OS,
            motionStyle = WrappedMotionStyle.DOT_MATRIX_SCAN,
            title = "Matrix Scan",
            description = "LED dot-matrix counters, horizontal optical scanline & crisp red accents",
            countEasePower = 2.8f,
            barStaggerSpan = 0.30f,
            sharpTransitions = true,
            quantizedSteps = 18
        ),
        ThemeId.SOFT_MINIMALISM to ThemeMotionProfile(
            themeId = ThemeId.SOFT_MINIMALISM,
            motionStyle = WrappedMotionStyle.MINIMAL_FADE_GROW,
            title = "Serene Air",
            description = "Gentle opacity fades, serene floating halo & unhurried chart growth",
            countEasePower = 2.2f,
            barStaggerSpan = 0.45f,
            sharpTransitions = false
        ),
        ThemeId.Y2K_DIGITAL_POP to ThemeMotionProfile(
            themeId = ThemeId.Y2K_DIGITAL_POP,
            motionStyle = WrappedMotionStyle.Y2K_ORBIT_SPARKLE,
            title = "Y2K Orbit",
            description = "Orbiting holographic capsules, twinkling four-point stars & glossy reveal",
            countEasePower = 3.2f,
            barStaggerSpan = 0.30f,
            sharpTransitions = false
        ),
        ThemeId.SWISS_TYPOGRAPHY to ThemeMotionProfile(
            themeId = ThemeId.SWISS_TYPOGRAPHY,
            motionStyle = WrappedMotionStyle.SWISS_GRID_SLIDE,
            title = "Architectural Grid",
            description = "Orthogonal grid rule reveal, sliding Swiss type & precision tabular numbers",
            countEasePower = 3.4f,
            barStaggerSpan = 0.25f,
            sharpTransitions = true
        ),
        ThemeId.AURORA_GLASS to ThemeMotionProfile(
            themeId = ThemeId.AURORA_GLASS,
            motionStyle = WrappedMotionStyle.AURORA_RIBBON_WAVE,
            title = "Aurora Drift",
            description = "Undulating luminous aurora curtains, frosted layers & atmospheric reveals",
            countEasePower = 2.4f,
            barStaggerSpan = 0.40f,
            sharpTransitions = false
        ),
        ThemeId.PIXEL_ARCADE to ThemeMotionProfile(
            themeId = ThemeId.PIXEL_ARCADE,
            motionStyle = WrappedMotionStyle.PIXEL_ARCADE_STEP,
            title = "8-Bit Telemetry",
            description = "Stepped pixel transitions, retro quantized counter ticks & segmented bars",
            countEasePower = 2.0f,
            barStaggerSpan = 0.34f,
            sharpTransitions = true,
            quantizedSteps = 12
        ),
        ThemeId.LIQUID_CHROME to ThemeMotionProfile(
            themeId = ThemeId.LIQUID_CHROME,
            motionStyle = WrappedMotionStyle.CHROME_METALLIC_SHEEN,
            title = "Chrome Sheen",
            description = "Diagonal specular reflections across sculpted titanium arcs & silver type",
            countEasePower = 2.8f,
            barStaggerSpan = 0.36f,
            sharpTransitions = false
        ),
        ThemeId.JAPANESE_ZEN to ThemeMotionProfile(
            themeId = ThemeId.JAPANESE_ZEN,
            motionStyle = WrappedMotionStyle.ZEN_WASHI_RIPPLE,
            title = "Washi Ripples",
            description = "Slow concentric water ripples, calm typographic emerge & serene balance",
            countEasePower = 2.1f,
            barStaggerSpan = 0.48f,
            sharpTransitions = false
        ),
        ThemeId.URBAN_STREETWEAR to ThemeMotionProfile(
            themeId = ThemeId.URBAN_STREETWEAR,
            motionStyle = WrappedMotionStyle.STREETWEAR_POSTER_SLAM,
            title = "Poster Impact",
            description = "Diagonal caution stripes, oversized condensed slam & taped label accents",
            countEasePower = 4.2f,
            barStaggerSpan = 0.20f,
            sharpTransitions = true
        ),
        ThemeId.FLUID_GRADIENT to ThemeMotionProfile(
            themeId = ThemeId.FLUID_GRADIENT,
            motionStyle = WrappedMotionStyle.FLUID_MORPH_BLOB,
            title = "Morphing Pastel",
            description = "Softly morphing organic blobs, harmonic colour washes & smooth bars",
            countEasePower = 2.5f,
            barStaggerSpan = 0.40f,
            sharpTransitions = false
        )
    )

    val allProfiles: List<ThemeMotionProfile>
        get() = ThemeId.entries.map { get(it) }

    fun get(themeId: ThemeId): ThemeMotionProfile =
        profiles[themeId] ?: profiles.getValue(ThemeId.SUNSET_SOCIAL)
}
