# PDF rendering relies on android.graphics.pdf and WebView; no extra keep rules needed.
# Coroutines
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
