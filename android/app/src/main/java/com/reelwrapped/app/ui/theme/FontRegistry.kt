package com.reelwrapped.app.ui.theme

import android.content.Context
import android.graphics.Typeface
import androidx.annotation.FontRes
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.res.ResourcesCompat
import com.reelwrapped.app.R
import java.util.concurrent.ConcurrentHashMap

/**
 * Central offline font registry backed by bundled SIL OFL 1.1 fonts in res/font/.
 * Never performs runtime font downloads and falls back safely if an individual font fails to load.
 */
object FontRegistry {

    private val typefaceCache = ConcurrentHashMap<Int, Typeface>()

    // Exclusive Sunset Social + WrappiZ Brand Wordmark typeface
    val bricolageGrotesque: FontFamily = FontFamily(
        Font(R.font.bricolage_grotesque_regular, FontWeight.Normal),
        Font(R.font.bricolage_grotesque_medium, FontWeight.Medium),
        Font(R.font.bricolage_grotesque_semibold, FontWeight.SemiBold),
        Font(R.font.bricolage_grotesque_bold, FontWeight.Bold),
        Font(R.font.bricolage_grotesque_extrabold, FontWeight.ExtraBold)
    )

    // Multilingual Devanagari fallback for Hindi / Hinglish scripts
    val notoSansDevanagari: FontFamily = FontFamily(
        Font(R.font.noto_sans_devanagari_regular, FontWeight.Normal),
        Font(R.font.noto_sans_devanagari_bold, FontWeight.Bold)
    )

    // Theme-specific bundled FontFamilies
    val barlowCondensed: FontFamily = FontFamily(
        Font(R.font.barlow_condensed_bold, FontWeight.Bold),
        Font(R.font.barlow_condensed_extrabold, FontWeight.ExtraBold)
    )
    val inter: FontFamily = FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_semibold, FontWeight.SemiBold)
    )
    val playfairDisplay: FontFamily = FontFamily(
        Font(R.font.playfair_display_bold, FontWeight.Bold)
    )
    val dmSans: FontFamily = FontFamily(
        Font(R.font.dm_sans_regular, FontWeight.Normal),
        Font(R.font.dm_sans_medium, FontWeight.Medium)
    )
    val spaceGrotesk: FontFamily = FontFamily(
        Font(R.font.space_grotesk_regular, FontWeight.Normal),
        Font(R.font.space_grotesk_semibold, FontWeight.SemiBold),
        Font(R.font.space_grotesk_bold, FontWeight.Bold)
    )
    val archivoBlack: FontFamily = FontFamily(
        Font(R.font.archivo_black_regular, FontWeight.Normal)
    )
    val doto: FontFamily = FontFamily(
        Font(R.font.doto_bold, FontWeight.Bold)
    )
    val ibmPlexMono: FontFamily = FontFamily(
        Font(R.font.ibm_plex_mono_regular, FontWeight.Normal),
        Font(R.font.ibm_plex_mono_medium, FontWeight.Medium)
    )
    val manrope: FontFamily = FontFamily(
        Font(R.font.manrope_regular, FontWeight.Normal),
        Font(R.font.manrope_semibold, FontWeight.SemiBold),
        Font(R.font.manrope_bold, FontWeight.Bold)
    )
    val unbounded: FontFamily = FontFamily(
        Font(R.font.unbounded_bold, FontWeight.Bold),
        Font(R.font.unbounded_extrabold, FontWeight.ExtraBold)
    )
    val plusJakartaSans: FontFamily = FontFamily(
        Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
        Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold)
    )
    val archivo: FontFamily = FontFamily(
        Font(R.font.archivo_bold, FontWeight.Bold),
        Font(R.font.archivo_extrabold, FontWeight.ExtraBold)
    )
    val sora: FontFamily = FontFamily(
        Font(R.font.sora_regular, FontWeight.Normal),
        Font(R.font.sora_semibold, FontWeight.SemiBold),
        Font(R.font.sora_bold, FontWeight.Bold)
    )
    val pixelifySans: FontFamily = FontFamily(
        Font(R.font.pixelify_sans_bold, FontWeight.Bold)
    )
    val michroma: FontFamily = FontFamily(
        Font(R.font.michroma_regular, FontWeight.Normal)
    )
    val exo2: FontFamily = FontFamily(
        Font(R.font.exo2_regular, FontWeight.Normal),
        Font(R.font.exo2_semibold, FontWeight.SemiBold),
        Font(R.font.exo2_bold, FontWeight.Bold)
    )
    val cormorantGaramond: FontFamily = FontFamily(
        Font(R.font.cormorant_garamond_semibold, FontWeight.SemiBold),
        Font(R.font.cormorant_garamond_bold, FontWeight.Bold)
    )
    val notoSans: FontFamily = FontFamily(
        Font(R.font.noto_sans_regular, FontWeight.Normal),
        Font(R.font.noto_sans_medium, FontWeight.Medium)
    )
    val jost: FontFamily = FontFamily(
        Font(R.font.jost_semibold, FontWeight.SemiBold)
    )
    val anton: FontFamily = FontFamily(
        Font(R.font.anton_regular, FontWeight.Normal)
    )
    val barlow: FontFamily = FontFamily(
        Font(R.font.barlow_regular, FontWeight.Normal),
        Font(R.font.barlow_semibold, FontWeight.SemiBold)
    )
    val urbanist: FontFamily = FontFamily(
        Font(R.font.urbanist_regular, FontWeight.Normal),
        Font(R.font.urbanist_semibold, FontWeight.SemiBold),
        Font(R.font.urbanist_bold, FontWeight.Bold)
    )

    data class FontSpec(
        val display: FontFamily,
        val body: FontFamily,
        val stats: FontFamily,
        val overlay: FontFamily = stats,
        @FontRes val displayCanvasRes: Int,
        @FontRes val bodyCanvasRes: Int,
        @FontRes val statsCanvasRes: Int,
        @FontRes val overlayCanvasRes: Int
    )

    fun specFor(id: ThemeId): FontSpec = when (id) {
        ThemeId.SUNSET_SOCIAL -> FontSpec(
            display = bricolageGrotesque,
            body = bricolageGrotesque,
            stats = bricolageGrotesque,
            overlay = bricolageGrotesque,
            displayCanvasRes = R.font.bricolage_grotesque_extrabold,
            bodyCanvasRes = R.font.bricolage_grotesque_regular,
            statsCanvasRes = R.font.bricolage_grotesque_extrabold,
            overlayCanvasRes = R.font.bricolage_grotesque_semibold
        )
        ThemeId.ELECTRIC_LIME -> FontSpec(
            display = barlowCondensed,
            body = inter,
            stats = barlowCondensed,
            displayCanvasRes = R.font.barlow_condensed_extrabold,
            bodyCanvasRes = R.font.inter_regular,
            statsCanvasRes = R.font.barlow_condensed_bold,
            overlayCanvasRes = R.font.barlow_condensed_bold
        )
        ThemeId.RETRO_EDITORIAL -> FontSpec(
            display = playfairDisplay,
            body = dmSans,
            stats = spaceGrotesk,
            displayCanvasRes = R.font.playfair_display_bold,
            bodyCanvasRes = R.font.dm_sans_regular,
            statsCanvasRes = R.font.space_grotesk_bold,
            overlayCanvasRes = R.font.space_grotesk_semibold
        )
        ThemeId.NEO_BRUTALISM -> FontSpec(
            display = archivoBlack,
            body = spaceGrotesk,
            stats = archivoBlack,
            displayCanvasRes = R.font.archivo_black_regular,
            bodyCanvasRes = R.font.space_grotesk_regular,
            statsCanvasRes = R.font.archivo_black_regular,
            overlayCanvasRes = R.font.space_grotesk_semibold
        )
        ThemeId.NOTHING_OS -> FontSpec(
            display = doto,
            body = ibmPlexMono,
            stats = doto,
            overlay = ibmPlexMono,
            displayCanvasRes = R.font.doto_bold,
            bodyCanvasRes = R.font.ibm_plex_mono_regular,
            statsCanvasRes = R.font.doto_bold,
            overlayCanvasRes = R.font.ibm_plex_mono_medium
        )
        ThemeId.SOFT_MINIMALISM -> FontSpec(
            display = manrope,
            body = manrope,
            stats = manrope,
            displayCanvasRes = R.font.manrope_bold,
            bodyCanvasRes = R.font.manrope_regular,
            statsCanvasRes = R.font.manrope_bold,
            overlayCanvasRes = R.font.manrope_semibold
        )
        ThemeId.Y2K_DIGITAL_POP -> FontSpec(
            display = unbounded,
            body = plusJakartaSans,
            stats = unbounded,
            displayCanvasRes = R.font.unbounded_extrabold,
            bodyCanvasRes = R.font.plus_jakarta_sans_regular,
            statsCanvasRes = R.font.unbounded_bold,
            overlayCanvasRes = R.font.plus_jakarta_sans_semibold
        )
        ThemeId.SWISS_TYPOGRAPHY -> FontSpec(
            display = archivo,
            body = inter,
            stats = archivo,
            displayCanvasRes = R.font.archivo_extrabold,
            bodyCanvasRes = R.font.inter_regular,
            statsCanvasRes = R.font.archivo_bold,
            overlayCanvasRes = R.font.inter_semibold
        )
        ThemeId.AURORA_GLASS -> FontSpec(
            display = sora,
            body = sora,
            stats = sora,
            displayCanvasRes = R.font.sora_bold,
            bodyCanvasRes = R.font.sora_regular,
            statsCanvasRes = R.font.sora_bold,
            overlayCanvasRes = R.font.sora_semibold
        )
        ThemeId.PIXEL_ARCADE -> FontSpec(
            display = pixelifySans,
            body = ibmPlexMono,
            stats = pixelifySans,
            overlay = pixelifySans,
            displayCanvasRes = R.font.pixelify_sans_bold,
            bodyCanvasRes = R.font.ibm_plex_mono_regular,
            statsCanvasRes = R.font.pixelify_sans_bold,
            overlayCanvasRes = R.font.pixelify_sans_bold
        )
        ThemeId.LIQUID_CHROME -> FontSpec(
            display = michroma,
            body = exo2,
            stats = exo2,
            displayCanvasRes = R.font.michroma_regular,
            bodyCanvasRes = R.font.exo2_regular,
            statsCanvasRes = R.font.exo2_bold,
            overlayCanvasRes = R.font.exo2_semibold
        )
        ThemeId.JAPANESE_ZEN -> FontSpec(
            display = cormorantGaramond,
            body = notoSans,
            stats = jost,
            displayCanvasRes = R.font.cormorant_garamond_bold,
            bodyCanvasRes = R.font.noto_sans_regular,
            statsCanvasRes = R.font.jost_semibold,
            overlayCanvasRes = R.font.noto_sans_medium
        )
        ThemeId.URBAN_STREETWEAR -> FontSpec(
            display = anton,
            body = barlow,
            stats = anton,
            displayCanvasRes = R.font.anton_regular,
            bodyCanvasRes = R.font.barlow_regular,
            statsCanvasRes = R.font.anton_regular,
            overlayCanvasRes = R.font.barlow_semibold
        )
        ThemeId.FLUID_GRADIENT -> FontSpec(
            display = urbanist,
            body = urbanist,
            stats = urbanist,
            displayCanvasRes = R.font.urbanist_bold,
            bodyCanvasRes = R.font.urbanist_regular,
            statsCanvasRes = R.font.urbanist_bold,
            overlayCanvasRes = R.font.urbanist_semibold
        )
    }

    fun containsDevanagari(text: String?): Boolean {
        if (text.isNullOrEmpty()) return false
        return text.any { ch -> ch in '\u0900'..'\u097F' }
    }

    fun getCanvasTypeface(
        context: Context,
        @FontRes fontResId: Int,
        fallback: Typeface = Typeface.DEFAULT
    ): Typeface {
        typefaceCache[fontResId]?.let { return it }
        val loaded = runCatching { ResourcesCompat.getFont(context, fontResId) }.getOrNull() ?: fallback
        typefaceCache.putIfAbsent(fontResId, loaded)
        return loaded
    }

    fun getCanvasTypefaceForText(
        context: Context,
        text: String?,
        @FontRes primaryFontResId: Int,
        boldFallback: Boolean = false
    ): Typeface {
        if (containsDevanagari(text)) {
            val devRes = if (boldFallback) R.font.noto_sans_devanagari_bold else R.font.noto_sans_devanagari_regular
            return getCanvasTypeface(context, devRes, Typeface.DEFAULT)
        }
        return getCanvasTypeface(context, primaryFontResId, Typeface.DEFAULT)
    }
}
