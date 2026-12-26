package com.mohar.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mohar.app.ui.theme.ThemePreference
import com.mohar.app.util.bsdate.CalendarMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.moharDataStore: DataStore<Preferences> by preferencesDataStore(name = "mohar_prefs")

data class UserPreferences(
    val calendarMode: CalendarMode = CalendarMode.BS,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val autoApproveKnownMerchants: Boolean = false,
    val syncFolderUri: String? = null,
    val autoSyncEnabled: Boolean = false,
    val lastSyncTimestamp: Long = 0L,
    val smsCaptureEnabled: Boolean = true,
    val statementFolderUri: String? = null,
    val weeklyCheckInEnabled: Boolean = false
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val CALENDAR_MODE = stringPreferencesKey("calendar_mode")
        val THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        val AUTO_APPROVE_KNOWN = booleanPreferencesKey("auto_approve_known_merchants")
        val SYNC_FOLDER_URI = stringPreferencesKey("sync_folder_uri")
        val AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_enabled")
        val LAST_SYNC_TS = longPreferencesKey("last_sync_timestamp")
        val SMS_CAPTURE_ENABLED = booleanPreferencesKey("sms_capture_enabled")
        val STATEMENT_FOLDER_URI = stringPreferencesKey("statement_folder_uri")
        val WEEKLY_CHECKIN_ENABLED = booleanPreferencesKey("weekly_checkin_enabled")
    }

    val preferencesFlow: Flow<UserPreferences> = context.moharDataStore.data.map { prefs ->
        UserPreferences(
            calendarMode = runCatching {
                CalendarMode.valueOf(prefs[Keys.CALENDAR_MODE] ?: CalendarMode.BS.name)
            }.getOrDefault(CalendarMode.BS),
            themePreference = runCatching {
                ThemePreference.valueOf(prefs[Keys.THEME_PREFERENCE] ?: ThemePreference.SYSTEM.name)
            }.getOrDefault(ThemePreference.SYSTEM),
            autoApproveKnownMerchants = prefs[Keys.AUTO_APPROVE_KNOWN] ?: false,
            syncFolderUri = prefs[Keys.SYNC_FOLDER_URI],
            autoSyncEnabled = prefs[Keys.AUTO_SYNC_ENABLED] ?: false,
            lastSyncTimestamp = prefs[Keys.LAST_SYNC_TS] ?: 0L,
            smsCaptureEnabled = prefs[Keys.SMS_CAPTURE_ENABLED] ?: true,
            statementFolderUri = prefs[Keys.STATEMENT_FOLDER_URI],
            weeklyCheckInEnabled = prefs[Keys.WEEKLY_CHECKIN_ENABLED] ?: false
        )
    }

    suspend fun getSnapshot(): UserPreferences = preferencesFlow.first()

    suspend fun setCalendarMode(mode: CalendarMode) {
        context.moharDataStore.edit { it[Keys.CALENDAR_MODE] = mode.name }
    }

    suspend fun setThemePreference(pref: ThemePreference) {
        context.moharDataStore.edit { it[Keys.THEME_PREFERENCE] = pref.name }
    }

    suspend fun setAutoApproveKnownMerchants(enabled: Boolean) {
        context.moharDataStore.edit { it[Keys.AUTO_APPROVE_KNOWN] = enabled }
    }

    suspend fun setSyncFolderUri(uri: String?) {
        context.moharDataStore.edit {
            if (uri == null) it.remove(Keys.SYNC_FOLDER_URI) else it[Keys.SYNC_FOLDER_URI] = uri
        }
    }

    suspend fun setAutoSyncEnabled(enabled: Boolean) {
        context.moharDataStore.edit { it[Keys.AUTO_SYNC_ENABLED] = enabled }
    }

    suspend fun setLastSyncTimestamp(ts: Long) {
        context.moharDataStore.edit { it[Keys.LAST_SYNC_TS] = ts }
    }

    suspend fun setSmsCaptureEnabled(enabled: Boolean) {
        context.moharDataStore.edit { it[Keys.SMS_CAPTURE_ENABLED] = enabled }
    }

    suspend fun setStatementFolderUri(uri: String?) {
        context.moharDataStore.edit {
            if (uri == null) it.remove(Keys.STATEMENT_FOLDER_URI) else it[Keys.STATEMENT_FOLDER_URI] = uri
        }
    }

    suspend fun setWeeklyCheckInEnabled(enabled: Boolean) {
        context.moharDataStore.edit { it[Keys.WEEKLY_CHECKIN_ENABLED] = enabled }
    }
}
