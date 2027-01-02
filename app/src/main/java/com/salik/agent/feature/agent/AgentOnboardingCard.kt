package com.salik.agent.feature.agent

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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChevronRight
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

// >>>>>>>>>> CHANGE_START: Localized Agent onboarding card with tap-to-run examples >>>>>>>>>>
data class AgentOnboardingExample(
    val title: String,
    val prompt: String
)

internal fun agentOnboardingTitle(language: AppLanguage): String = when (language) {
    AppLanguage.URDU -> "فوری شروع کریں"
    AppLanguage.HINDI -> "जल्दी शुरू करें"
    AppLanguage.ENGLISH -> "Quick Start Examples"
}

internal fun agentOnboardingSubtitle(language: AppLanguage): String = when (language) {
    AppLanguage.URDU -> "ایجنٹ کو چلانے کے لیے کسی بھی مثال پر ٹیپ کریں۔ بھیجنے یا کال سے پہلے اجازت مانگی جائے گی۔"
    AppLanguage.HINDI -> "एजेंट चलाने के लिए किसी भी उदाहरण पर टैप करें। भेजने या कॉल से पहले अनुमति ली जाएगी।"
    AppLanguage.ENGLISH -> "Tap any command to run it right away. Approval is requested only before sending, calling, deleting, or paying."
}

internal fun agentOnboardingExamples(language: AppLanguage): List<AgentOnboardingExample> = when (language) {
    AppLanguage.URDU -> listOf(
        AgentOnboardingExample(
            title = "واٹس ایپ میسج بھیجیں",
            prompt = "واٹس ایپ پر پاپا کو میسج بھیجو سلام"
        ),
        AgentOnboardingExample(
            title = "یوٹیوب پر تلاش کریں",
            prompt = "یوٹیوب پر آج کی خبریں سرچ کرو"
        ),
        AgentOnboardingExample(
            title = "گوگل پر تلاش اور خلاصہ",
            prompt = "گوگل پر دہلی کا موسم سرچ کرو"
        ),
        AgentOnboardingExample(
            title = "فائل تلاش کریں",
            prompt = "فائل ڈھونڈو انوائس"
        )
    )
    AppLanguage.HINDI -> listOf(
        AgentOnboardingExample(
            title = "व्हाट्सएप मैसेज भेजें",
            prompt = "व्हाट्सएप पर पापा को मैसेज भेजो नमस्ते"
        ),
        AgentOnboardingExample(
            title = "यूट्यूब पर खोजें",
            prompt = "यूट्यूब पर आज की खबरें खोजो"
        ),
        AgentOnboardingExample(
            title = "गूगल पर खोजें और सारांश",
            prompt = "गूगल पर दिल्ली का मौसम खोजो"
        ),
        AgentOnboardingExample(
            title = "फ़ाइल खोजें",
            prompt = "फ़ाइल खोजो बिल"
        )
    )
    AppLanguage.ENGLISH -> listOf(
        AgentOnboardingExample(
            title = "Send WhatsApp Message",
            prompt = "Open WhatsApp, search Papa, send message Salam"
        ),
        AgentOnboardingExample(
            title = "Search & Watch on YouTube",
            prompt = "Search today news on YouTube"
        ),
        AgentOnboardingExample(
            title = "Search & Summarize",
            prompt = "Google search Delhi weather today"
        ),
        AgentOnboardingExample(
            title = "Find a File",
            prompt = "Search file invoice"
        )
    )
}

@Composable
fun AgentOnboardingCard(
    language: AppLanguage,
    onRunExample: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val title = remember(language) { agentOnboardingTitle(language) }
    val subtitle = remember(language) { agentOnboardingSubtitle(language) }
    val examples = remember(language) { agentOnboardingExamples(language) }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("agent_onboarding_card"),
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            examples.forEachIndexed { index, example ->
                OutlinedCard(
                    onClick = { onRunExample(example.prompt) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("agent_example_$index")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = example.title,
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = example.prompt,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = example.title,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
// <<<<<<<<<< CHANGE_END <<<<<<<<<<
