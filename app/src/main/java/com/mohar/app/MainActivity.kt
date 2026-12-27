package com.mohar.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import com.mohar.app.ui.components.MoharIcons
import com.mohar.app.ui.components.rememberMoharHaptics
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mohar.app.ui.MoharViewModel
import com.mohar.app.ui.screens.AccountsScreen
import com.mohar.app.ui.screens.AddEditTransactionScreen
import com.mohar.app.ui.screens.AppearanceSettingsScreen
import com.mohar.app.ui.screens.BillScannerScreen
import com.mohar.app.ui.screens.BudgetsScreen
import com.mohar.app.ui.screens.CaptureSettingsScreen
import com.mohar.app.ui.screens.CustomCategoriesScreen
import com.mohar.app.ui.screens.HomeScreen
import com.mohar.app.ui.screens.ParserTestBenchScreen
import com.mohar.app.ui.screens.RecurringBillsScreen
import com.mohar.app.ui.screens.SettingsScreen
import com.mohar.app.ui.screens.StatementImportScreen
import com.mohar.app.ui.screens.StorageSettingsScreen
import com.mohar.app.ui.theme.MoharTheme

private object Routes {
    const val HOME = "home"
    const val BUDGETS = "budgets"
    const val ACCOUNTS = "accounts"
    const val SETTINGS = "settings"
    const val ADD_ENTRY = "entry"
    const val ADD_CASH = "entry_cash"
    const val EDIT_ENTRY = "entry/{txId}"
    const val SCANNER = "scanner"
    const val CATEGORIES = "categories"
    const val RECURRING_BILLS = "recurring_bills"
    const val PARSER_TEST = "parser_test"
    const val SETTINGS_CAPTURE = "settings_capture"
    const val SETTINGS_STATEMENT = "settings_statement"
    const val SETTINGS_APPEARANCE = "settings_appearance"
    const val SETTINGS_STORAGE = "settings_storage"
}

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_LAUNCH_DESTINATION = "mohar_launch_destination"
        const val DEST_ADD_CASH = "add_cash"
        const val DEST_ADD_ENTRY = "add_entry"
        const val DEST_SCAN_BILL = "scan_bill"
    }

    private val viewModel: MoharViewModel by viewModels {
        val container = (application as MoharApplication).container
        MoharViewModel.Factory(container.repository, container.receiptScanner)
    }

    private val pendingLaunchDestination = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        val container = (application as MoharApplication).container

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val pendingOcrDraft by viewModel.pendingOcrDraft.collectAsStateWithLifecycle()
            val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
            val launchDest by pendingLaunchDestination.collectAsStateWithLifecycle()

            MoharTheme(themePreference = uiState.preferences.themePreference) {
                MoharAppRoot(
                    viewModel = viewModel,
                    uiState = uiState,
                    pendingOcrDraft = pendingOcrDraft,
                    snackbarMessage = snackbarMessage,
                    launchDestination = launchDest,
                    onConsumeLaunchDestination = { pendingLaunchDestination.value = null },
                    receiptScanner = container.receiptScanner
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val dest = intent.getStringExtra(EXTRA_LAUNCH_DESTINATION)
        if (!dest.isNullOrBlank()) {
            pendingLaunchDestination.value = dest
            intent.removeExtra(EXTRA_LAUNCH_DESTINATION)
            return
        }
        if (intent.action != Intent.ACTION_SEND) return
        if (intent.type?.startsWith("image/") != true) return
        val imageUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        if (imageUri != null) {
            viewModel.scanImageUri(imageUri)
        }
    }
}

@Composable
private fun MoharAppRoot(
    viewModel: MoharViewModel,
    uiState: com.mohar.app.ui.MoharUiState,
    pendingOcrDraft: com.mohar.app.ui.OcrDraft?,
    snackbarMessage: String?,
    launchDestination: String?,
    onConsumeLaunchDestination: () -> Unit,
    receiptScanner: com.mohar.app.data.ocr.MlKitReceiptScanner
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = rememberMoharHaptics()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    var fabExpanded by remember { mutableStateOf(false) }
    var selectedAccountFilterId by remember { mutableStateOf<String?>(null) }

    val tabs = remember {
        listOf(
            BottomTab(Routes.HOME, "Home", Icons.Default.Home),
            BottomTab(Routes.BUDGETS, "Budgets", MoharIcons.PieChart),
            BottomTab(Routes.ACCOUNTS, "Accounts", MoharIcons.AccountBalanceWallet),
            BottomTab(Routes.SETTINGS, "Settings", Icons.Default.Settings)
        )
    }
    val showMainChrome = currentRoute in tabs.map { it.route }

    LaunchedEffect(snackbarMessage) {
        if (snackbarMessage != null) {
            snackbarHostState.showSnackbar(snackbarMessage)
            viewModel.consumeSnackbar()
        }
    }

    // Automatically navigate to pre-filled Add Entry screen when Share Intent / Scanner produces an OCR draft
    LaunchedEffect(pendingOcrDraft) {
        if (pendingOcrDraft != null && currentRoute != Routes.ADD_ENTRY) {
            navController.navigate(Routes.ADD_ENTRY)
        }
    }

    // Handle deep launch from Home Screen Widget or Quick Settings Tile
    LaunchedEffect(launchDestination) {
        when (launchDestination) {
            MainActivity.DEST_ADD_CASH -> {
                navController.navigate(Routes.ADD_CASH)
                onConsumeLaunchDestination()
            }
            MainActivity.DEST_ADD_ENTRY -> {
                navController.navigate(Routes.ADD_ENTRY)
                onConsumeLaunchDestination()
            }
            MainActivity.DEST_SCAN_BILL -> {
                navController.navigate(Routes.SCANNER)
                onConsumeLaunchDestination()
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showMainChrome) {
                NavigationBar(
                    containerColor = MoharTheme.colors.cardSurface,
                    tonalElevation = 0.dp
                ) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                haptics.tap()
                                fabExpanded = false
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (showMainChrome) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimatedVisibility(visible = fabExpanded) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ExtendedFloatingActionButton(
                                onClick = {
                                    haptics.keypad()
                                    fabExpanded = false
                                    navController.navigate(Routes.SCANNER)
                                },
                                containerColor = MoharTheme.colors.cardSurface,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ) {
                                Icon(MoharIcons.DocumentScanner, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Scan Bill / Receipt")
                            }
                            ExtendedFloatingActionButton(
                                onClick = {
                                    haptics.keypad()
                                    fabExpanded = false
                                    navController.navigate(Routes.ADD_ENTRY)
                                },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Manual Entry")
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!fabExpanded) {
                            SmallFloatingActionButton(
                                onClick = {
                                    haptics.keypad()
                                    navController.navigate(Routes.SCANNER)
                                },
                                containerColor = MoharTheme.colors.cardSurface,
                                contentColor = MaterialTheme.colorScheme.primary
                            ) {
                                Icon(MoharIcons.DocumentScanner, contentDescription = "Scan bill")
                            }
                        }
                        FloatingActionButton(
                            onClick = {
                                haptics.keypad()
                                fabExpanded = !fabExpanded
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Icon(
                                imageVector = if (fabExpanded) Icons.Default.Close else Icons.Default.Add,
                                contentDescription = if (fabExpanded) "Close actions" else "Add entry"
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = if (showMainChrome) Modifier.padding(innerPadding) else Modifier
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    uiState = uiState,
                    selectedAccountFilterId = selectedAccountFilterId,
                    onSelectAccountFilter = { selectedAccountFilterId = it },
                    onPreviousPeriod = viewModel::previousPeriod,
                    onNextPeriod = viewModel::nextPeriod,
                    onToggleCalendarMode = viewModel::toggleCalendarMode,
                    onApprovePending = { tx, categoryId ->
                        viewModel.approvePending(tx, categoryId = categoryId ?: tx.categoryId)
                    },
                    onApproveAllPending = viewModel::approveAllPending,
                    onDismissPending = viewModel::dismissPending,
                    onEditTransaction = { id -> navController.navigate("entry/$id") },
                    onOpenStatementImport = { navController.navigate(Routes.SETTINGS_STATEMENT) },
                    onAlignBalanceDrift = { alert ->
                        viewModel.alignAccountToClosingBalance(
                            alert.accountId,
                            alert.accountName,
                            alert.reportedBalancePaisa
                        )
                    },
                    onDismissBalanceDrift = viewModel::dismissBalanceDrift
                )
            }

            composable(Routes.BUDGETS) {
                BudgetsScreen(
                    uiState = uiState,
                    onPreviousPeriod = viewModel::previousPeriod,
                    onNextPeriod = viewModel::nextPeriod,
                    onToggleCalendarMode = viewModel::toggleCalendarMode,
                    onSaveBudget = viewModel::saveBudget,
                    onDeleteBudget = viewModel::deleteBudget,
                    onOpenSapatiTab = {
                        navController.navigate(Routes.ACCOUNTS) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }

            composable(Routes.ACCOUNTS) {
                AccountsScreen(
                    uiState = uiState,
                    onViewAccountLedger = { accountId ->
                        selectedAccountFilterId = accountId
                        navController.navigate(Routes.HOME) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onSaveAccount = viewModel::saveAccount,
                    onReconcileAccount = viewModel::reconcileAccount,
                    onOpenStatementImport = { navController.navigate(Routes.SETTINGS_STATEMENT) },
                    onSaveSapati = viewModel::saveSapati,
                    onRecordRepayment = viewModel::recordSapatiRepayment,
                    onDeleteSapati = viewModel::deleteSapati
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    uiState = uiState,
                    onOpenCaptureSettings = { navController.navigate(Routes.SETTINGS_CAPTURE) },
                    onOpenStatementImport = { navController.navigate(Routes.SETTINGS_STATEMENT) },
                    onOpenAppearance = { navController.navigate(Routes.SETTINGS_APPEARANCE) },
                    onOpenCategories = { navController.navigate(Routes.CATEGORIES) },
                    onOpenRecurringBills = { navController.navigate(Routes.RECURRING_BILLS) },
                    onOpenStorageSync = { navController.navigate(Routes.SETTINGS_STORAGE) },
                    onOpenParserTestBench = { navController.navigate(Routes.PARSER_TEST) }
                )
            }

            composable(Routes.SETTINGS_CAPTURE) {
                CaptureSettingsScreen(
                    uiState = uiState,
                    onSetSmsCapture = viewModel::setSmsCaptureEnabled,
                    onSetAutoApprove = viewModel::setAutoApproveKnownMerchants,
                    onSetWeeklyCheckIn = viewModel::setWeeklyCheckInEnabled,
                    onScanSmsInbox = viewModel::scanSmsInbox,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.SETTINGS_STATEMENT) {
                val stmtPreview by viewModel.statementPreview.collectAsStateWithLifecycle()
                val isParsing by viewModel.isParsingStatement.collectAsStateWithLifecycle()
                val watchFiles by viewModel.watchFolderFiles.collectAsStateWithLifecycle()
                StatementImportScreen(
                    uiState = uiState,
                    preview = stmtPreview,
                    isParsing = isParsing,
                    watchFolderFiles = watchFiles,
                    onSelectStatementFolder = viewModel::setStatementFolderUri,
                    onRefreshWatchFolder = { viewModel.refreshWatchFolderStatements() },
                    onPreviewStatement = viewModel::previewBankStatement,
                    onCommitImport = { rows, accId ->
                        viewModel.commitStatementImport(rows, accId) {
                            navController.popBackStack()
                        }
                    },
                    onAlignClosingBalance = viewModel::alignAccountToClosingBalance,
                    onClearPreview = viewModel::clearStatementPreview,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.SETTINGS_APPEARANCE) {
                AppearanceSettingsScreen(
                    uiState = uiState,
                    onSetCalendarMode = viewModel::setCalendarMode,
                    onSetTheme = viewModel::setThemePreference,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.SETTINGS_STORAGE) {
                StorageSettingsScreen(
                    uiState = uiState,
                    onSelectSyncFolder = viewModel::setSyncFolderUri,
                    onSetAutoSync = viewModel::setAutoSyncEnabled,
                    onExportNow = viewModel::exportNow,
                    onImportFromFile = viewModel::importFromUri,
                    onImportFromSyncFolder = viewModel::importFromSyncFolder,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.ADD_ENTRY) {
                val draft = remember { viewModel.consumeOcrDraft() }
                AddEditTransactionScreen(
                    uiState = uiState,
                    editingTransactionId = null,
                    ocrDraft = draft,
                    preferCashAccount = false,
                    loadTransaction = viewModel::getTransactionById,
                    lookupMerchantCategory = viewModel::lookupCategoryForMerchant,
                    onSave = { tx ->
                        viewModel.saveTransaction(tx) { navController.popBackStack() }
                    },
                    onDelete = viewModel::deleteTransaction,
                    onOpenScanner = { navController.navigate(Routes.SCANNER) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.ADD_CASH) {
                AddEditTransactionScreen(
                    uiState = uiState,
                    editingTransactionId = null,
                    ocrDraft = null,
                    preferCashAccount = true,
                    loadTransaction = viewModel::getTransactionById,
                    lookupMerchantCategory = viewModel::lookupCategoryForMerchant,
                    onSave = { tx ->
                        viewModel.saveTransaction(tx) { navController.popBackStack() }
                    },
                    onDelete = viewModel::deleteTransaction,
                    onOpenScanner = { navController.navigate(Routes.SCANNER) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.EDIT_ENTRY,
                arguments = listOf(navArgument("txId") { type = NavType.StringType })
            ) { entry ->
                val txId = entry.arguments?.getString("txId")
                AddEditTransactionScreen(
                    uiState = uiState,
                    editingTransactionId = txId,
                    ocrDraft = null,
                    loadTransaction = viewModel::getTransactionById,
                    lookupMerchantCategory = viewModel::lookupCategoryForMerchant,
                    onSave = { tx ->
                        viewModel.saveTransaction(tx) { navController.popBackStack() }
                    },
                    onDelete = viewModel::deleteTransaction,
                    onOpenScanner = { navController.navigate(Routes.SCANNER) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.SCANNER) {
                BillScannerScreen(
                    receiptScanner = receiptScanner,
                    onUseDraft = { draft ->
                        viewModel.setOcrDraft(draft)
                        navController.navigate(Routes.ADD_ENTRY) {
                            popUpTo(Routes.SCANNER) { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.CATEGORIES) {
                CustomCategoriesScreen(
                    uiState = uiState,
                    onAddCategory = viewModel::saveCategory,
                    onDeleteCategory = viewModel::deleteCategory,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.RECURRING_BILLS) {
                RecurringBillsScreen(
                    uiState = uiState,
                    onSaveBill = viewModel::saveRecurringBill,
                    onDeleteBill = viewModel::deleteRecurringBill,
                    onMarkPaid = viewModel::markBillPaid,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.PARSER_TEST) {
                ParserTestBenchScreen(
                    uiState = uiState,
                    onSaveCustomRule = viewModel::saveCustomParserRule,
                    onDeleteCustomRule = viewModel::deleteCustomParserRule,
                    onSendSampleToInbox = viewModel::testIngestSampleToInbox,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
