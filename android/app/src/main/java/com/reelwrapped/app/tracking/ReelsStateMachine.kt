package com.reelwrapped.app.tracking

data class AccessibilityNodeSnapshot(
    val className: String? = null,
    val viewIdResourceName: String? = null,
    val text: String? = null,
    val contentDescription: String? = null,
    val isScrollable: Boolean = false,
    val isFullScreenBounds: Boolean = false,
    val isEditable: Boolean = false,
    val children: List<AccessibilityNodeSnapshot> = emptyList()
) {
    fun flatten(): Sequence<AccessibilityNodeSnapshot> = sequence {
        yield(this@AccessibilityNodeSnapshot)
        for (child in children) {
            yieldAll(child.flatten())
        }
    }
}

enum class TrackingState {
    IDLE,
    INSTAGRAM_OTHER,
    REELS_ACTIVE,
    OVERLAY_COMMENTS,
    OVERLAY_SHARE,
    CREATOR_PROFILE,
    DIRECT_MESSAGES,
    PAUSED
}

data class StateTransitionResult(
    val state: TrackingState,
    val isNewReelTransition: Boolean,
    val sessionStarted: Boolean,
    val sessionEnded: Boolean,
    val previousReelDurationMs: Long,
    val reason: String
)

data class AccessibilitySignal(
    val packageName: String?,
    val eventType: Int,
    val timestampMs: Long,
    val windowClassName: String? = null,
    val fromIndex: Int = -1,
    val toIndex: Int = -1,
    val scrollY: Int = -1,
    val rootNode: AccessibilityNodeSnapshot? = null
) {
    companion object {
        const val EVENT_WINDOW_STATE_CHANGED = 32
        const val EVENT_WINDOW_CONTENT_CHANGED = 2048
        const val EVENT_VIEW_SCROLLED = 4096
    }
}

/**
 * Deterministic state machine for Instagram Reels tracking.
 * Prevents false Reel counts from likes, comments, shares, profile visits,
 * DMs, loading indicators, and duplicate accessibility events.
 */
class ReelsStateMachine(
    private val config: ReelsSignatureConfig = ReelsSignatureConfig()
) {
    var currentState: TrackingState = TrackingState.IDLE
        private set

    private var isUserPaused: Boolean = false
    private var lastTransitionAtMs: Long = 0L
    private var currentReelStartedAtMs: Long = 0L
    private var lastReelSignatureHash: Int = 0
    private var lastPagerIndex: Int = -1

    fun setPaused(paused: Boolean, timestampMs: Long): StateTransitionResult {
        isUserPaused = paused
        if (paused && currentState != TrackingState.PAUSED) {
            val wasInReels = currentState == TrackingState.REELS_ACTIVE
            val dwell = if (wasInReels && currentReelStartedAtMs > 0L) {
                (timestampMs - currentReelStartedAtMs).coerceAtLeast(0L)
            } else 0L
            currentState = TrackingState.PAUSED
            currentReelStartedAtMs = 0L
            return StateTransitionResult(
                state = currentState,
                isNewReelTransition = false,
                sessionStarted = false,
                sessionEnded = wasInReels,
                previousReelDurationMs = dwell,
                reason = "User paused tracking"
            )
        }
        if (!paused && currentState == TrackingState.PAUSED) {
            currentState = TrackingState.IDLE
            return StateTransitionResult(
                state = currentState,
                isNewReelTransition = false,
                sessionStarted = false,
                sessionEnded = false,
                previousReelDurationMs = 0L,
                reason = "User resumed tracking"
            )
        }
        return noOp("Pause state unchanged")
    }

    fun onSignal(signal: AccessibilitySignal): StateTransitionResult {
        if (isUserPaused) {
            return noOp("Tracking paused")
        }

        val pkg = signal.packageName
        if (pkg != config.targetPackage) {
            return leaveInstagramIfActive(signal.timestampMs, "Foreground package changed to $pkg")
        }

        val root = signal.rootNode
        if (root == null) {
            return noOp("No window root node")
        }

        val nodes = root.flatten().toList()
        val detectedContext = classifyContext(nodes)

        when (detectedContext) {
            TrackingState.OVERLAY_COMMENTS,
            TrackingState.OVERLAY_SHARE,
            TrackingState.DIRECT_MESSAGES,
            TrackingState.CREATOR_PROFILE,
            TrackingState.INSTAGRAM_OTHER -> {
                val wasActive = currentState == TrackingState.REELS_ACTIVE
                currentState = detectedContext
                return StateTransitionResult(
                    state = currentState,
                    isNewReelTransition = false,
                    sessionStarted = false,
                    sessionEnded = false,
                    previousReelDurationMs = 0L,
                    reason = if (wasActive) "Interrupted by $detectedContext" else "In $detectedContext"
                )
            }
            TrackingState.REELS_ACTIVE -> {
                return handleReelsActive(signal, nodes)
            }
            else -> return noOp("Idle context")
        }
    }

    private fun handleReelsActive(
        signal: AccessibilitySignal,
        nodes: List<AccessibilityNodeSnapshot>
    ): StateTransitionResult {
        val wasOutsideReels = currentState != TrackingState.REELS_ACTIVE &&
            currentState != TrackingState.OVERLAY_COMMENTS &&
            currentState != TrackingState.OVERLAY_SHARE

        val returningFromOverlay = currentState == TrackingState.OVERLAY_COMMENTS ||
            currentState == TrackingState.OVERLAY_SHARE

        currentState = TrackingState.REELS_ACTIVE

        val signatureHash = computeContentSignature(nodes)
        val elapsedSinceLastTransition = signal.timestampMs - lastTransitionAtMs

        if (wasOutsideReels) {
            lastTransitionAtMs = signal.timestampMs
            currentReelStartedAtMs = signal.timestampMs
            lastReelSignatureHash = signatureHash
            if (signal.toIndex >= 0) lastPagerIndex = signal.toIndex
            return StateTransitionResult(
                state = TrackingState.REELS_ACTIVE,
                isNewReelTransition = true,
                sessionStarted = true,
                sessionEnded = false,
                previousReelDurationMs = 0L,
                reason = "Entered Reels interface"
            )
        }

        if (returningFromOverlay && (signatureHash == lastReelSignatureHash || signatureHash == 0)) {
            return StateTransitionResult(
                state = TrackingState.REELS_ACTIVE,
                isNewReelTransition = false,
                sessionStarted = false,
                sessionEnded = false,
                previousReelDurationMs = 0L,
                reason = "Returned from overlay to same Reel"
            )
        }

        val isScrollEvent = signal.eventType == AccessibilitySignal.EVENT_VIEW_SCROLLED
        val pagerIndexChanged = isScrollEvent && signal.toIndex >= 0 && signal.toIndex != lastPagerIndex
        val signatureChanged = signatureHash != 0 && signatureHash != lastReelSignatureHash
        val debouncePassed = elapsedSinceLastTransition >= config.minTransitionIntervalMs

        if (debouncePassed && (pagerIndexChanged || signatureChanged)) {
            val dwell = if (currentReelStartedAtMs > 0L) {
                (signal.timestampMs - currentReelStartedAtMs).coerceAtLeast(0L)
            } else 0L
            lastTransitionAtMs = signal.timestampMs
            currentReelStartedAtMs = signal.timestampMs
            if (signatureHash != 0) lastReelSignatureHash = signatureHash
            if (signal.toIndex >= 0) lastPagerIndex = signal.toIndex
            return StateTransitionResult(
                state = TrackingState.REELS_ACTIVE,
                isNewReelTransition = true,
                sessionStarted = false,
                sessionEnded = false,
                previousReelDurationMs = dwell,
                reason = if (pagerIndexChanged) "Pager scroll to index ${signal.toIndex}" else "Content signature changed"
            )
        }

        return noOp("Duplicate or sub-threshold event filtered")
    }

    private fun leaveInstagramIfActive(timestampMs: Long, reason: String): StateTransitionResult {
        if (currentState == TrackingState.IDLE || currentState == TrackingState.PAUSED) {
            return noOp(reason)
        }
        val dwell = if (currentReelStartedAtMs > 0L) {
            (timestampMs - currentReelStartedAtMs).coerceAtLeast(0L)
        } else 0L
        currentState = TrackingState.IDLE
        currentReelStartedAtMs = 0L
        lastReelSignatureHash = 0
        lastPagerIndex = -1
        return StateTransitionResult(
            state = TrackingState.IDLE,
            isNewReelTransition = false,
            sessionStarted = false,
            sessionEnded = true,
            previousReelDurationMs = dwell,
            reason = reason
        )
    }

    internal fun classifyContext(nodes: List<AccessibilityNodeSnapshot>): TrackingState {
        val allLowerText = nodes.mapNotNull {
            listOfNotNull(it.text, it.contentDescription).joinToString(" ").lowercase().takeIf { s -> s.isNotBlank() }
        }

        // Comment sheet is open ONLY when an editable comment box or sheet-specific prompt is present
        val hasCommentSheet = nodes.any {
            val txt = listOfNotNull(it.text, it.contentDescription).joinToString(" ").lowercase()
            (it.isEditable && txt.contains("comment")) ||
                config.commentSheetIndicators.any { ind -> txt.contains(ind) }
        }
        if (hasCommentSheet) {
            return TrackingState.OVERLAY_COMMENTS
        }

        if (allLowerText.any { txt -> config.shareSheetIndicators.any { txt.contains(it) } }) {
            return TrackingState.OVERLAY_SHARE
        }
        if (allLowerText.any { txt -> config.directMessageIndicators.any { txt.contains(it) } }) {
            return TrackingState.DIRECT_MESSAGES
        }

        val hasCalibratedReelsId = config.calibratedReelsContainerIds.isNotEmpty() &&
            nodes.any { it.viewIdResourceName in config.calibratedReelsContainerIds }

        val hasFullScreenPager = nodes.any {
            val cls = it.className.orEmpty()
            (cls.contains("ViewPager") || cls.contains("RecyclerView")) &&
                it.isScrollable &&
                it.isFullScreenBounds
        }

        val actionHits = config.reelsActionContentDescriptions.count { keyword ->
            allLowerText.any { it.contains(keyword) }
        }

        val hasReelsTabSelectedOrAudio = allLowerText.any {
            it.contains("original audio") || it.contains("reel by ") || it.contains("reels")
        }

        val profileHits = config.profileIndicators.count { keyword ->
            allLowerText.any { it == keyword || it.startsWith("$keyword ") }
        }

        if (profileHits >= 3 && !hasFullScreenPager) {
            return TrackingState.CREATOR_PROFILE
        }

        if (hasCalibratedReelsId ||
            (hasFullScreenPager && actionHits >= 2) ||
            (actionHits >= 3 && hasReelsTabSelectedOrAudio) ||
            actionHits >= 4
        ) {
            return TrackingState.REELS_ACTIVE
        }

        return TrackingState.INSTAGRAM_OTHER
    }

    private fun computeContentSignature(nodes: List<AccessibilityNodeSnapshot>): Int {
        val stableTokens = nodes.mapNotNull { node ->
            val t = node.text?.trim().orEmpty()
            val d = node.contentDescription?.trim().orEmpty()
            when {
                t.startsWith("@") -> "U:$t"
                d.contains("reel by ", ignoreCase = true) -> "RB:$d"
                d.contains("profile picture of ", ignoreCase = true) -> "PP:$d"
                t.length in 10..180 && !t.all { it.isDigit() } -> "T:${t.take(64)}"
                d.contains("audio", ignoreCase = true) -> "A:$d"
                else -> null
            }
        }
        return if (stableTokens.isEmpty()) 0 else stableTokens.distinct().sorted().hashCode()
    }

    private fun noOp(reason: String) = StateTransitionResult(
        state = currentState,
        isNewReelTransition = false,
        sessionStarted = false,
        sessionEnded = false,
        previousReelDurationMs = 0L,
        reason = reason
    )
}
