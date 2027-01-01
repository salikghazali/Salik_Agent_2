package com.salik.agent.feature.home

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.salik.agent.data.model.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.homeWidgetDataStore by preferencesDataStore(name = "home_widgets_prefs")

enum class HomeWidgetType(
    val key: String,
    val titleEn: String,
    val titleUr: String,
    val titleHi: String
) {
    MODEL_MONITOR("w_model_monitor", "Model Monitor", "ماڈل مانیٹر", "मॉडल मॉनिटर"),
    PHONE_MONITOR("w_phone_monitor", "Phone Monitor", "فون مانیٹر", "फ़ोन मॉनिटर"),
    AGENT_TEAMS("w_agent_teams", "Agent Teams", "ایجنٹ ٹیمیں", "एजेंट टीमें"),
    RESEARCH_CENTER("w_research", "Research Center", "ریسرچ سینٹر", "रिसर्च सेंटर"),
    AUTOMATION_CENTER("w_automation", "Automation Center", "آٹومیشن سینٹر", "ऑटोमेशन सेंटर"),
    ACTIVITY_LOGS("w_activity_logs", "Activity Logs", "ایکٹیویٹی لاگز", "एक्टिविटी लॉग्स"),
    DIAGNOSTICS("w_diagnostics", "Diagnostics", "ڈائیگناسٹکس", "डायग्नोस्टिक्स"),
    USAGE_METRICS("w_usage", "Usage Metrics", "یوسیج میٹرکس", "उपयोग मेट्रिक्स"),
    WORKSPACE_WIDGET("w_workspace", "Workspace", "ورک اسپیس", "वर्कस्पेस");

    fun titleFor(language: AppLanguage): String = when (language) {
        AppLanguage.URDU -> titleUr
        AppLanguage.HINDI -> titleHi
        AppLanguage.ENGLISH -> titleEn
    }
}

/**
 * Progressive disclosure preferences for Home advanced widgets.
 * All 9 widgets default to false (hidden) until explicitly enabled in Settings -> General.
 */
class HomeWidgetPreferences(private val context: Context) {

    val enabledWidgets: Flow<Set<HomeWidgetType>> =
        context.homeWidgetDataStore.data.map { prefs ->
            HomeWidgetType.entries.filter { prefs[booleanPreferencesKey(it.key)] == true }.toSet()
        }

    suspend fun setWidgetEnabled(type: HomeWidgetType, enabled: Boolean) {
        context.homeWidgetDataStore.edit { prefs ->
            prefs[booleanPreferencesKey(type.key)] = enabled
        }
    }
}
