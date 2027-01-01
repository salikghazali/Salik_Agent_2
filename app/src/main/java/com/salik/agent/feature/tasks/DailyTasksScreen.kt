package com.salik.agent.feature.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.salik.agent.feature.plugins.FcDailyTaskItem
import com.salik.agent.ui.shell.BottomTab
import com.salik.agent.ui.shell.FoneClawShell
import com.salik.agent.ui.theme.FcColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun DailyTasksScreen(
    tasks: List<FcDailyTaskItem>,
    onBack: () -> Unit,
    onAddTask: (title: String, date: LocalDate?) -> Unit,
    onToggleTask: (String) -> Unit,
    onMascotClick: () -> Unit = {}
) {
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var activeTab by remember { mutableStateOf("daily") }
    var newTaskTitle by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val showUnscheduled = activeTab == "unscheduled"
    val visible = remember(tasks, selectedDate, showUnscheduled, searchQuery) {
        tasks.filter { item ->
            val dateMatches = if (showUnscheduled) item.date == null else item.date == selectedDate
            val queryMatches = searchQuery.isBlank() || item.title.contains(searchQuery, ignoreCase = true)
            dateMatches && queryMatches
        }
    }
    val completedCount = remember(visible) { visible.count { it.completed } }
    val realPercent = if (visible.isEmpty()) 0 else (completedCount * 100) / visible.size

    val weekStart = remember(selectedDate) {
        selectedDate.minusDays((selectedDate.dayOfWeek.value % 7).toLong())
    }
    val weekDates = remember(weekStart) { (0..6).map { weekStart.plusDays(it.toLong()) } }

    FoneClawShell(
        title = "Daily tasks",
        onBack = onBack,
        topActions = {
            IconButton(
                onClick = { if (newTaskTitle.isNotBlank()) { onAddTask(newTaskTitle, if (showUnscheduled) null else selectedDate); newTaskTitle = "" } },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Add task", tint = FcColors.TextPrimary)
            }
            IconButton(
                onClick = { showSearch = !showSearch },
                modifier = Modifier.size(48.dp).testTag("daily_tasks_search_toggle")
            ) {
                Icon(Icons.Outlined.Search, contentDescription = "Search tasks", tint = FcColors.TextPrimary)
            }
            IconButton(onClick = onMascotClick, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.Notifications, contentDescription = "Reminders", tint = FcColors.TextPrimary)
            }
        },
        bottomLeftTab = BottomTab("Daily tasks", "daily", Icons.Outlined.Checklist),
        bottomRightTab = BottomTab("Unscheduled", "unscheduled", Icons.Outlined.BookmarkBorder),
        activeBottomRoute = activeTab,
        onBottomTabClick = { activeTab = it },
        onMascotClick = onMascotClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("fc_daily_tasks_screen"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 7-day strip card matching reference screenshot
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = FcColors.Surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { selectedDate = selectedDate.minusDays(7) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous week", tint = FcColors.Accent)
                    }
                    Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
                        weekDates.forEach { date ->
                            val selected = date == selectedDate
                            val isWeekend = date.dayOfWeek == DayOfWeek.SUNDAY || date.dayOfWeek == DayOfWeek.SATURDAY
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) FcColors.Accent else FcColors.Surface)
                                    .clickable { selectedDate = date }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = date.format(DateTimeFormatter.ofPattern("E")).take(1),
                                    color = when {
                                        selected -> FcColors.OnAccent
                                        isWeekend -> FcColors.WeekendTint
                                        else -> FcColors.TextSecondary
                                    },
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = date.dayOfMonth.toString(),
                                    color = when {
                                        selected -> FcColors.OnAccent
                                        isWeekend -> FcColors.WeekendTint
                                        else -> FcColors.TextPrimary
                                    },
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = { selectedDate = selectedDate.plusDays(7) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Outlined.ChevronRight, contentDescription = "Next week", tint = FcColors.Accent)
                    }
                }
            }

            if (showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search tasks...", color = FcColors.TextSecondary) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newTaskTitle,
                    onValueChange = { newTaskTitle = it },
                    placeholder = {
                        Text(
                            if (showUnscheduled) "Add unscheduled to-do..." else "Add task for $selectedDate...",
                            color = FcColors.TextSecondary
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).testTag("daily_task_input")
                )
                Button(
                    onClick = {
                        if (newTaskTitle.isNotBlank()) {
                            onAddTask(newTaskTitle, if (showUnscheduled) null else selectedDate)
                            newTaskTitle = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FcColors.Accent,
                        contentColor = FcColors.OnAccent
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("daily_task_add_button")
                ) {
                    Text("Add", fontWeight = FontWeight.SemiBold)
                }
            }

            if (visible.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Completed: $completedCount / ${visible.size} ($realPercent%)",
                        color = FcColors.TextSecondary,
                        style = MaterialTheme.typography.labelMedium
                    )
                    LinearProgressIndicator(
                        progress = { realPercent / 100f },
                        color = FcColors.Accent,
                        trackColor = FcColors.SurfaceVariant,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    )
                }
            }

            if (visible.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No matching tasks", color = FcColors.TextSecondary, style = MaterialTheme.typography.titleMedium)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visible, key = { it.id }) { task ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = FcColors.Surface),
                            headlineContent = {
                                Text(
                                    text = task.title,
                                    color = if (task.completed) FcColors.TextSecondary else FcColors.TextPrimary,
                                    textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                                )
                            },
                            leadingContent = {
                                Checkbox(
                                    checked = task.completed,
                                    onCheckedChange = { onToggleTask(task.id) },
                                    colors = CheckboxDefaults.colors(checkedColor = FcColors.Accent)
                                )
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .testTag("daily_task_item_${task.id}")
                        )
                    }
                }
            }
        }
    }
}
