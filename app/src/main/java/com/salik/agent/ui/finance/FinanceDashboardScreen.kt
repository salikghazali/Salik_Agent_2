package com.salik.agent.ui.finance

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.core.logging.EncryptedLogExporter
import com.salik.agent.data.finance.FinancePeriod
import com.salik.agent.data.finance.ManualTransactionStore
import com.salik.agent.data.finance.ParsedTransaction
import com.salik.agent.data.finance.SmsExpenseParser
import com.salik.agent.data.finance.TxCategory
import com.salik.agent.data.finance.TxType
import com.salik.agent.data.finance.salikFinanceDataStore
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.FreeGreen
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.PastelAmberInk
import com.salik.agent.ui.theme.PastelLavenderBg
import com.salik.agent.ui.theme.PastelLavenderInk
import com.salik.agent.ui.theme.PastelMintBg
import com.salik.agent.ui.theme.PastelMintInk
import com.salik.agent.ui.theme.PastelPinkBg
import com.salik.agent.ui.theme.PastelPinkInk
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * 100% On-Device Private SMS Income & Expense Dashboard.
 * - Never queries ContentResolver without READ_SMS permission.
 * - Never bounces back when denied; offers "Grant SMS Permission" +
 *   "View Sample / Manual Entry" fallback mode so the screen always works cleanly.
 * - Strictly excludes OTPs/verification codes and never uploads SMS data.
 */
@Composable
fun FinanceDashboardScreen(
    onBack: () -> Unit,
    onAskSalik: (String) -> Unit
) {
    val context = LocalContext.current
    val glass = LocalGlassTokens.current
    val scope = rememberCoroutineScope()
    val manualStore = remember(context) { ManualTransactionStore(context.applicationContext.salikFinanceDataStore) }

    var hasSmsPermission by remember {
        mutableStateOf(
            runCatching {
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
                    PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        )
    }
    var previewOrManualMode by remember { mutableStateOf(false) }
    var showAddEntryDialog by remember { mutableStateOf(false) }
    var permissionDeniedNote by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }

    var selectedPeriod by remember { mutableStateOf(FinancePeriod.THIS_MONTH) }
    var smsTransactions by remember { mutableStateOf<List<ParsedTransaction>>(emptyList()) }
    val manualTransactions by manualStore.transactionsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    var skippedOtpCount by remember { mutableIntStateOf(0) }
    var isScanning by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(manualTransactions.isNotEmpty()) {
        if (manualTransactions.isNotEmpty()) {
            previewOrManualMode = true
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasSmsPermission = granted
        permissionDeniedNote = !granted
        if (granted) {
            previewOrManualMode = false
            EncryptedLogExporter.record("Finance", "READ_SMS permission granted")
            refreshTick++
        } else {
            EncryptedLogExporter.record("Finance", "READ_SMS denied; manual/sample mode available", level = "WARN")
        }
    }

    LaunchedEffect(hasSmsPermission, refreshTick) {
        if (!hasSmsPermission) return@LaunchedEffect
        isScanning = true
        scanError = null
        val result = runCatching {
            withContext(Dispatchers.IO) {
                SmsExpenseParser.readFromDevice(context, maxScan = 350)
            }
        }
        result.onSuccess { (txList, otpCount) ->
            smsTransactions = txList
            skippedOtpCount = otpCount
            EncryptedLogExporter.record("Finance", "Scanned ${txList.size} bank alerts ($otpCount OTPs ignored)")
        }.onFailure { err ->
            scanError = err.message ?: "Unable to read SMS inbox on this device."
            EncryptedLogExporter.record("Finance", "SMS scan failed: ${scanError.orEmpty()}", level = "WARN")
        }
        isScanning = false
    }

    val allTransactions = remember(smsTransactions, manualTransactions, hasSmsPermission, previewOrManualMode) {
        if (hasSmsPermission) {
            manualTransactions + smsTransactions
        } else if (previewOrManualMode) {
            manualTransactions.ifEmpty { samplePreviewTransactions() }
        } else {
            emptyList()
        }
    }

    val isUsingSamplePreview = !hasSmsPermission && previewOrManualMode && manualTransactions.isEmpty()

    val filtered = remember(allTransactions, selectedPeriod) {
        SmsExpenseParser.filterByPeriod(allTransactions, selectedPeriod)
    }
    val summary = remember(filtered, skippedOtpCount) {
        SmsExpenseParser.summarize(filtered, skippedOtpCount)
    }
    val numFmt = remember { DecimalFormat("#,##0.##") }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(top = 12.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                    modifier = Modifier.size(48.dp).testTag("finance_back_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Private Finance",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (isUsingSamplePreview) {
                            "Sample Preview · add manual entries anytime"
                        } else {
                            "100% on-device · OTPs excluded"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUsingSamplePreview) PastelAmberInk else FreeGreen
                    )
                }
                if (hasSmsPermission || previewOrManualMode) {
                    Surface(
                        onClick = { showAddEntryDialog = true },
                        shape = CircleShape,
                        color = glass.cardFill,
                        shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                        modifier = Modifier.size(48.dp).testTag("finance_add_manual_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Add, contentDescription = "Add manual entry", modifier = Modifier.size(20.dp))
                        }
                    }
                }
                if (hasSmsPermission) {
                    Surface(
                        onClick = { refreshTick++ },
                        shape = CircleShape,
                        color = glass.cardFill,
                        shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                        modifier = Modifier.size(48.dp).testTag("finance_refresh_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Rescan SMS", modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            if (!hasSmsPermission && !previewOrManualMode) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    GlassCard(cornerRadius = 26.dp, contentPadding = PaddingValues(22.dp)) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .background(PastelMintBg, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = PastelMintInk,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                text = "Private SMS Expense Tracker",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Salik scans bank, UPI, card, and wallet alert SMS strictly on your phone to calculate income and expenses. OTPs and verification codes are always ignored, and nothing is ever uploaded.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (permissionDeniedNote) {
                                Text(
                                    text = "SMS permission was not granted. You can try again or continue with Sample / Manual Entry below.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PastelAmberInk
                                )
                            }
                            Button(
                                onClick = {
                                    runCatching { permissionLauncher.launch(Manifest.permission.READ_SMS) }
                                        .onFailure { permissionDeniedNote = true }
                                },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = glass.ctaFill,
                                    contentColor = glass.ctaContent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("finance_enable_sms_button")
                            ) {
                                Text("Grant SMS Permission")
                            }
                            OutlinedButton(
                                onClick = { previewOrManualMode = true },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("finance_sample_manual_button")
                            ) {
                                Text("View Sample / Manual Entry")
                            }
                        }
                    }
                }
                return@Column
            }

            if (isUsingSamplePreview) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PastelAmberInk.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Preview data shown — tap + to log real entries",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = PastelAmberInk,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                runCatching { permissionLauncher.launch(Manifest.permission.READ_SMS) }
                                    .onFailure { permissionDeniedNote = true }
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Grant SMS")
                        }
                    }
                }
            }

            scanError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }

            // Period filter chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(FinancePeriod.entries) { period ->
                    val selected = selectedPeriod == period
                    Surface(
                        onClick = { selectedPeriod = period },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) glass.ctaFill else glass.cardFill,
                        shadowElevation = if (glass.isDark || selected) 0.dp else 2.dp,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("finance_period_${period.name.lowercase()}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = period.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) glass.ctaContent else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            if (isScanning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FinanceStatCard(
                            label = "Income",
                            amount = SmsExpenseParser.formatInr(summary.totalIncome, summary.currency),
                            icon = Icons.AutoMirrored.Outlined.TrendingUp,
                            bgColor = if (glass.isDark) Color(0xFF173428) else PastelMintBg,
                            accent = PastelMintInk,
                            modifier = Modifier.weight(1f)
                        )
                        FinanceStatCard(
                            label = "Expense",
                            amount = SmsExpenseParser.formatInr(summary.totalExpense, summary.currency),
                            icon = Icons.AutoMirrored.Outlined.TrendingDown,
                            bgColor = if (glass.isDark) Color(0xFF3A1E2D) else PastelPinkBg,
                            accent = PastelPinkInk,
                            modifier = Modifier.weight(1f)
                        )
                        FinanceStatCard(
                            label = "Net",
                            amount = SmsExpenseParser.formatInr(summary.netBalance, summary.currency),
                            icon = Icons.Outlined.AccountBalanceWallet,
                            bgColor = if (glass.isDark) Color(0xFF28234A) else PastelLavenderBg,
                            accent = PastelLavenderInk,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (summary.byCategory.isNotEmpty()) {
                    item {
                        GlassCard(cornerRadius = 22.dp, contentPadding = PaddingValues(16.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Spending by Category",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val maxVal = summary.totalExpense.coerceAtLeast(1.0)
                                summary.byCategory.forEach { (cat, value) ->
                                    val ratio = (value / maxVal).toFloat().coerceIn(0f, 1f)
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(cat.label, style = MaterialTheme.typography.labelLarge)
                                            Text(
                                                SmsExpenseParser.formatInr(value, summary.currency),
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { ratio },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(999.dp)),
                                            color = AuroraLavender,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Surface(
                        onClick = {
                            val prompt = "Analyze my ${selectedPeriod.label.lowercase()} finances: " +
                                "Total Income ${SmsExpenseParser.formatInr(summary.totalIncome, summary.currency)}, " +
                                "Total Expense ${SmsExpenseParser.formatInr(summary.totalExpense, summary.currency)}, " +
                                "Net ${SmsExpenseParser.formatInr(summary.netBalance, summary.currency)}. " +
                                "Categories: ${summary.byCategory.entries.joinToString { "${it.key.label} ${SmsExpenseParser.formatInr(it.value, summary.currency)}" }}. " +
                                "Give 3 practical money-saving tips."
                            onAskSalik(prompt)
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = glass.cardFill,
                        shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("finance_ask_salik_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = AuroraLavender)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ask Salik about these totals",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "Sends only the anonymous summary totals, never raw SMS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = if (isUsingSamplePreview) {
                            "Sample Entries (${summary.transactions.size})"
                        } else {
                            "Recent Transactions (${summary.transactions.size}) · ${summary.skippedOtpCount} OTPs ignored"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }

                if (summary.transactions.isEmpty()) {
                    item {
                        GlassCard(cornerRadius = 20.dp, contentPadding = PaddingValues(18.dp)) {
                            Text(
                                text = "No bank, UPI, card, or wallet transaction SMS found for ${selectedPeriod.label.lowercase()}. Tap + to add a manual entry.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                items(summary.transactions.take(50), key = { it.id }) { tx ->
                    val isIncome = tx.type == TxType.INCOME
                    val dateLabel = remember(tx.timestampMs) {
                        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(tx.timestampMs))
                    }
                    GlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = tx.merchant,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${tx.category.label} · $dateLabel · ${tx.sender}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${if (isIncome) "+" else "-"}${SmsExpenseParser.formatInr(tx.amount, tx.currency)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isIncome) FreeGreen else PastelPinkInk
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddEntryDialog) {
        AddManualTransactionDialog(
            onDismiss = { showAddEntryDialog = false },
            onSave = { tx ->
                scope.launch { manualStore.add(tx) }
                previewOrManualMode = true
                showAddEntryDialog = false
                EncryptedLogExporter.record("Finance", "Added manual ${tx.type.name.lowercase()} (${tx.category.label})")
            }
        )
    }
}

@Composable
private fun AddManualTransactionDialog(
    onDismiss: () -> Unit,
    onSave: (ParsedTransaction) -> Unit
) {
    var type by remember { mutableStateOf(TxType.EXPENSE) }
    var amountDraft by remember { mutableStateOf("") }
    var merchantDraft by remember { mutableStateOf("") }
    var currencyDraft by remember { mutableStateOf("INR") }
    var category by remember { mutableStateOf(TxCategory.FOOD) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Add Manual Entry") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == TxType.EXPENSE,
                        onClick = { type = TxType.EXPENSE },
                        label = { Text("Expense") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = type == TxType.INCOME,
                        onClick = { type = TxType.INCOME },
                        label = { Text("Income") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                OutlinedTextField(
                    value = amountDraft,
                    onValueChange = { amountDraft = it; errorText = null },
                    label = { Text("Amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("finance_manual_amount")
                )
                OutlinedTextField(
                    value = merchantDraft,
                    onValueChange = { merchantDraft = it },
                    label = { Text("Title / Merchant") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("finance_manual_merchant")
                )
                OutlinedTextField(
                    value = currencyDraft,
                    onValueChange = { currencyDraft = it.take(4).uppercase(Locale.US) },
                    label = { Text("Currency (INR, ₹, USD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(TxCategory.entries) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                errorText?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountDraft.trim().replace(",", "").toDoubleOrNull()
                    if (amount == null || amount <= 0.0) {
                        errorText = "Enter a valid positive amount."
                        return@Button
                    }
                    onSave(
                        ParsedTransaction(
                            id = "manual_${UUID.randomUUID()}",
                            type = type,
                            amount = amount,
                            currency = currencyDraft.ifBlank { "INR" },
                            merchant = merchantDraft.trim().ifBlank { "Manual Entry" },
                            category = category,
                            timestampMs = System.currentTimeMillis(),
                            sender = "Manual",
                            redactedPreview = "Manually entered"
                        )
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("finance_manual_save")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}

private fun samplePreviewTransactions(): List<ParsedTransaction> {
    val now = System.currentTimeMillis()
    val hour = 60L * 60L * 1000L
    return listOf(
        ParsedTransaction("sample_1", TxType.INCOME, 45000.0, "INR", "Monthly Salary", TxCategory.TRANSFER, now - hour * 2, "NEFT", "Sample Indian salary credit"),
        ParsedTransaction("sample_2", TxType.EXPENSE, 1250.0, "INR", "HDFC UPI Groceries", TxCategory.FOOD, now - hour * 6, "HDFC", "Sample UPI grocery debit"),
        ParsedTransaction("sample_3", TxType.EXPENSE, 1840.0, "INR", "PhonePe Electricity Bill", TxCategory.BILLS, now - hour * 12, "PhonePe", "Sample utility bill"),
        ParsedTransaction("sample_4", TxType.EXPENSE, 3000.0, "INR", "SBI ATM Withdrawal", TxCategory.TRANSFER, now - hour * 18, "SBI", "Sample ATM cash withdrawal"),
        ParsedTransaction("sample_5", TxType.EXPENSE, 299.0, "INR", "Paytm Recharge", TxCategory.BILLS, now - hour * 24, "Paytm", "Sample mobile recharge"),
        ParsedTransaction("sample_6", TxType.EXPENSE, 2499.0, "INR", "Amazon Pay Shopping", TxCategory.SHOPPING, now - hour * 30, "Amazon Pay", "Sample online purchase")
    )
}

@Composable
private fun FinanceStatCard(
    label: String,
    amount: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    bgColor: Color,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = bgColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = amount,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
