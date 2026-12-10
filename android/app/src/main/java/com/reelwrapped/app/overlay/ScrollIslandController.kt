package com.reelwrapped.app.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.reelwrapped.app.MainActivity
import com.reelwrapped.app.data.local.CounterSize
import com.reelwrapped.app.data.local.InstagramProfileEntity
import com.reelwrapped.app.data.local.OverlayTheme
import com.reelwrapped.app.tracking.AccountAttributionStatus
import com.reelwrapped.app.tracking.InstagramScreen
import com.reelwrapped.app.tracking.LiveTrackingStatus
import com.reelwrapped.app.tracking.TrackingState
import kotlin.math.abs

/**
 * Custom Canvas view rendering the ReelWrapped geometric loop-play symbol,
 * a subtle activity ring, and transition/milestone pulse animations.
 * Uses zero continuous loops for minimal CPU and battery impact.
 */
private class ScrollIslandSymbolView(context: Context) : View(context) {
    private var accentColor = Color.parseColor("#A78BFA")
    private var ringSweep = 0f
    private var pulseFraction = 0f

    private val ringBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
        color = Color.parseColor("#33FFFFFF")
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 4.5f
        color = accentColor
    }
    private val pulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = accentColor
    }
    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = accentColor
    }
    private val arcRect = RectF()
    private val playPath = Path()

    fun setAccentColor(color: Int) {
        accentColor = color
        ringPaint.color = color
        pulsePaint.color = color
        glyphPaint.color = color
        invalidate()
    }

    fun triggerPulse(isMilestone: Boolean) {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (isMilestone) 550L else 280L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val v = anim.animatedValue as Float
                ringSweep = 360f * v
                pulseFraction = v
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    ringSweep = 0f
                    pulseFraction = 0f
                    invalidate()
                }
            })
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = (minOf(width, height) / 2f) - 6f
        arcRect.set(cx - r, cy - r, cx + r, cy + r)

        canvas.drawOval(arcRect, ringBgPaint)
        if (ringSweep > 0f) {
            canvas.drawArc(arcRect, -90f, ringSweep, false, ringPaint)
        }
        if (pulseFraction > 0f) {
            val pr = r + (6f * pulseFraction)
            pulsePaint.alpha = ((1f - pulseFraction) * 180).toInt().coerceIn(0, 255)
            canvas.drawCircle(cx, cy, pr, pulsePaint)
        }

        // Custom ReelWrapped geometric play-arrow emblem
        val g = r * 0.48f
        playPath.reset()
        playPath.moveTo(cx - g * 0.55f, cy - g * 0.78f)
        playPath.lineTo(cx + g * 0.85f, cy)
        playPath.lineTo(cx - g * 0.55f, cy + g * 0.78f)
        playPath.close()
        canvas.drawPath(playPath, glyphPaint)
    }
}

/**
 * Scroll Island overlay controller shared by both the automatic production
 * overlay and debug Test Overlay using TYPE_ACCESSIBILITY_OVERLAY.
 */
class ScrollIslandController(
    private val context: Context,
    private val onTogglePause: () -> Unit,
    private val onToggleBubble: () -> Unit,
    private val onSwitchProfile: (String?) -> Unit,
    private val onPositionSaved: (Int, Int) -> Unit,
    private val onStatusChanged: (String, Boolean) -> Unit,
    private val onError: (String) -> Unit
) {
    private enum class IslandViewState { COMPACT, EXPANDED, BUBBLE }

    private val milestones = setOf(10, 25, 50, 100, 250, 500)
    private val celebratedMilestones = mutableSetOf<Int>()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var windowManager: WindowManager? = null
    private var rootContainer: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    // Compact & Bubble widgets
    private var compactRow: LinearLayout? = null
    private var avatarBadgeView: TextView? = null
    private var symbolView: ScrollIslandSymbolView? = null
    private var countView: TextView? = null
    private var plusOneView: TextView? = null
    private var timerView: TextView? = null
    private var statusDot: View? = null
    private var testTagView: TextView? = null
    private var milestoneView: TextView? = null

    // Expanded panel widgets
    private var expandedPanel: LinearLayout? = null
    private var expandedHeaderView: TextView? = null
    private var expandedMetricsView: TextView? = null
    private var expandedStatusView: TextView? = null
    private var expandedSwitchRow: LinearLayout? = null
    private var expandedPauseBtn: TextView? = null
    private var expandedBubbleBtn: TextView? = null

    private var viewState: IslandViewState = IslandViewState.COMPACT
    private var lastRenderedCount: Int = -1
    private var lastRenderedProfileId: String? = null
    private var hasInitializedProfile: Boolean = false
    private var lastSwitchChipsSignature: String = ""
    private var lastAppliedTheme: OverlayTheme? = null
    private var lastAppliedSize: CounterSize? = null
    private var snapAnimator: ValueAnimator? = null

    fun render(status: LiveTrackingStatus, shouldShow: Boolean) {
        if (!shouldShow) {
            detach(requestedVisible = false)
            return
        }

        viewState = when {
            status.pillMinimized -> IslandViewState.BUBBLE
            viewState == IslandViewState.EXPANDED -> IslandViewState.EXPANDED
            else -> IslandViewState.COMPACT
        }

        ensureAttached(status)
        applyThemeAndSize(status.overlayTheme, status.counterSize, status.pillOpacityPercent)
        bindValues(status)
    }

    private fun ensureAttached(status: LiveTrackingStatus) {
        val wm = (windowManager ?: context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).also {
            windowManager = it
        }
        if (rootContainer != null) return

        try {
            val dm = context.resources.displayMetrics
            val clampedX = status.pillX.coerceIn(16, (dm.widthPixels - 240).coerceAtLeast(16))
            val clampedY = status.pillY.coerceIn(60, (dm.heightPixels - 320).coerceAtLeast(60))

            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
            }

            // 1. Compact / Bubble row
            val compact = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val avatarBadge = TextView(context).apply {
                text = "?"
                textSize = 10f
                gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#0D0D10"))
                layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply {
                    marginEnd = dp(6)
                }
            }

            val symbol = ScrollIslandSymbolView(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
            }

            val count = TextView(context).apply {
                setPadding(dp(8), 0, dp(4), 0)
                setTypeface(typeface, Typeface.BOLD)
            }

            val plusOne = TextView(context).apply {
                text = "+1"
                textSize = 10f
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(2), 0, dp(4), 0)
                visibility = View.GONE
            }

            val timer = TextView(context).apply {
                setPadding(dp(2), 0, dp(6), 0)
            }

            val testTag = TextView(context).apply {
                text = "TEST"
                textSize = 9f
                setPadding(dp(5), dp(2), dp(5), dp(2))
                visibility = View.GONE
            }

            val milestone = TextView(context).apply {
                textSize = 11f
                setPadding(dp(4), 0, dp(4), 0)
                visibility = View.GONE
            }

            val dot = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                    marginStart = dp(4)
                }
            }

            compact.addView(avatarBadge)
            compact.addView(symbol)
            compact.addView(count)
            compact.addView(plusOne)
            compact.addView(timer)
            compact.addView(milestone)
            compact.addView(testTag)
            compact.addView(dot)

            // 2. Expanded panel
            val expanded = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
                setPadding(dp(4), dp(4), dp(4), dp(4))
            }

            val expTop = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val expHeader = TextView(context).apply {
                text = "Scroll Island"
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val expClose = TextView(context).apply {
                text = "  ✕"
                textSize = 14f
                setPadding(dp(8), dp(2), dp(4), dp(2))
                setOnClickListener {
                    viewState = IslandViewState.COMPACT
                    updatePanelVisibility()
                }
            }
            expTop.addView(expHeader)
            expTop.addView(expClose)

            val expMetrics = TextView(context).apply {
                textSize = 14f
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(6), 0, dp(2))
            }
            val expStatus = TextView(context).apply {
                textSize = 11f
                setPadding(0, 0, 0, dp(8))
            }

            val switchScroll = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                setPadding(0, 0, 0, dp(8))
            }
            val switchRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            switchScroll.addView(switchRow)

            val actionsRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            val pauseBtn = createActionChip("Pause") { onTogglePause() }
            val bubbleBtn = createActionChip("Bubble") {
                viewState = IslandViewState.BUBBLE
                onToggleBubble()
            }
            val openAppBtn = createActionChip("Open App") {
                val intent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                viewState = IslandViewState.COMPACT
                updatePanelVisibility()
            }
            actionsRow.addView(pauseBtn)
            actionsRow.addView(bubbleBtn)
            actionsRow.addView(openAppBtn)

            expanded.addView(expTop)
            expanded.addView(expMetrics)
            expanded.addView(expStatus)
            expanded.addView(switchScroll)
            expanded.addView(actionsRow)

            root.addView(compact)
            root.addView(expanded)

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = clampedX
                y = clampedY
            }

            attachDragAndTapListener(root, params, wm)

            wm.addView(root, params)
            rootContainer = root
            layoutParams = params
            compactRow = compact
            avatarBadgeView = avatarBadge
            symbolView = symbol
            countView = count
            plusOneView = plusOne
            timerView = timer
            statusDot = dot
            testTagView = testTag
            milestoneView = milestone
            expandedPanel = expanded
            expandedHeaderView = expHeader
            expandedMetricsView = expMetrics
            expandedStatusView = expStatus
            expandedSwitchRow = switchRow
            expandedPauseBtn = pauseBtn
            expandedBubbleBtn = bubbleBtn

            lastAppliedTheme = null
            lastAppliedSize = null
            Log.i(TAG, "Scroll Island attached at x=$clampedX y=$clampedY")
            onStatusChanged("ATTACHED_SCROLL_ISLAND", true)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to attach Scroll Island", t)
            onError("Overlay error: ${t.message}")
            onStatusChanged("ERROR: ${t.message}", true)
        }
    }

    private fun attachDragAndTapListener(
        view: View,
        params: WindowManager.LayoutParams,
        wm: WindowManager
    ) {
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        view.setOnTouchListener { _, event ->
            val dm = context.resources.displayMetrics
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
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
                    val maxX = (dm.widthPixels - view.width).coerceAtLeast(16)
                    val maxY = (dm.heightPixels - view.height - 140).coerceAtLeast(60)
                    params.x = (initialX + dx).coerceIn(12, maxX)
                    params.y = (initialY + dy).coerceIn(60, maxY)
                    try {
                        wm.updateViewLayout(view, params)
                    } catch (_: Throwable) {
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        snapToNearestEdge(view, params, wm, dm.widthPixels)
                    } else {
                        when (viewState) {
                            IslandViewState.BUBBLE -> {
                                viewState = IslandViewState.COMPACT
                                onToggleBubble()
                            }
                            IslandViewState.COMPACT -> {
                                viewState = IslandViewState.EXPANDED
                                updatePanelVisibility(animate = true)
                            }
                            IslandViewState.EXPANDED -> {
                                viewState = IslandViewState.COMPACT
                                updatePanelVisibility(animate = true)
                            }
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun snapToNearestEdge(
        view: View,
        params: WindowManager.LayoutParams,
        wm: WindowManager,
        screenW: Int
    ) {
        val margin = dp(12)
        val maxX = (screenW - view.width - margin).coerceAtLeast(margin)
        val targetX = if (params.x + view.width / 2 < screenW / 2) margin else maxX
        if (!ValueAnimator.areAnimatorsEnabled()) {
            params.x = targetX
            try { wm.updateViewLayout(view, params) } catch (_: Throwable) {}
            onPositionSaved(params.x, params.y)
            return
        }
        snapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                try { wm.updateViewLayout(view, params) } catch (_: Throwable) {}
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    onPositionSaved(params.x, params.y)
                }
            })
            start()
        }
    }

    private fun applyThemeAndSize(theme: OverlayTheme, size: CounterSize, opacityPercent: Int) {
        val root = rootContainer ?: return
        root.alpha = opacityPercent.coerceIn(50, 100) / 100f

        if (lastAppliedTheme == theme && lastAppliedSize == size) return
        lastAppliedTheme = theme
        lastAppliedSize = size

        val bg = Color.parseColor(theme.bgHex)
        val border = Color.parseColor(theme.borderHex)
        val accent = Color.parseColor(theme.accentHex)
        val text = Color.parseColor(theme.textHex)

        root.setPadding(size.padH, size.padV, size.padH, size.padV)
        root.background = GradientDrawable().apply {
            setColor(bg)
            cornerRadius = if (viewState == IslandViewState.EXPANDED) 44f else 60f
            setStroke(2, border)
        }

        symbolView?.setAccentColor(accent)
        val tf = if (theme.isMonospace) Typeface.MONOSPACE else Typeface.DEFAULT
        countView?.apply {
            setTextColor(text)
            textSize = size.textSp + 1f
            setTypeface(tf, Typeface.BOLD)
        }
        plusOneView?.setTextColor(accent)
        timerView?.apply {
            setTextColor(Color.parseColor("#B3FFFFFF"))
            textSize = (size.textSp - 1.5f).coerceAtLeast(10f)
            typeface = tf
        }
        testTagView?.apply {
            setTextColor(Color.parseColor("#0D0D10"))
            background = GradientDrawable().apply {
                setColor(accent)
                cornerRadius = 16f
            }
        }
        milestoneView?.setTextColor(accent)
        expandedHeaderView?.setTextColor(accent)
        expandedMetricsView?.setTextColor(text)
        expandedStatusView?.setTextColor(Color.parseColor("#B3FFFFFF"))
    }

    private fun bindValues(status: LiveTrackingStatus) {
        val count = status.todayReelsCount
        val sessionSecs = status.currentSessionDurationMs / 1000L
        val todaySecs = status.todayDurationMs / 1000L
        val activeSecs = if (sessionSecs > 0L) sessionSecs else todaySecs
        val timeLabel = if (activeSecs >= 60L) "${activeSecs / 60L}m" else "${activeSecs}s"

        val activeProfile = status.attribution.activeProfileId?.let { id ->
            status.profiles.firstOrNull { it.id == id }
        }
        val currentProfileId = activeProfile?.id
        val accountChanged = hasInitializedProfile && lastRenderedProfileId != currentProfileId
        lastRenderedProfileId = currentProfileId
        hasInitializedProfile = true

        if (accountChanged) {
            // Animate avatar switch cleanly without generating fake Reel count increments
            avatarBadgeView?.let { badge ->
                if (ValueAnimator.areAnimatorsEnabled()) {
                    badge.scaleX = 0.72f
                    badge.scaleY = 0.72f
                    badge.animate().scaleX(1f).scaleY(1f).setDuration(240L).start()
                }
            }
        } else if (lastRenderedCount in 0 until count) {
            animateCountIncrement(status, count)
        }
        lastRenderedCount = count

        val isUncertainOrUnassigned = activeProfile == null ||
            status.attribution.status == AccountAttributionStatus.IDENTITY_UNKNOWN ||
            status.attribution.status == AccountAttributionStatus.CONFIRMATION_REQUIRED ||
            status.attribution.status == AccountAttributionStatus.UNASSIGNED
        val initialChar = activeProfile?.username?.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
        val avatarBgHex = when {
            activeProfile != null -> activeProfile.avatarColourHex
            status.attribution.status == AccountAttributionStatus.IDENTITY_UNKNOWN ||
                status.attribution.status == AccountAttributionStatus.CONFIRMATION_REQUIRED -> "#FB923C"
            else -> "#92929F"
        }
        avatarBadgeView?.apply {
            text = initialChar
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(runCatching { Color.parseColor(avatarBgHex) }.getOrDefault(Color.parseColor("#A78BFA")))
            }
        }

        countView?.text = if (viewState == IslandViewState.BUBBLE) "$count" else "$count Reels"
        timerView?.text = "· $timeLabel"
        testTagView?.visibility = if (status.testOverlayEnabled) View.VISIBLE else View.GONE

        val dotColor = when {
            status.diagnostics.lastRuntimeError != "None" -> Color.parseColor("#EF4444")
            status.isPaused -> Color.parseColor("#FB923C")
            status.attribution.status == AccountAttributionStatus.IDENTITY_UNKNOWN ||
                status.attribution.status == AccountAttributionStatus.CONFIRMATION_REQUIRED -> Color.parseColor("#FB923C")
            status.detectedScreen == InstagramScreen.INSTAGRAM_REELS && status.trackingState == TrackingState.REEL_ACTIVE -> Color.parseColor("#4ADE80")
            else -> Color.parseColor("#92929F")
        }
        statusDot?.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(dotColor)
        }

        val profileTitle = if (activeProfile != null) {
            "@${activeProfile.username} · ${status.attribution.shortBadge()}"
        } else {
            "Unassigned · ${status.attribution.shortBadge()}"
        }
        expandedHeaderView?.text = profileTitle
        expandedMetricsView?.text = "$count Reels today · $timeLabel session"
        val statusText = when {
            status.testOverlayEnabled -> "Test Mode (Overlay Verification)"
            status.isPaused -> "Tracking paused"
            isUncertainOrUnassigned -> "Account unknown · Counting separately as unassigned"
            status.detectedScreen == InstagramScreen.INSTAGRAM_REELS -> "Tracking active · ${status.lastDetectedSummary}"
            else -> "Waiting for Reels"
        }
        expandedStatusView?.text = statusText
        expandedPauseBtn?.text = if (status.isPaused) "Resume" else "Pause"

        bindQuickSwitcher(status.profiles, currentProfileId)
        updatePanelVisibility(animate = false)
    }

    private fun bindQuickSwitcher(profiles: List<InstagramProfileEntity>, activeId: String?) {
        val row = expandedSwitchRow ?: return
        val sig = "$activeId|${profiles.joinToString(",") { "${it.id}:${it.username}" }}"
        if (sig == lastSwitchChipsSignature) return
        lastSwitchChipsSignature = sig

        row.removeAllViews()
        row.addView(
            createSwitchChip(
                label = "Unassigned",
                selected = activeId == null,
                onClick = { onSwitchProfile(null) }
            )
        )
        profiles.forEach { profile ->
            row.addView(
                createSwitchChip(
                    label = "@${profile.username}",
                    selected = profile.id == activeId,
                    onClick = { onSwitchProfile(profile.id) }
                )
            )
        }
        row.addView(
            createSwitchChip(
                label = "+ Add",
                selected = false,
                onClick = {
                    val intent = Intent(context, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        putExtra(MainActivity.EXTRA_OPEN_LINK_PROFILE, true)
                    }
                    context.startActivity(intent)
                    viewState = IslandViewState.COMPACT
                    updatePanelVisibility()
                }
            )
        )
    }

    private fun createSwitchChip(label: String, selected: Boolean, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            textSize = 10f
            setTypeface(typeface, if (selected) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(Color.parseColor(if (selected) "#0D0D10" else "#F5F5F7"))
            setPadding(dp(8), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(6)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor(if (selected) "#A78BFA" else "#1D1D26"))
                cornerRadius = 20f
            }
            setOnClickListener { onClick() }
        }
    }

    private fun animateCountIncrement(status: LiveTrackingStatus, newCount: Int) {
        if (status.overlayHapticsEnabled) {
            rootContainer?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        val isMilestone = status.milestonesEnabled &&
            newCount in milestones &&
            celebratedMilestones.add(newCount)

        symbolView?.triggerPulse(isMilestone)

        if (!ValueAnimator.areAnimatorsEnabled()) return

        // Rolling digit micro-animation (260ms)
        countView?.let { cv ->
            cv.translationY = 18f
            cv.alpha = 0.2f
            cv.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(260L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }

        // Brief +1 indicator (320ms)
        plusOneView?.let { p ->
            p.visibility = View.VISIBLE
            p.alpha = 1f
            p.translationY = 0f
            p.animate()
                .translationY(-10f)
                .alpha(0f)
                .setDuration(320L)
                .withEndAction { p.visibility = View.GONE }
                .start()
        }

        if (isMilestone) {
            milestoneView?.apply {
                text = "★ $newCount"
                visibility = View.VISIBLE
                alpha = 1f
                mainHandler.removeCallbacksAndMessages("milestone")
                mainHandler.postDelayed({
                    visibility = View.GONE
                }, 1500L)
            }
        }
    }

    private fun updatePanelVisibility(animate: Boolean = false) {
        val isExpanded = viewState == IslandViewState.EXPANDED
        val isBubble = viewState == IslandViewState.BUBBLE

        compactRow?.visibility = if (isExpanded) View.GONE else View.VISIBLE
        expandedPanel?.visibility = if (isExpanded) View.VISIBLE else View.GONE
        timerView?.visibility = if (isBubble) View.GONE else View.VISIBLE
        statusDot?.visibility = if (isBubble) View.GONE else View.VISIBLE

        if (animate && ValueAnimator.areAnimatorsEnabled()) {
            rootContainer?.apply {
                scaleX = 0.92f
                scaleY = 0.92f
                animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(240L)
                    .setInterpolator(OvershootInterpolator(1.1f))
                    .start()
            }
        }
    }

    fun detach(requestedVisible: Boolean = false) {
        snapAnimator?.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        rootContainer?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Throwable) {
            }
        }
        rootContainer = null
        layoutParams = null
        lastRenderedCount = -1
        lastRenderedProfileId = null
        hasInitializedProfile = false
        lastSwitchChipsSignature = ""
        lastAppliedTheme = null
        lastAppliedSize = null
        onStatusChanged("DETACHED", requestedVisible)
    }

    private fun createActionChip(label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            textSize = 11f
            setTextColor(Color.parseColor("#F5F5F7"))
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(6)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#24242E"))
                cornerRadius = 24f
            }
            setOnClickListener { onClick() }
        }
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    companion object {
        private const val TAG = "ReelWrappedAcc"
    }
}
