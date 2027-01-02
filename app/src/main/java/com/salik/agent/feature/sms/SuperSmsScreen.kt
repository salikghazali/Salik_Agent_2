package com.salik.agent.feature.sms

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.data.local.entity.SmsMessageEntity
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SuperSmsScreen(
    viewModel: SuperSmsViewModel,
    onBack: () -> Unit,
    onAskSalik: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showSearch by remember { mutableStateOf(false) }
    var pendingCallSms by remember { mutableStateOf<SmsMessageEntity?>(null) }
    var pendingCalendarSms by remember { mutableStateOf<SmsMessageEntity?>(null) }

    val hasSmsPermission = remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val smsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val readGranted = result[Manifest.permission.READ_SMS] == true
        hasSmsPermission.value = readGranted
        if (readGranted) viewModel.refreshFromDevice()
    }

    val calendarPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val ok = result[Manifest.permission.WRITE_CALENDAR] == true
        pendingCalendarSms?.let { sms ->
            viewModel.addTravelToCalendar(sms)
            pendingCalendarSms = null
        }
        if (!ok) {
            scope.launch {
                snackbarHostState.showSnackbar("Calendar permission denied — saved inside app calendar.")
            }
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) "Bill & travel reminder notifications enabled." else "Notifications disabled."
            )
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatus()
    }

    LaunchedEffect(Unit) {
        if (hasSmsPermission.value) {
            viewModel.refreshFromDevice()
        }
    }

    val groupedByDate = remember(state.items) {
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        state.items.groupBy { fmt.format(Date(it.timestamp)) }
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
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Super SMS / اسمارٹ ایس ایم ایس",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { showSearch = !showSearch },
                    modifier = Modifier.testTag("super_sms_search_toggle")
                ) {
                    Icon(if (showSearch) Icons.Outlined.Close else Icons.Outlined.Search, contentDescription = "Search")
                }
                IconButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            runCatching { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        }
                    },
                    modifier = Modifier.testTag("super_sms_notif_button")
                ) {
                    Icon(Icons.Outlined.Notifications, contentDescription = "Reminder notifications")
                }
                IconButton(
                    onClick = {
                        if (hasSmsPermission.value) {
                            viewModel.refreshFromDevice()
                        } else {
                            runCatching {
                                smsPermLauncher.launch(
                                    arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
                                )
                            }
                        }
                    },
                    modifier = Modifier.testTag("super_sms_refresh_button")
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh SMS")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (showSearch || state.query.isNotBlank()) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .testTag("super_sms_search_input"),
                    placeholder = { Text("اس مہینے کے بل، کل کی فلائٹ، HBL...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = {
                        IconButton(onClick = { onAskSalik(viewModel.buildAskSalikPrompt(state.query)) }) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = "Ask Salik")
                        }
                    },
                    shape = RoundedCornerShape(22.dp),
                    singleLine = true
                )
            }

            // Filter Pills
            LazyRow(
                modifier = Modifier.testTag("super_sms_filter_row"),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SmsCategory.entries.toList(), key = { it.name }) { cat ->
                    FilterChip(
                        selected = state.selectedCategory == cat,
                        onClick = { viewModel.selectCategory(cat) },
                        label = { Text("${cat.labelUr} / ${cat.labelEn}", maxLines = 1) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("super_sms_filter_${cat.name.lowercase()}")
                    )
                }
            }

            // Summary Cards
            if (state.selectedCategory == SmsCategory.ALL) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SummaryMetricCard(
                        title = "اس ماہ کے اخراجات",
                        value = "${state.monthlyCurrency} ${state.monthlySpend.toLong()}",
                        modifier = Modifier.weight(1.3f)
                    )
                    SummaryMetricCard(
                        title = "آنے والے بل",
                        value = "${state.upcomingBills.size}",
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricCard(
                        title = "آنے والا سفر",
                        value = "${state.upcomingTravels.size}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (!hasSmsPermission.value) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "SMS permission needed",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                "Grant READ_SMS & RECEIVE_SMS to organize bills, travel tickets, OTPs, and spam privately on-device.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Button(
                            onClick = {
                                runCatching {
                                    smsPermLauncher.launch(
                                        arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
                                    )
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("super_sms_grant_permission")
                        ) {
                            Text("Allow")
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
                            text = "کوئی ایس ایم ایس نہیں ملا",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Tap Refresh after granting SMS permission or change the filter above.",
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
                                summaryLanguage = state.summaryLanguage,
                                onCopyOtp = { otp ->
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("OTP", otp))
                                    scope.launch { snackbarHostState.showSnackbar("OTP copied securely.") }
                                },
                                onMarkPaid = { viewModel.markPaid(sms.id, true) },
                                onCreateReminder = { viewModel.createReminder(sms) },
                                onAddToCalendar = {
                                    val hasCal = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.WRITE_CALENDAR
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasCal) {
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
            title = { Text("Save Travel Event to Calendar") },
            text = {
                Text("Allow Calendar permission so Salik Agent can add \"${sms.summaryUr ?: sms.sender}\" with 24h and 2h travel alerts.")
            },
            confirmButton = {
                Button(onClick = {
                    runCatching {
                        calendarPermLauncher.launch(
                            arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
                        )
                    }
                }) {
                    Text("Allow Calendar")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.addTravelToCalendar(sms)
                    pendingCalendarSms = null
                }) {
                    Text("Save In-App Only")
                }
            }
        )
    }

    pendingCallSms?.let { sms ->
        AlertDialog(
            onDismissRequest = { pendingCallSms = null },
            title = { Text("Confirm Biller Call") },
            text = {
                Text("Approve opening your phone dialer to contact ${sms.billerName ?: sms.sender}? Salik never places calls automatically.")
            },
            confirmButton = {
                Button(onClick = {
                    pendingCallSms = null
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:")))
                    }
                }) {
                    Text("Open Dialer")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCallSms = null }) {
                    Text("Cancel")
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
