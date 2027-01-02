package com.salik.agent.feature.sms

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.salik.agent.core.i18n.SmsAppStrings
import com.salik.agent.core.i18n.SmsStrKey
import com.salik.agent.core.region.AppRegionIndia
import com.salik.agent.data.local.entity.SmsMessageEntity
import com.salik.agent.data.model.AppLanguage

// >>>>>>>>>> CHANGE_START: SuperSmsCard strict UR/HI/EN + INR/IST formatting >>>>>>>>>>
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SuperSmsCard(
    sms: SmsMessageEntity,
    language: AppLanguage,
    summaryLanguage: String,
    onCopyOtp: (String) -> Unit,
    onMarkPaid: () -> Unit,
    onCreateReminder: () -> Unit,
    onAddToCalendar: () -> Unit,
    onMarkSpam: () -> Unit,
    onRequestCallBiller: () -> Unit,
    onAskAboutSms: () -> Unit
) {
    val category = remember(sms.category) {
        runCatching { SmsCategory.valueOf(sms.category) }.getOrDefault(SmsCategory.OTHER)
    }
    var menuExpanded by remember { mutableStateOf(false) }

    val badgeColor = when (category) {
        SmsCategory.TRANSACTION -> MaterialTheme.colorScheme.tertiary
        SmsCategory.BILL_REMINDER -> MaterialTheme.colorScheme.secondary
        SmsCategory.TRAVEL -> MaterialTheme.colorScheme.primary
        SmsCategory.OTP -> MaterialTheme.colorScheme.primary
        SmsCategory.PROMOTION -> MaterialTheme.colorScheme.secondary
        SmsCategory.SPAM -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val summaryText = when (summaryLanguage) {
        "English" -> sms.summaryEn ?: sms.body
        "Urdu", "Roman" -> sms.summaryUr ?: sms.body
        else -> when (language) {
            AppLanguage.URDU -> sms.summaryUr ?: sms.body
            AppLanguage.HINDI -> sms.summaryEn ?: sms.summaryUr ?: sms.body
            AppLanguage.ENGLISH -> sms.summaryEn ?: sms.body
        }
    }
    val summaryRtl = summaryText.any { it in '\u0600'..'\u06FF' }
    val links = remember(sms.linksCsv) {
        sms.linksCsv.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { menuExpanded = true },
                onLongClick = { menuExpanded = true }
            )
            .testTag("super_sms_card_${sms.smsId}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Surface(
                    color = badgeColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = SmsAppStrings.get(category.strKey(), language),
                        color = badgeColor,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        maxLines = 1
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = sms.sender,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = AppRegionIndia.formatDateIst(sms.timestamp, "hh:mm a"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = SmsAppStrings.get(SmsStrKey.SETTINGS, language)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        if (!sms.otpCode.isNullOrBlank()) {
                            DropdownMenuItem(
                                text = { Text(SmsAppStrings.get(SmsStrKey.COPY_OTP, language)) },
                                leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                                onClick = {
                                    menuExpanded = false
                                    onCopyOtp(sms.otpCode)
                                }
                            )
                        }
                        if (category == SmsCategory.BILL_REMINDER && !sms.isPaid) {
                            DropdownMenuItem(
                                text = { Text(SmsAppStrings.get(SmsStrKey.MARK_PAID, language)) },
                                leadingIcon = { Icon(Icons.Outlined.CheckCircle, null) },
                                onClick = {
                                    menuExpanded = false
                                    onMarkPaid()
                                }
                            )
                        }
                        if (category != SmsCategory.OTP && category != SmsCategory.SPAM) {
                            DropdownMenuItem(
                                text = { Text(SmsAppStrings.get(SmsStrKey.REMIND, language)) },
                                leadingIcon = { Icon(Icons.Outlined.NotificationsActive, null) },
                                onClick = {
                                    menuExpanded = false
                                    onCreateReminder()
                                }
                            )
                        }
                        if (category == SmsCategory.TRAVEL) {
                            DropdownMenuItem(
                                text = { Text(SmsAppStrings.get(SmsStrKey.ADD_CALENDAR, language)) },
                                leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null) },
                                onClick = {
                                    menuExpanded = false
                                    onAddToCalendar()
                                }
                            )
                        }
                        if (category == SmsCategory.BILL_REMINDER) {
                            DropdownMenuItem(
                                text = { Text(SmsAppStrings.get(SmsStrKey.CALL_BILLER, language)) },
                                leadingIcon = { Icon(Icons.Outlined.Phone, null) },
                                onClick = {
                                    menuExpanded = false
                                    onRequestCallBiller()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(SmsAppStrings.get(SmsStrKey.MARK_SPAM, language)) },
                            leadingIcon = { Icon(Icons.Outlined.Report, null) },
                            onClick = {
                                menuExpanded = false
                                onMarkSpam()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(SmsAppStrings.get(SmsStrKey.ASK_SALIK, language)) },
                            leadingIcon = { Icon(Icons.Outlined.AutoAwesome, null) },
                            onClick = {
                                menuExpanded = false
                                onAskAboutSms()
                            }
                        )
                    }
                }
            }

            CompositionLocalProvider(
                LocalLayoutDirection provides if (summaryRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Amount (INR ₹ default) + Due / Travel Pills
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (sms.amount != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = AppRegionIndia.formatAmount(sms.amount, sms.currency),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                if (!sms.billDueDate.isNullOrBlank()) {
                    val dueLabel = if (sms.isPaid) {
                        "${SmsAppStrings.get(SmsStrKey.PAID, language)} · ${sms.billDueDate.take(10)}"
                    } else {
                        "${SmsAppStrings.get(SmsStrKey.DUE, language)}: ${sms.billDueDate.take(10)}"
                    }
                    Surface(
                        color = if (sms.isPaid) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = dueLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                if (category == SmsCategory.TRAVEL) {
                    val route = listOfNotNull(sms.travelFrom, sms.travelTo)
                        .filter { it.isNotBlank() }
                        .joinToString(" → ")
                    val dateLabel = (sms.departureDatetime ?: sms.checkinDatetime)?.take(10)
                    if (route.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "${SmsAppStrings.get(SmsStrKey.TRIP, language)}: $route",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (!dateLabel.isNullOrBlank()) {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (!sms.pnrOrTicket.isNullOrBlank()) {
                        Text(
                            text = "${SmsAppStrings.get(SmsStrKey.PNR, language)}: ${sms.pnrOrTicket}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Spam / Link safety warning (never auto-open links)
            if (category == SmsCategory.SPAM || sms.isSpamOrPhishing) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = SmsAppStrings.get(SmsStrKey.SPAM_WARNING, language),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = SmsAppStrings.get(SmsStrKey.SPAM_WARNING, language),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            } else if (links.isNotEmpty()) {
                Text(
                    text = SmsAppStrings.get(SmsStrKey.SAFE_LINK_NOTICE, language),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Quick Action Chips
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!sms.otpCode.isNullOrBlank()) {
                    AssistChip(
                        onClick = { onCopyOtp(sms.otpCode) },
                        label = { Text(SmsAppStrings.get(SmsStrKey.COPY_OTP, language), maxLines = 1) },
                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("sms_copy_otp_${sms.smsId}")
                    )
                }
                if (category == SmsCategory.BILL_REMINDER && !sms.isPaid) {
                    AssistChip(
                        onClick = onMarkPaid,
                        label = { Text(SmsAppStrings.get(SmsStrKey.MARK_PAID, language), maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    AssistChip(
                        onClick = onCreateReminder,
                        label = { Text(SmsAppStrings.get(SmsStrKey.REMIND, language), maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                if (category == SmsCategory.TRAVEL) {
                    AssistChip(
                        onClick = onAddToCalendar,
                        label = {
                            Text(
                                if (sms.calendarEventId != null) {
                                    SmsAppStrings.get(SmsStrKey.SAVED_CALENDAR, language)
                                } else {
                                    SmsAppStrings.get(SmsStrKey.ADD_CALENDAR, language)
                                },
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }
    }
}

internal fun SmsCategory.strKey(): SmsStrKey = when (this) {
    SmsCategory.ALL -> SmsStrKey.ALL
    SmsCategory.PERSONAL -> SmsStrKey.PERSONAL
    SmsCategory.TRANSACTION -> SmsStrKey.TRANSACTION
    SmsCategory.PROMOTION -> SmsStrKey.PROMOTION
    SmsCategory.OTP -> SmsStrKey.OTP
    SmsCategory.TRAVEL -> SmsStrKey.TRAVEL
    SmsCategory.BILL_REMINDER -> SmsStrKey.BILL_REMINDER
    SmsCategory.SPAM -> SmsStrKey.SPAM
    SmsCategory.OTHER -> SmsStrKey.OTHER
}
// <<<<<<<<<< CHANGE_END <<<<<<<<<<
