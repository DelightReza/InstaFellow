# Preserve readable line numbers in release crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve enum constant names persisted by DiffCacheRepository (valueOf / .name)
-keepclassmembers enum com.insta.fellow.unfollow.UnfollowOutcome {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    <fields>;
}

# Keep Kotlin Serialization runtime classes used by Json.parseToJsonElement / encodeToString
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.insta.fellow.**$$serializer { *; }

# Keep AndroidX / WebView callbacks safe under aggressive optimization
-keepclassmembers class * extends android.webkit.WebViewClient { *; }
-keepclassmembers class * extends android.webkit.WebChromeClient { *; }
