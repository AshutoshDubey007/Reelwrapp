package com.reelwrapped.app.tracking

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import com.reelwrapped.app.data.local.CounterSize
import com.reelwrapped.app.domain.model.CounterMode
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs

@AndroidEntryPoint
class ReelsAccessibilityService : AccessibilityService() {

    @Inject
    lateinit var coordinator: TrackingCoordinator

    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var overlayJob: Job? = null
    private var windowManager: WindowManager? = null
    private var overlayContainer: LinearLayout? = null
    private var counterLabel: TextView? = null
    private var pauseBtn: TextView? = null
    private var lastAppliedSize: CounterSize? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "onServiceConnected: ReelsAccessibilityService bound")
        coordinator.setAccessibilityConnected(true)
        observeOverlayState()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        val rootInfo = rootInActiveWindow
        val displayBounds = resources.displayMetrics
        val visited = intArrayOf(0)
        val snapshot = rootInfo?.let {
            toSnapshot(it, displayBounds.widthPixels, displayBounds.heightPixels, depth = 0, visited = visited)
        }

        if (pkg == "com.instagram.android") {
            Log.d(
                TAG,
                "IG event type=${event.eventType} from=${event.fromIndex} to=${event.toIndex} nodes=${visited[0]}"
            )
            if (coordinator.liveStatus.value.uiInspectorEnabled &&
                snapshot != null &&
                coordinator.liveStatus.value.trackingState != TrackingState.DIRECT_MESSAGES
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
        removeOverlay()
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "onDestroy: AccessibilityService destroyed")
        coordinator.setAccessibilityConnected(false)
        removeOverlay()
        mainScope.cancel()
    }

    private fun observeOverlayState() {
        overlayJob?.cancel()
        overlayJob = mainScope.launch {
            coordinator.liveStatus.collectLatest { status ->
                val inReelsContext = status.trackingEnabled &&
                    !status.isPaused &&
                    (status.trackingState == TrackingState.REELS_ACTIVE ||
                        status.trackingState == TrackingState.OVERLAY_COMMENTS ||
                        status.trackingState == TrackingState.OVERLAY_SHARE)

                if (status.counterMode == CounterMode.FLOATING_PILL && inReelsContext) {
                    ensureOverlay(status.pillX, status.pillY, status.counterSize)
                    val mins = status.todayDurationMs / 60000L
                    counterLabel?.text = if (status.pillMinimized) {
                        "● ${status.todayReelsCount}"
                    } else {
                        "● ${status.todayReelsCount} Reels · ${mins}m"
                    }
                    pauseBtn?.visibility = if (status.pillMinimized) View.GONE else View.VISIBLE
                } else {
                    removeOverlay()
                }
            }
        }
    }

    private fun ensureOverlay(savedX: Int, savedY: Int, size: CounterSize) {
        val wm = (windowManager ?: getSystemService(Context.WINDOW_SERVICE) as WindowManager).also {
            windowManager = it
        }
        if (overlayContainer != null) {
            if (lastAppliedSize != size) {
                counterLabel?.textSize = size.textSp
                overlayContainer?.setPadding(size.padH, size.padV, size.padH, size.padV)
                lastAppliedSize = size
            }
            return
        }

        try {
            val container = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(size.padH, size.padV, size.padH, size.padV)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#EB16161E"))
                    cornerRadius = 48f
                    setStroke(2, Color.parseColor("#8B5CF6"))
                }
            }

            val label = TextView(this).apply {
                text = "● 0 Reels"
                setTextColor(Color.WHITE)
                textSize = size.textSp
            }

            val pause = TextView(this).apply {
                text = "  ⏸"
                setTextColor(Color.parseColor("#EC4899"))
                textSize = size.textSp
                setOnClickListener { coordinator.togglePause() }
            }

            container.addView(label)
            container.addView(pause)

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = savedX
                y = savedY
            }

            var initialX = 0
            var initialY = 0
            var touchX = 0f
            var touchY = 0f
            var moved = false
            container.setOnTouchListener { _: View, event: MotionEvent ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        moved = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - touchX).toInt()
                        val dy = (event.rawY - touchY).toInt()
                        if (abs(dx) > 8 || abs(dy) > 8) moved = true
                        params.x = initialX + dx
                        params.y = initialY + dy
                        wm.updateViewLayout(container, params)
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (moved) {
                            coordinator.savePillPosition(params.x, params.y)
                        } else {
                            coordinator.togglePillMinimized()
                        }
                        true
                    }
                    else -> false
                }
            }

            wm.addView(container, params)
            overlayContainer = container
            counterLabel = label
            pauseBtn = pause
            lastAppliedSize = size
            coordinator.setOverlayAttachmentStatus("ATTACHED_ACCESSIBILITY_OVERLAY")
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to attach TYPE_ACCESSIBILITY_OVERLAY", t)
            coordinator.recordRuntimeError("Overlay error: ${t.message}")
            coordinator.setOverlayAttachmentStatus("ERROR: ${t.message}")
        }
    }

    private fun removeOverlay() {
        overlayContainer?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Throwable) {
            }
        }
        overlayContainer = null
        counterLabel = null
        pauseBtn = null
        lastAppliedSize = null
        coordinator.setOverlayAttachmentStatus("DETACHED")
    }

    private fun toSnapshot(
        node: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int,
        depth: Int,
        visited: IntArray
    ): AccessibilityNodeSnapshot {
        visited[0]++
        val rect = Rect()
        node.getBoundsInScreen(rect)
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
        private const val MAX_DEPTH = 26
        private const val MAX_NODES = 280
    }
}
