# Quantum Downloader ProGuard / R8 rules

# Preserve line numbers for readable crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Room entities and database classes
-keep class com.example.data.** { *; }
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# Coroutines
-dontwarn kotlinx.coroutines.**

# Keep BuildConfig fields
-keep class com.example.BuildConfig { *; }

# youtubedl-android (yt-dlp + FFmpeg)
-keep class com.yausername.** { *; }
-dontwarn com.yausername.**
-dontwarn org.apache.commons.compress.**
-dontwarn org.apache.commons.io.**

# Jetpack DataStore Preferences
-dontwarn androidx.datastore.**

