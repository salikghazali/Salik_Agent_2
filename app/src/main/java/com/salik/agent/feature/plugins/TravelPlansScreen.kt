package com.salik.agent.feature.plugins

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salik.agent.ui.components.SalikMiniAvatar
import com.salik.agent.ui.theme.FcColors
import com.salik.agent.ui.theme.FoneClawTheme

@Composable
fun TravelPlansScreen(
    trips: List<FcTripPlan>,
    alertsMuted: Boolean,
    onToggleAlerts: () -> Unit,
    onAddTrip: (title: String, destination: String, dateRange: String, daysSummary: String, checklist: List<String>) -> Unit,
    onToggleChecklistItem: (tripId: String, item: String) -> Unit,
    onAskFoneClaw: (contextSummary: String) -> Unit,
    onBack: () -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var expandedTripId by remember { mutableStateOf<String?>(null) }

    FoneClawTheme {
        Scaffold(
            containerColor = FcColors.Bg,
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = FcColors.Surface,
                        modifier = Modifier.size(48.dp)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("travel_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = FcColors.TextPrimary
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(FcColors.Surface)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Travel plans",
                            color = FcColors.TextPrimary,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = FcColors.Surface,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            IconButton(
                                onClick = { showAddDialog = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("travel_add_trip_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = "Add trip",
                                    tint = FcColors.TextPrimary
                                )
                            }
                            IconButton(
                                onClick = onToggleAlerts,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("travel_alerts_toggle")
                            ) {
                                Icon(
                                    imageVector = if (alertsMuted) Icons.Outlined.NotificationsOff else Icons.Outlined.Notifications,
                                    contentDescription = "Toggle travel alerts",
                                    tint = if (alertsMuted) FcColors.TextSecondary else FcColors.TextPrimary
                                )
                            }
                        }
                    }
                }
            },
            bottomBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Button(
                        onClick = {
                            val summary = if (trips.isEmpty()) {
                                "No trips planned yet."
                            } else {
                                trips.joinToString("\n") { "${it.title} (${it.destination}, ${it.dateRange})" }
                            }
                            onAskFoneClaw(summary)
                        },
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FcColors.Accent,
                            contentColor = FcColors.OnAccent
                        ),
                        contentPadding = PaddingValues(start = 8.dp, end = 24.dp, top = 6.dp, bottom = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("travel_ask_foneclaw_button")
                    ) {
                        SalikMiniAvatar(size = 34.dp)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = "Ask FoneClaw",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        ) { padding ->
            if (trips.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(horizontal = 32.dp)
                        .testTag("travel_empty_state"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(FcColors.SurfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Map,
                                contentDescription = "Travel map",
                                tint = FcColors.TextPrimary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Spacer(Modifier.height(20.dp))
                        Text(
                            text = "Your trips will appear here",
                            color = FcColors.TextPrimary,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Use + at the top to start planning a trip",
                            color = FcColors.TextSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(trips, key = { it.id }) { trip ->
                        val expanded = expandedTripId == trip.id
                        val doneCount = trip.checklist.count { it in trip.completedItems }
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = FcColors.Surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("travel_trip_card_${trip.id}")
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { expandedTripId = if (expanded) null else trip.id }
                                        .heightIn(min = 48.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = trip.title,
                                            color = FcColors.TextPrimary,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = listOf(trip.destination, trip.dateRange)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" • "),
                                            color = FcColors.TextSecondary,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        if (trip.checklist.isNotEmpty()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = "$doneCount / ${trip.checklist.size} checklist items done",
                                                color = FcColors.Accent,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                        contentDescription = if (expanded) "Collapse trip" else "Expand trip",
                                        tint = FcColors.TextSecondary
                                    )
                                }
                                AnimatedVisibility(visible = expanded) {
                                    Column(modifier = Modifier.padding(top = 10.dp)) {
                                        if (trip.daysSummary.isNotBlank()) {
                                            Text(
                                                text = trip.daysSummary,
                                                color = FcColors.TextSecondary,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            Spacer(Modifier.height(10.dp))
                                        }
                                        trip.checklist.forEach { item ->
                                            val checked = item in trip.completedItems
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { onToggleChecklistItem(trip.id, item) }
                                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                                                    .testTag("travel_check_${trip.id}_${item.hashCode()}"),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = if (checked) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                                    contentDescription = item,
                                                    tint = if (checked) FcColors.Green else FcColors.TextSecondary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                Text(
                                                    text = item,
                                                    color = if (checked) FcColors.TextSecondary else FcColors.TextPrimary,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
                                                    )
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
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var destination by remember { mutableStateOf("") }
        var dateRange by remember { mutableStateOf("") }
        var daysSummary by remember { mutableStateOf("") }
        var checklistText by remember { mutableStateOf("Passport\nHotel booking\nCharger") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = FcColors.Surface,
            title = { Text("New Trip Plan", color = FcColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Trip title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("travel_input_title")
                    )
                    OutlinedTextField(
                        value = destination,
                        onValueChange = { destination = it },
                        label = { Text("Destination") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("travel_input_destination")
                    )
                    OutlinedTextField(
                        value = dateRange,
                        onValueChange = { dateRange = it },
                        label = { Text("Dates (e.g. Feb 12 - Feb 16)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = daysSummary,
                        onValueChange = { daysSummary = it },
                        label = { Text("Itinerary notes") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = checklistText,
                        onValueChange = { checklistText = it },
                        label = { Text("Checklist (one item per line)") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            onAddTrip(
                                title,
                                destination,
                                dateRange,
                                daysSummary,
                                checklistText.lines().map { it.trim() }.filter { it.isNotBlank() }
                            )
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FcColors.Accent,
                        contentColor = FcColors.OnAccent
                    ),
                    modifier = Modifier.testTag("travel_save_trip_button")
                ) {
                    Text("Save Trip")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel", color = FcColors.TextSecondary)
                }
            }
        )
    }
}
