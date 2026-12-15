package com.reelwrapped.app.ml

import java.text.Normalizer

/**
 * Layer A: Multilingual Metadata Normalization (English, Hindi Devanagari, Hinglish).
 * - Unicode NFC normalization & punctuation cleanup
 * - Strips generic filler/viral hashtags (#viral, #trending, #explore, #reels, #fyp, etc.)
 * - Splits CamelCase hashtags and common glued domain compound hashtags
 * - Maps common spelling variations to canonical tokens
 */
object TextNormalizer {

    val genericFillerHashtags: Set<String> = setOf(
        "viral", "trending", "trendingnow", "explore", "explorepage", "reels",
        "reelsinstagram", "reelitfeelit", "reelkarofeelkaro", "fyp", "fypage",
        "foryou", "foryoupage", "instagram", "instagood", "instadaily",
        "viralvideos", "viralreels", "viralpost", "mustwatch", "share", "follow",
        "followforfollow", "likeforlike", "love", "daily", "video", "videos",
        "वायरल", "ट्रेंडिंग", "रील्स", "ट्रेंड", "एक्सप्लोर"
    )

    private val spellingCorrections: Map<String, String> = mapOf(
        "wrkout" to "workout",
        "worout" to "workout",
        "workot" to "workout",
        "recpie" to "recipe",
        "recipie" to "recipe",
        "bakeing" to "baking",
        "chocalate" to "chocolate",
        "browine" to "brownie",
        "fashon" to "fashion",
        "wadrobe" to "wardrobe",
        "wadroobe" to "wardrobe",
        "outift" to "outfit",
        "codeing" to "coding",
        "codin" to "coding",
        "programing" to "programming",
        "pyhton" to "python",
        "scritping" to "scripting",
        "tutroial" to "tutorial",
        "cricktet" to "cricket",
        "cricet" to "cricket",
        "bowlling" to "bowling",
        "yorkre" to "yorker",
        "slomo" to "slow motion",
        "funy" to "funny",
        "photograpy" to "photography",
        "fitnes" to "fitness",
        "machinlearning" to "machine learning ai",
        "photoshp" to "photoshop",
        "reells" to "reels",
        "reactjs" to "react coding",
        "nextjs" to "nextjs web coding",
        "androiddev" to "android coding programming",
        "webdev" to "web coding programming",
        "fullstack" to "fullstack coding programming",
        "codinginterview" to "coding programming interview",
        "codinglife" to "coding programming",
        "kotlincompose" to "kotlin compose programming",
        "genai" to "ai artificial intelligence",
        "aitools" to "ai tools",
        "edgeai" to "ai edge",
        "machinelearning" to "machine learning ai",
        "deeplearning" to "deep learning ai",
        "artificialintelligence" to "artificial intelligence ai",
        "openweights" to "open weights ai llm",
        "promptengineering" to "prompt engineering ai",
        "gymworkout" to "gym workout fitness",
        "homeworkout" to "home workout fitness",
        "strengthtraining" to "strength training fitness",
        "desifitness" to "desi fitness workout",
        "fitindia" to "fitness workout",
        "gymtips" to "gym workout tips",
        "gymmotivation" to "gym fitness motivation",
        "streetphotography" to "street photography camera",
        "portraitphotography" to "portrait photography",
        "landscapephotography" to "landscape photography",
        "studiophotography" to "studio photography",
        "camerasettings" to "camera settings photography",
        "cameragear" to "camera gear photography",
        "lightroompreset" to "lightroom preset photography",
        "streetfoodindia" to "street food",
        "streetfood" to "street food",
        "homecooking" to "home cooking recipe food",
        "quickrecipe" to "quick recipe cooking",
        "homechef" to "home chef cooking",
        "indianfood" to "indian food cooking",
        "foodiegram" to "foodie food",
        "biryanilove" to "biryani food",
        "stockmarket" to "stock market finance",
        "stockinvesting" to "stock investing finance",
        "mutualfunds" to "mutual funds investing finance",
        "mutualfund" to "mutual fund investing finance",
        "personalfinance" to "personal finance budget saving",
        "wealthbuilding" to "wealth investing finance",
        "sharemarket" to "share market finance",
        "solotravel" to "solo travel trip",
        "roadtrip" to "road trip travel",
        "budgettravel" to "budget travel trip",
        "travelitinerary" to "travel itinerary",
        "indiantravel" to "india travel",
        "mountainhike" to "mountain hike travel",
        "capsulewardrobe" to "capsule wardrobe fashion",
        "streetwearfit" to "streetwear outfit fashion",
        "mensfashion" to "mens fashion outfit",
        "mensstyle" to "mens style fashion",
        "morningroutine" to "morning routine lifestyle",
        "skincareroutine" to "skincare routine lifestyle",
        "skincaretips" to "skincare tips lifestyle",
        "dayinmylife" to "day in my life vlog lifestyle",
        "slowliving" to "slow living aesthetic lifestyle",
        "sundayreset" to "sunday reset lifestyle",
        "homeliving" to "home living lifestyle",
        "haircare" to "hair care lifestyle",
        "standupcomedy" to "standup comedy",
        "comedyreel" to "comedy reel",
        "memesdaily" to "memes comedy",
        "dankmemes" to "dank memes",
        "relatablememes" to "relatable memes comedy",
        "relatablememe" to "relatable meme comedy",
        "workmemes" to "work memes comedy",
        "memepage" to "meme",
        "memereels" to "meme",
        "memetemplate" to "meme",
        "collegememes" to "college memes",
        "desimemes" to "desi memes comedy",
        "moyemoye" to "moyemoye meme",
        "crickethighlights" to "cricket highlights",
        "cricketreels" to "cricket",
        "cricketindia" to "cricket india",
        "bowlingtips" to "bowling cricket",
        "battingtips" to "batting cricket",
        "testcricket" to "test cricket",
        "championsleague" to "champions league football",
        "premierleague" to "premier league football",
        "soccerskills" to "soccer skills football",
        "footballskills" to "football skills",
        "footballtraining" to "football training",
        "indianfootball" to "indian football",
        "pcgaming" to "pc gaming",
        "fpsgameplay" to "fps gameplay gaming",
        "handheldgaming" to "handheld gaming",
        "techreview" to "tech gadget review",
        "smartphonenews" to "smartphone tech news",
        "gadgetunboxing" to "gadget tech unboxing",
        "desksetup" to "desk tech setup",
        "pcbuild" to "pc hardware tech",
        "smarthome" to "smart home tech",
        "webdevelopment" to "web development programming coding",
        "softwareengineering" to "software engineering programming",
        "startupindia" to "startup business",
        "saasfounder" to "saas founder startup business",
        "marketingstrategy" to "marketing strategy business",
        "digitalmarketing" to "digital marketing business",
        "smallbusiness" to "small business",
        "retailstrategy" to "retail business",
        "gotomarket" to "go to market startup business",
        "acousticcover" to "acoustic cover music guitar",
        "musicproducer" to "music producer",
        "musicproduction" to "music production beats",
        "grwm" to "get ready with me outfit fashion skincare",
        "gymlife" to "gym fitness workout",
        "fitcheck" to "fitcheck outfit fashion",
        "techburner" to "tech gadget review",
        "standupindia" to "standup comedy",
        "indiancomedy" to "indian comedy funny",
        "codewithme" to "coding programming",
        "systemdesign" to "system design programming software",
        "indexfund" to "index fund investing finance",
        "studywithme" to "study education",
        "indiemusic" to "indie music",
        "newmusic" to "new music",
        "dancechoreography" to "dance choreography",
        "hiphopdance" to "hiphop dance",
        "freestyledance" to "freestyle dance",
        "reelsdance" to "dance choreography",
        "folkdance" to "folk dance",
        "shuffledance" to "shuffle dance",
        "dancecrew" to "dance crew",
        "moviereview" to "movie review cinema",
        "filmexplained" to "film movie cinema",
        "filmtwitter" to "film cinema movie",
        "cinemalovers" to "cinema movie film",
        "bollywoodmovie" to "bollywood movie cinema",
        "webseries" to "web series movies",
        "selfdiscipline" to "self discipline motivation",
        "mindsetshift" to "mindset motivation",
        "dailymotivation" to "daily motivation discipline",
        "growthmindset" to "growth mindset motivation",
        "selfimprovement" to "self improvement motivation",
        "goldenretriever" to "golden retriever dog",
        "catvideos" to "cat videos",
        "catlife" to "cat pet",
        "doglover" to "dog pet",
        "petlover" to "pet animal",
        "petrescue" to "pet rescue animal",
        "catsofinstagram" to "cat pet",
        "dogsofinstagram" to "dog pet",
        "adoptdontshop" to "adopt pet dog cat",
        "wildlifephotography" to "wildlife photography animal",
        "supercarspotting" to "supercar automotive car",
        "supercarclub" to "supercar automotive car",
        "motorcycleride" to "motorcycle automotive",
        "motorcyclelife" to "motorcycle bike automotive",
        "cardetailing" to "car detailing automotive",
        "carmaintenance" to "car maintenance automotive",
        "classiccars" to "classic cars automotive",
        "electricvehicle" to "electric vehicle ev car automotive",
        "breakingnews" to "breaking news headline",
        "dailyheadlines" to "daily headlines news",
        "worldnews" to "world news headlines",
        "localnews" to "local news",
        "citynews" to "city news",
        "newsreport" to "news report",
        "newsupdate" to "news update",
        "diycrafts" to "diy crafts handmade",
        "oilpainting" to "oil painting art",
        "papercraft" to "paper craft origami",
        "कॉमेडी" to "कॉमेडी",
        "फिटनेसटिप" to "फिटनेस",
        "क्रिकेटमैच" to "क्रिकेट मैच",
        "फुटबॉलमैच" to "फुटबॉल मैच",
        "वेबडेवलपमेंट" to "वेब डेवलपमेंट प्रोग्रामिंग",
        "शेयरबाजार" to "शेयर बाजार निवेश",
        "ताजाखबर" to "ताजा खबर समाचार",
        "मुख्यसमाचार" to "मुख्य समाचार खबर",
        "फिल्मसमीक्षा" to "फिल्म समीक्षा सिनेमा",
        "वेबसीरीज" to "वेब सीरीज सिनेमा",
        "टेकन्यूज" to "टेक न्यूज तकनीक"
    )

    data class NormalizedMetadata(
        val captionTokens: List<String>,
        val hashtagTokens: List<String>,
        val audioAndDescTokens: List<String>,
        val normalizedCaptionText: String,
        val normalizedHashtagText: String,
        val normalizedAudioDescText: String,
        val combinedCleanText: String,
        val hasOnlyGenericTags: Boolean
    )

    fun normalizeHashtag(rawTag: String): List<String> {
        val stripped = rawTag.trim().removePrefix("#")
        if (stripped.isBlank()) return emptyList()
        val lower = Normalizer.normalize(stripped, Normalizer.Form.NFC).lowercase()
        if (lower in genericFillerHashtags) return emptyList()

        // Split CamelCase BEFORE lowercasing, then expand underscores/compounds
        val camelSplit = stripped.replace(Regex("([a-z0-9])([A-Z])"), "$1 $2")
        val rawPieces = camelSplit.split(Regex("""[_\-\s]+""")).filter { it.isNotBlank() }

        val out = mutableListOf<String>()
        spellingCorrections[lower]?.let { mapped ->
            mapped.split(' ').filter { it.isNotBlank() && it !in genericFillerHashtags }.forEach { out.add(it) }
        }
        for (p in rawPieces) {
            val lp = Normalizer.normalize(p, Normalizer.Form.NFC).lowercase()
            if (lp in genericFillerHashtags) continue
            val mapped = spellingCorrections[lp]
            if (mapped != null) {
                mapped.split(' ').filter { it.isNotBlank() && it !in genericFillerHashtags }.forEach { out.add(it) }
            } else {
                out.add(lp)
            }
        }
        if (lower !in out && out.size > 1 && lower.length <= 28) {
            out.add(lower)
        }
        return out.distinct()
    }

    fun tokenizeCleanText(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val nfc = Normalizer.normalize(raw.replace('\u00A0', ' '), Normalizer.Form.NFC)
        val hasHumorEmoji = nfc.contains("😂") || nfc.contains("🤣")
        // Replace punctuation/symbols while keeping Unicode letters, numbers, spaces, and '#'
        val cleaned = nfc
            .lowercase()
            .replace(Regex("""[^\p{L}\p{M}\p{N}\s#]+"""), " ")
        val parts = cleaned.split(Regex("""\s+""")).filter { it.isNotBlank() }
        val result = mutableListOf<String>()
        for (tok in parts) {
            if (tok.startsWith("#")) {
                result.addAll(normalizeHashtag(tok))
                continue
            }
            if (tok in genericFillerHashtags) continue
            val expanded = spellingCorrections[tok]
            if (expanded != null) {
                expanded.split(' ').filter { it.isNotBlank() && it !in genericFillerHashtags }.forEach { result.add(it) }
            } else {
                result.add(tok)
            }
        }
        if (hasHumorEmoji) {
            result.add("emoji_laugh")
        }
        return result
    }

    fun normalizeSnapshot(
        caption: String?,
        hashtags: List<String>,
        rawHashtags: List<String>,
        audioTitle: String?,
        audioArtist: String?,
        descriptions: List<String>
    ): NormalizedMetadata {
        val capTokens = tokenizeCleanText(caption.orEmpty())
        val allTagInputs = (rawHashtags + hashtags).distinct()
        val tagTokens = allTagInputs.flatMap { normalizeHashtag(it) }.distinct()
        val audioRaw = listOfNotNull(audioTitle, audioArtist).plus(descriptions).joinToString(" ")
        val audTokens = tokenizeCleanText(audioRaw)

        val normCap = capTokens.joinToString(" ")
        val normTag = tagTokens.joinToString(" ")
        val normAud = audTokens.joinToString(" ")
        val combined = listOf(normCap, normTag, normAud).filter { it.isNotBlank() }.joinToString(" ")
        val onlyGeneric = allTagInputs.isNotEmpty() && tagTokens.isEmpty()

        return NormalizedMetadata(
            captionTokens = capTokens,
            hashtagTokens = tagTokens,
            audioAndDescTokens = audTokens,
            normalizedCaptionText = normCap,
            normalizedHashtagText = normTag,
            normalizedAudioDescText = normAud,
            combinedCleanText = combined,
            hasOnlyGenericTags = onlyGeneric
        )
    }
}
