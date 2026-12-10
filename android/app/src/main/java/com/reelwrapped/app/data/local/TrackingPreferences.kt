package com.reelwrapped.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.reelwrapped.app.domain.model.CounterMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.trackingDataStore by preferencesDataStore(name = "reelwrapped_prefs")

enum class CounterSize(val label: String, val textSp: Float, val padH: Int, val padV: Int) {
    SMALL("Small", 11f, 20, 10),
    MEDIUM("Medium", 13f, 26, 13),
    LARGE("Large", 15f, 32, 16)
}

enum class OverlayTheme(
    val displayName: String,
    val bgHex: String,
    val borderHex: String,
    val accentHex: String,
    val textHex: String,
    val isMonospace: Boolean = false
) {
    MIDNIGHT_PURPLE("Midnight Purple", "#EE0D0D10", "#A78BFA", "#A78BFA", "#F5F5F7"),
    AMOLED("AMOLED", "#F5000000", "#FFFFFF", "#FFFFFF", "#FFFFFF"),
    CYBER("Cyber", "#EE071224", "#22D3EE", "#22D3EE", "#E0F2FE"),
    SUNSET("Sunset", "#EE1A0E14", "#FB923C", "#EC4899", "#FFF7ED"),
    ARCADE("Arcade", "#EE110D1C", "#FACC15", "#4ADE80", "#FEF08A", isMonospace = true),
    MINIMAL("Minimal", "#E618181B", "#3F3F46", "#D4D4D8", "#FAFAFA")
}

data class PersistedTrackingPrefs(
    val trackingEnabled: Boolean = false,
    val userStoppedTracking: Boolean = false,
    val floatingCounterEnabled: Boolean = false,
    val counterMode: CounterMode = CounterMode.FLOATING_PILL,
    val counterSize: CounterSize = CounterSize.MEDIUM,
    val overlayTheme: OverlayTheme = OverlayTheme.MIDNIGHT_PURPLE,
    val milestonesEnabled: Boolean = true,
    val overlayHapticsEnabled: Boolean = false,
    val pillX: Int = 36,
    val pillY: Int = 220,
    val pillMinimized: Boolean = false,
    val pillOpacityPercent: Int = 92,
    val activeProfileId: String? = null,
    val activeAttributionStatus: String = "UNASSIGNED",
    val lastConfirmedUsername: String? = null,
    val lastConfirmationAtMs: Long = 0L,
    val accountSwitchAtMs: Long = 0L,
    val profileOnboardingCompleted: Boolean = false,
    val localOnlyMode: Boolean = true,
    val excludeUsernamesOnShare: Boolean = true,
    val supabaseUrl: String = "",
    val supabaseAnonKey: String = "",
    val supabaseAccessToken: String = "",
    val deviceKey: String = ""
)

@Singleton
class TrackingPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val TRACKING_ENABLED = booleanPreferencesKey("tracking_enabled")
        val USER_STOPPED_TRACKING = booleanPreferencesKey("user_stopped_tracking")
        val FLOATING_COUNTER_ENABLED = booleanPreferencesKey("floating_counter_enabled")
        val COUNTER_MODE = stringPreferencesKey("counter_mode")
        val COUNTER_SIZE = stringPreferencesKey("counter_size")
        val OVERLAY_THEME = stringPreferencesKey("overlay_theme")
        val MILESTONES_ENABLED = booleanPreferencesKey("milestones_enabled")
        val OVERLAY_HAPTICS_ENABLED = booleanPreferencesKey("overlay_haptics_enabled")
        val PILL_X = intPreferencesKey("pill_x")
        val PILL_Y = intPreferencesKey("pill_y")
        val PILL_MINIMIZED = booleanPreferencesKey("pill_minimized")
        val PILL_OPACITY = intPreferencesKey("pill_opacity")
        val ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
        val ACTIVE_ATTRIBUTION_STATUS = stringPreferencesKey("active_attribution_status")
        val LAST_CONFIRMED_USERNAME = stringPreferencesKey("last_confirmed_username")
        val LAST_CONFIRMATION_AT_MS = longPreferencesKey("last_confirmation_at_ms")
        val ACCOUNT_SWITCH_AT_MS = longPreferencesKey("account_switch_at_ms")
        val PROFILE_ONBOARDING_COMPLETED = booleanPreferencesKey("profile_onboarding_completed")
        val LOCAL_ONLY_MODE = booleanPreferencesKey("local_only_mode")
        val EXCLUDE_USERNAMES_ON_SHARE = booleanPreferencesKey("exclude_usernames_on_share")
        val SUPABASE_URL = stringPreferencesKey("supabase_url")
        val SUPABASE_ANON_KEY = stringPreferencesKey("supabase_anon_key")
        val SUPABASE_ACCESS_TOKEN = stringPreferencesKey("supabase_access_token")
        val DEVICE_KEY = stringPreferencesKey("device_key")
    }

    val prefsFlow: Flow<PersistedTrackingPrefs> = context.trackingDataStore.data.map { prefs ->
        PersistedTrackingPrefs(
            trackingEnabled = prefs[Keys.TRACKING_ENABLED] ?: false,
            userStoppedTracking = prefs[Keys.USER_STOPPED_TRACKING] ?: false,
            floatingCounterEnabled = prefs[Keys.FLOATING_COUNTER_ENABLED] ?: false,
            counterMode = runCatching {
                CounterMode.valueOf(prefs[Keys.COUNTER_MODE] ?: CounterMode.FLOATING_PILL.name)
            }.getOrDefault(CounterMode.FLOATING_PILL),
            counterSize = runCatching {
                CounterSize.valueOf(prefs[Keys.COUNTER_SIZE] ?: CounterSize.MEDIUM.name)
            }.getOrDefault(CounterSize.MEDIUM),
            overlayTheme = runCatching {
                OverlayTheme.valueOf(prefs[Keys.OVERLAY_THEME] ?: OverlayTheme.MIDNIGHT_PURPLE.name)
            }.getOrDefault(OverlayTheme.MIDNIGHT_PURPLE),
            milestonesEnabled = prefs[Keys.MILESTONES_ENABLED] ?: true,
            overlayHapticsEnabled = prefs[Keys.OVERLAY_HAPTICS_ENABLED] ?: false,
            pillX = prefs[Keys.PILL_X] ?: 36,
            pillY = prefs[Keys.PILL_Y] ?: 220,
            pillMinimized = prefs[Keys.PILL_MINIMIZED] ?: false,
            pillOpacityPercent = prefs[Keys.PILL_OPACITY] ?: 92,
            activeProfileId = prefs[Keys.ACTIVE_PROFILE_ID]?.takeIf { it.isNotBlank() },
            activeAttributionStatus = prefs[Keys.ACTIVE_ATTRIBUTION_STATUS] ?: "UNASSIGNED",
            lastConfirmedUsername = prefs[Keys.LAST_CONFIRMED_USERNAME]?.takeIf { it.isNotBlank() },
            lastConfirmationAtMs = prefs[Keys.LAST_CONFIRMATION_AT_MS] ?: 0L,
            accountSwitchAtMs = prefs[Keys.ACCOUNT_SWITCH_AT_MS] ?: 0L,
            profileOnboardingCompleted = prefs[Keys.PROFILE_ONBOARDING_COMPLETED] ?: false,
            localOnlyMode = prefs[Keys.LOCAL_ONLY_MODE] ?: true,
            excludeUsernamesOnShare = prefs[Keys.EXCLUDE_USERNAMES_ON_SHARE] ?: true,
            supabaseUrl = prefs[Keys.SUPABASE_URL].orEmpty(),
            supabaseAnonKey = prefs[Keys.SUPABASE_ANON_KEY].orEmpty(),
            supabaseAccessToken = prefs[Keys.SUPABASE_ACCESS_TOKEN].orEmpty(),
            deviceKey = prefs[Keys.DEVICE_KEY].orEmpty()
        )
    }

    suspend fun setTrackingEnabled(enabled: Boolean) {
        context.trackingDataStore.edit { it[Keys.TRACKING_ENABLED] = enabled }
    }

    suspend fun setUserStoppedTracking(stopped: Boolean) {
        context.trackingDataStore.edit { it[Keys.USER_STOPPED_TRACKING] = stopped }
    }

    suspend fun setFloatingCounterEnabled(enabled: Boolean) {
        context.trackingDataStore.edit { it[Keys.FLOATING_COUNTER_ENABLED] = enabled }
    }

    suspend fun setCounterMode(mode: CounterMode) {
        context.trackingDataStore.edit { it[Keys.COUNTER_MODE] = mode.name }
    }

    suspend fun setCounterSize(size: CounterSize) {
        context.trackingDataStore.edit { it[Keys.COUNTER_SIZE] = size.name }
    }

    suspend fun setOverlayTheme(theme: OverlayTheme) {
        context.trackingDataStore.edit { it[Keys.OVERLAY_THEME] = theme.name }
    }

    suspend fun setMilestonesEnabled(enabled: Boolean) {
        context.trackingDataStore.edit { it[Keys.MILESTONES_ENABLED] = enabled }
    }

    suspend fun setOverlayHapticsEnabled(enabled: Boolean) {
        context.trackingDataStore.edit { it[Keys.OVERLAY_HAPTICS_ENABLED] = enabled }
    }

    suspend fun setPillPosition(x: Int, y: Int) {
        context.trackingDataStore.edit {
            it[Keys.PILL_X] = x
            it[Keys.PILL_Y] = y
        }
    }

    suspend fun setPillMinimized(minimized: Boolean) {
        context.trackingDataStore.edit { it[Keys.PILL_MINIMIZED] = minimized }
    }

    suspend fun setPillOpacity(percent: Int) {
        context.trackingDataStore.edit { it[Keys.PILL_OPACITY] = percent.coerceIn(50, 100) }
    }

    suspend fun setActiveAttribution(
        profileId: String?,
        status: String,
        confirmedUsername: String?,
        confirmedAtMs: Long?,
        switchAtMs: Long?
    ) {
        context.trackingDataStore.edit {
            it[Keys.ACTIVE_PROFILE_ID] = profileId.orEmpty()
            it[Keys.ACTIVE_ATTRIBUTION_STATUS] = status
            if (confirmedUsername != null) it[Keys.LAST_CONFIRMED_USERNAME] = confirmedUsername else it.remove(Keys.LAST_CONFIRMED_USERNAME)
            if (confirmedAtMs != null) it[Keys.LAST_CONFIRMATION_AT_MS] = confirmedAtMs
            if (switchAtMs != null) it[Keys.ACCOUNT_SWITCH_AT_MS] = switchAtMs
        }
    }

    suspend fun setProfileOnboardingCompleted(completed: Boolean) {
        context.trackingDataStore.edit { it[Keys.PROFILE_ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setLocalOnlyMode(localOnly: Boolean) {
        context.trackingDataStore.edit { it[Keys.LOCAL_ONLY_MODE] = localOnly }
    }

    suspend fun setExcludeUsernamesOnShare(exclude: Boolean) {
        context.trackingDataStore.edit { it[Keys.EXCLUDE_USERNAMES_ON_SHARE] = exclude }
    }

    suspend fun setSupabaseConfig(url: String, anonKey: String) {
        context.trackingDataStore.edit {
            it[Keys.SUPABASE_URL] = url.trim().trimEnd('/')
            it[Keys.SUPABASE_ANON_KEY] = anonKey.trim()
        }
    }

    suspend fun setSupabaseAccessToken(jwt: String) {
        context.trackingDataStore.edit {
            if (jwt.isBlank()) it.remove(Keys.SUPABASE_ACCESS_TOKEN)
            else it[Keys.SUPABASE_ACCESS_TOKEN] = jwt.trim()
        }
    }

    suspend fun getOrCreateDeviceKey(): String {
        var resolved = ""
        context.trackingDataStore.edit { prefs ->
            val existing = prefs[Keys.DEVICE_KEY].orEmpty()
            resolved = existing.ifBlank { java.util.UUID.randomUUID().toString() }
            if (existing.isBlank()) prefs[Keys.DEVICE_KEY] = resolved
        }
        return resolved
    }
}
