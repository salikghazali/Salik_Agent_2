package com.salik.agent.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.SalikFeedback
import com.salik.agent.ui.theme.LocalGlassTokens
import kotlinx.coroutines.launch

/**
 * Customizable Quick Actions dashboard card for the main Home screen.
 * Surfaces live hardware toggles (Flashlight, Wi-Fi panel, Silent/Vibrate mode, Bluetooth, etc.)
 * with user-customizable visibility and order persisted via DataStore.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeQuickActionsCard(
    preferences: QuickActionsPreferences,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val glass = LocalGlassTokens.current

    val controller = remember(context) { DeviceQuickToggleController(context) }
    val enabledActions by preferences.enabledActions.collectAsStateWithLifecycle(HomeQuickAction.DEFAULT_ORDER)

    var deviceState by remember(controller) { mutableStateOf(controller.readSnapshot()) }
    var feedback by remember { mutableStateOf<QuickToggleFeedback>(QuickToggleFeedback.None) }
    var showCustomizeSheet by remember { mutableStateOf(false) }

    DisposableEffect(controller, lifecycleOwner) {
        val torchCallback = controller.registerTorchCallback { isOn ->
            deviceState = deviceState.copy(torchOn = isOn)
        }
        val ringerReceiver = controller.registerRingerReceiver {
            deviceState = controller.readSnapshot(deviceState.torchOn)
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                deviceState = controller.readSnapshot(deviceState.torchOn)
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            controller.unregisterTorchCallback(torchCallback)
            controller.unregisterRingerReceiver(ringerReceiver)
        }
    }

    val titleText = when (language) {
        AppLanguage.URDU -> "فوری کنٹرولز"
        AppLanguage.HINDI -> "त्वरित नियंत्रण"
        AppLanguage.ENGLISH -> "Quick Actions"
    }
    val customizeText = when (language) {
        AppLanguage.URDU -> "ترتیب"
        AppLanguage.HINDI -> "कस्टमाइज़"
        AppLanguage.ENGLISH -> "Customize"
    }

    GlassCard(
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_quick_actions_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    onClick = { showCustomizeSheet = true },
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (glass.isDark) 0.5f else 0.72f),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("home_quick_actions_customize")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = customizeText,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = customizeText,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (enabledActions.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = when (language) {
                                AppLanguage.URDU -> "کوئی فوری کنٹرول منتخب نہیں ہے"
                                AppLanguage.HINDI -> "कोई त्वरित नियंत्रण चयनित नहीं है"
                                AppLanguage.ENGLISH -> "No quick actions pinned yet"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { showCustomizeSheet = true },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(customizeText, maxLines = 1, softWrap = false)
                        }
                    }
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val columns = if (maxWidth >= 520.dp) 4 else 2
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        enabledActions.chunked(columns).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { action ->
                                    val isActive = isQuickActionActive(action, deviceState)
                                    val statusLabel = statusLabelForQuickAction(action, deviceState, language)
                                    QuickActionToggleTile(
                                        action = action,
                                        label = action.titleFor(language),
                                        statusLabel = statusLabel,
                                        isActive = isActive,
                                        icon = iconForQuickAction(action, deviceState),
                                        onClick = {
                                            SalikFeedback.triggerTap(context)
                                            feedback = controller.executeAction(
                                                action = action,
                                                currentState = deviceState,
                                                onStateChanged = { updated -> deviceState = updated }
                                            )
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowItems.size < columns) {
                                    repeat(columns - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = feedback == QuickToggleFeedback.TorchUnavailable ||
                    feedback == QuickToggleFeedback.DndAccessRecommended ||
                    feedback == QuickToggleFeedback.ActionUnavailable,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val message = when (feedback) {
                    QuickToggleFeedback.TorchUnavailable -> when (language) {
                        AppLanguage.URDU -> "اس ڈیوائس پر فلیش لائٹ دستیاب نہیں ہے۔"
                        AppLanguage.HINDI -> "इस डिवाइस पर टॉर्च उपलब्ध नहीं है।"
                        AppLanguage.ENGLISH -> "Flashlight is unavailable on this device."
                    }
                    QuickToggleFeedback.DndAccessRecommended -> when (language) {
                        AppLanguage.URDU -> "وائبریٹ موڈ آن کیا گیا۔ مکمل سائلنٹ کے لیے DND اجازت دیں۔"
                        AppLanguage.HINDI -> "वाइब्रेट मोड चालू किया गया। पूरे साइलेंट के लिए DND अनुमति दें।"
                        AppLanguage.ENGLISH -> "Switched to Vibrate. Grant Do Not Disturb access for full Silent mode."
                    }
                    QuickToggleFeedback.ActionUnavailable -> when (language) {
                        AppLanguage.URDU -> "یہ سیٹنگ اس ڈیوائس پر نہیں کھل سکی۔"
                        AppLanguage.HINDI -> "यह सेटिंग इस डिवाइस पर नहीं खुल सकी।"
                        AppLanguage.ENGLISH -> "Could not open this control on your device."
                    }
                    else -> ""
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_quick_actions_feedback")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        if (feedback == QuickToggleFeedback.DndAccessRecommended) {
                            TextButton(
                                onClick = {
                                    controller.openDndAccessSettings()
                                    feedback = QuickToggleFeedback.None
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("home_quick_actions_grant_dnd")
                            ) {
                                Text(
                                    text = when (language) {
                                        AppLanguage.URDU -> "اجازت دیں"
                                        AppLanguage.HINDI -> "अनुमति दें"
                                        AppLanguage.ENGLISH -> "Allow"
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        } else {
                            TextButton(
                                onClick = { feedback = QuickToggleFeedback.None },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = when (language) {
                                        AppLanguage.URDU -> "ٹھیک ہے"
                                        AppLanguage.HINDI -> "ठीक है"
                                        AppLanguage.ENGLISH -> "OK"
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomizeSheet) {
        QuickActionsCustomizeSheet(
            enabledActions = enabledActions,
            language = language,
            onToggleAction = { action, enabled ->
                scope.launch { preferences.setActionEnabled(action, enabled) }
            },
            onMoveAction = { action, delta ->
                scope.launch { preferences.moveAction(action, delta) }
            },
            onResetDefaults = {
                scope.launch { preferences.resetDefaults() }
            },
            onDismiss = { showCustomizeSheet = false }
        )
    }
}

@Composable
private fun QuickActionToggleTile(
    action: HomeQuickAction,
    label: String,
    statusLabel: String,
    isActive: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val containerColor by animateColorAsState(
        targetValue = if (isActive) {
            scheme.primaryContainer
        } else {
            scheme.surfaceVariant.copy(alpha = 0.55f)
        },
        animationSpec = tween(260),
        label = "qa_tile_bg"
    )
    val badgeBg by animateColorAsState(
        targetValue = if (isActive) scheme.primary else scheme.surface,
        animationSpec = tween(260),
        label = "qa_badge_bg"
    )
    val badgeTint by animateColorAsState(
        targetValue = if (isActive) scheme.onPrimary else scheme.onSurfaceVariant,
        animationSpec = tween(260),
        label = "qa_badge_tint"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isActive) scheme.primary.copy(alpha = 0.55f) else scheme.outlineVariant.copy(alpha = 0.45f),
        animationSpec = tween(260),
        label = "qa_border"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 64.dp)
            .testTag("home_quick_action_${action.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = badgeBg,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = badgeTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isActive) scheme.onPrimaryContainer else scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) {
                        scheme.onPrimaryContainer.copy(alpha = 0.85f)
                    } else {
                        scheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickActionsCustomizeSheet(
    enabledActions: List<HomeQuickAction>,
    language: AppLanguage,
    onToggleAction: (HomeQuickAction, Boolean) -> Unit,
    onMoveAction: (HomeQuickAction, Int) -> Unit,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val orderedAll = remember(enabledActions) {
        enabledActions + HomeQuickAction.entries.filterNot { it in enabledActions }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("home_quick_actions_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (language) {
                        AppLanguage.URDU -> "فوری کنٹرولز ترتیب دیں"
                        AppLanguage.HINDI -> "त्वरित नियंत्रण कस्टमाइज़ करें"
                        AppLanguage.ENGLISH -> "Customize Quick Actions"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = onResetDefaults,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("home_quick_actions_reset")
                ) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(
                        text = when (language) {
                            AppLanguage.URDU -> "ڈیفالٹ"
                            AppLanguage.HINDI -> "रीसेट"
                            AppLanguage.ENGLISH -> "Reset"
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Text(
                text = when (language) {
                    AppLanguage.URDU -> "منتخب کریں کہ ہوم اسکرین پر کون سے فوری ٹوگل دکھائی دیں اور ان کی ترتیب بدلیں۔"
                    AppLanguage.HINDI -> "चुनें कि होम स्क्रीन पर कौन से नियंत्रण दिखें और उनका क्रम बदलें।"
                    AppLanguage.ENGLISH -> "Choose which controls appear on your Home screen and reorder them."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            val emptyDeviceState = remember { QuickToggleDeviceState() }
            orderedAll.forEach { action ->
                val enabledIndex = enabledActions.indexOf(action)
                val isEnabled = enabledIndex >= 0
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isEnabled) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = iconForQuickAction(action, emptyDeviceState),
                            contentDescription = null,
                            tint = if (isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = action.titleFor(language),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (isEnabled && enabledActions.size > 1) {
                            IconButton(
                                onClick = { onMoveAction(action, -1) },
                                enabled = enabledIndex > 0,
                                modifier = Modifier.testTag("home_qa_move_up_${action.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ArrowUpward,
                                    contentDescription = "Move up",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onMoveAction(action, 1) },
                                enabled = enabledIndex < enabledActions.lastIndex,
                                modifier = Modifier.testTag("home_qa_move_down_${action.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ArrowDownward,
                                    contentDescription = "Move down",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Switch(
                            checked = isEnabled,
                            onCheckedChange = { checked -> onToggleAction(action, checked) },
                            modifier = Modifier.testTag("home_qa_switch_${action.id}")
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("home_quick_actions_done")
            ) {
                Text(
                    text = when (language) {
                        AppLanguage.URDU -> "مکمل"
                        AppLanguage.HINDI -> "पूर्ण"
                        AppLanguage.ENGLISH -> "Done"
                    },
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
