package com.salik.agent.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.theme.Responsive360Container

data class ModelOption(
    val id: String,
    val displayName: String,
    val subtitle: String = "",
    val isLocal: Boolean,
    val isInstalled: Boolean,
    val supportsLive: Boolean = false
)

/**
 * Dedicated single-purpose Model Selection screen (Cloud + Local On-Device).
 * Localized to Urdu RTL, Hindi (Devanagari), and English.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelSelectionScreen(
    cloudModels: List<ModelOption>,
    localModels: List<ModelOption>,
    selectedModelId: String,
    onSelectModel: (ModelOption) -> Unit,
    onBack: () -> Unit = {},
    language: AppLanguage = AppLanguage.ENGLISH
) {
    val layoutDir = if (language == AppLanguage.URDU) LayoutDirection.Rtl else LayoutDirection.Ltr
    val title = when (language) {
        AppLanguage.URDU -> "ماڈل کا انتخاب"
        AppLanguage.HINDI -> "मॉडल चयन"
        AppLanguage.ENGLISH -> "Model Selection"
    }
    val cloudHeading = when (language) {
        AppLanguage.URDU -> "کلاؤڈ ماڈلز"
        AppLanguage.HINDI -> "क्लाउड मॉडल"
        AppLanguage.ENGLISH -> "Cloud Models"
    }
    val localHeading = when (language) {
        AppLanguage.URDU -> "آن ڈیوائس (آف لائن) ماڈلز"
        AppLanguage.HINDI -> "ऑन-डिवाइस (ऑफ़लाइन) मॉडल"
        AppLanguage.ENGLISH -> "On-Device (Offline) Models"
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("model_selection_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                )
            }
        ) { padding ->
            Responsive360Container(modifier = Modifier.padding(padding)) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("model_selection_screen"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Text(
                            text = cloudHeading,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    items(cloudModels, key = { it.id }) { model ->
                        ModelSelectionRow(
                            model = model,
                            selected = model.id == selectedModelId,
                            language = language,
                            onSelect = onSelectModel
                        )
                    }
                    item {
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = localHeading,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    items(localModels, key = { it.id }) { model ->
                        ModelSelectionRow(
                            model = model,
                            selected = model.id == selectedModelId,
                            language = language,
                            onSelect = onSelectModel
                        )
                    }
                    item {
                        Spacer(Modifier.height(96.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelSelectionRow(
    model: ModelOption,
    selected: Boolean,
    language: AppLanguage,
    onSelect: (ModelOption) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("model_option_${model.id}")
    ) {
        ListItem(
            headlineContent = {
                Text(
                    text = model.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            supportingContent = {
                val statusLabel = when {
                    model.isLocal && !model.isInstalled -> when (language) {
                        AppLanguage.URDU -> "ڈاؤن لوڈ نہیں ہوا · AI ماڈلز میں ڈاؤن لوڈ کریں"
                        AppLanguage.HINDI -> "डाउनलोड नहीं हुआ · AI मॉडल में डाउनलोड करें"
                        AppLanguage.ENGLISH -> "Not downloaded · Download in AI Models"
                    }
                    model.isLocal -> when (language) {
                        AppLanguage.URDU -> "انسٹال شدہ · آف لائن دستیاب"
                        AppLanguage.HINDI -> "इंस्टॉल किया गया · ऑफ़लाइन तैयार"
                        AppLanguage.ENGLISH -> "Installed · Offline ready"
                    }
                    model.supportsLive -> when (language) {
                        AppLanguage.URDU -> "کلاؤڈ · لائیو وائس سپورٹڈ"
                        AppLanguage.HINDI -> "क्लाउड · लाइव वॉइस समर्थित"
                        AppLanguage.ENGLISH -> "Cloud · Live Voice Supported"
                    }
                    else -> when (language) {
                        AppLanguage.URDU -> "کلاؤڈ"
                        AppLanguage.HINDI -> "क्लाउड"
                        AppLanguage.ENGLISH -> "Cloud"
                    }
                }
                Column {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (model.subtitle.isNotBlank()) {
                        Text(
                            text = model.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            trailingContent = {
                RadioButton(
                    selected = selected,
                    onClick = { onSelect(model) }
                )
            },
            modifier = Modifier
                .heightIn(min = 56.dp)
                .clickable { onSelect(model) }
        )
    }
}

/**
 * Dedicated Offline Models screen where users download, pause, resume, import, delete,
 * and activate on-device models directly. Cloud models & API keys live in AI Services.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineModelsScreen(
    preferences: com.salik.agent.data.model.UserPreferences,
    onOpenCloudServices: () -> Unit,
    onBack: () -> Unit,
    language: AppLanguage = preferences.language
) {
    val layoutDir = if (language == AppLanguage.URDU) LayoutDirection.Rtl else LayoutDirection.Ltr
    val title = when (language) {
        AppLanguage.URDU -> "آف لائن ماڈلز"
        AppLanguage.HINDI -> "ऑफ़लाइन मॉडल"
        AppLanguage.ENGLISH -> "Offline Models"
    }
    val cloudHint = when (language) {
        AppLanguage.URDU -> "کلاؤڈ API کیز اور ماڈل کا انتخاب AI سروسز میں دستیاب ہے۔"
        AppLanguage.HINDI -> "क्लाउड API कुंजी और मॉडल चयन AI सेवाएँ में उपलब्ध है।"
        AppLanguage.ENGLISH -> "Cloud API keys and cloud model selection live inside AI Services."
    }
    val cloudButtonLabel = when (language) {
        AppLanguage.URDU -> "AI سروسز اور کلاؤڈ ماڈلز کھولیں"
        AppLanguage.HINDI -> "AI सेवाएँ और क्लाउड मॉडल खोलें"
        AppLanguage.ENGLISH -> "Open AI Services & Cloud Models"
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("offline_models_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                )
            }
        ) { padding ->
            Responsive360Container(modifier = Modifier.padding(padding)) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("offline_models_screen"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        com.salik.agent.ui.settings.FreeOfflineModelsSection(preferences = preferences)
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = cloudHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                androidx.compose.material3.OutlinedButton(
                                    onClick = onOpenCloudServices,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("offline_models_open_services")
                                ) {
                                    Text(
                                        text = cloudButtonLabel,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Spacer(Modifier.height(96.dp))
                    }
                }
            }
        }
    }
}

