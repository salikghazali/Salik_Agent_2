package com.salik.agent.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.theme.Responsive360Container

const val SETTINGS_ROUTE_HOME = "settings_home"
const val SETTINGS_ROUTE_CATEGORY = "settings/{categoryKey}"

@Composable
fun SettingsRootNavGraph(
    language: AppLanguage = AppLanguage.ENGLISH,
    initialCategory: SettingsCategory? = null,
    onExitSettings: (() -> Unit)? = null,
    renderCategoryContent: @Composable (SettingsCategory) -> Unit
) {
    val navController = rememberNavController()
    val startRoute = if (initialCategory != null) {
        "settings/${initialCategory.routeKey}"
    } else {
        SETTINGS_ROUTE_HOME
    }

    NavHost(
        navController = navController,
        startDestination = startRoute,
        modifier = Modifier.fillMaxSize()
    ) {
        composable(SETTINGS_ROUTE_HOME) {
            SettingsHomeList(
                language = language,
                onBack = onExitSettings,
                onCategoryClick = { category ->
                    navController.navigate("settings/${category.routeKey}") {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(
            route = SETTINGS_ROUTE_CATEGORY,
            arguments = listOf(navArgument("categoryKey") { type = NavType.StringType })
        ) { backStackEntry ->
            val key = backStackEntry.arguments?.getString("categoryKey")
            val category = SettingsCategory.fromRoute(key)
            if (category == null) {
                if (!navController.popBackStack()) {
                    onExitSettings?.invoke()
                }
            } else {
                SettingsCategoryScaffold(
                    category = category,
                    language = language,
                    onBack = {
                        if (!navController.popBackStack()) {
                            onExitSettings?.invoke()
                        }
                    }
                ) {
                    renderCategoryContent(category)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsHomeList(
    language: AppLanguage,
    onBack: (() -> Unit)?,
    onCategoryClick: (SettingsCategory) -> Unit
) {
    val headerTitle = when (language) {
        AppLanguage.URDU -> "سیٹنگز"
        AppLanguage.HINDI -> "सेटिंग्स"
        AppLanguage.ENGLISH -> "Settings"
    }
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = headerTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.size(48.dp).testTag("settings_root_exit")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = headerTitle
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Responsive360Container(modifier = Modifier.padding(padding)) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("settings_home_list"),
                contentPadding = PaddingValues(top = 8.dp, bottom = 104.dp)
            ) {
                items(SettingsCategory.entries, key = { it.routeKey }) { category ->
                    val label = category.titleFor(language)
                    ListItem(
                        leadingContent = {
                            Icon(
                                imageVector = category.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        headlineContent = {
                            Text(
                                text = label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingContent = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = label
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 56.dp)
                            .clickable { onCategoryClick(category) }
                            .testTag("settings_nav_${category.routeKey}")
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsCategoryScaffold(
    category: SettingsCategory,
    language: AppLanguage,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    val label = category.titleFor(language)
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = label,
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("settings_category_title")
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp).testTag("settings_category_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { padding ->
        Responsive360Container(modifier = Modifier.padding(padding)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("settings_screen_${category.routeKey}")
            ) {
                content()
            }
        }
    }
}
