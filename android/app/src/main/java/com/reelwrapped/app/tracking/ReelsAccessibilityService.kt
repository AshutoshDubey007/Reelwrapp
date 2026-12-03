package com.reelwrapped.app.tracking

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.reelwrapped.app.domain.model.CounterMode
import com.reelwrapped.app.overlay.ScrollIslandController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class ReelsAccessibilityService : AccessibilityService() {

    @Inject
    lateinit var coordinator: TrackingCoordinator

    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var overlayJob: Job? = null
    private var scrollIsland: ScrollIslandController? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "onServiceConnected: ReelsAccessibilityService bound")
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
        val rootInfo = rootInActiveWindow
        val displayBounds = resources.displayMetrics
        val sourceViewId = event.source?.viewIdResourceName
        val visited = intArrayOf(0)
        val snapshot = rootInfo?.let {
            toSnapshot(it, displayBounds.widthPixels, displayBounds.heightPixels, depth = 0, visited = visited)
        }

        if (pkg == "com.instagram.android") {
            Log.d(
                TAG,
                "IG event type=${event.eventType} src=$sourceViewId from=${event.fromIndex} to=${event.toIndex} nodes=${visited[0]}"
            )
            if (coordinator.liveStatus.value.uiInspectorEnabled &&
                snapshot != null &&
                coordinator.liveStatus.value.detectedScreen != InstagramScreen.INSTAGRAM_DIRECT_MESSAGES &&
                coordinator.liveStatus.value.detectedScreen != InstagramScreen.INSTAGRAM_CONVERSATION
            ) {
                coordinator.updateUiDump(formatDump(snapshot))
            }
        }

        coordinator.onAccessibilitySignal(
            AccessibilitySignal(
                packageName = pkg,
                eventType = event.eventType,
                timestampMs = System.currentTimeMillis(),
                windowClassName = event.className?.toString(),
                sourceViewId = sourceViewId,
                fromIndex = event.fromIndex,
                toIndex = event.toIndex,
                scrollY = event.scrollY,
                rootNode = snapshot
            )
        )
    }

    override fun onInterrupt() {
        Log.w(TAG, "onInterrupt: AccessibilityService interrupted")
        coordinator.setAccessibilityConnected(false)
        scrollIsland?.detach(requestedVisible = false)
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "onDestroy: AccessibilityService destroyed")
        coordinator.setAccessibilityConnected(false)
        scrollIsland?.detach(requestedVisible = false)
        scrollIsland = null
        mainScope.cancel()
    }

    private fun observeOverlayState() {
        overlayJob?.cancel()
        overlayJob = mainScope.launch {
            coordinator.liveStatus.collectLatest { status ->
                val inReelsContext = status.detectedScreen == InstagramScreen.INSTAGRAM_REELS ||
                    status.trackingState == TrackingState.REEL_ACTIVE ||
                    status.trackingState == TrackingState.REELS_INTERRUPTED

                val shouldShow = status.testOverlayEnabled ||
                    (status.trackingEnabled &&
                        !status.isPaused &&
                        status.counterMode == CounterMode.FLOATING_PILL &&
                        inReelsContext)

                Log.d(
                    TAG,
                    "overlayState shouldShow=$shouldShow test=${status.testOverlayEnabled} enabled=${status.trackingEnabled} paused=${status.isPaused} mode=${status.counterMode} screen=${status.detectedScreen} state=${status.trackingState}"
                )

                scrollIsland?.render(status, shouldShow)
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
    }
}
