package com.salik.agent.feature.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Power
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.ui.graphics.vector.ImageVector
import com.salik.agent.data.model.AppLanguage

enum class SettingsCategory(
    val routeKey: String,
    val titleEn: String,
    val titleUr: String,
    val titleHi: String,
    val iconName: String,
    val icon: ImageVector
) {
    GENERAL("general", "General", "جنرل", "सामान्य", "Settings", Icons.Outlined.Settings),
    AI_MODELS_PROVIDERS("models_providers", "AI Models & Providers", "ماڈلز اور پرووائیڈرز", "AI मॉडल और प्रदाता", "Psychology", Icons.Outlined.Psychology),
    API_KEYS_VAULT("api_vault", "API Keys & Vault", "اے پی آئی کی اور والٹ", "API कुंजी और वॉल्ट", "VpnKey", Icons.Outlined.VpnKey),
    VOICE_AUDIO("voice_audio", "Voice & Audio", "وائس اور آڈیو", "वॉइस और ऑडियो", "Mic", Icons.Outlined.Mic),
    MOBILE_CONTROL("mobile_control", "Mobile Control", "موبائل کنٹرول", "मोबाइल कंट्रोल", "PhoneAndroid", Icons.Outlined.PhoneAndroid),
    AGENTS_TEAMS("agents_teams", "Agents & Teams", "ایجنٹس اور ٹیمیں", "एजेंट्स और टीमें", "Groups", Icons.Outlined.Groups),
    SKILLS_PERMISSIONS("skills_permissions", "Skills & Permissions", "اسکلز اور اجازتیں", "स्किल्स और अनुमतियां", "Extension", Icons.Outlined.Extension),
    MEMORY_PERSONALIZATION("memory_personalization", "Memory & Personalization", "میموری اور پرسنلائزیشن", "मेमोरी और पर्सनलाइज़ेशन", "Memory", Icons.Outlined.Memory),
    AUTOMATIONS_SCHEDULES("automations_schedules", "Automations & Schedules", "آٹومیشن اور شیڈولز", "ऑटोमेशन और शेड्यूल", "Schedule", Icons.Outlined.Schedule),
    INTEGRATIONS("integrations", "Integrations", "انٹیگریشنز", "इंटीग्रेशन", "Power", Icons.Outlined.Power),
    WORKSPACE_FILES("workspace_files", "Workspace & Files", "ورک اسپیس اور فائلیں", "वर्कस्पेस और फ़ाइलें", "Folder", Icons.Outlined.Folder),
    SECURITY_PRIVACY("security_privacy", "Security & Privacy", "سیکیورٹی اور پرائیویسی", "सुरक्षा और गोपनीयता", "Security", Icons.Outlined.Security),
    NOTIFICATIONS("notifications", "Notifications", "نوٹیفکیشنز", "सूचनाएं", "Notifications", Icons.Outlined.Notifications),
    BACKUP_RESTORE("backup_restore", "Backup & Restore", "بیک اپ اور ریسٹور", "बैकअप और रीस्टोर", "Backup", Icons.Outlined.Backup),
    DIAGNOSTICS_ABOUT("diagnostics_about", "Diagnostics & About", "ڈائیگناسٹکس اور اباؤٹ", "डायग्नोस्टिक्स और परिचय", "Info", Icons.Outlined.Info);

    fun titleFor(language: AppLanguage): String = when (language) {
        AppLanguage.URDU -> titleUr
        AppLanguage.HINDI -> titleHi
        AppLanguage.ENGLISH -> titleEn
    }

    companion object {
        fun fromRoute(key: String?): SettingsCategory? =
            entries.firstOrNull { it.routeKey == key }
    }
}
