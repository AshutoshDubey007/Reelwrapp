package com.reelwrapped.app.recognition

import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.domain.model.MatchClassification
import com.reelwrapped.app.domain.model.MetadataFingerprint
import com.reelwrapped.app.domain.model.MetadataMatchResult
import com.reelwrapped.app.domain.model.ReelMetadataSnapshot
import java.security.MessageDigest

/**
 * Metadata-based Reel fingerprinting and similarity matching engine.
 *
 * Collision rule: Never treats two different videos from the same creator using
 * the same song as identical unless caption/hashtag/description tokens also match
 * (or an exact official Reel ID is legitimately exposed).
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
            val existingTokens = buildSet {
                existing.captionSnippet?.let { addAll(tokenize(it)) }
                existing.hashtagsCsv.split(",").filter { it.isNotBlank() }.forEach { add(it.lowercase()) }
            }.filter { it.length >= 3 && it !in stopWords }.toSet()

            // Require actual text/hashtag token overlap so two different videos from the same
            // creator + same song are never falsely merged as the same Reel.
            if (candidate.tokenSet.size < 2 || existingTokens.size < 2) {
                continue
            }

            val intersection = candidate.tokenSet.intersect(existingTokens).size
            val union = candidate.tokenSet.union(existingTokens).size
            val jaccard = if (union > 0) intersection.toFloat() / union else 0f
            if (intersection < 2 || jaccard < 0.45f) {
                continue
            }

            var score = 0.45f * jaccard
            var weightSum = 0.45f

            if (candidate.normalizedCreator != null && !existing.creatorUsername.isNullOrBlank()) {
                weightSum += 0.30f
                if (candidate.normalizedCreator.equals(existing.creatorUsername, ignoreCase = true)) {
                    score += 0.30f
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

            val normalizedSim = (score / weightSum).coerceIn(0f, 1f)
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
