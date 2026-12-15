package com.reelwrapped.app.ui.screens

import androidx.compose.runtime.Composable

/**
 * Compatibility wrapper preserving callers that reference [ScrollverseIntroScreen];
 * delegates directly to the dedicated full-screen [CinematicIntroScreen].
 */
@Composable
fun ScrollverseIntroScreen(
    onGetStarted: () -> Unit,
    onSignIn: () -> Unit,
    onSkip: () -> Unit
) {
    CinematicIntroScreen(
        isReplay = false,
        onGetStarted = onGetStarted,
        onSignIn = onSignIn,
        onSkip = onSkip
    )
}
