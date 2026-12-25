# Keep Kotlinx Serialization models used in encrypted vault payloads and Drive REST responses
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.gvrgowtham.umbrapass.**$$serializer { *; }
-keepclassmembers class io.github.gvrgowtham.umbrapass.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.gvrgowtham.umbrapass.** {
    kotlinx.serialization.KSerializer serializer(...);
}
