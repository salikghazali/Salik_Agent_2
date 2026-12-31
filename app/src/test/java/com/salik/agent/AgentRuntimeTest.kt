package com.salik.agent

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.core.agent.AgentFunctionCall
import com.salik.agent.core.agent.AgentModelGateway
import com.salik.agent.core.agent.AgentModelTurnResponse
import com.salik.agent.core.agent.AgentRunLimits
import com.salik.agent.core.agent.AgentRuntime
import com.salik.agent.core.agent.AgentTool
import com.salik.agent.core.agent.PolicyEngine
import com.salik.agent.core.agent.RiskTier
import com.salik.agent.core.agent.TaskStatus
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolRegistry
import com.salik.agent.core.agent.ToolResult
import com.salik.agent.data.local.db.AgentRepository
import com.salik.agent.data.local.db.SalikDatabase
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AgentRuntimeTest {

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

    private suspend fun waitForStatus(taskId: String, expected: Set<String>, timeoutMs: Long = 3_000L): String {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val st = repo.getTask(taskId)?.status
            if (st != null && st in expected) return st
            delay(40L)
        }
        return repo.getTask(taskId)?.status ?: "MISSING"
    }

    @Test
    fun `task without verified tool evidence finishes DONE_UNVERIFIED`() = runBlocking {
        val gateway = object : AgentModelGateway {
            override suspend fun generateWithTools(
                systemInstruction: String,
                transcript: JSONArray,
                toolsJson: JSONArray
            ) = Result.success(AgentModelTurnResponse("I think it's done", emptyList(), 50))
        }
        val runtime = AgentRuntime(
            toolRegistry = ToolRegistry(),
            policyEngine = PolicyEngine(),
            modelGateway = gateway,
            agentRepository = repo,
            contextProvider = { ToolExecutionContext("") }
        )
        val taskId = runtime.startTask("Check something")
        val status = waitForStatus(taskId, setOf(TaskStatus.DONE_UNVERIFIED.name, TaskStatus.VERIFIED.name))
        assertEquals(TaskStatus.DONE_UNVERIFIED.name, status)
    }

    @Test
    fun `task with verified tool evidence finishes VERIFIED and records audit`() = runBlocking {
        var callCount = 0
        val registry = ToolRegistry().apply {
            register(object : AgentTool {
                override val name = "read_ok"
                override val description = "Read verified"
                override val baseRiskTier = RiskTier.LOW_READ
                override val parametersSchema = JSONObject().put("type", "OBJECT")
                override suspend fun execute(args: JSONObject, context: ToolExecutionContext) =
                    ToolResult(true, true, "screen_changed", "settings")
            })
        }
        val gateway = object : AgentModelGateway {
            override suspend fun generateWithTools(
                systemInstruction: String,
                transcript: JSONArray,
                toolsJson: JSONArray
            ): Result<AgentModelTurnResponse> {
                callCount++
                return if (callCount == 1) {
                    Result.success(
                        AgentModelTurnResponse("", listOf(AgentFunctionCall("read_ok", JSONObject())), 40)
                    )
                } else {
                    Result.success(AgentModelTurnResponse("Verified!", emptyList(), 25))
                }
            }
        }
        val runtime = AgentRuntime(
            toolRegistry = registry,
            policyEngine = PolicyEngine(),
            modelGateway = gateway,
            agentRepository = repo,
            contextProvider = { ToolExecutionContext("") }
        )
        val taskId = runtime.startTask("Verify settings")
        val status = waitForStatus(taskId, setOf(TaskStatus.VERIFIED.name, TaskStatus.FAILED.name))
        assertEquals(TaskStatus.VERIFIED.name, status)
        val audits = repo.auditLogsFlow.first()
        assertEquals(1, audits.size)
        assertEquals("AUTO_ALLOWED", audits[0].decision)
    }

    @Test
    fun `high risk action pauses for approval and respects reject`() = runBlocking {
        val registry = ToolRegistry().apply {
            register(object : AgentTool {
                override val name = "send_sms"
                override val description = "Send SMS"
                override val baseRiskTier = RiskTier.HIGH_APPROVAL
                override val parametersSchema = JSONObject().put("type", "OBJECT")
                override suspend fun execute(args: JSONObject, context: ToolExecutionContext) =
                    ToolResult(true, true, "sent")
            })
        }
        val gateway = object : AgentModelGateway {
            override suspend fun generateWithTools(
                systemInstruction: String,
                transcript: JSONArray,
                toolsJson: JSONArray
            ) = Result.success(
                AgentModelTurnResponse("", listOf(AgentFunctionCall("send_sms", JSONObject().put("to", "Ali"))), 30)
            )
        }
        val runtime = AgentRuntime(
            toolRegistry = registry,
            policyEngine = PolicyEngine(),
            modelGateway = gateway,
            agentRepository = repo,
            contextProvider = { ToolExecutionContext("") }
        )
        val taskId = runtime.startTask("Send SMS to Ali")
        val paused = waitForStatus(taskId, setOf(TaskStatus.WAITING_APPROVAL.name))
        assertEquals(TaskStatus.WAITING_APPROVAL.name, paused)

        val approvals = repo.pendingApprovalsFlow.first()
        assertEquals(1, approvals.size)
        runtime.resolveApproval(approvals[0].id, approved = false)

        val afterReject = waitForStatus(taskId, setOf(TaskStatus.FAILED.name))
        assertEquals(TaskStatus.FAILED.name, afterReject)
        assertTrue(repo.pendingApprovalsFlow.first().isEmpty())
    }

    @Test
    fun `maxSteps cap stops looping model honestly`() = runBlocking {
        val registry = ToolRegistry().apply {
            register(object : AgentTool {
                override val name = "loop_tool"
                override val description = "Loop"
                override val baseRiskTier = RiskTier.LOW_READ
                override val parametersSchema = JSONObject().put("type", "OBJECT")
                override suspend fun execute(args: JSONObject, context: ToolExecutionContext) =
                    ToolResult(true, false, "unchanged")
            })
        }
        val gateway = object : AgentModelGateway {
            override suspend fun generateWithTools(
                systemInstruction: String,
                transcript: JSONArray,
                toolsJson: JSONArray
            ) = Result.success(
                AgentModelTurnResponse("", listOf(AgentFunctionCall("loop_tool", JSONObject())), 10)
            )
        }
        val runtime = AgentRuntime(
            toolRegistry = registry,
            policyEngine = PolicyEngine(),
            modelGateway = gateway,
            agentRepository = repo,
            contextProvider = { ToolExecutionContext("") }
        )
        val taskId = runtime.startTask("Loop test", limits = AgentRunLimits(maxSteps = 2))
        val status = waitForStatus(taskId, setOf(TaskStatus.DONE_UNVERIFIED.name, TaskStatus.FAILED.name))
        assertEquals(TaskStatus.DONE_UNVERIFIED.name, status)
        assertEquals(2, repo.getTask(taskId)?.stepsUsed)
    }
}
