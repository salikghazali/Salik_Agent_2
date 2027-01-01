package com.salik.agent

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.background.TaskRecoveryWorker
import com.salik.agent.data.local.db.MIGRATION_6_7
import com.salik.agent.data.local.db.SalikDatabase
import com.salik.agent.data.local.entity.ApprovalEntity
import com.salik.agent.data.local.entity.EvidenceEntity
import com.salik.agent.data.local.entity.MemoryEntity
import com.salik.agent.data.local.entity.TaskEntity
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.domain.ai.AiProvider
import com.salik.agent.domain.ai.AiRequest
import com.salik.agent.domain.ai.AiResponse
import com.salik.agent.domain.ai.MultiProviderGateway
import com.salik.agent.domain.engine.PermissionMonitor
import com.salik.agent.domain.engine.PermissionSnapshot
import com.salik.agent.domain.engine.SafeTaskOrchestrator
import com.salik.agent.domain.engine.TaskProgress
import com.salik.agent.domain.engine.TaskStateMachine
import com.salik.agent.domain.engine.TaskStatus
import com.salik.agent.domain.engine.WhatsAppNode
import com.salik.agent.domain.engine.WhatsAppSkillGuard
import com.salik.agent.domain.security.SecurityGuards
import com.salik.agent.feature.dashboard.DashboardScreen
import com.salik.agent.feature.dashboard.DashboardSection
import com.salik.agent.feature.dashboard.LiveStepUi
import com.salik.agent.feature.settings.SettingsCategory
import com.salik.agent.feature.settings.SettingsRootNavGraph
import com.salik.agent.feature.settings.SettingsValidatorRegistry
import com.salik.agent.feature.settings.ValidationResult
import com.salik.agent.ui.theme.SalikTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetAddress
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FullBlueprintVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    // Gate #1 & #2: WhatsApp search field & contact confirmation guard
    @Test
    fun gate01_02_whatsAppSearchFieldAndContactConfirmationGuard() {
        val wrongPkg = WhatsAppNode("EDIT_TEXT", "Search", "com.evil.clone")
        val wrongType = WhatsAppNode("TEXT_VIEW", "Search", "com.whatsapp")
        val validSearch = WhatsAppNode("EDIT_TEXT", "تلاش کریں / Search", "com.whatsapp")

        assertNull(WhatsAppSkillGuard.findSearchField(listOf(wrongPkg, wrongType)))
        assertEquals(validSearch, WhatsAppSkillGuard.findSearchField(listOf(wrongPkg, wrongType, validSearch)))

        val contact = WhatsAppNode("TEXT_VIEW", "Ahmed", "com.whatsapp")
        assertFalse(WhatsAppSkillGuard.canAutoSelectContact(contact, userConfirmedContact = false))
        assertTrue(WhatsAppSkillGuard.canAutoSelectContact(contact, userConfirmedContact = true))
        assertFalse(WhatsAppSkillGuard.canAutoSelectContact(wrongPkg, userConfirmedContact = true))
    }

    // Gate #3 & #4: SHA-256 tamper invalidation
    @Test
    fun gate03_04_sha256TamperInvalidatesApprovalAndThrows() = runTest {
        var invalidatedHash: String? = null
        var sendCalled = false
        val orchestrator = SafeTaskOrchestrator(
            saveApproval = {},
            saveEvidence = {},
            updateTaskStatus = { _, _ -> },
            invalidateApproval = { _, _, hash -> invalidatedHash = hash }
        )
        val approval = orchestrator.submitApproval("t1", "s1", "Send Rs 500")
        try {
            orchestrator.executeApprovedSend(
                taskId = "t1",
                stepId = "s1",
                currentContent = "Send Rs 50000",
                approvedHash = approval.payloadHash,
                accessibilitySnapshotVersion = 1L,
                expectedSnapshotVersion = 1L
            ) {
                sendCalled = true
                EvidenceEntity("e1", "t1", "s1", "SCREENSHOT", "ref://1", 1L)
            }
            fail("Expected IllegalStateException when payload changed after approval")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("Re-approval"))
        }
        assertFalse(sendCalled)
        assertEquals(SecurityGuards.sha256("Send Rs 50000"), invalidatedHash)
    }

    // Gate #5: Mandatory evidence before COMPLETED
    @Test
    fun gate05_blankEvidencePreventsCompletion() = runTest {
        val statuses = mutableListOf<TaskStatus>()
        var evidenceSaved = false
        val orchestrator = SafeTaskOrchestrator(
            saveApproval = {},
            saveEvidence = { evidenceSaved = true },
            updateTaskStatus = { _, st -> statuses.add(st) }
        )
        val hash = SecurityGuards.sha256("hello")
        try {
            orchestrator.executeApprovedSend(
                taskId = "t2",
                stepId = "s1",
                currentContent = "hello",
                approvedHash = hash,
                accessibilitySnapshotVersion = 2L,
                expectedSnapshotVersion = 2L
            ) {
                EvidenceEntity("e1", "t2", "s1", "SCREENSHOT", "   ", 1L)
            }
            fail("Expected IllegalArgumentException for blank evidence reference")
        } catch (_: IllegalArgumentException) {
            // expected
        }
        assertFalse(evidenceSaved)
        assertEquals(TaskStatus.FAILED, statuses.last())
    }

    // Gate #6: Idempotent double approval / double send
    @Test
    fun gate06_idempotentSendRunsOnlyOnce() = runTest {
        var sendCount = 0
        val statuses = mutableListOf<TaskStatus>()
        val orchestrator = SafeTaskOrchestrator(
            saveApproval = {},
            saveEvidence = {},
            updateTaskStatus = { _, st -> statuses.add(st) }
        )
        val hash = SecurityGuards.sha256("Confirmed message")
        val first = orchestrator.executeApprovedSend("t3", "s1", "Confirmed message", hash, 1L, 1L) {
            sendCount++
            EvidenceEntity("e1", "t3", "s1", "UI_RECEIPT", "msg-123", 1L)
        }
        val second = orchestrator.executeApprovedSend("t3", "s1", "Confirmed message", hash, 1L, 1L) {
            sendCount++
            EvidenceEntity("e2", "t3", "s1", "UI_RECEIPT", "msg-124", 2L)
        }
        assertTrue(first)
        assertFalse(second)
        assertEquals(1, sendCount)
        assertEquals(TaskStatus.COMPLETED, statuses.last())
    }

    // Gate #7: cancelTask sets CANCELLED
    @Test
    fun gate07_cancelTaskUpdatesStatusToCancelled() = runTest {
        val statuses = mutableListOf<TaskStatus>()
        val orchestrator = SafeTaskOrchestrator(
            saveApproval = {},
            saveEvidence = {},
            updateTaskStatus = { _, st -> statuses.add(st) }
        )
        orchestrator.cancelTask("t4")
        assertEquals(listOf(TaskStatus.CANCELLED), statuses)

        val sm = TaskStateMachine()
        assertTrue(sm.canTransition(TaskStatus.RUNNING, TaskStatus.CANCELLED))
        assertFalse(sm.canTransition(TaskStatus.COMPLETED, TaskStatus.RUNNING))
        assertFalse(sm.canTransition(TaskStatus.CANCELLED, TaskStatus.RUNNING))
    }

    // Gate #8: WorkManager recovery moves RUNNING -> QUEUED in real Room DB
    @Test
    fun gate08_taskRecoveryMovesRunningToQueued() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SalikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val taskDao = db.bpTaskDao()
            taskDao.upsertTask(TaskEntity("rt1", "p1", "Running Task", "RUNNING", 1L, 1L, null))
            taskDao.upsertTask(TaskEntity("ct1", "p1", "Completed Task", "COMPLETED", 1L, 1L, null))

            val recovered = TaskRecoveryWorker.recoverRunningTasks(taskDao)
            assertEquals(1, recovered)
            assertEquals("QUEUED", taskDao.getTask("rt1")?.status)
            assertEquals("COMPLETED", taskDao.getTask("ct1")?.status)
        } finally {
            db.close()
        }
    }

    // Gate #9: Stale accessibility snapshot refused
    @Test
    fun gate09_staleAccessibilitySnapshotThrows() = runTest {
        val orchestrator = SafeTaskOrchestrator(
            saveApproval = {},
            saveEvidence = {},
            updateTaskStatus = { _, _ -> }
        )
        val hash = SecurityGuards.sha256("Tap send")
        try {
            orchestrator.executeApprovedSend(
                taskId = "t9",
                stepId = "s1",
                currentContent = "Tap send",
                approvedHash = hash,
                accessibilitySnapshotVersion = 5L,
                expectedSnapshotVersion = 4L
            ) {
                EvidenceEntity("e1", "t9", "s1", "SCREENSHOT", "ok", 1L)
            }
            fail("Expected stale snapshot exception")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("Stale"))
        }
    }

    // Gate #10: Reactive permission StateFlow
    @Test
    fun gate10_permissionMonitorUpdatesStateFlowImmediately() {
        val monitor = PermissionMonitor(
            PermissionSnapshot(
                accessibilityGranted = true,
                overlayGranted = true,
                micGranted = true,
                notificationsGranted = true
            )
        )
        assertTrue(monitor.state.value.accessibilityGranted)
        monitor.update(monitor.state.value.copy(accessibilityGranted = false))
        assertFalse(monitor.state.value.accessibilityGranted)
    }

    // Gate #11: Backoff retry + MultiProviderGateway on 429/Timeout
    @Test
    fun gate11_retryWithBackoffAndMultiProviderGateway() = runTest {
        val delays = mutableListOf<Long>()
        val orchestrator = SafeTaskOrchestrator(
            saveApproval = {},
            saveEvidence = {},
            updateTaskStatus = { _, _ -> },
            delayFn = { ms -> delays.add(ms) }
        )
        var attempts = 0
        val gateway = MultiProviderGateway(
            providers = mapOf(
                "gemini" to object : AiProvider {
                    override suspend fun generate(request: AiRequest): AiResponse {
                        attempts++
                        if (attempts == 1) throw RuntimeException("HTTP 429 Too Many Requests")
                        if (attempts == 2) throw RuntimeException("Socket Timeout")
                        return AiResponse("OK:${request.model}", 42L)
                    }
                }
            ),
            retryHelper = { block -> orchestrator.retryWithBackoff(maxAttempts = 4, baseDelayMs = 100L, block = block) }
        )
        val res = gateway.execute(AiRequest("gemini", "gemini-3.5-flash-lite", "hi"))
        assertEquals("OK:gemini-3.5-flash-lite", res.text)
        assertEquals(3, attempts)
        assertEquals(2, delays.size)
        assertTrue(delays[0] in 200L..400L)
        assertTrue(delays[1] in 400L..600L)
    }

    // Gate #12: SSRF / DNS rebinding guard
    @Test
    fun gate12_ssrfAndDnsRebindingGuard() {
        assertFalse(SecurityGuards.isSafeUrlHost("localhost"))
        assertFalse(SecurityGuards.isSafeUrlHost("sub.localhost"))
        assertFalse(SecurityGuards.isSafeUrlHost("internal.local"))
        assertFalse(SecurityGuards.isSafeUrlHost("rebind.example") { arrayOf(InetAddress.getByName("127.0.0.1")) })
        assertFalse(SecurityGuards.isSafeUrlHost("rebind2.example") { arrayOf(InetAddress.getByName("10.0.0.5")) })
        assertFalse(SecurityGuards.isSafeUrlHost("rebind3.example") { arrayOf(InetAddress.getByName("169.254.169.254")) })
        assertTrue(SecurityGuards.isSafeUrlHost("public.example") { arrayOf(InetAddress.getByName("93.184.216.34")) })
    }

    // Gate #13: Project-scoped MemoryDao isolation + ApprovalDao atomic transitions
    @Test
    fun gate13_memoryDaoProjectIsolationAndApprovalDaoAtomicOps() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SalikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val memoryDao = db.bpMemoryDao()
            memoryDao.upsert(MemoryEntity("m1", "project-A", "tone", "formal", 1L))
            memoryDao.upsert(MemoryEntity("m2", "project-B", "tone", "casual", 2L))

            val projectAMem = memoryDao.getByProject("project-A")
            val projectBMem = memoryDao.observeByProject("project-B").first()
            assertEquals(1, projectAMem.size)
            assertEquals("formal", projectAMem.first().value)
            assertEquals(1, projectBMem.size)
            assertEquals("casual", projectBMem.first().value)

            val approvalDao = db.bpApprovalDao()
            approvalDao.insert(ApprovalEntity("a1", "t1", "s1", "hash-orig", "PENDING", 1L))
            assertEquals(1, approvalDao.decideIfPending("a1", "APPROVED"))
            assertEquals(0, approvalDao.decideIfPending("a1", "REJECTED"))
            assertEquals("APPROVED", approvalDao.getById("a1")?.status)

            approvalDao.insert(ApprovalEntity("a2", "t2", "s2", "hash-orig", "PENDING", 2L))
            assertEquals(1, approvalDao.invalidateIfHashChanged("t2", "s2", "hash-tampered"))
            assertEquals("INVALIDATED", approvalDao.getById("a2")?.status)
        } finally {
            db.close()
        }
    }

    // Gate #14: Safe ZIP / Path Traversal / Zip Slip guard + AES-GCM round-trip
    @Test
    fun gate14_zipSlipAndAesGcmRoundTrip() {
        val root = createTempDir(prefix = "salik_ws_")
        try {
            val safe = SecurityGuards.safeResolveInsideWorkspace(root, "reports/summary.pdf")
            assertTrue(safe.path.startsWith(root.canonicalPath + File.separator))

            listOf("../escape.txt", "a/../../b", "\\..\\win.ini", "/etc/passwd", "bad\u0000name.txt").forEach { bad ->
                try {
                    SecurityGuards.safeResolveInsideWorkspace(root, bad)
                    fail("Expected path traversal rejection for: $bad")
                } catch (_: IllegalArgumentException) {
                    // expected
                }
            }

            val keyGen = KeyGenerator.getInstance("AES").apply { init(256) }
            val secretKey = keyGen.generateKey()
            val cipherText = SecurityGuards.encryptAesGcm("salik-secret-payload", secretKey)
            assertTrue(cipherText.contains(":"))
            assertEquals("salik-secret-payload", SecurityGuards.decryptAesGcm(cipherText, secretKey))
        } finally {
            root.deleteRecursively()
        }
    }

    // TaskProgress real calculation
    @Test
    fun taskProgressPercentCalculatedStrictlyFromSteps() {
        assertEquals(0, TaskProgress("t", TaskStatus.QUEUED, 0, 0).percent)
        assertEquals(25, TaskProgress("t", TaskStatus.RUNNING, 1, 4).percent)
        assertEquals(75, TaskProgress("t", TaskStatus.RUNNING, 3, 4).percent)
        assertEquals(100, TaskProgress("t", TaskStatus.COMPLETED, 4, 4).percent)
    }

    // All 15 Settings categories & validators
    @Test
    fun settingsValidatorRegistryCoversAll15Categories() {
        assertEquals(15, SettingsCategory.entries.size)
        val registry = SettingsValidatorRegistry()
        assertEquals(SettingsCategory.entries.toSet(), registry.registeredCategories())

        assertTrue(registry.validate(SettingsCategory.GENERAL, "language", "ur") is ValidationResult.Valid)
        assertTrue(registry.validate(SettingsCategory.GENERAL, "language", "fr") is ValidationResult.Invalid)
        assertTrue(registry.validate(SettingsCategory.AI_MODELS_PROVIDERS, "baseUrl", "http://bad") is ValidationResult.Invalid)
        assertTrue(registry.validate(SettingsCategory.AI_MODELS_PROVIDERS, "baseUrl", "https://api.example.com") is ValidationResult.Valid)
        assertTrue(registry.validate(SettingsCategory.API_KEYS_VAULT, "apiKey", "short") is ValidationResult.Invalid)
        assertTrue(registry.validate(SettingsCategory.API_KEYS_VAULT, "apiKey", "AIzaSyValidKey1234567890") is ValidationResult.Valid)
        assertTrue(registry.validate(SettingsCategory.SECURITY_PRIVACY, "requireApprovalForSend", false) is ValidationResult.Invalid)
        assertTrue(registry.validate(SettingsCategory.WORKSPACE_FILES, "relativePath", "../secret") is ValidationResult.Invalid)
        assertTrue(registry.validate(SettingsCategory.MEMORY_PERSONALIZATION, "projectId", "") is ValidationResult.Invalid)
        assertTrue(registry.validate(SettingsCategory.AUTOMATIONS_SCHEDULES, "intervalMinutes", 5) is ValidationResult.Invalid)
        assertTrue(registry.validate(SettingsCategory.BACKUP_RESTORE, "passphrase", "123") is ValidationResult.Invalid)
    }

    // Migration 6 -> 7 test against real SQLite database
    @Test
    fun migration6To7CreatesAll21TablesAndPreservesLegacyData() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "bp_migration_test_${System.currentTimeMillis()}.db"
        val callback = object : SupportSQLiteOpenHelper.Callback(6) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `conversations` (`id` TEXT NOT NULL PRIMARY KEY, `title` TEXT NOT NULL)")
                db.execSQL("INSERT INTO `conversations` (`id`, `title`) VALUES ('legacy-1', 'Old Chat')")
            }
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
        try {
            val writable = helper.writableDatabase
            MIGRATION_6_7.migrate(writable)

            val expectedTables = listOf(
                "users", "projects", "bp_conversations", "bp_messages", "attachments",
                "tasks", "task_steps", "approvals", "tool_executions", "agents",
                "agent_runs", "bp_skills", "skill_permissions", "memories",
                "workspace_files", "artifact_versions", "automations", "automation_runs",
                "evidence", "audit_events", "usage_metrics"
            )
            val cursor = writable.query("SELECT name FROM sqlite_master WHERE type='table'")
            val existingTables = mutableSetOf<String>()
            cursor.use {
                while (it.moveToNext()) {
                    existingTables.add(it.getString(0))
                }
            }
            expectedTables.forEach { table ->
                assertTrue("Missing table after MIGRATION_6_7: $table", existingTables.contains(table))
            }

            // Confirm legacy row survived untouched
            val legacyCursor = writable.query("SELECT title FROM conversations WHERE id = 'legacy-1'")
            legacyCursor.use {
                assertTrue(it.moveToFirst())
                assertEquals("Old Chat", it.getString(0))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    // Settings single NavGraph pushes ONLY selected category and pops back to home
    @Test
    fun settingsRootNavGraphPushesSingleCategoryAndPopsBack() {
        composeRule.setContent {
            SalikTheme {
                SettingsRootNavGraph(language = AppLanguage.ENGLISH) { category ->
                    Text("ONLY_${category.routeKey}")
                }
            }
        }

        composeRule.onNodeWithTag("settings_home_list").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_nav_api_vault").performScrollTo().performClick()

        composeRule.onNodeWithTag("settings_screen_api_vault").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_screen_general").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_screen_models_providers").assertDoesNotExist()

        composeRule.onNodeWithTag("settings_category_back").performClick()
        composeRule.onNodeWithTag("settings_home_list").assertIsDisplayed()
    }

    // Gate #15: Responsive 360dp + Urdu RTL Dashboard renders 12 sections, real progress, trace steps, and callbacks
    @Test
    fun gate15_dashboardScreen360dpUrduRtlAndCallbacks() {
        assertEquals(12, DashboardSection.entries.size)
        var paused = false
        var stopped = false

        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                SalikTheme {
                    Box(modifier = Modifier.width(360.dp)) {
                        DashboardScreen(
                            activeSection = DashboardSection.LIVE_AGENT,
                            progressPercent = 50,
                            steps = listOf(
                                LiveStepUi(1, "Open WhatsApp", "VERIFIED"),
                                LiveStepUi(2, "Wait for approval", "PENDING")
                            ),
                            permissions = PermissionSnapshot(
                                accessibilityGranted = true,
                                overlayGranted = false,
                                micGranted = true,
                                notificationsGranted = true
                            ),
                            language = AppLanguage.URDU,
                            onPause = { paused = true },
                            onStop = { stopped = true }
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("blueprint_dashboard_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_progress_label").assertTextContains("50%", substring = true)
        composeRule.onNodeWithTag("dashboard_step_1").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_pause_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("dashboard_stop_button").performScrollTo().performClick()
        assertTrue(paused)
        assertTrue(stopped)
    }
}
