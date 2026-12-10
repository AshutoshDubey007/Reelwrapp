package com.reelwrapped.app

import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.data.local.InstagramProfileEntity
import com.reelwrapped.app.tracking.AccessibilityNodeSnapshot
import com.reelwrapped.app.tracking.AccessibilitySignal
import com.reelwrapped.app.tracking.AccountAttributionStateMachine
import com.reelwrapped.app.tracking.AccountAttributionStatus
import com.reelwrapped.app.tracking.ActiveInstagramAccountResolver
import com.reelwrapped.app.tracking.InstagramScreen
import com.reelwrapped.app.tracking.MetadataExtractor
import com.reelwrapped.app.tracking.ReelsStateMachine
import com.reelwrapped.app.tracking.ResolvedAccountScreenKind
import org.junit.Test

class AccountAttributionTest {

    private val profileA = InstagramProfileEntity(
        id = "uuid-a",
        username = "ashutosh.personal",
        displayName = "Personal",
        avatarColourHex = "#A78BFA",
        identificationMethod = "USER_CONFIRMED_SELF_PROFILE",
        createdAtMs = 1000L,
        updatedAtMs = 1000L,
        lastConfirmedAtMs = 1000L
    )
    private val profileB = InstagramProfileEntity(
        id = "uuid-b",
        username = "studio.work",
        displayName = "Work",
        avatarColourHex = "#EC4899",
        identificationMethod = "USER_CONFIRMED_SELF_PROFILE",
        createdAtMs = 1000L,
        updatedAtMs = 1000L,
        lastConfirmedAtMs = 1000L
    )

    @Test
    fun `never confuses Reel creator handle with active Instagram account`() {
        val reelsTree = AccessibilityNodeSnapshot(
            viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager",
            children = listOf(
                AccessibilityNodeSnapshot(
                    viewIdResourceName = "com.instagram.android:id/clips_author_username",
                    text = "random_reel_creator"
                )
            )
        )
        val res = ActiveInstagramAccountResolver.resolve(InstagramScreen.INSTAGRAM_REELS, reelsTree)
        assertThat(res.screenKind).isEqualTo(ResolvedAccountScreenKind.NON_IDENTITY_SURFACE)
        assertThat(res.detectedUsername).isNull()
    }

    @Test
    fun `requires multiple own-profile signals and handles switching, unknown switch, and declined new accounts`() {
        val machine = AccountAttributionStateMachine()
        val profiles = listOf(profileA, profileB)

        // Single cue alone ("Edit profile") is insufficient -> NON_IDENTITY_SURFACE
        val singleCueTree = AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(text = "studio.work"),
                AccessibilityNodeSnapshot(text = "Edit profile")
            )
        )
        val insufficient = ActiveInstagramAccountResolver.resolve(InstagramScreen.INSTAGRAM_PROFILE, singleCueTree)
        assertThat(insufficient.screenKind).isEqualTo(ResolvedAccountScreenKind.NON_IDENTITY_SURFACE)
        assertThat(insufficient.detectedUsername).isNull()

        // User confirmation sets USER_CONFIRMED status
        val confirmed = machine.onUserConfirmedDetectedAccount(profileA, 1500L, 2000L)
        assertThat(confirmed.newState.status).isEqualTo(AccountAttributionStatus.USER_CONFIRMED)
        assertThat(confirmed.newState.userConfirmedProfileAssociation).isTrue()
        assertThat(confirmed.newState.activeProfileId).isEqualTo("uuid-a")

        // Multiple own-profile cues for profileB trigger automatic switch
        val selfProfileTreeB = AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/profile_tab", isSelected = true),
                AccessibilityNodeSnapshot(text = "studio.work"),
                AccessibilityNodeSnapshot(text = "Edit profile"),
                AccessibilityNodeSnapshot(text = "Share profile")
            )
        )
        val resB = ActiveInstagramAccountResolver.resolve(InstagramScreen.INSTAGRAM_PROFILE, selfProfileTreeB)
        assertThat(resB.screenKind).isEqualTo(ResolvedAccountScreenKind.OWN_PROFILE)
        assertThat(resB.detectedUsername).isEqualTo("studio.work")

        val switched = machine.onResolutionResult(resB, profiles, emptySet(), 5_000L)
        assertThat(switched.switchTriggered).isTrue()
        assertThat(switched.newState.activeProfileId).isEqualTo("uuid-b")
        assertThat(switched.newState.status).isEqualTo(AccountAttributionStatus.AUTOMATICALLY_DETECTED)

        // Switcher opened -> SWITCH_DETECTED; closed without confirming -> IDENTITY_UNKNOWN + UNASSIGNED (null)
        val openSwitcher = AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(text = "Go to Accounts Center"),
                AccessibilityNodeSnapshot(text = "Add Instagram account")
            )
        )
        val switcherRes = ActiveInstagramAccountResolver.resolve(InstagramScreen.INSTAGRAM_ACCOUNT_SWITCHER, openSwitcher)
        assertThat(switcherRes.switchSheetOpen).isTrue()
        val suspected = machine.onResolutionResult(switcherRes, profiles, emptySet(), 8_000L)
        assertThat(suspected.newState.status).isEqualTo(AccountAttributionStatus.SWITCH_DETECTED)

        val unconfirmed = machine.onSwitcherClosedWithoutConfirmation(10_000L)
        assertThat(unconfirmed.newState.status).isEqualTo(AccountAttributionStatus.IDENTITY_UNKNOWN)
        assertThat(unconfirmed.newState.activeProfileId).isNull()

        // Newly detected unlinked own account prompts confirmation and keeps tracking unassigned
        val selfTreeC = AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/profile_tab", isSelected = true),
                AccessibilityNodeSnapshot(text = "brand.new.acc"),
                AccessibilityNodeSnapshot(text = "Edit profile"),
                AccessibilityNodeSnapshot(text = "Share profile")
            )
        )
        val resC = ActiveInstagramAccountResolver.resolve(InstagramScreen.INSTAGRAM_PROFILE, selfTreeC)
        val unlinkedPrompt = machine.onResolutionResult(resC, profiles, emptySet(), 12_000L)
        assertThat(unlinkedPrompt.newState.activeProfileId).isNull()
        assertThat(unlinkedPrompt.newState.status).isEqualTo(AccountAttributionStatus.CONFIRMATION_REQUIRED)
        assertThat(unlinkedPrompt.pendingNewCandidate?.username).isEqualTo("brand.new.acc")
    }

    @Test
    fun `account switcher overlay never counts as Reel and never double counts dismissed Reel`() {
        val sm = ReelsStateMachine()
        val reelTree = AccessibilityNodeSnapshot(
            viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager",
            children = listOf(
                AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/clips_author_username", text = "creator_one")
            )
        )
        val enter = sm.onSignal(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 1_000L, rootNode = reelTree)
        )
        assertThat(enter.isNewReelTransition).isTrue()

        val switcherOpen = sm.onSignal(
            AccessibilitySignal(
                "com.instagram.android",
                AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                2_000L,
                rootNode = AccessibilityNodeSnapshot(children = listOf(AccessibilityNodeSnapshot(text = "Go to Accounts Center")))
            )
        )
        assertThat(switcherOpen.screen).isEqualTo(InstagramScreen.INSTAGRAM_ACCOUNT_SWITCHER)
        assertThat(switcherOpen.isNewReelTransition).isFalse()

        val switcherDismissed = sm.onSignal(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 3_000L, rootNode = reelTree)
        )
        assertThat(switcherDismissed.isNewReelTransition).isFalse()
    }

    @Test
    fun `rejects external profile with Follow button and detects clicked switcher handle`() {
        val otherPersonProfile = AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(text = "celebrity_creator"),
                AccessibilityNodeSnapshot(text = "Follow"),
                AccessibilityNodeSnapshot(text = "Message")
            )
        )
        val rejected = MetadataExtractor.extractActiveAccountSignal(
            InstagramScreen.INSTAGRAM_PROFILE,
            otherPersonProfile
        )
        assertThat(rejected.screenKind).isEqualTo(ResolvedAccountScreenKind.EXTERNAL_PROFILE)
        assertThat(rejected.isExternalProfile).isTrue()
        assertThat(rejected.detectedUsername).isNull()

        val switcherTree = AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(text = "Go to Accounts Center"),
                AccessibilityNodeSnapshot(text = "studio.work")
            )
        )
        val clickedSwitch = MetadataExtractor.extractActiveAccountSignal(
            screen = InstagramScreen.INSTAGRAM_ACCOUNT_SWITCHER,
            root = switcherTree,
            clickedLabel = "studio.work"
        )
        assertThat(clickedSwitch.switchSheetOpen).isTrue()
        assertThat(clickedSwitch.detectedUsername).isEqualTo("studio.work")

        val realDeviceClickedSwitch = ActiveInstagramAccountResolver.resolveClickedSwitcherLabel(
            clickedLabel = "_ashutosh_0.1.0_ 3 chats"
        )
        assertThat(realDeviceClickedSwitch.switchSheetOpen).isTrue()
        assertThat(realDeviceClickedSwitch.detectedUsername).isEqualTo("_ashutosh_0.1.0_")
        assertThat(realDeviceClickedSwitch.source).isEqualTo("ACCOUNT_SWITCHER_CLICK")
    }
}
