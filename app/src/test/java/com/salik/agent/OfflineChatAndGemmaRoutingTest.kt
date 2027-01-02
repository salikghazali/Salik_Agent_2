package com.salik.agent

import com.salik.agent.automation.AgentTool
import com.salik.agent.automation.CommandRouter
import com.salik.agent.data.localai.LocalModelCatalog
import com.salik.agent.data.localai.LocalPromptFormat
import com.salik.agent.data.localai.ThinkTagParser
import com.salik.agent.data.remote.ChatTurn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineChatAndGemmaRoutingTest {

    @Test
    fun commandRouter_doesNotHijackNormalChatAsGoogleSearch() {
        val greetings = listOf(
            "hi",
            "hello",
            "kaise hain aap",
            "آپ کیسے ہیں",
            "what is the capital of Pakistan?",
            "tell me a short story"
        )
        greetings.forEach { msg ->
            val routed = CommandRouter.route(msg)
            assertTrue(
                "Expected '$msg' to route to Unknown (chat AI), got $routed",
                routed.size == 1 && routed.first() is AgentTool.Unknown
            )
        }
    }

    @Test
    fun commandRouter_stillRoutesExplicitGoogleSearch() {
        assertTrue(CommandRouter.route("Google search Lahore weather").first() is AgentTool.GoogleSearch)
        assertTrue(CommandRouter.route("گوگل پر weather Lahore سرچ کرو").first() is AgentTool.GoogleSearch)
        assertTrue(CommandRouter.route("गूगल पर मौसम खोजो").first() is AgentTool.GoogleSearch)
    }

    @Test
    fun thinkTagParser_usesGemmaTemplateForGemmaAndChatMlForQwen() {
        val history = listOf(ChatTurn(role = "user", text = "kaise hain aap"))

        val gemmaPrompt = ThinkTagParser.buildPromptForModel(
            history = history,
            modelKey = "local:gemma-3-1b-it",
            fileName = "gemma3-1b-it-int4.task"
        )
        assertTrue(gemmaPrompt.contains("<start_of_turn>user"))
        assertTrue(gemmaPrompt.contains("<end_of_turn>"))
        assertTrue(gemmaPrompt.endsWith("<start_of_turn>model\n"))
        assertFalse(gemmaPrompt.contains("<|im_start|>"))

        val qwenPrompt = ThinkTagParser.buildPromptForModel(
            history = history,
            modelKey = "local:qwen2.5-0.5b-instruct",
            fileName = "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"
        )
        assertTrue(qwenPrompt.contains("<|im_start|>system"))
        assertTrue(qwenPrompt.endsWith("<|im_start|>assistant\n"))
        assertFalse(qwenPrompt.contains("<start_of_turn>"))

        assertEquals("Salam!", ThinkTagParser.stripStopTokens("Salam!<end_of_turn><eos>"))
    }

    @Test
    fun localModelCatalog_prioritizesQwenFastAndGoogleGemma3Mobile() {
        val topTwoIds = LocalModelCatalog.models.take(2).map { it.id }
        assertEquals(listOf("qwen2.5-0.5b-instruct", "gemma-3-1b-it"), topTwoIds)

        val gemma = LocalModelCatalog.findById("gemma-3-1b-it")!!
        assertEquals(LocalPromptFormat.GEMMA, gemma.promptFormat)
        assertTrue(gemma.requiresHfToken)
        assertTrue(gemma.fileName.endsWith(".task"))

        val qwen = LocalModelCatalog.findById("qwen2.5-0.5b-instruct")!!
        assertEquals(LocalPromptFormat.CHATML, qwen.promptFormat)
        assertFalse(qwen.requiresHfToken)
        assertTrue(qwen.fileName.endsWith(".task"))
    }
}
