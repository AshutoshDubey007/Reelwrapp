package com.reelwrapped.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.reelwrapped.app.data.local.TrackingPreferences
import com.reelwrapped.app.ui.screens.WidgetStudioScreen
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeVariant
import com.reelwrapped.app.ui.theme.WrappizTheme

/**
 * Official Android AppWidget configuration activity (android:configure).
 * Lets users customise any newly added or existing pinned home screen widget before/after placement.
 */
class WrappizWidgetConfigureActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        setResult(RESULT_CANCELED)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)
        val detectedType = resolveTypeFromProviderClassName(info?.provider?.className)
        val prefs = TrackingPreferences(this)

        setContent {
            val prefsState by prefs.prefsFlow.collectAsState(initial = null)
            val appThemeId = ThemeId.fromKey(prefsState?.appThemeId)
            val variant = ThemeVariant.fromKey(prefsState?.themeVariant)

            WrappizTheme(
                themeId = appThemeId,
                variant = variant,
                decorativeAnimations = prefsState?.decorativeAnimationsEnabled ?: true
            ) {
                WidgetStudioScreen(
                    appThemeId = appThemeId,
                    realStatsSnapshot = null,
                    initialAppWidgetId = appWidgetId,
                    initialWidgetType = detectedType,
                    isConfigureActivity = true,
                    onConfigurationSaved = {
                        WidgetRefreshCoordinator.refreshNowAsync(this@WrappizWidgetConfigureActivity)
                        setResult(
                            RESULT_OK,
                            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        )
                        finish()
                    },
                    onBack = { finish() }
                )
            }
        }
    }

    private fun resolveTypeFromProviderClassName(className: String?): WrappizWidgetType {
        return when {
            className == null -> WrappizWidgetType.DAILY_COUNTER
            className.contains("ScrollTime") -> WrappizWidgetType.DAILY_SCROLL_TIME
            className.contains("DailyOverview") -> WrappizWidgetType.DAILY_OVERVIEW
            className.contains("Weekly") -> WrappizWidgetType.WEEKLY_ACTIVITY
            className.contains("ScrollDna") -> WrappizWidgetType.SCROLL_DNA
            className.contains("MonthlyWrapped") -> WrappizWidgetType.MONTHLY_WRAPPED
            className.contains("MinimalCounter") -> WrappizWidgetType.MINIMAL_COUNTER
            className.contains("AdExposure") -> WrappizWidgetType.AD_EXPOSURE
            className.contains("Streak") -> WrappizWidgetType.DAILY_STREAK
            className.contains("QuickInsights") -> WrappizWidgetType.QUICK_INSIGHTS
            else -> WrappizWidgetType.DAILY_COUNTER
        }
    }
}
