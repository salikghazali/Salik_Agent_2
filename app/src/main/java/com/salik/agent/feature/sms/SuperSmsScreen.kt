package com.salik.agent.feature.sms

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import com.salik.agent.core.i18n.SmsAppStrings
import com.salik.agent.core.i18n.SmsStrKey
import com.salik.agent.core.permissions.PermissionActionRow
import com.salik.agent.core.permissions.PermissionNavigator
import com.salik.agent.core.permissions.hasPermission
import com.salik.agent.core.permissions.rememberRuntimePermissionRequester
import com.salik.agent.core.region.AppRegionIndia
import com.salik.agent.data.local.entity.SmsMessageEntity
import com.salik.agent.data.model.AppLanguage
import kotlinx.coroutines.launch

// >>>>>>>>>> CHANGE_START: SuperSmsScreen (strict UR/HI/EN + real permissions + INR/IST) >>>>>>>>>>
@Composable
fun SuperSmsScreen(
    viewModel: SuperSmsViewModel,
    onBack: () -> Unit,
    onAskSalik: (String) -> Unit,
    language: AppLanguage = AppLanguage.ENGLISH
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showSearch by remember { mutableStateOf(false) }
    var pendingCallSms by remember { mutableStateOf<SmsMessageEntity?>(null) }
    var pendingCalendarSms by remember { mutableStateOf<SmsMessageEntity?>(null) }

    var smsGranted by remember {
        mutableStateOf(
            hasPermission(context, Manifest.permission.READ_SMS) &&
                hasPermission(context, Manifest.permission.RECEIVE_SMS)
        )
    }
    var calendarGranted by remember {
        mutableStateOf(
            hasPermission(context, Manifest.permission.READ_CALENDAR) &&
                hasPermission(context, Manifest.permission.WRITE_CALENDAR)
        )
    }
    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            } else true
        )
    }

    fun refreshPermissionFlags() {
        smsGranted = hasPermission(context, Manifest.permission.READ_SMS) &&
            hasPermission(context, Manifest.permission.RECEIVE_SMS)
        calendarGranted = hasPermission(context, Manifest.permission.READ_CALENDAR) &&
            hasPermission(context, Manifest.permission.WRITE_CALENDAR)
        notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        } else true
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshPermissionFlags()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val requestPermissions = rememberRuntimePermissionRequester { result ->
        refreshPermissionFlags()
        val smsOk = result[Manifest.permission.READ_SMS] == true || smsGranted
        if (smsOk) viewModel.refreshFromDevice()
        pendingCalendarSms?.let { sms ->
            viewModel.addTravelToCalendar(sms)
            pendingCalendarSms = null
        }
        if (result.isNotEmpty() && result.values.all { !it }) {
            scope.launch {
                snackbarHostState.showSnackbar(SmsAppStrings.get(SmsStrKey.OPEN_APP_SETTINGS, language))
            }
        }
    }

    fun ensureSmsPermissions() {
        val perms = mutableListOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        requestPermissions(perms.toTypedArray())
    }

    fun ensureCalendarPermissions() {
        requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatus()
        }
    }

    val groupedByDate = remember(state.items) {
        state.items.groupBy { AppRegionIndia.formatDateIst(it.timestamp, "dd MMM yyyy") }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("super_sms_back")) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = SmsAppStrings.get(SmsStrKey.BACK, language)
                    )
                }
                Text(
                    text = SmsAppStrings.get(SmsStrKey.SUPER_SMS, language),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { showSearch = !showSearch },
                    modifier = Modifier.testTag("super_sms_search_toggle")
                ) {
                    Icon(
                        if (showSearch) Icons.Outlined.Close else Icons.Outlined.Search,
                        contentDescription = SmsAppStrings.get(SmsStrKey.SEARCH, language)
                    )
                }
                IconButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted) {
                            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                        } else {
                            PermissionNavigator.openAppNotificationSettings(context)
                        }
                    },
                    modifier = Modifier.testTag("super_sms_notif_button")
                ) {
                    Icon(
                        Icons.Outlined.Notifications,
                        contentDescription = SmsAppStrings.get(SmsStrKey.ENABLE_NOTIFICATIONS, language)
                    )
                }
                IconButton(
                    onClick = {
                        if (smsGranted) viewModel.refreshFromDevice() else ensureSmsPermissions()
                    },
                    modifier = Modifier.testTag("super_sms_refresh_button")
                ) {
                    Icon(
                        Icons.Outlined.Refresh,
                        contentDescription = SmsAppStrings.get(SmsStrKey.REFRESH_SMS, language)
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (showSearch) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .testTag("super_sms_search_input"),
                    placeholder = { Text(SmsAppStrings.get(SmsStrKey.SEARCH_SMS_HINT, language), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = {
                        IconButton(onClick = { onAskSalik(viewModel.buildAskSalikPrompt(state.query)) }) {
                            Icon(
                                Icons.Outlined.AutoAwesome,
                                contentDescription = SmsAppStrings.get(SmsStrKey.ASK_SALIK, language)
                            )
                        }
                    },
                    shape = RoundedCornerShape(22.dp),
                    singleLine = true
                )
            }

            // Strict single-language filter pills
            LazyRow(
                modifier = Modifier.testTag("super_sms_filter_row"),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SmsCategory.entries.toList(), key = { it.name }) { cat ->
                    FilterChip(
                        selected = state.selectedCategory == cat,
                        onClick = { viewModel.selectCategory(cat) },
                        label = { Text(SmsAppStrings.get(cat.strKey(), language), maxLines = 1) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("super_sms_filter_${cat.name.lowercase()}")
                    )
                }
            }

            // Summary Cards (Indian INR ₹)
            if (state.selectedCategory == SmsCategory.ALL) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SummaryMetricCard(
                        title = SmsAppStrings.get(SmsStrKey.MONTHLY_SPEND, language),
                        value = AppRegionIndia.formatAmount(state.monthlySpend, state.monthlyCurrency),
                        modifier = Modifier.weight(1.3f)
                    )
                    SummaryMetricCard(
                        title = SmsAppStrings.get(SmsStrKey.UPCOMING_BILLS, language),
                        value = "${state.upcomingBills.size}",
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricCard(
                        title = SmsAppStrings.get(SmsStrKey.UPCOMING_TRAVELS, language),
                        value = "${state.upcomingTravels.size}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Real working permission strip
            if (!smsGranted || !notifGranted || !calendarGranted) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        if (!smsGranted) {
                            PermissionActionRow(
                                title = SmsAppStrings.get(SmsStrKey.ENABLE_SMS, language),
                                granted = false,
                                grantLabel = SmsAppStrings.get(SmsStrKey.GRANT, language),
                                grantedLabel = SmsAppStrings.get(SmsStrKey.GRANTED, language),
                                testTag = "super_sms_grant_permission",
                                onRequest = { ensureSmsPermissions() }
                            )
                        }
                        if (!notifGranted) {
                            PermissionActionRow(
                                title = SmsAppStrings.get(SmsStrKey.ENABLE_NOTIFICATIONS, language),
                                granted = false,
                                grantLabel = SmsAppStrings.get(SmsStrKey.GRANT, language),
                                grantedLabel = SmsAppStrings.get(SmsStrKey.GRANTED, language),
                                testTag = "super_sms_grant_notif",
                                onRequest = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                                    } else {
                                        PermissionNavigator.openAppNotificationSettings(context)
                                    }
                                }
                            )
                        }
                        if (!calendarGranted) {
                            PermissionActionRow(
                                title = SmsAppStrings.get(SmsStrKey.ENABLE_CALENDAR, language),
                                granted = false,
                                grantLabel = SmsAppStrings.get(SmsStrKey.GRANT, language),
                                grantedLabel = SmsAppStrings.get(SmsStrKey.GRANTED, language),
                                testTag = "super_sms_grant_calendar",
                                onRequest = { ensureCalendarPermissions() }
                            )
                        }
                        TextButton(
                            onClick = { PermissionNavigator.openAppDetailsSettings(context) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("super_sms_open_app_settings")
                        ) {
                            Text(SmsAppStrings.get(SmsStrKey.OPEN_APP_SETTINGS, language))
                        }
                    }
                }
            }

            if (state.isLoading) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    RoundedCornerShape(18.dp)
                                )
                        )
                    }
                }
            } else if (state.items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = SmsAppStrings.get(SmsStrKey.NO_SMS_FOUND, language),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = SmsAppStrings.get(SmsStrKey.NO_SMS_SUBTITLE, language),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    groupedByDate.forEach { (dateHeader, dayItems) ->
                        item(key = "header_$dateHeader") {
                            Text(
                                text = dateHeader,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                            )
                        }
                        items(dayItems, key = { it.id }) { sms ->
                            SuperSmsCard(
                                sms = sms,
                                language = language,
                                summaryLanguage = state.summaryLanguage,
                                onCopyOtp = { otp ->
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("OTP", otp))
                                    scope.launch {
                                        snackbarHostState.showSnackbar(SmsAppStrings.get(SmsStrKey.OTP_COPIED, language))
                                    }
                                },
                                onMarkPaid = { viewModel.markPaid(sms.id, true) },
                                onCreateReminder = { viewModel.createReminder(sms) },
                                onAddToCalendar = {
                                    if (calendarGranted) {
                                        viewModel.addTravelToCalendar(sms)
                                    } else {
                                        pendingCalendarSms = sms
                                    }
                                },
                                onMarkSpam = { viewModel.markSpam(sms.id) },
                                onRequestCallBiller = { pendingCallSms = sms },
                                onAskAboutSms = {
                                    onAskSalik(
                                        "Help me with this SMS from ${sms.sender} (${sms.category}): ${sms.summaryEn ?: sms.body.take(180)}"
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    pendingCalendarSms?.let { sms ->
        AlertDialog(
            onDismissRequest = { pendingCalendarSms = null },
            title = { Text(SmsAppStrings.get(SmsStrKey.DIALOG_CALENDAR_TITLE, language)) },
            text = { Text(SmsAppStrings.get(SmsStrKey.DIALOG_CALENDAR_BODY, language)) },
            confirmButton = {
                Button(onClick = { ensureCalendarPermissions() }) {
                    Text(SmsAppStrings.get(SmsStrKey.ALLOW_SAVE, language))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.addTravelToCalendar(sms)
                    pendingCalendarSms = null
                }) {
                    Text(SmsAppStrings.get(SmsStrKey.CANCEL, language))
                }
            }
        )
    }

    pendingCallSms?.let { sms ->
        AlertDialog(
            onDismissRequest = { pendingCallSms = null },
            title = { Text(SmsAppStrings.get(SmsStrKey.DIALOG_CALL_TITLE, language)) },
            text = { Text(SmsAppStrings.get(SmsStrKey.DIALOG_CALL_BODY, language)) },
            confirmButton = {
                Button(onClick = {
                    pendingCallSms = null
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_DIAL, Uri.parse("tel:")).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }
                }) {
                    Text(SmsAppStrings.get(SmsStrKey.OPEN_DIALER, language))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCallSms = null }) {
                    Text(SmsAppStrings.get(SmsStrKey.CANCEL, language))
                }
            }
        )
    }
}

@Composable
private fun SummaryMetricCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
// <<<<<<<<<< CHANGE_END <<<<<<<<<<
