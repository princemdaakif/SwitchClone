# TeleVault ProGuard / R8 Full-Mode Rules (com.televault.aakif)

# Readable crash diagnostics without bloating bytecode
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Required metadata attributes for Kotlinx Serialization, Room, and generics
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*, RuntimeVisibleAnnotations, RuntimeInvisibleAnnotations, AnnotationDefault

# ------------------------------------------------------------------------------
# Kotlinx Serialization (models, Navigation Compose @Serializable routes, runtime)
# ------------------------------------------------------------------------------
-dontnote kotlinx.serialization.AnnotationsKt
-dontwarn kotlinx.serialization.**

-keepclassmembers class kotlinx.serialization.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Preserve generated $$serializer, Companion, INSTANCE, and serializer() for every @Serializable type
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
    public static final <1> INSTANCE;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keep,includedescriptorclasses class <1>$$serializer { *; }

# Keep all TeleVault @Serializable data models, manifests, API payloads, and route objects
-keep @kotlinx.serialization.Serializable class com.televault.aakif.** { *; }
-keep,includedescriptorclasses class com.televault.aakif.**$$serializer { *; }
-keepclassmembers class com.televault.aakif.** {
    *** Companion;
}
-keepclasseswithmembers class com.televault.aakif.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ------------------------------------------------------------------------------
# Room Database (Database classes, Entities, DAOs, TypeConverters, Paging)
# ------------------------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase {
    <init>();
    *;
}
-keep @androidx.room.Database class com.televault.aakif.** { *; }
-keep @androidx.room.Entity class com.televault.aakif.** { *; }
-keep @androidx.room.Dao interface com.televault.aakif.** { *; }
-keepclassmembers class com.televault.aakif.** {
    @androidx.room.TypeConverter <methods>;
    @androidx.room.Embedded <fields>;
    @androidx.room.ColumnInfo <fields>;
}
-keep class androidx.room.RoomMasterTable { *; }
-dontwarn androidx.room.paging.**
-dontwarn androidx.sqlite.**

# ------------------------------------------------------------------------------
# Media Playback (Media3 / ExoPlayer & TeleVault Encrypted Streaming DataSource)
# ------------------------------------------------------------------------------
-keep class com.televault.aakif.backup.TeleVaultStreamDataSource { *; }
-keep class com.televault.aakif.backup.TeleVaultStreamDataSource$Factory { *; }
-keep class com.televault.aakif.backup.TeleVaultStreamSession { *; }
-keep class com.televault.aakif.backup.TeleVaultStreamRegistry { *; }
-keep class com.televault.aakif.backup.TeleVaultStreamHelper { *; }
-keep class com.televault.aakif.ui.screens.AudioPlayerState { *; }

-keep class androidx.media3.common.Player { *; }
-keep class androidx.media3.exoplayer.ExoPlayer { *; }
-keep class androidx.media3.exoplayer.source.DefaultMediaSourceFactory { *; }
-keep class androidx.media3.ui.PlayerView { *; }
-dontwarn androidx.media3.**
-dontwarn com.google.common.util.concurrent.**
-dontwarn org.checkerframework.**
-dontwarn com.google.errorprone.annotations.**

# ------------------------------------------------------------------------------
# WebView JavaScript Bridge for Direct Telegram MTProto Client
# ------------------------------------------------------------------------------
-keepclassmembers class com.televault.aakif.backup.DirectTelegramMtprotoManager$JsBridgeReceiver {
    @android.webkit.JavascriptInterface <methods>;
}

# ------------------------------------------------------------------------------
# WorkManager Workers (instantiated via reflection)
# ------------------------------------------------------------------------------
-keep class com.televault.aakif.backup.TelegramBackupWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.televault.aakif.backup.DailyPhotosBackupWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# ------------------------------------------------------------------------------
# Android System Integration Entry Points (DocumentsProvider, TileService, AppWidget)
# ------------------------------------------------------------------------------
-keep class com.televault.aakif.system.** { *; }

# ------------------------------------------------------------------------------
# Optional Shizuku Reflection Targets
# ------------------------------------------------------------------------------
-dontwarn rikka.shizuku.**
-dontwarn moe.shizuku.**

# ------------------------------------------------------------------------------
# Archive / Networking Libraries
# ------------------------------------------------------------------------------
-keep class com.github.junrar.** { *; }
-dontwarn com.github.junrar.**
-dontwarn org.slf4j.**
-dontwarn javax.annotation.**
-dontwarn okhttp3.**
-dontwarn okio.**
