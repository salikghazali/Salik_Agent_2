package com.salik.agent.data.finance

import android.content.Context
import android.provider.Telephony
import com.salik.agent.core.crypto.KeyMasker
import java.util.Calendar
import java.util.Locale

enum class TxType { INCOME, EXPENSE }

enum class TxCategory(val label: String) {
    FOOD("Food"),
    SHOPPING("Shopping"),
    BILLS("Bills"),
    TRANSFER("Transfer"),
    TRAVEL("Travel"),
    OTHER("Other")
}

enum class FinancePeriod(val label: String) {
    TODAY("Today"),
    THIS_WEEK("This Week"),
    THIS_MONTH("This Month"),
    ALL("All")
}

data class ParsedTransaction(
    val id: String,
    val type: TxType,
    val amount: Double,
    val currency: String,
    val merchant: String,
    val category: TxCategory,
    val timestampMs: Long,
    val sender: String,
    val redactedPreview: String
)

data class FinanceSummary(
    val currency: String,
    val totalIncome: Double,
    val totalExpense: Double,
    val netBalance: Double,
    val byCategory: Map<TxCategory, Double>,
    val transactions: List<ParsedTransaction>,
    val skippedOtpCount: Int
)

/**
 * 100% on-device SMS bank / UPI / card / wallet parser.
 * - Strictly excludes OTP / verification / login / promo messages.
 * - Never logs or uploads SMS contents.
 */
object SmsExpenseParser {

    private val otpExclusionRegex = Regex(
        """\b(otp|one[- ]?time|verification code|verify|passcode|pin is|do not share|login code|cvv|2fa|auth code)\b""",
        RegexOption.IGNORE_CASE
    )

    private val promoExclusionRegex = Regex(
        """\b(offer|discount|cashback up to|win|prize|loan approved|pre-approved|apply now|unsubscribe|limited time|flat \d+%)\b""",
        RegexOption.IGNORE_CASE
    )

    private val debitRegex = Regex(
        """\b(debited|spent|paid|withdrawn|sent|purchase|charged|txn of|payment of|transferred to|deducted)\b""",
        RegexOption.IGNORE_CASE
    )

    private val creditRegex = Regex(
        """\b(credited|received|deposited|refund|salary|cashback received|transferred from|added to)\b""",
        RegexOption.IGNORE_CASE
    )

    private val amountPatterns = listOf(
        Regex("""(PKR|Rs\.?|INR|₹|\$|USD)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE),
        Regex("""([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(PKR|Rs\.?|INR|USD)""", RegexOption.IGNORE_CASE)
    )

    private val merchantRegex = Regex(
        """(?:\bat\b|\bto\b|\bfrom\b|\bvia\b|\bfor\b)\s+([A-Za-z0-9&._\- ]{2,28})""",
        RegexOption.IGNORE_CASE
    )

    fun isOtpOrSensitive(body: String): Boolean {
        return otpExclusionRegex.containsMatchIn(body)
    }

    fun parseMessage(
        id: String,
        sender: String,
        body: String,
        timestampMs: Long
    ): ParsedTransaction? {
        val clean = body.trim()
        if (clean.length < 10) return null
        if (isOtpOrSensitive(clean)) return null
        if (promoExclusionRegex.containsMatchIn(clean) && !debitRegex.containsMatchIn(clean) && !creditRegex.containsMatchIn(clean)) {
            return null
        }

        val hasCredit = creditRegex.containsMatchIn(clean)
        val hasDebit = debitRegex.containsMatchIn(clean)
        if (!hasCredit && !hasDebit) return null

        val type = when {
            hasCredit && !hasDebit -> TxType.INCOME
            hasDebit && !hasCredit -> TxType.EXPENSE
            // If both words appear (e.g., "refund credited for purchase"), prefer credit
            clean.contains("refund", ignoreCase = true) || clean.contains("credited", ignoreCase = true) -> TxType.INCOME
            else -> TxType.EXPENSE
        }

        val (currency, amount) = extractCurrencyAndAmount(clean) ?: return null
        if (amount <= 0.0 || amount > 100_000_000.0) return null

        val merchant = extractMerchant(clean, sender)
        val category = detectCategory(clean, merchant)
        val redacted = KeyMasker.redactOtpCodes(clean).take(120)

        return ParsedTransaction(
            id = id,
            type = type,
            amount = amount,
            currency = currency,
            merchant = merchant,
            category = category,
            timestampMs = timestampMs,
            sender = sender.take(24),
            redactedPreview = redacted
        )
    }

    fun extractCurrencyAndAmount(text: String): Pair<String, Double>? {
        val firstMatch = amountPatterns[0].find(text)
        if (firstMatch != null) {
            val currency = normalizeCurrency(firstMatch.groupValues[1])
            val amount = firstMatch.groupValues[2].replace(",", "").toDoubleOrNull()
            if (amount != null) return currency to amount
        }
        val secondMatch = amountPatterns[1].find(text)
        if (secondMatch != null) {
            val amount = secondMatch.groupValues[1].replace(",", "").toDoubleOrNull()
            val currency = normalizeCurrency(secondMatch.groupValues[2])
            if (amount != null) return currency to amount
        }
        return null
    }

    fun normalizeCurrency(raw: String): String = when {
        raw.contains("PKR", ignoreCase = true) -> "PKR"
        raw.contains("₹") || raw.contains("INR", ignoreCase = true) -> "INR"
        raw.contains("$") || raw.contains("USD", ignoreCase = true) -> "USD"
        raw.contains("RS", ignoreCase = true) -> "Rs"
        else -> raw.uppercase(Locale.US)
    }

    fun detectCategory(body: String, merchant: String): TxCategory {
        val haystack = "$body $merchant".lowercase(Locale.US)
        return when {
            listOf("foodpanda", "zomato", "swiggy", "kfc", "mcdonald", "pizza", "cafe", "coffee", "restaurant", "bakery", "burger", "dining").any { it in haystack } -> TxCategory.FOOD
            listOf("amazon", "daraz", "flipkart", "mart", "store", "shop", "mall", "nike", "zar", "grocery", "supermarket").any { it in haystack } -> TxCategory.SHOPPING
            listOf("electric", "bill", "water", "gas", "internet", "wifi", "ptcl", "airtel", "jio", "jazz", "telenor", "zong", "recharge", "mobile", "postpaid", "netflix", "rent").any { it in haystack } -> TxCategory.BILLS
            listOf("uber", "careem", "ola", "indrive", "fuel", "petrol", "pso", "shell", "flight", "airline", "train", "bus", "ticket", "toll", "metro").any { it in haystack } -> TxCategory.TRAVEL
            listOf("upi", "neft", "imps", "raast", "easypaisa", "jazzcash", "sadapay", "nayapay", "transferred", "sent to", "received from", "bank").any { it in haystack } -> TxCategory.TRANSFER
            else -> TxCategory.OTHER
        }
    }

    private fun extractMerchant(body: String, sender: String): String {
        val match = merchantRegex.find(body)
        if (match != null) {
            val cleaned = match.groupValues[1]
                .replace(Regex("""\b(on|ref|txn|avl|bal|ending|card|acct|a/c)\b.*""", RegexOption.IGNORE_CASE), "")
                .trim(' ', '.', ',', '-', ':', ';')
            if (cleaned.length >= 2) return cleaned.take(26)
        }
        return sender.trim().ifBlank { "Bank Alert" }.take(24)
    }

    fun filterByPeriod(
        transactions: List<ParsedTransaction>,
        period: FinancePeriod,
        nowMs: Long = System.currentTimeMillis()
    ): List<ParsedTransaction> {
        if (period == FinancePeriod.ALL) return transactions
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val cutoff = when (period) {
            FinancePeriod.TODAY -> cal.timeInMillis
            FinancePeriod.THIS_WEEK -> cal.timeInMillis - (6L * 24L * 60L * 60L * 1000L)
            FinancePeriod.THIS_MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.timeInMillis
            }
            FinancePeriod.ALL -> 0L
        }
        return transactions.filter { it.timestampMs >= cutoff }
    }

    fun summarize(
        transactions: List<ParsedTransaction>,
        skippedOtpCount: Int = 0
    ): FinanceSummary {
        val dominantCurrency = transactions
            .groupingBy { it.currency }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key ?: "Rs"

        val income = transactions.filter { it.type == TxType.INCOME }.sumOf { it.amount }
        val expense = transactions.filter { it.type == TxType.EXPENSE }.sumOf { it.amount }
        val byCat = transactions
            .filter { it.type == TxType.EXPENSE }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
            .associate { it.key to it.value }

        return FinanceSummary(
            currency = dominantCurrency,
            totalIncome = income,
            totalExpense = expense,
            netBalance = income - expense,
            byCategory = byCat,
            transactions = transactions.sortedByDescending { it.timestampMs },
            skippedOtpCount = skippedOtpCount
        )
    }

    /**
     * Reads SMS inbox strictly on-device when READ_SMS permission has been granted.
     * Returns an empty list safely if permission is missing or the device throws.
     */
    fun readFromDevice(context: Context, maxScan: Int = 300): Pair<List<ParsedTransaction>, Int> {
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_SMS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted) return emptyList<ParsedTransaction>() to 0

        val parsed = mutableListOf<ParsedTransaction>()
        var skippedOtp = 0
        runCatching {
            val projection = arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE
            )
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
                val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
                var count = 0
                while (cursor.moveToNext() && count < maxScan) {
                    count++
                    runCatching {
                        val id = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else "$count"
                        val sender = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty() else "SMS"
                        val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
                        val dateMs = if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()
                        if (body.isBlank()) return@runCatching
                        if (isOtpOrSensitive(body)) {
                            skippedOtp++
                            return@runCatching
                        }
                        parseMessage(id.ifBlank { "sms_$count" }, sender, body, dateMs)?.let { parsed.add(it) }
                    }
                }
            }
        }
        return parsed to skippedOtp
    }
}
