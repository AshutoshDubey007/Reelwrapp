package com.reelwrapped.app.tracking

/**
 * Independent component responsible for identifying the currently active Instagram account
 * strictly from legitimate self-profile and account-switcher accessibility metadata.
 *
 * Design guarantees:
 * - Never blocks or gates Reel transition detection.
 * - Requires multiple supporting signals to classify an own profile (never relies on a single control).
 * - Explicitly rejects external profiles (Follow / Following / Follow back / Requested), Reel creators,
 *   comment authors, search results, home feed posts, stories, share sheets, and DMs.
 */
object ActiveInstagramAccountResolver {

    private val usernameRegex = Regex("""^@?([a-zA-Z0-9._]{2,30})$""")
    private val profilePictureOfRegex = Regex("""profile picture of\s+@?([a-zA-Z0-9._]{2,30})""", RegexOption.IGNORE_CASE)

    private val nonHandleNoise = setOf(
        "like", "comment", "share", "repost", "remix", "more", "follow", "following",
        "requested", "reels", "home", "search", "profile", "send", "save", "saved",
        "audio", "edit", "posts", "followers", "highlights", "story", "new",
        "threads", "dashboard", "insights", "menu", "create", "discover", "account",
        "accounts", "add", "center", "selected", "instagram", "notifications", "message"
    )

    private fun normalize(raw: String?): String =
        raw?.replace('\u00A0', ' ')?.trim().orEmpty()

    fun resolve(
        screen: InstagramScreen,
        root: AccessibilityNodeSnapshot?,
        clickedLabel: String? = null
    ): AccountResolutionResult {
        if (root == null) {
            return AccountResolutionResult(screenKind = ResolvedAccountScreenKind.NON_IDENTITY_SURFACE)
        }
        if (screen != InstagramScreen.INSTAGRAM_PROFILE && screen != InstagramScreen.INSTAGRAM_ACCOUNT_SWITCHER) {
            return AccountResolutionResult(screenKind = ResolvedAccountScreenKind.NON_IDENTITY_SURFACE)
        }

        val visibleNodes = root.flatten().filter { it.isVisibleToUser }.toList().ifEmpty {
            root.flatten().toList()
        }
        val texts = visibleNodes.mapNotNull { n ->
            listOfNotNull(normalize(n.text), normalize(n.contentDescription))
                .firstOrNull { it.isNotBlank() }
                ?.lowercase()
        }

        if (screen == InstagramScreen.INSTAGRAM_ACCOUNT_SWITCHER) {
            return resolveAccountSwitcher(visibleNodes, texts, clickedLabel)
        }

        return resolveProfileScreen(visibleNodes, texts)
    }

    private fun resolveAccountSwitcher(
        visibleNodes: List<AccessibilityNodeSnapshot>,
        texts: List<String>,
        clickedLabel: String?
    ): AccountResolutionResult {
        val signals = mutableListOf<String>()
        if (texts.any { it.contains("accounts center") || it.contains("add instagram account") || it.contains("switch accounts") }) {
            signals.add("Switcher container text")
        }

        var selectedHandle: String? = null
        if (!clickedLabel.isNullOrBlank()) {
            extractValidHandleFromPhrase(clickedLabel)?.let {
                selectedHandle = it
                signals.add("Clicked account row")
            }
        }

        if (selectedHandle == null) {
            for (node in visibleNodes) {
                val combined = listOfNotNull(
                    normalize(node.text).takeIf { it.isNotBlank() },
                    normalize(node.contentDescription).takeIf { it.isNotBlank() }
                ).joinToString(" ")
                val desc = normalize(node.contentDescription).lowercase()
                val marker = node.isChecked ||
                    node.isSelected ||
                    desc.contains("selected") ||
                    desc.contains("current account")
                if (marker) {
                    val cand = extractValidHandleFromPhrase(combined)
                    if (cand != null) {
                        selectedHandle = cand
                        signals.add("Selected account indicator")
                        break
                    }
                }
            }
        }

        return AccountResolutionResult(
            screenKind = ResolvedAccountScreenKind.ACCOUNT_SWITCHER,
            detectedUsername = selectedHandle,
            source = "ACCOUNT_SWITCHER_SHEET",
            confidence = if (selectedHandle != null) 0.88f else 0.35f,
            supportingSignals = signals,
            switchSheetOpen = true
        )
    }

    private fun resolveProfileScreen(
        visibleNodes: List<AccessibilityNodeSnapshot>,
        texts: List<String>
    ): AccountResolutionResult {
        // 1. Strict external-profile rejection: Follow / Following / Follow back / Requested buttons belong to OTHER accounts
        val hasExternalProfileCta = texts.any {
            it == "follow" || it == "following" || it == "follow back" || it == "requested"
        }
        if (hasExternalProfileCta) {
            return AccountResolutionResult(
                screenKind = ResolvedAccountScreenKind.EXTERNAL_PROFILE,
                isExternalProfile = true,
                supportingSignals = listOf("External Follow CTA detected")
            )
        }

        // 2. Collect multiple independent own-profile supporting signals
        val signals = mutableListOf<String>()
        if (visibleNodes.any { it.viewIdResourceName == "com.instagram.android:id/profile_tab" && it.isSelected }) {
            signals.add("Own profile tab selected")
        }
        if (texts.any { it == "edit profile" }) {
            signals.add("Edit profile control")
        }
        if (texts.any { it == "share profile" }) {
            signals.add("Share profile control")
        }
        if (texts.any { it.contains("professional dashboard") || it == "insights" || it == "ad tools" }) {
            signals.add("Account management controls")
        }
        if (texts.any { it.contains("discover people") || it.contains("add account") || it.contains("switch accounts") }) {
            signals.add("Own profile navigation controls")
        }

        // Require at least 2 independent own-profile signals before trusting profile identity
        if (signals.size < 2) {
            return AccountResolutionResult(
                screenKind = ResolvedAccountScreenKind.NON_IDENTITY_SURFACE,
                supportingSignals = signals
            )
        }

        // Extract top header handle from text-bearing visible nodes (skip empty ViewGroup wrappers!)
        val textBearingNodes = visibleNodes.filter { n ->
            !n.viewIdResourceName.orEmpty().contains("bio") &&
                (normalize(n.text).isNotBlank() || normalize(n.contentDescription).isNotBlank())
        }
        val topHeaderHandle = textBearingNodes
            .take(25)
            .mapNotNull { node ->
                val raw = normalize(node.text).ifBlank { normalize(node.contentDescription) }
                val m = usernameRegex.find(raw)
                val cand = m?.groupValues?.get(1)?.lowercase()
                if (cand != null && cand !in nonHandleNoise && cand.any { it.isLetter() }) cand else null
            }
            .firstOrNull()
            ?: textBearingNodes
                .take(15)
                .mapNotNull { node ->
                    val desc = normalize(node.contentDescription)
                    if (desc.contains("switch", ignoreCase = true) || desc.contains("account", ignoreCase = true)) {
                        extractValidHandleFromPhrase(desc)
                    } else null
                }
                .firstOrNull()

        val tabHandle = visibleNodes
            .firstOrNull { it.viewIdResourceName == "com.instagram.android:id/profile_tab" }
            ?.contentDescription
            ?.let { desc -> profilePictureOfRegex.find(normalize(desc))?.groupValues?.get(1)?.lowercase() }
            ?.takeIf { it !in nonHandleNoise }

        val resolvedHandle = topHeaderHandle ?: tabHandle
        return if (resolvedHandle != null) {
            val confidence = (0.72f + (signals.size * 0.06f)).coerceAtMost(0.95f)
            AccountResolutionResult(
                screenKind = ResolvedAccountScreenKind.OWN_PROFILE,
                detectedUsername = resolvedHandle,
                source = "SELF_PROFILE_SCREEN",
                confidence = confidence,
                supportingSignals = signals
            )
        } else {
            AccountResolutionResult(
                screenKind = ResolvedAccountScreenKind.OWN_PROFILE,
                supportingSignals = signals
            )
        }
    }

    fun resolveClickedSwitcherLabel(clickedLabel: String): AccountResolutionResult {
        val handle = extractValidHandleFromPhrase(clickedLabel)
        return if (handle != null) {
            AccountResolutionResult(
                screenKind = ResolvedAccountScreenKind.ACCOUNT_SWITCHER,
                detectedUsername = handle,
                source = "ACCOUNT_SWITCHER_CLICK",
                confidence = 0.85f,
                supportingSignals = listOf("Clicked account switcher row"),
                switchSheetOpen = true
            )
        } else {
            AccountResolutionResult(screenKind = ResolvedAccountScreenKind.NON_IDENTITY_SURFACE)
        }
    }

    private fun extractValidHandleFromPhrase(phrase: String): String? {
        for (token in normalize(phrase).split(" ", ",", "\n", "|")) {
            val m = usernameRegex.find(token)
            val cand = m?.groupValues?.get(1)?.lowercase()
            if (cand != null && cand !in nonHandleNoise && cand.any { it.isLetter() }) {
                return cand
            }
        }
        return null
    }
}
