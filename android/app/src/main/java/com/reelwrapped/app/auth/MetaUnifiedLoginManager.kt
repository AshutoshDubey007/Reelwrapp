package com.reelwrapped.app.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.core.graphics.toColorInt
import androidx.core.net.toUri
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Base64

data class MetaAuthorizedAccount(
    val igAccountId: String,
    val username: String,
    val remoteProfileId: String? = null
)

sealed class MetaCallbackResult {
    data class Connected(val accounts: List<MetaAuthorizedAccount>) : MetaCallbackResult()
    data class Empty(val message: String) : MetaCallbackResult()
    data class Cancelled(val message: String) : MetaCallbackResult()
    data class Error(val code: String, val message: String) : MetaCallbackResult()
}

/**
 * Coordinates Google Sign-In via Supabase Auth for WrappiZ.
 * Instagram OAuth / Meta Unified Login has been retired and is no longer required.
 */
object MetaUnifiedLoginManager {

    const val APP_META_CALLBACK_URI = "wrappiz://oauth/meta/callback"
    const val APP_SUPABASE_CALLBACK_URI = "wrappiz://oauth/supabase/callback"

    fun buildStartEndpointUrl(supabaseUrl: String): String =
        "${supabaseUrl.trim().trimEnd('/')}/functions/v1/meta-oauth-start"

    fun buildCallbackRedirectUrlToRegister(supabaseUrl: String): String =
        "${supabaseUrl.trim().trimEnd('/')}/functions/v1/meta-oauth-callback"

    fun buildDisconnectEndpointUrl(supabaseUrl: String): String =
        "${supabaseUrl.trim().trimEnd('/')}/functions/v1/meta-oauth-disconnect"

    fun buildGoogleAuthorizeUrl(supabaseUrl: String): String {
        val base = supabaseUrl.trim().trimEnd('/')
        val redirect = URLEncoder.encode(APP_SUPABASE_CALLBACK_URI, "UTF-8")
        return "$base/auth/v1/authorize?provider=google&redirect_to=$redirect"
    }

    /**
     * Instagram OAuth / Meta Unified Login is retired in WrappiZ.
     */
    @Suppress("UNUSED_PARAMETER")
    fun requestAuthorizeUrl(
        supabaseUrl: String,
        supabaseAnonKey: String,
        supabaseJwt: String,
        deviceKey: String
    ): Result<String> {
        return Result.failure(
            UnsupportedOperationException(
                "Instagram authentication has been removed. Sign in with Google instead."
            )
        )
    }

    fun requestDisconnect(
        supabaseUrl: String,
        supabaseAnonKey: String,
        supabaseJwt: String,
        deviceKey: String,
        profileId: String?,
        igAccountId: String?,
        deleteData: Boolean
    ): Result<Boolean> {
        val cleanUrl = supabaseUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank()) return Result.success(true)
        return runCatching {
            val payload = JSONObject().apply {
                if (!profileId.isNullOrBlank()) put("profileId", profileId)
                if (!igAccountId.isNullOrBlank()) put("igAccountId", igAccountId)
                put("deviceKey", deviceKey)
                put("deleteData", deleteData)
            }.toString()

            val conn = (URL(buildDisconnectEndpointUrl(cleanUrl)).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 12_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (supabaseAnonKey.isNotBlank()) {
                    setRequestProperty("apikey", supabaseAnonKey.trim())
                }
                if (supabaseJwt.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${supabaseJwt.trim()}")
                }
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        }
    }

    fun launchSecureBrowser(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            // Chrome Custom Tabs hint without requiring extra runtime artifacts
            putExtra("android.support.customtabs.extra.SESSION", null as Bundle?)
            putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", "#0D0D10".toColorInt())
        }
        context.startActivity(intent)
    }

    @Suppress("UNUSED_PARAMETER")
    fun parseMetaCallbackUri(uri: Uri): MetaCallbackResult? = null

    fun decodeAccountsPayload(base64UrlPayload: String): List<MetaAuthorizedAccount> {
        if (base64UrlPayload.isBlank()) return emptyList()
        return runCatching {
            val decoded = String(Base64.getUrlDecoder().decode(base64UrlPayload), Charsets.UTF_8)
            val arr = JSONArray(decoded)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.optString("id").trim()
                    val username = obj.optString("username").trim().removePrefix("@").lowercase()
                    val remoteId = obj.optString("profileId").takeIf { it.isNotBlank() && it != "null" }
                    if (id.isNotBlank() && username.isNotBlank()) {
                        add(MetaAuthorizedAccount(igAccountId = id, username = username, remoteProfileId = remoteId))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun extractSupabaseAccessTokenFromUri(uri: Uri): String? {
        if (uri.scheme != "wrappiz" || uri.host != "oauth" || uri.path != "/supabase/callback") {
            return null
        }
        val queryToken = uri.getQueryParameter("access_token")?.takeIf { it.isNotBlank() }
        if (queryToken != null) return queryToken
        val fragment = uri.fragment.orEmpty()
        if (fragment.isBlank()) return null
        val parsedFragment = "https://placeholder.local/?$fragment".toUri()
        return parsedFragment.getQueryParameter("access_token")?.takeIf { it.isNotBlank() }
    }

    fun extractJwtSubjectClaim(jwt: String): String? {
        val parts = jwt.trim().split('.')
        if (parts.size < 2) return null
        return runCatching {
            val decoded = String(Base64.getUrlDecoder().decode(parts[1]), Charsets.UTF_8)
            JSONObject(decoded).optString("sub").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun hasGoogleAccountOwnershipConflict(previousOwnerId: String?, incomingUserId: String?): Boolean {
        val prev = previousOwnerId?.trim().orEmpty()
        val next = incomingUserId?.trim().orEmpty()
        return prev.isNotBlank() && next.isNotBlank() && prev != next
    }
}
