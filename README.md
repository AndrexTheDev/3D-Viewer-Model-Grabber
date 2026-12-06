# ThreeD — 3D-Modelle aus Online-Viewern extrahieren (Android)

Eine Android-App, die 3D-Modelle aus beliebigen Online-3D-Viewern
(Three.js, Babylon.js, model-viewer, …) direkt als **GLB** extrahiert —
mit so vielen Informationen wie der Viewer hergibt: Geometrie,
Materialien, Texturen, Animationen, Skins, Metadaten.

**Nur freie/Open-Source-Komponenten** (Kotlin, Jetpack Compose, Material 3,
OkHttp, Room, Coil, SceneView/Filament, Three.js, Babylon.js, Draco,
meshoptimizer, KTX-Software, gltf-transform).

📖 **Ausführliche Recherche & Architektur:** [docs/ThreeD-Recherche.md](docs/ThreeD-Recherche.md)

---

## So funktioniert die Extraktion

Die App kombiniert fünf Strategien (Priorität absteigend):

| # | Strategie | Was sie liefert |
|---|---|---|
| A | **Szene-Re-Export** | Live-Szene per `GLTFExporter` (Three.js) / `GLBAsync` (Babylon) als GLB — exakt wie angezeigt, inkl. Transformationen |
| B | **Netzwerk-Interception** | `shouldInterceptRequest` erkennt Modell-Requests, Nachladen per OkHttp (mit WebView-Cookies) |
| C | **JS-Hooking** | `hooks.js` fängt `fetch`/`XHR`/`blob:`-URLs ab und sendet die echten Bytes an Android |
| D | **DOM-Scanning** | Findet `<model-viewer>`, `data-*`-Attribute, JSON-Modell-URLs |
| E | **WebGL-Hooking** | Notfall-Fallback: Geometrie aus GPU-Buffern rekonstruieren |

## Features

- **Browser-Tab:** WebView mit URL-Leiste, „Extrahieren"-FAB,
  Erkannt-Panel mit allen Funden (Format, Quelle, Speichern-Button)
- **Bibliothek:** Raster aller Modelle mit Thumbnail, Suche, Favoriten
- **Detail:** 3D-Vorschau (Filament/SceneView), vollständige Metadaten
  (Vertices, Triangles, Meshes, Materialien, Texturen, Animationen,
  Kompression, Generator, Extensions), Export als GLB
- **Einstellungen:** Strategien ein/aus, Speicherverwaltung

## Projektstruktur

```
├── docs/ThreeD-Recherche.md      # Systematische Recherche (Format, Strategien, UI)
├── settings.gradle.kts
├── build.gradle.kts
└── app/
    ├── build.gradle.kts
    └── src/main/
        ├── AndroidManifest.xml
        ├── assets/js/
        │   ├── hooks.js           # fetch/XHR/blob-Abfang + DOM-Scan
        │   ├── three_export.js    # Three.js Szene-Re-Export
        │   └── babylon_export.js  # Babylon.js Szene-Re-Export
        └── java/com/threed/app/
            ├── MainActivity.kt / ThreeDApp.kt
            ├── di/AppContainer.kt
            ├── data/              # Room-DB, FileStore, Repository
            ├── extraction/        # WebViewClient, JsBridge, GLB-Parser, Detector
            └── ui/                # Browser, Bibliothek, Detail, Einstellungen
```

## Bauen

Voraussetzungen: Android Studio (Hedgehog+) oder Android SDK + JDK 17.

```bash
# Debug-APK bauen
./gradlew assembleDebug

# Auf einem verbundenen Gerät installieren
./gradlew installDebug
```

> **Hinweis:** Für den Szene-Re-Export (Strategie A) muss der
> `GLTFExporter` (Three.js, MIT) bzw. die Babylon-Serializers
> (Apache 2.0) verfügbar sein — entweder lädt die Seite sie selbst,
> oder sie werden unter `app/src/main/assets/js/vendor/` abgelegt
> (siehe `.gitignore`).

## Rechtlicher Hinweis

Bitte nur Modelle extrahieren, an denen du Nutzungsrechte hast
(eigene Inhalte, CC0/CC-BY, freie Lizenzen, Testzwecke).
Keine Umgehung von DRM, Paywalls oder Logins. Alle Daten bleiben
lokal auf dem Gerät — kein Tracking, keine Analytics, keine Werbung.
