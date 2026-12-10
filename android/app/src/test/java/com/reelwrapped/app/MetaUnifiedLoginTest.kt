package com.reelwrapped.app.auth

import android.net.Uri
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
class MetaUnifiedLoginTest {

    @Test
    fun `parses connected multiple Instagram accounts from sanitized callback URI without secrets`() {
        val json = """[{"id":"178414001","username":"wrappiz.official","profileId":"11111111-1111-1111-1111-111111111111"},{"id":"178414002","username":"creator.studio"}]"""
        val b64 = Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray(Charsets.UTF_8))
        val uri = Uri.parse("wrappiz://oauth/meta/callback?status=connected&oauth_provider=META_UNIFIED_LOGIN&accounts=$b64")

        val parsed = MetaUnifiedLoginManager.parseMetaCallbackUri(uri)
        assertThat(parsed).isInstanceOf(MetaCallbackResult.Connected::class.java)
        val connected = parsed as MetaCallbackResult.Connected
        assertThat(connected.accounts).hasSize(2)
        assertThat(connected.accounts[0].igAccountId).isEqualTo("178414001")
        assertThat(connected.accounts[0].username).isEqualTo("wrappiz.official")
        assertThat(connected.accounts[1].igAccountId).isEqualTo("178414002")
        assertThat(connected.accounts[1].username).isEqualTo("creator.studio")
    }

    @Test
    fun `parses empty, cancelled and Supabase Google OAuth callback URIs safely`() {
        val empty = MetaUnifiedLoginManager.parseMetaCallbackUri(
            Uri.parse("wrappiz://oauth/meta/callback?status=empty&error_code=no_professional_account_shared")
        )
        assertThat(empty).isInstanceOf(MetaCallbackResult.Empty::class.java)

        val cancelled = MetaUnifiedLoginManager.parseMetaCallbackUri(
            Uri.parse("wrappiz://oauth/meta/callback?status=cancelled")
        )
        assertThat(cancelled).isInstanceOf(MetaCallbackResult.Cancelled::class.java)

        val jwt = MetaUnifiedLoginManager.extractSupabaseAccessTokenFromUri(
            Uri.parse("wrappiz://oauth/supabase/callback#access_token=eyJhbGciOiJIUzI1NiJ9.payload.sig&token_type=bearer")
        )
        assertThat(jwt).isEqualTo("eyJhbGciOiJIUzI1NiJ9.payload.sig")
    }
}
