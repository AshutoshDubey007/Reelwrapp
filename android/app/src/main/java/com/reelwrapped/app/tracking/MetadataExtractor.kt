package com.reelwrapped.app.tracking

import com.reelwrapped.app.domain.model.ReelMetadataSnapshot

/**
 * Extracts creator @username (with or without @ prefix), caption, #hashtags,
 * visible audio metadata, accessible content descriptions, and legitimately exposed Reel URLs/IDs.
 */
object MetadataExtractor {

    private val usernameRegex = Regex("""^@?([a-zA-Z0-9._]{2,30})$""")
    private val hashtagRegex = Regex("""#([\p{L}\p{N}_]{2,50})""")
    private val reelUrlRegex = Regex("""https?://(?:www\.)?instagram\.com/(?:reel|reels)/([A-Za-z0-9_-]{5,30})""")
    private val reelByRegex = Regex("""(?:reel by|profile picture of)\s+@?([a-zA-Z0-9._]{2,30})""", RegexOption.IGNORE_CASE)
    private val devanagariRegex = Regex("""[\u0900-\u097F]""")
    private val hinglishMarkers = setOf(
        "bhai", "yaar", "kya", "hai", "nahi", "karo", "kaise", "mera", "tera",
        "wala", "wali", "mast", "bakwas", "pyaar", "dost", "padhai", "paisa",
        "gaana", "naach", "khana", "safar", "desh", "zindagi", "dil", "acha"
    )
    private val uiNoise = setOf(
        "like", "comment", "share", "remix", "more", "follow", "following",
        "reels", "home", "search", "profile", "send", "save", "saved"
    )

    fun extract(root: AccessibilityNodeSnapshot?): ReelMetadataSnapshot {
        if (root == null) return ReelMetadataSnapshot()
        val nodes = root.flatten().toList()

        var creator: String? = null
        var caption: String? = null
        val hashtags = linkedSetOf<String>()
        var audioTitle: String? = null
        var audioArtist: String? = null
        var isOriginalAudio = false
        val descriptions = linkedSetOf<String>()
        var officialReelId: String? = null
        var officialReelUrl: String? = null

        for (i in nodes.indices) {
            val node = nodes[i]
            val text = node.text?.trim().orEmpty()
            val desc = node.contentDescription?.trim().orEmpty()

            if (officialReelId == null) {
                val urlMatch = reelUrlRegex.find(text) ?: reelUrlRegex.find(desc)
                if (urlMatch != null) {
                    officialReelUrl = urlMatch.value
                    officialReelId = urlMatch.groupValues[1]
                }
            }

            // Creator detection: @handle, "Reel by <user>", "Profile picture of <user>", or handle before Follow
            if (creator == null) {
                if (text.startsWith("@") && text.length in 3..32 && !text.contains(" ")) {
                    creator = usernameRegex.find(text)?.groupValues?.get(1)
                } else {
                    val descCreator = reelByRegex.find(desc)?.groupValues?.get(1)
                    if (descCreator != null) {
                        creator = descCreator
                    } else if (
                        text.length in 2..30 &&
                        !text.contains(" ") &&
                        text.lowercase() !in uiNoise &&
                        usernameRegex.matches(text) &&
                        i + 1 < nodes.size &&
                        nodes[i + 1].text?.trim()?.lowercase() in setOf("follow", "following")
                    ) {
                        creator = text
                    }
                }
            }

            // Audio detection
            val audioSource = when {
                desc.contains("original audio", ignoreCase = true) -> desc
                text.contains("original audio", ignoreCase = true) -> text
                desc.contains("audio", ignoreCase = true) && desc.length > 6 -> desc
                else -> null
            }
            if (audioTitle == null && audioSource != null) {
                if (audioSource.contains("original audio", ignoreCase = true)) {
                    isOriginalAudio = true
                    audioTitle = "Original audio"
                    val bySplit = audioSource.split("by", ignoreCase = true, limit = 2)
                    if (bySplit.size == 2) {
                        audioArtist = bySplit[1].trim().take(60)
                    }
                } else {
                    val cleaned = audioSource
                        .replace("Audio:", "", ignoreCase = true)
                        .replace("Audio", "", ignoreCase = true)
                        .trim()
                    val parts = cleaned.split("·", "-", "—", limit = 2)
                    audioTitle = parts[0].trim().take(80).ifBlank { null }
                    if (parts.size == 2) {
                        audioArtist = parts[1].trim().take(60).ifBlank { null }
                    }
                }
            }

            if (desc.length >= 6 && desc.lowercase() !in uiNoise) {
                descriptions.add(desc.take(180))
            }

            if (text.isNotBlank()) {
                hashtagRegex.findAll(text).forEach { m ->
                    hashtags.add("#${m.groupValues[1].lowercase()}")
                }
                val lower = text.lowercase()
                if (caption == null &&
                    text.length >= 12 &&
                    !text.startsWith("@") &&
                    lower !in uiNoise &&
                    !lower.contains("original audio") &&
                    text != creator
                ) {
                    caption = text.take(280)
                }
            }
        }

        val combinedText = listOfNotNull(caption, hashtags.joinToString(" "), descriptions.joinToString(" ")).joinToString(" ")
        val detectedLang = detectLanguage(combinedText)

        return ReelMetadataSnapshot(
            creatorUsername = creator,
            caption = caption,
            hashtags = hashtags.toList(),
            audioTitle = audioTitle,
            audioArtist = audioArtist,
            isOriginalAudio = isOriginalAudio,
            accessibleDescriptions = descriptions.take(8),
            officialReelId = officialReelId,
            officialReelUrl = officialReelUrl,
            detectedLanguage = detectedLang
        )
    }

    fun detectLanguage(text: String): String {
        if (text.isBlank()) return "UNKNOWN"
        val hasDevanagari = devanagariRegex.containsMatchIn(text)
        val tokens = text.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotBlank() }
        val hasHinglish = tokens.any { it in hinglishMarkers }
        val hasLatin = tokens.any { it.any { c -> c in 'a'..'z' } }
        return when {
            hasDevanagari && hasLatin -> "HI_EN_MIXED"
            hasDevanagari -> "HI"
            hasHinglish -> "HINGLISH"
            hasLatin -> "EN"
            else -> "UNKNOWN"
        }
    }
}
