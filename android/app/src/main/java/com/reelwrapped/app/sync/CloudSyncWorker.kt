package com.reelwrapped.app.sync

import android.content.Context
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.reelwrapped.app.auth.MetaUnifiedLoginManager
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.ReelWrappedDatabase
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/**
 * Idempotent background sync worker.
 * Runs only when the user signs in with Google, opts out of local-only mode,
 * and has no Google-account local ownership conflict.
 */
class CloudSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val backendUrl = inputData.getString(KEY_BACKEND_URL)?.trim().orEmpty()
        val supabaseUrl = inputData.getString(KEY_SUPABASE_URL)?.trim()?.trimEnd('/').orEmpty()
        val supabaseAnonKey = inputData.getString(KEY_SUPABASE_ANON_KEY)?.trim().orEmpty()
        val jwt = inputData.getString(KEY_AUTH_JWT)?.trim().orEmpty()
        val deviceKey = inputData.getString(KEY_DEVICE_KEY)?.trim().orEmpty()
        val userId = MetaUnifiedLoginManager.extractJwtSubjectClaim(jwt)
            ?: inputData.getString(KEY_OWNER_USER_ID)?.trim().orEmpty()
        val appearanceJsonRaw = inputData.getString(KEY_APPEARANCE_JSON)?.trim().orEmpty()
        val appearanceObj = appearanceJsonRaw.takeIf { it.startsWith("{") }?.let { raw ->
            runCatching { JSONObject(raw) }.getOrNull()
        }

        if (jwt.isBlank() || deviceKey.isBlank() || (backendUrl.isBlank() && supabaseUrl.isBlank())) {
            // Local-only mode or unconfigured cloud: succeed quietly without blocking app
            return Result.success()
        }

        val db = ReelWrappedDatabase.open(applicationContext, "reelwrapped_poc.db")

        return try {
            val profiles = db.instagramProfileDao().getActiveProfiles()
            // Sync only non-sponsored Reels into organic recognized_reels summaries; ads never pollute organic Wrapped
            val reels = db.recognizedReelDao().getRecentReels().filter { it.contentType != "SPONSORED_AD" }
            val dailyStats = db.dailyStatDao().observeRecentDays().first()

            if (backendUrl.isNotBlank()) {
                val payload = buildSyncPayloadJson(
                    deviceKey = deviceKey,
                    deviceModel = Build.MODEL,
                    androidSdk = Build.VERSION.SDK_INT,
                    profiles = profiles,
                    reels = reels,
                    dailyStats = dailyStats,
                    appearance = appearanceObj
                )
                val code = postJson(
                    urlString = "${backendUrl.trimEnd('/')}/api/v1/sync",
                    body = payload.toString(),
                    jwt = jwt,
                    apikey = null,
                    preferMerge = false
                )
                return resultForHttpCode(code)
            }

            if (userId.isBlank() || supabaseAnonKey.isBlank()) {
                return Result.failure()
            }

            val devCode = postJson(
                urlString = "$supabaseUrl/rest/v1/devices?on_conflict=user_id,device_key",
                body = buildSupabaseDeviceRow(
                    userId = userId,
                    deviceKey = deviceKey,
                    deviceModel = Build.MODEL,
                    androidSdk = Build.VERSION.SDK_INT
                ).toString(),
                jwt = jwt,
                apikey = supabaseAnonKey,
                preferMerge = true
            )
            if (devCode !in 200..299) return resultForHttpCode(devCode)

            if (dailyStats.isNotEmpty()) {
                val statsCode = postJson(
                    urlString = "$supabaseUrl/rest/v1/daily_stats?on_conflict=user_id,profile_scope,date_iso",
                    body = buildSupabaseDailyStatRows(userId, dailyStats).toString(),
                    jwt = jwt,
                    apikey = supabaseAnonKey,
                    preferMerge = true
                )
                if (statsCode !in 200..299) return resultForHttpCode(statsCode)
            }

            if (reels.isNotEmpty()) {
                val reelsCode = postJson(
                    urlString = "$supabaseUrl/rest/v1/recognized_reels?on_conflict=user_id,device_key,profile_scope,content_fingerprint",
                    body = buildSupabaseReelRows(userId, deviceKey, reels).toString(),
                    jwt = jwt,
                    apikey = supabaseAnonKey,
                    preferMerge = true
                )
                if (reelsCode !in 200..299) return resultForHttpCode(reelsCode)
            }

            if (appearanceObj != null) {
                val profileCode = postJson(
                    urlString = "$supabaseUrl/rest/v1/profiles?on_conflict=id",
                    body = buildSupabaseProfileAppearanceRow(userId, appearanceObj).toString(),
                    jwt = jwt,
                    apikey = supabaseAnonKey,
                    preferMerge = true
                )
                if (profileCode !in 200..299) return resultForHttpCode(profileCode)
            }

            com.reelwrapped.app.widget.WidgetRefreshCoordinator.scheduleRefresh(applicationContext, coalesceMs = 500L)
            Result.success()
        } catch (_: Throwable) {
            Result.retry()
        } finally {
            db.close()
        }
    }

    private fun postJson(
        urlString: String,
        body: String,
        jwt: String,
        apikey: String?,
        preferMerge: Boolean
    ): Int {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $jwt")
            if (!apikey.isNullOrBlank()) {
                setRequestProperty("apikey", apikey)
            }
            if (preferMerge) {
                setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal")
            }
        }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        conn.disconnect()
        return code
    }

    companion object {
        const val UNIQUE_SYNC_WORK_NAME = "wrappiz_cloud_sync"
        const val KEY_BACKEND_URL = "backend_url"
        const val KEY_SUPABASE_URL = "supabase_url"
        const val KEY_SUPABASE_ANON_KEY = "supabase_anon_key"
        const val KEY_AUTH_JWT = "auth_jwt"
        const val KEY_DEVICE_KEY = "device_key"
        const val KEY_OWNER_USER_ID = "owner_user_id"
        const val KEY_APPEARANCE_JSON = "appearance_json"

        internal fun resultForHttpCode(code: Int): Result = when {
            code in 200..299 -> Result.success()
            code == 400 || code == 401 || code == 403 -> Result.failure()
            else -> Result.retry()
        }

        internal fun buildSupabaseDeviceRow(
            userId: String,
            deviceKey: String,
            deviceModel: String?,
            androidSdk: Int
        ): JSONObject = JSONObject().apply {
            put("user_id", userId)
            put("device_key", deviceKey)
            put("device_model", deviceModel ?: JSONObject.NULL)
            put("android_sdk", androidSdk)
            put("last_sync_at", Instant.now().toString())
        }

        internal fun buildSupabaseDailyStatRows(
            userId: String,
            dailyStats: List<DailyStatEntity>
        ): JSONArray = JSONArray().apply {
            dailyStats.forEach { d ->
                put(JSONObject().apply {
                    put("user_id", userId)
                    put("instagram_profile_id", d.profileId ?: JSONObject.NULL)
                    put("data_quality_flag", d.dataQualityFlag)
                    put("date_iso", d.dateIso)
                    put("total_transitions", d.totalTransitions)
                    put("recognized_videos", d.recognizedVideos)
                    put("repeated_appearances", d.repeatedAppearances)
                    put("total_duration_ms", d.totalDurationMs)
                    put("tracking_gaps_count", d.trackingGapsCount)
                })
            }
        }

        internal fun buildSupabaseReelRows(
            userId: String,
            deviceKey: String,
            reels: List<RecognizedReelEntity>
        ): JSONArray = JSONArray().apply {
            reels.forEach { r ->
                put(JSONObject().apply {
                    put("user_id", userId)
                    put("device_key", deviceKey)
                    put("instagram_profile_id", r.profileId ?: JSONObject.NULL)
                    put("data_quality_flag", r.dataQualityFlag)
                    put("content_fingerprint", r.contentFingerprint)
                    put("official_reel_id", r.officialReelId ?: JSONObject.NULL)
                    put("creator_username", r.creatorUsername ?: JSONObject.NULL)
                    put("audio_label", r.audioLabel ?: JSONObject.NULL)
                    put("is_original_audio", r.isOriginalAudio)
                    put("detected_language", r.detectedLanguage)
                    put("primary_genre", r.primaryGenre)
                    put("detection_confidence", r.detectionConfidence.toDouble())
                    put("match_classification", r.matchClassification)
                    put("appearance_count", r.appearanceCount)
                    put("total_visible_duration_ms", r.totalVisibleDurationMs)
                    put("first_seen_at", Instant.ofEpochMilli(r.firstSeenMs).toString())
                    put("last_seen_at", Instant.ofEpochMilli(r.lastSeenMs).toString())
                })
            }
        }

        internal fun buildAppearancePayloadJson(
            appThemeId: String,
            themeVariant: String,
            decorativeAnimationsEnabled: Boolean,
            scrollIslandInheritTheme: Boolean,
            scrollIslandCustomThemeId: String,
            wrappedExportInheritTheme: Boolean,
            wrappedExportThemeId: String,
            updatedAtMs: Long
        ): JSONObject = JSONObject().apply {
            put("appThemeId", appThemeId)
            put("themeVariant", themeVariant)
            put("decorativeAnimationsEnabled", decorativeAnimationsEnabled)
            put("scrollIslandInheritTheme", scrollIslandInheritTheme)
            put("scrollIslandCustomThemeId", scrollIslandCustomThemeId)
            put("wrappedExportInheritTheme", wrappedExportInheritTheme)
            put("wrappedExportThemeId", wrappedExportThemeId)
            put("updatedAtMs", updatedAtMs)
        }

        internal fun buildSupabaseProfileAppearanceRow(
            userId: String,
            appearance: JSONObject
        ): JSONObject = JSONObject().apply {
            put("id", userId)
            put("appearance_preferences", appearance)
            put("updated_at", Instant.now().toString())
        }

        internal fun buildSyncPayloadJson(
            deviceKey: String,
            deviceModel: String,
            androidSdk: Int,
            profiles: List<com.reelwrapped.app.data.local.InstagramProfileEntity>,
            reels: List<RecognizedReelEntity>,
            dailyStats: List<DailyStatEntity>,
            appearance: JSONObject? = null
        ): JSONObject = JSONObject().apply {
            put("deviceKey", deviceKey)
            put("deviceModel", deviceModel)
            put("androidSdk", androidSdk)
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
            put("dailyStats", JSONArray().apply {
                dailyStats.forEach { d ->
                    put(JSONObject().apply {
                        put("profileId", d.profileId)
                        put("dataQualityFlag", d.dataQualityFlag)
                        put("dateIso", d.dateIso)
                        put("totalTransitions", d.totalTransitions)
                        put("recognizedVideos", d.recognizedVideos)
                        put("repeatedAppearances", d.repeatedAppearances)
                        put("totalDurationMs", d.totalDurationMs)
                        put("trackingGapsCount", d.trackingGapsCount)
                    })
                }
            })
            if (appearance != null) {
                put("appearance", appearance)
            }
        }
    }
}
