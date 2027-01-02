package com.salik.agent

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.automation.AgentTool
import com.salik.agent.core.agent.GeminiAgentModelGateway
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.domain.ai.ThoughtSignatureHistoryManager
import com.salik.agent.domain.approval.ApprovalReceiver
import com.salik.agent.domain.approval.ConfirmationManager
import com.salik.agent.domain.engine.CompoundCommandDecomposer
import com.salik.agent.feature.agent.AgentOnboardingCard
import com.salik.agent.feature.agent.agentOnboardingExamples
import com.salik.agent.feature.settings.WorkflowTemplatesCard
import com.salik.agent.feature.settings.workflowTemplatesFor
import com.salik.agent.ui.theme.SalikTheme
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AgentFixesV2Test {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ThoughtSignatureHistoryManager.clear()
        ConfirmationManager.clearAllForTest()
    }

    @After
    fun tearDown() {
        ThoughtSignatureHistoryManager.clear()
        ConfirmationManager.clearAllForTest()
    }

    @Test
    fun thoughtSignature_preservedThroughBuildAndSanitize_bothCamelAndSnakeCase() {
        val rawPartsCamel = JSONArray().put(
            JSONObject()
                .put("functionCall", JSONObject().put("name", "open_app").put("args", JSONObject().put("pkg", "com.whatsapp")))
                .put("thoughtSignature", "sig-camel-123")
        )
        val rawPartsSnake = JSONArray().put(
            JSONObject()
                .put("functionCall", JSONObject().put("name", "search_web").put("args", JSONObject().put("q", "weather")))
                .put("thought_signature", "sig-snake-456")
        )

        val builtCamel = ThoughtSignatureHistoryManager.buildModelParts(rawPartsCamel, "", emptyList())
        val builtSnake = ThoughtSignatureHistoryManager.buildModelParts(rawPartsSnake, "", emptyList())

        val transcript = JSONArray()
            .put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", "hi"))))
            .put(JSONObject().put("role", "model").put("parts", builtCamel))
            .put(JSONObject().put("role", "function").put("parts", JSONArray().put(JSONObject().put("text", "ok"))))
            .put(JSONObject().put("role", "model").put("parts", builtSnake))

        val sanitized = GeminiAgentModelGateway.sanitizeTranscriptForGemini(transcript)
        assertEquals("model", sanitized.getJSONObject(1).getString("role"))
        assertEquals(
            "sig-camel-123",
            sanitized.getJSONObject(1).getJSONArray("parts").getJSONObject(0).getString("thoughtSignature")
        )
        assertEquals("user", sanitized.getJSONObject(2).getString("role"))
        assertEquals(
            "sig-snake-456",
            sanitized.getJSONObject(3).getJSONArray("parts").getJSONObject(0).getString("thought_signature")
        )
    }

    @Test
    fun thoughtSignature_restoresRecordedPartsWhenUnsigned_andNeverSendsBareUnsignedCall() {
        val signedParts = JSONArray().put(
            JSONObject()
                .put("functionCall", JSONObject().put("name", "send_sms").put("args", JSONObject().put("to", "Papa")))
                .put("thoughtSignature", "sig-orig-789")
        )
        ThoughtSignatureHistoryManager.recordModelParts(signedParts)

        val unsignedMatchingTurn = JSONArray().put(
            JSONObject()
                .put("role", "model")
                .put("parts", JSONArray().put(JSONObject().put("functionCall", JSONObject().put("name", "send_sms").put("args", JSONObject()))))
        )
        val restored = ThoughtSignatureHistoryManager.ensureSignatures(unsignedMatchingTurn)
        assertEquals(
            "sig-orig-789",
            restored.getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("thoughtSignature")
        )

        val legacyUnknownTurn = JSONArray().put(
            JSONObject()
                .put("role", "model")
                .put("parts", JSONArray().put(JSONObject().put("functionCall", JSONObject().put("name", "legacy_tool").put("args", JSONObject()))))
        )
        val downgraded = ThoughtSignatureHistoryManager.ensureSignatures(legacyUnknownTurn)
        val part = downgraded.getJSONObject(0).getJSONArray("parts").getJSONObject(0)
        assertNull("Unsigned legacy functionCall must not be sent as-is", part.optJSONObject("functionCall"))
        assertTrue(part.optString("text").contains("legacy_tool"))
    }

    @Test
    fun confirmationManager_approveDenyAndVoiceResolution_runExactlyOnce() {
        var approvedCount = 0
        var deniedCount = 0

        val approveId = ConfirmationManager.requestApproval(
            context = context,
            title = "Send WhatsApp",
            description = "OTP 123456 should be redacted",
            onApproved = { approvedCount++ },
            onDenied = { deniedCount++ }
        )
        assertTrue(ConfirmationManager.hasPending(approveId))

        // Simulate ApprovalReceiver broadcast
        ApprovalReceiver().onReceive(
            context,
            Intent(ConfirmationManager.ACTION_APPROVE).putExtra(ConfirmationManager.EXTRA_ACTION_ID, approveId)
        )
        assertFalse(ConfirmationManager.hasPending(approveId))
        assertEquals(1, approvedCount)
        assertEquals(0, deniedCount)

        // Duplicate approve must be a no-op
        assertFalse(ConfirmationManager.approve(context, approveId))
        assertEquals(1, approvedCount)

        // Voice deny in Urdu
        val denyId = ConfirmationManager.requestApproval(
            context = context,
            title = "Delete file",
            description = "Remove draft.pdf",
            onApproved = { approvedCount++ },
            onDenied = { deniedCount++ }
        )
        val voiceDecision = ConfirmationManager.resolveFromVoice(context, "نہیں")
        assertNotNull(voiceDecision)
        assertFalse(voiceDecision!!)
        assertFalse(ConfirmationManager.hasPending(denyId))
        assertEquals(1, deniedCount)
    }

    @Test
    fun compoundCommandDecomposer_decomposesWhatsAppAndOnlyFlagsMutatingActions() {
        val msgPlan = CompoundCommandDecomposer.decomposeWithPlan(
            "Open WhatsApp, search Papa, send message Salam"
        )
        assertEquals(6, msgPlan.steps.size)
        assertTrue(msgPlan.steps[0] is AgentTool.OpenApp)
        assertTrue(msgPlan.steps[1] is AgentTool.Wait)
        assertTrue(msgPlan.steps[2] is AgentTool.SearchInApp)
        assertTrue(msgPlan.steps[3] is AgentTool.TapText)
        assertTrue(msgPlan.steps[4] is AgentTool.TypeText)
        assertTrue(msgPlan.steps[5] is AgentTool.SendMessage)
        assertEquals(setOf(5), msgPlan.approvalRequiredIndices)

        val urduCallPlan = CompoundCommandDecomposer.decomposeWithPlan("واٹس ایپ پر پاپا کو کال کرو")
        assertEquals(5, urduCallPlan.steps.size)
        assertEquals(setOf(4), urduCallPlan.approvalRequiredIndices)

        assertFalse(CompoundCommandDecomposer.requiresApproval(AgentTool.OpenApp("com.whatsapp")))
        assertFalse(CompoundCommandDecomposer.requiresApproval(AgentTool.TapText("Papa")))
        assertFalse(CompoundCommandDecomposer.requiresApproval(AgentTool.SearchInApp("com.whatsapp", "Papa")))
        assertFalse(CompoundCommandDecomposer.requiresApproval(AgentTool.TypeText("Salam", submit = false)))
        assertTrue(CompoundCommandDecomposer.requiresApproval(AgentTool.SendMessage("whatsapp", "Papa", "Salam")))
        assertTrue(CompoundCommandDecomposer.requiresApproval(AgentTool.DeleteFile("content://doc/1")))

        assertTrue(CompoundCommandDecomposer.isMutatingActionName("send_whatsapp"))
        assertTrue(CompoundCommandDecomposer.isMutatingActionName("pay_bill"))
        assertFalse(CompoundCommandDecomposer.isMutatingActionName("tap_button"))
    }

    @Test
    fun agentOnboardingCard_localizesAndInvokesCallback() {
        var clickedOnboarding: String? = null
        val enExamples = agentOnboardingExamples(AppLanguage.ENGLISH)
        assertEquals(4, enExamples.size)

        composeRule.setContent {
            SalikTheme {
                AgentOnboardingCard(
                    language = AppLanguage.ENGLISH,
                    onRunExample = { clickedOnboarding = it }
                )
            }
        }
        composeRule.onNodeWithTag("agent_onboarding_card").assertIsDisplayed()
        composeRule.onNodeWithTag("agent_example_0").performClick()
        assertEquals(enExamples[0].prompt, clickedOnboarding)
        composeRule.onNodeWithText("Send WhatsApp Message").assertIsDisplayed()
    }

    @Test
    fun workflowTemplatesCard_localizesAndInvokesCallback() {
        var clickedTemplate: String? = null
        val urTemplates = workflowTemplatesFor(AppLanguage.URDU)
        assertEquals(4, urTemplates.size)

        composeRule.setContent {
            SalikTheme {
                WorkflowTemplatesCard(
                    language = AppLanguage.URDU,
                    onRunTemplate = { clickedTemplate = it }
                )
            }
        }
        composeRule.onNodeWithTag("workflow_templates_card").assertIsDisplayed()
        composeRule.onNodeWithTag("workflow_template_0").performClick()
        assertEquals(urTemplates[0].sampleCommand, clickedTemplate)
    }
}
