package com.salik.agent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.data.model.VaultSnapshot
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.LtrMonoText
import com.salik.agent.ui.components.StatusPill
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.theme.JetBrainsMonoFontFamily

@Composable
fun SettingsOpenAiSection(
    preferences: UserPreferences,
    vault: VaultSnapshot,
    validateUrl: (String) -> Boolean,
    onSaveEndpoint: (enabled: Boolean, baseUrl: String, model: String) -> Unit,
    onSaveKey: (String) -> Unit,
    onRemoveKey: () -> Unit
) {
    val strings = LocalSalikStrings.current
    var enabled by remember { mutableStateOf(preferences.openAiEnabled) }
    var baseUrl by remember { mutableStateOf(preferences.openAiBaseUrl) }
    var model by remember { mutableStateOf(preferences.openAiModel) }
    var keyDraft by remember { mutableStateOf("") }
    var urlError by remember { mutableStateOf(false) }

    LaunchedEffect(preferences.openAiEnabled, preferences.openAiBaseUrl, preferences.openAiModel) {
        enabled = preferences.openAiEnabled
        baseUrl = preferences.openAiBaseUrl
        model = preferences.openAiModel
    }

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
                    imageVector = Icons.Outlined.Hub,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = strings.settingsOpenAiTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = { enabled = it },
                modifier = Modifier.testTag("openai_enabled_switch")
            )
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            OutlinedTextField(
                value = baseUrl,
                onValueChange = {
                    baseUrl = it
                    if (urlError && validateUrl(it)) urlError = false
                },
                label = { Text(strings.settingsOpenAiUrlLabel) },
                placeholder = { Text("https://api.example.com/v1") },
                singleLine = true,
                isError = urlError,
                supportingText = if (urlError) {
                    { Text(strings.settingsOpenAiUrlError) }
                } else null,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("openai_url_input")
            )

            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text(strings.settingsOpenAiModelLabel) },
                placeholder = { Text("model-id") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("openai_model_input")
            )
        }

        Button(
            onClick = {
                if ((enabled || baseUrl.isNotBlank()) && !validateUrl(baseUrl)) {
                    urlError = true
                } else {
                    urlError = false
                    onSaveEndpoint(enabled, baseUrl, model)
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("save_openai_endpoint_button")
        ) {
            Text(strings.settingsOpenAiSaveEndpoint, style = MaterialTheme.typography.labelLarge)
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (vault.hasOpenAiKey) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = strings.settingsOpenAiKeySavedPrefix,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LtrMonoText(
                        text = vault.openAiMaskedPreview,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (vault.openAiKeyCorrupted) {
                    StatusPill(
                        text = strings.statusCorrupted,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            OutlinedTextField(
                value = keyDraft,
                onValueChange = { keyDraft = it },
                label = { Text(strings.settingsOpenAiKeyLabel) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("openai_key_input")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    if (keyDraft.trim().length >= 6) {
                        onSaveKey(keyDraft.trim())
                        keyDraft = ""
                    }
                },
                enabled = keyDraft.trim().length >= 6,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("save_openai_key_button")
            ) {
                Text(strings.settingsOpenAiSaveKey, style = MaterialTheme.typography.labelLarge)
            }
            if (vault.hasOpenAiKey) {
                OutlinedButton(
                    onClick = onRemoveKey,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("remove_openai_key_button")
                ) {
                    Text(
                        strings.settingsOpenAiRemoveKey,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
