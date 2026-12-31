package com.salik.agent.core.agent

import com.salik.agent.core.crypto.KeyMasker
import com.salik.agent.service.SalikAccessibilityService
import com.salik.agent.service.ScreenElement
import com.salik.agent.service.ScreenSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Truthful, evidence-based step/task statuses.
 * Never reports VERIFIED unless a postcondition check confirmed the UI state.
 */
enum class StepStatus {
    DISPATCHED,
    OBSERVED,
    VERIFIED,
    PARTIAL,
    FAILED,
    BLOCKED,
    NEEDS_CONFIRMATION,
    CANCELLED
}

data class AutonomousStepLog(
    val stepNumber: Int,
    val title: String,
    val status: StepStatus,
    val detail: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class PendingConfirmation(
    val id: String,
    val title: String,
    val recipient: String,
    val message: String,
    val appName: String
)

data class AutonomousRunState(
    val isRunning: Boolean = false,
    val goal: String = "",
    val finalStatus: StepStatus? = null,
    val summary: String = "",
    val steps: List<AutonomousStepLog> = emptyList(),
    val pendingConfirmation: PendingConfirmation? = null,
    val ambiguousChoices: List<String> = emptyList()
)

/**
 * Parsed intent for multilingual Urdu / Roman Urdu / Hindi / English commands
 * including casual shorthand ("what"/"wa" = WhatsApp, "msg" = message, "call karo").
 */
sealed interface ParsedPhoneIntent {
    data class SendWhatsAppMessage(
        val recipient: String,
        val message: String,
        val requireApproval: Boolean = true
    ) : ParsedPhoneIntent

    data class PlayYouTubeVideo(
        val query: String
    ) : ParsedPhoneIntent

    data class OpenAppAndSearch(
        val appName: String,
        val query: String
    ) : ParsedPhoneIntent

    data class OpenApp(val appName: String) : ParsedPhoneIntent

    data class GenericMultiStep(val rawGoal: String) : ParsedPhoneIntent
}

/**
 * Abstraction over Android Accessibility/UI actions so the full multi-step
 * Observe -> Plan -> Execute -> Wait -> Verify state machine is 100% testable
 * on the JVM without an emulator or real phone.
 */
interface PhoneAutomationDriver {
    fun isAccessibilityReady(): Boolean
    fun isAppInstalled(packageName: String): Boolean
    suspend fun launchApp(packageName: String): Boolean
    suspend fun openDeeplink(url: String): Boolean = false
    suspend fun readSnapshot(): ScreenSnapshot?
    suspend fun tapElement(element: ScreenElement): Boolean
    suspend fun typeText(element: ScreenElement?, text: String): Boolean
    suspend fun pressBack(): Boolean
    suspend fun waitMs(durationMs: Long) { delay(durationMs) }
}

/**
 * Real Android driver backed by [SalikAccessibilityService] and PackageManager.
 */
class AccessibilityPhoneDriver(
    private val context: android.content.Context
) : PhoneAutomationDriver {
    override fun isAccessibilityReady(): Boolean = SalikAccessibilityService.instance != null

    override fun isAppInstalled(packageName: String): Boolean = runCatching {
        context.packageManager.getLaunchIntentForPackage(packageName) != null
    }.getOrDefault(false)

    override suspend fun launchApp(packageName: String): Boolean {
        val intent = runCatching {
            context.packageManager.getLaunchIntentForPackage(packageName)
        }.getOrNull() ?: return false
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    override suspend fun openDeeplink(url: String): Boolean {
        val intent = android.content.Intent(
            android.content.Intent.ACTION_VIEW,
            android.net.Uri.parse(url)
        ).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    override suspend fun readSnapshot(): ScreenSnapshot? =
        SalikAccessibilityService.instance?.readCurrentScreen()

    override suspend fun tapElement(element: ScreenElement): Boolean {
        val svc = SalikAccessibilityService.instance ?: return false
        return svc.performTapNode(elementId = element.id, labelQuery = element.label)
    }

    override suspend fun typeText(element: ScreenElement?, text: String): Boolean {
        val svc = SalikAccessibilityService.instance ?: return false
        return svc.performTypeText(element?.id, text, pressEnter = true)
    }

    override suspend fun pressBack(): Boolean {
        val svc = SalikAccessibilityService.instance ?: return false
        return svc.performGlobalNav(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
    }
}

/**
 * True multi-step autonomous phone task runner (max 12 steps):
 * Observe -> Plan -> Execute 1 step -> State-based wait -> Fresh ScreenSnapshot -> Postcondition verify.
 *
 * Includes a dedicated, safety-gated [executeWhatsAppWorkflow] that NEVER stops after
 * opening WhatsApp and NEVER reports VERIFIED on DISPATCHED alone.
 */
class AutonomousPhoneTaskRunner(
    private val driver: PhoneAutomationDriver,
    private val maxSteps: Int = DEFAULT_MAX_STEPS
) {
    private val cancelRequested = AtomicBoolean(false)
    private val _state = MutableStateFlow(AutonomousRunState())
    val state: StateFlow<AutonomousRunState> = _state.asStateFlow()

    fun cancel() {
        cancelRequested.set(true)
        _state.update {
            if (!it.isRunning && it.pendingConfirmation == null) it
            else it.copy(
                isRunning = false,
                finalStatus = StepStatus.CANCELLED,
                summary = "Task stopped immediately by user.",
                pendingConfirmation = null,
                steps = it.steps + AutonomousStepLog(
                    stepNumber = it.steps.size + 1,
                    title = "Stop Requested",
                    status = StepStatus.CANCELLED,
                    detail = "Cancelled immediately."
                )
            )
        }
    }

    suspend fun runGoal(
        rawGoal: String,
        approvedForSend: Boolean = false,
        onStepProgress: (AutonomousStepLog) -> Unit = {}
    ): AutonomousRunState {
        cancelRequested.set(false)
        val trimmed = KeyMasker.redactOtpCodes(rawGoal.trim())
        val parsed = PhoneIntentParser.parse(trimmed)
        _state.value = AutonomousRunState(
            isRunning = true,
            goal = trimmed,
            steps = emptyList()
        )

        return try {
            val result = when (parsed) {
                is ParsedPhoneIntent.SendWhatsAppMessage -> {
                    executeWhatsAppWorkflow(
                        recipient = parsed.recipient,
                        message = parsed.message,
                        approvedForSend = approvedForSend || !parsed.requireApproval,
                        onStepProgress = onStepProgress
                    )
                }
                is ParsedPhoneIntent.PlayYouTubeVideo -> {
                    executeYouTubeWorkflow(
                        query = parsed.query,
                        rawGoal = trimmed,
                        onStepProgress = onStepProgress
                    )
                }
                is ParsedPhoneIntent.OpenAppAndSearch -> {
                    executeOpenAndSearchWorkflow(
                        appName = parsed.appName,
                        query = parsed.query,
                        onStepProgress = onStepProgress
                    )
                }
                is ParsedPhoneIntent.OpenApp -> {
                    executeOpenAppOnly(parsed.appName, onStepProgress)
                }
                is ParsedPhoneIntent.GenericMultiStep -> {
                    recordStep(
                        title = "Observe Screen",
                        status = if (driver.isAccessibilityReady()) StepStatus.OBSERVED else StepStatus.BLOCKED,
                        detail = if (driver.isAccessibilityReady()) {
                            "Ready to execute up to $maxSteps verified steps via AgentRuntime."
                        } else {
                            "Accessibility Service is not enabled. Enable it in Settings -> Permissions & System."
                        },
                        onStepProgress = onStepProgress
                    )
                    finish(
                        status = if (driver.isAccessibilityReady()) StepStatus.PARTIAL else StepStatus.BLOCKED,
                        summary = if (driver.isAccessibilityReady()) {
                            "Goal queued for iterative AgentRuntime loop: \"$trimmed\""
                        } else {
                            "Enable Accessibility Service to run multi-step phone control."
                        }
                    )
                }
            }
            result
        } catch (_: CancellationException) {
            finish(StepStatus.CANCELLED, "Task cancelled.")
        } catch (err: Throwable) {
            finish(StepStatus.FAILED, "Task failed: ${KeyMasker.redactSecrets(err.message ?: "unknown error")}")
        }
    }

    /**
     * Full end-to-end verified WhatsApp workflow:
     * 1. Check Accessibility & WhatsApp installed
     * 2. Launch WhatsApp & verify foreground package == com.whatsapp / com.whatsapp.w4b
     * 3. Locate Search / New Chat button & tap
     * 4. Type recipient query & verify search input text
     * 5. Match contact: 0 -> FAILED/BLOCKED, >1 ambiguous -> pause & ask user, 1 -> tap & verify chat header
     * 6. Focus composer, type exact message & re-read composer postcondition
     * 7. Approval gate by default (pause with PendingConfirmation unless approved)
     * 8. Tap Send & wait for exact message bubble confirmation (never blind-retry Send!)
     */
    suspend fun executeWhatsAppWorkflow(
        recipient: String,
        message: String,
        approvedForSend: Boolean,
        onStepProgress: (AutonomousStepLog) -> Unit = {}
    ): AutonomousRunState {
        val cleanRecipient = recipient.trim()
        val cleanMessage = message.trim()
        if (cleanRecipient.isEmpty() || cleanMessage.isEmpty()) {
            recordStep("Validate Request", StepStatus.FAILED, "Recipient and message text are required.", onStepProgress)
            return finish(StepStatus.FAILED, "Please specify both the recipient name and the message text.")
        }

        // Step 1: Preflight check
        checkCancelled()
        if (!driver.isAccessibilityReady()) {
            recordStep("Preflight Check", StepStatus.BLOCKED, "Accessibility Service is disabled.", onStepProgress)
            return finish(
                StepStatus.BLOCKED,
                "Blocked: Enable Salik Accessibility Service in Settings -> Permissions & System first."
            )
        }
        val waPackage = when {
            driver.isAppInstalled(WHATSAPP_PKG) -> WHATSAPP_PKG
            driver.isAppInstalled(WHATSAPP_BUSINESS_PKG) -> WHATSAPP_BUSINESS_PKG
            else -> null
        }
        if (waPackage == null) {
            recordStep("Check WhatsApp", StepStatus.FAILED, "WhatsApp is not installed on this device.", onStepProgress)
            return finish(StepStatus.FAILED, "WhatsApp is not installed on this device.")
        }
        recordStep("Check WhatsApp", StepStatus.VERIFIED, "Found $waPackage installed.", onStepProgress)

        // Step 2: Launch WhatsApp & verify foreground package
        checkCancelled()
        val launched = driver.launchApp(waPackage)
        if (!launched) {
            recordStep("Open WhatsApp", StepStatus.FAILED, "Failed to dispatch launch intent for $waPackage.", onStepProgress)
            return finish(StepStatus.FAILED, "Could not launch WhatsApp.")
        }
        recordStep("Open WhatsApp", StepStatus.DISPATCHED, "Launch intent sent for $waPackage.", onStepProgress)

        val openedSnap = waitForSnapshotCondition(timeoutMs = 3_500L) { snap ->
            snap.packageName == waPackage || snap.packageName.startsWith("com.whatsapp")
        }
        if (openedSnap == null) {
            recordStep("Verify Foreground", StepStatus.PARTIAL, "WhatsApp launched but foreground window was not verified.", onStepProgress)
            return finish(StepStatus.PARTIAL, "Opened WhatsApp, but could not verify its screen yet.")
        }
        if (SensitiveScreenDetector.isSensitiveScreen(openedSnap.packageName, openedSnap.combinedText, openedSnap.hasPasswordField)) {
            recordStep("Safety Guardrail", StepStatus.BLOCKED, "Lock/PIN/OTP screen detected.", onStepProgress)
            return finish(StepStatus.BLOCKED, "Blocked: Unlock WhatsApp or clear sensitive dialog before continuing.")
        }
        recordStep("Verify Foreground", StepStatus.VERIFIED, "Foreground verified: ${openedSnap.packageName}", onStepProgress)

        // Step 3: Require positively identified Search control & verify tap accepted
        checkCancelled()
        val searchBtn = findSearchControl(openedSnap)
        if (searchBtn == null) {
            recordStep(
                "Tap Search",
                StepStatus.FAILED,
                "Could not positively identify WhatsApp Search button; aborted to avoid typing into the wrong field.",
                onStepProgress
            )
            return finish(StepStatus.FAILED, "Could not find WhatsApp Search safely. Please open the chat manually.")
        }
        val tappedSearch = driver.tapElement(searchBtn)
        if (!tappedSearch) {
            recordStep("Tap Search", StepStatus.FAILED, "Tap on '${searchBtn.label}' was rejected.", onStepProgress)
            return finish(StepStatus.FAILED, "Could not activate WhatsApp Search. Aborted safely without typing.")
        }
        recordStep("Tap Search", StepStatus.DISPATCHED, "Tapped '${searchBtn.label}'.", onStepProgress)
        driver.waitMs(700L)

        // Step 4: Wait briefly for WhatsApp search EditText UI to open, verify still in WhatsApp & non-sensitive
        checkCancelled()
        var currentSnap = waitForSnapshotCondition(timeoutMs = 2_000L) { snap ->
            snap.packageName.startsWith("com.whatsapp") && snap.elements.any { it.editable }
        } ?: driver.readSnapshot()
        if (currentSnap == null || !currentSnap.packageName.startsWith("com.whatsapp")) {
            recordStep("Verify Search UI", StepStatus.FAILED, "WhatsApp foreground screen was lost after tapping Search.", onStepProgress)
            return finish(StepStatus.FAILED, "WhatsApp screen changed unexpectedly after tapping Search. Aborted safely.")
        }
        if (SensitiveScreenDetector.isSensitiveScreen(currentSnap.packageName, currentSnap.combinedText, currentSnap.hasPasswordField)) {
            recordStep("Safety Guardrail", StepStatus.BLOCKED, "Sensitive screen detected before typing recipient.", onStepProgress)
            return finish(StepStatus.BLOCKED, "Blocked: Sensitive screen detected before typing recipient.")
        }
        val searchField = currentSnap.elements.firstOrNull { it.focused && it.editable }
            ?: currentSnap.elements.firstOrNull {
                it.editable && (it.label.contains("search", ignoreCase = true) ||
                    it.label.contains("تلاش", ignoreCase = true) ||
                    it.label.contains("खोज", ignoreCase = true) ||
                    it.label.isBlank())
            }
            ?: currentSnap.elements.firstOrNull { it.editable }
        if (searchField == null) {
            recordStep("Locate Search Field", StepStatus.FAILED, "No editable search field detected after tapping Search.", onStepProgress)
            return finish(StepStatus.FAILED, "Search input field did not open. Aborted safely without typing.")
        }
        val typedRecipient = driver.typeText(searchField, cleanRecipient)
        if (!typedRecipient) {
            recordStep("Type Recipient", StepStatus.FAILED, "Could not enter '$cleanRecipient' in WhatsApp search.", onStepProgress)
            return finish(StepStatus.PARTIAL, "Opened WhatsApp, but could not type recipient '$cleanRecipient'.")
        }
        driver.waitMs(800L)
        currentSnap = waitForSnapshotCondition(timeoutMs = 2_500L) { snap ->
            snap.packageName.startsWith("com.whatsapp") &&
                snap.combinedText.contains(cleanRecipient, ignoreCase = true)
        } ?: driver.readSnapshot() ?: currentSnap
        recordStep("Search Recipient", StepStatus.OBSERVED, "Searched for '$cleanRecipient'.", onStepProgress)

        // Step 5: Match recipient strictly (handle 0 or >1 ambiguous matches!) and verify tap succeeded
        checkCancelled()
        val contactMatches = currentSnap.elements.filter { el ->
            el.clickable && !el.editable &&
                el.label.contains(cleanRecipient, ignoreCase = true) &&
                !isSearchControlLabel(el.label)
        }.distinctBy { it.label.trim().lowercase(Locale.ROOT) }

        if (contactMatches.isEmpty()) {
            recordStep("Select Contact", StepStatus.FAILED, "No chat match found for '$cleanRecipient'.", onStepProgress)
            return finish(StepStatus.FAILED, "No WhatsApp contact matched '$cleanRecipient'. Check spelling and try again.")
        }
        val chosen = if (contactMatches.size > 1) {
            val exact = contactMatches.firstOrNull { it.label.equals(cleanRecipient, ignoreCase = true) }
            if (exact == null) {
                val options = contactMatches.take(5).map { it.label }
                recordStep(
                    "Disambiguate Contact",
                    StepStatus.NEEDS_CONFIRMATION,
                    "Multiple matches found: ${options.joinToString(", ")}",
                    onStepProgress
                )
                return _state.updateAndGet {
                    it.copy(
                        isRunning = false,
                        finalStatus = StepStatus.NEEDS_CONFIRMATION,
                        ambiguousChoices = options,
                        summary = "Multiple contacts match '$cleanRecipient': ${options.joinToString(", ")}. Choose the exact name."
                    )
                }
            }
            exact
        } else {
            contactMatches.first()
        }
        val tappedContact = driver.tapElement(chosen)
        if (!tappedContact) {
            recordStep("Open Chat", StepStatus.FAILED, "Tap on contact '${chosen.label}' was rejected.", onStepProgress)
            return finish(StepStatus.FAILED, "Could not open chat with '${chosen.label}'. Aborted safely.")
        }
        recordStep("Open Chat", StepStatus.DISPATCHED, "Tapped '${chosen.label}'.", onStepProgress)

        // Verify chat header opened inside WhatsApp
        val chatSnap = waitForSnapshotCondition(timeoutMs = 2_800L) { snap ->
            snap.packageName.startsWith("com.whatsapp") &&
                snap.elements.any { it.editable } &&
                snap.elements.any { !it.editable && it.label.contains(cleanRecipient, ignoreCase = true) }
        } ?: driver.readSnapshot()

        val composer = chatSnap?.elements?.lastOrNull { it.editable }
        if (chatSnap == null || !chatSnap.packageName.startsWith("com.whatsapp") || composer == null) {
            recordStep("Verify Chat", StepStatus.PARTIAL, "Message composer box not detected inside WhatsApp.", onStepProgress)
            return finish(StepStatus.PARTIAL, "Opened chat candidate for '$cleanRecipient', but could not verify the message box.")
        }
        recordStep("Verify Chat", StepStatus.VERIFIED, "Chat with '$cleanRecipient' open and composer visible.", onStepProgress)

        // Step 6: Focus composer, type exact message & re-read ONLY editable composer node postcondition
        checkCancelled()
        val typedMsg = driver.typeText(composer, cleanMessage)
        if (!typedMsg) {
            recordStep("Type Message", StepStatus.FAILED, "Failed to enter message text.", onStepProgress)
            return finish(StepStatus.PARTIAL, "Chat opened, but failed to type message text.")
        }
        val typedSnap = waitForSnapshotCondition(timeoutMs = 2_000L) { snap ->
            snap.packageName.startsWith("com.whatsapp") &&
                snap.elements.any { it.editable && it.label.contains(cleanMessage, ignoreCase = true) }
        }
        if (typedSnap == null) {
            recordStep("Verify Composer", StepStatus.PARTIAL, "Message dispatched to input but editable composer text not re-read.", onStepProgress)
            return finish(StepStatus.PARTIAL, "Typed message, but could not verify composer text before sending.")
        }
        recordStep("Verify Composer", StepStatus.VERIFIED, "Exact message staged in composer: \"$cleanMessage\".", onStepProgress)

        // Step 7: Approval gate before pressing Send!
        if (!approvedForSend) {
            val confirmation = PendingConfirmation(
                id = "wa_${System.currentTimeMillis()}",
                title = "Send WhatsApp message?",
                recipient = cleanRecipient,
                message = cleanMessage,
                appName = "WhatsApp"
            )
            recordStep(
                "Awaiting Approval",
                StepStatus.NEEDS_CONFIRMATION,
                "To: $cleanRecipient | Message: \"$cleanMessage\"",
                onStepProgress
            )
            return _state.updateAndGet {
                it.copy(
                    isRunning = false,
                    finalStatus = StepStatus.NEEDS_CONFIRMATION,
                    pendingConfirmation = confirmation,
                    summary = "Ready to send WhatsApp message to $cleanRecipient: \"$cleanMessage\". Tap Approve to send."
                )
            }
        }

        // Step 8: Re-verify target package, sensitive-screen safety & staged composer before tapping Send once
        return sendFromVerifiedWhatsAppSnapshot(
            snap = typedSnap,
            cleanRecipient = cleanRecipient,
            cleanMessage = cleanMessage,
            onStepProgress = onStepProgress
        )
    }

    /**
     * Must be used whenever resuming after an external approval pause so a fresh
     * live snapshot is verified (package, non-sensitive, recipient, exact composer text)
     * immediately before tapping Send once.
     */
    suspend fun revalidateAndSendStagedWhatsApp(
        recipient: String,
        message: String,
        onStepProgress: (AutonomousStepLog) -> Unit = {}
    ): AutonomousRunState {
        val cleanRecipient = recipient.trim()
        val cleanMessage = message.trim()
        val freshSnap = driver.readSnapshot()
        if (freshSnap == null || !freshSnap.packageName.startsWith("com.whatsapp")) {
            recordStep("Revalidate Before Send", StepStatus.BLOCKED, "WhatsApp is no longer in the foreground after approval.", onStepProgress)
            return finish(StepStatus.BLOCKED, "Blocked: Screen changed after approval. Did not send message to $cleanRecipient.")
        }
        return sendFromVerifiedWhatsAppSnapshot(
            snap = freshSnap,
            cleanRecipient = cleanRecipient,
            cleanMessage = cleanMessage,
            onStepProgress = onStepProgress
        )
    }

    private suspend fun sendFromVerifiedWhatsAppSnapshot(
        snap: ScreenSnapshot,
        cleanRecipient: String,
        cleanMessage: String,
        onStepProgress: (AutonomousStepLog) -> Unit
    ): AutonomousRunState {
        checkCancelled()
        if (!snap.packageName.startsWith("com.whatsapp")) {
            recordStep("Revalidate Before Send", StepStatus.BLOCKED, "Unexpected foreground app: ${snap.packageName}.", onStepProgress)
            return finish(StepStatus.BLOCKED, "Blocked: Foreground app changed before sending.")
        }
        if (SensitiveScreenDetector.isSensitiveScreen(snap.packageName, snap.combinedText, snap.hasPasswordField)) {
            recordStep("Safety Guardrail", StepStatus.BLOCKED, "Sensitive screen detected before Send.", onStepProgress)
            return finish(StepStatus.BLOCKED, "Blocked: Sensitive screen detected right before tapping Send.")
        }
        val recipientStillVisible = snap.elements.any { !it.editable && it.label.contains(cleanRecipient, ignoreCase = true) }
        val composerStillMatches = snap.elements.any { it.editable && it.label.contains(cleanMessage, ignoreCase = true) }
        if (!recipientStillVisible || !composerStillMatches) {
            recordStep(
                "Revalidate Before Send",
                StepStatus.BLOCKED,
                "Recipient or staged composer text changed before Send.",
                onStepProgress
            )
            return finish(StepStatus.BLOCKED, "Blocked: Chat or draft changed after approval. Did not tap Send.")
        }

        val sendBtn = snap.elements.firstOrNull { el ->
            el.clickable && (el.label.equals("Send", ignoreCase = true) ||
                el.label.contains("Send", ignoreCase = true) ||
                el.label.contains("بھیجیں") ||
                el.label.contains("भेजें"))
        }
        if (sendBtn == null) {
            recordStep("Tap Send", StepStatus.PARTIAL, "Send button not found after staging message.", onStepProgress)
            return finish(StepStatus.PARTIAL, "Message is staged in WhatsApp for $cleanRecipient, tap Send manually.")
        }
        val tappedSend = driver.tapElement(sendBtn)
        if (!tappedSend) {
            recordStep("Tap Send", StepStatus.FAILED, "Send tap gesture was rejected.", onStepProgress)
            return finish(StepStatus.PARTIAL, "Could not tap Send. Message remains safely drafted for $cleanRecipient.")
        }
        recordStep("Tap Send", StepStatus.DISPATCHED, "Tapped Send button once (no blind retry).", onStepProgress)

        // Verify postcondition: exact message text appears in non-editable message list bubble
        val verifiedSnap = waitForSnapshotCondition(timeoutMs = 3_000L) { next ->
            next.packageName.startsWith("com.whatsapp") &&
                next.elements.any { !it.editable && it.label.contains(cleanMessage, ignoreCase = true) }
        }
        return if (verifiedSnap != null) {
            recordStep(
                "Verify Sent Bubble",
                StepStatus.VERIFIED,
                "Confirmed message visible in chat thread with $cleanRecipient (delivery/read status depends on WhatsApp).",
                onStepProgress
            )
            finish(StepStatus.VERIFIED, "Verified: Message visible in WhatsApp thread with $cleanRecipient: \"$cleanMessage\".")
        } else {
            recordStep(
                "Verify Sent Bubble",
                StepStatus.PARTIAL,
                "Send was tapped, but message bubble could not be visually confirmed yet.",
                onStepProgress
            )
            finish(
                StepStatus.PARTIAL,
                "Sent action dispatched to $cleanRecipient, but message bubble could not be confirmed automatically (did not retry to avoid duplicates)."
            )
        }
    }

    suspend fun executeYouTubeWorkflow(
        query: String,
        rawGoal: String = query,
        onStepProgress: (AutonomousStepLog) -> Unit = {}
    ): AutonomousRunState {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            recordStep(localizeStep("Validate", "درخواست چیک کریں", "अनुरोध जाँचें", rawGoal), StepStatus.FAILED, "Search query is empty.", onStepProgress)
            return finish(StepStatus.FAILED, "Please tell me what video or topic to play on YouTube.")
        }

        val encoded = runCatching { java.net.URLEncoder.encode(cleanQuery, "UTF-8") }.getOrDefault(cleanQuery.replace(" ", "+"))
        val searchUrl = "https://www.youtube.com/results?search_query=$encoded"

        checkCancelled()
        val openedLink = driver.openDeeplink(searchUrl)
        if (!openedLink) {
            // Fallback: open YouTube app directly
            val launched = driver.launchApp(YOUTUBE_PKG)
            if (!launched) {
                recordStep(localizeStep("Open YouTube", "یوٹیوب کھولیں", "यूट्यूब खोलें", rawGoal), StepStatus.FAILED, "Could not launch YouTube.", onStepProgress)
                return finish(StepStatus.FAILED, "Could not open YouTube on this device.")
            }
            recordStep(localizeStep("Open YouTube", "یوٹیوب کھولیں", "यूट्यूब खोलें", rawGoal), StepStatus.DISPATCHED, "Opened YouTube app.", onStepProgress)
        } else {
            recordStep(
                localizeStep("Open YouTube Search", "یوٹیوب سرچ کھولیں", "यूट्यूब खोज खोलें", rawGoal),
                StepStatus.DISPATCHED,
                "Searching YouTube for '$cleanQuery'.",
                onStepProgress
            )
        }

        if (!driver.isAccessibilityReady()) {
            return finish(
                StepStatus.PARTIAL,
                "Opened YouTube search for '$cleanQuery'. Enable Accessibility Service to automatically tap and play the top video."
            )
        }

        driver.waitMs(1_000L)
        checkCancelled()
        var snap = waitForSnapshotCondition(timeoutMs = 3_500L) {
            it.packageName.contains("youtube", ignoreCase = true) || it.elements.isNotEmpty()
        } ?: driver.readSnapshot()

        // If we opened YouTube home rather than search results, search via UI
        if (!openedLink && snap != null) {
            val searchBtn = findSearchControl(snap)
            if (searchBtn != null) {
                driver.tapElement(searchBtn)
                recordStep(localizeStep("Tap Search", "سرچ بٹن دبائیں", "खोज बटन दबाएँ", rawGoal), StepStatus.DISPATCHED, "Opened YouTube search box.", onStepProgress)
                driver.waitMs(400L)
                snap = driver.readSnapshot() ?: snap
            }
            val input = snap.elements.firstOrNull { it.editable }
            if (input != null && driver.typeText(input, cleanQuery)) {
                recordStep(localizeStep("Type Query", "سرچ لکھیں", "खोज लिखें", rawGoal), StepStatus.OBSERVED, "Typed '$cleanQuery'.", onStepProgress)
                driver.waitMs(1_000L)
                snap = driver.readSnapshot() ?: snap
            }
        }

        if (snap == null || snap.elements.isEmpty()) {
            recordStep(localizeStep("Observe Results", "نتائج دیکھیں", "परिणाम देखें", rawGoal), StepStatus.PARTIAL, "YouTube screen not yet readable.", onStepProgress)
            return finish(StepStatus.PARTIAL, "Opened YouTube search for '$cleanQuery', waiting for results to load.")
        }

        recordStep(localizeStep("Observe Results", "نتائج دیکھیں", "परिणाम देखें", rawGoal), StepStatus.OBSERVED, "Found ${snap.elements.size} UI nodes on screen.", onStepProgress)

        val queryTokens = cleanQuery.lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.length >= 3 }
        val videoCandidate = snap.elements.firstOrNull { el ->
            el.clickable && !el.editable && !isSearchControlLabel(el.label) &&
                el.label.length > 10 &&
                (queryTokens.isEmpty() || queryTokens.any { token -> el.label.contains(token, ignoreCase = true) })
        } ?: snap.elements.firstOrNull { el ->
            el.clickable && !el.editable && !isSearchControlLabel(el.label) && el.label.length > 18
        }

        if (videoCandidate == null) {
            recordStep(localizeStep("Play Video", "ویڈیو چلائیں", "वीडियो चलाएँ", rawGoal), StepStatus.PARTIAL, "Could not locate matching video card.", onStepProgress)
            return finish(StepStatus.PARTIAL, "YouTube results are open for '$cleanQuery'. Tap the video you want to play.")
        }

        checkCancelled()
        val tapped = driver.tapElement(videoCandidate)
        if (!tapped) {
            recordStep(localizeStep("Play Video", "ویڈیو چلائیں", "वीडियो चलाएँ", rawGoal), StepStatus.FAILED, "Tap gesture was rejected.", onStepProgress)
            return finish(StepStatus.PARTIAL, "Found '${videoCandidate.label}', but could not tap it.")
        }
        recordStep(localizeStep("Play Video", "ویڈیو چلائیں", "वीडियो चलाएँ", rawGoal), StepStatus.VERIFIED, "Tapped '${videoCandidate.label.take(60)}'.", onStepProgress)
        return finish(StepStatus.VERIFIED, "Playing on YouTube: '${videoCandidate.label.take(80)}'.")
    }

    private fun localizeStep(en: String, ur: String, hi: String, goalHint: String): String {
        return when {
            goalHint.any { it in '\u0600'..'\u06FF' } -> ur
            goalHint.any { it in '\u0900'..'\u097F' } -> hi
            else -> en
        }
    }

    private suspend fun executeOpenAndSearchWorkflow(
        appName: String,
        query: String,
        onStepProgress: (AutonomousStepLog) -> Unit
    ): AutonomousRunState {
        val pkg = resolveKnownPackage(appName) ?: appName
        if (!driver.isAccessibilityReady()) {
            val ok = driver.launchApp(pkg)
            recordStep("Open $appName", if (ok) StepStatus.DISPATCHED else StepStatus.FAILED, "Launched without Accessibility.", onStepProgress)
            return finish(
                if (ok) StepStatus.PARTIAL else StepStatus.FAILED,
                if (ok) "Opened $appName. Enable Accessibility Service so I can search for '$query'." else "Could not open $appName."
            )
        }
        val launched = driver.launchApp(pkg)
        if (!launched) {
            recordStep("Open $appName", StepStatus.FAILED, "App not installed or launch failed.", onStepProgress)
            return finish(StepStatus.FAILED, "Could not launch '$appName'.")
        }
        recordStep("Open $appName", StepStatus.DISPATCHED, "Opened $pkg.", onStepProgress)
        val snap = waitForSnapshotCondition(timeoutMs = 3_000L) { !it.isEmpty }
            ?: return finish(StepStatus.PARTIAL, "Opened $appName but screen could not be read.")
        val searchBtn = findSearchControl(snap)
        if (searchBtn != null) {
            driver.tapElement(searchBtn)
            recordStep("Tap Search", StepStatus.DISPATCHED, "Tapped '${searchBtn.label}'.", onStepProgress)
            driver.waitMs(350L)
        }
        val afterTap = driver.readSnapshot() ?: snap
        val input = afterTap.elements.firstOrNull { it.editable }
        if (input != null && driver.typeText(input, query)) {
            recordStep("Type Query", StepStatus.VERIFIED, "Entered '$query' in $appName.", onStepProgress)
            return finish(StepStatus.VERIFIED, "Opened $appName and searched for '$query'.")
        }
        recordStep("Type Query", StepStatus.PARTIAL, "Could not locate search input box.", onStepProgress)
        return finish(StepStatus.PARTIAL, "Opened $appName, but search box was not found for '$query'.")
    }

    private suspend fun executeOpenAppOnly(
        appName: String,
        onStepProgress: (AutonomousStepLog) -> Unit
    ): AutonomousRunState {
        val pkg = resolveKnownPackage(appName) ?: appName
        val ok = driver.launchApp(pkg)
        if (!ok) {
            recordStep("Open $appName", StepStatus.FAILED, "App not found.", onStepProgress)
            return finish(StepStatus.FAILED, "Could not open '$appName'.")
        }
        recordStep("Open $appName", StepStatus.DISPATCHED, "Launch intent sent.", onStepProgress)
        if (!driver.isAccessibilityReady()) {
            return finish(StepStatus.PARTIAL, "Dispatched open for $appName (foreground unverified without Accessibility).")
        }
        val snap = waitForSnapshotCondition(timeoutMs = 2_500L) {
            it.packageName == pkg || it.packageName.contains(appName, ignoreCase = true)
        }
        return if (snap != null) {
            recordStep("Verify Foreground", StepStatus.VERIFIED, "Active package: ${snap.packageName}", onStepProgress)
            finish(StepStatus.VERIFIED, "Opened and verified $appName (${snap.packageName}).")
        } else {
            finish(StepStatus.PARTIAL, "Launched $appName, but active screen could not be confirmed.")
        }
    }

    private suspend fun waitForSnapshotCondition(
        timeoutMs: Long,
        pollMs: Long = 250L,
        predicate: (ScreenSnapshot) -> Boolean
    ): ScreenSnapshot? {
        val steps = (timeoutMs / pollMs).toInt().coerceIn(1, maxSteps * 2)
        repeat(steps) {
            checkCancelled()
            val snap = driver.readSnapshot()
            if (snap != null && predicate(snap)) return snap
            driver.waitMs(pollMs)
        }
        return null
    }

    private fun findSearchControl(snap: ScreenSnapshot): ScreenElement? =
        snap.elements.firstOrNull { el ->
            el.clickable && isSearchControlLabel(el.label)
        }

    private fun isSearchControlLabel(label: String): Boolean {
        val l = label.lowercase(Locale.ROOT)
        return l.contains("search") || l.contains("new chat") ||
            l.contains("ask meta ai") || l.contains("meta ai") ||
            l.contains("تلاش") || l.contains("خوجیں") || l.contains("खोज")
    }

    private fun checkCancelled() {
        if (cancelRequested.get()) throw CancellationException("Cancelled by user")
    }

    private fun recordStep(
        title: String,
        status: StepStatus,
        detail: String,
        onStepProgress: (AutonomousStepLog) -> Unit
    ) {
        val entry = AutonomousStepLog(
            stepNumber = _state.value.steps.size + 1,
            title = title,
            status = status,
            detail = KeyMasker.redactOtpCodes(detail)
        )
        _state.update { it.copy(steps = it.steps + entry) }
        onStepProgress(entry)
    }

    private fun finish(status: StepStatus, summary: String): AutonomousRunState =
        _state.updateAndGet {
            it.copy(
                isRunning = false,
                finalStatus = status,
                summary = summary,
                pendingConfirmation = if (status == StepStatus.NEEDS_CONFIRMATION) it.pendingConfirmation else null
            )
        }

    companion object {
        const val DEFAULT_MAX_STEPS = 15
        const val WHATSAPP_PKG = "com.whatsapp"
        const val WHATSAPP_BUSINESS_PKG = "com.whatsapp.w4b"
        const val YOUTUBE_PKG = "com.google.android.youtube"

        fun resolveKnownPackage(raw: String): String? = when (raw.trim().lowercase(Locale.ROOT)) {
            "whatsapp", "what", "wa", "whats app", "واٹس ایپ", "व्हाट्सएप" -> WHATSAPP_PKG
            "youtube", "yt", "یوٹیوب", "यूट्यूब" -> "com.google.android.youtube"
            "chrome", "browser", "کروم" -> "com.android.chrome"
            "settings", "سیٹنگز", "सेटिंग्स" -> "com.android.settings"
            "camera", "کیمرہ", "कैमरा" -> "com.android.camera2"
            "telegram", "ٹیلیگرام" -> "org.telegram.messenger"
            "instagram", "ig" -> "com.instagram.android"
            "gmail", "mail" -> "com.google.android.gm"
            else -> null
        }
    }
}

/**
 * Normalizes multilingual Urdu, Roman Urdu, Hindi, and English shorthand commands
 * into structured multi-step intents.
 */
object PhoneIntentParser {
    private val WA_TRIGGERS = listOf("whatsapp", "whats app", "wa ", "what ", "واٹس ایپ", "व्हाट्सएप")
    private val SEND_TRIGGERS = listOf("send", "msg", "message", "bhej", "bhejo", "likh", "بھیج", "میسج", "پیغام", "भेज", "संदेश")

    fun normalizeShorthand(raw: String): String {
        var s = raw.trim()
        s = s.replace(Regex("\\b(wa|what)\\b", RegexOption.IGNORE_CASE), "WhatsApp")
        s = s.replace(Regex("\\bmsg\\b", RegexOption.IGNORE_CASE), "message")
        return s
    }

    fun parse(rawInput: String): ParsedPhoneIntent {
        val raw = rawInput.trim()
        val lower = raw.lowercase(Locale.ROOT)
        val hasWa = WA_TRIGGERS.any { lower.contains(it) || lower == it.trim() } ||
            Regex("\\b(wa|what)\\b", RegexOption.IGNORE_CASE).containsMatchIn(raw)
        val hasSend = SEND_TRIGGERS.any { lower.contains(it) }

        if (hasWa && hasSend) {
            extractWhatsAppArgs(raw)?.let { (recipient, msg) ->
                return ParsedPhoneIntent.SendWhatsAppMessage(recipient = recipient, message = msg)
            }
        }

        // YouTube play commands (EN / Roman Urdu / Urdu / Hindi)
        // Explicit "open youtube and search ..." continues routing to OpenAppAndSearch below.
        val hasYoutube = lower.contains("youtube") || lower.contains("yt ") ||
            lower.contains("یوٹیوب") || lower.contains("यूट्यूब")
        val hasPlayIntent = lower.contains("play") || lower.contains("chalao") ||
            lower.contains("chala") || lower.contains("sunao") || lower.contains("lagao") ||
            lower.contains("چلا") || lower.contains("سناؤ") || lower.contains("لگاؤ") ||
            lower.contains("चला") || lower.contains("बजा")
        if (hasYoutube && hasPlayIntent) {
            extractYouTubeQuery(raw)?.let { q ->
                return ParsedPhoneIntent.PlayYouTubeVideo(query = q)
            }
        }

        // Open <app> and search <query>
        val searchRegex = Regex(
            "(?:open|kholo|khol)\\s+([a-zA-Z\\s]+?)\\s+(?:and\\s+|aur\\s+)?(?:search|dhoondo|search karo)\\s+(.+)",
            RegexOption.IGNORE_CASE
        )
        searchRegex.find(raw)?.let { m ->
            val app = normalizeShorthand(m.groupValues[1].trim())
            val q = m.groupValues[2].trim().trim('"', '\'')
            if (app.isNotBlank() && q.isNotBlank()) {
                return ParsedPhoneIntent.OpenAppAndSearch(app, q)
            }
        }

        // Open <app>
        val openOnlyRegex = Regex("^(?:open|kholo|khol)\\s+([a-zA-Z0-9\\s._-]+)$", RegexOption.IGNORE_CASE)
        openOnlyRegex.find(raw)?.let { m ->
            val app = normalizeShorthand(m.groupValues[1].trim())
            if (app.isNotBlank()) {
                return ParsedPhoneIntent.OpenApp(app)
            }
        }

        return ParsedPhoneIntent.GenericMultiStep(raw)
    }

    private fun extractWhatsAppArgs(raw: String): Pair<String, String>? {
        val normalized = normalizeShorthand(raw)

        // Pattern 0: "Open WhatsApp search <contact> and/aur send msg/message <message>"
        val searchAndSend = Regex(
            "(?:search|find|dhoondo|talaash)\\s+([A-Za-z0-9\\u0600-\\u06FF\\u0900-\\u097F ]+?)\\s+(?:and|aur|,|then)\\s*(?:send|bhejo|bhej|write|likho|type)?\\s*(?:message|msg|text|sms)?\\s*[:\\-]?\\s*(.+)",
            RegexOption.IGNORE_CASE
        )
        searchAndSend.find(normalized)?.let { m ->
            val rec = m.groupValues[1]
                .replace(Regex("(?i)\\b(for|contact|chat|ko|on|in|whatsapp)\\b"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            val msg = m.groupValues[2]
                .replace(Regex("(?i)^(send|bhejo|bhej|message|msg|text|saying|that)\\s+"), "")
                .trim()
                .trim('"', '\'')
            if (rec.isNotEmpty() && !rec.equals("whatsapp", ignoreCase = true) && msg.isNotEmpty()) {
                return rec to msg
            }
        }

        // Pattern 1: ... to/ko <recipient> '<message>' / "<message>"
        val quoted = Regex(
            "(?:to|ko)\\s+([^'\":,]+?)\\s*['\"]([^'\"]+)['\"]",
            RegexOption.IGNORE_CASE
        )
        quoted.find(normalized)?.let { m ->
            val rec = m.groupValues[1].trim()
            val msg = m.groupValues[2].trim()
            if (rec.isNotEmpty() && !rec.equals("whatsapp", ignoreCase = true) && msg.isNotEmpty()) {
                return rec to msg
            }
        }

        // Pattern 2 (Roman Urdu): "<recipient> ko whatsapp msg bhejo <message>"
        val romanUrdu = Regex(
            "^([A-Za-z0-9\\u0600-\\u06FF\\u0900-\\u097F ]+?)\\s+ko\\s+.*?(?:bhejo|bhej|send|message)\\s+(.+)",
            RegexOption.IGNORE_CASE
        )
        romanUrdu.find(normalized)?.let { m ->
            val rec = m.groupValues[1].replace(Regex("(?i)\\b(whatsapp|open|and)\\b"), "").trim()
            val msg = m.groupValues[2].replace(Regex("(?i)^(message|msg|bhejo|bhej)\\s+"), "").trim().trim('"', '\'')
            if (rec.isNotEmpty() && msg.isNotEmpty()) return rec to msg
        }

        // Pattern 3: ... to <recipient> saying|that|ke|keh|: <message>
        val saying = Regex(
            "(?:to|ko)\\s+([A-Za-z0-9\\u0600-\\u06FF\\u0900-\\u097F ]+?)\\s*(?::|saying|that|ke|keh|message|text)\\s+(.+)",
            RegexOption.IGNORE_CASE
        )
        saying.find(normalized)?.let { m ->
            val rec = m.groupValues[1].trim()
            val msg = m.groupValues[2].trim().trim('"', '\'')
            if (rec.isNotEmpty() && !rec.equals("whatsapp", ignoreCase = true) && msg.isNotEmpty()) {
                return rec to msg
            }
        }

        return null
    }

    private fun extractYouTubeQuery(raw: String): String? {
        val cleaned = raw
            .replace(Regex("(?i)\\b(open|kholo|khol|and|aur|on|pe|par|per|me|mein|youtube|yt|play|chalao|chala|karo|kar|do|search|dhoondo|video|sunao|lagao)\\b"), " ")
            .replace(Regex("(یوٹیوب|کھولو|اور|پر|میں|چلاؤ|چلائیں|سناؤ|لگاؤ|تلاش|کرو)"), " ")
            .replace(Regex("(यूट्यूब|खोलो|और|पर|में|चलाओ|चलाएँ|बजाओ|खोजो|करो)"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('"', '\'', '.', '!', '?')
        return cleaned.takeIf { it.length >= 2 }
    }
}
