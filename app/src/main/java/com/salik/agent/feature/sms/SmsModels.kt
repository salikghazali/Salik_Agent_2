package com.salik.agent.feature.sms

import com.salik.agent.data.local.entity.SmsMessageEntity
import org.json.JSONObject
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

enum class SmsCategory(val labelEn: String, val labelUr: String) {
    ALL("All", "تمام"),
    PERSONAL("Personal", "پرسنل"),
    TRANSACTION("Transactions", "ٹرانزیکشنز"),
    PROMOTION("Promotions", "پروموشنز"),
    OTP("OTP", "او ٹی پی"),
    TRAVEL("Travel", "سفری"),
    BILL_REMINDER("Bills", "بل / ریمائنڈر"),
    SPAM("Spam", "سپیم"),
    OTHER("Other", "دیگر")
}

data class RawSms(
    val smsId: Long,
    val sender: String,
    val body: String,
    val timestamp: Long
) {
    val bodyHash: String by lazy {
        MessageDigest.getInstance("SHA-256")
            .digest("$sender|$body".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}

data class ParsedSms(
    val smsId: Long,
    val sender: String,
    val body: String,
    val timestamp: Long,
    val category: SmsCategory,
    val summaryUr: String? = null,
    val summaryEn: String? = null,
    val confidence: Float = 0.5f,
    val amount: Double? = null,
    val currency: String? = null,
    val txnType: String? = null,
    val bankOrWallet: String? = null,
    val merchant: String? = null,
    val balanceAfter: Double? = null,
    val txnId: String? = null,
    val otpCode: String? = null,
    val otpService: String? = null,
    val otpExpirySeconds: Int? = null,
    val billerName: String? = null,
    val billAccountNo: String? = null,
    val billDueDate: String? = null,
    val billRecurring: Boolean = false,
    val travelType: String? = null,
    val travelProvider: String? = null,
    val pnrOrTicket: String? = null,
    val travelFrom: String? = null,
    val travelTo: String? = null,
    val departureDatetime: String? = null,
    val arrivalDatetime: String? = null,
    val checkinDatetime: String? = null,
    val checkoutDatetime: String? = null,
    val passengerName: String? = null,
    val seatOrRoom: String? = null,
    val reminderNeeded: Boolean = false,
    val reminderTitleUr: String? = null,
    val reminderDatetime: String? = null,
    val reminderAdvanceMinutes: Int? = null,
    val reminderPriority: String? = "MEDIUM",
    val calendarAutoSave: Boolean = false,
    val isSpamOrPhishing: Boolean = false,
    val urgent: Boolean = false,
    val links: List<String> = emptyList(),
    val actions: List<String> = emptyList()
)

fun ParsedSms.toEntity(bodyHash: String): SmsMessageEntity = SmsMessageEntity(
    id = UUID.randomUUID().toString(),
    smsId = smsId,
    sender = sender,
    body = body,
    timestamp = timestamp,
    category = category.name,
    summaryUr = summaryUr,
    summaryEn = summaryEn,
    confidence = confidence,
    amount = amount,
    currency = currency,
    txnType = txnType,
    bankOrWallet = bankOrWallet,
    merchant = merchant,
    balanceAfter = balanceAfter,
    txnId = txnId,
    otpCode = otpCode,
    otpService = otpService,
    otpExpirySeconds = otpExpirySeconds,
    billerName = billerName,
    billAccountNo = billAccountNo,
    billDueDate = billDueDate,
    billRecurring = billRecurring,
    isPaid = false,
    travelType = travelType,
    travelProvider = travelProvider,
    pnrOrTicket = pnrOrTicket,
    travelFrom = travelFrom,
    travelTo = travelTo,
    departureDatetime = departureDatetime,
    arrivalDatetime = arrivalDatetime,
    checkinDatetime = checkinDatetime,
    checkoutDatetime = checkoutDatetime,
    passengerName = passengerName,
    seatOrRoom = seatOrRoom,
    reminderNeeded = reminderNeeded,
    reminderTitleUr = reminderTitleUr,
    reminderDatetime = reminderDatetime,
    reminderAdvanceMinutes = reminderAdvanceMinutes,
    reminderPriority = reminderPriority,
    calendarAutoSave = calendarAutoSave,
    calendarEventId = null,
    isSpamOrPhishing = isSpamOrPhishing,
    urgent = urgent,
    linksCsv = links.joinToString("\n"),
    actionsCsv = actions.joinToString(","),
    bodyHash = bodyHash,
    parsedAt = System.currentTimeMillis()
)

/**
 * Exact system instruction and structured JSON request payload for the
 * "Salik Super SMS Intelligence Engine".
 */
// >>>>>>>>>> CHANGE_START: India SMS AI Prompt (INR / Asia/Kolkata / Indian examples) >>>>>>>>>>
object SmsAiPromptBuilder {

    const val SYSTEM_PROMPT: String = """ROLE: You are "Salik Super SMS Intelligence Engine (India)", an expert Urdu/Hindi/English/Roman-Urdu SMS parser and financial/travel assistant.
TASK: Analyze the raw SMS text and return ONLY valid JSON matching the schema below. No prose, no markdown fences outside JSON.
CATEGORIES (choose exactly one primary category): PERSONAL, TRANSACTION, PROMOTION, OTP, TRAVEL, BILL_REMINDER, SPAM, OTHER.
RULES:
1. Convert relative dates ("کل", "कल", "tomorrow", "پرسوں", "परसों", "by 25th", "due Friday") to ISO-8601 in Asia/Kolkata (+05:30) using current_datetime.
2. Default currency INR (₹) for Indian banks/wallets/UPI/numbers (HDFC, ICICI, SBI, Axis, Kotak, PNB, IDFC, Paytm, PhonePe, GPay, BHIM, CRED). Examples use Delhi, Mumbai, Bengaluru.
3. BILL_REMINDER: If due date found, set reminder.needed=true and calendar_auto_save=false.
4. TRAVEL: For IRCTC, IndiGo, Air India, Vistara, SpiceJet, Akasa Air, MakeMyTrip, Goibibo, RedBus, OYO — if departure/checkin datetime found, set reminder.needed=true, calendar_auto_save=true, and build reminder title like "Trip: DEL → BOM (PNR ...)".
5. OTP: Never mark reminder/calendar. Extract code only. Convert expiry minutes to seconds.
6. SPAM: If Aadhaar KYC, PAN card, TRAI, CBI, Income Tax, digital arrest, SIM block, refund scam, lottery, prize, or suspicious short link found, set is_spam_or_phishing=true and category SPAM.
7. PERSONAL: Extract any implicit dated task as reminder if clear date/time present.
8. Output ONLY JSON with fields: category, summary_ur, summary_en, confidence, sender_name, amount, currency, transaction{type,bank_or_wallet,merchant,balance_after,txn_id}, otp{code,service,expiry_seconds}, bill{biller_name,account_no,due_date,amount,recurring}, travel{type,provider,pnr_or_ticket,from,to,departure_datetime,arrival_datetime,checkin_datetime,checkout_datetime,passenger_name,seat_or_room}, reminder{needed,title_ur,datetime,advance_minutes,priority}, calendar_auto_save, actions, is_spam_or_phishing, links, urgent."""

    fun buildUserPayload(
        sender: String,
        body: String,
        timestamp: Long,
        locale: String = "en-IN",
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = com.salik.agent.core.region.AppRegionIndia.istZoneId
    ): String {
        val currentIso = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(
            Instant.ofEpochMilli(nowMs).atZone(zoneId)
        )
        return JSONObject().apply {
            put("current_datetime", currentIso)
            put("timezone", com.salik.agent.core.region.AppRegionIndia.TIMEZONE_ID)
            put("country", com.salik.agent.core.region.AppRegionIndia.COUNTRY_CODE)
            put("locale", locale)
            put("sms", JSONObject().apply {
                put("sender", sender)
                put("body", body)
                put("timestamp", timestamp)
            })
        }.toString()
    }
}
// <<<<<<<<<< CHANGE_END <<<<<<<<<<
