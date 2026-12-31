# Next step: complete source project required

To perform actual code fixes and produce a rebuilt APK, upload the **complete Android Studio project ZIP**.

## Include

- `settings.gradle` / `settings.gradle.kts`
- Root `build.gradle` / `build.gradle.kts`
- `gradle.properties`
- `gradle/wrapper/` and `gradlew` (or `gradlew.bat`)
- `gradle/libs.versions.toml` if used
- Full `app/` module, including:
  - `app/build.gradle` / `build.gradle.kts`
  - `app/src/main/AndroidManifest.xml`
  - all Kotlin/Java source under `app/src/main/java` or `kotlin`
  - `res/xml` accessibility configuration
  - Compose resources, strings, icons and layouts
  - Room entities, DAOs and migrations
  - proguard / R8 rules
  - all test and androidTest source sets
- Any local module required to build the project (without private credentials).

## Exclude or redact

- `local.properties` if it contains local paths or credentials
- `.gradle/`, `build/`, `.idea/caches/`, temporary outputs
- real API keys, OpenAI/Gemini keys, Telegram bot tokens, passwords, signing keystores and private signing passwords
- personal SMS exports, contacts, message databases and real screen recordings containing private data

Keep placeholder names in configuration, e.g. `GEMINI_API_KEY` as an empty placeholder, but never include the actual secret.

## Why source is essential

An APK contains compiled DEX and resources, not the preferred editable Kotlin source project. Decompilation can produce incomplete or misleading reconstruction, especially for Compose, Kotlin coroutines, generated code, and obfuscated/release builds. The safest route is to edit the original source, run Gradle, and test the actual app.

## Google AI Studio میں لانے کا راستہ

موجودہ Google AI Studio Build mode میں native Android/Kotlin app workflow موجود ہے۔ موجودہ code کو شامل کرنے کے لیے سرکاری دستاویز میں `Import from GitHub` درج ہے۔ محفوظ طریقہ یہ ہے:

1. Android Studio project کو private GitHub repository میں push کریں۔
2. اصل API keys، Telegram tokens، passwords، signing keystore اور local config پہلے remove/redact کریں۔
3. Google AI Studio Build mode کھولیں: https://aistudio.google.com/apps
4. Android build mode منتخب کریں، `+ / Add files` کھولیں، پھر `Import from GitHub` کے ذریعے repository لائیں۔
5. `02_MASTER_PROMPT_AI_STUDIO_EN.md` کا prompt paste کریں اور پہلے صرف audit/plan مانگیں؛ پھر مرحلہ وار implementation اور tests کروائیں۔

Google AI Studio کی موجودہ دستاویز: https://aistudio.google.com/docs/aistudio-build-mode ۔
