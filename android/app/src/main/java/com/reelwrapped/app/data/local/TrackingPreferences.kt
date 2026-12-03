package com.reelwrapped.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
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
    val counterMode: CounterMode = CounterMode.FLOATING_PILL,
    val counterSize: CounterSize = CounterSize.MEDIUM,
    val overlayTheme: OverlayTheme = OverlayTheme.MIDNIGHT_PURPLE,
    val milestonesEnabled: Boolean = true,
    val overlayHapticsEnabled: Boolean = false,
    val pillX: Int = 36,
    val pillY: Int = 220,
    val pillMinimized: Boolean = false,
    val pillOpacityPercent: Int = 92
)

@Singleton
class TrackingPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val TRACKING_ENABLED = booleanPreferencesKey("tracking_enabled")
        val COUNTER_MODE = stringPreferencesKey("counter_mode")
        val COUNTER_SIZE = stringPreferencesKey("counter_size")
        val OVERLAY_THEME = stringPreferencesKey("overlay_theme")
        val MILESTONES_ENABLED = booleanPreferencesKey("milestones_enabled")
        val OVERLAY_HAPTICS_ENABLED = booleanPreferencesKey("overlay_haptics_enabled")
        val PILL_X = intPreferencesKey("pill_x")
        val PILL_Y = intPreferencesKey("pill_y")
        val PILL_MINIMIZED = booleanPreferencesKey("pill_minimized")
        val PILL_OPACITY = intPreferencesKey("pill_opacity")
    }

    val prefsFlow: Flow<PersistedTrackingPrefs> = context.trackingDataStore.data.map { prefs ->
        PersistedTrackingPrefs(
            trackingEnabled = prefs[Keys.TRACKING_ENABLED] ?: false,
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
            pillOpacityPercent = prefs[Keys.PILL_OPACITY] ?: 92
        )
    }

    suspend fun setTrackingEnabled(enabled: Boolean) {
        context.trackingDataStore.edit { it[Keys.TRACKING_ENABLED] = enabled }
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
}
