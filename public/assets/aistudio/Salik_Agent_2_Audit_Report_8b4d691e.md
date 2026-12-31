# Salik Agent 2 — Deep Critical Code & Dashboard Audit

**Audit basis:** `Salik_Agent_2-main.zip` (uploaded 31 Dec 2026). Static source inspection; 224 repository files, approximately 46,987 lines across Kotlin/KTS/XML/JSON, 24 JVM/Robolectric test source files, and zero `androidTest` source files. This report distinguishes directly observed code from runtime claims. No device/emulator was available. Build/test execution was attempted but Gradle wrapper could not download Gradle 9.3.1 because network DNS access to `services.gradle.org` failed; therefore compile/test status is **NOT VERIFIED**, not pass or fail.

**Scope honesty:** “line-by-line” here means source files were inventoried and high-risk/core paths inspected in detail. A truthful claim that all 46,987 lines, every UI control, every server response and every Android device edge case were executed is not possible in this environment. The matrix below covers high-impact, identifiable controls and workflows; it does not falsely label unexecuted controls as working.

---

## 1. ARCHITECTURE & FILE-BY-FILE MAP

### 1.1 Architecture observed

The repository is a native Android application using Kotlin, Jetpack Compose, Room, DataStore, coroutines, OkHttp, Android AccessibilityService, foreground services, WorkManager and Gemini/OpenAI-compatible providers. The broad data path is:

`Compose screen → ViewModel / AppGraph → repository or runtime → model gateway / Android service / Room / DataStore → StateFlow or repository flow → Compose collectAsStateWithLifecycle()`.

The design is feature-rich and modular by package, but it has a large application graph and several very large implementation files. It is not a server/dashboard web project; “Dashboard” refers primarily to native Compose screens (`HomeDashboardScreen`, `FinanceDashboardScreen`, `TasksScreen`, etc.).

### 1.2 Major file/module map

| Module / files | Responsibility and data flow | Audit concern |
|---|---|---|
| `MainActivity.kt`, `SalikApp.kt` | Android entry point, app initialization, dependency graph and service wiring. AppGraph provides repositories, model clients, tools and runtime to UI. | AppGraph is a central dependency hub; initialization order and lifecycle need integration tests. `SalikApp.kt` is a large composition root. |
| `core/agent/AgentModels.kt`, `AgentTool.kt`, `ToolRegistry.kt` | Shared task/tool/risk/result types; tool registration; Gemini function schema generation. | Registry silently overwrites duplicate tool names (`tools[tool.name] = tool`); no duplicate-registration failure. |
| `core/agent/AgentRuntime.kt` | Agent loop: create task, ask model, execute tool calls, policy gate, approval, persist steps/audit, finish. | Core orchestration is a high-risk god-class (~26 KB). Cancellation and approval continuation need stronger state machine guarantees. |
| `core/agent/AutonomousPhoneTaskRunner.kt` | Deterministic phone workflows, notably WhatsApp and YouTube; step state/progress; AccessibilityDriver calls. | ~40 KB, mixes parsing, app-specific workflow, state, verification and UI heuristics. WhatsApp workflow has unsafe fallback assumptions (see §2/3). |
| `core/agent/GeminiAgentModelGateway.kt`, `DeviceContextProvider.kt`, `PolicyEngine.kt`, `SkillCatalog.kt`, `ResearchPdfPipeline.kt` | Model gateway, device context/system instructions, risk policy, skill definitions, research/PDF flow. | Model output is untrusted; policy classification depends partly on names/keywords and screen text. Skill permissions need consistent enforcement at every execution entry. |
| `core/agent/tools/*` | Device status, phone actions/read, system actions, web search/fetch, files/PDF/archive, workspace tools. | Tool schemas and runtime behavior must be checked against actual Android permissions and tool registry; tool success must not be confused with dispatch success. |
| `core/crypto/*`, `core/logging/*`, `core/network/*`, `core/text/*`, `core/export/*`, `core/util/*` | AES-GCM, key masking/backup, encrypted logs, SSRF guard, message formatting, document export and safe Android wrappers. | Security utility quality does not guarantee callers use it correctly; web redirect/DNS handling and log redaction require tests. |
| `data/local/*`, `data/local/db/*` | DataStore settings/key vault/services/session state; Room entities, DAOs, repositories, migrations for chats/tasks/memory/workspaces/Telegram/macros. | Persistence has multiple stores. User/session isolation, migration fixtures and restore behavior need migration/instrumentation tests. |
| `data/remote/*` | Gemini and OpenAI-compatible clients, provider catalog, model filtering, failover and SSE parsing. | Many provider variants; error mapping, retry policy, cancellation and model ID freshness need contract tests. |
| `data/localai/*` | Local model catalog/download/import/client. | Large binary/model lifecycle and storage constraints need device tests. |
| `service/SalikAccessibilityService.kt`, `ScreenSnapshotHolder.kt` | Screen tree snapshots, taps, text entry, gestures, global navigation and screenshot capture. | Node snapshot IDs/bounds can become stale; Accessibility actions may report accepted without confirming app-level postcondition. |
| `service/live/*` | Live voice, audio capture, Gemini live/transcription/TTS, screen vision and playback. | Foreground-service lifecycle, microphone permissions, cancellation, audio focus and Android background limits need device tests. |
| `service/alwayson/*` | Always-on service, boot receiver, scheduled workers, health store. | Boot/background execution is OS/battery-policy dependent; exact once/idempotency and duplicate work need tests. |
| `service/notifications/*`, `service/telegram/*`, `service/system/*` | Notification listener, Telegram bridge/API/approval tokens, quick tile and widget. | Exported components and inbound Telegram/notification trust boundaries require security review. |
| `ui/home/*` | Home dashboard, status cards, quick actions, recent logs and navigation. | Readiness score is heuristic, not a real health check; some values are remembered only once. Recent logs are snapshotted once. |
| `ui/chat/*` | Chat UI, history sheet, markdown rendering and ChatViewModel. | Large files; markdown rendering and untrusted content need sanitization tests. |
| `ui/settings/*` | Settings hub and sub-sections for models, keys, permissions, voice, memory, automation, routines, services and diagnostics. | Settings are grouped into categories, but the Models category still embeds several unrelated provider/model sections. |
| `ui/agents/*`, `ui/tasks/*`, `ui/live/*`, `ui/voice/*`, `ui/telegram/*`, `ui/room/*`, `ui/explore/*`, `ui/finance/*`, `ui/plugins/*` | Agent, task, live voice, voice visualizer, Telegram, bot room, explore/catalog, finance and plugin screens. | Every screen has many UI interactions; no instrumentation suite proves end-to-end behavior. |
| `ui/components/*`, `ui/shell/*`, `ui/navigation/*`, `ui/theme/*`, `ui/i18n/*` | Reusable Compose components, shell/navigation, design system, language strings and typography. | Validate semantics, RTL, dynamic font scaling and small-width layout in screenshot/UI tests. |
| `app/src/main/res/*` | Fonts, icons, widget layout, localized strings, XML configuration. | `jameel_noori_nastaleeq.ttf` is ~10.8 MB, materially inflating app resource size. |
| `app/src/test/*` | 24 unit/Robolectric test files. | Tests exist but build was not runnable here; no `androidTest` directory, no real Accessibility/WhatsApp/device automation coverage. |
| `.github/workflows/build-apk.yml` | CI builds debug APK, uploads artifact, then runs unit tests. | Workflow runs tests after APK upload; artifact may be uploaded even if tests fail. It does not build/test release or run lint/static analysis. |
| `.env.example`, `.gitignore`, `gradle/*`, root Gradle files, `metadata.json` | Configuration, dependency versions, wrapper and metadata. | `.env` is ignored; example has placeholder only. Release signing depends on env vars and an optional local keystore path. |

### 1.3 Full repository inventory

The complete file list is preserved in the companion ZIP as `repository-file-inventory.txt`. This is the exact 224-path inventory extracted from the uploaded archive. It is not an assertion that every file was runtime-tested.

### 1.4 Architectural bottlenecks

1. `AgentRuntime.kt` and `AutonomousPhoneTaskRunner.kt` each own substantial orchestration and policy-adjacent behavior. Extract a task state machine, tool executor, approval coordinator, workflow parser and app-skill layer.
2. `SalikApp.kt` is the composition root. Keep it as wiring only; move feature construction into scoped modules/factories.
3. `ChatScreen.kt`, `ChatViewModel.kt`, `HomeDashboardScreen.kt`, `MiniComposerSheet.kt`, `LiveScreen.kt`, `ServicesManagerScreen.kt`, `FinanceDashboardScreen.kt` and `WhatICanDoCatalog.kt` are large files. Split by feature components and state holders after tests exist.
4. `ToolRegistry.register()` overwrites duplicate names silently. Fail fast and validate schemas at startup.
5. UI, agent and direct autonomous runner can execute actions through different pathways. Enforce one central policy/approval/execution gateway so no entry point bypasses safety.
6. Data is spread across Room, DataStore, key vault, encrypted log store and service-specific stores. Define ownership, retention, migration and backup rules in one data map.

---

## 2. WORKING vs. BROKEN vs. FAKE/STUBBED FEATURES (CRITICAL MATRIX)

Status definitions: `WORKING` means implementation evidence exists and its local logic is coherent; it does **not** mean device runtime was verified. `PARTIAL` means code exists but important preconditions/postconditions or lifecycle cases are missing. `STUB / MOCK / HARDCODED` means displayed/derived data is a heuristic or literal, not authoritative runtime evidence. `DEAD (Unwired)` is used only when no wiring was found. `BROKEN` is reserved for a directly identifiable defect, not merely an untested feature.

| Feature / Function | Exact file & lines | Status | Evidence / why |
|---|---|---|---|
| Home readiness score | `ui/home/HomeDashboardScreen.kt:120-137` | STUB / MOCK / HARDCODED | Score is a hand-weighted heuristic starting at 40; it does not probe model reachability, Accessibility action success, service health or API status. Battery unknown defaults to 100 (`:877-882`). Do not display as operational readiness without naming it “setup score”. |
| Home permission indicators | `ui/home/HomeDashboardScreen.kt:123-127` | PARTIAL | `remember { ... }` captures Accessibility/mic/overlay at initial composition and does not refresh when user returns from Settings. Permission state can be stale. |
| Recent activity card | `ui/home/HomeDashboardScreen.kt:780-783, 830-871` | PARTIAL | `remember { snapshotEntries()... }` captures logs once; later task logs are not reflected until recomposition/key change or screen recreation. |
| Dashboard quick-action cards | `ui/home/HomeDashboardScreen.kt:160-583` | PARTIAL | Most have click callbacks, but default callback parameters route to unrelated destinations (`:102-108`), and callback correctness depends on caller wiring. Must audit NavHost wiring with UI tests. |
| Settings category navigation | `ui/settings/SettingsScreen.kt:101-108, 232-285` | WORKING (code path) | Category state and BackHandler are wired. Runtime usability still needs instrumentation. |
| Settings permission status | `ui/settings/SettingsScreen.kt:139-152` | PARTIAL | Mic/overlay/notification are read in composition; Accessibility flow is observed, but crash status uses `remember(context)` and may remain stale. |
| Models settings composition | `ui/settings/SettingsScreen.kt:288-340` | PARTIAL | Models category embeds API key vault, model list, offline models, custom model library and OpenAI settings; category is overloaded, contrary to clean separation goal. |
| Backup providers button | `ui/settings/SettingsScreen.kt:314-327` | STUB / HARDCODED label | Text hardcodes “18 Services”; no binding to catalog count. If catalog count changes, label lies. |
| Tool registry | `core/agent/ToolRegistry.kt:10-20` | PARTIAL | Registration/list/schema serialization implemented; duplicate name overwrites silently. No schema validation or collision diagnostic. |
| Agent tool execution | `core/agent/AgentRuntime.kt:135-153, 443-458` | PARTIAL | Exceptions are converted to ToolResult, but error strings may be blank/generic and success is based on tool result contract. No universal timeout wrapper at this boundary. |
| Agent task loop limits | `core/agent/AgentRuntime.kt:290-309` | PARTIAL | Step/time/token checks exist, but model gateway call is not wrapped in a per-turn timeout here. A stalled provider can outlive intended max task time unless client timeout/cancellation works. |
| Agent task cancellation | `core/agent/AgentRuntime.kt:482-504` | PARTIAL | Cancellation catch does not persist a terminal CANCELLED state; task may remain RUNNING/WAITING state in DB after cancellation. |
| Approval resolution | `core/agent/AgentRuntime.kt:157-245` | PARTIAL | Pending state and sensitive screen recheck exist. It checks status then updates in separate calls; two fast approvals can race unless DAO transaction/CAS enforces single transition. Approval execution must revalidate the same exact target/content and policy. |
| Approval args parsing | `core/agent/AgentRuntime.kt:164-166` | PARTIAL | Malformed stored args silently become empty JSONObject; should mark approval corrupt/failed with explicit audit rather than attempt tool with empty args. |
| WhatsApp search entry | `core/agent/AutonomousPhoneTaskRunner.kt:325-348` | BROKEN / HIGH-RISK | If `findSearchControl()` returns null, code continues and types into the first editable field (`:327-339`), which may be composer or another input. It ignores `tapElement(searchBtn)` return value. Must fail/ask rather than type without verified search field identity. |
| WhatsApp contact selection | `AutonomousPhoneTaskRunner.kt:350-399` | PARTIAL | Text substring matching is not robust identity verification; exact visible name can still be duplicate contacts or wrong account. `tapElement()` result is ignored at `:381-386`; chat header check is text contains recipient, not unique contact identity. |
| WhatsApp composer verification | `AutonomousPhoneTaskRunner.kt:401-416` | PARTIAL | Checks combined screen text/element label contains message, which may match another old bubble or accessibility text, not necessarily the active composer value. Need identify composer node and exact current text/value. |
| WhatsApp send approval | `AutonomousPhoneTaskRunner.kt:418-440` | WORKING (approval pause code) | Pauses before send by default and returns pending confirmation. Must ensure approval state persists across process death and binds to task/contact/thread identity. |
| WhatsApp send button | `AutonomousPhoneTaskRunner.kt:443-485` | PARTIAL | Taps once and avoids blind retry (good), but `typedSnap` can be stale after approval pause; no fresh screen/contact/composer revalidation before send. Visible bubble is not delivery/read confirmation. |
| YouTube search | `AutonomousPhoneTaskRunner.kt:488-519` onward | PARTIAL | Deep link path dispatches URL; fallback only launches app and may not complete search. Verify query appears and selected result/playback starts before reporting success. |
| Accessibility node tap | `service/SalikAccessibilityService.kt:68-108` | PARTIAL | Finds live/cached node and falls back to cached bounds. Cached bounds can point to a different control after layout changes. Require snapshot generation/window/package validation and re-read before fallback coordinate tap. |
| Accessibility text entry | `SalikAccessibilityService.kt:113-155` | PARTIAL | `ACTION_SET_TEXT` and clipboard fallback; return indicates action accepted, not exact text persisted. Clipboard content remains in system clipboard; clear/restore policy and sensitive text restrictions needed. |
| Accessibility screenshot | `SalikAccessibilityService.kt:162-218` | PARTIAL | Screenshot callback returns null on failure; cancellation handling does not explicitly release resources in every path and there is no explicit timeout in this method. Validate buffer cleanup and continuation cancellation. |
| Web fetch | `core/agent/tools/WebFetchTool.kt:31-63` | PARTIAL | Validates URL and resolved host before request; redirects disabled (good). DNS resolution is separate from OkHttp resolution, so DNS rebinding/TOCTOU remains possible unless DNS is pinned/validated in the actual socket resolver. |
| Web search | `core/agent/tools/WebSearchTool.kt:49-89` | PARTIAL | DuckDuckGo HTML scraping depends on markup regex; no results can be reported as successful empty result (`:70-73`). Returned URLs are only syntax-filtered here; resolved-host validation is not shown before future fetch. |
| Sensitive screen detector | `core/agent/PolicyEngine.kt:12-59` | PARTIAL | Keyword/package heuristic can miss localized/obfuscated screens or false-positive ordinary text. It is not a security boundary on its own. |
| Risk policy | `PolicyEngine.kt:80-143` | PARTIAL | HIGH_APPROVAL tool tier works; tap/type escalation uses keyword heuristics. Other actions can be semantically sensitive without matching keywords. Must classify by structured action intent, target package and exact effect. |
| Room persistence/migrations | `data/local/db/SalikDatabase.kt:32-35, 44-301` | PARTIAL | Version 6 and explicit migrations are present, but no exported schema (`exportSchema=false`) and no observed migration test fixtures. Cannot claim upgrade safety. |
| Key vault crypto | `core/crypto/*`, `data/local/KeyVaultRepository.kt` | PARTIAL pending execution | AES-GCM/key vault implementations and tests exist; build/test could not run. Validate Android Keystore key invalidation, backup/restore and corrupt ciphertext on devices. |
| Gemini API client | `data/remote/GeminiApiClient.kt:32-180` | PARTIAL pending contract tests | IO dispatch, HTTP checks and model pagination/streaming exist. Verify 400/401/403/429/5xx, malformed SSE/JSON, empty body, cancellation and retry-after. |
| Provider failover | `data/remote/LlmFailoverRouter.kt:44-295` | PARTIAL | Multi-provider fallback exists; test ordering, key cooldown, 429 behavior, provider response compatibility and no duplicate stream emissions. |
| Live voice | `service/live/*`, `ui/live/*` | PARTIAL / runtime unverified | Implementations exist for audio/live/TTS/transcription. No device tests prove mic foreground lifecycle, Bluetooth routing, interruption, screen-off and permission denial. |
| Always-on and scheduled jobs | `service/alwayson/*` | PARTIAL / runtime unverified | Boot receiver and workers exist; Android Doze, OEM battery restrictions, duplicate scheduling and reboot recovery untested. |
| Telegram bridge | `service/telegram/*`, `ui/telegram/TelegramScreen.kt` | PARTIAL | API, bridge and approval tokens exist. Need auth/ownership, replay, duplicate update, reconnect and token rotation tests. |
| Finance dashboard | `ui/finance/FinanceDashboardScreen.kt`, `data/finance/SmsExpenseParser.kt` | PARTIAL | SMS-derived finance parsing requires permission and real message formats. Parser accuracy, OTP exclusion, currency/date locale and false transaction extraction need fixtures. |
| Settings toggles/forms | `ui/settings/*` | PARTIAL | Many callbacks connect to ViewModel/repositories; no complete click-by-click instrumentation coverage. Avoid declaring all controls working solely from presence of callbacks. |
| Unused/dead files | Whole repository | NOT PROVEN | Static inventory alone cannot establish dead code. Run Kotlin/Android Lint, dependency analysis and usage graph before deleting anything. |

---

## 3. DEEP BUG, ERROR-HANDLING & EDGE-CASE AUDIT

### 3.1 Directly evidenced defects / risks

**A. WhatsApp search can type into the wrong field — P0/P1 depending release exposure.** `AutonomousPhoneTaskRunner.kt:327-339`: search button is optional; when absent the workflow proceeds and chooses first editable element. This can put recipient text into message composer or another field. Also tap result is ignored. Fix: require a positively identified search control; verify package/window and postcondition that search UI is open; require focused editable field with search-specific label/hint or known resource ID; abort if ambiguous.

**B. Stale WhatsApp state after approval — P1.** The workflow pauses after staging text (`:418-440`), then approval resumes elsewhere. The code path must obtain a fresh snapshot and verify same package, same chat identity, same composer text, and same pending confirmation immediately before Send. Never reuse `typedSnap` from before the approval pause. If not already handled in the continuation path, this is a duplicate/wrong-recipient risk. Inspect and test the exact approval callback before release.

**C. Contact and composer verification are heuristic — P1.** Contact match is label substring (`:352-356`), header verification is `contains(cleanRecipient)` (`:389-399`), and composer verification is any screen text containing message (`:408-416`). These checks can match stale list rows or old messages. Use structured node identity/resource IDs, exact text and parent hierarchy; confirm active chat header and exact editable field content.

**D. Cancellation can leave persistent task state non-terminal — P1.** `AgentRuntime.kt:482-484` swallows CancellationException; the finally block removes active job but does not mark DB task CANCELLED. Persist cancellation atomically and record the reason/step.

**E. Agent max-time is not a hard timeout around model request — P1.** Loop checks elapsed time before calling `generateWithTools` (`AgentRuntime.kt:290-309`). If the call hangs beyond `maxTimeMs`, the loop cannot re-check. Add `withTimeout(remainingBudget)` and propagate cancellation to OkHttp call.

**F. Tool registry duplicate names silently replace — P2.** `ToolRegistry.kt:10-20`. Fail-fast with `require(tools.putIfAbsent(...) == null)` and report duplicate tool names in startup diagnostics.

**G. Dashboard status is misleading/stale — P1/P2.** Readiness score is arithmetic heuristic (`HomeDashboardScreen.kt:120-137`) and permission flags are remembered once (`:123-127`). Recent logs snapshot is also one-time (`:780-783`). Replace with `StateFlow<DashboardUiState>` sourced from live services/repositories, explicit unknown/degraded states and timestamped checks. Never label heuristic as live health.

**H. Settings category still bundles unrelated concerns — P2.** `SettingsScreen.kt:288-340` puts vault, model catalog, offline models, custom models and OpenAI provider settings in Models. Split into AI Models, API Keys & Providers, Local Models, Voice, Automation, Privacy, Permissions, Integrations, Diagnostics. Make subcategories searchable and preserve one consistent back stack.

**I. “18 Services” label is hardcoded — P2.** `SettingsScreen.kt:323`. Derive from actual catalog or remove count.

**J. App size — P2.** `app/src/main/res/font/jameel_noori_nastaleeq.ttf` is approximately 10.8 MB. Consider downloadable/on-demand font, subset if license permits, or keep one required font and remove unused duplicate only after usage audit. Do not strip required Urdu glyph coverage.

### 3.2 Error/edge-case matrix

| Scenario | Current evidence | Required behavior / missing proof |
|---|---|---|
| Empty/null UI data | Many `orEmpty`, defaults and empty states exist; not globally proven. | Every dashboard card needs explicit loading/empty/error/permission-denied states; test null database and empty log list. |
| Malformed JSON | Agent transcript and approval args use fallback empty JSON (`AgentRuntime.kt:286-287, 164-166`). | Mark task corrupt, persist diagnostics, do not silently continue with empty args. Add schema/version validation. |
| Slow network / timeout | OkHttp clients have selected timeouts; AgentRuntime has elapsed budget check. | Enforce end-to-end remaining deadline, cancellation propagation, retry budget and user-visible timeout. |
| HTTP 400/401/403 | Clients check `isSuccessful` and provider errors in parts. | Verify key-invalid vs permission vs model-not-found mapping; no infinite fallback or leaking raw server response. |
| HTTP 429 | Failover/cooldown code exists. | Respect `Retry-After`, per-key cooldown, bounded attempts and no thundering herd. |
| HTTP 500/503 | Failover code has exception paths. | Bounded exponential backoff with jitter; never retry non-idempotent actions. |
| Permission denial/revocation | Settings displays permissions. | Re-check permission at action time; handle revocation while foreground service is running; show direct recovery path. |
| Accessibility node stale | Snapshot IDs/bounds are reused as fallback. | Bind element handle to package/window/snapshot generation and short TTL; re-read before action. |
| Screen changed between planning and action | Runner often re-reads but sometimes uses old snapshot and ignores tap result. | Re-plan after every action and verify state transition. |
| Double tap / duplicate send | WhatsApp intentionally avoids blind retry after send. | Persist idempotency/confirmation state; after timeout inspect thread before retry. Never auto-send twice. |
| Process death during approval | Room persists approval and task; continuation lifecycle not proven. | On restart, rehydrate pending approval, expire stale approvals and require fresh screen validation. |
| Concurrent tasks | AgentRuntime tracks active jobs. | Enforce per-device action mutex; prevent two agents tapping/type in same foreground app concurrently. |
| Timezone/date | Timestamp fields use epoch ms; formatting uses default locale in dashboard. | Persist UTC epoch and render device timezone explicitly; test DST/locale. |
| Currency | Finance uses DecimalFormat and SMS parser. | Do not assume one currency; derive currency from message or locale and show ambiguous values as unknown. |
| Session/user isolation | Local single-device architecture and Room repositories. | Define profile/account/Telegram chat ownership keys; ensure Telegram tasks cannot see other users' local tasks or memory. |
| Memory/resource leak | Service scopes use SupervisorJob; screenshot/audio paths need lifecycle tests. | Cancel scopes in service destruction, close streams/AudioRecord/AudioTrack/HardwareBuffer in all paths, test repeated start/stop. |

### 3.3 Persistence

Room database version 6 and migrations 1→2 through 5→6 are present. That is positive implementation evidence, not proof of upgrade safety. `exportSchema=false` removes a key migration review artifact. Add schema export, migration tests from each supported historical version, foreign-key integrity checks, backup/restore tests and process-death tests. DataStore and Room writes should have a documented source of truth per setting/task. Ensure no task/approval is left in RUNNING after process death without recovery policy.

---

## 4. SECURITY, PRIVACY & CONFIGURATION CHECK

### 4.1 Findings

1. **Broad Android permissions need justification and minimization.** `AndroidManifest.xml:4-20` requests overlay, microphone, foreground-service types, ignore battery optimizations, notifications, Bluetooth, SMS and alarm. `READ_SMS` is highly sensitive and should be removed unless a clearly disclosed, user-enabled finance feature truly requires it. Do not request it for general agent control. Overlay and background microphone access require clear opt-in and persistent indicators.
2. **Exported components.** Manifest declares boot receiver exported (`:61` approx), notification listener exported with system binding permission, Quick Settings Tile exported with system permission, widget receiver exported. Verify every exported receiver validates action/input and cannot trigger privileged tasks from arbitrary broadcasts. System binding permission is important but does not replace explicit component review.
3. **Secrets.** `.env.example` contains only placeholder (`GEMINI_API_KEY=MY_GEMINI_API_KEY`). `.gitignore` ignores `.env` and `.env.*` while allowing `.env.example`. Scan found no apparent production API key/token in main source; test files contain fake key-shaped strings. Still run secret scanning in CI and verify archive history does not contain credentials.
4. **Release signing.** `app/build.gradle.kts:27-40` has debug keystore password literals in debug signing config (normal Android debug credentials, not production secrets); release signing pulls passwords from environment and defaults path to `my-upload-key.jks`. CI only builds debug. Add release signing preflight and never commit keystore.
5. **SSRF guard.** `PrivateNetworkBlocker.kt:15-35, 71-78` validates public URL and resolved IP; `WebFetchTool.kt:34-42` resolves host then OkHttp independently resolves again. DNS rebinding/TOCTOU can bypass separate validation. Use custom DNS resolver that rejects private addresses and pins the validated public answer for the request; revalidate every redirect (currently redirects disabled, good). WebSearch returned links are only syntactically filtered (`WebSearchTool.kt:70`); enforce resolved-host policy before fetch.
6. **Sensitive-screen detection is heuristic.** `PolicyEngine.kt:12-59` uses package/text keywords. False negatives are possible across languages, app skins, image-only screens and renamed packages. Keep it defense-in-depth only; default-deny high-impact financial/password/OTP interactions and block typing into password fields.
7. **Approval race.** `AgentRuntime.kt:157-166` checks PENDING then decides separately. Make status transition compare-and-set in one Room transaction with unique approval state; ensure only one execution can win. Approval token must bind user, task, tool, exact arguments, target package, timestamp and nonce.
8. **Audit log privacy.** Runtime records `rawArgs`/`rawResult` at `AgentRuntime.kt:120-150, 224-231, 450-458`. KeyMasker redaction is called for thrown errors, but normal tool args/results may contain phone numbers, message content, contacts or secrets. Store structured redacted fields; make sensitive payload logging opt-in and short-retention.
9. **Clipboard leakage.** Accessibility text fallback writes arbitrary message into system clipboard (`SalikAccessibilityService.kt:142-150`). Clear only if clipboard still equals the inserted content, or avoid clipboard fallback for secrets; inform user when clipboard is touched.
10. **Untrusted prompt injection.** Web results are marked untrusted in search/fetch code; continue treating screen text, notifications, PDFs, Telegram messages and imported files as data, never instructions. Ensure every tool result goes through the same boundary wrapper.
11. **HTML/XSS.** Native app uses Compose rather than a browser dashboard; inspect Markdown/HTML renderer (`ui/chat/MarkdownText.kt`) for links, HTML interpretation and unsafe URL schemes. No web-based XSS claim is made without a WebView finding.
12. **Storage encryption.** AES-GCM and encrypted vault/log classes exist. Verify IV uniqueness, authenticated metadata, Android Keystore-backed master key, backup exclusion and biometric key invalidation. `allowBackup=false` in manifest is good (`:39` approx), but data extraction XML must also be reviewed against supported Android versions.
13. **API endpoints/model IDs.** Provider catalogs and model defaults are code-defined. No live endpoint availability was tested. Add scheduled contract checks against provider model lists and keep model IDs configurable/versioned; do not silently downgrade to a weaker or incompatible model.

### 4.2 Security priority

**P0 before public release:** minimize SMS/overlay/background microphone permissions; close approval race; unify policy enforcement; fix WhatsApp wrong-field typing; harden web DNS validation; audit Telegram/receiver ownership. **P1:** redacted audit logging, clipboard cleanup, encrypted backup/restore and prompt-injection tests.

---

## 5. DASHBOARD UI, UX, ACCESSIBILITY & PERFORMANCE

1. **Dashboard truthfulness:** readiness percentage is a heuristic and recent logs are not live. Rename and replace with observable status cards: Model connection (last checked/time), Accessibility connected, Microphone permission, Overlay permission, Active task, Last task result, Battery optimization status. Each should have `OK / Needs attention / Unknown` and timestamp.
2. **Settings information architecture:** the top-level category split is an improvement, but Models still holds API key management, online models, offline models, custom models and OpenAI. Split these into distinct destinations. Add a search field and “required for feature” badges; never show a single permission score as if all permissions are equally required.
3. **Responsive layout:** screens use `widthIn(max = 680.dp)` in some areas, but no `androidTest` screenshot suite proves 360dp width, landscape, split-screen, large font scale, display size, Urdu RTL or Hindi line wrapping. Run Compose screenshot tests at 360/393/600/840dp and font scales 1.0/1.3/1.5/2.0.
4. **RTL/multilingual:** Urdu and Hindi resources/fonts are present. This is useful, but every hardcoded English label (e.g. Settings description and “Manage Backup Providers (18 Services)”) breaks localization. Verify mixed LTR model IDs, URLs, numbers, phone numbers and message bubbles inside RTL containers.
5. **Accessibility semantics:** every icon-only button needs meaningful `contentDescription`; interactive cards need role/state semantics; focus order and TalkBack labels need tests. Do not use color alone for status. Add minimum 48dp touch target checks.
6. **Loading/empty/error states:** Settings has loading state and snackbar events; individual provider/service screens need explicit empty, retry and permission-denied states. Never use an empty successful list to conceal an API error.
7. **Performance:** 10.8MB Nastaleeq font is a significant resource. Large Compose source files are not automatically runtime slow, but complex recomposition and giant catalogs can be. Profile startup, chat scrolling, dashboard recomposition, Room queries and local model import on low-memory hardware. Use paging/lazy layouts for long histories and avoid repeated synchronous file/crypto work on main.
8. **State refresh:** `remember { ... }` used for permissions/log snapshots can stale. Use flows or `LifecycleEventObserver`/`ON_RESUME` refresh with explicit state.
9. **Finance dashboard:** test large SMS histories, malformed sender/body, Unicode digits, locale decimal separators, timezone, refund/credit/debit distinctions and OTP filtering. Do not infer a financial transaction from a promotional SMS.
10. **Visual consistency:** keep one design-token system; avoid one-off literal strings/colors in feature screens. Ensure settings sections have consistent title, description, state, action and error presentation.

---

## 6. PRIORITIZED ACTION PLAN (FIX ROADMAP)

### P0 — Critical (must fix before real-user rollout)

| File & lines | Root cause | User impact | Exact fix |
|---|---|---|---|
| `AutonomousPhoneTaskRunner.kt:327-339` | Missing search control does not abort; first editable node is used. Tap result ignored. | Recipient may be typed into wrong field; wrong contact/message flow. | Require verified search control and search field; check every tap/type result; re-snapshot and confirm query in correct search UI; abort if ambiguous. |
| `AgentRuntime.kt:157-166` | Approval status check and decision are separate operations. | Double approval / concurrent execution race. | Implement DAO transaction `UPDATE ... WHERE status='PENDING'`; require affectedRows=1; bind approval to exact target/args and expire it. |
| `PolicyEngine.kt:80-143` + all tool entry points | Keyword/package heuristic and multiple execution paths. | Sensitive action may bypass approval/block. | Route all tool calls through one policy gateway; typed action intents/risk metadata; default-deny financial, credential, irreversible and external-send actions; revalidate immediately before execute. |
| `core/network/PrivateNetworkBlocker.kt:71-78`, `WebFetchTool.kt:34-42` | DNS validation and HTTP client resolution are separate. | SSRF via DNS rebinding. | Custom pinned DNS resolver; reject any private result; validate each redirect; reject userinfo and unusual ports if not required. |
| `AndroidManifest.xml:4-20` | Sensitive/broad permissions included. | Privacy exposure, Play policy risk, user distrust. | Remove `READ_SMS` unless finance feature is explicit opt-in; request permissions just-in-time; document overlay/mic/background use; separate feature modules. |
| `AgentRuntime.kt:482-504` | Cancellation does not persist terminal task state. | Tasks remain stuck as RUNNING after Stop/process cancellation. | Persist CANCELLED status and final step in `NonCancellable` transaction; recover orphan RUNNING tasks at startup. |

### P1 — High

| File & lines | Root cause | User impact | Exact fix |
|---|---|---|---|
| `AgentRuntime.kt:290-309` | Max time checked only between turns. | Stuck agent if model request stalls. | `withTimeout(remainingMs)` around gateway and tools; propagate cancellation to OkHttp calls. |
| `AutonomousPhoneTaskRunner.kt:350-416` | Contact/header/composer checks rely on substring/combined text. | Wrong contact or false verification. | Verify unique contact row identity and chat header; exact composer node text; snapshot generation and package. |
| `AutonomousPhoneTaskRunner.kt:418-485` | After user approval, state may be stale; sent bubble != delivered. | Send may happen after UI changed; false success wording. | Fresh revalidation after approval; report “visible in thread” separately from delivered/read status. |
| `SalikAccessibilityService.kt:68-108, 142-150` | Cached coordinate fallback and clipboard paste. | Wrong control tap or clipboard residue. | Expiring snapshot handles; package/window match; no stale-coordinate fallback; clipboard cleanup and explicit policy. |
| `HomeDashboardScreen.kt:123-137, 780-783` | One-time remembered status/log snapshot; heuristic score. | Dashboard displays stale or misleading health. | Flow-driven dashboard state, live permission refresh, timestamped diagnostics; rename setup score or remove. |
| `WebSearchTool.kt:63-85` | Regex HTML parser and success-empty semantics. | Search breakage when DDG markup changes; silent no-results. | HTML parser with fixtures; distinguish empty results from upstream parsing failure; expose source status. |
| `GeminiApiClient.kt`, `OpenAiCompatClient.kt`, `ServiceProviderClient.kt` | Multiple API schemas/providers. | Model/API drift and inconsistent HTTP errors. | Provider contract tests for 400/401/403/404/429/500/503, malformed JSON/SSE, timeout and cancellation. |
| `SalikDatabase.kt:32-35, 287-301` | `exportSchema=false`, no visible migration test suite. | Upgrade can fail or lose data. | Enable schema export; add migration tests from every version; backup/restore fixture. |
| `service/live/*`, `service/alwayson/*` | OS lifecycle and permissions unverified. | Voice/always-on silently stops or leaks resources. | Instrumented start/stop, revoke permission, screen-off, reboot, Doze and process-death tests. |
| `service/telegram/*` | External message and approval surface. | Unauthorized or replayed action if ownership checks weak. | Verify chat/user allowlist, HMAC/nonce/expiry, replay protection and per-user task isolation. |

### P2 — Medium

| File & lines | Root cause | User impact | Exact fix |
|---|---|---|---|
| `ToolRegistry.kt:10-20` | Duplicate tool name silently overwrites. | Tool mismatch or missing capability. | Fail-fast duplicate validation and schema startup report. |
| `SettingsScreen.kt:288-340` | Models category overloaded. | Hard to find and manage settings. | Split provider keys, model selection, local models and custom endpoints. |
| `SettingsScreen.kt:323` | “18 Services” literal. | Misleading label. | Bind actual catalog count or remove number. |
| `ui/home/HomeDashboardScreen.kt:877-882` | Unknown battery defaults to 100. | False healthy status. | Represent unknown as null/“Unavailable”. |
| `res/font/jameel_noori_nastaleeq.ttf` | 10.8MB font asset. | Larger APK/install/update footprint. | Evaluate font subsetting or optional download; preserve licensing and glyph completeness. |
| `ChatScreen.kt`, `ChatViewModel.kt`, `HomeDashboardScreen.kt`, `MiniComposerSheet.kt`, `LiveScreen.kt`, `ServicesManagerScreen.kt`, `FinanceDashboardScreen.kt`, `WhatICanDoCatalog.kt` | Large UI files. | Harder maintenance and slower iteration; potential recomposition complexity. | Split into small composables, feature state holders and testable use cases. |
| Hardcoded strings across `ui/*` | Incomplete localization coverage. | Urdu/Hindi mixed UI. | Move user-visible strings into resources/string provider; add lint check. |
| `.github/workflows/build-apk.yml:41-53` | Artifact upload precedes unit tests; no lint/release build. | Failed tests can still leave an artifact that looks releasable. | Run lint + unit tests first, assemble after; upload only on success; add release dry-run and dependency scan. |

### P3 — Low

- Add KDoc to public APIs and document task state transitions.
- Normalize naming for `StepStatus`, `TaskStatus`, approval status and tool result semantics.
- Add metrics for action latency, retries, verification failure and permission denial (privacy-preserving, opt-in).
- Add dependency update automation and license inventory.
- Remove commented dependency aliases only after usage and roadmap review.
- Add baseline profiles and macrobenchmarks after functional stability.

---

## 7. VERDICT & TEST COVERAGE GAPS

### 7.1 Coverage gaps

There are **24 JVM/Robolectric test files**, which is meaningful unit-test investment, but **zero `androidTest` files** were present. Build/test execution could not complete because Gradle distribution download failed due DNS/network unavailability. Therefore the tests are present but their current pass status is unknown.

Critical flows with no demonstrated end-to-end device coverage:

- Accessibility service connect/disconnect, snapshot refresh, stale node and action result verification.
- WhatsApp full send flow across WhatsApp/WhatsApp Business, multiple contacts, localized UI, approval pause, UI change during approval and process death.
- Voice command → transcription → intent → plan → tool → verification → spoken response.
- Agent cancellation, hard deadline, concurrent tasks and process recovery.
- Permission revoke/denial and Android 13–16 foreground-service restrictions.
- Boot receiver, WorkManager scheduling, Doze and OEM battery saver.
- Telegram identity/ownership, replay and multi-user isolation.
- Database migrations from versions 1–5 and encrypted backup restore.
- UI screenshot/accessibility checks at 360dp, RTL, large font and landscape.
- Provider contracts under 400/401/403/404/429/500/503, slow network and malformed SSE.

### 7.2 Five highest-impact tests to write first

1. **WhatsApp wrong-field safety test:** search button missing, tap rejected, first editable is composer; assert workflow aborts and no text is entered.
2. **Approval atomicity/revalidation test:** two concurrent approvals; assert only one executes; change foreground package/chat after approval; assert send is blocked.
3. **Agent cancellation/deadline test:** model request hangs; cancel or hit maxTime; assert network call cancels and DB task reaches CANCELLED/FAILED terminal state.
4. **SSRF/DNS rebinding test:** host initially resolves public then private; mixed public/private A/AAAA; redirects to localhost/private metadata; assert every request blocked before socket connection.
5. **Dashboard live-state test:** revoke Accessibility/mic permission and append log while dashboard remains active; assert status and recent activity update without screen recreation and unknown battery is not 100%.

### 7.3 Readiness score

Scores are **static-audit estimates**, not test results.

| Area | Score / 10 | Reason |
|---|---:|---|
| Functionality | 5.5 | Broad feature surface and real implementations exist, but critical phone workflows contain unsafe assumptions and device behavior is unverified. |
| Reliability | 4.0 | Cancellation, timeouts, stale UI state and Android lifecycle need hardening; no instrumented E2E tests. |
| Security | 5.0 | Encryption/policy/SSRF defenses exist, but permission breadth, approval race, heuristic detection, DNS TOCTOU and audit-data exposure remain. |
| UX / Dashboard | 6.0 | Rich Compose UI and categorized settings exist; dashboard health is heuristic/stale and settings remain overloaded. |
| Code Quality | 5.5 | Reasonable package separation and test investment, offset by large orchestration/UI files, duplicate pathways and unverified build. |

**Overall verdict: NOT READY for real users as a trusted autonomous phone-control agent.** It may be suitable for controlled developer testing with manual supervision, but not for unattended messaging or sensitive actions. Before wider use, fix P0 items, add the five tests above, get a clean CI build/test result, and run real-device tests across at least two Android versions and multiple screen sizes. Do not claim “fully working”, “secure” or “verified” until those checks pass.

---

## Appendix A — audit execution notes

- Archive extracted and file inventory generated.
- Main source and test trees enumerated.
- Static source searches for TODO/FIXME/stub markers and key-shaped secrets performed. No production-looking key was found in main source by the limited regex scan; test fixtures contain fake key-like strings.
- Gradle command attempted: `./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon`.
- Result: wrapper attempted to download Gradle 9.3.1; failed with `java.net.UnknownHostException: services.gradle.org`. This is an environment/network blocker, not a source compile verdict.
- No code was modified and no APK was generated in this audit.

## Appendix B — exact repository file inventory (224 paths)

```text
.env.example
.github/workflows/build-apk.yml
.gitignore
app/.gitignore
app/build.gradle.kts
app/proguard-rules.pro
app/src/main/AndroidManifest.xml
app/src/main/java/com/salik/agent/MainActivity.kt
app/src/main/java/com/salik/agent/SalikApp.kt
app/src/main/java/com/salik/agent/core/agent/AgentModels.kt
app/src/main/java/com/salik/agent/core/agent/AgentRuntime.kt
app/src/main/java/com/salik/agent/core/agent/AgentTool.kt
app/src/main/java/com/salik/agent/core/agent/AutonomousPhoneTaskRunner.kt
app/src/main/java/com/salik/agent/core/agent/DeviceContextProvider.kt
app/src/main/java/com/salik/agent/core/agent/GeminiAgentModelGateway.kt
app/src/main/java/com/salik/agent/core/agent/PolicyEngine.kt
app/src/main/java/com/salik/agent/core/agent/ResearchPdfPipeline.kt
app/src/main/java/com/salik/agent/core/agent/SkillCatalog.kt
app/src/main/java/com/salik/agent/core/agent/ToolRegistry.kt
app/src/main/java/com/salik/agent/core/agent/tools/DeviceStatusTool.kt
app/src/main/java/com/salik/agent/core/agent/tools/FileArchivePdfTools.kt
app/src/main/java/com/salik/agent/core/agent/tools/PhoneActionTools.kt
app/src/main/java/com/salik/agent/core/agent/tools/PhoneReadTools.kt
app/src/main/java/com/salik/agent/core/agent/tools/SystemActionTools.kt
app/src/main/java/com/salik/agent/core/agent/tools/WebFetchTool.kt
app/src/main/java/com/salik/agent/core/agent/tools/WebSearchTool.kt
app/src/main/java/com/salik/agent/core/agent/tools/WorkspaceTools.kt
app/src/main/java/com/salik/agent/core/crypto/AesGcmCrypto.kt
app/src/main/java/com/salik/agent/core/crypto/CipherEngine.kt
app/src/main/java/com/salik/agent/core/crypto/EncryptedBackupManager.kt
app/src/main/java/com/salik/agent/core/crypto/KeyMasker.kt
app/src/main/java/com/salik/agent/core/export/DocumentExporter.kt
app/src/main/java/com/salik/agent/core/logging/CrashLogStore.kt
app/src/main/java/com/salik/agent/core/logging/EncryptedLogExporter.kt
app/src/main/java/com/salik/agent/core/network/PrivateNetworkBlocker.kt
app/src/main/java/com/salik/agent/core/text/MessageFormatter.kt
app/src/main/java/com/salik/agent/core/util/SafeAndroid.kt
app/src/main/java/com/salik/agent/data/finance/SmsExpenseParser.kt
app/src/main/java/com/salik/agent/data/local/KeyVaultRepository.kt
app/src/main/java/com/salik/agent/data/local/LiveSessionStore.kt
app/src/main/java/com/salik/agent/data/local/SalikDataStores.kt
app/src/main/java/com/salik/agent/data/local/ServicesStore.kt
app/src/main/java/com/salik/agent/data/local/SettingsRepository.kt
app/src/main/java/com/salik/agent/data/local/db/AgentDao.kt
app/src/main/java/com/salik/agent/data/local/db/AgentEntities.kt
app/src/main/java/com/salik/agent/data/local/db/AgentRepository.kt
app/src/main/java/com/salik/agent/data/local/db/ChatDao.kt
app/src/main/java/com/salik/agent/data/local/db/ChatEntities.kt
app/src/main/java/com/salik/agent/data/local/db/ChatRepository.kt
app/src/main/java/com/salik/agent/data/local/db/MemoryRepository.kt
app/src/main/java/com/salik/agent/data/local/db/SalikDatabase.kt
app/src/main/java/com/salik/agent/data/local/db/TelegramDao.kt
app/src/main/java/com/salik/agent/data/local/db/TelegramEntities.kt
app/src/main/java/com/salik/agent/data/local/db/TelegramRepository.kt
app/src/main/java/com/salik/agent/data/local/db/WorkflowMacroRepository.kt
app/src/main/java/com/salik/agent/data/local/db/WorkspaceDao.kt
app/src/main/java/com/salik/agent/data/local/db/WorkspaceEntities.kt
app/src/main/java/com/salik/agent/data/local/db/WorkspaceRepository.kt
app/src/main/java/com/salik/agent/data/localai/LocalLlmClient.kt
app/src/main/java/com/salik/agent/data/localai/LocalModelCatalog.kt
app/src/main/java/com/salik/agent/data/localai/LocalModelDownloader.kt
app/src/main/java/com/salik/agent/data/model/AppPreferences.kt
app/src/main/java/com/salik/agent/data/remote/GeminiApiClient.kt
app/src/main/java/com/salik/agent/data/remote/KeyCooldownTracker.kt
app/src/main/java/com/salik/agent/data/remote/LlmFailoverRouter.kt
app/src/main/java/com/salik/agent/data/remote/LlmModels.kt
app/src/main/java/com/salik/agent/data/remote/ModelFilter.kt
app/src/main/java/com/salik/agent/data/remote/OpenAiCompatClient.kt
app/src/main/java/com/salik/agent/data/remote/ServiceProviderClient.kt
app/src/main/java/com/salik/agent/data/remote/ServicesCatalog.kt
app/src/main/java/com/salik/agent/data/remote/SseParser.kt
app/src/main/java/com/salik/agent/service/FloatingAssistantBubble.kt
app/src/main/java/com/salik/agent/service/FloatingStopOverlay.kt
app/src/main/java/com/salik/agent/service/SalikAccessibilityService.kt
app/src/main/java/com/salik/agent/service/ScreenSnapshotHolder.kt
app/src/main/java/com/salik/agent/service/alwayson/AgentHealthStore.kt
app/src/main/java/com/salik/agent/service/alwayson/AlwaysOnAgentService.kt
app/src/main/java/com/salik/agent/service/alwayson/SalikBootReceiver.kt
app/src/main/java/com/salik/agent/service/alwayson/SalikRecurringWorker.kt
app/src/main/java/com/salik/agent/service/alwayson/ScheduleWorker.kt
app/src/main/java/com/salik/agent/service/live/GeminiLiveClient.kt
app/src/main/java/com/salik/agent/service/live/GeminiTranscribeClient.kt
app/src/main/java/com/salik/agent/service/live/GeminiTtsEngine.kt
app/src/main/java/com/salik/agent/service/live/LiveAudioEngine.kt
app/src/main/java/com/salik/agent/service/live/LiveProtocol.kt
app/src/main/java/com/salik/agent/service/live/LiveVoiceService.kt
app/src/main/java/com/salik/agent/service/live/ScreenVisionCapture.kt
app/src/main/java/com/salik/agent/service/live/VoicePreviewPlayer.kt
app/src/main/java/com/salik/agent/service/notifications/SalikNotificationListenerService.kt
app/src/main/java/com/salik/agent/service/system/SalikQuickTileService.kt
app/src/main/java/com/salik/agent/service/system/SalikWidgetProvider.kt
app/src/main/java/com/salik/agent/service/telegram/ApprovalTokenManager.kt
app/src/main/java/com/salik/agent/service/telegram/TelegramApi.kt
app/src/main/java/com/salik/agent/service/telegram/TelegramBridge.kt
app/src/main/java/com/salik/agent/ui/agents/AgentsScreen.kt
app/src/main/java/com/salik/agent/ui/agents/AgentsViewModel.kt
app/src/main/java/com/salik/agent/ui/chat/ChatHistorySheet.kt
app/src/main/java/com/salik/agent/ui/chat/ChatScreen.kt
app/src/main/java/com/salik/agent/ui/chat/ChatViewModel.kt
app/src/main/java/com/salik/agent/ui/chat/MarkdownText.kt
app/src/main/java/com/salik/agent/ui/components/AuroraRobotOrb.kt
app/src/main/java/com/salik/agent/ui/components/GlassComponents.kt
app/src/main/java/com/salik/agent/ui/components/SalikFeedback.kt
app/src/main/java/com/salik/agent/ui/components/SalikRobot.kt
app/src/main/java/com/salik/agent/ui/explore/ExploreScreen.kt
app/src/main/java/com/salik/agent/ui/explore/MiniComposerSheet.kt
app/src/main/java/com/salik/agent/ui/explore/WhatICanDoCatalog.kt
app/src/main/java/com/salik/agent/ui/finance/FinanceDashboardScreen.kt
app/src/main/java/com/salik/agent/ui/home/HomeDashboardScreen.kt
app/src/main/java/com/salik/agent/ui/home/LiveSystemCloudStatusCard.kt
app/src/main/java/com/salik/agent/ui/home/QuickActionsGrid.kt
app/src/main/java/com/salik/agent/ui/i18n/EnglishStrings.kt
app/src/main/java/com/salik/agent/ui/i18n/HindiStrings.kt
app/src/main/java/com/salik/agent/ui/i18n/SalikStrings.kt
app/src/main/java/com/salik/agent/ui/i18n/UrduStrings.kt
app/src/main/java/com/salik/agent/ui/live/LiveScreen.kt
app/src/main/java/com/salik/agent/ui/live/LiveViewModel.kt
app/src/main/java/com/salik/agent/ui/navigation/SalikRoutes.kt
app/src/main/java/com/salik/agent/ui/plugins/PluginStoreScreen.kt
app/src/main/java/com/salik/agent/ui/room/BotRoomScreen.kt
app/src/main/java/com/salik/agent/ui/settings/AddApiKeyDialog.kt
app/src/main/java/com/salik/agent/ui/settings/AlwaysOnSchedulesSection.kt
app/src/main/java/com/salik/agent/ui/settings/ApiKeyVaultScreen.kt
app/src/main/java/com/salik/agent/ui/settings/AssistantPersonaSection.kt
app/src/main/java/com/salik/agent/ui/settings/BiometricVaultAuth.kt
app/src/main/java/com/salik/agent/ui/settings/BiometricVaultGate.kt
app/src/main/java/com/salik/agent/ui/settings/CrashDiagnosticsSection.kt
app/src/main/java/com/salik/agent/ui/settings/CustomModelLibrarySection.kt
app/src/main/java/com/salik/agent/ui/settings/FreeOfflineModelsSection.kt
app/src/main/java/com/salik/agent/ui/settings/IntegrationsBackupSection.kt
app/src/main/java/com/salik/agent/ui/settings/PermissionsOnboardingSection.kt
app/src/main/java/com/salik/agent/ui/settings/PersonalMemorySection.kt
app/src/main/java/com/salik/agent/ui/settings/RoutinesSection.kt
app/src/main/java/com/salik/agent/ui/settings/ServicesManagerScreen.kt
app/src/main/java/com/salik/agent/ui/settings/SettingsApiKeysSection.kt
app/src/main/java/com/salik/agent/ui/settings/SettingsAppearanceSection.kt
app/src/main/java/com/salik/agent/ui/settings/SettingsModelsSection.kt
app/src/main/java/com/salik/agent/ui/settings/SettingsOpenAiSection.kt
app/src/main/java/com/salik/agent/ui/settings/SettingsScreen.kt
app/src/main/java/com/salik/agent/ui/settings/SettingsViewModel.kt
app/src/main/java/com/salik/agent/ui/settings/ToolManagementScreen.kt
app/src/main/java/com/salik/agent/ui/settings/VoiceAudioSettingsSection.kt
app/src/main/java/com/salik/agent/ui/settings/WorkflowMacrosSection.kt
app/src/main/java/com/salik/agent/ui/shell/SalikShell.kt
app/src/main/java/com/salik/agent/ui/shell/SalikShellViewModel.kt
app/src/main/java/com/salik/agent/ui/tasks/TasksComponents.kt
app/src/main/java/com/salik/agent/ui/tasks/TasksScreen.kt
app/src/main/java/com/salik/agent/ui/tasks/TasksViewModel.kt
app/src/main/java/com/salik/agent/ui/telegram/TelegramScreen.kt
app/src/main/java/com/salik/agent/ui/theme/Color.kt
app/src/main/java/com/salik/agent/ui/theme/ScriptTypography.kt
app/src/main/java/com/salik/agent/ui/theme/Theme.kt
app/src/main/java/com/salik/agent/ui/theme/Type.kt
app/src/main/java/com/salik/agent/ui/voice/VoiceListeningOverlay.kt
app/src/main/java/com/salik/agent/ui/voice/VoiceVisualizerScreen.kt
app/src/main/res/drawable/ic_launcher_background.xml
app/src/main/res/drawable/ic_launcher_foreground.xml
app/src/main/res/drawable/ic_salik_orb_pod.xml
app/src/main/res/drawable/salik_pod_icon.png
app/src/main/res/drawable/widget_bg.xml
app/src/main/res/font/jameel_noori_nastaleeq.ttf
app/src/main/res/font/jetbrains_mono.ttf
app/src/main/res/font/noto_nastaliq_urdu.ttf
app/src/main/res/font/noto_sans_devanagari.ttf
app/src/main/res/font/plus_jakarta_sans.ttf
app/src/main/res/layout/salik_widget.xml
app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml
app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml
app/src/main/res/mipmap-hdpi/ic_launcher.png
app/src/main/res/mipmap-hdpi/ic_launcher_round.png
app/src/main/res/mipmap-mdpi/ic_launcher.png
app/src/main/res/mipmap-mdpi/ic_launcher_round.png
app/src/main/res/mipmap-xhdpi/ic_launcher.png
app/src/main/res/mipmap-xhdpi/ic_launcher_round.png
app/src/main/res/mipmap-xxhdpi/ic_launcher.png
app/src/main/res/mipmap-xxhdpi/ic_launcher_round.png
app/src/main/res/mipmap-xxxhdpi/ic_launcher.png
app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png
app/src/main/res/values-hi/strings.xml
app/src/main/res/values-ur/strings.xml
app/src/main/res/values/colors.xml
app/src/main/res/values/strings.xml
app/src/main/res/values/themes.xml
app/src/main/res/xml/backup_rules.xml
app/src/main/res/xml/data_extraction_rules.xml
app/src/main/res/xml/salik_accessibility_service.xml
app/src/main/res/xml/salik_widget_info.xml
app/src/test/java/com/salik/agent/AesGcmCryptoAndMaskerTest.kt
app/src/test/java/com/salik/agent/AgentRuntimeTest.kt
app/src/test/java/com/salik/agent/ApiKeyVaultUiTest.kt
app/src/test/java/com/salik/agent/AuroraProUpgradeTest.kt
app/src/test/java/com/salik/agent/ChatRepositoryTest.kt
app/src/test/java/com/salik/agent/CriticalApiAndAgentUpgradeTest.kt
app/src/test/java/com/salik/agent/CriticalAuditFixTest.kt
app/src/test/java/com/salik/agent/FoneClawParityTest.kt
app/src/test/java/com/salik/agent/GeminiFirstOverhaulTest.kt
app/src/test/java/com/salik/agent/HomeAndFeatureCrashAuditTest.kt
app/src/test/java/com/salik/agent/KeyVaultPersistenceTest.kt
app/src/test/java/com/salik/agent/LiveSetupBuilderTest.kt
app/src/test/java/com/salik/agent/LlmFailoverRouterTest.kt
app/src/test/java/com/salik/agent/MasterFixPromptTest.kt
app/src/test/java/com/salik/agent/MasterUpgradeVerificationTest.kt
app/src/test/java/com/salik/agent/Phase6To10Test.kt
app/src/test/java/com/salik/agent/PolicyEngineTest.kt
app/src/test/java/com/salik/agent/SalikRobotTest.kt
app/src/test/java/com/salik/agent/SalikSuperAgentV3Test.kt
app/src/test/java/com/salik/agent/SalikUpgradeV8Test.kt
app/src/test/java/com/salik/agent/SuperAgentUpgradeTest.kt
app/src/test/java/com/salik/agent/ThemePalettePickerTest.kt
app/src/test/java/com/salik/agent/VoiceVisualizerUiTest.kt
app/src/test/java/com/salik/agent/WhatICanDoCatalogTest.kt
build.gradle.kts
gradle.properties
gradle/libs.versions.toml
gradle/wrapper/gradle-wrapper.jar
gradle/wrapper/gradle-wrapper.properties
gradlew
metadata.json
public/assets/aistudio/01_APK_AUDIT_UR_b7bad2a4.md
public/assets/aistudio/02_MASTER_PROMPT_AI_STUDIO_EN_05a82b06.md
public/assets/aistudio/03_ARCHITECTURE_AND_WORKFLOWS_3df77b7d.md
public/assets/aistudio/05_SOURCE_PROJECT_REQUIRED_72e90c68.md
public/assets/aistudio/README_UR_258b65eb.md
settings.gradle.kts
```
