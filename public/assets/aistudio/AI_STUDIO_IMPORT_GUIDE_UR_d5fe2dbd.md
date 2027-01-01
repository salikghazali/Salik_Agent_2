# Google AI Studio میں موجودہ Salik Agent Upgrade کرنے کا طریقہ

1. پہلے موجودہ source project کی الگ private GitHub repository/branch بنائیں۔ اصل production branch پر براہِ راست تجربہ نہ کریں۔
2. Google AI Studio کھولیں: https://aistudio.google.com/apps
3. Build mode میں **Build an Android app** منتخب کریں۔
4. Prompt input کے `+ / Add files` menu سے **Import from GitHub** منتخب کرکے موجودہ Salik Agent repository import کریں۔
5. Repository load ہونے کے بعد `docs/UPGRADE_MASTER_PROMPT.md` کا مکمل متن دیں۔ پہلے AI Studio سے صرف Phase 1 repository map اور migration plan تیار کروائیں؛ ابھی broad edits نہ کروائیں۔
6. اس کے بعد `docs/STAGED_AI_STUDIO_PROMPTS.md` کے مراحل ایک ایک کرکے چلائیں۔ ہر مرحلے کے بعد file diff، build، tests اور UI preview دیکھیں۔
7. ہر کامیاب checkpoint کے بعد Git commit بنائیں۔ اگر کوئی مرحلہ خراب ہو تو اسی checkpoint پر واپس جائیں۔
8. Existing project کی Settings، chat، voice، finance، Telegram، workspace، local models، services، memories، scheduled tasks اور data کو بلاوجہ حذف نہ ہونے دیں۔

AI Studio native Android app کے لیے Kotlin/Jetpack Compose project بنا سکتا ہے اور موجودہ repository کو GitHub سے import/sync کرنے کی سہولت دیتا ہے۔ Native Android workflow، GitHub import اور ZIP export کے لیے سرکاری رہنمائی: https://ai.google.dev/gemini-api/docs/aistudio-build-mode

**احتیاط:** موجودہ ZIP میں شامل نئے Compose screens UI components ہیں؛ ان کا existing navigation اور ViewModels سے مکمل wiring ابھی AI Studio/Android Studio کے integration phase میں کرنا باقی ہے۔
