package com.reelwrapped.app

import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.tracking.AccessibilityNodeSnapshot
import com.reelwrapped.app.tracking.MetadataExtractor
import org.junit.Test

class MetadataExtractorTest {

    @Test
    fun `extracts creator, caption, hashtags, original audio, language, and exposed reel link`() {
        val tree = AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(text = "@tech_creator"),
                AccessibilityNodeSnapshot(text = "Aaj humne naya Android AI app banaya hai bhai #android #ai #kotlin"),
                AccessibilityNodeSnapshot(contentDescription = "Original audio by tech_creator"),
                AccessibilityNodeSnapshot(text = "https://www.instagram.com/reel/CxYz123AbCd/"),
                AccessibilityNodeSnapshot(contentDescription = "Like")
            )
        )

        val meta = MetadataExtractor.extract(tree)
        assertThat(meta.creatorUsername).isEqualTo("tech_creator")
        assertThat(meta.caption).contains("Android AI app")
        assertThat(meta.hashtags).containsExactly("#android", "#ai", "#kotlin")
        assertThat(meta.isOriginalAudio).isTrue()
        assertThat(meta.audioArtist).isEqualTo("tech_creator")
        assertThat(meta.officialReelId).isEqualTo("CxYz123AbCd")
        assertThat(meta.detectedLanguage).isEqualTo("HINGLISH")
    }
}
