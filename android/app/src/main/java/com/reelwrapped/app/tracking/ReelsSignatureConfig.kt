package com.reelwrapped.app.tracking

/**
 * Configurable signature rules for detecting Instagram Reels UI states without
 * relying on invented or hardcoded viewIdResourceName strings.
 */
data class ReelsSignatureConfig(
    val targetPackage: String = "com.instagram.android",
    val minTransitionIntervalMs: Long = 900L,
    val minReelDwellForCountMs: Long = 600L,
    val calibratedReelsContainerIds: Set<String> = emptySet(),
    val calibratedOverlayIds: Set<String> = emptySet(),
    val reelsActionContentDescriptions: Set<String> = setOf(
        "like", "comment", "share", "send", "remix", "more", "audio", "original audio"
    ),
    val commentSheetIndicators: Set<String> = setOf(
        "add a comment", "no comments yet", "comments are turned off", "be the first to comment"
    ),
    val shareSheetIndicators: Set<String> = setOf(
        "send to", "share to", "copy link", "add to story"
    ),
    val directMessageIndicators: Set<String> = setOf(
        "message...", "active now", "primary", "general", "message requests"
    ),
    val profileIndicators: Set<String> = setOf(
        "edit profile", "followers", "following", "posts"
    )
)
