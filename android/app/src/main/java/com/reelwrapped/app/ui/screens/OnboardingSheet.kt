package com.reelwrapped.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reelwrapped.app.tracking.LiveTrackingStatus
import com.reelwrapped.app.ui.theme.RWSpacing
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.WrappizTheme

@Composable
fun OnboardingContent(
    status: LiveTrackingStatus,
    onSignInWithGoogle: () -> Unit,
    onAcceptPrivacyDisclosure: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onSetFloatingCounter: (Boolean) -> Unit,
    onOpenThemePicker: () -> Unit,
    onStartTracking: () -> Unit,
    onOpenInstagram: () -> Unit,
    onDone: () -> Unit
) {
    val accessibilityOk = status.accessibilityConnected || status.accessibilityEnabledInSettings
    var disclosureAccepted by remember(accessibilityOk) { mutableStateOf(accessibilityOk) }
    val c = WrappizTheme.colors
    val s = WrappizTheme.shapes
    val activeTheme = ThemeRegistry.get(status.appThemeId)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(c.surface)
            .padding(RWSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("HOW WRAPPIZ WORKS", style = MaterialTheme.typography.labelSmall, color = c.primary)
        Text("Automatic Reels Tracking & Wrapped", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)

        StepRow(
            number = "1",
            title = "Sign in with Google (Optional Cloud Backup)",
            body = "Sync stats and access web Wrapped recaps across devices. Never requires an Instagram login — offline tracking works right away.",
            statusText = if (status.googleAuthSignedIn) "Signed in" else "Offline ready",
            ok = status.googleAuthSignedIn
        )
        if (!status.googleAuthSignedIn && status.supabaseUrl.startsWith("https://")) {
            OutlinedButton(
                onClick = onSignInWithGoogle,
                modifier = Modifier.fillMaxWidth().height(42.dp),
                shape = RoundedCornerShape(s.buttonCornerDp)
            ) {
                Text("Continue with Google", color = c.primary, fontWeight = FontWeight.SemiBold)
            }
        }

        StepRow(
            number = "2",
            title = "Tracking Privacy Disclosure",
            body = "With your consent, WrappiZ uses Android Accessibility strictly on com.instagram.android to count Reels and read visible metadata (creator, caption, hashtags, audio). Never captures screenshots, video, audio, passwords, or DMs.",
            statusText = if (disclosureAccepted) "Accepted" else "Required",
            ok = disclosureAccepted
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.background)
                .clickable {
                    disclosureAccepted = !disclosureAccepted
                    if (disclosureAccepted) onAcceptPrivacyDisclosure()
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = disclosureAccepted,
                onCheckedChange = { checked ->
                    disclosureAccepted = checked
                    if (checked) onAcceptPrivacyDisclosure()
                }
            )
            Text(
                text = "I understand and consent to Instagram-only Reel metadata tracking.",
                fontSize = 12.sp,
                color = c.textPrimary
            )
        }

        StepRow(
            number = "3",
            title = "Enable Accessibility Permission",
            body = "Granted once in Android Settings. Tracks all Reels you watch across any Instagram account automatically.",
            statusText = if (accessibilityOk) "Connected" else "Action needed",
            ok = accessibilityOk
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.background)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text("4. Scroll Island (Optional)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = c.textPrimary)
                Text("Live floating counter over Reels (Off by default)", fontSize = 11.sp, color = c.textSecondary)
            }
            Switch(checked = status.floatingCounterEnabled, onCheckedChange = onSetFloatingCounter)
        }

        // Optional Step 5: Theme Customization ("Make it yours.")
        OutlinedButton(
            onClick = {
                onDone()
                onOpenThemePicker()
            },
            modifier = Modifier.fillMaxWidth().height(42.dp),
            shape = RoundedCornerShape(s.buttonCornerDp)
        ) {
            Text("Style: ${activeTheme.id.displayName} · Make it yours (14 Themes)", color = c.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(2.dp))

        if (!accessibilityOk) {
            Button(
                onClick = {
                    onAcceptPrivacyDisclosure()
                    onOpenAccessibilitySettings()
                },
                enabled = disclosureAccepted,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(s.buttonCornerDp),
                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary)
            ) {
                Text("Enable Accessibility Permission", fontWeight = FontWeight.Bold)
            }
        } else if (!status.trackingEnabled) {
            Button(
                onClick = onStartTracking,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(s.buttonCornerDp),
                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary)
            ) {
                Text("Start Tracking", fontWeight = FontWeight.Bold)
            }
        } else {
            Button(
                onClick = {
                    onDone()
                    onOpenInstagram()
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(s.buttonCornerDp),
                colors = ButtonDefaults.buttonColors(containerColor = c.secondary, contentColor = c.onSecondary)
            ) {
                Text("Open Instagram & Watch Reels", fontWeight = FontWeight.Bold)
            }
        }

        OutlinedButton(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(s.buttonCornerDp)
        ) {
            Text("Close", color = c.textPrimary)
        }
    }
}

@Composable
private fun StepRow(
    number: String,
    title: String,
    body: String,
    statusText: String,
    ok: Boolean
) {
    val c = WrappizTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("$number. $title", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = c.textPrimary, modifier = Modifier.weight(1f))
            Text(statusText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (ok) c.success else c.accent)
        }
        Text(body, style = MaterialTheme.typography.bodyMedium, fontSize = 12.sp, color = c.textSecondary)
    }
}
