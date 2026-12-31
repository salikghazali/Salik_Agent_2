# Add project specific ProGuard rules here.
# Keep line number information for debugging stack traces.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# MediaPipe Tasks GenAI (native JNI bindings)
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**

# OkHttp & Okio
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**
-keep class okio.** { *; }
-dontwarn okio.**

# Room & DataStore
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep class androidx.datastore.** { *; }

# App data models & reflection-free safety
-keep class com.salik.agent.data.model.** { *; }
-keep class com.salik.agent.service.live.LiveUiState { *; }
