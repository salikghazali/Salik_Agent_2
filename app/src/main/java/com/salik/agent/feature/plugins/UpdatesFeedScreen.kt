package com.salik.agent.feature.plugins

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salik.agent.ui.shell.BottomTab
import com.salik.agent.ui.shell.FoneClawShell
import com.salik.agent.ui.theme.FcColors

enum class FeedFilter(val label: String) {
    ALL("All"),
    READ("Read"),
    UNREAD("Unread")
}

@Composable
fun UpdatesFeedScreen(
    feedKey: String,
    title: String,
    rightTabLabel: String = "My news",
    updates: List<FcFeedUpdate>,
    muted: Boolean,
    onToggleMute: () -> Unit,
    onMarkAllRead: () -> Unit,
    onToggleRead: (String) -> Unit,
    onAddTask: () -> Unit,
    onAskFoneClaw: (contextSummary: String) -> Unit,
    onBack: () -> Unit
) {
    var activeFilter by remember { mutableStateOf(FeedFilter.ALL) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf("feed") }

    val scopedUpdates = remember(updates, feedKey, activeFilter, searchQuery, activeTab) {
        val base = updates.filter { it.feedKey == feedKey }
        val filtered = when (activeFilter) {
            FeedFilter.ALL -> base
            FeedFilter.READ -> base.filter { it.isRead }
            FeedFilter.UNREAD -> base.filter { !it.isRead }
        }
        val tabFiltered = if (activeTab == "mine") filtered.filter { !it.isRead || it.title.isNotBlank() } else filtered
        if (searchQuery.isBlank()) tabFiltered
        else tabFiltered.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.snippet.contains(searchQuery, ignoreCase = true)
        }
    }

    val hasUnread = updates.any { it.feedKey == feedKey && !it.isRead }

    FoneClawShell(
        title = title,
        onBack = onBack,
        topActions = {
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("feed_mute_toggle_$feedKey")
            ) {
                Icon(
                    imageVector = if (muted) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp,
                    contentDescription = if (muted) "Unmute feed" else "Mute feed",
                    tint = if (muted) FcColors.TextSecondary else FcColors.TextPrimary
                )
            }
            IconButton(
                onClick = { searchOpen = !searchOpen },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("feed_search_toggle_$feedKey")
            ) {
                Icon(
                    imageVector = if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Search,
                    contentDescription = "Search updates",
                    tint = FcColors.TextPrimary
                )
            }
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("feed_bell_toggle_$feedKey")
            ) {
                Icon(
                    imageVector = if (muted) Icons.Outlined.NotificationsOff else Icons.Outlined.Notifications,
                    contentDescription = "Feed notifications",
                    tint = FcColors.TextPrimary
                )
            }
        },
        bottomLeftTab = BottomTab(
            label = title,
            route = "feed",
            icon = Icons.AutoMirrored.Outlined.Article
        ),
        bottomRightTab = BottomTab(
            label = rightTabLabel,
            route = "mine",
            icon = Icons.Outlined.Tune
        ),
        activeBottomRoute = activeTab,
        onBottomTabClick = { activeTab = it },
        onMascotClick = {
            val summary = if (scopedUpdates.isEmpty()) {
                "$title currently has no updates."
            } else {
                scopedUpdates.take(10).joinToString("\n") { "- ${it.title}: ${it.snippet}" }
            }
            onAskFoneClaw(summary)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp)
        ) {
            if (searchOpen) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search $title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 8.dp)
                        .testTag("feed_search_input_$feedKey")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FeedFilter.entries.forEach { filter ->
                        val selected = activeFilter == filter
                        Surface(
                            onClick = { activeFilter = filter },
                            shape = RoundedCornerShape(20.dp),
                            color = if (selected) FcColors.SurfaceVariant else FcColors.Surface,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("feed_filter_${filter.name.lowercase()}")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = filter.label,
                                    color = if (selected) FcColors.Accent else FcColors.TextPrimary,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                )
                            }
                        }
                    }
                }
                TextButton(
                    onClick = onMarkAllRead,
                    enabled = hasUnread,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("feed_mark_all_read_$feedKey")
                ) {
                    Text(
                        text = "Mark all as read",
                        color = if (hasUnread) FcColors.Accent else FcColors.TextSecondary.copy(alpha = 0.55f),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }

            if (activeTab == "mine") {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = FcColors.Surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Scheduled Feed Monitor",
                                color = FcColors.TextPrimary,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = if (muted) "Notifications muted" else "Notifications active",
                                color = FcColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        TextButton(onClick = onAddTask) {
                            Text("Run check", color = FcColors.Accent)
                        }
                    }
                }
            }

            if (scopedUpdates.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("feed_empty_state_$feedKey"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No updates yet",
                            color = FcColors.TextPrimary,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Spacer(Modifier.height(18.dp))
                        Button(
                            onClick = onAddTask,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FcColors.Accent,
                                contentColor = FcColors.OnAccent
                            ),
                            contentPadding = PaddingValues(horizontal = 26.dp, vertical = 12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("feed_add_task_button_$feedKey")
                        ) {
                            Text(
                                text = "Add task",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    items(scopedUpdates, key = { it.id }) { item ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = FcColors.Surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleRead(item.id) }
                                .testTag("feed_item_${item.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (item.isRead) FcColors.Border else FcColors.Accent)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        color = FcColors.TextPrimary,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (item.isRead) FontWeight.Normal else FontWeight.SemiBold
                                        ),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = item.snippet,
                                        color = FcColors.TextSecondary,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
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
