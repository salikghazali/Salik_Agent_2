package com.salik.agent.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salik.agent.data.local.KeyVaultRepository
import com.salik.agent.data.local.SettingsRepository
import com.salik.agent.data.local.db.VoiceCommandHistoryRepository
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.SpeechLanguage
import com.salik.agent.data.model.ThemeMode
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.data.model.VaultSnapshot
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.voice.BilingualVoiceCommandParser
import com.salik.agent.ui.voice.HandsFreeVoiceCommandCard
import com.salik.agent.ui.voice.VoiceCommandHistoryCard
import com.salik.agent.ui.voice.VoiceCommandIntent
import kotlinx.coroutines.launch

/**
 * Unified Secure Settings panel powered by Jetpack DataStore:
 * - Encrypted API keys via `KeyVaultRepository` (AndroidKeyStore AES-256-GCM + DataStore).
 * - User preferences via `SettingsRepository` (DataStore).
 * - Hands-free Urdu & English voice commands via Android `SpeechRecognizer`.
 */
@Composable
fun SecureSettingsPanel(
    preferences: UserPreferences,
    vault: VaultSnapshot,
    settingsRepository: SettingsRepository,
    keyVaultRepository: KeyVaultRepository,
    voiceCommandHistoryRepository: VoiceCommandHistoryRepository? = null,
    onOpenChat: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val lang = preferences.language

    var showResetPrefsDialog by remember { mutableStateOf(false) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var quickKeyLabel by remember { mutableStateOf("") }
    var quickKeyInput by remember { mutableStateOf("") }
    var revealKeyInput by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("secure_datastore_settings_panel"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Encryption & DataStore status banner
        GlassCard(
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = when (lang) {
                            AppLanguage.URDU -> "محفوظ DataStore والٹ"
                            AppLanguage.HINDI -> "सुरक्षित DataStore वॉल्ट"
                            AppLanguage.ENGLISH -> "Encrypted DataStore Vault"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when (lang) {
                            AppLanguage.URDU -> "Android Keystore AES-256-GCM · ${vault.activeGeminiKeyCount} فعال کلیدیں"
                            AppLanguage.HINDI -> "Android Keystore AES-256-GCM · ${vault.activeGeminiKeyCount} सक्रिय कुंजियाँ"
                            AppLanguage.ENGLISH -> "Android Keystore AES-256-GCM · ${vault.activeGeminiKeyCount} active key(s)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 2. Quick Encrypted API Key Save Card
        GlassCard(
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = when (lang) {
                            AppLanguage.URDU -> "نئی API کلید محفوظ کریں"
                            AppLanguage.HINDI -> "नई API कुंजी सहेजें"
                            AppLanguage.ENGLISH -> "Store API Key Securely"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                OutlinedTextField(
                    value = quickKeyLabel,
                    onValueChange = { quickKeyLabel = it },
                    label = {
                        Text(
                            when (lang) {
                                AppLanguage.URDU -> "نام (مثلاً ذاتی کلید)"
                                AppLanguage.HINDI -> "लेबल (उदा. व्यक्तिगत कुंजी)"
                                AppLanguage.ENGLISH -> "Label (e.g. Primary Gemini)"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("secure_key_label_input")
                )

                OutlinedTextField(
                    value = quickKeyInput,
                    onValueChange = { quickKeyInput = it },
                    label = {
                        Text(
                            when (lang) {
                                AppLanguage.URDU -> "API کلید (انکرپٹ ہو کر محفوظ ہوگی)"
                                AppLanguage.HINDI -> "API कुंजी (एन्क्रिप्ट होकर सहेजी जाएगी)"
                                AppLanguage.ENGLISH -> "API Key (encrypted in DataStore)"
                            }
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (revealKeyInput) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { revealKeyInput = !revealKeyInput }) {
                            Icon(
                                imageVector = if (revealKeyInput) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (revealKeyInput) "Hide key" else "Show key"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("secure_key_value_input")
                )

                Button(
                    onClick = {
                        val raw = quickKeyInput.trim()
                        val label = quickKeyLabel.trim().ifEmpty { "Secure Key" }
                        scope.launch {
                            keyVaultRepository.addGeminiKey(label, raw)
                                .onSuccess {
                                    quickKeyInput = ""
                                    quickKeyLabel = ""
                                    revealKeyInput = false
                                    statusNotice = when (lang) {
                                        AppLanguage.URDU -> "کلید انکرپٹ ہو کر DataStore میں محفوظ ہو گئی۔"
                                        AppLanguage.HINDI -> "कुंजी एन्क्रिप्ट होकर DataStore में सहेजी गई।"
                                        AppLanguage.ENGLISH -> "API key encrypted and saved to DataStore."
                                    }
                                }
                                .onFailure { err ->
                                    statusNotice = if (err.message == "KEY_TOO_SHORT") {
                                        when (lang) {
                                            AppLanguage.URDU -> "درست API کلید درج کریں (کم از کم 16 حروف)۔"
                                            AppLanguage.HINDI -> "मान्य API कुंजी दर्ज करें (कम से कम 16 अक्षर)।"
                                            AppLanguage.ENGLISH -> "Enter a valid API key (minimum 16 characters)."
                                        }
                                    } else {
                                        "Could not save key: ${err.message ?: "error"}"
                                    }
                                }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("secure_save_key_button")
                ) {
                    Text(
                        text = when (lang) {
                            AppLanguage.URDU -> "انکرپٹ محفوظ کریں"
                            AppLanguage.HINDI -> "एन्क्रिप्ट कर सहेजें"
                            AppLanguage.ENGLISH -> "Save Encrypted"
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                }

                statusNotice?.let { notice ->
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("secure_settings_status")
                    )
                }
            }
        }

        // 3. DataStore User Preferences
        GlassCard(
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = when (lang) {
                        AppLanguage.URDU -> "صارف ترجیحات (DataStore)"
                        AppLanguage.HINDI -> "उपयोगकर्ता प्राथमिकताएँ (DataStore)"
                        AppLanguage.ENGLISH -> "User Preferences (DataStore)"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                // App Language pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        AppLanguage.ENGLISH to "English",
                        AppLanguage.URDU to "اردو",
                        AppLanguage.HINDI to "हिन्दी"
                    ).forEach { (option, label) ->
                        val selected = preferences.language == option
                        Surface(
                            onClick = { scope.launch { settingsRepository.setLanguage(option) } },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("secure_pref_lang_${option.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Theme Mode pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        ThemeMode.LIGHT to when (lang) {
                            AppLanguage.URDU -> "لائٹ"
                            AppLanguage.HINDI -> "लाइट"
                            AppLanguage.ENGLISH -> "Light"
                        },
                        ThemeMode.DARK to when (lang) {
                            AppLanguage.URDU -> "ڈارک"
                            AppLanguage.HINDI -> "डार्क"
                            AppLanguage.ENGLISH -> "Dark"
                        },
                        ThemeMode.SYSTEM to when (lang) {
                            AppLanguage.URDU -> "سسٹم"
                            AppLanguage.HINDI -> "सिस्टम"
                            AppLanguage.ENGLISH -> "System"
                        }
                    ).forEach { (mode, label) ->
                        val selected = preferences.themeMode == mode
                        Surface(
                            onClick = { scope.launch { settingsRepository.setThemeMode(mode) } },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("secure_pref_theme_${mode.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Speech language & switches
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (lang) {
                            AppLanguage.URDU -> "ڈکٹیشن خودکار ارسال"
                            AppLanguage.HINDI -> "डिक्टेशन स्वतः भेजें"
                            AppLanguage.ENGLISH -> "Auto-send voice dictation"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = preferences.dictationAutoSend,
                        onCheckedChange = { enabled ->
                            scope.launch { settingsRepository.setDictationAutoSend(enabled) }
                        },
                        modifier = Modifier.testTag("secure_pref_autosend_switch")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (lang) {
                            AppLanguage.URDU -> "جواب خودکار بول کر سنائیں"
                            AppLanguage.HINDI -> "उत्तर स्वतः बोलकर सुनाएँ"
                            AppLanguage.ENGLISH -> "Auto-speak AI replies"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = preferences.autoSpeakReplies,
                        onCheckedChange = { enabled ->
                            scope.launch { settingsRepository.setAutoSpeakReplies(enabled) }
                        },
                        modifier = Modifier.testTag("secure_pref_autospeak_switch")
                    )
                }

                OutlinedButton(
                    onClick = { showResetPrefsDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("secure_reset_prefs_button")
                ) {
                    Text(
                        text = when (lang) {
                            AppLanguage.URDU -> "ترجیحات ری سیٹ کریں"
                            AppLanguage.HINDI -> "प्राथमिकताएँ रीसेट करें"
                            AppLanguage.ENGLISH -> "Reset User Preferences"
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // 4. Hands-Free Speech-to-Text Commands (Urdu & English)
        val dispatchVoiceCommand: (String, VoiceCommandIntent) -> Unit = { spoken, intent ->
            val outcomeMessage = when (intent) {
                is VoiceCommandIntent.SwitchLanguage -> {
                    scope.launch {
                        settingsRepository.setLanguage(intent.language)
                        settingsRepository.setSpeechLanguage(
                            if (intent.language == AppLanguage.URDU) SpeechLanguage.URDU else SpeechLanguage.ENGLISH
                        )
                    }
                    "Switched language via voice: ${intent.language.name}"
                }
                is VoiceCommandIntent.ToggleAutoSpeak -> {
                    scope.launch { settingsRepository.setAutoSpeakReplies(intent.enabled) }
                    if (intent.enabled) "Auto-speak enabled." else "Auto-speak muted."
                }
                VoiceCommandIntent.OpenChat -> {
                    onOpenChat()
                    "Opened Chat screen."
                }
                VoiceCommandIntent.StopListening -> {
                    when (lang) {
                        AppLanguage.URDU -> "وائس کمانڈ بند کر دی گئی۔"
                        AppLanguage.HINDI -> "वॉइस कमांड बंद किया गया।"
                        AppLanguage.ENGLISH -> "Voice listening stopped."
                    }
                }
                VoiceCommandIntent.OpenSettings -> "Already in Settings."
                is VoiceCommandIntent.GeneralQuery -> spoken
            }
            statusNotice = outcomeMessage
            voiceCommandHistoryRepository?.let { repo ->
                val detectedLocale = if (spoken.any { it in '\u0600'..'\u06FF' }) "ur-PK" else "en-US"
                scope.launch {
                    repo.record(
                        transcript = spoken,
                        intentType = intent::class.simpleName ?: "GeneralQuery",
                        localeTag = detectedLocale,
                        executionResult = outcomeMessage,
                        succeeded = true
                    )
                }
            }
        }

        HandsFreeVoiceCommandCard(
            appLanguage = lang,
            onCommand = dispatchVoiceCommand
        )

        voiceCommandHistoryRepository?.let { historyRepo ->
            VoiceCommandHistoryCard(
                repository = historyRepo,
                appLanguage = lang,
                onReplayCommand = { transcript ->
                    dispatchVoiceCommand(transcript, BilingualVoiceCommandParser.parse(transcript))
                }
            )
        }
    }

    if (showResetPrefsDialog) {
        AlertDialog(
            onDismissRequest = { showResetPrefsDialog = false },
            title = {
                Text(
                    when (lang) {
                        AppLanguage.URDU -> "ترجیحات ری سیٹ کریں؟"
                        AppLanguage.HINDI -> "प्राथमिकताएँ रीसेट करें?"
                        AppLanguage.ENGLISH -> "Reset user preferences?"
                    }
                )
            },
            text = {
                Text(
                    when (lang) {
                        AppLanguage.URDU -> "آپ کی محفوظ API کلیدیں محفوظ رہیں گی۔ صرف زبان، تھیم اور وائس ترجیحات ڈیفالٹ ہوں گی۔"
                        AppLanguage.HINDI -> "आपकी एन्क्रिप्टेड API कुंजियाँ सुरक्षित रहेंगी। केवल भाषा, थीम और वॉइस सेटिंग रीसेट होंगी।"
                        AppLanguage.ENGLISH -> "Your encrypted API keys will stay safe. Only language, theme, and voice toggles will reset to defaults."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetPrefsDialog = false
                        scope.launch {
                            settingsRepository.setLanguage(AppLanguage.ENGLISH)
                            settingsRepository.setThemeMode(ThemeMode.LIGHT)
                            settingsRepository.setSpeechLanguage(SpeechLanguage.AUTO)
                            settingsRepository.setDictationAutoSend(false)
                            settingsRepository.setAutoSpeakReplies(false)
                            statusNotice = "Preferences reset to defaults."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetPrefsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
