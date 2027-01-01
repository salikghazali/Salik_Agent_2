package com.salik.agent.ui.chat

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.components.AuroraRobotOrb
import com.salik.agent.ui.components.RobotMood
import com.salik.agent.ui.components.SalikPointerTracker
import com.salik.agent.ui.components.salikLookAtSurface
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.LocalSalikMoodColor

@Composable
internal fun AiAgentHeroEmptyState(
    hasKey: Boolean,
    language: AppLanguage,
    onChipClick: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val glass = LocalGlassTokens.current
    val moodColor = LocalSalikMoodColor.current
    val lookTracker = remember { SalikPointerTracker() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .salikLookAtSurface(lookTracker)
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AuroraRobotOrb(
            size = 152.dp,
            mood = if (hasKey) RobotMood.IDLE else RobotMood.WAITING_APPROVAL
        )
        Spacer(modifier = Modifier.height(20.dp))
        val heroTitle = when (language) {
            AppLanguage.URDU -> buildAnnotatedString {
                append("میں آج آپ کی ")
                withStyle(SpanStyle(color = moodColor.accent)) { append("کیسے مدد") }
                append(" کر سکتا ہوں؟")
            }
            AppLanguage.HINDI -> buildAnnotatedString {
                append("आज मैं आपकी ")
                withStyle(SpanStyle(color = moodColor.accent)) { append("कैसे मदद") }
                append(" करूँ?")
            }
            AppLanguage.ENGLISH -> buildAnnotatedString {
                append("How can I\n")
                withStyle(SpanStyle(color = moodColor.accent)) { append("help you") }
                append(" today?")
            }
        }
        Text(
            text = heroTitle,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Bold,
                lineHeight = 36.sp
            ),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val chips = when (language) {
                AppLanguage.URDU -> listOf("فون کا اسٹیٹس بتائیں", "آج کی خبریں تلاش کریں")
                AppLanguage.HINDI -> listOf("फ़ोन स्टेटस बताएं", "आज की खबरें खोजें")
                AppLanguage.ENGLISH -> listOf("Check phone status", "Search web with sources")
            }
            chips.forEach { label ->
                Surface(
                    onClick = { onChipClick(label) },
                    shape = RoundedCornerShape(999.dp),
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        if (!hasKey) {
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = glass.ctaFill,
                    contentColor = glass.ctaContent
                ),
                modifier = Modifier.heightIn(min = 48.dp).testTag("chat_open_settings_button")
            ) {
                Text(
                    text = when (language) {
                        AppLanguage.URDU -> "مفت AI ڈاؤن لوڈ / کلید شامل کریں"
                        AppLanguage.HINDI -> "मुफ़्त AI डाउनलोड / कुंजी जोड़ें"
                        AppLanguage.ENGLISH -> "Download Free AI / Add Key"
                    },
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
