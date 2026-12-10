package com.reelwrapped.app.sync

import android.content.Context
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.reelwrapped.app.data.local.ReelWrappedDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Idempotent background sync worker.
 * Runs only when the user opts into cloud sync and provides backend URL + auth token;
 * local-only mode never requires network connectivity.
 */
class CloudSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val backendUrl = inputData.getString(KEY_BACKEND_URL)?.trim().orEmpty()
        val jwt = inputData.getString(KEY_AUTH_JWT)?.trim().orEmpty()
        val deviceKey = inputData.getString(KEY_DEVICE_KEY)?.trim().orEmpty()

        if (backendUrl.isBlank() || jwt.isBlank() || deviceKey.isBlank()) {
            // Local-only mode or unconfigured cloud: succeed quietly without blocking app
            return Result.success()
        }

        val db = androidx.room.Room.databaseBuilder(
            applicationContext,
            ReelWrappedDatabase::class.java,
            "reelwrapped_poc.db"
        ).addMigrations(
            ReelWrappedDatabase.MIGRATION_2_3,
            ReelWrappedDatabase.MIGRATION_3_4
        ).build()

        return try {
            val profiles = db.instagramProfileDao().getActiveProfiles()
            val reels = db.recognizedReelDao().getRecentReels()
            val payload = JSONObject().apply {
                put("deviceKey", deviceKey)
                put("deviceModel", Build.MODEL)
                put("androidSdk", Build.VERSION.SDK_INT)
                put("profiles", JSONArray().apply {
                    profiles.forEach { p ->
                        put(JSONObject().apply {
                            put("id", p.id)
                            put("username", p.username)
                            put("displayName", p.displayName)
                            put("avatarColour", p.avatarColourHex)
                            put("identificationMethod", p.identificationMethod)
                            if (p.igAccountId != null) put("igAccountId", p.igAccountId)
                            if (p.oauthProvider != null) put("oauthProvider", p.oauthProvider)
                            if (p.oauthConnectedAtMs != null) put("oauthConnectedAtMs", p.oauthConnectedAtMs)
                            put("isPreferred", p.isPreferred)
                            put("createdAtMs", p.createdAtMs)
                            put("updatedAtMs", p.updatedAtMs)
                            if (p.lastConfirmedAtMs != null) put("lastConfirmedAtMs", p.lastConfirmedAtMs)
                            if (p.archivedAtMs != null) put("archivedAtMs", p.archivedAtMs)
                        })
                    }
                })
                put("reels", JSONArray().apply {
                    reels.forEach { r ->
                        put(JSONObject().apply {
                            put("profileId", r.profileId)
                            put("dataQualityFlag", r.dataQualityFlag)
                            put("contentFingerprint", r.contentFingerprint)
                            put("officialReelId", r.officialReelId)
                            put("creatorUsername", r.creatorUsername)
                            put("audioLabel", r.audioLabel)
                            put("isOriginalAudio", r.isOriginalAudio)
                            put("detectedLanguage", r.detectedLanguage)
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

            val conn = (URL("${backendUrl.trimEnd('/')}/api/v1/sync").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 15_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $jwt")
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..299) Result.success() else Result.retry()
        } catch (_: Throwable) {
            Result.retry()
        } finally {
            db.close()
        }
    }

    companion object {
        const val KEY_BACKEND_URL = "backend_url"
        const val KEY_AUTH_JWT = "auth_jwt"
        const val KEY_DEVICE_KEY = "device_key"
    }
}
