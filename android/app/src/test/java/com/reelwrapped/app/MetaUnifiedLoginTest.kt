package com.reelwrapped.app.auth

import androidx.core.net.toUri
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MetaUnifiedLoginTest {

    @Test
    fun `retires Meta OAuth callbacks and authorize requests cleanly`() {
        val uri = "wrappiz://oauth/meta/callback?status=connected&oauth_provider=META_UNIFIED_LOGIN&accounts=W10".toUri()
        assertThat(MetaUnifiedLoginManager.parseMetaCallbackUri(uri)).isNull()

        val authAttempt = MetaUnifiedLoginManager.requestAuthorizeUrl(
            supabaseUrl = "https://example.supabase.co",
            supabaseAnonKey = "anon",
            supabaseJwt = "",
            deviceKey = "device-123"
        )
        assertThat(authAttempt.isFailure).isTrue()
        assertThat(authAttempt.exceptionOrNull()).isInstanceOf(UnsupportedOperationException::class.java)
    }

    @Test
    fun `builds Google OAuth authorize URL and extracts Supabase JWT from callback safely`() {
        val url = MetaUnifiedLoginManager.buildGoogleAuthorizeUrl("https://example.supabase.co")
        assertThat(url).contains("/auth/v1/authorize?provider=google")
        assertThat(url).contains("wrappiz%3A%2F%2Foauth%2Fsupabase%2Fcallback")

        val jwt = MetaUnifiedLoginManager.extractSupabaseAccessTokenFromUri(
            "wrappiz://oauth/supabase/callback#access_token=eyJhbGciOiJIUzI1NiJ9.payload.sig&token_type=bearer".toUri()
        )
        assertThat(jwt).isEqualTo("eyJhbGciOiJIUzI1NiJ9.payload.sig")

        // Google account ownership conflict detection via JWT `sub` claim
        val userAPayload = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"user-a-123","email":"a@example.com"}""".toByteArray(Charsets.UTF_8))
        val userAJwt = "header.$userAPayload.sig"
        assertThat(MetaUnifiedLoginManager.extractJwtSubjectClaim(userAJwt)).isEqualTo("user-a-123")
        assertThat(MetaUnifiedLoginManager.extractJwtSubjectClaim("malformed")).isNull()
        assertThat(MetaUnifiedLoginManager.hasGoogleAccountOwnershipConflict(null, "user-a-123")).isFalse()
        assertThat(MetaUnifiedLoginManager.hasGoogleAccountOwnershipConflict("user-a-123", "user-a-123")).isFalse()
        assertThat(MetaUnifiedLoginManager.hasGoogleAccountOwnershipConflict("user-a-123", "user-b-456")).isTrue()
    }
}
