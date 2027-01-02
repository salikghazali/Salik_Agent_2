package com.salik.agent

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.data.local.db.MIGRATION_8_9
import com.salik.agent.data.local.db.SalikDatabase
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.feature.settings.SyncedSmsSettingsSection
import com.salik.agent.feature.sms.RawSms
import com.salik.agent.feature.sms.SmsCalendarHelper
import com.salik.agent.feature.sms.SmsCategory
import com.salik.agent.feature.sms.SmsParserEngine
import com.salik.agent.feature.sms.SmsProcessor
import com.salik.agent.feature.sms.SmsSettingsStore
import com.salik.agent.feature.sms.SuperSmsScreen
import com.salik.agent.feature.sms.SuperSmsViewModel
import com.salik.agent.feature.sms.TelephonySmsReader
import com.salik.agent.feature.sms.toEntity
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.theme.SalikTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class SuperSmsModuleTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val fixedZone = ZoneId.of("UTC")
    private val fixedNowMs = Instant.parse("2027-01-02T10:00:00Z").toEpochMilli()

    @Test
    fun regexFallback_classifiesOtpBillTravelSpamAndTransaction() {
        val engine = SmsParserEngine(clockNowMs = { fixedNowMs }, zoneId = fixedZone)

        // 1. OTP: code extracted, expiry min -> sec, never reminder/calendar
        val otp = engine.regexFallback(
            RawSms(1L, "HBL-OTP", "Your HBL OTP is 482913. Valid for 5 minutes. Do not share.", fixedNowMs)
        )
        assertEquals(SmsCategory.OTP, otp.category)
        assertEquals("482913", otp.otpCode)
        assertEquals(300, otp.otpExpirySeconds)
        assertFalse(otp.reminderNeeded)
        assertFalse(otp.calendarAutoSave)

        // 2. Bill reminder (PKR + due date)
        val bill = engine.regexFallback(
            RawSms(2L, "HBL", "Your HBL credit card bill of PKR 45,750 is due on 2027-01-15. Pay to avoid charges.", fixedNowMs)
        )
        assertEquals(SmsCategory.BILL_REMINDER, bill.category)
        assertEquals("PKR", bill.currency)
        assertEquals(45750.0, bill.amount ?: 0.0, 0.01)
        assertTrue(bill.reminderNeeded)
        assertFalse(bill.calendarAutoSave)

        // 3. Travel booking (PIA route + PNR + calendarAutoSave)
        val travel = engine.regexFallback(
            RawSms(3L, "PIA", "Flight PK-304 confirmed from KHI to LHE PNR ABC123 departure 2027-01-03 14:30.", fixedNowMs)
        )
        assertEquals(SmsCategory.TRAVEL, travel.category)
        assertEquals("ABC123", travel.pnrOrTicket)
        assertTrue(travel.calendarAutoSave)
        assertTrue(travel.reminderNeeded)

        // 4. Spam / phishing link detection
        val spam = engine.regexFallback(
            RawSms(4L, "+923001112222", "Congrats! You won a lottery prize of 500000! Urgent KYC verify at http://bit.ly/fake123", fixedNowMs)
        )
        assertEquals(SmsCategory.SPAM, spam.category)
        assertTrue(spam.isSpamOrPhishing)
        assertTrue(spam.links.isNotEmpty())
        assertFalse(spam.reminderNeeded)

        // 5. Transaction debit
        val txn = engine.regexFallback(
            RawSms(5L, "HDFC", "INR 2,500 debited from your HDFC card at Amazon. Avl bal INR 18,400.", fixedNowMs)
        )
        assertEquals(SmsCategory.TRANSACTION, txn.category)
        assertEquals("DEBIT", txn.txnType)
        assertEquals("INR", txn.currency)
        assertEquals(2500.0, txn.amount ?: 0.0, 0.01)
    }

    @Test
    fun regexFallback_handlesUrduRelativeDates() {
        val engine = SmsParserEngine(clockNowMs = { fixedNowMs }, zoneId = fixedZone)
        val expectedTomorrow = LocalDate.of(2027, 1, 3).toString()
        val expectedDayAfter = LocalDate.of(2027, 1, 4).toString()

        val kal = engine.regexFallback(
            RawSms(10L, "PIA", "آپ کی فلائٹ کل لاہور کے لیے PNR XY9876", fixedNowMs)
        )
        assertEquals(SmsCategory.TRAVEL, kal.category)
        assertTrue(kal.reminderDatetime?.startsWith(expectedTomorrow) == true || kal.departureDatetime?.startsWith(expectedTomorrow) == true)

        val parso = engine.regexFallback(
            RawSms(11L, "KE", "بجلی کا بل PKR 8,500 پرسوں تک ادا کریں", fixedNowMs)
        )
        assertEquals(SmsCategory.BILL_REMINDER, parso.category)
        assertTrue(parso.billDueDate?.startsWith(expectedDayAfter) == true || parso.reminderDatetime?.startsWith(expectedDayAfter) == true)
    }

    @Test
    fun parseJson_parsesExactSchemaWithMarkdownFences() {
        val engine = SmsParserEngine(clockNowMs = { fixedNowMs }, zoneId = fixedZone)
        val raw = RawSms(99L, "HBL", "Your HBL credit card bill of PKR 45,750 is due on 2027-01-15.", fixedNowMs)
        val json = """
            ```json
            {
              "category": "BILL_REMINDER",
              "summary_ur": "ایچ بی ایل کریڈٹ کارڈ بل PKR 45,750 کی آخری تاریخ 15 جنوری 2027",
              "summary_en": "HBL credit card bill of PKR 45,750 due on 2027-01-15",
              "confidence": 0.96,
              "sender_name": "HBL",
              "amount": 45750,
              "currency": "PKR",
              "transaction": null,
              "otp": null,
              "bill": {
                "biller_name": "HBL Credit Card",
                "account_no": "XXXX-1234",
                "due_date": "2027-01-15",
                "amount": 45750,
                "recurring": true
              },
              "travel": null,
              "reminder": {
                "needed": true,
                "title_ur": "ایچ بی ایل بل ادا کریں",
                "datetime": "2027-01-15T09:00:00Z",
                "advance_minutes": 1440,
                "priority": "HIGH"
              },
              "calendar_auto_save": false,
              "actions": ["MARK_PAID", "REMIND"],
              "is_spam_or_phishing": false,
              "links": [],
              "urgent": true
            }
            ```
        """.trimIndent()

        val parsed = engine.parseJson(raw, json)
        assertEquals(SmsCategory.BILL_REMINDER, parsed.category)
        assertEquals("HBL Credit Card", parsed.billerName)
        assertEquals("PKR", parsed.currency)
        assertEquals(45750.0, parsed.amount ?: 0.0, 0.01)
        assertEquals("2027-01-15", parsed.billDueDate)
        assertTrue(parsed.billRecurring)
        assertTrue(parsed.reminderNeeded)
        assertEquals(1440, parsed.reminderAdvanceMinutes)
        assertEquals("HIGH", parsed.reminderPriority)
        assertFalse(parsed.calendarAutoSave)
        assertTrue(parsed.urgent)
    }

    @Test
    fun roomSmsDao_supportsDedupParameterizedSearchMarkPaidAndCalendarId() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, SalikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.smsDao()
            val engine = SmsParserEngine(clockNowMs = { fixedNowMs }, zoneId = fixedZone)

            val rawBill = RawSms(101L, "HBL", "Your HBL bill PKR 45,750 due on 2027-01-15.", fixedNowMs)
            val billEntity = engine.regexFallback(rawBill).toEntity(rawBill.bodyHash)
            dao.upsert(billEntity)

            assertNotNull(dao.findByHash(rawBill.bodyHash))
            assertNull(dao.findByHash("nonexistent_hash"))

            val rawSpam = RawSms(102L, "Scam", "Claim your lottery prize now http://bit.ly/x", fixedNowMs + 1000)
            val spamEntity = engine.regexFallback(rawSpam).toEntity(rawSpam.bodyHash)
            dao.upsert(spamEntity)

            val rawTravel = RawSms(103L, "PIA", "Flight PK-304 KHI to LHE PNR Z9Y8X7 departure 2027-01-03 14:30", fixedNowMs + 2000)
            val travelEntity = engine.regexFallback(rawTravel).toEntity(rawTravel.bodyHash)
            dao.upsert(travelEntity)

            // Parameterized search safety against SQL injection literal
            val injectionResult = dao.search("' OR '1'='1").first()
            assertTrue(injectionResult.isEmpty())

            val hblResult = dao.search("HBL").first()
            assertEquals(1, hblResult.size)

            // Mark paid excludes bill from upcoming unpaid bills
            assertEquals(1, dao.observeUpcomingBills().first().size)
            dao.markPaid(billEntity.id, true)
            assertTrue(dao.observeUpcomingBills().first().isEmpty())

            // Update calendar event id
            dao.updateCalendarEventId(travelEntity.id, 777L)
            assertEquals(777L, dao.findById(travelEntity.id)?.calendarEventId)

            // Mark spam
            dao.markSpam(travelEntity.id)
            assertTrue(dao.findById(travelEntity.id)?.isSpamOrPhishing == true)
        } finally {
            db.close()
        }
    }

    @Test
    fun migration8To9_createsSmsMessagesTableAdditively() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(ctx.cacheDir, "migration_8_9_test.db").apply { if (exists()) delete() }
        val callback = object : SupportSQLiteOpenHelper.Callback(8) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS voice_command_history (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, transcript TEXT NOT NULL)")
            }
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(ctx)
                .name(dbFile.absolutePath)
                .callback(callback)
                .build()
        )
        try {
            val db = helper.writableDatabase
            MIGRATION_8_9.migrate(db)
            val cursor = db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='sms_messages'")
            assertTrue("sms_messages table should exist after MIGRATION_8_9", cursor.moveToFirst())
            cursor.close()
            // Existing table remains intact
            val oldCursor = db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='voice_command_history'")
            assertTrue("Existing table must be preserved", oldCursor.moveToFirst())
            oldCursor.close()
        } finally {
            helper.close()
            dbFile.delete()
        }
    }

    @Test
    fun filterSms_handlesUrduNaturalLanguageAndSpamHiding() {
        val engine = SmsParserEngine(clockNowMs = { fixedNowMs }, zoneId = fixedZone)
        val bill = engine.regexFallback(RawSms(1L, "HBL", "Your HBL bill PKR 45,750 due on 2027-01-15.", fixedNowMs)).toEntity("h1")
        val travel = engine.regexFallback(RawSms(2L, "PIA", "Flight PK-304 confirmed KHI to LHE PNR ABC123 departure 2027-01-03 14:30.", fixedNowMs)).toEntity("h2")
        val hblTxn = engine.regexFallback(RawSms(3L, "HBL", "PKR 3,200 debited from your HBL account at Daraz.", fixedNowMs)).toEntity("h3")
        val spam = engine.regexFallback(RawSms(4L, "Win", "You won a free lottery prize! http://bit.ly/spam", fixedNowMs)).toEntity("h4")
        val all = listOf(bill, travel, hblTxn, spam)

        val noSpam = SuperSmsViewModel.filterSms(all, SmsCategory.ALL, "", hideSpamFromMain = true)
        assertEquals(3, noSpam.size)
        assertFalse(noSpam.any { it.category == SmsCategory.SPAM.name })

        val billsQuery = SuperSmsViewModel.filterSms(all, SmsCategory.ALL, "اس مہینے کے بل", hideSpamFromMain = true)
        assertEquals(1, billsQuery.size)
        assertEquals(SmsCategory.BILL_REMINDER.name, billsQuery.first().category)

        val flightQuery = SuperSmsViewModel.filterSms(all, SmsCategory.ALL, "کل کی فلائٹ", hideSpamFromMain = true)
        assertEquals(1, flightQuery.size)
        assertEquals(SmsCategory.TRAVEL.name, flightQuery.first().category)

        val hblTxnQuery = SuperSmsViewModel.filterSms(all, SmsCategory.ALL, "HBL کے ٹرانزیکشن", hideSpamFromMain = true)
        assertEquals(1, hblTxnQuery.size)
        assertEquals(SmsCategory.TRANSACTION.name, hblTxnQuery.first().category)
    }

    @Test
    fun superSmsScreen_andSyncedSettingsSection_renderCorrectly() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, SalikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val settingsStore = SmsSettingsStore(ctx)
            val processor = SmsProcessor(
                context = ctx,
                smsDao = db.smsDao(),
                reader = TelephonySmsReader(ctx),
                parser = SmsParserEngine(clockNowMs = { fixedNowMs }, zoneId = fixedZone),
                calendarHelper = SmsCalendarHelper(ctx),
                settingsStore = settingsStore
            )
            val vm = SuperSmsViewModel(db.smsDao(), processor, settingsStore)

            composeRule.setContent {
                CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                    SalikTheme(language = AppLanguage.ENGLISH) {
                        SuperSmsScreen(
                            viewModel = vm,
                            onBack = {},
                            onAskSalik = {}
                        )
                    }
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Super SMS", substring = true).assertIsDisplayed()
            composeRule.onNodeWithTag("super_sms_search_toggle").assertIsDisplayed()
            composeRule.onNodeWithTag("super_sms_filter_all").assertIsDisplayed()
            composeRule.onNodeWithTag("super_sms_filter_row")
                .performScrollToNode(androidx.compose.ui.test.hasTestTag("super_sms_filter_travel"))
            composeRule.onNodeWithTag("super_sms_filter_travel").assertIsDisplayed()
            composeRule.onNodeWithTag("super_sms_filter_row")
                .performScrollToNode(androidx.compose.ui.test.hasTestTag("super_sms_filter_bill_reminder"))
            composeRule.onNodeWithTag("super_sms_filter_bill_reminder").assertIsDisplayed()
        } finally {
            db.close()
        }
    }

    @Test
    fun syncedSmsSettingsSection_rendersControlsAndDefaults() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val settingsStore = SmsSettingsStore(ctx)
        val defaults = runBlocking { settingsStore.current() }
        assertFalse("autoCopyOtp must default to false", defaults.autoCopyOtp)
        assertTrue(defaults.autoRemindBills)
        assertTrue(defaults.autoSaveTravelCalendar)
        assertTrue(defaults.hideSpamFromMain)

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    SyncedSmsSettingsSection(settingsStore = settingsStore)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("synced_sms_settings_card").assertIsDisplayed()
        composeRule.onNodeWithTag("sms_lang_chip_urdu").assertIsDisplayed()
        composeRule.onNodeWithTag("sms_lang_chip_english").assertIsDisplayed()
    }
}
