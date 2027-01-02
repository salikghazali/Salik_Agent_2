package com.salik.agent.feature.sms

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.superSmsPrefsDataStore by preferencesDataStore("super_sms_settings")

data class SuperSmsSettings(
    val enabled: Boolean = true,
    val autoParseNewSms: Boolean = true,
    val autoCopyOtp: Boolean = false,
    val autoRemindBills: Boolean = true,
    val autoSaveTravelCalendar: Boolean = true,
    val hideSpamFromMain: Boolean = true,
    val aiSummaryLanguage: String = "Auto"
)

/**
 * Jetpack DataStore persistence backing Synced SMS settings in Settings → Integrations.
 */
class SmsSettingsStore(private val context: Context) {

    private object Keys {
        val ENABLED = booleanPreferencesKey("sms_enabled")
        val AUTO_PARSE_NEW = booleanPreferencesKey("sms_auto_parse_new")
        val AUTO_COPY_OTP = booleanPreferencesKey("sms_auto_copy_otp")
        val AUTO_REMIND_BILLS = booleanPreferencesKey("sms_auto_remind_bills")
        val AUTO_SAVE_TRAVEL = booleanPreferencesKey("sms_auto_save_travel")
        val HIDE_SPAM = booleanPreferencesKey("sms_hide_spam")
        val SUMMARY_LANG = stringPreferencesKey("sms_summary_lang")
    }

    val settingsFlow: Flow<SuperSmsSettings> = context.superSmsPrefsDataStore.data.map { p ->
        SuperSmsSettings(
            enabled = p[Keys.ENABLED] ?: true,
            autoParseNewSms = p[Keys.AUTO_PARSE_NEW] ?: true,
            autoCopyOtp = p[Keys.AUTO_COPY_OTP] ?: false,
            autoRemindBills = p[Keys.AUTO_REMIND_BILLS] ?: true,
            autoSaveTravelCalendar = p[Keys.AUTO_SAVE_TRAVEL] ?: true,
            hideSpamFromMain = p[Keys.HIDE_SPAM] ?: true,
            aiSummaryLanguage = p[Keys.SUMMARY_LANG] ?: "Auto"
        )
    }

    suspend fun current(): SuperSmsSettings = settingsFlow.first()

    suspend fun setEnabled(value: Boolean) = context.superSmsPrefsDataStore.edit { it[Keys.ENABLED] = value }
    suspend fun setAutoParseNewSms(value: Boolean) = context.superSmsPrefsDataStore.edit { it[Keys.AUTO_PARSE_NEW] = value }
    suspend fun setAutoCopyOtp(value: Boolean) = context.superSmsPrefsDataStore.edit { it[Keys.AUTO_COPY_OTP] = value }
    suspend fun setAutoRemindBills(value: Boolean) = context.superSmsPrefsDataStore.edit { it[Keys.AUTO_REMIND_BILLS] = value }
    suspend fun setAutoSaveTravelCalendar(value: Boolean) = context.superSmsPrefsDataStore.edit { it[Keys.AUTO_SAVE_TRAVEL] = value }
    suspend fun setHideSpamFromMain(value: Boolean) = context.superSmsPrefsDataStore.edit { it[Keys.HIDE_SPAM] = value }
    suspend fun setAiSummaryLanguage(value: String) {
        val safe = value.takeIf { it in ALLOWED_LANGUAGES } ?: "Auto"
        context.superSmsPrefsDataStore.edit { it[Keys.SUMMARY_LANG] = safe }
    }

    companion object {
        val ALLOWED_LANGUAGES = listOf("Urdu", "Roman", "English", "Auto")
    }
}
