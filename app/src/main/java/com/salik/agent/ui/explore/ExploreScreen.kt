package com.salik.agent.ui.explore

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.SalikApp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.PastelIconBadge
import com.salik.agent.ui.components.SalikEmptyState
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.LocalSalikMoodColor
import com.salik.agent.ui.theme.PastelAmberInk

private const val EXPLORE_PREFS = "salik_explore_prefs"
private const val KEY_FAVORITE_IDS = "favorite_template_ids"
private const val FILTER_ALL = "all"
private const val FILTER_FAVORITES = "favorites"
private const val COLLAPSED_PREVIEW_COUNT = 3

@Composable
fun ExploreScreen(
    onRunPrompt: (String) -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenTasks: () -> Unit = {}
) {
    val context = LocalContext.current
    val appGraph = remember(context) { (context.applicationContext as SalikApp).appGraph }
    val prefs by appGraph.settingsRepository.preferencesFlow.collectAsStateWithLifecycle(UserPreferences())
    val language = prefs.language
    val glass = LocalGlassTokens.current
    val moodColor = LocalSalikMoodColor.current

    val sharedPrefs = remember(context) {
        context.getSharedPreferences(EXPLORE_PREFS, Context.MODE_PRIVATE)
    }

    val favorites = remember {
        val stored = sharedPrefs.getStringSet(KEY_FAVORITE_IDS, null)
        mutableStateListOf<String>().apply {
            addAll(stored ?: WhatICanDoCatalog.defaultFavoriteIds)
        }
    }

    fun toggleFavorite(id: String) {
        if (id in favorites) favorites.remove(id) else favorites.add(id)
        sharedPrefs.edit().putStringSet(KEY_FAVORITE_IDS, favorites.toSet()).apply()
    }

    var selectedFilter by remember { mutableStateOf(FILTER_ALL) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeTemplate by remember { mutableStateOf<PromptTemplate?>(null) }
    val expandedCategories = remember { mutableStateMapOf<TemplateCategory, Boolean>() }

    val chips = remember(language) {
        buildList {
            add(
                FILTER_ALL to when (language) {
                    AppLanguage.URDU -> "سب"
                    AppLanguage.HINDI -> "सभी"
                    AppLanguage.ENGLISH -> "All"
                }
            )
            add(
                FILTER_FAVORITES to when (language) {
                    AppLanguage.URDU -> "پسندیدہ"
                    AppLanguage.HINDI -> "पसंदीदा"
                    AppLanguage.ENGLISH -> "Favorites"
                }
            )
            TemplateCategory.entries.forEach { cat ->
                add(cat.id to cat.label(language))
            }
        }
    }

    val trimmedQuery = searchQuery.trim()
    val filteredTemplates = remember(selectedFilter, trimmedQuery, favorites.size, language) {
        val base = if (trimmedQuery.isNotEmpty()) {
            WhatICanDoCatalog.search(trimmedQuery, language)
        } else {
            WhatICanDoCatalog.templates
        }
        when (selectedFilter) {
            FILTER_ALL -> base
            FILTER_FAVORITES -> base.filter { it.id in favorites }
            else -> base.filter { it.category.id == selectedFilter }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(top = 10.dp)
        ) {
            // =========================================================================
            // Header Row: Single-line Title + Search + Tasks/Notifications
            // =========================================================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (language) {
                        AppLanguage.URDU -> buildAnnotatedString {
                            append("میں کیا ")
                            withStyle(SpanStyle(color = moodColor.accent)) { append("کر سکتا ہوں") }
                        }
                        AppLanguage.HINDI -> buildAnnotatedString {
                            append("मैं क्या ")
                            withStyle(SpanStyle(color = moodColor.accent)) { append("कर सकता हूँ") }
                        }
                        AppLanguage.ENGLISH -> buildAnnotatedString {
                            append("What I Can ")
                            withStyle(SpanStyle(color = moodColor.accent)) { append("Do") }
                        }
                    },
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = {
                            if (searchOpen) {
                                searchQuery = ""
                                searchOpen = false
                            } else {
                                searchOpen = true
                            }
                        },
                        shape = CircleShape,
                        color = glass.cardFill,
                        border = BorderStroke(0.75.dp, glass.cardBorder),
                        shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("explore_search_toggle")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Search,
                                contentDescription = if (searchOpen) "Close search" else "Search templates",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = onOpenTasks,
                        shape = CircleShape,
                        color = glass.cardFill,
                        border = BorderStroke(0.75.dp, glass.cardBorder),
                        shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("explore_tasks_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = "Tasks and updates",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Expandable Search Field
            AnimatedVisibility(visible = searchOpen) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = when (language) {
                                AppLanguage.URDU -> "52 ٹیمپلیٹس میں تلاش کریں…"
                                AppLanguage.HINDI -> "52 टेम्पलेट में खोजें…"
                                AppLanguage.ENGLISH -> "Search all 52 templates…"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear search",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else null,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = glass.cardFill,
                        unfocusedContainerColor = glass.cardFill,
                        focusedBorderColor = AuroraLavender,
                        unfocusedBorderColor = glass.cardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                        .testTag("explore_search_input")
                )
            }

            // =========================================================================
            // Horizontally Scrollable Category Chips (All, Favorites, + 7 categories)
            // =========================================================================
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(chips, key = { it.first }) { (id, label) ->
                    val selected = selectedFilter == id
                    Surface(
                        onClick = { selectedFilter = id },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) glass.ctaFill else glass.cardFill,
                        border = if (selected) null else BorderStroke(0.75.dp, glass.cardBorder),
                        shadowElevation = if (glass.isDark || selected) 0.dp else 2.dp,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("explore_chip_$id")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) glass.ctaContent else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // =========================================================================
            // Template List (Grouped Sections in "All", Flat Filtered otherwise)
            // =========================================================================
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 108.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (filteredTemplates.isEmpty()) {
                    item {
                        SalikEmptyState(
                            icon = if (selectedFilter == FILTER_FAVORITES) Icons.Outlined.StarOutline else Icons.Outlined.Search,
                            title = if (selectedFilter == FILTER_FAVORITES) {
                                when (language) {
                                    AppLanguage.URDU -> "ابھی کوئی پسندیدہ ٹیمپلیٹ نہیں"
                                    AppLanguage.HINDI -> "अभी कोई पसंदीदा टेम्पलेट नहीं"
                                    AppLanguage.ENGLISH -> "No favorite templates yet"
                                }
                            } else {
                                when (language) {
                                    AppLanguage.URDU -> "کوئی نتیجہ نہیں ملا"
                                    AppLanguage.HINDI -> "कोई परिणाम नहीं मिला"
                                    AppLanguage.ENGLISH -> "No matching templates"
                                }
                            },
                            body = if (selectedFilter == FILTER_FAVORITES) {
                                when (language) {
                                    AppLanguage.URDU -> "کسی بھی ٹیمپلیٹ کو یہاں محفوظ کرنے کے لیے اسٹار آئیکن دبائیں۔"
                                    AppLanguage.HINDI -> "किसी भी टेम्पलेट को सहेजने के लिए स्टार आइकन दबाएं।"
                                    AppLanguage.ENGLISH -> "Tap the star on any template card to save it here for quick access."
                                }
                            } else {
                                when (language) {
                                    AppLanguage.URDU -> "کوئی مختلف لفظ تلاش کریں یا تمام کیٹیگریز دیکھیں۔"
                                    AppLanguage.HINDI -> "कोई दूसरा शब्द खोजें या सभी श्रेणियां देखें।"
                                    AppLanguage.ENGLISH -> "Try another keyword or switch back to All categories."
                                }
                            }
                        )
                    }
                } else if (selectedFilter == FILTER_ALL && trimmedQuery.isEmpty()) {
                    // Grouped by all 7 exact categories with "N templates · More >"
                    TemplateCategory.entries.forEach { category ->
                        val catTemplates = WhatICanDoCatalog.byCategory(category)
                        val isExpanded = expandedCategories[category] == true
                        val shown = if (isExpanded || catTemplates.size <= COLLAPSED_PREVIEW_COUNT) {
                            catTemplates
                        } else {
                            catTemplates.take(COLLAPSED_PREVIEW_COUNT)
                        }

                        item(key = "header_${category.id}") {
                            CategorySectionHeader(
                                category = category,
                                count = catTemplates.size,
                                canToggleMore = catTemplates.size > COLLAPSED_PREVIEW_COUNT,
                                isExpanded = isExpanded,
                                language = language,
                                onToggleMore = {
                                    expandedCategories[category] = !isExpanded
                                }
                            )
                        }

                        items(shown, key = { it.id }) { tpl ->
                            TemplateCard(
                                template = tpl,
                                language = language,
                                isFavorite = tpl.id in favorites,
                                onToggleFavorite = { toggleFavorite(tpl.id) },
                                onOpenSheet = { activeTemplate = tpl }
                            )
                        }
                    }
                } else {
                    // Flat filtered view
                    items(filteredTemplates, key = { it.id }) { tpl ->
                        TemplateCard(
                            template = tpl,
                            language = language,
                            isFavorite = tpl.id in favorites,
                            onToggleFavorite = { toggleFavorite(tpl.id) },
                            onOpenSheet = { activeTemplate = tpl }
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(6.dp)) }
            }
        }
    }

    activeTemplate?.let { tpl ->
        MiniComposerSheet(
            template = tpl,
            language = language,
            onDismiss = { activeTemplate = null },
            onExpandToChat = { promptText ->
                activeTemplate = null
                onRunPrompt(promptText)
            },
            onOpenSettings = {
                activeTemplate = null
                onOpenSettings()
            }
        )
    }
}

@Composable
private fun CategorySectionHeader(
    category: TemplateCategory,
    count: Int,
    canToggleMore: Boolean,
    isExpanded: Boolean,
    language: AppLanguage,
    onToggleMore: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = category.label(language),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = when (language) {
                    AppLanguage.URDU -> "$count ٹیمپلیٹس"
                    AppLanguage.HINDI -> "$count टेम्पलेट"
                    AppLanguage.ENGLISH -> "$count templates"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )

            if (canToggleMore) {
                TextButton(
                    onClick = onToggleMore,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("explore_more_${category.id}")
                ) {
                    Text(
                        text = if (isExpanded) {
                            when (language) {
                                AppLanguage.URDU -> "کم دکھائیں"
                                AppLanguage.HINDI -> "कम दिखाएं"
                                AppLanguage.ENGLISH -> "Less"
                            }
                        } else {
                            when (language) {
                                AppLanguage.URDU -> "مزید"
                                AppLanguage.HINDI -> "और देखें"
                                AppLanguage.ENGLISH -> "More"
                            }
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = AuroraLavender,
                        maxLines = 1
                    )
                    if (!isExpanded) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = AuroraLavender,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Strict Row/Column Aurora Pro template card — zero overlapping Box children.
 */
@Composable
private fun TemplateCard(
    template: PromptTemplate,
    language: AppLanguage,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onOpenSheet: () -> Unit
) {
    val glass = LocalGlassTokens.current

    GlassCard(
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
        modifier = Modifier
            .clickable(onClick = onOpenSheet)
            .testTag("explore_card_${template.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PastelIconBadge(
                icon = template.icon,
                backgroundColor = template.badgeBg,
                iconTint = template.badgeInk,
                size = 38.dp,
                cornerRadius = 12.dp,
                iconSize = 20.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = template.title(language),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = template.description(language),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("explore_fav_${template.id}")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Outlined.Star else Icons.Outlined.StarOutline,
                        contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                        tint = if (isFavorite) PastelAmberInk else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Surface(
                    onClick = onOpenSheet,
                    shape = CircleShape,
                    color = glass.ctaFill,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("explore_run_${template.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = "Open ${template.title(language)}",
                            tint = glass.ctaContent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
