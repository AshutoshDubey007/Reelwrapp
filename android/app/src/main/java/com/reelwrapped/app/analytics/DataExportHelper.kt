package com.reelwrapped.app.analytics

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.ReelAppearanceEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Exports local tracked Reel metadata and authoritative appearance ledger records
 * to a portable JSON file via FileProvider with full count reconciliation.
 */
object DataExportHelper {

    fun buildExportJson(
        reels: List<RecognizedReelEntity>,
        recap: WrappedRecapSummary,
        accountScopeLabel: String = "Combined Activity",
        appearances: List<ReelAppearanceEntity> = emptyList()
    ): JSONObject {
        val organicReels = reels.filter { it.contentType != "SPONSORED_AD" }
        val sponsoredReels = reels.filter { it.contentType == "SPONSORED_AD" }
        val distinctFingerprints = organicReels.map { it.contentFingerprint }.distinct().size
        val organicAppearances = appearances.filter { it.contentType != "SPONSORED_AD" }
        val subSecondCount = if (organicAppearances.isNotEmpty()) {
            organicAppearances.count { it.visibleDurationMs in 0L..999L }
        } else {
            organicReels.count { it.totalVisibleDurationMs in 0L..999L }
        }

        return JSONObject().apply {
            put("exportedAtMs", System.currentTimeMillis())
            put("schemaVersion", 2)
            put("accountScope", accountScopeLabel)
            put("trackedDateRange", recap.trackedDateRange)
            put("totalTransitions", recap.totalTransitions)
            put("confirmedOrganicAppearances", if (organicAppearances.isNotEmpty()) organicAppearances.size else recap.totalTransitions)
            put("exportedReelRecordsCount", organicReels.size)
            put("distinctContentFingerprints", distinctFingerprints)
            put("repeatedAppearances", recap.repeatedAppearances)
            put("classifiedAppearancesCount", recap.classifiedAppearancesCount)
            put("unclassifiedAppearancesCount", recap.unclassifiedAppearancesCount)
            put("classificationCoveragePercent", recap.coverage.genreCoveragePercent)
            put("subSecondAppearancesCount", subSecondCount)
            put("sponsoredAdsCount", recap.sponsoredAppearancesCount.coerceAtLeast(sponsoredReels.size))
            put("totalEstimatedExposureMinutes", recap.totalDurationMinutes)
            put("reelPersonality", recap.reelPersonality)
            put("reels", JSONArray().apply {
                reels.forEach { r ->
                    put(JSONObject().apply {
                        put("id", r.id)
                        put("profileId", r.profileId)
                        put("dataQualityFlag", r.dataQualityFlag)
                        put("contentType", r.contentType)
                        put("transitionGenerationId", r.transitionGenerationId)
                        put("metadataCompleteness", r.metadataCompleteness)
                        put("contentFingerprint", r.contentFingerprint)
                        put("officialReelId", r.officialReelId)
                        put("creatorUsername", r.creatorUsername)
                        put("captionSnippet", r.captionSnippet)
                        put("hashtagsCsv", r.hashtagsCsv)
                        put("audioLabel", r.audioLabel)
                        put("primaryGenre", r.primaryGenre)
                        put("detectionConfidence", r.detectionConfidence.toDouble())
                        put("matchClassification", r.matchClassification)
                        put("appearanceCount", r.appearanceCount)
                        put("totalVisibleDurationMs", r.totalVisibleDurationMs)
                        put("firstSeenMs", r.firstSeenMs)
                        put("lastSeenMs", r.lastSeenMs)
                    })
                }
            })
            if (appearances.isNotEmpty()) {
                put("appearances", JSONArray().apply {
                    appearances.forEach { a ->
                        put(JSONObject().apply {
                            put("id", a.id)
                            put("appearanceUuid", a.appearanceUuid)
                            put("transitionGenerationId", a.transitionGenerationId)
                            put("sessionId", a.sessionId)
                            put("recognizedReelId", a.recognizedReelId)
                            put("dateIso", a.dateIso)
                            put("contentFingerprint", a.contentFingerprint)
                            put("contentType", a.contentType)
                            put("appearedAtMs", a.appearedAtMs)
                            put("visibleDurationMs", a.visibleDurationMs)
                            put("monotonicDurationMs", a.monotonicDurationMs)
                            put("isFinalized", a.isFinalized)
                            put("metadataCompleteness", a.metadataCompleteness)
                        })
                    }
                })
            }
        }
    }

    fun exportReelsToJsonUri(
        context: Context,
        reels: List<RecognizedReelEntity>,
        recap: WrappedRecapSummary,
        accountScopeLabel: String = "Combined Activity",
        appearances: List<ReelAppearanceEntity> = emptyList()
    ): Uri {
        val root = buildExportJson(reels, recap, accountScopeLabel, appearances)

        val outDir = File(context.cacheDir, "recaps").apply { mkdirs() }
        val outFile = File(outDir, "wrappiz_export.json")
        outFile.writeText(root.toString(2), Charsets.UTF_8)

        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }
}
