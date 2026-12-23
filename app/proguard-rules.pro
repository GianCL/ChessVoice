# ==============================================================================
# ProGuard / R8 rules for Reyes del Ajedrez (AUT-CHESSVOICE-12C)
# Keeps JNA, Vosk native bindings, and kotlinx.serialization DTOs intact while
# letting R8 optimize Jetpack Compose and strip unused material-icons-extended.
# ==============================================================================

# 1. JNA (required by vosk-android -> libvosk.so)
-dontwarn java.awt.**
-dontwarn javax.naming.**
-dontwarn com.sun.jna.**
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.Structure {
    public <fields>;
    public <init>(...);
}

# 2. Vosk offline ASR (JNI / JNA bridge to libvosk.so)
-keep class org.vosk.** { *; }

# 2b. Moonshine Voice experimental ASR (MIT, JNI + ONNX Runtime)
-dontwarn ai.moonshine.voice.**
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class ai.moonshine.voice.** { *; }

# 2c. Room & WorkManager (included transitively by moonshine-voice AAR)
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class androidx.work.impl.WorkDatabase { *; }
-keep class androidx.work.impl.WorkDatabase_Impl { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.InputMerger
-keep class androidx.startup.** { *; }

# 3. Kotlinx Serialization (JSON persistence & GitHub Releases updater manifest)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.chessvoice.**$$serializer { *; }
-keepclassmembers class com.chessvoice.** {
    *** Companion;
}
-keepclasseswithmembers class com.chessvoice.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers enum com.chessvoice.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep core data/updater/resource model classes for safe JSON round-trips
-keep class com.chessvoice.core.data.** { *; }
-keep class com.chessvoice.app.core.updater.** { *; }
