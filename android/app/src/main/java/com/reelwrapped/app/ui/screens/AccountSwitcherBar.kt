package com.reelwrapped.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.reelwrapped.app.tracking.AccountAttributionStatus
import com.reelwrapped.app.tracking.LiveTrackingStatus
import com.reelwrapped.app.ui.AnalyticsScope
import com.reelwrapped.app.ui.theme.RWColors

@Composable
fun ActiveTrackingAccountBar(
    status: LiveTrackingStatus,
    onSelectTrackingProfile: (String?) -> Unit,
    onDetectInInstagram: () -> Unit,
    onAddProfile: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val activeProfile = status.attribution.activeProfileId?.let { id ->
        status.profiles.firstOrNull { it.id == id }
    }
    val initial = activeProfile?.username?.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    val avatarColor = when {
        activeProfile != null -> runCatching { Color(android.graphics.Color.parseColor(activeProfile.avatarColourHex)) }.getOrDefault(RWColors.Primary)
        status.attribution.status == AccountAttributionStatus.IDENTITY_UNKNOWN ||
            status.attribution.status == AccountAttributionStatus.CONFIRMATION_REQUIRED -> RWColors.Accent
        else -> RWColors.TextSecondary
    }
    val mins = (status.currentSessionDurationMs.takeIf { it > 0L } ?: status.todayDurationMs) / 60000L

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(RWColors.Surface)
                .clickable { menuExpanded = true }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(avatarColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(initial, fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color(0xFF0D0D10))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    val userConfirmed = activeProfile?.identificationMethod == "USER_CONFIRMED_SELF_PROFILE"
                    Text(
                        text = if (activeProfile != null) "${activeProfile.displayName} (@${activeProfile.username})" else "Unassigned Activity",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = RWColors.TextPrimary
                    )
                    Text(
                        text = buildString {
                            append(status.attribution.uiStateLabel())
                            if (activeProfile != null && userConfirmed && status.attribution.status != AccountAttributionStatus.USER_CONFIRMED) {
                                append(" · User-confirmed")
                            }
                            append(" · ${status.todayReelsCount} Reels (${mins}m)")
                        },
                        fontSize = 11.sp,
                        color = when {
                            status.attribution.status == AccountAttributionStatus.IDENTITY_UNKNOWN ||
                                status.attribution.status == AccountAttributionStatus.CONFIRMATION_REQUIRED -> RWColors.Accent
                            status.attribution.status == AccountAttributionStatus.USER_CONFIRMED ||
                                status.attribution.status == AccountAttributionStatus.AUTOMATICALLY_DETECTED -> RWColors.Success
                            else -> RWColors.TextSecondary
                        }
                    )
                }
            }
            Text("Switch", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = RWColors.Primary)
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            containerColor = RWColors.SurfaceElevated
        ) {
            status.profiles.forEach { profile ->
                val isSelected = profile.id == activeProfile?.id
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "${profile.displayName} (@${profile.username})${if (isSelected) " · Active" else ""}",
                            color = if (isSelected) RWColors.Primary else RWColors.TextPrimary,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onSelectTrackingProfile(profile.id)
                    }
                )
            }
            DropdownMenuItem(
                text = {
                    Text(
                        text = "Unassigned Bucket${if (activeProfile == null) " · Active" else ""}",
                        color = if (activeProfile == null) RWColors.Accent else RWColors.TextSecondary
                    )
                },
                onClick = {
                    menuExpanded = false
                    onSelectTrackingProfile(null)
                }
            )
            DropdownMenuItem(
                text = { Text("Connect Instagram Account (Auto-Detect)", color = RWColors.Success, fontWeight = FontWeight.SemiBold) },
                onClick = {
                    menuExpanded = false
                    onDetectInInstagram()
                }
            )
            DropdownMenuItem(
                text = { Text("+ Link Instagram Profile", color = RWColors.Primary, fontWeight = FontWeight.SemiBold) },
                onClick = {
                    menuExpanded = false
                    onAddProfile()
                }
            )
        }
    }
}

@Composable
fun AnalyticsScopeFilterBar(
    profiles: List<InstagramProfileEntity>,
    selectedScope: AnalyticsScope,
    onSelectScope: (AnalyticsScope) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ScopeChip(
            label = "All Accounts",
            selected = selectedScope is AnalyticsScope.AllAccounts,
            accent = RWColors.Primary,
            onClick = { onSelectScope(AnalyticsScope.AllAccounts) }
        )
        profiles.forEach { profile ->
            val col = runCatching { Color(android.graphics.Color.parseColor(profile.avatarColourHex)) }.getOrDefault(RWColors.Primary)
            ScopeChip(
                label = "@${profile.username}",
                selected = selectedScope == AnalyticsScope.Profile(profile.id),
                accent = col,
                onClick = { onSelectScope(AnalyticsScope.Profile(profile.id)) }
            )
        }
        ScopeChip(
            label = "Unassigned",
            selected = selectedScope is AnalyticsScope.UnassignedOnly,
            accent = RWColors.Accent,
            onClick = { onSelectScope(AnalyticsScope.UnassignedOnly) }
        )
    }
}

@Composable
private fun ScopeChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Text(
        text = label,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (selected) Color(0xFF0D0D10) else RWColors.TextSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) accent else RWColors.Surface)
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 7.dp)
    )
}
