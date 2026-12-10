package com.reelwrapped.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reelwrapped.app.data.local.InstagramProfileEntity
import com.reelwrapped.app.tracking.PendingAccountCandidate
import com.reelwrapped.app.ui.theme.RWColors
import com.reelwrapped.app.ui.theme.RWSpacing

private val avatarSwatches = listOf(
    "#A78BFA",
    "#EC4899",
    "#FB923C",
    "#4ADE80",
    "#22D3EE",
    "#FACC15"
)

@Composable
fun LinkProfileContent(
    editingProfile: InstagramProfileEntity? = null,
    detectedCandidate: PendingAccountCandidate? = null,
    accessibilityGranted: Boolean = true,
    metaConfigured: Boolean = false,
    metaOAuthBusy: Boolean = false,
    onConnectMetaUnifiedLogin: () -> Unit = {},
    onDetectFromInstagram: () -> Unit,
    onConfirmDetectedMine: (PendingAccountCandidate, String, String, Boolean) -> Unit,
    onRejectDetectedNotMine: () -> Unit,
    onSaveManual: (username: String, displayName: String, avatarColourHex: String, makePreferred: Boolean) -> Unit,
    onSkipUnassigned: () -> Unit,
    onDismiss: () -> Unit
) {
    var manualMode by remember(editingProfile, detectedCandidate) {
        mutableStateOf(editingProfile != null)
    }
    var consentChecked by remember { mutableStateOf(true) }
    var username by remember(editingProfile, detectedCandidate) {
        mutableStateOf(editingProfile?.username ?: detectedCandidate?.username.orEmpty())
    }
    var displayName by remember(editingProfile, detectedCandidate) {
        mutableStateOf(editingProfile?.displayName ?: detectedCandidate?.username?.let { "@$it" }.orEmpty())
    }
    var selectedHex by remember(editingProfile) {
        mutableStateOf(editingProfile?.avatarColourHex ?: avatarSwatches.first())
    }
    var makePreferred by remember(editingProfile) {
        mutableStateOf(editingProfile?.isPreferred ?: true)
    }

    val cleanHandle = username.trim().removePrefix("@").lowercase()
    val previewInitial = cleanHandle.firstOrNull()?.uppercaseChar()?.toString() ?: "R"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(RWColors.Surface)
            .padding(RWSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = when {
                editingProfile != null -> "EDIT INSTAGRAM PROFILE"
                detectedCandidate != null -> "CONFIRM DETECTED ACCOUNT"
                else -> "CONNECT INSTAGRAM ACCOUNT"
            },
            style = MaterialTheme.typography.labelSmall,
            color = RWColors.Primary
        )

        if (detectedCandidate != null && editingProfile == null && !manualMode) {
            Text(
                text = "@${detectedCandidate.username}",
                style = MaterialTheme.typography.headlineMedium,
                color = RWColors.TextPrimary
            )
            Text(
                text = "Detected on this device (${(detectedCandidate.confidence * 100).toInt()}% signal confidence via ${detectedCandidate.source}). Not officially verified by Instagram.",
                style = MaterialTheme.typography.bodyMedium,
                color = RWColors.Secondary
            )
            if (detectedCandidate.supportingSignals.isNotEmpty()) {
                Text(
                    text = "Observed signals: ${detectedCandidate.supportingSignals.joinToString(" · ")}",
                    fontSize = 12.sp,
                    color = RWColors.TextSecondary
                )
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Profile Label (e.g. Personal, Work)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                avatarSwatches.forEach { hex ->
                    val selected = hex == selectedHex
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(android.graphics.Color.parseColor(hex)))
                            .then(if (selected) Modifier.border(2.5.dp, Color.White, CircleShape) else Modifier)
                            .clickable { selectedHex = hex }
                    )
                }
            }

            Button(
                onClick = {
                    onConfirmDetectedMine(detectedCandidate, displayName, selectedHex, makePreferred)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RWColors.Primary, contentColor = Color(0xFF0D0D10))
            ) {
                Text("Yes, this is my account", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = { onRejectDetectedNotMine() },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(23.dp)
            ) {
                Text("This is not my account", color = RWColors.Secondary)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        onDetectFromInstagram()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Detect again", color = RWColors.Primary)
                }
                OutlinedButton(
                    onClick = { manualMode = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Select manually", color = RWColors.TextPrimary)
                }
            }
        } else if (!manualMode && editingProfile == null) {
            Text(
                text = "Connect Instagram to WrappiZ",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = "Official Meta Unified Login verifies Instagram Business/Creator accounts via your Meta Business Portfolio. Personal accounts, Reel watch history, and automatic Instagram account switches are NOT provided by Meta APIs — live Reels tracking continues via on-device Accessibility.",
                style = MaterialTheme.typography.bodyMedium,
                color = RWColors.TextSecondary
            )

            Button(
                onClick = {
                    onConnectMetaUnifiedLogin()
                    onDismiss()
                },
                enabled = !metaOAuthBusy && metaConfigured,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(25.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RWColors.Primary, contentColor = Color(0xFF0D0D10))
            ) {
                Text(
                    text = when {
                        metaOAuthBusy -> "Connecting to Meta..."
                        metaConfigured -> "Connect with Meta Unified Login"
                        else -> "Configure Supabase URL in Profile First"
                    },
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(RWColors.Background)
                    .clickable { consentChecked = !consentChecked }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = consentChecked, onCheckedChange = { consentChecked = it })
                Text(
                    text = "I consent to reading visible self-profile labels via Accessibility for on-device profile detection.",
                    fontSize = 12.sp,
                    color = RWColors.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedButton(
                onClick = {
                    onDetectFromInstagram()
                    onDismiss()
                },
                enabled = consentChecked && accessibilityGranted,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(23.dp)
            ) {
                Text(
                    text = if (accessibilityGranted) "Detect on Device via Instagram Profile" else "Enable Accessibility First",
                    color = RWColors.Primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            OutlinedButton(
                onClick = { manualMode = true },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(23.dp)
            ) {
                Text("Select account manually", color = RWColors.TextPrimary)
            }

            OutlinedButton(
                onClick = {
                    onSkipUnassigned()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(22.dp)
            ) {
                Text("Skip Linking (Track Unassigned)", color = RWColors.TextSecondary)
            }
        } else {
            Text(
                text = if (editingProfile == null) "Select Account Manually" else "Edit @${editingProfile.username}",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = "Manual fallback marks the account as Manually selected rather than Detected on this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = RWColors.TextSecondary
            )

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(android.graphics.Color.parseColor(selectedHex))),
                    contentAlignment = Alignment.Center
                ) {
                    Text(previewInitial, fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color(0xFF0D0D10))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName.trim().ifBlank { if (cleanHandle.isNotBlank()) "@$cleanHandle" else "Profile Preview" },
                        fontWeight = FontWeight.Bold,
                        color = RWColors.TextPrimary
                    )
                    Text(
                        text = if (cleanHandle.isNotBlank()) "@$cleanHandle · Manually selected" else "Enter Instagram username",
                        fontSize = 12.sp,
                        color = RWColors.TextSecondary
                    )
                }
            }

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Instagram Username") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Custom Label (e.g. Personal, Work)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                avatarSwatches.forEach { hex ->
                    val selected = hex == selectedHex
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(android.graphics.Color.parseColor(hex)))
                            .then(if (selected) Modifier.border(2.5.dp, Color.White, CircleShape) else Modifier)
                            .clickable { selectedHex = hex }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Preferred tracking profile", fontSize = 14.sp, color = RWColors.TextPrimary)
                Switch(checked = makePreferred, onCheckedChange = { makePreferred = it })
            }

            Button(
                onClick = {
                    if (cleanHandle.isNotBlank()) {
                        onSaveManual(cleanHandle, displayName, selectedHex, makePreferred)
                        onDismiss()
                    }
                },
                enabled = cleanHandle.length >= 2,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RWColors.Primary, contentColor = Color(0xFF0D0D10))
            ) {
                Text(if (editingProfile == null) "Save Manually Selected Account" else "Save Changes", fontWeight = FontWeight.Bold)
            }
            if (editingProfile == null) {
                OutlinedButton(
                    onClick = { manualMode = false },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Back to Automatic Detection", color = RWColors.Primary)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}
