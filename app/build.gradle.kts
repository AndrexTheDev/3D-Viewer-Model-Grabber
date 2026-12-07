plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

// Keystore nur, wenn er wirklich existiert — ein gesetzter, aber falscher
// Pfad soll nicht in eine kryptische Fehlermeldung beim Signieren laufen.
val releaseKeystore: java.io.File? =
    System.getenv("THREED_KEYSTORE")?.let { file(it) }?.takeIf { it.exists() }

android {
    namespace = "com.threed.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.threed.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    // Signieren nur, wenn ein Keystore vorhanden ist. Der Weg ueber
    // Umgebungsvariablen ist Absicht: Ein Keystore und seine Passwoerter
    // gehoeren nicht ins Repository. Wer ihn hat, setzt die Variablen —
    // alle anderen bauen eine unsignierte APK, und das ist ehrlicher als
    // ein eingecheckter Schluessel.
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = System.getenv("THREED_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("THREED_KEY_ALIAS")
                keyPassword = System.getenv("THREED_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Nur wenn der Keystore da ist — sonst bleibt die APK unsigniert
            // und ist damit als Entwickler-Artefakt erkennbar.
            if (releaseKeystore != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            // WebView-Debugging (Chrome DevTools) NUR im Debug-Build (OWASP MASVS)
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        // Fehler sollen den Build stoppen, Warnungen nicht
        warningsAsErrors = false
        abortOnError = true
        checkDependencies = true
        // Lint-Reports auch im CI als Artefakt
        htmlReport = true
        xmlReport = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21
    }
}

dependencies {
    // --- AndroidX / Compose (Apache 2.0) ---
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.10.2")

    // --- Datenbank (Apache 2.0) ---
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    // --- Custom Tabs fuer Logins in echtem Browser (Apache 2.0) ---
    implementation("androidx.browser:browser:1.10.0")

    // --- WebViewCompat: Feature-Erkennung, WebAuthn (Apache 2.0) ---
    implementation("androidx.webkit:webkit:1.18.0")

    // --- Bilder / Thumbnails (Apache 2.0) ---
    implementation("io.coil-kt:coil-compose:2.7.0")

    // --- 3D-Vorschau: SceneView auf Filament-Basis (Apache 2.0) ---
    implementation("io.github.sceneview:sceneview:4.79.0")

    // --- Coroutines (Apache 2.0) ---
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // --- JSON (Apache 2.0) ---
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

    // --- Unit-Tests (JUnit 4, EPL 1.0) ---
    testImplementation("junit:junit:4.13.2")
    // Vollständigkeitstest der Sprachfassungen prüft Properties per Reflection.
    testImplementation("org.jetbrains.kotlin:kotlin-reflect:2.4.21")
}
