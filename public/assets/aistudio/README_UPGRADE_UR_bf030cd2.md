# Salik Agent 2 — Upgrade & AI Studio Kit

یہ package موجودہ `Salik_Agent_2-main` source project کے مطابق تیار کیا گیا ہے، نیا blank demo نہیں۔

## اہم فائلیں
- `docs/UPGRADE_MASTER_PROMPT.md` — Google AI Studio کے لیے موجودہ Repository کو مرحلہ وار upgrade کرنے کا مکمل Master Prompt۔
- `docs/STAGED_AI_STUDIO_PROMPTS.md` — ہر Phase کے لیے علیحدہ prompt؛ ایک وقت میں ایک استعمال کریں۔
- `docs/UI_UX_NAVIGATION_SPEC.md` — مکمل Dashboard، Task Center، Approval Inbox، Settings اور responsive UI کی تفصیل۔
- `docs/EXISTING_REPOSITORY_MIGRATION_MAP.md` — موجودہ کلاس/فائل سے نئی architecture کی mapping۔
- `docs/UPGRADE_ACCEPTANCE_TESTS.csv` — بنیادی acceptance tests۔
- `app/src/main/java/com/salik/agent/core/orchestration/` — Task state-machine contract اور coordinator۔
- `app/src/main/java/com/salik/agent/core/security/` — deterministic action risk اور exact approval binding۔
- `app/src/main/java/com/salik/agent/core/execution/` — execution/verification contracts۔
- `app/src/main/java/com/salik/agent/ui/dashboard/AgentControlCenterScreen.kt` — live-data-driven dashboard UI component۔
- `app/src/main/java/com/salik/agent/ui/settings/AgentSettingsHubScreen.kt` — 15-category Settings hub component۔
- `app/src/main/java/com/salik/agent/ui/approvals/ApprovalInboxScreen.kt` — exact-action Approval Inbox UI component۔

## اس ZIP میں کیے گئے محدود source hotfixes
1. WhatsApp workflow میں Search control نہ ملنے، Search tap ناکام ہونے یا Search field شناخت نہ ہونے پر fail-closed behavior؛ arbitrary first editable field میں اب متن نہیں لکھا جائے گا۔ Exact WhatsApp package اور composer identity بھی چیک ہوتے ہیں۔
2. WhatsApp Contact tap، foreground package اور exact composer text کی سخت جانچ۔
3. ToolRegistry میں blank اور duplicate names کو reject کرنا۔
4. AgentRuntime cancellation کو terminal `CANCELLED` task/step کے طور پر persist کرنا۔
5. Room approval decision کو atomic compare-and-set بنانا، double approval race کم کرنا۔
6. Malformed approval JSON کو empty args میں بدلنے کے بجائے fail-closed کرنا۔
7. موجودہ Home Dashboard سے synthetic weighted Readiness Score ہٹانا؛ setup signals دکھانا، اور battery reading unavailable ہونے پر 100% فرض نہ کرنا۔

## بہت ضروری حدود
- یہ **upgrade draft/source scaffold** ہے، مکمل نئی مکمل wired ایپ یا production APK نہیں۔ نئے Dashboard/Settings components موجود ہیں، مگر انہیں موجودہ `SalikShell`, `SalikRoutes`, ViewModels اور AppGraph کے ساتھ AI Studio/Android Studio میں integrate کرنا باقی ہے۔
- `OrchestrationTaskStateMachine` کے لیے production Room CAS adapter اور migration ابھی implement کرنا باقی ہے؛ included in-memory store صرف tests/development کے لیے ہے۔ اسے production persistence نہ سمجھیں۔
- AI Studio/Gradle build اس package میں چلایا نہیں گیا۔ Gradle compile، unit tests، instrumented tests اور حقیقی فون tests لازماً چلائیں۔
- موجودہ Room schema version، migrations اور پہلے سے محفوظ data کو برقرار رکھیں؛ destructive migration نہ ہونے دیں۔

## Google AI Studio میں استعمال
1. اس ZIP کو محفوظ رکھیں اور اصل repository کی private GitHub backup branch بنائیں۔
2. Google AI Studio Build میں Android mode منتخب کریں۔ Add files (+) -> Import from GitHub کے ذریعے موجودہ repository import کریں۔ سرکاری AI Studio documentation میں GitHub import اور native Kotlin/Jetpack Compose workflow موجود ہے۔
3. پہلے `docs/UPGRADE_MASTER_PROMPT.md` دیں اور واضح کہیں کہ صرف Phase 1 Repository audit/map کرے؛ ابھی broad code edits نہ کرے۔
4. پھر `docs/STAGED_AI_STUDIO_PROMPTS.md` سے ایک ایک Phase چلائیں۔ ہر Phase کے بعد diff اور tests دیکھیں، Git checkpoint بنائیں۔
5. ZIP میں شامل نئے Kotlin files کو blindly copy/replace نہ کریں؛ AI Studio سے existing interfaces کے خلاف reconcile اور compile کروائیں۔

## اصل repository کی حفاظت
اصل upload unchanged رہے گا؛ اس ZIP میں صرف ایک working copy اور draft changes ہیں۔ Release signing keys یا حقیقی API secrets اس میں شامل نہ کریں۔
