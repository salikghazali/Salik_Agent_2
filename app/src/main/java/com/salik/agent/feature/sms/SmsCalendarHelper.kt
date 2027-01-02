package com.salik.agent.feature.sms

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.TimeZone

/**
 * Inserts Travel events into the device's writable primary calendar with 24h and 2h alerts.
 */
class SmsCalendarHelper(private val context: Context) {

    fun hasCalendarPermission(): Boolean = runCatching {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun insertEvent(
        title: String,
        startIso: String,
        endIso: String? = null,
        location: String? = null,
        description: String? = null,
        reminderMinutesList: List<Int> = listOf(1440, 120)
    ): Long? {
        if (!hasCalendarPermission()) return null
        val calendarId = findWritableCalendarId() ?: return null
        val startMs = parseIsoToEpochMs(startIso) ?: return null
        val endMs = endIso?.let(::parseIsoToEpochMs)?.takeIf { it > startMs } ?: (startMs + 2 * 60 * 60 * 1000L)

        val values = ContentValues().apply {
            put(CalendarContract.Events.DTSTART, startMs)
            put(CalendarContract.Events.DTEND, endMs)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DESCRIPTION, description ?: "Salik Agent — Auto-saved from SMS")
            if (!location.isNullOrBlank()) put(CalendarContract.Events.EVENT_LOCATION, location)
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.EVENT_TIMEZONE, com.salik.agent.core.region.AppRegionIndia.TIMEZONE_ID)
        }

        val uri = runCatching {
            context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
        }.getOrNull() ?: return null
        val eventId = ContentUris.parseId(uri)

        reminderMinutesList.distinct().filter { it > 0 }.forEach { minutes ->
            val reminder = ContentValues().apply {
                put(CalendarContract.Reminders.EVENT_ID, eventId)
                put(CalendarContract.Reminders.MINUTES, minutes)
                put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
            }
            runCatching { context.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, reminder) }
        }
        return eventId
    }

    private fun findWritableCalendarId(): Long? = runCatching {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.IS_PRIMARY
        )
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { c ->
            var fallback: Long? = null
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val access = c.getInt(1)
                val primary = c.getInt(2)
                val writable = access >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR
                if (writable && primary == 1) return@runCatching id
                if (writable && fallback == null) fallback = id
            }
            fallback
        }
    }.getOrNull()

    companion object {
        fun parseIsoToEpochMs(
            iso: String,
            zoneId: ZoneId = com.salik.agent.core.region.AppRegionIndia.istZoneId
        ): Long? {
            val trimmed = iso.trim()
            if (trimmed.isEmpty()) return null
            runCatching { return OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }
            runCatching { return Instant.parse(trimmed).toEpochMilli() }
            runCatching {
                return LocalDateTime.parse(trimmed, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    .atZone(zoneId).toInstant().toEpochMilli()
            }
            runCatching {
                return LocalDate.parse(trimmed.take(10), DateTimeFormatter.ISO_LOCAL_DATE)
                    .atTime(9, 0).atZone(zoneId).toInstant().toEpochMilli()
            }
            return null
        }

        fun parseIsoToLocalDate(iso: String): LocalDate? =
            runCatching { LocalDate.parse(iso.trim().take(10), DateTimeFormatter.ISO_LOCAL_DATE) }.getOrNull()
    }
}
