package com.reelwrapped.app.analytics

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.reelwrapped.app.data.local.RecognizedReelEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Exports local tracked Reel metadata to a portable JSON file via FileProvider.
 */
object DataExportHelper {

    fun exportReelsToJsonUri(
        context: Context,
        reels: List<RecognizedReelEntity>,
        recap: WrappedRecapSummary,
        accountScopeLabel: String = "All Accounts"
    ): Uri {
        val root = JSONObject().apply {
            put("exportedAtMs", System.currentTimeMillis())
            put("accountScope", accountScopeLabel)
            put("trackedDateRange", recap.trackedDateRange)
            put("totalTransitions", recap.totalTransitions)
            put("reelPersonality", recap.reelPersonality)
            put("reels", JSONArray().apply {
                reels.forEach { r ->
                    put(JSONObject().apply {
                        put("profileId", r.profileId)
                        put("dataQualityFlag", r.dataQualityFlag)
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
        }

        val outDir = File(context.cacheDir, "recaps").apply { mkdirs() }
        val outFile = File(outDir, "reelwrapped_export.json")
        outFile.writeText(root.toString(2), Charsets.UTF_8)

        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }
}
