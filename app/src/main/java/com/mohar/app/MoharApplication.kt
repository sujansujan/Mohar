package com.mohar.app

import android.app.Application
import com.mohar.app.data.db.MoharDatabase
import com.mohar.app.data.export.BankStatementFileReader
import com.mohar.app.data.export.SafFolderSyncManager
import com.mohar.app.data.ocr.MlKitReceiptScanner
import com.mohar.app.data.prefs.UserPreferencesRepository
import com.mohar.app.data.repository.MoharRepository
import com.mohar.app.service.MoharNotificationHelper
import com.mohar.app.service.RecurringBillReminderWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Lazy service container so Application.onCreate() stays sub-millisecond and does not block Frame 1.
 */
class MoharContainer(private val application: Application) {
    val database: MoharDatabase by lazy { MoharDatabase.getInstance(application) }
    val preferences: UserPreferencesRepository by lazy { UserPreferencesRepository(application) }
    val safSyncManager: SafFolderSyncManager by lazy { SafFolderSyncManager(application) }
    val statementReader: BankStatementFileReader by lazy { BankStatementFileReader(application) }
    val receiptScanner: MlKitReceiptScanner by lazy { MlKitReceiptScanner(application) }
    val repository: MoharRepository by lazy {
        MoharRepository(
            context = application,
            db = database,
            preferences = preferences,
            safSyncManager = safSyncManager,
            statementReader = statementReader
        )
    }
}

class MoharApplication : Application() {
    val container: MoharContainer by lazy { MoharContainer(this) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Defer non-UI startup work off the Main Thread so Frame 1 renders immediately
        appScope.launch {
            MoharNotificationHelper.ensureChannels(this@MoharApplication)
            RecurringBillReminderWorker.schedule(this@MoharApplication)
            container.repository.ensureSeeded()
        }
    }
}
