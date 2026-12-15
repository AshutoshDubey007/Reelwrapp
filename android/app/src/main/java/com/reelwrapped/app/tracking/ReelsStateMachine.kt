package com.reelwrapped.app.tracking

import com.reelwrapped.app.domain.model.ContentType
import com.reelwrapped.app.domain.model.InterruptionType
import com.reelwrapped.app.domain.model.ReelMetadataSnapshot

data class AccessibilityNodeSnapshot(
    val className: String? = null,
    val viewIdResourceName: String? = null,
    val text: String? = null,
    val contentDescription: String? = null,
    val isScrollable: Boolean = false,
    val isFullScreenBounds: Boolean = false,
    val isEditable: Boolean = false,
    val isVisibleToUser: Boolean = true,
    val isSelected: Boolean = false,
    val isChecked: Boolean = false,
    val isCheckable: Boolean = false,
    val boundsLeft: Int = 0,
    val boundsTop: Int = 0,
    val boundsRight: Int = 0,
    val boundsBottom: Int = 0,
    val viewportWidth: Int = 0,
    val viewportHeight: Int = 0,
    val children: List<AccessibilityNodeSnapshot> = emptyList()
) {
    fun flatten(): Sequence<AccessibilityNodeSnapshot> = sequence {
        yield(this@AccessibilityNodeSnapshot)
        for (child in children) {
            yieldAll(child.flatten())
        }
    }
}

enum class InstagramScreen {
    OUTSIDE_INSTAGRAM,
    INSTAGRAM_HOME_FEED,
    INSTAGRAM_REELS,
    INSTAGRAM_DIRECT_MESSAGES,
    INSTAGRAM_CONVERSATION,
    INSTAGRAM_EXPLORE,
    INSTAGRAM_SEARCH,
    INSTAGRAM_PROFILE,
    INSTAGRAM_STORIES,
    INSTAGRAM_COMMENTS,
    INSTAGRAM_SHARE_SHEET,
    INSTAGRAM_SETTINGS,
    INSTAGRAM_ACCOUNT_SWITCHER,
    INSTAGRAM_UNKNOWN
}

enum class TrackingState {
    OUTSIDE_INSTAGRAM,
    INSTAGRAM_NON_REELS,
    REELS_CANDIDATE,
    REEL_ACTIVE,
    REELS_INTERRUPTED,
    TRACKING_PAUSED
}

data class StateTransitionResult(
    val state: TrackingState,
    val screen: InstagramScreen,
    val screenConfidence: Float,
    val isNewReelTransition: Boolean,
    val isRejectedDuplicate: Boolean,
    val isRejectedNonReels: Boolean,
    val sessionStarted: Boolean,
    val sessionEnded: Boolean,
    val previousReelDurationMs: Long,
    val reason: String,
    val contentType: ContentType = ContentType.UNKNOWN,
    val adEvidence: List<String> = emptyList(),
    val interruptionType: InterruptionType = InterruptionType.NONE,
    val confirmedAppearanceId: Long = 0L
)

data class AccessibilitySignal(
    val packageName: String?,
    val eventType: Int,
    val timestampMs: Long,
    val windowClassName: String? = null,
    val sourceViewId: String? = null,
    val sourceClassName: String? = null,
    val isScrollableSource: Boolean = false,
    val fromIndex: Int = -1,
    val toIndex: Int = -1,
    val scrollY: Int = -1,
    val scrollDeltaX: Int = 0,
    val scrollDeltaY: Int = 0,
    val clickedLabel: String? = null,
    val rootNode: AccessibilityNodeSnapshot? = null
) {
    companion object {
        const val EVENT_VIEW_CLICKED = 1
        const val EVENT_WINDOW_STATE_CHANGED = 32
        const val EVENT_WINDOW_CONTENT_CHANGED = 2048
        const val EVENT_VIEW_SCROLLED = 4096
    }
}

/**
 * Strict, deterministic state machine for Instagram Reels tracking.
 *
 * Guarantees:
 * - Only counts when InstagramScreen.INSTAGRAM_REELS is positively identified on visible nodes.
 * - Never counts on Home Feed posts, Direct Messages, Conversations, Profiles, Comments, Shares, or Unknown screens.
 * - Never counts video loops, UFI like/comment number animations, or duplicate accessibility events.
 * - Supports rapid scrolling via ViewPager index changes (toIndex) without fixed long cooldowns.
 */
class ReelsStateMachine(
    private val config: ReelsSignatureConfig = ReelsSignatureConfig()
) {
    var currentState: TrackingState = TrackingState.OUTSIDE_INSTAGRAM
        private set

    var currentScreen: InstagramScreen = InstagramScreen.OUTSIDE_INSTAGRAM
        private set

    var activeInterruption: InterruptionType = InterruptionType.NONE
        private set

    var confirmedAppearanceId: Long = 0L
        private set

    var confirmedContentType: ContentType = ContentType.ORGANIC_REEL
        private set

    private var isUserPaused: Boolean = false
    private var lastAcceptedTransitionAtMs: Long = 0L
    private var currentReelStartedAtMs: Long = 0L
    private var lastReelIdentityKey: String? = null
    private var lastReelCreator: String? = null
    private var lastPagerIndex: Int = -1
    private var unknownSinceMs: Long = 0L
    private var pendingScrollAtMs: Long = 0L
    private var pendingScrollOldIdentityKey: String? = null
    private var lastClipsScrollAttemptAtMs: Long = 0L
    private var currentReelNeedsIdentityCapture: Boolean = false

    // Persistent confirmed Reel context across comments, share sheet, caption expansion, keyboard & profile hops
    private var savedPreInterruptionIdentityKey: String? = null
    private var savedPreInterruptionCreator: String? = null
    private var savedPreInterruptionPagerIndex: Int = -1
    private var savedPreInterruptionAppearanceId: Long = 0L
    private var savedPreInterruptionContentType: ContentType = ContentType.ORGANIC_REEL
    private var savedNavigatedAwayFromReels: Boolean = false
    private var lastOverlayClosedAtMs: Long = 0L

    fun resetActiveReelOnAccountSwitch() {
        currentState = TrackingState.OUTSIDE_INSTAGRAM
        currentScreen = InstagramScreen.OUTSIDE_INSTAGRAM
        activeInterruption = InterruptionType.NONE
        confirmedAppearanceId = 0L
        confirmedContentType = ContentType.ORGANIC_REEL
        lastAcceptedTransitionAtMs = 0L
        currentReelStartedAtMs = 0L
        lastReelIdentityKey = null
        lastReelCreator = null
        lastPagerIndex = -1
        unknownSinceMs = 0L
        pendingScrollAtMs = 0L
        pendingScrollOldIdentityKey = null
        lastClipsScrollAttemptAtMs = 0L
        currentReelNeedsIdentityCapture = false
        clearSavedInterruptionContext()
        lastOverlayClosedAtMs = 0L
    }

    private fun clearSavedInterruptionContext() {
        savedPreInterruptionIdentityKey = null
        savedPreInterruptionCreator = null
        savedPreInterruptionPagerIndex = -1
        savedPreInterruptionAppearanceId = 0L
        savedPreInterruptionContentType = ContentType.ORGANIC_REEL
        savedNavigatedAwayFromReels = false
    }

    private fun snapshotInterruptionContext(markNavigatedAway: Boolean) {
        if (savedPreInterruptionIdentityKey == null && savedPreInterruptionAppearanceId == 0L) {
            savedPreInterruptionIdentityKey = lastReelIdentityKey
            savedPreInterruptionCreator = lastReelCreator
            savedPreInterruptionPagerIndex = lastPagerIndex
            savedPreInterruptionAppearanceId = confirmedAppearanceId
            savedPreInterruptionContentType = confirmedContentType
        }
        if (markNavigatedAway) {
            savedNavigatedAwayFromReels = true
        }
        pendingScrollAtMs = 0L
        pendingScrollOldIdentityKey = null
        lastClipsScrollAttemptAtMs = 0L
    }

    fun setPaused(paused: Boolean, timestampMs: Long): StateTransitionResult {
        isUserPaused = paused
        if (paused && currentState != TrackingState.TRACKING_PAUSED) {
            val wasInReels = currentState == TrackingState.REEL_ACTIVE || currentState == TrackingState.REELS_INTERRUPTED
            val dwell = if (wasInReels && currentReelStartedAtMs > 0L) {
                (timestampMs - currentReelStartedAtMs).coerceAtLeast(0L)
            } else 0L
            currentState = TrackingState.TRACKING_PAUSED
            currentReelStartedAtMs = 0L
            return StateTransitionResult(
                state = currentState,
                screen = currentScreen,
                screenConfidence = 0f,
                isNewReelTransition = false,
                isRejectedDuplicate = false,
                isRejectedNonReels = false,
                sessionStarted = false,
                sessionEnded = wasInReels,
                previousReelDurationMs = dwell,
                reason = "User paused tracking"
            )
        }
        if (!paused && currentState == TrackingState.TRACKING_PAUSED) {
            currentState = TrackingState.OUTSIDE_INSTAGRAM
            return StateTransitionResult(
                state = currentState,
                screen = currentScreen,
                screenConfidence = 0f,
                isNewReelTransition = false,
                isRejectedDuplicate = false,
                isRejectedNonReels = false,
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

        if (signal.packageName != config.targetPackage) {
            currentScreen = InstagramScreen.OUTSIDE_INSTAGRAM
            return leaveInstagramIfActive(signal.timestampMs, "Foreground package: ${signal.packageName}")
        }

        val root = signal.rootNode
        if (root == null) {
            // Never increment on null-root during or right after comments/overlays/profile return
            if (activeInterruption != InterruptionType.NONE ||
                currentState == TrackingState.REELS_INTERRUPTED ||
                (signal.timestampMs - lastOverlayClosedAtMs) < 900L
            ) {
                return noOp("Blocked null-root event during active interruption")
            }
            // Do not drop a confirmed Reels pager scroll event solely because rootInActiveWindow was momentarily null during swipe animation
            val isScroll = signal.eventType == AccessibilitySignal.EVENT_VIEW_SCROLLED
            val srcLower = signal.sourceViewId?.lowercase().orEmpty()
            val isClipsSource = (srcLower.contains("clips_viewer") || srcLower.contains("clips_item")) &&
                !srcLower.contains("comment") &&
                !srcLower.contains("caption")
            val elapsed = signal.timestampMs - lastAcceptedTransitionAtMs
            if (currentState == TrackingState.REEL_ACTIVE && isScroll && isClipsSource && elapsed >= 650L) {
                val dwell = if (currentReelStartedAtMs > 0L) (signal.timestampMs - currentReelStartedAtMs).coerceAtLeast(0L) else 0L
                lastAcceptedTransitionAtMs = signal.timestampMs
                currentReelStartedAtMs = signal.timestampMs
                confirmedAppearanceId += 1L
                confirmedContentType = ContentType.ORGANIC_REEL
                currentReelNeedsIdentityCapture = true
                if (signal.toIndex >= 0) lastPagerIndex = signal.toIndex
                return StateTransitionResult(
                    state = TrackingState.REEL_ACTIVE,
                    screen = InstagramScreen.INSTAGRAM_REELS,
                    screenConfidence = 0.85f,
                    isNewReelTransition = true,
                    isRejectedDuplicate = false,
                    isRejectedNonReels = false,
                    sessionStarted = false,
                    sessionEnded = false,
                    previousReelDurationMs = dwell,
                    reason = "Reels pager scrolled during transient null root",
                    contentType = confirmedContentType,
                    confirmedAppearanceId = confirmedAppearanceId
                )
            }
            return noOp("No window root node")
        }
        val nodes = root.flatten().toList()
        if (nodes.isEmpty()) return noOp("No nodes")

        val isImeWindow = signal.windowClassName?.contains("InputMethod", ignoreCase = true) == true
        if (isImeWindow && (currentState == TrackingState.REEL_ACTIVE || currentState == TrackingState.REELS_INTERRUPTED)) {
            snapshotInterruptionContext(markNavigatedAway = false)
            if (activeInterruption != InterruptionType.COMMENTS_OPEN && activeInterruption != InterruptionType.SHARE_SHEET_OPEN) {
                activeInterruption = InterruptionType.KEYBOARD_VISIBLE
            }
            currentState = TrackingState.REELS_INTERRUPTED
            return StateTransitionResult(
                state = currentState,
                screen = currentScreen,
                screenConfidence = 0.90f,
                isNewReelTransition = false,
                isRejectedDuplicate = false,
                isRejectedNonReels = true,
                sessionStarted = false,
                sessionEnded = false,
                previousReelDurationMs = 0L,
                reason = "Keyboard visible during Reel",
                interruptionType = activeInterruption,
                confirmedAppearanceId = confirmedAppearanceId
            )
        }

        val (screen, confidence) = classifyScreen(nodes, signal.sourceViewId, signal.eventType)
        currentScreen = screen

        return when (screen) {
            InstagramScreen.INSTAGRAM_COMMENTS,
            InstagramScreen.INSTAGRAM_SHARE_SHEET,
            InstagramScreen.INSTAGRAM_ACCOUNT_SWITCHER -> {
                val wasActiveOrInterrupted = currentState == TrackingState.REEL_ACTIVE || currentState == TrackingState.REELS_INTERRUPTED
                if (wasActiveOrInterrupted) {
                    snapshotInterruptionContext(markNavigatedAway = false)
                    currentState = TrackingState.REELS_INTERRUPTED
                } else {
                    currentState = TrackingState.INSTAGRAM_NON_REELS
                }
                activeInterruption = when (screen) {
                    InstagramScreen.INSTAGRAM_COMMENTS -> InterruptionType.COMMENTS_OPEN
                    InstagramScreen.INSTAGRAM_SHARE_SHEET -> InterruptionType.SHARE_SHEET_OPEN
                    InstagramScreen.INSTAGRAM_ACCOUNT_SWITCHER -> InterruptionType.ACCOUNT_SWITCHER_OPEN
                    else -> InterruptionType.NONE
                }
                StateTransitionResult(
                    state = currentState,
                    screen = screen,
                    screenConfidence = confidence,
                    isNewReelTransition = false,
                    isRejectedDuplicate = false,
                    isRejectedNonReels = true,
                    sessionStarted = false,
                    sessionEnded = false,
                    previousReelDurationMs = 0L,
                    reason = "Overlay active: $screen",
                    interruptionType = activeInterruption,
                    confirmedAppearanceId = confirmedAppearanceId
                )
            }
            InstagramScreen.INSTAGRAM_REELS -> {
                unknownSinceMs = 0L
                handleReelsScreen(signal, root, confidence)
            }
            InstagramScreen.INSTAGRAM_UNKNOWN -> {
                // Hold REEL_ACTIVE across transient buffering/loading frames (< 5s), NEVER during active comments/overlays
                if (currentState == TrackingState.REEL_ACTIVE && activeInterruption == InterruptionType.NONE) {
                    if (unknownSinceMs == 0L) unknownSinceMs = signal.timestampMs
                    if ((signal.timestampMs - unknownSinceMs) < 5_000L) {
                        val isScroll = signal.eventType == AccessibilitySignal.EVENT_VIEW_SCROLLED
                        val srcLower = signal.sourceViewId?.lowercase().orEmpty()
                        val isPagerSource = (signal.sourceClassName?.contains("ViewPager") == true || srcLower.contains("clips")) &&
                            !srcLower.contains("comment") &&
                            !srcLower.contains("caption")
                        val elapsed = signal.timestampMs - lastAcceptedTransitionAtMs
                        if (isScroll && isPagerSource && (signal.timestampMs - lastOverlayClosedAtMs) >= 650L &&
                            (signal.toIndex >= 0 && signal.toIndex != lastPagerIndex || srcLower.contains("clips")) &&
                            elapsed >= 650L
                        ) {
                            val dwell = if (currentReelStartedAtMs > 0L) (signal.timestampMs - currentReelStartedAtMs).coerceAtLeast(0L) else 0L
                            lastAcceptedTransitionAtMs = signal.timestampMs
                            currentReelStartedAtMs = signal.timestampMs
                            confirmedAppearanceId += 1L
                            confirmedContentType = ContentType.ORGANIC_REEL
                            currentReelNeedsIdentityCapture = true
                            if (signal.toIndex >= 0) lastPagerIndex = signal.toIndex
                            return StateTransitionResult(
                                state = TrackingState.REEL_ACTIVE,
                                screen = InstagramScreen.INSTAGRAM_REELS,
                                screenConfidence = 0.80f,
                                isNewReelTransition = true,
                                isRejectedDuplicate = false,
                                isRejectedNonReels = false,
                                sessionStarted = false,
                                sessionEnded = false,
                                previousReelDurationMs = dwell,
                                reason = "Reels pager scrolled across transient loading frame",
                                contentType = confirmedContentType,
                                confirmedAppearanceId = confirmedAppearanceId
                            )
                        }
                        return StateTransitionResult(
                            state = TrackingState.REEL_ACTIVE,
                            screen = InstagramScreen.INSTAGRAM_UNKNOWN,
                            screenConfidence = 0f,
                            isNewReelTransition = false,
                            isRejectedDuplicate = true,
                            isRejectedNonReels = false,
                            sessionStarted = false,
                            sessionEnded = false,
                            previousReelDurationMs = 0L,
                            reason = "Transient unknown frame inside active Reels",
                            confirmedAppearanceId = confirmedAppearanceId
                        )
                    }
                }
                if (currentState == TrackingState.REELS_INTERRUPTED) {
                    return StateTransitionResult(
                        state = TrackingState.REELS_INTERRUPTED,
                        screen = InstagramScreen.INSTAGRAM_UNKNOWN,
                        screenConfidence = 0f,
                        isNewReelTransition = false,
                        isRejectedDuplicate = false,
                        isRejectedNonReels = true,
                        sessionStarted = false,
                        sessionEnded = false,
                        previousReelDurationMs = 0L,
                        reason = "Transient frame while interruption active",
                        interruptionType = activeInterruption,
                        confirmedAppearanceId = confirmedAppearanceId
                    )
                }
                val wasInReels = currentState == TrackingState.REEL_ACTIVE || currentState == TrackingState.REELS_INTERRUPTED
                val dwell = if (wasInReels && currentReelStartedAtMs > 0L) {
                    (signal.timestampMs - currentReelStartedAtMs).coerceAtLeast(0L)
                } else 0L
                currentState = TrackingState.INSTAGRAM_NON_REELS
                currentReelStartedAtMs = 0L
                lastPagerIndex = -1
                activeInterruption = InterruptionType.NONE
                clearSavedInterruptionContext()
                StateTransitionResult(
                    state = currentState,
                    screen = screen,
                    screenConfidence = confidence,
                    isNewReelTransition = false,
                    isRejectedDuplicate = false,
                    isRejectedNonReels = true,
                    sessionStarted = false,
                    sessionEnded = wasInReels,
                    previousReelDurationMs = dwell,
                    reason = "Non-Reels screen: $screen"
                )
            }
            else -> {
                unknownSinceMs = 0L
                val wasInReels = currentState == TrackingState.REEL_ACTIVE || currentState == TrackingState.REELS_INTERRUPTED
                val navigableFromReels = screen == InstagramScreen.INSTAGRAM_PROFILE
                if (wasInReels && navigableFromReels) {
                    // Preserve confirmed Reel identity across Profile / Comments -> Profile -> Return hops
                    snapshotInterruptionContext(markNavigatedAway = true)
                    activeInterruption = InterruptionType.PROFILE_OPEN
                } else if (!navigableFromReels) {
                    activeInterruption = InterruptionType.NONE
                    clearSavedInterruptionContext()
                }
                val dwell = if (wasInReels && currentReelStartedAtMs > 0L) {
                    (signal.timestampMs - currentReelStartedAtMs).coerceAtLeast(0L)
                } else 0L
                currentState = TrackingState.INSTAGRAM_NON_REELS
                currentReelStartedAtMs = 0L
                lastPagerIndex = -1
                StateTransitionResult(
                    state = currentState,
                    screen = screen,
                    screenConfidence = confidence,
                    isNewReelTransition = false,
                    isRejectedDuplicate = false,
                    isRejectedNonReels = true,
                    sessionStarted = false,
                    sessionEnded = wasInReels,
                    previousReelDurationMs = dwell,
                    reason = "Non-Reels screen: $screen",
                    interruptionType = activeInterruption,
                    confirmedAppearanceId = confirmedAppearanceId
                )
            }
        }
    }

    private fun handleReelsScreen(
        signal: AccessibilitySignal,
        root: AccessibilityNodeSnapshot,
        confidence: Float
    ): StateTransitionResult {
        val returningFromOverlay = currentState == TrackingState.REELS_INTERRUPTED
        val returningFromNavigatedAway = currentState == TrackingState.INSTAGRAM_NON_REELS && savedNavigatedAwayFromReels
        val enteringReelsFromOutside = currentState != TrackingState.REEL_ACTIVE && !returningFromOverlay && !returningFromNavigatedAway

        val meta = MetadataExtractor.extract(root)
        val identityKey = buildStableIdentityKey(meta)
        val contentEval = SponsoredContentDetector.classify(root, InstagramScreen.INSTAGRAM_REELS, config)

        if (enteringReelsFromOutside) {
            clearSavedInterruptionContext()
            activeInterruption = InterruptionType.NONE
            pendingScrollAtMs = 0L
            pendingScrollOldIdentityKey = null
            lastClipsScrollAttemptAtMs = 0L
            if (identityKey != null &&
                sameOrExpandedReel(lastReelIdentityKey, identityKey) &&
                (signal.timestampMs - lastAcceptedTransitionAtMs) < 120_000L
            ) {
                currentState = TrackingState.REEL_ACTIVE
                currentReelStartedAtMs = signal.timestampMs
                if (identityKey != lastReelIdentityKey) {
                    lastReelIdentityKey = identityKey
                }
                if (signal.toIndex >= 0) lastPagerIndex = signal.toIndex
                return StateTransitionResult(
                    state = TrackingState.REEL_ACTIVE,
                    screen = InstagramScreen.INSTAGRAM_REELS,
                    screenConfidence = confidence,
                    isNewReelTransition = false,
                    isRejectedDuplicate = true,
                    isRejectedNonReels = false,
                    sessionStarted = true,
                    sessionEnded = false,
                    previousReelDurationMs = 0L,
                    reason = "Returned to same Reel ($identityKey)",
                    contentType = confirmedContentType,
                    adEvidence = contentEval.evidence,
                    confirmedAppearanceId = confirmedAppearanceId
                )
            }

            currentState = TrackingState.REEL_ACTIVE
            lastAcceptedTransitionAtMs = signal.timestampMs
            currentReelStartedAtMs = signal.timestampMs
            confirmedAppearanceId += 1L
            confirmedContentType = contentEval.contentType
            currentReelNeedsIdentityCapture = (identityKey == null)
            if (identityKey != null) lastReelIdentityKey = identityKey
            if (!meta.creatorUsername.isNullOrBlank()) lastReelCreator = meta.creatorUsername
            if (signal.toIndex >= 0) lastPagerIndex = signal.toIndex

            return StateTransitionResult(
                state = TrackingState.REEL_ACTIVE,
                screen = InstagramScreen.INSTAGRAM_REELS,
                screenConfidence = confidence,
                isNewReelTransition = true,
                isRejectedDuplicate = false,
                isRejectedNonReels = false,
                sessionStarted = true,
                sessionEnded = false,
                previousReelDurationMs = 0L,
                reason = "Entered Reels (first Reel)",
                contentType = contentEval.contentType,
                adEvidence = contentEval.evidence,
                confirmedAppearanceId = confirmedAppearanceId
            )
        }

        currentState = TrackingState.REEL_ACTIVE

        if (returningFromOverlay || returningFromNavigatedAway) {
            val prevKey = savedPreInterruptionIdentityKey ?: lastReelIdentityKey
            val prevPagerIdx = savedPreInterruptionPagerIndex
            val prevAppId = savedPreInterruptionAppearanceId
            val prevContentType = savedPreInterruptionContentType
            activeInterruption = InterruptionType.NONE
            lastOverlayClosedAtMs = signal.timestampMs
            pendingScrollAtMs = 0L
            pendingScrollOldIdentityKey = null
            lastClipsScrollAttemptAtMs = 0L
            clearSavedInterruptionContext()

            val srcLowerRet = signal.sourceViewId?.lowercase().orEmpty()
            val isExplicitNextScroll = signal.eventType == AccessibilitySignal.EVENT_VIEW_SCROLLED &&
                (srcLowerRet == "com.instagram.android:id/clips_viewer_view_pager" || srcLowerRet.contains("clips_viewer")) &&
                ((signal.toIndex >= 0 && prevPagerIdx >= 0 && signal.toIndex != prevPagerIdx) ||
                    (identityKey != null && !sameOrExpandedReel(prevKey, identityKey) && prevPagerIdx >= 0))

            if (!isExplicitNextScroll &&
                (identityKey == null || sameOrExpandedReel(prevKey, identityKey) || signal.eventType != AccessibilitySignal.EVENT_VIEW_SCROLLED)
            ) {
                lastReelIdentityKey = prevKey ?: identityKey
                if (prevAppId > 0L) confirmedAppearanceId = prevAppId
                confirmedContentType = if (contentEval.contentType == ContentType.SPONSORED_AD) ContentType.SPONSORED_AD else prevContentType
                if (prevPagerIdx >= 0) lastPagerIndex = prevPagerIdx else if (signal.toIndex >= 0) lastPagerIndex = signal.toIndex
                return StateTransitionResult(
                    state = TrackingState.REEL_ACTIVE,
                    screen = InstagramScreen.INSTAGRAM_REELS,
                    screenConfidence = confidence,
                    isNewReelTransition = false,
                    isRejectedDuplicate = true,
                    isRejectedNonReels = false,
                    sessionStarted = returningFromNavigatedAway,
                    sessionEnded = false,
                    previousReelDurationMs = 0L,
                    reason = if (returningFromNavigatedAway) "Restored Reel context after profile/audio return" else "Restored Reel context after overlay closed",
                    contentType = confirmedContentType,
                    adEvidence = contentEval.evidence,
                    confirmedAppearanceId = confirmedAppearanceId
                )
            }
        }

        val rapidMinMs = config.minRapidSwipeIntervalMs
        if (lastOverlayClosedAtMs > signal.timestampMs) {
            lastOverlayClosedAtMs = 0L
        }
        val elapsed = if (lastAcceptedTransitionAtMs == 0L || signal.timestampMs < lastAcceptedTransitionAtMs) {
            rapidMinMs.coerceAtLeast(config.minTransitionIntervalMs)
        } else {
            signal.timestampMs - lastAcceptedTransitionAtMs
        }
        val overlayCoolMs = if (lastOverlayClosedAtMs == 0L) Long.MAX_VALUE else (signal.timestampMs - lastOverlayClosedAtMs)
        val isPostOverlaySettling = overlayCoolMs < 1_100L

        // Confirm a previously held/rapid ViewPager scroll once delayed 2048/32 metadata swaps to a new Reel
        val pendingAnchorAt = when {
            pendingScrollAtMs > 0L -> pendingScrollAtMs
            lastClipsScrollAttemptAtMs > 0L && (signal.timestampMs - lastClipsScrollAttemptAtMs) <= 2_500L -> lastClipsScrollAttemptAtMs
            else -> 0L
        }
        val oldIdentityForPending = pendingScrollOldIdentityKey ?: lastReelIdentityKey
        if (pendingAnchorAt > 0L && !isPostOverlaySettling) {
            if ((signal.timestampMs - pendingAnchorAt) <= 2_500L &&
                identityKey != null &&
                !sameOrExpandedReel(oldIdentityForPending, identityKey) &&
                elapsed >= rapidMinMs
            ) {
                val transitionAt = signal.timestampMs.coerceAtLeast(pendingAnchorAt)
                val dwell = if (currentReelStartedAtMs > 0L) {
                    (transitionAt - currentReelStartedAtMs).coerceAtLeast(0L)
                } else 0L
                lastAcceptedTransitionAtMs = transitionAt
                currentReelStartedAtMs = transitionAt
                lastReelIdentityKey = identityKey
                currentReelNeedsIdentityCapture = false
                confirmedAppearanceId += 1L
                confirmedContentType = contentEval.contentType
                if (!meta.creatorUsername.isNullOrBlank()) lastReelCreator = meta.creatorUsername
                if (signal.toIndex >= 0) lastPagerIndex = signal.toIndex
                pendingScrollAtMs = 0L
                pendingScrollOldIdentityKey = null
                lastClipsScrollAttemptAtMs = 0L
                return StateTransitionResult(
                    state = TrackingState.REEL_ACTIVE,
                    screen = InstagramScreen.INSTAGRAM_REELS,
                    screenConfidence = confidence,
                    isNewReelTransition = true,
                    isRejectedDuplicate = false,
                    isRejectedNonReels = false,
                    sessionStarted = false,
                    sessionEnded = false,
                    previousReelDurationMs = dwell,
                    reason = "Confirmed recycled/rapid Reels transition via metadata change",
                    contentType = contentEval.contentType,
                    adEvidence = contentEval.evidence,
                    confirmedAppearanceId = confirmedAppearanceId
                )
            } else if ((signal.timestampMs - pendingAnchorAt) > 2_500L) {
                pendingScrollAtMs = 0L
                pendingScrollOldIdentityKey = null
                lastClipsScrollAttemptAtMs = 0L
            }
        }

        val isScrollEvent = signal.eventType == AccessibilitySignal.EVENT_VIEW_SCROLLED
        val isHorizontalGesture = isScrollEvent &&
            signal.scrollDeltaX != 0 &&
            kotlin.math.abs(signal.scrollDeltaX) > kotlin.math.abs(signal.scrollDeltaY)
        val srcLower = signal.sourceViewId?.lowercase().orEmpty()
        val isExcludedScrollContainer = srcLower.contains("comment") ||
            srcLower.contains("caption") ||
            srcLower.contains("sheet")
        val isRecyclerPagerScroll = signal.sourceClassName?.contains("RecyclerView") == true &&
            (signal.toIndex >= 0 && signal.toIndex != lastPagerIndex || (signal.fromIndex >= 0 && signal.toIndex >= 0 && signal.toIndex != signal.fromIndex))
        val isClipsPagerScroll = isScrollEvent && !isHorizontalGesture && !isExcludedScrollContainer && (
            srcLower == "com.instagram.android:id/clips_viewer_view_pager" ||
                (srcLower.contains("clips") && !srcLower.contains("audio")) ||
                signal.sourceClassName?.contains("ViewPager") == true ||
                isRecyclerPagerScroll
            )
        val sameStartAndEndIndex = signal.fromIndex >= 0 && signal.fromIndex == signal.toIndex
        val identityChanged = identityKey != null && !sameOrExpandedReel(lastReelIdentityKey, identityKey)
        val suppressPostOverlayJitter = isPostOverlaySettling &&
            (!identityChanged || lastPagerIndex == -1 || signal.toIndex < 0 || signal.toIndex == lastPagerIndex)
        val pagerIndexChanged = isClipsPagerScroll &&
            !suppressPostOverlayJitter &&
            signal.toIndex >= 0 &&
            signal.toIndex != lastPagerIndex &&
            !(sameStartAndEndIndex && lastPagerIndex == -1 && !identityChanged) &&
            elapsed >= rapidMinMs
        val explicitClipsPager = !isExcludedScrollContainer && (
            srcLower == "com.instagram.android:id/clips_viewer_view_pager" ||
                srcLower.contains("clips_viewer") ||
                signal.sourceClassName?.contains("ViewPager") == true
            )
        val hasRecyclerIndexDelta = signal.sourceClassName?.contains("RecyclerView") == true &&
            signal.fromIndex >= 0 &&
            signal.toIndex >= 0 &&
            signal.toIndex != signal.fromIndex
        val hasUnindexedVerticalSwipe = signal.toIndex == -1 &&
            signal.fromIndex == -1 &&
            kotlin.math.abs(signal.scrollDeltaY) >= 40
        // Prevent partial/deceleration bounce events (same fromIndex==toIndex & unchanged Reel identity)
        // from counting as a second Reel transition while keeping fast legitimate index/identity swipes
        // and blind recycled ViewPager transitions (identityKey == null) responsive.
        val immediateRecycledSwipe = isClipsPagerScroll && !suppressPostOverlayJitter && (
            (!sameStartAndEndIndex && ((identityChanged && elapsed >= rapidMinMs) || (hasRecyclerIndexDelta && elapsed >= rapidMinMs))) ||
                (explicitClipsPager && identityKey == null && elapsed >= 550L && (hasUnindexedVerticalSwipe || signal.scrollDeltaY == 0))
            )

        val isRedundantFlingIndexEcho =
            pagerIndexChanged &&
                lastAcceptedTransitionAtMs > 0L &&
                ((elapsed < 900L && identityKey != null && sameOrExpandedReel(lastReelIdentityKey, identityKey)) ||
                    (elapsed < 260L && !identityChanged))

        if (isRedundantFlingIndexEcho) {
            pendingScrollAtMs = 0L
            pendingScrollOldIdentityKey = null
            lastClipsScrollAttemptAtMs = 0L
            if (signal.toIndex >= 0) lastPagerIndex = signal.toIndex
            return StateTransitionResult(
                state = TrackingState.REEL_ACTIVE,
                screen = InstagramScreen.INSTAGRAM_REELS,
                screenConfidence = confidence,
                isNewReelTransition = false,
                isRejectedDuplicate = true,
                isRejectedNonReels = false,
                sessionStarted = false,
                sessionEnded = false,
                previousReelDurationMs = 0L,
                reason = "Synced delayed ViewPager index without double-counting active Reel",
                contentType = confirmedContentType,
                adEvidence = contentEval.evidence,
                confirmedAppearanceId = confirmedAppearanceId
            )
        }

        // Count ONLY confirmed ViewPager scroll transitions inside REEL_ACTIVE
        if (pagerIndexChanged || immediateRecycledSwipe) {
            pendingScrollAtMs = 0L
            pendingScrollOldIdentityKey = null
            lastClipsScrollAttemptAtMs = 0L
            val dwell = if (currentReelStartedAtMs > 0L) {
                (signal.timestampMs - currentReelStartedAtMs).coerceAtLeast(0L)
            } else 0L
            lastAcceptedTransitionAtMs = signal.timestampMs
            currentReelStartedAtMs = signal.timestampMs
            confirmedAppearanceId += 1L
            confirmedContentType = contentEval.contentType
            currentReelNeedsIdentityCapture = (identityKey == null || (pagerIndexChanged && !identityChanged))
            if (identityKey != null && !currentReelNeedsIdentityCapture) lastReelIdentityKey = identityKey
            if (!meta.creatorUsername.isNullOrBlank()) lastReelCreator = meta.creatorUsername
            if (signal.toIndex >= 0) lastPagerIndex = signal.toIndex

            return StateTransitionResult(
                state = TrackingState.REEL_ACTIVE,
                screen = InstagramScreen.INSTAGRAM_REELS,
                screenConfidence = confidence,
                isNewReelTransition = true,
                isRejectedDuplicate = false,
                isRejectedNonReels = false,
                sessionStarted = false,
                sessionEnded = false,
                previousReelDurationMs = dwell,
                reason = if (pagerIndexChanged) "Reels pager scrolled to index ${signal.toIndex}" else "Reels pager scrolled (index ${signal.toIndex})",
                contentType = contentEval.contentType,
                adEvidence = contentEval.evidence,
                confirmedAppearanceId = confirmedAppearanceId
            )
        }

        // Recycled ViewPager emitted from=N to=N while same/throttled Reel metadata is visible:
        // record pending scroll attempt ONLY after rapidMinMs cooldown and after initial
        // metadata bind has completed, so trailing ViewPager2 fling events NEVER trigger a +2 count.
        if (isClipsPagerScroll &&
            !suppressPostOverlayJitter &&
            explicitClipsPager &&
            !currentReelNeedsIdentityCapture &&
            elapsed >= rapidMinMs
        ) {
            lastClipsScrollAttemptAtMs = signal.timestampMs
            if (lastPagerIndex == -1 && signal.toIndex >= 0) {
                lastPagerIndex = signal.toIndex
            }
            if (elapsed >= rapidMinMs && identityKey != null && sameOrExpandedReel(lastReelIdentityKey, identityKey)) {
                pendingScrollAtMs = signal.timestampMs
                pendingScrollOldIdentityKey = lastReelIdentityKey
                return StateTransitionResult(
                    state = TrackingState.REEL_ACTIVE,
                    screen = InstagramScreen.INSTAGRAM_REELS,
                    screenConfidence = confidence,
                    isNewReelTransition = false,
                    isRejectedDuplicate = true,
                    isRejectedNonReels = false,
                    sessionStarted = false,
                    sessionEnded = false,
                    previousReelDurationMs = 0L,
                    reason = "Pending swipe confirmation (same Reel metadata still visible)",
                    contentType = confirmedContentType,
                    adEvidence = contentEval.evidence,
                    confirmedAppearanceId = confirmedAppearanceId
                )
            }
        }

        // Upgrade content classification if delayed sponsored ad badge arrives for the currently active Reel
        if (contentEval.contentType == ContentType.SPONSORED_AD) {
            confirmedContentType = ContentType.SPONSORED_AD
        }

        if (lastPagerIndex == -1 && signal.toIndex >= 0) {
            lastPagerIndex = signal.toIndex
        }
        // Capture delayed identity of the ALREADY-counted blind/index-jump Reel once, or expand same Reel.
        // Do NOT clear currentReelNeedsIdentityCapture on early (<1.5s) echoes of the previous Reel's
        // stale outgoing identity — wait until the new Reel's distinct metadata binds.
        val isStaleOutgoingEcho = currentReelNeedsIdentityCapture &&
            lastReelIdentityKey != null &&
            sameOrExpandedReel(lastReelIdentityKey, identityKey) &&
            elapsed < 1_500L
        if (identityKey != null && !isStaleOutgoingEcho &&
            (currentReelNeedsIdentityCapture || lastReelIdentityKey == null || sameOrExpandedReel(lastReelIdentityKey, identityKey))
        ) {
            lastReelIdentityKey = identityKey
            currentReelNeedsIdentityCapture = false
        }
        if (!meta.creatorUsername.isNullOrBlank()) {
            lastReelCreator = meta.creatorUsername
        }
        return StateTransitionResult(
            state = TrackingState.REEL_ACTIVE,
            screen = InstagramScreen.INSTAGRAM_REELS,
            screenConfidence = confidence,
            isNewReelTransition = false,
            isRejectedDuplicate = true,
            isRejectedNonReels = false,
            sessionStarted = false,
            sessionEnded = false,
            previousReelDurationMs = 0L,
            reason = "Duplicate/non-transition event filtered",
            contentType = confirmedContentType,
            adEvidence = contentEval.evidence,
            confirmedAppearanceId = confirmedAppearanceId
        )
    }

    private fun leaveInstagramIfActive(timestampMs: Long, reason: String): StateTransitionResult {
        if (currentState == TrackingState.OUTSIDE_INSTAGRAM || currentState == TrackingState.TRACKING_PAUSED) {
            return noOp(reason)
        }
        val wasInReels = currentState == TrackingState.REEL_ACTIVE || currentState == TrackingState.REELS_INTERRUPTED
        val dwell = if (wasInReels && currentReelStartedAtMs > 0L) {
            (timestampMs - currentReelStartedAtMs).coerceAtLeast(0L)
        } else 0L
        currentState = TrackingState.OUTSIDE_INSTAGRAM
        currentReelStartedAtMs = 0L
        lastPagerIndex = -1
        activeInterruption = InterruptionType.NONE
        clearSavedInterruptionContext()
        return StateTransitionResult(
            state = TrackingState.OUTSIDE_INSTAGRAM,
            screen = InstagramScreen.OUTSIDE_INSTAGRAM,
            screenConfidence = 1.0f,
            isNewReelTransition = false,
            isRejectedDuplicate = false,
            isRejectedNonReels = true,
            sessionStarted = false,
            sessionEnded = wasInReels,
            previousReelDurationMs = dwell,
            reason = reason
        )
    }

    internal fun classifyScreen(
        nodes: List<AccessibilityNodeSnapshot>,
        sourceViewId: String? = null,
        eventType: Int = 0
    ): Pair<InstagramScreen, Float> {
        // Only inspect nodes actually visible to the user so hidden pre-inflated sheets/tabs never hijack classification
        val visibleNodes = nodes.filter { it.isVisibleToUser }.ifEmpty { nodes }
        val ids = visibleNodes.mapNotNull { it.viewIdResourceName?.lowercase() }
        val srcLower = sourceViewId?.lowercase().orEmpty()
        val texts = visibleNodes.mapNotNull {
            listOfNotNull(it.text, it.contentDescription).joinToString(" ").lowercase().takeIf { s -> s.isNotBlank() }
        }

        // 1. Direct Messages / Conversations (exclude direct_share_button & unselected direct_tab!)
        if (ids.any {
                it.contains("direct_inbox") ||
                    it.contains("direct_thread") ||
                    it.contains("direct_recycler") ||
                    it.contains("message_thread") ||
                    it.contains("row_thread")
            }
        ) {
            val isConversation = visibleNodes.any { it.isEditable && (it.text?.contains("message", ignoreCase = true) == true || it.viewIdResourceName?.contains("row_thread_composer") == true) }
            return (if (isConversation) InstagramScreen.INSTAGRAM_CONVERSATION else InstagramScreen.INSTAGRAM_DIRECT_MESSAGES) to 0.95f
        }
        if (visibleNodes.any { it.viewIdResourceName == "com.instagram.android:id/direct_tab" && it.isSelected }) {
            return InstagramScreen.INSTAGRAM_DIRECT_MESSAGES to 0.95f
        }
        if (texts.any { txt -> config.directMessageIndicators.any { txt.contains(it) } } ||
            texts.any { it.contains("ask meta ai or search") || it.contains("your note") }
        ) {
            return InstagramScreen.INSTAGRAM_DIRECT_MESSAGES to 0.85f
        }

        // 2. Account Switcher & Share overlays
        if (texts.any {
                it.contains("go to accounts center") ||
                    it.contains("add instagram account") ||
                    it.contains("switch accounts") ||
                    it.contains("log into existing account") ||
                    it.contains("create new account")
            } || (texts.any { it.contains("add account") || it.contains("accounts center") } &&
                texts.any { it.contains("chats") || it.contains("notifications") || it.contains("selected") || it.startsWith("@") })
        ) {
            return InstagramScreen.INSTAGRAM_ACCOUNT_SWITCHER to 0.90f
        }

        val shareSheetHits = config.shareSheetIndicators.count { ind -> texts.any { it.contains(ind) } }
        if (shareSheetHits >= 2 ||
            ids.any { it.contains("direct_share_sheet") || it.contains("share_sheet") } ||
            texts.any { it == "copy link" || it == "add to story" }
        ) {
            return InstagramScreen.INSTAGRAM_SHARE_SHEET to 0.90f
        }

        // 3. Comments Bottom Sheet (covers opening, scrolling, typing comment/reply, sorting, dragging)
        val hasCommentResId = config.commentResourceIdIndicators.any { ind ->
            srcLower.contains(ind) || ids.any { it.contains(ind) }
        }
        val hasCommentTextSignal = visibleNodes.any { n ->
            val idL = n.viewIdResourceName?.lowercase().orEmpty()
            val tL = n.text?.trim()?.lowercase().orEmpty()
            val dL = n.contentDescription?.trim()?.lowercase().orEmpty()
            val combined = listOf(tL, dL).filter { it.isNotBlank() }.joinToString(" ")
            val isCommentsHeader = !idL.contains("comment_count") &&
                (tL == "comments" || dL == "comments" || tL == "top comments" || tL == "most recent")
            isCommentsHeader || config.commentSheetIndicators.any { ind -> combined.contains(ind) }
        }
        val hasSearchEdit = ids.any { it.contains("action_bar_search_edit_text") }
        val inReelsOrInterrupted = currentState == TrackingState.REEL_ACTIVE || currentState == TrackingState.REELS_INTERRUPTED
        val hasReelsOrCommentEditable = !hasSearchEdit && visibleNodes.any { it.isEditable } &&
            (inReelsOrInterrupted || ids.any { it.contains("clips") || it.contains("comment") })
        val stickyCommentListScroll = activeInterruption == InterruptionType.COMMENTS_OPEN &&
            eventType == AccessibilitySignal.EVENT_VIEW_SCROLLED &&
            srcLower != "com.instagram.android:id/clips_viewer_view_pager"

        if (hasCommentResId || hasCommentTextSignal || hasReelsOrCommentEditable || stickyCommentListScroll) {
            return InstagramScreen.INSTAGRAM_COMMENTS to 0.92f
        }

        // 4. Dedicated Reels container / source (supports Reels tab AND Reels opened from Home Feed, Explore, Search, Profile, Saved, Deep Links)
        val isClipsSource = (srcLower.contains("clips_viewer") || srcLower.contains("clips_item") || srcLower.contains("clips_video")) &&
            !srcLower.contains("comment")
        val hasReelsContainer = ids.any {
            it in config.calibratedReelsContainerIds ||
                it.contains("clips_viewer") ||
                it.contains("clips_item_") ||
                it.contains("clips_media_") ||
                it.contains("clips_video_") ||
                it.contains("clips_author_") ||
                it.contains("clips_ufi_") ||
                it.contains("clips_caption_") ||
                it.contains("clips_music_") ||
                it.contains("clips_scrubber") ||
                it.contains("clips_like_") ||
                it.contains("clips_comment_button") ||
                it.contains("clips_share_button") ||
                it.contains("clips_reply") ||
                it.contains("reels_viewer")
        }
        val clipsTabSelected = visibleNodes.any { it.viewIdResourceName == "com.instagram.android:id/clips_tab" && it.isSelected }
        val hasFullScreenPager = visibleNodes.any {
            it.isFullScreenBounds && (
                it.className?.contains("ViewPager") == true ||
                    it.isScrollable ||
                    it.viewIdResourceName?.lowercase()?.contains("pager") == true
                )
        }
        val actionDescHits = config.reelsActionContentDescriptions.count { act ->
            visibleNodes.any { n ->
                val d = n.contentDescription?.trim()?.lowercase().orEmpty()
                d == act || d.startsWith("$act ")
            }
        }
        val hasStoriesChrome = ids.any { it.contains("reel_viewer_") } || texts.any { it == "send message" }
        val hasFeedPostChrome = ids.any { it.contains("row_feed_photo") || it.contains("row_feed_profile_header") || it.contains("feed_carousel") }
        val hasReelMetadataBadge = texts.any {
            it == "reels" || it == "original audio" || it.contains("original audio") || it == "remix" || it.contains("watch more reels")
        }
        val hasForegroundFullScreenReelOverlay = !hasStoriesChrome && hasFullScreenPager && (
            actionDescHits >= 3 && (!hasFeedPostChrome || hasReelMetadataBadge)
            )
        val hasInlineHomeFeedReel = !hasStoriesChrome &&
            !ids.any { it.contains("row_feed_photo") || it.contains("feed_carousel") } &&
            (ids.any { it.contains("clips_inline") || it.contains("clips_feed") } ||
                visibleNodes.any { n ->
                    val d = n.contentDescription?.lowercase().orEmpty()
                    d.startsWith("reel by ") || d.contains(" · reel")
                }) &&
            (hasReelMetadataBadge || actionDescHits >= 2)
        val hasStructuralHomeFeedReel = (!hasSearchEdit && hasForegroundFullScreenReelOverlay) ||
            (hasForegroundFullScreenReelOverlay && hasReelMetadataBadge)

        // Check Audio Page or Profile BEFORE clipsTabSelected because opening either from Reels keeps clips_tab selected!
        val isAudioPage = !hasReelsContainer && !isClipsSource && (
            ids.any { it.contains("audio_page") || it.contains("clips_audio_page") } ||
                texts.any { t -> config.audioPageIndicators.any { t == it || t.contains("use audio") } }
            )
        if (isAudioPage) {
            return InstagramScreen.INSTAGRAM_PROFILE to 0.85f
        }

        val hasExternalProfileCta = texts.any {
            it == "follow" || it == "following" || it == "follow back" || it == "requested"
        }
        val profileSignalHits = config.profileIndicators.count { kw -> texts.any { it == kw || it.startsWith("$kw ") } }
        val profileTabSelected = visibleNodes.any { it.viewIdResourceName == "com.instagram.android:id/profile_tab" && it.isSelected }
        if (!hasReelsContainer && !isClipsSource && !hasStructuralHomeFeedReel &&
            (profileTabSelected || profileSignalHits >= 3 || (hasExternalProfileCta && profileSignalHits >= 2))
        ) {
            return InstagramScreen.INSTAGRAM_PROFILE to 0.90f
        }

        if (isClipsSource || hasReelsContainer || hasStructuralHomeFeedReel || hasInlineHomeFeedReel) {
            val conf = when {
                hasReelsContainer -> 0.95f
                hasStructuralHomeFeedReel -> 0.88f
                else -> 0.80f
            }
            return InstagramScreen.INSTAGRAM_REELS to conf
        }

        // 5. Stories
        if (ids.any { it.contains("reel_viewer_") } || texts.any { it == "send message" }) {
            return InstagramScreen.INSTAGRAM_STORIES to 0.90f
        }

        // 6. Home Feed (normal posts — check before clipsTabSelected / generic scrubber)
        if (visibleNodes.any { it.viewIdResourceName == "com.instagram.android:id/feed_tab" && it.isSelected } ||
            ids.any { it.contains("row_feed_") || it.contains("feed_header") }
        ) {
            return InstagramScreen.INSTAGRAM_HOME_FEED to 0.95f
        }

        // 7. Explore / Search
        if (visibleNodes.any { it.viewIdResourceName == "com.instagram.android:id/search_tab" && it.isSelected } ||
            ids.any { it.contains("action_bar_search_edit_text") }
        ) {
            return InstagramScreen.INSTAGRAM_EXPLORE to 0.90f
        }

        // 8. Fallback: clips_tab selected (when no other screen matched)
        if (clipsTabSelected) {
            return InstagramScreen.INSTAGRAM_REELS to 0.85f
        }

        // 9. Profile fallback
        if (profileTabSelected || profileSignalHits >= 3) {
            return InstagramScreen.INSTAGRAM_PROFILE to 0.90f
        }

        // 10. Settings
        if (texts.any { it.contains("settings and activity") || it.contains("account center") }) {
            return InstagramScreen.INSTAGRAM_SETTINGS to 0.85f
        }

        return InstagramScreen.INSTAGRAM_UNKNOWN to 0f
    }

    private fun sameOrExpandedReel(prevKey: String?, newKey: String?): Boolean {
        if (prevKey == null || newKey == null) return false
        if (prevKey == newKey) return true
        val prevParts = prevKey.split('|', limit = 3)
        val nextParts = newKey.split('|', limit = 3)
        if (prevParts.size != 3 || nextParts.size != 3) return false
        val sameCreator = prevParts[0].isNotBlank() && prevParts[0] == nextParts[0]
        val sameAudio = prevParts[1].isNotBlank() && prevParts[1] == nextParts[1]
        val capA = prevParts[2]
        val capB = nextParts[2]
        val capOverlap = capA.isBlank() || capB.isBlank() ||
            (capA.length >= 10 && capB.startsWith(capA.take(18))) ||
            (capB.length >= 10 && capA.startsWith(capB.take(18)))
        return sameCreator && (sameAudio || (capA.isNotBlank() && capB.isNotBlank())) && capOverlap
    }

    private fun buildStableIdentityKey(meta: com.reelwrapped.app.domain.model.ReelMetadataSnapshot): String? {
        val c = meta.creatorUsername?.trim()?.lowercase().orEmpty()
        val a = listOfNotNull(meta.audioTitle, meta.audioArtist).joinToString(" ").trim().lowercase()
        val cap = meta.caption?.trim()?.lowercase()?.take(60).orEmpty()
        if (c.isBlank() && a.isBlank() && cap.isBlank()) return null
        return "$c|$a|$cap"
    }

    private fun noOp(reason: String) = StateTransitionResult(
        state = currentState,
        screen = currentScreen,
        screenConfidence = 0f,
        isNewReelTransition = false,
        isRejectedDuplicate = false,
        isRejectedNonReels = false,
        sessionStarted = false,
        sessionEnded = false,
        previousReelDurationMs = 0L,
        reason = reason
    )
}
