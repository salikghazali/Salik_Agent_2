package com.salik.agent.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local Room entity storing parsed SMS intelligence records.
 * OTP codes and account references are never logged or shown in notification shades.
 */
@Entity(
    tableName = "sms_messages",
    indices = [
        Index(value = ["smsId"], unique = true),
        Index(value = ["bodyHash"]),
        Index(value = ["category"]),
        Index(value = ["timestamp"])
    ]
)
data class SmsMessageEntity(
    @PrimaryKey val id: String,
    val smsId: Long,
    val sender: String,
    val body: String,
    val timestamp: Long,
    val category: String,
    val summaryUr: String?,
    val summaryEn: String?,
    val confidence: Float,
    val amount: Double?,
    val currency: String?,
    val txnType: String?,
    val bankOrWallet: String?,
    val merchant: String?,
    val balanceAfter: Double?,
    val txnId: String?,
    val otpCode: String?,
    val otpService: String?,
    val otpExpirySeconds: Int? = null,
    val billerName: String?,
    val billAccountNo: String?,
    val billDueDate: String?,
    val billRecurring: Boolean = false,
    val isPaid: Boolean = false,
    val travelType: String?,
    val travelProvider: String?,
    val pnrOrTicket: String?,
    val travelFrom: String?,
    val travelTo: String?,
    val departureDatetime: String?,
    val arrivalDatetime: String?,
    val checkinDatetime: String?,
    val checkoutDatetime: String?,
    val passengerName: String? = null,
    val seatOrRoom: String? = null,
    val reminderNeeded: Boolean = false,
    val reminderTitleUr: String?,
    val reminderDatetime: String?,
    val reminderAdvanceMinutes: Int? = null,
    val reminderPriority: String? = null,
    val calendarAutoSave: Boolean = false,
    val calendarEventId: Long? = null,
    val isSpamOrPhishing: Boolean = false,
    val urgent: Boolean = false,
    val linksCsv: String = "",
    val actionsCsv: String = "",
    val bodyHash: String,
    val parsedAt: Long
)
