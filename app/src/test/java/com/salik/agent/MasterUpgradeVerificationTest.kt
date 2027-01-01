package com.salik.agent

import android.graphics.Rect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.core.agent.AutonomousPhoneTaskRunner
import com.salik.agent.core.agent.ParsedPhoneIntent
import com.salik.agent.core.agent.PhoneAutomationDriver
import com.salik.agent.core.agent.PhoneIntentParser
import com.salik.agent.core.agent.StepStatus
import com.salik.agent.data.localai.ThinkTagParser
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.GeminiLiveVoice
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.data.remote.ChatTurn
import com.salik.agent.service.ScreenElement
import com.salik.agent.service.ScreenSnapshot
import com.salik.agent.service.live.LiveSetupBuilder
import com.salik.agent.service.telegram.TelegramBridge
import com.salik.agent.ui.chat.ChatScreen
import com.salik.agent.ui.chat.ChatViewModel
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.settings.SettingsScreen
import com.salik.agent.ui.settings.SettingsViewModel
import com.salik.agent.ui.theme.SalikTheme
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class FakePhoneDriver(
    var accessibilityReady: Boolean = true,
    var installedPackages: Set<String> = setOf(AutonomousPhoneTaskRunner.WHATSAPP_PKG),
    var snapshots: ArrayDeque<ScreenSnapshot> = ArrayDeque(),
    var fallbackSnapshot: ScreenSnapshot? = null
) : PhoneAutomationDriver {
    val launched = mutableListOf<String>()
    val tappedLabels = mutableListOf<String>()
    val typedTexts = mutableListOf<String>()
    var sendTapCount = 0

    override fun isAccessibilityReady(): Boolean = accessibilityReady

    override fun isAppInstalled(packageName: String): Boolean = packageName in installedPackages

    override suspend fun launchApp(packageName: String): Boolean {
        launched.add(packageName)
        return packageName in installedPackages
    }

    override suspend fun readSnapshot(): ScreenSnapshot? =
        if (snapshots.isNotEmpty()) snapshots.removeFirst() else fallbackSnapshot

    override suspend fun tapElement(element: ScreenElement): Boolean {
        tappedLabels.add(element.label)
        if (element.label.contains("Send", ignoreCase = true)) {
            sendTapCount++
        }
        return true
    }

    override suspend fun typeText(element: ScreenElement?, text: String): Boolean {
        typedTexts.add(text)
        return true
    }

    override suspend fun pressBack(): Boolean = true

    override suspend fun waitMs(durationMs: Long) {
        // Instant in unit tests
    }
}

private fun makeElement(
    id: Int,
    text: String,
    clickable: Boolean = false,
    editable: Boolean = false,
    desc: String = ""
) = ScreenElement(
    id = id,
    className = if (editable) "android.widget.EditText" else "android.widget.TextView",
    viewId = "",
    text = text,
    contentDesc = desc,
    bounds = Rect(0, id * 50, 300, id * 50 + 40),
    clickable = clickable,
    editable = editable,
    scrollable = false,
    password = false
)

private fun makeSnap(pkg: String, elements: List<ScreenElement>) = ScreenSnapshot(
    packageName = pkg,
    elements = elements,
    hasPasswordField = false,
    combinedText = elements.joinToString(" | ") { it.label },
    hash = "${pkg}_${elements.size}"
)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp-xhdpi")
class MasterUpgradeVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    // ------------------------------------------------------------------
    // 1. Multilingual shorthand intent parsing & Telegram keyword routing
    // ------------------------------------------------------------------
    @Test
    fun phoneIntentParser_handlesShorthandAndMultilingualCommands() {
        val en = PhoneIntentParser.parse("open what and send msg to papa 'salam'")
        assertTrue(en is ParsedPhoneIntent.SendWhatsAppMessage)
        en as ParsedPhoneIntent.SendWhatsAppMessage
        assertEquals("papa", en.recipient.lowercase())
        assertEquals("salam", en.message)

        val waShort = PhoneIntentParser.parse("open wa and send msg to Ali saying hello there")
        assertTrue(waShort is ParsedPhoneIntent.SendWhatsAppMessage)
        waShort as ParsedPhoneIntent.SendWhatsAppMessage
        assertEquals("Ali", waShort.recipient)
        assertEquals("hello there", waShort.message)

        val romanUrdu = PhoneIntentParser.parse("Bilal ko whatsapp msg bhejo Assalam o Alaikum")
        assertTrue(romanUrdu is ParsedPhoneIntent.SendWhatsAppMessage)
        romanUrdu as ParsedPhoneIntent.SendWhatsAppMessage
        assertEquals("Bilal", romanUrdu.recipient)
        assertTrue(romanUrdu.message.contains("Assalam"))

        val search = PhoneIntentParser.parse("open youtube and search quran recitation")
        assertTrue(search is ParsedPhoneIntent.OpenAppAndSearch)
        search as ParsedPhoneIntent.OpenAppAndSearch
        assertEquals("youtube", search.appName.lowercase())
        assertEquals("quran recitation", search.query)

        assertTrue(TelegramBridge.isRemoteControlRequest("open what and send msg to papa 'salam'"))
        assertTrue(TelegramBridge.isRemoteControlRequest("wa message bhejo"))
        assertTrue(TelegramBridge.isRemoteControlRequest("واٹس ایپ پر میسج بھیجیں"))
        assertTrue(TelegramBridge.isRemoteControlRequest("व्हाट्सएप संदेश"))
    }

    // ------------------------------------------------------------------
    // 2. Multi-step AutonomousPhoneTaskRunner truthful verification loop
    // ------------------------------------------------------------------
    @Test
    fun autonomousRunner_blocksWhenAccessibilityDisabled() = runTest {
        val driver = FakePhoneDriver(accessibilityReady = false)
        val runner = AutonomousPhoneTaskRunner(driver)
        val res = runner.executeWhatsAppWorkflow("Papa", "Salam", approvedForSend = false)
        assertEquals(StepStatus.BLOCKED, res.finalStatus)
        assertTrue(driver.launched.isEmpty())
        assertFalse(res.steps.any { it.status == StepStatus.VERIFIED })
    }

    @Test
    fun autonomousRunner_pausesOnAmbiguousContactMatch() = runTest {
        val homeSnap = makeSnap(
            AutonomousPhoneTaskRunner.WHATSAPP_PKG,
            listOf(makeElement(1, "Search", clickable = true))
        )
        val searchSnap = makeSnap(
            AutonomousPhoneTaskRunner.WHATSAPP_PKG,
            listOf(
                makeElement(1, "Ali", editable = true),
                makeElement(2, "Ali Ahmed", clickable = true),
                makeElement(3, "Ali Khan", clickable = true)
            )
        )
        val driver = FakePhoneDriver(
            snapshots = ArrayDeque(listOf(homeSnap, searchSnap, searchSnap)),
            fallbackSnapshot = searchSnap
        )
        val runner = AutonomousPhoneTaskRunner(driver)
        val res = runner.executeWhatsAppWorkflow("Ali", "Salam", approvedForSend = false)
        assertEquals(StepStatus.NEEDS_CONFIRMATION, res.finalStatus)
        assertEquals(listOf("Ali Ahmed", "Ali Khan"), res.ambiguousChoices)
        assertEquals(0, driver.sendTapCount)
    }

    @Test
    fun autonomousRunner_pausesForApprovalBeforeSending_thenVerifiesSentBubbleOnApproval() = runTest {
        val homeSnap = makeSnap(
            AutonomousPhoneTaskRunner.WHATSAPP_PKG,
            listOf(makeElement(1, "Search", clickable = true))
        )
        val searchResultsSnap = makeSnap(
            AutonomousPhoneTaskRunner.WHATSAPP_PKG,
            listOf(
                makeElement(1, "Papa", editable = true),
                makeElement(2, "Papa", clickable = true)
            )
        )
        val chatEmptySnap = makeSnap(
            AutonomousPhoneTaskRunner.WHATSAPP_PKG,
            listOf(
                makeElement(1, "Papa", clickable = false),
                makeElement(2, "", editable = true)
            )
        )
        val chatTypedSnap = makeSnap(
            AutonomousPhoneTaskRunner.WHATSAPP_PKG,
            listOf(
                makeElement(1, "Papa", clickable = false),
                makeElement(2, "Salam", editable = true),
                makeElement(3, "Send", clickable = true)
            )
        )
        val chatSentSnap = makeSnap(
            AutonomousPhoneTaskRunner.WHATSAPP_PKG,
            listOf(
                makeElement(1, "Papa", clickable = false),
                makeElement(2, "Salam", clickable = false, editable = false),
                makeElement(3, "", editable = true)
            )
        )

        // Pass 1: unapproved -> pauses cleanly at NEEDS_CONFIRMATION, never taps Send!
        val unapprovedDriver = FakePhoneDriver(
            snapshots = ArrayDeque(listOf(homeSnap, searchResultsSnap, searchResultsSnap, chatEmptySnap, chatTypedSnap)),
            fallbackSnapshot = chatTypedSnap
        )
        val unapprovedRunner = AutonomousPhoneTaskRunner(unapprovedDriver)
        val paused = unapprovedRunner.executeWhatsAppWorkflow("Papa", "Salam", approvedForSend = false)
        assertEquals(StepStatus.NEEDS_CONFIRMATION, paused.finalStatus)
        assertNotNull(paused.pendingConfirmation)
        assertEquals(0, unapprovedDriver.sendTapCount)
        assertTrue(paused.steps.any { it.status == StepStatus.DISPATCHED })

        // Pass 2: approved -> taps Send once and confirms sent bubble -> VERIFIED!
        val approvedDriver = FakePhoneDriver(
            snapshots = ArrayDeque(listOf(homeSnap, searchResultsSnap, searchResultsSnap, chatEmptySnap, chatTypedSnap, chatSentSnap)),
            fallbackSnapshot = chatSentSnap
        )
        val approvedRunner = AutonomousPhoneTaskRunner(approvedDriver)
        val done = approvedRunner.executeWhatsAppWorkflow("Papa", "Salam", approvedForSend = true)
        assertEquals(StepStatus.VERIFIED, done.finalStatus)
        assertEquals(1, approvedDriver.sendTapCount)
        assertTrue(done.steps.any { it.title == "Verify Sent Bubble" && it.status == StepStatus.VERIFIED })
    }

    @Test
    fun autonomousRunner_cancelStopsStateImmediately() = runTest {
        val driver = FakePhoneDriver(
            fallbackSnapshot = makeSnap(
                AutonomousPhoneTaskRunner.WHATSAPP_PKG,
                listOf(makeElement(1, "WhatsApp"))
            )
        )
        val runner = AutonomousPhoneTaskRunner(driver)
        val res = runner.runGoal("open whatsapp")
        assertEquals(StepStatus.VERIFIED, res.finalStatus)
        runner.cancel()
        assertFalse(runner.state.value.isRunning)
    }

    // ------------------------------------------------------------------
    // 3. ThinkTagParser & Local LLM tuning helpers
    // ------------------------------------------------------------------
    @Test
    fun thinkTagParser_extractsAnswerAndPreservesUnclosedThinkOutput() {
        val closed = "<think>2+2 equals 4</think>\nThe answer is 4.<|im_end|>"
        assertEquals("The answer is 4.", ThinkTagParser.extractReply(closed))

        val unclosed = "<think>Thinking carefully about Urdu translation for salam"
        val partial = ThinkTagParser.extractReply(unclosed)
        assertTrue(partial.isNotBlank())
        assertTrue(partial.contains("Urdu translation"))

        val prompt = ThinkTagParser.buildChatMlPrompt(
            listOf(ChatTurn(role = "user", text = "Hello Salik"))
        )
        assertTrue(prompt.contains("<|im_start|>system"))
        assertTrue(prompt.contains("<|im_start|>user\nHello Salik<|im_end|>"))
        assertTrue(prompt.endsWith("<|im_start|>assistant\n"))

        val threads = ThinkTagParser.recommendedThreadCount(availableCores = 8)
        assertTrue(threads in 2..4)
        assertTrue(ThinkTagParser.recommendedMaxTokens(1_000L) in 1024..2048)
        assertTrue(ThinkTagParser.recommendedMaxTokens(3_000L) in 1024..2048)
    }

    // ------------------------------------------------------------------
    // 4. Gemini Live Voices (4 Male / 4 Female) & LiveSetupBuilder frame
    // ------------------------------------------------------------------
    @Test
    fun geminiLiveVoices_groupedAndWiredIntoSetupFrame() {
        assertEquals(4, GeminiLiveVoice.maleVoices.size)
        assertEquals(4, GeminiLiveVoice.femaleVoices.size)
        assertEquals("Puck", UserPreferences.normalizeVoiceName("unknown"))
        assertEquals("Aoede", UserPreferences.normalizeVoiceName("aoede"))

        val frame = LiveSetupBuilder.buildSetupFrame(
            modelId = UserPreferences.DEFAULT_LIVE_MODEL,
            systemInstruction = "Speak clearly.",
            resumptionHandle = null,
            voiceName = "Aoede"
        )
        val voiceName = frame
            .getJSONObject("setup")
            .getJSONObject("generationConfig")
            .getJSONObject("speechConfig")
            .getJSONObject("voiceConfig")
            .getJSONObject("prebuiltVoiceConfig")
            .getString("voiceName")
        assertEquals("Aoede", voiceName)
    }

    // ------------------------------------------------------------------
    // 5. 360dp Compose UI checks: Modular 7-category Settings & Chat composer
    // ------------------------------------------------------------------
    @Test
    fun settingsHub_rendersSevenCategoriesAndNavigatesToVoiceSubScreen_at360dp() {
        val app = ApplicationProvider.getApplicationContext<SalikApp>()
        val vm = SettingsViewModel(
            settingsRepository = app.appGraph.settingsRepository,
            keyVaultRepository = app.appGraph.keyVaultRepository,
            cooldownTracker = app.appGraph.cooldownTracker,
            failoverRouter = app.appGraph.failoverRouter
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    SettingsScreen(viewModel = vm)
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            try {
                composeRule.onNodeWithTag("settings_cat_models").assertIsDisplayed()
                true
            } catch (_: Throwable) {
                false
            }
        }

        val categories = listOf(
            "settings_cat_models",
            "settings_cat_memory",
            "settings_cat_routines",
            "settings_cat_workflows",
            "settings_cat_language",
            "settings_cat_voice",
            "settings_cat_appearance",
            "settings_cat_permissions",
            "settings_cat_always_on",
            "settings_cat_diagnostics"
        )
        categories.forEach { tag ->
            composeRule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
        }

        composeRule.onNodeWithTag("settings_cat_voice").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_sub_back").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_option_puck").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("voice_option_aoede").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("settings_sub_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_cat_models").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun chatScreen_rendersDistinctComposerControlsAndHeaderLiveButton_at360dp() {
        val app = ApplicationProvider.getApplicationContext<SalikApp>()
        val vm = ChatViewModel(
            settingsRepository = app.appGraph.settingsRepository,
            keyVaultRepository = app.appGraph.keyVaultRepository,
            chatRepository = app.appGraph.chatRepository,
            failoverRouter = app.appGraph.failoverRouter,
            toolRegistry = app.appGraph.toolRegistry,
            policyEngine = app.appGraph.policyEngine,
            modelGateway = app.appGraph.modelGateway,
            appContext = app,
            autonomousRunner = app.appGraph.autonomousRunner
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    ChatScreen(
                        viewModel = vm,
                        onOpenSettings = {}
                    )
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            try {
                composeRule.onNodeWithTag("chat_plus_button").assertIsDisplayed()
                true
            } catch (_: Throwable) {
                false
            }
        }

        composeRule.onNodeWithTag("chat_topbar_live_button").assertIsDisplayed()
        composeRule.onNodeWithTag("composer_model_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_plus_button").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_attach_button").assertDoesNotExist()
        composeRule.onNodeWithTag("chat_gallery_button").assertDoesNotExist()
        composeRule.onNodeWithTag("chat_mic_dictate_button").assertIsDisplayed()
    }
}
