# Loaded by name from the manifest.
-keep class com.pova.ui.player.PovaCastOptions { *; }

# Loaded by reflection from Media3's DefaultRenderersFactory.
-keep class androidx.media3.decoder.ffmpeg.** { *; }

# Found by name when somebody logs in with Google.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }

# Readable crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
