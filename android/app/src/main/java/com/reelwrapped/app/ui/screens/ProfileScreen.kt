package com.reelwrapped.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import com.reelwrapped.app.BuildConfig
import com.reelwrapped.app.data.local.CounterSize
import com.reelwrapped.app.domain.model.CounterMode
import com.reelwrapped.app.tracking.LiveTrackingStatus
import com.reelwrapped.app.tracking.TrackingServiceStatus
import com.reelwrapped.app.ui.theme.RWSpacing
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.ThemeVariant
import com.reelwrapped.app.ui.theme.ThemedCard
import com.reelwrapped.app.ui.theme.WrappizTheme
import java.text.NumberFormat

/**
 * Consumer-facing Profile hub ("Your space.").
 * Excludes all backend URLs, API credentials, raw sync errors, debug logs, and developer diagnostics.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    status: LiveTrackingStatus,
    lifetimeReelsCount: Int = 0,
    lifetimeDurationMinutes: Int = 0,
    importStatusMessage: String? = null,
    onSetDisplayName: (String) -> Unit = {},
    onOpenOnboarding: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenWidgetStudio: () -> Unit = {},
    onReplayScrollverseIntro: () -> Unit = {},
    onSelectAppTheme: (ThemeId) -> Unit = {},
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
    onResetStats: () -> Unit
) {
    val context = LocalContext.current
    val c = WrappizTheme.colors
    val s = WrappizTheme.shapes
    val ty = WrappizTheme.typography
    val systemDark = isSystemInDarkTheme()
    val nf = remember { NumberFormat.getIntegerInstance() }

    val accessibilityOk = status.accessibilityConnected || status.accessibilityEnabledInSettings
    val displayName = status.userDisplayName.ifBlank {
        if (status.googleAuthSignedIn) "WrappiZ Member" else "Guest"
    }
    val initials = displayName
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifBlank { "W" }

    var showEditNameDialog by remember { mutableStateOf(false) }
    var draftDisplayName by remember(status.userDisplayName) { mutableStateOf(status.userDisplayName) }
    var showScrollIslandSheet by remember { mutableStateOf(false) }
    var showPrivacyPermissionsSheet by remember { mutableStateOf(false) }
    var showManageAccountSheet by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var infoSheetTitle by remember { mutableStateOf<String?>(null) }
    var infoSheetBody by remember { mutableStateOf<String?>(null) }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            containerColor = c.surface,
            title = { Text("Edit profile name", color = c.textPrimary, fontFamily = ty.headlineFontFamily) },
            text = {
                OutlinedTextField(
                    value = draftDisplayName,
                    onValueChange = { draftDisplayName = it.take(40) },
                    singleLine = true,
                    label = { Text("Display name") },
                    placeholder = { Text("Guest") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSetDisplayName(draftDisplayName)
                    showEditNameDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) {
                    Text("Cancel", color = c.textSecondary)
                }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = c.surface,
            title = { Text("Delete all local data?", color = c.textPrimary) },
            text = { Text("This permanently erases all Reels, sessions, and statistics stored on this device. This cannot be undone.", color = c.textSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onResetStats()
                        showResetConfirm = false
                        showManageAccountSheet = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = c.onPrimary)
                ) { Text("Delete Everything") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel", color = c.textPrimary) }
            }
        )
    }

    if (infoSheetTitle != null && infoSheetBody != null) {
        AlertDialog(
            onDismissRequest = { infoSheetTitle = null },
            containerColor = c.surface,
            title = { Text(infoSheetTitle!!, color = c.textPrimary, fontFamily = ty.headlineFontFamily) },
            text = { Text(infoSheetBody!!, color = c.textSecondary, fontSize = 13.sp, lineHeight = 19.sp) },
            confirmButton = {
                TextButton(onClick = { infoSheetTitle = null }) { Text("Done", color = c.primary) }
            }
        )
    }

    if (showScrollIslandSheet) {
        ModalBottomSheet(
            onDismissRequest = { showScrollIslandSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = c.surface
        ) {
            ScrollIslandSettingsSheetContent(
                status = status,
                systemDark = systemDark,
                onSetFloatingCounter = onSetFloatingCounter,
                onSetCounterMode = onSetCounterMode,
                onSetCounterSize = onSetCounterSize,
                onSetPillOpacity = onSetPillOpacity,
                onSetMilestonesEnabled = onSetMilestonesEnabled,
                onSetOverlayHapticsEnabled = onSetOverlayHapticsEnabled,
                onOpenAppearance = {
                    showScrollIslandSheet = false
                    onOpenAppearance()
                }
            )
        }
    }

    if (showPrivacyPermissionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPrivacyPermissionsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = c.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Privacy & Permissions", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                Text(
                    "WrappiZ reads only visible Reels metadata on Instagram (com.instagram.android). It never records your screen, microphone, direct messages, or payment apps.",
                    fontSize = 13.sp,
                    color = c.textSecondary
                )
                ProfileStatusRow("Accessibility permission", if (accessibilityOk) "Granted" else "Off", accessibilityOk)
                ProfileStatusRow("Battery unrestricted", if (status.batteryOptimizationIgnored) "Unrestricted" else "Battery Saver active", status.batteryOptimizationIgnored)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Hide @usernames when sharing", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = c.textPrimary)
                        Text("Protects creator handles on exported recaps", fontSize = 11.sp, color = c.textSecondary)
                    }
                    Switch(checked = status.excludeUsernamesOnShare, onCheckedChange = onSetExcludeUsernamesOnShare)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenAccessibilitySettings, modifier = Modifier.weight(1f), shape = RoundedCornerShape(s.buttonCornerDp)) {
                        Text("Accessibility")
                    }
                    OutlinedButton(onClick = onRequestNotifications, modifier = Modifier.weight(1f), shape = RoundedCornerShape(s.buttonCornerDp)) {
                        Text("Notifications")
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showManageAccountSheet) {
        ModalBottomSheet(
            onDismissRequest = { showManageAccountSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = c.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Data & Account Management", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                Text("Import your official Instagram download archive, export a personal JSON copy, or reset local records.", fontSize = 13.sp, color = c.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onExportJson, modifier = Modifier.weight(1f), shape = RoundedCornerShape(s.buttonCornerDp)) {
                        Text("Export JSON")
                    }
                    OutlinedButton(onClick = onPickInstagramExport, modifier = Modifier.weight(1f), shape = RoundedCornerShape(s.buttonCornerDp)) {
                        Text("Import IG ZIP")
                    }
                }
                if (!importStatusMessage.isNullOrBlank()) {
                    Text(importStatusMessage, fontSize = 12.sp, color = c.primary)
                }
                HorizontalDivider(color = c.divider)
                Text("Destructive Actions", style = MaterialTheme.typography.labelSmall, color = c.error)
                OutlinedButton(
                    onClick = onDeleteImportedData,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(s.buttonCornerDp)
                ) {
                    Text("Delete Imported Instagram Data", color = c.textPrimary)
                }
                OutlinedButton(
                    onClick = { showResetConfirm = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(s.buttonCornerDp),
                    border = BorderStroke(1.dp, c.error.copy(alpha = 0.6f))
                ) {
                    Text("Reset All Local Statistics", color = c.error, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = RWSpacing.md),
        verticalArrangement = Arrangement.spacedBy(RWSpacing.md)
    ) {
        // 1. Main Heading
        item {
            Spacer(Modifier.height(RWSpacing.sm))
            Text(
                text = "Your space.",
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = ty.displayFontFamily,
                fontWeight = FontWeight.ExtraBold,
                color = c.textPrimary
            )
            Text(
                text = "Personal identity, themes, privacy, and support",
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary
            )
        }

        // 2. Account Hero
        item {
            ThemedCard(elevated = true) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(c.primary)
                                .border(2.dp, c.heroBackground, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initials,
                                fontFamily = ty.displayFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 20.sp,
                                color = c.onPrimary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = c.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (status.googleAuthSignedIn) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                    contentDescription = null,
                                    tint = if (status.googleAuthSignedIn) c.success else c.textSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = when {
                                        status.googleOwnerConflict -> "Local mode · Different Google account"
                                        status.googleAuthSignedIn && !status.localOnlyMode -> "Signed in · Cloud backup active"
                                        status.googleAuthSignedIn -> "Signed in · Local-only mode"
                                        else -> "Guest · Stored on this device"
                                    },
                                    fontSize = 12.sp,
                                    color = c.textSecondary
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                draftDisplayName = status.userDisplayName
                                showEditNameDialog = true
                            },
                            shape = RoundedCornerShape(s.buttonCornerDp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp), tint = c.primary)
                            Spacer(Modifier.width(4.dp))
                            Text("Edit profile", fontSize = 12.sp, color = c.primary)
                        }
                    }

                    HorizontalDivider(color = c.divider)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = nf.format(lifetimeReelsCount),
                                fontFamily = ty.statisticsFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 20.sp,
                                color = c.textPrimary
                            )
                            Text("Organic Reels", fontSize = 11.sp, color = c.textSecondary)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val h = lifetimeDurationMinutes / 60
                            val m = lifetimeDurationMinutes % 60
                            val timeStr = if (h > 0) "${h}h ${m}m" else "${m}m"
                            Text(
                                text = timeStr,
                                fontFamily = ty.statisticsFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 20.sp,
                                color = c.textPrimary
                            )
                            Text("Est. scroll time", fontSize = 11.sp, color = c.textSecondary)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = ThemeRegistry.get(status.appThemeId).id.displayName,
                                fontFamily = ty.bodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = c.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text("Active theme", fontSize = 11.sp, color = c.textSecondary)
                        }
                    }
                }
            }
        }

        // 3. Creative Studio (Appearance, Widget Studio, Scroll Island)
        item {
            SectionHeader("CREATIVE STUDIO")
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CreativeStudioCard(
                    title = "Appearance",
                    subtitle = "${ThemeRegistry.get(status.appThemeId).id.displayName} · 14 free visual themes",
                    accentColor = c.primary,
                    bgTint = c.heroBackground,
                    illustrationKind = 0,
                    onClick = onOpenAppearance
                )
                CreativeStudioCard(
                    title = "Widget Studio",
                    subtitle = "Compact 2×1, 2×2, 4×1 & 4×2 home-screen widgets",
                    accentColor = c.secondary,
                    bgTint = c.surface,
                    illustrationKind = 1,
                    onClick = onOpenWidgetStudio
                )
                CreativeStudioCard(
                    title = "Scroll Island",
                    subtitle = if (status.floatingCounterEnabled) "Visible over Instagram Reels · Tap to tune" else "Off · Counts silently until enabled",
                    accentColor = c.accent,
                    bgTint = c.surface,
                    illustrationKind = 2,
                    onClick = { showScrollIslandSheet = true }
                )
            }
        }

        // 4. Tracking Section
        item {
            SectionHeader("TRACKING")
            Spacer(Modifier.height(8.dp))
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val lifecycleLabel = when (status.serviceStatus) {
                        TrackingServiceStatus.RUNNING -> "Counting live on Instagram Reels"
                        TrackingServiceStatus.STANDBY -> "Ready in standby until you open Reels"
                        TrackingServiceStatus.PAUSED -> "Paused · Your permission stays on"
                        TrackingServiceStatus.STOPPED -> "Stopped · Accessibility is off"
                        TrackingServiceStatus.WAITING_FOR_ACCESSIBILITY -> "Needs Accessibility permission"
                    }
                    ProfileStatusRow(
                        label = "Tracking status",
                        value = lifecycleLabel,
                        ok = status.serviceStatus == TrackingServiceStatus.RUNNING || status.serviceStatus == TrackingServiceStatus.STANDBY
                    )
                    Text(
                        text = "Opening comments, ads, or scrolling normal posts never adds false counts. Stop Tracking turns Accessibility off anytime for banking or IRCTC.",
                        fontSize = 12.sp,
                        color = c.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (accessibilityOk && status.trackingEnabled) {
                            OutlinedButton(
                                onClick = onTogglePause,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(s.buttonCornerDp)
                            ) {
                                Text(if (status.isPaused) "Resume tracking" else "Pause tracking", color = c.textPrimary)
                            }
                            Button(
                                onClick = onStopTracking,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(s.buttonCornerDp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.surfaceElevated, contentColor = c.textPrimary)
                            ) {
                                Text("Stop tracking")
                            }
                        } else {
                            Button(
                                onClick = {
                                    onStartTracking()
                                    if (!accessibilityOk) onOpenAccessibilitySettings()
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(s.buttonCornerDp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary)
                            ) {
                                Text(if (!accessibilityOk) "Enable tracking" else "Resume automatic")
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenOnboarding, modifier = Modifier.weight(1f), shape = RoundedCornerShape(s.buttonCornerDp)) {
                            Text("Tracking setup guide", fontSize = 12.sp, color = c.textPrimary)
                        }
                        OutlinedButton(onClick = onOpenBatterySettings, modifier = Modifier.weight(1f), shape = RoundedCornerShape(s.buttonCornerDp)) {
                            Text("Battery preferences", fontSize = 12.sp, color = c.textPrimary)
                        }
                    }
                }
            }
        }

        // 5. Privacy and Account
        item {
            SectionHeader("PRIVACY & ACCOUNT")
            Spacer(Modifier.height(8.dp))
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("Cloud backup", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                            Text(
                                text = when {
                                    status.googleOwnerConflict -> "Paused: switch back to your original Google account or reset local data"
                                    !status.cloudBackupConfigured -> "Tracking works completely offline on this device"
                                    status.localOnlyMode -> "Local-only mode is on (cloud sync disabled)"
                                    status.googleAuthSignedIn -> "Backed up cleanly to your signed-in account"
                                    else -> "Optional Google sign-in keeps a backup across devices"
                                },
                                fontSize = 11.sp,
                                color = c.textSecondary
                            )
                        }
                        Switch(
                            checked = !status.localOnlyMode,
                            enabled = !status.googleOwnerConflict && status.cloudBackupConfigured,
                            onCheckedChange = { cloudOn -> onSetLocalOnlyMode(!cloudOn) }
                        )
                    }
                    if (!status.googleAuthSignedIn && status.cloudBackupConfigured) {
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = onSignInWithGoogle,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(s.buttonCornerDp)
                        ) {
                            Text("Sign in with Google for cloud backup")
                        }
                    }
                    HorizontalDivider(color = c.divider, modifier = Modifier.padding(vertical = 8.dp))
                    ProfileActionRow(
                        icon = Icons.Rounded.Lock,
                        title = "Privacy and permissions",
                        subtitle = "Manage Accessibility, notifications & username masking",
                        onClick = { showPrivacyPermissionsSheet = true }
                    )
                    ProfileActionRow(
                        icon = Icons.Rounded.Download,
                        title = "Export my data",
                        subtitle = "Save a readable JSON archive of your local stats",
                        onClick = onExportJson
                    )
                    ProfileActionRow(
                        icon = Icons.Rounded.Tune,
                        title = "Manage account & data",
                        subtitle = "Import Instagram download ZIP or clear device history",
                        onClick = { showManageAccountSheet = true }
                    )
                }
            }
        }

        // 6. Support
        item {
            SectionHeader("SUPPORT")
            Spacer(Modifier.height(8.dp))
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ProfileActionRow(
                        icon = Icons.Rounded.PlayCircleOutline,
                        title = "Replay cinematic introduction",
                        subtitle = "Watch Lost in the Scrollverse again",
                        onClick = onReplayScrollverseIntro
                    )
                    ProfileActionRow(
                        icon = Icons.AutoMirrored.Rounded.HelpOutline,
                        title = "Help and feedback",
                        subtitle = "Answers on counting accuracy, widgets & recaps",
                        onClick = {
                            infoSheetTitle = "Help & FAQ"
                            infoSheetBody = "• Reels are counted locally from visible Instagram Reels screens — comments, ads, and ordinary Home posts are excluded.\n\n• If payment or rail apps flag Accessibility, tap 'Stop tracking' anytime in Profile.\n\n• Open Wrapped anytime for your instant animated Weekly, Monthly, or Yearly recap."
                        }
                    )
                    ProfileActionRow(
                        icon = Icons.Rounded.BugReport,
                        title = "Report a problem",
                        subtitle = "Send feedback without sharing private data",
                        onClick = {
                            val mail = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:support@wrappiz.app")
                                putExtra(Intent.EXTRA_SUBJECT, "WrappiZ v${BuildConfig.VERSION_NAME} Feedback")
                            }
                            runCatching { context.startActivity(mail) }
                                .onFailure {
                                    Toast.makeText(context, "Contact support@wrappiz.app from your mail app.", Toast.LENGTH_SHORT).show()
                                }
                        }
                    )
                    ProfileActionRow(
                        icon = Icons.Rounded.Share,
                        title = "Share WrappiZ",
                        subtitle = "Invite friends to see their Scroll DNA",
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "Check out WrappiZ — automatic Instagram Reels tracking and animated Wrapped recaps!")
                            }
                            context.startActivity(Intent.createChooser(send, "Share WrappiZ"))
                        }
                    )
                    ProfileActionRow(
                        icon = Icons.Rounded.StarOutline,
                        title = "Rate WrappiZ",
                        subtitle = "Share a quick rating on Google Play",
                        onClick = {
                            val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${BuildConfig.APPLICATION_ID}"))
                            runCatching { context.startActivity(market) }
                                .onFailure {
                                    Toast.makeText(context, "Play Store listing opens once WrappiZ is published.", Toast.LENGTH_SHORT).show()
                                }
                        }
                    )
                    ProfileActionRow(
                        icon = Icons.Rounded.Description,
                        title = "Privacy Policy",
                        subtitle = "Strict zero screen recording & local-first guarantees",
                        onClick = {
                            infoSheetTitle = "Privacy Policy"
                            infoSheetBody = "WrappiZ never captures your screen, audio, microphone, passwords, or private Instagram messages. Accessibility access is limited strictly to com.instagram.android and may be disabled by you at any time."
                        }
                    )
                    ProfileActionRow(
                        icon = Icons.Rounded.Layers,
                        title = "Terms of Service",
                        subtitle = "App usage terms · Version ${BuildConfig.VERSION_NAME}",
                        onClick = {
                            infoSheetTitle = "Terms of Service"
                            infoSheetBody = "WrappiZ is an independent companion analytics utility and is not affiliated with Instagram or Meta. Estimated viewing durations and metadata categories reflect observed Accessibility signals."
                        }
                    )
                }
            }
        }

        // 7. Sign out at the bottom
        item {
            if (status.googleAuthSignedIn) {
                OutlinedButton(
                    onClick = onSignOutGoogle,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(s.buttonCornerDp),
                    border = BorderStroke(1.dp, c.border)
                ) {
                    Text("Sign out", color = c.error, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "WrappiZ v${BuildConfig.VERSION_NAME}",
                fontSize = 11.sp,
                color = c.textSecondary,
                modifier = Modifier.padding(bottom = RWSpacing.xl)
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = WrappizTheme.colors.primary,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun CreativeStudioCard(
    title: String,
    subtitle: String,
    accentColor: Color,
    bgTint: Color,
    illustrationKind: Int,
    onClick: () -> Unit
) {
    val c = WrappizTheme.colors
    val s = WrappizTheme.shapes
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(s.cardCornerDp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(s.cardCornerDp),
        color = bgTint,
        border = BorderStroke(1.dp, c.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Canvas(modifier = Modifier.size(44.dp)) {
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.16f),
                    cornerRadius = CornerRadius(14f, 14f)
                )
                when (illustrationKind) {
                    0 -> { // Appearance swatches
                        drawCircle(accentColor, radius = size.minDimension * 0.22f, center = Offset(size.width * 0.36f, size.height * 0.42f))
                        drawCircle(c.secondary, radius = size.minDimension * 0.19f, center = Offset(size.width * 0.64f, size.height * 0.58f))
                    }
                    1 -> { // Widget grid
                        val pad = size.width * 0.22f
                        val box = size.width * 0.24f
                        drawRoundRect(accentColor, Offset(pad, pad), Size(box, box), CornerRadius(6f, 6f))
                        drawRoundRect(accentColor.copy(alpha = 0.65f), Offset(pad + box + 6f, pad), Size(box, box), CornerRadius(6f, 6f))
                        drawRoundRect(accentColor.copy(alpha = 0.45f), Offset(pad, pad + box + 6f), Size(box * 2 + 6f, box * 0.7f), CornerRadius(6f, 6f))
                    }
                    else -> { // Scroll Island pill
                        val pw = size.width * 0.72f
                        val ph = size.height * 0.32f
                        drawRoundRect(
                            color = accentColor,
                            topLeft = Offset((size.width - pw) * 0.5f, (size.height - ph) * 0.5f),
                            size = Size(pw, ph),
                            cornerRadius = CornerRadius(ph * 0.5f, ph * 0.5f)
                        )
                        drawCircle(Color.White, radius = 4f, center = Offset(size.width * 0.32f, size.height * 0.5f))
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = c.textPrimary)
                Text(subtitle, fontSize = 12.sp, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = c.textSecondary)
        }
    }
}

@Composable
private fun ProfileActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val c = WrappizTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = c.primary, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = c.textPrimary)
            Text(subtitle, fontSize = 11.sp, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ProfileStatusRow(label: String, value: String, ok: Boolean) {
    val c = WrappizTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, color = c.textSecondary)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (ok) c.success else c.accent)
    }
}

@Composable
private fun ScrollIslandSettingsSheetContent(
    status: LiveTrackingStatus,
    systemDark: Boolean,
    onSetFloatingCounter: (Boolean) -> Unit,
    onSetCounterMode: (CounterMode) -> Unit,
    onSetCounterSize: (CounterSize) -> Unit,
    onSetPillOpacity: (Int) -> Unit,
    onSetMilestonesEnabled: (Boolean) -> Unit,
    onSetOverlayHapticsEnabled: (Boolean) -> Unit,
    onOpenAppearance: () -> Unit
) {
    val c = WrappizTheme.colors
    val s = WrappizTheme.shapes
    val islandThemeKey = if (status.scrollIslandInheritTheme) status.appThemeId else status.scrollIslandCustomThemeId
    val islandDef = ThemeRegistry.get(islandThemeKey)
    val islandStyle = islandDef.toOverlayStyle(islandDef.resolveIsDark(ThemeVariant.fromKey(status.themeVariant), systemDark))
    val previewBg = Color(islandStyle.bgHex.toColorInt())
    val previewBorder = Color(islandStyle.borderHex.toColorInt())
    val previewAccent = Color(islandStyle.accentHex.toColorInt())
    val previewText = Color(islandStyle.textHex.toColorInt())

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Scroll Island", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)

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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Show Floating Counter", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                Text(if (status.floatingCounterEnabled) "Visible over Instagram Reels" else "Off · Counts silently", fontSize = 12.sp, color = c.textSecondary)
            }
            Switch(checked = status.floatingCounterEnabled, onCheckedChange = onSetFloatingCounter)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CounterMode.entries.forEach { mode ->
                val selected = status.counterMode == mode
                Text(
                    text = when (mode) {
                        CounterMode.FLOATING_PILL -> "Scroll Island"
                        CounterMode.NOTIFICATION_ONLY -> "Notification"
                        CounterMode.HIDDEN -> "Hidden"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) c.onPrimary else c.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(s.chipCornerDp))
                        .background(if (selected) c.primary else c.background)
                        .border(1.dp, if (selected) c.primary else c.border, RoundedCornerShape(s.chipCornerDp))
                        .clickable { onSetCounterMode(mode) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CounterSize.entries.forEach { size ->
                val selected = status.counterSize == size
                Text(
                    text = size.label,
                    fontSize = 12.sp,
                    color = if (selected) c.primary else c.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(s.chipCornerDp))
                        .background(c.background)
                        .border(1.dp, if (selected) c.primary else c.border, RoundedCornerShape(s.chipCornerDp))
                        .clickable { onSetCounterSize(size) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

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
            Text("Milestone celebrations", fontSize = 13.sp, color = c.textPrimary)
            Switch(checked = status.milestonesEnabled, onCheckedChange = onSetMilestonesEnabled)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Subtle haptics", fontSize = 13.sp, color = c.textPrimary)
            Switch(checked = status.overlayHapticsEnabled, onCheckedChange = onSetOverlayHapticsEnabled)
        }

        OutlinedButton(
            onClick = onOpenAppearance,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(s.buttonCornerDp)
        ) {
            Text("Customize Scroll Island theme (${islandDef.id.displayName})")
        }
        Spacer(Modifier.height(14.dp))
    }
}
