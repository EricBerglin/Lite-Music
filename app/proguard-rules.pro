-keepattributes *Annotation*, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-repackageclasses 'm'
-allowaccessmodification

# Strip verbose/debug Android Log calls in optimized/release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Strip Kotlin runtime parameter-name null-check strings (huge DEX string pool win, zero functional change)
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    public static void checkNotNullParameter(java.lang.Object, java.lang.String);
    public static void checkParameterIsNotNull(java.lang.Object, java.lang.String);
    public static void checkNotNullExpressionValue(java.lang.Object, java.lang.String);
    public static void checkExpressionValueIsNotNull(java.lang.Object, java.lang.String);
    public static void checkReturnedValueIsNotNull(java.lang.Object, java.lang.String);
    public static void checkFieldIsNotNull(java.lang.Object, java.lang.String);
}

# Strip Compose debug source information and trace markers from runtime calls
-assumenosideeffects class androidx.compose.runtime.ComposerKt {
    public static void sourceInformation(androidx.compose.runtime.Composer, java.lang.String);
    public static void sourceInformationMarkerStart(androidx.compose.runtime.Composer, int, java.lang.String);
    public static void sourceInformationMarkerEnd(androidx.compose.runtime.Composer);
    public static void traceEventStart(int, int, int, java.lang.String);
    public static void traceEventEnd();
}

# kotlinx.serialization (keep only @Serializable models & generated serializers)
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.bilipure.music.**$$serializer { *; }
-keep @kotlinx.serialization.Serializable class com.bilipure.music.** { *; }
-keepclassmembers class com.bilipure.music.** {
    *** Companion;
}
-keepclasseswithmembers class com.bilipure.music.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp & Conscrypt warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Media3 surgical keeps (audio-only playback, OkHttp DataSource, Equalizer, MediaSessionService)
-keep class com.bilipure.music.player.PlaybackService { *; }
-keep class androidx.media3.session.MediaSessionService { *; }
-keep class androidx.media3.exoplayer.audio.** { <init>(...); }
-keep class androidx.media3.datasource.okhttp.** { <init>(...); }

# WorkManager + internal Room WorkDatabase_Impl + App Startup (required under R8 full mode + repackageclasses)
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.InputMerger {
    public <init>();
}
-keep class * extends androidx.room.RoomDatabase {
    public <init>();
}
-keep class androidx.work.impl.WorkDatabase_Impl { *; }
-keep class androidx.work.impl.WorkDatabase { *; }
-keep class * extends androidx.startup.Initializer {
    public <init>();
}
-keep class androidx.work.WorkManagerInitializer { *; }
-keep class com.bilipure.music.core.preload.ReservePreloadWorker { *; }

# Embedded Changheng Native module (kotlinx.serialization + Foreground Service + Boot Receiver)
-keep,includedescriptorclasses class com.eric.changheng.**$$serializer { *; }
-keep @kotlinx.serialization.Serializable class com.eric.changheng.** { *; }
-keepclassmembers class com.eric.changheng.** {
    *** Companion;
}
-keepclasseswithmembers class com.eric.changheng.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.eric.changheng.service.FocusTimerService { *; }
-keep class com.eric.changheng.service.BootCompletedReceiver { *; }
-keep class com.eric.changheng.ChanghengHostActivity { *; }
-keep class com.eric.changheng.sidebar.** { *; }

# Mozilla GeckoView JNI / reflection keeps (required under R8 full mode + -repackageclasses)
-keep class org.mozilla.gecko.** { *; }
-keep class org.mozilla.geckoview.** { *; }
-keepattributes *Annotation*, EnclosingMethod, InnerClasses
-dontwarn org.mozilla.gecko.**
-dontwarn org.mozilla.geckoview.**
-dontwarn org.yaml.snakeyaml.**
