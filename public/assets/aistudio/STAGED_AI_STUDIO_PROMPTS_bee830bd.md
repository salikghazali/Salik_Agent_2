# STAGED PROMPTS — paste one at a time after the master prompt

## Phase 1 — Repository map only
Inspect every source directory, app entry point, navigation graph, AppGraph, Room entities/DAOs, current task runtime, tools, services, dashboard/settings, tests, build variants and permissions. Produce a migration map. Do not modify code yet. Identify duplicate execution pathways and every existing feature that must be preserved.

## Phase 2 — P0 safety hotfixes
Implement fail-closed WhatsApp Search detection (no arbitrary editable fallback), check every tap result, verify WhatsApp package at every step, verify exact composer value only, reject stale snapshots, make approval claim atomic in Room, bind approval to canonical exact arguments/recipient/content/target and expiry, fail closed on malformed approval JSON, persist CANCELLED under NonCancellable, and reject duplicate/blank tool registrations. Add unit tests for each. Do not redesign UI in this phase.

## Phase 3 — One durable runtime
Refactor existing AgentRuntime incrementally into task state machine, planner/router, policy/approval coordinator, executor and verifier. Reuse existing AgentRepository and Room tables where possible. Where schema changes are essential, export schemas and add explicit migrations plus migration tests. Remove duplicate state only after compatibility migration. Add process-death reconciliation and idempotency protection.

## Phase 4 — Dashboard
Evolve current HomeDashboardScreen; do not build a separate fake dashboard. Preserve AuroraOrb/Glass style. Replace weighted readiness score with individual live health signals and last-check timestamps. Make recent activity Flow-backed. Add active task timeline, approvals, agent team monitor, provider health, mobile permission health, workspace and automation panels. Wire each card to its actual destination and test it.

## Phase 5 — Settings
Split SettingsScreen into 15 categories: General & Language; Models & Providers; Keys/Vault; Voice & Audio; Mobile Control; Agents & Teams; Skills & Permissions; Memory; Automations; Integrations; Workspace; Security & Privacy; Notifications; Backup & Restore; Diagnostics. Reuse current ViewModels/repositories; no new independent settings store. Every setting needs save/validation/error/loading state and tests.

## Phase 6 — Verified mobile skills
Implement AppSkill interface and screen snapshot versioning. First complete WhatsApp and test on real device, then Browser, YouTube, Maps, Contacts, Messages, Files and Calendar. Each skill must observe, plan, perform one action, reacquire snapshot, verify, and recover or ask. Never blind retry external side effects.

## Phase 7 — Voice and providers
Unify text and voice into the same Orchestrator. Keep LiveVoiceService where sound; improve lifecycle, permission denial, interruption, audio focus, cancellation, language detection, transcript correction and truthful progress. Reuse Gemini/OpenAI-compatible clients through one ModelGateway and add provider contract tests.

## Phase 8 — Agents, research, workspace, automations
Add bounded specialist delegation; evidence ledger/citations; verified document artifact pipeline; user-controlled memory; idempotent schedules and workflow controls. Each capability must have permission manifest, budget, tests and dashboard status.

## Phase 9 — release readiness
Run build, lint, unit, migration, Robolectric, instrumented tests, security scans, dependency/SBOM checks and real-device matrix. Fix all P0 and core P1. Export debug APK only for developer testing; release signing uses secure CI secrets. Produce a truthful release report.
