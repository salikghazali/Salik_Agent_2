package com.salik.agent

import com.salik.agent.service.live.LiveMessageParser
import com.salik.agent.service.live.LiveServerEvent
import com.salik.agent.service.live.LiveSetupBuilder
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiveSetupBuilderTest {

    @Test
    fun `setup frame configures audio transcriptions resumption compression and omits sampling params`() {
        val tools = JSONArray().put(
            JSONObject().put(
                "functionDeclarations",
                JSONArray().put(JSONObject().put("name", "read_screen"))
            )
        )
        val frame = LiveSetupBuilder.buildSetupFrame(
            modelId = "gemini-live-1",
            systemInstruction = "Speak Urdu or English.",
            resumptionHandle = "resume_abc_123",
            toolsJson = tools
        )

        val setup = frame.getJSONObject("setup")
        assertEquals("models/gemini-live-1", setup.getString("model"))
        assertTrue(setup.has("inputAudioTranscription"))
        assertTrue(setup.has("outputAudioTranscription"))
        assertEquals("resume_abc_123", setup.getJSONObject("sessionResumption").getString("handle"))

        val compression = setup.getJSONObject("contextWindowCompression")
        assertTrue(compression.getInt("triggerTokens") > 0)
        assertTrue(compression.getJSONObject("slidingWindow").getInt("targetTokens") > 0)

        val genCfg = setup.getJSONObject("generationConfig")
        assertEquals("AUDIO", genCfg.getJSONArray("responseModalities").getString(0))
        assertFalse(genCfg.has("temperature"))
        assertFalse(genCfg.has("topP"))
        assertFalse(genCfg.has("top_p"))
        assertFalse(genCfg.has("topK"))
        assertFalse(genCfg.has("top_k"))
    }

    @Test
    fun `parser extracts resumption handle goAway interrupted transcripts audio and tool calls`() {
        val resumptionJson = """
            {"sessionResumptionUpdate":{"resumable":true,"newHandle":"hdl_999"}}
        """.trimIndent()
        val rEvents = LiveMessageParser.parse(resumptionJson)
        assertEquals(1, rEvents.size)
        val hdl = rEvents[0] as LiveServerEvent.ResumptionHandle
        assertEquals("hdl_999", hdl.handle)
        assertTrue(hdl.resumable)

        val goAwayEvents = LiveMessageParser.parse("""{"goAway":{"timeLeft":"30s"}}""")
        assertTrue(goAwayEvents[0] is LiveServerEvent.GoAway)

        val turnJson = """
            {
              "serverContent": {
                "interrupted": true,
                "inputTranscription": {"text": "Settings kholo"},
                "outputTranscription": {"text": "جی کھول رہا ہوں"},
                "modelTurn": {
                  "parts": [
                    {"inlineData": {"mimeType": "audio/pcm;rate=24000", "data": "AQID"}}
                  ]
                }
              }
            }
        """.trimIndent()
        val scEvents = LiveMessageParser.parse(turnJson)
        assertTrue(scEvents.any { it is LiveServerEvent.Interrupted })
        assertTrue(scEvents.any { it is LiveServerEvent.InputTranscript && it.text == "Settings kholo" })
        assertTrue(scEvents.any { it is LiveServerEvent.OutputTranscript && it.text == "جی کھول رہا ہوں" })
        assertTrue(scEvents.any { it is LiveServerEvent.AudioChunk && it.base64Pcm24k == "AQID" })

        val toolJson = """
            {"toolCall":{"functionCalls":[{"id":"c1","name":"tap","args":{"element_id":5}}]}}
        """.trimIndent()
        val tEvents = LiveMessageParser.parse(toolJson)
        val call = (tEvents[0] as LiveServerEvent.ToolCalls).calls[0]
        assertEquals("c1", call.id)
        assertEquals("tap", call.name)
        assertEquals(5, call.args.getInt("element_id"))
    }
}
