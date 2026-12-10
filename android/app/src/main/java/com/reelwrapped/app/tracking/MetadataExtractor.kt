package com.reelwrapped.app.tracking

import com.reelwrapped.app.domain.model.ReelMetadataSnapshot

/**
 * Extracts creator username, caption, #hashtags, audio title/artist,
 * accessible content descriptions, and legitimately exposed Reel URLs/IDs.
 *
 * Calibrated against real Instagram (457.0.0.55.73) AccessibilityNodeInfo trees:
 * - Normalizes non-breaking spaces (\u00A0) in clips_author_username
 * - Parses "<Artist> · <Song Title>" audio buttons (which omit the word "audio")
 * - Extracts captions inside clips_caption_component while filtering UFI count labels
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
        "gaana", "naach", "khana", "safar", "desh", "zindagi", "dil", "acha",
        "accha", "aaj", "hum", "humne", "naya", "banaya", "dekho", "bahut", "sab"
    )

    private val uiNoiseExact = setOf(
        "like", "comment", "share", "repost", "remix", "more", "follow", "following",
        "reels", "home", "search", "profile", "send", "save", "saved", "audio",
        "see more", "see less", "search and explore", "message"
    )

    private val ufiCountPrefixes = listOf(
        "like number is ",
        "comment number is ",
        "reposted ",
        "reshare number is ",
        "save number is ",
        "reel by ",
        "profile picture of ",
        "follow ",
        "double tap to play or pause"
    )

    private fun normalize(raw: String?): String =
        raw?.replace('\u00A0', ' ')?.trim().orEmpty()

    private fun isUiNoise(text: String): Boolean {
        val lower = text.lowercase()
        if (lower in uiNoiseExact) return true
        if (ufiCountPrefixes.any { lower.startsWith(it) || lower.contains(it) }) return true
        return false
    }

    fun extract(root: AccessibilityNodeSnapshot?): ReelMetadataSnapshot {
        if (root == null) return ReelMetadataSnapshot()
        val nodes = root.flatten().filter { it.isVisibleToUser }.toList().ifEmpty {
            root.flatten().toList()
        }

        var creator: String? = null
        var caption: String? = null
        val hashtags = linkedSetOf<String>()
        var audioTitle: String? = null
        var audioArtist: String? = null
        var isOriginalAudio = false
        val descriptions = linkedSetOf<String>()
        var officialReelId: String? = null
        var officialReelUrl: String? = null

        // 1. Direct ID-based creator lookup (observed: clips_author_username)
        for (node in nodes) {
            if (node.viewIdResourceName == "com.instagram.android:id/clips_author_username") {
                val cand = normalize(node.text).ifBlank { normalize(node.contentDescription) }
                val m = usernameRegex.find(cand)
                if (m != null) {
                    creator = m.groupValues[1].lowercase()
                    break
                }
            }
        }

        // 2. Direct ID-based caption lookup (observed: clips_caption_component subtree)
        val captionRoot = nodes.firstOrNull {
            it.viewIdResourceName == "com.instagram.android:id/clips_caption_component"
        }
        if (captionRoot != null) {
            val captionParts = captionRoot.flatten()
                .mapNotNull { n ->
                    val t = normalize(n.text).ifBlank { normalize(n.contentDescription) }
                    t.takeIf { it.isNotBlank() && !isUiNoise(it) }
                }
                .distinct()
                .toList()
            if (captionParts.isNotEmpty()) {
                caption = captionParts.joinToString(" ").take(320)
                hashtagRegex.findAll(caption).forEach { m ->
                    hashtags.add("#${m.groupValues[1].lowercase()}")
                }
            }
        }

        // 3. Walk all nodes for fallback creator, audio, hashtags, descriptions, and Reel URLs
        for (i in nodes.indices) {
            val node = nodes[i]
            val text = normalize(node.text)
            val desc = normalize(node.contentDescription)
            val id = node.viewIdResourceName.orEmpty()

            if (officialReelId == null) {
                val urlMatch = reelUrlRegex.find(text) ?: reelUrlRegex.find(desc)
                if (urlMatch != null) {
                    officialReelUrl = urlMatch.value
                    officialReelId = urlMatch.groupValues[1]
                }
            }

            // Fallback creator detection (never from caption @mentions)
            if (creator == null && !id.contains("caption")) {
                if (text.startsWith("@") && text.length in 3..32 && !text.contains(" ")) {
                    creator = usernameRegex.find(text)?.groupValues?.get(1)?.lowercase()
                } else {
                    val descCreator = reelByRegex.find(desc)?.groupValues?.get(1)
                    if (descCreator != null) {
                        creator = descCreator.lowercase()
                    } else if (
                        text.length in 2..30 &&
                        !text.contains(" ") &&
                        !isUiNoise(text) &&
                        usernameRegex.matches(text) &&
                        i + 1 < nodes.size &&
                        normalize(nodes[i + 1].text).lowercase() in setOf("follow", "following")
                    ) {
                        creator = text.lowercase()
                    }
                }
            }

            // Audio detection:
            // Pattern A: "Artist · Song Title" (observed in Instagram 457.x Button contentDescription)
            if (audioTitle == null && desc.contains(" · ") && !isUiNoise(desc)) {
                val parts = desc.split(" · ", limit = 2)
                if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                    audioArtist = parts[0].trim().take(80)
                    audioTitle = parts[1].trim().take(80)
                }
            }
            // Pattern B: "Original audio" or explicit "Audio" label
            if (audioTitle == null) {
                val audioSource = when {
                    desc.contains("original audio", ignoreCase = true) -> desc
                    text.contains("original audio", ignoreCase = true) -> text
                    desc.contains("audio", ignoreCase = true) && desc.length > 6 && !isUiNoise(desc) -> desc
                    else -> null
                }
                if (audioSource != null) {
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
            }

            if (desc.length >= 6 && !isUiNoise(desc)) {
                descriptions.add(desc.take(180))
            }

            if (text.isNotBlank() && !isUiNoise(text)) {
                hashtagRegex.findAll(text).forEach { m ->
                    hashtags.add("#${m.groupValues[1].lowercase()}")
                }
                if (caption == null &&
                    text.length >= 12 &&
                    !text.startsWith("@") &&
                    !text.equals(creator, ignoreCase = true)
                ) {
                    caption = text.take(320)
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

    /**
     * Delegates active account identification to ActiveInstagramAccountResolver.
     */
    fun extractActiveAccountSignal(
        screen: InstagramScreen,
        root: AccessibilityNodeSnapshot?,
        clickedLabel: String? = null
    ): AccountResolutionResult {
        return ActiveInstagramAccountResolver.resolve(screen, root, clickedLabel)
    }
}
