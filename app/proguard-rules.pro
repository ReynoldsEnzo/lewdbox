# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.r34browser.app.data.model.**$$serializer { *; }
-keepclassmembers class com.r34browser.app.data.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.r34browser.app.data.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.r34browser.app.data.backup.**$$serializer { *; }
-keepclassmembers class com.r34browser.app.data.backup.** {
    *** Companion;
}
-keepclasseswithmembers class com.r34browser.app.data.backup.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Media3 (AAR bundles consumer rules; keep HLS & OkHttp data source factories explicitly)
-keep class androidx.media3.datasource.okhttp.** { *; }
-keep class androidx.media3.exoplayer.hls.** { *; }

# Keep WebView @JavascriptInterface callbacks (WebViewHttpBridge)
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
