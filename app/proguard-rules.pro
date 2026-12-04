# Keep kotlinx.serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.dynamicpulse.app.model.**$$serializer { *; }
-keepclassmembers class com.dynamicpulse.app.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.dynamicpulse.app.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
