package com.salik.agent.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salik.agent.ui.components.SalikMiniAvatar
import com.salik.agent.ui.theme.FcColors
import com.salik.agent.ui.theme.FoneClawTheme

data class BottomTab(
    val label: String,
    val route: String,
    val icon: ImageVector? = null
)

@Composable
fun FoneClawShell(
    title: String,
    onBack: (() -> Unit)? = null,
    topActions: @Composable RowScope.() -> Unit = {},
    bottomLeftTab: BottomTab,
    bottomRightTab: BottomTab,
    activeBottomRoute: String,
    onBottomTabClick: (String) -> Unit,
    onMascotClick: () -> Unit,
    content: @Composable () -> Unit
) {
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
                    if (onBack != null) {
                        Surface(
                            shape = CircleShape,
                            color = FcColors.Surface,
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("fc_shell_back")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = FcColors.TextPrimary
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                    }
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
                            text = title,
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
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 4.dp),
                            content = topActions
                        )
                    }
                }
            },
            bottomBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .clip(RoundedCornerShape(32.dp))
                            .background(FcColors.Surface)
                            .border(1.dp, FcColors.Border, RoundedCornerShape(32.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        BottomTabItem(
                            tab = bottomLeftTab,
                            selected = activeBottomRoute == bottomLeftTab.route,
                            onClick = { onBottomTabClick(bottomLeftTab.route) },
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = onMascotClick,
                            shape = CircleShape,
                            color = FcColors.Accent,
                            modifier = Modifier
                                .size(52.dp)
                                .border(2.dp, FcColors.Accent.copy(alpha = 0.6f), CircleShape)
                                .testTag("fc_shell_mascot")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                SalikMiniAvatar(size = 40.dp)
                            }
                        }
                        BottomTabItem(
                            tab = bottomRightTab,
                            selected = activeBottomRoute == bottomRightTab.route,
                            onClick = { onBottomTabClick(bottomRightTab.route) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FcColors.Bg)
                    .padding(padding)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun BottomTabItem(
    tab: BottomTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TextButton(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("fc_tab_${tab.route}")
    ) {
        if (tab.icon != null) {
            Icon(
                imageVector = tab.icon,
                contentDescription = tab.label,
                tint = if (selected) FcColors.Accent else FcColors.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = tab.label,
            color = if (selected) FcColors.Accent else FcColors.TextSecondary,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
