package com.salik.agent.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.salik.agent.data.model.KeyEntrySummary
import com.salik.agent.data.model.KeyHealthStatus
import com.salik.agent.data.model.VaultSnapshot
import com.salik.agent.data.remote.KeyCooldownInfo
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.LtrMonoText
import com.salik.agent.ui.components.NoticeBanner
import com.salik.agent.ui.components.StatusPill
import com.salik.agent.ui.i18n.LocalSalikStrings

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsApiKeysSection(
    vault: VaultSnapshot,
    cooldowns: Map<String, KeyCooldownInfo>,
    onAddKeyClick: () -> Unit,
    onToggleKey: (String, Boolean) -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onDeleteRequest: (KeyEntrySummary) -> Unit,
    onClearAllRequest: () -> Unit
) {
    val strings = LocalSalikStrings.current

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = strings.settingsKeysTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (vault.geminiKeys.isNotEmpty() || vault.hasOpenAiKey) {
                TextButton(
                    onClick = onClearAllRequest,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("clear_all_keys_button")
                ) {
                    Text(
                        text = strings.actionClearAll,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusPill(
                text = strings.settingsKeysEncryptionBadge,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = Icons.Outlined.Lock
            )
            StatusPill(
                text = "${vault.geminiKeys.size} keys saved · unlimited slots",
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }

        NoticeBanner(
            title = strings.settingsQuotaNoticeTitle,
            body = strings.settingsQuotaNoticeBody,
            isWarning = true
        )

        if (vault.loadError != null) {
            NoticeBanner(
                title = strings.statusCorrupted,
                body = "${vault.loadError}\n${strings.errorTryAgain}",
                isError = true
            )
        }

        if (vault.geminiKeys.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = strings.settingsKeysEmptyTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = strings.settingsKeysEmptyBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                vault.geminiKeys.forEachIndexed { index, entry ->
                    ApiKeyRowCard(
                        entry = entry,
                        cooldown = cooldowns[entry.id]?.takeIf { it.isActive() },
                        isFirst = index == 0,
                        isLast = index == vault.geminiKeys.lastIndex,
                        onToggle = { enabled -> onToggleKey(entry.id, enabled) },
                        onMoveUp = { onMoveUp(entry.id) },
                        onMoveDown = { onMoveDown(entry.id) },
                        onDelete = { onDeleteRequest(entry) }
                    )
                }
            }
        }

        // 1-Tap Get Free Key portals
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "1-Tap Get Free Key",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            val context = androidx.compose.ui.platform.LocalContext.current
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val providerClient = androidx.compose.runtime.remember { com.salik.agent.data.remote.ServiceProviderClient() }
            var clipboardKey by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf<com.salik.agent.data.remote.ModelFilter.DetectedClipboardKey?>(null)
            }
            var testingKeyId by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
            var testStatusMap by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf<Map<String, Pair<Boolean, String>>>(emptyMap())
            }

            androidx.compose.runtime.LaunchedEffect(Unit) {
                clipboardKey = runCatching {
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    val raw = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                    com.salik.agent.data.remote.ModelFilter.detectApiKeyInText(raw)
                }.getOrNull()
            }

            val portals = listOf(
                "Gemini" to "https://aistudio.google.com/apikey",
                "Groq" to "https://console.groq.com/keys",
                "OpenRouter" to "https://openrouter.ai/keys",
                "DeepSeek" to "https://platform.deepseek.com/api_keys"
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                portals.forEach { (label, url) ->
                    androidx.compose.material3.OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse(url)
                                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("get_free_key_${label.lowercase()}")
                    ) {
                        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                    }
                }
            }

            clipboardKey?.let { detected ->
                Surface(
                    onClick = {
                        val appGraph = (context.applicationContext as com.salik.agent.SalikApp).appGraph
                        scope.launch {
                            if (detected.providerId == com.salik.agent.data.remote.ServicesCatalog.ID_GEMINI) {
                                appGraph.keyVaultRepository.addGeminiKey("Clipboard Gemini", detected.apiKey)
                            } else {
                                val spec = com.salik.agent.data.remote.ServicesCatalog.findById(detected.providerId)
                                if (spec != null) {
                                    appGraph.servicesStore.addService(spec.id)
                                    val res = providerClient.testAndFetchModels(spec, spec.defaultBaseUrl, detected.apiKey)
                                    appGraph.servicesStore.saveVerifiedService(
                                        providerId = spec.id,
                                        plainApiKey = detected.apiKey,
                                        baseUrl = spec.defaultBaseUrl,
                                        selectedModelId = res.models.firstOrNull() ?: spec.defaultModelId,
                                        availableModels = res.models,
                                        verified = res.ok,
                                        error = if (res.ok) "" else res.message
                                    )
                                }
                            }
                            testStatusMap = testStatusMap + ("clipboard" to (true to "Saved ${detected.displayName} key from clipboard"))
                            clipboardKey = null
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("clipboard_detected_key_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Detected ${detected.displayName} API key in clipboard — Paste & Verify",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            testStatusMap["clipboard"]?.let { (ok, msg) ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (ok) com.salik.agent.ui.theme.FreeGreen else MaterialTheme.colorScheme.error
                )
            }

            if (vault.geminiKeys.isNotEmpty()) {
                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        val target = vault.geminiKeys.firstOrNull { it.enabled && it.status == KeyHealthStatus.READY }
                            ?: vault.geminiKeys.first()
                        testingKeyId = target.id
                        scope.launch {
                            val appGraph = (context.applicationContext as com.salik.agent.SalikApp).appGraph
                            val plain = appGraph.keyVaultRepository.getDecryptedGeminiKey(target.id).getOrNull()
                            val spec = com.salik.agent.data.remote.ServicesCatalog.findById(
                                com.salik.agent.data.remote.ServicesCatalog.ID_GEMINI
                            )
                            val result = if (plain.isNullOrBlank() || spec == null) {
                                com.salik.agent.data.remote.ServiceTestResult(false, emptyList(), "Could not read encrypted key")
                            } else {
                                providerClient.testAndFetchModels(spec, spec.defaultBaseUrl, plain)
                            }
                            testStatusMap = testStatusMap + ("gemini" to (result.ok to result.message))
                            testingKeyId = null
                        }
                    },
                    enabled = testingKeyId == null,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("instant_test_gemini_key_button")
                ) {
                    Text(
                        text = if (testingKeyId != null) "Testing key…" else "Test Key Status",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                testStatusMap["gemini"]?.let { (ok, msg) ->
                    Text(
                        text = if (ok) "Working · $msg" else "Error · $msg",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (ok) com.salik.agent.ui.theme.FreeGreen else MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("instant_test_gemini_key_status")
                    )
                }
            }
        }

        Button(
            onClick = onAddKeyClick,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("add_gemini_key_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = strings.settingsAddKeyButton,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
    }
}

@Composable
private fun ApiKeyRowCard(
    entry: KeyEntrySummary,
    cooldown: KeyCooldownInfo?,
    isFirst: Boolean,
    isLast: Boolean,
    onToggle: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalSalikStrings.current
    val (statusText, statusBg, statusFg) = when {
        entry.status == KeyHealthStatus.CORRUPTED -> Triple(
            strings.statusCorrupted,
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        cooldown != null -> Triple(
            String.format(
                strings.settingsCooldownFormat,
                cooldown.statusCode,
                cooldown.remainingSeconds()
            ),
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        entry.status == KeyHealthStatus.DISABLED -> Triple(
            strings.statusDisabled,
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        else -> Triple(
            strings.statusReady,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("api_key_card_${entry.priorityOrder}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(
            1.dp,
            if (entry.status == KeyHealthStatus.CORRUPTED) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = entry.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LtrMonoText(
                        text = entry.maskedPreview,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = entry.enabled && entry.status != KeyHealthStatus.CORRUPTED,
                    onCheckedChange = onToggle,
                    enabled = entry.status != KeyHealthStatus.CORRUPTED,
                    modifier = Modifier.testTag("key_toggle_${entry.priorityOrder}")
                )
            }

            if (entry.status == KeyHealthStatus.CORRUPTED) {
                Text(
                    text = strings.settingsKeyCorruptedHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(
                        text = statusText,
                        containerColor = statusBg,
                        contentColor = statusFg
                    )
                    Text(
                        text = "${strings.settingsKeyPriorityPrefix} #${entry.priorityOrder + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = !isFirst,
                        modifier = Modifier.testTag("key_up_${entry.priorityOrder}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ArrowUpward,
                            contentDescription = strings.settingsMoveUpDesc,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = !isLast,
                        modifier = Modifier.testTag("key_down_${entry.priorityOrder}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ArrowDownward,
                            contentDescription = strings.settingsMoveDownDesc,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("key_delete_${entry.priorityOrder}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = strings.settingsDeleteKeyDesc,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
