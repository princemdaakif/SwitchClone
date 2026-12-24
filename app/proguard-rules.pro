# TeleVault ProGuard / R8 Rules (com.televault.aakif)

# Preserve line numbers for readable crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep Kotlinx Serialization metadata & generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.televault.aakif.**$$serializer { *; }
-keepclassmembers class com.televault.aakif.** {
    *** Companion;
}
-keepclasseswithmembers class com.televault.aakif.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep WebView JavaScript bridge interface for direct Telegram MTProto client
-keepclassmembers class com.televault.aakif.backup.DirectTelegramMtprotoManager$JsBridgeReceiver {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep WorkManager workers invoked via reflection
-keep class com.televault.aakif.backup.TelegramBackupWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep Room database entities & DAOs
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class com.televault.aakif.data.local.** { *; }

# Keep OkHttp / Okio optional annotations silent
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
