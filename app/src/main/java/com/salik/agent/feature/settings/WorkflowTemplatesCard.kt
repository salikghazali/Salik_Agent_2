package com.salik.agent.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistAddCheck
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.components.GlassCard

// >>>>>>>>>> CHANGE_START: Ready-made workflow templates card for Settings >>>>>>>>>>
data class WorkflowTemplate(
    val id: String,
    val title: String,
    val stepsSummary: String,
    val sampleCommand: String
)

internal fun workflowTemplatesTitle(language: AppLanguage): String = when (language) {
    AppLanguage.URDU -> "تیار ورک فلو ٹیمپلیٹس"
    AppLanguage.HINDI -> "तैयार वर्कफ़्लो टेम्पलेट"
    AppLanguage.ENGLISH -> "Workflow Templates"
}

internal fun workflowTemplatesSubtitle(language: AppLanguage): String = when (language) {
    AppLanguage.URDU -> "چلانے کے لیے کسی بھی ٹیمپلیٹ پر ٹیپ کریں یا یہی جملہ بولیں۔"
    AppLanguage.HINDI -> "चलाने के लिए किसी भी टेम्पलेट पर टैप करें या यही वाक्य बोलें।"
    AppLanguage.ENGLISH -> "Tap any template to run it now, or speak the exact example phrase."
}

internal fun workflowTemplatesFor(language: AppLanguage): List<WorkflowTemplate> = when (language) {
    AppLanguage.URDU -> listOf(
        WorkflowTemplate(
            id = "wa_message",
            title = "واٹس ایپ میسج بھیجیں",
            stepsSummary = "کھولیں • تلاش کریں • ٹائپ کریں • اجازت کے بعد بھیجیں",
            sampleCommand = "واٹس ایپ پر پاپا کو میسج بھیجو سلام"
        ),
        WorkflowTemplate(
            id = "search_summarize",
            title = "تلاش اور خلاصہ",
            stepsSummary = "گوگل پر تلاش کریں • اہم نکات نکالیں",
            sampleCommand = "گوگل پر آج کی ٹیک خبریں سرچ کرو"
        ),
        WorkflowTemplate(
            id = "sms_reminder",
            title = "ایس ایم ایس سے یاد دہانی",
            stepsSummary = "بل یا ٹکٹ ایس ایم ایس پڑھیں • یاد دہانی بنائیں",
            sampleCommand = "اس مہینے کے بل ایس ایم ایس دکھاؤ اور یاد دہانی لگاؤ"
        ),
        WorkflowTemplate(
            id = "find_file",
            title = "فائل تلاش کریں",
            stepsSummary = "فائل مینیجر میں محفوظ دستاویز تلاش کریں",
            sampleCommand = "فائل ڈھونڈو انوائس"
        )
    )
    AppLanguage.HINDI -> listOf(
        WorkflowTemplate(
            id = "wa_message",
            title = "व्हाट्सएप मैसेज भेजें",
            stepsSummary = "खोलें • खोजें • टाइप करें • अनुमति के बाद भेजें",
            sampleCommand = "व्हाट्सएप पर पापा को मैसेज भेजो नमस्ते"
        ),
        WorkflowTemplate(
            id = "search_summarize",
            title = "खोजें और सारांश",
            stepsSummary = "गूगल पर खोजें • मुख्य बातें निकालें",
            sampleCommand = "गूगल पर आज की टेक खबरें खोजो"
        ),
        WorkflowTemplate(
            id = "sms_reminder",
            title = "एसएमएस से रिमाइंडर",
            stepsSummary = "बिल या टिकट एसएमएस पढ़ें • रिमाइंडर सेट करें",
            sampleCommand = "इस महीने के बिल एसएमएस दिखाओ और रिमाइंडर लगाओ"
        ),
        WorkflowTemplate(
            id = "find_file",
            title = "फ़ाइल खोजें",
            stepsSummary = "फ़ाइल मैनेजर में सेव दस्तावेज़ खोजें",
            sampleCommand = "फ़ाइल खोजो बिल"
        )
    )
    AppLanguage.ENGLISH -> listOf(
        WorkflowTemplate(
            id = "wa_message",
            title = "Send WhatsApp Message",
            stepsSummary = "Open • Search contact • Type • Approve & Send",
            sampleCommand = "Open WhatsApp, search Papa, send message Salam"
        ),
        WorkflowTemplate(
            id = "search_summarize",
            title = "Search & Summarize",
            stepsSummary = "Search Google • Return a short summary",
            sampleCommand = "Google search latest tech news today"
        ),
        WorkflowTemplate(
            id = "sms_reminder",
            title = "Set Reminder from SMS",
            stepsSummary = "Read bill or travel SMS • Add reminder",
            sampleCommand = "Show this month bill SMS and set a reminder"
        ),
        WorkflowTemplate(
            id = "find_file",
            title = "Find File",
            stepsSummary = "Search device storage for a saved document",
            sampleCommand = "Search file invoice"
        )
    )
}

@Composable
fun WorkflowTemplatesCard(
    language: AppLanguage,
    onRunTemplate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val title = remember(language) { workflowTemplatesTitle(language) }
    val subtitle = remember(language) { workflowTemplatesSubtitle(language) }
    val templates = remember(language) { workflowTemplatesFor(language) }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("workflow_templates_card"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlaylistAddCheck,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            templates.forEachIndexed { index, tpl ->
                OutlinedCard(
                    onClick = { onRunTemplate(tpl.sampleCommand) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("workflow_template_$index")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = tpl.title,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = tpl.stepsSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = tpl.sampleCommand,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = tpl.title,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
// <<<<<<<<<< CHANGE_END <<<<<<<<<<
