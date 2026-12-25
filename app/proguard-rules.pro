# Loaded by name from the manifest.
-keep class com.pova.ui.player.PovaCastOptions { *; }

# Loaded by reflection from Media3's DefaultRenderersFactory.
-keep class androidx.media3.decoder.ffmpeg.** { *; }

# Readable crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
