package com.salik.agent.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.feature.home.HomeWidgetType
import com.salik.agent.ui.components.GlassCard

@Composable
fun HomeWidgetTogglesSection(
    enabledWidgets: Set<HomeWidgetType>,
    language: AppLanguage = AppLanguage.ENGLISH,
    onToggle: (HomeWidgetType, Boolean) -> Unit
) {
    val heading = when (language) {
        AppLanguage.URDU -> "ہوم پیج ویجٹس (ڈیفالٹ بند — ضرورت پر آن کریں)"
        AppLanguage.HINDI -> "होम पेज विजेट (डिफ़ॉल्ट बंद — आवश्यकता अनुसार चालू करें)"
        AppLanguage.ENGLISH -> "Home Page Widgets (hidden by default)"
    }
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_home_widgets_section"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = heading,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            HomeWidgetType.entries.forEachIndexed { index, widget ->
                val checked = widget in enabledWidgets
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = widget.titleFor(language),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = checked,
                        onCheckedChange = { onToggle(widget, it) },
                        modifier = Modifier.testTag("widget_toggle_${widget.key}")
                    )
                }
                if (index < HomeWidgetType.entries.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        }
    }
}
