package com.salik.agent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.salik.agent.SalikApp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.AssistantPersona
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.ui.components.GlassCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantPersonaSection(
    preferences: UserPreferences
) {
    val context = LocalContext.current
    val appGraph = (context.applicationContext as SalikApp).appGraph
    val scope = rememberCoroutineScope()
    val lang = preferences.language

    var nameDraft by remember(preferences.assistantName) { mutableStateOf(preferences.assistantName) }
    var selectedPersona by remember(preferences.persona) { mutableStateOf(preferences.persona) }
    var savedNotice by remember { mutableStateOf(false) }

    GlassCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = when (lang) {
                    AppLanguage.URDU -> "اسسٹنٹ کا نام اور شخصیت"
                    AppLanguage.HINDI -> "असिस्टेंट का नाम और व्यक्तित्व"
                    AppLanguage.ENGLISH -> "Assistant Name & Persona"
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Text(
            text = when (lang) {
                AppLanguage.URDU -> "یہ نام اور لہجہ چیٹ، ایجنٹ ٹاسکس، اور لائیو آواز میں خودکار طور پر شامل ہوتا ہے۔"
                AppLanguage.HINDI -> "यह नाम और लहज़ा चैट, एजेंट टास्क और लाइव वॉइस में अपने-आप लागू होता है।"
                AppLanguage.ENGLISH -> "Applied automatically to Chat, Agent tasks, and Live voice instructions."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = nameDraft,
            onValueChange = {
                nameDraft = it.take(32)
                savedNotice = false
            },
            label = {
                Text(
                    when (lang) {
                        AppLanguage.URDU -> "اسسٹنٹ کا نام"
                        AppLanguage.HINDI -> "असिस्टेंट का नाम"
                        AppLanguage.ENGLISH -> "Assistant Name"
                    }
                )
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("assistant_name_input")
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AssistantPersona.entries.forEach { persona ->
                FilterChip(
                    selected = selectedPersona == persona,
                    onClick = {
                        selectedPersona = persona
                        savedNotice = false
                    },
                    label = {
                        Text(
                            when (lang) {
                                AppLanguage.URDU -> persona.labelUr
                                else -> persona.labelEn
                            }
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("persona_chip_${persona.storageKey}")
                )
            }
        }

        Button(
            onClick = {
                scope.launch {
                    appGraph.settingsRepository.setAssistantPersona(nameDraft, selectedPersona)
                    savedNotice = true
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("save_persona_button")
        ) {
            Text(
                text = when {
                    savedNotice && lang == AppLanguage.URDU -> "محفوظ ہو گیا"
                    savedNotice && lang == AppLanguage.HINDI -> "सहेजा गया"
                    savedNotice -> "Saved"
                    lang == AppLanguage.URDU -> "شخصیت محفوظ کریں"
                    lang == AppLanguage.HINDI -> "व्यक्तित्व सहेजें"
                    else -> "Save Persona"
                }
            )
        }
    }
}
