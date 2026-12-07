# ThreeD — ProGuard-Regeln
# JavascriptInterface-Klassen dürfen nicht umbenannt/obfuskiert werden.
-keepclassmembers class com.threed.app.extraction.JsBridge {
    @android.webkit.JavascriptInterface <methods>;
}

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.**

# --- WebView-Bruecke ---------------------------------------------------
# Der Name der Brueckenklasse selbst muss bleiben: Der injizierte Code
# sucht das Objekt ueber den Namen, den addJavascriptInterface bekommt.
-keep class com.threed.app.extraction.JsBridge { *; }

# --- Kotlin-Serialisierung --------------------------------------------
# @Serializable-Klassen werden ueber generierte Serializer angesprochen.
# R8 entfernt die Serializer sonst, weil sie nur ueber Reflection benutzt
# werden — das faellt erst zur Laufzeit auf, beim ersten JSON.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
}
-keepclasseswithmembers class ** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.threed.app.**$$serializer { *; }
-keepclassmembers class com.threed.app.** {
    *** Companion;
}

# --- Room --------------------------------------------------------------
-keep class androidx.room.RoomDatabase { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-dontwarn androidx.room.paging.**

# --- Filament / SceneView ---------------------------------------------
# Filament laedt native Klassen ueber JNI. Ohne Keep findet die native
# Seite ihre Gegenstuecke nicht, und die Vorschau bleibt schwarz — ohne
# Absturz und ohne Logeintrag.
-keep class com.google.android.filament.** { *; }
-keep class io.github.sceneview.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# --- Reflexion in den Komfort-Bibliotheken ----------------------------
-dontwarn org.jetbrains.annotations.**
-keepattributes Signature, Exceptions, SourceFile, LineNumberTable
