package com.salik.agent.feature.sms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.salik.agent.data.local.dao.SmsDao
import com.salik.agent.data.local.entity.SmsMessageEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

data class SuperSmsUiState(
    val selectedCategory: SmsCategory = SmsCategory.ALL,
    val query: String = "",
    val items: List<SmsMessageEntity> = emptyList(),
    val isLoading: Boolean = false,
    val hideSpamFromMain: Boolean = true,
    val summaryLanguage: String = "Auto",
    val monthlySpend: Double = 0.0,
    val monthlyCurrency: String = "INR",
    val upcomingBills: List<SmsMessageEntity> = emptyList(),
    val upcomingTravels: List<SmsMessageEntity> = emptyList(),
    val spamCount: Int = 0,
    val statusMessage: String? = null
)

/**
 * Manual-DI ViewModel for Super SMS (NO Hilt).
 * Supports natural-language Urdu/Roman-Urdu/English local filtering over Room `sms_messages`.
 */
class SuperSmsViewModel(
    private val smsDao: SmsDao,
    private val processor: SmsProcessor,
    private val settingsStore: SmsSettingsStore
) : ViewModel() {

    private val _category = MutableStateFlow(SmsCategory.ALL)
    private val _query = MutableStateFlow("")
    private val _loading = MutableStateFlow(false)
    private val _statusMessage = MutableStateFlow<String?>(null)

    private data class FilterInputs(
        val category: SmsCategory,
        val query: String,
        val loading: Boolean,
        val status: String?,
        val settings: SuperSmsSettings
    )

    private val filterInputs = combine(
        _category,
        _query,
        _loading,
        _statusMessage,
        settingsStore.settingsFlow
    ) { cat, q, loading, status, settings ->
        FilterInputs(cat, q, loading, status, settings)
    }

    val uiState: StateFlow<SuperSmsUiState> = combine(
        filterInputs,
        smsDao.observeAll(),
        smsDao.observeUpcomingBills(),
        smsDao.observeTravels()
    ) { inputs, all, bills, travels ->
        val filtered = filterSms(all, inputs.category, inputs.query, inputs.settings.hideSpamFromMain)
        val monthStart = startOfMonthMs()
        val monthTxns = all.filter {
            it.category == SmsCategory.TRANSACTION.name &&
                it.txnType == "DEBIT" &&
                it.timestamp >= monthStart
        }
        val currency = monthTxns.firstOrNull()?.currency ?: "INR"
        SuperSmsUiState(
            selectedCategory = inputs.category,
            query = inputs.query,
            items = filtered,
            isLoading = inputs.loading,
            hideSpamFromMain = inputs.settings.hideSpamFromMain,
            summaryLanguage = inputs.settings.aiSummaryLanguage,
            monthlySpend = monthTxns.sumOf { it.amount ?: 0.0 },
            monthlyCurrency = currency,
            upcomingBills = bills,
            upcomingTravels = travels,
            spamCount = all.count { it.category == SmsCategory.SPAM.name || it.isSpamOrPhishing },
            statusMessage = inputs.status
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SuperSmsUiState()
    )

    fun refreshFromDevice() {
        viewModelScope.launch {
            _loading.value = true
            val count = runCatching { processor.syncAllSms() }.getOrElse { -1 }
            _loading.value = false
            _statusMessage.value = when {
                count < 0 -> "Could not sync SMS right now."
                count == 0 -> "SMS inbox is already up to date."
                else -> "Synced $count new SMS message(s)."
            }
        }
    }

    fun selectCategory(category: SmsCategory) {
        _category.value = category
    }

    fun setQuery(query: String) {
        _query.value = query
    }

    fun clearStatus() {
        _statusMessage.value = null
    }

    fun markSpam(id: String) {
        viewModelScope.launch {
            smsDao.markSpam(id)
            _statusMessage.value = "Moved to Spam Shield."
        }
    }

    fun markPaid(id: String, paid: Boolean = true) {
        viewModelScope.launch {
            smsDao.markPaid(id, paid)
            _statusMessage.value = if (paid) "Marked bill as paid." else "Marked bill as unpaid."
        }
    }

    fun createReminder(entity: SmsMessageEntity) {
        viewModelScope.launch {
            runCatching { processor.scheduleReminderFor(entity) }
            _statusMessage.value = "Reminder scheduled."
        }
    }

    fun addTravelToCalendar(entity: SmsMessageEntity) {
        viewModelScope.launch {
            val eventId = runCatching { processor.saveTravelToCalendar(entity) }.getOrNull()
            _statusMessage.value = if (eventId != null) {
                "Travel event saved to calendar."
            } else {
                "Saved in app calendar. Grant Calendar permission to sync with device calendar."
            }
        }
    }

    fun buildAskSalikPrompt(question: String): String {
        val snap = uiState.value
        val trimmedQ = question.trim().ifEmpty { "Summarize my recent bills, travel, and spending." }
        val billsLine = snap.upcomingBills.take(5).joinToString("; ") {
            "${it.billerName ?: it.sender} ${it.currency ?: "INR"} ${it.amount?.toLong() ?: 0} due ${it.billDueDate ?: "soon"}"
        }.ifEmpty { "None" }
        val travelLine = snap.upcomingTravels.take(5).joinToString("; ") {
            "${it.travelFrom.orEmpty()}→${it.travelTo.orEmpty()} (${it.pnrOrTicket ?: it.sender}) ${it.departureDatetime ?: it.checkinDatetime.orEmpty()}"
        }.ifEmpty { "None" }
        return "Analyze my Super SMS summary (no OTP/card numbers):\n" +
            "- Monthly debit spend: ${snap.monthlyCurrency} ${snap.monthlySpend.toLong()}\n" +
            "- Upcoming unpaid bills: $billsLine\n" +
            "- Upcoming travel: $travelLine\n" +
            "- Spam shielded: ${snap.spamCount}\n" +
            "User question: $trimmedQ"
    }

    private fun startOfMonthMs(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    class Factory(
        private val smsDao: SmsDao,
        private val processor: SmsProcessor,
        private val settingsStore: SmsSettingsStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SuperSmsViewModel(smsDao, processor, settingsStore) as T
        }
    }

    companion object {
        /**
         * Parses simple natural-language Urdu/Roman-Urdu/English SMS queries locally.
         */
        internal fun filterSms(
            all: List<SmsMessageEntity>,
            selectedCategory: SmsCategory,
            rawQuery: String,
            hideSpamFromMain: Boolean
        ): List<SmsMessageEntity> {
            val q = rawQuery.trim()
            val lower = q.lowercase(Locale.ROOT)
            val nlCategory: SmsCategory? = when {
                q.isEmpty() -> null
                q.contains("بل") || q.contains("बिल") || lower.contains("bill") -> SmsCategory.BILL_REMINDER
                q.contains("فلائٹ") || q.contains("سفر") || q.contains("यात्रा") || q.contains("ट्रेन") || lower.contains("flight") || lower.contains("travel") || lower.contains("train") -> SmsCategory.TRAVEL
                q.contains("ٹرانزیکشن") || q.contains("خرچ") || q.contains("लेन-देन") || q.contains("खर्च") || lower.contains("transaction") || lower.contains("spend") || lower.contains("upi") -> SmsCategory.TRANSACTION
                q.contains("او ٹی پی") || q.contains("ओटीपी") || lower.contains("otp") -> SmsCategory.OTP
                q.contains("سپیم") || q.contains("स्पैम") || lower.contains("spam") -> SmsCategory.SPAM
                else -> null
            }
            val effectiveCategory = when {
                selectedCategory != SmsCategory.ALL -> selectedCategory
                nlCategory != null -> nlCategory
                else -> SmsCategory.ALL
            }
            val stopWords = setOf(
                "bill", "bills", "flight", "flights", "travel", "train", "transaction", "transactions",
                "spend", "spending", "otp", "spam", "this", "month", "today", "tomorrow",
                "ke", "ki", "ka", "ko", "se", "me", "mein", "my", "show", "all",
                "اس", "مہینے", "مہینہ", "کے", "کی", "کا", "کو", "سے", "میں", "کل", "آج",
                "پرسوں", "بل", "فلائٹ", "سفر", "ٹرانزیکشن", "خرچ", "او", "ٹی", "پی",
                "سپیم", "میرا", "میرے", "میری", "مجھے", "دکھائیں", "دکھاؤ",
                "इस", "माह", "महीने", "के", "की", "का", "को", "से", "में", "कल", "आज",
                "परसों", "बिल", "यात्रा", "ट्रेन", "लेन-देन", "खर्च", "ओटीपी", "स्पैम", "दिखाएँ"
            )
            val brandTokens = lower
                .split(Regex("\\s+"))
                .map { it.trim(',', '.', '!', '?', ':', ';', '"', '\'') }
                .filter { tok ->
                    tok.length >= 2 &&
                        tok !in stopWords &&
                        tok.all { ch -> ch.isLetterOrDigit() }
                }

            return all.filter { e ->
                val spamHidden = hideSpamFromMain &&
                    effectiveCategory == SmsCategory.ALL &&
                    (e.category == SmsCategory.SPAM.name || e.isSpamOrPhishing)
                if (spamHidden) return@filter false

                val catOk = effectiveCategory == SmsCategory.ALL || e.category == effectiveCategory.name
                if (!catOk) return@filter false

                if (q.isEmpty()) return@filter true
                val haystack = "${e.sender} ${e.body} ${e.summaryUr.orEmpty()} ${e.summaryEn.orEmpty()} ${e.bankOrWallet.orEmpty()} ${e.billerName.orEmpty()} ${e.pnrOrTicket.orEmpty()}"
                if (haystack.contains(q, ignoreCase = true)) return@filter true
                if (nlCategory != null && brandTokens.isEmpty()) return@filter true
                if (nlCategory != null && brandTokens.all { tok -> haystack.contains(tok, ignoreCase = true) }) return@filter true
                false
            }
        }
    }
}
