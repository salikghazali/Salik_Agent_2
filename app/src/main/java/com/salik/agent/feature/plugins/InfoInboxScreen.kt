package com.salik.agent.feature.plugins

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.components.GlassCard

// >>>>>>>>>> CHANGE_START: Dedicated Info Inbox plugin hub (never hijacks Settings) >>>>>>>>>>
data class InfoInboxCategoryItem(
    val key: String,
    val titleEn: String,
    val titleUr: String,
    val titleHi: String,
    val descEn: String,
    val descUr: String,
    val descHi: String
) {
    fun title(lang: AppLanguage): String = when (lang) {
        AppLanguage.URDU -> titleUr
        AppLanguage.HINDI -> titleHi
        AppLanguage.ENGLISH -> titleEn
    }

    fun description(lang: AppLanguage): String = when (lang) {
        AppLanguage.URDU -> descUr
        AppLanguage.HINDI -> descHi
        AppLanguage.ENGLISH -> descEn
    }
}

private val DefaultInboxCategories = listOf(
    InfoInboxCategoryItem(
        key = "custom_news",
        titleEn = "Custom News Digests",
        titleUr = "کسٹم خبروں کا خلاصہ",
        titleHi = "कस्टम न्यूज़ सारांश",
        descEn = "Scheduled topic briefings delivered quietly.",
        descUr = "مقررہ وقت پر آپ کے موضوعات کی خبریں۔",
        descHi = "निर्धारित समय पर आपके विषयों की खबरें।"
    ),
    InfoInboxCategoryItem(
        key = "sports_updates",
        titleEn = "Sports Updates",
        titleUr = "کھیلوں کی تازہ ترین",
        titleHi = "स्पोर्ट्स अपडेट",
        descEn = "Match scores, schedules, and key results.",
        descUr = "میچ اسکور، شیڈول اور اہم نتائج۔",
        descHi = "मैच स्कोर, शेड्यूल और मुख्य परिणाम।"
    ),
    InfoInboxCategoryItem(
        key = "artist_updates",
        titleEn = "Artist & Release Alerts",
        titleUr = "فنکار اور نئی ریلیز",
        titleHi = "आर्टिस्ट और नई रिलीज़",
        descEn = "New albums, videos, and followed creator updates.",
        descUr = "نئے البم، ویڈیوز اور فنکاروں کی اپڈیٹس۔",
        descHi = "नए एल्बम, वीडियो और कलाकारों के अपडेट।"
    ),
    InfoInboxCategoryItem(
        key = "sms_bills",
        titleEn = "Bill & Due Reminders",
        titleUr = "بل اور آخری تاریخ یاد دہانی",
        titleHi = "बिल और देय तिथि रिमाइंडर",
        descEn = "Alerts parsed locally from utility and card SMS.",
        descUr = "یوٹیلٹی اور کارڈ ایس ایم ایس سے مقامی یاد دہانیاں۔",
        descHi = "यूटिलिटी और कार्ड एसएमएस से लोकल रिमाइंडर।"
    ),
    InfoInboxCategoryItem(
        key = "sms_travel",
        titleEn = "Travel & PNR Alerts",
        titleUr = "سفر اور پی این آر الرٹس",
        titleHi = "यात्रा और पीएनआर अलर्ट",
        descEn = "Flight, train, and hotel check-in notifications.",
        descUr = "فلائٹ، ٹرین اور ہوٹل چیک ان اطلاعات۔",
        descHi = "फ़्लाइट, ट्रेन और होटल चेक-इन सूचनाएँ।"
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoInboxScreen(
    pluginStore: FcPluginStore,
    language: AppLanguage,
    onBack: () -> Unit
) {
    val mutedKeys by pluginStore.mutedFeedKeys.collectAsStateWithLifecycle()
    val categories = remember { DefaultInboxCategories }
    val titleText = when (language) {
        AppLanguage.URDU -> "انفو ان باکس"
        AppLanguage.HINDI -> "इन्फो इनबॉक्स"
        AppLanguage.ENGLISH -> "Info Inbox"
    }
    val subtitleText = when (language) {
        AppLanguage.URDU -> "اپنی مرضی کے نوٹیفکیشن منتخب کریں۔ یہ آپ کا الگ پلگ ان ہب ہے، سیٹنگز نہیں۔"
        AppLanguage.HINDI -> "अपनी पसंद की सूचनाएँ चुनें। यह आपका अलग प्लगइन हब है, सेटिंग्स नहीं।"
        AppLanguage.ENGLISH -> "Choose which opt-in digests and reminders notify you."
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(titleText) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp).testTag("info_inbox_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = titleText
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("info_inbox_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(bottom = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Inbox,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(categories, key = { it.key }) { cat ->
                val enabled = cat.key !in mutedKeys
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("info_inbox_item_${cat.key}"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cat.title(language),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = cat.description(language),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { pluginStore.toggleFeedMuted(cat.key) },
                            modifier = Modifier.testTag("info_inbox_toggle_${cat.key}")
                        )
                    }
                }
            }
        }
    }
}
// <<<<<<<<<< CHANGE_END <<<<<<<<<<
