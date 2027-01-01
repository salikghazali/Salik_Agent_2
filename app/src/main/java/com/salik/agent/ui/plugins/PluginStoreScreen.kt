package com.salik.agent.ui.plugins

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.PastelIconBadge
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.FreeGreen
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.PastelAmberBg
import com.salik.agent.ui.theme.PastelAmberInk
import com.salik.agent.ui.theme.PastelLavenderBg
import com.salik.agent.ui.theme.PastelLavenderInk
import com.salik.agent.ui.theme.PastelMintBg
import com.salik.agent.ui.theme.PastelMintInk
import com.salik.agent.ui.theme.PastelPinkBg
import com.salik.agent.ui.theme.PastelPinkInk
import com.salik.agent.ui.theme.PastelSkyBg
import com.salik.agent.ui.theme.PastelSkyInk

enum class PluginTarget {
    LIVE, AGENTS, TASKS, SETTINGS, TOOLS, CHAT, FINANCE, SERVICES,
    DASHBOARD, MAIL_CONNECTOR, CALENDAR, DAILY_TASKS, VOICE_NOTES,
    TRAVEL_PLANS, CUSTOM_NEWS, SPORTS_UPDATES, ARTIST_UPDATES
}

data class PluginCatalogItem(
    val id: String,
    val category: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val tintBg: Color,
    val tintInk: Color,
    val target: PluginTarget
)

private val PluginItems = listOf(
    PluginCatalogItem("mail_connector", "Connectors", "Mail connector", "Inbox triage & approval reply.", Icons.Outlined.MailOutline, PastelSkyBg, PastelSkyInk, PluginTarget.MAIL_CONNECTOR),
    PluginCatalogItem("calendar", "Productivity", "Calendar", "Events, legend & reminders.", Icons.Outlined.CalendarToday, PastelLavenderBg, PastelLavenderInk, PluginTarget.CALENDAR),
    PluginCatalogItem("daily_tasks", "Productivity", "Daily tasks", "7-day planner & checklists.", Icons.Outlined.CheckBox, PastelMintBg, PastelMintInk, PluginTarget.DAILY_TASKS),
    PluginCatalogItem("voice_notes", "Productivity", "Voice Notes", "Record, play & transcribe.", Icons.Outlined.Mic, PastelPinkBg, PastelPinkInk, PluginTarget.VOICE_NOTES),
    PluginCatalogItem("travel_plans", "Productivity", "Travel plans", "Trip itineraries & checklists.", Icons.Outlined.Explore, PastelSkyBg, PastelSkyInk, PluginTarget.TRAVEL_PLANS),
    PluginCatalogItem("custom_news", "News", "Custom News", "Scheduled topic briefings.", Icons.Outlined.Newspaper, PastelMintBg, PastelMintInk, PluginTarget.CUSTOM_NEWS),
    PluginCatalogItem("sports_updates", "Entertainment", "Sports updates", "Match alerts & scores feed.", Icons.Outlined.SportsSoccer, PastelAmberBg, PastelAmberInk, PluginTarget.SPORTS_UPDATES),
    PluginCatalogItem("artist_updates", "Entertainment", "Artist updates", "Releases & fan news feed.", Icons.Outlined.MusicNote, PastelPinkBg, PastelPinkInk, PluginTarget.ARTIST_UPDATES),
    PluginCatalogItem("system_dashboard", "Safety", "System Dashboard", "Task Center & live traces.", Icons.Outlined.Shield, PastelLavenderBg, PastelLavenderInk, PluginTarget.DASHBOARD),
    PluginCatalogItem("todo_center", "Productivity", "Agent Tasks", "Autonomous task queue.", Icons.Outlined.CheckBox, PastelMintBg, PastelMintInk, PluginTarget.TASKS),
    PluginCatalogItem("info_inbox", "Connectors", "Info Inbox", "Opt-in notifications hub.", Icons.Outlined.Inbox, PastelAmberBg, PastelAmberInk, PluginTarget.SETTINGS),
    PluginCatalogItem("telegram_sync", "Connectors", "Telegram Bot", "BotFather 10-min pair.", Icons.AutoMirrored.Outlined.Send, PastelSkyBg, PastelSkyInk, PluginTarget.SETTINGS),
    PluginCatalogItem("web_search", "News", "Web Search", "Keyless DuckDuckGo.", Icons.Outlined.Public, PastelMintBg, PastelMintInk, PluginTarget.CHAT),
    PluginCatalogItem("skill_catalog", "Productivity", "Skill Catalog", "Curated SKILL.md store.", Icons.Outlined.AutoAwesome, PastelLavenderBg, PastelLavenderInk, PluginTarget.AGENTS),
    PluginCatalogItem("safety_tools", "Safety", "Tool Controls", "R0-R5 risk policy hub.", Icons.Outlined.Shield, PastelSkyBg, PastelSkyInk, PluginTarget.TOOLS),
    PluginCatalogItem("live_voice", "Connectors", "Gemini Live", "Full-duplex voice chat.", Icons.Outlined.GraphicEq, PastelPinkBg, PastelPinkInk, PluginTarget.LIVE),
    PluginCatalogItem("enc_backup", "Safety", "Local Backup", "AES-256-GCM export.", Icons.Outlined.Lock, PastelAmberBg, PastelAmberInk, PluginTarget.SETTINGS),
    PluginCatalogItem("private_finance", "Safety", "Private Finance", "Local SMS income/expense.", Icons.Outlined.Lock, PastelMintBg, PastelMintInk, PluginTarget.FINANCE),
    PluginCatalogItem("ai_services", "Connectors", "AI Services", "18 providers & failover.", Icons.Outlined.AutoAwesome, PastelLavenderBg, PastelLavenderInk, PluginTarget.SERVICES),
    PluginCatalogItem("alerts", "News", "Daily Briefing", "Scheduled web updates.", Icons.Outlined.Notifications, PastelMintBg, PastelMintInk, PluginTarget.CUSTOM_NEWS)
)

@Composable
fun PluginStoreScreen(
    persistedSavedIds: Set<String>? = null,
    onToggleSaved: ((String) -> Unit)? = null,
    onOpenTarget: (PluginTarget) -> Unit
) {
    val glass = LocalGlassTokens.current
    val categories = listOf("All", "Favorites", "Productivity", "Connectors", "News", "Entertainment", "Safety")
    var selectedCategory by remember { mutableStateOf("All") }
    val localSavedIds = remember { mutableStateListOf("voice_notes", "travel_plans", "web_search") }
    val activeSavedIds: Set<String> = persistedSavedIds ?: localSavedIds.toSet()

    val filtered = remember(selectedCategory, activeSavedIds) {
        when (selectedCategory) {
            "All" -> PluginItems
            "Favorites" -> PluginItems.filter { it.id in activeSavedIds }
            else -> PluginItems.filter { it.category == selectedCategory }
        }
    }
    val rows = remember(filtered) { filtered.chunked(2) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(top = 10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildAnnotatedString {
                        append("Plugin ")
                        withStyle(SpanStyle(color = AuroraLavender)) { append("Store") }
                    },
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    softWrap = false
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = { selectedCategory = "All" },
                        shape = CircleShape,
                        color = glass.cardFill,
                        shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Search, contentDescription = "Show all plugins", modifier = Modifier.size(20.dp))
                        }
                    }
                    Surface(
                        onClick = { onOpenTarget(PluginTarget.SETTINGS) },
                        shape = CircleShape,
                        color = glass.cardFill,
                        shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Notifications, contentDescription = "Notifications", modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            // Scrollable category chips (NEVER clips)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(categories) { cat ->
                    val selected = selectedCategory == cat
                    Surface(
                        onClick = { selectedCategory = cat },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) glass.ctaFill else glass.cardFill,
                        shadowElevation = if (glass.isDark || selected) 0.dp else 2.dp,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("plugin_chip_$cat")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = cat,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) glass.ctaContent else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 118.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Daily Briefing Hero Card
                item {
                    GlassCard(
                        cornerRadius = 24.dp,
                        contentPadding = PaddingValues(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "DAILY BRIEFING · FREE",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = AuroraLavender
                                )
                                Text(
                                    text = "Custom News & Sports",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Scheduled web search digests with zero paywalls",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                onClick = { onOpenTarget(PluginTarget.SETTINGS) },
                                shape = CircleShape,
                                color = glass.ctaFill,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.NorthEast,
                                        contentDescription = "Configure briefing",
                                        tint = glass.ctaContent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Clean 2-column vertical-Column grid (ZERO Box stacking, ZERO emojis!)
                items(rows) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { plugin ->
                            val isSaved = plugin.id in activeSavedIds
                            PluginGridCard(
                                plugin = plugin,
                                isSaved = isSaved,
                                onCardClick = { onOpenTarget(plugin.target) },
                                onSaveToggle = {
                                    if (onToggleSaved != null) {
                                        onToggleSaved(plugin.id)
                                    } else {
                                        if (isSaved) localSavedIds.remove(plugin.id) else localSavedIds.add(plugin.id)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginGridCard(
    plugin: PluginCatalogItem,
    isSaved: Boolean,
    onCardClick: () -> Unit,
    onSaveToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassTokens.current
    Surface(
        onClick = onCardClick,
        modifier = modifier.heightIn(min = 160.dp).testTag("plugin_card_${plugin.id}"),
        shape = RoundedCornerShape(22.dp),
        color = glass.cardFill,
        shadowElevation = if (glass.isDark) 0.dp else 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PastelIconBadge(
                icon = plugin.icon,
                backgroundColor = plugin.tintBg,
                iconTint = plugin.tintInk,
                size = 38.dp,
                cornerRadius = 12.dp,
                iconSize = 20.dp
            )
            Text(
                text = plugin.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = plugin.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Free",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = FreeGreen
                )
                Surface(
                    onClick = onSaveToggle,
                    shape = RoundedCornerShape(999.dp),
                    color = if (isSaved) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isSaved) "Saved" else "Save",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSaved) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
