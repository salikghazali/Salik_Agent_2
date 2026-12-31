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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.salik.agent.data.finance.FinancePeriod
import com.salik.agent.data.finance.ParsedTransaction
import com.salik.agent.data.finance.SmsExpenseParser
import com.salik.agent.data.finance.TxType
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.FreeGreen
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.PastelLavenderBg
import com.salik.agent.ui.theme.PastelLavenderInk
import com.salik.agent.ui.theme.PastelMintBg
import com.salik.agent.ui.theme.PastelMintInk
import com.salik.agent.ui.theme.PastelPinkBg
import com.salik.agent.ui.theme.PastelPinkInk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 100% On-Device Private SMS Income & Expense Dashboard.
 * - Requests READ_SMS ONLY when the user taps "Enable Local SMS Scan".
 * - Strictly excludes OTPs/verification codes and never uploads SMS data.
 */
@Composable
fun FinanceDashboardScreen(
    onBack: () -> Unit,
    onAskSalik: (String) -> Unit
) {
    val context = LocalContext.current
    val glass = LocalGlassTokens.current

    var hasSmsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var selectedPeriod by remember { mutableStateOf(FinancePeriod.THIS_MONTH) }
    var allTransactions by remember { mutableStateOf<List<ParsedTransaction>>(emptyList()) }
    var skippedOtpCount by remember { mutableIntStateOf(0) }
    var isScanning by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasSmsPermission = granted
        if (granted) refreshTick++
    }

    LaunchedEffect(hasSmsPermission, refreshTick) {
        if (!hasSmsPermission) return@LaunchedEffect
        isScanning = true
        val (txList, otpCount) = withContext(Dispatchers.IO) {
            SmsExpenseParser.readFromDevice(context, maxScan = 350)
        }
        allTransactions = txList
        skippedOtpCount = otpCount
        isScanning = false
    }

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
                        text = "100% on-device · OTPs excluded",
                        style = MaterialTheme.typography.labelSmall,
                        color = FreeGreen
                    )
                }
                if (hasSmsPermission) {
                    Surface(
                        onClick = { refreshTick++ },
                        shape = CircleShape,
                        color = glass.cardFill,
                        shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Rescan SMS", modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            if (!hasSmsPermission) {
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
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.READ_SMS) },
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
                                Text("Enable Local SMS Scan")
                            }
                        }
                    }
                }
                return@Column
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
                // 3 Pastel Summary Cards: Income (Mint), Expense (Blush Pink), Net Balance (Lavender)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FinanceStatCard(
                            label = "Income",
                            amount = "${summary.currency} ${numFmt.format(summary.totalIncome)}",
                            icon = Icons.AutoMirrored.Outlined.TrendingUp,
                            bgColor = if (glass.isDark) Color(0xFF173428) else PastelMintBg,
                            accent = PastelMintInk,
                            modifier = Modifier.weight(1f)
                        )
                        FinanceStatCard(
                            label = "Expense",
                            amount = "${summary.currency} ${numFmt.format(summary.totalExpense)}",
                            icon = Icons.AutoMirrored.Outlined.TrendingDown,
                            bgColor = if (glass.isDark) Color(0xFF3A1E2D) else PastelPinkBg,
                            accent = PastelPinkInk,
                            modifier = Modifier.weight(1f)
                        )
                        FinanceStatCard(
                            label = "Net",
                            amount = "${summary.currency} ${numFmt.format(summary.netBalance)}",
                            icon = Icons.Outlined.AccountBalanceWallet,
                            bgColor = if (glass.isDark) Color(0xFF28234A) else PastelLavenderBg,
                            accent = PastelLavenderInk,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Category breakdown bars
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
                                                "${summary.currency} ${numFmt.format(value)}",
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

                // Ask Salik shortcut
                item {
                    Surface(
                        onClick = {
                            val prompt = "Analyze my ${selectedPeriod.label.lowercase()} finances: " +
                                "Total Income ${summary.currency} ${numFmt.format(summary.totalIncome)}, " +
                                "Total Expense ${summary.currency} ${numFmt.format(summary.totalExpense)}, " +
                                "Net ${summary.currency} ${numFmt.format(summary.netBalance)}. " +
                                "Categories: ${summary.byCategory.entries.joinToString { "${it.key.label} ${numFmt.format(it.value)}" }}. " +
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
                        text = "Recent Transactions (${summary.transactions.size}) · ${summary.skippedOtpCount} OTPs ignored",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }

                if (summary.transactions.isEmpty()) {
                    item {
                        GlassCard(cornerRadius = 20.dp, contentPadding = PaddingValues(18.dp)) {
                            Text(
                                text = "No bank, UPI, card, or wallet transaction SMS found for ${selectedPeriod.label.lowercase()}.",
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
                                text = "${if (isIncome) "+" else "-"}${tx.currency} ${numFmt.format(tx.amount)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isIncome) FreeGreen else PastelPinkInk
                            )
                        }
                    }
                }
            }
        }
    }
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
