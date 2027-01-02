// >>>>>>>>>> CHANGE_START: AppRegionIndia (defaults changed PK -> IN) >>>>>>>>>>
package com.salik.agent.core.region

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Calendar
import java.util.Currency
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Single source of truth for India regional defaults:
 * INR (₹) with Indian grouping, Asia/Kolkata (IST, +05:30), Indian banks/UPI/travel/scam signals.
 */
object AppRegionIndia {
    const val COUNTRY_CODE = "IN"
    const val DEFAULT_CURRENCY = "INR"
    const val CURRENCY_SYMBOL = "₹"
    const val TIMEZONE_ID = "Asia/Kolkata"
    const val LOCALE_EN = "en-IN"
    const val LOCALE_HI = "hi-IN"
    const val LOCALE_UR = "ur-IN"

    val istZoneId: ZoneId = ZoneId.of(TIMEZONE_ID)
    val istTimeZone: TimeZone = TimeZone.getTimeZone(TIMEZONE_ID)
    private val indianLocale: Locale = Locale.Builder().setLanguage("en").setRegion("IN").build()

    val indianBanks = listOf(
        "HDFC Bank", "ICICI Bank", "State Bank of India", "SBI", "Axis Bank",
        "Kotak Mahindra", "PNB", "Bank of Baroda", "Canara Bank", "Union Bank",
        "IDFC First", "YES Bank", "IndusInd", "Federal Bank"
    )

    val indianWallets = listOf(
        "Paytm", "PhonePe", "Google Pay", "GPay", "BHIM UPI", "Amazon Pay", "CRED", "Mobikwik"
    )

    val indianTravelProviders = listOf(
        "IRCTC", "IndiGo", "Air India", "Vistara", "SpiceJet", "Akasa Air",
        "MakeMyTrip", "Goibibo", "RedBus", "OYO", "Uber", "Ola"
    )

    val indianScamKeywords = listOf(
        "aadhaar", "kyc", "pan card", "trai", "cbi", "income tax", "lottery",
        "lucky draw", "prize", "urgent block", "sim block", "refund scam", "digital arrest",
        "you won", "claim prize", "account blocked", "account suspended", "free loan",
        "انعام جیتا", "لاٹری", "اکاؤنٹ بلاک", "लॉटरी", "इनाम", "खाता बंद"
    )

    fun formatInr(amount: Double?): String {
        if (amount == null || amount.isNaN()) return "₹0"
        val isNeg = amount < 0
        val absVal = kotlin.math.abs(amount)
        val hasFraction = absVal % 1.0 != 0.0
        val raw = if (hasFraction) {
            String.format(Locale.US, "%.2f", absVal)
        } else {
            absVal.toLong().toString()
        }
        val dotIdx = raw.indexOf('.')
        val intPart = if (dotIdx >= 0) raw.substring(0, dotIdx) else raw
        val fracPart = if (dotIdx >= 0) raw.substring(dotIdx) else ""
        val grouped = if (intPart.length <= 3) {
            intPart
        } else {
            val lastThree = intPart.takeLast(3)
            val rest = intPart.dropLast(3)
            val restGrouped = rest.reversed().chunked(2).joinToString(",").reversed()
            "$restGrouped,$lastThree"
        }
        return if (isNeg) "-$CURRENCY_SYMBOL$grouped$fracPart" else "$CURRENCY_SYMBOL$grouped$fracPart"
    }

    fun formatAmount(amount: Double?, currency: String?): String {
        val safeCurrency = currency?.trim()?.uppercase(Locale.ROOT).orEmpty().ifEmpty { DEFAULT_CURRENCY }
        return if (safeCurrency == DEFAULT_CURRENCY || safeCurrency == "RS" || safeCurrency == "₹") {
            formatInr(amount)
        } else {
            if (amount == null) "$safeCurrency 0" else "$safeCurrency ${amount.toLong()}"
        }
    }

    fun formatDateIst(millis: Long, pattern: String = "dd MMM yyyy, hh:mm a"): String {
        val sdf = SimpleDateFormat(pattern, indianLocale)
        sdf.timeZone = istTimeZone
        return sdf.format(Date(millis))
    }

    fun istCalendar(): Calendar = Calendar.getInstance(istTimeZone, indianLocale)
}
// <<<<<<<<<< CHANGE_END <<<<<<<<<<
