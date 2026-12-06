// ThreeD — Root Build Script
// Nur freie/Open-Source-Komponenten (siehe docs/ThreeD-Recherche.md, Kapitel 7).
//
// Ab AGP 9 ist Kotlin fest eingebaut ("built-in Kotlin") — das Plugin
// org.jetbrains.kotlin.android darf nicht mehr angewendet werden.
// Die Kotlin-Version selbst wird über den KGP-Classpath festgelegt.
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
        classpath("com.google.devtools.ksp:symbol-processing-gradle-plugin:2.3.15")
    }
}

plugins {
    id("com.android.application") version "9.5.2" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21" apply false
    id("com.google.devtools.ksp") apply false
}
