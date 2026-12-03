package com.reelwrapped.app

import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.domain.model.GenreCategory
import com.reelwrapped.app.domain.model.ReelMetadataSnapshot
import com.reelwrapped.app.ml.GenreClassifier
import org.junit.Test

class GenreClassifierTest {

    @Test
    fun `classifies English, Hindi, and Hinglish reels and returns UNKNOWN when empty`() {
        val cricketMeta = ReelMetadataSnapshot(
            caption = "What a sixer by Virat Kohli in the IPL match!",
            hashtags = listOf("#cricket", "#ipl")
        )
        val cricketResult = GenreClassifier.classify(cricketMeta)
        assertThat(cricketResult.first().category).isEqualTo(GenreCategory.CRICKET)
        assertThat(cricketResult.first().confidence).isGreaterThan(0.5f)

        val hinglishFoodMeta = ReelMetadataSnapshot(
            caption = "Aaj ghar pe mast biryani aur chai banayi",
            hashtags = listOf("#khana", "#rasoi")
        )
        val foodResult = GenreClassifier.classify(hinglishFoodMeta)
        assertThat(foodResult.first().category).isEqualTo(GenreCategory.FOOD)

        val hindiFitnessMeta = ReelMetadataSnapshot(
            caption = "सुबह का वर्कआउट और जिम रूटीन #फिटनेस"
        )
        val fitnessResult = GenreClassifier.classify(hindiFitnessMeta)
        assertThat(fitnessResult.first().category).isEqualTo(GenreCategory.FITNESS)

        val emptyMeta = ReelMetadataSnapshot()
        val unknownResult = GenreClassifier.classify(emptyMeta)
        assertThat(unknownResult.first().category).isEqualTo(GenreCategory.UNKNOWN)
        assertThat(unknownResult.first().confidence).isEqualTo(0f)

        val eduMeta = ReelMetadataSnapshot(caption = "Hello Pune! We're bringing global education closer")
        assertThat(GenreClassifier.classify(eduMeta).first().category).isEqualTo(GenreCategory.EDUCATION)

        val prankMeta = ReelMetadataSnapshot(caption = "Prank Call Went Wrong? 😭")
        assertThat(GenreClassifier.classify(prankMeta).first().category).isEqualTo(GenreCategory.COMEDY)
    }
}
