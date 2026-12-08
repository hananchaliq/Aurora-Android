# Keep kotlinx.serialization serializers & models
-keepattributes *Annotation*, InnerClasses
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
