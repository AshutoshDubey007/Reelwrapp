package com.reelwrapped.app.tracking

import com.reelwrapped.app.domain.model.ContentClassificationResult
import com.reelwrapped.app.domain.model.ContentType

/**
 * Separates Instagram-inserted sponsored advertisements from organic Reels,
 * creator paid-partnership disclosures, and ordinary promotional content.
 *
 * Strictly metadata-only: operates on visible AccessibilityNodeSnapshots without
 * screenshots, network interception, or bypassing Instagram UI.
 */
object SponsoredContentDetector {

    private val STANDALONE_SPONSORED_REGEX = Regex("""(?:^|[\s·,|•\-()])sponsored(?:$|[\s·,|•\-()])""")
    private val STANDALONE_LOCALIZED_AD_REGEX = Regex("""(?:^|[\s·,|•\-()])(?:प्रायोजित|publicidad|sponsorisé|patrocinado|anzeige|sponsorizzato|sponsored post|promoted)(?:$|[\s·,|•\-()])""")

    fun classify(
        root: AccessibilityNodeSnapshot?,
        screen: InstagramScreen,
        config: ReelsSignatureConfig = ReelsSignatureConfig()
    ): ContentClassificationResult {
        if (screen != InstagramScreen.INSTAGRAM_REELS && screen != InstagramScreen.INSTAGRAM_UNKNOWN) {
            return ContentClassificationResult(
                contentType = ContentType.NON_REEL_CONTENT,
                confidence = 1.0f,
                evidence = listOf("screen:${screen.name}")
            )
        }
        if (root == null) {
            return ContentClassificationResult(
                contentType = ContentType.UNKNOWN,
                confidence = 0f,
                evidence = listOf("null_root")
            )
        }

        val nodes = root.flatten().filter { it.isVisibleToUser }.toList().ifEmpty {
            root.flatten().toList()
        }
        if (nodes.isEmpty()) {
            return ContentClassificationResult(
                contentType = ContentType.UNKNOWN,
                confidence = 0f,
                evidence = listOf("empty_nodes")
            )
        }

        val strongEvidence = linkedSetOf<String>()
        val weakCtaEvidence = linkedSetOf<String>()
        var hasPaidPartnership = false
        var hasCommentOverlay = false
        var hasReelsUiSignal = false

        for (n in nodes) {
            val id = n.viewIdResourceName?.lowercase().orEmpty()
            val rawText = n.text?.replace('\u00A0', ' ')?.trim().orEmpty()
            val rawDesc = n.contentDescription?.replace('\u00A0', ' ')?.trim().orEmpty()
            val textLower = rawText.lowercase()
            val descLower = rawDesc.lowercase()

            if (config.commentResourceIdIndicators.any { id.contains(it) }) {
                hasCommentOverlay = true
                continue
            }

            if (id.contains("clips_viewer") ||
                id.contains("clips_author_username") ||
                id.contains("clips_caption_component") ||
                id.contains("clips_ufi") ||
                id.contains("clips_media") ||
                id.contains("clips_item_") ||
                id.contains("clips_video_") ||
                id.contains("clips_music_")
            ) {
                hasReelsUiSignal = true
            }

            val isCaptionOrComment = id.contains("caption") || id.contains("comment")
            val isExplicitAdNodeId = id.contains("sponsored") ||
                id.contains("ad_badge") ||
                id.contains("ad_label") ||
                id.contains("ad_disclosure") ||
                id.contains("clips_ad") ||
                id.contains("ad_cta") ||
                id.contains("clips_cta")

            if (isExplicitAdNodeId && (textLower.isNotBlank() || descLower.isNotBlank())) {
                strongEvidence.add("ad_res_id:${id.substringAfter(":id/")}")
            }

            // Paid partnership disclosure is organic creator content unless paired with Instagram Sponsored ad UI
            if (config.paidPartnershipIndicators.any { p -> textLower.contains(p) || descLower.contains(p) }) {
                hasPaidPartnership = true
            }

            // Never inspect caption/comment body words as ad badges (prevents classifying creator #ad/#sponsored/promo captions as inserted ads)
            if (isCaptionOrComment) continue

            // Short non-caption header/label nodes (including TalkBack combined "Acme, Sponsored" / "Brand · Sponsored")
            for (candidate in listOf(textLower, descLower)) {
                if (candidate.isBlank()) continue
                val isNotNegated = !candidate.contains("not sponsored") &&
                    !candidate.contains("un-sponsored") &&
                    !candidate.contains("sponsored by ")
                val wordCount = candidate.split(Regex("""\s+""")).count { it.isNotBlank() }
                if (candidate in config.sponsoredExactLabels) {
                    strongEvidence.add("sponsored_label:$candidate")
                } else if (candidate.length <= 42 && wordCount <= 5 && isNotNegated &&
                    (STANDALONE_SPONSORED_REGEX.containsMatchIn(candidate) || STANDALONE_LOCALIZED_AD_REGEX.containsMatchIn(candidate))
                ) {
                    strongEvidence.add("sponsored_badge:$candidate")
                } else if (candidate.length <= 48 && isNotNegated &&
                    config.adDisclosurePhrases.any { candidate.startsWith(it) || candidate.contains(it) }
                ) {
                    strongEvidence.add("ad_disclosure:$candidate")
                } else if (candidate.length <= 32 && config.adCtaButtonLabels.any { cta -> candidate == cta }) {
                    val isCtaNode = id.contains("cta") || id.contains("button") || id.contains("ad_") ||
                        n.className?.endsWith("Button") == true
                    if (isCtaNode || id.isBlank()) {
                        weakCtaEvidence.add("cta_button:$candidate")
                    }
                }
            }
        }

        // If explicit sponsored badge or structural ad ID is present, classify definitively as SPONSORED_AD
        if (strongEvidence.isNotEmpty()) {
            val allEvidence = (strongEvidence + weakCtaEvidence).toList()
            val conf = if (weakCtaEvidence.isNotEmpty() || strongEvidence.size >= 2) 0.96f else 0.90f
            return ContentClassificationResult(
                contentType = ContentType.SPONSORED_AD,
                confidence = conf,
                evidence = allEvidence
            )
        }

        // Paid partnership without inserted Sponsored label stays ORGANIC_REEL
        if (hasPaidPartnership) {
            return ContentClassificationResult(
                contentType = ContentType.ORGANIC_REEL,
                confidence = 0.85f,
                evidence = listOf("paid_partnership_without_inserted_ad_badge")
            )
        }

        // Ambiguous CTA button without any Sponsored badge or ad resource ID -> conservative UNKNOWN
        // (allows delayed Sponsored label reconciliation if Instagram renders badge shortly after)
        if (weakCtaEvidence.isNotEmpty() && !hasCommentOverlay) {
            return ContentClassificationResult(
                contentType = ContentType.UNKNOWN,
                confidence = 0.45f,
                evidence = weakCtaEvidence.toList()
            )
        }

        if (hasReelsUiSignal || screen == InstagramScreen.INSTAGRAM_REELS) {
            return ContentClassificationResult(
                contentType = ContentType.ORGANIC_REEL,
                confidence = if (hasReelsUiSignal) 0.92f else 0.72f,
                evidence = listOf(if (hasReelsUiSignal) "organic_reels_chrome" else "reels_surface_no_ad_markers")
            )
        }

        return ContentClassificationResult(
            contentType = ContentType.UNKNOWN,
            confidence = 0f,
            evidence = listOf("insufficient_content_signals")
        )
    }
}
