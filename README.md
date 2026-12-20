# ThreeD — 3D-Modelle aus Online-Viewern extrahieren (Android)

Eine Android-App, die 3D-Modelle aus beliebigen Online-3D-Viewern
(Three.js, Babylon.js, model-viewer, bare WebGL-Anwendungen, …) direkt als
**GLB** extrahiert — mit so vielen Informationen wie der Viewer hergibt:
Geometrie, Materialien, Texturen, Animationen, Skins, Morph Targets,
Lichter, Kameras und Metadaten.

**Nur freie/Open-Source-Komponenten**: Kotlin, Jetpack Compose, Material 3,
Room, Coil, SceneView/Filament, Three.js, Babylon.js, Draco, meshoptimizer,
KTX-Software, gltf-transform. Kein Tracking, keine Analytics, keine Werbung,
keine kostenpflichtigen SDKs.

📖 **Ausführliche Recherche & Architektur:** [docs/ThreeD-Recherche.md](docs/ThreeD-Recherche.md)

---

## So funktioniert die Extraktion

Die App kombiniert fünf Strategien, gestaffelt nach Detailtreue. Der Knopf
„Extrahieren" probiert sie automatisch der Reihe nach durch (A → Babylon → E):

| # | Strategie | Was sie liefert |
|---|---|---|
| A | **Szene-Re-Export** | Live-Szene per `GLTFExporter` (Three.js) / `GLBAsync` (Babylon) als GLB — exakt wie angezeigt, inkl. Transformationen, Materialien, Animationen, Skins und Texturen |
| E | **WebGL-Puffer-Rekonstruktion** | Fallback ohne Exporter: `bufferData`/`bufferSubData` und Draw-Calls werden mitgeschnitten, die App baut daraus mit dem eigenen `GlbBuilder` ein valides GLB |
| B | **Netzwerk-Interception** | `shouldInterceptRequest` erkennt Modell-Requests (URL-Endung, MIME, Pfad-Heuristik) und lädt sie nativ nach — mit den Cookies der WebView |
| C | **JS-Hooking** | `hooks.js` fängt `fetch`, `XHR` und `blob:`-URLs ab und schickt die echten Bytes an Android (auch das, was `shouldInterceptRequest` nie sieht) |
| D | **DOM-Scanning** | Findet `<model-viewer>`, `<a-asset-item>`, `data-*`-Attribute und Modell-URLs in Skript-JSON |

**Komprimierte Modelle („verschlüsselte" GLBs):** Draco, meshopt und
KTX2/Basis sind keine Verschlüsselung, sondern Kompression — ohne Decoder
bleiben solche Modelle in vielen Programmen grau. ThreeD bringt deshalb ein
eigenes Three.js-Bundle samt offizieller Decoder mit (alle frei: MIT /
Apache 2.0), entpackt beim Speichern und schreibt ein unkomprimiertes GLB.
Das Original bleibt erhalten. Echtes DRM wird **nicht** umgangen.

**Anmeldung im App-Browser:** Der User-Agent wird von den WebView-Markern
befreit (`; wv`, `Version/4.0`), die echte Chrome-Version bleibt — dadurch
keine „Browser nicht unterstützt"-Fehler. Seiten, die Login in eingebetteten
Browsern grundsätzlich blockieren (Google, Apple, Microsoft), öffnen sich in
Chrome Custom Tabs; Drittanbieter-Cookies und `flush()` halten die Sitzung.

**Große Modelle:** Szene-Exporte werden in 64-KB-Chunks an Android übertragen
(`beginSceneExport` / `appendSceneExportChunk` / `finishSceneExport`), damit
keine riesige Base64-Zeichenkette den WebView-Speicher sprengt.

**Alle Strategien sind einzeln schaltbar** (Einstellungen) und werden live
wirksam — inklusive der JS-Seite (`window.__THREED_CONFIG__`).

## Features

- **Browser:** WebView mit URL-Leiste, „Extrahieren"-FAB mit Fortschritt,
  Badge für erkannte Modelle, Bottom-Sheet mit allen Funden inklusive
  „Alle speichern"
- **Bibliothek:** Raster aller Modelle mit Thumbnail, Suche, Favoriten,
  Format/Größe/Datum
- **Detail:** 3D-Vorschau (Filament/SceneView), vollständige Metadaten
  (Vertices, Dreiecke, Meshes, Nodes, Materialien, Texturen, eingebettete
  Bilder, Animationen, Skins, Morph Targets, Lichter, Kameras, Kompression,
  Generator, Copyright, Extensions), Export nach `Downloads/ThreeD`
- **Hilfe:** eigener Tab mit Suche über Titel und Text, zehn ausklappbaren
  Themen (Schnellstart, Extraktion, komprimierte Modelle, Anmeldung,
  Bibliothek, Einstellungen, Tasten und Gesten, Probleme, Recht, Glossar)
- **Einführung:** acht Schritte (Willkommen → Rechtliches → Sprache →
  Browser → Extrahieren → Komprimierte Modelle → Anmeldung → Abschluss),
  überspringbar und jederzeit erneut aufrufbar
- **Sprache:** Englisch (Hauptsprache) und Deutsch, umschaltbar im
  Browser-Kopf und in den Einstellungen — wirkt sofort, ohne Neustart
- **Einstellungen:** Strategien ein/aus (persistiert), Sprache,
  Speicherverwaltung, Einführung erneut zeigen, Open-Source-Nachweise

## Projektstruktur

```
├── docs/ThreeD-Recherche.md      # Systematische Recherche (Format, Strategien, UI)
├── .github/workflows/android.yml # CI: Debug, Tests, Lint, Release (R8), Artefakte
├── gradle/wrapper/               # Gradle 9.9.2
└── app/
    ├── build.gradle.kts
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── assets/js/
        │   │   ├── hooks.js           # fetch/XHR/blob + DOM-Scan + WebGL-Recorder
        │   │   ├── three_export.js    # Three.js Szene-Re-Export (Chunked)
        │   │   └── babylon_export.js  # Babylon.js Szene-Re-Export (Chunked)
        │   └── java/com/threed/app/
        │       ├── MainActivity.kt / ThreeDApp.kt
        │       ├── di/AppContainer.kt
        │       ├── data/              # Room-DB, FileStore, Repository, Settings
        │       ├── extraction/        # WebViewClient, JsBridge, GlbParser,
        │       │                      # GlbBuilder, ModelDetector
        │       └── ui/                # Browser, Bibliothek, Detail, Einstellungen
        │           ├── i18n/          # Textschicht: Strings, StringsEn, StringsDe
        │           └── help/          # Hilfe-Katalog und Einführungs-Wizard
        └── test/java/com/threed/app/  # Unit-Tests (GLB-Parser/-Builder, Detector)
```

Dazu `tools/js-tests/`: Tests für die JavaScript-Schicht. Sie führen
`hooks.js`, `three_export.js`, `babylon_export.js` und `engine_export.js` in
einer nachgebauten Seitenumgebung aus (window, document, fetch, Blob-URLs,
Canvas, WebGL-Attrappe) — `node --check` allein findet die Fehler nicht, die
dort auftreten.

## Bauen

**Automatisch (empfohlen):** Jeder Push auf `main` oder einen `arena/**`-Branch
löst die GitHub-Actions-Pipeline aus (`.github/workflows/android.yml`):

1. JS-Tests der Extraktions-Skripte (`node tools/js-tests/run.js`)
2. Debug-APK (`assembleDebug`)
3. Unit-Tests (`testDebugUnitTest`) mit Mindestanzahl als Qualitätsgate
4. Lint (`lintDebug`, Fehler brechen den Build ab)
5. Release-APK mit R8/ProGuard (`assembleRelease`)
6. Upload aller Artefakte (Debug-APK, Release-APK, Lint- und Testberichte)

**Lokal:** JDK 21 + Android SDK (Plattform 37).

```bash
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew assembleDebug        # Debug-APK
./gradlew testDebugUnitTest    # Unit-Tests
node tools/js-tests/run.js     # JS-Tests der Extraktions-Skripte
./gradlew lintDebug            # Lint
./gradlew assembleRelease      # Release (minifiziert)
./gradlew installDebug         # auf verbundenes Gerät
```

**CI-Gates:** Die Pipeline bricht ab bei einem roten Test, bei einem
Lint-Fehler und bei weniger als 500 Tests. Die Testzahl ist bewusst ein
Gate — sie soll verhindern, dass Testklassen stillschweigend verschwinden
oder gar nicht erst kompilieren. Aktuell: 1021.

**Release bauen (zum Verteilen):**

```bash
# Mit Keystore: signiert und installationsfaehig
export THREED_KEYSTORE=/pfad/mein-release.jks
export THREED_KEYSTORE_PASSWORD=…
export THREED_KEY_ALIAS=threed
export THREED_KEY_PASSWORD=…
./gradlew assembleRelease
# app/build/outputs/apk/release/app-release.apk

# Ohne Keystore: baut trotzdem, aber unsigniert
./gradlew assembleRelease
# app/build/outputs/apk/release/app-release-unsigned.apk
```

Keystore und Passwörter liegen nie im Repository. Fehlt er, baut die
Pipeline weiter eine unsignierte APK — das ist Absicht und kein Fehler.

Der Release-Build läuft durch R8. Zwei Dinge sind dort anders als im
Debug-Build und deshalb in `ReleaseArtifactsTest` abgesichert:

- **ProGuard-Keeps.** Die JS-Brücke ruft Java-Methoden über ihren Namen auf
  (`@JavascriptInterface`). Ohne Keep-Regeln entfernt R8 sie oder benennt sie
  um — die Brücke wäre im Release stillschweigend tot, ohne Absturz.
- **Die applicationId.** Der FileProvider ist daran gebunden; ein falscher
  Name bricht das Exportieren.

**Technik-Stack:** AGP 9.5.2, Kotlin 2.4.21 (built-in Kotlin von AGP),
Gradle 9.9.2, compileSdk 37 / targetSdk 36 / minSdk 26, Compose BOM 2026.09.00,
Room 2.8.5, SceneView 4.79.0, KSP 2.3.15.

> **Hinweis zum Szene-Re-Export:** Für Three.js- und Babylon.js-Seiten wird der
> Exporter der Seite benutzt. Fehlt er, springt `engine_export.js` ein: Es
> erkennt die Engine (u. a. PlayCanvas), überträgt die Szene in Three.js und
> schreibt das GLB mit dem mitgelieferten Exporter — inklusive
> Knotenhierarchie, Normalen, UVs, Indizes und Material. Erst wenn auch das
> nichts findet, greift Strategie E (WebGL-Puffer), die Geometrie,
> Normalen, UVs und Farben rekonstruiert. Unity WebGL und Godot lassen sich
> nicht auslesen; dort bleibt der Netzwerkpfad — die App meldet das, statt
> einen Fehlschlag zu erzeugen.

## Tests

1021 Unit-Tests laufen ohne Emulator in der CI, dazu 235 JS-Tests der
Extraktions-Skripte (`node tools/js-tests/run.js`, ohne Abhängigkeiten).

Dazu kommen zwei Ebenen, die nicht in der Testzahl stecken:

- **`AcceptanceTest`** — ganze Nutzerabläufe statt einzelner Funktionen:
  Seite öffnen → Modelle erkennen → speichern → Bibliothek → Detail →
  Export, und die Fehlerfälle dazwischen. Jeder Teil der App war für sich
  geprüft; genau in der Kette lagen die Fehler der letzten Runden.
- **`tools/js-tests/`** — führen die vier Extraktions-Skripte in einer
  nachgebauten Seite aus: Szenen-Erkennung über den DevTools-Hook,
  PlayCanvas-Export, Rekonstruktion interleaved Puffer, Gleichlauf der
  Erkennungslisten mit Kotlin. Ohne sie war die JS-Schicht nur auf Syntax
  geprüft — dort lagen ein nie definierter Bezeichner und ein ungeschützter
  `fetch`-Aufruf, die beide die gesamte Erkennung lahmlegten.
- **`ReleaseArtifactsTest`** — prüft die ausgelieferten Artefakte:
  ProGuard-Regeln für die JS-Brücke, Manifest/FileProvider/Backup-Regeln,
  Berechtigungen, vorhandene Assets, Klammerbilanz der JS-Dateien, minSdk
  gegen die tatsächlich benutzten APIs. Fehler dort sind im Debug-Build
  unsichtbar und im Release-Build tödlich.

Was nur ein Mensch mit Gerät prüfen kann, steht als Ablauf in
**[docs/Betatest.md](docs/Betatest.md)** — 60 Punkte mit erwartetem Ergebnis.

Die Unit-Tests im Einzelnen:

- `GlbParserTest` — GLB-Header/Chunks, Accessor-Statistiken, Kompression
  (Draco/meshopt/KTX2), Metadaten, Fehlerfälle (Magic Bytes, Version, kaputtes JSON)
- `GlbBuilderTest` — GLB-Erzeugung, 4-Byte-Ausrichtung, Bounding Box,
  Roundtrip durch den Parser, eingebettete Texturen, Payload-Validierung
- `ModelDetectorTest` — URL-/MIME-/Pfad-Erkennung, Namensableitung, GLB-Magic
- `CompressedModelReaderTest` — Draco/meshopt/KTX2-Erkennung, Entscheidungslogik
  und Hinweistexte
- `WebViewSetupTest` — User-Agent-Bereinigung (`wv`/`Version/4.0` raus,
  echte Chrome-Version bleibt)
- `LoginDomainsTest` — welche Login-Seiten einen echten Browser brauchen
- `FormatDetectionTest` — Formatbestimmung über Magic Bytes statt Endung raten
- `UserAgentSanitizingTest` — WebView-Marker raus, echte Chrome-Version bleibt
- `ExportResultContractTest` — der Vertrag zwischen JS-Helfern und App
- `LanguageTest` — Sprachkürzel, Rückfall auf Englisch, Vorschlag aus der
  Systemsprache
- `StringsParityTest` — beide Sprachfassungen vollständig gefüllt, keine
  vergessene Übersetzung, Format-Funktionen zeigen ihre Werte
- `HelpTextTest` — `**fett**`-Auszeichnung inklusive fehlertoleranter
  Behandlung eines vergessenen Sternchenpaars
- `NetworkModelFilterTest` — was im Netzwerkverkehr als Modell gilt (und
  was nicht: Skripte, Bilder, Fonts, Analytics)
- `ModelVerdictTest` — Inhaltsprüfung vor dem Speichern: HTML-Fehlerseiten,
  leere Antworten und Fremdtypen werden verworfen
- `SceneExportStoreTest` — Chunk-Speicherung, Grenzen vor dem Schreiben,
  Aufräumen abgebrochener Exporte
- `BridgeTrustTest` — Herkunftsprüfung für die App-eigenen Dekoder-Dateien
- `AddressInputTest` — Adresse oder Suche in der Adressleiste
- `SettingsNormalizeTest` — Startseite und Suchmaschine normalisieren
- `ConsentFlowTest` — Überspringen der Einführung ist keine Einwilligung
- `LibraryQueryTest` — Suche über Name, Quell-URL, Seite, Format und
  Kompressionszustand, „unkomprimiert" vor „komprimiert", alle Sortierarten
- `SelectionModelTest` — Mehrfachauswahl: umschalten, alle auswählen (auch
  bei leerer Liste), gelöschte IDs aufräumen, Auswahlmodus endet von selbst
- `ModelAnnouncementTest` — was Screenreader für eine Modellkarte vorlesen,
  inklusive Auswahlzustand (der sonst nur über Farbe gezeigt würde)
- `ExportFileNameTest` — Dateiname beim Export: „Modell 2.0" bekommt eine
  Endung, Kürzen verliert die Endung nicht, keine versteckten Dateien
- `ModelMimeTest` — MIME-Typ je Format, und dass Erkennung und Zuordnung
  nicht auseinanderdriften (sonst wird eine Datei geöffnet, aber keine App
  findet sie)
- `GlbParserFileTest` — Parser über den Dateipfad: große BIN-Chunks,
  abgeschnittene Dateien, falsche Magic Bytes, Version 1
- `HtmlLimitTest` — die 8-MB-Grenze für HTML im Injektionspfad, inklusive
  unbekannter Länge (chunked)
- `BusyStatusTest` — Rückmeldung bei langen Vorgängen: ab wann „dauert
  länger", was abbrechbar sein soll, Zeitangabe
- `MessageDeliveryTest` — dass ein zweiter gleicher Fehler ebenfalls
  gezeigt wird (vorher blieb er unsichtbar)
- `SearchTemplateTest` — Suchvorlage normalisieren: jedes Schema bleibt
  stehen (auch `file://`), kein doppelter `q`-Parameter
- `SourceUrlTest` — Herkunfts-URL selbst erzeugter Modelle: verschiedene
  Seiten und wiederholte Exporte müssen unterscheidbar sein (vorher wurden
  spätere Exporte als Dubletten verworfen)
- `AnimationInfoTest` — Animationen auswerten statt zählen: leere Kanäle,
  tote Zielknoten, `matrix` auf animierten Knoten, Skin ohne gültige Gelenke
- `AnimationStatusTest` — der Zustand, der die Frage „läuft das?" beantwortet
  (Rigging ohne Animation ist eine starre Pose, keine Animation)
- `ExportFidelityTest` — nach dem Szene-Export nachzählen, ob Animationen und
  Rigging erhalten sind
- `AnimationSummaryTest` — was in der Detailansicht steht und was nicht
- `GltfReferencesTest` — welche Verweise eine glTF nach außen hat
  (eingebettet, relativ, fern, unsicher) und wann sie vollständig ist
- `GltfSiblingsTest` — relative Pfade gegen die URL der JSON auflösen
  (`../`, `/pfad`, protokollrelativ, Ports, Ausbruch über den Wurzelpunkt)
- `GltfRepackerTest` — `.gltf` + Geschwisterdateien zu GLB umpacken, mit
  Rundlauf: Geometrie, Indices und Bilddaten müssen byteweise gleich sein
- `PreviewDiagnosisTest` — warum die Vorschau scheitert (Format, externe
  Verweise, leere Datei) statt eines Sammelsatzes für alles
- `ExportExpectationsTest` — was die Seite vor dem Export hatte: anmelden,
  einmal abholen, nach Frist aufräumen; plus Vertragstest über die
  Export-Skripte beider Engines
- `SaveFailureTest` — warum ein Speichervorgang scheiterte, und welche
  Ursache bei mehreren Fehlern genannt wird
- `ReleaseArtifactsTest` — ProGuard, Manifest, Backup-Regeln, Berechtigungen,
  Assets, JS-Klammerbilanz, minSdk; inklusive Selbsttests der Prüfwerkzeuge
- `AcceptanceTest` — ganze Abläufe vom Erkennen bis zum Export
- `ReleaseMessagesTest` — keine Meldungstexte in der Extraktionsschicht
- `BridgeMessagesTest` — Meldungen aus dem Inneren, in beiden Sprachen
- `ModelWarningsTest` — Auffälligkeiten eines Modells, die vorher niemand sah

## Bedienung in Kurzform

- **Adressleiste** zeigt die aktuelle Seite, `←` geht zurück, ohne Schema
  wird `https://` ergänzt, reine Suchbegriffe gehen an eine Suchmaschine.
- **Menü (⋮)**: Seite im echten Browser öffnen (für Google-Login),
  Cookies löschen (abmelden), Startseite.
- **Extrahieren** (Knopf unten rechts) versucht nacheinander: Three.js-Szene,
  Babylon-Szene, Rekonstruktion aus WebGL-Puffern.
- **Erkannt-Panel**: listet gefundene Modelle; ein Häkchen bedeutet
  „liegt schon in der Bibliothek".
- **Bibliothek**: Suche, Favoriten-Filter, Sortierung, Speicherbelegung.
- **Detailansicht**: 3D-Vorschau, Metadaten, Export, Öffnen, Teilen,
  Umbenennen, Löschen mit Rückfrage.
- **Einstellungen**: Strategien ein/aus, Entpacken, Zeitlimit und
  Größenlimit für Downloads, Sprache, Speicher aufräumen, Einführung erneut
  zeigen.
- **Hilfe**: Suche oben eintippen (durchsucht Titel und Text) oder einen
  Abschnitt antippen. Bei aktiver Suche sind alle Treffer aufgeklappt.
- **Sprache wechseln**: `EN`/`DE` im Browser-Kopf oder unter Einstellungen →
  Sprache. Die geöffnete Seite und eine laufende Anmeldung bleiben erhalten.
- **Tab-Wechsel unterbricht nichts**: Die WebView läuft weiter, erkannte
  Modelle und die Anmeldung bleiben beim Wechsel in die Bibliothek erhalten.
- **Startseite und Suchmaschine** sind in den Einstellungen frei wählbar
  (jeder Viewer funktioniert als Startseite).

## Rechtlicher Hinweis — Verantwortung liegt beim Nutzer

ThreeD speichert 3D-Modelle, die von dir geöffnete Webseiten ohnehin an dein
Gerät übertragen. Die Verantwortung für die Nutzung liegt ausdrücklich bei
dir:

- Prüfe, ob du die Rechte am Modell hast (Urheberrecht, Lizenz, AGB der Seite).
- Halte Lizenzhinweise ein (z. B. CC-BY mit Namensnennung).
- Keine Umgehung von Bezahlschranken, Zugangskontrollen oder Kopierschutz —
  ThreeD entschlüsselt nichts und umgeht kein DRM.
- Melde dich nur auf Seiten an, denen du vertraust; Zugangsdaten gehen
  ausschließlich an die von dir aufgerufene Seite.

Die App weist beim ersten Start im Schritt „Rechtliches" der Einführung
darauf hin; die Bestätigung ist ein eigener Schritt und wird getrennt
gespeichert. Wer die Einführung überspringt, bekommt den Hinweis weiterhin zu
sehen. Alle Daten bleiben lokal auf dem Gerät — kein Tracking, keine Analyse,
keine Werbung.
