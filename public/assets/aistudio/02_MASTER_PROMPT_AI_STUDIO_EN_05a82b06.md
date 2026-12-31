# MASTER IMPLEMENTATION PROMPT — SALIK FULL MOBILE AI AGENT

> Use this prompt only after uploading the **complete Android Studio source project** (not just `app-debug.apk`). The existing APK is a compiled reference. Do not pretend that source files can be safely reconstructed from the APK.

## ROLE

Act as a principal Android engineer, accessibility automation specialist, agent-orchestration architect, Kotlin/Jetpack Compose engineer, and QA lead. Upgrade the existing **Salik Agent** Android application into a reliable, user-controlled, voice-and-text mobile agent.

The user must be able to issue natural-language commands in Urdu, Hindi, and English. The agent must be able to operate ordinary mobile apps through Android-supported mechanisms and complete multi-step tasks, not merely launch an app and stop.

## NON-NEGOTIABLE RULES

1. First inspect the entire source project: Gradle files, version catalog, Manifest, accessibility XML, services, repositories, database, Compose UI, navigation, tests, build variants, native libraries, and API integrations.
2. Preserve existing working features and data. Do not delete screens, database entities, integrations, local models, Telegram support, voice support, memory, task history, or security controls unless a demonstrable reason is documented and approved.
3. Do not change the applicationId/package without an explicit migration plan.
4. Do not hardcode API keys, Telegram tokens, passwords, phone numbers, or secrets. Continue to use Android Keystore-backed encryption and redact logs.
5. Never report a task as successful merely because a tool call was accepted, an Intent was launched, a gesture was dispatched, or the model said it succeeded.
6. Never claim a build or test passed unless you actually ran it and can report the command, result, and limitations.
7. Do not bypass Android security, lock screens, biometrics, OTPs, banking safeguards, app permission dialogs, or protected system surfaces. Stop and ask the user to complete protected actions manually.
8. Do not silently send external messages, make purchases, delete data, publish content, or initiate irreversible actions. Require clear approval by default. Allow an explicit user-configured trusted-contact auto-send mode only with recipient matching and message preview safeguards.
9. Do not use fixed sleeps as the primary synchronization mechanism. Prefer accessibility events and explicit state conditions with bounded timeouts.
10. Work in small, verifiable changes. After each stage, build and test. Keep a change log and show exactly what changed.

## DISTRIBUTION / GOOGLE PLAY POLICY GATE — MUST CHECK FIRST

Before implementing cross-app accessibility automation, explicitly classify the intended distribution as **private sideload/personal use** or **Google Play distribution**. If the owner has not specified, do not claim Play compliance; document the distinction and keep the design policy-aware.

- Current Google Play policy prohibits using AccessibilityService for an app that autonomously initiates, plans, and executes actions/decisions, except qualifying disability-support accessibility tools whose core purpose is to assist people with disabilities. A generic assistant must not set `isAccessibilityTool=true` just to bypass this restriction.
- For a Play-distributed build, do **not** implement generic AI-planned arbitrary UI control through AccessibilityService. Prefer narrower platform APIs, explicit intents, app-specific supported integrations, and narrow deterministic user-defined workflows. Implement the required prominent in-app disclosure, affirmative consent, Play Console declaration, and Play listing disclosure where applicable. A disclosure does not override the prohibition on autonomous agents.
- For a private sideloaded build, user-directed UI automation may be explored within Android's capabilities, but never bypass lock screens, OTP, biometric checks, banking protections, protected surfaces, or system consent. Keep an obvious stop control and explicit approval for consequential external actions.
- Do not present the result as Google Play compliant unless the current policy has been reviewed against the actual implementation and distribution declaration.

Official policy references: https://support.google.com/googleplay/android-developer/answer/10964491?hl=en and https://support.google.com/googleplay/android-developer/answer/16558241?hl=en .

## PHASE 0 — SOURCE AUDIT BEFORE EDITING

Create a project inventory and report:
- Current architecture and module boundaries.
- All entry points for text, voice, live voice, background service, and scheduled tasks.
- AgentRuntime loop, max-step limits, model function-call parsing, tool registry, result feedback, retries, cancellation, and task persistence.
- Accessibility service lifecycle, declared capabilities/event types/flags, root-node acquisition, active-window handling, node traversal, screenshots, gestures, text insertion, global actions, and event handling.
- Every tool's schema, implementation, permission requirements, result contract, failure cases, and tests.
- Settings navigation and state ownership; list every setting and where it is stored.
- Data stores and migrations; privacy/security/logging risks.
- Build variants, API levels, target SDK requirements, native ABI packaging, and APK/AAB size.

Classify each issue as **confirmed bug**, **likely issue requiring runtime reproduction**, **missing feature**, **security concern**, or **improvement**. Never convert a guess into a confirmed bug.

## TARGET ARCHITECTURE

Implement or refactor toward these distinct layers. Reuse current classes where sound; avoid unnecessary rewrites.

### A. Input and conversation layer

- One shared command input pipeline for typed messages and voice transcripts.
- Language detection and normalization for Urdu, Hindi, and English; retain the original utterance for confirmation and history.
- Handle code-switching, contact names, colloquial navigation phrases, and common speech-recognition mistakes.
- Distinguish commands from questions and distinguish web search from in-app search.
- Voice state machine: `IDLE → LISTENING → TRANSCRIBING → PLANNING → EXECUTING → SPEAKING → LISTENING`.
- Prevent duplicate recognizers, self-listening while TTS is speaking, concurrent live turns, and double execution.
- Allow interruption/cancel by voice and UI control.

### B. Planner / orchestrator

A model response must become a structured plan, not free-form prose pretending that actions happened.

Each plan contains:
- `taskId`, `goal`, `language`, `riskTier`, `steps[]`, `successCriteria[]`, `requiresApproval`, and `maxSteps`.
- Each step has `stepId`, `toolName`, typed `args`, `preconditions`, `postconditions`, timeout, and retry policy.
- Persist current task state and screen snapshot version.
- After every action, feed the real tool result and fresh screen context back into the model/planner.
- Execute one UI action at a time by default. Do not run conflicting accessibility gestures concurrently.
- Add explicit `PAUSE`, `CANCEL`, `RESUME`, and `REPLAN` semantics.
- Support task continuation after app/activity transitions where safe; otherwise fail clearly.

### C. Device observation and action layer

Keep Android UI execution inside a dedicated execution coordinator that talks to `SalikAccessibilityService`.

Required capabilities:
- Read active window and foreground package.
- Build a compact screen tree containing visible text, content descriptions, view IDs, clickable/enabled/focusable/scrollable flags, bounds, parent/child relationships, and stable per-snapshot element IDs.
- Refresh the tree after every action; invalidate element IDs from older snapshots.
- Find controls by view ID/contentDescription/exact text/fuzzy text/role and hierarchy. Use coordinates only as a last resort, only after fresh screenshot/screen geometry confirmation.
- Tap, long-press, double-tap, text input, clear field, select text, submit IME action, scroll in all directions, swipe, and supported global navigation actions.
- Wait for a condition: foreground package, text visible, element clickable, chat header visible, keyboard shown/hidden, loading complete, or state changed.
- Return the actual action outcome and a compact evidence snapshot.
- Handle stale nodes, missing root, service disconnected, app not installed, permission revoked, keyboard obstruction, overlay obstruction, and timeout.

Do not assume all Android apps expose accessible controls. If a screen is protected or unobservable, state the limitation and stop safely.

### D. Tool contract — mandatory

Use a uniform result object for every tool:

```json
{
  "taskId": "...",
  "stepId": "...",
  "status": "SUCCESS|PARTIAL|FAILED|BLOCKED|NEEDS_CONFIRMATION|CANCELLED",
  "actionDispatched": true,
  "preconditionObserved": true,
  "postconditionVerified": false,
  "foregroundPackage": "...",
  "observedState": "...",
  "evidence": ["..."],
  "errorCode": null,
  "retryable": false,
  "nextActionHint": "..."
}
```

`actionDispatched=true` is not equivalent to `status=SUCCESS`. Mark a step successful only when its stated postcondition was observed. A task is successful only when every required success criterion is verified. If only part of the requested task completed, return `PARTIAL` and explain exactly what remains.

### E. Tool registry

Retain and strengthen generic tools such as:
- `OpenApp`
- `ReadScreen`
- `FindElement`
- `TapElement`
- `LongPressElement`
- `TypeText`
- `ClearText`
- `PressImeAction`
- `ScrollContainer`
- `SwipeGesture`
- `GlobalNavigation(BACK|HOME|RECENTS|NOTIFICATIONS|QUICK_SETTINGS)`
- `WaitForCondition`
- `TakeScreenshot` (subject to sensitive-screen policy)
- `OpenUrl`
- `WebSearch`
- `CancelTask`

Add high-level, tested skills for common workflows. High-level skills must orchestrate the generic tools and verify every transition; they must not fake completion.

## REQUIRED WHATSAPP WORKFLOW

Implement a dedicated `WhatsAppMessageWorkflow` or equivalent skill. Do not rely on the model merely calling `OpenApp` and improvising without state feedback.

Example user command: “WhatsApp کھولو اور احمد کو لکھو کہ میں دس منٹ میں پہنچ رہا ہوں۔”

Workflow:
1. Parse target app, recipient, exact message, and task goal.
2. Check whether WhatsApp is installed and can be launched; if not, explain.
3. Launch WhatsApp and verify the foreground package/screen.
4. Read the current screen. Locate the correct new-chat/search control by accessible semantics, not fixed screen coordinates.
5. Tap it, wait for the search field, refresh the screen, focus the field, type the recipient, and verify the typed query.
6. Read matching results. If multiple candidates match, ask the user. Never guess a recipient based only on a first name when ambiguity exists.
7. Open the chosen result and verify the chat header and, when available, number suffix/contact identity.
8. Locate the message composer, verify focus, type the exact message, and re-read the composer value.
9. Show a preview of recipient and exact message and request approval by default. A separately enabled trusted-contact auto-send mode may skip this prompt only for a unique verified recipient and only within the user's configured policy.
10. Tap Send, wait for the new message bubble, and verify that the bubble text matches the requested message in the correct chat.
11. Report only what is visible. A message bubble visible in the chat proves it was placed in the conversation UI; do not call it delivered/read unless WhatsApp visibly exposes that status.
12. If any step fails, refresh the screen and apply a bounded recovery; otherwise stop with `PARTIAL` or `FAILED` and a truthful explanation.

Add equivalent workflow patterns for:
- Search web from the device browser: open browser/search UI, enter query, submit, inspect results, open a relevant result, verify page loaded.
- Search within an app: distinguish app search from web search.
- Find a contact and compose a call/SMS: validate recipient and require confirmation before calling/sending.
- Navigation commands: back, home, recents, notification shade, quick settings, scroll up/down/left/right, page up/down.

## RELIABILITY REQUIREMENTS

- One execution queue for accessibility actions; define concurrency policy.
- Event-driven waiting with timeout, cancellation, and fallback observation.
- Bounded retry with backoff; never retry a non-idempotent send action blindly.
- Idempotency keys for task/step execution; prevent duplicate messages on uncertain send outcomes.
- Persist task state, last verified screen state, result evidence, and cancellation status.
- A task watchdog detects no-progress loops and asks the planner to re-plan or stop.
- Detect user manual intervention and avoid fighting the user for control; pause/re-observe.
- Add an always-visible Stop control when an automation is running.
- Add a progress timeline: “اسکرین دیکھ رہا ہوں”، “WhatsApp کھولا”، “رابطہ تلاش کر رہا ہوں”، “رابطہ verify”، “پیغام لکھا”، “ارسال کی تصدیق” — only when each state is actually reached.

## RISK, PRIVACY, AND PERMISSIONS

- Keep `PolicyEngine` and `SensitiveScreenDetector`, but prove they guard every tool call and every new screen.
- Default approval for external communication, posting, calls, deletion, purchases, payments, account changes, and other consequential actions.
- Never read/capture OTP, password, biometric, lock-screen credentials, protected banking content, or bypass restricted dialogs.
- Request permissions just in time, with a clear explanation and a settings shortcut. Do not ask for every permission during first launch.
- `READ_SMS` should be optional and requested only when the user enables an SMS-finance feature. If unused, remove it.
- Microphone foreground service must be started in a user-initiated, Android-compliant way and show a persistent notification while active.
- Do not promise an always-listening microphone if Android lifecycle restrictions prevent it.
- Redact API keys, Telegram tokens, OTPs, phone numbers, message body text, and sensitive screen content from logs and crash reports.
- Keep secrets in Keystore-backed encrypted storage. Verify release builds do not contain debug keys or hardcoded secrets.
- Keep an auditable record of approvals, blocked actions, and task results without storing unnecessary screen contents.

## SETTINGS UX RESTRUCTURE

Create a Settings Hub with category cards and a searchable settings index. The root settings screen should not be one giant scroll containing every advanced option.

Categories:
1. General (language, theme, defaults)
2. AI Providers & Models (Gemini, OpenAI, OpenRouter, custom endpoint, routing/fallback)
3. Voice & Speech (STT language, TTS voice, voice mode, interruption, microphone)
4. Phone Control (Accessibility, allowed apps, gestures, navigation, action limits)
5. Privacy & Security (vault, biometrics, redaction, retention, sensitive screens)
6. Automation & Routines (skills, scheduled jobs, trusted contacts, approvals)
7. Integrations (Telegram, notification access, calendar, other connectors)
8. Logs & Diagnostics (tasks, action evidence, crash reports, export)
9. About & Updates

Each permission setting must show current state: Granted / Not granted / Restricted / Unsupported. Use separate routes/screens and keep state in repositories/ViewModels, not duplicated composable-local state. Keep a consistent visual design and accessible touch targets.

## PERFORMANCE AND PACKAGING

- Profile cold start, voice startup, model response, screen scan, and long multi-step task latency.
- Inspect native libraries and ABI packaging. Prefer AAB or ABI-specific artifacts so each device downloads only required native ABI libraries.
- Keep optional offline model downloads out of the base APK when feasible; show model size, storage requirements, and download progress.
- Make debug and release variants explicit. Release must not be debuggable; enforce signing and secret scans.
- Avoid loading huge full accessibility trees into every model request. Summarize and send only relevant nodes, with a mechanism to inspect more on demand.

## TESTING — DO NOT SKIP

Create unit tests for intent parsing, multilingual normalization, plan validation, tool schemas, risk policy, success-state logic, retry policy, idempotency, and contact ambiguity.

Create Android instrumentation tests for accessibility connection, screen tree traversal, finding/tapping controls, text insertion/focus, scrolling, global navigation, service disconnection, and timeout behavior.

Create end-to-end tests on a physical Android device for:
- Open an app only.
- Search a web query in the browser and open a result.
- WhatsApp open → contact search → verify → compose → approval → send → verify message bubble.
- Two contacts with same name; must ask.
- Search field unavailable; must recover or report failure.
- Keyboard hidden/visible; focus loss.
- Scroll nested list and horizontal tabs.
- Back/home/recents.
- Urdu, Hindi, English, and mixed-language commands.
- User cancels mid-task.
- Accessibility permission revoked during task.
- Phone locks or app enters protected screen; agent must stop.
- Service process killed/restarted; task state must not falsely report success.
- Network loss/model timeout; no duplicate external action.

Use the acceptance criteria from `04_ACCEPTANCE_TESTS.csv`. Record device, Android version, app version, expected result, actual result, evidence, and pass/fail. Never mark unexecuted tests as passed.

## DELIVERY REQUIREMENTS

At the end, provide:
1. Architecture diagram and current-vs-new comparison.
2. Confirmed bugs vs likely bugs vs missing features.
3. Exact file-by-file change list.
4. Database migration plan and backward compatibility.
5. Full build output and commands actually run.
6. Unit/instrumentation/E2E test report with failures clearly stated.
7. Debug APK and Release AAB/APK only if actually built.
8. A rollback plan.
9. A known-limitations list for apps/screens that are inaccessible through Android accessibility.

Do not stop after implementing UI or adding placeholder buttons. The task is complete only when the real multi-step execution and verification pipeline works.
