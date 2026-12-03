package com.reelwrapped.app.tracking

/**
 * Signature configuration calibrated from physical-device observation of
 * com.instagram.android (v457.0.0.55.73) combined with structural fallbacks.
 */
data class ReelsSignatureConfig(
    val targetPackage: String = "com.instagram.android",
    val minTransitionIntervalMs: Long = 900L,
    val minReelDwellForCountMs: Long = 600L,
    val calibratedReelsContainerIds: Set<String> = setOf(
        "com.instagram.android:id/clips_viewer_view_pager",
        "com.instagram.android:id/root_clips_layout",
        "com.instagram.android:id/clips_item_overlay_component"
    ),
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
