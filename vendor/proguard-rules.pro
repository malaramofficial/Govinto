# Vendor app R8 / ProGuard rules. Release minify is ON (see build.gradle.kts).
# These rules have NOT been verified by a release build yet: Vendor CI only
# builds the debug APK, so run ./gradlew :vendor:assembleRelease and test
# the release APK on a device before shipping it.

# Room: entities, DAOs and the database are used by generated code and
# reflection — keep them and their members.
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao class *
-keepclassmembers class * {
    @androidx.room.PrimaryKey <fields>;
    @androidx.room.ColumnInfo <fields>;
}
-keep class com.aistudio.govinto.vendor.data.** { *; }

# Firebase / Play services: keep the SDKs whole; they use reflection and
# ship their own consumer rules, but an explicit keep avoids R8 surprises.
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# org.json parses Cloudinary upload responses (CloudinaryImageService).
-keep class org.json.** { *; }

# BuildConfig fields (Cloudinary cloud name / upload preset).
-keep class com.aistudio.govinto.vendor.BuildConfig { *; }

# Keep line numbers / source file names for crash reports.
-keepattributes SourceFile,LineNumberTable
