package com.salik.agent.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.salik.agent.ui.components.SalikMiniAvatar
import com.salik.agent.ui.theme.FcColors
import com.salik.agent.ui.theme.FoneClawTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AskFoneClawSheet(
    contextLabel: String,
    contextSummary: String,
    onAsk: suspend (prompt: String) -> String,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    FoneClawTheme {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = FcColors.BgAlt,
            contentColor = FcColors.TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .testTag("ask_foneclaw_sheet")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SalikMiniAvatar(size = 36.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ask FoneClaw",
                            color = FcColors.TextPrimary,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Context-aware assistant for $contextLabel",
                            color = FcColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = FcColors.SurfaceVariant
                    ) {
                        Text(
                            text = contextLabel,
                            color = FcColors.Accent,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (contextSummary.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = contextSummary.take(180),
                        color = FcColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(FcColors.Surface, RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text("Ask about $contextLabel...") },
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ask_foneclaw_input")
                )

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        val trimmed = question.trim()
                        if (trimmed.isNotEmpty() && !loading) {
                            loading = true
                            scope.launch {
                                answer = onAsk(trimmed)
                                loading = false
                            }
                        }
                    },
                    enabled = question.isNotBlank() && !loading,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FcColors.Accent,
                        contentColor = FcColors.OnAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("ask_foneclaw_submit")
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            color = FcColors.OnAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.height(18.dp).width(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (loading) "Thinking..." else "Ask")
                }

                if (!answer.isNullOrBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = FcColors.Surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ask_foneclaw_answer")
                    ) {
                        Text(
                            text = answer!!,
                            color = FcColors.TextPrimary,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
