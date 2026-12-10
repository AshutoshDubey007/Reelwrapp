package com.reelwrapped.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import com.reelwrapped.app.BuildConfig
import com.reelwrapped.app.data.local.AccessibilityLogEntity
import com.reelwrapped.app.data.local.CounterSize
import com.reelwrapped.app.domain.model.CounterMode
import com.reelwrapped.app.tracking.LiveTrackingStatus
import com.reelwrapped.app.ui.theme.RWSpacing
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.ThemeVariant
import com.reelwrapped.app.ui.theme.ThemedCard
import com.reelwrapped.app.ui.theme.WrappizTheme

@Composable
fun ProfileScreen(
    status: LiveTrackingStatus,
    logs: List<AccessibilityLogEntity>,
    importStatusMessage: String?,
    onOpenOnboarding: () -> Unit,
    onOpenAppearance: () -> Unit,
    onSelectAppTheme: (ThemeId) -> Unit,
    onSaveSupabaseConfig: (String, String) -> Unit = { _, _ -> },
    onSignInWithGoogle: () -> Unit = {},
    onSignOutGoogle: () -> Unit = {},
    onPickInstagramExport: () -> Unit,
    onDeleteImportedData: () -> Unit,
    onSetLocalOnlyMode: (Boolean) -> Unit,
    onSetExcludeUsernamesOnShare: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onStartTracking: () -> Unit,
    onTogglePause: () -> Unit = {},
    onStopTracking: () -> Unit,
    onSetFloatingCounter: (Boolean) -> Unit,
    onSetCounterMode: (CounterMode) -> Unit,
    onSetCounterSize: (CounterSize) -> Unit,
    onSetPillOpacity: (Int) -> Unit,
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
    val c = WrappizTheme.colors
    val s = WrappizTheme.shapes
    val systemDark = isSystemInDarkTheme()

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = c.surface,
            title = { Text("Reset Tracking Statistics?", color = c.textPrimary) },
            text = { Text("This permanently deletes all locally stored Reels, sessions, and daily counts.", color = c.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    onResetStats()
                    showResetConfirm = false
                }) { Text("Reset", color = c.secondary) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel", color = c.textPrimary) }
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
            Text("Profile & Settings", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
            Text(
                text = "${if (status.localOnlyMode) "Local-only privacy mode" else "Cloud sync enabled"} · v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary
            )
        }

        // Appearance -> Themes Card (Profile -> Appearance -> Themes)
        item {
            val activeDef = ThemeRegistry.get(status.appThemeId)
            ThemedCard(elevated = true, onClick = onOpenAppearance) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("APPEARANCE · THEMES", style = MaterialTheme.typography.labelSmall, color = c.primary)
                            Text(activeDef.id.displayName, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                            Text("14 custom styles · Variant: ${ThemeVariant.fromKey(status.themeVariant).label}", fontSize = 12.sp, color = c.textSecondary)
                        }
                        Icon(Icons.Default.Palette, contentDescription = "Open Appearance Settings", tint = c.primary, modifier = Modifier.size(26.dp))
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ThemeRegistry.allThemes.forEach { t ->
                            val selected = t.id == activeDef.id
                            val tc = t.resolveColors(t.resolveIsDark(ThemeVariant.fromKey(status.themeVariant), systemDark))
                            Text(
                                text = t.id.displayName,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) tc.onPrimary else c.textPrimary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(s.chipCornerDp))
                                    .background(if (selected) tc.primary else c.background)
                                    .border(1.dp, if (selected) tc.primary else c.border, RoundedCornerShape(s.chipCornerDp))
                                    .clickable { onSelectAppTheme(t.id) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Button(
                        onClick = onOpenAppearance,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(s.buttonCornerDp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary)
                    ) {
                        Text("Open Appearance & Live Preview", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // WrappiZ Cloud & Google Sign-In
        item {
            var supaUrlInput by remember(status.supabaseUrl) { mutableStateOf(status.supabaseUrl) }
            var supaAnonInput by remember(status.supabaseAnonKey) { mutableStateOf(status.supabaseAnonKey) }
            Text("WRAPPIZ ACCOUNT & CLOUD BACKUP", style = MaterialTheme.typography.labelSmall, color = c.primary)
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (status.googleAuthSignedIn) "Google account: Signed in · Cloud backup ready" else "Google account: Not signed in (offline tracking still works)",
                fontSize = 12.sp,
                color = if (status.googleAuthSignedIn) c.success else c.textSecondary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Instagram login is never required. WrappiZ counts combined Reels activity across your device automatically.",
                fontSize = 11.sp,
                color = c.textSecondary
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = supaUrlInput,
                onValueChange = { supaUrlInput = it },
                label = { Text("Supabase Project URL (https://...supabase.co)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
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
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(s.buttonCornerDp)
                ) {
                    Text("Save URL", color = c.textPrimary)
                }
                if (status.googleAuthSignedIn) {
                    OutlinedButton(onClick = onSignOutGoogle, modifier = Modifier.weight(1f), shape = RoundedCornerShape(s.buttonCornerDp)) {
                        Text("Sign Out Google", color = c.secondary)
                    }
                } else {
                    OutlinedButton(
                        onClick = onSignInWithGoogle,
                        enabled = status.supabaseUrl.startsWith("https://"),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(s.buttonCornerDp)
                    ) {
                        Text("Continue w/ Google", color = c.primary)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = c.divider)
        }

        // Tracking & Permissions
        item {
            Text("TRACKING & PERMISSIONS", style = MaterialTheme.typography.labelSmall, color = c.primary)
            Spacer(Modifier.height(10.dp))
            SettingRow("Instagram Installed", if (status.instagramInstalled) "Yes" else "No", status.instagramInstalled)
            SettingRow("Accessibility Service", if (accessibilityOk) "Enabled" else "Disabled", accessibilityOk)
            SettingRow(
                "Tracking Lifecycle",
                when (status.serviceStatus) {
                    com.reelwrapped.app.tracking.TrackingServiceStatus.RUNNING -> "Active on Reels"
                    com.reelwrapped.app.tracking.TrackingServiceStatus.STANDBY -> "Standby · Waiting for IG Reels"
                    com.reelwrapped.app.tracking.TrackingServiceStatus.PAUSED -> "Paused · Accessibility ON"
                    com.reelwrapped.app.tracking.TrackingServiceStatus.STOPPED -> "Stopped · Accessibility OFF"
                    com.reelwrapped.app.tracking.TrackingServiceStatus.WAITING_FOR_ACCESSIBILITY -> "Awaiting Accessibility"
                },
                status.serviceStatus == com.reelwrapped.app.tracking.TrackingServiceStatus.RUNNING ||
                    status.serviceStatus == com.reelwrapped.app.tracking.TrackingServiceStatus.STANDBY
            )
            SettingRow("Battery Optimization", if (status.batteryOptimizationIgnored) "Unrestricted" else "Restricted", status.batteryOptimizationIgnored)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (accessibilityOk && status.trackingEnabled) {
                    OutlinedButton(
                        onClick = onTogglePause,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(s.buttonCornerDp)
                    ) {
                        Text(if (status.isPaused) "Resume Tracking" else "Pause Tracking", color = c.textPrimary)
                    }
                    Button(
                        onClick = onStopTracking,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(s.buttonCornerDp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.surfaceElevated,
                            contentColor = c.textPrimary
                        )
                    ) {
                        Text("Stop Tracking")
                    }
                } else {
                    Button(
                        onClick = {
                            onStartTracking()
                            if (!accessibilityOk) onOpenAccessibilitySettings()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(s.buttonCornerDp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.primary,
                            contentColor = c.onPrimary
                        )
                    ) {
                        Text(if (!accessibilityOk) "Re-enable in Settings" else "Start Automatic Tracking")
                    }
                    OutlinedButton(
                        onClick = onOpenAccessibilitySettings,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(s.buttonCornerDp)
                    ) {
                        Text("Android Settings", color = c.textPrimary)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = when {
                    accessibilityOk && status.isPaused ->
                        "Tracking is temporarily paused while Accessibility stays enabled in standby. Tap Resume Tracking to continue automatically, or Stop Tracking to disable Accessibility completely."
                    accessibilityOk && status.trackingEnabled ->
                        "Automatic mode enters dormant standby when you leave Instagram and resumes when you return to Reels. Stop Tracking saves your active session, removes Scroll Island, preserves all history, and turns off Accessibility Service (for IRCTC / banking compatibility)."
                    else ->
                        "Reel tracking is currently stopped and Accessibility Service is off. All historical Reels are preserved. Re-enable WrappiZ in Android Accessibility Settings to resume."
                },
                fontSize = 11.sp,
                color = c.textSecondary
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!accessibilityOk) {
                    OutlinedButton(onClick = onOpenOnboarding, modifier = Modifier.weight(1f), shape = RoundedCornerShape(s.buttonCornerDp)) {
                        Text("Setup Guide", color = c.textPrimary)
                    }
                }
                OutlinedButton(onClick = onOpenBatterySettings, modifier = Modifier.weight(1f), shape = RoundedCornerShape(s.buttonCornerDp)) {
                    Text("Battery Settings", color = c.textPrimary)
                }
            }
        }

        // Scroll Island Customisation & Live Preview
        item {
            HorizontalDivider(color = c.divider)
            Spacer(Modifier.height(RWSpacing.md))
            Text("SCROLL ISLAND OVERLAY", style = MaterialTheme.typography.labelSmall, color = c.secondary)
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Show Floating Counter", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                    Text(
                        text = if (status.floatingCounterEnabled) "Visible over Instagram Reels" else "Off · Counts silently in background",
                        fontSize = 12.sp,
                        color = c.textSecondary
                    )
                }
                Switch(checked = status.floatingCounterEnabled, onCheckedChange = onSetFloatingCounter)
            }
            Spacer(Modifier.height(8.dp))

            // Live Scroll Island Preview driven by 13-theme Scroll Island inheritance/custom setting
            val islandThemeKey = if (status.scrollIslandInheritTheme) status.appThemeId else status.scrollIslandCustomThemeId
            val islandDef = ThemeRegistry.get(islandThemeKey)
            val islandStyle = islandDef.toOverlayStyle(islandDef.resolveIsDark(ThemeVariant.fromKey(status.themeVariant), systemDark))
            val previewBg = Color(islandStyle.bgHex.toColorInt())
            val previewBorder = Color(islandStyle.borderHex.toColorInt())
            val previewAccent = Color(islandStyle.accentHex.toColorInt())
            val previewText = Color(islandStyle.textHex.toColorInt())
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape((islandStyle.cornerRadiusPx / 2.2f).dp))
                        .background(previewBg.copy(alpha = status.pillOpacityPercent / 100f))
                        .border(if (islandStyle.borderWidthPx > 2) 2.dp else 1.5.dp, previewBorder, RoundedCornerShape((islandStyle.cornerRadiusPx / 2.2f).dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(previewAccent))
                    Text(
                        text = "${status.todayReelsCount} Reels · ${status.todayDurationMs / 60000L}m",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = if (islandStyle.isMonospace) FontFamily.Monospace else FontFamily.Default,
                        color = previewText
                    )
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(c.success))
                }
            }
            Text(
                text = if (status.scrollIslandInheritTheme) "Inheriting ${islandDef.id.displayName} (tap Appearance to customize independently)" else "Custom Scroll Island: ${islandDef.id.displayName}",
                fontSize = 11.sp,
                color = c.textSecondary,
                modifier = Modifier.clickable { onOpenAppearance() }
            )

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
                        color = if (selected) c.onPrimary else c.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(s.chipCornerDp))
                            .background(if (selected) c.primary else c.surface)
                            .border(1.dp, if (selected) c.primary else c.border, RoundedCornerShape(s.chipCornerDp))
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
                        color = if (selected) c.primary else c.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(s.chipCornerDp))
                            .background(c.surface)
                            .border(1.dp, if (selected) c.primary else c.border, RoundedCornerShape(s.chipCornerDp))
                            .clickable { onSetCounterSize(size) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Opacity: ${status.pillOpacityPercent}%", fontSize = 13.sp, color = c.textPrimary)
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
                Text("Milestone celebrations (10, 25, 50...)", fontSize = 13.sp, color = c.textPrimary)
                Switch(checked = status.milestonesEnabled, onCheckedChange = onSetMilestonesEnabled)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Subtle counter haptics", fontSize = 13.sp, color = c.textPrimary)
                Switch(checked = status.overlayHapticsEnabled, onCheckedChange = onSetOverlayHapticsEnabled)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRequestNotifications, modifier = Modifier.weight(1f), shape = RoundedCornerShape(s.buttonCornerDp)) {
                    Text("Notification Permission", color = c.textPrimary)
                }
            }
        }

        // Privacy, Data Controls & Optional Instagram Data Import
        item {
            HorizontalDivider(color = c.divider)
            Spacer(Modifier.height(RWSpacing.md))
            Text("PRIVACY, IMPORT & DATA", style = MaterialTheme.typography.labelSmall, color = c.accent)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Local-only tracking mode", fontSize = 13.sp, color = c.textPrimary)
                    Text(
                        text = if (status.googleOwnerConflict) {
                            "Blocked for Cloud Sync: local data belongs to a different Google account. Reset Data first or sign back in."
                        } else {
                            "Keep all activity strictly on this device"
                        },
                        fontSize = 11.sp,
                        color = if (status.googleOwnerConflict) c.accent else c.textSecondary
                    )
                }
                Switch(
                    checked = status.localOnlyMode,
                    enabled = !status.googleOwnerConflict,
                    onCheckedChange = onSetLocalOnlyMode
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Hide @usernames on shared cards", fontSize = 13.sp, color = c.textPrimary)
                    Text("Requires opt-in before sharing handles", fontSize = 11.sp, color = c.textSecondary)
                }
                Switch(checked = status.excludeUsernamesOnShare, onCheckedChange = onSetExcludeUsernamesOnShare)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPickInstagramExport, modifier = Modifier.weight(1f), shape = RoundedCornerShape(s.buttonCornerDp)) {
                    Text("Import IG JSON/ZIP", color = c.primary)
                }
                OutlinedButton(onClick = onDeleteImportedData, modifier = Modifier.weight(1f), shape = RoundedCornerShape(s.buttonCornerDp)) {
                    Text("Delete Imported", color = c.textPrimary)
                }
            }
            if (!importStatusMessage.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(importStatusMessage, fontSize = 11.sp, color = c.accent)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onExportJson, modifier = Modifier.weight(1f), shape = RoundedCornerShape(s.buttonCornerDp)) {
                    Text("Export JSON", color = c.textPrimary)
                }
                OutlinedButton(onClick = { showResetConfirm = true }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(s.buttonCornerDp)) {
                    Text("Reset Data", color = c.secondary)
                }
            }
        }

        // Developer Diagnostics
        if (BuildConfig.DEBUG) {
            item {
                HorizontalDivider(color = c.divider)
                Spacer(Modifier.height(RWSpacing.md))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDiagnostics = !showDiagnostics },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("DEVELOPER DIAGNOSTICS", style = MaterialTheme.typography.labelSmall, color = c.primary)
                    Text(if (showDiagnostics) "Hide" else "Show", fontSize = 12.sp, color = c.primary)
                }
            }

            if (showDiagnostics) {
                item {
                    val diag = status.diagnostics
                    ThemedCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Screen: ${status.detectedScreen.name} (${(status.screenConfidence * 100).toInt()}%) | State: ${status.trackingState.name}", fontSize = 12.sp, color = c.primary)
                            Text("Service Instances: ${diag.activeServiceInstanceCount} | Overlay Req=${diag.overlayRequestedVisible} | ${diag.overlayAttachmentStatus}", fontSize = 12.sp, color = c.textPrimary)
                            Text("Counter: ${status.todayReelsCount} | DB: ${diag.databaseRecordCount} | Latency: ${diag.lastDetectionToCounterLatencyMs}ms", fontSize = 12.sp, color = c.secondary)
                            Text("Raw: ${diag.rawEventCount} | Cand: ${diag.candidateTransitionsCount} | Acc: ${diag.acceptedTransitionsCount} | Dup: ${diag.rejectedDuplicatesCount} | NonReels: ${diag.rejectedNonReelsCount}", fontSize = 11.sp, color = c.textSecondary)
                            Text("Extracted: C=${diag.creatorSuccessCount}, Cap=${diag.captionSuccessCount}, Aud=${diag.audioSuccessCount}, Gen=${diag.classifiedSuccessCount}, Unk=${diag.unknownMetadataCount}", fontSize = 11.sp, color = c.textPrimary)
                            Text("Last Rejection: ${diag.lastRejectionReason}", fontSize = 11.sp, color = c.accent)
                            OutlinedButton(onClick = onToggleTestOverlay, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(s.buttonCornerDp)) {
                                Text(if (status.testOverlayEnabled) "Hide Test Overlay" else "Test Overlay", color = c.primary)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("UI Tree Inspector", fontSize = 12.sp, color = c.textPrimary)
                                Switch(checked = status.uiInspectorEnabled, onCheckedChange = onSetUiInspector)
                            }
                            Text(status.latestUiDump, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = c.primary)
                        }
                    }
                }

                items(logs.take(8), key = { it.id }) { log ->
                    Text("${log.stateAfter} · ${log.summary}", fontSize = 11.sp, color = c.textSecondary)
                }
            }
        }

        item { Spacer(Modifier.height(RWSpacing.xl)) }
    }
}

@Composable
private fun SettingRow(label: String, value: String, ok: Boolean) {
    val c = WrappizTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 14.sp, color = c.textSecondary)
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (ok) c.success else c.accent)
    }
}
