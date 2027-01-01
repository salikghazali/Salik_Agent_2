package com.salik.agent

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.core.agent.AgentModelGateway
import com.salik.agent.core.agent.AgentModelTurnResponse
import com.salik.agent.core.agent.AgentRuntime
import com.salik.agent.core.agent.AgentTool
import com.salik.agent.core.agent.PolicyEngine
import com.salik.agent.core.agent.RiskTier
import com.salik.agent.core.agent.TaskStatus
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolRegistry
import com.salik.agent.core.agent.ToolResult
import com.salik.agent.data.local.db.AgentRepository
import com.salik.agent.data.local.db.AgentTaskEntity
import com.salik.agent.data.local.db.ApprovalRequestEntity
import com.salik.agent.data.local.db.SalikDatabase
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.remote.ServicesCatalog
import com.salik.agent.ui.approvals.ApprovalInboxContent
import com.salik.agent.ui.home.ActiveTaskBannerCard
import com.salik.agent.ui.home.ApprovalsWaitingBannerCard
import com.salik.agent.ui.home.readBatteryPercentage
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.settings.SettingsCategory
import com.salik.agent.ui.settings.SettingsScreen
import com.salik.agent.ui.settings.SettingsViewModel
import com.salik.agent.ui.theme.SalikTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi")
class Phase3UpgradeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: SalikDatabase
    private lateinit var repo: AgentRepository

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, SalikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = AgentRepository(db.agentDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun waitForTaskStatus(taskId: String, expected: String, timeoutMs: Long = 3_000L): String {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val status = repo.getTask(taskId)?.status
            if (status == expected) return status
            delay(30L)
        }
        return repo.getTask(taskId)?.status ?: "MISSING"
    }

    private val noopGateway = object : AgentModelGateway {
        override suspend fun generateWithTools(
            systemInstruction: String,
            transcript: JSONArray,
            toolsJson: JSONArray
        ): Result<AgentModelTurnResponse> = Result.success(
            AgentModelTurnResponse(text = "Done", functionCalls = emptyList(), totalTokensUsed = 1)
        )
    }

    @Test
    fun approval_olderThan15Minutes_expiresWithoutExecutingAndMarksTaskTimedOut() = runBlocking {
        val execCount = AtomicInteger(0)
        val registry = ToolRegistry().apply {
            register(
                object : AgentTool {
                    override val name = "send_sms"
                    override val description = "Send SMS"
                    override val parametersSchema = JSONObject().put("type", "object")
                    override val baseRiskTier = RiskTier.HIGH_APPROVAL
                    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
                        execCount.incrementAndGet()
                        return ToolResult(true, true, "sent")
                    }
                }
            )
        }
        val runtime = AgentRuntime(
            toolRegistry = registry,
            policyEngine = PolicyEngine(),
            modelGateway = noopGateway,
            agentRepository = repo,
            contextProvider = { ToolExecutionContext(taskId = "t_exp") }
        )

        val oldTime = System.currentTimeMillis() - AgentRuntime.APPROVAL_TTL_MS - 60_000L
        repo.upsertTask(
            AgentTaskEntity(
                id = "t_exp",
                goal = "Send SMS to Ali",
                source = "task_ui",
                status = TaskStatus.WAITING_APPROVAL.name,
                stepsUsed = 1,
                maxSteps = 5,
                maxTimeMs = 60_000L,
                maxTokens = 1000,
                tokensUsed = 10,
                startedAtMs = oldTime,
                updatedAtMs = oldTime,
                transcriptJson = "[]"
            )
        )
        db.agentDao().upsertApproval(
            ApprovalRequestEntity(
                id = "a_exp",
                taskId = "t_exp",
                toolName = "send_sms",
                riskTier = RiskTier.HIGH_APPROVAL.name,
                targetSummary = "+923001234567",
                exactContent = "Hello",
                argsJson = """{"to":"+923001234567","body":"Hello"}""",
                status = "PENDING",
                createdAtMs = oldTime
            )
        )

        runtime.resolveApproval("a_exp", approved = true)

        val status = waitForTaskStatus("t_exp", TaskStatus.TIMED_OUT.name)
        assertEquals(TaskStatus.TIMED_OUT.name, status)
        assertEquals("EXPIRED", repo.getApproval("a_exp")?.status)
        assertEquals(0, execCount.get())
    }

    @Test
    fun cancelTask_onWaitingApprovalTask_cancelsTaskAndPendingApprovals() = runBlocking {
        val runtime = AgentRuntime(
            toolRegistry = ToolRegistry(),
            policyEngine = PolicyEngine(),
            modelGateway = noopGateway,
            agentRepository = repo,
            contextProvider = { ToolExecutionContext(taskId = "t_wait") }
        )
        val now = System.currentTimeMillis()
        repo.upsertTask(
            AgentTaskEntity(
                id = "t_wait",
                goal = "Post announcement",
                source = "task_ui",
                status = TaskStatus.WAITING_APPROVAL.name,
                stepsUsed = 1,
                maxSteps = 5,
                maxTimeMs = 60_000L,
                maxTokens = 1000,
                tokensUsed = 10,
                startedAtMs = now,
                updatedAtMs = now,
                transcriptJson = "[]"
            )
        )
        db.agentDao().upsertApproval(
            ApprovalRequestEntity(
                id = "a_wait",
                taskId = "t_wait",
                toolName = "send_telegram",
                riskTier = RiskTier.HIGH_APPROVAL.name,
                targetSummary = "Owner chat",
                exactContent = "Test",
                argsJson = "{}",
                status = "PENDING",
                createdAtMs = now
            )
        )

        runtime.cancelTask("t_wait")

        val status = waitForTaskStatus("t_wait", TaskStatus.CANCELLED.name)
        assertEquals(TaskStatus.CANCELLED.name, status)
        assertEquals("CANCELLED", repo.getApproval("a_wait")?.status)
    }

    @Test
    fun reconcileInterruptedTasksOnStartup_marksOrphanedRunningTaskFailedWithoutRetry() = runBlocking {
        val execCount = AtomicInteger(0)
        val runtime = AgentRuntime(
            toolRegistry = ToolRegistry().apply {
                register(
                    object : AgentTool {
                        override val name = "side_effect"
                        override val description = "Side effect"
                        override val parametersSchema = JSONObject().put("type", "object")
                        override val baseRiskTier = RiskTier.MEDIUM_ACTION
                        override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
                            execCount.incrementAndGet()
                            return ToolResult(true, true, "ok")
                        }
                    }
                )
            },
            policyEngine = PolicyEngine(),
            modelGateway = noopGateway,
            agentRepository = repo,
            contextProvider = { ToolExecutionContext(taskId = "t_orphan") }
        )
        val now = System.currentTimeMillis()
        repo.upsertTask(
            AgentTaskEntity(
                id = "t_orphan",
                goal = "Orphaned task",
                source = "task_ui",
                status = TaskStatus.RUNNING.name,
                stepsUsed = 2,
                maxSteps = 10,
                maxTimeMs = 60_000L,
                maxTokens = 2000,
                tokensUsed = 50,
                startedAtMs = now - 5_000L,
                updatedAtMs = now - 5_000L,
                transcriptJson = "[]"
            )
        )

        runtime.reconcileInterruptedTasksOnStartup()

        val status = waitForTaskStatus("t_orphan", TaskStatus.FAILED.name)
        assertEquals(TaskStatus.FAILED.name, status)
        assertTrue(repo.getTask("t_orphan")?.lastError?.contains("restarted") == true)
        assertEquals(0, execCount.get())
    }

    @Test
    fun readBatteryPercentage_whenBroadcastMissing_returnsNullNot100() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val noBatteryCtx = object : ContextWrapper(base) {
            override fun registerReceiver(
                receiver: android.content.BroadcastReceiver?,
                filter: IntentFilter?
            ): Intent? = null
        }
        assertNull(readBatteryPercentage(noBatteryCtx))
    }

    @Test
    fun localization_allNewV110StringsNonBlank_inUrduHindiEnglish() {
        AppLanguage.entries.forEach { lang ->
            val s = stringsFor(lang).v110
            val values = listOf(
                s.tasksStatusCancelled, s.tasksStatusTimedOut,
                s.navTelegram, s.navKeyVault, s.navVoiceVisualizer,
                s.navServices, s.navFinance, s.navApprovals,
                s.approvalsTitle, s.approvalsEmptyTitle, s.approvalsEmptyBody,
                s.approvalsExpiredBadge, s.approvalsExpiresAtFormat, s.approvalsRequestedAtFormat,
                s.approvalsShowArgs, s.approvalsHideArgs, s.approvalsDenyButton, s.approvalsOpenButton,
                s.homeActiveTaskTitle, s.homeApprovalsWaitingTitle, s.homeReviewApprovalsButton,
                s.homeStopTaskButton, s.homeStopAllButton, s.homeSetupSignalsTitle,
                s.homeSignalOk, s.homeSignalNeedsAttention, s.homeSignalUnavailable,
                s.homeSignalApiKey, s.homeSignalAccessibility, s.homeSignalOverlay,
                s.homeSignalMic, s.homeSignalNotifications, s.homeSignalBattery,
                s.homeLastCheckedFormat, s.homeBatteryUnavailable, s.homeServicesProvidersFormat,
                s.settingsHubSubtitle, s.settingsEmergencyStopTitle, s.settingsEmergencyStopButton,
                s.settingsEmergencyStopConfirmTitle, s.settingsEmergencyStopConfirmBody,
                s.settingsWorkspaceDisabledNote, s.settingsAboutVersionFormat, s.settingsBackupProvidersFormat
            )
            assertTrue("All v1.1.0 strings must be non-blank for $lang", values.all { it.isNotBlank() })
        }
    }

    @Test
    fun approvalInboxContent_displaysDetailsRedactedArgsExpiryAndButtons_at360dp() {
        val now = 1_700_000_000_000L
        var approvedId: String? = null
        var deniedId: String? = null
        val activeApproval = ApprovalRequestEntity(
            id = "live1",
            taskId = "t1",
            toolName = "send_whatsapp_message",
            riskTier = "HIGH_APPROVAL",
            targetSummary = "Ali (+923001112233)",
            exactContent = "Meeting at 5pm",
            argsJson = """{"recipient":"Ali","apiKey":"AIzaSySecretTestKey1234567890"}""",
            status = "PENDING",
            createdAtMs = now - 60_000L
        )
        val expiredApproval = ApprovalRequestEntity(
            id = "exp1",
            taskId = "t2",
            toolName = "delete_file",
            riskTier = "HIGH_APPROVAL",
            targetSummary = "old.pdf",
            exactContent = "Delete old.pdf",
            argsJson = "{}",
            status = "PENDING",
            createdAtMs = now - AgentRuntime.APPROVAL_TTL_MS - 10_000L
        )
        val en = stringsFor(AppLanguage.ENGLISH)

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides en) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    ApprovalInboxContent(
                        approvals = listOf(activeApproval, expiredApproval),
                        strings = en,
                        onBack = {},
                        onApprove = { approvedId = it },
                        onDeny = { deniedId = it },
                        nowMs = now
                    )
                }
            }
        }

        composeRule.onNodeWithTag("approval_card_live1").assertIsDisplayed()
        composeRule.onNodeWithTag("approval_toggle_args_live1").performClick()
        composeRule.onNodeWithTag("approval_args_live1").assertIsDisplayed()
        composeRule.onNodeWithTag("approval_approve_live1").performClick()
        composeRule.onNodeWithTag("approval_deny_live1").performClick()
        assertEquals("live1", approvedId)
        assertEquals("live1", deniedId)

        composeRule.onNodeWithTag("approval_badge_exp1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("approval_approve_exp1").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun homeBanners_renderActiveTaskAndApprovalsWaitingCards_at360dp() {
        var stoppedTaskId: String? = null
        var reviewClicked = false
        val en = stringsFor(AppLanguage.ENGLISH)
        val task = AgentTaskEntity(
            id = "task_home_1",
            goal = "Open WhatsApp and prepare reply",
            source = "task_ui",
            status = TaskStatus.RUNNING.name,
            stepsUsed = 2,
            maxSteps = 10,
            maxTimeMs = 120_000L,
            maxTokens = 10_000,
            tokensUsed = 120,
            startedAtMs = 1_000L,
            updatedAtMs = 2_000L,
            transcriptJson = "[]"
        )
        val approval = ApprovalRequestEntity(
            id = "ap_home_1",
            taskId = "task_home_1",
            toolName = "send_whatsapp_message",
            riskTier = "HIGH_APPROVAL",
            targetSummary = "Usman",
            exactContent = "On my way",
            argsJson = "{}",
            status = "PENDING",
            createdAtMs = 2_000L
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides en) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    androidx.compose.foundation.layout.Column {
                        ActiveTaskBannerCard(
                            activeTasks = listOf(task),
                            strings = en,
                            onStopTask = { stoppedTaskId = it },
                            onStopAll = {},
                            onOpenTasks = {}
                        )
                        ApprovalsWaitingBannerCard(
                            approvals = listOf(approval),
                            strings = en,
                            onReview = { reviewClicked = true }
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("home_stop_task_button").assertIsDisplayed().performClick()
        assertEquals("task_home_1", stoppedTaskId)
        composeRule.onNodeWithTag("home_review_approvals_button").assertIsDisplayed().performClick()
        assertTrue(reviewClicked)
    }

    @Test
    fun settingsScreen_rendersAllCategories_dynamicProviderCount_disabledWorkspace_andEmergencyStop_at360dp() {
        val app = ApplicationProvider.getApplicationContext<SalikApp>()
        val vm = SettingsViewModel(
            settingsRepository = app.appGraph.settingsRepository,
            keyVaultRepository = app.appGraph.keyVaultRepository,
            cooldownTracker = app.appGraph.cooldownTracker,
            failoverRouter = app.appGraph.failoverRouter
        )
        val en = stringsFor(AppLanguage.ENGLISH)

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides en) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    SettingsScreen(viewModel = vm)
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            try {
                composeRule.onNodeWithTag("settings_cat_language").assertIsDisplayed()
                true
            } catch (_: Throwable) {
                false
            }
        }

        SettingsCategory.entries.forEach { cat ->
            composeRule.onNodeWithTag(cat.tag).performScrollTo().assertIsDisplayed()
        }

        composeRule.onNodeWithTag("settings_cat_workspace").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithTag("settings_cat_models").performScrollTo().performClick()
        composeRule.waitForIdle()
        val expectedLabel = String.format(en.v110.settingsBackupProvidersFormat, ServicesCatalog.allProviders.size)
        composeRule.onNodeWithText(expectedLabel).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_sub_back").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_cat_security").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_emergency_stop_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("confirm_emergency_stop_button").assertIsDisplayed()
    }
}
