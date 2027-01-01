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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.salik.agent.data.localai.LocalModelCatalog
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.components.GlassCard
import kotlin.math.roundToInt

private fun tr(lang: AppLanguage, en: String, ur: String, hi: String): String = when (lang) {
    AppLanguage.URDU -> ur
    AppLanguage.HINDI -> hi
    AppLanguage.ENGLISH -> en
}

private fun layoutDirFor(lang: AppLanguage): LayoutDirection =
    if (lang == AppLanguage.URDU) LayoutDirection.Rtl else LayoutDirection.Ltr

/**
 * Synced Continuous Live Voice (Auto-VAD + Hands-Free merged) controls.
 * Localized to Urdu RTL, Hindi (Devanagari), and English.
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
    onOutputTranscriptionChange: (Boolean) -> Unit,
    language: AppLanguage = AppLanguage.ENGLISH
) {
    CompositionLocalProvider(LocalLayoutDirection provides layoutDirFor(language)) {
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
                            text = tr(
                                language,
                                "Continuous Live Voice (Auto-VAD)",
                                "مسلسل لائیو وائس (Auto-VAD)",
                                "निरंतर लाइव वॉइस (Auto-VAD)"
                            ),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = tr(
                                language,
                                "Hands-Free is merged into Gemini Live. Auto-VAD detects start/end of speech and keeps listening after each reply.",
                                "ہینڈز فری کو Gemini Live میں ضم کر دیا گیا ہے۔ Auto-VAD گفتگو کا آغاز اور اختتام خودکار طریقے سے پہچانتا ہے۔",
                                "हैंड्स-फ़्री को Gemini Live में मिला दिया गया है। Auto-VAD बोलने की शुरुआत और अंत को स्वतः पहचानता है।"
                            ),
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
                    text = tr(language, "VAD Start Sensitivity", "VAD آغاز کی حساسیت", "VAD शुरुआत संवेदनशीलता"),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsSyncSpec.vadStartOptions.forEach { (value, label) ->
                        val localizedLabel = if (label == "HIGH") {
                            tr(language, "HIGH", "زیادہ", "अधिक")
                        } else {
                            tr(language, "LOW", "کم", "कम")
                        }
                        FilterChip(
                            selected = syncState.vadStartSensitivity == value,
                            onClick = { onVadStartChange(value) },
                            label = { Text(localizedLabel, maxLines = 1, softWrap = false) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sync_vad_start_${label.lowercase()}")
                        )
                    }
                }

                Text(
                    text = tr(language, "VAD End Sensitivity", "VAD اختتام کی حساسیت", "VAD अंत संवेदनशीलता"),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsSyncSpec.vadEndOptions.forEach { (value, label) ->
                        val localizedLabel = if (label == "HIGH") {
                            tr(language, "HIGH", "زیادہ", "अधिक")
                        } else {
                            tr(language, "LOW", "کم", "कम")
                        }
                        FilterChip(
                            selected = syncState.vadEndSensitivity == value,
                            onClick = { onVadEndChange(value) },
                            label = { Text(localizedLabel, maxLines = 1, softWrap = false) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sync_vad_end_${label.lowercase()}")
                        )
                    }
                }

                Column {
                    Text(
                        text = tr(
                            language,
                            "Silence Duration: ${syncState.vadSilenceDurationMs} ms",
                            "خاموشی کا وقفہ: ${syncState.vadSilenceDurationMs} ms",
                            "मौन अवधि: ${syncState.vadSilenceDurationMs} ms"
                        ),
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
                    title = tr(language, "Input Transcription (Live Captions)", "آپ کی آواز کے لائیو کیپشن", "आपकी आवाज़ के लाइव कैप्शन"),
                    subtitle = tr(language, "Stream live captions for your spoken words.", "آپ کے بولے گئے الفاظ کے لائیو کیپشن دکھائیں۔", "आपके बोले गए शब्दों के लाइव कैप्शन दिखाएं।"),
                    checked = syncState.inputTranscriptionEnabled,
                    testTag = "sync_input_transcription_switch",
                    onCheckedChange = onInputTranscriptionChange
                )
                SyncToggleRow(
                    title = tr(language, "Output Transcription (Live Captions)", "AI جوابات کے لائیو کیپشن", "AI जवाबों के लाइव कैप्शन"),
                    subtitle = tr(language, "Stream live captions for AI replies.", "AI کے جوابات کے لائیو کیپشن دکھائیں۔", "AI के जवाबों के लाइव कैप्शन दिखाएं।"),
                    checked = syncState.outputTranscriptionEnabled,
                    testTag = "sync_output_transcription_switch",
                    onCheckedChange = onOutputTranscriptionChange
                )
            }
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
    onFallbackModelChange: (String) -> Unit,
    language: AppLanguage = AppLanguage.ENGLISH
) {
    var fallbackMenuExpanded by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalLayoutDirection provides layoutDirFor(language)) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("synced_local_engine_tuning_card"),
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = tr(
                        language,
                        "Local Model Engine Tuning (DeepSeek / Qwen)",
                        "لوکل ماڈل انجن ٹیوننگ (DeepSeek / Qwen)",
                        "लोकल मॉडल इंजन ट्यूनिंग (DeepSeek / Qwen)"
                    ),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                SyncToggleRow(
                    title = tr(language, "Reasoning Filter (<think> strip)", "سوچ فلٹر (<think> چھپائیں)", "तर्क फ़िल्टर (<think> हटाएं)"),
                    subtitle = tr(
                        language,
                        "Hide raw <think> tags and auto-retry once if only thinking tokens were emitted.",
                        "خام <think> ٹیگز چھپائیں اور خالی جواب پر خودکار دوبارہ کوشش کریں۔",
                        "कच्चे <think> टैग छिपाएं और केवल तर्क आने पर स्वतः पुनः प्रयास करें।"
                    ),
                    checked = syncState.localReasoningFilterEnabled,
                    testTag = "sync_local_reasoning_filter_switch",
                    onCheckedChange = onReasoningFilterChange
                )
                Column {
                    Text(
                        text = tr(language, "Max Tokens: ${syncState.localMaxTokens}", "زیادہ سے زیادہ ٹوکن: ${syncState.localMaxTokens}", "अधिकतम टोकन: ${syncState.localMaxTokens}"),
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
                        text = tr(language, "Context Size: ${syncState.localContextSize}", "سیاق کا سائز: ${syncState.localContextSize}", "संदर्भ आकार: ${syncState.localContextSize}"),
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
                        text = tr(
                            language,
                            "Temperature: ${"%.2f".format(syncState.localTemperature)}",
                            "ٹمپریچر: ${"%.2f".format(syncState.localTemperature)}",
                            "टेम्परेचर: ${"%.2f".format(syncState.localTemperature)}"
                        ),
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
                        text = tr(
                            language,
                            "Top-P: ${"%.2f".format(syncState.localTopP)}",
                            "Top-P: ${"%.2f".format(syncState.localTopP)}",
                            "Top-P: ${"%.2f".format(syncState.localTopP)}"
                        ),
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
                    title = tr(language, "Show Reasoning in Chat", "چیٹ میں سوچ کا حصہ دکھائیں", "चैट में तर्क दिखाएं"),
                    subtitle = tr(
                        language,
                        "Optional toggle to inspect separated reasoning text.",
                        "الگ شدہ سوچ کو دیکھنے کے لیے اختیاری ٹوگل۔",
                        "अलग किए गए तर्क को देखने के लिए वैकल्पिक टॉगल।"
                    ),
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
                            text = tr(language, "Fallback Local Model", "متبادل لوکل ماڈل", "फ़ॉलबैक लोकल मॉडल"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = tr(
                                language,
                                "Stop tokens: <|im_end|>, <|endoftext|>",
                                "اسٹاپ ٹوکنز: <|im_end|>, <|endoftext|>",
                                "स्टॉप टोकन: <|im_end|>, <|endoftext|>"
                            ),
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
}

@Composable
fun UniversalMobileControlCard(
    accessibilityEnabled: Boolean,
    syncState: SettingsSyncState,
    onUniversalUiEngineChange: (Boolean) -> Unit,
    onWhatsAppFallbackChange: (Boolean) -> Unit,
    onContinuousLiveVadChange: (Boolean) -> Unit,
    onTogglePackage: (String, Boolean) -> Unit,
    language: AppLanguage = AppLanguage.ENGLISH
) {
    val context = LocalContext.current
    CompositionLocalProvider(LocalLayoutDirection provides layoutDirFor(language)) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("synced_universal_mobile_control_card"),
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = tr(language, "Universal Super Agent (All Apps)", "یونیورسل سپر ایجنٹ (تمام ایپس)", "यूनिवर्सल सुपर एजेंट (सभी ऐप)"),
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
                            text = if (accessibilityEnabled) {
                                tr(language, "Accessibility Service: Connected", "ایکسیسبیلٹی سروس: منسلک", "एक्सेसिबिलिटी सेवा: जुड़ी हुई")
                            } else {
                                tr(language, "Accessibility Service: Disabled", "ایکسیسبیلٹی سروس: بند", "एक्सेसिबिलिटी सेवा: बंद")
                            },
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
                                Text(
                                    text = tr(language, "Open Accessibility Settings", "ایکسیسبیلٹی سیٹنگز کھولیں", "एक्सेसिबिलिटी सेटिंग्स खोलें"),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                SyncToggleRow(
                    title = tr(language, "Universal Screen Understanding", "یونیورسل اسکرین فہم", "यूनिवर्सल स्क्रीन समझ"),
                    subtitle = tr(
                        language,
                        "Control any app via live Accessibility trees and safe polling.",
                        "لائیو ایکسیسبیلٹی کے ذریعے کسی بھی ایپ کو محفوظ طریقے سے کنٹرول کریں۔",
                        "लाइव एक्सेसिबिलिटी द्वारा किसी भी ऐप को सुरक्षित रूप से नियंत्रित करें।"
                    ),
                    checked = syncState.universalUiEngineEnabled,
                    testTag = "sync_universal_engine_switch",
                    onCheckedChange = onUniversalUiEngineChange
                )
                SyncToggleRow(
                    title = tr(language, "WhatsApp Smart Search Fallback", "واٹس ایپ اسمارٹ سرچ متبادل", "व्हाट्सऐप स्मार्ट खोज फ़ॉलबैक"),
                    subtitle = tr(
                        language,
                        "Guard against Meta AI redirect and retry via toolbar search icon.",
                        "Meta AI ری ڈائریکٹ سے بچائیں اور ٹول بار سرچ آئیکن استعمال کریں۔",
                        "Meta AI रीडायरेक्ट से बचें और टूलबार खोज आइकन का उपयोग करें।"
                    ),
                    checked = syncState.whatsAppSmartSearchFallback,
                    testTag = "sync_whatsapp_fallback_switch",
                    onCheckedChange = onWhatsAppFallbackChange
                )
                SyncToggleRow(
                    title = tr(language, "Auto-VAD Continuous Listening", "Auto-VAD مسلسل سننا", "Auto-VAD निरंतर सुनना"),
                    subtitle = tr(
                        language,
                        "Single merged voice mode for hands-free agent control.",
                        "ہینڈز فری ایجنٹ کنٹرول کے لیے واحد ضم شدہ وائس موڈ۔",
                        "हैंड्स-फ़्री एजेंट नियंत्रण के लिए एकीकृत वॉइस मोड।"
                    ),
                    checked = syncState.continuousLiveVadEnabled,
                    testTag = "sync_mobile_auto_vad_switch",
                    onCheckedChange = onContinuousLiveVadChange
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = tr(language, "Allowed Apps for Automation", "آٹومیشن کے لیے منظور شدہ ایپس", "ऑटोमेशन के लिए अनुमत ऐप"),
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
                    text = tr(language, "Approval-Required Actions", "منظوری کی متقاضی کارروائیاں", "स्वीकृति आवश्यक कार्य"),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                SettingsSyncSpec.approvalRequiredActions.forEach { action ->
                    Text(
                        text = tr(language, "Protected: $action", "محفوظ: $action", "सुरक्षित: $action"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private data class SyncedPluginEntry(val id: String, val en: String, val ur: String, val hi: String)

private val SYNCED_PLUGIN_ENTRIES = listOf(
    SyncedPluginEntry("custom_news", "Custom News", "کسٹم خبریں", "कस्टम न्यूज़"),
    SyncedPluginEntry("sports_updates", "Sports updates", "کھیل اپڈیٹس", "स्पोर्ट्स अपडेट"),
    SyncedPluginEntry("artist_updates", "Artist updates", "فنکار اپڈیٹس", "आर्टिस्ट अपडेट"),
    SyncedPluginEntry("travel_plans", "Travel plans", "سفر کے منصوبے", "यात्रा योजना"),
    SyncedPluginEntry("mail_connector", "Mail connector", "میل کنیکٹر", "मेल कनेक्टर"),
    SyncedPluginEntry("calendar", "Calendar", "کیلنڈر", "कैलेंडर"),
    SyncedPluginEntry("voice_notes", "Voice Notes", "وائس نوٹس", "वॉइस नोट्स")
)

@Composable
fun SyncedPluginsFeedsCard(
    enabledPluginIds: Set<String>,
    pinnedPluginIds: Set<String>,
    onToggleEnabled: (String) -> Unit,
    onTogglePinnedOnHome: (String, Boolean) -> Unit,
    language: AppLanguage = AppLanguage.ENGLISH
) {
    CompositionLocalProvider(LocalLayoutDirection provides layoutDirFor(language)) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("synced_plugins_feeds_card"),
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = tr(language, "Plugins & Feeds", "پلگ انز اور فیڈز", "प्लगइन्स और फ़ीड्स"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = tr(
                        language,
                        "Toggle each plugin and optionally pin it to your clean Home screen.",
                        "ہر پلگ ان کو آن/آف کریں اور چاہیں تو ہوم اسکرین پر شارٹ کٹ پن کریں۔",
                        "प्रत्येक प्लगइन चालू/बंद करें और चाहें तो होम स्क्रीन पर पिन करें।"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SYNCED_PLUGIN_ENTRIES.forEachIndexed { idx, plugin ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SyncToggleRow(
                            title = tr(language, plugin.en, plugin.ur, plugin.hi),
                            subtitle = tr(language, "Enable plugin", "پلگ ان فعال کریں", "प्लगइन सक्षम करें"),
                            checked = plugin.id in enabledPluginIds,
                            testTag = "sync_plugin_enable_${plugin.id}",
                            onCheckedChange = { onToggleEnabled(plugin.id) }
                        )
                        SyncToggleRow(
                            title = tr(language, "Show on Home", "ہوم پر دکھائیں", "होम पर दिखाएं"),
                            subtitle = tr(language, "Default off to keep Home minimal", "ہوم سادہ رکھنے کے لیے بطور ڈیفالٹ بند", "होम सरल रखने के लिए डिफ़ॉल्ट रूप से बंद"),
                            checked = plugin.id in pinnedPluginIds,
                            testTag = "sync_plugin_home_${plugin.id}",
                            onCheckedChange = { onTogglePinnedOnHome(plugin.id, it) }
                        )
                    }
                }
            }
        }
    }
}

private data class SecurityGateItem(
    val enName: String,
    val urName: String,
    val hiName: String,
    val enDesc: String,
    val urDesc: String,
    val hiDesc: String
)

private val ACTIVE_SECURITY_GATES = listOf(
    SecurityGateItem(
        "Approval Hash Invalidation", "منظوری ہیش کی توثیق", "स्वीकृति हैश सत्यापन",
        "Approved actions become invalid immediately if arguments or context change.",
        "اگر پیرامیٹر تبدیل ہو جائیں تو منظور شدہ کارروائی فوراً منسوخ ہو جاتی ہے۔",
        "पैरामीटर बदलने पर स्वीकृत कार्य तुरंत अमान्य हो जाता है।"
    ),
    SecurityGateItem(
        "Idempotent Send / Evidence Requirement", "محفوظ ارسال / ثبوت کی شرط", "सुरक्षित प्रेषण / प्रमाण शर्त",
        "External messages require explicit confirmation and verified execution evidence.",
        "بیرونی پیغامات کے لیے واضح منظوری اور تصدیقی ثبوت ضروری ہے۔",
        "बाहरी संदेशों के लिए स्पष्ट पुष्टि और सत्यापित प्रमाण आवश्यक है।"
    ),
    SecurityGateItem(
        "DNS Rebinding Guard", "DNS ری بائنڈنگ تحفظ", "DNS रीबाइंडिंग सुरक्षा",
        "Blocks private, loopback, link-local, and SSRF-resolved IP ranges.",
        "نجی، لوپ بیک اور SSRF خطرناک IP رینجز کو روکتا ہے۔",
        "निजी, लूपबैक और SSRF IP रेंज को रोकता है।"
    ),
    SecurityGateItem(
        "Path Traversal / ZIP Slip Guard", "پاتھ ٹریورسل / ZIP سلپ تحفظ", "पाथ ट्रैवर्सल / ZIP स्लिप सुरक्षा",
        "Canonicalizes workspace and archive extraction paths to block '../' escapes.",
        "فائل اور ZIP نکالتے وقت '../' حملوں کو روکتا ہے۔",
        "फ़ाइल और ZIP निकालते समय '../' हमलों को रोकता है।"
    ),
    SecurityGateItem(
        "Project-Scoped Memory Isolation", "پروجیکٹ پر مبنی میموری علیحدگی", "प्रोजेक्ट-आधारित मेमोरी अलगाव",
        "Isolates stored memory records per project namespace.",
        "ہر پروجیکٹ کی میموری کو الگ رکھتا ہے۔",
        "प्रत्येक प्रोजेक्ट की मेमोरी को अलग रखता है।"
    ),
    SecurityGateItem(
        "Stale Snapshot Guard", "پرانے اسنیپ شاٹ سے تحفظ", "पुराने स्नैपशॉट से सुरक्षा",
        "Tracks Accessibility snapshot versions before executing mutating actions.",
        "تبدیلی کرنے سے پہلے اسکرین اسنیپ شاٹ کی تازگی چیک کرتا ہے۔",
        "बदलाव करने से पहले स्क्रीन स्नैपशॉट की ताज़गी जांचता है।"
    )
)

@Composable
fun SecurityGatesStatusCard(
    language: AppLanguage = AppLanguage.ENGLISH
) {
    CompositionLocalProvider(LocalLayoutDirection provides layoutDirFor(language)) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("synced_security_gates_card"),
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = tr(language, "Active Security Gates", "فعال حفاظتی گیٹس", "सक्रिय सुरक्षा गेट"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = tr(
                        language,
                        "Always-on protections synced across Accessibility automation, file tools, and network calls.",
                        "ایکسیسبیلٹی آٹومیشن، فائل ٹولز اور نیٹ ورک کالز پر مستقل حفاظتی تحفظات۔",
                        "एक्सेसिबिलिटी ऑटोमेशन, फ़ाइल टूल और नेटवर्क कॉल पर निरंतर सुरक्षा।"
                    ),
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
                                text = tr(language, gate.enName, gate.urName, gate.hiName),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = tr(language, gate.enDesc, gate.urDesc, gate.hiDesc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                        ) {
                            Text(
                                text = tr(language, "Active", "فعال", "सक्रिय"),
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
