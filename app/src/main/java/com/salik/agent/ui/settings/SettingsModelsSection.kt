package com.salik.agent.ui.settings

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
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.salik.agent.data.model.LiveIdleTimeout
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.data.remote.RemoteModelInfo
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.NoticeBanner
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsModelsSection(
    preferences: UserPreferences,
    modelListState: ModelListUiState,
    hasActiveGeminiKey: Boolean,
    onLoadModelsFromApi: () -> Unit,
    onSaveModels: (textModel: String, liveModel: String) -> Unit,
    onResetModels: () -> Unit,
    onSelectTimeout: (LiveIdleTimeout) -> Unit
) {
    val strings = LocalSalikStrings.current
    var textModel by remember { mutableStateOf(preferences.textModel) }
    var liveModel by remember { mutableStateOf(preferences.liveModel) }
    var textExpanded by remember { mutableStateOf(false) }
    var liveExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(preferences.textModel, preferences.liveModel) {
        textModel = preferences.textModel
        liveModel = preferences.liveModel
    }

    val textModelOptions = remember(modelListState.models) {
        val fetched = modelListState.models.filter {
            it.supportsGenerateContent &&
                !com.salik.agent.data.remote.ModelFilter.isDeprecatedOrNonChatModel(it.id) &&
                !com.salik.agent.data.remote.ModelFilter.isLiveModelId(it.id)
        }
        fetched.ifEmpty { com.salik.agent.data.remote.ModelFilter.VERIFIED_GEMINI_TEXT_INFO }
    }
    val liveModelOptions = remember(modelListState.models) {
        val fetched = modelListState.models.filter {
            it.supportsLive &&
                com.salik.agent.data.remote.ModelFilter.isLiveModelId(it.id)
        }
        fetched.ifEmpty { com.salik.agent.data.remote.ModelFilter.VERIFIED_GEMINI_LIVE_INFO }
    }

    GlassCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = strings.settingsModelsTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        OutlinedButton(
            onClick = onLoadModelsFromApi,
            enabled = hasActiveGeminiKey && !modelListState.isLoading,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("load_models_button")
        ) {
            if (modelListState.isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
                Text(
                    text = strings.settingsLoadingModels,
                    modifier = Modifier.padding(start = 8.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = strings.settingsLoadModelsButton,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }

        if (modelListState.error != null) {
            NoticeBanner(
                title = strings.settingsModelsLoadFailed,
                body = modelListState.error,
                isError = true
            )
        } else if (modelListState.models.isNotEmpty()) {
            Text(
                text = String.format(strings.settingsModelsLoadedFormat, modelListState.models.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            ModelDropdownField(
                value = textModel,
                label = strings.settingsTextModelField,
                options = textModelOptions,
                expanded = textExpanded,
                onExpandedChange = { textExpanded = it },
                onValueChange = { textModel = it },
                testTag = "text_model_input"
            )

            ModelDropdownField(
                value = liveModel,
                label = strings.settingsLiveModelField,
                options = liveModelOptions,
                expanded = liveExpanded,
                onExpandedChange = { liveExpanded = it },
                onValueChange = { liveModel = it },
                testTag = "live_model_input"
            )
        }

        Text(
            text = strings.settingsModelsNote,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { onSaveModels(textModel, liveModel) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("save_models_button")
            ) {
                Text(strings.settingsSaveModelsButton, style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = onResetModels,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("reset_models_button")
            ) {
                Text(strings.actionResetDefaults, style = MaterialTheme.typography.labelLarge)
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = strings.settingsIdleTimeoutLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    LiveIdleTimeout.OFF to strings.timeoutOff,
                    LiveIdleTimeout.TWO_MIN to strings.timeout2Min,
                    LiveIdleTimeout.FIVE_MIN to strings.timeout5Min,
                    LiveIdleTimeout.FIFTEEN_MIN to strings.timeout15Min
                ).forEach { (timeout, label) ->
                    FilterChip(
                        selected = preferences.liveIdleTimeout == timeout,
                        onClick = { onSelectTimeout(timeout) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("timeout_${timeout.name.lowercase()}"),
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelDropdownField(
    value: String,
    label: String,
    options: List<RemoteModelInfo>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onValueChange: (String) -> Unit,
    testTag: String
) {
    if (options.isEmpty()) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    } else {
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = onExpandedChange
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(label) },
                singleLine = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryEditable)
                    .fillMaxWidth()
                    .testTag(testTag)
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) }
            ) {
                options.forEach { model ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = model.id,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                )
                                if (model.displayName != model.id) {
                                    Text(
                                        text = model.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        onClick = {
                            onValueChange(model.id)
                            onExpandedChange(false)
                        }
                    )
                }
            }
        }
    }
}
