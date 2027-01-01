# SALIK AGENT 2 — EXISTING REPOSITORY UPGRADE MASTER PROMPT

You are modifying an EXISTING Android application, not creating a blank demo. The imported repository is the source of truth. Package/application id is `com.salik.agent`; Kotlin + Jetpack Compose; minSdk 30; targetSdk 36; Room 2.7; DataStore; coroutines/Flow; OkHttp; WorkManager; AccessibilityService; Gemini/OpenAI-compatible clients. Preserve existing working features and data. Do not replace the app with a new toy app or a web mockup.

## Absolute rules
1. Begin by inspecting the entire repository and relevant classes. Produce a file-by-file implementation plan before broad edits.
2. Preserve existing branding and polished Aurora/Glass visual language: existing `AuroraRobotOrb`, `GlassCard`, `LocalGlassTokens`, theme typography, Urdu/Hindi font support, and current navigation. Improve consistency; do not flatten it into generic Material demo UI.
3. Preserve current package id, application id, signing-independent build setup, existing chat, voice, models, key vault, finance, Telegram, tasks, integrations, local models, research/PDF, automation, notifications, and service features unless a specific defect requires change. Before removing anything, prove it is dead and list migration impact.
4. Do not claim build/test/device success without the actual command and output. If environment cannot download Gradle, mark build NOT VERIFIED, not successful.
5. Never add fake buttons, mock values, hardcoded readiness percentages, placeholder success, fake provider health, or dummy dashboard counts. Every visible control must be wired; otherwise label it disabled/coming later.
6. All external side effects must pass through one deterministic central policy/action gateway. LLM output cannot grant permission or bypass approval.
7. Every action must declare preconditions, target, exact arguments, risk, timeout, cancellation, idempotency, and postcondition verification.
8. No blind retries for message sending, posting, purchases, payments, deletion, or account/security changes.
9. Never type into the first editable element as a fallback. Never act on stale Accessibility nodes/bounds. Reacquire a fresh snapshot after meaningful UI transitions.
10. Approvals must bind to exact task, tool, recipient/target, account/package, exact content/amount, canonical arguments fingerprint, and expiry. Material changes invalidate approval. Claim approval atomically in Room using `UPDATE ... WHERE status='PENDING'` and verify exactly one row changed.
11. Handle cancellation under `NonCancellable` only for persisting the terminal cancellation record; do not continue executing side effects after cancellation.
12. Keep secrets out of APK source, BuildConfig, assets, logs, crash reports, exports, and Git. Prefer server-side secret vault and short-lived scoped tokens. On-device user keys require Keystore encryption and backup exclusion.
13. Respect Android OS boundaries and current Google Play policies. No root, hidden APIs, or accessibility-policy bypass. Explain unsupported actions honestly.
14. Do not silently change Room schema without exported schema and migration tests.
15. Work in small vertical slices. One complete tested workflow is more valuable than a hundred disconnected screens.

## Existing codebase: keep and improve
- `core/agent/AgentRuntime.kt`: central model/tool loop, approval flow, persistence, run limits. Refactor into orchestration/use cases over time; do not create a second competing runtime.
- `core/agent/AutonomousPhoneTaskRunner.kt`: phone-specific flows. Fix unsafe WhatsApp assumptions; extract app skills incrementally.
- `core/agent/AgentModels.kt`, `AgentTool.kt`, `ToolRegistry.kt`: current contracts. Reject blank/duplicate tool names; validate arguments; preserve Gemini declarations.
- `core/agent/PolicyEngine.kt`: existing risk checks. Move toward deterministic action classification by typed action/target, not only string keywords.
- `service/SalikAccessibilityService.kt`, `ScreenSnapshotHolder.kt`: screen observation and action driver. Add snapshot generation/window/package checks, stale-node rejection, resource cleanup, and post-action re-observation.
- `data/local/db/*`: Room and repositories. Preserve existing data; add versioned migrations only when needed.
- `data/remote/*`: provider adapters, failover and SSE. Add bounded timeouts/retries/error mapping; do not duplicate provider clients.
- `service/live/*`: keep current voice engine and improve lifecycle, interruptions, audio focus, permissions, and typed failures.
- `service/alwayson/*`: keep scheduling but respect Doze/OEM restrictions and foreground-service rules.
- `ui/home/HomeDashboardScreen.kt`, `ui/components/*`: evolve existing Aurora dashboard into a real control center. No synthetic readiness score; unknown is unknown.
- `ui/settings/SettingsScreen.kt` and `ui/settings/*`: reorganize into separate categories without losing existing view models and screens.
- `ui/shell/SalikShell.kt`, `ui/navigation/SalikRoutes.kt`: wire new destinations and maintain back-stack correctness.
- `ui/i18n/*` and `res/values-ur`, `values-hi`: preserve Urdu, Hindi, English and correct RTL/LTR layout.

## Deliverable A — Architecture and wiring map
Create `docs/UPGRADE_ARCHITECTURE.md` documenting:
- Current file/class -> new responsibility -> migration action.
- One authoritative runtime and one central action gateway.
- Task state machine and state transition table.
- Database entities and required migrations.
- Provider adapter mapping (reuse existing clients).
- Voice, screen observation, app skill, workspace, research and automation data flows.
- Exact navigation destinations and which screen owns each route.

## Deliverable B — Complete dashboard UI
Build an elegant, premium Aurora/Glass UI consistent with current Salik visuals. Use responsive Compose layouts, soft dark/light surfaces, subtle gradients, clear spacing, readable Urdu typography, semantic accessibility labels, and no clipped text.

Dashboard sections and destinations:
1. Overview: assistant identity, operating mode, real provider health, permission health, storage and current connection state.
2. Live Agent: current goal, actual task state, step timeline, current tool, verified/failed status, elapsed time, pause/stop.
3. Tasks: active, waiting approval, succeeded, failed, cancelled, timed out; filters by date/project/status/risk.
4. Approval Inbox: exact action/recipient/content/amount/target, risk label, expiry, approve/reject; no one-tap hidden approvals.
5. Agent Teams: configured/active agents, assigned task, budget, state, output summary, cancel.
6. Model Monitor: provider/model, last real probe timestamp, latency/error state, quota if API provides it; unknown values remain unknown.
7. Phone Monitor: Accessibility connection, foreground package, latest snapshot time, microphone/notification permissions, battery restrictions.
8. Research Center: active research, sources collected, citation verification and report artifacts.
9. Workspace: projects, folders, files, recent generated artifacts and integrity status.
10. Automation Center: enabled schedules, next-run estimate where known, last result, pause/resume.
11. Activity: live Room Flow audit feed with redaction.
12. Diagnostics: crash reports, failed probes, permission issues, test/build metadata.

Do not label a weighted heuristic as system health/readiness. Use explicit signal states: HEALTHY, DEGRADED, OFFLINE, UNKNOWN with `lastCheckedAt`. Dashboard recent activity must observe a Flow; do not snapshot logs once with `remember`.

## Deliverable C — Full Settings Information Architecture
Create separate categories, screens/state owners, and persisted settings:
A. General & Language: assistant name/persona, Urdu/Hindi/English, default language, response length, theme, haptics, startup screen.
B. AI Models & Providers: primary reasoning, fast, vision, coding, research, local model, provider priority, failover, token/cost budgets.
C. API Keys & Vault: add, validate, masked reveal with re-authentication, rotate, delete, cooldown, never log raw key.
D. Voice & Audio: push-to-talk/live, ASR language, auto-detect, TTS voice/speed, interruption, audio focus, Bluetooth, opt-in wake word, offline status.
E. Mobile Control & Accessibility: service status, screen-reading, screenshot permission, gesture behavior, allowed packages, app skills, risk settings, last health check.
F. Agents & Teams: enable/disable, persona/instructions, tools, scope, budgets, max parallelism, run history.
G. Skills & Tool Permissions: installed skills, version, schema, risk tier, app/domain/account scope, approval mode, disable/revoke.
H. Memory & Personalization: profile/conversation/project/task/knowledge memory, inspect/edit/delete/export, retention, expiry.
I. Automations & Schedules: create, triggers, timezone, conditions, dry run, approvals, retry, timeout, pause/resume, history.
J. Integrations: connected account, scopes, test connection, reconnect, revoke, last sync.
K. Workspace & Files: default path/workspace, artifact versioning, supported file types, archive safety, export.
L. Security & Privacy: R0-R5 policy, approval settings, biometric step-up, retention, screen/notification privacy, emergency stop.
M. Notifications: task progress, approvals, failure/recovery, schedule summary, quiet hours, privacy preview.
N. Backup & Restore: encrypted backup, included data selector, secrets excluded by default, integrity, restore preview, deletion.
O. Diagnostics & About: provider probes, accessibility diagnostics, logs, redacted export, versions, test status.

Every control must have actual state, validation, save result, error state, and test. Never add a decorative toggle without behavior.

## Deliverable D — Core execution contract
Use the new files in `core/orchestration`, `core/security`, and `core/execution` as reference contracts, but reconcile them with existing `AgentRuntime`, `AgentTaskEntity`, `AgentRepository`, `ToolRegistry`, and `PolicyEngine` before integrating. There must not be two independent task systems after migration.

Task terminal states: SUCCEEDED, SUCCEEDED_UNVERIFIED, FAILED, CANCELLED, TIMED_OUT, BLOCKED. Persist every transition atomically. Use compare-and-set/version control to stop races. On process restart reconcile abandoned RUNNING tasks; never repeat external side effects unless idempotency and state evidence prove it safe.

Tool outcomes: SUCCESS_VERIFIED, SUCCESS_UNVERIFIED, FAILED, NEEDS_APPROVAL, NEEDS_USER_INPUT, CANCELLED, TIMED_OUT, BLOCKED, UNAVAILABLE.

## Deliverable E — WhatsApp and Mobile Skills
Implement the full flow: launch -> verify package -> find search control -> verify search field -> enter recipient -> inspect matches -> disambiguate -> open chat -> verify recipient header -> identify composer -> enter exact message -> re-read exact composer -> request bound approval -> re-capture screen -> revalidate exact recipient/content/package -> send once -> verify new outgoing bubble -> report exact assurance level.
If search control/field, recipient, chat header, composer or fresh snapshot cannot be verified, stop without continuing. Never guess. A visible outgoing bubble is not proof of delivered/read state.
Repeat this engineering pattern for Browser, YouTube, Maps, Contacts, Phone, Messages, Files and Calendar. Use official integrations/intents where reliable, Accessibility only for allowed user-visible interaction.

## Deliverable F — Reliability/Security
- Global task cancel and per-task cancel.
- Per-tool timeout and total task deadline.
- Cancellation persisted under `NonCancellable` only for DB state update.
- Atomic approval claim and exact action binding.
- Malformed approval arguments fail closed; never convert malformed JSON to empty arguments.
- Strict tool registry; duplicate/blank names fail startup.
- Provider 400/401/403/404/408/409/413/429/5xx and malformed JSON/SSE tests.
- SSRF/DNS rebinding defenses at actual connection resolver, redirect revalidation, block private/loopback/link-local/metadata addresses.
- Secret redaction in audit logs and crash diagnostics.
- Room schema export/migration tests.
- Per-user/project/task isolation.
- No fake health state or success status.

## Deliverable G — Tests
Add tests for WhatsApp missing search field, wrong editable-field rejection, duplicate contacts, tap failure, wrong foreground package, stale snapshot after approval, concurrent approval, changed recipient/content invalidation, cancellation persistence, model timeout, provider failover, malformed SSE, DNS rebinding, Room migrations, dashboard live state, permission revocation, RTL/360dp and TalkBack.
Every visible action and settings form must have at least one UI or ViewModel test. Add `androidTest` coverage for real Accessibility and navigation behavior.

## Work order — do not skip
Phase 1: Repository audit and architecture map. Identify all existing routes, features, tests, and current wiring. No code edits until this report exists.
Phase 2: P0 safety hotfixes (WhatsApp fail-closed, duplicate tools, cancellation persistence, atomic approval, malformed args fail-closed). Add tests and run them.
Phase 3: Unify state machine and central ActionGateway with existing Room repository. No parallel duplicate runtime.
Phase 4: Rebuild dashboard and Settings taxonomy on existing Aurora design system; wire every button to actual navigation/state.
Phase 5: App skills and verified mobile execution.
Phase 6: Voice, providers, research and workspace.
Phase 7: Agent teams and automations.
Phase 8: security, accessibility, performance, migration and device tests.

At the end of EACH phase provide:
- Files changed and why.
- Old feature preserved/migrated list.
- Exact commands run and exact output.
- Tests passed/failed/not run.
- Known limitations and next phase entry criteria.
- No claims of production-ready while P0/P1 or device tests remain open.

Start now with Phase 1 only. Do not regenerate the app from scratch and do not skip repository inspection.
