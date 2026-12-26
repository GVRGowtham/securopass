# Keep Kotlinx Serialization models used in encrypted vault payloads and Drive REST responses
-keepattributes *Annotation*, InnerClasses, Signature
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

# Keep serializable data classes intact for JSON serialization
-keep class io.github.gvrgowtham.umbrapass.data.model.** { *; }
-keep class io.github.gvrgowtham.umbrapass.data.sync.DriveFileListResponse { *; }
-keep class io.github.gvrgowtham.umbrapass.data.sync.DriveFileItem { *; }

# Keep WorkManager worker constructor
-keep class io.github.gvrgowtham.umbrapass.data.sync.VaultSyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Suppress harmless optional OkHttp/Conscrypt/BouncyCastle R8 warnings
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
