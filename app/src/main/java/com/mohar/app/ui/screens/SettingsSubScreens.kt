package com.mohar.app.ui.screens

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import com.mohar.app.ui.components.MoharIcons
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mohar.app.data.db.AccountType
import com.mohar.app.data.db.DefaultSeedData
import com.mohar.app.data.db.TransactionType
import com.mohar.app.data.export.StatementImportPreview
import com.mohar.app.data.export.StatementRow
import com.mohar.app.data.export.WatchFolderStatementFile
import com.mohar.app.ui.MoharUiState
import com.mohar.app.ui.components.LedgerCard
import com.mohar.app.ui.components.TabularAmountText
import com.mohar.app.ui.components.rememberMoharHaptics
import com.mohar.app.ui.theme.MoharTheme
import com.mohar.app.ui.theme.ThemePreference
import com.mohar.app.util.CurrencyFormatter
import com.mohar.app.util.bsdate.BsDateConverter
import com.mohar.app.util.bsdate.CalendarMode
import com.mohar.app.util.bsdate.SmsImportScope
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaptureSettingsScreen(
    uiState: MoharUiState,
    onSetSmsCapture: (Boolean) -> Unit,
    onSetAutoApprove: (Boolean) -> Unit,
    onSetWeeklyCheckIn: (Context, Boolean) -> Unit,
    onScanSmsInbox: (CalendarMode, SmsImportScope) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberMoharHaptics()
    var tick by remember { mutableIntStateOf(0) }
    var importCalendarMode by remember(uiState.preferences.calendarMode) {
        mutableStateOf(uiState.preferences.calendarMode)
    }
    var importScope by remember { mutableStateOf(SmsImportScope.START_OF_MONTH) }

    val smsGranted = remember(tick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
    }
    val notifAccessGranted = remember(tick) { isNotificationListenerEnabled(context) }
    val batteryUnrestricted = remember(tick) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }
    val isXiaomiDevice = remember {
        val m = Build.MANUFACTURER.lowercase(Locale.ENGLISH)
        m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")
    }

    val smsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { tick++ }

    val importStartPreview = remember(importCalendarMode, importScope) {
        BsDateConverter.describeImportStart(importCalendarMode, importScope)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Auto-Capture & SMS") },
                navigationIcon = {
                    IconButton(onClick = { haptics.tap(); onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Background Capture Health Check (HyperOS / MIUI / Battery Optimization)
            item {
                val healthy = batteryUnrestricted && (notifAccessGranted || smsGranted)
                LedgerCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = if (healthy) MoharTheme.colors.incomeContainer else MoharTheme.colors.transferContainer,
                    borderColor = if (healthy) MoharTheme.colors.income.copy(alpha = 0.4f) else MoharTheme.colors.brass.copy(alpha = 0.55f)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (healthy) Icons.Default.CheckCircle else Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = if (healthy) MoharTheme.colors.income else MoharTheme.colors.brass,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (healthy) "Background Capture Healthy" else "Background Capture Restricted",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            IconButton(onClick = { haptics.tap(); tick++ }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh status", modifier = Modifier.size(18.dp))
                            }
                        }
                        Text(
                            text = if (batteryUnrestricted) {
                                "Battery saver is unrestricted. Background notification and SMS listeners stay alive."
                            } else if (isXiaomiDevice) {
                                "HyperOS / MIUI may pause background SMS & notification capture. Set Battery to Unrestricted and enable Autostart."
                            } else {
                                "Android battery optimization may delay or pause background notification capture. Set Battery to Unrestricted."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MoharTheme.colors.textSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    haptics.tap()
                                    openBatterySettings(context)
                                    tick++
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(MoharIcons.BatteryChargingFull, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (batteryUnrestricted) "Battery OK" else "Unrestrict Battery")
                            }
                            if (isXiaomiDevice) {
                                OutlinedButton(
                                    onClick = { haptics.tap(); openXiaomiAutostartSettings(context) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text("Autostart")
                                }
                            }
                        }
                    }
                }
            }

            item {
                LedgerCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Icon(MoharIcons.NotificationsActive, null, tint = MoharTheme.colors.brass)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text("Notification Access", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (notifAccessGranted) "Enabled" else "Read bank & wallet app notifications",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (notifAccessGranted) MoharTheme.colors.income else MoharTheme.colors.textSecondary
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    haptics.tap()
                                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                    tick++
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(if (notifAccessGranted) "Manage" else "Enable")
                            }
                        }

                        HorizontalDivider(color = MoharTheme.colors.divider)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Icon(MoharIcons.Sms, null, tint = MoharTheme.colors.brass)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text("SMS Auto-Capture", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (smsGranted) "Listening for bank & wallet SMS" else "Optional — grant to parse SMS alerts",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (smsGranted) MoharTheme.colors.income else MoharTheme.colors.textSecondary
                                    )
                                }
                            }
                            if (!smsGranted) {
                                OutlinedButton(
                                    onClick = {
                                        haptics.tap()
                                        smsPermLauncher.launch(
                                            arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)
                                        )
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("Grant")
                                }
                            } else {
                                Switch(
                                    checked = uiState.preferences.smsCaptureEnabled,
                                    onCheckedChange = {
                                        haptics.tap()
                                        onSetSmsCapture(it)
                                    }
                                )
                            }
                        }

                        HorizontalDivider(color = MoharTheme.colors.divider)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-approve known merchants", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Skip review queue when merchant category is already learned.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MoharTheme.colors.textSecondary
                                )
                            }
                            Switch(
                                checked = uiState.preferences.autoApproveKnownMerchants,
                                onCheckedChange = {
                                    haptics.tap()
                                    onSetAutoApprove(it)
                                }
                            )
                        }

                        HorizontalDivider(color = MoharTheme.colors.divider)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Weekly Check-in Reminder", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Once-a-week nudge to drop your bank statement or reconcile cash.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MoharTheme.colors.textSecondary
                                )
                            }
                            Switch(
                                checked = uiState.preferences.weeklyCheckInEnabled,
                                onCheckedChange = {
                                    haptics.tap()
                                    onSetWeeklyCheckIn(context, it)
                                }
                            )
                        }
                    }
                }
            }

            if (smsGranted) {
                item {
                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Import Past SMS from Inbox", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = importCalendarMode == CalendarMode.BS,
                                    onClick = { haptics.tap(); importCalendarMode = CalendarMode.BS },
                                    label = { Text("BS") }
                                )
                                FilterChip(
                                    selected = importCalendarMode == CalendarMode.AD,
                                    onClick = { haptics.tap(); importCalendarMode = CalendarMode.AD },
                                    label = { Text("AD") }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = importScope == SmsImportScope.START_OF_MONTH,
                                    onClick = { haptics.tap(); importScope = SmsImportScope.START_OF_MONTH },
                                    label = { Text("Start of Month") }
                                )
                                FilterChip(
                                    selected = importScope == SmsImportScope.START_OF_YEAR,
                                    onClick = { haptics.tap(); importScope = SmsImportScope.START_OF_YEAR },
                                    label = { Text("Start of Year") }
                                )
                            }
                            Text(
                                text = "Range: $importStartPreview → Today",
                                style = MaterialTheme.typography.bodySmall,
                                color = MoharTheme.colors.textSecondary
                            )
                            Button(
                                onClick = {
                                    haptics.confirm()
                                    onScanSmsInbox(importCalendarMode, importScope)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Import SMS")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatementImportScreen(
    uiState: MoharUiState,
    preview: StatementImportPreview?,
    isParsing: Boolean,
    watchFolderFiles: List<WatchFolderStatementFile>,
    onSelectStatementFolder: (String) -> Unit,
    onRefreshWatchFolder: () -> Unit,
    onPreviewStatement: (Uri, String, String) -> Unit,
    onCommitImport: (List<StatementRow>, String) -> Unit,
    onAlignClosingBalance: (accountId: String, accountName: String, closingBalancePaisa: Long) -> Unit,
    onClearPreview: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberMoharHaptics()
    val bankOrWalletAccounts = remember(uiState.accountsWithBalance) {
        uiState.accountsWithBalance
            .sortedByDescending { it.account.type == AccountType.BANK }
    }
    var selectedAccountId by remember(bankOrWalletAccounts) {
        mutableStateOf(bankOrWalletAccounts.firstOrNull()?.account?.id ?: DefaultSeedData.ACCOUNT_BANK_ID)
    }
    val selectedAccountItem = bankOrWalletAccounts.firstOrNull { it.account.id == selectedAccountId }

    LaunchedEffect(uiState.preferences.statementFolderUri) {
        onRefreshWatchFolder()
    }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onPreviewStatement(uri, uri.lastPathSegment.orEmpty(), selectedAccountId)
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            onSelectStatementFolder(uri.toString())
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Import Bank Statement") },
                navigationIcon = {
                    IconButton(onClick = {
                        haptics.tap()
                        onClearPreview()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                LedgerCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Catch Missed Bank SMS",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Download a CSV or PDF statement from Global Smart Plus, EBL Touch, nBank, or eSewa. Already-logged SMS entries are automatically skipped so only missed transactions are added.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MoharTheme.colors.textSecondary
                        )

                        Text(
                            text = "Target Account",
                            style = MaterialTheme.typography.labelLarge,
                            color = MoharTheme.colors.textSecondary
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            bankOrWalletAccounts.forEach { accItem ->
                                val acc = accItem.account
                                FilterChip(
                                    selected = selectedAccountId == acc.id,
                                    onClick = {
                                        haptics.tap()
                                        selectedAccountId = acc.id
                                        onClearPreview()
                                    },
                                    label = { Text(acc.name) }
                                )
                            }
                        }

                        Button(
                            onClick = {
                                haptics.tap()
                                filePicker.launch(
                                    arrayOf("application/pdf", "text/csv", "text/comma-separated-values", "text/*", "*/*")
                                )
                            },
                            enabled = !isParsing,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(MoharIcons.Description, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isParsing) "Reading statement..." else "Select Statement (CSV or PDF)")
                        }

                        if (isParsing) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Scanning statement rows...", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            // Statement Watch Folder (1-tap access to newly downloaded bank PDFs/CSVs)
            item {
                LedgerCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Statement Watch Folder", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = uiState.preferences.statementFolderUri?.let {
                                        Uri.decode(it).substringAfterLast(':').ifBlank { "Folder linked" }
                                    } ?: "Link your Downloads folder for 1-tap imports",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MoharTheme.colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!uiState.preferences.statementFolderUri.isNullOrBlank()) {
                                    IconButton(onClick = { haptics.tap(); onRefreshWatchFolder() }, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Default.Refresh, contentDescription = "Refresh folder", modifier = Modifier.size(18.dp))
                                    }
                                }
                                OutlinedButton(
                                    onClick = { haptics.tap(); folderPicker.launch(null) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Icon(MoharIcons.FolderOpen, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (uiState.preferences.statementFolderUri.isNullOrBlank()) "Link" else "Change")
                                }
                            }
                        }

                        if (watchFolderFiles.isNotEmpty()) {
                            HorizontalDivider(color = MoharTheme.colors.divider)
                            watchFolderFiles.take(5).forEach { file ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !isParsing) {
                                            haptics.tap()
                                            onPreviewStatement(Uri.parse(file.uriString), file.name, selectedAccountId)
                                        }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = MoharIcons.Description,
                                        contentDescription = null,
                                        tint = MoharTheme.colors.brass,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (file.lastModified > 0L) {
                                            Text(
                                                text = BsDateConverter.formatDate(file.lastModified, uiState.preferences.calendarMode),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MoharTheme.colors.textSecondary
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Scan →",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Preview card + Closing Balance Verification
            if (preview != null) {
                item {
                    val netNewDelta = preview.newRows.sumOf { r ->
                        if (r.type == TransactionType.INCOME) r.amountPaisa else -r.amountPaisa
                    }
                    val currentAccBal = selectedAccountItem?.balancePaisa ?: 0L
                    val projectedBal = currentAccBal + netNewDelta

                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Preview · ${preview.newRows.size} Missed Transactions Found",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (preview.newRows.isNotEmpty()) MoharTheme.colors.income else MoharTheme.colors.textSecondary
                            )
                            Text(
                                text = "${preview.totalParsed} total rows parsed · ${preview.duplicateCount} already logged (skipped)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MoharTheme.colors.textSecondary
                            )

                            if (preview.closingBalancePaisa != null) {
                                HorizontalDivider(color = MoharTheme.colors.divider)
                                val closingBal = preview.closingBalancePaisa
                                val diffAfterImport = closingBal - projectedBal
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Statement Closing Balance", style = MaterialTheme.typography.bodySmall, color = MoharTheme.colors.textSecondary)
                                    TabularAmountText(paisa = closingBal, style = MaterialTheme.typography.titleSmall, color = MoharTheme.colors.brass)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Ledger Balance (${selectedAccountItem?.account?.name ?: "Account"})", style = MaterialTheme.typography.bodySmall, color = MoharTheme.colors.textSecondary)
                                    TabularAmountText(paisa = currentAccBal, style = MaterialTheme.typography.bodySmall)
                                }
                                if (kotlin.math.abs(diffAfterImport) >= 1L && selectedAccountItem != null) {
                                    Text(
                                        text = if (preview.newRows.isEmpty()) {
                                            "Opening balance offset: ${CurrencyFormatter.formatPaisa(diffAfterImport, showSign = true)}"
                                        } else {
                                            "After approving these ${preview.newRows.size} items, opening balance offset will be ${CurrencyFormatter.formatPaisa(diffAfterImport, showSign = true)}."
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MoharTheme.colors.textSecondary
                                    )
                                    if (preview.newRows.isEmpty()) {
                                        OutlinedButton(
                                            onClick = {
                                                haptics.confirm()
                                                onAlignClosingBalance(
                                                    selectedAccountItem.account.id,
                                                    selectedAccountItem.account.name,
                                                    closingBal
                                                )
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Align Opening Balance to ${CurrencyFormatter.formatPaisa(closingBal)}")
                                        }
                                    }
                                }
                            }

                            if (preview.newRows.isNotEmpty()) {
                                Button(
                                    onClick = {
                                        haptics.confirm()
                                        onCommitImport(preview.newRows, selectedAccountId)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Import ${preview.newRows.size} Missed Transactions")
                                }
                            }
                        }
                    }
                }

                items(preview.newRows.take(25)) { row ->
                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.description,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(BsDateConverter.formatDate(row.dateEpochMillis, uiState.preferences.calendarMode))
                                        if (row.remarks.isNotBlank()) append(" · ${row.remarks}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MoharTheme.colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            TabularAmountText(
                                paisa = if (row.type == TransactionType.EXPENSE) -row.amountPaisa else row.amountPaisa,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (row.type == TransactionType.EXPENSE) MoharTheme.colors.expense else MoharTheme.colors.income,
                                showSign = row.type == TransactionType.INCOME
                            )
                        }
                    }
                }
            }

            item {
                LedgerCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Other Ways to Log Missed SMS", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "1. Share Receipt: Right after paying in Global Smart Plus, tap Share → Mohar to auto-fill amount, merchant & remarks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MoharTheme.colors.textSecondary
                        )
                        Text(
                            text = "2. Reconcile Account: In the Accounts tab, tap Reconcile on any bank card to match your real bank app balance.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MoharTheme.colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

private fun openBatterySettings(context: Context) {
    val intents = listOf(
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
    )
    for (intent in intents) {
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
}

private fun openXiaomiAutostartSettings(context: Context) {
    val candidates = listOf(
        Intent().setComponent(
            ComponentName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity"
            )
        ),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
    )
    for (intent in candidates) {
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSettingsScreen(
    uiState: MoharUiState,
    onSetCalendarMode: (CalendarMode) -> Unit,
    onSetTheme: (ThemePreference) -> Unit,
    onBack: () -> Unit
) {
    val haptics = rememberMoharHaptics()
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Appearance & Calendar") },
                navigationIcon = {
                    IconButton(onClick = { haptics.tap(); onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            LedgerCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Default Calendar", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = uiState.preferences.calendarMode == CalendarMode.BS,
                            onClick = { haptics.tap(); onSetCalendarMode(CalendarMode.BS) },
                            label = { Text("Bikram Sambat (BS)") }
                        )
                        FilterChip(
                            selected = uiState.preferences.calendarMode == CalendarMode.AD,
                            onClick = { haptics.tap(); onSetCalendarMode(CalendarMode.AD) },
                            label = { Text("Gregorian (AD)") }
                        )
                    }

                    HorizontalDivider(color = MoharTheme.colors.divider)

                    Text("Theme", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemePreference.entries.forEach { pref ->
                            FilterChip(
                                selected = uiState.preferences.themePreference == pref,
                                onClick = { haptics.tap(); onSetTheme(pref) },
                                label = {
                                    Text(
                                        when (pref) {
                                            ThemePreference.SYSTEM -> "System"
                                            ThemePreference.LIGHT -> "Lokta Light"
                                            ThemePreference.DARK -> "Patan Dark"
                                        }
                                    )
                                }
                            )
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        HorizontalDivider(color = MoharTheme.colors.divider)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Budget & Bill Alerts", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Warnings at 80% / 100% budget & due bills.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MoharTheme.colors.textSecondary
                                )
                            }
                            OutlinedButton(
                                onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text("Allow")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageSettingsScreen(
    uiState: MoharUiState,
    onSelectSyncFolder: (String) -> Unit,
    onSetAutoSync: (Boolean) -> Unit,
    onExportNow: () -> Unit,
    onImportFromFile: (Uri, String) -> Unit,
    onImportFromSyncFolder: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberMoharHaptics()
    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            onSelectSyncFolder(uri.toString())
        }
    }
    val importFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportFromFile(uri, uri.lastPathSegment.orEmpty())
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Backup & Folder Sync") },
                navigationIcon = {
                    IconButton(onClick = { haptics.tap(); onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            LedgerCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sync Folder", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = uiState.preferences.syncFolderUri?.let {
                                    Uri.decode(it).substringAfterLast(':').ifBlank { "Folder linked" }
                                } ?: "No folder selected",
                                style = MaterialTheme.typography.bodySmall,
                                color = MoharTheme.colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { haptics.tap(); folderPickerLauncher.launch(null) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(MoharIcons.FolderOpen, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Choose")
                        }
                    }

                    HorizontalDivider(color = MoharTheme.colors.divider)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Sync to Folder", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Updates CSV (UTF-8 BOM) & JSONL on every change.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MoharTheme.colors.textSecondary
                            )
                        }
                        Switch(
                            checked = uiState.preferences.autoSyncEnabled,
                            onCheckedChange = {
                                haptics.tap()
                                onSetAutoSync(it)
                            },
                            enabled = !uiState.preferences.syncFolderUri.isNullOrBlank()
                        )
                    }

                    if (uiState.preferences.lastSyncTimestamp > 0L) {
                        Text(
                            text = "Last synced: ${BsDateConverter.formatDate(uiState.preferences.lastSyncTimestamp, uiState.preferences.calendarMode)} · ${BsDateConverter.formatTime12(uiState.preferences.lastSyncTimestamp)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MoharTheme.colors.income
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                haptics.confirm()
                                onExportNow()
                            },
                            modifier = Modifier.weight(1f),
                            enabled = !uiState.preferences.syncFolderUri.isNullOrBlank()
                        ) {
                            Icon(MoharIcons.Upload, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export")
                        }
                        OutlinedButton(
                            onClick = {
                                haptics.tap()
                                importFileLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(MoharIcons.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import File")
                        }
                    }

                    if (!uiState.preferences.syncFolderUri.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = {
                                haptics.confirm()
                                onImportFromSyncFolder()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Import from Sync Folder")
                        }
                    }
                }
            }
        }
    }
}
