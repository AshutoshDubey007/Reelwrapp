package com.reelwrapped.app.widget

import android.content.Context
import com.reelwrapped.app.ui.theme.ThemeId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * Independent per-appWidgetId configuration persistence using SharedPreferences.
 * Synchronous reads ensure AppWidgetProvider.onUpdate & boot restoration run reliably without blocking.
 * Deleting a widget removes only its presentation config and never deletes Room tracking history.
 */
object WidgetConfigStore {

    private const val PREFS_NAME = "wrappiz_widget_configs"
    private const val KEY_PREFIX = "widget_"
    private const val KEY_PENDING_PREFIX = "pending_type_"

    private val _configsFlow = MutableStateFlow<Map<Int, WidgetConfig>>(emptyMap())
    val configsFlow: StateFlow<Map<Int, WidgetConfig>> = _configsFlow.asStateFlow()

    fun getAllConfigs(context: Context): Map<Int, WidgetConfig> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val out = linkedMapOf<Int, WidgetConfig>()
        prefs.all.forEach { (k, v) ->
            if (k.startsWith(KEY_PREFIX) && v is String) {
                val id = k.removePrefix(KEY_PREFIX).toIntOrNull() ?: return@forEach
                decodeConfig(id, v)?.let { out[id] = it }
            }
        }
        _configsFlow.value = out.toMap()
        return out
    }

    fun getConfig(context: Context, appWidgetId: Int, fallbackType: WrappizWidgetType): WidgetConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString("$KEY_PREFIX$appWidgetId", null)
        if (raw != null) {
            decodeConfig(appWidgetId, raw)?.let { return it }
        }
        // Check if Widget Studio queued a pending pin configuration for this widget type
        val pendingRaw = prefs.getString("$KEY_PENDING_PREFIX${fallbackType.storageKey}", null)
        if (pendingRaw != null) {
            val decoded = decodeConfig(appWidgetId, pendingRaw)?.copy(
                appWidgetId = appWidgetId,
                widgetType = fallbackType,
                updatedAtMs = System.currentTimeMillis()
            )
            if (decoded != null) {
                prefs.edit().remove("$KEY_PENDING_PREFIX${fallbackType.storageKey}").apply()
                saveConfig(context, decoded)
                return decoded
            }
        }
        return WidgetConfig(
            appWidgetId = appWidgetId,
            widgetType = fallbackType,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun saveConfig(context: Context, config: WidgetConfig) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val normalized = config.copy(
            backgroundOpacityPercent = config.backgroundOpacityPercent.coerceIn(30, 100),
            illustrationScalePercent = config.illustrationScalePercent.coerceIn(70, 120),
            updatedAtMs = System.currentTimeMillis()
        )
        prefs.edit().putString("$KEY_PREFIX${normalized.appWidgetId}", encodeConfig(normalized)).apply()
        refreshFlow(context)
    }

    fun savePendingPinConfig(context: Context, config: WidgetConfig) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("$KEY_PENDING_PREFIX${config.widgetType.storageKey}", encodeConfig(config.copy(appWidgetId = 0)))
            .apply()
    }

    fun deleteConfigs(context: Context, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ed = prefs.edit()
        appWidgetIds.forEach { id -> ed.remove("$KEY_PREFIX$id") }
        ed.apply()
        refreshFlow(context)
    }

    fun encodeConfig(config: WidgetConfig): String = JSONObject().apply {
        put("appWidgetId", config.appWidgetId)
        put("widgetType", config.widgetType.storageKey)
        put("inheritAppTheme", config.inheritAppTheme)
        put("themeId", config.themeId.storageKey)
        put("shape", config.shape.storageKey)
        put("backgroundStyle", config.backgroundStyle.storageKey)
        put("backgroundOpacityPercent", config.backgroundOpacityPercent.coerceIn(30, 100))
        if (!config.accentHexOverride.isNullOrBlank()) {
            put("accentHexOverride", config.accentHexOverride)
        }
        put("showDuration", config.showDuration)
        put("showComparison", config.showComparison)
        put("showTrackingStatus", config.showTrackingStatus)
        put("showQuickToggle", config.showQuickToggle)
        put("density", config.density.storageKey)
        put("privacyMode", config.privacyMode)
        put("illustrationMode", config.illustrationMode.storageKey)
        put("illustrationPosition", config.illustrationPosition.storageKey)
        put("illustrationScalePercent", config.illustrationScalePercent.coerceIn(70, 120))
        put("updatedAtMs", config.updatedAtMs)
    }.toString()

    fun decodeConfig(appWidgetId: Int, jsonRaw: String): WidgetConfig? = runCatching {
        val obj = JSONObject(jsonRaw)
        WidgetConfig(
            appWidgetId = appWidgetId,
            widgetType = WrappizWidgetType.fromKey(obj.optString("widgetType")),
            inheritAppTheme = obj.optBoolean("inheritAppTheme", false),
            themeId = ThemeId.fromKey(obj.optString("themeId")),
            shape = WidgetShape.fromKey(obj.optString("shape")),
            backgroundStyle = WidgetBackgroundStyle.fromKey(obj.optString("backgroundStyle")),
            backgroundOpacityPercent = obj.optInt("backgroundOpacityPercent", 95).coerceIn(30, 100),
            accentHexOverride = obj.optString("accentHexOverride", "").takeIf { it.isNotBlank() },
            showDuration = obj.optBoolean("showDuration", true),
            showComparison = obj.optBoolean("showComparison", true),
            showTrackingStatus = obj.optBoolean("showTrackingStatus", true),
            showQuickToggle = obj.optBoolean("showQuickToggle", true),
            density = WidgetDensity.fromKey(obj.optString("density")),
            privacyMode = obj.optBoolean("privacyMode", false),
            illustrationMode = WidgetIllustrationMode.fromKey(obj.optString("illustrationMode")),
            illustrationPosition = WidgetIllustrationPosition.fromKey(obj.optString("illustrationPosition")),
            illustrationScalePercent = obj.optInt("illustrationScalePercent", 100).coerceIn(70, 120),
            updatedAtMs = obj.optLong("updatedAtMs", 0L)
        )
    }.getOrNull()

    private fun refreshFlow(context: Context) {
        getAllConfigs(context)
    }
}
