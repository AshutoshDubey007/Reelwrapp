package com.reelwrapped.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import androidx.core.os.BundleCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.reelwrapped.app.data.local.ReelWrappedDatabase
import com.reelwrapped.app.data.local.TrackingPreferences
import com.reelwrapped.app.overlay.FloatingCounterService
import com.reelwrapped.app.tracking.ReelsAccessibilityService
import com.reelwrapped.app.tracking.TrackingCoordinator
import com.reelwrapped.app.tracking.TrackingServiceStatus
import android.content.ComponentName as AndroidComponentName
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Coordinates low-overhead, event-driven AppWidget refreshes using authoritative Room + DataStore state.
 * Uses Android 12+ SizeF multi-layout mapping so resizing widgets updates layouts cleanly without polling,
 * plus a non-waking midnight rollover WorkManager schedule while widgets are pinned.
 */
object WidgetRefreshCoordinator {

    private const val MIDNIGHT_WORK_NAME = "wrappiz_widget_midnight_rollover"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var scheduledJob: Job? = null

    private val providerEntries: List<Pair<WrappizWidgetType, Class<out AppWidgetProvider>>> = listOf(
        WrappizWidgetType.DAILY_COUNTER to WrappizDailyCounterWidgetProvider::class.java,
        WrappizWidgetType.DAILY_SCROLL_TIME to WrappizScrollTimeWidgetProvider::class.java,
        WrappizWidgetType.DAILY_OVERVIEW to WrappizDailyOverviewWidgetProvider::class.java,
        WrappizWidgetType.WEEKLY_ACTIVITY to WrappizWeeklyWidgetProvider::class.java,
        WrappizWidgetType.SCROLL_DNA to WrappizScrollDnaWidgetProvider::class.java,
        WrappizWidgetType.MONTHLY_WRAPPED to WrappizMonthlyWrappedWidgetProvider::class.java,
        WrappizWidgetType.MINIMAL_COUNTER to WrappizMinimalCounterWidgetProvider::class.java,
        WrappizWidgetType.AD_EXPOSURE to WrappizAdExposureWidgetProvider::class.java,
        WrappizWidgetType.DAILY_STREAK to WrappizStreakWidgetProvider::class.java,
        WrappizWidgetType.QUICK_INSIGHTS to WrappizQuickInsightsWidgetProvider::class.java
    )

    fun hasAnyPinnedWidgets(context: Context): Boolean {
        val mgr = runCatching { AppWidgetManager.getInstance(context) }.getOrNull() ?: return false
        return providerEntries.any { (_, cls) ->
            val ids = runCatching { mgr.getAppWidgetIds(ComponentName(context, cls)) }.getOrNull() ?: intArrayOf()
            ids.isNotEmpty()
        }
    }

    fun providerClassFor(type: WrappizWidgetType): Class<out AppWidgetProvider> =
        providerEntries.firstOrNull { it.first == type }?.second ?: WrappizDailyCounterWidgetProvider::class.java

    fun scheduleRefresh(
        context: Context,
        coalesceMs: Long = 2_000L,
        isAccessibilityConnected: Boolean? = null,
        liveStatusOverride: TrackingServiceStatus? = null
    ) {
        val appCtx = context.applicationContext
        if (!hasAnyPinnedWidgets(appCtx)) return
        scheduledJob?.cancel()
        scheduledJob = scope.launch {
            if (coalesceMs > 0L) delay(coalesceMs)
            refreshNow(appCtx, isAccessibilityConnected, liveStatusOverride)
        }
    }

    fun refreshNowAsync(
        context: Context,
        isAccessibilityConnected: Boolean? = null,
        liveStatusOverride: TrackingServiceStatus? = null
    ) {
        val appCtx = context.applicationContext
        scope.launch {
            refreshNow(appCtx, isAccessibilityConnected, liveStatusOverride)
        }
    }

    suspend fun refreshNow(
        context: Context,
        isAccessibilityConnected: Boolean? = null,
        liveStatusOverride: TrackingServiceStatus? = null
    ) {
        val appCtx = context.applicationContext
        val mgr = runCatching { AppWidgetManager.getInstance(appCtx) }.getOrNull() ?: return
        val activeGroups = providerEntries.mapNotNull { (type, cls) ->
            val ids = runCatching { mgr.getAppWidgetIds(ComponentName(appCtx, cls)) }.getOrNull() ?: intArrayOf()
            if (ids.isEmpty()) null else Triple(type, cls, ids)
        }
        if (activeGroups.isEmpty()) {
            cancelMidnightRollover(appCtx)
            return
        }

        val db = ReelWrappedDatabase.open(appCtx, "reelwrapped_poc.db")
        try {
            val prefs = TrackingPreferences(appCtx)
            val resolvedConnected = isAccessibilityConnected ?: isAccessibilityEnabledInSettings(appCtx)
            val snapshot = WidgetDataRepository.loadSnapshot(
                context = appCtx,
                db = db,
                preferences = prefs,
                isAccessibilityConnected = resolvedConnected,
                liveStatusOverride = liveStatusOverride
            )
            activeGroups.forEach { (type, _, ids) ->
                ids.forEach { appWidgetId ->
                    updateSingleWidget(appCtx, mgr, appWidgetId, type, snapshot)
                }
            }
            scheduleNextMidnightRollover(appCtx)
        } catch (_: Throwable) {
        } finally {
            runCatching { db.close() }
        }
    }

    private fun isAccessibilityEnabledInSettings(context: Context): Boolean = runCatching {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return@runCatching false
        val expected = AndroidComponentName(context, ReelsAccessibilityService::class.java)
        enabled.split(':').any { entry ->
            AndroidComponentName.unflattenFromString(entry) == expected
        }
    }.getOrDefault(false)

    internal fun updateSingleWidget(
        context: Context,
        mgr: AppWidgetManager,
        appWidgetId: Int,
        fallbackType: WrappizWidgetType,
        snapshot: WidgetStatsSnapshot
    ) {
        val cfg = WidgetConfigStore.getConfig(context, appWidgetId, fallbackType)
        val options = runCatching { mgr.getAppWidgetOptions(appWidgetId) }.getOrNull()
        val reportedSizes = extractReportedSizes(options)
        val (fallbackW, fallbackH) = resolveFallbackDimensionsDp(fallbackType, options)
        val remoteViews = WrappizWidgetRenderer.buildSizeMappedRemoteViews(
            context = context,
            config = cfg,
            stats = snapshot,
            reportedSizes = reportedSizes,
            fallbackWidthDp = fallbackW,
            fallbackHeightDp = fallbackH
        )
        runCatching { mgr.updateAppWidget(appWidgetId, remoteViews) }
    }

    private fun extractReportedSizes(options: Bundle?): List<SizeF>? {
        if (options == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return runCatching {
            BundleCompat.getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
        }.getOrNull()
    }

    private fun resolveFallbackDimensionsDp(
        fallbackType: WrappizWidgetType,
        options: Bundle?
    ): Pair<Int, Int> {
        val (defaultW, defaultH) = when (fallbackType) {
            WrappizWidgetType.MINIMAL_COUNTER -> 110 to 56
            WrappizWidgetType.DAILY_SCROLL_TIME -> 150 to 62
            WrappizWidgetType.DAILY_OVERVIEW -> 280 to 64
            WrappizWidgetType.WEEKLY_ACTIVITY, WrappizWidgetType.MONTHLY_WRAPPED -> 280 to 132
            WrappizWidgetType.QUICK_INSIGHTS -> 300 to 210
            else -> 160 to 140
        }
        val minW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
        val maxW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0) ?: 0
        val minH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
        val maxH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
        val resolvedW = maxOf(minW, maxW).takeIf { it >= 44 } ?: defaultW
        val resolvedH = maxOf(minH, maxH).takeIf { it >= 44 } ?: defaultH
        return resolvedW to resolvedH
    }

    internal fun scheduleNextMidnightRollover(context: Context) {
        runCatching {
            val zone = ZoneId.systemDefault()
            val now = ZonedDateTime.now(zone)
            val nextMidnight = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).plusSeconds(15)
            val delayMs = Duration.between(now, nextMidnight).toMillis().coerceIn(60_000L, 90_000_000L)
            val req = OneTimeWorkRequestBuilder<WidgetMidnightRefreshWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                MIDNIGHT_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                req
            )
        }
    }

    private fun cancelMidnightRollover(context: Context) {
        runCatching {
            WorkManager.getInstance(context).cancelUniqueWork(MIDNIGHT_WORK_NAME)
        }
    }

    fun requestPinWidget(context: Context, pendingConfig: WidgetConfig): Boolean {
        val mgr = AppWidgetManager.getInstance(context)
        if (!mgr.isRequestPinAppWidgetSupported) return false
        WidgetConfigStore.savePendingPinConfig(context, pendingConfig)
        val callback = Intent(context, WidgetPinSuccessReceiver::class.java).apply {
            putExtra("widgetType", pendingConfig.widgetType.storageKey)
        }
        val successPi = PendingIntent.getBroadcast(
            context,
            pendingConfig.widgetType.ordinal + 500,
            callback,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return mgr.requestPinAppWidget(
            ComponentName(context, providerClassFor(pendingConfig.widgetType)),
            null,
            successPi
        )
    }
}

class WidgetMidnightRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        WidgetRefreshCoordinator.refreshNow(applicationContext)
        return Result.success()
    }
}

class WidgetDateChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_DATE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            if (!WidgetRefreshCoordinator.hasAnyPinnedWidgets(context)) return
            val pending: PendingResult? = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    WidgetRefreshCoordinator.refreshNow(context.applicationContext)
                } finally {
                    pending?.finish()
                }
            }
        }
    }
}

class WidgetPinSuccessReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val type = WrappizWidgetType.fromKey(intent?.getStringExtra("widgetType"))
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            WidgetConfigStore.getConfig(context, id, type)
        }
        WidgetRefreshCoordinator.refreshNowAsync(context)
    }
}

abstract class BaseWrappizWidgetProvider(
    private val defaultType: WrappizWidgetType
) : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending: PendingResult? = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                WidgetRefreshCoordinator.refreshNow(context.applicationContext)
            } finally {
                pending?.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val pending: PendingResult? = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                WidgetRefreshCoordinator.refreshNow(context.applicationContext)
            } finally {
                pending?.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        WidgetConfigStore.deleteConfigs(context, appWidgetIds)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        if (!WidgetRefreshCoordinator.hasAnyPinnedWidgets(context)) {
            runCatching { WorkManager.getInstance(context).cancelUniqueWork("wrappiz_widget_midnight_rollover") }
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetRefreshCoordinator.refreshNowAsync(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            WrappizWidgetRenderer.ACTION_REFRESH_WIDGET -> {
                WidgetRefreshCoordinator.refreshNowAsync(context)
            }
            WrappizWidgetRenderer.ACTION_TOGGLE_TRACKING -> {
                val pending: PendingResult? = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val appCtx = context.applicationContext
                        val handled = TrackingCoordinator.stopFromWidget()
                        if (!handled) {
                            runCatching {
                                val prefs = TrackingPreferences(appCtx)
                                prefs.setUserStoppedTracking(true)
                                prefs.setTrackingEnabled(false)
                            }
                            ReelsAccessibilityService.requestDisableSelf()
                        }
                        runCatching { appCtx.stopService(Intent(appCtx, FloatingCounterService::class.java)) }
                        Handler(Looper.getMainLooper()).post {
                            runCatching {
                                Toast.makeText(
                                    appCtx,
                                    "WrappiZ tracking & accessibility turned off",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        WidgetRefreshCoordinator.refreshNow(
                            context = appCtx,
                            isAccessibilityConnected = false,
                            liveStatusOverride = TrackingServiceStatus.STOPPED
                        )
                    } finally {
                        pending?.finish()
                    }
                }
            }
        }
    }
}

class WrappizDailyCounterWidgetProvider : BaseWrappizWidgetProvider(WrappizWidgetType.DAILY_COUNTER)
class WrappizScrollTimeWidgetProvider : BaseWrappizWidgetProvider(WrappizWidgetType.DAILY_SCROLL_TIME)
class WrappizDailyOverviewWidgetProvider : BaseWrappizWidgetProvider(WrappizWidgetType.DAILY_OVERVIEW)
class WrappizWeeklyWidgetProvider : BaseWrappizWidgetProvider(WrappizWidgetType.WEEKLY_ACTIVITY)
class WrappizScrollDnaWidgetProvider : BaseWrappizWidgetProvider(WrappizWidgetType.SCROLL_DNA)
class WrappizMonthlyWrappedWidgetProvider : BaseWrappizWidgetProvider(WrappizWidgetType.MONTHLY_WRAPPED)
class WrappizMinimalCounterWidgetProvider : BaseWrappizWidgetProvider(WrappizWidgetType.MINIMAL_COUNTER)
class WrappizAdExposureWidgetProvider : BaseWrappizWidgetProvider(WrappizWidgetType.AD_EXPOSURE)
class WrappizStreakWidgetProvider : BaseWrappizWidgetProvider(WrappizWidgetType.DAILY_STREAK)
class WrappizQuickInsightsWidgetProvider : BaseWrappizWidgetProvider(WrappizWidgetType.QUICK_INSIGHTS)
