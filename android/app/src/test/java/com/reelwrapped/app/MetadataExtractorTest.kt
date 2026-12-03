package com.reelwrapped.app

import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.tracking.AccessibilityNodeSnapshot
import com.reelwrapped.app.tracking.MetadataExtractor
import org.junit.Test

class MetadataExtractorTest {

    @Test
    fun `extracts real Instagram 457x creator with NBSP, middle-dot audio, and ignores UFI counts`() {
        val tree = AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(
                    viewIdResourceName = "com.instagram.android:id/clips_author_username",
                    text = "whereissaumyaa\u00A0\u00A0",
                    contentDescription = "whereissaumyaa\u00A0\u00A0"
                ),
                AccessibilityNodeSnapshot(
                    contentDescription = "Goldie Sohel, Asees Kaur · Nazar Lagi (Unplugged)"
                ),
                AccessibilityNodeSnapshot(
                    viewIdResourceName = "com.instagram.android:id/like_count",
                    text = "Like number is 11712. View likes"
                ),
                AccessibilityNodeSnapshot(
                    viewIdResourceName = "com.instagram.android:id/clips_caption_component",
                    children = listOf(
                        AccessibilityNodeSnapshot(text = "Aaj humne naya Android AI app banaya #android #ai #kotlin"),
                        AccessibilityNodeSnapshot(contentDescription = "See more")
                    )
                ),
                AccessibilityNodeSnapshot(text = "https://www.instagram.com/reel/CxYz123AbCd/")
            )
        )

        val meta = MetadataExtractor.extract(tree)
        assertThat(meta.creatorUsername).isEqualTo("whereissaumyaa")
        assertThat(meta.audioArtist).isEqualTo("Goldie Sohel, Asees Kaur")
        assertThat(meta.audioTitle).isEqualTo("Nazar Lagi (Unplugged)")
        assertThat(meta.caption).contains("Android AI app")
        assertThat(meta.caption).doesNotContain("Like number")
        assertThat(meta.hashtags).containsExactly("#android", "#ai", "#kotlin")
        assertThat(meta.officialReelId).isEqualTo("CxYz123AbCd")
        assertThat(meta.detectedLanguage).isEqualTo("HINGLISH")
    }
}
