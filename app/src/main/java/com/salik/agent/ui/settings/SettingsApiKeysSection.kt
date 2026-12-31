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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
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
