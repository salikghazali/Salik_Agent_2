package com.salik.agent.ui.settings

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.GeminiLiveVoice
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.theme.Responsive360Container

/**
 * Dedicated single-purpose screen for "My Personality" so it never opens General settings
 * (language/theme). Keeps persona instructions and a clean shortcut to Voice selection together.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalityScreen(
    preferences: UserPreferences,
    onOpenVoiceSettings: () -> Unit,
    onBack: () -> Unit
) {
    val lang = preferences.language
    val layoutDir = if (lang == AppLanguage.URDU) LayoutDirection.Rtl else LayoutDirection.Ltr
    val title = when (lang) {
        AppLanguage.URDU -> "میری شخصیت"
        AppLanguage.HINDI -> "मेरा व्यक्तित्व"
        AppLanguage.ENGLISH -> "My Personality"
    }
    val selectedVoice = GeminiLiveVoice.fromName(preferences.liveVoiceName)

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
                                .testTag("personality_screen_back")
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
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("personality_screen"),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AssistantPersonaSection(preferences = preferences)

                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = when (lang) {
                                        AppLanguage.URDU -> "آواز کا انتخاب"
                                        AppLanguage.HINDI -> "आवाज़ का चयन"
                                        AppLanguage.ENGLISH -> "Assistant Voice"
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = when (lang) {
                                    AppLanguage.URDU -> "موجودہ آواز: ${selectedVoice.voiceName} (${selectedVoice.genderLabel})"
                                    AppLanguage.HINDI -> "मौजूदा आवाज़: ${selectedVoice.voiceName} (${selectedVoice.genderLabel})"
                                    AppLanguage.ENGLISH -> "Current voice: ${selectedVoice.voiceName} (${selectedVoice.genderLabel})"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = onOpenVoiceSettings,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("personality_open_voice_button")
                            ) {
                                Text(
                                    text = when (lang) {
                                        AppLanguage.URDU -> "آواز اور بول چال کی سیٹنگز کھولیں"
                                        AppLanguage.HINDI -> "आवाज़ और स्पीच सेटिंग्स खोलें"
                                        AppLanguage.ENGLISH -> "Choose Voice & Speech"
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(96.dp))
                }
            }
        }
    }
}
