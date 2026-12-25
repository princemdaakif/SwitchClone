# TeleVault ProGuard / R8 Full-Mode Rules (com.televault.aakif)

# Readable crash diagnostics without bloating bytecode
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlinx Serialization metadata & generated serializers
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
-keep class com.televault.aakif.backup.DailyPhotosBackupWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep Android system integration entry points (DocumentsProvider, TileService, AppWidget)
-keep class com.televault.aakif.system.** { *; }

# Keep Room database entities & DAOs
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class com.televault.aakif.data.local.** { *; }

# Keep optional Shizuku reflection targets safe under R8
-dontwarn rikka.shizuku.**
-dontwarn moe.shizuku.**

# Keep junrar / pure-Java archive library clean
-keep class com.github.junrar.** { *; }
-dontwarn com.github.junrar.**
-dontwarn org.slf4j.**
-dontwarn javax.annotation.**
-dontwarn okhttp3.**
-dontwarn okio.**
