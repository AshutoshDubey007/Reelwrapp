package com.reelwrapped.app.tracking

import com.reelwrapped.app.data.local.InstagramProfileEntity

enum class AccountAttributionStatus {
    UNASSIGNED,
    USER_CONFIRMED,
    AUTOMATICALLY_DETECTED,
    MANUALLY_SELECTED,
    SWITCH_DETECTED,
    CONFIRMATION_REQUIRED,
    IDENTITY_UNKNOWN
}

data class PendingAccountCandidate(
    val username: String,
    val detectedAtMs: Long,
    val source: String,
    val confidence: Float,
    val supportingSignals: List<String>
)

data class AccountAttributionState(
    val activeProfileId: String? = null,
    val username: String? = null,
    val userConfirmedProfileAssociation: Boolean = false,
    val deviceObservedIdentity: String? = null,
    val identificationMethod: String = "UNASSIGNED",
    val confidence: Float = 0f,
    val lastObservedAtMs: Long? = null,
    val lastConfirmationAtMs: Long? = null,
    val activeTrackingStatus: String = "INACTIVE",
    val trackingConsentGranted: Boolean = false,
    val accountSwitchAtMs: Long? = null,
    val status: AccountAttributionStatus = AccountAttributionStatus.UNASSIGNED
) {
    val lastConfirmedUsername: String? get() = username

    fun uiStateLabel(): String = when (status) {
        AccountAttributionStatus.UNASSIGNED -> "Account identity unknown"
        AccountAttributionStatus.USER_CONFIRMED -> "User-confirmed profile"
        AccountAttributionStatus.AUTOMATICALLY_DETECTED -> "Automatically detected"
        AccountAttributionStatus.MANUALLY_SELECTED -> "Manually selected"
        AccountAttributionStatus.SWITCH_DETECTED -> "Account switch detected"
        AccountAttributionStatus.CONFIRMATION_REQUIRED -> "Confirmation required"
        AccountAttributionStatus.IDENTITY_UNKNOWN -> "Account identity unknown"
    }

    fun shortBadge(): String = uiStateLabel()
}

data class AccountResolutionResult(
    val screenKind: ResolvedAccountScreenKind,
    val detectedUsername: String? = null,
    val source: String = "NONE",
    val confidence: Float = 0f,
    val supportingSignals: List<String> = emptyList(),
    val switchSheetOpen: Boolean = false,
    val isExternalProfile: Boolean = false
)

enum class ResolvedAccountScreenKind {
    NON_IDENTITY_SURFACE,
    OWN_PROFILE,
    EXTERNAL_PROFILE,
    ACCOUNT_SWITCHER
}

data class AccountSwitchDecision(
    val newState: AccountAttributionState,
    val profileChanged: Boolean,
    val switchTriggered: Boolean,
    val pendingNewCandidate: PendingAccountCandidate? = null
)

/**
 * Deterministic state machine tracking account ownership vs active session attribution.
 * Never gates or delays Reel transition counting when account identity is unknown.
 */
class AccountAttributionStateMachine(
    initialState: AccountAttributionState = AccountAttributionState()
) {
    var state: AccountAttributionState = initialState
        private set

    private var switchSuspectedAtMs: Long = 0L

    fun restore(restored: AccountAttributionState) {
        state = restored
    }

    fun onProfileSelectedManually(
        profile: InstagramProfileEntity?,
        nowMs: Long,
        trackingConsentGranted: Boolean = state.trackingConsentGranted
    ): AccountSwitchDecision {
        switchSuspectedAtMs = 0L
        val prevId = state.activeProfileId
        val next = if (profile == null) {
            AccountAttributionState(
                activeProfileId = null,
                username = null,
                userConfirmedProfileAssociation = false,
                deviceObservedIdentity = state.deviceObservedIdentity,
                identificationMethod = "UNASSIGNED",
                confidence = 0f,
                lastObservedAtMs = state.lastObservedAtMs,
                lastConfirmationAtMs = nowMs,
                activeTrackingStatus = "UNASSIGNED",
                trackingConsentGranted = trackingConsentGranted,
                accountSwitchAtMs = if (prevId != null) nowMs else state.accountSwitchAtMs,
                status = AccountAttributionStatus.UNASSIGNED
            )
        } else {
            val isConfirmed = profile.identificationMethod == "USER_CONFIRMED_SELF_PROFILE" ||
                profile.identificationMethod == "DEVICE_SELF_VERIFIED"
            AccountAttributionState(
                activeProfileId = profile.id,
                username = profile.username,
                userConfirmedProfileAssociation = isConfirmed,
                deviceObservedIdentity = if (isConfirmed) profile.username else state.deviceObservedIdentity,
                identificationMethod = "MANUAL_SELECTED",
                confidence = 0.85f,
                lastObservedAtMs = state.lastObservedAtMs,
                lastConfirmationAtMs = nowMs,
                activeTrackingStatus = "ACTIVE",
                trackingConsentGranted = trackingConsentGranted,
                accountSwitchAtMs = if (prevId != profile.id) nowMs else state.accountSwitchAtMs,
                status = AccountAttributionStatus.MANUALLY_SELECTED
            )
        }
        val changed = prevId != next.activeProfileId
        state = next
        return AccountSwitchDecision(next, profileChanged = changed, switchTriggered = changed)
    }

    fun onUserConfirmedDetectedAccount(
        profile: InstagramProfileEntity,
        observedAtMs: Long,
        confirmedAtMs: Long
    ): AccountSwitchDecision {
        switchSuspectedAtMs = 0L
        val prevId = state.activeProfileId
        val next = AccountAttributionState(
            activeProfileId = profile.id,
            username = profile.username,
            userConfirmedProfileAssociation = true,
            deviceObservedIdentity = profile.username,
            identificationMethod = "USER_CONFIRMED_SELF_PROFILE",
            confidence = 0.95f,
            lastObservedAtMs = observedAtMs,
            lastConfirmationAtMs = confirmedAtMs,
            activeTrackingStatus = "ACTIVE",
            trackingConsentGranted = true,
            accountSwitchAtMs = if (prevId != profile.id) confirmedAtMs else state.accountSwitchAtMs,
            status = AccountAttributionStatus.USER_CONFIRMED
        )
        val changed = prevId != profile.id
        state = next
        return AccountSwitchDecision(next, profileChanged = changed, switchTriggered = changed)
    }

    fun onSwitcherClosedWithoutConfirmation(nowMs: Long): AccountSwitchDecision {
        if (switchSuspectedAtMs == 0L && state.status != AccountAttributionStatus.SWITCH_DETECTED) {
            return AccountSwitchDecision(state, profileChanged = false, switchTriggered = false)
        }
        switchSuspectedAtMs = 0L
        val prevId = state.activeProfileId
        val next = state.copy(
            activeProfileId = null,
            username = null,
            userConfirmedProfileAssociation = false,
            identificationMethod = "SWITCH_UNCONFIRMED",
            confidence = 0f,
            activeTrackingStatus = "UNASSIGNED",
            accountSwitchAtMs = nowMs,
            status = AccountAttributionStatus.IDENTITY_UNKNOWN
        )
        state = next
        return AccountSwitchDecision(next, profileChanged = prevId != null, switchTriggered = prevId != null)
    }

    fun onResolutionResult(
        resolution: AccountResolutionResult,
        knownProfiles: List<InstagramProfileEntity>,
        declinedUsernames: Set<String>,
        nowMs: Long
    ): AccountSwitchDecision {
        // Never allow external profiles or non-identity surfaces to alter active account state
        if (resolution.screenKind == ResolvedAccountScreenKind.EXTERNAL_PROFILE ||
            resolution.screenKind == ResolvedAccountScreenKind.NON_IDENTITY_SURFACE
        ) {
            return AccountSwitchDecision(state, profileChanged = false, switchTriggered = false)
        }

        val matched = resolution.detectedUsername?.let { handle ->
            knownProfiles.firstOrNull { it.username.equals(handle, ignoreCase = true) }
        }

        if (resolution.switchSheetOpen) {
            if (matched != null && resolution.confidence >= 0.75f) {
                if (matched.id != state.activeProfileId) {
                    switchSuspectedAtMs = 0L
                    val next = state.copy(
                        activeProfileId = matched.id,
                        username = matched.username,
                        userConfirmedProfileAssociation = matched.identificationMethod == "USER_CONFIRMED_SELF_PROFILE" || matched.lastConfirmedAtMs != null,
                        deviceObservedIdentity = matched.username,
                        identificationMethod = resolution.source,
                        confidence = resolution.confidence,
                        lastObservedAtMs = nowMs,
                        activeTrackingStatus = "ACTIVE",
                        accountSwitchAtMs = nowMs,
                        status = AccountAttributionStatus.AUTOMATICALLY_DETECTED
                    )
                    state = next
                    return AccountSwitchDecision(next, profileChanged = true, switchTriggered = true)
                } else {
                    // Same account confirmed in switcher (e.g. switch cancelled / stayed on same account)
                    switchSuspectedAtMs = 0L
                    val next = state.copy(
                        deviceObservedIdentity = matched.username,
                        lastObservedAtMs = nowMs,
                        confidence = maxOf(state.confidence, resolution.confidence)
                    )
                    state = next
                    return AccountSwitchDecision(next, profileChanged = false, switchTriggered = false)
                }
            }

            switchSuspectedAtMs = nowMs
            val next = state.copy(
                lastObservedAtMs = nowMs,
                status = AccountAttributionStatus.SWITCH_DETECTED
            )
            state = next
            return AccountSwitchDecision(next, profileChanged = false, switchTriggered = false)
        }

        val handle = resolution.detectedUsername
        if (handle.isNullOrBlank()) {
            return if (switchSuspectedAtMs > 0L || state.status == AccountAttributionStatus.SWITCH_DETECTED) {
                onSwitcherClosedWithoutConfirmation(nowMs)
            } else {
                AccountSwitchDecision(state, profileChanged = false, switchTriggered = false)
            }
        }

        switchSuspectedAtMs = 0L
        if (matched != null) {
            val changed = state.activeProfileId != matched.id
            val next = state.copy(
                activeProfileId = matched.id,
                username = matched.username,
                userConfirmedProfileAssociation = matched.identificationMethod == "USER_CONFIRMED_SELF_PROFILE" || matched.lastConfirmedAtMs != null,
                deviceObservedIdentity = matched.username,
                identificationMethod = resolution.source,
                confidence = resolution.confidence,
                lastObservedAtMs = nowMs,
                activeTrackingStatus = "ACTIVE",
                accountSwitchAtMs = if (changed) nowMs else state.accountSwitchAtMs,
                status = if (changed || state.status != AccountAttributionStatus.USER_CONFIRMED) {
                    AccountAttributionStatus.AUTOMATICALLY_DETECTED
                } else {
                    AccountAttributionStatus.USER_CONFIRMED
                }
            )
            state = next
            return AccountSwitchDecision(next, profileChanged = changed, switchTriggered = changed)
        }

        // Unlinked own account observed: store subsequent activity UNASSIGNED and ask lightweight confirmation
        // unless the user already declined tracking for this handle.
        val prevId = state.activeProfileId
        val declined = handle.lowercase() in declinedUsernames
        val next = state.copy(
            activeProfileId = null,
            username = null,
            userConfirmedProfileAssociation = false,
            deviceObservedIdentity = handle,
            identificationMethod = resolution.source,
            confidence = resolution.confidence,
            lastObservedAtMs = nowMs,
            activeTrackingStatus = "UNASSIGNED",
            accountSwitchAtMs = if (prevId != null) nowMs else state.accountSwitchAtMs,
            status = if (declined) AccountAttributionStatus.IDENTITY_UNKNOWN else AccountAttributionStatus.CONFIRMATION_REQUIRED
        )
        state = next
        val candidate = if (declined) null else PendingAccountCandidate(
            username = handle,
            detectedAtMs = nowMs,
            source = resolution.source,
            confidence = resolution.confidence,
            supportingSignals = resolution.supportingSignals
        )
        return AccountSwitchDecision(
            newState = next,
            profileChanged = prevId != null,
            switchTriggered = prevId != null,
            pendingNewCandidate = candidate
        )
    }
}
