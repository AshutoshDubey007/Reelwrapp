package com.reelwrapped.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reelwrapped.app.tracking.LiveTrackingStatus
import com.reelwrapped.app.ui.theme.RWColors
import com.reelwrapped.app.ui.theme.RWSpacing

@Composable
fun OnboardingContent(
    status: LiveTrackingStatus,
    onOpenAccessibilitySettings: () -> Unit,
    onStartTracking: () -> Unit,
    onOpenInstagram: () -> Unit,
    onDone: () -> Unit
) {
    val accessibilityOk = status.accessibilityConnected || status.accessibilityEnabledInSettings

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(RWColors.Surface)
            .padding(RWSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("HOW REELWRAPPED WORKS", style = MaterialTheme.typography.labelSmall, color = RWColors.Primary)
        Text("Automatic, Private Reels Insights", style = MaterialTheme.typography.headlineMedium)

        StepRow(
            number = "1",
            title = "One-Time Accessibility Permission",
            body = "Granted once in Android Settings. Counts Reels whenever you open Instagram — without reopening ReelWrapped or asking again. Never captures screenshots, video, audio, passwords, or DMs.",
            statusText = if (accessibilityOk) "Connected" else "Action needed",
            ok = accessibilityOk
        )

        StepRow(
            number = "2",
            title = "Background Counting & Floating Counter",
            body = "Reels increase automatically in the background. Turn on Floating Counter anytime on Home or Profile to show Scroll Island over Reels.",
            statusText = if (status.trackingEnabled) "Auto Active" else "Ready",
            ok = status.trackingEnabled
        )

        Spacer(Modifier.height(4.dp))

        if (!accessibilityOk) {
            Button(
                onClick = onOpenAccessibilitySettings,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(25.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RWColors.Primary, contentColor = Color(0xFF0D0D10))
            ) {
                Text("Enable Accessibility Permission", fontWeight = FontWeight.Bold)
            }
        } else if (!status.trackingEnabled) {
            Button(
                onClick = onStartTracking,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(25.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RWColors.Primary, contentColor = Color(0xFF0D0D10))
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
                shape = RoundedCornerShape(25.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RWColors.Secondary)
            ) {
                Text("Open Instagram Reels", fontWeight = FontWeight.Bold)
            }
        }

        OutlinedButton(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = RoundedCornerShape(23.dp)
        ) {
            Text("Close", color = RWColors.TextPrimary)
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("$number. $title", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = RWColors.TextPrimary)
            Text(statusText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (ok) RWColors.Success else RWColors.Accent)
        }
        Text(body, style = MaterialTheme.typography.bodyMedium)
    }
}
