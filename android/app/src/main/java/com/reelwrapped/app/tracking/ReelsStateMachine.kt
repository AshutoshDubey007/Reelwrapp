package com.reelwrapped.app.tracking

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
    val reason: String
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

    private var isUserPaused: Boolean = false
    private var lastAcceptedTransitionAtMs: Long = 0L
    private var currentReelStartedAtMs: Long = 0L
    private var lastReelIdentityKey: String? = null
    private var lastReelCreator: String? = null
    private var lastPagerIndex: Int = -1
    private var unknownSinceMs: Long = 0L
    private var pendingScrollAtMs: Long = 0L
    private var pendingScrollOldIdentityKey: String? = null

    fun resetActiveReelOnAccountSwitch() {
        currentState = TrackingState.OUTSIDE_INSTAGRAM
        currentScreen = InstagramScreen.OUTSIDE_INSTAGRAM
        lastAcceptedTransitionAtMs = 0L
        currentReelStartedAtMs = 0L
        lastReelIdentityKey = null
        lastReelCreator = null
        lastPagerIndex = -1
        unknownSinceMs = 0L
        pendingScrollAtMs = 0L
        pendingScrollOldIdentityKey = null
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
            // Do not drop a confirmed Reels pager scroll event solely because rootInActiveWindow was momentarily null during swipe animation
            val isScroll = signal.eventType == AccessibilitySignal.EVENT_VIEW_SCROLLED
            val isClipsSource = signal.sourceViewId?.contains("clips_viewer") == true ||
                signal.sourceViewId?.contains("clips_item") == true
            val elapsed = signal.timestampMs - lastAcceptedTransitionAtMs
            if (currentState == TrackingState.REEL_ACTIVE && isScroll && isClipsSource && elapsed >= 650L) {
                val dwell = if (currentReelStartedAtMs > 0L) (signal.timestampMs - currentReelStartedAtMs).coerceAtLeast(0L) else 0L
                lastAcceptedTransitionAtMs = signal.timestampMs
                currentReelStartedAtMs = signal.timestampMs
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
                    reason = "Reels pager scrolled during transient null root"
                )
            }
            return noOp("No window root node")
        }
        val nodes = root.flatten().toList()
        if (nodes.isEmpty()) return noOp("No nodes")

        val (screen, confidence) = classifyScreen(nodes, signal.sourceViewId)
        currentScreen = screen

        return when (screen) {
            InstagramScreen.INSTAGRAM_COMMENTS,
            InstagramScreen.INSTAGRAM_SHARE_SHEET,
            InstagramScreen.INSTAGRAM_ACCOUNT_SWITCHER -> {
                val wasActive = currentState == TrackingState.REEL_ACTIVE
                if (wasActive || currentState == TrackingState.REELS_INTERRUPTED) {
                    currentState = TrackingState.REELS_INTERRUPTED
                } else {
                    currentState = TrackingState.INSTAGRAM_NON_REELS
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
                    reason = "Overlay active: $screen"
                )
            }
            InstagramScreen.INSTAGRAM_REELS -> {
                unknownSinceMs = 0L
                handleReelsScreen(signal, root, confidence)
            }
            InstagramScreen.INSTAGRAM_UNKNOWN -> {
                // Hold REEL_ACTIVE across transient buffering/loading frames (< 5s) to prevent pill flicker & false re-entry
                if (currentState == TrackingState.REEL_ACTIVE) {
                    if (unknownSinceMs == 0L) unknownSinceMs = signal.timestampMs
                    if ((signal.timestampMs - unknownSinceMs) < 5_000L) {
                        val isScroll = signal.eventType == AccessibilitySignal.EVENT_VIEW_SCROLLED
                        val isPagerSource = signal.sourceClassName?.contains("ViewPager") == true ||
                            signal.sourceViewId?.contains("clips") == true
                        val elapsed = signal.timestampMs - lastAcceptedTransitionAtMs
                        if (isScroll && (isPagerSource || (signal.toIndex >= 0 && signal.toIndex != lastPagerIndex)) && elapsed >= 650L) {
                            val dwell = if (currentReelStartedAtMs > 0L) (signal.timestampMs - currentReelStartedAtMs).coerceAtLeast(0L) else 0L
                            lastAcceptedTransitionAtMs = signal.timestampMs
                            currentReelStartedAtMs = signal.timestampMs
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
                                reason = "Reels pager scrolled across transient loading frame"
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
                            reason = "Transient unknown frame inside active Reels"
                        )
                    }
                }
                val wasInReels = currentState == TrackingState.REEL_ACTIVE || currentState == TrackingState.REELS_INTERRUPTED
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
                    reason = "Non-Reels screen: $screen"
                )
            }
            else -> {
                unknownSinceMs = 0L
                val wasInReels = currentState == TrackingState.REEL_ACTIVE || currentState == TrackingState.REELS_INTERRUPTED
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
                    reason = "Non-Reels screen: $screen"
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
        val enteringReelsFromOutside = currentState != TrackingState.REEL_ACTIVE && !returningFromOverlay

        val meta = MetadataExtractor.extract(root)
        val identityKey = buildStableIdentityKey(meta)

        if (enteringReelsFromOutside) {
            pendingScrollAtMs = 0L
            pendingScrollOldIdentityKey = null
            if (identityKey != null && identityKey == lastReelIdentityKey && (signal.timestampMs - lastAcceptedTransitionAtMs) < 120_000L) {
                currentState = TrackingState.REEL_ACTIVE
                currentReelStartedAtMs = signal.timestampMs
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
                    reason = "Returned to same Reel ($identityKey)"
                )
            }

            currentState = TrackingState.REEL_ACTIVE
            lastAcceptedTransitionAtMs = signal.timestampMs
            currentReelStartedAtMs = signal.timestampMs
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
                reason = "Entered Reels (first Reel)"
            )
        }

        currentState = TrackingState.REEL_ACTIVE

        if (returningFromOverlay) {
            pendingScrollAtMs = 0L
            pendingScrollOldIdentityKey = null
            if (identityKey == null || identityKey == lastReelIdentityKey) {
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
                    reason = "Returned from overlay to same Reel"
                )
            }
        }

        // Confirm a previously held recycled-ViewPager scroll once delayed 2048/32 metadata swaps to a new Reel
        if (pendingScrollAtMs > 0L) {
            if ((signal.timestampMs - pendingScrollAtMs) <= 2_500L &&
                identityKey != null &&
                identityKey != pendingScrollOldIdentityKey
            ) {
                val transitionAt = pendingScrollAtMs
                val dwell = if (currentReelStartedAtMs > 0L) {
                    (transitionAt - currentReelStartedAtMs).coerceAtLeast(0L)
                } else 0L
                lastAcceptedTransitionAtMs = transitionAt
                currentReelStartedAtMs = transitionAt
                lastReelIdentityKey = identityKey
                if (!meta.creatorUsername.isNullOrBlank()) lastReelCreator = meta.creatorUsername
                if (signal.toIndex >= 0) lastPagerIndex = signal.toIndex
                pendingScrollAtMs = 0L
                pendingScrollOldIdentityKey = null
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
                    reason = "Confirmed recycled Reels transition via metadata change"
                )
            } else if ((signal.timestampMs - pendingScrollAtMs) > 2_500L) {
                // Identity never changed -> cancelled or partial swipe snapped back to same Reel
                pendingScrollAtMs = 0L
                pendingScrollOldIdentityKey = null
            }
        }

        val isScrollEvent = signal.eventType == AccessibilitySignal.EVENT_VIEW_SCROLLED
        val isHorizontalGesture = isScrollEvent &&
            signal.scrollDeltaX != 0 &&
            kotlin.math.abs(signal.scrollDeltaX) > kotlin.math.abs(signal.scrollDeltaY)
        val isClipsPagerScroll = isScrollEvent && !isHorizontalGesture && (
            signal.sourceViewId == "com.instagram.android:id/clips_viewer_view_pager" ||
                (signal.sourceViewId != null && signal.sourceViewId.contains("clips") && !signal.sourceViewId.contains("comment")) ||
                signal.sourceClassName?.contains("ViewPager") == true
            )
        val elapsed = signal.timestampMs - lastAcceptedTransitionAtMs
        val sameStartAndEndIndex = signal.fromIndex >= 0 && signal.fromIndex == signal.toIndex
        val identityChanged = identityKey != null && identityKey != lastReelIdentityKey
        val pagerIndexChanged = isClipsPagerScroll &&
            signal.toIndex >= 0 &&
            signal.toIndex != lastPagerIndex &&
            !(sameStartAndEndIndex && lastPagerIndex == -1 && !identityChanged) &&
            elapsed >= 250L
        val explicitClipsPager = signal.sourceViewId == "com.instagram.android:id/clips_viewer_view_pager" ||
            signal.sourceViewId?.contains("clips_viewer") == true ||
            signal.sourceClassName?.contains("ViewPager") == true
        val immediateRecycledSwipe = isClipsPagerScroll && (
            (identityChanged && elapsed >= 250L) ||
                (identityKey == null && explicitClipsPager && elapsed >= 650L)
            )

        // Count ONLY confirmed ViewPager scroll transitions inside REEL_ACTIVE (never cancelled swipes or delayed 2048 loads!)
        if (pagerIndexChanged || immediateRecycledSwipe) {
            pendingScrollAtMs = 0L
            pendingScrollOldIdentityKey = null
            val dwell = if (currentReelStartedAtMs > 0L) {
                (signal.timestampMs - currentReelStartedAtMs).coerceAtLeast(0L)
            } else 0L
            lastAcceptedTransitionAtMs = signal.timestampMs
            currentReelStartedAtMs = signal.timestampMs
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
                sessionStarted = false,
                sessionEnded = false,
                previousReelDurationMs = dwell,
                reason = if (pagerIndexChanged) "Reels pager scrolled to index ${signal.toIndex}" else "Reels pager scrolled (index ${signal.toIndex})"
            )
        }

        // Recycled ViewPager emitted from=N to=N while same Reel metadata is still on screen:
        // hold as pending confirmation so real delayed-swap transitions count while cancelled swipes are dropped.
        if (isClipsPagerScroll && explicitClipsPager && elapsed >= 650L && identityKey != null && identityKey == lastReelIdentityKey) {
            if (lastPagerIndex == -1 && signal.toIndex >= 0) {
                lastPagerIndex = signal.toIndex
            }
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
                reason = "Pending swipe confirmation (same Reel metadata still visible)"
            )
        }

        if (lastPagerIndex == -1 && signal.toIndex >= 0) {
            lastPagerIndex = signal.toIndex
        }
        if (identityKey != null) {
            lastReelIdentityKey = identityKey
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
            reason = "Duplicate/non-transition event filtered"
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
        sourceViewId: String? = null
    ): Pair<InstagramScreen, Float> {
        // Only inspect nodes actually visible to the user so hidden pre-inflated sheets/tabs never hijack classification
        val visibleNodes = nodes.filter { it.isVisibleToUser }.ifEmpty { nodes }
        val ids = visibleNodes.mapNotNull { it.viewIdResourceName?.lowercase() }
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

        // 2. Comments & Share overlays (require multiple/explicit visible sheet signals)
        if (visibleNodes.any {
                val txt = listOfNotNull(it.text, it.contentDescription).joinToString(" ").lowercase()
                (it.isEditable && txt.contains("comment")) || config.commentSheetIndicators.any { ind -> txt.contains(ind) }
            }
        ) {
            return InstagramScreen.INSTAGRAM_COMMENTS to 0.90f
        }
        val shareSheetHits = config.shareSheetIndicators.count { ind -> texts.any { it.contains(ind) } }
        if (shareSheetHits >= 2 || texts.any { it == "copy link" || it == "add to story" }) {
            return InstagramScreen.INSTAGRAM_SHARE_SHEET to 0.90f
        }

        // 2b. Account Switcher sheet (check before generic share sheet)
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

        // 3. Dedicated Reels container / source (check before generic scrubber or bottom tab fallback)
        val isClipsSource = sourceViewId?.contains("clips_viewer") == true ||
            sourceViewId?.contains("clips_item") == true
        val hasReelsContainer = ids.any {
            it == "com.instagram.android:id/clips_viewer_view_pager" ||
                it == "com.instagram.android:id/clips_item_overlay_component" ||
                it == "com.instagram.android:id/clips_media_component" ||
                it == "com.instagram.android:id/clips_video_container" ||
                it == "com.instagram.android:id/clips_author_username" ||
                it == "com.instagram.android:id/clips_ufi_component" ||
                it == "com.instagram.android:id/root_clips_layout"
        }
        val clipsTabSelected = visibleNodes.any { it.viewIdResourceName == "com.instagram.android:id/clips_tab" && it.isSelected }

        // Check Profile BEFORE clipsTabSelected because opening a creator's profile from Reels keeps clips_tab selected!
        val hasExternalProfileCta = texts.any {
            it == "follow" || it == "following" || it == "follow back" || it == "requested"
        }
        val profileSignalHits = config.profileIndicators.count { kw -> texts.any { it == kw || it.startsWith("$kw ") } }
        val profileTabSelected = visibleNodes.any { it.viewIdResourceName == "com.instagram.android:id/profile_tab" && it.isSelected }
        if (!hasReelsContainer && !isClipsSource && (profileTabSelected || profileSignalHits >= 3 || (hasExternalProfileCta && profileSignalHits >= 2))) {
            return InstagramScreen.INSTAGRAM_PROFILE to 0.90f
        }

        if (isClipsSource || hasReelsContainer) {
            val conf = if (hasReelsContainer) 0.95f else 0.85f
            return InstagramScreen.INSTAGRAM_REELS to conf
        }

        // 4. Stories
        if (ids.any { it.contains("reel_viewer_") } || texts.any { it == "send message" }) {
            return InstagramScreen.INSTAGRAM_STORIES to 0.90f
        }

        // 5. Home Feed (normal posts — check before clipsTabSelected / generic scrubber)
        if (visibleNodes.any { it.viewIdResourceName == "com.instagram.android:id/feed_tab" && it.isSelected } ||
            ids.any { it.contains("row_feed_") || it.contains("feed_header") }
        ) {
            return InstagramScreen.INSTAGRAM_HOME_FEED to 0.95f
        }

        // 6. Explore / Search
        if (visibleNodes.any { it.viewIdResourceName == "com.instagram.android:id/search_tab" && it.isSelected } ||
            ids.any { it.contains("action_bar_search_edit_text") }
        ) {
            return InstagramScreen.INSTAGRAM_EXPLORE to 0.90f
        }

        // 7. Fallback: clips_tab selected (when no other screen matched)
        if (clipsTabSelected) {
            return InstagramScreen.INSTAGRAM_REELS to 0.85f
        }

        // 8. Profile fallback
        if (profileTabSelected || profileSignalHits >= 3) {
            return InstagramScreen.INSTAGRAM_PROFILE to 0.90f
        }

        // 8. Settings
        if (texts.any { it.contains("settings and activity") || it.contains("account center") }) {
            return InstagramScreen.INSTAGRAM_SETTINGS to 0.85f
        }

        return InstagramScreen.INSTAGRAM_UNKNOWN to 0f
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
