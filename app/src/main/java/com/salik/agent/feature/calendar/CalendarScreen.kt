package com.salik.agent.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarViewWeek
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.salik.agent.feature.plugins.FcCalendarCategory
import com.salik.agent.feature.plugins.FcCalendarEvent
import com.salik.agent.ui.shell.BottomTab
import com.salik.agent.ui.shell.FoneClawShell
import com.salik.agent.ui.theme.FcColors
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun CalendarScreen(
    events: List<FcCalendarEvent>,
    onBack: () -> Unit,
    onAddEvent: (
        title: String,
        date: LocalDate,
        timeLabel: String,
        category: FcCalendarCategory,
        reminderEnabled: Boolean,
        automationNote: String
    ) -> Unit,
    onOpenSettings: () -> Unit = {},
    onMascotClick: () -> Unit = {}
) {
    var currentMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var selectedCategory by remember { mutableStateOf(FcCalendarCategory.ALL) }
    var viewMode by remember { mutableStateOf("month") }
    var showAddDialog by remember { mutableStateOf(false) }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    val filteredEvents = remember(events, selectedCategory) {
        if (selectedCategory == FcCalendarCategory.ALL) events
        else events.filter { it.category == selectedCategory }
    }
    val dayEvents = remember(filteredEvents, selectedDate) {
        filteredEvents.filter { it.date == selectedDate }
    }

    FoneClawShell(
        title = "Calendar",
        onBack = onBack,
        topActions = {
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.Tune, contentDescription = "Calendar settings", tint = FcColors.TextPrimary)
            }
            IconButton(onClick = { showAddDialog = true }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.Notifications, contentDescription = "Reminders", tint = FcColors.TextPrimary)
            }
        },
        bottomLeftTab = BottomTab("Month", "month", Icons.Outlined.CalendarMonth),
        bottomRightTab = BottomTab("Week", "week", Icons.Outlined.CalendarViewWeek),
        activeBottomRoute = viewMode,
        onBottomTabClick = { viewMode = it },
        onMascotClick = onMascotClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (dragAccum > 120f) currentMonth = currentMonth.minusMonths(1)
                            else if (dragAccum < -120f) currentMonth = currentMonth.plusMonths(1)
                            dragAccum = 0f
                        },
                        onHorizontalDrag = { _, delta -> dragAccum += delta }
                    )
                }
                .testTag("fc_calendar_screen"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Sub-header: category dropdown + Add event button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box {
                    var expanded by remember { mutableStateOf(false) }
                    TextButton(
                        onClick = { expanded = true },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("cal_category_dropdown")
                    ) {
                        Text(
                            text = selectedCategory.label,
                            color = FcColors.TextPrimary,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        FcCalendarCategory.entries.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.label) },
                                onClick = {
                                    selectedCategory = cat
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                Button(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FcColors.SurfaceVariant,
                        contentColor = FcColors.TextPrimary
                    ),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("cal_add_event_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp), tint = FcColors.Accent)
                    Spacer(Modifier.width(4.dp))
                    Text("Add event")
                }
            }

            // Legend bar matching reference screenshot
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = FcColors.Surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        FcCalendarCategory.WORK,
                        FcCalendarCategory.PERSONAL,
                        FcCalendarCategory.FAMILY,
                        FcCalendarCategory.OTHER
                    ).forEach { cat ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .background(Color(cat.colorHex), CircleShape)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(cat.label, color = FcColors.TextSecondary, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // Month navigation arrows
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { currentMonth = currentMonth.minusMonths(1) },
                    modifier = Modifier.size(48.dp).testTag("cal_prev_month")
                ) {
                    Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous month", tint = FcColors.Accent)
                }
                Text(
                    text = currentMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                    color = FcColors.TextPrimary,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                IconButton(
                    onClick = { currentMonth = currentMonth.plusMonths(1) },
                    modifier = Modifier.size(48.dp).testTag("cal_next_month")
                ) {
                    Icon(Icons.Outlined.ChevronRight, contentDescription = "Next month", tint = FcColors.Accent)
                }
            }

            // Weekday headers
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach {
                    Text(
                        text = it,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        color = FcColors.TextSecondary,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            if (viewMode == "week") {
                val weekStart = selectedDate.minusDays((selectedDate.dayOfWeek.value % 7).toLong())
                val weekDates = (0..6).map { weekStart.plusDays(it.toLong()) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    weekDates.forEach { date ->
                        val isSelected = date == selectedDate
                        val hasEv = filteredEvents.any { it.date == date }
                        Surface(
                            onClick = { selectedDate = date },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) FcColors.Accent else FcColors.Surface,
                            modifier = Modifier.weight(1f).heightIn(min = 64.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(6.dp)
                            ) {
                                Text(
                                    text = date.dayOfMonth.toString(),
                                    color = if (isSelected) FcColors.OnAccent else FcColors.TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                if (hasEv) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 4.dp)
                                            .size(6.dp)
                                            .background(
                                                if (isSelected) FcColors.OnAccent else FcColors.Accent,
                                                CircleShape
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            } else {
                val firstDay = currentMonth.atDay(1)
                val daysInMonth = currentMonth.lengthOfMonth()
                val leadingEmpty = firstDay.dayOfWeek.value % 7
                val cells = List<LocalDate?>(leadingEmpty) { null } +
                    (1..daysInMonth).map { currentMonth.atDay(it) }
                val watermark = currentMonth.format(DateTimeFormatter.ofPattern("MMM"))

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Text(
                        text = watermark,
                        color = FcColors.TextPrimary.copy(alpha = 0.06f),
                        fontSize = 112.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(7),
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(cells) { date ->
                            val isSelected = date == selectedDate
                            val cellEvents = if (date == null) emptyList() else filteredEvents.filter { it.date == date }
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .background(
                                        color = if (isSelected) FcColors.Accent.copy(alpha = 0.25f) else FcColors.Surface.copy(alpha = 0.9f),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable(enabled = date != null) {
                                        if (date != null) selectedDate = date
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (date != null) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .background(
                                                    if (isSelected) FcColors.Accent else Color.Transparent,
                                                    CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = date.dayOfMonth.toString(),
                                                color = if (isSelected) FcColors.OnAccent else FcColors.TextPrimary,
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                        }
                                        if (cellEvents.isNotEmpty()) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                cellEvents.take(3).forEach { ev ->
                                                    Box(
                                                        modifier = Modifier
                                                            .size(5.dp)
                                                            .background(Color(ev.category.colorHex), CircleShape)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Selected day events summary
            Card(
                colors = CardDefaults.cardColors(containerColor = FcColors.Surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "$selectedDate (${dayEvents.size} events)",
                        color = FcColors.Accent,
                        style = MaterialTheme.typography.labelLarge
                    )
                    if (dayEvents.isEmpty()) {
                        Text("No events scheduled for this day.", color = FcColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    } else {
                        dayEvents.take(3).forEach { ev ->
                            Text(
                                text = "${ev.timeLabel} · ${ev.title} (${ev.category.label})",
                                color = FcColors.TextPrimary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var timeLabel by remember { mutableStateOf("09:00") }
        var reminderEnabled by remember { mutableStateOf(true) }
        var automationNote by remember { mutableStateOf("") }
        var chosenCategory by remember {
            mutableStateOf(
                selectedCategory.takeIf { it != FcCalendarCategory.ALL } ?: FcCalendarCategory.PERSONAL
            )
        }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = FcColors.Surface,
            title = { Text("Add Event", color = FcColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("cal_event_title_input")
                    )
                    OutlinedTextField(
                        value = timeLabel,
                        onValueChange = { timeLabel = it },
                        label = { Text("Time (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(FcCalendarCategory.WORK, FcCalendarCategory.PERSONAL, FcCalendarCategory.FAMILY).forEach { cat ->
                            Surface(
                                onClick = { chosenCategory = cat },
                                shape = RoundedCornerShape(10.dp),
                                color = if (chosenCategory == cat) FcColors.Accent else FcColors.SurfaceVariant,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = cat.label,
                                        color = if (chosenCategory == cat) FcColors.OnAccent else FcColors.TextPrimary,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                        Text("Schedule WorkManager reminder", color = FcColors.TextPrimary, style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = automationNote,
                        onValueChange = { automationNote = it },
                        label = { Text("Optional agent note") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            onAddEvent(title, selectedDate, timeLabel, chosenCategory, reminderEnabled, automationNote)
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FcColors.Accent,
                        contentColor = FcColors.OnAccent
                    ),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("cal_event_save_button")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAddDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Cancel", color = FcColors.TextSecondary) }
            }
        )
    }
}
