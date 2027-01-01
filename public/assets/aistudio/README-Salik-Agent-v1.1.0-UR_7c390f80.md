# Salik Agent — v1.1.0 (Upgrade Build)

یہ پیکج آپ کے ریپوزیٹری `salikghazali/Salik_Agent_2` کے **تازہ ترین کامیٹ** (`eb9bd54`) اور آپ کے دیے گئے upgrade kit کے ملاپ سے بنا ہے۔
 APK کی اصل build اور 173 unit tests اس ماحول میں چلائے گئے ہیں۔

## فائلیں

| فائل | کیا ہے |
|---|---|
| `Salik-Agent-v1.1.0-debug.apk` | انسٹال کرنے کے لیے ایپ (debug build, versionCode 2, versionName 1.1.0) |
| `Salik-Agent-2-v1.1.0-source.zip` | مکمل اپ گریڈ شدہ سورس کوڈ (Android Studio میں کھولیں) |
| `Salik-Agent-2-v1.1.0-upgrade.patch` | آپ کے GitHub HEAD کے مقابلے میں تبدیلیوں کا git patch — `git apply` سے اپنے ریپوزیٹری پر لگائیں |

## انسٹال کرنا

1. پیکج: `com.salik.agent` · Android 11 یا اس سے اوپر (minSdk 30) · صرف **arm64** فون۔
2. یہ APK ایک نئی debug key سے سائن ہے۔ اگر فون پر پہلے سے GitHub Actions کا build لگا ہے تو اس کی signature مختلف ہوگی —
   پہلے پرانا ایپ **uninstall** کریں، پھر یہ install کریں (uninstall سے پرانا ڈیٹا حذف ہو جاتا ہے)۔
3. پہلی بار کھولنے پر Settings → API Keys & Secrets Vault میں اپنی Gemini key ڈالیں، پھر Permissions آن کریں۔

## اس ورژن میں نیا کیا ہے

- **Home dashboard**: مصنوعی "Readiness Score" ہٹا کر الگ الگ حقیقی سیٹ اپ سگنل؛ live **Active Task** کارڈ (_goal، مرحلہ، موجودہ ٹول، ہر ٹاسک کا Stop، Stop all)؛
  **Approvals waiting** کا پیش نظر اور सीधा Review راستہ۔ Accessibility کی حالت اب live ہے — اجازت واپس لینے پر اسکرین بغیر کھولے اپ ڈیٹ ہوتی ہے۔
- **Approval Inbox** (نیا اسکرین): منظوری سے پہلے مکمل کارروائی، ٹول، ہدف، مواد، خطرے کا درجہ، درخواست کا وقت اور **ختم ہونے کا وقت** دکھایا جاتا ہے؛
  اصلی دلائل صرف دبانے پر اور راز چھپا کر دکھائے جاتے ہیں۔ منظوری صرف اسی مکمل کارروائی کے لیے ہے۔
- **منظوری کی میعاد**: ہر منظوری 15 منٹ کے لیے ہے۔ میعاد ختم ہونے پر اقدام کبھی نہیں چلتا اور ٹاسک `TIMED OUT` ہو جاتا ہے (Resume سے دوبارہ چلایا جا سکتا ہے)۔
- **ہر ٹاسک کا Cancel**: چل رہے ٹاسک اور منظوری کے منتظر ٹاسک دونوں روکے جا سکتے ہیں؛ منسوخ ٹاسک کی منظوریاں بھی ختم ہو جاتی ہیں۔
- **App دوبارہ کھلنے پر**: پچھلی بار ادھورا چھوڑا گیا ٹاسک خود بخود "Interrupted" نشان لگ کر بند ہو جاتا ہے — کوئی بیرونی کارروائی دوبارہ نہیں چلائی جاتی۔
- **WhatsApp محفوظ تر**: متن صرف اس فیلڈ میں لکھا جاتا ہے جس کی شناخت یقینی طور پر WhatsApp کا Search یا composer ہو؛
  کوئی نامعلوم فیلڈ کبھی استعمال نہیں ہوتی۔ Draft بدلنے پر Send نہیں ہوتا۔
- **Settings کی 15 زمرہ جات**: General & Language · AI Models & Providers · API Keys & Vault · Voice & Audio · Mobile Control · Agents & Teams · Skills & Tool Permissions ·
  Memory · Automations & Schedules · Integrations · Workspace & Files · Security & Privacy · Notifications · Backup & Restore · Diagnostics & About۔
  ہر کنٹرول حقیقی حالت سے جڑا ہے۔ **Security** میں تصدیق کے ساتھ Emergency stop، **Notifications** میں اصل اجازت کی حالت، **About** میں ورژن۔
- **تینوں زبانیں**: تمام نئے متن اردو، ہندی اور انگریزی میں؛ Telegram/Vault/Finance/Services کے نیویگیشن لیبل بھی اب ترجمہ شدہ۔
- آپ کے تازہ کامیٹ کی تمام چیزیں (Media control، PDF شیئر، Telegram approval buttons، finance میں manual entries کی محفوظ نگارش، DNS rebinding سے حفاظت) برقرار ہیں۔

## کیا تصدیق ہوئی

- `:app:assembleDebug` → BUILD SUCCESSFUL
- `:app:testDebugUnitTest` → **173 tests، 0 ناکام** (پہلے 142 + نئے 31): منظوری کی میعاد، per-task cancel، restart reconciliation،
  WhatsApp strict fields، dashboard/approvals/settings کے 360dp Compose tests، اور تینوں زبانوں کی مکملیت۔

## کیا تصدیق نہیں ہو سکی (اس ماحول میں فون/emulator نہیں)

- اصل فون پر انسٹالیشن، UI، TalkBack، اردو RTL۔
- اصل WhatsApp پر Accessibility سے چلنے والا flow۔
- Live voice، Telegram، local model، provider network calls۔
- Release build / R8 / lint نہیں چلائے گئے۔

## حدود

- `Workspace & Files` کا زمرہ اس build میں **disabled** ہے کیونکہ app میں files browser موجود نہیں۔
- Upgrade kit کے `SafeExecutionCoordinator` / `AgentTaskStateMachine` contracts compile اور test ہیں مگر production راستہ نہیں —
  `AgentRuntime` ہی واحد runtime ہے (تفصیل: `docs/UPGRADE_ARCHITECTURE.md`)۔
- Room schema نہیں بدلا (version 6) — پرانا ڈیٹا محفوظ رہتا ہے۔
- Debug build ہے، Play Store کے لیے release signing آپ کے CI secrets سے ہوتی ہے۔

## ذرائع کو خود build کرنا

Android Studio میں `Salik-Agent-2-v1.1.0-source.zip` کھولیں (JDK 21، Gradle 9.3.1 wrapper خود اتارتا ہے، compileSdk 36.1)۔
یا patch استعمال کریں:

```bash
git clone https://github.com/salikghazali/Salik_Agent_2.git && cd Salik_Agent_2
git apply Salik-Agent-2-v1.1.0-upgrade.patch
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

---

### English summary

Built from your latest commit `eb9bd54` plus the upgrade kit's real additions: live Active Task and
Approvals cards on the dashboard, a dedicated Approval Inbox with exact-action review and a 15-minute
expiry, per-task cancel, startup reconciliation of interrupted tasks, stricter WhatsApp field
identification, a 15-category Settings hub with every control wired, and full Urdu/Hindi/English
strings. `assembleDebug` succeeded and all **173 unit tests pass** (142 existing + 31 new). The APK is
debug-signed, so uninstall a build signed with another debug key before installing. Not verified on a
real device: installation, UI, live voice, Telegram and real WhatsApp automation.
