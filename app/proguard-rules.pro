# Keep attributes used by Kotlinx Serialization, Firebase and stack traces.
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, SourceFile, LineNumberTable

# kotlinx.serialization generated serializers and companion INSTANCE fields.
-keepclassmembers class **.$$serializer {
    *** INSTANCE;
}
-keepclasseswithmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}

# WebView JavaScript bridges (used by the Cloudflare verification fallback).
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# org.jsoup is reflected over by the scrapers only through its public API.
-dontwarn org.jsoup.**

# mpvlib ships its own consumer rules; keep its native-facing entry points.
-keep class is.xyz.mpv.** { *; }
