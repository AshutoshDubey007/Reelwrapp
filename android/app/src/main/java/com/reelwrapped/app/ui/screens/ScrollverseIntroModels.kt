package com.reelwrapped.app.ui.screens

import com.reelwrapped.app.R

/**
 * Pure Kotlin state & timeline definitions for the "Lost in the Scrollverse" introduction.
 * Kept framework-agnostic for deterministic JVM unit testing and reduced-motion deck fallback.
 */
data class ScrollverseSceneSpec(
    val index: Int,
    val codeLabel: String,
    val title: String,
    val headline: String,
    val subtitle: String,
    val sfxTag: String,
    val startMs: Long,
    val endMs: Long,
    val accentHex: Long,
    val bgHex: Long,
    val isDarkBg: Boolean,
    val stickerResId: Int,
    val secondaryStickerResId: Int
)

object ScrollversePalette {
    const val ELECTRIC_PURPLE = 0xFF7138E8L
    const val CORAL_ORANGE = 0xFFFF623EL
    const val BUTTER_YELLOW = 0xFFFFE66DL
    const val HOT_PINK = 0xFFFF4F9AL
    const val ELECTRIC_BLUE = 0xFF4263FFL
    const val CREAM = 0xFFFFF8F3L
    const val INK_BLACK = 0xFF171717L
}

object ScrollverseIntroController {
    const val TOTAL_DURATION_MS: Long = 32_000L
    const val FINALE_CTA_REVEAL_MS: Long = 28_500L

    val scenes: List<ScrollverseSceneSpec> = listOf(
        ScrollverseSceneSpec(
            index = 0,
            codeLabel = "SCENE 01",
            title = "Just One More Reel",
            headline = "JUST ONE MORE REEL...",
            subtitle = "You open Instagram for a quick break — one swipe opens a comic portal.",
            sfxTag = "BUZZ! SWIPE!",
            startMs = 0L,
            endMs = 4_000L,
            accentHex = ScrollversePalette.CORAL_ORANGE,
            bgHex = ScrollversePalette.CREAM,
            isDarkBg = false,
            stickerResId = R.drawable.sv_stk_smartphone,
            secondaryStickerResId = R.drawable.sv_stk_heart
        ),
        ScrollverseSceneSpec(
            index = 1,
            codeLabel = "SCENE 02",
            title = "Enter the Scrollverse",
            headline = "ONE MORE... AND ANOTHER...",
            subtitle = "Illustrated Reels rush past in the tunnel: 12 -> 47 -> 128 -> 247 illustrative spins.",
            sfxTag = "WHOOSH!",
            startMs = 4_000L,
            endMs = 10_000L,
            accentHex = ScrollversePalette.HOT_PINK,
            bgHex = ScrollversePalette.ELECTRIC_PURPLE,
            isDarkBg = true,
            stickerResId = R.drawable.sv_stk_sfx_swipe,
            secondaryStickerResId = R.drawable.sv_stk_star
        ),
        ScrollverseSceneSpec(
            index = 2,
            codeLabel = "SCENE 03",
            title = "Where Did the Time Go?",
            headline = "WAIT... WHAT TIME IS IT?",
            subtitle = "Daylight flips to 2:00 AM while spinning clocks transform into chart bars.",
            sfxTag = "TICK -> DATA",
            startMs = 10_000L,
            endMs = 15_000L,
            accentHex = ScrollversePalette.BUTTER_YELLOW,
            bgHex = ScrollversePalette.INK_BLACK,
            isDarkBg = true,
            stickerResId = R.drawable.sv_stk_clock_day,
            secondaryStickerResId = R.drawable.sv_stk_alarm_clock
        ),
        ScrollverseSceneSpec(
            index = 3,
            codeLabel = "SCENE 04",
            title = "Discover Your Scroll DNA",
            headline = "YOUR SCROLL HAS A PERSONALITY.",
            subtitle = "On-device category patterns turn habits into clear proportions (illustrative).",
            sfxTag = "40 / 25 / 20 / 15%",
            startMs = 15_000L,
            endMs = 21_000L,
            accentHex = ScrollversePalette.ELECTRIC_BLUE,
            bgHex = ScrollversePalette.CREAM,
            isDarkBg = false,
            stickerResId = R.drawable.sv_stk_comedy_emoji,
            secondaryStickerResId = R.drawable.sv_stk_controller
        ),
        ScrollverseSceneSpec(
            index = 4,
            codeLabel = "SCENE 05",
            title = "Your Reels, Wrapped",
            headline = "EVERY SCROLL TELLS A STORY.",
            subtitle = "Automatic Weekly, Monthly, and Yearly WrappiZ cards ready to share anywhere.",
            sfxTag = "BOOM!",
            startMs = 21_000L,
            endMs = 27_000L,
            accentHex = ScrollversePalette.CORAL_ORANGE,
            bgHex = ScrollversePalette.BUTTER_YELLOW,
            isDarkBg = false,
            stickerResId = R.drawable.sv_stk_confetti,
            secondaryStickerResId = R.drawable.sv_stk_pizza
        ),
        ScrollverseSceneSpec(
            index = 5,
            codeLabel = "SCENE 06",
            title = "Welcome to WrappiZ",
            headline = "wrappiZ.",
            subtitle = "Your Reels. Your habits. Your Wrapped.",
            sfxTag = "FINALE",
            startMs = 27_000L,
            endMs = TOTAL_DURATION_MS,
            accentHex = ScrollversePalette.CORAL_ORANGE,
            bgHex = ScrollversePalette.CREAM,
            isDarkBg = false,
            stickerResId = R.drawable.sv_stk_folded_w,
            secondaryStickerResId = R.drawable.sv_stk_star
        )
    )

    val illustrativeDnaBars: List<Triple<String, Float, Long>> = listOf(
        Triple("Comedy", 0.40f, ScrollversePalette.CORAL_ORANGE),
        Triple("Gaming", 0.25f, ScrollversePalette.ELECTRIC_BLUE),
        Triple("Fitness", 0.20f, ScrollversePalette.BUTTER_YELLOW),
        Triple("Other", 0.15f, ScrollversePalette.HOT_PINK)
    )

    fun resolveSceneIndex(positionMs: Long): Int {
        val clamped = positionMs.coerceIn(0L, TOTAL_DURATION_MS)
        val idx = scenes.indexOfFirst { clamped >= it.startMs && clamped < it.endMs }
        return if (idx >= 0) idx else scenes.lastIndex
    }

    fun computeSegmentProgress(positionMs: Long, segmentIndex: Int): Float {
        val spec = scenes.getOrNull(segmentIndex) ?: return 0f
        if (positionMs <= spec.startMs) return 0f
        if (positionMs >= spec.endMs) return 1f
        val span = (spec.endMs - spec.startMs).coerceAtLeast(1L)
        return ((positionMs - spec.startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }

    fun shouldShowFinaleCta(positionMs: Long, usingStaticDeck: Boolean, currentDeckIndex: Int): Boolean {
        return if (usingStaticDeck) {
            currentDeckIndex >= scenes.lastIndex
        } else {
            positionMs >= FINALE_CTA_REVEAL_MS
        }
    }

    fun shouldUseReducedMotionDeck(
        animatorDurationScale: Float,
        userStillModeSelected: Boolean,
        playerErrorFallback: Boolean
    ): Boolean {
        return animatorDurationScale <= 0f || userStillModeSelected || playerErrorFallback
    }
}
