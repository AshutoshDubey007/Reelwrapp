package com.reelwrapped.app.ml

import com.reelwrapped.app.domain.model.GenreCategory
import com.reelwrapped.app.domain.model.GenrePrediction
import com.reelwrapped.app.domain.model.ReelMetadataSnapshot

/**
 * Lightweight on-device multilingual semantic genre classifier.
 * Supports English, Hindi (Devanagari), and Hinglish (Romanized Hindi) across
 * captions, hashtags, accessible content descriptions, and audio metadata.
 *
 * Returns UNKNOWN when evidence is insufficient rather than fabricating categories.
 * Never infers sensitive personal, political, or medical attributes.
 */
object GenreClassifier {

    private const val MIN_CONFIDENCE_THRESHOLD = 0.28f

    private val keywordMap: Map<GenreCategory, List<String>> = mapOf(
        GenreCategory.COMEDY to listOf(
            "funny", "comedy", "skit", "joke", "laugh", "relatable", "parody", "standup", "prank",
            "hasna", "mazaak", "chutkula", "हंसी", "कॉमेडी", "मजाक", "kabhi", "logic", "lmao", "lol"
        ),
        GenreCategory.MEMES to listOf(
            "meme", "memes", "shitpost", "pov", "bro", "literally me", "dank", "trend",
            "bakchodi", "moyemoye", "मीम", "😂", "🤣"
        ),
        GenreCategory.FITNESS to listOf(
            "workout", "gym", "fitness", "cardio", "protein", "lift", "hypertrophy", "squat", "deadlift", "calisthenics",
            "kasrat", "vyayam", "bodybuilding", "जिम", "वर्कआउट", "फिटनेस"
        ),
        GenreCategory.SPORTS to listOf(
            "athlete", "tournament", "championship", "match", "highlights", "olympics", "nba", "ufc", "f1",
            "khel", "खेल"
        ),
        GenreCategory.FOOTBALL to listOf(
            "football", "soccer", "goal", "premier league", "champions league", "messi", "ronaldo", "fifa", "ucl",
            "फुटबॉल"
        ),
        GenreCategory.CRICKET to listOf(
            "cricket", "ipl", "wicket", "sixer", "virat", "kohli", "dhoni", "t20", "test match", "bcci",
            "क्रिकेट", "छक्का", "विकेट"
        ),
        GenreCategory.GAMING to listOf(
            "gaming", "gamer", "gameplay", "fps", "valorant", "minecraft", "fortnite", "gta", "ps5", "xbox", "esports",
            "bgmi", "गेमिंग"
        ),
        GenreCategory.TECHNOLOGY to listOf(
            "tech", "gadget", "smartphone", "android", "iphone", "coding", "developer", "software", "laptop", "hardware",
            "टेक", "तकनीक"
        ),
        GenreCategory.ARTIFICIAL_INTELLIGENCE to listOf(
            "ai", "artificial intelligence", "llm", "chatgpt", "gemini", "claude", "machine learning", "neural", "prompt",
            "एआई"
        ),
        GenreCategory.EDUCATION to listOf(
            "learn", "tutorial", "explained", "science", "history", "math", "study", "lesson", "fact", "howto",
            "education", "university", "college", "course", "exam", "padhai", "seekho", "gyan", "पढ़ाई", "ज्ञान", "सीखो"
        ),
        GenreCategory.BUSINESS to listOf(
            "startup", "entrepreneur", "business", "marketing", "saas", "founder", "brand", "ecommerce", "b2b",
            "vyapar", "dukaan", "बिजनेस", "व्यापार"
        ),
        GenreCategory.FINANCE to listOf(
            "finance", "investing", "stocks", "crypto", "budget", "saving", "wealth", "dividend", "etf", "trading",
            "paisa", "nivesh", "share market", "निवेश", "पैसा"
        ),
        GenreCategory.TRAVEL to listOf(
            "travel", "trip", "vacation", "flight", "hotel", "beach", "mountains", "explore", "wanderlust", "itinerary",
            "safar", "ghumna", "pahad", "यात्रा", "सफर"
        ),
        GenreCategory.FOOD to listOf(
            "recipe", "cooking", "food", "foodie", "chef", "bake", "pasta", "dessert", "restaurant", "streetfood",
            "khana", "rasoi", "chai", "biryani", "खाना", "रेसिपी"
        ),
        GenreCategory.FASHION to listOf(
            "outfit", "ootd", "fashion", "style", "streetwear", "sneakers", "wardrobe", "fitcheck",
            "kapde", "kurta", "saree", "फैशन"
        ),
        GenreCategory.LIFESTYLE to listOf(
            "lifestyle", "routine", "morning routine", "day in my life", "vlog", "aesthetic", "minimalist",
            "skincare", "pigmentation", "acne", "serum", "grooming", "beard", "zindagi", "जिंदगी"
        ),
        GenreCategory.MUSIC to listOf(
            "music", "song", "singer", "guitar", "piano", "beats", "remix", "cover", "concert", "lyrics",
            "spotify", "spotifywrapped", "spotifywrapped2026", "unplugged", "gaana", "sangeet", "bollywood", "गाना", "संगीत"
        ),
        GenreCategory.DANCE to listOf(
            "dance", "choreography", "dancer", "hiphop", "ballet", "reelsdance",
            "naach", "डांस", "नाच"
        ),
        GenreCategory.MOVIES to listOf(
            "movie", "film", "cinema", "trailer", "actor", "director", "netflix", "scene", "series",
            "anime", "tvアニメ", "アニメ", "फिल्म", "सिनेमा"
        ),
        GenreCategory.MOTIVATION to listOf(
            "motivation", "mindset", "discipline", "grind", "hustle", "inspire", "success", "quotes",
            "mehnat", "lakshya", "प्रेरणा", "मेहनत"
        ),
        GenreCategory.ANIMALS to listOf(
            "dog", "cat", "puppy", "kitten", "pet", "wildlife", "animals", "cute",
            "kutta", "billi", "जानवर"
        ),
        GenreCategory.AUTOMOTIVE to listOf(
            "car", "cars", "supercar", "motorcycle", "engine", "drift", "bmw", "porsche", "automotive",
            "gaadi", "bike", "गाड़ी"
        ),
        GenreCategory.PHOTOGRAPHY to listOf(
            "photography", "camera", "lens", "lightroom", "photoshoot", "portrait", "cinematography",
            "फोटोग्राफी"
        ),
        GenreCategory.NEWS to listOf(
            "news", "breaking", "update", "headline", "report", "journalism",
            "khabar", "samachar", "समाचार", "खबर"
        )
    )

    fun classify(metadata: ReelMetadataSnapshot): List<GenrePrediction> {
        val captionTokens = metadata.caption.orEmpty().lowercase()
        val hashtagTokens = metadata.hashtags.joinToString(" ").lowercase()
        val descTokens = metadata.accessibleDescriptions.joinToString(" ").lowercase()
        val audioTokens = listOfNotNull(metadata.audioTitle, metadata.audioArtist).joinToString(" ").lowercase()

        if (captionTokens.isBlank() && hashtagTokens.isBlank() && descTokens.isBlank() && audioTokens.isBlank()) {
            return listOf(GenrePrediction(GenreCategory.UNKNOWN, 0f))
        }

        val scores = mutableListOf<GenrePrediction>()

        for ((category, keywords) in keywordMap) {
            var weightedHits = 0f
            for (kw in keywords) {
                val pattern = if (kw.any { it.code > 127 }) {
                    Regex(Regex.escape(kw))
                } else {
                    Regex("""\b${Regex.escape(kw)}\b""")
                }
                if (pattern.containsMatchIn(hashtagTokens)) weightedHits += 1.4f
                if (pattern.containsMatchIn(captionTokens)) weightedHits += 1.0f
                if (pattern.containsMatchIn(descTokens)) weightedHits += 0.8f
                if (pattern.containsMatchIn(audioTokens)) weightedHits += 0.6f
            }
            if (weightedHits >= 0.8f) {
                val confidence = (weightedHits / 2.4f).coerceIn(0.30f, 0.96f)
                if (confidence >= MIN_CONFIDENCE_THRESHOLD) {
                    scores.add(GenrePrediction(category, confidence))
                }
            }
        }

        if (scores.isEmpty()) {
            return listOf(GenrePrediction(GenreCategory.UNKNOWN, 0f))
        }

        return scores.sortedByDescending { it.confidence }.take(3)
    }
}
