# EXISTING REPOSITORY MIGRATION MAP

**Source:** `Salik_Agent_2-main.zip` (224 repository paths; 24 JVM/Robolectric test files in the audit inventory). Package: `com.salik.agent`. This document is based on the existing source inventory and audit findings, not on a successful Gradle build or real-device test.

| Existing file/group | Keep / change | Required migration |
|---|---|---|
| `MainActivity.kt`, `SalikApp.kt` | Keep | Keep entry point and composition root; reduce `SalikApp` to wiring as modules grow. |
| `core/agent/AgentRuntime.kt` | Keep and refactor | It is the existing authoritative orchestrator. Do not create a parallel runtime; extract state machine, approval coordinator, executor and verifier incrementally. Persist CANCELLED; add per-call timeouts and CAS approvals. |
| `core/agent/AutonomousPhoneTaskRunner.kt` | Keep short-term; split | Move app-specific behavior into Skills. Critical: fail closed when WhatsApp search control/field is absent; no first-editable fallback; verify package/taps/composer and refresh after approval. |
| `core/agent/AgentModels.kt`, `AgentTool.kt` | Keep | Evolve typed outcome/risk/state contracts without breaking current Gemini tool serialization. |
| `core/agent/ToolRegistry.kt` | Fix | Reject blank and duplicate names; add schema validation and deterministic registry listing. |
| `core/agent/PolicyEngine.kt` | Keep and strengthen | Typed action targets and deterministic risk classification; keyword heuristics are additional signals, not final security boundary. |
| `core/agent/GeminiAgentModelGateway.kt` | Keep | Provider-neutral model gateway interface; normalize model response/tool errors. |
| `core/agent/tools/*` | Keep | Add descriptors, schemas, timeouts, permission scopes, idempotency and verification contracts. |
| `service/SalikAccessibilityService.kt`, `ScreenSnapshotHolder.kt` | Keep | Add snapshot generation/window identity, stale node rejection, post-action reread, clipboard cleanup, screenshot lifecycle handling. |
| `service/live/*` | Keep | Improve foreground service state, mic indicator, VAD/ASR/TTS interruption, audio focus, cancellation and error states. |
| `service/alwayson/*` | Keep | Reconcile WorkManager/boot scheduling, idempotency and OEM/Doze constraints; no exact-time guarantee. |
| `data/local/db/*` | Keep | Existing Room database is versioned. Any new task/approval columns or entities require schema export + explicit migrations + tests. Never destructive fallback migration. |
| `data/remote/*` | Keep | Reuse existing Gemini/OpenAI-compatible clients and failover router; add contracts for 400/401/403/404/408/429/5xx/SSE and cancellation. |
| `core/crypto/*`, `KeyVaultRepository.kt` | Keep | Reuse Keystore-backed vault; ensure no plaintext secrets in logs, BuildConfig, backups or crash reports. |
| `core/network/PrivateNetworkBlocker.kt`, `WebFetchTool.kt` | Fix | DNS validation must bind to actual connection resolution; redirects revalidated; block loopback/private/link-local/metadata addresses. |
| `ui/home/HomeDashboardScreen.kt` | Redesign incrementally | Remove synthetic readiness score; use live provider, permission and service health with timestamps; logs from Flow; wire cards. |
| `ui/settings/SettingsScreen.kt` and `ui/settings/*` | Reorganize | Split categories but reuse existing ViewModels/repositories. Models category currently overloads keys, models and local models. |
| `ui/shell/SalikShell.kt`, `ui/navigation/SalikRoutes.kt` | Evolve | Add route destinations only after their screens and ViewModels are wired; preserve back behavior and existing tabs. |
| `ui/chat/*`, `ui/live/*`, `ui/voice/*` | Keep | Preserve existing chat and live voice UI; connect them to one task/permission layer. |
| `ui/i18n/*`, `res/values-ur`, `values-hi`, fonts | Keep | Complete missing strings; verify Urdu RTL/Hindi/English and large font. Evaluate 10.8MB Nastaleeq font optimization without losing glyphs/licensing. |
| `app/src/test/*` | Keep and expand | Existing 24 JVM/Robolectric test files; audit found no `androidTest` source set. Add instrumented accessibility/navigation and real-device tests. |
| `.github/workflows/build-apk.yml` | Fix | Run lint/tests before uploading artifacts; upload only on success; add release build dry-run, dependency and secret scans. |

## Recommended migration order
P0 safety hotfixes -> central state/approval/action contract -> Room persistence adapter -> app skills -> dashboard and settings -> voice/research/workspace -> teams/automation -> release validation.

Do not migrate all 224 files in a single AI Studio turn. Keep a Git checkpoint after every phase.
