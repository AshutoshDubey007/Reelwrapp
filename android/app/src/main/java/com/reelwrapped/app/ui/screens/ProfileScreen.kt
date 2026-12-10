package com.reelwrapped.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontFamily
import com.reelwrapped.app.data.local.OverlayTheme
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reelwrapped.app.BuildConfig
import com.reelwrapped.app.data.local.AccessibilityLogEntity
import com.reelwrapped.app.data.local.CounterSize
import com.reelwrapped.app.data.local.InstagramProfileEntity
import com.reelwrapped.app.domain.model.CounterMode
import com.reelwrapped.app.tracking.LiveTrackingStatus
import com.reelwrapped.app.ui.theme.RWColors
import com.reelwrapped.app.ui.theme.RWSpacing

@Composable
fun ProfileScreen(
    status: LiveTrackingStatus,
    logs: List<AccessibilityLogEntity>,
    importStatusMessage: String?,
    onOpenOnboarding: () -> Unit,
    onOpenLinkProfile: (InstagramProfileEntity?) -> Unit,
    onDetectInInstagram: () -> Unit,
    onSelectTrackingProfile: (String?) -> Unit,
    onConnectMetaUnifiedLogin: () -> Unit = {},
    onDisconnectMetaProfile: (String) -> Unit = {},
    onSaveSupabaseConfig: (String, String) -> Unit = { _, _ -> },
    onSignInWithGoogle: () -> Unit = {},
    onSignOutGoogle: () -> Unit = {},
    onDeleteProfile: (String, Boolean) -> Unit,
    onDeleteProfileStatsOnly: (String) -> Unit,
    onPickInstagramExport: () -> Unit,
    onDeleteImportedData: () -> Unit,
    onSetLocalOnlyMode: (Boolean) -> Unit,
    onSetExcludeUsernamesOnShare: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onStartTracking: () -> Unit,
    onStopTracking: () -> Unit,
    onTogglePause: () -> Unit,
    onSetFloatingCounter: (Boolean) -> Unit,
    onSetCounterMode: (CounterMode) -> Unit,
    onSetCounterSize: (CounterSize) -> Unit,
    onSetPillOpacity: (Int) -> Unit,
    onSetOverlayTheme: (OverlayTheme) -> Unit,
    onSetMilestonesEnabled: (Boolean) -> Unit,
    onSetOverlayHapticsEnabled: (Boolean) -> Unit,
    onExportJson: () -> Unit,
    onResetStats: () -> Unit,
    onSetUiInspector: (Boolean) -> Unit,
    onToggleTestOverlay: () -> Unit
) {
    var showResetConfirm by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }
    val accessibilityOk = status.accessibilityConnected || status.accessibilityEnabledInSettings

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset Tracking Statistics?") },
            text = { Text("This permanently deletes all locally stored Reels, sessions, and daily counts.") },
            confirmButton = {
                TextButton(onClick = {
                    onResetStats()
                    showResetConfirm = false
                }) { Text("Reset", color = RWColors.Secondary) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = RWSpacing.md),
        verticalArrangement = Arrangement.spacedBy(RWSpacing.lg)
    ) {
        item {
            Spacer(Modifier.height(RWSpacing.sm))
            Text("Profile & Settings", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "${if (status.localOnlyMode) "Local-only privacy mode" else "Cloud sync enabled"} · v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        // Linked Instagram Profiles
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("LINKED INSTAGRAM PROFILES", style = MaterialTheme.typography.labelSmall, color = RWColors.Primary)
                Text(
                    text = "+ Add Profile",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = RWColors.Primary,
                    modifier = Modifier.clickable { onOpenLinkProfile(null) }
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "User-confirmed profiles were observed on your own Instagram Profile tab and confirmed by you. External profiles and Reel creators are rejected.",
                fontSize = 11.sp,
                color = RWColors.TextSecondary
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onConnectMetaUnifiedLogin,
                    enabled = status.supabaseUrl.startsWith("https://") && !status.metaOAuthBusy,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RWColors.Primary,
                        contentColor = Color(0xFF0D0D10)
                    )
                ) {
                    Text(if (status.metaOAuthBusy) "Connecting..." else "Meta Unified Login", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onDetectInInstagram,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Detect on Device", fontSize = 12.sp, color = RWColors.Primary)
                }
            }
            Spacer(Modifier.height(8.dp))
            if (status.profiles.isEmpty()) {
                OutlinedButton(
                    onClick = { onOpenLinkProfile(null) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Manually Link Instagram Handle", color = RWColors.TextPrimary)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    status.profiles.forEach { profile ->
                        val isActive = status.attribution.activeProfileId == profile.id
                        val isMetaVerified = profile.oauthProvider == "META_UNIFIED_LOGIN"
                        val isUserConfirmed = profile.identificationMethod == "USER_CONFIRMED_SELF_PROFILE" ||
                            profile.identificationMethod == "DEVICE_SELF_VERIFIED"
                        val avatarCol = runCatching { Color(android.graphics.Color.parseColor(profile.avatarColourHex)) }.getOrDefault(RWColors.Primary)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(RWColors.Surface)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(avatarCol),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = profile.username.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFF0D0D10)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${profile.displayName} (@${profile.username})",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        color = RWColors.TextPrimary
                                    )
                                    Text(
                                        text = buildString {
                                            append(
                                                when {
                                                    isMetaVerified -> "Meta Unified Login (Business/Creator ID: ${profile.igAccountId ?: "-"})"
                                                    isUserConfirmed -> "User-confirmed profile"
                                                    else -> "Manually selected (unconfirmed)"
                                                }
                                            )
                                            if (isActive) append(" · Tracking now")
                                            if (profile.isPreferred) append(" · Preferred")
                                        },
                                        fontSize = 11.sp,
                                        color = if (isMetaVerified || isUserConfirmed) RWColors.Success else RWColors.Accent
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!isActive) {
                                    OutlinedButton(onClick = { onSelectTrackingProfile(profile.id) }) {
                                        Text("Track", fontSize = 12.sp, color = RWColors.Primary)
                                    }
                                }
                                if (isMetaVerified) {
                                    OutlinedButton(onClick = { onDisconnectMetaProfile(profile.id) }) {
                                        Text("Disconnect Meta", fontSize = 12.sp, color = RWColors.Accent)
                                    }
                                } else if (!isUserConfirmed) {
                                    OutlinedButton(onClick = onDetectInInstagram) {
                                        Text("Confirm in IG", fontSize = 12.sp, color = RWColors.Success)
                                    }
                                }
                                OutlinedButton(onClick = { onOpenLinkProfile(profile) }) {
                                    Text("Edit", fontSize = 12.sp, color = RWColors.TextPrimary)
                                }
                                OutlinedButton(onClick = { onDeleteProfileStatsOnly(profile.id) }) {
                                    Text("Clear Stats", fontSize = 12.sp, color = RWColors.Accent)
                                }
                                OutlinedButton(onClick = { onDeleteProfile(profile.id, true) }) {
                                    Text("Remove", fontSize = 12.sp, color = RWColors.Secondary)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = RWColors.Divider)
        }

        // WrappiZ Cloud & Google Auth (Supabase) + Meta Config
        item {
            var supaUrlInput by remember(status.supabaseUrl) { mutableStateOf(status.supabaseUrl) }
            var supaAnonInput by remember(status.supabaseAnonKey) { mutableStateOf(status.supabaseAnonKey) }
            Text("WRAPPIZ CLOUD & AUTHENTICATION", style = MaterialTheme.typography.labelSmall, color = RWColors.Primary)
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (status.googleAuthSignedIn) "Google / Supabase session: Signed in" else "Google / Supabase session: Not signed in (local-only still works)",
                fontSize = 12.sp,
                color = if (status.googleAuthSignedIn) RWColors.Success else RWColors.TextSecondary
            )
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.OutlinedTextField(
                value = supaUrlInput,
                onValueChange = { supaUrlInput = it },
                label = { Text("Supabase Project URL (https://...supabase.co)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            androidx.compose.material3.OutlinedTextField(
                value = supaAnonInput,
                onValueChange = { supaAnonInput = it },
                label = { Text("Supabase Anon Key (optional if built-in)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onSaveSupabaseConfig(supaUrlInput, supaAnonInput) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save URL", color = RWColors.TextPrimary)
                }
                if (status.googleAuthSignedIn) {
                    OutlinedButton(onClick = onSignOutGoogle, modifier = Modifier.weight(1f)) {
                        Text("Sign Out Google", color = RWColors.Secondary)
                    }
                } else {
                    OutlinedButton(
                        onClick = onSignInWithGoogle,
                        enabled = status.supabaseUrl.startsWith("https://"),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Continue w/ Google", color = RWColors.Primary)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = RWColors.Divider)
        }

        // Tracking & Permissions
        item {
            Text("TRACKING & PERMISSIONS", style = MaterialTheme.typography.labelSmall, color = RWColors.Primary)
            Spacer(Modifier.height(10.dp))
            SettingRow("Instagram Installed", if (status.instagramInstalled) "Yes" else "No", status.instagramInstalled)
            SettingRow("Accessibility Service", if (accessibilityOk) "Enabled · Auto" else "Disabled", accessibilityOk)
            SettingRow("Battery Optimization", if (status.batteryOptimizationIgnored) "Unrestricted" else "Restricted", status.batteryOptimizationIgnored)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = if (status.trackingEnabled) onStopTracking else onStartTracking,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (status.trackingEnabled) RWColors.SurfaceElevated else RWColors.Primary,
                        contentColor = if (status.trackingEnabled) RWColors.TextPrimary else Color(0xFF0D0D10)
                    )
                ) {
                    Text(if (status.trackingEnabled) "Stop Tracking" else "Start Tracking")
                }
                if (!accessibilityOk) {
                    OutlinedButton(
                        onClick = onOpenAccessibilitySettings,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Enable Access", color = RWColors.TextPrimary)
                    }
                } else {
                    OutlinedButton(
                        onClick = onOpenBatterySettings,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Battery", color = RWColors.TextPrimary)
                    }
                }
            }
            if (!accessibilityOk) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenOnboarding, modifier = Modifier.weight(1f)) {
                        Text("Setup Guide", color = RWColors.TextPrimary)
                    }
                    OutlinedButton(onClick = onOpenBatterySettings, modifier = Modifier.weight(1f)) {
                        Text("Battery", color = RWColors.TextPrimary)
                    }
                }
            }
        }

        // Scroll Island Customisation & Live Preview
        item {
            HorizontalDivider(color = RWColors.Divider)
            Spacer(Modifier.height(RWSpacing.md))
            Text("SCROLL ISLAND OVERLAY", style = MaterialTheme.typography.labelSmall, color = RWColors.Secondary)
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Show Floating Counter", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = RWColors.TextPrimary)
                    Text(
                        text = if (status.floatingCounterEnabled) "Visible over Instagram Reels" else "Off · Counts silently in background",
                        fontSize = 12.sp,
                        color = RWColors.TextSecondary
                    )
                }
                Switch(checked = status.floatingCounterEnabled, onCheckedChange = onSetFloatingCounter)
            }
            Spacer(Modifier.height(8.dp))

            // Live Scroll Island Theme Preview
            val previewBg = Color(android.graphics.Color.parseColor(status.overlayTheme.bgHex))
            val previewBorder = Color(android.graphics.Color.parseColor(status.overlayTheme.borderHex))
            val previewAccent = Color(android.graphics.Color.parseColor(status.overlayTheme.accentHex))
            val previewText = Color(android.graphics.Color.parseColor(status.overlayTheme.textHex))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(30.dp))
                        .background(previewBg.copy(alpha = status.pillOpacityPercent / 100f))
                        .border(1.5.dp, previewBorder, RoundedCornerShape(30.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(previewAccent)
                    )
                    Text(
                        text = "${status.todayReelsCount} Reels · ${status.todayDurationMs / 60000L}m",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = if (status.overlayTheme.isMonospace) FontFamily.Monospace else FontFamily.Default,
                        color = previewText
                    )
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(RWColors.Success)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OverlayTheme.entries.forEach { theme ->
                    val selected = status.overlayTheme == theme
                    Text(
                        text = theme.displayName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) Color(0xFF0D0D10) else RWColors.TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) RWColors.Primary else RWColors.Surface)
                            .clickable { onSetOverlayTheme(theme) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CounterMode.entries.forEach { mode ->
                    val selected = status.counterMode == mode
                    Text(
                        text = when (mode) {
                            CounterMode.FLOATING_PILL -> "Scroll Island"
                            CounterMode.NOTIFICATION_ONLY -> "Notification"
                            CounterMode.HIDDEN -> "Hidden"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) Color(0xFF0D0D10) else RWColors.TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) RWColors.Primary else RWColors.Surface)
                            .clickable { onSetCounterMode(mode) }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CounterSize.entries.forEach { size ->
                    val selected = status.counterSize == size
                    Text(
                        text = size.label,
                        fontSize = 12.sp,
                        color = if (selected) RWColors.Primary else RWColors.TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(RWColors.Surface)
                            .clickable { onSetCounterSize(size) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Opacity: ${status.pillOpacityPercent}%", fontSize = 13.sp, color = RWColors.TextPrimary)
            Slider(
                value = status.pillOpacityPercent.toFloat(),
                onValueChange = { onSetPillOpacity(it.toInt()) },
                valueRange = 50f..100f
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Milestone celebrations (10, 25, 50...)", fontSize = 13.sp, color = RWColors.TextPrimary)
                Switch(checked = status.milestonesEnabled, onCheckedChange = onSetMilestonesEnabled)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Subtle counter haptics", fontSize = 13.sp, color = RWColors.TextPrimary)
                Switch(checked = status.overlayHapticsEnabled, onCheckedChange = onSetOverlayHapticsEnabled)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRequestNotifications, modifier = Modifier.weight(1f)) {
                    Text("Notification Permission", color = RWColors.TextPrimary)
                }
            }
        }

        // Privacy, Data Controls & Optional Instagram Data Import
        item {
            HorizontalDivider(color = RWColors.Divider)
            Spacer(Modifier.height(RWSpacing.md))
            Text("PRIVACY, IMPORT & DATA", style = MaterialTheme.typography.labelSmall, color = RWColors.Accent)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Local-only tracking mode", fontSize = 13.sp, color = RWColors.TextPrimary)
                    Text("Keep all activity strictly on this device", fontSize = 11.sp, color = RWColors.TextSecondary)
                }
                Switch(checked = status.localOnlyMode, onCheckedChange = onSetLocalOnlyMode)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Hide @usernames on shared cards", fontSize = 13.sp, color = RWColors.TextPrimary)
                    Text("Requires opt-in before sharing handles", fontSize = 11.sp, color = RWColors.TextSecondary)
                }
                Switch(checked = status.excludeUsernamesOnShare, onCheckedChange = onSetExcludeUsernamesOnShare)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPickInstagramExport, modifier = Modifier.weight(1f)) {
                    Text("Import IG JSON/ZIP", color = RWColors.Primary)
                }
                OutlinedButton(onClick = onDeleteImportedData, modifier = Modifier.weight(1f)) {
                    Text("Delete Imported", color = RWColors.TextPrimary)
                }
            }
            if (!importStatusMessage.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(importStatusMessage, fontSize = 11.sp, color = RWColors.Accent)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onExportJson, modifier = Modifier.weight(1f)) {
                    Text("Export JSON", color = RWColors.TextPrimary)
                }
                OutlinedButton(onClick = { showResetConfirm = true }, modifier = Modifier.weight(1f)) {
                    Text("Reset Data", color = RWColors.Secondary)
                }
            }
        }

        // Developer Diagnostics (Debug builds only, separated from consumer settings)
        if (BuildConfig.DEBUG) {
            item {
                HorizontalDivider(color = RWColors.Divider)
                Spacer(Modifier.height(RWSpacing.md))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDiagnostics = !showDiagnostics },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("DEVELOPER DIAGNOSTICS", style = MaterialTheme.typography.labelSmall, color = RWColors.Primary)
                    Text(if (showDiagnostics) "Hide" else "Show", fontSize = 12.sp, color = RWColors.Primary)
                }
            }

            if (showDiagnostics) {
                item {
                    val diag = status.diagnostics
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(RWColors.Surface)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Screen: ${status.detectedScreen.name} (${(status.screenConfidence * 100).toInt()}%) | State: ${status.trackingState.name}", fontSize = 12.sp, color = RWColors.Primary)
                        Text("Service Instances: ${diag.activeServiceInstanceCount} | Overlay Req=${diag.overlayRequestedVisible} | ${diag.overlayAttachmentStatus}", fontSize = 12.sp, color = RWColors.TextPrimary)
                        Text("Counter: ${status.todayReelsCount} | DB: ${diag.databaseRecordCount} | Latency: ${diag.lastDetectionToCounterLatencyMs}ms", fontSize = 12.sp, color = RWColors.Secondary)
                        Text("Raw: ${diag.rawEventCount} | Cand: ${diag.candidateTransitionsCount} | Acc: ${diag.acceptedTransitionsCount} | Dup: ${diag.rejectedDuplicatesCount} | NonReels: ${diag.rejectedNonReelsCount}", fontSize = 11.sp, color = RWColors.TextSecondary)
                        Text("Extracted: C=${diag.creatorSuccessCount}, Cap=${diag.captionSuccessCount}, Aud=${diag.audioSuccessCount}, Gen=${diag.classifiedSuccessCount}, Unk=${diag.unknownMetadataCount}", fontSize = 11.sp, color = RWColors.TextPrimary)
                        Text("Last Rejection: ${diag.lastRejectionReason}", fontSize = 11.sp, color = RWColors.Accent)
                        OutlinedButton(onClick = onToggleTestOverlay, modifier = Modifier.fillMaxWidth()) {
                            Text(if (status.testOverlayEnabled) "Hide Test Overlay" else "Test Overlay", color = RWColors.Primary)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("UI Tree Inspector", fontSize = 12.sp, color = RWColors.TextPrimary)
                            Switch(checked = status.uiInspectorEnabled, onCheckedChange = onSetUiInspector)
                        }
                        Text(status.latestUiDump, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = RWColors.Primary)
                    }
                }

                items(logs.take(8), key = { it.id }) { log ->
                    Text("${log.stateAfter} · ${log.summary}", fontSize = 11.sp, color = RWColors.TextSecondary)
                }
            }
        }

        item { Spacer(Modifier.height(RWSpacing.xl)) }
    }
}

@Composable
private fun SettingRow(label: String, value: String, ok: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 14.sp, color = RWColors.TextSecondary)
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (ok) RWColors.Success else RWColors.Accent)
    }
}
