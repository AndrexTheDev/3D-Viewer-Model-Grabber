# ThreeD — ProGuard-Regeln
# JavascriptInterface-Klassen dürfen nicht umbenannt/obfuskiert werden.
-keepclassmembers class com.threed.app.extraction.JsBridge {
    @android.webkit.JavascriptInterface <methods>;
}

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.**
