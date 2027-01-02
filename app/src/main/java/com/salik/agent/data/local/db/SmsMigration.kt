package com.salik.agent.data.local.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Strictly additive Room migration from v8 to v9 creating `sms_messages` and its indexes
 * without altering or dropping any existing table.
 */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `sms_messages` (
                `id` TEXT NOT NULL,
                `smsId` INTEGER NOT NULL,
                `sender` TEXT NOT NULL,
                `body` TEXT NOT NULL,
                `timestamp` INTEGER NOT NULL,
                `category` TEXT NOT NULL,
                `summaryUr` TEXT,
                `summaryEn` TEXT,
                `confidence` REAL NOT NULL,
                `amount` REAL,
                `currency` TEXT,
                `txnType` TEXT,
                `bankOrWallet` TEXT,
                `merchant` TEXT,
                `balanceAfter` REAL,
                `txnId` TEXT,
                `otpCode` TEXT,
                `otpService` TEXT,
                `otpExpirySeconds` INTEGER,
                `billerName` TEXT,
                `billAccountNo` TEXT,
                `billDueDate` TEXT,
                `billRecurring` INTEGER NOT NULL,
                `isPaid` INTEGER NOT NULL,
                `travelType` TEXT,
                `travelProvider` TEXT,
                `pnrOrTicket` TEXT,
                `travelFrom` TEXT,
                `travelTo` TEXT,
                `departureDatetime` TEXT,
                `arrivalDatetime` TEXT,
                `checkinDatetime` TEXT,
                `checkoutDatetime` TEXT,
                `passengerName` TEXT,
                `seatOrRoom` TEXT,
                `reminderNeeded` INTEGER NOT NULL,
                `reminderTitleUr` TEXT,
                `reminderDatetime` TEXT,
                `reminderAdvanceMinutes` INTEGER,
                `reminderPriority` TEXT,
                `calendarAutoSave` INTEGER NOT NULL,
                `calendarEventId` INTEGER,
                `isSpamOrPhishing` INTEGER NOT NULL,
                `urgent` INTEGER NOT NULL,
                `linksCsv` TEXT NOT NULL,
                `actionsCsv` TEXT NOT NULL,
                `bodyHash` TEXT NOT NULL,
                `parsedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_sms_messages_smsId` ON `sms_messages` (`smsId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_messages_bodyHash` ON `sms_messages` (`bodyHash`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_messages_category` ON `sms_messages` (`category`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_messages_timestamp` ON `sms_messages` (`timestamp`)")
    }
}
