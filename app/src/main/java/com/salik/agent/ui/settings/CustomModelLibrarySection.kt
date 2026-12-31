package com.salik.agent.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.SalikApp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.LtrMonoText
import com.salik.agent.ui.components.StatusPill
import kotlinx.coroutines.launch

@Composable
fun CustomModelLibrarySection(
    preferences: UserPreferences,
    validateUrl: (String) -> Boolean
) {
    val context = LocalContext.current
    val appGraph = (context.applicationContext as SalikApp).appGraph
    val scope = rememberCoroutineScope()
    val isUr = preferences.language == AppLanguage.URDU

    val customModels by appGraph.workspaceRepository.customModelsFlow.collectAsStateWithLifecycle(emptyList())

    var displayName by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("") }
    var modelId by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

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
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = if (isUr) "لامحدود کسٹم ماڈل لائبریری" else "Custom Model Library",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            StatusPill(
                text = if (isUr) "${customModels.size} محفوظ · لامحدود" else "${customModels.size} saved · unlimited",
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }

        Text(
            text = if (isUr) {
                "OpenAI-compatible HTTPS ماڈلز (OpenRouter, Groq, DeepSeek وغیرہ) انکرپٹڈ API key کے ساتھ محفوظ کریں اور ایک ٹیپ میں استعمال کریں۔"
            } else {
                "Save unlimited OpenAI-compatible HTTPS endpoints with optional encrypted API keys and switch with one tap."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = displayName,
            onValueChange = { displayName = it },
            label = { Text(if (isUr) "نام (مثلاً DeepSeek R1)" else "Display Name (e.g. DeepSeek R1)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("custom_model_name_input")
        )
        OutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            label = { Text(if (isUr) "HTTPS Base URL" else "Base URL (https://...)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("custom_model_url_input")
        )
        OutlinedTextField(
            value = modelId,
            onValueChange = { modelId = it },
            label = { Text(if (isUr) "Model ID" else "Model ID") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("custom_model_id_input")
        )
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text(if (isUr) "API Key (اختیاری، انکرپٹڈ)" else "API Key (optional, encrypted)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("custom_model_key_input")
        )

        Button(
            onClick = {
                val trimmedUrl = baseUrl.trim()
                if (!validateUrl(trimmedUrl)) {
                    isError = true
                    feedback = if (isUr) "برائے مہربانی درست https:// URL درج کریں۔" else "Enter a valid https:// base URL."
                    return@Button
                }
                if (modelId.isBlank()) {
                    isError = true
                    feedback = if (isUr) "Model ID ضروری ہے۔" else "Model ID is required."
                    return@Button
                }
                scope.launch {
                    val hasKey = apiKey.trim().length >= 6
                    val saved = appGraph.workspaceRepository.saveCustomModel(
                        displayName = displayName,
                        baseUrl = trimmedUrl,
                        modelId = modelId,
                        hasCustomKey = hasKey
                    )
                    if (hasKey) {
                        appGraph.keyVaultRepository.saveCustomModelKey(saved.id, apiKey)
                    }
                    displayName = ""
                    baseUrl = ""
                    modelId = ""
                    apiKey = ""
                    isError = false
                    feedback = if (isUr) "ماڈل محفوظ ہو گیا۔" else "Saved ${saved.displayName}."
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("add_custom_model_button")
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                text = if (isUr) "ماڈل محفوظ کریں" else "Save Custom Model",
                modifier = Modifier.padding(start = 6.dp)
            )
        }

        if (feedback.isNotBlank()) {
            Text(
                text = feedback,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        }

        if (customModels.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                customModels.forEach { entry ->
                    val isActive = preferences.openAiEnabled &&
                        preferences.openAiBaseUrl.equals(entry.baseUrl, ignoreCase = true) &&
                        preferences.openAiModel == entry.modelId
                    Surface(
                        modifier = Modifier.fillMaxWidth().testTag("custom_model_card_${entry.id}"),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(
                            1.dp,
                            if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = entry.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isActive) {
                                    StatusPill(
                                        text = if (isUr) "فعال" else "Active",
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            LtrMonoText(
                                text = "${entry.modelId} · ${entry.baseUrl}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            appGraph.settingsRepository.setOpenAiEndpoint(
                                                enabled = true,
                                                baseUrl = entry.baseUrl,
                                                model = entry.modelId
                                            )
                                            if (entry.hasCustomKey) {
                                                appGraph.keyVaultRepository.getDecryptedCustomModelKey(entry.id)
                                                    .getOrNull()
                                                    ?.let { key ->
                                                        appGraph.keyVaultRepository.saveOpenAiKey(key)
                                                    }
                                            }
                                            isError = false
                                            feedback = if (isUr) "${entry.displayName} اب فعال ہے۔" else "Switched active fallback to ${entry.displayName}."
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("use_custom_model_${entry.id}")
                                ) {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (isUr) "ابھی استعمال کریں" else "Use Now",
                                        modifier = Modifier.padding(start = 4.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            appGraph.keyVaultRepository.removeCustomModelKey(entry.id)
                                            appGraph.workspaceRepository.deleteCustomModel(entry.id)
                                        }
                                    },
                                    modifier = Modifier.testTag("delete_custom_model_${entry.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = if (isUr) "حذف کریں" else "Delete model",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
