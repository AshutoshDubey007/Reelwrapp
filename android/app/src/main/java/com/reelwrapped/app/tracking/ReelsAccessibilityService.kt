package com.reelwrapped.app.tracking

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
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
import javax.inject.Inject

@AndroidEntryPoint
class ReelsAccessibilityService : AccessibilityService() {

    @Inject
    lateinit var coordinator: TrackingCoordinator

    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var overlayJob: Job? = null
    private var pendingDetachJob: Job? = null
    private var scrollIsland: ScrollIslandController? = null
    private var screenReceiverRegistered = false
    private var lastContentEventAtMs = 0L
    private var lastDebugNodeLogAtMs = 0L
    private var lastOverlayRequestedVisible = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                coordinator.onScreenLocked()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "onServiceConnected: ReelsAccessibilityService bound")
        if (!screenReceiverRegistered) {
            registerReceiver(screenReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
            screenReceiverRegistered = true
        }
        scrollIsland = ScrollIslandController(
            context = this,
            onTogglePause = { coordinator.togglePause() },
            onToggleBubble = { coordinator.togglePillMinimized() },
            onSwitchProfile = { profileId -> coordinator.selectTrackingProfile(profileId) },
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

        val curState = coordinator.liveStatus.value.trackingState
        // Throttle high-frequency 2048 content floods so 4096 Reels swipes never queue up behind 320-node IPC walks
        if (pkg == "com.instagram.android" &&
            isContentChanged &&
            curState == TrackingState.REEL_ACTIVE &&
            (now - lastContentEventAtMs) < 320L &&
            !coordinator.liveStatus.value.uiInspectorEnabled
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
        val clickedLabel = if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            extractClickedHandleText(srcNode, event)
        } else null
        val visited = intArrayOf(0)
        val snapshot = rootInfo?.let {
            toSnapshot(it, displayBounds.widthPixels, displayBounds.heightPixels, depth = 0, visited = visited)
        }

        if (pkg == "com.instagram.android") {
            Log.d(
                TAG,
                "IG event type=${event.eventType} src=$sourceViewId cls=${sourceClassName?.substringAfterLast('.')} from=${event.fromIndex} to=${event.toIndex} y=${event.scrollY} dy=${event.scrollDeltaY} clk=$clickedLabel nodes=${visited[0]}"
            )
            val screenNow = coordinator.liveStatus.value.detectedScreen
            val safeNonPrivateScreen = screenNow != InstagramScreen.INSTAGRAM_DIRECT_MESSAGES &&
                screenNow != InstagramScreen.INSTAGRAM_CONVERSATION
            if (safeNonPrivateScreen && snapshot != null) {
                if (coordinator.liveStatus.value.uiInspectorEnabled) {
                    coordinator.updateUiDump(formatDump(snapshot))
                }
                if (BuildConfig.DEBUG &&
                    (clickedLabel != null ||
                        screenNow == InstagramScreen.INSTAGRAM_PROFILE ||
                        screenNow == InstagramScreen.INSTAGRAM_ACCOUNT_SWITCHER) &&
                    (now - lastDebugNodeLogAtMs) >= 900L
                ) {
                    lastDebugNodeLogAtMs = now
                    val compactTree = snapshot.flatten()
                        .filter { !it.isEditable && it.isVisibleToUser }
                        .mapNotNull { n ->
                            val id = n.viewIdResourceName?.substringAfter(":id/").orEmpty()
                            val txt = n.text?.replace("\n", " ")?.take(28).orEmpty()
                            val desc = n.contentDescription?.replace("\n", " ")?.take(28).orEmpty()
                            val flags = buildString {
                                if (n.isSelected) append("SEL")
                                if (n.isChecked) append(if (isNotEmpty()) ",CHK" else "CHK")
                            }
                            if (id.isBlank() && txt.isBlank() && desc.isBlank() && flags.isBlank()) null
                            else "${n.className?.substringAfterLast('.') ?: "?"}#$id[$flags] t=\"$txt\" d=\"$desc\""
                        }
                        .take(18)
                        .joinToString(" | ")
                    Log.d(TAG, "IG identity-surface nodes ($screenNow): $compactTree")
                }
            }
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
                scrollDeltaY = event.scrollDeltaY,
                clickedLabel = clickedLabel,
                rootNode = snapshot
            )
        )
    }

    private fun extractClickedHandleText(src: AccessibilityNodeInfo?, event: AccessibilityEvent): String? {
        val parts = mutableListOf<String>()
        event.text?.forEach { cs ->
            cs?.toString()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        }
        src?.let { node ->
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
            node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
            for (i in 0 until minOf(node.childCount, 6)) {
                val child = node.getChild(i) ?: continue
                child.text?.toString()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
                child.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
            }
        }
        return parts.joinToString(" ").trim().takeIf { it.isNotBlank() }
    }

    override fun onInterrupt() {
        Log.w(TAG, "onInterrupt: AccessibilityService interrupted")
        coordinator.setAccessibilityConnected(false)
        scrollIsland?.detach(requestedVisible = false)
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "onDestroy: AccessibilityService destroyed")
        if (screenReceiverRegistered) {
            try {
                unregisterReceiver(screenReceiver)
            } catch (_: Throwable) {
            }
            screenReceiverRegistered = false
        }
        coordinator.setAccessibilityConnected(false)
        scrollIsland?.detach(requestedVisible = false)
        scrollIsland = null
        mainScope.cancel()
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
                } else {
                    val immediateDetach = !status.trackingEnabled ||
                        status.isPaused ||
                        !status.floatingCounterEnabled ||
                        status.counterMode != CounterMode.FLOATING_PILL
                    if (immediateDetach) {
                        pendingDetachJob?.cancel()
                        pendingDetachJob = null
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
        visited: IntArray
    ): AccessibilityNodeSnapshot? {
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (depth > 0 && rect.width() > 0 && rect.height() > 0) {
            if (rect.right <= -10 || rect.left >= screenW + 10 || rect.bottom <= -10 || rect.top >= screenH + 10) {
                return null
            }
        }

        visited[0]++
        val isFullScreen = rect.width() >= (screenW * 0.85f) && rect.height() >= (screenH * 0.72f)

        val children = if (depth < MAX_DEPTH && visited[0] < MAX_NODES) {
            (0 until node.childCount).mapNotNull { i ->
                if (visited[0] >= MAX_NODES) null
                else node.getChild(i)?.let { toSnapshot(it, screenW, screenH, depth + 1, visited) }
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
            isChecked = node.isChecked,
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
        private const val MAX_DEPTH = 28
        private const val MAX_NODES = 320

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
