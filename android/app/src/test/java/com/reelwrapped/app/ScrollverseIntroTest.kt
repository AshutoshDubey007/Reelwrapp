package com.reelwrapped.app

import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.data.local.TrackingPreferences
import com.reelwrapped.app.ui.screens.ScrollverseIntroController
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScrollverseIntroTest {

    @Test
    fun timelineCoversSixContinuousScenesSpanningThirtyTwoSeconds() {
        val scenes = ScrollverseIntroController.scenes
        assertThat(scenes).hasSize(6)
        assertThat(scenes.first().startMs).isEqualTo(0L)
        assertThat(scenes.last().endMs).isEqualTo(ScrollverseIntroController.TOTAL_DURATION_MS)
        for (i in 0 until scenes.lastIndex) {
            assertThat(scenes[i].endMs).isEqualTo(scenes[i + 1].startMs)
            assertThat(scenes[i].index).isEqualTo(i)
        }
        assertThat(scenes.last().index).isEqualTo(5)
    }

    @Test
    fun resolveSceneIndexAndProgressMapExactTimestamps() {
        assertThat(ScrollverseIntroController.resolveSceneIndex(0L)).isEqualTo(0)
        assertThat(ScrollverseIntroController.resolveSceneIndex(3_999L)).isEqualTo(0)
        assertThat(ScrollverseIntroController.resolveSceneIndex(4_000L)).isEqualTo(1)
        assertThat(ScrollverseIntroController.resolveSceneIndex(10_000L)).isEqualTo(2)
        assertThat(ScrollverseIntroController.resolveSceneIndex(15_000L)).isEqualTo(3)
        assertThat(ScrollverseIntroController.resolveSceneIndex(21_000L)).isEqualTo(4)
        assertThat(ScrollverseIntroController.resolveSceneIndex(28_500L)).isEqualTo(5)
        assertThat(ScrollverseIntroController.resolveSceneIndex(32_000L)).isEqualTo(5)

        assertThat(ScrollverseIntroController.computeSegmentProgress(2_000L, 0)).isWithin(0.01f).of(0.5f)
        assertThat(ScrollverseIntroController.computeSegmentProgress(5_000L, 0)).isWithin(0.001f).of(1.0f)
        assertThat(ScrollverseIntroController.computeSegmentProgress(5_000L, 2)).isWithin(0.001f).of(0.0f)
    }

    @Test
    fun finaleCtaAndReducedMotionFallbackBehaveCorrectly() {
        assertThat(ScrollverseIntroController.shouldShowFinaleCta(12_000L, usingStaticDeck = false, currentDeckIndex = 0)).isFalse()
        assertThat(ScrollverseIntroController.shouldShowFinaleCta(28_500L, usingStaticDeck = false, currentDeckIndex = 0)).isTrue()
        assertThat(ScrollverseIntroController.shouldShowFinaleCta(0L, usingStaticDeck = true, currentDeckIndex = 4)).isFalse()
        assertThat(ScrollverseIntroController.shouldShowFinaleCta(0L, usingStaticDeck = true, currentDeckIndex = 5)).isTrue()

        assertThat(ScrollverseIntroController.shouldUseReducedMotionDeck(1f, userStillModeSelected = false, playerErrorFallback = false)).isFalse()
        assertThat(ScrollverseIntroController.shouldUseReducedMotionDeck(0f, userStillModeSelected = false, playerErrorFallback = false)).isTrue()
        assertThat(ScrollverseIntroController.shouldUseReducedMotionDeck(1f, userStillModeSelected = true, playerErrorFallback = false)).isTrue()
        assertThat(ScrollverseIntroController.shouldUseReducedMotionDeck(1f, userStillModeSelected = false, playerErrorFallback = true)).isTrue()
    }

    @Test
    fun illustrativeDnaProportionsSumToUnity() {
        val total = ScrollverseIntroController.illustrativeDnaBars.sumOf { it.second.toDouble() }
        assertThat(total).isWithin(0.0001).of(1.0)
        assertThat(ScrollverseIntroController.illustrativeDnaBars.map { it.first })
            .containsExactly("Comedy", "Gaming", "Fitness", "Other").inOrder()
    }

    @Test
    fun hasSeenScrollverseIntroPersistsInDataStore() = runTest {
        val ctx: Context = RuntimeEnvironment.getApplication()
        val prefs = TrackingPreferences(ctx)
        prefs.setHasSeenScrollverseIntro(false)
        assertThat(prefs.prefsFlow.first().hasSeenScrollverseIntro).isFalse()

        prefs.setHasSeenScrollverseIntro(true)
        assertThat(prefs.prefsFlow.first().hasSeenScrollverseIntro).isTrue()
    }
}
