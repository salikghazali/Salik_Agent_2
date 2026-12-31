package com.salik.agent

import android.content.Context
import android.graphics.Rect
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.core.agent.AgentFunctionCall
import com.salik.agent.core.agent.AgentModelGateway
import com.salik.agent.core.agent.AgentModelTurnResponse
import com.salik.agent.core.agent.AgentRunLimits
import com.salik.agent.core.agent.AgentRuntime
import com.salik.agent.core.agent.AgentTool
import com.salik.agent.core.agent.AutonomousPhoneTaskRunner
import com.salik.agent.core.agent.PhoneAutomationDriver
import com.salik.agent.core.agent.PolicyEngine
import com.salik.agent.core.agent.RiskTier
import com.salik.agent.core.agent.StepStatus
import com.salik.agent.core.agent.TaskStatus
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolRegistry
import com.salik.agent.core.agent.ToolResult
import com.salik.agent.core.network.PrivateNetworkBlocker
import com.salik.agent.data.local.db.AgentRepository
import com.salik.agent.data.local.db.SalikDatabase
import com.salik.agent.service.ScreenElement
import com.salik.agent.service.ScreenSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase2StabilizationTest {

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

    private fun element(
        id: Int,
        label: String,
        clickable: Boolean = false,
        editable: Boolean = false,
        focused: Boolean = false
    ) = ScreenElement(
        id = id,
        className = if (editable) "android.widget.EditText" else "android.widget.TextView",
        viewId = "",
        text = label,
        contentDesc = "",
        bounds = Rect(0, 0, 100, 50),
        clickable = clickable,
        editable = editable,
        scrollable = false,
        password = false,
        focused = focused
    )

    private fun snap(pkg: String, elements: List<ScreenElement>) = ScreenSnapshot(
        packageName = pkg,
        combinedText = elements.joinToString(" ") { it.label },
        elements = elements,
        hasPasswordField = false,
        hash = "${pkg}_${elements.joinToString("|") { it.label }}",
        capturedAtMs = System.currentTimeMillis()
    )

    private suspend fun waitForStatus(taskId: String, targets: Set<String>, timeoutMs: Long = 3_000L): String {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val status = repo.getTask(taskId)?.status
            if (status != null && status in targets) return status
            delay(30L)
        }
        return repo.getTask(taskId)?.status ?: "MISSING"
    }

    // ------------------------------------------------------------------
    // 1. WhatsApp safety: no blind typing & post-approval revalidation
    // ------------------------------------------------------------------
    @Test
    fun whatsApp_missingSearchControl_abortsWithoutTypingIntoComposer() = runTest {
        val onlyComposerSnap = snap(
            AutonomousPhoneTaskRunner.WHATSAPP_PKG,
            listOf(element(1, "Type a message", editable = true, focused = true))
        )
        var typeCalls = 0
        val driver = object : PhoneAutomationDriver {
            override fun isAccessibilityReady() = true
            override fun isAppInstalled(packageName: String) = true
            override suspend fun launchApp(packageName: String) = true
            override suspend fun readSnapshot() = onlyComposerSnap
            override suspend fun tapElement(element: ScreenElement) = true
            override suspend fun typeText(element: ScreenElement?, text: String): Boolean {
                typeCalls++
                return true
            }
            override suspend fun pressBack() = true
            override suspend fun waitMs(durationMs: Long) = Unit
        }
        val res = AutonomousPhoneTaskRunner(driver).executeWhatsAppWorkflow("Papa", "Salam", approvedForSend = false)
        assertEquals(StepStatus.FAILED, res.finalStatus)
        assertEquals(0, typeCalls)
    }

    @Test
    fun whatsApp_rejectedSearchTap_abortsWithoutTyping() = runTest {
        val homeSnap = snap(
            AutonomousPhoneTaskRunner.WHATSAPP_PKG,
            listOf(element(1, "Search", clickable = true))
        )
        var typeCalls = 0
        val driver = object : PhoneAutomationDriver {
            override fun isAccessibilityReady() = true
            override fun isAppInstalled(packageName: String) = true
            override suspend fun launchApp(packageName: String) = true
            override suspend fun readSnapshot() = homeSnap
            override suspend fun tapElement(element: ScreenElement) = false
            override suspend fun typeText(element: ScreenElement?, text: String): Boolean {
                typeCalls++
                return true
            }
            override suspend fun pressBack() = true
            override suspend fun waitMs(durationMs: Long) = Unit
        }
        val res = AutonomousPhoneTaskRunner(driver).executeWhatsAppWorkflow("Papa", "Salam", approvedForSend = false)
        assertEquals(StepStatus.FAILED, res.finalStatus)
        assertEquals(0, typeCalls)
    }

    @Test
    fun whatsApp_revalidateBeforeSend_blocksWhenAppOrDraftChanged() = runTest {
        var sendTaps = 0
        val changedAppSnap = snap("com.android.chrome", listOf(element(1, "Send", clickable = true)))
        val wrongAppDriver = object : PhoneAutomationDriver {
            override fun isAccessibilityReady() = true
            override fun isAppInstalled(packageName: String) = true
            override suspend fun launchApp(packageName: String) = true
            override suspend fun readSnapshot() = changedAppSnap
            override suspend fun tapElement(element: ScreenElement): Boolean {
                if (element.label.contains("Send")) sendTaps++
                return true
            }
            override suspend fun typeText(element: ScreenElement?, text: String) = true
            override suspend fun pressBack() = true
            override suspend fun waitMs(durationMs: Long) = Unit
        }
        val blockedApp = AutonomousPhoneTaskRunner(wrongAppDriver).revalidateAndSendStagedWhatsApp("Papa", "Salam")
        assertEquals(StepStatus.BLOCKED, blockedApp.finalStatus)
        assertEquals(0, sendTaps)

        val changedDraftSnap = snap(
            AutonomousPhoneTaskRunner.WHATSAPP_PKG,
            listOf(
                element(1, "Papa"),
                element(2, "Different draft text", editable = true),
                element(3, "Send", clickable = true)
            )
        )
        val wrongDraftDriver = object : PhoneAutomationDriver {
            override fun isAccessibilityReady() = true
            override fun isAppInstalled(packageName: String) = true
            override suspend fun launchApp(packageName: String) = true
            override suspend fun readSnapshot() = changedDraftSnap
            override suspend fun tapElement(element: ScreenElement): Boolean {
                if (element.label.contains("Send")) sendTaps++
                return true
            }
            override suspend fun typeText(element: ScreenElement?, text: String) = true
            override suspend fun pressBack() = true
            override suspend fun waitMs(durationMs: Long) = Unit
        }
        val blockedDraft = AutonomousPhoneTaskRunner(wrongDraftDriver).revalidateAndSendStagedWhatsApp("Papa", "Salam")
        assertEquals(StepStatus.BLOCKED, blockedDraft.finalStatus)
        assertEquals(0, sendTaps)
    }

    // ------------------------------------------------------------------
    // 2. AgentRuntime: atomic approval, corrupt args, timeout, CANCELLED
    // ------------------------------------------------------------------
    @Test
    fun agentRuntime_doubleApprovalRace_executesToolExactlyOnce() = runBlocking {
        val executions = AtomicInteger(0)
        val registry = ToolRegistry().apply {
            register(object : AgentTool {
                override val name = "send_sms"
                override val description = "Send SMS"
                override val baseRiskTier = RiskTier.HIGH_APPROVAL
                override val parametersSchema = JSONObject().put("type", "OBJECT")
                override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
                    delay(80L)
                    executions.incrementAndGet()
                    return ToolResult(true, true, "sent")
                }
            })
        }
        var turnNum = 0
        val gateway = object : AgentModelGateway {
            override suspend fun generateWithTools(
                systemInstruction: String,
                transcript: JSONArray,
                toolsJson: JSONArray
            ): Result<AgentModelTurnResponse> {
                turnNum++
                return if (turnNum == 1) {
                    Result.success(
                        AgentModelTurnResponse("", listOf(AgentFunctionCall("send_sms", JSONObject().put("to", "Ali"))), 20)
                    )
                } else {
                    Result.success(AgentModelTurnResponse("Done", emptyList(), 10))
                }
            }
        }
        val runtime = AgentRuntime(registry, PolicyEngine(), gateway, repo, { ToolExecutionContext("") })
        val taskId = runtime.startTask("SMS Ali")
        assertEquals(TaskStatus.WAITING_APPROVAL.name, waitForStatus(taskId, setOf(TaskStatus.WAITING_APPROVAL.name)))

        val approvalId = repo.pendingApprovalsFlow.first().single().id
        runtime.resolveApproval(approvalId, approved = true)
        runtime.resolveApproval(approvalId, approved = true)

        waitForStatus(taskId, setOf(TaskStatus.VERIFIED.name, TaskStatus.DONE_UNVERIFIED.name, TaskStatus.FAILED.name))
        delay(120L)
        assertEquals(1, executions.get())
    }

    @Test
    fun agentRuntime_malformedApprovalArgs_failsWithoutExecutingTool() = runBlocking {
        val executions = AtomicInteger(0)
        val registry = ToolRegistry().apply {
            register(object : AgentTool {
                override val name = "send_sms"
                override val description = "Send SMS"
                override val baseRiskTier = RiskTier.HIGH_APPROVAL
                override val parametersSchema = JSONObject().put("type", "OBJECT")
                override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
                    executions.incrementAndGet()
                    return ToolResult(true, true, "sent")
                }
            })
        }
        val gateway = object : AgentModelGateway {
            override suspend fun generateWithTools(
                systemInstruction: String,
                transcript: JSONArray,
                toolsJson: JSONArray
            ) = Result.success(AgentModelTurnResponse("", emptyList(), 5))
        }
        val runtime = AgentRuntime(registry, PolicyEngine(), gateway, repo, { ToolExecutionContext("") })
        val taskId = runtime.startTask("Corrupt approval test")
        waitForStatus(taskId, setOf(TaskStatus.DONE_UNVERIFIED.name))

        val corrupt = repo.createApprovalRequest(
            taskId = taskId,
            toolName = "send_sms",
            riskTier = RiskTier.HIGH_APPROVAL,
            targetSummary = "Ali",
            exactContent = "hi",
            argsJson = "{not-valid-json"
        )
        runtime.resolveApproval(corrupt.id, approved = true)
        assertEquals(TaskStatus.FAILED.name, waitForStatus(taskId, setOf(TaskStatus.FAILED.name)))
        assertEquals(0, executions.get())
        assertTrue(repo.auditLogsFlow.first().any { it.decision == "CORRUPT_ARGS" })
    }

    @Test
    fun agentRuntime_stalledModelEnforcesHardTimeoutAndCancelPersistsCancelled() = runBlocking {
        val hangingGateway = object : AgentModelGateway {
            override suspend fun generateWithTools(
                systemInstruction: String,
                transcript: JSONArray,
                toolsJson: JSONArray
            ): Result<AgentModelTurnResponse> {
                delay(10_000L)
                return Result.success(AgentModelTurnResponse("too late", emptyList(), 1))
            }
        }
        val runtime = AgentRuntime(ToolRegistry(), PolicyEngine(), hangingGateway, repo, { ToolExecutionContext("") })

        val timeoutTaskId = runtime.startTask("Timeout test", limits = AgentRunLimits(maxTimeMs = 180L))
        assertEquals(TaskStatus.FAILED.name, waitForStatus(timeoutTaskId, setOf(TaskStatus.FAILED.name), timeoutMs = 2_000L))
        assertTrue(repo.getTask(timeoutTaskId)?.lastError.orEmpty().contains("max time limit", ignoreCase = true))

        val cancelTaskId = runtime.startTask("Cancel test", limits = AgentRunLimits(maxTimeMs = 15_000L))
        delay(80L)
        runtime.cancelAllJobs()
        assertEquals(TaskStatus.CANCELLED.name, waitForStatus(cancelTaskId, setOf(TaskStatus.CANCELLED.name), timeoutMs = 2_000L))
    }

    // ------------------------------------------------------------------
    // 3. SSRF pinned DNS + userinfo block
    // ------------------------------------------------------------------
    @Test
    fun privateNetworkBlocker_blocksUserinfoAndDnsRebinding() {
        assertTrue(PrivateNetworkBlocker.validatePublicHttpUrl("https://user:pass@example.com/").isFailure)

        val publicIp = InetAddress.getByAddress(byteArrayOf(93.toByte(), 184.toByte(), 216.toByte(), 34.toByte()))
        val privateIp = InetAddress.getByAddress(byteArrayOf(169.toByte(), 254.toByte(), 169.toByte(), 254.toByte()))

        val mixedDns = PrivateNetworkBlocker.safeDns { arrayOf(publicIp, privateIp) }
        assertThrows(UnknownHostException::class.java) { mixedDns.lookup("rebind.example.com") }

        var calls = 0
        val rebindDns = PrivateNetworkBlocker.safeDns {
            calls++
            if (calls == 1) arrayOf(publicIp) else arrayOf(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
        }
        assertEquals(listOf(publicIp), rebindDns.lookup("dynamic.example.com"))
        assertThrows(UnknownHostException::class.java) { rebindDns.lookup("dynamic.example.com") }
    }

    // ------------------------------------------------------------------
    // 4. ToolRegistry duplicate protection
    // ------------------------------------------------------------------
    @Test
    fun toolRegistry_rejectsDuplicateRegistration() {
        val registry = ToolRegistry()
        val tool = object : AgentTool {
            override val name = "dup_tool"
            override val description = "Test"
            override val baseRiskTier = RiskTier.LOW_READ
            override val parametersSchema = JSONObject().put("type", "OBJECT")
            override suspend fun execute(args: JSONObject, context: ToolExecutionContext) =
                ToolResult(true, true, "ok")
        }
        registry.register(tool)
        assertThrows(IllegalArgumentException::class.java) { registry.register(tool) }
    }
}
