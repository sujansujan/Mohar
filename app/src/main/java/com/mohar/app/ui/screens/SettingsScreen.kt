package com.mohar.app.ui.screens

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import com.mohar.app.ui.components.MoharIcons
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mohar.app.service.MoharNotificationListenerService
import com.mohar.app.ui.MoharUiState
import com.mohar.app.ui.components.LedgerCard
import com.mohar.app.ui.components.rememberMoharHaptics
import com.mohar.app.ui.components.tactilePressScale
import com.mohar.app.ui.theme.MoharTheme
import com.mohar.app.ui.theme.ThemePreference
import com.mohar.app.util.bsdate.CalendarMode

/**
 * Clean, calm Settings hub — groups controls into focused sub-screens instead of dumping
 * toggles and forms into one long vertical list.
 */
@Composable
fun SettingsScreen(
    uiState: MoharUiState,
    onOpenCaptureSettings: () -> Unit,
    onOpenStatementImport: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenRecurringBills: () -> Unit,
    onOpenStorageSync: () -> Unit,
    onOpenParserTestBench: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val smsGranted = remember {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
    }
    val notifAccessGranted = remember { isNotificationListenerEnabled(context) }

    val captureStatus = when {
        notifAccessGranted && smsGranted -> "Notifications & SMS active"
        notifAccessGranted -> "Notification capture active"
        smsGranted -> "SMS capture active"
        else -> "Not configured"
    }

    val appearanceSummary = buildString {
        append(if (uiState.preferences.calendarMode == CalendarMode.BS) "Bikram Sambat (BS)" else "Gregorian (AD)")
        append(" · ")
        append(
            when (uiState.preferences.themePreference) {
                ThemePreference.SYSTEM -> "System theme"
                ThemePreference.LIGHT -> "Lokta Light"
                ThemePreference.DARK -> "Patan Dark"
            }
        )
    }

    val backupSummary = when {
        uiState.preferences.autoSyncEnabled && !uiState.preferences.syncFolderUri.isNullOrBlank() -> "Auto-sync active"
        !uiState.preferences.syncFolderUri.isNullOrBlank() -> "Folder linked · Manual sync"
        else -> "Export & import CSV / JSONL"
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 172.dp + navBarBottom),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "सेटिङ",
                    style = MaterialTheme.typography.labelMedium,
                    color = MoharTheme.colors.brass
                )
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineSmall
                )
            }
        }

        // Section 1: Capture & Statements
        item {
            SettingsGroupHeader("Capture & Statements")
            LedgerCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingsHubRow(
                        icon = MoharIcons.NotificationsActive,
                        title = "Auto-Capture & SMS Import",
                        subtitle = captureStatus,
                        accentStatus = notifAccessGranted || smsGranted,
                        onClick = onOpenCaptureSettings
                    )
                    HorizontalDivider(color = MoharTheme.colors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsHubRow(
                        icon = MoharIcons.Description,
                        title = "Import Bank Statement",
                        subtitle = "Catch missed bank SMS via CSV or PDF statement",
                        onClick = onOpenStatementImport
                    )
                    HorizontalDivider(color = MoharTheme.colors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsHubRow(
                        icon = MoharIcons.BugReport,
                        title = "Parser Test Bench",
                        subtitle = "Test bank SMS & manage custom regex rules",
                        onClick = onOpenParserTestBench
                    )
                }
            }
        }

        // Section 2: Preferences & Ledger
        item {
            SettingsGroupHeader("Preferences & Ledger")
            LedgerCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingsHubRow(
                        icon = MoharIcons.Palette,
                        title = "Appearance & Calendar",
                        subtitle = appearanceSummary,
                        onClick = onOpenAppearance
                    )
                    HorizontalDivider(color = MoharTheme.colors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsHubRow(
                        icon = MoharIcons.Category,
                        title = "Categories",
                        subtitle = "${uiState.categories.size} categories configured",
                        onClick = onOpenCategories
                    )
                    HorizontalDivider(color = MoharTheme.colors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsHubRow(
                        icon = MoharIcons.EventRepeat,
                        title = "Recurring Bills",
                        subtitle = if (uiState.recurringBills.isEmpty()) "Rent, NEA, ISP, SIP reminders" else "${uiState.recurringBills.size} monthly bills",
                        onClick = onOpenRecurringBills
                    )
                    HorizontalDivider(color = MoharTheme.colors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsHubRow(
                        icon = MoharIcons.FolderOpen,
                        title = "Backup & Folder Sync",
                        subtitle = backupSummary,
                        onClick = onOpenStorageSync
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MoharTheme.colors.textSecondary,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsHubRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentStatus: Boolean = false,
    onClick: () -> Unit
) {
    val haptics = rememberMoharHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tactilePressScale(interactionSource, pressedScale = 0.985f)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current
            ) {
                haptics.tap()
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MoharTheme.colors.elevatedSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MoharTheme.colors.brass,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (accentStatus) MoharTheme.colors.income else MoharTheme.colors.textSecondary
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MoharTheme.colors.textSecondary
        )
    }
}

internal fun isNotificationListenerEnabled(context: Context): Boolean {
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        ?: return false
    val expected = ComponentName(context, MoharNotificationListenerService::class.java).flattenToString()
    return flat.split(':').any { it.equals(expected, ignoreCase = true) || it.contains(context.packageName) }
}
