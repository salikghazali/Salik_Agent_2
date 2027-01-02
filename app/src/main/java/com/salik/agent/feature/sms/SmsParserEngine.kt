package com.salik.agent.feature.sms

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Dual-mode SMS Intelligence parser:
 * 1) Structured JSON AI parser (Gemini when configured).
 * 2) Comprehensive offline Urdu/Roman-Urdu/English regex fallback.
 * Never logs OTP codes or full card numbers.
 */
class SmsParserEngine(
    private val aiParser: suspend (sender: String, body: String, timestamp: Long) -> String? = { _, _, _ -> null },
    private val clockNowMs: () -> Long = { System.currentTimeMillis() },
    private val zoneId: ZoneId = com.salik.agent.core.region.AppRegionIndia.istZoneId
) {
    suspend fun parse(raw: RawSms): ParsedSms {
        val aiJson = runCatching { aiParser(raw.sender, raw.body, raw.timestamp) }.getOrNull()
        if (!aiJson.isNullOrBlank()) {
            runCatching { return parseJson(raw, aiJson) }
        }
        return regexFallback(raw)
    }

    internal fun parseJson(raw: RawSms, jsonText: String): ParsedSms {
        val clean = jsonText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val o = JSONObject(clean)

        val category = o.optString("category", "OTHER").uppercase(Locale.ROOT).let {
            runCatching { SmsCategory.valueOf(it) }.getOrDefault(SmsCategory.OTHER)
        }
        val txn = o.optJSONObject("transaction")
        val otp = o.optJSONObject("otp")
        val bill = o.optJSONObject("bill")
        val travel = o.optJSONObject("travel")
        val reminder = o.optJSONObject("reminder")
        val linksArr = o.optJSONArray("links")
        val actionsArr = o.optJSONArray("actions")

        val isOtp = category == SmsCategory.OTP
        val isSpam = o.optBoolean("is_spam_or_phishing", false) || category == SmsCategory.SPAM

        return ParsedSms(
            smsId = raw.smsId,
            sender = o.optStringOrNull("sender_name") ?: raw.sender,
            body = raw.body,
            timestamp = raw.timestamp,
            category = if (isSpam) SmsCategory.SPAM else category,
            summaryUr = o.optStringOrNull("summary_ur"),
            summaryEn = o.optStringOrNull("summary_en"),
            confidence = o.optDouble("confidence", 0.8).toFloat().coerceIn(0f, 1f),
            amount = o.optDoubleOrNull("amount") ?: bill?.optDoubleOrNull("amount"),
            currency = o.optStringOrNull("currency") ?: detectCurrency(raw.sender, raw.body),
            txnType = txn?.optStringOrNull("type"),
            bankOrWallet = txn?.optStringOrNull("bank_or_wallet"),
            merchant = txn?.optStringOrNull("merchant"),
            balanceAfter = txn?.optDoubleOrNull("balance_after"),
            txnId = txn?.optStringOrNull("txn_id"),
            otpCode = otp?.optStringOrNull("code"),
            otpService = otp?.optStringOrNull("service"),
            otpExpirySeconds = otp?.optIntOrNull("expiry_seconds"),
            billerName = bill?.optStringOrNull("biller_name"),
            billAccountNo = bill?.optStringOrNull("account_no"),
            billDueDate = bill?.optStringOrNull("due_date"),
            billRecurring = bill?.optBoolean("recurring", false) ?: false,
            travelType = travel?.optStringOrNull("type"),
            travelProvider = travel?.optStringOrNull("provider"),
            pnrOrTicket = travel?.optStringOrNull("pnr_or_ticket"),
            travelFrom = travel?.optStringOrNull("from"),
            travelTo = travel?.optStringOrNull("to"),
            departureDatetime = travel?.optStringOrNull("departure_datetime"),
            arrivalDatetime = travel?.optStringOrNull("arrival_datetime"),
            checkinDatetime = travel?.optStringOrNull("checkin_datetime"),
            checkoutDatetime = travel?.optStringOrNull("checkout_datetime"),
            passengerName = travel?.optStringOrNull("passenger_name"),
            seatOrRoom = travel?.optStringOrNull("seat_or_room"),
            reminderNeeded = if (isOtp) false else (reminder?.optBoolean("needed", false) ?: false),
            reminderTitleUr = if (isOtp) null else reminder?.optStringOrNull("title_ur"),
            reminderDatetime = if (isOtp) null else reminder?.optStringOrNull("datetime"),
            reminderAdvanceMinutes = if (isOtp) null else reminder?.optIntOrNull("advance_minutes"),
            reminderPriority = reminder?.optStringOrNull("priority") ?: "MEDIUM",
            calendarAutoSave = if (isOtp) false else o.optBoolean("calendar_auto_save", false),
            isSpamOrPhishing = isSpam,
            urgent = o.optBoolean("urgent", false),
            links = buildList {
                if (linksArr != null) {
                    for (i in 0 until linksArr.length()) {
                        linksArr.optString(i).trim().takeIf { it.isNotEmpty() }?.let(::add)
                    }
                }
            }.ifEmpty { extractLinks(raw.body) },
            actions = buildList {
                if (actionsArr != null) {
                    for (i in 0 until actionsArr.length()) {
                        actionsArr.optString(i).trim().takeIf { it.isNotEmpty() }?.let(::add)
                    }
                }
            }
        )
    }

    internal fun regexFallback(raw: RawSms): ParsedSms {
        val body = raw.body
        val lower = body.lowercase(Locale.ROOT)
        val links = extractLinks(body)
        val currency = detectCurrency(raw.sender, body)

        // 1. OTP (never schedule reminder or calendar)
        val otpMatch = OTP_REGEX.find(body)
        if (otpMatch != null || lower.contains("otp") || lower.contains("verification code") ||
            lower.contains("one-time password") || body.contains("او ٹی پی") || body.contains("ओटीपी")
        ) {
            val expiryMatch = EXPIRY_REGEX.find(body)
            val expirySeconds = expiryMatch?.let { m ->
                val n = m.groupValues[1].toIntOrNull() ?: return@let null
                if (m.groupValues[2].startsWith("sec", true)) n else n * 60
            }
            return ParsedSms(
                smsId = raw.smsId,
                sender = raw.sender,
                body = body,
                timestamp = raw.timestamp,
                category = SmsCategory.OTP,
                summaryUr = "${raw.sender} کا او ٹی پی کوڈ موصول ہوا",
                summaryEn = "OTP code received from ${raw.sender}",
                confidence = 0.88f,
                otpCode = otpMatch?.groupValues?.getOrNull(1),
                otpService = raw.sender,
                otpExpirySeconds = expirySeconds,
                reminderNeeded = false,
                calendarAutoSave = false,
                links = links,
                actions = listOf("COPY_OTP")
            )
        }

        // 2. Spam / Phishing signals checked before promo/bill
        // >>>>>>>>>> CHANGE_START: India Scam Keywords (Aadhaar/PAN/TRAI/CBI/Digital Arrest) >>>>>>>>>>
        val phishingSignals = com.salik.agent.core.region.AppRegionIndia.indianScamKeywords + listOf(
            "fake", "kyc expired", "account blocked", "account suspended", "urgent kyc", "click immediately"
        )
        val suspiciousShortUrl = links.any { url ->
            val u = url.lowercase(Locale.ROOT)
            u.contains("bit.ly") || u.contains("tinyurl") || u.contains(".xyz") || u.contains(".top")
        }
        if (phishingSignals.any { lower.contains(it) || body.contains(it) } ||
            (suspiciousShortUrl && (lower.contains("win") || lower.contains("urgent") || lower.contains("verify") || lower.contains("kyc")))
        ) {
        // <<<<<<<<<< CHANGE_END <<<<<<<<<<
            return ParsedSms(
                smsId = raw.smsId,
                sender = raw.sender,
                body = body,
                timestamp = raw.timestamp,
                category = SmsCategory.SPAM,
                summaryUr = "مشکوک یا فِشنگ پیغام — لنک نہ کھولیں",
                summaryEn = "Suspicious spam/phishing alert — avoid links",
                confidence = 0.82f,
                isSpamOrPhishing = true,
                urgent = false,
                links = links
            )
        }

        val amount = AMOUNT_REGEX.find(body)?.let { match ->
            (match.groupValues[1].ifBlank { match.groupValues[2] })
                .replace(",", "")
                .toDoubleOrNull()
        }
        val dueIso = extractDateIso(body)

        // 3. Bill Reminder
        val billWords = listOf(
            "bill", "due", "pay before", "electricity", "bescom", "tata power", "adani", "bses",
            "gas bill", "indane", "hp gas", "broadband", "jiofiber", "airtel", "internet", "emi",
            "credit card", "school fee", "premium", "rent", "بل", "واجب الادا", "آخری تاریخ", "बिल", "देय"
        )
        if (billWords.any { lower.contains(it) || body.contains(it) } && (dueIso != null || amount != null)) {
            val dueDateOnly = dueIso?.take(10)
            val accountNo = ACCOUNT_REGEX.find(body)?.groupValues?.getOrNull(1)
            return ParsedSms(
                smsId = raw.smsId,
                sender = raw.sender,
                body = body,
                timestamp = raw.timestamp,
                category = SmsCategory.BILL_REMINDER,
                summaryUr = if (amount != null && dueDateOnly != null) {
                    "${raw.sender} کا بل $currency ${amount.toLong()} · آخری تاریخ $dueDateOnly"
                } else {
                    "${raw.sender} کا بل واجب الادا ہے"
                },
                summaryEn = if (amount != null && dueDateOnly != null) {
                    "${raw.sender} bill of $currency ${amount.toLong()} due $dueDateOnly"
                } else {
                    "${raw.sender} bill reminder"
                },
                confidence = 0.84f,
                amount = amount,
                currency = currency,
                billerName = raw.sender,
                billAccountNo = accountNo,
                billDueDate = dueDateOnly,
                billRecurring = lower.contains("monthly") || lower.contains("emi") || lower.contains("credit card"),
                reminderNeeded = dueDateOnly != null,
                reminderTitleUr = "بل ادا کریں: ${raw.sender}" + (amount?.let { " ($currency ${it.toLong()})" } ?: ""),
                reminderDatetime = dueIso,
                reminderAdvanceMinutes = 1440,
                reminderPriority = "HIGH",
                calendarAutoSave = false,
                urgent = true,
                links = links,
                actions = listOf("MARK_PAID", "CALL_BILLER")
            )
        }

        // 4. Travel
        val travelWords = listOf(
            "flight", "ticket", "pnr", "train", "bus", "hotel", "check-in", "checkin", "boarding",
            "departure", "irctc", "indigo", "air india", "vistara", "spicejet", "akasa", "makemytrip",
            "goibibo", "redbus", "oyo", "uber", "ola", "ٹکٹ", "سفر", "فلائٹ", "ٹرین", "ہوٹل", "टिकट", "यात्रा"
        )
        if (travelWords.any { lower.contains(it) || body.contains(it) }) {
            val pnr = PNR_REGEX.find(body)?.groupValues?.getOrNull(1)
            val route = ROUTE_REGEX.find(body)
            val from = route?.groupValues?.getOrNull(1)?.trim()
            val to = route?.groupValues?.getOrNull(2)?.trim()
            val travelType = when {
                lower.contains("flight") || lower.contains("indigo") || lower.contains("air india") ||
                    lower.contains("vistara") || lower.contains("spicejet") || lower.contains("akasa") ||
                    lower.contains("boarding") || body.contains("فلائٹ") -> "FLIGHT"
                lower.contains("train") || lower.contains("irctc") || body.contains("ٹرین") -> "TRAIN"
                lower.contains("bus") || lower.contains("redbus") -> "BUS"
                lower.contains("hotel") || lower.contains("oyo") || lower.contains("check-in") || body.contains("ہوٹل") -> "HOTEL"
                else -> "OTHER"
            }
            val titleUr = buildString {
                append("سفر: ")
                if (!from.isNullOrBlank() && !to.isNullOrBlank()) append("$from → $to") else append(raw.sender)
                if (!pnr.isNullOrBlank()) append(" (PNR $pnr)")
            }
            return ParsedSms(
                smsId = raw.smsId,
                sender = raw.sender,
                body = body,
                timestamp = raw.timestamp,
                category = SmsCategory.TRAVEL,
                summaryUr = titleUr,
                summaryEn = buildString {
                    append("$travelType booking")
                    if (!from.isNullOrBlank() && !to.isNullOrBlank()) append(": $from → $to")
                    if (!pnr.isNullOrBlank()) append(" (PNR $pnr)")
                },
                confidence = 0.82f,
                amount = amount,
                currency = currency,
                travelType = travelType,
                travelProvider = raw.sender,
                pnrOrTicket = pnr,
                travelFrom = from,
                travelTo = to,
                departureDatetime = if (travelType != "HOTEL") dueIso else null,
                checkinDatetime = if (travelType == "HOTEL") dueIso else null,
                reminderNeeded = dueIso != null,
                reminderTitleUr = titleUr,
                reminderDatetime = dueIso,
                reminderAdvanceMinutes = 120,
                reminderPriority = "HIGH",
                calendarAutoSave = dueIso != null,
                links = links,
                actions = if (dueIso != null) listOf("ADD_TO_CALENDAR", "OPEN_TICKET") else listOf("OPEN_TICKET")
            )
        }

        // 5. Transaction
        val txnWords = listOf(
            "debited", "credited", "spent", "received", "upi", "transfer", "balance", "txn",
            "payment", "paytm", "phonepe", "gpay", "google pay", "bhim", "amazon pay", "cred",
            "mobikwik", "hdfc", "icici", "sbi", "axis", "kotak", "pnb", "idfc", "atm",
            "ڈیبٹ", "کریڈٹ", "رقم", "भुगतान", "खाता"
        )
        if (txnWords.any { lower.contains(it) || body.contains(it) } && amount != null) {
            val isRefund = lower.contains("refund")
            val isCredit = isRefund || lower.contains("credited") || lower.contains("received") || body.contains("کریڈٹ")
            val txnType = when {
                isRefund -> "REFUND"
                lower.contains("upi") -> "UPI"
                isCredit -> "CREDIT"
                else -> "DEBIT"
            }
            val balanceAfter = BALANCE_REGEX.find(body)?.groupValues?.getOrNull(1)
                ?.replace(",", "")?.toDoubleOrNull()
            val txnId = TXN_ID_REGEX.find(body)?.groupValues?.getOrNull(1)
            return ParsedSms(
                smsId = raw.smsId,
                sender = raw.sender,
                body = body,
                timestamp = raw.timestamp,
                category = SmsCategory.TRANSACTION,
                summaryUr = if (isCredit) {
                    "${raw.sender}: $currency ${amount.toLong()} موصول"
                } else {
                    "${raw.sender}: $currency ${amount.toLong()} خرچ"
                },
                summaryEn = if (isCredit) {
                    "${raw.sender}: $currency ${amount.toLong()} credited"
                } else {
                    "${raw.sender}: $currency ${amount.toLong()} debited"
                },
                confidence = 0.85f,
                amount = amount,
                currency = currency,
                txnType = txnType,
                bankOrWallet = raw.sender,
                balanceAfter = balanceAfter,
                txnId = txnId,
                links = links
            )
        }

        // 6. Promotion
        val promoWords = listOf(
            "sale", "discount", "offer", "promo", "flat ", "% off", "unsubscribe", "bundle",
            "subscribe", "رعایت", "آفر", "سیل"
        )
        if (promoWords.any { lower.contains(it) || body.contains(it) }) {
            return ParsedSms(
                smsId = raw.smsId,
                sender = raw.sender,
                body = body,
                timestamp = raw.timestamp,
                category = SmsCategory.PROMOTION,
                summaryUr = "${raw.sender} کی پروموشنل آفر",
                summaryEn = "Promotional offer from ${raw.sender}",
                confidence = 0.72f,
                links = links
            )
        }

        // 7. Personal (with implicit relative date reminder check)
        val hasImplicitDate = dueIso != null
        return ParsedSms(
            smsId = raw.smsId,
            sender = raw.sender,
            body = body,
            timestamp = raw.timestamp,
            category = SmsCategory.PERSONAL,
            summaryUr = body.take(70),
            summaryEn = body.take(70),
            confidence = 0.55f,
            reminderNeeded = hasImplicitDate,
            reminderTitleUr = if (hasImplicitDate) "${raw.sender}: ${body.take(40)}" else null,
            reminderDatetime = dueIso,
            reminderAdvanceMinutes = if (hasImplicitDate) 60 else null,
            links = links
        )
    }

    private fun extractDateIso(body: String): String? {
        val today = Instant.ofEpochMilli(clockNowMs()).atZone(zoneId).toLocalDate()
        val lower = body.lowercase(Locale.ROOT)
        if (body.contains("پرسوں") || body.contains("परसों") || lower.contains("day after tomorrow")) {
            return today.plusDays(2).atTime(9, 0).format(ISO_LOCAL)
        }
        if (body.contains("کل") || body.contains("कल") || lower.contains("tomorrow")) {
            return today.plusDays(1).atTime(9, 0).format(ISO_LOCAL)
        }

        DATE_REGEX.find(body)?.value?.let { rawDate ->
            parseDateLiteral(rawDate, today)?.let { return it.atTime(9, 0).format(ISO_LOCAL) }
        }
        return null
    }

    private fun parseDateLiteral(text: String, today: LocalDate): LocalDate? {
        val cleaned = text.trim().replace(Regex("\\s+"), " ")
        val patterns = listOf(
            "dd MMM yyyy", "d MMM yyyy", "dd MMMM yyyy", "d MMMM yyyy",
            "dd/MM/yyyy", "d/M/yyyy", "dd-MM-yyyy", "yyyy-MM-dd"
        )
        for (p in patterns) {
            runCatching {
                val fmt = DateTimeFormatter.ofPattern(p, Locale.ENGLISH)
                return LocalDate.parse(cleaned, fmt)
            }
        }
        val noYearPatterns = listOf("d MMM", "dd MMM", "d MMMM", "dd MMMM")
        for (p in noYearPatterns) {
            runCatching {
                val fmt = DateTimeFormatter.ofPattern("$p yyyy", Locale.ENGLISH)
                val parsed = LocalDate.parse("$cleaned ${today.year}", fmt)
                return if (parsed.isBefore(today)) parsed.plusYears(1) else parsed
            }
        }
        return null
    }

    // >>>>>>>>>> CHANGE_START: India default currency (INR) >>>>>>>>>>
    private fun detectCurrency(sender: String, body: String): String {
        val combined = "$sender $body".uppercase(Locale.ROOT)
        return when {
            combined.contains("USD") || combined.contains("$") -> "USD"
            combined.contains("INR") || combined.contains("₹") || combined.contains("UPI") ||
                combined.contains("HDFC") || combined.contains("ICICI") || combined.contains("SBI") ||
                combined.contains("AXIS") || combined.contains("KOTAK") || combined.contains("PNB") ||
                combined.contains("IDFC") || combined.contains("PAYTM") || combined.contains("PHONEPE") ||
                combined.contains("GPAY") || combined.contains("BHIM") || combined.contains("CRED") -> "INR"
            else -> com.salik.agent.core.region.AppRegionIndia.DEFAULT_CURRENCY
        }
    }
    // <<<<<<<<<< CHANGE_END <<<<<<<<<<

    private fun extractLinks(body: String): List<String> =
        URL_REGEX.findAll(body).map { it.value.trimEnd('.', ',', ')') }.distinct().toList()

    private fun JSONObject.optStringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }

    private fun JSONObject.optDoubleOrNull(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        return optDouble(key).takeIf { !it.isNaN() }
    }

    private fun JSONObject.optIntOrNull(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        return optInt(key)
    }

    companion object {
        private val ISO_LOCAL: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
        private val OTP_REGEX = Regex("(?i)(?:otp|code|pin|passcode|کوڈ|او ٹی پی)[^0-9]{0,14}(\\d{4,8})")
        private val EXPIRY_REGEX = Regex("(?i)(?:expires?|valid)\\s*(?:in|for)?\\s*(\\d{1,3})\\s*(min|minute|minutes|sec|second|seconds)")
        private val AMOUNT_REGEX = Regex("(?i)(?:rs\\.?|pkr|inr|usd|₹|\\$|rupees|روپے)\\s*([0-9,]+(?:\\.[0-9]{1,2})?)|([0-9,]+(?:\\.[0-9]{1,2})?)\\s*(?:rs|pkr|inr|usd|روپے)")
        private val BALANCE_REGEX = Regex("(?i)(?:bal(?:ance)?|avl\\.?\\s*bal)[^0-9]{0,12}(?:rs\\.?|pkr|inr|₹)?\\s*([0-9,]+(?:\\.[0-9]{1,2})?)")
        private val ACCOUNT_REGEX = Regex("(?i)(?:acc(?:ount)?|a/c|consumer|ref(?:erence)?)[^A-Z0-9]{0,6}([A-Z0-9*-]{4,18})")
        private val TXN_ID_REGEX = Regex("(?i)(?:txn|trx|ref|utr)[^A-Z0-9]{0,5}([A-Z0-9]{6,20})")
        private val PNR_REGEX = Regex("(?i)(?:pnr|booking|ticket|ref)[^A-Z0-9]{0,5}([A-Z0-9]{5,12})")
        private val ROUTE_REGEX = Regex("(?i)\\b([A-Za-z]{3,16})\\s*(?:to|->|→|-)\\s*([A-Za-z]{3,16})\\b")
        private val DATE_REGEX = Regex("(?i)(\\d{1,2}\\s*(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*(?:\\s*\\d{2,4})?|\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}|\\d{4}-\\d{2}-\\d{2})")
        private val URL_REGEX = Regex("https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+", RegexOption.IGNORE_CASE)
    }
}
