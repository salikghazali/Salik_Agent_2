package com.salik.agent.ui.settings

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.AppPalette
import com.salik.agent.data.model.ThemeMode
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.theme.AmberLightPrimary
import com.salik.agent.ui.theme.AmberLightSecondary
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.AuroraRingCyan
import com.salik.agent.ui.theme.IndigoLightPrimary
import com.salik.agent.ui.theme.IndigoLightSecondary
import com.salik.agent.ui.theme.TealLightPrimary
import com.salik.agent.ui.theme.TealLightSecondary

private data class PaletteChoice(
    val palette: AppPalette,
    val labelEn: String,
    val labelUr: String,
    val labelHi: String,
    val startColor: Color,
    val endColor: Color
) {
    fun label(lang: AppLanguage): String = when (lang) {
        AppLanguage.URDU -> labelUr
        AppLanguage.HINDI -> labelHi
        AppLanguage.ENGLISH -> labelEn
    }
}

private val PaletteChoices = listOf(
    PaletteChoice(AppPalette.AURORA, "Aurora", "ارورا", "ऑरोरा", AuroraLavender, AuroraRingCyan),
    PaletteChoice(AppPalette.CALM_TEAL, "Calm Teal", "پُرسکون ٹیل", "शांत टील", TealLightPrimary, TealLightSecondary),
    PaletteChoice(AppPalette.MIDNIGHT_INDIGO, "Midnight Indigo", "مڈ نائٹ انڈگو", "मिडनाइट इंडिगो", IndigoLightPrimary, IndigoLightSecondary),
    PaletteChoice(AppPalette.SUNSET_AMBER, "Sunset Amber", "سن سیٹ امبر", "सनसेट अंबर", AmberLightPrimary, AmberLightSecondary)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsAppearanceSection(
    preferences: UserPreferences,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectPalette: (AppPalette) -> Unit = {},
    onToggleDynamicColor: (Boolean) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit
) {
    val strings = LocalSalikStrings.current
    val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val lang = preferences.language

    GlassCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Palette,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = strings.settingsAppearanceTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = strings.settingsThemeLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple(ThemeMode.SYSTEM, strings.themeSystem, Icons.Outlined.Contrast),
                    Triple(ThemeMode.DARK, strings.themeDark, Icons.Outlined.DarkMode),
                    Triple(ThemeMode.LIGHT, strings.themeLight, Icons.Outlined.LightMode)
                ).forEach { (mode, label, icon) ->
                    val selected = preferences.themeMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectTheme(mode) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("theme_${mode.storageKey}"),
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Dynamic Material 3 Color Palette Picker
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = when (lang) {
                    AppLanguage.URDU -> "رنگ پیلیٹ (Color Palette)"
                    AppLanguage.HINDI -> "कलर पैलेट (Color Palette)"
                    AppLanguage.ENGLISH -> "Color Palette"
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaletteChoices.forEach { choice ->
                    val selected = preferences.themePalette == choice.palette
                    Surface(
                        onClick = { onSelectPalette(choice.palette) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        },
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) choice.startColor else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("palette_${choice.palette.storageKey}")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .background(
                                        brush = Brush.linearGradient(listOf(choice.startColor, choice.endColor)),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = "Selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Text(
                                text = choice.label(lang),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = strings.settingsDynamicColorTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (supportsDynamic) {
                        strings.settingsDynamicColorSubtitle
                    } else {
                        strings.settingsDynamicColorUnavailable
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = preferences.dynamicColor && supportsDynamic,
                onCheckedChange = onToggleDynamicColor,
                enabled = supportsDynamic,
                modifier = Modifier.testTag("dynamic_color_switch")
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = strings.settingsLanguageLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    AppLanguage.ENGLISH to strings.langEnglish,
                    AppLanguage.URDU to strings.langUrdu,
                    AppLanguage.HINDI to strings.langHindi
                ).forEach { (langItem, label) ->
                    val selected = preferences.language == langItem
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectLanguage(langItem) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("language_${langItem.code}"),
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
        }
    }
}
