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

    @Test
    fun `hybrid classifier enforces mandatory examples, generic viral rejection, compound hashtags, and creator conflict safety`() {
        assertThat(
            GenreClassifier.classifyDetailed(
                ReelMetadataSnapshot(
                    caption = "Best exercises for bigger biceps",
                    hashtags = listOf("#gym", "#workout")
                )
            ).primaryCategory
        ).isEqualTo(GenreCategory.FITNESS)

        assertThat(
            GenreClassifier.classifyDetailed(
                ReelMetadataSnapshot(
                    caption = "Office outfits for the entire week",
                    hashtags = listOf("#ootd", "#fashion")
                )
            ).primaryCategory
        ).isEqualTo(GenreCategory.FASHION)

        val memeCat = GenreClassifier.classifyDetailed(
            ReelMetadataSnapshot(
                caption = "When your friend says he's five minutes away",
                hashtags = listOf("#memes", "#relatable")
            )
        ).primaryCategory
        assertThat(memeCat).isAnyOf(GenreCategory.COMEDY, GenreCategory.MEMES)

        val devCat = GenreClassifier.classifyDetailed(
            ReelMetadataSnapshot(
                caption = "React hooks explained in 30 seconds",
                hashtags = listOf("#coding", "#reactjs")
            )
        ).primaryCategory
        assertThat(devCat).isAnyOf(GenreCategory.PROGRAMMING, GenreCategory.TECHNOLOGY)

        assertThat(
            GenreClassifier.classifyDetailed(
                ReelMetadataSnapshot(caption = "Aaj gym mein chest workout kiya")
            ).primaryCategory
        ).isEqualTo(GenreCategory.FITNESS)

        assertThat(
            GenreClassifier.classifyDetailed(
                ReelMetadataSnapshot(caption = "Bhai ye toh mere saath bhi hua hai")
            ).primaryCategory
        ).isEqualTo(GenreCategory.UNKNOWN)

        assertThat(
            GenreClassifier.classifyDetailed(
                ReelMetadataSnapshot(
                    caption = "Wait for the end",
                    hashtags = listOf("#viral", "#trending", "#explore", "#reels", "#fyp")
                )
            ).primaryCategory
        ).isEqualTo(GenreCategory.UNKNOWN)

        // Compound glued hashtag & spelling variation
        assertThat(
            GenreClassifier.classifyDetailed(
                ReelMetadataSnapshot(hashtags = listOf("#WorkoutRoutine", "#machinlearning"))
            ).primaryCategory
        ).isAnyOf(GenreCategory.FITNESS, GenreCategory.ARTIFICIAL_INTELLIGENCE)

        // Creator history conflict: strong caption (FITNESS) must override strong creator prior (FOOD)
        val foodHistory = mapOf(GenreCategory.FOOD to 10)
        assertThat(
            GenreClassifier.classifyDetailed(
                metadata = ReelMetadataSnapshot(
                    caption = "Deadlift form and hypertrophy gym routine",
                    hashtags = listOf("#gym", "#workout")
                ),
                creatorCategoryHistory = foodHistory
            ).primaryCategory
        ).isEqualTo(GenreCategory.FITNESS)

        // Creator history assist: neutral non-viral caption with recurring creator prior (>=4 obs, >=55%)
        assertThat(
            GenreClassifier.classifyDetailed(
                metadata = ReelMetadataSnapshot(caption = "Sunday evening session part 2"),
                creatorCategoryHistory = mapOf(GenreCategory.FITNESS to 6, GenreCategory.FOOD to 1)
            ).primaryCategory
        ).isEqualTo(GenreCategory.FITNESS)
    }
}
