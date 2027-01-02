package com.salik.agent.feature.sms

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.salik.agent.data.local.dao.SmsDao
import com.salik.agent.data.local.entity.SmsMessageEntity
import com.salik.agent.feature.plugins.FcCalendarCategory
import com.salik.agent.feature.plugins.FcPluginStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

object SmsProcessorLocator {
    @Volatile
    var processor: SmsProcessor? = null
}

/**
 * Orchestrates SMS ingestion, SHA-256 deduplication, AI/regex parsing,
 * duplicate-safe WorkManager bill/task reminders, and Travel calendar auto-save.
 */
class SmsProcessor(
    private val context: Context,
    private val smsDao: SmsDao,
    private val reader: TelephonySmsReader,
    private val parser: SmsParserEngine,
    private val calendarHelper: SmsCalendarHelper,
    private val settingsStore: SmsSettingsStore,
    private val pluginStore: FcPluginStore? = null
) {

    suspend fun syncAllSms(limit: Int = 1000): Int = withContext(Dispatchers.IO) {
        val settings = settingsStore.current()
        if (!settings.enabled || !reader.hasReadSmsPermission()) return@withContext 0
        var inserted = 0
        val rawList = reader.readRecentSms(limit)
        for (raw in rawList) {
            if (smsDao.findByHash(raw.bodyHash) == null) {
                val entity = parser.parse(raw).toEntity(raw.bodyHash)
                if (entity.category == SmsCategory.BILL_REMINDER.name && !entity.billDueDate.isNullOrBlank()) {
                    val dupCount = smsDao.countMatchingBills(
                        biller = entity.billerName.orEmpty(),
                        accountNo = entity.billAccountNo.orEmpty(),
                        dueDate = entity.billDueDate.orEmpty(),
                        amount = entity.amount ?: -1.0
                    )
                    smsDao.upsert(entity)
                    inserted++
                    if (dupCount == 0) scheduleAutomationIfNeeded(entity, settings)
                } else {
                    smsDao.upsert(entity)
                    inserted++
                    scheduleAutomationIfNeeded(entity, settings)
                }
            }
        }
        inserted
    }

    suspend fun onIncomingSms(raw: RawSms): SmsMessageEntity? = withContext(Dispatchers.IO) {
        val settings = settingsStore.current()
        if (!settings.enabled || !settings.autoParseNewSms) return@withContext null
        if (smsDao.findByHash(raw.bodyHash) != null) return@withContext null

        val entity = parser.parse(raw).toEntity(raw.bodyHash)
        smsDao.upsert(entity)
        if (entity.category == SmsCategory.OTP.name && settings.autoCopyOtp && !entity.otpCode.isNullOrBlank()) {
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("OTP", entity.otpCode))
            }
        }
        scheduleAutomationIfNeeded(entity, settings)
        entity
    }

    suspend fun scheduleReminderFor(entity: SmsMessageEntity) = withContext(Dispatchers.IO) {
        if (entity.category == SmsCategory.OTP.name) return@withContext
        val iso = entity.reminderDatetime ?: entity.billDueDate ?: return@withContext
        val dueMs = SmsCalendarHelper.parseIsoToEpochMs(iso) ?: return@withContext
        val now = System.currentTimeMillis()
        val title = entity.reminderTitleUr ?: when (entity.category) {
            SmsCategory.BILL_REMINDER.name -> "بل ادا کریں: ${entity.billerName ?: entity.sender}"
            SmsCategory.TRAVEL.name -> "سفر: ${entity.travelFrom.orEmpty()} → ${entity.travelTo.orEmpty()}"
            else -> "SMS Reminder: ${entity.sender}"
        }
        val body = entity.summaryUr ?: entity.summaryEn ?: entity.body.take(120)
        val dedupKey = "sms_rem_${entity.billerName ?: entity.sender}_${entity.amount ?: 0}_${iso.take(10)}"

        if (dueMs > now) {
            enqueueUniqueReminder("${dedupKey}_due", dueMs - now, entity.id, title, body)
        }
        val advanceMin = entity.reminderAdvanceMinutes ?: if (entity.category == SmsCategory.BILL_REMINDER.name) 1440 else 0
        if (advanceMin > 0) {
            val advanceMs = dueMs - advanceMin * 60_000L
            if (advanceMs > now) {
                enqueueUniqueReminder("${dedupKey}_adv", advanceMs - now, entity.id, title, body)
            }
        }
    }

    suspend fun saveTravelToCalendar(entity: SmsMessageEntity): Long? = withContext(Dispatchers.IO) {
        if (entity.calendarEventId != null) return@withContext entity.calendarEventId
        val start = entity.departureDatetime ?: entity.checkinDatetime ?: entity.reminderDatetime ?: return@withContext null
        val title = buildString {
            append("سفر: ")
            val from = entity.travelFrom.orEmpty()
            val to = entity.travelTo.orEmpty()
            if (from.isNotBlank() || to.isNotBlank()) append("$from → $to") else append(entity.travelProvider ?: entity.sender)
            if (!entity.pnrOrTicket.isNullOrBlank()) append(" (${entity.pnrOrTicket})")
        }
        val end = entity.arrivalDatetime ?: entity.checkoutDatetime
        val location = listOfNotNull(entity.travelFrom, entity.travelTo)
            .filter { it.isNotBlank() }
            .joinToString(" → ")
            .takeIf { it.isNotBlank() }

        // Also save to in-app Calendar module store
        SmsCalendarHelper.parseIsoToLocalDate(start)?.let { date ->
            runCatching {
                pluginStore?.addCalendarEvent(
                    title = title,
                    date = date,
                    timeLabel = start.substringAfter('T', "09:00").take(5),
                    category = FcCalendarCategory.PERSONAL,
                    reminderEnabled = true,
                    automationNote = "Auto-saved from SMS (${entity.pnrOrTicket ?: entity.sender})"
                )
            }
        }

        val eventId = calendarHelper.insertEvent(
            title = title,
            startIso = start,
            endIso = end,
            location = location,
            description = "Auto-saved from SMS by Salik Agent",
            reminderMinutesList = listOf(1440, 120)
        )
        if (eventId != null) {
            smsDao.updateCalendarEventId(entity.id, eventId)
        }
        eventId
    }

    private suspend fun scheduleAutomationIfNeeded(entity: SmsMessageEntity, settings: SuperSmsSettings) {
        if (entity.category == SmsCategory.OTP.name || entity.isSpamOrPhishing) return
        if (settings.autoRemindBills && entity.reminderNeeded && !entity.reminderDatetime.isNullOrBlank()) {
            runCatching { scheduleReminderFor(entity) }
        }
        if (settings.autoSaveTravelCalendar &&
            entity.category == SmsCategory.TRAVEL.name &&
            entity.calendarAutoSave &&
            entity.calendarEventId == null
        ) {
            runCatching { saveTravelToCalendar(entity) }
        }
    }

    private fun enqueueUniqueReminder(
        uniqueName: String,
        delayMs: Long,
        smsLocalId: String,
        title: String,
        body: String
    ) {
        val data = Data.Builder()
            .putString(EXTRA_SMS_LOCAL_ID, smsLocalId)
            .putString(EXTRA_SMS_TITLE, title)
            .putString(EXTRA_SMS_BODY, body)
            .build()
        val req = OneTimeWorkRequestBuilder<SmsReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .addTag("sms_reminder_$smsLocalId")
            .build()
        runCatching {
            WorkManager.getInstance(context).enqueueUniqueWork(
                uniqueName,
                ExistingWorkPolicy.KEEP,
                req
            )
        }
    }
}
