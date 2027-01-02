package com.salik.agent.feature.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads recent SMS messages strictly on-device when READ_SMS permission is granted.
 */
class TelephonySmsReader(private val context: Context) {

    fun hasReadSmsPermission(): Boolean = runCatching {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    suspend fun readRecentSms(limit: Int = 1000): List<RawSms> = withContext(Dispatchers.IO) {
        if (!hasReadSmsPermission()) return@withContext emptyList()
        val out = mutableListOf<RawSms>()
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )
        runCatching {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} DESC"
            )?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(Telephony.Sms._ID)
                val addrIdx = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyIdx = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateIdx = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
                while (c.moveToNext() && out.size < limit) {
                    val body = c.getString(bodyIdx).orEmpty()
                    if (body.isBlank()) continue
                    out.add(
                        RawSms(
                            smsId = c.getLong(idIdx),
                            sender = c.getString(addrIdx)?.takeIf { it.isNotBlank() } ?: "Unknown",
                            body = body,
                            timestamp = c.getLong(dateIdx)
                        )
                    )
                }
            }
        }
        out
    }
}
