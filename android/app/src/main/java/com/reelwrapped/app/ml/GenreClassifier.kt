package com.reelwrapped.app.ml

import com.reelwrapped.app.domain.model.ClassificationResult
import com.reelwrapped.app.domain.model.ClassificationSource
import com.reelwrapped.app.domain.model.GenreCategory
import com.reelwrapped.app.domain.model.GenrePrediction
import com.reelwrapped.app.domain.model.ReelMetadataSnapshot
import com.reelwrapped.app.tracking.MetadataExtractor

/**
 * 5-Layer Hybrid On-Device Multilingual Reel Classifier (v2.0-hybrid).
 *
 * Layers:
 * A — Metadata Normalization & generic-tag filtering (TextNormalizer)
 * B — Weighted Strong vs Weak Domain Signals (English, Hindi Devanagari, Hinglish)
 * C — On-Device Semantic Concept + Char-4gram Cosine Scoring (SemanticTextClassifier)
 * D — Optional Bounded Local Creator History Bias (never overrides strong current text)
 * E — Calibrated Confidence & Honest Unknown Handling
 *
 * Strictly metadata-only: never claims visual video or audio waveform recognition.
 */
object GenreClassifier {

    const val CLASSIFIER_VERSION = "2.0-hybrid"
    private const val MIN_COMBINED_ACCEPT_SCORE = 0.72f
    private const val MIN_SEMANTIC_SOLO_SCORE = 0.21f
    private const val CREATOR_HISTORY_MIN_OBSERVATIONS = 4
    private const val CREATOR_HISTORY_MIN_DOMINANCE = 0.55f

    private data class KeywordRule(
        val term: String,
        val weight: Float,
        val isDevanagari: Boolean = term.any { it.code > 127 }
    )

    private fun s(vararg terms: String): List<KeywordRule> = terms.map { KeywordRule(it, 1.55f) }
    private fun w(vararg terms: String): List<KeywordRule> = terms.map { KeywordRule(it, 0.45f) }

    private val weightedLexicon: Map<GenreCategory, List<KeywordRule>> = mapOf(
        GenreCategory.COMEDY to s(
            "comedy", "funny", "skit", "joke", "jokes", "standup", "parody", "prank",
            "humour", "humor", "spoof", "satire", "improv", "emoji_laugh", "kamedi", "mazak",
            "hasna", "mazaak", "chutkula", "hasi", "कॉमेडी", "हंसी", "मजाक", "चुटकुला", "हंसीमजाक"
        ) + w("laugh", "relatable", "mom", "dad", "barber", "bhai", "friend", "gharwale", "bhaiya"),

        GenreCategory.MEMES to s(
            "meme", "memes", "shitpost", "dank", "moyemoye", "bakchodi", "memepage",
            "workmemes", "desimemes", "collegememes", "relatablememes", "मीम", "मीम्स"
        ) + w("pov", "literally", "salary", "traffic", "relatable", "template"),

        GenreCategory.FITNESS to s(
            "workout", "gym", "fitness", "hypertrophy", "squat", "squats", "deadlift",
            "calisthenics", "bodybuilding", "biceps", "bicep", "powerlifting", "strengthtraining",
            "barbell", "dumbbell", "pullups", "pushups", "plank", "cardio", "protein", "whey",
            "yoga", "kasrat", "vyayam", "जिम", "वर्कआउट", "फिटनेस", "कसरत", "व्यायाम", "योग",
            "legday", "fatloss", "gymlife"
        ) + w("leg", "chest", "back", "shoulder", "abs", "mobility", "diet", "steps", "reps"),

        GenreCategory.SPORTS to s(
            "olympics", "badminton", "nba", "basketball", "ufc", "mma", "f1", "formula",
            "tennis", "kabaddi", "javelin", "marathon", "swimming", "hockey", "archery",
            "championship", "athlete", "athletics", "खेल", "ओलंपिक", "कबड्डी", "हॉकी", "खिलाड़ी"
        ) + w("match", "tournament", "highlights", "khel", "court", "race", "finish"),

        GenreCategory.FOOTBALL to s(
            "football", "soccer", "messi", "ronaldo", "fifa", "ucl", "laliga", "barcelona",
            "goalkeeper", "nutmeg", "freekick", "tiki", "फुटबॉल", "फीफा"
        ) + w("goal", "header", "penalty", "turf", "striker", "league", "kick"),

        GenreCategory.CRICKET to s(
            "cricket", "ipl", "virat", "kohli", "dhoni", "bumrah", "rohit", "bcci",
            "wicket", "yorker", "sixer", "googly", "powerplay", "क्रिकेट", "छक्का", "विकेट", "आईपीएल"
        ) + w("bowling", "batting", "stumps", "century", "catch", "match"),

        GenreCategory.GAMING to s(
            "gaming", "gamer", "gameplay", "valorant", "minecraft", "fortnite", "gta",
            "ps5", "xbox", "esports", "bgmi", "eldenring", "cs2", "speedrun", "playstation",
            "गेमिंग", "गेमर", "गेमप्ले", "ईस्पोर्ट्स", "बीजीएमआई"
        ) + w("fps", "clutch", "squad", "controller", "stream", "rank"),

        GenreCategory.TECHNOLOGY to s(
            "tech", "gadget", "gadgets", "smartphone", "smartphones", "iphone", "android",
            "laptop", "macbook", "snapdragon", "hardware", "unboxing", "cybersecurity",
            "earbuds", "ssd", "oled", "cloudflare", "टेक", "तकनीक", "गैजेट्स", "टेक्नोलॉजी"
        ) + w("camera", "battery", "review", "setup", "wireless", "5g", "usb"),

        GenreCategory.ARTIFICIAL_INTELLIGENCE to s(
            "ai", "llm", "llms", "chatgpt", "gemini", "claude", "neural", "transformer",
            "quantization", "quantized", "pytorch", "stablediffusion", "ollama", "lora",
            "embeddings", "rag", "prompt", "machine learning", "deep learning", "artificial intelligence",
            "एआई", "चैटजीपीटी", "मशीन लर्निंग", "आर्टिफिशियलइंटेलिजेंस"
        ) + w("agent", "diffusion", "weights", "benchmark", "vector"),

        GenreCategory.PROGRAMMING to s(
            "programming", "coding", "developer", "kotlin", "coroutines", "stateflow",
            "python", "javascript", "typescript", "react", "reactjs", "nextjs", "rust",
            "fastapi", "dsa", "leetcode", "git", "sql", "docker", "kubernetes", "regex",
            "jetpackcompose", "database", "प्रोग्रामिंग", "कोडिंग", "पायथन", "जावास्क्रिप्ट"
        ) + w("frontend", "backend", "api", "hooks", "debug", "compiler", "software"),

        GenreCategory.EDUCATION to s(
            "education", "science", "physics", "chemistry", "biology", "geography",
            "calculus", "trigonometry", "quantum", "upsc", "jee", "ielts", "syllabus",
            "padhai", "seekho", "gyan", "शिक्षा", "पढ़ाई", "ज्ञान", "सीखो", "विज्ञान", "गणित", "इतिहास"
        ) + w("study", "exam", "history", "math", "learn", "explained", "facts", "tutorial"),

        GenreCategory.BUSINESS to s(
            "startup", "entrepreneur", "business", "saas", "founder", "founders",
            "ecommerce", "b2b", "d2c", "branding", "marketing", "franchise", "roas",
            "vyapar", "dukaan", "बिजनेस", "व्यापार", "स्टार्टअप", "उद्यमिता", "मार्केटिंग"
        ) + w("margin", "client", "agency", "retention", "revenue", "gst"),

        GenreCategory.FINANCE to s(
            "finance", "investing", "stocks", "crypto", "bitcoin", "dividend", "etf",
            "sip", "nifty", "mutual", "reits", "emi", "tax", "paisa", "nivesh",
            "निवेश", "पैसा", "बचत", "फाइनेंस", "शेयर बाजार", "म्यूचुअल फंड"
        ) + w("budget", "saving", "wealth", "trading", "credit", "insurance", "loan"),

        GenreCategory.TRAVEL to s(
            "travel", "itinerary", "vacation", "wanderlust", "passport", "visa",
            "backpacking", "trek", "trekking", "gokarna", "spiti", "kyoto", "manali", "ladakh", "rishikesh", "udaipur",
            "safar", "ghumna", "pahad", "यात्रा", "सफर", "घूमना", "पर्यटन"
        ) + w("trip", "flight", "hotel", "beach", "mountains", "highway", "lake"),

        GenreCategory.FOOD to s(
            "recipe", "cooking", "food", "foodie", "chef", "baking", "bake", "pasta",
            "dessert", "pizza", "sourdough", "biryani", "dosa", "paneer", "espresso",
            "chai", "maggi", "kimchi", "khana", "rasoi", "tiffin", "nashta", "momos",
            "खाना", "रेसिपी", "चाय", "बिरयानी", "रसोई", "मिठाई"
        ) + w("coffee", "cafe", "cheese", "garlic", "cake", "dish", "brunch"),

        GenreCategory.FASHION to s(
            "fashion", "outfit", "outfits", "ootd", "wardrobe", "fitcheck", "streetwear",
            "sneakers", "kurta", "saree", "lehenga", "overcoat", "blazer", "tailored",
            "thrift", "thrifting", "kapde", "फैशन", "साड़ी", "कपड़े", "स्टाइल"
        ) + w("style", "denim", "jacket", "trousers", "shoes", "boots", "linen"),

        GenreCategory.LIFESTYLE to s(
            "lifestyle", "skincare", "serum", "niacinamide", "sunscreen", "spf",
            "acne", "pigmentation", "grooming", "vlog", "minimalist", "aesthetic",
            "zindagi", "जिंदगी", "लाइफस्टाइल", "स्किनकेयर", "दिनचर्या"
        ) + w("routine", "morning", "apartment", "bedroom", "calm", "mindful", "sleep"),

        GenreCategory.MUSIC to s(
            "music", "song", "singer", "guitar", "piano", "cello", "ableton", "beats",
            "remix", "concert", "lyrics", "spotify", "unplugged", "acapella", "flute",
            "tabla", "gaana", "sangeet", "गाना", "संगीत", "गायक", "गीत", "गिटार", "तबला"
        ) + w("cover", "bollywood", "harmonies", "melody", "drums", "indie"),

        GenreCategory.DANCE to s(
            "dance", "choreography", "choreographed", "dancer", "hiphop", "ballet",
            "bhangra", "salsa", "kathak", "garba", "moonwalk", "naach", "डांस", "नाच", "नृत्य", "कथक", "भरतनाट्यम"
        ) + w("bboy", "sangeet", "steps", "crew", "rehearsal"),

        GenreCategory.MOVIES to s(
            "movie", "movies", "film", "cinema", "trailer", "netflix", "anime", "ghibli",
            "director", "imax", "boxoffice", "screenplay", "फिल्म", "सिनेमा", "अभिनेता", "ट्रेलर"
        ) + w("scene", "series", "actor", "thriller", "climax", "theatre", "episode"),

        GenreCategory.MOTIVATION to s(
            "motivation", "mindset", "discipline", "grind", "hustle", "procrastination",
            "resilience", "mehnat", "lakshya", "प्रेरणा", "मेहनत", "लक्ष्य", "मोटिवेशन"
        ) + w("inspire", "success", "quotes", "habits", "consistency", "focus"),

        GenreCategory.ANIMALS to s(
            "dog", "dogs", "cat", "cats", "puppy", "kitten", "kittens", "pet", "pets",
            "wildlife", "animals", "retriever", "labrador", "parrot", "whale", "leopard",
            "kutta", "billi", "जानवर", "पालतू", "कुत्ता", "बिल्ली", "पिल्ला", "वन्यजीव"
        ) + w("safari", "rescue", "elephant", "peacock", "bird"),

        GenreCategory.AUTOMOTIVE to s(
            "car", "cars", "supercar", "motorcycle", "engine", "drift", "bmw", "porsche",
            "automotive", "rotary", "himalayan", "exhaust", "gaadi", "bike",
            "गाड़ी", "बाइक", "कार", "मोटरसाइकिल", "स्कूटर", "ऑटोमोबाइल"
        ) + w("mileage", "suspension", "ev", "manual", "turbo", "tunnel"),

        GenreCategory.PHOTOGRAPHY to s(
            "photography", "camera", "lens", "lightroom", "photoshoot", "portrait",
            "cinematography", "bokeh", "anamorphic", "mirrorless", "dslr",
            "फोटोग्राफी", "कैमरा", "फोटोशूट"
        ) + w("shutter", "exposure", "preset", "raw", "aperture", "lighting"),

        GenreCategory.NEWS to s(
            "news", "breaking", "headline", "headlines", "journalism", "isro", "rbi",
            "parliament", "khabar", "samachar", "समाचार", "खबर", "सुर्खियां", "विधेयक"
        ) + w("report", "update", "policy", "bulletin", "alert", "announcement"),

        GenreCategory.OTHER to s(
            "pottery", "ceramics", "ceramic", "origami", "gardening", "bonsai",
            "crochet", "knitting", "woodworking", "carpentry", "calligraphy",
            "terrarium", "embroidery", "chess", "horology", "oilpainting",
            "हस्तशिल्प", "बागवानी", "कला"
        ) + w("handmade", "diy", "resin", "craft", "canvas")
    )

    private data class CompiledRule(
        val regex: Regex,
        val weight: Float,
        val label: String
    )

    private val compiledWeightedMap: Map<GenreCategory, List<CompiledRule>> by lazy {
        weightedLexicon.mapValues { (_, rules) ->
            rules.map { rule ->
                val regex = if (rule.isDevanagari || rule.term.contains("_")) {
                    Regex(Regex.escape(rule.term))
                } else {
                    Regex("""\b${Regex.escape(rule.term)}\b""")
                }
                CompiledRule(regex, rule.weight, rule.term)
            }
        }
    }

    /**
     * Backward-compatible entry point returning sorted top-3 GenrePrediction list.
     */
    fun classify(
        metadata: ReelMetadataSnapshot,
        creatorCategoryHistory: Map<GenreCategory, Int> = emptyMap()
    ): List<GenrePrediction> {
        return classifyDetailed(metadata, creatorCategoryHistory).predictions
    }

    /**
     * Full 5-layer hybrid classification returning calibrated confidence, provenance, and coverage.
     */
    fun classifyDetailed(
        metadata: ReelMetadataSnapshot,
        creatorCategoryHistory: Map<GenreCategory, Int> = emptyMap()
    ): ClassificationResult {
        val coverage = if (metadata.metadataCoverage > 0f) {
            metadata.metadataCoverage
        } else {
            MetadataExtractor.computeCoverage(metadata)
        }

        val norm = TextNormalizer.normalizeSnapshot(
            caption = metadata.caption,
            hashtags = metadata.hashtags,
            rawHashtags = metadata.rawHashtags,
            audioTitle = metadata.audioTitle,
            audioArtist = metadata.audioArtist,
            descriptions = metadata.accessibleDescriptions
        )
        val creatorText = metadata.creatorUsername
            ?.replace('_', ' ')
            ?.replace('.', ' ')
            ?.let { TextNormalizer.tokenizeCleanText(it).joinToString(" ") }
            .orEmpty()

        val keywordScores = scoreKeywords(norm, creatorText)
        // Background audio titles alone should not drive semantic MUSIC bias
        val semanticInputText = listOf(norm.normalizedCaptionText, norm.normalizedHashtagText)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { norm.combinedCleanText }
        val semanticScores = SemanticTextClassifier.score(semanticInputText)

        val combinedScores = mutableMapOf<GenreCategory, Float>()
        val matchedSignals = mutableMapOf<GenreCategory, MutableList<String>>()

        for (cat in GenreCategory.entries) {
            if (cat == GenreCategory.UNKNOWN) continue
            val kw = keywordScores[cat]?.score ?: 0f
            val semRaw = semanticScores[cat] ?: 0f
            // Guard: never let background trending audio classify an unrelated Reel as MUSIC
            val sem = if (cat == GenreCategory.MUSIC && kw == 0f && norm.normalizedCaptionText.isBlank() && norm.normalizedHashtagText.isBlank()) {
                0f
            } else semRaw
            val semanticBoost = if (sem >= MIN_SEMANTIC_SOLO_SCORE || kw > 0f) sem * 3.4f else 0f
            val total = kw + semanticBoost
            if (total > 0f) {
                combinedScores[cat] = total
                val list = matchedSignals.getOrPut(cat) { mutableListOf() }
                keywordScores[cat]?.terms?.let { list.addAll(it) }
                if (semanticBoost > 0f) list.add("semantic:${"%.2f".format(sem)}")
            }
        }

        // Disambiguation & negative context guards
        val rawLower = norm.combinedCleanText
        val hasHumorIntent = (combinedScores[GenreCategory.COMEDY] ?: 0f) >= 0.9f ||
            (combinedScores[GenreCategory.MEMES] ?: 0f) >= 0.9f ||
            rawLower.contains("emoji_laugh") ||
            rawLower.contains("prank") ||
            rawLower.contains("skit") ||
            rawLower.contains("parody") ||
            rawLower.contains("funny")

        // Trap 1: Flirting / figurative metaphors must not trigger Animals
        val hasFlirtCue = rawLower.contains("flirt") || rawLower.contains("crush") ||
            rawLower.contains("rizz") || rawLower.contains("butterflies") ||
            rawLower.contains("catwalk") || rawLower.contains("puppy eyes") ||
            rawLower.contains("like a fox") || rawLower.contains("youre a beast") ||
            rawLower.contains("you are a beast")
        val hasLiteralPetAnchor = rawLower.contains("pet") || rawLower.contains("wildlife") ||
            rawLower.contains("retriever") || rawLower.contains("labrador") ||
            rawLower.contains("adopt") || rawLower.contains("rescue")
        if (hasFlirtCue && !hasLiteralPetAnchor) {
            combinedScores[GenreCategory.ANIMALS]?.let { combinedScores[GenreCategory.ANIMALS] = it * 0.15f }
        }

        // Trap 2: Comedy with a gym reference must stay Comedy rather than auto-becoming Fitness
        val hasStructuredWorkoutCue = rawLower.contains("workout") || rawLower.contains("hypertrophy") ||
            rawLower.contains("squat") || rawLower.contains("deadlift") || rawLower.contains("pushups") ||
            rawLower.contains("pullups") || rawLower.contains("barbell") || rawLower.contains("dumbbell") ||
            rawLower.contains("protein") || rawLower.contains("calisthenics")
        if (hasHumorIntent && !hasStructuredWorkoutCue) {
            combinedScores[GenreCategory.FITNESS]?.let { combinedScores[GenreCategory.FITNESS] = it * 0.35f }
        }

        // Trap 3: AI-generated comedy / funny AI parody must stay Comedy/Memes unless genuine ML/technical cues exist
        val hasTechnicalAiCue = rawLower.contains("llm") || rawLower.contains("neural") ||
            rawLower.contains("transformer") || rawLower.contains("pytorch") || rawLower.contains("rag") ||
            rawLower.contains("embeddings") || rawLower.contains("quantization") || rawLower.contains("benchmark") ||
            rawLower.contains("machine learning") || rawLower.contains("deep learning") ||
            rawLower.contains("ollama") || rawLower.contains("lora")
        if (hasHumorIntent && !hasTechnicalAiCue) {
            combinedScores[GenreCategory.ARTIFICIAL_INTELLIGENCE]?.let {
                combinedScores[GenreCategory.ARTIFICIAL_INTELLIGENCE] = it * 0.25f
            }
        }

        val progScore = combinedScores[GenreCategory.PROGRAMMING] ?: 0f
        val aiScore = combinedScores[GenreCategory.ARTIFICIAL_INTELLIGENCE] ?: 0f
        if (progScore >= 1.5f || aiScore >= 1.5f) {
            combinedScores[GenreCategory.EDUCATION]?.let { edu ->
                combinedScores[GenreCategory.EDUCATION] = (edu * 0.45f)
            }
        }
        val bestDirectCat = combinedScores.maxByOrNull { it.value }
        val strongestDirectScore = bestDirectCat?.value ?: 0f

        // Layer D: Safe Local Creator Category History (only when current evidence is sparse/weak)
        var usedCreatorHistory = false
        if (strongestDirectScore < MIN_COMBINED_ACCEPT_SCORE) {
            val historyAssist = evaluateSafeCreatorHistory(creatorCategoryHistory)
            if (historyAssist != null) {
                val (histCat, histWeight) = historyAssist
                combinedScores[histCat] = (combinedScores[histCat] ?: 0f) + histWeight
                matchedSignals.getOrPut(histCat) { mutableListOf() }.add("creator_history")
                usedCreatorHistory = true
            }
        }

        val accepted = combinedScores.entries
            .filter { (cat, sc) ->
                val sem = semanticScores[cat] ?: 0f
                val kw = keywordScores[cat]?.score ?: 0f
                sc >= MIN_COMBINED_ACCEPT_SCORE ||
                    (sem >= MIN_SEMANTIC_SOLO_SCORE && sc >= 0.65f) ||
                    (usedCreatorHistory && kw == 0f && sc >= 0.55f)
            }
            .sortedByDescending { it.value }
            .take(3)

        if (accepted.isEmpty()) {
            val unknownReason = if (norm.hasOnlyGenericTags || norm.combinedCleanText.isBlank()) {
                "Insufficient or generic viral metadata"
            } else {
                "Ambiguous text below threshold"
            }
            return ClassificationResult(
                predictions = listOf(GenrePrediction(GenreCategory.UNKNOWN, 0f, unknownReason)),
                primaryCategory = GenreCategory.UNKNOWN,
                secondaryCategories = emptyList(),
                confidence = 0f,
                evidenceType = "insufficient_metadata",
                metadataCoverage = coverage,
                classifierVersion = CLASSIFIER_VERSION,
                source = ClassificationSource.INSUFFICIENT_METADATA,
                matchedSignals = emptyList()
            )
        }

        val predictions = accepted.map { (cat, rawScore) ->
            val maxCap = if (usedCreatorHistory && (keywordScores[cat]?.score ?: 0f) < 0.5f) 0.58f else 0.96f
            // Smooth calibrated mapping
            val cal = (rawScore / (rawScore + 1.45f) * 1.15f).coerceIn(0.32f, maxCap)
            val sigList = matchedSignals[cat].orEmpty().distinct().take(5)
            GenrePrediction(cat, cal, sigList.joinToString(", "))
        }

        val primary = predictions.first()
        val secondaries = predictions.drop(1).map { it.category }
        val source = if (usedCreatorHistory) {
            ClassificationSource.HYBRID_WITH_CREATOR_HISTORY
        } else {
            ClassificationSource.KEYWORD_AND_SEMANTIC
        }
        val evType = when {
            usedCreatorHistory -> "creator_history_assist"
            keywordScores.containsKey(primary.category) && (semanticScores[primary.category] ?: 0f) > 0f -> "keyword+semantic"
            keywordScores.containsKey(primary.category) -> "weighted_keywords"
            else -> "semantic_concepts"
        }

        return ClassificationResult(
            predictions = predictions,
            primaryCategory = primary.category,
            secondaryCategories = secondaries,
            confidence = primary.confidence,
            evidenceType = evType,
            metadataCoverage = coverage,
            classifierVersion = CLASSIFIER_VERSION,
            source = source,
            matchedSignals = matchedSignals[primary.category].orEmpty().distinct().take(6)
        )
    }

    /**
     * Layer D safety check:
     * Only assists when creator has >= 4 reliable prior observations and >= 55% dominance.
     */
    private fun evaluateSafeCreatorHistory(
        history: Map<GenreCategory, Int>
    ): Pair<GenreCategory, Float>? {
        val valid = history.filterKeys { it != GenreCategory.UNKNOWN && it != GenreCategory.OTHER }
        val total = valid.values.sum()
        if (total < CREATOR_HISTORY_MIN_OBSERVATIONS) return null
        val top = valid.maxByOrNull { it.value } ?: return null
        val dominance = top.value.toFloat() / total.toFloat()
        if (dominance < CREATOR_HISTORY_MIN_DOMINANCE) return null
        return top.key to 0.78f
    }

    private data class KeywordHit(val score: Float, val terms: List<String>)

    private fun scoreKeywords(
        norm: TextNormalizer.NormalizedMetadata,
        creatorText: String = ""
    ): Map<GenreCategory, KeywordHit> {
        val out = mutableMapOf<GenreCategory, KeywordHit>()
        for ((cat, rules) in compiledWeightedMap) {
            var score = 0f
            val hits = mutableListOf<String>()
            for (rule in rules) {
                var termMatched = false
                if (norm.normalizedHashtagText.isNotEmpty() && rule.regex.containsMatchIn(norm.normalizedHashtagText)) {
                    score += rule.weight * 1.35f
                    termMatched = true
                }
                if (norm.normalizedCaptionText.isNotEmpty() && rule.regex.containsMatchIn(norm.normalizedCaptionText)) {
                    score += rule.weight
                    termMatched = true
                }
                // Background music ticker text must never auto-classify an unrelated Reel as MUSIC
                if (cat != GenreCategory.MUSIC &&
                    norm.normalizedAudioDescText.isNotEmpty() &&
                    rule.regex.containsMatchIn(norm.normalizedAudioDescText)
                ) {
                    score += rule.weight * 0.75f
                    termMatched = true
                }
                if (creatorText.isNotEmpty() && rule.weight >= 1.2f && rule.regex.containsMatchIn(creatorText)) {
                    score += rule.weight * 0.42f
                    termMatched = true
                }
                if (termMatched) hits.add(rule.label)
            }
            if (score > 0f) {
                out[cat] = KeywordHit(score, hits)
            }
        }
        return out
    }

    // --- Evaluation helpers for Layer A+B vs Layer C ablation benchmarking ---

    fun classifyKeywordLayerOnly(metadata: ReelMetadataSnapshot): GenrePrediction {
        val norm = TextNormalizer.normalizeSnapshot(
            caption = metadata.caption,
            hashtags = metadata.hashtags,
            rawHashtags = metadata.rawHashtags,
            audioTitle = metadata.audioTitle,
            audioArtist = metadata.audioArtist,
            descriptions = metadata.accessibleDescriptions
        )
        val kwScores = scoreKeywords(norm).mapValues { it.value.score }.toMutableMap()
        if ((kwScores[GenreCategory.PROGRAMMING] ?: 0f) >= 1.5f || (kwScores[GenreCategory.ARTIFICIAL_INTELLIGENCE] ?: 0f) >= 1.5f) {
            kwScores[GenreCategory.EDUCATION]?.let { kwScores[GenreCategory.EDUCATION] = it * 0.45f }
        }
        val top = kwScores.entries.filter { it.value >= 1.0f }.maxByOrNull { it.value }
            ?: return GenrePrediction(GenreCategory.UNKNOWN, 0f)
        val conf = (top.value / (top.value + 1.45f) * 1.15f).coerceIn(0.32f, 0.96f)
        return GenrePrediction(top.key, conf)
    }

    fun classifySemanticLayerOnly(metadata: ReelMetadataSnapshot): GenrePrediction {
        val norm = TextNormalizer.normalizeSnapshot(
            caption = metadata.caption,
            hashtags = metadata.hashtags,
            rawHashtags = metadata.rawHashtags,
            audioTitle = metadata.audioTitle,
            audioArtist = metadata.audioArtist,
            descriptions = metadata.accessibleDescriptions
        )
        val sem = SemanticTextClassifier.score(norm.combinedCleanText)
        val top = sem.entries.filter { it.value >= 0.16f }.maxByOrNull { it.value }
            ?: return GenrePrediction(GenreCategory.UNKNOWN, 0f)
        val conf = (top.value * 2.2f).coerceIn(0.30f, 0.92f)
        return GenrePrediction(top.key, conf)
    }
}
