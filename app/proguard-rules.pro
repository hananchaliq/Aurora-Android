# Preserve line numbers, generic signatures, and annotations for serialization & diagnostics
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod, SourceFile, LineNumberTable

# ---- kotlinx.serialization (model + data packages) ----
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.aurora.music.model.**$$serializer { *; }
-keepclassmembers class com.aurora.music.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.aurora.music.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep enum com.aurora.music.model.** { *; }

-keep,includedescriptorclasses class com.aurora.music.data.**$$serializer { *; }
-keepclassmembers class com.aurora.music.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.aurora.music.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep enum com.aurora.music.data.** { *; }

-keep @kotlinx.serialization.Serializable class com.aurora.music.** { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}

# ---- OkHttp & Okio ----
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# ---- AndroidX Media3 / ExoPlayer ----
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# ---- Google ML Kit & Play Services (Subject & Selfie Segmentation) ----
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.** { *; }
-keep class com.google.android.odml.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**
-dontwarn com.google.android.odml.**

# ---- AndroidX Security Crypto / Tink ----
-dontwarn com.google.crypto.tink.**
-keep class com.google.crypto.tink.shaded.protobuf.** { *; }
