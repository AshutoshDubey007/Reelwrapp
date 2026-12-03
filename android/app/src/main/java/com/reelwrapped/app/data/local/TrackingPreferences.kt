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
    SMALL("Small", 11f, 22, 10),
    MEDIUM("Medium", 13f, 28, 14),
    LARGE("Large", 15f, 34, 18)
}

data class PersistedTrackingPrefs(
    val trackingEnabled: Boolean = false,
    val counterMode: CounterMode = CounterMode.FLOATING_PILL,
    val counterSize: CounterSize = CounterSize.MEDIUM,
    val pillX: Int = 36,
    val pillY: Int = 220,
    val pillMinimized: Boolean = false
)

@Singleton
class TrackingPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val TRACKING_ENABLED = booleanPreferencesKey("tracking_enabled")
        val COUNTER_MODE = stringPreferencesKey("counter_mode")
        val COUNTER_SIZE = stringPreferencesKey("counter_size")
        val PILL_X = intPreferencesKey("pill_x")
        val PILL_Y = intPreferencesKey("pill_y")
        val PILL_MINIMIZED = booleanPreferencesKey("pill_minimized")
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
            pillX = prefs[Keys.PILL_X] ?: 36,
            pillY = prefs[Keys.PILL_Y] ?: 220,
            pillMinimized = prefs[Keys.PILL_MINIMIZED] ?: false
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

    suspend fun setPillPosition(x: Int, y: Int) {
        context.trackingDataStore.edit {
            it[Keys.PILL_X] = x
            it[Keys.PILL_Y] = y
        }
    }

    suspend fun setPillMinimized(minimized: Boolean) {
        context.trackingDataStore.edit { it[Keys.PILL_MINIMIZED] = minimized }
    }
}
