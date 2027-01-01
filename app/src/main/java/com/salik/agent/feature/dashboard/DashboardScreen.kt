package com.salik.agent.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.domain.engine.PermissionSnapshot
import com.salik.agent.ui.theme.Responsive360Container

data class DashboardTaskUi(
    val id: String,
    val title: String,
    val status: String,
    val stepsSummary: String
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    activeSection: DashboardSection,
    progressPercent: Int,
    steps: List<LiveStepUi>,
    permissions: PermissionSnapshot = PermissionSnapshot(),
    language: AppLanguage = AppLanguage.ENGLISH,
    runningTasks: List<DashboardTaskUi> = emptyList(),
    onSelectSection: (DashboardSection) -> Unit = {},
    onPause: () -> Unit,
    onStop: () -> Unit
) {
    val safePercent = progressPercent.coerceIn(0, 100)
    val sectionLabel = activeSection.titleFor(language)
    val progressLabel = when (language) {
        AppLanguage.URDU -> "حقیقی پیش رفت: $safePercent%"
        AppLanguage.HINDI -> "वास्तविक प्रगति: $safePercent%"
        AppLanguage.ENGLISH -> "Real Progress: $safePercent%"
    }
    val pauseLabel = when (language) {
        AppLanguage.URDU -> "وقفہ"
        AppLanguage.HINDI -> "रोकें"
        AppLanguage.ENGLISH -> "Pause"
    }
    val stopLabel = when (language) {
        AppLanguage.URDU -> "منسوخ کریں"
        AppLanguage.HINDI -> "रद्द करें"
        AppLanguage.ENGLISH -> "Stop / Cancel"
    }
    val traceTitle = when (language) {
        AppLanguage.URDU -> "لائیو ایجنٹ ٹریس ٹائم لائن"
        AppLanguage.HINDI -> "लाइव एजेंट ट्रेस टाइमलाइन"
        AppLanguage.ENGLISH -> "Live Agent Trace Timeline"
    }

    Responsive360Container {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("blueprint_dashboard_screen"),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = sectionLabel,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("dashboard_section_title")
                )
            }

            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(DashboardSection.entries, key = { it.name }) { section ->
                        FilterChip(
                            selected = section == activeSection,
                            onClick = { onSelectSection(section) },
                            label = {
                                Text(
                                    text = if (language == AppLanguage.URDU) section.titleUr else section.titleEn,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dashboard_tab_${section.name.lowercase()}")
                        )
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_progress_card"),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = progressLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.testTag("dashboard_progress_label")
                        )
                        LinearProgressIndicator(
                            progress = { safePercent / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PermissionPill("Access", permissions.accessibilityGranted, "dash_perm_access")
                            PermissionPill("Overlay", permissions.overlayGranted, "dash_perm_overlay")
                            PermissionPill("Mic", permissions.micGranted, "dash_perm_mic")
                            PermissionPill("Notif", permissions.notificationsGranted, "dash_perm_notif")
                        }
                    }
                }
            }

            if (activeSection == DashboardSection.TASK_CENTER) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_task_center_section"),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = when (language) {
                                    AppLanguage.URDU -> "چلنے والے آٹومیشن ٹاسکس (${runningTasks.size})"
                                    AppLanguage.HINDI -> "चल रहे ऑटोमेशन कार्य (${runningTasks.size})"
                                    AppLanguage.ENGLISH -> "Running Automation Tasks (${runningTasks.size})"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (runningTasks.isEmpty()) {
                                Text(
                                    text = when (language) {
                                        AppLanguage.URDU -> "اس وقت کوئی فعال آٹومیشن ٹاسک نہیں چل رہا۔"
                                        AppLanguage.HINDI -> "इस समय कोई सक्रिय ऑटोमेशन कार्य नहीं चल रहा है।"
                                        AppLanguage.ENGLISH -> "No automation tasks are currently running."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("dashboard_task_center_empty")
                                )
                            } else {
                                runningTasks.forEach { task ->
                                    ListItem(
                                        headlineContent = {
                                            Text(
                                                text = task.title,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        supportingContent = {
                                            Text(
                                                text = task.stepsSummary,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        },
                                        trailingContent = {
                                            Text(
                                                text = task.status,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        modifier = Modifier.testTag("dashboard_running_task_${task.id}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = traceTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (steps.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = when (language) {
                                AppLanguage.URDU -> "ابھی کوئی ٹریس مرحلہ ریکارڈ نہیں ہوا۔"
                                AppLanguage.HINDI -> "अभी कोई ट्रेस चरण रिकॉर्ड नहीं हुआ है।"
                                AppLanguage.ENGLISH -> "No trace steps recorded yet."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(steps, key = { it.index }) { step ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_step_${step.index}"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = "${step.index}. ${step.title}",
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingContent = {
                                Text(
                                    text = step.status,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = when (step.status) {
                                        "VERIFIED" -> MaterialTheme.colorScheme.primary
                                        "FAILED" -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onPause,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_pause_button")
                    ) {
                        Text(pauseLabel, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = onStop,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_stop_button")
                    ) {
                        Text(stopLabel, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionPill(label: String, granted: Boolean, tag: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (granted) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.errorContainer
        },
        modifier = Modifier.testTag(tag)
    ) {
        Text(
            text = "$label: ${if (granted) "ON" else "OFF"}",
            style = MaterialTheme.typography.labelSmall,
            color = if (granted) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onErrorContainer
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
