# Kotlin Coroutines
-keepclassmembers class kotlinx.coroutines.** {
    internal volatile <fields>;
}

# AndroidX Media3 (ExoPlayer)
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Room Database
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.**

# Ktor & OkHttp Client
-keep class io.ktor.** { *; }
-dontwarn io.ktor.**
-keep class okhttp3.** { *; }
-dontwarn okhttp3.**

# Domain Models (Core Model / Database / Scraper / Danmaku)
-keep class com.mytv.core.model.** { *; }
-keep class com.mytv.core.database.** { *; }
-keep class com.mytv.library.scraper.** { *; }
-keep class com.mytv.danmaku.dandan.** { *; }