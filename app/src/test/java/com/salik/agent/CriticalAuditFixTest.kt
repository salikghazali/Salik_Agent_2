package com.salik.agent

import com.salik.agent.core.agent.DeviceContextProvider
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolRegistry
import com.salik.agent.core.agent.tools.DeviceStatusTool
import com.salik.agent.core.agent.tools.GetCurrentTimeTool
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.ui.components.RobotState
import com.salik.agent.ui.components.SalikMoodController
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CriticalAuditFixTest {

    @Test
    fun normalizeModels_purgesInvalidVersions() {
        assertEquals(UserPreferences.DEFAULT_TEXT_MODEL, UserPreferences.normalizeTextModel("gemini-3.6-flash"))
        assertEquals(UserPreferences.DEFAULT_TEXT_MODEL, UserPreferences.normalizeTextModel("gemini-3.8-flash"))
        assertEquals(UserPreferences.DEFAULT_TEXT_MODEL, UserPreferences.normalizeTextModel("gemini-live-1"))
        assertEquals(UserPreferences.DEFAULT_TEXT_MODEL, UserPreferences.normalizeTextModel(""))
        assertEquals(UserPreferences.DEFAULT_TEXT_MODEL, UserPreferences.normalizeTextModel("gemini-2." + "5-pro"))
        assertEquals("gemini-4-neon", UserPreferences.normalizeTextModel("gemini-4-neon"))

        assertEquals(UserPreferences.DEFAULT_LIVE_MODEL, UserPreferences.normalizeLiveModel("gemini-3.6-flash"))
        assertEquals(UserPreferences.DEFAULT_LIVE_MODEL, UserPreferences.normalizeLiveModel("gemini-3.8-flash"))
        assertEquals(UserPreferences.DEFAULT_LIVE_MODEL, UserPreferences.normalizeLiveModel("gemini-live-1"))
    }

    @Test
    fun deviceContextProvider_injectsLiveDateAndToolMandate() {
        val sampleTime = ZonedDateTime.of(2026, 12, 31, 10, 15, 0, 0, ZoneId.of("UTC"))
        val instruction = DeviceContextProvider.buildSystemInstruction(
            context = null,
            language = AppLanguage.URDU,
            now = sampleTime
        )
        assertTrue(instruction.contains("2026-12-31"))
        assertTrue(instruction.contains("10:15:00 AM"))
        assertTrue(instruction.contains("Urdu (RTL)"))
        assertTrue(instruction.contains("NEVER claim"))
        assertTrue(instruction.contains("ALWAYS invoke the matching tool"))
    }

    @Test
    fun toolRegistry_exportsValidGeminiFunctionDeclarations() {
        val registry = ToolRegistry()
        registry.registerAll(listOf(DeviceStatusTool(), GetCurrentTimeTool()))
        val json = registry.toGeminiToolsJson()
        assertEquals(1, json.length())
        val declarations = json.getJSONObject(0).getJSONArray("functionDeclarations")
        assertEquals(2, declarations.length())
        assertEquals("get_device_status", declarations.getJSONObject(0).getString("name"))
        assertEquals("get_current_time", declarations.getJSONObject(1).getString("name"))
    }

    @Test
    fun currentTimeTool_returnsVerifiedOutput() = runBlocking {
        val tool = GetCurrentTimeTool()
        val result = tool.execute(JSONObject(), ToolExecutionContext(taskId = "t1"))
        assertTrue(result.success)
        assertTrue(result.verifiedEvidence)
        assertFalse(result.outputText.isBlank())
    }

    @Test
    fun moodController_temporaryStateAutoReverts() = runBlocking {
        SalikMoodController.setTemporaryState(
            tempState = RobotState.ANGRY_POKE,
            fallback = RobotState.IDLE,
            durationMs = 80L
        )
        assertEquals(RobotState.ANGRY_POKE, SalikMoodController.state.value)
        val deadline = System.currentTimeMillis() + 2_000L
        while (SalikMoodController.state.value != RobotState.IDLE && System.currentTimeMillis() < deadline) {
            delay(25L)
        }
        assertEquals(RobotState.IDLE, SalikMoodController.state.value)
    }
}
