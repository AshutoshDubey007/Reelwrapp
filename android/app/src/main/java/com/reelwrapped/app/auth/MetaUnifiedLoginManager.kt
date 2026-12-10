package com.reelwrapped.app.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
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
 * Coordinates browser-based Meta Unified Login and Supabase Google OAuth for WrappiZ.
 * Strictly client-secret-free: never handles META_APP_SECRET or Meta access tokens on Android.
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
     * Calls the Supabase Edge Function `meta-oauth-start` so OAuth state is stored server-side
     * with replay protection and optional Supabase Auth user_id binding.
     */
    fun requestAuthorizeUrl(
        supabaseUrl: String,
        supabaseAnonKey: String,
        supabaseJwt: String,
        deviceKey: String
    ): Result<String> {
        val cleanUrl = supabaseUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank() || !cleanUrl.startsWith("https://")) {
            return Result.failure(IllegalArgumentException("Configure a valid HTTPS Supabase Project URL first."))
        }
        return runCatching {
            val endpoint = buildStartEndpointUrl(cleanUrl)
            val payload = JSONObject().apply {
                put("app_redirect_uri", APP_META_CALLBACK_URI)
                put("device_key", deviceKey)
            }.toString()

            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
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
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.readText().orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                val errMsg = runCatching { JSONObject(body).optString("error") }.getOrNull().orEmpty()
                throw IllegalStateException(errMsg.ifBlank { "OAuth start failed (HTTP $code)" })
            }
            val json = JSONObject(body)
            val authorizeUrl = json.optString("authorizeUrl")
            require(authorizeUrl.startsWith("https://")) { "Invalid authorizeUrl returned by server" }
            authorizeUrl
        }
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
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            // Chrome Custom Tabs hint without requiring extra runtime artifacts
            putExtra("android.support.customtabs.extra.SESSION", null as Bundle?)
            putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", android.graphics.Color.parseColor("#0D0D10"))
        }
        context.startActivity(intent)
    }

    fun parseMetaCallbackUri(uri: Uri): MetaCallbackResult? {
        if (uri.scheme != "wrappiz" || uri.host != "oauth" || uri.path != "/meta/callback") {
            return null
        }
        val status = uri.getQueryParameter("status").orEmpty()
        return when (status) {
            "connected" -> {
                val encoded = uri.getQueryParameter("accounts").orEmpty()
                val accounts = decodeAccountsPayload(encoded)
                if (accounts.isEmpty()) {
                    MetaCallbackResult.Empty("Connected, but no Instagram account metadata was returned.")
                } else {
                    MetaCallbackResult.Connected(accounts)
                }
            }
            "cancelled" -> MetaCallbackResult.Cancelled(
                uri.getQueryParameter("error_message") ?: "Instagram connection cancelled."
            )
            "empty" -> MetaCallbackResult.Empty(
                uri.getQueryParameter("error_message")
                    ?: "No Business or Creator Instagram account was selected in Unified Login."
            )
            else -> MetaCallbackResult.Error(
                code = uri.getQueryParameter("error_code") ?: "oauth_error",
                message = uri.getQueryParameter("error_message") ?: "Meta Unified Login failed."
            )
        }
    }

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
        val parsedFragment = Uri.parse("https://placeholder.local/?$fragment")
        return parsedFragment.getQueryParameter("access_token")?.takeIf { it.isNotBlank() }
    }
}
