# Salik Agent — APK کا تکنیکی اور تنقیدی جائزہ

**معائنہ شدہ فائل:** `Salik-Agent-Debug-APK.zip`  
**معائنہ کی تاریخ:** 31 دسمبر 2026  
**معائنے کی نوعیت:** static APK inspection؛ حقیقی فون پر runtime test نہیں کیا گیا۔

## 1) سب سے اہم حد: یہ source project نہیں ہے

اپلوڈ کردہ ZIP میں صرف ایک فائل تھی: `app-debug.apk`۔ اس میں `settings.gradle`، `build.gradle`، `app/src/main/`، Kotlin source، tests یا Gradle wrapper نہیں تھے۔ اس لیے اصل Kotlin functions میں line-by-line bug fixing، rebuild اور نیا APK بنانا اس فائل سے ممکن نہیں۔ APK کے Manifest، compiled class inventory، resource XML اور package structure کی جانچ ممکن ہوئی۔

**نتیجہ:** اس رپورٹ میں جہاں “موجود ہے” لکھا ہے وہ APK میں اس component/class/resource کے آثار کی بنیاد پر ہے؛ یہ اس کے درست runtime behavior کا ثبوت نہیں۔ جہاں “ممکنہ مسئلہ” لکھا ہے وہاں source code اور حقیقی فون پر تصدیق ضروری ہے۔

## 2) APK سے تصدیق شدہ حقائق

| پہلو | APK میں نظر آنے والی صورت |
|---|---|
| Package | `com.salik.agent` |
| version | `1.0`، versionCode `1` |
| minSdk | 30 (Android 11) |
| targetSdk / compileSdk | 36 |
| Debug flag | `android:debuggable=true` |
| Backup | `allowBackup=false` |
| Accessibility service | `com.salik.agent.service.SalikAccessibilityService` |
| Accessibility config | window content پڑھنے، gestures اور screenshot کی capability declared |
| Live voice | `LiveVoiceService`، `GeminiLiveClient`، `LiveAudioEngine`، `LiveToolCall` |
| Always-on / scheduler | `AlwaysOnAgentService`، boot receiver، recurring scheduler/worker classes |
| Notification access | `SalikNotificationListenerService` |
| Agent engine | `AgentRuntime`، `GeminiAgentModelGateway`، `ToolRegistry`، `AgentRunLimits` |
| UI automation tools | `OpenAppTool`، `ReadScreenTool`، `TapTool`، `TypeTextTool`، `SwipeScrollTool`، `WaitForElementTool`، `GlobalNavTool` |
| دیگر tools | web search/fetch، dial contact، SMS compose، alarm، flashlight، URL open، screenshot وغیرہ |
| Security-related classes | `PolicyEngine`، `SensitiveScreenDetector`، `AesGcmCrypto`، `AndroidKeystoreCipherEngine`، `KeyVaultRepository`، `PrivateNetworkBlocker` |
| Settings screens/classes | Settings screen/viewmodel، API keys، models، OpenAI، appearance، permissions، tools، schedules، integrations/backup، diagnostics وغیرہ |
| Finance/SMS | Finance dashboard اور `SmsExpenseParser` موجود؛ `READ_SMS` permission بھی declared ہے |

Accessibility configuration میں `canRetrieveWindowContent=true`، `canPerformGestures=true` اور `canTakeScreenshot=true` ملے۔ `accessibilityFlags=0x52` بھی declared ہے۔ اس سے ثابت ہوتا ہے کہ بنیادی Android accessibility mechanism کے لیے declarations موجود ہیں؛ مگر node traversal، click، text insertion، focus management اور post-action verification کا درست ہونا الگ سے جانچنا ہوگا۔

## 3) اچھے بنیادی اجزاء — انہیں ضائع نہ کریں

1. **AgentRuntime + ToolRegistry:** پہلے سے agent orchestration کی بنیاد موجود ہے۔ اسے مکمل rewrite کرنے کے بجائے اس کے loop، state اور tool-result handling کا audit کریں۔
2. **Accessibility tooling:** screen read، tap، type، swipe/scroll، wait، global navigation جیسے بنیادی actions پہلے سے class inventory میں نظر آتے ہیں۔
3. **Policy / sensitive-screen classes:** `PolicyEngine` اور `SensitiveScreenDetector` موجود ہیں۔ انہیں صرف decorative classes نہ رہنے دیں؛ ہر action سے پہلے اور ہر نئے screen پر لازماً invoke کریں۔
4. **Key vault:** Keystore، AES-GCM اور vault repository کے آثار موجود ہیں۔ API secrets کو plain text preferences/logs میں منتقل نہ کریں۔
5. **Task / approval database:** task، step، approval اور audit entities موجود ہیں۔ انہی سے قابلِ اعتماد execution history بنائی جا سکتی ہے۔
6. **Urdu/Hindi/English UI strings:** تین زبانوں کی string files/classes موجود ہیں؛ اسی multilingual foundation کو voice recognition اور command normalization تک بڑھائیں۔

## 4) سب سے اہم functional gap: app کھولنا بمقابلہ کام مکمل کرنا

Class inventory میں `OpenAppTool` موجود ہے، اور عمومی UI actions بھی ہیں؛ لیکن core tool inventory میں کوئی واضح dedicated `WhatsAppMessageTool` یا `WhatsAppContactSearchWorkflow` نظر نہیں آیا۔ صرف `Whatsapp` نام کا icon/resource بھی WhatsApp automation ثابت نہیں کرتا۔

لہٰذا آپ کے بیان کردہ مسئلے کی ایک مضبوط ممکنہ وجہ یہ ہے کہ model کو “WhatsApp کھولو” کے لیے ایک واضح tool ملتا ہے، لیکن “اس کے اندر contact ڈھونڈو، chat کی شناخت کرو، message لکھو، send کرو اور نتیجہ دیکھو” کے لیے ایک مستحکم multi-step skill / stateful loop موجود نہیں، یا اس کا tool chaining درست نہیں۔ اس کی حتمی تصدیق source code کے بغیر نہیں ہو سکتی۔

**درست حل:** محض prompt میں “WhatsApp بھی چلا دو” لکھنا کافی نہیں۔ AgentRuntime کو observe → plan → execute one step → wait for UI event → observe again → verify → next step کے loop میں چلنا چاہیے۔ WhatsApp کے لیے high-level workflow/skill بھی بنائیں جو generic accessibility tools استعمال کرے۔

## 5) ممکنہ bugs اور ان کی priority

### P0 — پہلے درست کریں

**A. Premature success / false success**  
کسی `performAction()`، gesture dispatch یا app launch intent کا accepted ہونا صرف action dispatch کی تصدیق ہے، مطلوبہ نتیجے کی نہیں۔ مثال: WhatsApp کھل گیا، مگر message نہ بھیجا گیا۔

**لازمی اصلاح:** `SUCCESS` صرف تب جب postcondition screen سے verify ہو۔ اگر صرف app launch ہوا تو task `PARTIAL` رہے، مکمل `SUCCESS` نہیں۔

**B. Single-step execution / tool chaining کا ٹوٹنا**  
اگر model پہلی tool call کے بعد final answer دے دے، یا result واپس model کو نہ دیا جائے، تو “کھولو، سرچ کرو، منتخب کرو، بھیجو” جیسے کام ادھورے رہیں گے۔

**لازمی اصلاح:** bounded multi-step loop، ہر step کے بعد fresh screen context، step limit، timeout، cancellation اور retry/recovery۔

**C. Screen state پرانے snapshot سے چلانا**  
UI بدلنے کے بعد پرانا node ID یا coordinates استعمال کرنے سے غلط control click ہو سکتا ہے۔

**لازمی اصلاح:** ہر action کے بعد نیا `ScreenSnapshot` لیں؛ element IDs کو snapshot version سے bind کریں؛ stale nodes پر دوبارہ observe کریں۔

**D. WhatsApp recipient ambiguity**  
ایک ہی نام کے کئی contacts ہوں تو غلط شخص کو message جانے کا خطرہ ہے۔

**لازمی اصلاح:** contact name اور اگر دستیاب ہو تو number suffix/chat header verify کریں؛ ambiguity ہو تو صارف سے انتخاب کروائیں؛ message send سے پہلے preview/approval رکھیں۔

### P1 — اگلا مرحلہ

**E. Element detection کمزور ہونا**  
صرف visible text پر tap کافی نہیں۔ clickable، enabled، bounds، viewId، contentDescription، parent hierarchy اور foreground package بھی دیکھیں۔ اگر node نہ ملے تو screenshot/OCR صرف controlled fallback ہو، بنیادی طریقہ نہیں۔

**F. Fixed delays**  
`delay(1000)` جیسے مقررہ وقفے ہر فون اور نیٹ ورک پر یکساں کام نہیں کرتے۔

**اصلاح:** accessibility events اور state-based wait؛ bounded timeout کے بعد دوبارہ read، پھر recovery یا صاف failure۔

**G. Focus/keyboard bug**  
Text field پر focus confirm کیے بغیر text inject کرنے سے متن غلط جگہ لکھا جا سکتا ہے۔

**اصلاح:** پہلے درست input node منتخب کریں، focus verify کریں، پھر text set/paste کریں، اور آخر میں field value دوبارہ پڑھیں۔

**H. Scroll semantics**  
ہر اسکرین میں ایک ہی scroll gesture درست نہیں۔ nested list، horizontally scrollable tab، web page، اور chat list الگ ہیں۔

**اصلاح:** مطلوبہ scroll container identify کریں؛ direction، distance اور scrollability verify کریں؛ اوپر/نیچے/left/right اور page-up/page-down intents الگ map کریں۔

**I. Voice loop collision**  
اگر assistant بولتے وقت recognition دوبارہ کھل جائے یا tool call اور speech callbacks بیک وقت چلیں تو double command، truncated command یا self-listening ہو سکتی ہے۔

**اصلاح:** واضح voice state machine: IDLE → LISTENING → TRANSCRIBING → PLANNING → EXECUTING → SPEAKING → LISTENING؛ ہر state میں duplicate listener روکیں۔

### P2 — quality / security / performance

**J. Debug release configuration**  
اس APK کے Manifest میں `debuggable=true` ہے۔ Debug build میں یہ متوقع ہو سکتا ہے، لیکن production release میں لازماً false ہونا چاہیے۔ Release signing، crash logging، obfuscation اور secret scanning pipeline رکھیں۔

**K. Permission overreach**  
`READ_SMS`، `SYSTEM_ALERT_WINDOW`، `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`، notification access، microphone اور accessibility سب حساس اختیارات ہیں۔ انہیں ایک ساتھ startup پر نہ مانگیں؛ ہر feature کے استعمال پر واضح وجہ اور الگ opt-in دیں۔ Finance SMS parser ممکنہ طور پر `READ_SMS` کا مقصد ہے، مگر source code میں تصدیق کریں۔

**L. Background service constraints**  
`LiveVoiceService` microphone foreground service type کے ساتھ declare ہے۔ جدید Android میں background سے microphone FGS شروع کرنے کی پابندیاں ہیں۔ Always-on heartbeat کو مسلسل microphone capture کا متبادل نہ سمجھیں؛ user-initiated start، foreground notification، explicit stop اور Android lifecycle compliance ضروری ہے۔

**M. APK size / ABI packaging**  
APK تقریباً 180 MB ہے۔ `libllm_inference_engine_jni.so` کی چار ABI copies (arm64، armeabi-v7a، x86 اور x86_64) کا مجموعی حجم تقریباً 108.8 MB ہے۔ عام فون پر ایک ہی ABI درکار ہوتا ہے؛ Android App Bundle / ABI splits یا per-ABI artifacts بنائیں۔ غیر ضروری native libraries اور offline model payload کو on-demand رکھیں۔

**N. Logs میں sensitive data**  
ہر tool call log ہو، مگر API key، OTP، password، پورا message body، contact details اور banking screen content redact ہوں۔

## 6) WhatsApp کے لیے مطلوبہ end-to-end workflow

مثال: “سالق، WhatsApp کھولو اور احمد کو لکھو کہ میں دس منٹ میں پہنچ رہا ہوں۔”

1. Intent parse: target app=WhatsApp، recipient=احمد، message exact text۔
2. Risk classify: external communication؛ user approval policy check۔
3. `OpenAppTool` سے WhatsApp launch؛ foreground package / screen verify۔
4. `ReadScreenTool` سے موجودہ UI پڑھیں؛ search/new chat control تلاش کریں۔
5. `TapTool`؛ پھر state wait اور fresh read۔
6. `TypeTextTool` سے recipient search؛ fresh read۔
7. matching contacts کی فہرست پڑھیں؛ exact/unique match نہ ملے تو سوال۔
8. درست contact منتخب کریں؛ chat header/number سے recipient verify۔
9. message input focus verify؛ exact text لکھیں؛ field value دوبارہ پڑھیں۔
10. ارسال سے پہلے صارف کو recipient + message preview دکھائیں، سوائے اس کے کہ صارف نے الگ سے trusted-contact auto-send policy فعال کی ہو۔
11. Send tap؛ fresh read کے ذریعے message bubble کی موجودگی verify۔
12. نتیجہ: “پیغام chat میں نظر آ رہا ہے” کہنا درست ہے۔ “Delivered/Read” صرف تب کہیں جب WhatsApp کا visible status واقعی یہ دکھائے۔

**کامیابی کا معیار:** صرف WhatsApp کھلنے پر کام مکمل نہیں۔ اگر user نے message بھیجنے کو کہا ہے، تو verified message bubble تک execution جاری رہے۔

## 7) Google Play پالیسی کا بڑا خطرہ — اسے پہلے طے کریں

اگر اس app کو Google Play Store پر شائع کرنا مقصود ہے تو موجودہ Google Play پالیسی ایک بنیادی رکاوٹ ہے: Accessibility API سے ایسا عام ایجنٹ جو خودکار طور پر actions شروع کرے، plan کرے اور انجام دے، ممنوع ہے؛ خودکار UI میں narrow، واضح اور deterministic، انسانی طور پر متعین workflows اور disability-support accessibility tools کے لیے الگ قواعد ہیں۔ عام AI assistant کو محض `isAccessibilityTool=true` قرار نہیں دیا جا سکتا۔ غیر-disability app کے لیے واضح in-app disclosure، affirmative consent، Play Console declaration اور API کے استعمال کی public disclosure کی ضرورت بھی ہو سکتی ہے؛ لیکن disclosure خود autonomous AI automation کی ممانعت ختم نہیں کرتی۔

**اس لیے implementation سے پہلے deployment mode طے کریں:**
- **Private sideload / personal use:** Android-supported user-controlled automation بنائیں؛ پھر بھی lock، OTP، banking اور platform security bypass نہ کریں۔
- **Google Play distribution:** generic autonomous Accessibility agent نہ بنائیں۔ narrow Android intents، specific APIs، per-app integrations اور deterministic user-defined workflows کو ترجیح دیں؛ Play policy کی نئی review لازمی رکھیں۔ `isAccessibilityTool=true` صرف اسی وقت جب app کا بنیادی مقصد واقعی disability assistance ہو۔

سرکاری پالیسی: https://support.google.com/googleplay/android-developer/answer/10964491?hl=en اور https://support.google.com/googleplay/android-developer/answer/16558241?hl=en ۔

## 8) Full phone control کی حقیقت پسندانہ حد

Accessibility سے Android UI کے بہت سے controls پر tap، text entry، scroll، swipe، back/home/recents اور screen inspection ممکن ہو سکتے ہیں۔ تاہم ہر app اپنی UI hierarchy ظاہر نہیں کرتی۔ Secure/OTP/biometric/lock/banking screens، permission/confirmation dialogs، protected windows، custom-rendered surfaces، یا system-restricted areas پر ایجنٹ کو رکنا پڑ سکتا ہے۔ Root یا security bypass کو حل نہ بنائیں۔

## 9) Settings کو دوبارہ منظم کرنے کی تجویز

Settings کو ایک لمبی، بے ترتیب screen کے بجائے ایک category hub بنائیں:

1. **عام ترتیبات:** زبان، تھیم، default behavior، accessibility preferences۔
2. **AI ماڈلز اور Providers:** Gemini، OpenAI، OpenRouter، custom endpoints، model routing، fallback۔
3. **آواز اور گفتگو:** زبان/recognition، TTS voice، wake/listen mode، interruption، microphone state۔
4. **موبائل کنٹرول:** Accessibility enable status، allowed apps، gestures، action limits، default approval mode۔
5. **Privacy & Security:** vault، biometrics، redaction، data retention، sensitive screen policy۔
6. **Automation:** skills، schedules، routines، trusted contacts، allowed actions۔
7. **Integrations:** Telegram، notifications، calendar، messaging integrations۔
8. **Logs & Diagnostics:** task history، action evidence، crash reports، export/reset۔
9. **About & Updates:** app version، build type، licenses، diagnostics sharing۔

ہر category الگ screen/route میں ہو؛ root Settings screen صرف category cards، current status اور search دکھائے۔ ہر permission row میں `Granted / Not granted / Open settings` دکھائیں۔

## 10) فوری عملی ترجیح

1. Android Studio source ZIP حاصل کریں۔
2. پہلے موجودہ project کا clean build چلائیں، کوئی feature نہ حذف کریں۔
3. `AgentRuntime` اور `SalikAccessibilityService` کا action/result contract درست کریں۔
4. WhatsApp workflow + generic UI tool loop implement کریں۔
5. task success کو screen postcondition سے bind کریں۔
6. Settings categories میں تقسیم کریں۔
7. unit + instrumentation + real-device regression tests چلائیں۔
8. debug اور release build الگ کریں؛ ABI/App Bundle packaging optimize کریں۔

## 11) سرکاری Android حوالہ جات

- Accessibility service: https://developer.android.com/guide/topics/ui/accessibility/views/service
- AccessibilityService API: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
- Background foreground-service restrictions: https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start
- Foreground-service types: https://developer.android.com/about/versions/14/changes/fgs-types-required
- Package visibility: https://developer.android.com/training/package-visibility/declaring
