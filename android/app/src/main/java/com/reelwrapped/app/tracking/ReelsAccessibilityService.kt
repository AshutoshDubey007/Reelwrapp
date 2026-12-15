package com.reelwrapped.app.tracking

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.ContextCompat
import com.reelwrapped.app.BuildConfig
import com.reelwrapped.app.domain.model.CounterMode
import com.reelwrapped.app.overlay.ScrollIslandController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import javax.inject.Inject

@AndroidEntryPoint
class ReelsAccessibilityService : AccessibilityService() {

    @Inject
    lateinit var coordinator: TrackingCoordinator

    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var overlayJob: Job? = null
    private var pendingDetachJob: Job? = null
    private var overlayWatchdogJob: Job? = null
    private var scrollIsland: ScrollIslandController? = null
    private var screenReceiverRegistered = false
    private var lastContentEventAtMs = 0L
    private var lastScrollEventAtMs = 0L
    private var lastDebugNodeLogAtMs = 0L
    private var lastOverlayRequestedVisible = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                lastOverlayRequestedVisible = false
                pendingDetachJob?.cancel()
                pendingDetachJob = null
                overlayWatchdogJob?.cancel()
                overlayWatchdogJob = null
                scrollIsland?.detach(requestedVisible = false)
                coordinator.onScreenLocked()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "onServiceConnected: ReelsAccessibilityService bound")
        activeInstanceRef = WeakReference(this)
        // Ensure zero duplicate overlays if the OS rebinds the service
        scrollIsland?.detach(requestedVisible = false)
        if (!screenReceiverRegistered) {
            ContextCompat.registerReceiver(
                this,
                screenReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            screenReceiverRegistered = true
        }
        scrollIsland = ScrollIslandController(
            context = this,
            onTogglePause = { coordinator.togglePause() },
            onToggleBubble = { coordinator.togglePillMinimized() },
            onPositionSaved = { x, y -> coordinator.savePillPosition(x, y) },
            onStatusChanged = { st, req -> coordinator.setOverlayAttachmentStatus(st, req) },
            onError = { err -> coordinator.recordRuntimeError(err) }
        )
        coordinator.setAccessibilityConnected(true)
        observeOverlayState()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        val now = System.currentTimeMillis()
        val isContentChanged = event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED

        // Ignore Accessibility events emitted by our own Scroll Island overlay window
        if (pkg == packageName) return

        // Payment-app, privacy & dormant-standby guard: never touch rootInActiveWindow or event.source outside Instagram!
        if (pkg != "com.instagram.android") {
            val cur = coordinator.liveStatus.value
            if (cur.trackingState != TrackingState.OUTSIDE_INSTAGRAM || cur.detectedScreen != InstagramScreen.OUTSIDE_INSTAGRAM) {
                coordinator.onAccessibilitySignal(
                    AccessibilitySignal(
                        packageName = pkg,
                        eventType = event.eventType,
                        timestampMs = now
                    )
                )
            }
            return
        }

        val live = coordinator.liveStatus.value
        val curState = live.trackingState
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            lastScrollEventAtMs = now
        }
        if (ReelsEventThrottle.shouldSkipHotEvent(
                trackingState = curState,
                isPaused = live.isPaused,
                uiInspectorEnabled = live.uiInspectorEnabled,
                eventType = event.eventType,
                fromIndex = event.fromIndex,
                toIndex = event.toIndex,
                nowMs = now
            )
        ) {
            return
        }
        if (isContentChanged) {
            lastContentEventAtMs = now
        }

        val rawRoot = rootInActiveWindow
        val rootInfo = if (rawRoot?.packageName?.toString() == packageName) null else rawRoot
        val displayBounds = resources.displayMetrics
        val srcNode = event.source
        val sourceViewId = srcNode?.viewIdResourceName
        val sourceClassName = srcNode?.className?.toString() ?: event.className?.toString()
        val isScrollableSource = srcNode?.isScrollable == true
        val visited = intArrayOf(0)
        val useFastReelsPath = curState == TrackingState.REEL_ACTIVE &&
            !live.uiInspectorEnabled &&
            (isContentChanged || event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED)
        val fastPathDepth = if (useFastReelsPath) 14 else MAX_DEPTH
        val fastPathNodes = if (useFastReelsPath) 110 else MAX_NODES
        val snapshot = rootInfo?.let {
            toSnapshot(it, displayBounds.widthPixels, displayBounds.heightPixels, depth = 0, visited = visited, maxDepth = fastPathDepth, maxNodes = fastPathNodes)
        }

        if (BuildConfig.DEBUG) {
            Log.d(
                TAG,
                "IG event type=${event.eventType} src=$sourceViewId cls=${sourceClassName?.substringAfterLast('.')} from=${event.fromIndex} to=${event.toIndex} y=${event.scrollY} dx=${event.scrollDeltaX} dy=${event.scrollDeltaY} nodes=${visited[0]}"
            )
        }
        val screenNow = coordinator.liveStatus.value.detectedScreen
        val safeNonPrivateScreen = screenNow != InstagramScreen.INSTAGRAM_DIRECT_MESSAGES &&
            screenNow != InstagramScreen.INSTAGRAM_CONVERSATION
        if (safeNonPrivateScreen && snapshot != null && coordinator.liveStatus.value.uiInspectorEnabled) {
            coordinator.updateUiDump(formatDump(snapshot))
        }

        coordinator.onAccessibilitySignal(
            AccessibilitySignal(
                packageName = pkg,
                eventType = event.eventType,
                timestampMs = now,
                windowClassName = event.className?.toString(),
                sourceViewId = sourceViewId,
                sourceClassName = sourceClassName,
                isScrollableSource = isScrollableSource,
                fromIndex = event.fromIndex,
                toIndex = event.toIndex,
                scrollY = event.scrollY,
                scrollDeltaX = event.scrollDeltaX,
                scrollDeltaY = event.scrollDeltaY,
                clickedLabel = null,
                rootNode = snapshot
            )
        )
    }

    override fun onInterrupt() {
        Log.w(TAG, "onInterrupt: AccessibilityService interrupted")
        lastOverlayRequestedVisible = false
        overlayWatchdogJob?.cancel()
        overlayWatchdogJob = null
        activeInstanceRef = WeakReference(null)
        coordinator.onServiceDisconnected(System.currentTimeMillis())
        scrollIsland?.detach(requestedVisible = false)
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "onDestroy: AccessibilityService destroyed")
        lastOverlayRequestedVisible = false
        overlayWatchdogJob?.cancel()
        overlayWatchdogJob = null
        if (screenReceiverRegistered) {
            try {
                unregisterReceiver(screenReceiver)
            } catch (_: Throwable) {
            }
            screenReceiverRegistered = false
        }
        activeInstanceRef = WeakReference(null)
        coordinator.onServiceDisconnected(System.currentTimeMillis())
        scrollIsland?.detach(requestedVisible = false)
        scrollIsland = null
        mainScope.cancel()
    }

    private fun ensureOverlayForegroundWatchdog() {
        if (overlayWatchdogJob?.isActive == true) return
        overlayWatchdogJob = mainScope.launch {
            val pm = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            while (lastOverlayRequestedVisible) {
                delay(350L)
                if (!lastOverlayRequestedVisible) break
                if (pm != null && !pm.isInteractive) {
                    lastOverlayRequestedVisible = false
                    pendingDetachJob?.cancel()
                    pendingDetachJob = null
                    scrollIsland?.detach(requestedVisible = false)
                    break
                }
                if (coordinator.liveStatus.value.testOverlayEnabled) continue
                // Only inspect the active window's packageName while Scroll Island is visible,
                // because android:packageNames="com.instagram.android" filters out Home/GPay/IRCTC events.
                val fgPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
                if (shouldHideOverlayForForegroundPackage(fgPkg, packageName)) {
                    lastOverlayRequestedVisible = false
                    pendingDetachJob?.cancel()
                    pendingDetachJob = null
                    scrollIsland?.detach(requestedVisible = false)
                    coordinator.onAccessibilitySignal(
                        AccessibilitySignal(
                            packageName = fgPkg,
                            eventType = AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                            timestampMs = System.currentTimeMillis()
                        )
                    )
                    break
                }
            }
            overlayWatchdogJob = null
        }
    }

    private fun observeOverlayState() {
        overlayJob?.cancel()
        overlayJob = mainScope.launch {
            coordinator.liveStatus.collect { status ->
                val shouldShow = shouldShowScrollIsland(status)

                if (shouldShow) {
                    pendingDetachJob?.cancel()
                    pendingDetachJob = null
                    lastOverlayRequestedVisible = true
                    scrollIsland?.render(status, true)
                    if (!status.testOverlayEnabled) {
                        ensureOverlayForegroundWatchdog()
                    }
                } else {
                    if (shouldDetachOverlayImmediately(status)) {
                        pendingDetachJob?.cancel()
                        pendingDetachJob = null
                        overlayWatchdogJob?.cancel()
                        overlayWatchdogJob = null
                        if (lastOverlayRequestedVisible) {
                            lastOverlayRequestedVisible = false
                            scrollIsland?.render(status, false)
                        }
                    } else if (lastOverlayRequestedVisible && pendingDetachJob == null) {
                        val latestStatus = status
                        pendingDetachJob = mainScope.launch {
                            delay(450L)
                            pendingDetachJob = null
                            if (!shouldShowScrollIsland(coordinator.liveStatus.value)) {
                                lastOverlayRequestedVisible = false
                                overlayWatchdogJob?.cancel()
                                overlayWatchdogJob = null
                                scrollIsland?.render(latestStatus, false)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun toSnapshot(
        node: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int,
        depth: Int,
        visited: IntArray,
        maxDepth: Int = MAX_DEPTH,
        maxNodes: Int = MAX_NODES
    ): AccessibilityNodeSnapshot? {
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (depth > 0 && rect.width() > 0 && rect.height() > 0) {
            if (rect.right <= -10 || rect.left >= screenW + 10 || rect.bottom <= -10 || rect.top >= screenH + 10) {
                return null
            }
        }

        visited[0]++
        val isFullScreen = rect.width() >= (screenW * 0.80f) && rect.height() >= (screenH * 0.62f)

        val children = if (depth < maxDepth && visited[0] < maxNodes) {
            // Walk top-most container layers (Fragment stacks / modal overlays) in reverse Z-order
            // so a foreground Reel Viewer pushed over Home/Explore/Profile is never truncated by MAX_NODES.
            val indices = if (depth <= 4 && node.childCount in 2..8) {
                (node.childCount - 1) downTo 0
            } else {
                0 until node.childCount
            }
            indices.mapNotNull { i ->
                if (visited[0] >= maxNodes) null
                else node.getChild(i)?.let { toSnapshot(it, screenW, screenH, depth + 1, visited, maxDepth, maxNodes) }
            }
        } else {
            emptyList()
        }

        return AccessibilityNodeSnapshot(
            className = node.className?.toString(),
            viewIdResourceName = node.viewIdResourceName,
            text = node.text?.toString(),
            contentDescription = node.contentDescription?.toString(),
            isScrollable = node.isScrollable,
            isFullScreenBounds = isFullScreen,
            isEditable = node.isEditable,
            isVisibleToUser = node.isVisibleToUser,
            isSelected = node.isSelected,
            isChecked = if (Build.VERSION.SDK_INT >= 36) {
                node.checked == AccessibilityNodeInfo.CHECKED_STATE_TRUE
            } else {
                @Suppress("DEPRECATION")
                node.isChecked
            },
            isCheckable = node.isCheckable,
            boundsLeft = rect.left,
            boundsTop = rect.top,
            boundsRight = rect.right,
            boundsBottom = rect.bottom,
            viewportWidth = screenW,
            viewportHeight = screenH,
            children = children
        )
    }

    private fun formatDump(root: AccessibilityNodeSnapshot): String {
        val sb = StringBuilder()
        root.flatten().take(60).forEach { n ->
            val cls = n.className?.substringAfterLast('.') ?: "?"
            val id = n.viewIdResourceName?.substringAfter(":id/") ?: ""
            val txt = n.text?.take(32)?.replace("\n", " ") ?: ""
            val desc = n.contentDescription?.take(32)?.replace("\n", " ") ?: ""
            if (id.isNotBlank() || txt.isNotBlank() || desc.isNotBlank() || n.isScrollable) {
                sb.append(cls)
                if (id.isNotBlank()) sb.append(" #$id")
                if (n.isScrollable) sb.append(" [SCROLL]")
                if (txt.isNotBlank()) sb.append(" txt=\"$txt\"")
                if (desc.isNotBlank()) sb.append(" desc=\"$desc\"")
                sb.append('\n')
            }
        }
        return sb.toString().ifBlank { "(Empty node dump)" }
    }

    companion object {
        private const val TAG = "ReelWrappedAcc"
        private const val MAX_DEPTH = 30
        private const val MAX_NODES = 420
        @Volatile
        private var activeInstanceRef: WeakReference<ReelsAccessibilityService> = WeakReference(null)

        /**
         * Invoked strictly on explicit user-controlled Stop Tracking interaction.
         * Detaches any visible Scroll Island immediately and disables the AccessibilityService
         * via the official Android API without altering payment-app checks automatically.
         */
        fun requestDisableSelf(): Boolean {
            val svc = activeInstanceRef.get() ?: return false
            svc.mainScope.launch(Dispatchers.Main.immediate) {
                svc.lastOverlayRequestedVisible = false
                svc.pendingDetachJob?.cancel()
                svc.pendingDetachJob = null
                svc.overlayWatchdogJob?.cancel()
                svc.overlayWatchdogJob = null
                svc.scrollIsland?.detach(requestedVisible = false)
                runCatching { svc.disableSelf() }
                Log.i(TAG, "disableSelf() executed via explicit user Stop Tracking action")
            }
            return true
        }

        fun shouldHideOverlayForForegroundPackage(fgPackageName: String?, ownPackageName: String): Boolean {
            if (fgPackageName.isNullOrBlank()) return true
            if (fgPackageName == ownPackageName) return false
            return fgPackageName != "com.instagram.android"
        }

        fun shouldDetachOverlayImmediately(status: LiveTrackingStatus): Boolean {
            return !status.trackingEnabled ||
                status.isPaused ||
                !status.floatingCounterEnabled ||
                status.counterMode != CounterMode.FLOATING_PILL ||
                status.detectedScreen == InstagramScreen.OUTSIDE_INSTAGRAM ||
                status.trackingState == TrackingState.OUTSIDE_INSTAGRAM ||
                status.detectedScreen == InstagramScreen.INSTAGRAM_DIRECT_MESSAGES ||
                status.detectedScreen == InstagramScreen.INSTAGRAM_CONVERSATION
        }

        fun shouldShowScrollIsland(status: LiveTrackingStatus): Boolean {
            if (status.testOverlayEnabled) return true
            if (!status.floatingCounterEnabled) return false
            if (!status.trackingEnabled || status.isPaused) return false
            if (status.counterMode != CounterMode.FLOATING_PILL) return false
            return status.detectedScreen == InstagramScreen.INSTAGRAM_REELS ||
                status.trackingState == TrackingState.REEL_ACTIVE ||
                status.trackingState == TrackingState.REELS_INTERRUPTED
        }
    }
}
