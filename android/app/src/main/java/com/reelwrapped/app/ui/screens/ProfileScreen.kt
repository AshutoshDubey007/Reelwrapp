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
import com.reelwrapped.app.domain.model.CounterMode
import com.reelwrapped.app.tracking.LiveTrackingStatus
import com.reelwrapped.app.ui.theme.RWColors
import com.reelwrapped.app.ui.theme.RWSpacing

@Composable
fun ProfileScreen(
    status: LiveTrackingStatus,
    logs: List<AccessibilityLogEntity>,
    onOpenOnboarding: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onStartTracking: () -> Unit,
    onStopTracking: () -> Unit,
    onTogglePause: () -> Unit,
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
            Text("Local-only privacy mode · v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
        }

        // Tracking & Permissions
        item {
            Text("TRACKING & PERMISSIONS", style = MaterialTheme.typography.labelSmall, color = RWColors.Primary)
            Spacer(Modifier.height(10.dp))
            SettingRow("Instagram Installed", if (status.instagramInstalled) "Yes" else "No", status.instagramInstalled)
            SettingRow("Accessibility Service", if (accessibilityOk) "Enabled" else "Disabled", accessibilityOk)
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
                OutlinedButton(
                    onClick = onOpenAccessibilitySettings,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Accessibility", color = RWColors.TextPrimary)
                }
            }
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

        // Scroll Island Customisation & Live Preview
        item {
            HorizontalDivider(color = RWColors.Divider)
            Spacer(Modifier.height(RWSpacing.md))
            Text("SCROLL ISLAND OVERLAY", style = MaterialTheme.typography.labelSmall, color = RWColors.Secondary)
            Spacer(Modifier.height(10.dp))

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
                OutlinedButton(onClick = onOpenOverlaySettings, modifier = Modifier.weight(1f)) {
                    Text("Overlay Perm", color = RWColors.TextPrimary)
                }
                OutlinedButton(onClick = onRequestNotifications, modifier = Modifier.weight(1f)) {
                    Text("Notifications", color = RWColors.TextPrimary)
                }
            }
        }

        // Privacy & Data Controls
        item {
            HorizontalDivider(color = RWColors.Divider)
            Spacer(Modifier.height(RWSpacing.md))
            Text("PRIVACY & DATA", style = MaterialTheme.typography.labelSmall, color = RWColors.Accent)
            Spacer(Modifier.height(10.dp))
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
