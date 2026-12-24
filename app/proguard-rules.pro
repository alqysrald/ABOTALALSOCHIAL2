# =====================================================================
# ABOTALAL — R8 / ProGuard Rules (Safe Shrinking with Full Performance)
# =====================================================================

# Agora RTC Native & Java SDK (required for real-time audio/video/live)
-keep class io.agora.** { *; }
-dontwarn io.agora.**

# LiveKit Android & WebRTC SDK (required for real-time audio/video/live)
-keep class io.livekit.** { *; }
-keep class livekit.** { *; }
-keep class org.webrtc.** { *; }
-dontwarn io.livekit.**
-dontwarn livekit.**
-dontwarn org.webrtc.**
-dontwarn com.google.protobuf.**

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }
-keepattributes Signature, *Annotation*, EnclosingMethod, InnerClasses

# Coil image loader
-dontwarn coil.**
-keep class coil.** { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# AndroidX DataStore / Lifecycle / Navigation / Compose
-dontwarn androidx.datastore.**
-keep class androidx.lifecycle.** { *; }
-keep class androidx.navigation.** { *; }

# App data models & config
-keep class com.influx.app.data.models.** { *; }
-keep class com.influx.app.config.** { *; }

# Keep native methods & Parcelable/Serializable
-keepclasseswithmembernames class * {
    native <methods>;
}
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserve line numbers for readable crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Legacy Flutter comment (unused reference only)
-dontwarn io.flutter.**
-dontwarn com.stripe.android.pushProvisioning.**
