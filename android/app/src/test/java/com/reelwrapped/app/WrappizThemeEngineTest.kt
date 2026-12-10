package com.reelwrapped.app

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.analytics.RecapShareCardGenerator
import com.reelwrapped.app.data.local.TrackingPreferences
import com.reelwrapped.app.sync.CloudSyncWorker
import com.reelwrapped.app.tracking.AccessibilityNodeSnapshot
import com.reelwrapped.app.tracking.AccessibilitySignal
import com.reelwrapped.app.tracking.ReelsStateMachine
import com.reelwrapped.app.ui.theme.FontRegistry
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.ThemeVariant
import com.reelwrapped.app.ui.theme.toHexRgb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WrappizThemeEngineTest {

    @Test
    fun allFourteenThemesRegisteredWithSunsetSocialDefaultAndExactTokens() {
        val themes = ThemeRegistry.allThemes
        assertThat(themes).hasSize(14)
        assertThat(themes.first().id).isEqualTo(ThemeId.SUNSET_SOCIAL)
        assertThat(themes.map { it.id }.toSet()).hasSize(14)
        assertThat(ThemeRegistry.defaultThemeId).isEqualTo(ThemeId.SUNSET_SOCIAL)

        val sunset = ThemeRegistry.get(ThemeId.SUNSET_SOCIAL)
        val sc = sunset.resolveColors(isDark = false)
        assertThat(sc.background.toHexRgb()).isEqualTo("#FFF8F3")
        assertThat(sc.primary.toHexRgb()).isEqualTo("#E96649")
        assertThat(sc.heroBackground.toHexRgb()).isEqualTo("#FFDCC8")
        assertThat(sc.textPrimary.toHexRgb()).isEqualTo("#30201D")
        assertThat(sc.accentText.toHexRgb()).isEqualTo("#B74C35")
        assertThat(sc.wrappedBackground.toHexRgb()).isEqualTo("#F8EBCB")
        assertThat(sc.wrappedAccent.toHexRgb()).isEqualTo("#D18D36")
        assertThat(sc.success.toHexRgb()).isEqualTo("#34805D")
        assertThat(sc.error.toHexRgb()).isEqualTo("#C84444")

        // Sunset Social remains light by default even when Android system is dark
        assertThat(sunset.resolveIsDark(ThemeVariant.SIGNATURE, systemIsDark = true)).isFalse()
        assertThat(sunset.resolveIsDark(ThemeVariant.FOLLOW_SYSTEM, systemIsDark = true)).isFalse()
        assertThat(sunset.resolveIsDark(ThemeVariant.DARK, systemIsDark = false)).isTrue()

        // Existing 13 optional themes retain exact stable tokens
        val soft = ThemeRegistry.get(ThemeId.SOFT_MINIMALISM)
        assertThat(soft.resolveColors(isDark = false).background.toHexRgb()).isEqualTo("#F0F3F8")
        assertThat(soft.resolveColors(isDark = false).primary.toHexRgb()).isEqualTo("#6189E8")

        val lime = ThemeRegistry.get(ThemeId.ELECTRIC_LIME)
        assertThat(lime.resolveColors(isDark = true).background.toHexRgb()).isEqualTo("#111111")
        assertThat(lime.resolveColors(isDark = true).primary.toHexRgb()).isEqualTo("#D4FF3F")

        val brutal = ThemeRegistry.get(ThemeId.NEO_BRUTALISM)
        assertThat(brutal.resolveColors(isDark = false).background.toHexRgb()).isEqualTo("#F7F7F2")
        assertThat(brutal.resolveColors(isDark = false).primary.toHexRgb()).isEqualTo("#3448FF")

        val nothing = ThemeRegistry.get(ThemeId.NOTHING_OS)
        assertThat(nothing.resolveColors(isDark = true).background.toHexRgb()).isEqualTo("#0B0B0B")
        assertThat(nothing.resolveColors(isDark = true).primary.toHexRgb()).isEqualTo("#FF4747")
    }

    @Test
    fun allFourteenTypographyProfilesDevanagariAndMissingFontFallbackResolveCleanly() {
        val context: Context = RuntimeEnvironment.getApplication()
        ThemeRegistry.allThemes.forEach { def ->
            val ty = def.typography
            assertThat(ty.displayCanvasFontRes).isNotEqualTo(0)
            assertThat(ty.bodyCanvasFontRes).isNotEqualTo(0)
            assertThat(ty.statsCanvasFontRes).isNotEqualTo(0)
            assertThat(ty.overlayCanvasFontRes).isNotEqualTo(0)
            assertThat(FontRegistry.getCanvasTypeface(context, ty.displayCanvasFontRes)).isNotNull()
            assertThat(FontRegistry.getCanvasTypeface(context, ty.bodyCanvasFontRes)).isNotNull()
        }

        // Hindi Devanagari text routes cleanly to bundled Devanagari typeface
        assertThat(FontRegistry.containsDevanagari("कॉमेडी और तकनीक")).isTrue()
        assertThat(FontRegistry.containsDevanagari("Sunset Social")).isFalse()
        val devTf = FontRegistry.getCanvasTypefaceForText(
            context = context,
            text = "आज के रील्स",
            primaryFontResId = ThemeRegistry.get(ThemeId.SUNSET_SOCIAL).typography.statsCanvasFontRes
        )
        assertThat(devTf).isNotNull()

        // Missing/invalid font resource falls back safely to Typeface.DEFAULT without crashing
        val fallback = FontRegistry.getCanvasTypeface(context, -999999, Typeface.DEFAULT)
        assertThat(fallback).isEqualTo(Typeface.DEFAULT)
    }

    @Test
    fun everyThemeResolvesVariantsAndValidScrollIslandOverlayStyle() {
        ThemeRegistry.allThemes.forEach { def ->
            assertThat(def.resolveIsDark(ThemeVariant.LIGHT, systemIsDark = true)).isFalse()
            assertThat(def.resolveIsDark(ThemeVariant.DARK, systemIsDark = false)).isTrue()
            if (!def.followSystemForcesLight) {
                assertThat(def.resolveIsDark(ThemeVariant.FOLLOW_SYSTEM, systemIsDark = true)).isTrue()
            }
            assertThat(def.resolveIsDark(ThemeVariant.FOLLOW_SYSTEM, systemIsDark = false)).isFalse()
            assertThat(def.resolveIsDark(ThemeVariant.SIGNATURE, systemIsDark = true))
                .isEqualTo(def.signatureIsDark)

            listOf(false, true).forEach { dark ->
                val overlay = def.toOverlayStyle(isDark = dark)
                assertThat(AndroidColor.parseColor(overlay.bgHex)).isNotEqualTo(0)
                assertThat(AndroidColor.parseColor(overlay.borderHex)).isNotEqualTo(0)
                assertThat(AndroidColor.parseColor(overlay.accentHex)).isNotEqualTo(0)
                assertThat(AndroidColor.parseColor(overlay.textHex)).isNotEqualTo(0)
                assertThat(AndroidColor.parseColor(overlay.mutedTextHex)).isNotEqualTo(0)
            }
        }
    }

    @Test
    fun preferenceMigrationPreservesExplicitSoftMinimalismAndMigratesImplicitUsersToSunsetSocial() = runTest {
        val context: Context = RuntimeEnvironment.getApplication()
        val prefsStore = TrackingPreferences(context)

        // Milestones disabled by default per hardening requirements
        assertThat(prefsStore.prefsFlow.first().milestonesEnabled).isFalse()

        // 1. Implicit/new user (APP_THEME_ID unset) resolves cleanly to SUNSET_SOCIAL
        prefsStore.writeRawLegacyThemeForTest(appThemeId = null)
        val migratedImplicit = prefsStore.prefsFlow.first()
        assertThat(migratedImplicit.appThemeId).isEqualTo("SUNSET_SOCIAL")
        assertThat(migratedImplicit.hasExplicitThemeSelection).isFalse()

        // 2. Existing user who explicitly selected SOFT_MINIMALISM retains SOFT_MINIMALISM
        prefsStore.writeRawLegacyThemeForTest(
            appThemeId = "SOFT_MINIMALISM",
            scrollIslandCustomThemeId = "PIXEL_ARCADE",
            wrappedExportThemeId = "RETRO_EDITORIAL"
        )
        val preservedSoft = prefsStore.prefsFlow.first()
        assertThat(preservedSoft.appThemeId).isEqualTo("SOFT_MINIMALISM")
        assertThat(preservedSoft.scrollIslandCustomThemeId).isEqualTo("PIXEL_ARCADE")
        assertThat(preservedSoft.wrappedExportThemeId).isEqualTo("RETRO_EDITORIAL")
        assertThat(preservedSoft.hasExplicitThemeSelection).isTrue()

        // 3. Unknown corrupted theme ID resolves safely to SUNSET_SOCIAL
        prefsStore.writeRawLegacyThemeForTest(appThemeId = "UNKNOWN_CORRUPTED_THEME")
        assertThat(prefsStore.prefsFlow.first().appThemeId).isEqualTo("SUNSET_SOCIAL")

        prefsStore.restoreAppearanceDefaults()
        assertThat(prefsStore.prefsFlow.first().appThemeId).isEqualTo("SUNSET_SOCIAL")
    }

    @Test
    fun trackingPreferencesPersistThemeChoicesAndCloudTimestampGuard() = runTest {
        val context: Context = RuntimeEnvironment.getApplication()
        val prefsStore = TrackingPreferences(context)

        prefsStore.restoreAppearanceDefaults()
        val initial = prefsStore.prefsFlow.first()
        assertThat(initial.appThemeId).isEqualTo("SUNSET_SOCIAL")
        assertThat(initial.scrollIslandInheritTheme).isTrue()
        assertThat(initial.wrappedExportInheritTheme).isTrue()

        // Cycle every one of the 14 themes through DataStore persistence
        ThemeId.entries.forEach { themeId ->
            prefsStore.setAppThemeId(themeId.storageKey)
            assertThat(prefsStore.prefsFlow.first().appThemeId).isEqualTo(themeId.storageKey)
        }

        prefsStore.setThemeVariant("DARK")
        prefsStore.setScrollIslandInheritTheme(false)
        prefsStore.setScrollIslandCustomThemeId("NOTHING_OS")
        prefsStore.setWrappedExportInheritTheme(false)
        prefsStore.setWrappedExportThemeId("RETRO_EDITORIAL")
        prefsStore.setDecorativeAnimationsEnabled(false)

        val customized = prefsStore.prefsFlow.first()
        assertThat(customized.themeVariant).isEqualTo("DARK")
        assertThat(customized.scrollIslandInheritTheme).isFalse()
        assertThat(customized.scrollIslandCustomThemeId).isEqualTo("NOTHING_OS")
        assertThat(customized.wrappedExportInheritTheme).isFalse()
        assertThat(customized.wrappedExportThemeId).isEqualTo("RETRO_EDITORIAL")
        assertThat(customized.decorativeAnimationsEnabled).isFalse()

        // Stale remote update must NOT overwrite newer local preference
        val staleApplied = prefsStore.applyCloudAppearanceIfNewer(
            appThemeId = "PIXEL_ARCADE",
            themeVariant = "LIGHT",
            decorativeAnimationsEnabled = true,
            scrollIslandInheritTheme = true,
            scrollIslandCustomThemeId = "PIXEL_ARCADE",
            wrappedExportInheritTheme = true,
            wrappedExportThemeId = "PIXEL_ARCADE",
            remoteUpdatedAtMs = customized.themeUpdatedAtMs - 10_000L
        )
        assertThat(staleApplied).isFalse()
        assertThat(prefsStore.prefsFlow.first().appThemeId).isEqualTo(ThemeId.FLUID_GRADIENT.storageKey)

        // Newer remote update restores cleanly
        val newerApplied = prefsStore.applyCloudAppearanceIfNewer(
            appThemeId = "AURORA_GLASS",
            themeVariant = "DARK",
            decorativeAnimationsEnabled = true,
            scrollIslandInheritTheme = false,
            scrollIslandCustomThemeId = "ELECTRIC_LIME",
            wrappedExportInheritTheme = true,
            wrappedExportThemeId = "AURORA_GLASS",
            remoteUpdatedAtMs = customized.themeUpdatedAtMs + 60_000L
        )
        assertThat(newerApplied).isTrue()
        val restored = prefsStore.prefsFlow.first()
        assertThat(restored.appThemeId).isEqualTo("AURORA_GLASS")
        assertThat(restored.scrollIslandCustomThemeId).isEqualTo("ELECTRIC_LIME")

        val appearanceJson = CloudSyncWorker.buildAppearancePayloadJson(
            appThemeId = restored.appThemeId,
            themeVariant = restored.themeVariant,
            decorativeAnimationsEnabled = restored.decorativeAnimationsEnabled,
            scrollIslandInheritTheme = restored.scrollIslandInheritTheme,
            scrollIslandCustomThemeId = restored.scrollIslandCustomThemeId,
            wrappedExportInheritTheme = restored.wrappedExportInheritTheme,
            wrappedExportThemeId = restored.wrappedExportThemeId,
            updatedAtMs = restored.themeUpdatedAtMs
        )
        val syncJson = CloudSyncWorker.buildSyncPayloadJson(
            deviceKey = "550e8400-e29b-41d4-a716-446655440000",
            deviceModel = "Pixel Test",
            androidSdk = 35,
            profiles = emptyList(),
            reels = emptyList(),
            dailyStats = emptyList(),
            appearance = appearanceJson
        )
        assertThat(syncJson.getJSONObject("appearance").getString("appThemeId")).isEqualTo("AURORA_GLASS")

        prefsStore.restoreAppearanceDefaults()
    }

    @Test
    fun pngExportCardAndNineSixteenStoryWorkAcrossHindiLargeNumbersAndThemes() {
        val context: Context = RuntimeEnvironment.getApplication()
        val largeHindiSummary = ThemeRegistry.illustrativePreviewRecap().copy(
            totalTransitions = 1_245_890,
            totalDurationMinutes = 48_320,
            reelPersonality = "कॉमेडी · Late Night Explorer",
            algorithmEvolutionNote = "Shifted from COMEDY to TECH · हिन्दी क्रिएटर्स"
        )
        assertThat(ThemeRegistry.illustrativePreviewDailyStats().all { it.dataQualityFlag == "ILLUSTRATIVE_PREVIEW" }).isTrue()

        listOf(ThemeId.SUNSET_SOCIAL, ThemeId.SOFT_MINIMALISM, ThemeId.NEO_BRUTALISM, ThemeId.PIXEL_ARCADE).forEach { id ->
            val cardFile = RecapShareCardGenerator.renderPngFile(
                context = context,
                recap = largeHindiSummary,
                includeCreatorHandle = false,
                includeAccountUsername = false,
                exportThemeId = id,
                isDarkVariant = ThemeRegistry.get(id).signatureIsDark,
                aspectNineSixteen = false
            )
            assertThat(cardFile.name).isEqualTo("wrappiz_recap.png")
            assertThat(cardFile.exists()).isTrue()
            assertThat(cardFile.length()).isGreaterThan(1024L)
            cardFile.delete()

            val storyFile = RecapShareCardGenerator.renderPngFile(
                context = context,
                recap = largeHindiSummary,
                includeCreatorHandle = false,
                includeAccountUsername = false,
                exportThemeId = id,
                isDarkVariant = ThemeRegistry.get(id).signatureIsDark,
                aspectNineSixteen = true
            )
            assertThat(storyFile.name).isEqualTo("wrappiz_story_9x16.png")
            assertThat(storyFile.exists()).isTrue()
            assertThat(storyFile.length()).isGreaterThan(1024L)
            storyFile.delete()
        }

        // Switching themes / UI state must never disturb active Reel counting continuity
        val stateMachine = ReelsStateMachine()
        val s1 = stateMachine.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                timestampMs = 1_000L,
                toIndex = 0,
                rootNode = AccessibilityNodeSnapshot(
                    viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager",
                    className = "androidx.viewpager.widget.ViewPager",
                    isScrollable = true,
                    isFullScreenBounds = true,
                    children = listOf(
                        AccessibilityNodeSnapshot(
                            viewIdResourceName = "com.instagram.android:id/clips_author_username",
                            text = "creator_one"
                        ),
                        AccessibilityNodeSnapshot(
                            viewIdResourceName = "com.instagram.android:id/clips_caption_component",
                            children = listOf(AccessibilityNodeSnapshot(text = "First reel"))
                        )
                    )
                )
            )
        )
        val s2 = stateMachine.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                timestampMs = 2_400L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                toIndex = 1,
                rootNode = AccessibilityNodeSnapshot(
                    viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager",
                    className = "androidx.viewpager.widget.ViewPager",
                    isScrollable = true,
                    isFullScreenBounds = true,
                    children = listOf(
                        AccessibilityNodeSnapshot(
                            viewIdResourceName = "com.instagram.android:id/clips_author_username",
                            text = "creator_two"
                        ),
                        AccessibilityNodeSnapshot(
                            viewIdResourceName = "com.instagram.android:id/clips_caption_component",
                            children = listOf(AccessibilityNodeSnapshot(text = "Second reel"))
                        )
                    )
                )
            )
        )
        assertThat(s1.isNewReelTransition).isTrue()
        assertThat(s2.isNewReelTransition).isTrue()
    }
}
