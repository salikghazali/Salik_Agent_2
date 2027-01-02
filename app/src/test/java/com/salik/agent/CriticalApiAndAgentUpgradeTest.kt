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
import com.salik.agent.core.agent.AutonomousStepLog
import com.salik.agent.core.agent.GeminiAgentModelGateway
import com.salik.agent.core.agent.ParsedPhoneIntent
import com.salik.agent.core.agent.PhoneAutomationDriver
import com.salik.agent.core.agent.PhoneIntentParser
import com.salik.agent.core.agent.PolicyDecision
import com.salik.agent.core.agent.PolicyEngine
import com.salik.agent.core.agent.RiskTier
import com.salik.agent.core.agent.StepStatus
import com.salik.agent.core.agent.TaskStatus
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolRegistry
import com.salik.agent.core.agent.ToolResult
import com.salik.agent.core.agent.tools.OpenDeeplinkTool
import com.salik.agent.core.agent.tools.SafeUrlValidator
import com.salik.agent.core.agent.tools.TapNodeTool
import com.salik.agent.core.agent.tools.TypeTextTool
import com.salik.agent.core.agent.tools.ZipInspector
import com.salik.agent.data.local.db.AgentRepository
import com.salik.agent.data.local.db.SalikDatabase
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.service.ScreenElement
import com.salik.agent.service.ScreenSnapshot
import com.salik.agent.service.live.GeminiLiveClient
import com.salik.agent.service.live.LiveMessageParser
import com.salik.agent.service.live.LiveServerEvent
import com.salik.agent.service.live.LiveSetupBuilder
import com.salik.agent.service.live.LiveVoiceService
import com.salik.agent.service.live.ScreenVisionCapture
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CriticalApiAndAgentUpgradeTest {

    private lateinit var ctx: Context
    private lateinit var db: SalikDatabase
    private lateinit var repo: AgentRepository

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(ctx, SalikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = AgentRepository(db.agentDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `gemini sanitizer rewrites legacy function and tool roles to user`() {
        val transcript = JSONArray()
            .put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", "Open WhatsApp"))))
            .put(JSONObject().put("role", "model").put("parts", JSONArray().put(JSONObject().put("functionCall", JSONObject().put("name", "open_app")))))
            .put(JSONObject().put("role", "function").put("parts", JSONArray().put(JSONObject().put("functionResponse", JSONObject().put("name", "open_app")))))
            .put(JSONObject().put("role", "tool").put("parts", JSONArray().put(JSONObject().put("text", "ok"))))

        val payloadJson = GeminiAgentModelGateway.buildGeminiToolRequestJson(
            systemInstruction = "Be autonomous",
            transcript = transcript,
            toolsJson = JSONArray()
        )
        assertFalse("Payload must never contain role:function", payloadJson.contains("\"role\":\"function\""))
        assertFalse("Payload must never contain role:tool", payloadJson.contains("\"role\":\"tool\""))

        val contents = JSONObject(payloadJson).getJSONArray("contents")
        assertEquals("user", contents.getJSONObject(0).getString("role"))
        assertEquals("model", contents.getJSONObject(1).getString("role"))
        assertEquals("user", contents.getJSONObject(2).getString("role"))
        assertEquals("user", contents.getJSONObject(3).getString("role"))
    }

    @Test
    fun `agent runtime runs 4 sequential tool steps using strictly user role for functionResponse`() = runBlocking {
        val observedRoles = mutableListOf<String>()
        var round = 0
        val registry = ToolRegistry().apply {
            register(object : AgentTool {
                override val name = "step_tool"
                override val description = "Dummy verified step tool"
                override val baseRiskTier = RiskTier.LOW_READ
                override val parametersSchema = JSONObject().put("type", "OBJECT")
                override suspend fun execute(args: JSONObject, context: ToolExecutionContext) =
                    ToolResult(true, true, "ok step ${args.optInt("n")}", "step_${args.optInt("n")}")
            })
        }
        val gateway = object : AgentModelGateway {
            override suspend fun generateWithTools(
                systemInstruction: String,
                transcript: JSONArray,
                toolsJson: JSONArray
            ): Result<AgentModelTurnResponse> {
                val serialized = GeminiAgentModelGateway.buildGeminiToolRequestJson(systemInstruction, transcript, toolsJson)
                assertFalse(serialized.contains("\"role\":\"function\""))
                for (i in 0 until transcript.length()) {
                    val item = transcript.getJSONObject(i)
                    val role = item.getString("role")
                    assertTrue("Invalid role: $role", role == "user" || role == "model")
                    if (item.getJSONArray("parts").optJSONObject(0)?.has("functionResponse") == true) {
                        observedRoles.add(role)
                    }
                }
                round++
                return if (round <= 4) {
                    Result.success(
                        AgentModelTurnResponse(
                            text = "Running step $round",
                            functionCalls = listOf(AgentFunctionCall("step_tool", JSONObject().put("n", round))),
                            totalTokensUsed = 30
                        )
                    )
                } else {
                    Result.success(AgentModelTurnResponse("All 4 steps completed.", emptyList(), 20))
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
        val taskId = runtime.startTask("Run 4 steps", limits = AgentRunLimits())
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            val st = repo.getTask(taskId)?.status
            if (st == TaskStatus.VERIFIED.name || st == TaskStatus.FAILED.name) break
            delay(40L)
        }
        val task = repo.getTask(taskId)
        assertEquals(TaskStatus.VERIFIED.name, task?.status)
        assertTrue("Expected >= 4 functionResponse turns with role=user", observedRoles.size >= 4)
        assertTrue(observedRoles.all { it == "user" })
        assertEquals(15, AgentRunLimits().maxSteps)
    }

    @Test
    fun `live model normalization rejects invalid preview ids and enforces valid live endpoints`() {
        val deadTranslate = "gemini-3.5-" + "live-translate-preview"
        val deadNativeAudio = "gemini-2.5-" + "flash-native-audio-preview-12-2025"
        assertEquals("gemini-live-1", UserPreferences.normalizeLiveModel(deadTranslate))
        assertEquals("gemini-live-1", UserPreferences.normalizeLiveModel("models/$deadTranslate"))
        assertEquals("gemini-live-1", UserPreferences.normalizeLiveModel(deadNativeAudio))
        assertEquals("gemini-live-1", UserPreferences.normalizeLiveModel("gemini-3.5-flash-lite"))
        assertEquals("gemini-4-live", UserPreferences.normalizeLiveModel("gemini-4-live"))

        val wsUrl = LiveSetupBuilder.buildWsUrl("test-key-123")
        assertEquals("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent", wsUrl)
        assertFalse(wsUrl.contains("key="))
        assertEquals("test-key-123", LiveSetupBuilder.buildHandshakeHeaders("test-key-123")["x-goog-api-key"])

        val setup = LiveSetupBuilder.buildSetupFrame(
            modelId = "gemini-live-1",
            systemInstruction = "Hello",
            resumptionHandle = null,
            voiceName = "Aoede"
        ).getJSONObject("setup")
        assertEquals("models/gemini-live-1", setup.getString("model"))
        assertEquals(
            "Aoede",
            setup.getJSONObject("generationConfig")
                .getJSONObject("speechConfig")
                .getJSONObject("voiceConfig")
                .getJSONObject("prebuiltVoiceConfig")
                .getString("voiceName")
        )

        val audioFrame = LiveSetupBuilder.buildRealtimeAudioFrame("AAAA")
        assertEquals("audio/pcm;rate=16000", audioFrame.getJSONObject("realtimeInput").getJSONObject("audio").getString("mimeType"))

        val videoFrame = LiveSetupBuilder.buildRealtimeVideoFrame("BBBB")
        assertEquals("image/jpeg", videoFrame.getJSONObject("realtimeInput").getJSONObject("video").getString("mimeType"))

        val toolFrame = LiveSetupBuilder.buildToolResponseFrame("call_1", "get_screen_ui_tree", JSONObject().put("ok", true))
        assertEquals("call_1", toolFrame.getJSONObject("toolResponse").getJSONArray("functionResponses").getJSONObject(0).getString("id"))

        val parsedEvents = LiveMessageParser.parse("""{"setupComplete":{}}""")
        assertTrue(parsedEvents.contains(LiveServerEvent.SetupComplete))

        assertEquals(3, GeminiLiveClient.MAX_RECONNECT_ATTEMPTS)
        assertTrue(GeminiLiveClient.isFatalCloseCode(1008))
        assertTrue(GeminiLiveClient.isFatalCloseCode(404))
        assertFalse(GeminiLiveClient.isFatalCloseCode(1006))
        assertEquals("gemini-4-live", GeminiLiveClient.selectLiveModelForAttempt("gemini-live-1", 1))
        assertEquals("gemini-live-1", GeminiLiveClient.selectLiveModelForAttempt("gemini-live-1", 0))
    }

    @Test
    fun `zip inspector extracts safe text entries and rejects zip slip paths`() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("notes/hello.txt"))
            zos.write("Hello from Salik ZIP!".toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("../evil/pwn.txt"))
            zos.write("malicious".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        val result = ZipInspector.inspect(ByteArrayInputStream(baos.toByteArray()))
        assertEquals(1, result.entryCount)
        assertEquals("notes/hello.txt", result.entries.first().safeName)
        assertTrue(result.extractedCombinedText.contains("Hello from Salik ZIP!"))
        assertFalse(result.extractedCombinedText.contains("malicious"))
        assertFalse(ZipInspector.isSafeZipEntryName("../secret.txt"))
        assertFalse(ZipInspector.isSafeZipEntryName("/etc/passwd"))
        assertTrue(ZipInspector.isSafeZipEntryName("docs/report.md"))
    }

    @Test
    fun `youtube search and play workflow runs multi-step and reaches VERIFIED`() = runBlocking {
        val parsed = PhoneIntentParser.parse("youtube pe Surah Rahman play karo")
        assertTrue("Expected PlayYouTubeVideo intent, got $parsed", parsed is ParsedPhoneIntent.PlayYouTubeVideo)

        var openedUrl = ""
        var tappedLabel = ""
        val progress = mutableListOf<AutonomousStepLog>()

        val driver = object : PhoneAutomationDriver {
            override fun isAccessibilityReady() = true
            override fun isAppInstalled(packageName: String) = true
            override suspend fun launchApp(packageName: String) = true
            override suspend fun openDeeplink(url: String): Boolean {
                openedUrl = url
                return true
            }
            override suspend fun readSnapshot(): ScreenSnapshot = ScreenSnapshot(
                packageName = "com.google.android.youtube",
                elements = listOf(
                    ScreenElement(
                        id = 1,
                        className = "android.widget.Button",
                        viewId = "search_button",
                        text = "Search",
                        contentDesc = "Search",
                        bounds = Rect(0, 0, 50, 50),
                        clickable = true,
                        editable = false,
                        scrollable = false,
                        password = false
                    ),
                    ScreenElement(
                        id = 2,
                        className = "android.widget.TextView",
                        viewId = "video_title",
                        text = "Surah Rahman Full Beautiful Recitation",
                        contentDesc = "",
                        bounds = Rect(0, 100, 400, 260),
                        clickable = true,
                        editable = false,
                        scrollable = false,
                        password = false
                    )
                ),
                hasPasswordField = false,
                combinedText = "Search | Surah Rahman Full Beautiful Recitation",
                hash = "yt_results"
            )
            override suspend fun tapElement(element: ScreenElement): Boolean {
                tappedLabel = element.label
                return true
            }
            override suspend fun typeText(element: ScreenElement?, text: String) = true
            override suspend fun pressBack() = true
            override suspend fun waitMs(durationMs: Long) = Unit
        }

        val runner = AutonomousPhoneTaskRunner(driver)
        assertEquals(15, AutonomousPhoneTaskRunner.DEFAULT_MAX_STEPS)
        val finalState = runner.runGoal("youtube pe Surah Rahman play karo") { progress.add(it) }
        assertTrue(openedUrl.startsWith("https://www.youtube.com/results?search_query="))
        assertEquals(StepStatus.VERIFIED, finalState.finalStatus)
        assertTrue(tappedLabel.contains("Surah Rahman"))
        assertTrue("Expected multi-step progress updates", progress.size >= 3)
    }

    @Test
    fun `policy engine allows benign typing and deeplinks while blocking banking screens`() {
        val policy = PolicyEngine()
        val typeTool = TypeTextTool()
        val tapNodeTool = TapNodeTool()
        val deeplinkTool = OpenDeeplinkTool(ctx)

        // Benign WhatsApp draft containing "send" should not be blocked
        val benignCtx = ToolExecutionContext("t1", activePackageName = "com.whatsapp", activeScreenText = "Chat with Ali", hasPasswordField = false)
        assertTrue(
            policy.evaluate(typeTool, JSONObject().put("text", "I will send the PDF tonight"), benignCtx) is PolicyDecision.Allow
        )
        // Tap on explicit Send button MUST still require approval
        assertTrue(
            policy.evaluate(tapNodeTool, JSONObject().put("label", "Send"), benignCtx) is PolicyDecision.RequireApproval
        )
        // Banking screen MUST block tap_node and open_url_or_deeplink
        val bankCtx = ToolExecutionContext("t2", activePackageName = "com.jazzcash.mobile", activeScreenText = "Account balance", hasPasswordField = false)
        assertTrue(policy.evaluate(tapNodeTool, JSONObject().put("label", "Next"), bankCtx) is PolicyDecision.BlockSensitive)
        assertTrue(policy.evaluate(deeplinkTool, JSONObject().put("url", "https://example.com"), bankCtx) is PolicyDecision.BlockSensitive)

        assertTrue(SafeUrlValidator.isAllowedDeeplink("https://www.youtube.com/results?search_query=test"))
        assertTrue(SafeUrlValidator.isAllowedDeeplink("whatsapp://send?text=hi"))
        assertTrue(SafeUrlValidator.isAllowedDeeplink("vnd.youtube:dQw4w9WgXcQ"))
        assertFalse(SafeUrlValidator.isAllowedDeeplink("javascript:alert(1)"))
        assertFalse(SafeUrlValidator.isAllowedDeeplink("file:///etc/passwd"))
    }

    @Test
    fun `background live voice service and screen vision capture lifecycle constants are safe`() {
        assertEquals("com.salik.agent.live.START_PROJECTION", LiveVoiceService.ACTION_START_PROJECTION)
        assertEquals(1_000L, ScreenVisionCapture.MIN_FRAME_INTERVAL_MS)
        assertEquals(55, ScreenVisionCapture.JPEG_QUALITY)
        val capture = ScreenVisionCapture(ctx)
        assertFalse(capture.isActive)
        capture.stop() // safe idempotent stop
        assertFalse(capture.isActive)
    }
}
