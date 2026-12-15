package com.reelwrapped.app.tracking

import com.reelwrapped.app.domain.model.ReelMetadataSnapshot
import java.text.Normalizer

/**
 * Extracts creator username, caption, #hashtags, audio title/artist,
 * accessible content descriptions, and legitimately exposed Reel URLs/IDs.
 *
 * Calibrated against real Instagram AccessibilityNodeInfo trees:
 * - Normalizes Unicode NFC, NBSP (\u00A0), and zero-width characters
 * - Handles truncated "... more" / "See more" captions cleanly
 * - Preserves hashtags in lowercase plus rawHashtags for CamelCase splitting
 * - Computes honest metadataCoverage score [0f..1f] without blocking counting
 */
object MetadataExtractor {

    private val usernameRegex = Regex("""^@?([a-zA-Z0-9._]{2,30})$""")
    private val hashtagRegex = Regex("""#([\p{L}\p{M}\p{N}_]{2,50})""")
    private val reelUrlRegex = Regex("""https?://(?:www\.)?instagram\.com/(?:reel|reels)/([A-Za-z0-9_-]{5,30})""")
    private val reelByRegex = Regex("""(?:reel by|profile picture of)\s+@?([a-zA-Z0-9._]{2,30})""", RegexOption.IGNORE_CASE)
    private val devanagariRegex = Regex("""[\u0900-\u097F]""")
    private val trailingMoreRegex = Regex("""(?:\.\.\.|…)?\s*(?:see more|more)$""", RegexOption.IGNORE_CASE)
    private val timeTokenRegex = Regex("""^\d+[smhdw]$""", RegexOption.IGNORE_CASE)
    private val commentSubtreeKeywords = listOf(
        "comment_composer", "comment_list", "comment_row", "comments_sheet",
        "comment_sheet", "comment_thread", "comment_header", "comment_sort",
        "layout_comment", "row_comment", "comment_emoji", "comment_action",
        "comment_input"
    )
    private val ctaNoiseLabels = setOf(
        "shop now", "learn more", "install now", "download", "sign up",
        "contact us", "buy now", "book now", "apply now", "get quote",
        "order now", "get offer", "visit instagram profile"
    )

    private val hinglishMarkers = setOf(
        "bhai", "yaar", "kya", "hai", "hain", "nahi", "karo", "kaise", "mera", "meri", "mere", "tera",
        "wala", "wali", "mast", "bakwas", "pyaar", "dost", "padhai", "paisa", "nivesh",
        "gaana", "naach", "khana", "safar", "desh", "zindagi", "dil", "acha", "accha",
        "aaj", "kal", "hum", "humne", "naya", "nayi", "naye", "banaya", "banayi", "dekho",
        "bahut", "sab", "subah", "raat", "ghar", "mein", "pe", "ke", "ki", "ka", "aur",
        "saath", "toh", "ye", "woh", "seekho", "sikho", "karna", "kare", "hua", "hogaya",
        "khabar", "samachar", "gaadi", "kutta", "billi", "rasoi", "pahad", "ghumna", "bina"
    )

    private val uiNoiseExact = setOf(
        "like", "comment", "share", "repost", "remix", "more", "follow", "following",
        "reels", "home", "search", "profile", "send", "save", "saved", "audio",
        "see more", "see less", "search and explore", "message", "sponsored",
        "watch again", "view insights", "see translation", "original audio",
        "add a comment", "add a comment..."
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
        "following ",
        "double tap to play",
        "view all ",
        "liked by ",
        "replied to @"
    )

    private fun normalizeText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val clean = raw
            .replace('\u00A0', ' ')
            .replace("\u200B", "")
            .replace("\u200C", "")
            .replace("\uFEFF", "")
            .trim()
        val nfc = Normalizer.normalize(clean, Normalizer.Form.NFC)
        return nfc.replace(Regex("""\s+"""), " ").trim()
    }

    private fun isUiNoise(text: String): Boolean {
        val lower = text.lowercase()
        if (lower in uiNoiseExact) return true
        if (lower in ctaNoiseLabels) return true
        if (timeTokenRegex.matches(lower)) return true
        if (ufiCountPrefixes.any { lower.startsWith(it) || lower.contains(it) }) return true
        return false
    }

    private fun isCommentSubtreeNode(node: AccessibilityNodeSnapshot): Boolean {
        val id = node.viewIdResourceName?.lowercase().orEmpty()
        return commentSubtreeKeywords.any { id.contains(it) }
    }

    private fun flattenNonCommentVisibleNodes(root: AccessibilityNodeSnapshot): List<AccessibilityNodeSnapshot> {
        val out = mutableListOf<AccessibilityNodeSnapshot>()
        fun walk(node: AccessibilityNodeSnapshot) {
            if (isCommentSubtreeNode(node)) return
            if (node.isVisibleToUser) {
                out.add(node)
            }
            for (child in node.children) {
                walk(child)
            }
        }
        walk(root)
        return out
    }

    private fun cleanTruncatedCaption(raw: String): String {
        return raw.replace(trailingMoreRegex, "").trim()
    }

    fun computeCoverage(snapshot: ReelMetadataSnapshot): Float {
        var score = 0f
        if (!snapshot.caption.isNullOrBlank()) score += 0.35f
        if (snapshot.hashtags.isNotEmpty()) score += 0.25f
        if (!snapshot.creatorUsername.isNullOrBlank()) score += 0.20f
        if (!snapshot.audioTitle.isNullOrBlank() || snapshot.accessibleDescriptions.isNotEmpty()) score += 0.20f
        return score.coerceIn(0f, 1f)
    }

    fun extract(root: AccessibilityNodeSnapshot?): ReelMetadataSnapshot {
        if (root == null) return ReelMetadataSnapshot()
        val nodes = flattenNonCommentVisibleNodes(root).ifEmpty {
            root.flatten().filter { !isCommentSubtreeNode(it) }.toList()
        }

        var creator: String? = null
        var caption: String? = null
        val hashtags = linkedSetOf<String>()
        val rawHashtags = linkedSetOf<String>()
        var audioTitle: String? = null
        var audioArtist: String? = null
        var isOriginalAudio = false
        val descriptions = linkedSetOf<String>()
        var officialReelId: String? = null
        var officialReelUrl: String? = null

        // 1. Direct ID-based creator lookup (observed: clips_author_username)
        for (node in nodes) {
            if (node.viewIdResourceName == "com.instagram.android:id/clips_author_username") {
                val cand = normalizeText(node.text).ifBlank { normalizeText(node.contentDescription) }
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
                    val t = normalizeText(n.text).ifBlank { normalizeText(n.contentDescription) }
                    val cleaned = cleanTruncatedCaption(t)
                    cleaned.takeIf { it.isNotBlank() && !isUiNoise(it) }
                }
                .distinct()
                .toList()
            if (captionParts.isNotEmpty()) {
                caption = captionParts.joinToString(" ").take(360)
                hashtagRegex.findAll(caption).forEach { m ->
                    val rawTag = m.groupValues[1]
                    rawHashtags.add("#$rawTag")
                    hashtags.add("#${rawTag.lowercase()}")
                }
            }
        }

        // 3. Walk all visible nodes for fallback creator, audio, hashtags, descriptions, and Reel URLs
        for (i in nodes.indices) {
            val node = nodes[i]
            val text = normalizeText(node.text)
            val desc = normalizeText(node.contentDescription)
            val id = node.viewIdResourceName.orEmpty()

            if (officialReelId == null) {
                val urlMatch = reelUrlRegex.find(text) ?: reelUrlRegex.find(desc)
                if (urlMatch != null) {
                    officialReelUrl = urlMatch.value
                    officialReelId = urlMatch.groupValues[1]
                }
            }

            // Fallback creator detection (never from caption @mentions or comment replies)
            if (creator == null && !id.contains("caption") && !id.contains("comment") && !isUiNoise(text)) {
                if (text.startsWith("@") && text.length in 3..32 && !text.contains(" ")) {
                    creator = usernameRegex.find(text)?.groupValues?.get(1)?.lowercase()
                } else {
                    val descCreator = reelByRegex.find(desc)?.groupValues?.get(1)
                    if (descCreator != null) {
                        creator = descCreator.lowercase()
                    } else if (
                        text.length in 2..30 &&
                        !text.contains(" ") &&
                        usernameRegex.matches(text) &&
                        i + 1 < nodes.size &&
                        normalizeText(nodes[i + 1].text).lowercase() in setOf("follow", "following")
                    ) {
                        creator = text.lowercase()
                    }
                }
            }

            // Audio detection:
            // Pattern A: "Artist · Song Title" (ignore timestamp/noise strings)
            if (audioTitle == null && desc.contains(" · ") && !isUiNoise(desc)) {
                val parts = desc.split(" · ", limit = 2)
                val p0 = parts.getOrNull(0)?.trim().orEmpty()
                val p1 = parts.getOrNull(1)?.trim().orEmpty()
                if (p0.isNotBlank() && p1.isNotBlank() && !timeTokenRegex.matches(p1) && !p1.equals("Follow", ignoreCase = true)) {
                    audioArtist = p0.take(80)
                    audioTitle = p1.take(80)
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
                hashtagRegex.findAll(desc).forEach { m ->
                    val rawTag = m.groupValues[1]
                    rawHashtags.add("#$rawTag")
                    hashtags.add("#${rawTag.lowercase()}")
                }
            }

            if (text.isNotBlank() && !isUiNoise(text)) {
                hashtagRegex.findAll(text).forEach { m ->
                    val rawTag = m.groupValues[1]
                    rawHashtags.add("#$rawTag")
                    hashtags.add("#${rawTag.lowercase()}")
                }
                val cleanedFallback = cleanTruncatedCaption(text)
                if (caption == null &&
                    !id.contains("audio") &&
                    !id.contains("comment") &&
                    cleanedFallback.length >= 12 &&
                    !cleanedFallback.startsWith("@") &&
                    !cleanedFallback.equals(creator, ignoreCase = true) &&
                    !isUiNoise(cleanedFallback)
                ) {
                    caption = cleanedFallback.take(360)
                }
            }
        }

        val combinedText = listOfNotNull(caption, hashtags.joinToString(" "), descriptions.joinToString(" ")).joinToString(" ")
        val detectedLang = detectLanguage(combinedText)

        val preliminary = ReelMetadataSnapshot(
            creatorUsername = creator,
            caption = caption,
            hashtags = hashtags.toList(),
            audioTitle = audioTitle,
            audioArtist = audioArtist,
            isOriginalAudio = isOriginalAudio,
            accessibleDescriptions = descriptions.take(8),
            officialReelId = officialReelId,
            officialReelUrl = officialReelUrl,
            detectedLanguage = detectedLang,
            rawHashtags = rawHashtags.toList()
        )
        return preliminary.copy(metadataCoverage = computeCoverage(preliminary))
    }

    fun detectLanguage(text: String): String {
        if (text.isBlank()) return "UNKNOWN"
        val hasDevanagari = devanagariRegex.containsMatchIn(text)
        val tokens = text.lowercase().split(Regex("""[^\p{L}\p{M}\p{N}]+""")).filter { it.isNotBlank() }
        val hinglishHits = tokens.count { it in hinglishMarkers }
        val hasLatin = tokens.any { it.any { c -> c in 'a'..'z' } }
        return when {
            hasDevanagari && hasLatin -> "HI_EN_MIXED"
            hasDevanagari -> "HI"
            hinglishHits >= 2 || (hinglishHits == 1 && tokens.size <= 14) -> "HINGLISH"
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
