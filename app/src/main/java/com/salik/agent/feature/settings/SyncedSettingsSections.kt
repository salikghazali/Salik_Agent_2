package com.salik.agent.feature.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salik.agent.data.localai.LocalModelCatalog
import com.salik.agent.ui.components.GlassCard
import kotlin.math.roundToInt

/**
 * Synced Continuous Live Voice (Auto-VAD + Hands-Free merged) controls.
 * Omits deprecated separate Hands-Free / Push-to-Talk toggles.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContinuousLiveVadCard(
    syncState: SettingsSyncState,
    onVadEnabledChange: (Boolean) -> Unit,
    onVadStartChange: (String) -> Unit,
    onVadEndChange: (String) -> Unit,
    onSilenceDurationChange: (Int) -> Unit,
    onInputTranscriptionChange: (Boolean) -> Unit,
    onOutputTranscriptionChange: (Boolean) -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("synced_continuous_live_vad_card"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Continuous Live Voice (Auto-VAD)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Hands-Free is merged into Gemini Live. Auto-VAD detects start/end of speech and keeps listening after each reply.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = syncState.continuousLiveVadEnabled,
                    onCheckedChange = onVadEnabledChange,
                    modifier = Modifier.testTag("sync_vad_enabled_switch")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "VAD Start Sensitivity",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsSyncSpec.vadStartOptions.forEach { (value, label) ->
                    FilterChip(
                        selected = syncState.vadStartSensitivity == value,
                        onClick = { onVadStartChange(value) },
                        label = { Text(label, maxLines = 1, softWrap = false) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("sync_vad_start_${label.lowercase()}")
                    )
                }
            }

            Text(
                text = "VAD End Sensitivity",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsSyncSpec.vadEndOptions.forEach { (value, label) ->
                    FilterChip(
                        selected = syncState.vadEndSensitivity == value,
                        onClick = { onVadEndChange(value) },
                        label = { Text(label, maxLines = 1, softWrap = false) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("sync_vad_end_${label.lowercase()}")
                    )
                }
            }

            Column {
                Text(
                    text = "Silence Duration: ${syncState.vadSilenceDurationMs} ms",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Slider(
                    value = syncState.vadSilenceDurationMs.toFloat(),
                    onValueChange = { onSilenceDurationChange(it.roundToInt()) },
                    valueRange = SettingsSyncSpec.MIN_VAD_SILENCE_MS.toFloat()..SettingsSyncSpec.MAX_VAD_SILENCE_MS.toFloat(),
                    modifier = Modifier.testTag("sync_vad_silence_slider")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            SyncToggleRow(
                title = "Input Transcription (Live Captions)",
                subtitle = "Stream live captions for your spoken words.",
                checked = syncState.inputTranscriptionEnabled,
                testTag = "sync_input_transcription_switch",
                onCheckedChange = onInputTranscriptionChange
            )
            SyncToggleRow(
                title = "Output Transcription (Live Captions)",
                subtitle = "Stream live captions for AI replies.",
                checked = syncState.outputTranscriptionEnabled,
                testTag = "sync_output_transcription_switch",
                onCheckedChange = onOutputTranscriptionChange
            )
        }
    }
}

@Composable
fun LocalModelEngineTuningCard(
    syncState: SettingsSyncState,
    onReasoningFilterChange: (Boolean) -> Unit,
    onMaxTokensChange: (Int) -> Unit,
    onContextSizeChange: (Int) -> Unit,
    onTemperatureChange: (Float) -> Unit,
    onTopPChange: (Float) -> Unit,
    onShowReasoningChange: (Boolean) -> Unit,
    onFallbackModelChange: (String) -> Unit
) {
    var fallbackMenuExpanded by remember { mutableStateOf(false) }
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("synced_local_engine_tuning_card"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Local Model Engine Tuning (DeepSeek / Qwen)",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            SyncToggleRow(
                title = "Reasoning Filter (<think> strip)",
                subtitle = "Hide raw <think> tags and auto-retry once if only thinking tokens were emitted.",
                checked = syncState.localReasoningFilterEnabled,
                testTag = "sync_local_reasoning_filter_switch",
                onCheckedChange = onReasoningFilterChange
            )
            Column {
                Text(
                    text = "Max Tokens: ${syncState.localMaxTokens}",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = syncState.localMaxTokens.toFloat(),
                    onValueChange = { onMaxTokensChange((it / 128f).roundToInt() * 128) },
                    valueRange = 256f..4096f,
                    modifier = Modifier.testTag("sync_local_max_tokens_slider")
                )
            }
            Column {
                Text(
                    text = "Context Size: ${syncState.localContextSize}",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = syncState.localContextSize.toFloat(),
                    onValueChange = { onContextSizeChange((it / 256f).roundToInt() * 256) },
                    valueRange = 1024f..8192f,
                    modifier = Modifier.testTag("sync_local_context_slider")
                )
            }
            Column {
                Text(
                    text = "Temperature: ${"%.2f".format(syncState.localTemperature)}",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = syncState.localTemperature,
                    onValueChange = onTemperatureChange,
                    valueRange = 0f..1.5f,
                    modifier = Modifier.testTag("sync_local_temperature_slider")
                )
            }
            Column {
                Text(
                    text = "Top-P: ${"%.2f".format(syncState.localTopP)}",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = syncState.localTopP,
                    onValueChange = onTopPChange,
                    valueRange = 0.1f..1f,
                    modifier = Modifier.testTag("sync_local_top_p_slider")
                )
            }
            SyncToggleRow(
                title = "Show Reasoning in Chat",
                subtitle = "Optional toggle to inspect separated reasoning text.",
                checked = syncState.localShowReasoning,
                testTag = "sync_local_show_reasoning_switch",
                onCheckedChange = onShowReasoningChange
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Fallback Local Model",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = "Stop tokens: <|im_end|>, <|endoftext|>",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = { fallbackMenuExpanded = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("sync_local_fallback_button")
                ) {
                    Text(
                        text = syncState.localFallbackModelId,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DropdownMenu(
                    expanded = fallbackMenuExpanded,
                    onDismissRequest = { fallbackMenuExpanded = false }
                ) {
                    LocalModelCatalog.models.forEach { spec ->
                        DropdownMenuItem(
                            text = { Text(spec.displayName) },
                            onClick = {
                                onFallbackModelChange(spec.id)
                                fallbackMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UniversalMobileControlCard(
    accessibilityEnabled: Boolean,
    syncState: SettingsSyncState,
    onUniversalUiEngineChange: (Boolean) -> Unit,
    onWhatsAppFallbackChange: (Boolean) -> Unit,
    onContinuousLiveVadChange: (Boolean) -> Unit,
    onTogglePackage: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("synced_universal_mobile_control_card"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Universal Super Agent (All Apps)",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (accessibilityEnabled) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                } else {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Accessibility Service: ${if (accessibilityEnabled) "Connected" else "Disabled"}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    if (!accessibilityEnabled) {
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sync_open_accessibility_settings")
                        ) {
                            Text("Open Accessibility Settings", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            SyncToggleRow(
                title = "Universal Screen Understanding",
                subtitle = "Control any app via live Accessibility trees and safe polling.",
                checked = syncState.universalUiEngineEnabled,
                testTag = "sync_universal_engine_switch",
                onCheckedChange = onUniversalUiEngineChange
            )
            SyncToggleRow(
                title = "WhatsApp Smart Search Fallback",
                subtitle = "Guard against Meta AI redirect and retry via toolbar search icon.",
                checked = syncState.whatsAppSmartSearchFallback,
                testTag = "sync_whatsapp_fallback_switch",
                onCheckedChange = onWhatsAppFallbackChange
            )
            SyncToggleRow(
                title = "Auto-VAD Continuous Listening",
                subtitle = "Single merged voice mode for hands-free agent control.",
                checked = syncState.continuousLiveVadEnabled,
                testTag = "sync_mobile_auto_vad_switch",
                onCheckedChange = onContinuousLiveVadChange
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Allowed Apps for Automation",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )
            SettingsSyncSpec.defaultAllowedPackages.forEach { (pkg, label) ->
                val enabled = pkg !in syncState.disabledAutomationPackages
                SyncToggleRow(
                    title = label,
                    subtitle = pkg,
                    checked = enabled,
                    testTag = "sync_allowed_app_${pkg.substringAfterLast('.')}",
                    onCheckedChange = { onTogglePackage(pkg, it) }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Approval-Required Actions",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )
            SettingsSyncSpec.approvalRequiredActions.forEach { action ->
                Text(
                    text = "Protected: $action",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private data class SyncedPluginEntry(val id: String, val title: String)

private val SYNCED_PLUGIN_ENTRIES = listOf(
    SyncedPluginEntry("custom_news", "Custom News"),
    SyncedPluginEntry("sports_updates", "Sports updates"),
    SyncedPluginEntry("artist_updates", "Artist updates"),
    SyncedPluginEntry("travel_plans", "Travel plans"),
    SyncedPluginEntry("mail_connector", "Mail connector"),
    SyncedPluginEntry("calendar", "Calendar"),
    SyncedPluginEntry("voice_notes", "Voice Notes")
)

@Composable
fun SyncedPluginsFeedsCard(
    enabledPluginIds: Set<String>,
    pinnedPluginIds: Set<String>,
    onToggleEnabled: (String) -> Unit,
    onTogglePinnedOnHome: (String, Boolean) -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("synced_plugins_feeds_card"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Plugins & Feeds",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = "Toggle each plugin and optionally pin it to your clean Home screen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SYNCED_PLUGIN_ENTRIES.forEachIndexed { idx, plugin ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SyncToggleRow(
                        title = plugin.title,
                        subtitle = "Enable plugin",
                        checked = plugin.id in enabledPluginIds,
                        testTag = "sync_plugin_enable_${plugin.id}",
                        onCheckedChange = { onToggleEnabled(plugin.id) }
                    )
                    SyncToggleRow(
                        title = "Show on Home",
                        subtitle = "Default off to keep Home minimal",
                        checked = plugin.id in pinnedPluginIds,
                        testTag = "sync_plugin_home_${plugin.id}",
                        onCheckedChange = { onTogglePinnedOnHome(plugin.id, it) }
                    )
                }
            }
        }
    }
}

private data class SecurityGateItem(val name: String, val description: String)

private val ACTIVE_SECURITY_GATES = listOf(
    SecurityGateItem("Approval Hash Invalidation", "Approved actions become invalid immediately if arguments or context change."),
    SecurityGateItem("Idempotent Send / Evidence Requirement", "External messages require explicit confirmation and verified execution evidence."),
    SecurityGateItem("DNS Rebinding Guard", "Blocks private, loopback, link-local, and SSRF-resolved IP ranges."),
    SecurityGateItem("Path Traversal / ZIP Slip Guard", "Canonicalizes workspace and archive extraction paths to block '../' escapes."),
    SecurityGateItem("Project-Scoped Memory Isolation", "Isolates stored memory records per project namespace."),
    SecurityGateItem("Stale Snapshot Guard", "Tracks Accessibility snapshot versions before executing mutating actions.")
)

@Composable
fun SecurityGatesStatusCard() {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("synced_security_gates_card"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Active Security Gates",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = "Always-on protections synced across Accessibility automation, file tools, and network calls.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ACTIVE_SECURITY_GATES.forEachIndexed { idx, gate ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = gate.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = gate.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = "Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
