# Forex News proguard rules
-keepattributes *Annotation*
-keep class com.forexnews.app.domain.** { *; }
-keepclassmembers class com.forexnews.app.data.remote.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.jsoup.**
