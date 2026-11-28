# R8 rules for the release build.

# Keep line numbers in crash reports (Play Console de-obfuscates them with the uploaded mapping).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# osmdroid does not ship consumer rules; its tile providers and overlays use reflection.
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**
