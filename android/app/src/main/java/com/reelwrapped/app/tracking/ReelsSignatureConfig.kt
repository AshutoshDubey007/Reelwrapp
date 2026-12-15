package com.reelwrapped.app.tracking

/**
 * Signature configuration calibrated from physical-device observation of
 * com.instagram.android (v457.0.0.55.73) combined with structural fallbacks.
 */
data class ReelsSignatureConfig(
    val targetPackage: String = "com.instagram.android",
    val minTransitionIntervalMs: Long = 900L,
    val minRapidSwipeIntervalMs: Long = 220L,
    val minReelDwellForCountMs: Long = 600L,
    val calibratedReelsContainerIds: Set<String> = setOf(
        "com.instagram.android:id/clips_viewer_view_pager",
        "com.instagram.android:id/root_clips_layout",
        "com.instagram.android:id/clips_item_overlay_component",
        "com.instagram.android:id/clips_viewer_container",
        "com.instagram.android:id/clips_media_component",
        "com.instagram.android:id/clips_video_container"
    ),
    val calibratedOverlayIds: Set<String> = emptySet(),
    val reelsActionContentDescriptions: Set<String> = setOf(
        "like", "comment", "share", "send", "remix", "more", "audio", "original audio"
    ),
    val commentSheetIndicators: Set<String> = setOf(
        "add a comment",
        "add a comment for",
        "no comments yet",
        "comments are turned off",
        "be the first to comment",
        "view replies",
        "hide replies",
        "replying to",
        "write a comment",
        "write a reply",
        "most recent",
        "newest first",
        "most relevant",
        "top comments",
        "comment as",
        "leave a comment",
        "pin comment",
        "like comment",
        "translate comment",
        "view all comments",
        "more comments",
        "टिप्पणी",
        "कमेंट",
        "जवाब देखें"
    ),
    val commentResourceIdIndicators: Set<String> = setOf(
        "comment_composer",
        "comment_list",
        "comments_recycler",
        "comment_row",
        "comments_sheet",
        "comment_sheet",
        "comment_thread",
        "comment_header",
        "comment_sort",
        "comment_empty",
        "layout_comment",
        "row_comment",
        "comment_emoji",
        "comment_action",
        "comment_input"
    ),
    val shareSheetIndicators: Set<String> = setOf(
        "send to", "share to", "copy link", "add to story"
    ),
    val directMessageIndicators: Set<String> = setOf(
        "message...", "active now", "primary", "general", "message requests"
    ),
    val profileIndicators: Set<String> = setOf(
        "edit profile", "followers", "following", "posts"
    ),
    val audioPageIndicators: Set<String> = setOf(
        "use audio", "save audio", "original audio page"
    ),
    val sponsoredExactLabels: Set<String> = setOf(
        "sponsored",
        "प्रायोजित",
        "publicidad",
        "sponsorisé",
        "patrocinado",
        "anzeige",
        "sponsorizzato"
    ),
    val adDisclosurePhrases: Set<String> = setOf(
        "why you're seeing this ad",
        "why this ad",
        "about this ad",
        "hide ad",
        "report ad",
        "sponsored ·",
        "· sponsored",
        ", sponsored",
        "sponsored post"
    ),
    val adCtaButtonLabels: Set<String> = setOf(
        "shop now",
        "view shop",
        "learn more",
        "install now",
        "download",
        "get app",
        "sign up",
        "contact us",
        "buy now",
        "book now",
        "apply now",
        "get quote",
        "order now",
        "get offer",
        "visit site",
        "visit instagram profile"
    ),
    val paidPartnershipIndicators: Set<String> = setOf(
        "paid partnership",
        "paid partnership with"
    )
)
