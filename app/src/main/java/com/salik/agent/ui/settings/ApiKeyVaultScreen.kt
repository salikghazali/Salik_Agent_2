package com.salik.agent.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.KeyEntrySummary
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.PastelIconBadge
import com.salik.agent.ui.components.SalikLoadingView
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.AuroraRingCyan
import com.salik.agent.ui.theme.FreeGreen
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.PastelMintBg
import com.salik.agent.ui.theme.PastelMintInk

/**
 * Dedicated Aurora Pro Encrypted API Key Vault screen backed by Android Keystore
 * AES-256-GCM. Stores Gemini API keys and OpenAI-compatible credentials locally
 * on-device with masked previews, failover ordering, and cooldown indicators.
 */
@Composable
fun ApiKeyVaultScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenTelegram: () -> Unit = {}
) {
    val strings = LocalSalikStrings.current
    val glass = LocalGlassTokens.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showAddKeyDialog by remember { mutableStateOf(false) }
    var pendingDeleteKey by remember { mutableStateOf<KeyEntrySummary?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel, strings) {
        viewModel.events.collect { event ->
            val msg = when (event) {
                SettingsEvent.KEY_SAVED -> strings.msgKeySavedEncrypted
                SettingsEvent.KEY_DELETED -> strings.msgKeyDeleted
                SettingsEvent.ALL_KEYS_CLEARED -> strings.msgAllKeysCleared
                SettingsEvent.OPENAI_SAVED -> strings.msgOpenAiSaved
                SettingsEvent.OPENAI_KEY_SAVED -> strings.msgOpenAiKeySaved
                SettingsEvent.OPENAI_KEY_REMOVED -> strings.msgOpenAiKeyRemoved
                SettingsEvent.VAULT_FAILED -> strings.msgVaultActionFailed
                SettingsEvent.INVALID_URL -> strings.settingsOpenAiUrlError
                SettingsEvent.KEY_TOO_SHORT -> strings.addKeyErrorTooShort
                else -> null
            }
            if (msg != null) snackbarHostState.showSnackbar(msg)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val current = state) {
            SettingsUiState.Loading -> SalikLoadingView(label = strings.loadingText)
            is SettingsUiState.Ready -> {
                val lang = current.preferences.language
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 660.dp)
                            .padding(bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Header bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                onClick = onBack,
                                shape = CircleShape,
                                color = glass.cardFill,
                                shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                                modifier = Modifier.size(48.dp).testTag("vault_back_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = "Back",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when (lang) {
                                        AppLanguage.URDU -> "محفوظ API کی والٹ"
                                        AppLanguage.HINDI -> "एन्क्रिप्टेड API की वॉल्ट"
                                        AppLanguage.ENGLISH -> "Encrypted API Key Vault"
                                    },
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = current.vault.cipherLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FreeGreen
                                )
                            }
                        }

                        // Hero Encryption & Health Overview Card
                        GlassCard(
                            cornerRadius = 26.dp,
                            contentPadding = PaddingValues(18.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .background(
                                            Brush.linearGradient(listOf(AuroraLavender, AuroraRingCyan)),
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = "Hardware encrypted vault",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = when (lang) {
                                            AppLanguage.URDU -> "آپ کی تمام کیز ڈیوائس پر انکرپٹڈ ہیں"
                                            AppLanguage.HINDI -> "आपकी सभी की डिवाइस पर एन्क्रिप्टेड हैं"
                                            AppLanguage.ENGLISH -> "Zero-knowledge on-device encryption"
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = when (lang) {
                                            AppLanguage.URDU -> "کوئی بھی API کی کلاؤڈ یا گٹ ہب میں محفوظ نہیں کی جاتی۔"
                                            AppLanguage.HINDI -> "कोई भी API की क्लाउड या कोड में सेव नहीं होती।"
                                            AppLanguage.ENGLISH -> "Keys never leave your phone except direct HTTPS calls to your chosen provider."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                VaultStatBox(
                                    label = when (lang) {
                                        AppLanguage.URDU -> "Gemini کیز"
                                        AppLanguage.HINDI -> "Gemini की"
                                        AppLanguage.ENGLISH -> "Gemini Keys"
                                    },
                                    value = "${current.vault.activeGeminiKeyCount}/${current.vault.geminiKeys.size}",
                                    modifier = Modifier.weight(1f)
                                )
                                VaultStatBox(
                                    label = when (lang) {
                                        AppLanguage.URDU -> "OpenAI کی"
                                        AppLanguage.HINDI -> "OpenAI की"
                                        AppLanguage.ENGLISH -> "Custom Key"
                                    },
                                    value = if (current.vault.hasOpenAiKey) "Stored" else "None",
                                    modifier = Modifier.weight(1f)
                                )
                                VaultStatBox(
                                    label = when (lang) {
                                        AppLanguage.URDU -> "حفاظت"
                                        AppLanguage.HINDI -> "सुरक्षा"
                                        AppLanguage.ENGLISH -> "Cipher"
                                    },
                                    value = "AES-256",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Primary Gemini Key Vault Manager
                        SettingsApiKeysSection(
                            vault = current.vault,
                            cooldowns = current.cooldowns,
                            onAddKeyClick = { showAddKeyDialog = true },
                            onToggleKey = viewModel::setKeyEnabled,
                            onMoveUp = viewModel::moveKeyUp,
                            onMoveDown = viewModel::moveKeyDown,
                            onDeleteRequest = { entry -> pendingDeleteKey = entry },
                            onClearAllRequest = { showClearAllDialog = true }
                        )

                        // Custom OpenAI-Compatible Endpoint Credentials
                        SettingsOpenAiSection(
                            preferences = current.preferences,
                            vault = current.vault,
                            validateUrl = viewModel::isValidHttpsUrl,
                            onSaveEndpoint = viewModel::saveOpenAiEndpoint,
                            onSaveKey = viewModel::saveOpenAiKey,
                            onRemoveKey = viewModel::removeOpenAiKey
                        )

                        // Telegram Bot Token Vault Shortcut
                        Surface(
                            onClick = onOpenTelegram,
                            shape = RoundedCornerShape(22.dp),
                            color = glass.cardFill,
                            shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("vault_telegram_link")
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                PastelIconBadge(
                                    icon = Icons.Outlined.Shield,
                                    backgroundColor = if (glass.isDark) Color(0xFF173428) else PastelMintBg,
                                    iconTint = PastelMintInk
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = when (lang) {
                                            AppLanguage.URDU -> "ٹیلیگرام بوٹ ٹوکن والٹ"
                                            AppLanguage.HINDI -> "टेलीग्राम बॉट टोकन वॉल्ट"
                                            AppLanguage.ENGLISH -> "Telegram Bot Token Vault"
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = when (lang) {
                                            AppLanguage.URDU -> "BotFather ٹوکن کو بھی انکرپٹڈ حالت میں محفوظ کریں۔"
                                            AppLanguage.HINDI -> "BotFather टोकन भी एन्क्रिप्टेड रखें।"
                                            AppLanguage.ENGLISH -> "Manage your encrypted BotFather token & owner pairing."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.Security,
                                    contentDescription = null,
                                    tint = AuroraLavender,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Security hygiene note
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Android Keystore hardware-backed keys are automatically wiped on app uninstall or Clear All.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }

    if (showAddKeyDialog) {
        AddApiKeyDialog(
            onDismiss = { showAddKeyDialog = false },
            onSave = viewModel::addGeminiKey
        )
    }

    pendingDeleteKey?.let { keyToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteKey = null },
            shape = RoundedCornerShape(24.dp),
            title = { Text(strings.settingsDeleteKeyConfirmTitle) },
            text = {
                Text("${strings.settingsDeleteKeyConfirmBody}\n\n${keyToDelete.label} (${keyToDelete.maskedPreview})")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteKey(keyToDelete.id)
                        pendingDeleteKey = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(strings.actionDelete)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteKey = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(strings.actionCancel)
                }
            }
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(strings.settingsClearAllConfirmTitle) },
            text = { Text(strings.settingsClearAllConfirmBody) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllKeys()
                        showClearAllDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(strings.actionClearAll)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearAllDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(strings.actionCancel)
                }
            }
        )
    }
}

@Composable
private fun VaultStatBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassTokens.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = if (glass.isDark) Color(0xFF1F283D) else Color(0xFFF3F6FC)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
