# Salik Agent — APK Audit & Full Mobile Agent Upgrade Kit

یہ کِٹ آپ کی فراہم کردہ `Salik-Agent-Debug-APK.zip` کے static معائنے کی بنیاد پر بنائی گئی ہے۔ اس میں اصل Android Studio source project شامل نہیں تھا؛ ZIP میں صرف `app-debug.apk` موجود تھی۔ لہٰذا یہ **audit + implementation specification + AI coding prompt + test plan** ہے، نئی compiled APK نہیں۔

## فائلیں

1. `01_APK_AUDIT_UR.md` — APK میں موجود شواہد، معلوم حدود، ممکنہ bug areas اور ترجیحی اصلاحات۔
2. `02_MASTER_PROMPT_AI_STUDIO_EN.md` — مکمل Android project اپلوڈ کرنے کے بعد AI coding environment میں استعمال کرنے کے لیے جامع prompt۔
3. `03_ARCHITECTURE_AND_WORKFLOWS.md` — agent loop، WhatsApp skill، verification، permissions اور Settings کی تجویز کردہ ساخت۔
4. `04_ACCEPTANCE_TESTS.csv` — عملی test cases اور کامیابی کے معیار۔
5. `05_SOURCE_PROJECT_REQUIRED.md` — اگلے مرحلے کے لیے کون سی فائلیں درکار ہیں اور کن چیزوں کو حذف/ماسک کرنا ہے۔

## Google AI Studio میں استعمال

Google AI Studio Build mode اب native Kotlin/Jetpack Compose Android apps بنا سکتا ہے۔ موجودہ project کو AI Studio میں لانے کے لیے اس کے موجودہ طریقۂ کار کے مطابق **Import from GitHub** استعمال کریں: source project کو private GitHub repository میں رکھیں، secrets خارج رکھیں، پھر Build mode کے `+ / Add files` سے `Import from GitHub` منتخب کریں۔ سرکاری دستاویز: https://aistudio.google.com/docs/aistudio-build-mode ۔

## اہم Google Play پابندی

Google Play کی موجودہ پالیسی generic apps کے لیے Accessibility API کے ذریعے autonomous AI action-planning/execution کو محدود/ممنوع کرتی ہے۔ اس لیے ذاتی استعمال کے APK اور Play Store distribution کے لیے architecture ایک جیسا نہیں ہو سکتا۔ اس فرق کی تفصیل audit اور master prompt میں شامل ہے۔ سرکاری پالیسی: https://support.google.com/googleplay/android-developer/answer/10964491?hl=en ۔

## استعمال کا درست طریقہ

- اس کِٹ کا `02_MASTER_PROMPT_AI_STUDIO_EN.md` مکمل Android source project کو GitHub سے import کرنے کے بعد استعمال کریں؛ صرف APK اپلوڈ کرکے source کو درست کرنے کی توقع نہ رکھیں۔
- پہلے موجودہ project کی inventory اور build کروائیں، پھر architecture/bugs کی اصلاح، پھر automated tests، پھر حقیقی فون پر WhatsApp اور navigation کی جانچ۔
- کسی tool کا `dispatch=true` ہونا کامیابی نہیں۔ کامیابی تب ہی ہو جب متوقع نتیجہ اسکرین پر دوبارہ پڑھ کر verify ہو جائے۔

## اہم حد

Android Accessibility Service سے بہت سی ایپس کے UI پر کام کیا جا سکتا ہے، مگر ہر محفوظ، لاک، banking، OTP، biometric یا custom-rendered screen کو قابلِ کنٹرول سمجھنا درست نہیں۔ ایجنٹ کو وہاں رکنا اور صارف کو بتانا چاہیے۔
