package com.reelwrapped.app.recognition

import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.domain.model.MatchClassification
import com.reelwrapped.app.domain.model.MetadataFingerprint
import com.reelwrapped.app.domain.model.MetadataMatchResult
import com.reelwrapped.app.domain.model.ReelMetadataSnapshot
import java.security.MessageDigest

/**
 * Metadata-based Reel fingerprinting and similarity matching engine.
 * Operates strictly on extracted accessibility metadata (no screen/audio capture).
 *
 * Clearly distinguishes:
 * - EXACT_REEL_ID_MATCH: only when an official Reel ID is legitimately exposed.
 * - PROBABLE_METADATA_MATCH: high similarity across creator, audio, caption & hashtags.
 * - NEWLY_DETECTED: sufficient metadata with no close prior match.
 * - UNIDENTIFIED: insufficient metadata to fingerprint reliably.
 */
object MetadataFingerprintEngine {

    private const val PROBABLE_MATCH_THRESHOLD = 0.72f

    private val stopWords = setOf(
        "the", "and", "for", "with", "this", "that", "from", "you", "your",
        "hai", "kya", "nahi", "mein", "aur", "par", "se", "ko", "ka", "ki", "ke"
    )

    fun buildFingerprint(metadata: ReelMetadataSnapshot): MetadataFingerprint {
        val normCreator = metadata.creatorUsername?.trim()?.lowercase()?.ifBlank { null }
        val normAudio = listOfNotNull(metadata.audioTitle, metadata.audioArtist)
            .joinToString(" ")
            .trim()
            .lowercase()
            .ifBlank { null }

        val rawTokens = buildList {
            metadata.caption?.let { addAll(tokenize(it)) }
            metadata.hashtags.forEach { add(it.lowercase()) }
            metadata.accessibleDescriptions.forEach { addAll(tokenize(it)) }
        }.filter { it.length >= 3 && it !in stopWords }.toSortedSet()

        val hasSignal = !metadata.officialReelId.isNullOrBlank() ||
            normCreator != null ||
            rawTokens.size >= 2 ||
            (normAudio != null && !metadata.isOriginalAudio)

        val canonical = buildString {
            append("id=").append(metadata.officialReelId.orEmpty()).append('|')
            append("c=").append(normCreator.orEmpty()).append('|')
            append("a=").append(normAudio.orEmpty()).append('|')
            append("t=").append(rawTokens.take(16).joinToString(","))
        }

        val sha = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }

        return MetadataFingerprint(
            fingerprintHex = if (hasSignal) sha else "unidentified:${sha.take(8)}",
            normalizedCreator = normCreator,
            normalizedAudio = normAudio,
            tokenSet = rawTokens,
            hasSufficientSignal = hasSignal
        )
    }

    fun matchAgainstHistory(
        candidate: MetadataFingerprint,
        metadata: ReelMetadataSnapshot,
        history: List<RecognizedReelEntity>
    ): MetadataMatchResult {
        // 1. Exact official Reel ID match (only if legitimately exposed)
        if (!metadata.officialReelId.isNullOrBlank()) {
            val exact = history.firstOrNull { it.officialReelId == metadata.officialReelId }
            if (exact != null) {
                return MetadataMatchResult(
                    classification = MatchClassification.EXACT_REEL_ID_MATCH,
                    matchedReelId = exact.id,
                    confidence = 1.0f,
                    similarityScore = 1.0f
                )
            }
        }

        if (!candidate.hasSufficientSignal) {
            return MetadataMatchResult(
                classification = MatchClassification.UNIDENTIFIED,
                matchedReelId = null,
                confidence = 0f,
                similarityScore = 0f
            )
        }

        var bestId: Long? = null
        var bestSim = 0f

        for (existing in history) {
            var score = 0f
            var weightSum = 0f

            if (candidate.normalizedCreator != null && !existing.creatorUsername.isNullOrBlank()) {
                weightSum += 0.35f
                if (candidate.normalizedCreator.equals(existing.creatorUsername, ignoreCase = true)) {
                    score += 0.35f
                }
            }

            if (candidate.normalizedAudio != null && !existing.audioLabel.isNullOrBlank()) {
                weightSum += 0.25f
                val existingAudio = existing.audioLabel.lowercase()
                if (existingAudio == candidate.normalizedAudio ||
                    existingAudio.contains(candidate.normalizedAudio) ||
                    candidate.normalizedAudio.contains(existingAudio)
                ) {
                    score += 0.25f
                }
            }

            val existingTokens = buildSet {
                existing.captionSnippet?.let { addAll(tokenize(it)) }
                existing.hashtagsCsv.split(",").filter { it.isNotBlank() }.forEach { add(it.lowercase()) }
            }.filter { it.length >= 3 && it !in stopWords }.toSet()

            if (candidate.tokenSet.isNotEmpty() && existingTokens.isNotEmpty()) {
                weightSum += 0.40f
                val intersection = candidate.tokenSet.intersect(existingTokens).size
                val union = candidate.tokenSet.union(existingTokens).size
                val jaccard = if (union > 0) intersection.toFloat() / union else 0f
                score += 0.40f * jaccard
            }

            val normalizedSim = if (weightSum > 0f) (score / weightSum).coerceIn(0f, 1f) else 0f
            if (normalizedSim > bestSim) {
                bestSim = normalizedSim
                bestId = existing.id
            }
        }

        return if (bestId != null && bestSim >= PROBABLE_MATCH_THRESHOLD) {
            MetadataMatchResult(
                classification = MatchClassification.PROBABLE_METADATA_MATCH,
                matchedReelId = bestId,
                confidence = bestSim.coerceIn(0.65f, 0.94f),
                similarityScore = bestSim
            )
        } else {
            MetadataMatchResult(
                classification = MatchClassification.NEWLY_DETECTED,
                matchedReelId = null,
                confidence = 0.85f,
                similarityScore = bestSim
            )
        }
    }

    internal fun tokenize(text: String): List<String> =
        text.lowercase()
            .split(Regex("""[^\p{L}\p{N}_#]+"""))
            .filter { it.isNotBlank() }
}
