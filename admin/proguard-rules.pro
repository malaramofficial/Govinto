# Admin app R8 / ProGuard rules. Release minify is OFF in v1 (see
# build.gradle.kts) — these rules apply if it is turned on later.

# Firebase / Play services: keep the SDKs whole; they use reflection and
# ship their own consumer rules, but an explicit keep avoids R8 surprises.
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# Keep line numbers / source file names for crash reports.
-keepattributes SourceFile,LineNumberTable
