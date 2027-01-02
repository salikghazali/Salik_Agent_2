package com.salik.agent

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.core.crypto.AesGcmCrypto
import com.salik.agent.core.crypto.CipherEngine
import com.salik.agent.data.local.ZariaEndpointPreferences
import com.salik.agent.data.local.db.MIGRATION_7_8
import com.salik.agent.data.local.db.SalikDatabase
import com.salik.agent.data.local.db.VoiceCommandHistoryRepository
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.remote.ZariaCloudTaskRecord
import com.salik.agent.data.remote.ZariaCloudWebhookClient
import com.salik.agent.data.remote.ZariaEndpointConfig
import com.salik.agent.data.remote.ZariaUrlValidator
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.theme.SalikTheme
import com.salik.agent.ui.voice.GlowingVoiceOrbWidget
import com.salik.agent.ui.voice.VoiceCommandHistoryCard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class VoiceOrbHistoryAndZariaClientTest {

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class TestCipher(private val key: SecretKey) : CipherEngine {
        override val providerLabel: String = "Test AES-256-GCM"
        override fun encrypt(plainText: String): String = AesGcmCrypto.encrypt(plainText, key)
        override fun decrypt(encodedPayload: String): String = AesGcmCrypto.decrypt(encodedPayload, key)
    }

    private fun generateKey(): SecretKey =
        KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test
    fun glowingVoiceOrbWidget_rendersAndHandlesTap() {
        var taps = 0
        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    GlowingVoiceOrbWidget(
                        audioLevel = 0.72f,
                        isListening = true,
                        statusLabel = "Listening live...",
                        onToggleMic = { taps++ },
                        testTagPrefix = "test_voice_orb"
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("test_voice_orb").assertIsDisplayed()
        composeRule.onNodeWithTag("test_voice_orb_waveform").assertIsDisplayed()
        composeRule.onNodeWithTag("test_voice_orb_toggle").performClick()
        assertEquals(1, taps)
    }

    @Test
    fun voiceCommandHistoryRoom_supportsInsertSearchDeleteAndSqlInjectionSafety() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, SalikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = VoiceCommandHistoryRepository(db.voiceCommandHistoryDao())
            val id1 = repo.record(
                transcript = "Switch to Urdu",
                intentType = "SwitchLanguage",
                localeTag = "en-US",
                executionResult = "Switched language via voice: URDU",
                succeeded = true
            )
            val id2 = repo.record(
                transcript = "سیٹنگز کھولو",
                intentType = "OpenSettings",
                localeTag = "ur-PK",
                executionResult = "Opened Settings screen",
                succeeded = true
            )

            assertEquals(2, repo.observeHistory().first().size)
            assertEquals(1, repo.observeHistory("Urdu").first().size)
            assertEquals(1, repo.observeHistory("سیٹنگز").first().size)
            // Parameterized query must treat injection syntax strictly as literal text
            assertEquals(0, repo.observeHistory("' OR 1=1 --").first().size)

            repo.deleteById(id1)
            assertEquals(listOf(id2), repo.observeHistory().first().map { it.id })

            repo.clearAll()
            assertTrue(repo.observeHistory().first().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun migration7To8_createsVoiceCommandHistoryTableWithoutDestroyingExistingTables() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val callback = object : SupportSQLiteOpenHelper.Callback(7) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `legacy_check` (`id` TEXT PRIMARY KEY NOT NULL)")
            }
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(ctx)
                .name(null)
                .callback(callback)
                .build()
        )
        try {
            val db = helper.writableDatabase
            MIGRATION_7_8.migrate(db)
            val tables = mutableSetOf<String>()
            db.query("SELECT name FROM sqlite_master WHERE type='table'").use { c ->
                while (c.moveToNext()) tables.add(c.getString(0))
            }
            assertTrue(tables.contains("legacy_check"))
            assertTrue(tables.contains("voice_command_history"))
        } finally {
            helper.close()
        }
    }

    @Test
    fun voiceCommandHistoryCard_filtersLiveFromRoom() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, SalikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = VoiceCommandHistoryRepository(db.voiceCommandHistoryDao())
            val alphaId = repo.record("Open chat now", "OpenChat", "en-US", "Opened Chat")
            val betaId = repo.record("Mute replies", "ToggleAutoSpeak", "en-US", "Auto-speak muted")

            composeRule.setContent {
                CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                    SalikTheme(language = AppLanguage.ENGLISH) {
                        VoiceCommandHistoryCard(
                            repository = repo,
                            appLanguage = AppLanguage.ENGLISH
                        )
                    }
                }
            }
            composeRule.waitUntil(5_000L) {
                runCatching {
                    composeRule.onNodeWithTag("voice_history_item_$alphaId").assertExists()
                    composeRule.onNodeWithTag("voice_history_item_$betaId").assertExists()
                    true
                }.getOrDefault(false)
            }

            composeRule.onNodeWithTag("voice_history_search_input").performTextInput("Mute")
            composeRule.waitUntil(5_000L) {
                runCatching {
                    composeRule.onNodeWithTag("voice_history_item_$betaId").assertExists()
                    composeRule.onNodeWithTag("voice_history_item_$alphaId").assertDoesNotExist()
                    true
                }.getOrDefault(false)
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun zariaUrlValidator_enforcesHttpsAndBlocksPrivateHostsAndBadTaskIds() {
        assertTrue(ZariaUrlValidator.validateHttpsEndpoint("https://api.zaria.example/v1").isSuccess)
        assertTrue(ZariaUrlValidator.validateHttpsEndpoint("http://api.zaria.example/v1").isFailure)
        assertTrue(ZariaUrlValidator.validateHttpsEndpoint("https://localhost/hook").isFailure)
        assertTrue(ZariaUrlValidator.validateHttpsEndpoint("https://127.0.0.1/hook").isFailure)
        assertTrue(ZariaUrlValidator.validateHttpsEndpoint("https://169.254.169.254/latest/meta-data").isFailure)
        assertTrue(ZariaUrlValidator.validateHttpsEndpoint("https://192.168.1.5/hook").isFailure)
        assertTrue(ZariaUrlValidator.validateHttpsEndpoint("https://10.0.0.2/hook").isFailure)
        assertTrue(ZariaUrlValidator.validateHttpsEndpoint("https://user:pass@api.zaria.example/v1").isFailure)

        assertTrue(ZariaUrlValidator.isValidTaskId("task_123.ok-1"))
        assertFalse(ZariaUrlValidator.isValidTaskId("../escape"))
        assertFalse(ZariaUrlValidator.isValidTaskId("id with space"))
    }

    @Test
    fun zariaClient_sendsBearerAuth_hmacSignature_andParsesCloudTasks() = runBlocking {
        val captured = mutableListOf<Pair<Request, String>>()
        val secret = "whsec_super_secret_hmac_key_123"
        val token = "tok_zaria_bearer_value_456"

        val okHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val bodyStr = req.body?.let { body ->
                    val buf = Buffer()
                    body.writeTo(buf)
                    buf.readUtf8()
                }.orEmpty()
                captured.add(req to bodyStr)

                val responseJson = when {
                    req.method == "GET" && req.url.encodedPath == "/v1/tasks" ->
                        """{"tasks":[{"id":"t-1","title":"Sync Notes","status":"DONE","payloadSummary":"OK","updatedAtMs":1000}]}"""
                    else -> """{"status":"ok"}"""
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(responseJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val client = ZariaCloudWebhookClient(okHttp)
        val config = ZariaEndpointConfig(
            cloudBaseUrl = "https://storage.zaria.example/v1",
            webhookUrl = "https://hooks.zaria.example/task-event",
            apiToken = token,
            webhookSecret = secret
        )

        val saveRes = client.saveCloudTaskRecord(
            config,
            ZariaCloudTaskRecord(id = "task-42", title = "Backup", status = "PENDING", payloadSummary = "Daily sync")
        )
        assertTrue(saveRes.ok)

        val fetchRes = client.fetchCloudTaskRecords(config)
        assertTrue(fetchRes.ok)
        assertEquals(1, fetchRes.data?.size)
        assertEquals("t-1", fetchRes.data?.first()?.id)

        val hookRes = client.triggerTaskWebhook(
            config = config,
            eventType = "task.completed",
            taskId = "task-42",
            summary = "Completed successfully",
            idempotencyKey = "idem-1",
            timestampEpochSec = 1700000000L
        )
        assertTrue(hookRes.ok)

        val (hookReq, hookBody) = captured.last()
        assertEquals("Bearer $token", hookReq.header("Authorization"))
        assertEquals("task.completed", hookReq.header("X-Zaria-Event"))
        assertEquals("1700000000", hookReq.header("X-Zaria-Timestamp"))
        assertEquals("idem-1", hookReq.header("Idempotency-Key"))
        val expectedSig = "sha256=${ZariaCloudWebhookClient.computeHmacSha256Hex(secret, "1700000000.$hookBody")}"
        assertEquals(expectedSig, hookReq.header("X-Zaria-Signature-256"))
    }

    @Test
    fun zariaEndpointPreferences_encryptsSecretsInVaultDataStore() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val settingsDs = PreferenceDataStoreFactory.create(scope = scope) { tempFolder.newFile("z_set.preferences_pb") }
            val vaultDs = PreferenceDataStoreFactory.create(scope = scope) { tempFolder.newFile("z_vlt.preferences_pb") }
            val prefs = ZariaEndpointPreferences(settingsDs, vaultDs, TestCipher(generateKey()))

            val token = "tok_never_plaintext_999"
            val secret = "whsec_never_plaintext_888"
            prefs.saveEndpoints("https://storage.zaria.example/v1", "https://hooks.zaria.example/events")
            prefs.saveSecrets(token, secret)

            val rawVaultToken = vaultDs.data.first()[stringPreferencesKey("zaria_encrypted_api_token")].orEmpty()
            val rawVaultSecret = vaultDs.data.first()[stringPreferencesKey("zaria_encrypted_webhook_secret")].orEmpty()
            assertTrue(rawVaultToken.isNotBlank())
            assertTrue(rawVaultSecret.isNotBlank())
            assertFalse(rawVaultToken.contains(token))
            assertFalse(rawVaultSecret.contains(secret))

            val summary = prefs.summaryFlow.first()
            assertTrue(summary.hasApiToken)
            assertTrue(summary.hasWebhookSecret)

            val loaded = prefs.loadConfig()
            assertEquals(token, loaded.apiToken)
            assertEquals(secret, loaded.webhookSecret)
        } finally {
            scope.cancel()
        }
    }
}
