package com.salik.agent.feature.plugins

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.UUID

data class FcMailAccount(
    val id: String,
    val email: String,
    val provider: String
)

data class FcMailItem(
    val id: String,
    val accountId: String,
    val from: String,
    val subject: String,
    val summary: String,
    val body: String,
    val timestamp: Long,
    val isRead: Boolean,
    val isFlagged: Boolean = false
)

enum class FcCalendarCategory(val label: String, val colorHex: Long) {
    ALL("All categories", 0xFFA8B0BD),
    WORK("Work", 0xFFFF6B6B),
    PERSONAL("Personal", 0xFF5CE1E6),
    FAMILY("Family", 0xFFFFC857),
    OTHER("Other", 0xFF9AA0A6)
}

data class FcCalendarEvent(
    val id: String,
    val title: String,
    val date: LocalDate,
    val timeLabel: String = "09:00",
    val category: FcCalendarCategory = FcCalendarCategory.PERSONAL,
    val reminderEnabled: Boolean = false,
    val automationNote: String = ""
)

data class FcDailyTaskItem(
    val id: String,
    val title: String,
    val date: LocalDate?,
    val completed: Boolean
)

data class FcVoiceNoteItem(
    val id: String,
    val title: String,
    val filePath: String,
    val durationSec: Int,
    val collection: String = "General",
    val transcript: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

data class FcTripPlan(
    val id: String,
    val title: String,
    val destination: String,
    val dateRange: String,
    val daysSummary: String,
    val checklist: List<String> = emptyList(),
    val completedItems: Set<String> = emptySet()
)

data class FcFeedUpdate(
    val id: String,
    val feedKey: String,
    val title: String,
    val snippet: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val isRead: Boolean = false
)

/**
 * Durable app-private JSON store for additive FoneClaw plugin modules.
 * Leaves all existing Room v7 tables 100% untouched.
 */
class FcPluginStore(private val context: Context) {
    private val dir: File by lazy {
        File(context.filesDir, "fc_plugins").apply { mkdirs() }
    }

    private val _mailAccounts = MutableStateFlow(loadMailAccounts())
    val mailAccounts: StateFlow<List<FcMailAccount>> = _mailAccounts.asStateFlow()

    private val _mailItems = MutableStateFlow(loadMailItems())
    val mailItems: StateFlow<List<FcMailItem>> = _mailItems.asStateFlow()

    private val _calendarEvents = MutableStateFlow(loadCalendarEvents())
    val calendarEvents: StateFlow<List<FcCalendarEvent>> = _calendarEvents.asStateFlow()

    private val _dailyTasks = MutableStateFlow(loadDailyTasks())
    val dailyTasks: StateFlow<List<FcDailyTaskItem>> = _dailyTasks.asStateFlow()

    private val _voiceNotes = MutableStateFlow(loadVoiceNotes())
    val voiceNotes: StateFlow<List<FcVoiceNoteItem>> = _voiceNotes.asStateFlow()

    private val _tripPlans = MutableStateFlow(loadTripPlans())
    val tripPlans: StateFlow<List<FcTripPlan>> = _tripPlans.asStateFlow()

    private val _feedUpdates = MutableStateFlow(loadFeedUpdates())
    val feedUpdates: StateFlow<List<FcFeedUpdate>> = _feedUpdates.asStateFlow()

    private val _savedPluginIds = MutableStateFlow(loadStringSet("saved_plugins.json", setOf("voice_notes", "travel_plans")))
    val savedPluginIds: StateFlow<Set<String>> = _savedPluginIds.asStateFlow()

    private val _enabledPluginIds = MutableStateFlow(loadStringSet("enabled_plugins.json", emptySet()))
    val enabledPluginIds: StateFlow<Set<String>> = _enabledPluginIds.asStateFlow()

    private val _mutedFeedKeys = MutableStateFlow(loadStringSet("muted_feeds.json", emptySet()))
    val mutedFeedKeys: StateFlow<Set<String>> = _mutedFeedKeys.asStateFlow()

    fun addMailAccount(email: String, provider: String): FcMailAccount {
        val acc = FcMailAccount(UUID.randomUUID().toString(), email.trim(), provider.trim().ifBlank { "IMAP" })
        val updated = _mailAccounts.value + acc
        _mailAccounts.value = updated
        saveMailAccounts(updated)
        return acc
    }

    fun markMailRead(mailId: String, read: Boolean = true) {
        val updated = _mailItems.value.map { if (it.id == mailId) it.copy(isRead = read) else it }
        _mailItems.value = updated
        saveMailItems(updated)
    }

    fun addCalendarEvent(
        title: String,
        date: LocalDate,
        timeLabel: String,
        category: FcCalendarCategory,
        reminderEnabled: Boolean,
        automationNote: String
    ): FcCalendarEvent {
        val ev = FcCalendarEvent(
            id = UUID.randomUUID().toString(),
            title = title.trim(),
            date = date,
            timeLabel = timeLabel.trim().ifBlank { "09:00" },
            category = category,
            reminderEnabled = reminderEnabled,
            automationNote = automationNote.trim()
        )
        val updated = _calendarEvents.value + ev
        _calendarEvents.value = updated
        saveCalendarEvents(updated)
        return ev
    }

    fun addDailyTask(title: String, date: LocalDate?): FcDailyTaskItem {
        val item = FcDailyTaskItem(UUID.randomUUID().toString(), title.trim(), date, false)
        val updated = _dailyTasks.value + item
        _dailyTasks.value = updated
        saveDailyTasks(updated)
        return item
    }

    fun toggleDailyTask(taskId: String) {
        val updated = _dailyTasks.value.map {
            if (it.id == taskId) it.copy(completed = !it.completed) else it
        }
        _dailyTasks.value = updated
        saveDailyTasks(updated)
    }

    fun addVoiceNote(title: String, filePath: String, durationSec: Int, collection: String = "General"): FcVoiceNoteItem {
        val note = FcVoiceNoteItem(
            id = UUID.randomUUID().toString(),
            title = title.trim().ifBlank { "Voice Note" },
            filePath = filePath,
            durationSec = durationSec.coerceAtLeast(1),
            collection = collection.trim().ifBlank { "General" }
        )
        val updated = listOf(note) + _voiceNotes.value
        _voiceNotes.value = updated
        saveVoiceNotes(updated)
        return note
    }

    fun updateVoiceNoteTranscript(noteId: String, transcript: String) {
        val updated = _voiceNotes.value.map {
            if (it.id == noteId) it.copy(transcript = transcript) else it
        }
        _voiceNotes.value = updated
        saveVoiceNotes(updated)
    }

    fun deleteVoiceNote(noteId: String) {
        val target = _voiceNotes.value.firstOrNull { it.id == noteId }
        target?.filePath?.let { path -> runCatching { File(path).delete() } }
        val updated = _voiceNotes.value.filterNot { it.id == noteId }
        _voiceNotes.value = updated
        saveVoiceNotes(updated)
    }

    fun addTripPlan(
        title: String,
        destination: String,
        dateRange: String,
        daysSummary: String,
        checklist: List<String>
    ): FcTripPlan {
        val trip = FcTripPlan(
            id = UUID.randomUUID().toString(),
            title = title.trim(),
            destination = destination.trim(),
            dateRange = dateRange.trim(),
            daysSummary = daysSummary.trim(),
            checklist = checklist.map { it.trim() }.filter { it.isNotBlank() }
        )
        val updated = listOf(trip) + _tripPlans.value
        _tripPlans.value = updated
        saveTripPlans(updated)
        return trip
    }

    fun toggleTripChecklistItem(tripId: String, item: String) {
        val updated = _tripPlans.value.map { trip ->
            if (trip.id != tripId) trip else {
                val next = if (item in trip.completedItems) {
                    trip.completedItems - item
                } else {
                    trip.completedItems + item
                }
                trip.copy(completedItems = next)
            }
        }
        _tripPlans.value = updated
        saveTripPlans(updated)
    }

    fun markFeedAllRead(feedKey: String) {
        val updated = _feedUpdates.value.map {
            if (it.feedKey == feedKey) it.copy(isRead = true) else it
        }
        _feedUpdates.value = updated
        saveFeedUpdates(updated)
    }

    fun toggleFeedRead(updateId: String) {
        val updated = _feedUpdates.value.map {
            if (it.id == updateId) it.copy(isRead = !it.isRead) else it
        }
        _feedUpdates.value = updated
        saveFeedUpdates(updated)
    }

    fun addFeedTaskUpdate(feedKey: String, title: String, snippet: String) {
        val entry = FcFeedUpdate(
            id = UUID.randomUUID().toString(),
            feedKey = feedKey,
            title = title.trim(),
            snippet = snippet.trim(),
            isRead = false
        )
        val updated = listOf(entry) + _feedUpdates.value
        _feedUpdates.value = updated
        saveFeedUpdates(updated)
    }

    fun toggleFeedMuted(feedKey: String) {
        val next = _mutedFeedKeys.value.let { if (feedKey in it) it - feedKey else it + feedKey }
        _mutedFeedKeys.value = next
        saveStringSet("muted_feeds.json", next)
    }

    fun togglePluginSaved(pluginId: String) {
        val next = _savedPluginIds.value.let { if (pluginId in it) it - pluginId else it + pluginId }
        _savedPluginIds.value = next
        saveStringSet("saved_plugins.json", next)
    }

    fun togglePluginEnabled(pluginId: String) {
        val next = _enabledPluginIds.value.let { if (pluginId in it) it - pluginId else it + pluginId }
        _enabledPluginIds.value = next
        saveStringSet("enabled_plugins.json", next)
    }

    private fun readJsonArray(fileName: String): JSONArray {
        val f = File(dir, fileName)
        if (!f.exists()) return JSONArray()
        return runCatching { JSONArray(f.readText()) }.getOrDefault(JSONArray())
    }

    private fun writeJsonArray(fileName: String, array: JSONArray) {
        runCatching { File(dir, fileName).writeText(array.toString()) }
    }

    private fun loadStringSet(fileName: String, fallback: Set<String>): Set<String> {
        val f = File(dir, fileName)
        if (!f.exists()) return fallback
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }.toSet()
        }.getOrDefault(fallback)
    }

    private fun saveStringSet(fileName: String, set: Set<String>) {
        val arr = JSONArray()
        set.forEach { arr.put(it) }
        writeJsonArray(fileName, arr)
    }

    private fun loadMailAccounts(): List<FcMailAccount> {
        val arr = readJsonArray("mail_accounts.json")
        return (0 until arr.length()).mapNotNull { idx ->
            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
            FcMailAccount(o.optString("id"), o.optString("email"), o.optString("provider"))
        }
    }

    private fun saveMailAccounts(list: List<FcMailAccount>) {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(JSONObject().put("id", a.id).put("email", a.email).put("provider", a.provider))
        }
        writeJsonArray("mail_accounts.json", arr)
    }

    private fun loadMailItems(): List<FcMailItem> {
        val arr = readJsonArray("mail_items.json")
        return (0 until arr.length()).mapNotNull { idx ->
            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
            FcMailItem(
                id = o.optString("id"),
                accountId = o.optString("accountId"),
                from = o.optString("from"),
                subject = o.optString("subject"),
                summary = o.optString("summary"),
                body = o.optString("body"),
                timestamp = o.optLong("timestamp"),
                isRead = o.optBoolean("isRead"),
                isFlagged = o.optBoolean("isFlagged")
            )
        }
    }

    private fun saveMailItems(list: List<FcMailItem>) {
        val arr = JSONArray()
        list.forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("accountId", m.accountId)
                    .put("from", m.from)
                    .put("subject", m.subject)
                    .put("summary", m.summary)
                    .put("body", m.body)
                    .put("timestamp", m.timestamp)
                    .put("isRead", m.isRead)
                    .put("isFlagged", m.isFlagged)
            )
        }
        writeJsonArray("mail_items.json", arr)
    }

    private fun loadCalendarEvents(): List<FcCalendarEvent> {
        val arr = readJsonArray("calendar_events.json")
        return (0 until arr.length()).mapNotNull { idx ->
            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
            val date = runCatching { LocalDate.parse(o.optString("date")) }.getOrNull() ?: return@mapNotNull null
            val cat = FcCalendarCategory.entries.firstOrNull { it.name == o.optString("category") }
                ?: FcCalendarCategory.OTHER
            FcCalendarEvent(
                id = o.optString("id"),
                title = o.optString("title"),
                date = date,
                timeLabel = o.optString("timeLabel", "09:00"),
                category = cat,
                reminderEnabled = o.optBoolean("reminderEnabled"),
                automationNote = o.optString("automationNote")
            )
        }
    }

    private fun saveCalendarEvents(list: List<FcCalendarEvent>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("title", e.title)
                    .put("date", e.date.toString())
                    .put("timeLabel", e.timeLabel)
                    .put("category", e.category.name)
                    .put("reminderEnabled", e.reminderEnabled)
                    .put("automationNote", e.automationNote)
            )
        }
        writeJsonArray("calendar_events.json", arr)
    }

    private fun loadDailyTasks(): List<FcDailyTaskItem> {
        val arr = readJsonArray("daily_tasks.json")
        return (0 until arr.length()).mapNotNull { idx ->
            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
            val dateStr = o.optString("date").takeIf { it.isNotBlank() }
            val date = dateStr?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            FcDailyTaskItem(o.optString("id"), o.optString("title"), date, o.optBoolean("completed"))
        }
    }

    private fun saveDailyTasks(list: List<FcDailyTaskItem>) {
        val arr = JSONArray()
        list.forEach { t ->
            arr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("title", t.title)
                    .put("date", t.date?.toString().orEmpty())
                    .put("completed", t.completed)
            )
        }
        writeJsonArray("daily_tasks.json", arr)
    }

    private fun loadVoiceNotes(): List<FcVoiceNoteItem> {
        val arr = readJsonArray("voice_notes.json")
        return (0 until arr.length()).mapNotNull { idx ->
            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
            FcVoiceNoteItem(
                id = o.optString("id"),
                title = o.optString("title"),
                filePath = o.optString("filePath"),
                durationSec = o.optInt("durationSec", 1),
                collection = o.optString("collection", "General"),
                transcript = o.optString("transcript"),
                createdAtMs = o.optLong("createdAtMs")
            )
        }
    }

    private fun saveVoiceNotes(list: List<FcVoiceNoteItem>) {
        val arr = JSONArray()
        list.forEach { n ->
            arr.put(
                JSONObject()
                    .put("id", n.id)
                    .put("title", n.title)
                    .put("filePath", n.filePath)
                    .put("durationSec", n.durationSec)
                    .put("collection", n.collection)
                    .put("transcript", n.transcript)
                    .put("createdAtMs", n.createdAtMs)
            )
        }
        writeJsonArray("voice_notes.json", arr)
    }

    private fun loadTripPlans(): List<FcTripPlan> {
        val arr = readJsonArray("trip_plans.json")
        return (0 until arr.length()).mapNotNull { idx ->
            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
            val checklistArr = o.optJSONArray("checklist") ?: JSONArray()
            val completedArr = o.optJSONArray("completedItems") ?: JSONArray()
            FcTripPlan(
                id = o.optString("id"),
                title = o.optString("title"),
                destination = o.optString("destination"),
                dateRange = o.optString("dateRange"),
                daysSummary = o.optString("daysSummary"),
                checklist = (0 until checklistArr.length()).mapNotNull { checklistArr.optString(it).takeIf(String::isNotBlank) },
                completedItems = (0 until completedArr.length()).mapNotNull { completedArr.optString(it).takeIf(String::isNotBlank) }.toSet()
            )
        }
    }

    private fun saveTripPlans(list: List<FcTripPlan>) {
        val arr = JSONArray()
        list.forEach { t ->
            val cArr = JSONArray().apply { t.checklist.forEach { put(it) } }
            val dArr = JSONArray().apply { t.completedItems.forEach { put(it) } }
            arr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("title", t.title)
                    .put("destination", t.destination)
                    .put("dateRange", t.dateRange)
                    .put("daysSummary", t.daysSummary)
                    .put("checklist", cArr)
                    .put("completedItems", dArr)
            )
        }
        writeJsonArray("trip_plans.json", arr)
    }

    private fun loadFeedUpdates(): List<FcFeedUpdate> {
        val arr = readJsonArray("feed_updates.json")
        return (0 until arr.length()).mapNotNull { idx ->
            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
            FcFeedUpdate(
                id = o.optString("id"),
                feedKey = o.optString("feedKey"),
                title = o.optString("title"),
                snippet = o.optString("snippet"),
                timestampMs = o.optLong("timestampMs"),
                isRead = o.optBoolean("isRead")
            )
        }
    }

    private fun saveFeedUpdates(list: List<FcFeedUpdate>) {
        val arr = JSONArray()
        list.forEach { u ->
            arr.put(
                JSONObject()
                    .put("id", u.id)
                    .put("feedKey", u.feedKey)
                    .put("title", u.title)
                    .put("snippet", u.snippet)
                    .put("timestampMs", u.timestampMs)
                    .put("isRead", u.isRead)
            )
        }
        writeJsonArray("feed_updates.json", arr)
    }
}
