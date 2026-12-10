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
        assertThat(meta.rawHashtags).containsExactly("#android", "#ai", "#kotlin")
        assertThat(meta.metadataCoverage).isGreaterThan(0.8f)
    }

    @Test
    fun `strips truncated more noise, rejects timestamp audio labels, and handles compound hashtags`() {
        val tree = AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(
                    viewIdResourceName = "com.instagram.android:id/clips_author_username",
                    text = "@fitness_guru"
                ),
                AccessibilityNodeSnapshot(
                    viewIdResourceName = "com.instagram.android:id/clips_audio_title",
                    text = "0:14 · Follow"
                ),
                AccessibilityNodeSnapshot(
                    viewIdResourceName = "com.instagram.android:id/clips_caption_component",
                    text = "Subah ka chest workout #FitnessMotivation #GymLife ... more"
                )
            )
        )

        val meta = MetadataExtractor.extract(tree)
        assertThat(meta.creatorUsername).isEqualTo("fitness_guru")
        assertThat(meta.audioTitle).isNull()
        assertThat(meta.caption).doesNotContain("... more")
        assertThat(meta.caption).contains("Subah ka chest workout")
        assertThat(meta.rawHashtags).containsExactly("#FitnessMotivation", "#GymLife")
        assertThat(meta.hashtags).containsExactly("#fitnessmotivation", "#gymlife")
        assertThat(meta.detectedLanguage).isEqualTo("HINGLISH")
        assertThat(meta.metadataCoverage).isWithin(0.05f).of(0.8f)

        val hindiTree = AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(
                    viewIdResourceName = "com.instagram.android:id/clips_caption_component",
                    text = "सुबह का वर्कआउट #फिटनेस"
                )
            )
        )
        val hindiMeta = MetadataExtractor.extract(hindiTree)
        assertThat(hindiMeta.hashtags).containsExactly("#फिटनेस")
        assertThat(hindiMeta.detectedLanguage).isEqualTo("HI")
    }
}
