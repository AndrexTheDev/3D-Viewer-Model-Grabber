# ThreeD — Recherche: 3D-Modelle aus Online-Viewern extrahieren (Android)

> **App-Name:** ThreeD
> **Ziel:** Eine Android-App, die 3D-Modelle aus beliebigen Online-3D-Viewern
> (Webseiten mit WebGL-Viewern) direkt als **GLB** extrahiert — mit so vielen
> Informationen wie der Viewer hergibt: Geometrie, Materialien, Texturen,
> Animationen, Skins, Metadaten. Nur freie/Open-Source-Komponenten.
>
> Diese Datei dokumentiert die systematische Recherche: Wie Online-Viewer
> funktionieren, welche Extraktionsstrategien existieren, was im GLB-Format
> steckt, welche Kompressionen zu beachten sind, wie die Android-Architektur
> aussieht und wie die UI gestaltet ist.

---

## Inhaltsverzeichnis

1. [Grundlagen: Wie Online-3D-Viewer funktionieren](#1-grundlagen-wie-online-3d-viewer-funktionieren)
2. [Die fünf Extraktionsstrategien im Detail](#2-die-fünf-extraktionsstrategien-im-detail)
3. [Das GLB-Format im Detail](#3-das-glb-format-im-detail)
4. [Kompression: Draco, meshopt, KTX2](#4-kompression-draco-meshopt-ktx2)
   - [4a. „Verschlüsselte" Modelle — was wirklich dahintersteckt](#4a-verschlüsselte-modelle-was-in-der-praxis-wirklich-dahintersteckt)
   - [4b. Kompression auflösen](#4b-kompression-auflösen--der-weg-zu-sauberen-modellen)
   - [4c. Anmeldung im App-Browser (Google & Co.)](#4c-anmeldung-im-app-browser-google--co)
   - [4d. Verantwortung des Nutzers](#4d-verantwortung-des-nutzers)
5. [Was alles extrahiert werden kann (Informationsgehalt)](#5-was-alles-extrahiert-werden-kann-informationsgehalt)
6. [Android-Architektur](#6-android-architektur)
7. [Freie Komponenten (nur Open Source)](#7-freie-komponenten-nur-open-source)
8. [UI/GUI-Design](#8-uigui-design)
9. [Datenfluss & Pipeline](#9-datenfluss--pipeline)
10. [Limitationen, Risiken & Rechtliches](#10-limitationen-risiken--rechtliches)
11. [Roadmap](#11-roadmap)
12. [Quellen](#12-quellen)
13. [Fehleranalyse: was tatsächlich kaputt war](#13-fehleranalyse-was-beim-prüfen-der-app-tatsächlich-kaputt-war)
14. [Zweite Prüfrunde: Fehler in der Extraktions-Engine](#14-zweite-prüfrunde-fehler-in-der-extraktions-engine)
15. [Dritte Prüfrunde: Sprache, Hilfe und Einführung](#15-dritte-prüfrunde-sprache-hilfe-und-einführung)
16. [Vierte Prüfrunde: Datenmüll, Speicher und Sitzungsverlust](#16-vierte-prüfrunde-datenmüll-speicher-und-sitzungsverlust)
17. [Fünfte Prüfrunde: Suche, Mehrfachauswahl und Bedienhilfe](#17-fünfte-prüfrunde-suche-mehrfachauswahl-und-bedienhilfe)
18. [Sechste Prüfrunde: Export, Öffnen und Dateizugriffe](#18-sechste-prüfrunde-export-öffnen-und-dateizugriffe)
19. [Siebte Prüfrunde: Speicher bei großen Dateien](#19-siebte-prüfrunde-speicher-bei-großen-dateien)
20. [Achte Prüfrunde: Stille Wartezeit](#20-achte-prüfrunde-stille-wartezeit)
21. [Neunte Prüfrunde: Meldungen, die niemand sieht](#21-neunte-prüfrunde-meldungen-die-niemand-sieht)
22. [Zehnte Prüfrunde: Adressen, die falsch zusammengesetzt wurden](#22-zehnte-prüfrunde-adressen-die-falsch-zusammengesetzt-wurden)
23. [Elfte Prüfrunde: Exporte, die sich gegenseitig löschten](#23-elfte-prüfrunde-exporte-die-sich-gegenseitig-löschten)
24. [Animationen und Rigging](#24-animationen-und-rigging)
25. [Dateien, die allein nicht funktionieren](#25-dateien-die-allein-nicht-funktionieren)
26. [Prüfungen, die nur auf einem Weg liefen](#26-prüfungen-die-nur-auf-einem-weg-liefen)
27. [Abschluss: was Tests nicht sehen](#27-abschluss-was-tests-nicht-sehen)
28. [Systematische Schlussprüfung: die Schichten unter der Oberfläche](#28-systematische-schlussprüfung-die-schichten-unter-der-oberfläche)
29. [Abdeckung: alle Viewer, alle Informationen](#29-abdeckung-alle-viewer-alle-informationen)
30. [Was der Exporteur still wegwirft](#30-was-der-exporteur-still-wegwirft)
31. [Der Weg vom GLB bis zur Anzeige](#31-der-weg-vom-glb-bis-zur-anzeige)
32. [Zustand, Zeit und Glaube an die Datei](#32-zustand-zeit-und-glaube-an-die-datei)
33. [Der Content-Type ist eine Behauptung](#33-der-content-type-ist-eine-behauptung)
34. [Ein laufender Export ist nicht veraltet](#34-ein-laufender-export-ist-nicht-veraltet)
35. [Eine Prüfung außerhalb des Locks ist keine Prüfung](#35-eine-prüfung-außerhalb-des-locks-ist-keine-prüfung)
36. [Prüfen und Verbrauchen müssen ein Schritt sein](#36-prüfen-und-verbrauchen-müssen-ein-schritt-sein)
37. [Zwei Meldungen, ein Objekt](#37-zwei-meldungen-ein-objekt)
38. [Wer zuhört, muss vorher da sein](#38-wer-zuhört-muss-vorher-da-sein)
39. [Auch eine Obergrenze braucht ein Schloss](#39-auch-eine-obergrenze-braucht-ein-schloss)
40. [Ergebnis der Achse „Nebenläufigkeit und Ablaufsteuerung“](#40-ergebnis-der-achse-nebenläufigkeit-und-ablaufsteuerung)
41. [Eine Prüfung, die nur eine Engine kennt](#41-eine-prüfung-die-nur-eine-engine-kennt)
42. [Der Adapter verschwieg, was er nicht überträgt](#42-der-adapter-verschwieg-was-er-nicht-überträgt)
43. [Eine Deklaration ist keine Beobachtung](#43-eine-deklaration-ist-keine-beobachtung)
44. [Metadaten stehen an jeder Stelle](#44-metadaten-stehen-an-jeder-stelle)
45. [Melden ist kein Ersatz für Übertragen](#45-melden-ist-kein-ersatz-für-übertragen)
46. [Die zweite UV-Ebene](#46-die-zweite-uv-ebene)
47. [VEC4 ist nicht eindeutig](#47-vec4-ist-nicht-eindeutig)
48. [VEC3 ist auch nicht eindeutig](#48-vec3-ist-auch-nicht-eindeutig)
49. [Ergebnis der Achse „Vollständigkeit des Exports“](#49-ergebnis-der-achse-vollständigkeit-des-exports)
50. [Splat-Modelle ohne Endung](#50-splat-modelle-ohne-endung)
51. [Ein Format, das niemand kannte](#51-ein-format-das-niemand-kannte)
52. [Gemeldete Metadaten, die nie ankamen](#52-gemeldete-metadaten-die-nie-ankamen)
53. [Die Client-Side-Capture: was WebGL preisgibt](#53-die-client-side-capture-was-webgl-preisgibt)
54. [Drei Fehler im eigenen Code der letzten Runde](#54-drei-fehler-im-eigenen-code-der-letzten-runde)
55. [Sechzehn Meshes — und kein Wort darüber](#55-sechzehn-meshes--und-kein-wort-darüber)
56. [Zwei Befunde am selben Kommentar](#56-zwei-befunde-am-selben-kommentar)
57. [`first` wurde gespeichert und nie benutzt](#57-first-wurde-gespeichert-und-nie-benutzt)

---

## 1. Grundlagen: Wie Online-3D-Viewer funktionieren

Fast alle Online-3D-Viewer im Web basieren auf **WebGL** und einer von drei
JavaScript-Bibliotheken:

| Engine | Lizenz | Verbreitung | Modell-Loader | Exporter |
|---|---|---|---|---|
| **Three.js** | MIT | Sehr hoch (Standard) | `GLTFLoader`, `OBJLoader`, `FBXLoader`, `STLLoader`, `PLYLoader`, `DRACOLoader`, `KTX2Loader` | `GLTFExporter` (→ GLB) |
| **Babylon.js** | Apache 2.0 | Hoch (Microsoft, Konfiguratoren) | `SceneLoader` (glTF, GLB, OBJ, STL, …) | `GLTF2Export.GLBAsync` (→ GLB) |
| **model-viewer** (Google) | Apache 2.0 | Hoch (Produktseiten, AR) | glTF/GLB, USDZ | — (nur Anzeige) |
| **A-Frame** | MIT | Mittel (WebXR) | `<a-asset-item>` | — |
| Eigenbau / WebGL pur | — | Selten | Eigene Parser | — |

**Wichtig für die Extraktion:** In allen Fällen muss das Modell irgendwann als
Datei über das Netzwerk geladen werden (`.glb`, `.gltf` + `.bin` + Texturen,
`.obj` + `.mtl`, `.fbx`, `.usdz`, `.stl`, …) — oder es liegt bereits als
Szene im Speicher der Engine (Three.js-`Scene`, Babylon-`Scene`). Genau an
diesen beiden Punkten setzt die Extraktion an (siehe Strategien 1–3).

### Wie ein Modell typischerweise geladen wird

1. Die Seite lädt HTML/JS/CSS.
2. Das JS ruft `GLTFLoader.load(url)` bzw. `SceneLoader.AppendAsync(url)` auf.
3. Der Loader macht einen `fetch()`/`XMLHttpRequest` auf die Modell-URL
   (oft von einer CDN, z. B. `cdn.example.com/models/shoe.glb`).
4. Die Antwort (ArrayBuffer) wird geparst, Texturen werden als Bilder geladen
   (`<img>` oder `fetch`), alles wird in GPU-Buffer hochgeladen und gerendert.

> **Konsequenz:** Wer den Netzwerkverkehr der WebView mitschneidet *und*
> zusätzlich die JS-Loader abfängt, sieht jedes Modell — unabhängig davon,
> welche Engine die Seite nutzt.

---

## 2. Die fünf Extraktionsstrategien im Detail

Die Strategien werden in ThreeD **kombiniert** und nach Priorität angewendet.
Jede Strategie liefert eine andere Qualität/Fidelity. Die App wählt
automatisch die beste verfügbare.

### Strategie A — Szene-Re-Export (höchste Fidelity) ⭐

**Idee:** Statt die Originaldatei zu kopieren, wird die *live Szene* im
Viewer per offiziellem Exporter als GLB neu serialisiert. Das Ergebnis ist
das Modell **exakt wie angezeigt** — inklusive aller Transformationen,
die die Seite vorgenommen hat (Skalierung, Position, Material-Anpassungen).

**Three.js:**
- Die Szene finden: Viele Seiten legen sie global ab (`window.scene`,
  `window.viewer`), Three.js DevTools registrieren `window.__THREE_DEVTOOLS__`,
  oder man findet sie über den Renderer (`renderer.info` / Canvas-Hook).
- `GLTFExporter` (Three.js Addon, MIT) injizieren und aufrufen:
  ```js
  const exporter = new GLTFExporter();
  exporter.parse(scene, (result) => {
    // result ist ArrayBuffer (binary: true) → Base64 → an Android senden
  }, (err) => {}, { binary: true, onlyVisible: true, trs: false });
  ```
- Der Exporter unterstützt: Meshes, Materialien (PBR), Texturen, Animationen,
  Skins, Morph Targets, KHR_lights_punctual, KHR_materials_unlit,
  KHR_texture_transform. Option `maxTextureSize` begrenzt Texturauflösung.

**Babylon.js:**
- Szene finden: `BABYLON.Engine.LastCreatedScene` oder über die Engine.
- `GLTF2Export.GLBAsync(scene, "model")` aus `@babylonjs/serializers`
  (Apache 2.0) aufrufen → GLB-ArrayBuffer.
- Unterstützt: PBRMaterial, StandardMaterial (→ MetallicRoughness),
  SpecularGlossiness (→ MetallicRoughness), Node-Animationen, Skinning,
  Morph Targets, Draco-Kompression optional (`meshCompressionMethod: "Draco"`).

**Vorteile:** Vollständige, transformierte Szene; funktioniert auch, wenn das
Originalformat proprietär/verschlüsselt ist, solange es gerendert wird.
**Nachteile:** Exporter muss vorhanden sein (wird von ThreeD mitgeliefert und
injiziert); manche Shader-/Custom-Materialien gehen verloren; KTX2-Texturen
werden beim Export nach PNG/JPEG dekodiert (größer, aber kompatibler).

### Strategie B — Netzwerk-Interception in der WebView

**Idee:** `WebViewClient.shouldInterceptRequest()` (Android API 21+) wird für
**jede** Subresource der WebView aufgerufen — HTML, CSS, JS, Bilder, Fonts
**und** Modell-Dateien (fetch/XHR/`<img>`). Die App erkennt Modell-Requests
an URL-Endung, Content-Type oder Magic Bytes und sichert sie.

```kotlin
override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
    val url = request.url.toString()
    if (ModelDetector.isModelUrl(url)) {
        // URL + Header merken, Datei wird per OkHttp nachgeladen
        // (inkl. Cookies der WebView) oder hier direkt gecacht
        captureQueue.offer(PendingCapture(url, request.requestHeaders))
    }
    return null // null = WebView lädt normal weiter
}
```

**Vorteile:** Sieht *alle* Netzwerk-Requests (auch aus iframes), kein JS nötig,
bit-exakte Originaldateien.
**Nachteile:** Liefert nur die URL, nicht den Response-Body — der Body muss
nachgeladen werden (OkHttp mit WebView-Cookies). Sieht keine `blob:`-URLs,
keine WebSocket-Daten, keine Service-Worker-Antworten, keine
`data:`-URLs (Base64-Modelle). Signierte URLs (z. B. CloudFront) können
ablaufen — deshalb wird sofort nachgeladen.

### Strategie C — JS-Hooking (fetch / XHR / Blob-URL)

**Idee:** Ein Hook-Script wird **vor** den Seitenskripten injiziert und
ersetzt `window.fetch` und `XMLHttpRequest`, um jede Antwort als ArrayBuffer
zu klonen und — falls es ein Modell ist — Base64-kodiert an die native Seite
zu schicken (via `@JavascriptInterface`). Zusätzlich wird
`URL.createObjectURL` überwacht, um `blob:`-URLs aufzulösen (Blob per
`FileReader`/`fetch(blobUrl)` lesen).

```js
// hooks.js (Auszug)
const origFetch = window.fetch.bind(window);
window.fetch = async function (input, init) {
  const res = await origFetch(input, init);
  const url = typeof input === 'string' ? input : input.url;
  if (ThreeDDetector.isModelUrl(url)) {
    const buf = await res.clone().arrayBuffer();
    ThreeDBridge.onModelData(url, b64encode(buf)); // → Android
  }
  return res;
};
```

**Injektionszeitpunkt ist kritisch:** Das Hook-Script muss laufen, *bevor*
die Seite ihre Loader aufruft. Techniken:
1. `onPageStarted` + `evaluateJavascript` — funktioniert in der Praxis für
   die meisten Seiten, da Frameworks ihre Loader erst nach DOM-Ready starten.
2. **Robuster:** HTML-Antwort in `shouldInterceptRequest` abfangen und
   `<script>hooks.js</script>` direkt nach `<head>` einfügen (Main-Frame).
   Das garantiert: Hook ist vor jedem Seitenskript aktiv.

**Vorteile:** Liefert die echten Bytes (auch `blob:`/`data:`), sieht
Request-Header, funktioniert für fetch- und XHR-basierte Loader.
**Nachteile:** Mehr Speicher (ArrayBuffer-Kopie); große Modelle (100 MB+)
sollten gestreamt/chunked übertragen werden; CSP kann Injektion blockieren
(bei `evaluateJavascript` meist nicht, da es außerhalb der CSP läuft).

### Strategie D — DOM-Scanning & direkter Download

**Idee:** Die Seite wird nach Modell-Referenzen durchsucht:
- `<model-viewer src="…">`, `<a-asset-item src="…">`
- `data-src`, `data-url`, `data-model`, `data-glb`, `data-gltf`-Attribute
- JSON-Konfigurationen in `<script>`-Tags (z. B. `"modelUrl": "…/x.glb"`)
- CSS-`url()`-Referenzen

Gefundene URLs werden per OkHttp (mit WebView-Cookies) heruntergeladen.
Das ist die Strategie der bekannten Chrome-Extensions (z. B.
„3D Model Extractor", „3D Downloader") — sie nutzen zusätzlich die
`webRequest`-API, die es auf Android nicht gibt; dort übernimmt
`shouldInterceptRequest` diese Rolle.

**Vorteile:** Findet Modelle auch ohne dass sie geladen wurden (z. B. Varianten).
**Nachteile:** Nur URLs, keine Garantie, dass die Datei noch gültig ist.

### Strategie E — WebGL-Buffer-Hooking (Fallback, letzte Instanz)

**Idee:** Für Eigenbau-Viewer ohne bekannte Engine werden
`WebGLRenderingContext`-Methoden gehookt: `bufferData` (Geometrie),
`texImage2D` (Texturen), `drawElements`/`drawArrays` (Draw-Reihenfolge).
Daraus lässt sich eine Geometrie rekonstruieren.

**Vorteile:** Funktioniert prinzipiell bei *jedem* WebGL-Viewer.
**Nachteile:** Nur Meshes (keine Materialien, Animationen, Hierarchie),
Texturen nur als rohe Pixel (Format-Erkennung nötig), sehr aufwändig,
fragil bei WebGL2/Vertex-Array-Objects/Interleaved Buffers. Nur als
Notfall-Fallback vorgesehen.

### Strategie-Priorität in ThreeD

```
1. Szene-Re-Export (A)      → bestes Ergebnis, wenn Szene zugänglich
2. JS-Hooking (C)           → Originalbytes, inkl. blob:/data:
3. Netzwerk-Interception (B)→ Originalbytes via Nachladen
4. DOM-Scanning (D)         → URLs für manuellen Download
5. WebGL-Hooking (E)        → Notfall-Fallback
```

Alle Strategien laufen parallel; der Nutzer sieht im „Erkannt"-Panel alle
Funde mit Quelle und Qualität und wählt, was er speichert.

---

## 3. Das GLB-Format im Detail

GLB ist die Binär-Variante von **glTF 2.0** (Khronos Group, offener Standard,
„JPEG of 3D"). Alles — Szene, Geometrie, Texturen, Animationen — in **einer**
Datei. Aufbau:

```
┌─────────────────────────────────────────────────────────────┐
│ GLB Header (12 Bytes)                                       │
│   magic   uint32 = 0x46546C67  ("glTF")                     │
│   version uint32 = 2                                          │
│   length  uint32 = Gesamtdateigröße                          │
├─────────────────────────────────────────────────────────────┤
│ JSON Chunk                                                  │
│   chunkLength uint32                                          │
│   chunkType   uint32 = 0x4E4F534A  ("JSON")                 │
│   chunkData   UTF-8 JSON, mit Leerzeichen auf 4 Bytes       │
│               aufgefüllt (Padding)                          │
├─────────────────────────────────────────────────────────────┤
│ BIN Chunk (optional)                                        │
│   chunkLength uint32                                          │
│   chunkType   uint32 = 0x004E4942  ("BIN\0")               │
│   chunkData   Rohdaten (Geometrie, Animation, eingebettete  │
│               Bilder), mit Nullbytes auf 4 Bytes aufgefüllt │
└─────────────────────────────────────────────────────────────┘
```

Der JSON-Teil beschreibt die Szene als Graph:

| JSON-Bereich | Inhalt |
|---|---|
| `asset` | `version` („2.0"), `generator` (Tool), `copyright`, `minVersion` |
| `scene` / `scenes` | Einstiegspunkte (Root-Nodes) |
| `nodes` | Hierarchie: Name, TRS-Transformation (Translation/Rotation/Scale) oder Matrix, Mesh-/Kamera-/Skin-Referenz |
| `meshes` → `primitives` | Geometrie + Material pro Primitive; Attribute: `POSITION`, `NORMAL`, `TANGENT`, `TEXCOORD_0…n`, `COLOR_0`, `JOINTS_0`, `WEIGHTS_0`; `indices`, `mode`, `targets` (Morph) |
| `accessors` | Typisierte Sicht auf Daten: `componentType` (5120=BYTE … 5126=FLOAT), `type` (SCALAR/VEC2/VEC3/VEC4/MAT4), `count`, `min`/`max` |
| `bufferViews` | Byte-Bereiche in einem Buffer (`byteOffset`, `byteLength`, `byteStride`, `target`) |
| `buffers` | Rohdaten-Blöcke; Buffer 0 ohne `uri` = der BIN-Chunk |
| `materials` | PBR: `baseColorFactor`/`baseColorTexture`, `metallicFactor`, `roughnessFactor`, `metallicRoughnessTexture`, `normalTexture`, `occlusionTexture`, `emissiveFactor`/`emissiveTexture`, `alphaMode`, `doubleSided` |
| `textures` / `images` / `samplers` | Bildreferenzen (URI oder `bufferView`+`mimeType` = eingebettet), Filterung/Wrapping |
| `animations` | Kanäle (Node-TRS, Morph-Weights), Sampler (Interpolation: LINEAR/STEP/CUBICSPLINE), Input-/Output-Accessors |
| `skins` | Skelette: `joints`, `skeleton`, `inverseBindMatrices` |
| `cameras`, `lights` | Kamera-Parameter; Licht via `KHR_lights_punctual` |
| `extensionsUsed` / `extensionsRequired` | Verwendete/pflichtige Erweiterungen |
| `extras` | Beliebige Zusatzdaten (an jedem Objekt möglich) |

**Wichtig:** GLB komprimiert *nicht* von sich aus — es ist ein Container.
Geometrie liegt roh vor, außer eine Kompressions-Extension ist verwendet
(siehe Kapitel 4). PNG/JPEG-Texturen behalten ihre eigene Kompression.

---

## 4. Kompression: Draco, meshopt, KTX2

Moderne Viewer liefern Modelle oft komprimiert aus. ThreeD muss diese
Formate **dekodieren**, um ein universell lesbares GLB zu erzeugen.

| Verfahren | Was | Extension | Decoder (frei) | Bemerkung |
|---|---|---|---|---|
| **Draco** (Google) | Geometrie (Positionen, Normalen, UVs, Indizes) | `KHR_draco_mesh_compression` | Draco WASM (Apache 2.0), ~286 KB | Bis ~95 % kleiner; `extensionsRequired`, d. h. ohne Decoder nicht lesbar |
| **meshoptimizer** | Attribute, Indizes, Animation, Morph | `EXT_meshopt_compression` (ratifiziert), `KHR_meshopt_compression` (Release Candidate) | meshoptimizer WASM (MIT) | Schnelleres Dekodieren als Draco, GPU-freundlich |
| **Basis Universal / KTX2** | Texturen (GPU-Blockformate BC/ASTC/ETC2) | `KHR_texture_basisu` | KTX2-Transcoder (Apache 2.0) | Textur bleibt im VRAM komprimiert; zum Export nach PNG/JPEG transkodieren |
| **KHR_mesh_quantization** | Quantisierte Attribute | — | — | Tritt oft mit meshopt auf |

**Strategie in ThreeD:**
- **Originaldatei wurde per Netzwerk/JS-Hooking gefangen** → GLB wird
  *unverändert* gespeichert (inkl. Kompression). Der Nutzer bekommt exakt
  das, was der Viewer nutzt. Zum Anzeigen in der App dekodiert der
  Vorschau-Viewer (Filament/SceneView bzw. Three.js) selbst.
- **Szene-Re-Export** → Exporter erzeugt unkomprimiertes GLB (ggf. mit
  Option „Draco-komprimiert exportieren" für kleinere Dateien).
- Optionaler **Optimierungs-Schritt** (gltf-transform, MIT): Draco/meshopt
  entpacken, Texturen nach PNG/JPEG, Duplikate entfernen → maximal
  kompatibles GLB.

---

## 4a. „Verschlüsselte" Modelle: Was in der Praxis wirklich dahintersteckt

Nutzer sprechen oft von „verschlüsselten" Modellen. Systematisch geprüft
gibt es dafür vier völlig unterschiedliche Ursachen — und nur die ersten
beiden sind technisch lösbar:

| Erscheinung | Tatsächliche Ursache | Lösung in ThreeD |
|---|---|---|
| Modell lädt nicht / bleibt grau | **Kompression** (Draco, meshopt, KTX2) — ohne Decoder zeigt der Viewer nichts | Decoder mitliefern und beim Speichern entpacken (Abschnitt 4b) |
| Modell nur in der Seite sichtbar, keine Datei | Geometrie existiert nur im GPU-Speicher, kein GLB wird geladen | WebGL-Puffer rekonstruieren (Strategie E) |
| „Encrypted" / „protected" im Dateinamen | oft nur ein **signierter Link** (CloudFront/SAS-Token) | Cookies und Referer mitschicken (Strategie B) |
| Wirklich verschlüsselt (z. B. DRM, AES) | Inhalt ist ohne Schlüssel nicht lesbar | **nicht unterstützt** — die App umgeht keinen Kopierschutz |

Rechtlich und technisch wichtig: ThreeD entschlüsselt nichts. Es speichert
und entpackt nur, was die geöffnete Seite ohnehin an das Gerät überträgt.
Ein echtes Verschlüsselungsverfahren (DRM) wird ausdrücklich nicht
umgangen; die Verantwortung liegt beim Nutzer.

## 4b. Kompression auflösen — der Weg zu „sauberen" Modellen

Ein komprimiertes GLB ist gültig, aber ohne passenden Decoder in vielen
Programmen unbrauchbar. Für ein sauberes Ergebnis muss die Datei
**entpackt und neu geschrieben** werden. ThreeD macht das mit einem
selbst enthaltenen Three.js-Bundle (MIT) und den offiziellen Decodern:

```
GLB (Draco/meshopt/KTX2)
   │  GLTFLoader.parseAsync()  +  DRACOLoader / KTX2Loader / MeshoptDecoder
   ▼
Three.js-Szene (normale BufferGeometry + DataTexture)
   │  GLTFExporter.parse({ binary: true, maxTextureSize })
   ▼
GLB ohne extensionsRequired  →  lädt in Blender, Godot, Windows-3D-Viewer …
```

Wichtige technische Entscheidungen:

- **Decoder lokal, nicht vom CDN.** DRACOLoader und KTX2Loader laden ihre
  WASM-Dateien normalerweise per HTTP nach. In einer fremden Seite würde
  das an CSP oder CORS scheitern. ThreeD liefert die Dateien deshalb
  über eine eigene virtuelle Herkunft (`https://threed.local/decoders/…`)
  aus den App-Assets aus — `shouldInterceptRequest` beantwortet sie direkt.
- **WASM statt JS-Decoder.** `draco_decoder.wasm` (188 KB) ist deutlich
  schneller als der 504-KB-JS-Fallback.
- **`detectSupport(renderer)`** wählt das richtige KTX2-Zielformat
  (ASTC/ETC2 auf Android). Ohne diese Erkennung schlägt das Transcoding fehl.
- **Original bleibt erhalten.** Das entpackte Modell wird zusätzlich
  gespeichert; die Originaldatei wird nicht überschrieben (Rückverfolgbarkeit).
- **Größenlimit.** Texturen werden beim Re-Export auf 4096 px begrenzt
  (`maxTextureSize`), um Speicherprobleme auf Mobilgeräten zu vermeiden.

Getestet wird das mit 62 Unit-Tests; die Kompressions-Erkennung
(`CompressedModelReader`) ist vollständig ohne Android-Abhängigkeiten
testbar.

## 4c. Anmeldung im App-Browser (Google & Co.)

Ein eingebauter Browser ist für 3D-Viewer unverzichtbar — und genau dort
scheitern Anmeldungen. Systematisch recherchierter Stand:

**Warum es scheitert**

1. Android-WebViews senden `…; wv) AppleWebKit/… Version/4.0 Chrome/…`
   im User-Agent. Das `wv`-Token und `Version/4.0` markieren die App als
   eingebetteten Browser.
2. Google **blockiert** seine OAuth- und Login-Endpunkte in eingebetteten
   WebViews per Richtlinie seit 30.09.2021 (HTTP 403
   `disallowed_useragent`). Das ist kein Bug, sondern eine bewusste
   Sicherheitsentscheidung: In einem WebView kann die Host-App Skripte
   einschleusen und Cookies lesen — der Nutzer kann die Adressleiste
   nicht zur Prüfung nutzen.
3. Viele Seiten liefern WebViews zusätzlich eine abgespeckte Oberfläche
   oder Fehlermeldungen wie „Browser nicht unterstützt".

**Was ThreeD tut (drei Stufen)**

| Stufe | Maßnahme | Wirkung |
|---|---|---|
| 1 | User-Agent bereinigen: `; wv` und `Version/4.0` entfernen, **echte** Chrome-Version behalten | Keine falsche Versionsangabe; Seiten behandeln die App wie Chrome Mobile |
| 2 | Login-Domains (Google, Apple, Microsoft) in **Chrome Custom Tabs** öffnen | Erfüllt Googles Richtlinie (echter Browser mit Adressleiste), Nutzer kann die Domain prüfen |
| 3 | Cookies: Drittanbieter-Cookies an, `CookieManager.flush()`, Multi-Window für Popups | Sitzung bleibt nach Rückkehr und App-Neustart erhalten |

Bewusst **nicht** gemacht: eine erfundene Chrome-Version eintragen. Das
wäre eine Täuschung der Gegenseite und würde bei korrekter Erkennung
sogar neue Fehler erzeugen. Die Bereinigung entfernt nur die
WebView-Marker — die gemeldete Version ist die tatsächlich installierte.

**Grenzen (ehrlich benannt):** Google verlangt für echte OAuth-Flows in
eigenen Apps RFC 8252 (externer User-Agent) — genau das leisten Custom
Tabs. Ein vollständig nahtloser Login *innerhalb* der App ist damit nicht
möglich und von Google auch nicht gewollt. Der Nutzer kehrt nach dem
Login zurück; die Sitzung liegt im gemeinsamen Cookie-Store.

## 4d. Verantwortung des Nutzers

ThreeD ist ein Werkzeug zum Speichern von Daten, die eine von dir
geöffnete Seite ohnehin ausliefert. Die Verantwortung für die Nutzung
liegt ausdrücklich beim Nutzer:

- Nutzungsrechte am Modell prüfen (Urheberrecht, Lizenz, AGB der Seite)
- Lizenzhinweise (z. B. CC-BY) bei Weitergabe einhalten
- Keine Umgehung von Bezahlschranken, Zugangskontrollen oder Kopierschutz
- Zugangsdaten nur auf den Seiten eingeben, denen man vertraut

Die App macht das beim ersten Start in einem Dialog transparent und
speichert Modelle ausschließlich lokal auf dem Gerät.

---

## 5. Was alles extrahiert werden kann (Informationsgehalt)

„So viele Informationen wie der Viewer hergibt" — die vollständige Liste:

### Geometrie
- Positionen, Normalen, Tangenten, UV-Koordinaten (mehrere Sets),
  Vertex-Farben, Indizes, Morph-Targets (Blend Shapes)
- Node-Hierarchie mit Transformationen (TRS/Matrix), benannte Nodes
- Mehrere Meshes/Primitive pro Node, mehrere Szenen

### Materialien & Texturen
- PBR Metallic-Roughness: BaseColor, Metallic, Roughness (+ Texturen)
- Normal Maps, Occlusion, Emissive (+ Texturen), Alpha-Modi
- Erweiterungen: Clearcoat, Transmission, Iridescence, Sheen, Anisotropie,
  Specular, Volume, IOR, Unlit, Material-Varianten
- Alle Texturen eingebettet (PNG/JPEG) oder als KTX2 (wird transkodiert)

### Animationen
- Skelett-Animationen (Skins, Joints, Inverse-Bind-Matrices)
- Morph-Target-Animationen
- Node-Animationen (Position/Rotation/Skala, LINEAR/STEP/CUBICSPLINE)

### Metadaten
- `asset.generator`, `asset.copyright`, `asset.version`
- `extras` an jedem Objekt (oft: Autor, GUID, Originaldateiname, IDs)
- `KHR_xmp_json_ld` (Dublin Core: Creator, Description, Rights)
- Node-/Mesh-/Material-Namen
- `extensionsUsed`/`extensionsRequired` (Kompressions-Info)
- Statistiken, die ThreeD selbst berechnet: Vertex-/Triangle-Zahl,
  Bounding Box, Dateigröße, Texturauflösungen, Quell-URL, Zeitpunkt

### Was NICHT extrahiert werden kann
- Server-seitige Originaldateien (z. B. CAD-Quelldateien, .blend)
- Verschlüsselte/DRM-geschützte Inhalte (wird nicht umgangen)
- Daten, die der Viewer nie lädt (z. B. versteckte Varianten)
- Exakte Shader-Programme (nur das gerenderte Ergebnis ist sichtbar)

---

## 6. Android-Architektur

### Technologie-Stack (alles frei/Open Source)

| Bereich | Komponente | Lizenz |
|---|---|---|
| Sprache | Kotlin | Apache 2.0 |
| UI | Jetpack Compose + Material 3 | Apache 2.0 |
| Navigation | Navigation Compose | Apache 2.0 |
| WebView | Android WebView (System) | — |
| Netzwerk | OkHttp 4 | Apache 2.0 |
| Datenbank | Room (SQLite) | Apache 2.0 |
| Bilder (Thumbnails) | Coil 3 | Apache 2.0 |
| 3D-Vorschau | SceneView (Filament) | Apache 2.0 |
| Rendering-Engine | Filament (Google) | Apache 2.0 |
| JS-Export (in WebView) | Three.js `GLTFExporter` | MIT |
| JS-Export (Babylon) | `@babylonjs/serializers` | Apache 2.0 |
| Draco-Decoder | Draco WASM | Apache 2.0 |
| meshopt-Decoder | meshoptimizer WASM | MIT |
| KTX2-Transcoder | KTX-Software (Basis Universal) | Apache 2.0 |
| GLB-Postprocessing | gltf-transform | MIT |
| Coroutines | kotlinx.coroutines | Apache 2.0 |
| JSON | kotlinx.serialization / org.json | Apache 2.0 / BSD |

### Modulstruktur

```
app/
└── src/main/java/com/threed/app/
    ├── MainActivity.kt            # Einstieg, Compose-Theme
    ├── ThreeDApp.kt               # Application-Klasse
    ├── di/AppContainer.kt         # Manuelle Dependency Injection
    ├── data/
    │   ├── db/AppDatabase.kt
    │   ├── db/ExtractedModelEntity.kt
    │   ├── db/ExtractedModelDao.kt
    │   ├── ModelRepository.kt     # Single Source of Truth
    │   └── ModelFileStore.kt      # Dateien im internen Speicher
    ├── extraction/
    │   ├── ExtractorWebViewClient.kt  # Interception + HTML-Injektion
    │   ├── JsBridge.kt                # @JavascriptInterface (JS → Kotlin)
    │   ├── ModelDetector.kt           # URL-/Format-Erkennung
    │   └── GlbParser.kt               # GLB-Header/JSON/Metadaten-Parser
    └── ui/
        ├── ThreeDNavHost.kt
        ├── browser/BrowserScreen.kt   # WebView + Erkannt-Panel
        ├── library/LibraryScreen.kt   # Modell-Bibliothek
        ├── detail/ModelDetailScreen.kt# Vorschau + Metadaten
        └── settings/SettingsScreen.kt
```

### Kern-Komponenten im Detail

**`ExtractorWebViewClient`** — das Herzstück:
- `shouldInterceptRequest`: erkennt Modell-URLs (Strategie B), fängt die
  Main-Frame-HTML ab und injiziert `hooks.js` in den `<head>` (Strategie C).
- `onPageStarted`: injiziert zusätzlich `three_export.js`/`babylon_export.js`
  (Exporter-Helfer) und startet das DOM-Scanning (Strategie D).
- `onPageFinished`: löst Szene-Export aus, wenn der Nutzer „Extrahieren"
  tippt (Strategie A).

**`JsBridge`** (`@JavascriptInterface`):
- `onModelData(url, base64, mimeType)` — empfängt gefangene Modell-Bytes
  aus dem JS-Hook (Strategie C) und schreibt sie in den `ModelFileStore`.
- `onSceneExported(base64, engine)` — empfängt den Szene-Re-Export (A).
- `onDetectedModel(url, format, source)` — meldet DOM-/Netzwerk-Funde (B/D).
- Alle Callbacks laufen auf einem Hintergrund-Thread (WebView-Thread),
  UI-Updates über `StateFlow`.

**`GlbParser`** — liest GLB-Header (Magic, Version, Länge), JSON-Chunk und
extrahiert Metadaten/Statistiken für die Detailansicht (Vertex-/Triangle-Zahl
aus Accessors, Texturgrößen, Extensions, `asset`-Info). Reines Kotlin,
keine native Abhängigkeit.

**`ModelFileStore`** — speichert GLBs im internen Speicher
(`filesDir/models/<id>.glb`), Thumbnails als PNG, Metadaten in Room.
Export über MediaStore (Android 10+) in den Download-Ordner.

**Vorschau** — SceneView (Filament) rendert das GLB nativ mit
PBR-Materialien, HDR-Licht und Orbit-Kamera. Alternative: Three.js-Viewer
in einer zweiten WebView (für Draco/KTX2-Modelle, die Filament nicht
dekodiert). ThreeD nutzt SceneView als Standard.

### Berechtigungen & Plattform-Hinweise

- `INTERNET` — für WebView + Downloads.
- Keine Speicher-Berechtigung nötig (MediaStore + interner Speicher).
- `WebView.setWebContentsDebuggingEnabled(true)` **nur im Debug-Build**
  (Security: OWASP MASVS) — für die Entwicklung mit Chrome DevTools
  (`chrome://inspect`) nützlich, um Hooks zu testen.
- Android 9+ (API 28) als Minimum (WebView-Interception mit
  `WebResourceRequest` ab API 21, Compose ab API 21).

---

## 7. Freie Komponenten (nur Open Source)

Alle Komponenten sind frei nutzbar (keine Lizenzkosten, keine
Closed-Source-Abhängigkeiten):

| Komponente | Zweck | Lizenz | Quelle |
|---|---|---|---|
| Kotlin / Jetpack Compose | App + UI | Apache 2.0 | Google |
| Material 3 | Design-System | Apache 2.0 | Google |
| OkHttp | HTTP-Downloads | Apache 2.0 | Square |
| Room | Datenbank | Apache 2.0 | Google |
| Coil | Thumbnail-Laden | Apache 2.0 | Coil |
| SceneView | 3D-Vorschau (Compose) | Apache 2.0 | SceneView |
| Filament | Rendering-Engine | Apache 2.0 | Google |
| Three.js (+ GLTFExporter) | Szene-Export in WebView | MIT | Three.js |
| Babylon.js Serializers | Babylon-Export | Apache 2.0 | Microsoft |
| Draco (WASM) | Draco-Dekodierung | Apache 2.0 | Google |
| meshoptimizer (WASM) | meshopt-Dekodierung | MIT | Zeux |
| KTX-Software / Basis Universal | KTX2-Transkodierung | Apache 2.0 | Khronos |
| gltf-transform | GLB-Optimierung | MIT | Don McCurdy |
| glTF-Spec | Format-Standard | Khronos IP Framework (frei nutzbar) | Khronos Group |

**Ergebnis:** 100 % freie Komponenten, keine Lizenzkosten, keine
Tracking-/Analytics-SDKs, keine Werbung.

---

## 8. UI/GUI-Design

### Design-Prinzipien
- **Material 3** (Google Design-System), Dark Theme als Standard
  (3D-Content wirkt darauf am besten), dynamische Farben (Android 12+).
- **Einfach & professionell:** drei Tabs, eine Hauptaktion („Extrahieren"),
  klare Zustände (Erkannt → Gespeichert → Exportiert).
- **Deutschsprachige UI** (App-Sprache: Deutsch, weitere Sprachen später).

### Navigation (Bottom Navigation, 3 Ziele)

```
┌──────────────────────────────────────────────┐
│  ThreeD                              ⋮ Menü  │  ← Top App Bar
├──────────────────────────────────────────────┤
│                                              │
│   [ aktiver Tab-Inhalt ]                     │
│                                              │
├──────────────────────────────────────────────┤
│   ◉ Browser    ▦ Bibliothek    ⚙ Einstellungen│  ← Bottom Navigation
└──────────────────────────────────────────────┘
```

### Screen 1: Browser („Entdecken")

- **URL-Leiste** oben (Eingabe + „Los"-Button), darunter die WebView
  (füllt den Screen).
- **FAB „Extrahieren"** (unten rechts) — löst den Szene-Re-Export aus
  (Strategie A) bzw. öffnet das Erkannt-Panel.
- **Erkannt-Panel** (Bottom Sheet, erscheint automatisch bei Funden):
  Liste aller erkannten Modelle mit Format-Badge (GLB/GLTF/OBJ/FBX/…),
  Quelle (Netzwerk/JS-Hook/Szene/DOM), Größe, Status.
  Pro Eintrag: **Speichern**-Button. Oben: „Alle speichern".
- **Fortschrittsanzeige** beim Speichern (Dateigröße, %).
- Pull-to-Refresh / Zurück-Button der WebView (Hardware-Back).

### Screen 2: Bibliothek

- **Raster-Grid** aller gespeicherten Modelle: Thumbnail (aus der
  3D-Vorschau gerendert), Name, Format, Größe, Datum.
- **Suche** (nach Name/Quelle) + **Filter** (Format, nur mit Animation,
  nur mit Texturen).
- **Sortierung** (Neueste, Name, Größe).
- Langdruck → Mehrfachauswahl → Löschen/Exportieren.
- Leere-Zustand mit Hinweis „Öffne den Browser und extrahiere dein
  erstes Modell".

### Screen 3: Modell-Detail

- **3D-Vorschau** (SceneView/Filament): Orbit-Gesten, Auto-Rotation,
  Animation abspielen/pausieren, Wireframe-Toggle.
- **Metadaten-Liste** (aus `GlbParser`):
  - Name, Format, Größe, Quelle (URL), Extrahiert am
  - Vertices, Triangles, Meshes, Nodes, Materialien, Texturen
  - Animationen (Anzahl, Namen), Skins
  - Extensions (Draco/meshopt/KTX2 erkannt?)
  - Generator/Copyright aus `asset`
- **Aktionen:** Teilen, Als GLB exportieren (MediaStore → Downloads),
  In anderer App öffnen, Löschen.

### Screen 4: Einstellungen

- Extraktions-Strategien ein/aus (Szene-Export, Netzwerk, JS-Hook, DOM).
- „Modelle optimieren" (Draco/meshopt entpacken, Texturen → PNG/JPEG).
- Speicherverwaltung (Gesamtgröße, „Alle löschen").
- Über ThreeD (Version, Open-Source-Lizenzen).

### Zustände & Feedback
- Toasts/Snackbars bei Erfolg („Modell gespeichert ✓").
- Fehler-Karten bei Problemen („Szene nicht gefunden — Netzwerk-Fund
  gespeichert").
- Skeleton-Loader beim Laden der Bibliothek.

---

## 9. Datenfluss & Pipeline

```
                    ┌─────────────────────────────┐
                    │   Online-3D-Viewer (Web)    │
                    │   Three.js / Babylon / …    │
                    └──────────────┬──────────────┘
                                   │ WebView lädt Seite
                                   ▼
┌──────────────────────────────────────────────────────────────────┐
│  ThreeD WebView                                                   │
│                                                                   │
│  1. shouldInterceptRequest ──► Modell-URL erkannt? ──► Queue      │
│  2. hooks.js injiziert ──────► fetch/XHR/blob abgefangen         │
│  3. DOM-Scan ────────────────► Modell-URLs gefunden               │
│  4. Szene-Export (auf Knopf) ─► GLTFExporter / GLBAsync            │
└──────┬──────────────┬──────────────┬──────────────┬───────────────┘
       │              │              │              │
       ▼              ▼              ▼              ▼
   JsBridge ◄── Base64-Bytes / URLs / Export-Ergebnisse
       │
       ▼
┌──────────────────┐     ┌──────────────────┐     ┌──────────────────┐
│ ModelFileStore   │────►│ GlbParser        │────►│ Room-DB          │
│ (filesDir/models)│     │ (Metadaten/Stats)│     │ (ExtractedModel) │
└────────┬─────────┘     └──────────────────┘     └────────┬─────────┘
         │                                                  │
         ▼                                                  ▼
   ┌──────────────┐    ┌──────────────┐    ┌──────────────────────┐
   │ Bibliothek   │    │ 3D-Vorschau  │    │ Export (MediaStore)  │
   │ (Compose)    │    │ (SceneView)  │    │ → Downloads/*.glb    │
   └──────────────┘    └──────────────┘    └──────────────────────┘
```

**Ablauf im Detail:**
1. Nutzer öffnet eine 3D-Viewer-Seite in der WebView.
2. Hooks + Interception laufen automatisch; erkannte Modelle erscheinen
   im Erkannt-Panel (mit Quelle + Qualität).
3. Nutzer tippt „Speichern" (oder „Extrahieren" für Szene-Re-Export).
4. Bytes → `ModelFileStore` (Datei), `GlbParser` extrahiert Metadaten,
   Room speichert den Datensatz.
5. Bibliothek zeigt das Modell mit Thumbnail; Detail-Screen rendert die
   3D-Vorschau und alle Metadaten.
6. Export kopiert die GLB über MediaStore in den Download-Ordner.

---

## 10. Limitationen, Risiken & Rechtliches

### Technische Limitationen
- **Verschlüsselte/DRM-geschützte Modelle** können nicht extrahiert werden
  (und dürfen es auch nicht — kein DRM-Bypass).
- **WebSocket-/WebRTC-Streaming** von Modellen wird nicht abgefangen
  (selten bei 3D-Viewern).
- **Service-Worker-Caches** umgehen `shouldInterceptRequest` teilweise —
  JS-Hooking fängt diese Fälle ab.
- **Sehr große Modelle** (100 MB+) brauchen Chunked-Base64-Übertragung
  und Speicher-Streaming.
- **Szene-Re-Export** verliert Custom-Shader und kann bei komplexen Szenen
  langsam sein; KTX2-Texturen werden dekodiert (größere Datei).
- **WebGL-Hooking** (Strategie E) liefert nur Geometrie ohne Materialien.

### Rechtliches & Ethik
- Nur Modelle extrahieren, an denen der Nutzer Nutzungsrechte hat
  (eigene Inhalte, CC0/CC-BY, freie Lizenzen, Testzwecke).
- Keine Umgehung von Paywalls, Logins oder DRM.
- Die App enthält **keine** Tracking-, Analytics- oder Werbe-SDKs —
  alle Daten bleiben lokal auf dem Gerät.
- In der App wird ein Hinweis auf die Verantwortung des Nutzers angezeigt.

### Sicherheit
- `setWebContentsDebuggingEnabled` nur im Debug-Build (OWASP MASVS).
- `@JavascriptInterface` nur für die eigene Bridge-Klasse, keine
  generischen Interfaces.
- WebView: `setJavaScriptEnabled(true)` ist nötig; `setAllowFileAccess`
  bleibt deaktiviert, `setAllowUniversalAccessFromFileURLs(false)`.


---

## 11. Roadmap

| Phase | Inhalt | Status |
|---|---|---|
| **1 — MVP** | WebView-Browser, Netzwerk-Interception, JS-Hooking, GLB-Speicherung, Bibliothek, Room-DB | ✅ Scaffold im Repo |
| **2 — Szene-Export** | Three.js `GLTFExporter` + Babylon `GLBAsync` Injektion, Erkannt-Panel | ✅ JS-Assets im Repo |
| **3 — Vorschau** | SceneView/Filament-Viewer mit Lade-/Fehlerzustand, Thumbnails, Metadaten | ✅ umgesetzt |
| **4 — Entpacken** | Three.js-Bundle + Draco/meshopt/KTX2-Decoder, Entpacken komprimierter GLBs, User-Agent-Bereinigung, Custom-Tabs-Login | ✅ umgesetzt (62 Unit-Tests) |
| **5 — Komfort** | Favoriten-Filter, Sortierung, Speicherverwaltung, Adressleiste mit Verlauf, Abmelden | ✅ umgesetzt |
| **6 — AR** | AR-Ansicht (ARCore) für extrahierte Modelle | Optional |

---

## 12. Quellen

- glTF 2.0 Specification (Khronos Group) — GLB-Layout, JSON-Schema, Accessors
- Khronos glTF Extensions Registry — `KHR_draco_mesh_compression`,
  `EXT_meshopt_compression`, `KHR_texture_basisu`, `KHR_materials_*`
- Three.js Docs — `GLTFExporter` (Optionen: `binary`, `trs`, `onlyVisible`,
  `maxTextureSize`, `animations`)
- Babylon.js Docs — glTF Exporter (`GLTF2Export.GLBAsync`, `IExportOptions`)
- Android Developers — `WebViewClient.shouldInterceptRequest`,
  WebView-Debugging (`setWebContentsDebTools`), MediaStore
- SceneView (GitHub) — Compose 3D/AR SDK auf Filament-Basis (Apache 2.0)
- Bestehende Grabber-Extensions als Referenz für Erkennungs-Heuristiken:
  „3D Model Extractor" (MIT), „3D Downloader", „chrome-3d-sniffer"
  (Netzwerk + `__THREE_DEVTOOLS__` + WebGL-Hooks)
- Draco / meshoptimizer / Basis Universal — Kompressions-Codecs
- Google Developers Blog (29.06.2021) — „Upcoming security changes to
  Google's OAuth 2.0 authorization endpoint in embedded webviews":
  Blockade eingebetteter WebViews ab 30.09.2021, Fehler
  `disallowed_useragent`
- Google Identity — „Supported browsers": Android-/iOS-WebViews sind für
  die Anmeldung nicht unterstützt; Empfehlung Chrome Custom Tabs
- RFC 8252 (OAuth 2.0 for Native Apps) — externe User-Agents sind
  verpflichtend, eingebettete Browser dürfen blockiert werden (§5, §8.12)
- Android Developers — `WebSettings.setUserAgentString`,
  `CookieManager.setAcceptThirdPartyCookies`, `WebViewDatabase`
- Chrome for Developers — Custom Tabs, Ephemeral Custom Tabs (`androidx.browser`)
- Three.js Docs — `GLTFLoader.setDRACOLoader/setKTX2Loader/setMeshoptDecoder`,
  `KTX2Loader.detectSupport`, Decoder-Dateien unter `examples/jsm/libs/`

---

## 13. Fehleranalyse: was beim Prüfen der App tatsächlich kaputt war

Nach dem ersten grünen CI-Lauf wurde die Anwendung systematisch auf
Laufzeitfehler geprüft — also auf Dinge, die ein Compiler nicht sieht.
Gefunden wurden 14 Fehler, davon mehrere mit Datenverlust.

### Datenverlust

| Fehler | Wirkung | Behebung |
|---|---|---|
| Dateiname nur aus `currentTimeMillis()` | „Alle speichern" schrieb mehrere Modelle in derselben Millisekunde → Dateien überschrieben sich gegenseitig | Zähler + freie Namenssuche |
| Kein Duplikat-Schutz beim Speichern | jedes erneute Speichern legte einen zweiten Eintrag an, der alten Datei blieb als Waise liegen | Wiederkennung über die URL, `pruneMissingFiles()` |
| Löschen ohne Rückfrage | ein Fehlgriff entfernte das Modell endgültig | Bestätigungsdialog |
| Export immer als `.glb` | ein OBJ hieß danach `.glb` und ließ sich in keinem Programm öffnen | Endung und MIME-Typ bleiben erhalten, Dateiname bereinigt |

### Fehlverhalten in der Oberfläche

| Fehler | Wirkung | Behebung |
|---|---|---|
| Adressleiste zeigte die Start-URL | man sah nie, auf welcher Seite man ist; Zurück war unmöglich | Leiste folgt der geladenen Seite, Zurück-Knopf, Schema-Ergänzung, Suchfallback |
| Fundliste blieb beim Seitenwechsel stehen | Modelle der Vorgängerseite wurden angeboten, obwohl sie dort nicht existieren | Zurücksetzen bei `onPageStarted` |
| Vorschau lud nie | `rememberModelInstance` liest nackte Pfade als APK-Asset → FileNotFoundException, schwarze Fläche | `file://`-URI, Lade-/Fehlerzustand, „Erneut versuchen" |
| „WebGL-Export erfolgreich" wurde als Fehler gemeldet | nach geglückter Rekonstruktion erschien „Keine exportierbare Szene gefunden" | `payload-sent` als Erfolg gewertet |
| Einstellungen nicht scrollbar | Inhalt unterhalb des Bildschirms war unerreichbar | scrollbar, Regler für Timeout/Größe |
| Entpacken konnte endlos warten | Oberfläche hing ohne Rückmeldung | 8-Sekunden-Zeitlimit mit Klartextmeldung |
| Keine Fehlerseite | bei fehlender Verbindung blieb eine weiße Fläche | `onReceivedError`/`onReceivedHttpError` melden den Grund |

### Wirkungslose oder falsche Logik

| Fehler | Wirkung | Behebung |
|---|---|---|
| Timeout und Größenlimit gespeichert, aber nie gelesen | Einstellungen ohne Funktion | beide Werte wirken jetzt beim Download |
| Format wurde geraten (immer `glb`) | OBJ/FBX aus dem Netzwerk-Hook wurde als GLB abgelegt | Magic Bytes entscheiden, dann Endung, dann MIME |
| WebView-Marker-Entfernung erzeugte kaputte Agents | `(Linux; Android 14; wv)` wurde zu `(Linux; Android 14; wv` | Regex ohne verschluckte Klammer, idempotent, mit Tests |
| Fremde URL-Schemata wurden verworfen | `mailto:`, `tel:`, `intent:` und Login-Rückkehr-URLs taten nichts | an Android weitergegeben |
| JS-Assets pro Seitenaufruf neu gelesen | 1,4 MB I/O bei jedem Laden | Zwischenspeicher pro Klasse |
| Beschädigte Datenbank | Bibliothek blieb leer oder die App starb | Hinweisbildschirm mit „Erneut versuchen"/„Zurücksetzen" |

### Was daraus für die Architektur folgt

1. **Dateinamen dürfen nie nur auf Zeitstempeln beruhen.**
2. **Ein Erfolgswert der JS-Brücke ist ein Vertrag** — beide Seiten müssen
   dieselben Zeichenketten kennen (`payload-sent`, `exporting`). Diese
   Verträge sind jetzt mit Tests festgeschrieben.
3. **Zustand gehört zur Seite, nicht zur Sitzung** (Fundliste).
4. **Jede asynchrone Aktion braucht ein Zeitlimit** (Entpacken, Download).
5. **Fehler müssen sichtbar sein** — stille `catch {}`-Blöcke sind der
   häufigste Grund für „die App tut nichts".


---

## 14. Zweite Prüfrunde: Fehler in der Extraktions-Engine

Die erste Runde hatte Oberfläche und Datenschicht geprüft. Diese Runde
widmete sich der eigentlichen Engine — und dort steckten die gravierendsten
Fehler, weil sie nur mit echten Webseiten auftreten.

### Anmeldung war grundsätzlich unmöglich

| Fehler | Wirkung | Behebung |
|---|---|---|
| HTML-Injektion auch bei POST | Der Request wurde nachgeladen, um die Seite zu verändern — dabei ging der **Formular-Body verloren**. Jede Anmeldung, jede Suche, jede Formularübermittlung scheiterte | Injektion ausschließlich bei GET |
| gzip-Antworten als Text ausgeliefert | `Accept-Encoding` der WebView geerbt → komprimierte Bytes als „HTML" → **weiße Seite** ohne erkennbare Ursache | `Accept-Encoding: identity`, nur `text/html`, Zeichensatz aus dem Content-Type |
| Weiterleitungen wurden abgefangen | Die WebView blieb auf der alten Adresse, die Adressleiste zeigte eine URL, die gar nicht geladen war | 3xx werden durchgereicht, die WebView folgt selbst |
| Fehlende Cookies beim Nachladen | Seiten, die für den Inhalt angemeldet sein müssen, lieferten die Login-Seite | `CookieManager.getCookie()` wird mitgeschickt |

Dazu kam ein stiller Folgefehler: Griff die Injektion nicht (POST,
Weiterleitung, Kompression), fehlten die Hook-Skripte **komplett** — die
Seite ließ sich nicht mehr extrahieren, ohne dass irgendwo stand, warum.
Jetzt werden sie in `onPageFinished` nachgereicht.

### Extraktion lieferte falsche oder veraltete Daten

| Fehler | Wirkung | Behebung |
|---|---|---|
| WebGL-Rekorder wurde nie zurückgesetzt | Ein zweiter Export auf derselben Seite lieferte **die Geometrie des ersten Modells**; nach wenigen Modellen war der Puffer voll und es kam gar nichts mehr | `resetRecording()` nach erfolgreichem Export |
| Position wurde geraten | „größter Puffer = Position" traf oft den Normalen- oder UV-Puffer | `vertexAttribPointer` wird mitgeschrieben: Index 0 mit `size 3, type FLOAT` ist Position |
| `onlyVisible: true` beim Export | Ausgeblendete Teile (LOD-Stufen, künftige Bauteile) fehlten im Ergebnis — Widerspruch zum Ziel „maximale Information" | `onlyVisible: false` |
| Renderer-Hook mit falschem `this` | `new OriginalRenderer(arguments[0])` verlor alle weiteren Optionen | `Reflect.construct` mit `new.target` |

### Absturzgefahr (ANR)

Die Chunk-Übertragung an Android lief in einer **synchronen Schleife**.
Jeder `appendSceneExportChunk`-Aufruf blockiert den Render-Thread; bei
einem Modell mit 20 MB sind das über 300 Aufrufe am Stück. Der Browser
meldet „Keine Rückmeldung", Android wertet es als hängende App. Jetzt läuft
die Übertragung über eine `setTimeout`-Kette — zwischen den Chunks kann der
Thread zeichnen.

Auf der Android-Seite fehlte das Gegenstück: Brach die Seite mitten im
Transfer ab, rief niemand mehr `finishSceneExport` — der Puffer (bis
512 MB) blieb für immer im Speicher. Verwaiste Aufträge werden jetzt nach
zehn Minuten entfernt, und es gibt eine Obergrenze gleichzeitiger Exporte.

### Sicherheit: Herkunftsprüfung der JS-Brücke

Die Brücke ist auf **jeder** fremden Seite erreichbar — das ist bei
`addJavascriptInterface` unvermeidbar, weil die Methoden im globalen
Kontext der Seite liegen. Bisher konnte damit jede eingebundene Anzeige
(auch in einem iframe) die Dekoder-Dateien der App abrufen: rund 770 KB
App-Inhalte pro Seite.

Jetzt gibt es ein Kontingent pro Seitenaufruf (8 Abrufe), das bei jedem
Seitenwechsel erneuert wird. Das reicht für das Entpacken mehrerer Modelle
auf derselben Seite, verhindert aber das Auslesen durch Fremdinhalte.

### Domain-Prüfung war umgehbar

`host.endsWith("google.com")` trifft auch auf `not-google.com` zu. Eine
fremde Seite mit diesem Namen hätte als Google-Login gegolten und wäre im
echten Browser geöffnet worden — der Nutzer hätte seine Zugangsdaten auf
einer Angreifer-Seite eingegeben. Die Prüfung vergleicht jetzt auf
Domain-Grenzen (`host == domain || host.endsWith(".$domain")`).

### Bedienung

- **Zurück-Taste** beendet nicht mehr die App, sondern geht im
  Browser-Verlauf zurück — bei mehrseitigen Logins wichtig.
- **Umbenennen und Teilen** in der Detailansicht. Server liefern Modelle
  oft unter `/api/asset/7f3a`; ohne Umbenennen heißt der Bibliothekseintrag
  „7f3a".

### Was daraus folgt

1. **Ein nachgeladener Request verliert seinen Body.** Bei `shouldInterceptRequest`
   darf man nur idempotente Methoden anfassen.
2. **`Accept-Encoding` wird von der WebView geerbt** — wer HTML nachlädt,
   muss es explizit abschalten.
3. **Synchroner Brückenaufruf in einer Schleife = ANR.** Alles über ~10
   Aufrufe gehört in eine Makrotask-Kette.
4. **Zustand, der pro Seite gilt, muss pro Seite zurückgesetzt werden** —
   das galt für die Fundliste und für den WebGL-Rekorder.
5. **Domain-Prüfungen brauchen die Punkt-Grenze.** `endsWith` ohne Punkt
   ist eine Sicherheitslücke, keine Abkürzung.



## 15. Dritte Prüfrunde: Sprache, Hilfe und Einführung

Diese Runde beantwortet drei Fragen, die vorher offen waren: Wie wird die
App mehrsprachig, ohne den Browser-Tab zu verlieren? Wo findet ein neuer
Nutzer Antworten, ohne zu raten? Und wie erklären wir die Einwilligung,
ohne sie zu verstecken?

### Warum nicht `values-de/`

Der naheliegende Weg — deutsche Texte in `res/values-de/strings.xml` — hat
einen harten Nachteil: Android hält die Sprache einer Activity beim Start
fest und **zerlegt die Activity, wenn die Sprache zur Laufzeit wechselt**
(`configChanges` löst das nur teilweise; Prozesswechsel und
Konfigurationsänderungen bleiben möglich). Genau das darf in dieser App
nicht passieren: Die WebView hält die geöffnete Seite **und** die
Anmeldungssitzung. Ein Neustart würde beides verlieren — die Umschaltung
wäre in der Praxis unbrauchbar.

Umgesetzt ist deshalb eine eigene Textschicht:

- `Strings` ist ein Kotlin-Interface mit rund 200 Feldern und
  Format-Funktionen; `StringsEn` und `StringsDe` implementieren es.
- `LocalStrings` ist ein `staticCompositionLocalOf`; `ProvideStrings`
  liefert es an den gesamten Baum. Ein Sprachwechsel ist damit ein
  Zustandswechsel in Compose — **nur betroffene Texte werden neu gezeichnet**,
  die WebView bleibt unberührt.
- Fehlt ein Text, schlägt der **Compiler** fehl, nicht der Bildschirm. Das
  ist der Grund für ein Interface statt einer `Map<String, String>`, wo ein
  Tippfehler erst auf dem Gerät als leerer Text auffallen würde.

Englisch ist die Hauptsprache. Deutsch wird nur dann vorgeschlagen, wenn
die Systemsprache Deutsch ist **und** noch keine Wahl gespeichert wurde.
Unbekannte gespeicherte Werte fallen auf Englisch zurück — nicht auf die
Systemsprache, weil das Verhalten sonst unvorhersehbar wäre.

### Veraltete Formatierung mitübersetzen

Details, die man beim Übersetzen leicht übersieht und die die App dann
„halb englisch" wirken lassen:

- **Zahlen:** `%,d` mit deutscher Locale erzeugt `1.234`, mit
  US-Locale `1,234`.
- **Größen:** `formatSize` bekommt jetzt eine Locale — `1,5 MB` gegen
  `1.5 MB`.
- **Pluralformen:** Format-Funktionen statt Satz-Fragmente
  (`"1 Modell gefunden"` / `"$n Modelle gefunden"`). Eine Sprache mit
  anderen Pluralregeln lässt sich später ergänzen, ohne Aufrufstellen
  anzufassen.

### Hilfe als eigener Tab

Die Hilfe ist kein Fließtext-Dialog, sondern ein durchsuchbarer Katalog mit
zehn Themen. Warum so:

- **Suche prüft Titel _und_ Text.** Wer „Draco" eingibt, findet den
  Abschnitt zu komprimierten Modellen, auch wenn das Wort nur im Text steht.
- **Bei aktiver Suche klappen alle Treffer auf.** Sonst sähe man
  Überschriften, die den Suchbegriff gar nicht enthalten.
- **`**fett**`-Auszeichnung mit Fehlertoleranz.** Ein vergessenes
  Sternchenpaar darf niemals Text verschlucken; der Test prüft genau das.

### Einführung: freiwillig, wiederholbar, nicht ersetzbar

Der Wizard hat acht Schritte (Willkommen, Rechtliches, Sprache, Browser,
Extrahieren, Komprimierte Modelle, Anmeldung, Abschluss). Drei
Eigenschaften sind bewusst so entschieden:

1. **Überspringbar** — ein Zwangsdialog beim Erststart ist der schnellste
   Weg, dass niemand ihn liest.
2. **Wiederholbar** — aus den Einstellungen und aus der Hilfe startbar.
3. **Kein Ersatz für die Einwilligung.** Der Verantwortungshinweis bleibt
   ein eigener Schritt; sein Häkchen wird beim Weitergehen gesetzt. Wer den
   Wizard überspringt, hat ihn damit **nicht** angenommen — der Hinweis
   erscheint weiterhin. Deshalb zwei getrennte Flags
   (`legal_notice_accepted`, `intro_done`).

### Was daraus für die Architektur folgt

1. **Übersetzbare Oberfläche braucht eine Textschicht, keine XML-Dateien**,
   wenn Zustand (hier: die WebView) einen Activity-Neustart verbietet.
2. **Formatierung gehört zur Sprache.** Zahlen, Größen und Plurale ohne
   Locale sind bei Mehrsprachigkeit falsch, auch wenn der Satz stimmt.
3. **Sicherheitsrelevante Zustimmung darf nicht durch „Skip" verschwinden.**
   Getrennte Flags sind kein Aufwand, sondern der Unterschied zwischen
   Einwilligung und Klick.


## 16. Vierte Prüfrunde: Datenmüll, Speicher und Sitzungsverlust

Diesmal ging es nicht um neue Funktionen, sondern um Fehler, die im
laufenden Betrieb Schaden anrichten — vier davon hätten Nutzer direkt
getroffen.

### „Alle speichern" füllte die Bibliothek mit JavaScript

Die Erkennung im Netzwerkverkehr (`shouldInterceptRequest`) prüfte nur die
Pfad-Heuristik: enthält `model`, `mesh`, `asset`, `3d` … Auf einer
`model-viewer`-Seite trifft das auf `…/model-viewer.js`, auf jede Textur
unter `/assets/` und auf jeden Analytics-Ping zu. Ein Klick auf „Alle
speichern" lud dann dutzende Dateien, die als „Modelle" in der
Bibliothek landeten.

Zwei Änderungen:

1. **[`NetworkModelFilter`]** meldet nur noch echte Kandidaten: bekannte
   Modell-Endung am *Dateinamen*, oder eine endungslose Adresse mit
   Modell-Hinweis. Code-, Bild-, Font- und Videotypen sind ausgeschlossen.
2. **[`ModelVerdict`]** entscheidet **nach den Bytes**, nicht nach der
   Endung. Eine „weiche 404" (HTML mit Status 200 auf einer `.glb`-URL)
   und jedes Skript werden verworfen — vorher blieben sie dauerhaft
   gespeichert.

### Die 512-MB-Grenze beim Szene-Export gab es nicht

Der Export sammelte Chunks in einem `ByteArrayOutputStream` und prüfte
danach `size() > 512 MB`. Diese Bedingung konnte nie zutreffen: Android
beendet den Prozess je nach Gerät bei 128–512 MB Heap. Für die Übergabe
an das Repository kam zusätzlich `toByteArray()` — der doppelte Speicher.

**[`SceneExportStore`]** schreibt jeden Chunk sofort in eine temporäre
Datei. Die Grenzen (512 MB je Export, 1 GB gesamt) greifen **vor** dem
Schreiben, und `ModelFileStore.adoptFile()` übernimmt die Datei per
`renameTo` statt sie zu kopieren.

Ein Test deckte dabei einen zweiten Fehler auf: Die Gesamtgrenze zählte
den neuen Chunk nicht mit und ließ sich um genau einen Chunk
überschreiten.

### Jeder Tab-Wechsel warf die Arbeit weg

WebView, `JsBridge` und `ExtractorWebViewClient` entstanden mit
`remember` **im** Browser-Screen. Ein Wechsel auf „Bibliothek" verließ die
Komposition — beim Zurückkehren lud eine neue WebView die Startseite. Die
geöffnete Seite, eine laufende Anmeldung und alle erkannten Modelle waren
weg. Das trifft genau den Ablauf, für den die App gedacht ist: erst
stöbern, dann in der Bibliothek nachsehen.

**[`BrowserSession`]** lebt jetzt im `AppContainer`. Der Screen hängt die
Ansicht beim Verlassen nur ab (`release`); zerstört wird sie erst in
`MainActivity.onDestroy`, wenn die Activity wirklich endet. Die JS-Brücke
wird genau einmal angehängt — ein zweiter `addJavascriptInterface`-Aufruf
hätte jede Meldung doppelt ausgelöst.

### „Überspringen" wurde zur Einwilligung

Seit der Wizard den Verantwortungstext zeigt, war der alte Dialog
entfallen. Wer im Wizard „Überspringen" wählte, bekam den Hinweis nie zu
sehen — der Knopf ersetzte faktisch die Zustimmung. Jetzt erscheint bei
fehlender Einwilligung eine eigene Seite mit einer Bestätigung. Sie ist
kein Dialog (der ließe sich mit „Zurück" schließen) und verschwindet erst
mit dem Klick. Ein Test hält die Trennung fest: `Skip` setzt
`intro_done`, aber nicht `legal_notice_accepted`.

### Kleinere, aber reale Punkte

- **Dekoder-Dateien für jede Seite.** `addJavascriptInterface` gilt für
  *jede* Seite im WebView. Vorher konnte jede fremde Seite (auch per
  iframe) die ~770 KB Dekoder auslesen, begrenzt nur durch ein Kontingent.
  **[`BridgeTrust`]** liefert sie nur noch während eines von der App
  gestarteten Entpack-Auftrags.
- **Entpacken großer Modelle.** Der Base64-Weg durch die JS-Brücke belegt
  das 1,33-Fache im Speicher. Über 96 MB wird nicht mehr entpackt; das
  Original bleibt nutzbar, und der Nutzer erfährt warum.
- **Adressleiste.** Die Entscheidung „Adresse oder Suche" lag als private
  Funktion im Screen. **[`AddressInput`]** ist jetzt ein getestetes
  Objekt — inklusive `localhost:3000`, IP mit Port und Suchbegriffen.
- **Vorwärts-Navigation.** Der Vorwärts-Pfeil lud die Adresse aus dem Feld
  erneut; der Verlauf war nicht erreichbar. Jetzt geht er vorwärts, „laden"
  hat einen eigenen Knopf.
- **Startseite und Suche** sind einstellbar (vorher fest verdrahtet),
  inklusive Normalisierung von Schema und Platzhalter.
- **Veralteter Code entfernt:** `LegalNoticeDialog` (der Wizard zeigt den
  Text), doppelte Metadatenzeilen im Detail-Screen.

### Was daraus für die Architektur folgt

1. **Heuristiken brauchen eine Gegenprobe an den Daten.** Eine Pfad-Regel
   allein ist keine Erkennung — die Bytes entscheiden.
2. **Speichergrenzen müssen vor dem Schreiben greifen.** Eine Prüfung nach
   dem Sammeln ist keine Grenze, sondern eine Behauptung.
3. **Zustand, der Arbeit repräsentiert, gehört nicht in die Komposition.**
   `remember` ist an die Ansicht gebunden, nicht an die Sitzung.
4. **Sicherheitsrelevante Zustimmung braucht einen eigenen Weg.** Ein
   „Skip"-Knopf in der Nähe einer Einwilligung ist ein umgangener Dialog.

---

## 17. Fünfte Prüfrunde: Suche, Mehrfachauswahl und Bedienhilfe

### 17.1 Die Suche war verkehrt herum

Der Suchfilter der Bibliothek prüfte den eingegebenen Begriff gegen eine
feste Liste von Statuswörtern:

```kotlin
// vorher — falsche Richtung
"komprimiert".contains(query.lowercase())
```

Das fragt, ob der **Suchbegriff** im Wort „komprimiert" steckt. Zwei Folgen:

- Wer „komprimiert" eintippte, bekam **nichts**, weil das Wort nicht in sich
  selbst enthalten ist (nur als Teilmenge der eigenen Länge).
- Wer „iert" oder auch nur „ert" eintippte, bekam **alle** komprimierten
  Modelle — und zwar unabhängig davon, ob der Rest der Suche passte.

Die Prüfung gehört ans Modell, nicht an den Suchbegriff. In `LibraryQuery`
entscheidet jetzt der Zustand des Modells, ob ein Stichwort passt:

```kotlin
private fun matchesStatus(model: ExtractedModelEntity, q: String): Boolean {
    val compressed = model.compression != "none"
    // „unkomprimiert" enthält „komprimiert" — die Verneinung zuerst prüfen,
    // sonst matcht jede Suche nach dem Zustand doppelt.
    if (q.contains("unkomprimiert") || q.contains("uncompressed")) return !compressed
    if (q.contains("komprimiert") || q.contains("compressed")) return compressed
    return false
}
```

Gesucht wird über Name, Quell-URL, Seiten-URL, Format, Herkunft
(`extractionSource`), Generator und Kompressionsart — alles Felder, die im
Detailbildschirm sichtbar sind. Wer sie dort liest, will sie auch finden.

Der Fall „unkomprimiert enthält komprimiert" ist keine Spitzfindigkeit: ohne
die Reihenfolge hätte die Suche nach dem entpackten Zustand auch alle
komprimierten Modelle geliefert, weil das längere Wort das kürzere enthält.

### 17.2 Mehrfachauswahl statt Einzellöschen

Modelle lassen sich jetzt in mehreren Schritten markieren (langes Drücken
startet die Auswahl, Antippen wählt um) und in einem Zug löschen. Zwei
Entscheidungen dahinter:

**Der Zustand liegt außerhalb der Komposition.** `SelectionModel` ist eine
reine Klasse ohne Compose-Abhängigkeit, `SelectionState` nur die Hülle. Grund:
Unit-Tests der App haben keine Compose-Runtime — Logik, die in
`remember`/`mutableStateOf` steckt, ist dort nicht prüfbar.

**Verwaiste Markierungen werden aufgeräumt.** Löscht man Modelle oder engt
den Filter ein, kann eine markierte ID verschwinden. `retain(visible)` räumt
solche IDs bei jeder Änderung der Modellliste ab — sonst zählt die Kopfzeile
Modelle mit, die gar nicht mehr auf dem Bildschirm sind, und der Löschdialog
verspräche mehr, als er löscht. Ist keine ID mehr markiert, endet der
Auswahlmodus von selbst.

Ein Test hat dabei einen echten Fehler gefunden: `toggleAll` mit leerer Liste
setzte die Auswahl auf die leere Menge — also „alles abwählen", wenn man
„alle auswählen" tippt. Praktisch passiert das, wenn man Modelle markiert,
die Suche so weit einengt, dass nichts mehr übrig ist, und dann
„Alle auswählen" antippt. Jetzt tut die Funktion bei leerer Liste nichts.

Der Favoriten-Stern wird im Auswahlmodus ausgeblendet: zwei überlappende
Tippziele auf derselben Karte sind mit dem Finger schon schwer zu treffen und
mit einem Screenreader gar nicht trennbar.

### 17.3 Bedienhilfe: eine Karte, eine Ansage

Screenreader lesen eine Compose-Oberfläche Element für Element vor. Eine
Modellkarte bestand aus Vorschaubild, Name, Format, Größe und Favoriten-Stern
— also fünf Ansagen pro Karte, zwischen denen der Zusammenhang verloren geht.
Schlimmer: der **Auswahlzustand war unhörbar**, weil er nur über die
Hintergrundfarbe der Karte gezeigt wurde.

`ModelAnnouncement.describe()` baut daraus eine Ansage in sinnvoller
Reihenfolge: Name, Format, Größe, Kompression, entpackt, Favorit, Auswahl —
komma-getrennt, was Screenreader als natürliche Pause sprechen. Die Karte
trägt sie als `contentDescription`; die Gesten selbst sind beschriftet
(`onClickLabel`/`onLongClickLabel`), damit „doppeltippen zum Öffnen" bzw.
„Auswahl starten" angesagt wird und nicht nur „doppeltippen".

Wichtig für die Praxis: `contentDescription = null` ist an den übrigen Icons
**richtig**. Ein Symbol neben einem Text, das dasselbe sagt, doppelt
vorzulesen, macht die Bedienung langsamer, nicht barrierefreier. Eine
Beschreibung brauchen nur Elemente, deren Bedeutung ausschließlich im Symbol
steckt — also IconButtons ohne Text und Zustände, die nur über Farbe laufen.

### Was daraus für die Architektur folgt

1. **Suchlogik prüft das Datenobjekt, nicht die Eingabe.** Ein Vergleich
   `konstante.contains(eingabe)` ist fast immer ein Vorzeichenfehler.
2. **Zustand, den man testen will, darf nicht in der Komposition leben.**
   Reine Klassen mit einer dünnen Compose-Hülle sind der billigere Weg.
3. **Auswahlzustand ist Inhalt, nicht Dekoration.** Was nur die Farbe zeigt,
   existiert für einen Teil der Nutzer nicht.
4. **Barrierefreiheit heißt nicht „überall eine Beschreibung".** Es heißt:
   an jeder Stelle, an der Information sonst verloren geht.

---

## 18. Sechste Prüfrunde: Export, Öffnen und Dateizugriffe

### 18.1 Die Endung entschied ein Punkt

Der Exportnamen-Code fragte `name.contains('.')`. Das klingt nach „hat schon
eine Endung", ist aber nur „enthält irgendwo einen Punkt":

| Modellname | `contains('.')` | angehängte Endung | Ergebnis |
|---|---|---|---|
| `Sportwagen` | nein | ja | `Sportwagen.glb` ✓ |
| `Modell 2.0` | **ja** | nein | `Modell 2.0` ✗ |
| `BMW M3 v1.5` | **ja** | nein | `BMW M3 v1.5` ✗ |
| `szene.v2` | **ja** | nein | `szene.v2` ✗ |

Versionsnummern in Modellnamen sind keine Seltenheit. Die Datei landete dann
ohne Endung im Download-Ordner — und die Endung ist dort die einzige Auskunft
über das Format. Android zeigt kein Modell-Symbol, die eigene „Öffnen"-Funktion
erkennt nichts, und fremde Programme erst recht nicht.

Richtig ist die Frage: Steht eine **bekannte** Modell-Endung am Ende? Dafür
gibt es jetzt `ExportFileName.build()`, das dieselbe Endungsliste wie die
Formaterkennung benutzt.

Zweiter Fehler in derselben Funktion: Der Name wurde hart auf 80 Zeichen
gekürzt. Ein 90 Zeichen langer Name mit `.glb` verlor dabei genau die Endung,
die man gerade retten wollte. Jetzt wird der Rumpf gekürzt, die Endung bleibt.
Und führende Punkte fliegen raus — unter Android sind das versteckte Dateien,
und ein Export, den niemand im Download-Ordner sieht, ist kein Export.

### 18.2 Erfolg gemeldet, nichts geschrieben

`exportViaMediaStore` sah so aus:

```kotlin
val uri = resolver.insert(...) ?: return null
resolver.openOutputStream(uri)?.use { out -> ... }   // nullptr? kein Fehler.
resolver.update(uri, values, null, null)             // Ergebnis? egal.
return uri                                           // → "gespeichert ✓"
```

Zwei stille Fehlerquellen:

1. `openOutputStream` kann `null` liefern. Der `?.use`-Aufruf läuft dann
   einfach nicht durch — ohne Ausnahme. Die Datei bleibt leer, der
   MediaStore-Eintrag steht auf `IS_PENDING = 1` (also für andere Apps
   unsichtbar) und der belegte Platz ist trotzdem weg.
2. Scheitert das Freigeben per `update`, ist die Datei geschrieben, aber
   unsichtbar. Die App meldete trotzdem Erfolg.

Jetzt wird geprüft, ob wirklich geschrieben und freigegeben wurde. Wenn
nicht: Eintrag löschen, `null` zurückgeben, Fehler zeigen. Der Legacy-Pfad
für API 26–28 hat kein `IS_PENDING` und prüft deshalb nach dem Kopieren die
Länge; unvollständige Reste werden gelöscht.

Dazu passend die Fehlermeldung: „Export fehlgeschlagen — prüf den freien
Speicherplatz" war eine Vermutung, die den Nutzer allein ließ. Jetzt steht
dabei, was zu tun ist.

### 18.3 Dateizugriffe auf dem Main-Thread

`repository.delete()` lief ohne `withContext(Dispatchers.IO)`: Datei löschen,
Vorschaubild löschen, Datenbankeintrag löschen — alles auf dem Main-Thread.
Seit der Mehrfachauswahl löscht die Bibliothek mehrere Modelle nacheinander in
einer Schleife. Bei 30 Modellen ist das eine echte ANR-Gefahr, und zwar genau
dann, wenn der Nutzer am meisten löscht. `rename()` und `setFavorite()` hatten
dasselbe Muster und sind mitkorrigiert.

### 18.4 Jede Datei als GLB angeboten

`openIntent()` deklarierte fest `model/gltf-binary`. Android wählt die
Ziel-App beim `ACTION_VIEW` über den MIME-Typ. Ein OBJ oder FBX wurde damit
der falschen App angeboten — oder keiner, obwohl ein passender Betrachter
installiert war. Der Typ kommt jetzt aus dem gespeicherten Format.

Dabei fiel auf, dass die Typ-Tabelle selbst Lücken hatte: `dae`, `3mf`, `mtl`
und `bin` fielen auf `application/octet-stream`, obwohl es für COLLADA und 3MF
echte Typen gibt. Die Zuordnung liegt jetzt in `ModelMime` — ohne `Context`,
also testbar — und ein Test prüft, dass **jede** Endung, die die
Formaterkennung kennt, auch einen Typ hat. Sonst driften beide Listen still
auseinander, und das Format wird erkannt, aber nicht geöffnet.

### Was daraus für die Architektur folgt

1. **`contains('.')` beantwortet nicht die Frage „hat eine Endung".**
   Endungen prüft man gegen die Liste der bekannten Endungen.
2. **Ein `?.`-Aufruf auf einem nullable Rückgabewert ist keine
   Fehlerbehandlung.** Er überspringt still — und das sah hier aus wie Erfolg.
3. **Erfolg melden heißt prüfen, nicht annehmen.** Jeder Pfad, der `true`
   zurückgibt, braucht eine Gegenprobe an den Daten.
4. **Dateisystem und Datenbank gehören nicht auf den Main-Thread**, auch
   wenn der einzelne Aufruf schnell aussieht. In der Schleife summiert es sich.
5. **Zwei Listen, die zusammengehören, brauchen einen Test, der sie
   vergleicht.** Erkennung und MIME-Zuordnung waren schon einmal auseinander.

---

## 19. Siebte Prüfrunde: Speicher bei großen Dateien

### 19.1 Der Parser las die ganze Datei für ein paar Kilobyte

`GlbParser.parse(file)` stand als

```kotlin
fun parse(file: File): Stats = try {
    parse(file.readBytes())       // alles einlesen
} catch …
```

Der Parser braucht aber nur den Header (12 Byte), den Chunk-Kopf (8 Byte) und
den JSON-Chunk. Bei einer GLB mit 4 MB Texturen sind das 67 KB von 4 MB — bei
einer 96-MB-Szene (der Obergrenze des Downloads) sind es 96 MB Heap für
vielleicht 200 KB JSON.

Das fällt genau an der unangenehmsten Stelle auf: nach einem erfolgreichen
Download, wenn der Nutzer denkt, es hat geklappt. Die App stirbt dann an einem
`OutOfMemoryError`, und auf Geräten mit knappem Speicher oder bei mehreren
geöffneten Bibliotheksansichten ist das nicht theoretisch.

Jetzt liest `RandomAccessFile` gezielt:

```kotlin
val chunkHeader = ByteArray(8)
raf.readFully(chunkHeader)
val jsonChunkLength = …getInt(0)
if (jsonChunkLength > file.length() - 20) return Stats()   // abgebrochen
val jsonBytes = ByteArray(jsonChunkLength)
raf.readFully(jsonBytes)
```

Die Prüfung gegen das Dateiende ist dabei nicht Beiwerk: Ein abgebrochener
Download hat einen JSON-Chunk-Kopf, der auf Daten zeigt, die nie geschrieben
wurden. Ohne die Prüfung läse der Parser Nullen und würde daraus Metadaten
erfinden — eine Bibliothek mit falschen Zahlen ist schlimmer als eine leere.

Dieselbe Verschwendung stand in `BrowserScreen`: Für die Kompressionsanalyse
wurde die Datei komplett gelesen, obwohl der Parser die Bytes gar nicht
brauchte.

### 19.2 HTML ohne Obergrenze

Der Injektionspfad holte die Seite selbst:

```kotlin
val bytes = stream.use { it.readBytes() }
val text = bytes.toString(charset)       // Bytes → String
val injected = injectHooks(text, …)      // String → String
ByteArrayInputStream(injected.toByteArray())  // String → Bytes
```

Drei Kopien derselben Daten, keine Grenze. Eine Seite mit eingebetteten
Daten-URIs (Base64-Bilder, Webfonts) kommt schnell auf hunderte Megabyte —
solche Seiten gibt es, und der Injektionspfad greift auf **jeder**
Hauptseite.

Jetzt 8 MB Obergrenze, geprüft an zwei Stellen:

1. **`Content-Length`**, wenn der Server eine Länge nennt — dann wird gar nicht
   erst gelesen.
2. **Während des Lesens**, weil `chunked`-Antworten keine Länge haben.

Ist die Grenze überschritten, gibt es keinen Hook und die WebView lädt die
Seite selbst. Das ist der richtige Kompromiss: Strategien, die Injektion
brauchen, greifen auf dieser Seite nicht — aber die App stürzt nicht ab, und
der Nutzer kann die Seite weiter benutzen.

### Was daraus für die Architektur folgt

1. **Ein Parser braucht selten die ganze Datei.** Wer `readBytes()` schreibt,
   sollte begründen können, warum es nicht anders geht.
2. **Grenzen gehören an die Stelle des Lesens, nicht danach.** Eine Prüfung
   nach dem Einlesen ist keine Grenze.
3. **Unbekannte Länge ist kein Freibrief.** `Content-Length` fehlt bei
   `chunked`, also muss die Leseschleife selbst zählen.
4. **Abgebrochene Dateien brauchen eine Plausibilitätsprüfung.** Sonst
   entstehen aus Nullen erfundene Messwerte.
5. **Der Speicherfehler kommt nach dem Erfolg.** Deshalb ist er so teuer:
   Der Nutzer hat schon bezahlt (Wartezeit, Datenvolumen) und verliert alles.

---

## 20. Achte Prüfrunde: Stille Wartezeit

### 20.1 Drei Minuten ohne Rückmeldung

Das Entpacken eines komprimierten Modells läuft im WebView und darf bis zu
drei Minuten dauern — `DECODE_TIMEOUT_MS` steht aus gutem Grund so hoch,
weil Draco und KTX2 auf einem Gerät lange brauchen. Die Rückmeldung bestand
aus einer Snackbar:

```kotlin
onMessage = { msg -> snackbar.showSnackbar(msg) }
```

Eine Snackbar verschwindet nach `SnackbarDuration.Short`, also rund vier
Sekunden. Der Ablauf war damit:

| Zeit | Was der Nutzer sieht |
|---|---|
| 0 s | „Modell wird entpackt …" |
| 4 s | nichts |
| 4 s – 180 s | nichts |

In dieser Stille tippt man erneut auf Speichern, verlässt die Seite oder
schließt die App. Der Vorgang läuft dann entweder doppelt oder gar nicht
mehr — und der Nutzer hat in beiden Fällen Grund zu glauben, es habe nicht
funktioniert.

Zwei Fehler stecken darin, und sie sind verschieden:

1. **Die Rückmeldung hat die falsche Lebensdauer.** Eine Snackbar ist für
   Ereignisse gedacht („gespeichert"), nicht für Zustände („läuft").
2. **Nach einer Weile fehlt die Einordnung.** Auch eine Fortschrittsanzeige,
   die sich nicht ändert, sagt nach zwei Minuten nichts mehr. Der Unterschied
   zwischen „arbeitet" und „hängt" ist von außen nicht sichtbar.

### 20.2 Was jetzt passiert

Ein `BusyStatus` hält den Zustand, ein `BusyBanner` zeigt ihn an — oberhalb
der Snackbar, damit beides gleichzeitig funktioniert (das Banner für den
Zustand, die Snackbar für das Ereignis danach):

- Sekundenzähler neben dem Text, damit sichtbar bleibt, dass etwas läuft.
- Ab 20 Sekunden ein zweiter Satz: „Das dauert länger als üblich — bitte
  warten". Das ist die Information, die fehlt, wenn eine Anzeige minutenlang
  unverändert steht.
- Der Status endet im `finally`, also auch wenn der Vorgang mit einer
  Ausnahme abbricht. Ein hängendes „wird gespeichert" wäre schlimmer als
  keine Anzeige.

Die Schwellen und die Abbrechbarkeit liegen in `BusyStatus` — ohne
Compose-Abhängigkeit und damit testbar. Die Regel dahinter: **Abbrechen
lohnt sich nur, wo Warten lange dauert.** Beim Entpacken und beim
Szene-Export (bis zu drei Minuten, Ergebnis vielleicht unerwünscht) ja; beim
normalen Speichern (Sekunden) nein — ein Abbruch dort hinterlässt nur eine
halbe Datei.

### Was daraus für die Architektur folgt

1. **Snackbar ist für Ereignisse, nicht für Zustände.** Was länger als ein
   paar Sekunden dauert, braucht eine Anzeige, die bleibt.
2. **Ein Fortschritt ohne Zeitgefühl beruhigt nicht.** Ein Zähler oder eine
   Einordnung ab X Sekunden ist der Unterschied zwischen „läuft" und „hängt".
3. **Status muss im `finally` enden.** Ein vergessener Status blockiert die
   Oberfläche dauerhaft — schlimmer als gar keine Anzeige.
4. **Abbrechen gehört zum langen Vorgang.** Wer drei Minuten wartet, soll
   aufhören dürfen.

---

## 21. Neunte Prüfrunde: Meldungen, die niemand sieht

### 21.1 Der zweite gleiche Fehler war unsichtbar

Fehler und Hinweise liegen in der Brücke als Liste vor, gekürzt auf die
letzten fünf. Die Oberfläche zeigte sie so:

```kotlin
errors.lastOrNull()?.let { error ->
    LaunchedEffect(error) { snackbar.showSnackbar(error) }
}
```

Der Schlüssel des Effekts ist der **Text**. Bei zwei gleichen Meldungen
nacheinander — der Normalfall, wenn zwei Modelle aus demselben Grund scheitern
— bleibt der Text gleich, also läuft der Effekt nicht, und die zweite Meldung
erscheint nie. Für den Nutzer sieht das so aus:

| Vorgang | Meldung an den Nutzer |
|---|---|
| Modell 1 scheitert | „Entpacken fehlgeschlagen" |
| Modell 2 scheitert, gleicher Grund | **nichts** |
| Modell 3 scheitert, gleicher Grund | **nichts** |

Das ist eine stille Falschaussage über die Menge: Man sieht einen Fehler und
glaubt, es sei einer. Wer danach zehn Modelle speichert und neun scheitern
lautlos, hält die App für zuverlässiger als sie ist.

Ein Zustand, der nur „welcher Text steht da" abbildet, kann zwei Ereignisse
mit gleichem Inhalt nicht unterscheiden. Deshalb gibt es jetzt einen Zähler:
`messageCount` und `errorCount` steigen bei jeder Meldung, und der Effekt
hängt am Zähler, nicht am Text.

Wichtig dabei: **Der Zähler muss außerhalb der gekürzten Liste liegen.** Die
Liste behält nur fünf Einträge; nach dem sechsten gleichen Fehler wäre nicht
mehr unterscheidbar, ob die Änderung neu ist. Der Zähler kennt nur die
Richtung: eins mehr heißt „es ist etwas passiert".

### 21.2 Eine Liste, die niemand liest

`JsBridge` führte `decodeResults` — eine Liste von Entpack-Ergebnissen, die
bei jedem Versuch wuchs und von keiner Stelle in der App gelesen wurde. Zwei
Probleme auf einmal:

- **Speicher:** Die Liste hatte keine Obergrenze. Wiederholte Fehlversuche
  (ein kaputtes Modell, immer wieder angetippt) sammelten Einträge ohne Ende.
- **Doppelte Meldung:** Ein Fehlschlag landete sowohl in dieser Liste als auch
  über `pushError` in der Fehlerliste. Sichtbar war er einmal, gespeichert
  zweimal.

Was zählt, ist die Meldung an den Nutzer und der Wartende (`awaitDecodeResult`).
Die Liste ist entfallen.

### Was daraus für die Architektur folgt

1. **Ein `LaunchedEffect` auf einem String unterscheidet keine zwei Ereignisse
   mit gleichem Inhalt.** Für Ereignisse gehört ein Zähler oder ein Objekt
   mit eigener Identität her.
2. **Das Kürzen einer Liste löscht die Information „etwas Neues".** Der
   Zähler muss getrennt geführt werden, sonst ist sie nach dem Kürzen weg.
3. **Zustand, den niemand liest, ist kein Zustand — er ist ein Leck.**
   Entweder anzeigen oder weglassen.
4. **Eine Meldung, die zwei Wege geht, kommt zweimal an.** Bei Fehlern muss
   es genau einen Weg zum Nutzer geben.

---

## 22. Zehnte Prüfrunde: Adressen, die falsch zusammengesetzt wurden

### 22.1 „Hat ein Schema" ist nicht „beginnt mit http"

```kotlin
val withScheme = if (trimmed.startsWith("http")) trimmed else "https://$trimmed"
```

Die Absicht war: „Wenn kein Schema dran ist, ergänze https." Die Umsetzung
prüft nur `http`. Eine Adresse wie

```
file:///sdcard/suche?q={q}
```

beginnt nicht mit `http`, also wurde daraus

```
https://file:///sdcard/suche?q={q}
```

— eine Adresse, die kein Browser laden kann. Wer seine Suchmaschine über eine
lokale Datei oder eine eigene App-Adresse einrichtet, bekommt eine
Fehlkonfiguration, die nicht nach Fehlkonfiguration aussieht: Der Eintrag ist
gespeichert, die Suche geht nicht, und die Einstellung zeigt etwas Langes und
Plausibles an.

Ein Schema erkennt man an der Form `name://`, nicht an einem festen Präfix.
Die Prüfung ist jetzt:

```kotlin
val hasScheme = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*://""").containsMatchIn(trimmed)
```

### 22.2 Der doppelte Suchparameter

Die zweite Regel war „ohne `{q}` einen Parameter anhängen":

```kotlin
normalized + (if (normalized.contains('?')) "&q=" else "?q=") + "{q}"
```

Geprüft wurde also nur, ob überhaupt eine Query da ist — nicht, ob schon ein
`q` darin steht. Aus

```
https://search.example/?q=
```

wurde damit

```
https://search.example/?q=&q={q}
```

Was passiert, hängt von der Suchseite ab: Manche nehmen den ersten Wert
(leer, also eine leere Suche), manche den letzten. In beiden Fällen ist die
Adresse nicht das, was der Nutzer eingetippt hat — und der Fehler ist unsichtbar,
weil die Adresse ja „irgendwie" nach Suche aussieht.

Jetzt wird die Query zerlegt: Existiert bereits ein `q`- oder `query`-Parameter,
wird nur der Platzhalter ergänzt; sonst kommt `&q={q}` dazu.

### 22.3 Was beide Fehler gemeinsam haben

Beide sind Adress-Baufehler, und beide sind **still**: Es gibt keine Ausnahme,
keine Fehlermeldung, keine leere Ansicht. Die Einstellung sieht gespeichert
aus. Nur das Ergebnis stimmt nicht.

Genau deshalb sind Tests hier so wertvoll — nicht weil die Logik kompliziert
wäre, sondern weil man den Fehler ohne Test nie bemerkt. Der Test
`result has no doubled scheme` prüft die Eigenschaft direkt: In einer
normalisierten Adresse steht genau ein Schema.

### Was daraus für die Architektur folgt

1. **„Beginnt mit X" beantwortet selten „ist ein X".** Schemata, Endungen und
   Protokolle prüft man an ihrer Form.
2. **Eine Query ist kein Textrest.** Wer sie mit `contains('?')` behandelt,
   übersieht vorhandene Parameter.
3. **Stille Fehlkonfiguration ist die teuerste Sorte.** Ein Absturz wird
   gemeldet; eine falsche Adresse nicht.
4. **Eigenschaften testen statt Beispiele.** „Genau ein Schema" deckt jede
   Eingabeform ab, die man sonst einzeln aufzählen müsste.

---

## 23. Elfte Prüfrunde: Exporte, die sich gegenseitig löschten

### 23.1 Ein Schlüssel, der nichts unterscheidet

Die Bibliothek erkennt Dubletten an der Quell-URL:

```kotlin
val existing = dao.getByUrl(sourceUrl)
if (existing != null && !replaceExisting) {
    fileStore.delete(file.absolutePath)   // neue Datei verwerfen
    return existing
}
```

Das ist für Netzwerk-Downloads richtig — dieselbe Datei zweimal zu speichern
hilft niemandem. Für Modelle, die die App **selbst erzeugt**, war der Schlüssel
aber nicht eindeutig:

| Quelle | Quell-URL vorher | eindeutig? |
|---|---|---|
| Szene-Export | `scene-export://three` | **nein** — für jede Seite gleich |
| WebGL-Puffer | `webgl-buffer://<seite>` | **nein** — pro Seite einmal |
| Entpackt | `decoded://<dekoder>` | **nein** — für alle Seiten gleich |

Der Engine-Name (`three`, `babylon`) ist eine Konstante, keine Identität.
Folge, in einem Ablauf, den jeder Nutzer so erlebt:

1. Seite A öffnen, Szene exportieren → gespeichert.
2. Seite B öffnen, Szene exportieren → **„schon in der Bibliothek"**, und die
   Datei von Seite B wird gelöscht.

Dasselbe bei mehreren WebGL-Exporten derselben Seite und bei zwei entpackten
Modellen mit demselben Dekoder. Der Nutzer sieht eine Meldung, die wie eine
Höflichkeit klingt, und bekommt stillschweigend nichts.

Schlimmer als der sichtbare Fall ist der unsichtbare: Beim Szene-Export über
die Brücke gibt es keine Meldung. Das Modell verschwindet, ohne dass jemand
etwas sagt.

### 23.2 Was eine Quell-URL leisten muss

Eine Quell-URL ist gleichzeitig Anzeige und Identität. Beides muss stimmen:

- **Identität:** Sie muss jeden Vorgang unterscheiden. Also gehört die Seite
  und eine laufende Nummer hinein.
- **Anzeige:** Sie steht im Detailbildschirm. `#7ff3a91c` wäre eindeutig,
  aber unlesbar.

`SourceUrl.build()` macht daraus `schema://<engine>#<seite>#<nummer>`:

```
scene-export://three#https://sketchfab.com/models/abc#3
```

Lesbar bleibt, was zählt (Engine und Seite), und die Nummer macht den
Unterschied. Rauten in der Seiten-URL werden ersetzt, damit die Struktur nicht
zerfällt — eine URL mit `#anker` hätte sonst plötzlich vier Segmente.

### Was daraus für die Architektur folgt

1. **Ein Dublettenschlüssel muss die Identität abbilden, nicht die Art.**
   „Woher" (Engine) ist keine Identität, „welcher Vorgang" ist eine.
2. **Konstanten als Schlüssel sind ein Datenverlust mit Ansage.** Wenn zwei
   verschiedene Dinge denselben Schlüssel bekommen, gewinnt das erste.
3. **Deduplizierung braucht ein Gegenstück: eine eindeutige Quelle.** Wer
   Dubletten erkennt, muss vorher sicherstellen, dass echte Vorgänge
   unterscheidbar sind.
4. **Eine Meldung „schon vorhanden" ist eine Behauptung.** Sie muss stimmen,
   sonst ist sie eine stille Ablehnung.

---

## 24. Animationen und Rigging

Vollständige Durchsicht entlang der Kette (Erkennung → Speicherung → Anzeige →
Export → Vorschau). Die Einzelheiten stehen in
[`docs/Animation-Rigging-Recherche.md`](Animation-Rigging-Recherche.md).

### 24.1 Der Datenverlust: Strategie A warf alle Animationen weg

`THREE.GLTFExporter` schreibt `animations` **nur**, wenn sie als Option
übergeben werden — er sammelt sie nicht aus der Szene. `three_export.js`
übergab sie nicht:

```js
// vorher
exporter.parse(scene, onDone, onError, { binary: true, onlyVisible: false, trs: false });
```

Ergebnis: Jedes geriggte Modell ging als **eingefrorene Pose** durch den
Export — auf dem Pfad, der als „höchste Fidelity" beworben wird. Die App
zeigte vorher „3 Animationen" an. Der Widerspruch wäre erst in Blender
aufgefallen.

Dass es richtig geht, zeigt das mitgelieferte Vendor-Bundle an anderer Stelle:

```js
exporter.parse(data.scene, ok, err, {
  animations: data.animations.length > 0 ? data.animations : undefined
});
```

Jetzt sammelt `collectAnimations()` Clips dort, wo echte Seiten sie halten —
`obj.animations`, `AnimationMixer._actions[i]._clip`, globale Sammlungen,
`scene.animations` — und übergibt sie.

### 24.2 Ein Zähler ist keine Aussage

Die Detailansicht zeigte drei Zeilen: „Animationen 3", „Skins ja",
„Morph Targets ja". Die täuschendste Kombination ist **„0 Animationen /
Skins ja"**: Sie liest sich wie „geriggt", bedeutet aber eine starre Pose.

Erst die Kombination sagt, was man erwarten kann:

| Animationen | Skin | Morph | Bedeutung |
|---|---|---|---|
| >0 | ja | – | lauffähiges Rigging |
| 0 | ja | – | **eingefrorene Pose** |
| >0 | nein | ja | Morph-Animation |
| 0 | nein | ja | Blendshapes, von Hand regelbar |
| >0 | nein | nein | Objekt-/Kamera-Animation |

Und selbst „Animationen 3" ist keine Zusage: Nach glTF 2.0 sind Animationen
ohne Kanäle, Kanäle mit totem Zielknoten und animierte Knoten mit fester
`matrix` formal vorhanden und praktisch wirkungslos. Die Spezifikation sagt
dazu ausdrücklich: „When a node is targeted for animation, only TRS
properties may be present."

Deshalb wertet `AnimationInfo` die Daten aus (Kanäle, Pfade, Dauer, Gelenke,
Morph-Targets, Auffälligkeiten) und `AnimationStatus` leitet daraus den
Zustand ab. Die Anzeige nennt jetzt die Aussage, nicht die Rohzahlen.

### 24.3 Verluste bemerken statt hoffen

Nach dem Szene-Export zählt die App im erzeugten GLB nach, was die Seite
vorher hatte. Das JS meldet die Erwartung (`setExportExpectation`), Kotlin
prüft das Ergebnis (`ExportFidelity`). Fehlt etwas, das da war, gibt es eine
Meldung:

> „Animationen fehlen im Export (Rigging ist erhalten) — Datei wurde
> gespeichert, aber ohne Animation"

Die Prüfung ist bewusst nachsichtig in eine Richtung: **mehr** Einträge als
erwartet sind kein Fehler (Morph-Kanäle kommen als zusätzliche Animation
dazu).

### 24.4 Kein Abspielknopf ohne Bewegung

`autoAnimate = true` war eine stumme Zusage: Bei einem geriggten Modell ohne
Animation bewegte sich nichts, und der Nutzer suchte den Fehler bei der App.
Jetzt gibt es einen Schalter „Abspielen/Anhalten" — oder, wenn es nichts
abzuspielen gibt, den Hinweis „Nur Ruhepose — keine Animation".

### Was daraus für die Architektur folgt

1. **Ein Exporter nimmt nur, was man ihm gibt.** „Die Szene ist doch da" ist
   keine Übergabe.
2. **Rohzahlen sind keine Aussage.** Drei Zahlen nebeneinander beantworten
   die Frage nicht, für die man sie zeigt.
3. **Zählen ist nicht prüfen.** Nach dem Export nachzuzählen ist die einzige
   Möglichkeit, einen stillen Verlust zu bemerken.
4. **Ein Bedienelement ohne Wirkung ist schlimmer als keins.** Wo nichts
   abzuspielen ist, gehört der Grund hin.
5. **Spezifikationsregeln sind Fehlerquellen.** `matrix` auf animierten
   Knoten, `weights` statt einer eigenen Erweiterung, fehlende
   `inverseBindMatrices` — alles legal aussehende Dateien, die nicht laufen.

---

## 25. Dateien, die allein nicht funktionieren

### Der Fall

Eine Model-Viewer-Seite liefert drei Dateien:

```
/models/chair/scene.gltf     ← die Beschreibung
/models/chair/scene.bin      ← die Geometrie (Buffer 0)
/models/chair/tex/base.png   ← die Textur
```

Die `.gltf` selbst ist dabei oft nur wenige Kilobyte. Sie enthält einen
Verweis: `"buffers": [{"uri": "scene.bin", "byteLength": 812344}]`.

Die App hat bisher **nur die `.gltf`** gespeichert. Der Eintrag stand danach in
der Bibliothek, mit Format `gltf`, mit ordentlicher Dateigröße und ohne
Fehlermeldung. Zu öffnen war er nicht: Filament lädt die JSON, findet den
Buffer nicht, und die Vorschau bleibt schwarz. Der Export ergab eine Datei, die
in Blender genauso unbrauchbar ist, weil die `.bin` fehlt.

Das ist kein seltener Randfall. Es ist das **Standardformat** von Sketchfab,
Model-Viewer-Beispielen und allem, was mit `gltf-pipeline` oder Blender „glTF
Separate" exportiert wurde.

### Was die Spezifikation verlangt

glTF 2.0 verpflichtet Implementierungen auf zwei Quellen:

- **eingebettet** — `data:`-URI, oder ein Buffer ohne `uri` (dann ist er der
  BIN-Chunk eines GLB), oder ein Bild über `bufferView`
- **relativ** — ein Pfad wie `scene.bin`, aufgelöst gegen die URL der JSON
  (RFC 3986)

Alles andere — `http://`, absolute Pfade — ist **optional**. Ein Client, der
nur die JSON speichert, hat damit keine der beiden Pflichtformen erfüllt: Er
hat Bruchstücke.

### Was daraus folgte (fünf Fehler, nicht einer)

**1. `.bin` und `.mtl` galten als eigene Modelle.** Sie standen in der
Endungsliste, also im Netzwerkfilter, im DOM-Scan und in `hooks.js`. Eine
glTF-Seite zeigte damit drei „erkannte Modelle", von denen zwei nie zu öffnen
waren. Wer „Alle speichern" drückte, bekam Leichen in die Bibliothek.
→ eigene Regel `ModelDetector.isSiblingFile`, angewendet in
`NetworkModelFilter`, `JsBridge` und `hooks.js`; `ExportFileName` zählt sie
nicht mehr als Modell-Endung.

**2. Die JSON wurde ohne ihre Geschwister gespeichert.** Der eigentliche
Fehler. → `ModelRepository.finalizeDownload` erkennt `gltf`, liest die
Verweise (`GltfReferences`), lädt Buffer und Texturen nach
(`GltfSiblingLoader`) und packt alles zu einem GLB (`GltfRepacker`).

**3. Relative Pfade wurden nicht aufgelöst.** `scene.bin` ist relativ zur URL
der **JSON**, nicht zur Startseite. Wer gegen die falsche Basis auflöst, lädt
eine 404-Seite als Buffer herunter — und baut daraus ein GLB, das wie ein
Modell aussieht, aber keines ist. → `GltfSiblings.resolve` nach RFC 3986,
mit Tests für `../`, `/pfad`, protokollrelativ, Ports und den Ausbruch über
den Wurzelpunkt.

**4. Auch der WebView-Pfad war betroffen.** `hooks.js` fängt die Bytes der
`.gltf` ab und übergab sie `saveFromBytes` — also direkt in die Bibliothek,
ohne jede Chance auf die Geschwister. Der Weg war nicht der Fehler, die
Abkürzung war es. → `stageIncoming` + `finalizeDownload`: gleiche Behandlung
für Bytes aus dem Netz und aus dem WebView.

**5. Die Vorschau nannte keinen Grund.** „Vorschau nicht möglich" stand für
„Format kann die Vorschau nicht" (dann hilft Exportieren) und für „Datei ist
kaputt" (dann hilft nichts) gleichermaßen. → `PreviewDiagnosis` unterscheidet
vier Ursachen und die Detailansicht zeigt die passende.

### Warum das Umpacken so einfach ist — und warum es trotzdem einen Test braucht

Ein Buffer ist nach glTF nur ein Blob. BufferViews zeigen mit `byteOffset`
hinein; Accessors, Skins und Animations-Sampler zeigen auf BufferViews. Legt
man mehrere Buffer hintereinander und verschiebt die Offsets, ändert sich an
der Bedeutung nichts — man muss die Bytes nicht verstehen.

Einfach heißt aber nicht risikofrei: Ein Repacker, der ein GLB erzeugt, das
**aussieht** wie ein Modell, wäre schlimmer als keiner. Deshalb prüft
`GltfRepackerTest` einen Rundlauf — nach dem Umpacken liest der eigene Parser
das Ergebnis, und Geometrie, Indices und Bilddaten müssen byteweise gleich
sein. Zusätzlich läuft `AnimationInfo` über das repackte Ergebnis: Skins und
Animationskanäle überstehen das Umpacken.

### Und wenn eine Datei fehlt?

Dann wird **nichts** gespeichert. Die Meldung nennt die fehlenden Dateien
(`gltfMissingFmt`). Ein Eintrag, der sich nicht öffnen lässt, ist für den
Nutzer schlechter als kein Eintrag: Er belegt Platz, sieht aus wie ein
Ergebnis und führt beim Export in die Irre.

### Was daraus für die Architektur folgt

1. **Eine Datei ist erst dann ein Modell, wenn sie für sich funktioniert.**
   Alles andere ist ein Bruchstück und gehört nicht in eine Bibliothek.
2. **Begleitdateien sind keine Modelle.** Die Endungsliste ist eine Aussage
   über Formate, nicht über Dateinamen.
3. **Pfade werden gegen die Datei aufgelöst, nicht gegen die Seite.** Die
   Basis ist die URL der JSON — alles andere ist Raten.
4. **Umgepackte Daten brauchen einen Rundlauf-Test.** „Valides GLB" ist eine
   Behauptung über den Container, nicht über den Inhalt.
5. **Ein Fehlschlag braucht einen Grund.** „Geht nicht" ist keine Auskunft,
   auf die man reagieren kann.

---

## 26. Prüfungen, die nur auf einem Weg liefen

### Der Fall

Runde 14 hat eine Prüfung eingebaut, die genau den Fehler finden sollte, um
den es ging: Die Seite hatte Animationen, der Export hat keine — das muss
gemeldet werden. Der Mechanismus heißt `ExportFidelity` und vergleicht
„was war da" mit „was steht im GLB".

In der Durchsicht der Export-Pfade zeigte sich, dass die Prüfung nur halb
angeschlossen war:

| Weg | Erwartung gemeldet? | jobId zurück? | Prüfung lief? |
|-----|--------------------|---------------|---------------|
| three.js, Chunk-Kanal | ja | ja | ja |
| three.js, Ein-Aufruf | ja | **nein** | **nein** |
| Babylon, Chunk-Kanal | **nein** | ja | **nein** |
| Babylon, Ein-Aufruf | **nein** | **nein** | **nein** |

Auf einer Babylon-Seite mit Animationen lief die Prüfung also nie. Und weil
die Prüfung im Erfolgsfall schweigt, sah das aus wie „alles in Ordnung". Ein
Verlust blieb genau dort unbemerkt, wo die Prüfung ihn finden sollte.

### Die drei Ursachen

**1. Zwei Export-Skripte, eine Änderung.** Die Erwartungsmeldung wurde in
Runde 14 in `three_export.js` eingebaut. `babylon_export.js` ist eine eigene
Datei und blieb unverändert — niemand hat sie beim Ändern mitgelesen. Ein
Skript, das eine Pflicht hat, muss dort eine Pflicht sein, wo sie geprüft
wird.

**2. Die jobId war der Anker — und fehlte.** Die Erwartung wird unter einer
Kennung abgelegt. Der Chunk-Kanal erzeugt sie ohnehin; der Ein-Aufruf-Pfad
(`onSceneExported`) rief die Brücke ohne sie, also lief die Erwartung nie auf
und wurde nie abgeholt.

**3. Aufräumen fehlte.** Eine Erwartung, deren Export abbricht, blieb für
immer in der Map. Über eine lange Sitzung sammelt sich ein Eintrag pro
Fehlversuch — kein Absturz, aber ein Leck, das man erst bei der Suche nach
etwas anderem findet.

### Was jetzt gilt

- `babylon_export.js` sammelt die Animationsgruppen **vor** dem Export und
  meldet sie mit dem Skin-Befund an. Gezählt werden nur Gruppen mit
  `targetedAnimations`: Eine Gruppe ohne Ziel bewegt nichts, und eine
  Erwartung, die kein Export erfüllen kann, erzeugt eine falsche
  Verlustmeldung — die falsche Richtung ist genauso schlecht wie keine.
- Beide Skripte geben die `jobId` im Ein-Aufruf-Pfad mit
  (`onSceneExportedWithJob`). Der alte Aufruf bleibt als Rückfall für eine
  ältere Brücke.
- `ExportExpectations` kapselt Anmelden / Abholen / Aufräumen und hat eine
  Frist (10 Minuten, gemessen an der Chunk-Übertragung großer Szenen). Die
  Uhr wird hereingereicht — die Tests schlafen nicht, sie rechnen.
- Ein Vertragstest liest die JS-Dateien und verlangt, dass beide Engines ihre
  Erwartung melden und die `jobId` zurückgeben. Damit fällt ein Skript, das
  das wieder verliert, in der CI auf statt auf dem Gerät.

### Nebenbei: doppelte Arbeit

`finishSceneExport` parst die Datei für die Prüfung (Header + JSON-Chunk von
der Platte). `insertRecord` parste sie unmittelbar danach noch einmal. Bei
einem 96-MB-GLB ist das zweimal dieselbe Arbeit für dasselbe Ergebnis —
jetzt wird die Auswertung durchgereicht (`saveFromBytes(knownStats = …)`).

### Was daraus für die Architektur folgt

1. **Eine eingebaute Prüfung ist nur so gut wie ihr Anschluss.** „Es gibt
   einen Test dafür" heisst nicht „er läuft in jedem Pfad".
2. **Prüfungen müssen schweigen können, dürfen aber nicht schweigen, weil
   sie nichts wissen.** Der Unterschied zwischen „nichts zu prüfen" und
   „nichts gefunden" gehört in den Code.
3. **Zwei Implementierungen einer Aufgabe brauchen einen gemeinsamen
   Vertrag** — und einen Test, der beide liest.
4. **Zähler, die falsch zählen, sind schlimmer als keine.** Nicht jede
   formal vorhandene Animationsgruppe ist eine Animation.

---

## 27. Abschluss: was Tests nicht sehen

Zum Abschluss der Anwendung wurde die Kette als Ganzes geprüft, nicht mehr
einzelne Funktionen. Dabei kam ein Muster zum Vorschein, das erklärt, warum
die Fehler der letzten Runden so lange unentdeckt blieben, und es kamen drei
Fehler ans Licht, die in keinem Unit-Test standsicher waren.

### Drei Fehler, die erst im Betrieb auffallen

**1. Speicherleck im Szene-Export.** Jeder Export landete als
Base64-Zeichenkette in einer `StateFlow`-Liste. Die Liste las niemand — sie
war der Rest einer früheren Oberfläche. Ein 40-MB-Export belegt als Base64
rund 53 MB als String, und der Eintrag blieb bis zum Prozessende liegen. Bei
mehreren Exporten hintereinander ist das der Weg in einen
`OutOfMemoryError` — nach dem erfolgreichen Speichern, an einer Stelle, die
mit dem Speichern nichts zu tun hat. Ein Unit-Test hätte das nie gezeigt: Es
gibt keinen Test für „eine Liste, die niemand liest".

**2. „Bibliothek zurücksetzen" machte die Bibliothek kaputt.** `database` und
`repository` waren `by lazy`. `resetDatabase()` schloss die Verbindung und
löschte die Datei — der Container hielt danach dieselbe, bereits geschlossene
Instanz. Jeder weitere Zugriff warf „attempt to re-open an already-closed
object". Der Knopf tat damit das Gegenteil seiner Aufgabe, und danach half
nur ein Neustart. Auch hier: Die Funktion selbst war korrekt; falsch war,
wer sie festhielt.

**3. „Alle speichern" warf die Ursache weg.** `catch (_: Exception) {
failed++ }`. Der Nutzer sah „5 fehlgeschlagen" und erfuhr nie, ob das Modell
zu groß war, eine Anmeldung fehlte, der Server 403 lieferte oder einer glTF
die Begleitdateien fehlten. Die App kannte die Ursache — sie hatte sie nur
nicht behalten.

### Was zusätzlich ans Licht kam

Beim Schreiben der Artefaktprüfung: **`allowBackup` war an, ohne
Backup-Regeln.** Die Bibliothek liegt unter `files/models` und kann hunderte
Megabyte fremder Inhalte enthalten. Mit `allowBackup="true"` und ohne Regeln
lädt Android sie ungefragt in die Cloud und auf das nächste Gerät. Jetzt
ausgenommen — die Modelle sind neu extrahierbar, das Mitschleppen wäre teuer
und rechtlich heikel.

### Vier Ebenen Prüfung

| Ebene | Was sie beantwortet | Wo |
|---|---|---|
| Unit-Tests | Tut diese Funktion, was sie soll? | `app/src/test/**` (514) |
| Abnahmetests | Ergibt die Kette das richtige Ergebnis? | `AcceptanceTest` |
| Artefaktprüfung | Passt das Ausgelieferte zusammen? | `ReleaseArtifactsTest` |
| Betatest von Hand | Wirkt es auf einem echten Gerät? | `docs/Betatest.md` |

Die dritte Ebene ist die, die bisher fehlte. Sie prüft die Dateien, aus denen
die APK gebaut wird: ProGuard-Regeln gegen die tatsächlich annotierten
Methoden, Manifest gegen den Code (FileProvider-Authority), Backup-Regeln
gegen die erlaubten Domains, angeforderte Berechtigungen, vorhandene Assets,
`minSdk` gegen die benutzten APIs. Fehler dort sind im Debug-Build
**unsichtbar** und im Release-Build **tödlich** — genau die Klasse Fehler,
die ein Entwickler nie sieht und ein Nutzer sofort.

### Das Muster

Jeder Fehler dieser Runde hatte dieselbe Form: **Die einzelne Stelle war
richtig, der Zusammenhang war falsch.**

- Die WebView-Brücke war richtig — die ProGuard-Regel fehlte.
- `resetDatabase()` war richtig — der `by lazy`-Container hielt die alte Instanz.
- `SaveFailure` hätte richtig klassifiziert — der Aufrufer rief es nie.
- Die Backup-Regel war gut gemeint — `domain="cache"` existiert nicht.

Deshalb reicht es nicht, mehr Funktionen zu testen. Es braucht Tests, die
den **Übergang** prüfen: Abläufe statt Funktionen, ausgelieferte Dateien
statt Quellcode, und einen Menschen mit einem Gerät für das, was dazwischen
bleibt.

### Und die Prüfungen selbst

Drei der neuen Prüfungen waren beim ersten Lauf falsch:

- Die Klammerbilanz der JS-Dateien meldete Fehlalarm bei einem
  Regex-Literal `/(model|mesh)/i`.
- Der Berechtigungstest suchte `maxSdkVersion` in derselben Zeile wie den
  Berechtigungsnamen — das Attribut steht im selben *Element*, eine Zeile
  tiefer.
- Der XML-Strukturtest zählte selbstschließende Tags als offen.

Jede dieser Prüfungen prüfte das **Format** statt der **Sache**. Und jede
hätte beim nächsten Lauf einen Fehler gemeldet, den es nicht gibt — was
dazu führt, dass man Prüfungen ignoriert. Jetzt haben die beiden
nicht-trivialen Werkzeuge eigene Tests.

### Was daraus für die Architektur folgt

1. **Eine Prüfung ohne Anschluss ist keine Prüfung.** Wer eine Prüfung
   einbaut, muss zeigen, dass sie im Betrieb auch aufgerufen wird.
2. **Zustand, den niemand liest, ist ein Leck.** Jede Sammlung im Speicher
   braucht einen Leser und eine Obergrenze.
3. **`by lazy` verträgt sich nicht mit „zurücksetzen".** Was verworfen
   werden kann, muss einen Weg haben, verworfen zu werden.
4. **Fehlerursachen gehören bis zur Oberfläche.** Ein Zähler ohne Grund ist
   eine Frage, keine Antwort.
5. **Ausgelieferte Artefakte sind prüfbar.** ProGuard, Manifest und Assets
   sind Text — man kann sie testen, und man sollte es.
6. **Prüfwerkzeuge brauchen eigene Tests.** Ein Werkzeug, das falsch warnt,
   wird ignoriert; eines, das falsch schweigt, ist schlimmer.

---

## 28. Systematische Schlussprüfung: die Schichten unter der Oberfläche

Nach dem Abschluss (Kap. 27) wurde die App Durchgang für Durchgang danach
abgesucht, wo eine einzelne Stelle richtig ist und der *Zusammenhang*
falsch. Acht Durchgänge, sieben echte Befunde. Das Muster aus Kap. 27 hat
sich bestätigt — und verschärft: Die schlimmsten Fehler lagen dort, wo
niemand hinsieht, weil nichts abstürzt.

### Der schwerste Befund: eine Berechtigung, die nie erteilt wird

Auf Android 8 und 9 braucht der Export in den Download-Ordner
`WRITE_EXTERNAL_STORAGE` als **Laufzeit**-Berechtigung. Die Berechtigung
stand im Manifest (sogar sauber auf `maxSdkVersion="28"` begrenzt), der
Code fragte sie aber nie an. Kein Manifest-Eintrag erteilt eine
Laufzeit-Berechtigung — der Export konnte auf diesen Versionen also
**grundsätzlich nicht** funktionieren, und die App meldete dazu „prüf den
freien Speicherplatz". Betroffen ist genau der Bereich, den `minSdk 26`
öffnet.

Das ist der lehrreichste Fall dieser Runde: Jede einzelne Zutat war
korrekt. Manifest ja, Berechtigungsprüfung im Code ja (im Exportpfad),
Fehlerbehandlung ja. Es fehlte der eine Aufruf, der die Kette schließt.

### Sieben Befunde, ein Muster

| # | Befund | Warum unsichtbar |
|---|---|---|
| 1 | Export gab für jeden Fehler `null` zurück; die Meldung sprach immer von Speicherplatz | Kein Absturz, nur ein falscher Satz |
| 2 | `WRITE_EXTERNAL_STORAGE` wurde nie angefragt (Android 8/9) | Funktioniert auf dem Testgerät ab Android 10 |
| 3 | Liegengebliebene `.part`-Dateien nach abgebrochenen Exporten | Wächst langsam, im Cache |
| 4 | `onDestroy` zerstörte die WebView nur bei `isFinishing` — beim Prozess-Ende blieb der Renderer | Kostet nur Speicher, nichts sichtbar |
| 5 | „Unbegrenzt" beim Zeitlimit bedeutete 10 Sekunden (`coerceAtLeast(10)`) | Über den Slider nicht erreichbar, nur über die Prefs |
| 6 | Negative Größengrenze ergab `maxBytes < 0` → jedes Modell „zu groß" | Nur über die Prefs erreichbar |
| 7 | Meldungen aus `JsBridge`/`ExtractorWebViewClient` waren deutsche Literale | Fällt nur auf, wenn die App auf Englisch steht |

Dazu zwei Befunde auf der Datenseite: Die **Auffälligkeiten** eines
Modells (Skin ohne Gelenke, Animation ohne Kanäle, Knoten mit fester
Matrix statt TRS) wurden berechnet, durchgereicht und **nie gelesen** —
die Detailansicht zeigte „3 Animationen" und sonst nichts. Und
`resetDatabase()` gab `true` zurück, auch wenn `deleteDatabase()` die
Datei nicht löschen konnte.

### Die gemeinsame Ursache: eine Schicht kennt die Sprache nicht

Die Befunde 1 und 7 haben dieselbe Wurzel. Die Extraktionsschicht weiß
nicht, in welcher Sprache die Oberfläche steht — sie hatte aber deutsche
Sätze. Also reiste der Satz nach oben und wurde unverändert angezeigt.

Die Lösung ist überall dieselbe: **Die Schicht meldet, *was* passiert ist;
die Oberfläche entscheidet, *wie* sie es sagt.**

```
JsBridge  ──► "bridge:EXPORT_TOO_LARGE:512"  ──►  BridgeMessages  ──►  Text DE/EN
ExportFidelity ──► Lost.What.ANIMATIONS_ONLY ──►  lostText()      ──►  Text DE/EN
AnimationInfo  ──► "3|warn:empty-channels"   ──►  AnimationSummary ──► Text DE/EN
```

Drei Konsequenzen, die daraus folgen:

1. **Details reisen mit, nicht im Satz.** Ein Grenzwert, eine Anzahl, ein
   Dateiname — sie gehören als Argument an die Übersetzung, nicht in einen
   fertig formatierten deutschen Satz.
2. **Kodierung und Auflösung liegen zusammen und werden im Kreis
   getestet.** Ein Round-Trip-Test über jeden Fall fängt die Drift, bevor
   sie auf dem Gerät als Sprachmix erscheint.
3. **Unbekannte Texte bleiben unverändert.** Was die Seite selbst sagt,
   ist nicht von der App und wird nicht übersetzt — aber auch nicht
   verschluckt.

### Der Test, der die Klasse Fehler schließt

Ein Verbot ist mehr wert als zehn Einzelfixes, wenn es prüfbar ist:

```kotlin
// ReleaseMessagesTest: In app/src/main/.../extraction/ darf kein deutscher
// Satz als Literal stehen, und pushError("…") mit fertigem Text ist verboten.
```

Die Heuristik (Umlaute in Literalen ab 15 Zeichen, Kommentare ausgenommen)
ist bewusst grob — und sie hat ihre eigene Grenze **im Test dokumentiert**:
Ein deutscher Satz ohne Umlaut („Seite konnte nicht geladen werden") wird
von ihr *nicht* erkannt. Diese Lücke schließt die zweite Prüfung
(Kennung statt Text). Dass beides dasteht, ist Absicht: Ein Werkzeug, das
seine Grenzen nicht nennt, wird überschätzt.

Beim Schreiben dieses Tests waren drei Anläufe falsch — zweimal hatte ich
deutsche Beispielsätze ohne Umlaut als „wird erkannt" behauptet, einmal
einen Enum-Pfad falsch qualifiziert. Die CI hat alle drei gefunden. Das
gehört zur Bilanz: Neue Prüfungen sind selbst Code und brauchen dieselbe
Skepsis wie der Code, den sie prüfen.

### Was sich geändert hat, in Zahlen

| | vorher | nachher |
|---|---|---|
| Unit-Tests | 514 | 562 |
| Erkannte Fehler in acht Durchgängen | — | 7 + 3 Datenseite |
| Deutsche Literale in der Extraktionsschicht | 13 | 0 |
| DB-Version | 3 | 4 (Auffälligkeiten) |

### Die Reihenfolge, die sich bewährt hat

1. **Datenpfade von Anfang bis Ende gehen** — nicht Funktionen prüfen,
   sondern Wege: erkennen → speichern → Bibliothek → Detail → Export →
   löschen. Der Berechtigungsfehler wäre bei jeder Funktionsprüfung
   durchgegangen.
2. **Fehlerfälle ernst nehmen.** Ein `null` oder `false`, das mehrere
   Ursachen hat, ist eine verlorene Information.
3. **Zustand, der berechnet und nicht gelesen wird, ist entweder tot oder
   ein Leck.** Beides kostet.
4. **Ressourcen, die niemand freigibt, wachsen.** Dateien im Cache wie
   Strings im Heap.
5. **Jede Prüfung selbst prüfen** — mit einem Selbsttest und mit einer
   ausdrücklich benannten Grenze.

## 29. Abdeckung: alle Viewer, alle Informationen

Die Anforderung dieser Runde war: **mit allen Online-3D-Viewern zurechtkommen
und Modelle mit so vielen Informationen extrahieren, wie eine GLB tragen
kann.** Das ist keine Funktion, die man einbaut, sondern eine Frage, die man
an jede Schicht einzeln stellt. Die Bestandsaufnahme hat acht Stellen
gefunden, an denen die Antwort „nein" war.

### 29.1 Die Schicht, die nie getestet wurde

`hooks.js`, `three_export.js`, `babylon_export.js`, `decode_glb.js` —
zusammen rund 1 300 Zeilen JavaScript, die über Erfolg oder Misserfolg jeder
Extraktion entscheiden. Geprüft wurde bis jetzt: `node --check`, also ob die
Datei syntaktisch gültig ist.

Das fängt eine ganze Fehlerklasse nicht:

| Fehler | syntaktisch gültig | Wirkung |
|---|---|---|
| `SIBLING_EXTENSIONS` benutzt, nie definiert | ja | `ReferenceError` bei jedem Aufruf |
| `devtools.scenes` gelesen (gibt es nicht) | ja | Szene wird nie gefunden |
| `window.fetch.bind()` ohne Prüfung | ja | ganzes Skript bricht ab |
| Animations-Option fehlt beim Exporter | ja | Modell kommt als starre Pose an |

Deshalb gibt es jetzt `tools/js-tests/`: ein Gerüst, das `window`,
`document`, `fetch`, Blob-URLs, Canvas und eine WebGL-Attrappe nachbaut und
die Skripte **wirklich ausführt**. 41 Tests, in der CI vor dem Android-Build.

### 29.2 Der Befund, der sofort auffiel

```js
function isSiblingFile(url) {
  for (var i = 0; i < SIBLING_EXTENSIONS.length; i++) { … }
}
```

Die Liste wurde nie definiert. `__THREED_isModelUrl` ruft diese Funktion auf
— die Modellerkennung im Browser war damit **funktionslos**, sobald eine URL
dort ankam. Aufgefallen ist es im ersten Testlauf, drei Sekunden nachdem das
Gerüst stand.

Dazu ein zweiter Fall derselben Art: `window.fetch.bind(window)` stand ohne
Prüfung. Fehlt `fetch` (ältere WebView, oder die Seite hat es überschrieben),
stirbt das **gesamte** Skript — keine Erkennung, kein DOM-Scan, keine
Pufferaufzeichnung. Auf so einer Seite war die App blind, ohne Hinweis.

### 29.3 Warum Strategie A meistens nicht startete

Die Szene-Suche las als erste Quelle `__THREE_DEVTOOLS__.scenes[…]`. Dieses
Array gibt es in Three.js nicht — der DevTools-Hook ist ein **Ereignisziel**:

```
__THREE_DEVTOOLS__.dispatchEvent(new CustomEvent("observe", {detail: scene}))
```

Nachweisbar im mitgelieferten Bundle. Die Suche fiel also immer auf eine
Liste von Globals zurück (`window.scene`, `window.viewer`, …), die bei
React-Anwendungen und Viewer-Bibliotheken praktisch nie zutrifft.

Neu: Ereignis abonnieren (mehrfach versucht, weil die Seite den Hook später
anlegen kann), Szenen mitschreiben, verschachtelte Anwendungen durchsuchen
(`app.world.scene`), und `<model-viewer>`-Elemente prüfen. Der Test dazu
prüft alle vier Wege einzeln.

### 29.4 „Alle Viewer" hieß bisher: zwei

Die Exportkette kannte Three.js und Babylon.js. PlayCanvas — die Engine
hinter vielen Produktkonfiguratoren — fiel auf die Puffer-Rekonstruktion
zurück. Ergebnis: Dreiecke ohne Hierarchie, ohne Material, ohne echte
Normalen.

`engine_export.js` überträgt stattdessen die fremde Szene in Three.js-Objekte
und lässt den mitgelieferten Exporter schreiben:

```
PlayCanvas-Szene                     Three.js                        GLB
────────────────                     ─────────                       ───
node.getWorldTransform().data  ───►  matrix.fromArray()       ───►  Knotenhierarchie
mesh.primitives[].positions    ───►  BufferGeometry           ───►  POSITION
  .normals                     ───►  computeVertexNormals()   ───►  NORMAL
  .uvs                         ───►  'uv'                     ───►  TEXCOORD_0
  .indices                     ───►  setIndex()               ───►  Dreiecke
material.diffuse / useLighting ───►  MeshStandard/Basic       ───►  PBR / unlit
```

Ein Punkt ist wichtig und wird auch so gemeldet: **PlayCanvas-Animationen
lassen sich nicht übernehmen** — sie sind keine `AnimationClip`s. Der Adapter
meldet sie als Erwartung an, die Treueprüfung stellt den Verlust fest, und
der Nutzer erfährt es. Stillschweigend eine starre Pose zu speichern wäre
der Fehler.

Unity WebGL und Godot bleiben ohne Szenen-Export: Ihre Daten liegen in einem
eigenen Speicherbereich, der von außen nicht lesbar ist. Das wird jetzt
ehrlich gemeldet (`exportCapability`) statt als Fehlschlag.

### 29.5 „So viele Informationen wie möglich" — was fehlte

Die Puffer-Rekonstruktion (Strategie E, letzter Ausweg) lieferte **nur
Positionen und Indizes**. Alles andere war vorhanden und wurde nicht gelesen.
`GlbBuilder` konnte es längst schreiben.

Neu gelesen werden `stride` und `offset` — also auch **interleaved** Puffer,
wie sie jede moderne Engine anlegt:

```
[ px py pz | nx ny nz | u v ]  ← ein Puffer, drei Attribute
   off 0      off 12    off 24, stride 32
```

Das war der schwierigste Teil. Zwei Fehler auf dem Weg dorthin sind
lehrreich:

1. **Vertexzahl aus `byteLength / 12`** — bei interleaved Daten ein
   Vielfaches der echten Zahl. Die „Positionen" enthielten dann Normalen und
   UVs als Koordinaten.
2. **Attribute nach Puffer entdoppelt** — bei interleaved Daten liegen alle
   drei in *einem* Puffer. Der Entdopplungsschutz verwarf genau die
   Normalen, die man behalten wollte. Entdoppelt wird jetzt nach
   Attribut-**Index**.

### 29.6 Die Erkennung war zu grob — in beide Richtungen

**Jedes JSON war glTF.** Geprüft war nur das erste Zeichen (`{`). Eine
Konfigurationsdatei, ein API-Ergebnis, ein Analytics-Paket landete als
„Modell" in der Bibliothek. Der Kommentar daneben behauptete „enthält asset",
die Prüfung fehlte. Jetzt: `"asset"` **und** `"version"` in den ersten 512
Bytes.

**Jedes ZIP war „zip".** USDZ (Apple AR) und 3MF (3D-Druck) sind ZIPs; der
Typ steht im Archiv (`model/…usdz`, `3D/3dmodel.model`). Die Bibliothek zeigte
„zip", die Vorschau lehnte ab, Android bot ein Archivprogramm an — für eine
Datei, die ein AR-Modell ist.

**Im Browser fehlte die Ausschlussliste.** Kotlin kannte
`NON_MODEL_EXTENSIONS` (kein `.js`, `.css`, `.png` …), `hooks.js` nicht. Ein
JavaScript-Bundle mit `Content-Type: application/octet-stream` galt als
Modell, wurde gelesen und Base64-kodiert an die App geschickt, die es dann
verwarf. Bei Single-Page-Anwendungen passiert das bei jedem Laden.

### 29.7 Der Parser zählte Dreiecke, die es nicht gibt

`triangleCount` rechnete `indexCount / 3` ohne den Primitiv-Modus anzusehen.
Nach glTF 2.0 bestimmt `mode`, was die Daten bedeuten:

| mode | Bedeutung | Zählung jetzt |
|---|---|---|
| 0 | POINTS | `pointCount` |
| 1–3 | LINES / LOOP / STRIP | `lineCount` |
| 4 | TRIANGLES (Vorgabe) | `triangleCount` |
| 5–6 | TRIANGLE_STRIP / FAN | `triangleCount` = count − 2 |

Eine Punktwolke mit 30 000 Punkten meldete „10 000 Dreiecke". Die Zahl stand
in der Detailansicht, und jeder Betrachter zeichnet dieselbe Datei als
Punkte. Die Zählwerte reisen jetzt bis in die Anzeige, mit eigener Zeile für
Punkte und Linien.

### 29.8 Die Treueprüfung verglich zu wenig

Sie kannte Animationen und Rigging. Ein Export, der **Materialien oder
Texturen** verliert — real, weil der Three.js-Exporter keine eigenen Shader
kennt — galt als „alles erhalten". Das Modell kam grau an, ohne Hinweis.

Neu: `hadMaterials`, `hadTextures`, `hadMorphTargets`. Wichtig ist `null`:
Es heißt „die Seite hat es nicht gemeldet", **nicht** „war nicht da". Wer
hier einen Verlust meldet, warnt bei jedem Export ohne Selbstauskunft — und
dann glaubt niemand mehr daran.

### 29.9 Die Prüfung der Prüfung

Zwei Anläufe dieser Runde waren selbst falsch:

1. **Der Paritätstest meldete `png` als Widerspruch.** Er prüfte
   `a.png`, wo „kein Modell" auch ohne Begleitdatei-Regel gilt. Richtig ist
   ein Pfad, der sonst ein Kandidat wäre (`/asset/a.png`).
2. **Die Gegenprobe fiel zuerst nicht auf.** Ich hatte `SIBLING_EXTENSIONS`
   entfernt und erwartet, dass Tests fehlschlagen — sie taten es nicht,
   weil `__THREED_isModelUrl` in keinem Test aufgerufen wurde. Erst der
   Paritätstest fragt den echten Code. Danach: 4 Fehlschläge, Exit 1.

Die Lehre ist dieselbe wie in Kapitel 28, nur konkreter: **Ein Test, der
eine Funktion nicht aufruft, prüft diese Funktion nicht.** Die Gegenprobe
(Fehler absichtlich einbauen, Fehlschlag erwarten) ist das einzige
verlässliche Mittel dagegen.

### 29.10 Stand

| Schicht | vorher | jetzt |
|---|---|---|
| JS-Skripte | `node --check` | 51 Tests in nachgebauter Seite, in der CI |
| Engines mit Szenen-Export | 2 | 3 (+ PlayCanvas), Fähigkeiten werden gemeldet |
| Puffer-Rekonstruktion | Position + Indizes | + Normalen, UVs, Farben, interleaved |
| Szene-Suche (Three.js) | Globals + nie gefülltes Array | Ereignis, verschachtelt, `model-viewer` |
| JSON-Erkennung | `{` | `asset` + `version` |
| ZIP-Erkennung | `zip` | `usdz` / `3mf` / gepacktes `obj` |
| Dreieckszählung | `count / 3` | nach `mode` |
| Treueprüfung | 2 Merkmale | 5 Merkmale (mit `null` = unbekannt) |


## 30. Was der Exporteur still wegwirft

Kapitel 29 hat die Abdeckung hergestellt: alle Engines, die exportieren
können, exportieren. Die nächste Frage ist unangenehmer, weil sie den
Erfolgsfall betrifft: **Wenn exportiert wird, kommt dann alles an?**

Die Antwort war nein — fünfmal, und jedes Mal, weil eine Option des
Exporteurs oder eine Zeile in unserem Skript etwas wegnahm. Kein Fehler,
keine Meldung, nur eine Datei, die etwas weniger enthielt als die Seite.

### 30.1 Texturen wurden halbiert

Der auffälligste Befund, weil er ausdrücklich als Funktion gedacht war:

```js
maxTextureSize: 4096, // Texturen auf 4K begrenzen
```

Der Kommentar klingt nach Vorsicht (Speicher, Dateigröße). Was der
`GLTFExporter` damit macht, steht in seinem Quelltext:

```js
f.width = Math.min(e.width, c.maxTextureSize);
f.height = Math.min(e.height, c.maxTextureSize);
```

Jede Textur wird auf eine Leinwand dieser Maße **gezeichnet**. Eine
8192er-Textur wird also halbiert, eine 16384er geviertelt — nicht
abgeschnitten, sondern herunterskaliert, mit Bildverlust und ohne Meldung.

Ein Test hat das festgeschrieben:

```js
assert.strictEqual(options.maxTextureSize, 4096);
```

Der Test war grün. Das ist die unangenehmste Sorte Test: Er beschreibt
nicht das gewünschte Verhalten, sondern das vorhandene — und macht damit
jede Korrektur zu einem „Regression".

Jetzt gilt `maxTextureSize: Infinity` (der Vorgabewert des Exporteurs).
Die Datei wird größer; das ist der Preis für Vollständigkeit, und er ist
benannt.

### 30.2 Eigene glTF-Erweiterungen wurden zu `extras`

`includeCustomExtensions` stand nicht in den Optionen, also galt `false`.
Der Exporteur schreibt `userData.gltfExtensions` dann als `extras`:

```js
if (n.includeCustomExtensions && s.gltfExtensions) { … }  // sonst:
Object.keys(s).length > 0 && (t.extras = s);
```

Eine Erweiterung, die als `extras` in der Datei steht, ist **keine
Erweiterung mehr**. Sie steht nicht in `extensionsUsed`, kein Loader
wertet sie aus. Ein Modell, das eine Seite über eine eigene Erweiterung
richtig darstellt, kommt damit falsch an — sichtbar, aber unerklärlich.

### 30.3 Lichter fehlten ganz — und wurden nicht geprüft

Der `GLTFExporter` kann Punkt-, gerichtete und Spot-Lichter als
`KHR_lights_punctual` schreiben. Aber: Die zuständige Klasse ist ein
**Plugin**, und der Exporteur registriert von sich aus keines:

```js
constructor(){ … this.plugins=[] … }        // leer
setPlugins(e){this.plugins=e}               // niemand ruft es auf
```

Die Prüfung dessen war zusätzlich blind: Die Bestandsaufnahme der Seite
erfasste Animationen, Skins, Materialien, Texturen und Morphs — Lichter
und Kameras nicht. Ein Licht, das im Export fehlte, war damit nicht
feststellbar, weil niemand es erwartet hatte.

Dasselbe bei Kameras (`cameras` im glTF) und Metadaten (`userData` →
`extras`, `asset.copyright`). Alle drei sind Informationen, die eine GLB
tragen kann, und alle drei wurden weder geschrieben noch geprüft.

**Lösung:** `setExportSceneContent(jobId, lights, cameras, metadata)` als
dritte Selbstauskunft der Seite, `ExportExpectations.augmentScene`, drei
neue Verlustarten (`LIGHTS_ONLY`, `CAMERAS_ONLY`, `METADATA_ONLY`) und
`GlbParser.hasExtras` als Ist-Seite. Der Parser zählt dabei nur
**nicht-leere** `extras`-Blöcke: `{"extras":{}}` entsteht bei manchen
Exporteuren immer und sagt nichts aus.

### 30.4 Ein Namensfilter, der echte Bauteile entfernt

Im Babylon-Pfad stand:

```js
shouldExportNode: (node) => !/skybox|background/i.test(node.name)
```

Gedacht als „Himmelssphäre weglassen". Tatsächlich: Jeder Knoten, dessen
Name „Background" oder „Skybox" enthält, verschwindet. Ein Hintergrund-
modell, eine Kulisse, ein Bauteil mit diesem Wort im Namen — weg, ohne
Meldung, während die App es anzeigt.

Eine Himmelssphäre ist an ihrer Geometrie erkennbar (Kamera-Distanz,
`infiniteDistance`, kein eigenes Material), nicht an ihrem Namen. Diese
Unterscheidung ist zu unsicher für einen Filter. **Der Filter ist
entfernt**; was die Seite zeigt, kommt in die Datei.

### 30.5 Der Test, der den Verlust verteidigte

Die Lehre aus 30.1 ist keine technische: Ein Test, der eine vorhandene
Zahl bestätigt, ohne zu prüfen, **warum** diese Zahl dort steht, ist eine
Festschreibung. Bei jeder Option, die eine Größe begrenzt, gehört die
Frage dazu: *Wer hat diese Grenze gesetzt, und was kostet sie?*

Deshalb prüfen die Tests jetzt die Richtung:

```js
assert.strictEqual(options.maxTextureSize, Infinity);
assert.strictEqual(options.includeCustomExtensions, true);
```

und ein Kotlin-Vertragstest verbietet die Rückkehr einer Zahlen-Grenze:

```kotlin
assertFalse(Regex("""maxTextureSize\s*:\s*\d+""").containsMatchIn(js))
```

### 30.6 Was weiterhin verloren gehen kann

Ehrlich benannt, nicht behoben, weil nicht behebbar:

| Fall | Warum |
|---|---|
| `ShaderMaterial` | Der Exporter kennt nur Standard- und Basis-Materialien und schreibt für eigene Shader **nichts**. Erkennbar ist es (Warnung im Exporter), gemeldet wird es über `MATERIALS_ONLY`. |
| PlayCanvas-Animationen | Keine `AnimationClip`s. Eine Umrechnung wäre Raten — der Verlust wird gemeldet. |
| Morph-Targets außer Position/Normal | glTF 2.0 unterstützt zusätzlich Tangent-Morph-Targets; der verwendete PlayCanvas-Exportpfad überträgt sie hier nicht. |
| Rect/Spot-Lichter ohne Zielknoten | `Light direction may be lost` — der Exporter warnt selbst. |

Die Regel bleibt: **Was nicht mitgenommen werden kann, wird gemeldet, nicht
verschwiegen.** Ein benannter Verlust ist eine Information; ein stiller
ist ein Datenfehler.

### 30.7 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Texturgröße | auf 4096 begrenzt | unbegrenzt |
| Eigene Erweiterungen | als `extras` entwertet | `includeCustomExtensions: true` |
| Quellenangabe | nicht übernommen | `asset.copyright` aus der Seite |
| Lichter / Kameras / Metadaten | weder geschrieben noch geprüft | geschrieben, angemeldet, geprüft |
| Babylon-Knotenfilter | nach Namen | keiner |
| Verlustarten der Treueprüfung | 7 | 10 |
| Kotlin-Unit-Tests | 602 | 620 |
| JS-Tests | 41 | 46 |


## 31. Der Weg vom GLB bis zur Anzeige

Kapitel 30 hat die Ausfuhr betrachtet. Kapitel 31 stellt die Gegenfrage:
**Was passiert mit einer GLB, die schon da ist?**

Anlass war eine Matrix, keine Fehlermeldung. `GlbParser` liest 26 Felder aus
dem GLB-JSON. Für jedes Feld gibt es vier Stationen: gelesen → in der Entity
gespeichert → im Repository zugewiesen → in der Detailansicht gezeigt. Trägt
man das auf, endet der Weg bei sechs Feldern vorher irgendwo unterwegs.

Ein Feld, das gelesen und dann verworfen wird, ist Arbeit ohne Ergebnis — und
schlimmer: Es sieht aus wie eine Angabe, die es gibt.

### 31.1 Die Matrix

| Feld | gelesen | Entity | Repository | Anzeige |
|---|---|---|---|---|
| `primitiveCount` | ja | ja | ja | **—** |
| `skinCount` | ja | **—** | **—** | **—** |
| `hasExtras` | **—** | **—** | **—** | **—** |
| `extensionsRequired` | ja | **—** | **—** | **—** |
| `cameraCount` | als `hasCameras` | ja | **1/0** | „ja" |

Die mittlere Zeile ist die Ursache dieser Runde: `hasExtras` hatte ich im
vorigen Kapitel eingebaut — gelesen, geprüft, aber nie gespeichert. Ein
Befund, den nur eine systematische Aufstellung findet: Jede einzelne Datei
war für sich korrekt.

### 31.2 `cameraCount` war ein Ja/Nein

```kotlin
cameraCount = if (stats.hasCameras) 1 else 0
```

Der Parser kannte `cameras?.size`, das Repository warf die Zahl weg und
schrieb 1 oder 0. Ein Modell mit vier festgelegten Ansichten war damit von
einem mit einer nicht zu unterscheiden — obwohl die Zahl im JSON stand und
gelesen wurde.

Dasselbe Muster bei `skinCount`: Der Parser hatte die Zahl, die Entity nur
`hasSkins`.

### 31.3 `extensionsRequired` fehlte ganz

`extensionsUsed` und `extensionsRequired` sind zwei verschiedene Aussagen:

- `extensionsUsed`: „kommt vor, ignoriere es, wenn du es nicht kennst."
- `extensionsRequired`: „ohne mich ist das Modell nicht darstellbar."

Die App speicherte nur die erste Liste. Ein Modell, das ein Betrachter
**gar nicht öffnen kann**, war damit von einem unproblematischen nicht zu
unterscheiden — obwohl die Angabe im GLB steht und der Parser sie seit
Runde 1 ausliest.

### 31.4 Der Weg durch die Puffer-Rekonstruktion

Der zweite Teil dieser Runde betrifft Strategie E — den Pfad für Seiten ohne
three.js und ohne Babylon. Dort wird nicht die Szene exportiert, sondern es
werden die WebGL-Puffer mitgeschnitten und daraus eine GLB gebaut.

**Befund: Bei mehreren Meshes kam nur das letzte an.**

`buildPayload` nahm genau einen Positionspuffer (den an Attribut 0) und
einen Indexpuffer (den längsten). Eine Szene mit zwei Meshes — jedes mit
eigenem VBO, wie es jede Engine macht — lieferte damit ein Drittel der
Teile. Nachgemessen: 4 + 3 Vertices erwartet, 3 geliefert, `indices: null`.

**Ursache:** Die Information, welche Puffer zusammen gezeichnet werden, war
nie aufgezeichnet worden. Sie entsteht nur an einer Stelle: im Aufruf von
`drawElements`/`drawArrays`, wenn die Bindung feststeht.

**Lösung:** `recordDraw` hält je Zeichenaufruf die Attribut-Layouts und den
gebundenen Indexpuffer fest. `splitUnits` fasst Aufrufe mit demselben
Positionspuffer zu einem Mesh zusammen (mehrere Aufrufe auf denselben Puffer
sind Materialgruppen desselben Meshes), `mergeUnits` führt die Meshes zu
einem Payload zusammen und **verschiebt die Indizes** um die Vertexzahl der
vorangehenden.

### 31.5 Ein Indexfilter, der Dreiecke verschiebt

Im selben Pfad stand:

```js
indices = indices.filter(function (v) { return v < vertexCount; });
indices = indices.slice(0, indices.length - (indices.length % 3));
```

Der Gedanke: ungültige Indizes entfernen. Die Wirkung: Ein einziges
ungültiges Index entfernt **ein Element** und zieht alle folgenden eine
Position nach vorn.

```
vorher:  [0,1,2,  3,999,5,  6,7,8]
nachher: [0,1,2,  3,5,6,    7,8,9]
```

Die Dreiecke 2 und 3 zeigen danach auf falsche Vertices. Ergebnis: eine
verschobene, verbogene Oberfläche — kein Fehler, keine Meldung, und der
Nutzer sieht ein Modell, das „fast" stimmt.

Ein Dreieck ist die Einheit: Ist eines ungültig, fällt es ganz weg, die
anderen bleiben. Weggefallene Dreiecke werden gezählt und gemeldet
(`WEBGL_DROPPED_TRIANGLES`) — ein benannter Verlust ist eine Information,
eine stille Lücke ein Datenfehler.

### 31.6 Der Indextyp wurde geraten

Die alte Typbestimmung las den Puffer erst als `Uint32` und nur dann als
`Uint16`, wenn der größte Wert kleiner als die Vertexzahl war. Zwei Fehler in
einer Zeile:

1. Zwei `Uint16`-Werte werden als `Uint32` zu **einem** Wert verklebt. Die
   Prüfung trifft dadurch zufällig — oder nicht, je nach Zahlenlage.
2. Ein einzelnes ungültiges Index hebt den Maximalwert über die Vertexzahl.
   Dann lehnt auch der `Uint16`-Zweig ab, und es kommen **gar keine**
   Indizes an statt „viele gültige, eines kaputt".

Der Typ steht im Aufruf: `drawElements(mode, count, type, offset)`. Er wird
jetzt dort gelesen.

### 31.7 Zwei weitere Fehler beim Lesen

- **Byte-Offset als Elementindex.** `offset` in `drawElements` ist ein
  Byte-Offset (Spec), die Indexliste ist in Elementen indiziert. Ohne
  Division durch die Elementbreite liest man ab der falschen Stelle — bei
  `offset 12` und Uint16 ab Element 12 statt 6.
- **Indexpuffer ohne Bytes.** `remember()` legte die Bytes nur für
  `ARRAY_BUFFER` am Puffer-Objekt ab (`target === 34962`). Der Indexpuffer
  hatte damit keine Daten, und die Rekonstruktion konnte ihn nicht lesen.

Beide sind Beispiele für denselben Grundsatz: **Ein Wert, der in einer
Einheit gemeint ist und in einer anderen benutzt wird, ist ein Fehler, der
erst bei mehreren Objekten auffällt.** Bei einem einzigen Mesh mit
`offset 0` stimmt beides zufällig.

### 31.8 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Parser-Felder bis zur Anzeige | 20 von 26 | 26 von 26 (2 benannt ausgenommen) |
| `cameraCount` | 1/0 | die Zahl |
| `skinCount` | nicht gespeichert | Zahl, angezeigt bei > 1 |
| `extensionsRequired` | nicht gespeichert | eigene Zeile |
| Meshes aus WebGL-Puffern | 1 (das letzte) | alle gezeichneten |
| Ungültige Indizes | verschieben die folgenden | Dreieck fällt weg, wird gemeldet |
| Indextyp | geraten | aus `drawElements` |
| JS-Tests | 46 | 50 |
| Kotlin-Tests | 620 | 630 |


## 32. Zustand, Zeit und Glaube an die Datei

Die Kapitel 29–31 haben Datenwege geprüft: kommt alles an, wird alles
gespeichert, wird alles gezeigt. Dieses Kapitel prüft etwas anderes, das
man nicht auf einer Zeichnung sieht: **was passiert, wenn zwei Dinge
gleichzeitig passieren** — und **was passiert, wenn die Datei lügt.**

### 32.1 Ein Inkrement, das verloren geht

An fünf Stellen stand:

```kotlin
_savedCount.value = _savedCount.value + 1
```

Alle fünf laufen in `Dispatchers.IO`, und bis zu `MAX_PARALLEL_JOBS`
Exporte dürfen gleichzeitig laufen. Das ist ein Lesen, Addieren und
Schreiben in zwei Schritten:

```
Thread A liest 5
Thread B liest 5          ← dazwischen
Thread B schreibt 6
Thread A schreibt 6       ← 7 erreicht niemand
```

Zwei gleichzeitig fertige Exporte, ein verlorenes Inkrement.

**Was daran hängt:** `BrowserScreen` beobachtet den Zähler und zeigt bei
jeder Erhöhung die Meldung „gespeichert" **und** schießt das Vorschaubild.
Ein verlorenes Inkrement heißt also: Das Modell liegt in der Bibliothek,
aber niemand sagt es, und es bekommt kein Bild.

**Lösung:** `MutableStateFlow.update` (compare-and-set in einer Schleife).
Dieselbe Behandlung für `_savedUrls`, `_messages`, `_errors`,
`_messageCount` und `_errorCount` — alle sechs waren betroffen.

`resetDetected()` (UI-Thread bei `onPageStarted`) schreibt jetzt ebenfalls
per `update`, damit es keinen Moment gibt, in dem ein Leser einen halb
geleerten Zustand sieht.

### 32.2 Eine Signaturliste ohne Grenze

`hooks.js` merkt sich übertragene Inhalte, damit dasselbe Modell nicht
zweimal über die Brücke geht (~80 Zeichen je Eintrag). Die Liste hatte
**keine Obergrenze** — in einem Viewer mit Ladevorgängen im Sekundentakt
sind das nach Stunden hunderttausend Einträge, im Speicher des Nutzers.

Jetzt: `MAX_SIGNATURES = 20000`, und beim Überschreiten wird geleert. Ein
doppelt übertragenes Modell ist höchstens unnötig, kein Fehler.

### 32.2.1 Inhalts-Signatur darf nicht nur den Header vergleichen

Bei der Nachprüfung der Deduplizierung zeigte ein Verhaltenstest einen
Datenverlust: `signatureOf()` verwendete Dateigröße plus die ersten 24 Bytes.
Zwei gleich große GLBs mit gemeinsamem Header, aber unterschiedlichen
Inhalten ab Byte 24, bekamen deshalb denselben Schlüssel. Das zweite Modell
wurde als bereits übertragen verworfen und erreichte die Bridge nicht.

Die Signatur berechnet jetzt zwei 32-Bit-Hashes über alle Bytes. Der
Schlüssel bleibt klein, der Modell-Buffer wird nicht kopiert, und
Unterschiede an beliebiger Stelle beeinflussen beide Hashläufe. Ein
Regressionstest stellt sicher, dass zwei gleich große Modelle mit
identischem 24-Byte-Präfix beide übertragen werden.

### 32.2.2 JSON-Chunk ohne Speichergrenze

`parseHeaderAndJson()` prüfte die GLB-JSON-Länge nur gegen die physische
Dateilänge und allokierte danach den gesamten Chunk. `maxModelSizeMb` ist
standardmäßig `0` (unbegrenzt), und ein erlaubtes Modell kann bis zu 2 GB
haben. Ein sehr großer, ansonsten gültiger JSON-Chunk führte deshalb zu
einer ebenso großen ByteArray-Allokation, danach zu einem UTF-8-String und
einem vollständigen `JsonElement`-Baum. Das kann den App-Prozess beim
Metadatenlesen nach dem Speichern aus dem Speicher laufen lassen.

Beide Parser-Einstiege (Datei und ByteArray) überspringen jetzt
JSON-Chunks über 8 MiB. Das Modell selbst bleibt gespeichert; lediglich
seine optionalen Statistiken sind in diesem Fall nicht verfügbar. Diese
Unterscheidung wird an die Fidelity- und Kompressionsprüfung weitergegeben,
damit „nicht analysiert“ nicht als „null Inhalte“ ausgegeben wird.

### 32.2.3 GLB-Längenangaben müssen zur Datei passen

Der Parser ignorierte außerdem `length` im 12-Byte-GLB-Header. Der
ByteArray-Pfad kürzte einen über die verfügbare Datei hinaus deklarierten
JSON-Chunk auf die vorhandenen Bytes; ein gültiger JSON-Präfix konnte so
Statistiken liefern, obwohl der Chunk abgeschnitten war. Der Dateipfad
lehnte diesen Chunk bereits ab, was die beiden Einstiege uneinheitlich
machte. Beide Pfade prüfen jetzt sowohl die deklarierte Gesamtlänge gegen
die physische Dateilänge als auch, dass der JSON-Chunk vollständig vorhanden
ist. Anschließend werden alle weiteren Chunk-Header und -Nutzdaten bis zum
Dateiende auf vollständige, 4-Byte-ausgerichtete Grenzen geprüft — ohne den
BIN-Chunk in den Heap zu laden.

Ein Regressionstest prüft übergroße JSON-Chunks, abweichende Gesamtlängen,
abgeschnittene JSON-Chunks und einen über das Dateiende hinaus deklarierten
BIN-Chunk über beide Parser-Einstiege. `ModelVerdict` bleibt
ein schneller Signaturfilter; beim Einfügen in die Bibliothek wird ein GLB
mit ungültigem Header oder JSON jetzt zusätzlich verworfen. Ein übergroßer,
strukturell begrenzter JSON-Chunk bleibt als Datei zulässig (`OVERSIZED_JSON`),
aber ohne Metadatenanalyse.

### 32.2.4 `buffers[0].byteLength` gegen den BIN-Chunk prüfen

Der Parser prüfte bisher weder, ob `buffers[0]` überhaupt in den BIN-Chunk
passt, noch ob ein fehlender BIN-Chunk mit einer positiven `byteLength`
vereinbar ist. Damit konnten gültig gerahmte, aber intern widersprüchliche
GLBs als analysiert gelten und aus den Accessor-Zählern plausible, aber
nicht ladbare Geometriedaten melden.

Wenn das JSON verfügbar ist und Buffer 0 keinen eigenen `uri` hat, wird
`byteLength` jetzt gegen den BIN-Chunk geprüft. Der BIN-Chunk darf höchstens
3 Padding-Bytes länger sein; ein fehlender Chunk ist nur bei einer
Byte-Länge von null zulässig. Über 8 MiB bleibt die Datei wegen des
Speicherlimits gespeichert, aber ihre Bufferdeklarationen können nicht
analysiert werden.

### 32.2.5 `bufferViews` dürfen nicht über ihre Buffer hinausweisen

Ein `bufferView` nennt einen Buffer-Index, einen optionalen Offset und eine
Länge. Der Parser las diese Felder bisher nicht. Ein View mit Offset 60 und
Länge 8 innerhalb eines 64-Byte-Buffers konnte deshalb trotz des Überlaufs
als analysiert gelten. Solche Bereiche führen beim Laden zu ungültigen
Geometriedaten.

Bei analysierbarem JSON werden Bufferlängen und alle `bufferViews` jetzt
gegen die deklarierten Längen geprüft; negative Offsets, fehlende Längen und
ungültige Buffer-Indizes werden abgelehnt. Externe Buffer lassen sich dabei
gegen ihre deklarierte Länge prüfen, ohne sie herunterzuladen. Über 8 MiB
bleiben diese inneren JSON-Referenzen aus Speichergründen ungeprüft.

### 32.2.6 Accessors müssen in ihre Views passen

Die Vertex- und Indexstatistiken kamen aus `accessors[].count`, ohne zu
prüfen, ob der Accessor überhaupt auf eine vorhandene `bufferView` zeigte
oder ob genug Bytes für seine Elemente vorhanden waren. Ein Accessor für
zwei `VEC3`-Floats braucht 24 Byte; in einer 16-Byte-View konnte er trotzdem
als zwei Vertices gezählt werden.

Für Accessors mit `bufferView` prüft der Parser jetzt View-Index,
Komponententyp, Typ, Count, Offset, optionalen Stride und den daraus
berechneten Endbereich — einschließlich der Spaltenausrichtung kleiner
Matrixkomponenten. Accessors ohne Basis-View bleiben nur zulässig, wenn sie `sparse` enthalten.
Sparse-Accessor-Zählung, Index-/Werte-Views, Index-Komponententyp, Offsets,
Ausrichtung und gepackte Datenbereiche werden ebenfalls geprüft. BIN-basierte
Sparse-Indizes werden zusätzlich in begrenzten Blöcken dekodiert und müssen
streng aufsteigend sowie kleiner als die Accessor-Zählung sein. Daten aus
externen Buffer-URIs werden nicht geladen; deren Indexwerte können deshalb
nicht auf diese beiden Bedingungen geprüft werden.

### 32.2.7 JSON muss gültiges UTF-8 und strikte Syntax haben

Die GLB-JSON-Chunks wurden mit `isLenient = true` gelesen und per normalem
UTF-8-String-Konstruktor dekodiert. Dadurch konnten nicht standardkonforme
JSON-Schreibweisen (etwa unquotierte Objektschlüssel) und fehlerhafte
UTF-8-Sequenzen akzeptiert werden. Der String-Konstruktor ersetzt ungültige
Bytefolgen durch `U+FFFD`; falls der Ersatz innerhalb eines JSON-Strings lag,
blieb das Ergebnis syntaktisch parsebar und der Container wurde als gültig
analysiert.

Der Parser nutzt jetzt strikte JSON-Syntax und einen UTF-8-Decoder, der
fehlerhafte Bytefolgen zurückweist. Datei- und ByteArray-Einstieg müssen beide
`INVALID` liefern. Regressionstests decken unquotierte Schlüssel und ein
ungültiges UTF-8-Byte in einem Generator-String ab.

### 32.2.8 Meshes dürfen keine Accessor-Indizes außerhalb der Tabelle nutzen

Die Accessor-Einträge selbst wurden auf ihre Bytebereiche geprüft, aber die
Verweise aus `meshes[].primitives[]` wurden nicht mit der Accessor-Tabelle
abgeglichen. Ein Primitiv konnte etwa `attributes.POSITION: 1` referenzieren,
obwohl nur Accessor 0 existierte. Der Parser akzeptierte das GLB trotzdem als
analysiert; seine Zähler ließen dann ungültige oder fehlende Geometrie als
plausible Metadaten erscheinen.

Attribute, optionale Indizes und Morph-Target-Attribute werden jetzt auf
nichtnegative, tatsächliche JSON-Zahlen und vorhandene Accessor-Indizes geprüft.
Numerische Zeichenketten wie `"0"` gelten nicht als Indizes. Dabei wird der Index als
`Long` verglichen, bevor er in einen Array-Index umgewandelt wird, sodass auch
Überläufe großer JSON-Zahlen nicht versehentlich auf einen gültigen Eintrag
zeigen. Regressionstests prüfen alle drei Referenzarten über Datei- und
ByteArray-Einstieg.

### 32.2.9 Index-Accessors müssen skalare Integerdaten sein

Ein Primitiv konnte einen vorhandenen Accessor als `indices` referenzieren,
obwohl dieser etwa `VEC2`-Floats statt Indizes enthielt. Die reine
Bereichsprüfung reichte dafür nicht: Der Accessor war strukturell lesbar,
aber das Primitiv war nach glTF-Regeln ungültig und die Dreieckszahl wurde
auf Basis eines falschen Indexformats ermittelt.

Referenzierte Index-Accessors müssen jetzt `SCALAR` mit `UNSIGNED_BYTE`,
`UNSIGNED_SHORT` oder `UNSIGNED_INT` sein; `normalized: true` ist unzulässig.
Regressionstests weisen Float- und Vektor-Accessors als Indexdaten zurück.

### 32.2.10 Unbekannte Primitive-Modi dürfen nicht als Dreiecke gelten

`extractStats()` behandelte jeden unbekannten Modus wie den glTF-Standardmodus
`TRIANGLES`. Ein ungültiger Wert wie `mode: 7` konnte dadurch fälschlich
Dreiecke und einen analysierten Parserstatus liefern. Der Modus wird jetzt,
wenn vorhanden, auf die gültigen Enum-Werte 0 bis 6 begrenzt. Ein
Regressionstest prüft die Ablehnung über beide Parser-Einstiege.

### 32.2.11 Auch ungenutzte BufferViews brauchen gültigen Stride

`byteStride` wurde nur dann geprüft, wenn ein Basis-Accessor die View
verwendete. Eine unbenutzte View mit `byteStride: 2` blieb daher als
analysiertes JSON akzeptiert, obwohl glTF nur Strides von 4 bis 252 Byte in
Vierer-Schritten zulässt. Jede deklarierte View wird jetzt unabhängig von
Accessor-Verweisen auf diesen Bereich geprüft; ein Test deckt den bislang
ungeprüften ungenutzten Fall ab.

### 32.2.12 Primitive-Attribute müssen dieselbe Vertexzahl beschreiben

Zwar wurden Referenzen gegen die Accessor-Tabelle geprüft, aber gültige
Accessors mit unterschiedlichen `count`-Werten konnten gemeinsam in einem
Primitiv verwendet werden. Auch ein fehlendes `POSITION`-Attribut oder ein
`POSITION`-Accessor mit falschem Elementtyp blieb möglich. Ein solches
Primitiv hat keine konsistente Vertexstruktur und kann beim Laden scheitern
oder Geometrie falsch interpretieren.

Primitives mit vorhandenen Einträgen müssen jetzt `attributes.POSITION`
referenzieren; dessen Typ muss `VEC3` sein. Alle Vertexattribute sowie
Morph-Target-Attribute müssen dieselbe Anzahl wie POSITION aufweisen. Datei-
und ByteArray-Regressionstests decken Accessor-Count-Abweichungen ab. Morph-
Target-Attribute müssen außerdem `POSITION`, `NORMAL` oder `TANGENT` mit
Elementtyp `VEC3` sein.

### 32.2.13 Animationskanäle müssen auf Sampler und Accessors zeigen

`AnimationInfo` zählte einen Kanal bereits als brauchbar, wenn Zielpfad und
Zielknoten plausibel waren. Die Verknüpfung zum Sampler und dessen Input-/
Output-Accessors wurde nicht geprüft. Ein Kanal mit `sampler: 1` bei nur einem
Sampler konnte daher als animiertes Rig gemeldet werden, obwohl der Kanal
keine abspielbaren Daten referenzierte.

Der GLB-Strukturcheck prüft jetzt für jeden vorhandenen Animationskanal den
Sampler-Index, dessen Input-/Output-Accessor-Indizes und — falls angegeben —
den Zielknoten. Tests weisen einen ungültigen Sampler sowie einen fehlenden
Output-Accessor zurück.

### 32.2.14 Szenen-, Knoten- und Skin-Verweise müssen existieren

Der Parser zählte Knoten, Szenen und Skins, prüfte aber nicht, ob ihre
Verweise auf vorhandene Einträge zeigten. Ein Knoten mit `mesh: 1` bei nur
einem Mesh oder eine Szene mit Knotenindex 1 bei nur einem Knoten konnte
somit als analysiert gespeichert werden. Ungültige Skin-Joints und
Primitive-Materialindizes waren ebenfalls nicht abgesichert.

Jetzt werden vorhandene Verweise von Szenen, Knoten, Skins und Primitives
gegen die jeweiligen Tabellen geprüft. Der Node-Graph muss außerdem ein
azyklischer Wald ohne mehrfach parentierte Knoten sein; Szenenwurzeln dürfen
keine Kindknoten sein. Die Zyklenerkennung nutzt einen iterativen
Topologie-Durchlauf statt Rekursion, damit tiefe Eingaben keinen Stack-Overflow
auslösen. Falls `inverseBindMatrices` angegeben ist, muss es auf einen
FLOAT-MAT4-Accessor mit genau einem Eintrag pro Joint zeigen.
Regressionstests decken ungültige Mesh-, Szenen- und Joint-Indizes, Zyklen
und Mehrfach-Eltern ab.

### 32.2.15 Bilder, Texturen und Materialverweise müssen auflösbar sein

Auch die Render-Verweise zwischen `images`, `textures`, `samplers` und den
Kern-Materialfeldern wurden nicht geprüft. Ein Textureintrag konnte auf ein
nicht vorhandenes Bild oder einen nicht vorhandenen Sampler zeigen; ein
Material wiederum auf einen ungültigen Textureindex. Solche GLBs ließen sich
parsen, konnten ihre Texturen aber nicht laden.

Bilder müssen jetzt genau eine Quelle (`uri` oder `bufferView`) angeben;
BufferView-Bilder brauchen einen gültigen View-Index und einen MIME-Typ.
Texture-Quellen, Sampler und die Kern-Texturinfos für PBR, Normalen,
Occlusion und Emission werden gegen ihre jeweiligen Tabellen geprüft.
Regressionstests decken ungültige Quell-, Sampler-, Material- und Bild-Views ab.

### 32.2.16 Nur der erste GLB-Buffer darf eingebettet sein

Im GLB darf nur `buffers[0]` ohne `uri` auf den BIN-Chunk verweisen. Weitere
Buffer müssen eine eigene URI angeben. Der Parser prüfte bisher nur Buffer 0;
ein zweiter Buffer ohne URI wurde selbst dann akzeptiert, wenn eine View auf
Daten zeigte, die keine Quelle hatten.

Alle nachfolgenden Buffer brauchen jetzt eine nichtleere URI. Ein Regressionstest
weist die fehlende URI zurück und erhält den Fall mit gültigem externem Buffer.

### 32.2.17 `normalized` ist nur für Integer-Accessors gültig

`accessor.normalized` wurde beim Prüfen des Bytebereichs ignoriert. Damit
konnte zum Beispiel ein FLOAT-Accessor mit `normalized: true` als analysiert
gelten, obwohl Normalisierung nur für die kleinen Integer-Komponententypen
zulässig ist. Der Parser akzeptiert `normalized: true` nur bei BYTE, UBYTE,
SHORT und USHORT; der Wert muss ein echtes JSON-Boolean sein. Regressionstests
weisen FLOAT und einen String-Wert zurück und erhalten den gültigen UBYTE-Fall.

### 32.2.18 Mesh-Attribute brauchen den passenden Elementtyp

Der Parser prüfte, dass Attribut-Accessors existieren und gleich viele Elemente
haben, nicht aber, ob ihre Typen zur glTF-Semantik passen. Ein `NORMAL` als
`SCALAR`, ein `TEXCOORD_0` als `VEC3` oder `JOINTS_0` als `VEC3` konnte deshalb
als analysiert gelten.

Die bekannten Semantiken werden jetzt auf ihre vorgeschriebenen Typen geprüft:
`POSITION`/`NORMAL` als `VEC3`, `TANGENT`/`JOINTS_n`/`WEIGHTS_n` als `VEC4`,
`TEXCOORD_n` als `VEC2` und `COLOR_n` als `VEC3` oder `VEC4`. Regressionstests
decken falsche Typen und einen nichtnumerischen Semantic-Index ab. Ergänzend
müssen Primitive-Index-Accessors `normalized` weglassen oder auf `false` setzen;
`normalized: true` ist auch bei einem zulässigen Integer-Indextyp ungültig.

### 32.2.19 Sparse-Accessor-Indizes müssen sortiert und im Bereich sein

Der Parser prüfte bisher nur Sparse-Count sowie die Grenzen und Ausrichtung
der Index- und Wertebereiche. Die tatsächlichen Indexwerte in einer BIN-View
wurden nicht dekodiert. Damit konnten wiederholte oder absteigende Sparse-
Indizes sowie Werte außerhalb des Accessors als gültig gelten.

Für Sparse-Indizes, die in `buffers[0]` und damit im GLB-BIN-Chunk liegen,
werden die erlaubten UBYTE-, USHORT- und UINT-Werte jetzt blockweise gelesen.
Sie müssen streng aufsteigend und kleiner als `accessor.count` sein. Die
Blockgröße ist begrenzt, sodass die Prüfung nicht die gesamte Sparse-Liste in
den Heap laden muss. Externe URI-Buffer werden nicht heruntergeladen; bei ihnen
bleiben die Indexwerte ungeprüft, während Referenzen und Bytebereiche weiterhin
validiert werden. Regressionstests prüfen Reihenfolge, Grenzen und alle drei
Integerbreiten über beide Parser-Einstiege.

### 32.2.20 Morph-Target-Semantiken und Elementtypen einschränken

Die Accessor-Prüfung stellte bei Morph-Targets bisher nur sicher, dass die
Referenzen existieren und dieselbe Elementzahl wie `POSITION` haben. Dadurch
waren fachfremde Semantiken wie `TEXCOORD_0` sowie `NORMAL`- oder
`TANGENT`-Accessors mit `VEC4` als Morph-Delta möglich. Der Parser akzeptiert
jetzt nur `POSITION`, `NORMAL` und `TANGENT` mit `VEC3`; für `TANGENT` enthält das
Morph-Delta nur die XYZ-Komponenten. Dabei darf die optionale Erweiterung
`KHR_mesh_quantization` nicht versehentlich zu einer Regression führen: Sie
fügt Morph-Targets `TEXCOORD_n` als `VEC2` mit BYTE/SHORT-Komponenten hinzu.
Der Parser akzeptiert diese nur, wenn die Erweiterung in
`extensionsRequired` steht, und prüft die dort erlaubten Komponenten- und
`normalized`-Regeln auch für quantisierte Positionen, Normalen und Tangenten.
Regressionstests prüfen Core-Semantiken, gültige quantisierte UV-/Normalen-
Deltas, eine UV-Semantik ohne erforderliche Erweiterung sowie falsche Typen.

Quelle: KhronosGroup/glTF, `KHR_mesh_quantization`-Spezifikation —
https://github.com/KhronosGroup/glTF/blob/main/extensions/2.0/Khronos/KHR_mesh_quantization/README.md

### 32.2.21 Primitive-Indizes müssen gültige Vertexreferenzen sein

Die Prüfung verlangte bereits einen nicht normalisierten `SCALAR`-Accessor
mit UBYTE, USHORT oder UINT. Sie las aber die Indexwerte selbst nicht. Damit
konnten Werte außerhalb der Vertex-Accessors oder der jeweilige Maximalwert
des Index-Komponententyps als gültiges Modell erscheinen. Außerdem sind für
direkte Primitive-Index-Views `byteStride` unzulässig; ein vorhandenes `target`
muss `ELEMENT_ARRAY_BUFFER` sein.

Indexwerte aus dem GLB-BIN-Chunk werden jetzt blockweise dekodiert. Jeder Wert
muss kleiner als `POSITION.count` und ungleich dem maximalen UBYTE-, USHORT-
oder UINT-Wert sein. Direkte Index-Views dürfen keinen Stride haben; ihr
`target` darf fehlen oder `34963` sein. Externe URI-Buffer werden nicht
heruntergeladen, daher bleiben deren Indexwerte ungeprüft; Referenzen und
Bytebereiche werden weiterhin geprüft. Tests decken alle drei Integerbreiten,
Ungültigwerte, Stride und Target über beide Parser-Einstiege ab.

Quelle: KhronosGroup/glTF 2.0, Abschnitte „Vertex Attributes“ und „Topology
and Connectivity“ —
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc

### 32.2.22 Mesh-Attribute brauchen semantisch passende Komponententypen

Bisher wurden bei Mesh-Attributen nur Accessor-Elementtypen geprüft. So
konnten beispielsweise FLOAT-`JOINTS_0`, nicht normalisierte UBYTE-
`TEXCOORD_0` oder signierte Integer-`COLOR_0` ohne passende Erweiterung als
gültig gelten. Die Indexsyntax wurde ebenfalls nur auf Ziffern geprüft;
führende Nullen, mehr als neun Stellen und Lücken zwischen Indizes blieben
möglich.

Der Parser validiert jetzt für bekannte Core-Semantiken auch Komponententyp
und `normalized`: etwa FLOAT für POSITION/NORMAL/TANGENT, UBYTE/USHORT für
JOINTS sowie die normalisierten Core-Formate für COLOR, TEXCOORD und WEIGHTS.
Die zusätzlich von `KHR_mesh_quantization` erlaubten Formen werden nur bei
required Extension akzeptiert. Indizes müssen kanonisch von 0 bis höchstens
999999999 geschrieben sein; vorhandene Indizes derselben Semantic-Familie
müssen lückenlos bei 0 beginnen. `JOINTS_n` und `WEIGHTS_n` müssen für jeden
Index außerdem gemeinsam vorhanden sein.

Regressionstests decken ungültige Core-Formate, gültige normalisierte Daten,
quantisierte Normalen/UVs, führende Nullen, überlange Indizes, fehlende
Skinning-Partner, Lücken und lückenlose Mehrfach-UVs ab.

Quellen: KhronosGroup/glTF 2.0, Abschnitt „Vertex Attributes“ —
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc
und KhronosGroup/glTF, `KHR_mesh_quantization` —
https://github.com/KhronosGroup/glTF/blob/main/extensions/2.0/Khronos/KHR_mesh_quantization/README.md

### 32.3 Die Dauer war der Endzeitpunkt

```kotlin
val max = (accessor["max"] as? JsonArray)?.firstOrNull()
return max?.contentOrNull?.toDoubleOrNull()
```

Der Input-Accessor einer Animation enthält **Zeitstempel**. Sein `max` ist
der letzte Zeitstempel — nicht die Dauer. Eine Animation von t=5 s bis
t=8 s ist 3 s lang; die App zeigte 8 s.

Die Spec verlangt aufsteigende Zeiten, aber keinen Startpunkt bei 0. Der
Fehler fällt nur bei Animationen auf, die nicht bei 0 beginnen — und das
sind genau die, die aus einer Teilmenge einer größeren Animation
exportiert wurden.

### 32.4 Die Datei log

`max` ist ein Feld aus der Datei. Es wurde ungeprüft übernommen — stand
dort `1e9`, zeigte die Detailansicht **„277778 Stunden"**. Stand dort ein
Wert kleiner als `min`, war die Dauer negativ.

Ein Wert außerhalb des Plausiblen ist kein Messwert, sondern ein
fehlender. Die Grenze liegt bei sechs Stunden: nicht weil es so etwas
nicht gibt, sondern weil ein Animationszyklus in einem Betrachter nie so
lang ist und ein größerer Wert in aller Regel ein Einheiten- oder
Datenfehler ist. Dann ist „unbekannt" die ehrliche Antwort — eine
erfundene Zahl ist schlechter als keine.

### 32.5 Die Regel dahinter

Beide Teile dieses Kapitels haben dieselbe Form: **Ein Wert, der
plausibel aussieht, wird nicht geprüft.** Ein `Int`, der hochgezählt wird,
sieht richtig aus. Ein `Double` aus der Datei sieht wie eine Messung aus.
Beides stimmt nur unter Bedingungen, die niemand aufgeschrieben hatte —
keine Parallelität, und eine Datei, die die Wahrheit sagt.

Die Gegenmaßnahmen sind entsprechend altmodisch: Atomare Operationen für
geteilten Zustand, Grenzen für wachsende Listen, Plausibilitätsprüfung für
Werte von außen.

### 32.6 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Zustandsupdates in `JsBridge` | 6 × read-modify-write | atomar über `update` |
| Signaturliste in `hooks.js` | ohne Grenze | 20 000, dann geleert |
| Animationsdauer | Endzeitpunkt, ungeprüft | Spanne, plausibilitätsgeprüft |
| JS-Tests | 50 | 51 |
| Kotlin-Tests | 630 | (siehe CI) |

---

## 33. Der Content-Type ist eine Behauptung

### 33.1 Was im Kopf der Antwort steht

Bevor eine Antwort als Modell in der Bibliothek landet, prüft
`ModelVerdict.check` drei Dinge: den Anfang der Bytes, die Endung der URL
und den `Content-Type`. Die Reihenfolge dieser drei entscheidet, welche
Antwort durchkommt.

Sie stand so: HTML-Prüfung, dann **Ablehnung nach Content-Type**, dann die
Signatur der Bytes, dann die Endung. Ein echter GLB, ausgeliefert mit
`Content-Type: image/png`, wurde damit verworfen — nicht weil er kein
Modell war, sondern weil der Server etwas Falsches über ihn behauptet
hatte.

### 33.2 Wie oft das vorkommt

Häufig genug, um es ernst zu nehmen. Der `Content-Type` kommt aus einer
Tabelle im Server, aus der Endung der Datei oder aus dem, was ein CDN
geraten hat. Für `.glb` steht in vielen Tabellen nichts, und dann wird
`application/octet-stream` gesetzt — harmlos, weil der Filter das
durchließt. Es gibt aber auch Server, die statische Dateien pauschal als
`image/png` ausliefern, und Reverse-Proxys, die den Typ der letzten Datei
in der Kette weiterreichen. Die Datei ist in allen Fällen dieselbe.

### 33.3 Die Bytes sind die Datei

Ein GLB beginnt mit den vier Bytes `glTF`, ein PNG mit den acht Bytes
`\x89PNG\r\n\x1a\n`. Die eine Angabe ist nachprüfbar, die andere
behauptet. Wenn beide sich widersprechen, gewinnt die nachprüfbare.

Nach der Umstellung gilt: erst die Signatur der Bytes. Ist sie da, ist die
Antwort ein Modell — unabhängig davon, was der Server behauptet. Erst wenn
die Bytes nichts Erkennbares sagen, greift die Content-Type-Ablehnung
(Skripte, Stylesheets, Bilder, Fonts, Medien), und danach die Endung.

### 33.4 Was dabei nicht aufgeweicht wird

Die Umstellung verschiebt nur eine Grenze, sie öffnet keine. Ein Bild
bleibt ein Bild: ein PNG mit `Content-Type: image/png` wird weiterhin
abgelehnt, weil seine Bytes nicht als Modell erkennbar sind und der Typ
den Befund bestätigt. Auch HTML bleibt vorn — eine Anmeldeseite mit
`Content-Type: image/png` fällt weiterhin über die HTML-Prüfung heraus,
und zwar bevor irgendetwas anderes gefragt wird.

Bewusst festgehalten ist der Fall „PNG, Endung `.glb`, Typ
`application/octet-stream`": Er wird angenommen. Das ist die Regel, keine
Lücke — ein CDN, das Modelle ohne Typ ausliefert, gibt es, einen Viewer,
der seine Texturen als `.glb` ausliefert, nicht.

### 33.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| GLB mit falschem Content-Type | verworfen | angenommen |
| PNG mit `image/png` | verworfen | verworfen |
| HTML mit `image/png` | verworfen | verworfen |
| Tests für die Reihenfolge | keine | 8 |

## 34. Ein laufender Export ist nicht veraltet

### 34.1 Wann aufgeräumt wird

`SceneExportStore` hält laufende Exporte in einer Map. Jeder Auftrag hält
eine Datei offen. Bricht die Seite ab, ohne `finishSceneExport` zu rufen,
bleibt beides liegen. Deshalb räumt `pruneStale` beim Start des nächsten
Exports auf: alles, was älter ist als zehn Minuten, wird geschlossen und
gelöscht.

### 34.2 Das Alter ist die falsche Größe

Gemessen wurde ab `startedAt`. Ein Export, der elf Minuten läuft und dabei
regelmäßig Chunks schickt, war damit „veraltet" — und wurde mitten im
Schreiben gelöscht. Die Folge: alle weiteren Chunks gingen ins Leere,
`append` antwortete „Auftrag unbekannt", und am Ende fehlte die Datei.

Ein großer Export braucht seine Zeit. Zehn Minuten können für ein Modell
mit vier 8K-Texturen und dichter Geometrie knapp sein, wenn das Gerät
gleichzeitig dekodiert. Die Frist ist kein Qualitätsmaß, sie soll nur
Tote aufsammeln.

### 34.3 Untätigkeit statt Alter

Der Auftrag merkt sich jetzt den letzten Schreibvorgang
(`lastWriteAt`), und aufgeräumt wird nach dessen Alter. Ein Export, der
arbeitet, ist nicht veraltet — egal wie alt er ist. Veraltet ist, was
nichts mehr schreibt.

Der Unterschied ist nur eine Zeile, aber es ist derselbe Typ Fehler wie in
Kapitel 32: Eine Größe, die plausibel aussieht, misst nicht das, was sie
messen soll. Das Startdatum ist der nächstliegende Zeitstempel, nicht der
richtige.

### 34.4 Eine Grenze, die doppelt vergeben wurde

`append` prüft die Gesamtgrenze über `totalWrittenBytes()` — die Summe
über alle Aufträge, gelesen **ohne** den Lock des fremden Auftrags.
`written` war zudem nicht `@Volatile`. Zwei parallel laufende Exporte
konnten den Stand des anderen als veraltet lesen und dieselbe freie
Restmenge beide für sich beanspruchen; die Gesamtgrenze wurde dann
überschritten.

Gelöst durch `@Volatile` auf `written`. Die Grenzprüfung liest bewusst
ohne Lock — sie soll die Größenordnung kennen, nicht byte-genau sein; ein
Lock über alle Aufträge würde `append` gegeneinander serialisieren. Aber
ein dauerhaft als 0 gesehener Wert ist kein Schnappschuss, sondern ein
Fehler.

### 34.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Aufräumkriterium | Alter ab Start | Untätigkeit seit letztem Chunk |
| `written` im Auftrag | ohne `@Volatile` | `@Volatile` |
| laufender Export > 10 min | gelöscht | bleibt |
| Tests für beide Fälle | keiner | 2 |
| Uhr im Store | `System` fest verdrahtet | als Parameter, in Tests ersetzbar |

Der erste Test für diese Änderung war falsch herum: Er stellte einen
Auftrag ein, der seit zwei Minuten nicht mehr schrieb, und erwartete, dass
er die Frist von einer Minute überlebt. Er hätte also genau das
Bestehenbleiben verlangt, das den Fehler ausmacht. Aufgefallen ist das
erst im CI, nicht beim Schreiben.

Der Grund war die Not: Ohne eine steuerbare Zeit blieb nur, Zeitstempel
über Reflexion zu fälschen — und dabei verliert man das Gefühl dafür, was
der Test eigentlich behauptet. Jetzt bekommt der Store seine Uhr als
Parameter. Die Tests stellen die Zeit vor, statt sie zu fälschen.

## 35. Eine Prüfung außerhalb des Locks ist keine Prüfung

### 35.1 Was `onDetectedModel` tut

Jedes erkannte Modell — aus dem Netzwerk, aus dem DOM-Scan, aus einem
Hook — landet über `onDetectedModel` im Erkannt-Panel. Die Methode prüft,
ob die URL schon drin ist, und trägt sie sonst ein. Die Prüfung verhindert,
dass dasselbe Modell mehrfach erscheint, wenn drei Quellen es gleichzeitig
melden; das ist der Normalfall, nicht die Ausnahme.

Sie stand so:

```
val existing = _detected.value
if (existing.any { … }) return
_detected.value = existing + neu
```

Lesen, Prüfen, Schreiben — drei Schritte, kein Lock dazwischen.

### 35.2 Was schiefgeht

Zwei Aufrufe kurz hintereinander lesen denselben Stand. Beide finden ihre
URL nicht, beide schreiben. Der zweite Schreibvorgang geht von `existing`
aus, das den Eintrag des ersten nicht enthält — und überschreibt ihn.

Das Modell, das zuerst erkannt wurde, ist damit **weg**. Es liegt in der
Liste der Bytes, es hätte gespeichert werden können, aber das Panel zeigt
es nicht mehr. Bei gleicher URL entstehen umgekehrt zwei Einträge, weil
beide Prüfungen ins Leere liefen.

Dass das in der Praxis auftritt, liegt an den Quellen: Ein Modell wird oft
gleichzeitig vom Netzwerk-Hook und vom DOM-Scan gemeldet, und ein Viewer
mit mehreren Frames hat mehrere JS-Kontexte.

### 35.3 Die Prüfung gehört in die Lambda

`MutableStateFlow.update` wiederholt die Änderung, bis sie greift. Der
Witz ist aber nicht das Wiederholen, sondern dass die Lambda den
**aktuellen** Stand sieht. Deshalb muss die Dublettenprüfung mit hinein:

```
_detected.update { existing ->
    if (existing.any { it.normalizedKey == key }) existing
    else existing + DetectedModel(url, fmt, source)
}
```

Steht die Prüfung davor und nur das Schreiben in der Lambda, ist nichts
gewonnen — dann entscheidet weiter ein Schnappschuss. Genau das prüft der
Test: nicht „benutzt `update`", sondern „prüft innerhalb von `update`".

### 35.4 Dieselbe Form, dritter Fall

Kapitel 32 zeigte das verlorene Inkrement, Kapitel 34 die falsche
Zeitspanne, dieses Kapitel die Prüfung auf einem Schnappschuss. Alle drei
sind derselbe Fehler in verschiedener Kleidung: **Es gibt einen Moment, in
dem der Zustand gelesen wird und ein anderer, in dem er geschrieben wird,
und niemand hält die beiden zusammen.**

Die Reparatur ist jedes Mal gleich klein. Sie zu finden ist die Arbeit.

### 35.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Dublettenprüfung in `onDetectedModel` | auf Schnappschuss | in der `update`-Lambda |
| `clearDetected` | `value = emptyList()` | `update` |
| gleichzeitige Meldung zweier Quellen | ein Modell ging verloren | beide bleiben |
| Test auf „Prüfung in der Lambda" | keiner | 1 |

## 36. Prüfen und Verbrauchen müssen ein Schritt sein

### 36.1 Was das Kontingent schützt

`getDecoderAsset` liefert der Seite die Draco- und Basis-Dekoder der App —
rund 770 KB, die niemand von außen auslesen soll. Deshalb gibt es ein
Kontingent: höchstens acht Abrufe pro Seitenaufruf, und nur, wenn der
Browser den Entpack-Job geöffnet hat. `decode_glb.js` fragt sie einmalig
ab; das Kontingent deckt Sonderfälle ab.

### 36.2 Zwei Schritte, ein Fenster

Die Prüfung stand so:

```
if (!BridgeTrust.consumeGrant(decoderAssetsGranted.get(), limit)) return false
decoderAssetsGranted.incrementAndGet()
```

`consumeGrant` prüft `used < limit`, verbraucht aber nichts. Das Erhöhen
kommt eine Zeile später. `shouldInterceptRequest` läuft auf einem
Hintergrund-Thread und kann eine Seite mit mehreren Abrufen gleichzeitig
befragen; alle lesen dasselbe `used`, alle bestehen die Prüfung.

Mit einem Kontingent von eins und zwei gleichzeitigen Anfragen gehen beide
durch — der Zähler steht danach auf zwei. Belegt ist das nicht durch einen
echten Thread-Test, sondern durch die Struktur: Zwei Schritte, zwischen
denen der Zustand gelesen und geschrieben wird, haben ein Fenster. Ob es
in der Praxis getroffen wird, hängt vom Timing ab; dass es existiert,
nicht.

### 36.3 `getAndIncrement`

Ein Zähler, der seinen alten Wert zurückgibt und dabei atomar erhöht, macht
aus zwei Schritten einen:

```
fun takeGrant(counter: AtomicInteger, limit: Int): Boolean =
    counter.getAndIncrement() < limit
```

Die Entscheidung fällt auf einem Wert, den kein anderer Thread mehr ändern
kann. Ein verbrauchtes Kontingent bleibt verbraucht, auch wenn der Abruf
danach scheitert — das ist gewollt: Das Kontingent zählt Versuche, nicht
Erfolge.

`consumeGrant` ist entfallen. Es hatte keinen Aufrufer mehr; eine Funktion,
die nur prüft und nichts verbraucht, ist genau die Falle, die hier
zugeschnappt ist.

### 36.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Kontingent | prüfen, dann erhöhen | `getAndIncrement` |
| zwei gleichzeitige Abrufe bei Kontingent 1 | beide erlaubt | einer |
| `consumeGrant` | öffentlich, prüft nur | entfernt |
| Tests | 3 | 4 (einer mit 8 Threads) |

## 37. Zwei Meldungen, ein Objekt

### 37.1 Warum es zwei Meldungen sind

Was eine Szene enthielt, bevor exportiert wurde, kommt in zwei Schritten aus
der Seite. `setExportExpectation` meldet Animation und Rigging — das weiß
der Viewer sofort. `setExportContent` und `setExportSceneContent` melden
Material, Texturen, Morph Targets sowie Lichter, Kameras und Metadaten —
das weiß er erst, wenn er die Szene durchlaufen hat.

Drei Meldungen, ein Eintrag. Jede ergänzt nur ihre Felder.

### 37.2 Der Fehler im Ergänzen

Ergänzt wurde so:

```
val existing = entries[jobId] ?: return false
entries[jobId] = existing.copy(expected = existing.expected.copy(…))
```

Lesen, kopieren, zurückschreiben — und das Zurückschreiben enthält **alle**
Felder, auch die, die dieser Aufruf gar nicht kennt. Die drei Meldungen
kommen als Brückenaufrufe in rascher Folge; kommen zwei davon ins Gehege,
schreibt die zweite auf dem Stand von vor der ersten und löscht deren
Felder.

Nachgestellt: `augment` und `augmentScene` lesen denselben Eintrag,
`augmentScene` schreibt zuerst, `augment` schreibt danach seinen
Schnappschuss — die Licht- und Kameraangabe ist weg. Die Treueprüfung hat
für diese Felder dann nichts mehr zu vergleichen und meldet keinen Verlust.
Ein Fehler, der sich als „alles in Ordnung" tarnt, ist der schlimmste Fall:
Der Export ist unvollständig, und niemand sagt es.

### 37.3 `compute`

`ConcurrentHashMap.compute` führt Lesen und Schreiben unter dem Lock des
Eintrags aus. Die Änderung sieht damit garantiert den aktuellen Stand — die
Felder der anderen Meldung bleiben stehen.

`prune` hat dieselbe Form gehabt: ein Schnappschuss aus `filterValues`,
danach einzelne `remove`-Aufrufe. Das konnte einen Eintrag löschen, der
inzwischen erneuert worden war. Jetzt wird je Eintrag atomar entfernt
(`remove(key, entry)` — nur wenn der Eintrag noch derselbe ist).

### 37.4 Was daran systematisch ist

Kapitel 32, 35 und dieses hier sind derselbe Fehler in drei Formen: ein
Zustand, der gelesen und später geschrieben wird, ohne dass beide Schritte
zusammengehalten werden. Bei einem Zähler verliert man ein Inkrement, bei
einer Prüfung einen Eintrag, bei einem Objekt Felder. Die Reparatur ist
immer dieselbe: den Lese- und Schreibschritt in eine Operation legen, die
den aktuellen Stand sieht.

### 37.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `augment` / `augmentScene` | lesen, kopieren, schreiben | `compute` |
| `prune` | Schnappschuss + `remove` | `remove(key, entry)` |
| zwei gleichzeitige Meldungen | Felder gingen verloren | beide bleiben |
| Tests | 6 | 8 |

## 38. Wer zuhört, muss vorher da sein

### 38.1 Der Ablauf beim Entpacken

Ein komprimiertes Modell (Draco, Meshopt, Basis) wird im WebView entpackt,
weil dort die Dekoder liegen. Die App übergibt die Datei als Base64, das
JS-Skript meldet über die Brücke zurück, ob es geklappt hat. Dazwischen
liegt ein Warten: `awaitDecodeResult(jobId)`.

Die Reihenfolge stand so: Auftrag im WebView starten, auf den Startbefehl
warten, **dann** den Wartenden eintragen.

### 38.2 Was in dem Fenster passiert

Ist die Datei klein oder liegt sie schon im Cache, kann das JS-Skript noch
im selben Task fertig werden und `onDecodeFinished` aufrufen, bevor der
Aufrufer sich eingetragen hat. `signalDecode` sucht dann den Wartenden,
findet keinen und tut — nichts. Die Antwort ist weg.

Der Aufrufer wartet danach bis zum Zeitlimit auf ein Ergebnis, das längst
da war. Nachgestellt mit demselben Ablauf: Antwort vor dem Eintragen →
`TIMEOUT`. Der Nutzer sieht „Zeitüberschreitung beim Entpacken", obwohl das
Modell entpackt und gespeichert ist.

### 38.3 Der Start als Lambda

`awaitDecodeResult(jobId, start)` trägt zuerst ein und ruft dann `start()`.
Ein Ergebnis kann damit nicht mehr vorbeikommen, bevor jemand zuhört.

Beim Aufräumen wird jetzt `remove(jobId, waiter)` benutzt statt `remove(jobId)`:
Sonst könnte ein zweiter Auftrag, der dieselbe `jobId` benutzt, den
Wartenden des ersten entfernen.

### 38.4 Warum hier kein echter Nebenläufigkeitstest steht

Ein Unit-Test dafür bräuchte ein WebView und ein Repository — beides gibt es
im Test nicht, und ein Ersatz würde nur den Ersatz prüfen. Geprüft wird
deshalb die Reihenfolge im Quelltext: Eintragen vor Start. Der Test ist
gegen die alte und die neue Fassung gegengeprüft: alt meldet Fehler, neu
nicht.

Das ist schwächer als ein Verhaltenstest, und das steht hier so. Es ist
stärker als nichts: Die alte Fassung kann nicht zurückkommen, ohne dass der
Test rot wird.

### 38.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Wartender eintragen | nach dem Start | vor dem Start |
| sofortige Antwort | verloren → Zeitüberschreitung | wird empfangen |
| Aufräumen | `remove(jobId)` | `remove(jobId, waiter)` |
| Test | keiner | 2 (Quelltext-Wächter) |

## 39. Auch eine Obergrenze braucht ein Schloss

### 39.1 Die Grenze

`SceneExportStore.begin` lässt höchstens vier Exporte gleichzeitig zu. Der
Grund ist handfest: Jeder Auftrag hält eine `FileOutputStream` offen. Mehr
parallel heißt mehr offene Dateien, mehr Speicher und ein Gerät, das
gleichzeitig vier große GLBs schreibt.

Geprüft wurde `jobs.size >= maxParallel`, eingetragen wurde danach:

```
if (jobs.size >= maxParallel) { … return null }
val job = Job(…)
jobs[jobId] = job
```

### 39.2 Zwei Aufrufe, ein Stand

Die Methode ist eine `@JavascriptInterface`-Methode. Sie darf aus mehreren
Kontexten gleichzeitig kommen — ein Viewer mit mehreren Frames, ein Worker,
eine Seite, die zwei Exporte anstößt. Zwei Aufrufe, die zwischen Prüfung und
Eintrag liegen, sehen denselben `size` und werden beide angenommen.

Nachgestellt mit zwölf Aufträgen und einer Grenze von vier: alle zwölf
lesen `size = 0` und kommen durch. Nach der Reparatur sind es genau vier.

Die Folge im Betrieb ist nicht nur ein vollerer Speicher: Bei fünf offenen
Dateien und vier vorgesehenen ist die Grenze wirkungslos, und auf Geräten
mit knappem Dateideskriptor-Kontingent schlägt das Öffnen der fünften fehl —
mit einer Ausnahme mitten im Export.

### 39.3 Das Schloss liegt nur um die Strecke

Der Lock umschließt Prüfung **und** Eintrag, nicht das Schreiben. Das ist
wichtig: `append` läuft für jeden Chunk, und ein Lock über alle Aufträge
würde die Exporte gegeneinander serialisieren. Die kritische Strecke ist
hier nur eine Map-Größe und ein Eintrag — sie ist im Vergleich zum Schreiben
verschwindend kurz.

Zusätzlich wird der Dateiname jetzt aus derselben Uhr gebildet wie die
Zeitstempel (`clock()` statt `System.currentTimeMillis()`), damit Tests mit
vorgestellter Zeit auch eindeutige Namen bekommen.

### 39.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Grenze in `begin` | `size` prüfen, dann eintragen | unter einem Lock |
| zwölf Aufrufe, Grenze vier | zwölf angenommen | vier |
| Test | keiner | 1 (zwölf Threads, Latch) |

## 40. Ergebnis der Achse „Nebenläufigkeit und Ablaufsteuerung"

Runden 31 bis 39 haben neun Fehler derselben Familie gefunden. Sie sehen
verschieden aus, sind aber **ein** Fehler: Ein Zustand wird gelesen und
später geschrieben, und zwischen beiden Schritten kann ein anderer Schreiber
dasselbe tun.

| Kapitel | Stelle | Folge im Betrieb |
|---|---|---|
| 32 | `JsBridge`: sechs Zähler und Listen | Modell gespeichert, aber nicht gemeldet; kein Vorschaubild |
| 32 | `hooks.js`: Signaturliste ohne Grenze | WebView-Speicher wächst über die Sitzung |
| 32 | `accessorDuration` | Animation zeigt Endzeitpunkt statt Dauer |
| 33 | `ModelVerdict` | echter GLB mit falschem Content-Type verworfen |
| 34 | `SceneExportStore.pruneStale` | laufender Export nach zehn Minuten gelöscht |
| 35 | `onDetectedModel` | gleichzeitig erkanntes Modell verschwindet aus dem Panel |
| 36 | `takeGrant` | Dekoder-Kontingent überschritten |
| 37 | `ExportExpectations` | Inhaltsmeldungen löschen sich gegenseitig |
| 38 | `awaitDecodeResult` | Erfolg wird als Zeitüberschreitung gemeldet |
| 39 | `begin` | Parallelgrenze wirkungslos |

Vier davon (33, 34, 38, 39) hätten in der Oberfläche als Fehlermeldung
gestanden, die etwas Falsches behauptet: „Zeitüberschreitung", obwohl der
Export fertig war; „kein Modell", obwohl die Datei in Ordnung war. Genau
das ist bei einer App, die Modelle **exakt** extrahieren soll, der
teuerste Fall: Der Nutzer sucht den Fehler beim Viewer statt bei der App.

### 40.1 Die Regel

Für jeden geteilten Zustand gilt: **Lesen und Schreiben in einer Operation,
die den aktuellen Stand sieht.**

- `MutableStateFlow.update` statt `value = value + 1`.
- `compute` statt lesen-kopieren-schreiben.
- `getAndIncrement` statt prüfen-dann-erhöhen.
- Ein Lock um Prüfung und Eintrag, nicht um das Schreiben.
- Und wo Kohärenz nicht nötig ist (die Gesamtgröße über alle Exporte):
  `@Volatile` plus ein Kommentar, der sagt, dass es ein Schnappschuss ist.

Dazu zwei Regeln, die nichts mit Nebenläufigkeit zu tun haben, aber in
dieser Achse zweimal gegriffen haben: **Zeit messen, was gemeint ist**
(Untätigkeit statt Alter, Spanne statt Endpunkt) und **Bytes vor
Behauptungen** (die Datei sagt, was sie ist; der Content-Type nicht).

### 40.2 Was bewusst offen bleibt

`entries[jobId] = Entry(…)` in `register` ist kein Lesen-Schreiben, sondern
das Setzen eines vollständigen Objekts — kein Befund. `totalWrittenBytes`
liest ohne globalen Lock; das ist dokumentiert und für eine Grenzprüfung
ausreichend. Beides ist geprüft und so gelassen worden.

## 41. Eine Prüfung, die nur eine Engine kennt

### 41.1 Zwei Wege, ein Export

ThreeD exportiert eine Szene auf zwei Wegen: über den three.js-`GLTFExporter`
und über `BABYLON.GLTF2Export`. Beide schreiben GLB, beide werden von
derselben `ExportFidelity`-Prüfung begutachtet.

Was die Prüfung vergleichen kann, weiß sie nur, weil die Seite es **vor**
dem Export meldet: `setExportExpectation` (Animation, Rigging),
`setExportContent` (Material, Texturen, Morphs) und
`setExportSceneContent` (Lichter, Kameras, Metadaten).

### 41.2 Die Lücke

Der three.js-Pfad meldet alle drei. Der Babylon-Pfad meldete die ersten
beiden — `setExportSceneContent` rief er nie.

Die Folge ist nicht „weniger Prüfung", sondern **keine**: `hadLights`,
`hadCameras` und `hadMetadata` blieben `null`, und `ExportFidelity` wertet
nur `== true` als Erwartung. Eine Babylon-Szene, die sämtliche Materialien
und sämtliche Lichter verliert, wird als `Kept` gemeldet. Nachgestellt:

```
three.js meldet -> [Material, Texturen, Lichter, Kameras, Metadaten]
babylon  meldet -> KEIN BEFUND (NothingToCheck)
```

Derselbe Verlust, zwei Aussagen. Das ist der Fall, den diese App am
wenigsten machen darf: Sie behauptet Vollständigkeit und hat nicht
hingesehen.

### 41.3 Was Babylon zählt

- **Lichter**: `scene.lights` — Babylon schreibt sie als
  `KHR_lights_punctual`.
- **Kameras**: `scene.cameras`.
- **Metadaten**: `metadata` oder `extras` an einem Knoten, und nur wenn das
  Objekt **nicht leer** ist. Ein leeres `metadata`-Objekt ist keine Angabe —
  sonst meldete jeder Viewer Metadaten, die keine sind, und die Prüfung
  schlüge bei jedem Export an.

Geprüft wird an Meshes **und** `transformNodes`: Eine leere Gruppe mit
Metadaten ist ein Knoten, den der Exporter mitschreibt.

### 41.4 Stand

| Prüfung | three.js | Babylon (vorher) | Babylon (jetzt) |
|---|---|---|---|
| Animation, Rigging | ja | ja | ja |
| Material, Texturen, Morphs | ja | ja | ja |
| Lichter, Kameras, Metadaten | ja | **nein** | ja |
| Verlust wird gemeldet | ja | **nein** | ja |

Fünf JS-Tests, davon einer als Gegenprobe (leere Szene meldet `false`, nicht
`true`) und einer für den Randfall „leeres `metadata`-Objekt".

### 41.5 Die Regel

Eine Prüfung ist nur so gut wie die Auskunft, die sie bekommt. Wenn zwei
Pfade dieselbe Prüfung füttern, müssen beide dasselbe melden — sonst prüft
der eine und der andere schweigt, und von außen sieht beides gleich aus.

## 42. Der Adapter verschwieg, was er nicht überträgt

### 42.1 PlayCanvas übersetzt, nicht kopiert

PlayCanvas hat keinen glTF-Exporter, der eine Szene direkt schreiben kann.
ThreeD baut deshalb jedes Mesh in ein Three.js-Objekt um und lässt den
three.js-Exporter schreiben. Diese Übersetzung ist bewusst schmal:
Positionen, Normalen, UVs, Indizes, die Diffusfarbe, Deckkraft, unbeleuchtet
— mehr nicht.

Das ist in Ordnung, solange es **gesagt** wird. Eine Übersetzung, die
schweigt, ist ein stiller Verlust.

### 42.2 Zwei Befunde in derselben Funktion

`playCanvasContent` zählte Material und Textur. Der Rest der Meldung war
fest verdrahtet:

```
hadMaterials: content.hasMaterials,
hadTextures: content.hasTextures,
hadMorphTargets: false        // fest
```

Der erste Teil ist der bekannte Fall aus Kapitel 41: Lichter, Kameras und
Metadaten wurden gar nicht gemeldet. Der zweite ist schlimmer, weil er
**aktiv etwas Falsches behauptet**: `hadMorphTargets: false` heißt für
`ExportFidelity` „die Szene hatte keine Morph Targets". Ein Konfigurator mit
Gesichtern, Kleidungsvarianten oder Zustandsformen verliert alle Formen —
und die Prüfung meldet `Kept`, weil sie nie erfahren hat, dass es Formen
gab.

Nachgestellt mit einer Szene aus 12 Meshes, 9 Texturen, 3 Morph Targets,
2 Lichtern und einer Kamera: drei Verluste bleiben unbemerkt (Lichter,
Kameras, Metadaten), ein vierter wird falsch als „hatte nichts" gemeldet
(Morphs).

### 42.3 Ehrlich melden statt bequem

`hadMorphTargets` meldet jetzt, was die Szene **hatte** — nicht, was der
Adapter überträgt. Damit sagt die Prüfung bei einem PlayCanvas-Modell mit
Morph Targets: „Formen verloren". Das ist unangenehm und richtig. Die
Alternative wäre, den Verlust zu verschweigen, damit die Anzeige grün
bleibt.

Dasselbe gilt für den bekannten Texturverlust: Der Adapter überträgt keine
Texturen, `hadTextures` meldet sie trotzdem — seit Runde 30. Dieselbe Regel,
hier zu Ende geführt.

### 42.4 Was gezählt wird

- **Morph Targets**: `mesh.morph.targets` (PlayCanvas hält sie am Mesh).
- **Lichter/Kameras**: `app.root.lights`/`cameras`, `app.lights`/`cameras`
  und die Systeme — PlayCanvas-Versionen legen sie unterschiedlich ab.
- **Metadaten**: `node.tags` (PlayCanvas' eigener Ort für Knotendaten); der
  Exporter schreibt sie als `extras`.

### 42.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Lichter, Kameras, Metadaten | nicht gemeldet | gemeldet |
| Morph Targets | fest `false` | gezählt |
| Verlust bei PlayCanvas mit Morphs | „Kept" | „Formen verloren" |
| JS-Tests | 56 | 60 |

## 43. Eine Deklaration ist keine Beobachtung

### 43.1 Woher der Parser weiß, dass Lichter da sind

`KHR_lights_punctual` legt Lichter in zwei Objekten ab: global unter
`extensions.KHR_lights_punctual.lights` und je Knoten unter
`extensions.KHR_lights_punctual.light` (ein Index). Zusätzlich soll die
Datei die Erweiterung in `extensionsUsed` nennen — **soll**.

Geprüft wurde ausschließlich `extensionsUsed`:

```
val hasLights = usedList.any { it.contains("lights", ignoreCase = true) }
```

### 43.2 Zwei Richtungen des Irrtums

Eine Datei, die Lichter enthält, sie aber nicht deklariert, gilt als „ohne
Lichter". Das passiert bei älteren Exporten, bei handgebauten Dateien und
bei Konvertern, die `extensionsUsed` nicht nachziehen. Die Folge ist eine
**falsche Verlustmeldung**: Die Treueprüfung sieht `hadLights = true` von
der Seite, `hasLights = false` aus der Datei und meldet „Lichter verloren",
obwohl sie da sind.

Umgekehrt ist die Deklaration ohne Licht nur eine Behauptung des
Exporters. Beide Quellen zählen deshalb — nicht eine statt der anderen.

### 43.3 Was jetzt geprüft wird

`hasLights` ist wahr, wenn **eine** der drei Stellen es sagt:
`extensionsUsed`, das globale Erweiterungsobjekt oder ein Knoten mit
`KHR_lights_punctual`. Belegt mit vier Fällen (deklariert, nur im Knoten,
nur global, gar nicht) — der letzte als Gegenprobe, damit die Erkennung
nicht immer `true` sagt.

### 43.4 Warum das zählt

Eine falsche Verlustmeldung ist nicht harmlos: Sie schickt den Nutzer auf
die Suche nach einem Fehler, den es nicht gibt, und sie macht die
Verlustmeldung insgesamt unglaubwürdig. Wenn die App bei Lichtern schon
irrt, warum sollte sie bei Animationen recht haben?

Die Regel aus Kapitel 33 gilt hier noch einmal, nur andersherum: **Die
Bytes vor der Behauptung** — damals beim Content-Type, hier bei
`extensionsUsed`.

### 43.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Lichter erkannt aus `extensionsUsed` | ja | ja |
| Lichter erkannt aus Erweiterungsobjekt | nein | ja |
| Lichter erkannt aus Knoten | nein | ja |
| falsche Verlustmeldung | möglich | ausgeschlossen |
| Tests | 1 | 4 |

## 44. Metadaten stehen an jeder Stelle

### 44.1 `extras` ist kein Feld, es ist ein Muster

glTF erlaubt an fast jedem Objekt ein Feld `extras` für beliebige Daten.
Der three.js-Exporter benutzt es, um `userData` zu schreiben — und zwar an
**jedem** Objekt, an dem `userData` hängt: Knoten, Mesh, Material, Textur,
Animation, Accessor, Szene.

### 44.2 Was geprüft wurde

Der Parser kannte drei Stellen: `asset`, `nodes`, `meshes`.

Eine Szene, deren einzige Metadaten an der Szene selbst stehen, hat
`scenes[0].extras` — und wurde als „ohne Metadaten" gelesen. Genau dieser
Fall ist bei three.js häufig: `scene.userData = { copyright: … }` ist die
naheliegende Stelle für Herkunft, Autor und Lizenz, und `setExportSceneContent`
meldet sie korrekt (der Traverse besucht die Szene mit). Der Parser war die
Lücke, nicht die Meldung.

Die Folge ist wieder eine **falsche Verlustmeldung**: „Metadaten
verloren", obwohl sie in der Datei stehen.

### 44.3 Alle Stellen

Geprüft werden jetzt `asset`, `scenes`, `nodes`, `meshes`, `materials`,
`textures`, `images`, `animations`, `skins` und `accessors` — jede über
dieselbe Funktion, die eine fehlende Liste als „nichts" liest.

Ein **leerer** Block zählt weiterhin nicht. `{"extras":{}}` entsteht bei
jedem Objekt, das kein `userData` hat, sobald der Exporter einmal läuft;
wertete man es als Metadatum, meldete die Treueprüfung bei jedem Export
Metadaten und schlüge nie mehr an.

### 44.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `extras` an asset/nodes/meshes | ja | ja |
| `extras` an scenes | nein | ja |
| `extras` an materials/textures/images | nein | ja |
| `extras` an animations/skins/accessors | nein | ja |
| leere `extras` | zählen nicht | zählen nicht |
| Tests | 1 | 4 |

## 45. Melden ist kein Ersatz für Übertragen

### 45.1 Die Falle, die ich selbst gestellt habe

Kapitel 42 hat `hadMetadata` für den PlayCanvas-Pfad ehrlich gemacht: Was
die Szene an Knotendaten hatte, wird gemeldet. Der Konverter übertrug aber
nur Name und Matrix. Ergebnis: Bei **jedem** PlayCanvas-Modell mit
`tags` meldet die Prüfung seitdem „Metadaten verloren".

Das ist auf seine Weise richtig — der Verlust ist echt. Aber es ist die
falsche Reihenfolge: Erst ehrlich melden, was fehlt, ohne es zu versuchen,
heißt den Nutzer mit einer Warnung abspeisen, wo ein paar Zeilen Arbeit
genügt hätten.

### 45.2 Was übertragen wird

PlayCanvas legt Knotendaten an drei Stellen ab: `tags` (eine Liste von
Kennungen), `resourceId`/`templateId` (Herkunft aus dem Editor) und ein
optionales `label`. Der three.js-Exporter schreibt `userData` nach
`extras`. `copyNodeData` überträgt genau diese Felder und setzt
`source: "playcanvas"` dazu — eine Angabe, die beim späteren Öffnen sagt,
woher der Knoten kommt.

### 45.3 Der Fehler im ersten Anlauf

Der erste Versuch legte `obj.userData` an, **bevor** geprüft war, ob es
etwas zu kopieren gibt. Damit hatte jeder Knoten ein leeres `userData` —
und der Exporter schreibt daraus `extras: {}`. Ein leerer Block ist kein
Metadatum; die Treueprüfung hätte bei jedem PlayCanvas-Export Metadaten
gesehen, die keine sind.

Der Test hat es gefunden, nicht das Nachdenken. Jetzt wird erst gesammelt
und nur bei Inhalt angelegt.

### 45.4 Zwei Regeln

1. **Melden ist kein Ersatz für Übertragen.** Wenn ein Feld übertragbar
   ist, wird es übertragen; gemeldet wird nur, was wirklich nicht geht.
2. **Ein leerer Block ist kein Inhalt.** `extras: {}` sieht aus wie
   Metadaten und ist keins — an derselben Stelle, an der Kapitel 44 leere
   `extras` beim Lesen ausschließt, dürfen sie beim Schreiben nicht
   entstehen.

### 45.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `tags` am Knoten | nicht übertragen | in `extras` |
| `resourceId`/`templateId`/`label` | nicht übertragen | in `extras` |
| Knoten ohne Daten | leeres `userData` | kein `userData` |
| Metadatenverlust bei PlayCanvas | gemeldet | behoben |
| JS-Tests | 60 | 62 |

## 46. Die zweite UV-Ebene

### 46.1 Was in den Puffern liegt

Der Rekonstruktionspfad (Strategie E) liest die Attribut-Puffer, aus denen
eine Seite zeichnet. Er ordnet jedem Attribut eine Bedeutung zu — über die
Kombination aus Index, Komponentenzahl und Typ:

```
index 0 → POSITION (VEC3)
index 1 → NORMAL   (VEC3)
index 2 → TEXCOORD_0 (VEC2)
index 3 → COLOR_0  (VEC4)
```

### 46.2 Zwei VEC2 sind zwei Ebenen

Die Schleife nahm **ein** VEC2 als UV und ignorierte jedes weitere:

```
else if (cand.size === 2 && !uvLayout) uvLayout = cand;
```

Modelle mit Lightmap oder Detailtextur tragen zwei UV-Ebenen — eine für die
Basisfarbe, eine für die Lightmap. Die zweite wurde verworfen. Der Schaden
ist nicht „etwas fehlt", sondern **etwas ist falsch**: Die Lightmap-Textur
liegt in der Datei, wird aber auf Ebene 0 angewendet, also mit den falschen
Koordinaten. Das Modell ist falsch beleuchtet, und die Treueprüfung kann es
nicht bemerken — sie kennt keine UV-Ebenen.

### 46.3 Von der Lesestelle bis zur Datei

Die Änderung geht durch drei Stellen:

1. `hooks.js` — ein zweites VEC2 wird als `uvs2` gelesen. Nur wenn **jede**
   Einheit eine zweite Ebene hat; eine teilweise gefüllte wäre schlechter
   als keine (die fehlenden Einheiten bekämen UV 0,0 und damit die falsche
   Texturstelle).
2. `GlbBuilder.Geometry` — Feld `uvs2`, Längenprüfung in `isValid()` wie
   bei den anderen Attributen.
3. `GlbBuilder.build` — eigenes `bufferView`, eigener Accessor, und
   `TEXCOORD_1` nur wenn es Daten gibt.

`GlbBuilder` konnte `VEC2` schon (für `TEXCOORD_0`); es fehlte nur das
zweite Feld.

### 46.4 Was bewusst nicht geht

`TANGENT`, `JOINTS_0` und `WEIGHTS_0` liegen nicht in den Zeichenpuffern.
Tangents ließen sich aus Normalen und UVs berechnen, sind aber für die
meisten Betrachter ableitbar; Skinning-Daten sind schlicht nicht da, weil
die GPU nur die fertige Pose sieht. Beides wird nicht vorgetäuscht.

### 46.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Zweite UV-Ebene lesen | verworfen | `uvs2` |
| `TEXCOORD_1` in der GLB | fehlte | vorhanden |
| Teilweise zweite Ebene | — | keine (bewusst) |
| Tests | 0 | 5 (3 Kotlin, 2 JS) |

## 47. VEC4 ist nicht eindeutig

### 47.1 Der Kommentar wusste es, der Code nicht

Über der Attribut-Zuordnung stand seit Runde 20:

```
index 3 → COLOR_0 (VEC4/VEC3) oder TANGENT
```

Der Code darunter nahm das erste VEC4 als Farbe. Ein Kommentar ist keine
Prüfung.

### 47.2 Was dann passiert

Eine Tangente ist eine Richtung plus Handedness: `(0.71, 0, 0.71, 1)` für
eine Fläche, die schräg steht. Als Vertexfarbe geschrieben bedeutet das
RGB `(0.71, 0, 0.71)` — hellviolett. Vertexfarben **multiplizieren** die
Basisfarbe eines Materials; das ganze Modell wird rosa.

Gleichzeitig fehlt die Tangente. Ohne sie kann der Betrachter die Normal
Map nicht korrekt anwenden und muss sie ableiten oder weglassen. Zwei
Schäden aus einer falschen Zuordnung, und keiner davon wird gemeldet.

### 47.3 Wie unterschieden wird

Form allein reicht nicht — beide sind VEC4. Unterschieden wird an zwei
Merkmalen:

1. **Lage**: Engines legen TANGENT direkt hinter TEXCOORD_0, COLOR_0
   dagegen davor oder ganz hinten. Die Ebene muss also *nach* der UV-Ebene
   liegen.
2. **Werte**: Eine Tangente hat ein `w` fast immer nahe ±1 und negative
   Anteile in xyz (die Richtung zeigt in alle Vorzeichen). Eine Vertexfarbe
   liegt in [0,1] und hat kein so ausgeprägtes viertes Feld.

Beide zusammen sind eine Heuristik, keine Bestimmung — deshalb wird im
Zweifel die Farbe angenommen. Eine falsche Farbe ist sichtbar und
korrigierbar; eine falsche Tangente ist es auch, aber seltener bemerkt.

### 47.4 Der Fehler auf dem Weg dahin

Beim ersten Anlauf stand in `hasTangentShape` `unit.vertexCount`. Dieses
Feld gibt es nicht — die Zahl entsteht erst in `readUnit` und wird dort als
lokale Variable geführt. Die Funktion bekam `undefined`, `Math.min` ergab
`NaN`, und die Erkennung lief nie. Der Test hat es gezeigt, nicht das
Lesen. Jetzt wird die Zahl als Parameter hereingereicht.

### 47.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| TANGENT erkannt | nein (als Farbe gelesen) | ja |
| COLOR_0 erkannt | ja | ja |
| `TANGENT` in der GLB | fehlte | vorhanden |
| Modell mit Tangente | rosa, flache Beleuchtung | richtig |
| Tests | 0 | 5 (3 Kotlin, 2 JS) |

## 48. VEC3 ist auch nicht eindeutig

### 48.1 Derselbe Fehler, eine Stufe tiefer

Kapitel 47 hat VEC4 aufgelöst: Tangente oder Farbe. Ein Blick tiefer liegt
dasselbe Problem — VEC3 ist Normale **oder** RGB-Farbe. glTF erlaubt
`COLOR_0` in beiden Formen.

Der Code nahm jedes freie VEC3 als Normale. Ein unbeleuchtetes Modell mit
Vertexfarben und ohne Normalen — bei flächig gezeichneten Szenen häufig —
bekam damit seine Farben **als Normalen**: Die Beleuchtung rechnete mit
Rot/Grün/Blau als Richtung, und die Farben fehlten. Das Modell ist dann
falsch beleuchtet und farblos, und beide Fehler stammen aus einer
Zuordnung.

### 48.2 Woran man sie unterscheidet

Eine Normale ist ein Einheitsvektor: `|v| ≈ 1`. Eine Farbe liegt in [0,1],
aber ihre Länge ist beliebig — `(1,0,0)` hat 1, `(1,1,1)` hat 1,73,
`(0.5,0.2,0.1)` hat 0,55.

Das starke Merkmal ist also die Länge, nicht das Vorzeichen. Ein
zusätzliches Merkmal sind negative Anteile: Flächen zeigen in alle
Richtungen, Farben nie ins Negative. Aber eine flache Szene hat oft nur
Normalen nach oben `(0,0,1)`, und die ist trotzdem eine Normale — deshalb
ist „Einheitsvektor" das Hauptkriterium und „negative Anteile" nur die
Rückfallebene.

Im Zweifel gewinnt die Normale. Fehlende Normalen sehen schlimmer aus als
fehlende Farben: Sie machen jede Fläche flach und falsch beleuchtet, und
ein Betrachter kann sie nicht ableiten.

### 48.3 Was mit der Farbe passiert

Eine gefundene RGB-Farbe wird auf RGBA erweitert (Alpha 1) und als
`COLOR_0` geschrieben. `GlbBuilder` kennt `COLOR_0` nur als VEC4; ohne die
Erweiterung wäre der Puffer zu kurz, und `isValid()` hätte die Geometrie
abgelehnt — ein stiller Totalverlust statt eines Farbverlusts.

### 48.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| VEC3 als Normale | immer | nur bei Normalenform |
| VEC3 als RGB-Farbe | nie | erkannt, zu RGBA erweitert |
| Modell mit Farben ohne Normalen | Farben wurden zu Richtungen | Farben bleiben Farben |
| JS-Tests | 66 | 68 |

## 49. Ergebnis der Achse „Vollständigkeit des Exports"

Acht Befunde. Sie haben nicht dieselbe Ursache, aber dasselbe Ergebnis: Die
Datei war unvollständiger als die Szene, und die App sagte nichts.

| Kapitel | Stelle | Folge im Betrieb |
|---|---|---|
| 41 | `babylon_export.js` | Lichter, Kameras, Metadaten wurden nicht gemeldet — Verlust blieb unbemerkt |
| 42 | `engine_export.js` | dasselbe, plus: Morph Targets wurden als „hatte keine" gemeldet, obwohl der Adapter sie nicht überträgt |
| 43 | `GlbParser` | Lichter nur an der Deklaration erkannt → falsche Verlustmeldung |
| 44 | `GlbParser` | `extras` an Szene, Material, Accessor nicht gesehen → falsche Verlustmeldung |
| 45 | `engine_export.js` | Knoten-`tags` nicht übertragen, obwohl sie gemeldet wurden |
| 46 | `hooks.js` + `GlbBuilder` | zweite UV-Ebene verworfen → falsche Texturkoordinaten |
| 47 | `hooks.js` + `GlbBuilder` | TANGENT als Vertexfarbe → rosa Modell, keine Normal Map |
| 48 | `hooks.js` | VEC3-Farbe als Normale → flache, falsche Beleuchtung |

### 49.1 Zwei Arten von Fehlern

Vier Befunde (41–44) sind Fehler im **Messen**: Die Treueprüfung wusste
nicht, was die Szene hatte, oder fand in der Datei nicht, was da war. Folge:
ein Verlust wird verschwiegen oder einer erfunden.

Vier Befunde (45–48) sind Fehler im **Übertragen**: Die Daten lagen vor und
wurden nicht geschrieben. Folge: Das Modell ist in der Datei falsch — falsch
beleuchtet, falsch texturiert, farblos.

Beide sind gleich teuer. Ein verschwiegener Verlust lässt den Nutzer ein
unvollständiges Modell für vollständig halten; ein falsch übertragenes
Attribut lässt ihn ein kaputtes Modell für in Ordnung halten.

### 49.2 Die Regel, die sich wiederholt hat

Dreimal in dieser Achse war die Ursache ein **Kommentar, der eine
Unterscheidung behauptete, die der Code nicht traf**:

- „index 3 → COLOR_0 **oder** TANGENT" (Kapitel 47)
- „VEC3 kann Position oder Normale sein" — aber auch Farbe (Kapitel 48)
- „`extras` kann an drei Stellen stehen" (Kapitel 44) — es sind zehn

Ein Kommentar ist keine Prüfung. Wo eine Form mehrdeutig ist, muss der Code
die Mehrdeutigkeit auflösen und nicht nur beschreiben.

### 49.3 Was bewusst nicht übertragen wird

`JOINTS_0` und `WEIGHTS_0` liegen nicht in den Zeichenpuffern — die GPU
sieht nur die fertige Pose. Der Rekonstruktionspfad täuscht sie nicht vor.
Der Engine-Pfad überträgt sie, weil dort die Szene vorliegt.

### 49.4 Stand

| Größe | vorher | jetzt |
|---|---|---|
| JS-Tests | 56 | 68 |
| Kapitel | 40 | 49 |
| Engine-Pfade, die Lichter melden | 1 von 3 | 3 von 3 |
| Attribute im Puffer-Pfad | POSITION, NORMAL, TEXCOORD_0, COLOR_0 | + TEXCOORD_1, TANGENT |

## 50. Splat-Modelle ohne Endung

### 50.1 Was Splat-Viewer ausliefern

Gaussian Splatting hat eigene Formate: `.splat` (reine 32-Byte-Sätze je
Splat, kein Kopf), `.spz` (gzip-Container, innen `NGSP`) und `.ksplat`.
Viewer wie Luma, SuperSplat und Polycam liefern sie oft **ohne Endung** aus
— `/download?id=4711` statt `/model.spz`. Der Content-Type ist dann
`application/octet-stream` oder fehlt ganz.

### 50.2 Die Lücke

`.splat` und `.spz` standen in `MODEL_EXTENSIONS`, aber nur die Endung
entschied. `sniffFormat` kannte kein Splat-Format. Eine `.spz` ohne Endung
fiel durch alle Zweige:

```
sniffFormat(bytes)  -> null
hasModelExtension() -> false (keine Endung)
MIME                -> kein model/
=> UNKNOWN_FORMAT, verworfen
```

Das Modell wird also nicht extrahiert, obwohl die Bytes eindeutig sind.

### 50.3 Was erkennbar ist — und was nicht

`.spz` ist erkennbar: gzip-Kopf `1f 8b`, und entpackt beginnt der Inhalt mit
`NGSP`. Geprüft werden nur die ersten vier Bytes nach dem Entpacken; die
ganze Datei zu entpacken wäre bei einem 300-MB-Splat-Modell absurd.

`.splat` ist **nicht** erkennbar: Das Format hat keinen Kopf, nur eine Folge
gleich großer Sätze. Jede Bytefolge, deren Länge durch 32 teilbar ist,
sieht so aus. Hier bleibt es bei der Endung — und das ist ehrlich, nicht
bequem.

Die Prüfung von „ist es ein gzip" allein wäre zu grob: Jede komprimierte
Datei sähe dann wie ein Splat-Modell aus. Beides zusammen — gzip-Kopf und
`NGSP` — ist eindeutig.

### 50.4 Wo die Prüfung sitzt

In `sniffFormat`, also vor der Endung. Damit greift sie in beiden Pfaden:
`ModelVerdict.check` (Netzwerk-Download) und `JsBridge.onModelData`
(WebView-Bytes). Ein Fehler im Entpacken wird abgefangen und als „kein SPZ"
gewertet — die Funktion läuft für jede Antwort im Netzwerkverkehr.

### 50.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `.spz` mit Endung | erkannt | erkannt |
| `.spz` ohne Endung | verworfen | erkannt |
| gewöhnliches gzip | — | kein Splat |
| `.splat` ohne Endung | verworfen | verworfen (kein Kopf, ehrlich) |
| Tests | 0 | 3 |

## 51. Ein Format, das niemand kannte

### 51.1 Der fehlende Eintrag

`MODEL_EXTENSIONS` enthielt `splat` und `spz`, aber nicht `ksplat` — das
Container-Format des verbreitetsten three.js-Splat-Viewers
(mkkellogg/GaussianSplats3D, Basis von SuperSplat und vielen Eigenbauten).

Was dann passiert, ist schlimmer als „nicht erkannt":

```
formatFromUrl("…/szene.ksplat")
  -> keine Endung passt
  -> return "glb"      // der Rückfallwert
```

Das Format fällt auf `glb` zurück. Die Datei wird mit der Endung `.glb`
gespeichert, die Vorschau versucht sie als GLB zu laden, scheitert — und der
Nutzer sieht „Datei defekt" statt „Format nicht unterstützt". Der Rückfall
ist für den Fall gedacht, dass die Bytes die Wahrheit sagen (dann hat
`sniffFormat` schon gegriffen); hier sagt er etwas Falsches.

### 51.2 Was jetzt passiert

`.ksplat` steht in beiden Listen. `formatFromUrl` liefert `ksplat`, die
Datei wird als `.ksplat` gespeichert, und `PreviewDiagnosis` meldet
„Format nicht unterstützt" — das ist die ehrliche Auskunft.

### 51.3 Warum nur die Endung

`.ksplat` beginnt mit einer `Uint32`-Länge gefolgt von JSON, hat also keinen
ASCII-Kopf, den man in den ersten Bytes prüfen könnte. Ohne Endung ist es
nicht erkennbar — wie `.splat`. Beides wird nicht vorgetäuscht.

### 51.4 Die Listen bleiben zusammen

Die JS- und die Kotlin-Liste werden von `tools/js-tests/url-detection.test.js`
gegeneinander geprüft: Jede Endung, die Kotlin kennt, muss `hooks.js` auch
kennen. Der Test hat den fehlenden Eintrag nicht gefunden — weil er in
**beiden** Listen fehlte. Gegen diesen Fall hilft nur, die Liste an einem
Ort zu führen oder sie gegen eine externe Quelle zu prüfen; bis dahin bleibt
es bei der Sorgfalt beim Hinzufügen eines Formats.

### 51.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `.ksplat` erkannt | nein (fiel auf `glb`) | ja |
| Endung beim Speichern | `.glb` (falsch) | `.ksplat` |
| Meldung bei nicht unterstütztem Format | „Datei defekt" | „Format nicht unterstützt" |
| Listen Kotlin/JS | 13 / 13 | 14 / 14 |
| Tests | 0 | 2 |

## 52. Gemeldete Metadaten, die nie ankamen

### 52.1 Der Befund

`sceneContentInfo` in `babylon_export.js` meldet der Treueprüfung, ob die
Szene Metadaten hat:

```js
if (o.metadata && typeof o.metadata === 'object' &&
    Object.keys(o.metadata).length > 0) {
  hasMetadata = true;
}
```

Der Export daneben ruft `GLTF2Export.GLBAsync(scene, 'threed-model', { … })`
— ohne `metadataSelector`. Und Babylons Exporter liest Metadaten
**ausschließlich** über diesen Selektor, dessen Standard
`metadata => metadata?.gltf?.extras` ist:

```js
// glTFExporter.js, _exportNodeAsync und _exportSceneAsync
if (babylonNode.metadata) {
  const extras = this._options.metadataSelector(babylonNode.metadata);
  if (extras) node.extras = extras;
}
```

Ein Knoten mit eigenem `metadata: { autor: 'Beispiel' }` wird also als
vorhanden **gemeldet** und beim Export **fallengelassen**. Nur ein Objekt
unter `metadata.gltf.extras` käme an — genau die Form, die `sceneContentInfo`
* nicht *prüft.

Das ist die Fehlerart aus Kapitel 49.2 in neuer Form: melden und übertragen
zeigen auf verschiedene Bedingungen.

### 52.2 Warum das schwer zu sehen war

Beide Stellen lesen `metadata` — die Meldung und die Übergabe. Man sieht im
Code also scheinbar dasselbe. Der Unterschied steht eine Ebene tiefer, in
einer Bibliothek, die man nicht liest, wenn man den eigenen Code liest.

### 52.3 Die Lösung

Ein eigener Selektor, der beides übernimmt:

```js
function metadataToExtras(metadata) {
  // 1. metadata.gltf.extras (der Pfad, den der Exporter erwartet)
  // 2. das eigene metadata-Objekt (der Pfad, den die Meldung prüft)
  // leer -> null, damit kein `extras: {}` entsteht
}
```

Vergeben wird er als `metadataSelector: metadataToExtras`. Damit meldet die
Treueprüfung dasselbe, was in der Datei landet — und was dort landet, ist
mehr als vorher.

### 52.4 Was Babylon nicht kann

`asset.copyright` schreibt Babylons Exporter nicht. Der Kopf ist fest:

```js
this._glTF = {
  asset: { generator: `Babylon.js v${Engine.Version}`, version: "2.0" },
};
```

`IExportOptions` (Version 9.38.1) enthält keine Option dafür — geprüft im
Paket `@babylonjs/serializers`, nicht aus dem Gedächtnis. Der three.js-Pfad
überträgt eine Quellenangabe, der Babylon-Pfad kann es nicht. Das ist eine
Grenze der Bibliothek, keine Lücke bei uns; sie wird nicht vorgetäuscht.

### 52.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Knoten-Metadaten gemeldet | ja | ja |
| Knoten-Metadaten in der Datei | **nein** | ja |
| `metadata.gltf.extras` erhalten | ja (Standard) | ja |
| leeres `metadata` | nicht gemeldet | kein `extras: {}` |
| `asset.copyright` (Babylon) | nicht möglich | nicht möglich (Bibliothek) |
| JS-Tests | 68 | 71 |

## 53. Die Client-Side-Capture: was WebGL preisgibt

Anlass war die Frage, wie weit die Puffer-Rekonstruktion (Strategie E) bei
**obfuskierten** Viewern trägt: Assets hinter XOR/AES, verpackt in eigene
Binärformate, entschlüsselt im JS oder WASM, mit Split-Buffers, Instancing
und Shader-Transformationen. Die Antwort ist eine Grenze, die man kennen
muss, und vier Lücken, die man schließen kann.

### 53.1 Die Grenze, die bleibt

Wer im Browser zeichnet, muss seine Geometrie früher oder später an die GPU
geben. `bufferData`/`bufferSubData` sehen dabei **die Klartextbytes** — jede
Entschlüsselung im JS oder WASM liegt davor. Die Obfuskation der *Übertragung*
ist damit für diesen Pfad gegenstandslos; sie schützt den Netzwerkpfad, nicht
den GPU-Pfad.

Was **nicht** zu holen ist:

| Verfahren | Warum es bleibt |
|---|---|
| Geometrie erst im Vertex-Shader erzeugt | Im Puffer steht eine Instanz oder billige Platzhalter; der Shader rechnet die Form |
| Compute/Transform-Feedback (WebGPU) | Die Schreibpuffer sind nicht per `bufferData` sichtbar |
| Vollständig serverseitig gerendert | Es gibt keine Puffer im Browser |
| Nur `drawArrays` mit programmatisch erzeugten Variablen | Kein Puffer, kein Mesh |

Diese Fälle werden **gemeldet**, nicht übertragen (siehe 53.6).

### 53.2 Der belegte Befund: FLOAT war die einzige Sprache

`readAttribute` kannte drei Typen — `FLOAT` sowie `UNSIGNED_BYTE` und
`UNSIGNED_SHORT`, die es pauschal als normalisiert las. Für jeden anderen Typ
galt `typeSize = 4`, also Float32. `readUnit` verwarf zusätzlich alles, was
nicht `FLOAT` war.

Quantisierte Geometrie ist aber der Normalfall: `SHORT`-Normalen (Kompressoren,
mobile Engines), `HALF_FLOAT`-UVs, `BYTE`-Farben. Gemessen an einer
SHORT-Normale (0, 0, 32767 = 1.0):

```
vorher:  typeSize 4  -> getFloat32(0) = 0        (und der Typ-Filter
         verwarf das Attribut ohnehin)
nachher: typeSize 2, normalized -> 32767/32767 = 1
```

`HALF_FLOAT` war schlimmer: Das Attribut kam an, aber jedes zweite Byte war
ein halber Wert — der Stride passte nicht.

**Lösung:** eine Typtabelle nach der WebGL-Spec (Breite, vorzeichenbehaftet,
Gleitkomma), `readHalf` für IEEE-754-half, und `normalized` wird ab jetzt
mitgeschrieben statt geraten. Unnormalisierte Ganzzahlen bleiben roh — so
liest auch die GPU.

### 53.3 Der belegte Befund: Instancing fehlte vollständig

`drawElementsInstanced` und `drawArraysInstanced` wurden nicht abgefangen.
Gemessen: `recorder.drawCount` blieb nach `drawElementsInstanced(…, 7)` bei
**0**. Ein Viewer, der seine Bauteile instanziert zeichnet — Vegetation,
Zäune, Gebäude, jede Wiederholung — lieferte damit nichts, und zwar ohne
Fehlermeldung: Der Export lief, fand keine Zeichen-Einheit und fiel auf den
alten Ein-Puffer-Weg zurück.

Ebenso fehlte `vertexAttribDivisor`. Ein Puffer mit Divisor 1 gilt **je
Instanz**; ohne die Angabe wurde er als Vertexattribut gelesen und dann
verworfen (zu kurz) oder — schlimmer — verschob Normale und Positionen
gegeneinander.

**Lösung:** beide Zeichenaufrufe werden abgefangen und gezählt, `divisor`
wird je Attribut mitgeschrieben und in `readUnit` übersprungen. Wie oft
gezeichnet wurde, steht als `instanceDraws`/`instanceCount` im Payload.

### 53.4 Modell-Matrizen: der Name lügt nicht

Erst stand hier, die Matrix sei „nicht zuzuordnen". Das war zu früh
geurteilt. Der Denkfehler: Ich habe vorausgesetzt, man müsse aus den 16
Zahlen **erschließen**, was sie bedeuten. Man muss nicht — WebGL sagt es:

```js
const loc = gl.getUniformLocation(program, 'uModelMatrix');
//                                            ^^^^^^^^^^^^^^ der Name
gl.uniformMatrix4fv(loc, false, matrix);
```

`getUniformLocation` bekommt den Namen und gibt ein Objekt zurück. Zwischen
Erzeugung und Aufruf liegt kein Kontextwechsel; der Name wird am
Location-Objekt gemerkt und beim `uniformMatrix4fv` nachgeschlagen. Die
Zuordnung ist damit **belegt**, nicht geraten.

Belegter Befund: Eine Verschiebung um x=5 landete nicht im Payload — alle
Teile standen übereinander am Ursprung.

**Grenzen, die bleiben und die man nicht wegargumentieren kann:**

- *Welche* der gebundenen Matrizen die Modellmatrix ist, entscheidet der
  **Name**. Das ist eine Heuristik, aber eine benannte — der Viewer sagt,
  was er bindet. Der Filter schließt `view`/`projection`/`camera`
  ausdrücklich aus, weil `modelViewMatrix` beide Wörter enthält (Test dazu).
- Die Matrix gilt **je Zeichenaufruf** und wird in `recordDraw`
  eingefroren. Mehrere Meshes mit eigener Matrix zu trennen ist damit
  möglich; ein Viewer, der die Matrix *nach* dem Zeichnen setzt, hat sie
  falsch benutzt und bekommt sie nicht.
- Instanz-Positionen aus einem Instanz-Attribut bleiben uneindeutig: Ein
  Vektor je Instanz kann Verschiebung, Pivot oder Skalierung sein. Sie
  werden **nicht** erfunden.

### 53.4a Was die Normalen nicht mitmachen

Eine Translation ist für einen Richtungsvektor bedeutungslos. `applyModelMatrix`
wendet deshalb auf Positionen die volle Matrix an, auf Normalen nur den
oberen 3×3-Teil — und normiert danach. Ohne diese Unterscheidung wanderten
die Normalen mit der Verschiebung: richtige Stelle, falsche Beleuchtung.

### 53.5 Der belegte Befund: Texturen kamen nie an

`GlbBuilder` liest `imageBase64`/`imageMime` und bettet das Bild ein — der
JS-Pfad füllte die Felder nie. Gemessen: Nach `texImage2D` enthielt der
Payload kein einziges Texturfeld.

**Lösung:** `texImage2D` und `texSubImage2D` werden erfasst, aber nur

- `TEXTURE_2D`, Ebene 0,
- `texSubImage2D` nur ohne Versatz (ein Teil-Update ist ein Ausschnitt),
- `RGBA`/`UNSIGNED_BYTE` als Pixelpuffer,

und die **erste** Textur gewinnt: Sie ist in praktisch allen Engines die
Basisfarbe. Eine spätere ist meist die Normal Map; sie in dasselbe Feld zu
schreiben, ersetzte die Farbe durch eine Normalenkarte.

Bildquellen (`ImageBitmap`, `Image`, `Canvas`) werden über ein 2D-Canvas
zurückgelesen. Zwei Grenzen dabei:

- Ein **tainted canvas** (Bild ohne CORS von fremder Domain) lässt sich nicht
  auslesen. Das ist eine Browser-Sicherheitsgrenze; sie wird als
  `textureBlocked` gemeldet.
- `FLIP_Y` kehrt die Zeilenlage um. Wird sie ignoriert, steht das Modell
  kopf — sichtbar, aber ohne erkennbare Ursache. Der Zustand wird
  mitgeschrieben und beim Zurücklesen angewandt.

### 53.6 Die belegten Befunde an den Puffern selbst

**`bufferSubData` schrieb ins falsche Ziel.** Der Code nahm immer
`__threedBoundBuffer` (ARRAY_BUFFER). Ein streamender Viewer, der seine
Indizes mit `bufferSubData(ELEMENT_ARRAY_BUFFER, 0, …)` nachfüllt, schrieb
damit in die **Vertexdaten**. Gemessen: statt `[0,1,2,1,3,2]` kamen sechs
Nullen an, und die Positionsbytes gehörten dem Indexfeld. Jetzt entscheidet
das Ziel.

**VAOs wurden nicht abgefangen.** Ein VAO speichert die Attribut-Bindungen;
WebGL2-Engines setzen ihr Layout einmal hinein und binden es je Mesh nur
noch. `attribBindings` beschrieb damit nur den zuletzt gebundenen Zustand —
der erste Zeichenaufruf hatte gar kein Layout. Gemessen: von zwei Meshes kam
nur das zweite (3 statt 6 Vertices).

Beim Bau dieser Erweiterung bin ich selbst in die Falle gegangen:
`createVertexArray` setzte den Zustand auf das neue VAO. Das tut die Spec
**nicht** — Anlegen bindet nicht. Der Fehler kostete die Bindungen des
zuletzt benutzten VAO und fiel erst im Test „zwei Meshes in eigenen VAOs"
auf. Der Test dazu bleibt als Gegenprobe im Bestand.

### 53.6a Vollbild-Quads: was kein Modell ist

Postprocessing zeichnet Quads, die den Bildschirm abdecken — Bloom,
Tonemap, FXAA, Schatten-Blit. Sie sind echte Zeichenaufrufe mit echtem
Vertexpuffer, und sie landeten als „Mesh" im Modell. Gemessen: Ein Würfel
plus ein Blit-Quad ergab `meshCount: 2` und ein flaches Quad zwischen -1
und 1.

Das Kriterium ist die Signatur eines Blit-Quads, nicht ein Name:

- genau **vier** Vertices im Puffer,
- ihre xy-Koordinaten spannen exakt `[-1,-1]` bis `[1,1]` auf (Toleranz
  0,01, weil viele Engines 0,9999 schreiben).

Ein echtes Modell mit vier Vertices in genau dieser Lage wäre selbst flach
und bildschirmfüllend — die Verwechslung ist dann unschädlich. Gefiltert
wird gezählt (`recorder.filteredQuads`), nicht verschwiegen.

Die Gegenprobe steht im Test: Ein flaches Modell mit vier Vertices bei
`(0,0)…(1,0.5)` bleibt erhalten. Zu großzügig filtern hieße Geometrie
löschen — der schlimmere Fehler.

### 53.7 Was nicht erfasst wird (und warum)

| Nicht erfasst | Grund |
|---|---|
| `compressedTexImage2D` | Die Bytes sind GPU-Kompression (ETC2, ASTC, S3TC). Ohne Dekoder nicht in ein Standardbild zu bringen; ein Dekoder wäre eine eigene Bibliothek — gegen die Leitplanke „keine externen Abhängigkeiten". Seit Kapitel 69 **erkannt und gemeldet** (`WEBGL_COMPRESSED_TEXTURES`). Die frühere Behauptung, es laufe über `textureBlocked`, war falsch — der Hook war gar nicht angehängt. |
| Uniforms außer Modell-Matrizen | Siehe 53.4 — der Name ordnet zu, aber nur für Matrizen mit `model`/`object` im Namen. Licht-, Material- und Zeit-Uniforms sind kein Bestandteil der Geometrie. |
| Shader allgemein | Der Vertrag der Rekonstruktion ist Geometrie plus Modelltransformation plus Basistextur. Alles darüber wäre eine Nachbildung des Renderers, nicht eine Messung. |
| `WebAssembly.Memory` | Nur auf ausdrückliche Konfiguration. Ein Hook auf den gesamten linearen Speicher ist ein Performance-Risiko ersten Grades und liefert ohne Kenntnis des WASM-Moduls keine Zuordnung. |
| `OffscreenCanvas` in Workern | Nur das OffscreenCanvas im **Hauptthread** ist gepatcht (53.8). Ein per `transferControlToOffscreen` übergebener Canvas lebt im Worker mit eigenem globalen Kontext. |

### 53.8 Offene Grenzen dieser Runde

- **OffscreenCanvas im Hauptthread:** abgedeckt (belegter Befund: `drawCount`
  blieb 0, jetzt 1).
- **Worker:** Nicht abgedeckt. Ein Worker hat einen eigenen globalen
  Kontext; `OffscreenCanvas.prototype.getContext` im Hauptthread ist dort
  nicht dieselbe Funktion. Der Hook müsste je Worker separat installiert
  werden (injizierter Kopf in `new Worker(...)` per Blob-Umweg). Das ist ein
  eigener Schritt mit eigener Testbarkeit — und der Worker teilt keinen
  Speicher mit dem Hauptthread, das Ergebnis müsste über `postMessage`
  zurück.
- **CSP und Sandboxing:** Eine Seite mit strikter CSP kann das injizierte
  Skript blockieren; ein `<iframe sandbox>` ohne `allow-scripts` erst gar
  nicht ausführen. Dann greift nur der Netzwerkpfad.
- **WebGPU:** `GPUBuffer`-Schreibvorgänge (`writeBuffer`) sind ein anderer
  Pfad. Noch nicht abgedeckt; die Struktur der Erweiterung (Typtabelle,
  Divisor, Textur) ließe sich übertragen.

### 53.9 Stand

| Bereich | vorher | jetzt |
|---|---|---|
| Attribut-Typen | FLOAT + 2 (pauschal normalisiert) | alle 7 nach Spec |
| `normalized` | verworfen | mitgeschrieben und angewandt |
| `HALF_FLOAT` | als Float32 gelesen | korrekt dekodiert |
| `drawElementsInstanced` | nicht abgefangen (drawCount 0) | erfasst, Zahl im Payload |
| `vertexAttribDivisor` | unbekannt | Attribut wird übersprungen |
| VAO | nicht abgefangen | Zustand je VAO |
| `bufferSubData` | immer in ARRAY_BUFFER | nach Ziel |
| Modell-Matrix | nie erfasst | je Zeichenaufruf, Name aus `getUniformLocation` |
| OffscreenCanvas (Hauptthread) | nicht gepatcht | gepatcht |
| Vollbild-Quad (Postprocessing) | als Mesh im Modell | gefiltert, gezaehlt |
| Texturen | nie | erste TEXTURE_2D als PNG |
| FLIP_Y | unbekannt | mitgeschrieben |
| JS-Tests | 71 | 92 |

## 54. Drei Fehler im eigenen Code der letzten Runde

Die Prüfung der eigenen Erweiterung brachte drei Befunde — alle erst durch
Tests sichtbar, die einen Fall prüfen, den der erste Test nicht abdeckte.
Das ist die Lehre dieser Runde: **Ein Test für den Normalfall prüft nicht
die Randfälle derselben Funktion.**

### 54.1 Eine Spiegelung dreht die Indizes um

`applyModelMatrix` spiegelte die Positionen und ließ die Indizes stehen.
Damit kehrt sich das Winding der Dreiecke um: Die Vorderseite zeigt nach
innen, das Modell sieht von außen wie ein Loch aus.

Gemessen an einer Spiegelung an x, Dreieck `(0,0,0),(1,0,0),(0,1,0)`:

```
Positionen vorher  (0,0,0) (1,0,0) (0,1,0)   Flächennormale +z
Positionen nachher (0,0,0) (-1,0,0) (0,1,0)  Flächennormale -z   ← falsch
Indizes getauscht  [0,2,1]                    Flächennormale +z
```

**Lösung:** Ist die Determinante der oberen 3×3-Matrix negativ, werden je
Dreieck zwei Indizes getauscht. Die Determinante ist die richtige Bedingung,
nicht „irgendein negativer Eintrag": Eine Drehung um 90° hat negative
Einträge und Determinante +1 — ihr Winding bleibt richtig.

### 54.2 Normalen brauchen die inverse Transponierte

`applyModelMatrix` transformierte Normalen mit dem oberen 3×3-Teil und
normierte danach. Bei gleichförmiger Skalierung ist das folgenlos; bei einer
**nicht** gleichförmigen nicht. Nachgemessen für die Normale
`(0.7071, 0.7071, 0)` bei Skalierung x·2:

| Weg | Ergebnis | Winkel zur richtigen |
|---|---|---|
| 3×3-Teil + normieren | (0.894, 0.447, 0) | **36,9°** daneben |
| inverse Transponierte | (0.447, 0.894, 0) | richtig |

36,9° Beleuchtungsfehler sind sichtbar: Die Fläche liegt flach, die
Helligkeit wandert an die falsche Kante.

**Lösung:** Die Adjunkte der 3×3-Matrix (das ist die inverse Transponierte
bis auf den Faktor Determinante, der beim Normieren herausfällt).

### 54.3 Derselbe Puffer, zwei Bauteile

Der Kommentar an `splitUnits` behauptete:

> Mehrere Zeichenaufrufe auf denselben Puffer sind Materialgruppen **eines**
> Meshes — und haben dieselbe Modellmatrix.

Der erste Halbsatz stimmt. Der zweite ist falsch: Ein Viewer kann denselben
Puffer für mehrere Bauteile an verschiedenen Stellen benutzen (eine Bank,
drei Mal aufgestellt). Weil der Schlüssel nur Puffer und Stride enthielt,
galt die Matrix des ersten Aufrufs für alle.

Gemessen: Zwei Dreiecke in einem Puffer, das zweite mit y+10 — es blieb bei
y=0. `meshCount` war 1 statt 2.

**Lösung:** Die Modellmatrix gehört in den Schlüssel, mit Toleranz 1e-5
(ein Viewer rechnet sie jeden Frame neu; exakte Gleichheit würde jede
Materialgruppe zu einem eigenen Mesh machen). Materialgruppen mit gleicher
Matrix bleiben weiterhin ein Mesh — die Gegenprobe steht im Test.

### 54.4 Die Lehre

Dreimal war der eigene Kommentar die Fehlerquelle — dieselbe Beobachtung wie
in Kapitel 49.2, jetzt im neuen Code. Der Kommentar in 54.3 hätte die
Prüfung ersetzt, die er beschrieb. **Ein Kommentar ist keine Prüfung** —
auch nicht, wenn er vom selben Autor stammt und plausibel klingt.

Dazu eine methodische Lehre: Die erste Fassung des Testhelfers für die
Flächennormale rechnete mit den Vertices 0,1,2 in Pufferreihenfolge und
ignorierte die Indizes. Sie hätte den Winding-Fehler nie gezeigt. Ein Helfer,
der die Sache *vereinfacht*, prüft nicht mehr die Sache.

### 54.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Spiegelung | Winding gedreht | Indizes getauscht |
| Drehung/positive Determinante | richtig | richtig (Gegenprobe) |
| nicht-gleichförmige Skalierung (Normalen) | 36,9° falsch | inverse Transponierte |
| Puffer mit zwei Matrizen | ein Mesh, zweites Bauteil am Ursprung | zwei Meshes |
| Materialgruppen gleicher Matrix | ein Mesh | ein Mesh (Gegenprobe) |
| JS-Tests | 92 | 97 |

## 55. Sechzehn Meshes — und kein Wort darüber

### 55.1 Der Befund

`MAX_DRAW_CALLS` stand auf 16. Eine Szene mit zwanzig Bauteilen — ein
Regal, ein Gebäude mit Fenstern, ein Fahrzeug mit Rädern — verlor damit
vier Meshes.

Gemessen:

```
20 Meshes gezeichnet  ->  drawCount 20
aufgezeichnet         ->  16 (Limit)
meshCount im Payload  ->  16
tooManyDraws          ->  true     ← gesetzt, aber nirgends gelesen
```

Der Zähler war also **vorhanden** und wurde **nie übertragen**. Das ist die
Fehlerart aus Kapitel 49: Die Schicht weiß es, sagt es aber nicht weiter.
Der Export sah wie ein vollständiger aus.

### 55.2 Warum 16 zu wenig ist

Sechzehn Zeichenaufrufe sind keine große Szene. Eine materialgetrennte
Darstellung erzeugt leicht zwei Aufrufe je Objekt; ein Möbelstück mit
Holz-, Stoff- und Metallteil belegt drei. Ein Regal mit fünf Fächern ist
damit am Limit.

### 55.3 Die Lösung — beide Hälften

**Mehr Platz:** 256 Aufrufe. Das ist billig: Je Aufruf werden nur
Layout-Referenzen gehalten, keine Bytes. Die Bytes hängen am Puffer
(`MAX_PAYLOAD_BYTES`, 24 MB) und sind davon unberührt.

**Und eine Meldung, wenn es nicht reicht:** `skippedDraws` zählt die
Aufrufe, die das Limit verworfen hat, und steht im Payload:

```
260 Meshes  ->  meshCount 256, skippedDraws 4, Summe 260  ✓
```

In Kotlin liest `GlbBuilder` das Feld, `JsBridge` meldet
`WEBGL_SKIPPED_MESHES` mit der Zahl, die Oberfläche übersetzt:

> „4 Bauteile fehlen: Die Szene hat mehr Meshes, als in einem Durchgang
> aufgezeichnet werden können. Lade die Seite neu und exportiere erneut —
> oder sichere das Modell über die Netzwerk-Sicherung."

Ein höheres Limit allein wäre keine Lösung: Irgendwo muss die Grenze sein
(WebView-Speicher), und dann muss der Verlust sichtbar sein.

### 55.4 Die Lehre

Ein gesetzter Zähler ist keine Meldung. Bei der Prüfung war die Frage nicht
„funktioniert das Limit?", sondern **„wird es jemandem gesagt, wenn es
greift?"** — und die Antwort stand im Code als Flag ohne Leser.

Der neue Test prüft die ganze Kette (Skript zählt → Parser liest → Brücke
meldet → Text existiert). Jede Station für sich kann richtig aussehen; der
Fehler lag zwischen zweien.

### 55.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Meshes in einer Szene | 16 | 256 |
| Verlust bei Überschreitung | unsichtbar | `skippedDraws` im Payload |
| Meldung | keine | `WEBGL_SKIPPED_MESHES` mit Zahl |
| Test der Kette | keiner | Skript → Parser → Brücke → Text |
| JS-Tests | 97 | 99 |

## 56. Zwei Befunde am selben Kommentar

An `splitUnits` stand (seit Kapitel 54 berichtigt) der Satz, mehrere
Zeichenaufrufe auf denselben Puffer seien Materialgruppen eines Meshes. Nach
der Korrektur der Modellmatrix blieb der **Rest** des Satzes ungeprüft: dass
die Gruppen auch ihre Indizes richtig einbringen. Sie taten es nicht.

### 56.1 Eine zweite Materialgruppe fiel weg

`unit.indexBuffer` nahm den ersten Indexpuffer der Einheit, und `readUnit`
las ausschließlich aus ihm. Die zweite Gruppe mit eigenem Puffer wurde
damit nie gelesen.

Gemessen — ein Vertexpuffer, zwei Gruppen, zwei Indexpuffer:

```
indices vorher   [0,1,2]            ← die halbe Geometrie
indices nachher  [0,1,2,3,4,5]
```

Ohne Fehlermeldung: Der Payload war gültig, es fehlte nur die Hälfte.

### 56.2 Der Indextyp war global

`recorder.indexType` war **ein** Wert für den ganzen Kontext — der des
zuletzt ausgeführten Aufrufs. Zeichnet ein Viewer erst ein großes Mesh mit
`UNSIGNED_INT` und danach ein kleines mit `UNSIGNED_SHORT`, wurde der
U32-Puffer als U16 gelesen:

```
U32-Puffer [0,1,2]  = 12 Byte
als U16 gelesen     = [0,0,1,0,2,0]
geschnitten (3)     = [0,0,1]  →  maxIndex 1  →  2 Vertices
readUnit            →  null    →  das ganze Mesh fehlt
```

Gemessen: `meshCount 1` statt 2. Ein Index über 65535 macht daraus
zusätzlich einen falschen Wert (70000 → 4464) — dann bleiben zwar Dreiecke,
sie zeigen aber auf die falschen Vertices.

### 56.3 Die Lösung

Jeder Chunk trägt jetzt, was zu **seinem** Zeichenaufruf gehört:

```js
unit.chunks.push({ offset, count, indexBuffer, indexType, kind });
```

`readUnit` liest je Chunk aus dessen eigenem Puffer mit dessen eigenem Typ,
teilt den Byte-Offset durch die Elementbreite und hängt alle Teile aneinander.
Der alte Fall — mehrere Aufrufe auf **einen** Indexpuffer mit Byte-Offset —
bleibt gültig; die Gegenprobe steht im Test.

### 56.4 Die Lehre

Zweimal derselbe Fehler wie in Kapitel 49 und 54: Ein Kommentar behauptete
eine Gleichheit („Materialgruppen, ein Mesh"), und die Prüfung, die er
beschrieb, fehlte. Nach der Korrektur des *einen* Teils (Modellmatrix)
blieb der *andere* Teil (Indizes) ungeprüft — weil der Test nur den Fall
prüfte, den der Kommentar nannte.

Eine Korrektur an einem Kommentar ist keine Prüfung des restlichen Satzes.

### 56.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| zweite Gruppe mit eigenem Indexpuffer | fiel weg | kommt an |
| gemischte Indextypen (U16/U32) | U32 als U16 gelesen, Mesh weg | je Aufruf gelesen |
| ein Indexpuffer mit Byte-Offset | richtig | richtig (Gegenprobe) |
| JS-Tests | 99 | 102 |

## 57. `first` wurde gespeichert und nie benutzt

### 57.1 Der Befund

`drawArrays(mode, first, count)` zeichnet ab Vertex `first`. Der Rekorder
schrieb den Wert brav in den Zeichenaufruf (`recordDraw('arrays', count,
first, 0)`) — und `readUnit` las ihn nie.

Gemessen an sechs Vertices, drei bei x = 0 und drei bei x = 100:

```
gl.drawArrays(gl.TRIANGLES, 3, 3)      // nur die zweiten drei
positions vorher  [0,0,0, 1,0,0, 0,1,0, 100,0,0, 101,0,0, 100,1,0]
positions nachher [100,0,0, 101,0,0, 100,1,0]
```

Vorher kamen **alle sechs**: die falschen plus die richtigen, verschmolzen
zu einem Modell, das so nie gezeichnet wurde. Das ist schlimmer als ein
fehlendes Mesh — es ist ein falsches, und es sieht gültig aus.

Ein Viewer, der einen gemeinsamen Puffer in Stücken zeichnet (bei erzeugter
Geometrie, Batching, gepackten Atlasdaten häufig), lieferte damit ein
einziges unbrauchbares Mesh statt mehrerer richtiger.

### 57.2 Die Lösung

`readUnit` bestimmt den Vertexbereich getrennt nach Aufrufart:

| Aufruf | Vertexbereich |
|---|---|
| `drawElements` | `0 … maxIndex + 1` (die Indizes bestimmen ihn) |
| `drawArrays` | `first … first + count` |

Dafür gibt es `readAttributeFrom(binding, size, count, startVertex)` — dieselbe
Leseroutine, nur mit einem Vertex-Versatz. Wichtig: Der Versatz wird **auf
den Puffer-Offset** gerechnet (`offset + startVertex * stride`), nicht auf
die Vertexzahl. Bei interleaved Daten wäre alles andere um den Faktor
Stride falsch.

Der haeufige Fall `first = 0` bleibt unveraendert — die Gegenprobe steht im
Test.

### 57.3 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `drawArrays(mode, 0, count)` | richtig | richtig (Gegenprobe) |
| `drawArrays(mode, first, count)` | alle Vertices ab 0 | ab `first` |
| JS-Tests | 102 | 104 |

---

## 58. Der Zeichenmodus

### 58.1 Befund

`mode` wurde nirgends gespeichert. Jeder Zeichenaufruf galt als
Dreiecksliste (`GL_TRIANGLES`), egal was die Seite anforderte.

Gemessen: ein `drawElements(GL_TRIANGLE_STRIP, 4, ...)` mit den Indizes
`[0,1,2,3]`. Laut Spezifikation sind das zwei Dreiecke. Der Export enthielt
eines, nämlich `[0,1,2]`. Die Hälfte der Fläche fehlte.

Umgekehrt — und schlimmer — ein `drawElements(GL_LINES, 4, ...)`: Aus vier
Linienpunkten wurde ein „Dreieck" gebaut. Das ist keine fehlende Geometrie,
das ist **erfundene**. Ein Drahtgittermodell exportierte als geschlossene
Fläche, die nie gezeichnet wurde.

### 58.2 Ursache

Zwei Stellen, unabhängig voneinander:

1. Die Aufzeichnung (`recordDraw`, `recordInstanced`) bekam den Modus gar
   nicht erst als Parameter. Der Hook las ihn beim Abgreifen von
   `drawElements`/`drawArrays` nicht aus.
2. Auch mit gespeichertem Modus blieb die Rekonstruktion blind: Sie kopierte
   die Indizes des Aufrufs. Für `TRIANGLES` ist das richtig, für alles andere
   nicht.

Beim Einbau kam eine dritte Stelle dazu, die man leicht übersieht: Der Modus
wurde in `recordDraw` gesetzt, aber an der Sammelstelle `chunks.push` nicht
weitergereicht. Die Probe blieb unverändert, ohne Fehlermeldung.

### 58.3 Die Lösung

`appendTriangles(out, values, mode)` übersetzt die Indizes des Aufrufs in
eine Dreiecksliste nach Spezifikation:

| Modus | Wert | Übersetzung |
|---|---|---|
| `POINTS` | 0 | keine Fläche |
| `LINES` | 1 | keine Fläche |
| `LINE_LOOP` | 2 | keine Fläche |
| `LINE_STRIP` | 3 | keine Fläche |
| `TRIANGLES` | 4 | unverändert |
| `TRIANGLE_STRIP` | 5 | `(i-2,i-1,i)` für gerades `i`, `(i-1,i-2,i)` für ungerades |
| `TRIANGLE_FAN` | 6 | `(0,i-1,i)` |

Der Tausch der letzten beiden Indizes beim Streifen ist kein Schönheitsfehler:
Ohne ihn zeigen bei jedem zweiten Dreieck die Flächennormalen nach innen. Das
Modell erscheint gestreift, halb beleuchtet, halb schwarz.

Ein Streifen `[0,1,2,3]` ergibt damit `[0,1,2, 2,1,3]` — und nicht etwa
`[0,1,2, 1,2,3]`, was dieselbe Fläche mit umgekehrter Orientierung wäre.

### 58.4 Die zweite Hälfte: Linien sind kein Mesh

Die erste Fassung ließ Linien einfach weg — und stieß dabei auf ein zweites
Problem, das schon vorher bestand: Der Rückfallweg in `buildPayload` greift
sich den größten Vertexpuffer und baut daraus eine Dreiecksliste. Wer nur
Linien zeichnet, fiel genau dorthin.

Deshalb ist die Antwort jetzt nicht „leer", sondern `null`: Gab es
Zeichen-Einheiten, aber keine hat ein Mesh ergeben, ist der Rückfallweg
falsch. „Nichts" ist die ehrliche Antwort; der Nutzer bekommt den Status
`no-geometry`, statt eine erfundene Fläche zu erhalten.

Damit der Verlust nicht still bleibt, zählt `appendTriangles` die
übersprungenen Grundformen in `skippedPrimitives`. Der Zähler geht über den
Payload (`skippedPrimitives`) an `GlbBuilder.HookResult`, wird von `JsBridge`
als `WEBGL_SKIPPED_PRIMITIVES` gemeldet und von der Oberfläche übersetzt —
dieselbe Kette wie bei `skippedDraws`.

### 58.5 Was auf der Strecke bleibt

glTF 2.0 kennt die Modi selbst (`primitive.mode` 0…6). Ein Liniennetz ließe
sich also verlustfrei ablegen. Der Builder setzt `mode` fest auf 4; Linien
und Punkte als eigene Primitive zu führen ist der nächste Schritt — dann
verschwindet auch die Meldung, weil nichts mehr fehlt.

Bis dahin gilt: Der Export sagt, was er nicht kann. Er tut nicht so, als
wäre nichts gewesen.

### 58.6 Die Attrappe prüfte sich selbst

Beim Umbau zeigte sich ein Fehler in den Tests, der schwerer wiegt als der
eigentliche: Die WebGL-Attrappe definierte `drawElements()` **ohne
Parameter**, und die Tests riefen sie mit der falschen Signatur auf —
`drawElements(count, type, offset)` statt
`drawElements(mode, count, type, offset)`. Der Hook las damit den `count` als
Modus. In den meisten Tests war der `count` zufällig 4, also `GL_TRIANGLES`:
Alles sah richtig aus.

Ein Test mit `count = 5` hätte `GL_TRIANGLE_STRIP` bedeutet und wäre
rot geworden — nur stand so ein Test nie in der Datei.

Eine Attrappe, die die Signatur nicht nachbildet, prüft nicht die
Wirklichkeit, sondern sich selbst. Sie bildet jetzt die echten Signaturen ab
und merkt sich den letzten Aufruf.

### 58.7 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `drawElements(TRIANGLES, …)` | richtig | richtig (Gegenprobe) |
| `drawElements(TRIANGLE_STRIP, 4 Indizes)` | 1 Dreieck | 2 Dreiecke, Winding getauscht |
| `drawElements(TRIANGLE_FAN, 4 Indizes)` | 1 Dreieck | 2 Dreiecke |
| `drawElements(LINES, …)` | 1 erfundenes Dreieck | kein Mesh, `skippedPrimitives` |
| Mischfall Dreiecke + Linien | Linien ignoriert | Dreiecke bleiben, Linien gezählt |
| JS-Tests | 104 | 108 |

---

## 59. texSubImage2D: Argumente um eins verschoben

### 59.1 Befund

Ein vollständiger Textur-Upload über `texSubImage2D` — 2×2, RGBA, ohne
Versatz — wurde nicht erfasst. Der Payload enthielt kein Bild,
`textureCaptured` blieb leer.

### 59.2 Ursache

Die Signatur ist

```
texSubImage2D(target, level, xoffset, yoffset, width, height, format, type, pixels)
```

Der Hook las:

```js
rgbaFromPixels(a[9], a[4], a[5], a[7], a[8])
```

`a[9]` existiert nicht. `data` war immer `undefined`, `rgbaFromPixels` gab
`null` zurück, und `rememberTexture` wurde nie gerufen. Zusätzlich waren
Format und Typ vertauscht. Richtig ist
`rgbaFromPixels(a[8], a[4], a[5], a[6], a[7])`.

Bei der Bildquellen-Variante
(`texSubImage2D(target, level, xoffset, yoffset, format, type, source)`) war
die Breite aus `a[5]` gelesen — das ist der **Typ**, nicht die Breite. Die
Quelle bringt ihre eigene mit.

### 59.3 Warum das niemandem auffiel

Beide Wege — Teil-Update und Voll-Update — taten still nichts. Ein Fehler,
der immer passiert, sieht aus wie ein Merkmal: „Der Rekonstruktionspfad
erfasst keine Texturen." Es gab keinen Fall, in dem es funktionierte und
einen, in dem es nicht funktionierte, den man hätte vergleichen können.

Der vierte Test der Texturreihe (`texImage2D` mit Pixeldaten) lief über den
**anderen** Hook und deckte diesen Pfad nie ab.

---

## 60. FLIP_Y: Texturen standen kopf

### 60.1 Befund

`flipped` wurde bei jeder erfassten Textur gesetzt — beim Pixel-Upload, beim
Teil-Upload und beim Bild-Upload. Gelesen wurde das Feld an keiner Stelle:
nicht in `encodeTexturePng`, nicht in `GlbBuilder.kt`.

Mit `gl.pixelStorei(UNPACK_FLIP_Y_WEBGL, true)` liegt die **erste** Zeile
der Quelldaten im GPU-Puffer unten. Wer die Bytes unverändert in ein PNG
schreibt, bettet die Textur kopfstehend ein. Das Ergebnis ist ein Modell,
das von hinten richtig aussieht und von vorne falsch — mit Schriftzügen auf
dem Kopf.

### 60.2 Die Lösung

`encodeTexturePng` spiegelt die Zeilen, bevor es das `ImageData` schreibt:

```js
for (var r = 0; r < rows; r++) {
  var from = (rows - 1 - r) * rowBytes;
  imgData.data.set(texture.bytes.subarray(from, from + rowBytes), r * rowBytes);
}
```

Ohne die Spiegelung bleibt alles, wie es war. glTF kennt kein FLIP_Y: Die
Bilddaten müssen in der Lage gespeichert werden, in der sie gelesen werden
sollen.

### 60.3 Wie der Test die Spiegelung beweist

Ein Test, der nur prüft, **dass** eine Textur ankommt, merkt nicht, wenn sie
kopfsteht. Die Testattrappe hält deshalb die Pixel fest, die zum Kodieren
geschrieben werden (`canvas.__pixels`), und `document.__created` sammelt die
erzeugten Elemente — sonst käme der Test an den Canvas nicht heran.

Die Probe: drei Zeilen, rot/grün/blau, `FLIP_Y` an. Gespeichert werden muss
blau/grün/rot. Die Gegenprobe mit `FLIP_Y` aus erwartet die ursprüngliche
Reihenfolge.

### 60.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `texSubImage2D` vollständig | nie erfasst | im Payload |
| `texSubImage2D` Teilrechteck | nie erfasst | bewusst nicht als ganze Textur |
| `UNPACK_FLIP_Y_WEBGL` an | Textur steht kopf | gespiegelt |
| `UNPACK_FLIP_Y_WEBGL` aus | richtig | richtig (Gegenprobe) |
| JS-Tests | 108 | 112 |

---

## 61. Die Größengrenze schwieg bei teilweisem Verlust

### 61.1 Befund

`MAX_PAYLOAD_BYTES` begrenzt die aufgezeichneten Rohdaten auf 24 MB. Wird
sie erreicht, setzt der Rekorder `oversize = true`. Gemeldet wurde das nur
in einem einzigen Fall:

```js
if (recorder.oversize && recorded.length === 0) return 'too-large';
```

Das heißt: nur wenn **gar kein** Puffer durchkam. Gemessen an einem
gezeichneten Dreieck plus einem 25-MB-Puffer:

```
oversize: true
Status:   payload-sent      (also Erfolg)
Felder:   …, skippedDraws, skippedPrimitives   (kein Hinweis)
```

Der Export enthielt das eine Dreieck. Das zweite Bauteil fehlte, und nichts
sagte es. Ein Modell mit halbem Rumpf sieht aus wie ein Modell.

Das ist derselbe Fehlertyp wie bei `MAX_DRAW_CALLS` (Kapitel 55): Ein
Zähler läuft mit, aber der Verlust erreicht die Oberfläche nicht.

### 61.2 Warum die Grenze in Bytes und nicht in Vertices zählt

Weil die Bytes das sind, was den WebView-Speicher sprengt. Ein Payload aus
20000 Vertices (280 KB roh) ergibt 1,15 MB JSON — Faktor 4,3 durch die
Dezimaldarstellung der Fließkommazahlen. Die Grenze greift also, bevor der
JSON-String unhandlich wird.

### 61.3 Die Lösung

`recorder.droppedBytes` zählt die verworfenen Bytes. Der Wert geht als
`droppedBytes` in den Payload, wird zu `GlbBuilder.HookResult.droppedBytes`
(`Long`, weil 24 MB × mehrere Puffer nicht in einen `Int` passen müssen)
und von `JsBridge` als `WEBGL_PAYLOAD_TRUNCATED` in Megabyte gemeldet.

MB statt Bytes, weil „25165824" niemand liest und „25 MB" jeder versteht.

### 61.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Grenze komplett überschritten | `too-large` | `too-large` (unverändert) |
| Grenze teilweise überschritten | Erfolg ohne Hinweis | Meldung mit MB-Zahl |
| Ohne Verlust | kein Feld | `droppedBytes: 0` (Gegenprobe) |
| JS-Tests | 112 | 114 |

---

## 62. Instanzierte Kopien versickerten im Payload

### 62.1 Befund

Das Skript zählte bei jedem `drawElementsInstanced`/`drawArraysInstanced`
zwei Werte: `instanceDraws` und `instanceCount`. Beide standen im Payload.

Gelesen hat sie **niemand**. `GlbBuilder` kannte die Felder nicht, `HookResult`
hatte sie nicht, `JsBridge` meldete nichts. Gemessen an einem Dreieck mit
zwei Instanzen:

```
instanceDraws: 1   instanceCount: 2
Positionen:    [0,0,0, 1,0,0, 0,1,0]      — ein Dreieck
```

Die zweite Kopie fehlte. Das Modell sah aus wie ein Einzelstück, und nichts
sagte, dass es zwei sein sollten.

### 62.2 Warum die Kopien nicht einfach verdoppelt werden

Weil das Raten wäre. Ein Instanz-Attribut ist ein `VEC3`, `VEC4` oder
`MAT4` — was der Shader damit macht, steht im Shader, und den liest niemand.
Die drei üblichen Deutungen:

| Attribut | Shader benutzt es als | Ergebnis bei Raten |
|---|---|---|
| `VEC3` | Translation | Kopien an der richtigen Stelle |
| `VEC3` | Farbe | Kopien am Ursprung, alle bunt |
| `MAT4` | Modellmatrix | Kopien am Ursprung, falsch skaliert |

Zwei von drei Deutungen erzeugen Kopien, die **wie echte aussehen und an der
falschen Stelle stehen**. Der Verlust ist sichtbar (ein Teil fehlt), das
Erfundene ist es nicht. Nach der Regel „im Zweifel die Zuordnung wählen,
deren Fehler sichtbar und korrigierbar ist" bleibt es beim Melden.

### 62.3 Die Lösung

`HookResult.instanceCount` liest den Wert, `JsBridge` meldet
`WEBGL_INSTANCES_FLATTENED`, wenn mehr als eine Instanz gezeichnet wurde. Die
Meldung nennt die Zahl und sagt, warum die Kopien fehlen.

Der nächste Schritt wäre, die Instanz-Attribute *mit* den Puffern
aufzuzeichnen und den Shader zu lesen — dann lässt sich die Semantik belegen
statt raten. Das ist ein eigener Auftrag.

### 62.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `drawArraysInstanced(…, 2)` | 1 Kopie, keine Meldung | 1 Kopie, Meldung mit Zahl |
| nicht instanzierte Szene | kein Feld | kein Feld (Gegenprobe) |
| Kotlin liest `instanceCount` | nein | ja |
| JS-Tests | 114 | 114 (unverändert) |

---

## 63. Der Rückfallweg meldete keinen Verlust

### 63.1 Befund

Neben dem Weg über Zeichen-Einheiten gibt es einen zweiten, älteren
Rekonstruktionspfad (`v: 1`, `source: 'webgl-buffer'`). Er greift, wenn
`splitUnits` nichts findet — also auf Seiten, die ihre Attribute
ausschließlich in Vertex-Array-Objekten setzen und nie
`vertexAttribPointer` im Hook-Zustand aufrufen.

Dieser Weg schrieb nur `drawCount`. Gemessen an 300 Zeichenaufrufen:

```
skippedDraws im Recorder: 44
Payload:                  v: 1, kein skippedDraws, kein meshCount
Parser setzt:             meshCount = 1, skippedDraws = 0
```

44 fehlende Meshes, kein Wort. Dasselbe Muster wie in Kapitel 55, 58, 61
und 62: Die Verlustfelder wurden bei jeder neuen Meldung nachgezogen — nur
in diesem Zweig nicht.

### 63.2 Warum das leicht übersehen wird

Die beiden Zweige enden in **zwei** `return`-Anweisungen mit zwei fast
gleichen Objekten. Wer ein Feld ergänzt, sieht nur den Zweig, den er gerade
vor sich hat. Der zweite ist 250 Zeilen tiefer und wird von den meisten
Tests nicht erreicht, weil die Testseiten Attribut-Layouts setzen.

Eine Prüfung, die das systematisch findet: alle Felder des einen Payloads
gegen den Parser halten. Genau so wurde dieser Befund gefunden — zwei Felder
(`drawCount`, `instanceDraws`) tauchten im Parser nicht auf, die Suche nach
dem Grund führte zum zweiten Zweig.

### 63.3 Die Lösung

Der v1-Payload bekommt dieselben Verlustfelder:

```js
meshCount: 1,
droppedTriangles: 0,
instanceDraws: recorder.instanceDraws || 0,
instanceCount: recorder.instanceCount || 0,
skippedDraws: recorder.skippedDraws || 0,
skippedPrimitives: recorder.skippedPrimitives || 0,
droppedBytes: recorder.droppedBytes || 0
```

`meshCount: 1` ist hier keine Schätzung: Dieser Weg baut **ein** Mesh aus
einem Puffer. Bisher setzte der Parser denselben Wert als Vorgabe — jetzt
steht er da, wo er hingehört.

`drawCount` bleibt ohne Parser-Gegenstück: Es ist eine Zahl über die Szene,
kein Verlust, und wird nicht gemeldet. Ein Feld, das nichts aussagt, muss
niemand lesen.

### 63.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| v1-Payload mit Verlust | kein Hinweis | `skippedDraws` gefüllt |
| v1-Payload ohne Verlust | kein Hinweis | Werte 0 (Gegenprobe) |
| Erreichbarkeit des Wegs | — | eigener Test mit layoutloser Attrappe |
| JS-Tests | 114 | 116 |

---

## 64. Stille Filter: verworfene Quads und gesperrte Texturen

### 64.1 Befund

Zwei Zähler liefen im Skript und erreichten niemanden:

| Feld | Bedeutung | gelesen von |
|---|---|---|
| `filteredQuads` | Vollbild-Quads, als Blit erkannt und verworfen | niemand |
| `textureBlocked` | Textur war CORS-gesperrt, nicht lesbar | niemand |

Ein systematischer Vergleich aller `recorder`-Felder gegen `GlbBuilder.kt`
förderte beide zutage — dieselbe Prüfung, die in Kapitel 63 den zweiten
Payload-Zweig aufdeckte.

### 64.2 Warum das gegen die Vorgabe verstößt

Der Nutzer hat Maximalfidelity verlangt. Ein Filter, der still arbeitet, ist
das Gegenteil: Er nimmt Daten weg und sagt es nicht. Wer ein flaches Modell
mit vier Vertices in `[-1,1]` exportiert, bekommt eine leere Datei — und
erfährt nicht, dass sein Modell als Blit-Quad eingeordnet wurde.

Bei `textureBlocked` ist es noch klarer: „Textur fehlt" ist bei fremden
Modell-Hostern die häufigste Beobachtung. Der Grund (CORS) lag vor und wurde
nicht mitgeteilt.

### 64.3 Lösung

Beide Felder gehen in beide Payload-Zweige, `HookResult` liest sie,
`JsBridge` meldet `WEBGL_FILTERED_QUADS` (mit Anzahl) bzw.
`WEBGL_TEXTURE_BLOCKED` (ohne Zahl). Die Attrappe kennt jetzt einen Schalter
`taintedCanvas`, damit der CORS-Fall testbar ist.

---

## 65. texImage2D: Signaturen am Typ unterschieden

### 65.1 Befund

`texImage2D` hat zwei Signaturen:

```
texImage2D(target, level, internalformat, width, height, border, format, type, pixels)  // 9
texImage2D(target, level, internalformat, format, type, source)                        // 6
```

Der Hook unterschied sie so:

```js
if (typeof a[3] === 'number' && typeof a[4] === 'number') { /* Pixel */ }
else { /* Bildquelle */ }
```

Bei der kurzen Variante ist `a[3]` das **Format** (`RGBA` = 6408) und `a[4]`
der **Typ** — beides Zahlen. Also lief **jeder Bild-Upload in den
Pixelzweig**, las `a[8]` (bei sechs Argumenten `undefined`) und verwarf die
Textur kommentarlos.

### 65.2 Lösung

Die Unterscheidung nach Argumentzahl, weil das die einzige verlässliche
Angabe ist:

```js
if (a.length >= 9) { /* Pixel */ }
else if (a.length >= 6 && a[5]) { /* Bildquelle, Format in a[3] */ }
```

### 65.3 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `texImage2D(…, w, h, …, pixels)` | erfasst | erfasst (Gegenprobe) |
| `texImage2D(…, format, type, bild)` | verworfen | erfasst |

---

## 66. Der Bild-Upload warf und niemand merkte es

### 66.1 Befund

Nach den Korrekturen aus Kapitel 65 kam immer noch keine Textur an. Eine
Instrumentierung des Pfades zeigte:

```
cis fmt=6408 w=2
ctx=true
remember
REMEMBER-WURF rememberTexture is not defined
```

`captureImageSource` steht **außerhalb** von `installOn(gl)`;
`rememberTexture` stand **innerhalb**. Der Aufruf warf bei jedem Bild-Upload
einen `ReferenceError` — und der umgebende `try/catch` fing ihn ab.

### 66.2 Warum das so lange unentdeckt blieb

Drei Gründe, die zusammenkommen:

1. **`try/catch` ohne Meldung.** Der Hook ist voll davon („darf die Seite
   nicht stören"), und ein verschluckter `ReferenceError` sieht aus wie ein
   fehlendes Feature.
2. **Die anderen Texturwege lagen innerhalb von `installOn`** — Pixel- und
   Teil-Upload funktionierten. Es gab also erfolgreiche Fälle, an denen man
   sich orientieren konnte.
3. **Genau der kaputte Weg ist der häufigste.** Ein Viewer lädt ein PNG und
   ruft `texImage2D` mit dem Bild auf. Die funktionierenden Wege (rohe
   Pixelpuffer) sind bei Modell-Viewern die Ausnahme.

### 66.3 Lösung

`rememberTexture` steht jetzt neben `capturedTexture`, also dort, wo beide
Pfade sie sehen. Dazu ein Test, der den Bild-Upload abdeckt — vorher gab es
keinen.

### 66.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Bild-Upload (6 Argumente) | `ReferenceError`, keine Textur | Textur im Payload |
| Bild ohne Maße | — | kein 1x1-Ersatzbild |
| ohne Bildquelle | kein Feld | kein Feld (Gegenprobe) |
| JS-Tests | 116 | 122 |

---

## 67. Linien gehören in die Datei, nicht in eine Meldung

### 67.1 Befund

Runde 58 hatte Linien korrekt von Dreiecken getrennt — und sie dann
weggeworfen, nur mit einer Meldung. Das war ehrlich, aber falsch: glTF 2.0
kennt `primitive.mode` selbst.

| Modus | Wert | glTF kann es |
|---|---|---|
| POINTS | 0 | ja |
| LINES | 1 | ja |
| LINE_LOOP | 2 | ja |
| LINE_STRIP | 3 | ja |
| TRIANGLES | 4 | ja |

Ein Drahtgittermodell ergab eine leere Datei, obwohl die Datei es hätte
aufnehmen können. Die Meldung war der Ersatz für eine Funktion, die es
schon gab.

### 67.2 Die Lösung

`appendTriangles` sammelt Linienindizes in eine zweite Liste (statt sie zu
zählen):

| Modus | Übersetzung |
|---|---|
| LINES | Paare: `(0,1), (2,3), …` |
| LINE_STRIP | fortlaufend: `(0,1), (1,2), …` |
| LINE_LOOP | fortlaufend **plus** `(n-1, 0)` |
| POINTS | keine Linien — bleibt Meldung |

`GlbBuilder` schreibt sie als zweites Primitiv mit `mode: 1`, das dieselben
Attribut-Accessors teilt.

### 67.3 Drei Fallen, die dabei auffielen

1. **`!mode` fängt `mode === 0`.** In `appendTriangles` stand
   `if (!mode || mode === GL_TRIANGLES)`. `!0` ist `true`, also wurde eine
   **Punktwolke als Dreiecksliste kopiert**: aus vier Punkten ein Dreieck
   plus ein überzähliger Index. Gemessen: `POINTS` mit vier Indizes ergab
   `indices [0,1,2]`. Der Test dafür war der neue POINTS-Test — er war
   zuerst rot und deckte damit einen Fehler auf, den die Runde davor
   eingebaut hatte.
2. **Der Rückfall „ohne Indizes = 0..n-1" gilt nur für Dreiecke.** Bei einem
   Liniemodell hätte er aus den Linien-Vertices ein Flächennetz gebaut. Jetzt
   bleibt die Dreiecksliste leer, und das Dreiecks-Primitiv entfällt — ein
   Accessor mit `count 0` wäre laut Spec ungültig.
3. **`vertexCount >= 3` ist für Linien zu streng.** Eine einzelne Linie hat
   zwei Vertices. Die Validierung kennt jetzt den Unterschied.

### 67.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `drawElements(LINES, 4)` | kein Mesh, Meldung | zwei Linien im GLB |
| `LINE_STRIP` | Meldung | fortlaufende Paare |
| `LINE_LOOP` | Meldung | geschlossener Ring |
| `POINTS` | erfundenes Dreieck | kein Mesh, Meldung |
| reines Liniemodell | leere Datei | nur Linien-Primitiv |
| JS-Tests | 122 | 125 |

---

## 68. Geteilte Attribute wurden doppelt gezählt

### 68.1 Befund

Mit den Linien-Primitives aus Kapitel 67 teilen sich zwei Primitives eines
Meshes dieselben Attribut-Accessors. `GlbParser` zählte aber:

```kotlin
if (positionCount != null) vertices += positionCount
```

je Primitiv. Ein Modell mit 4 Vertices, einem Dreiecks- und einem
Linien-Primitiv ergab `vertexCount = 8`. Die Zahl steht in der
Detailansicht — sie war dort schlicht falsch.

### 68.2 Warum es auffiel

Der Test für Kapitel 67 prüfte zunächst nur `triangleCount` und
`lineCount` und blieb deshalb grün. Erst beim Nachrechnen der Erwartungen
gegen die Parserlogik fiel auf, dass `vertices` zweimal addiert wird.
Die Assertion auf `vertexCount` kam dazu — und wird den Fehler künftig
fangen.

### 68.3 Die Lösung

Ein `Set` der bereits gezählten POSITION-Accessoren:

```kotlin
if (positionCount != null && positionIdx >= 0 &&
    countedPositionAccessors.add(positionIdx)) {
    vertices += positionCount
}
```

Die Zähler für Dreiecke, Linien und Punkte bleiben je Primitiv richtig: Sie
hängen am Modus und an den Indizes, nicht an den geteilten Attributen.

### 68.4 Ein Testfehler, kein Produktionsfehler

Der CI-Lauf 82 war rot, weil ein anderer Test in derselben Runde eine
falsche Erwartung hatte:

```kotlin
assertCount(0L, stats.triangleCount, "keine erfundenen Flaechen")   // falsch
```

`GlbParser` lässt Zähler bei 0 auf `null` (`takeIf { it > 0 }`) — „kein
Feld" und „null Dreiecke" sind dieselbe Aussage. Richtig ist
`assertNull(stats.triangleCount)`. Die **Produktionslogik war korrekt**;
korrigiert wurde der Test.

### 68.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Modell mit geteilten Attributen | `vertexCount` doppelt | einfach gezählt |
| reines Liniemodell | — | `triangleCount` null (Test) |
| JS-Tests | 125 | 125 |

---

## 69. Eine Meldung, die es nie gab

### 69.1 Befund

Die Dokumentation führte `compressedTexImage2D` in der Tabelle „Nicht
erfasst" und schrieb:

> Ohne Dekoder nicht in ein Standardbild zu bringen; ein Dekoder wäre eine
> eigene Bibliothek. **Gemeldet über `textureBlocked`.**

Gemessen: der Hook existierte nicht.

```
compressedTexImage2D gepatcht: false
textureBlocked: undefined
textureCaptured: undefined
```

Der Zähler blieb leer. Ein Viewer mit ASTC-Texturen lieferte ein Modell ohne
Textur und ohne Grund — und die Dokumentation behauptete das Gegenteil.

### 69.2 Warum das die schlimmere Art Fehler ist

Ein fehlender Hook fällt auf, wenn jemand den Fall prüft. Eine **Behauptung
in der Dokumentation** verhindert genau diese Prüfung: Wer liest, dass der
Fall gemeldet wird, prüft ihn nicht mehr. Der Fehler war damit an der Stelle
gesichert, an der er hätte auffallen müssen.

Beim Aufräumen einer Grenze gehört dazu, sie zu **messen**, nicht nur zu
beschreiben.

### 69.3 Die Lösung

`compressedTexImage2D` und `compressedTexSubImage2D` werden angehängt und
zählen in `recorder.compressedTextures`. Dekodiert wird nicht — das bleibt
richtig begründet:

- Die Bytes sind GPU-Kompression (ETC2, ASTC, S3TC), kein Bildformat.
- glTF 2.0 kennt sie nicht. Basis Universal (`KHR_texture_basisu`) ist ein
  anderes Format, kein Dekoder für diese Bytes.
- Ein ASTC-Dekoder wäre eine eigene Bibliothek — gegen die Leitplanke „keine
  externen Abhängigkeiten".

Die Meldung nennt Anzahl und Format, damit klar ist, dass es nicht um eine
einzelne Textur geht.

### 69.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `compressedTexImage2D` | kein Hook, keine Meldung | gezählt, `WEBGL_COMPRESSED_TEXTURES` |
| Dokumentation | behauptete eine Meldung | beschreibt den Hook |
| JS-Tests | 125 | 127 |

---

## 70. drawArrays war für Linien ein Totalverlust

### 70.1 Befund

Nachdem Linien als eigenes Primitiv funktionierten (Kapitel 67), blieb eine
Lücke: **per `drawArrays` gezeichnete Linien kamen gar nicht an.**

`readUnit` übersprang jeden Index-Chunk, der nicht `elements` war:

```js
if (chunk.kind !== 'elements') continue;
```

Bei Dreiecken fiel das nicht auf: Der Rückfall „ohne Indizes = alle
Vertices" traf oft dasselbe Ergebnis. Bei Linien war es Totalverlust —
gemessen:

```
drawArrays(GL_LINES, 0, 4)  →  Status 'no-geometry'
```

Ein Drahtgitter, das per `drawArrays` gezeichnet wird (häufig bei erzeugter
Geometrie), verschwand vollständig.

### 70.2 Die Lösung, und zwei Folgefehler

`drawArrays`-Chunks liefern die Indizes selbst (`0..count-1`). Beim Einbau
zeigten sich zwei Fehler, die an der Grenze zwischen alter und neuer
Berechnung lagen:

1. **Doppelter Versatz.** Die Indizes aus `drawArrays` sind *relativ* zu
   `first`, weil `readAttributeFrom` bereits um `vertexBase` verschiebt.
   Absolute Indizes (`first + i`) verschoben doppelt: `drawArrays(TRIANGLES,
   3, 3)` ergab plötzlich keinen Payload mehr. Die Indizes sind jetzt
   relativ.
2. **`neededVertices` aus relativen Indizes.** Die Formel `maxIdx + 1` gilt
   nur ohne Versatz. Jetzt `vertexBase + maxIdx + 1`.

### 70.3 Zwei Untergrenzen, die für Linien zu streng waren

| Stelle | vorher | jetzt |
|---|---|---|
| `mergeUnits`: `totalVertices < 3` | eine Linie = kein Modell | 2, wenn Linien vorhanden |
| `readUnit`: `spanEnd - first >= 3` | `first` ignoriert bei 2 Vertices | 2 für die Linienmodi |

Der zweite war besonders unangenehm: Bei `drawArrays(LINES, 2, 2)` blieb
`vertexBase` auf 0, gelesen wurden also die **ersten** beiden Vertices des
Puffers statt der gezeichneten — (0,0,0),(1,0,0) statt (50,0,0),(51,0,0).
Ein Modell an der richtigen Stelle, mit dem falschen Inhalt.

### 70.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `drawArrays(LINES, 0, 4)` | `no-geometry` | zwei Linien |
| `drawArrays(LINES, 2, 2)` | falsche Vertices | nur der gezeichnete Bereich |
| `drawArrays(TRIANGLES, 3, 3)` | richtig | richtig (Gegenprobe) |
| JS-Tests | 127 | 130 |

---

## 71. Die Untergrenzen lagen an der falschen Stelle

### 71.1 Befund

Nach der Linien-Arbeit (Kapitel 67–70) blieben zwei Grenzen übrig, die an
den Puffer statt an den Zeichenmodus gebunden waren:

**a) `maxVertices < 3`.** Ein Puffer mit genau zwei Vertices wurde
abgelehnt, bevor der Modus überhaupt geprüft war. Gemessen:
`drawArrays(GL_LINES, 0, 2)` auf einem Zwei-Vertex-Puffer ergab
`no-geometry`. Eine einzelne Linie ist selten, aber sie ist ein Modell.

**b) `spanEnd - firstVertex < 3` ohne Folge.** Wenn zu wenige Vertices für
den Modus gezeichnet wurden, wurde der Block einfach **übersprungen** —
und `neededVertices` blieb auf `maxVertices`, also *alle* Vertices im
Puffer. Gemessen:

```
Puffer: 3 Vertices (0,0,0), (5,0,0), (0,5,0)
Aufruf: drawArrays(GL_TRIANGLES, 0, 2)     ← nur zwei gezeichnet
Export: positions alle drei, indices [0,1,2]
```

Ein Dreieck aus einem Vertex, der nie gezeichnet wurde. Genau der Fehlertyp,
den die Linien-Runde abstellen sollte — und er steckte im eigenen Code
dieser Runde.

### 71.2 Die Lösung

Die Grenze gehört dorthin, wo der Modus bekannt ist:

```js
var spanNeeded = (mode === LINES || mode === LINE_LOOP || mode === LINE_STRIP)
  ? 2 : 3;
if (spanEnd - firstVertex >= spanNeeded) { /* übernehmen */ }
else { arrayChunkTooSparse = true; }        // ← der fehlende Zweig
```

Im `readUnit` fällt die Puffergrenze auf 2 (für Linien), im Rückfallweg
bleibt sie bei 3 — dieser Weg baut **immer** ein Dreiecksnetz und kennt keinen
Modus. Bei zwei Vertices wäre es dort eine erfundene Fläche.

### 71.3 Warum mehrschichtige Verteidigung die Gegenprobe täuschte

Eine Gegenprobe mit `vertexCount < 2` blieb grün: Eine zweite Prüfung
(`indices.length < 3 && lines.length < 2` in `mergeUnits`) fing den Fall
ab. Die Verteidigung ist also mehrschichtig — gut für die Laufzeit, schlecht
für die Prüfbarkeit einer einzelnen Zeile. Erst die Mutation beider Schichten
zusammen machte den Test rot.

Das ist kein Fehler, aber eine Lehre: **Eine Gegenprobe, die grün bleibt,
beweist nicht, dass die Zeile tot ist — sie kann auch doppelt gesichert
sein.** Der Test 133 prüft das *Verhalten* (kein Modell aus zwei Vertices),
und das ist die richtige Ebene.

### 71.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| eine Linie (zwei Vertices) | `no-geometry` | Linie im GLB |
| `drawArrays(TRIANGLES, 0, 2)` | erfundene Fläche | `no-geometry` |
| `drawArrays(TRIANGLES, 0, 3)` | richtig | richtig (Gegenprobe) |
| JS-Tests | 130 | 134 |

---

## 72. Eine Änderung, die nichts änderte

### 72.1 Der Fehler in der Korrektur

In Kapitel 71 habe ich zwei Grenzen im Rekorder angepasst. Die erste war
richtig (zwei Vertices genügen für eine Linie, wenn der Modus bekannt ist).
Die zweite war **wirkungslos** — und schlimmer: sie kam mit einem Kommentar,
der eine Begründung behauptete, die nicht stimmte.

```js
// Zwei Vertices genuegen fuer eine Linie (siehe readUnit). Der
// Rueckfallweg hat keine Modusinformation, aber ein Puffer mit zwei
// VEC3 ist eher eine Linie als ein Fehler.
if (hintedCount >= 2) { ... }
```

Zwei Dinge waren daran falsch:

1. **Der Zweig kann keine Linie erzeugen.** Er ruft `readAttribute` auf und
   füllt `positions` — aber die Modusinformation existiert in diesem Pfad
   nicht. Aus zwei Vertices würde also nie eine Linie, sondern höchstens ein
   Dreieck aus zwei Punkten.
2. **Er war ohnehin wirkungslos.** Direkt darunter steht `vertexCount < 3 →
   return null`. Was der Zweig bei zwei Vertices läse, würde gleich wieder
   verworfen.

### 72.2 Die Messung

```
Puffer: 2 Vertices, gebunden an Attribut 0, kein drawArrays
  mit >= 2:  no-geometry, 0 Payloads
  mit >= 3:  no-geometry, 0 Payloads     ← identisch
Puffer: 3 Vertices, gleicher Aufbau
  mit >= 2:  payload-sent, [0,0,0, 5,0,0, 0,5,0]
```

Die beiden Fassungen verhalten sich gleich. Die zweite Grenze schützt also
nichts, was die erste nicht schon schützt. Und in der Heuristik darunter
(`floatsFromBuffer`) liest der Rückfallweg sowieso denselben Puffer — die
Verengung auf „nur wenn das Layout passt" ändert am Ergebnis nichts.

### 72.3 Die Korrektur der Korrektur

Die Grenze steht wieder auf 3, jetzt mit einem Kommentar, der die Messung
nennt statt einer Absicht. Das ist der eigentliche Punkt dieses Kapitels:

> Ein Kommentar, der eine Begründung behauptet, ist eine Behauptung wie jede
> andere. Er muss gemessen werden.

Beim Schreiben der Linien-Features entstanden in vier Runden **vier**
Grenzen dieses Typs (Kapitel 70, 71, 72). Drei waren echte Fehler. Diese
hier war keiner — aber sie sah aus wie einer, und das ist teurer als der
Fehler selbst: Sie hätte den nächsten Leser glauben lassen, der Rückfallweg
könne Linien.

### 72.4 Stand

| Prüfung | Ergebnis |
|---|---|
| zwei Vertices ohne Modus | `no-geometry` (unverändert) |
| drei Vertices ohne Modus | Modell (unverändert) |
| Kommentar im Code | nennt die Messung |
| JS-Tests | 134/0 |

---

## 73. Die Tangente, die zur Farbe wurde

### 73.1 Der Befund

VEC4-Attribute sind in WebGL nicht eindeutig: `COLOR_0` (RGBA) und `TANGENT`
(xyz + Vorzeichen in w) haben dieselbe Form. Der Rekorder unterscheidet sie
an der Werteverteilung — `hasTangentShape` prüft, ob `w` fast immer ±1 ist
und die Richtung auch ins Negative zeigt.

Zwei Bedingungen verhinderten, dass diese Prüfung je zum Zug kam:

```js
if (!tangentLayout && uvLayout && cand.index > uvLayout.index &&   // (a)
    hasTangentShape(cand, vertexCount)) { ... }

// in hasTangentShape:
if (!values || values.length < 16) return false;                    // (b)
```

* **(a)** verlangte eine UV-Ebene. Ein Modell mit Tangente, aber ohne
  TEXCOORD — keine Normal Map, aber TANGENT im Puffer — fiel in den
  Farbe-Zweig.
* **(b)** verlangte vier Vertices. Ein einzelnes Dreieck hat drei.

### 73.2 Die Messung

```
Tangente (-0.7, 0, 0.7, -1) je Vertex, 3 Vertices, kein UV
  -> colors [-0.7, 0, 0.7, -1] x3, tangents: undefined

gleiche Daten, 4 Vertices
  -> tangents: JA
```

Der zweite Fall zeigt (b) isoliert: **ein Vertex mehr entscheidet**, ob die
Tangente ankommt. Eine Grenze, die von der Vertexzahl eines Dreiecks
abhängt, ist keine Eigenschaft der Geometrie.

### 73.3 Warum die 16 dort stand

`16` ist die Länge von vier VEC4-Werten — die Größe *eines halben
Prüf-Samples*. Sie sollte sicherstellen, dass genug Werte für eine
Verteilung vorliegen. Das ist ein legitimes Anliegen, aber die Zahl war an
den Prüfstand gekoppelt, nicht an die Aussage: „w ist fast immer ±1" lässt
sich ab zwei Vertices prüfen, darunter gibt es keine Verteilung.

Der Fix setzt die Grenze auf `8` (zwei VEC4) und lockert (a) zu
`(!uvLayout || cand.index > uvLayout.index)` — die Reihenfolge-Heuristik
bleibt, wo sie greifen kann, und blockiert nicht mehr, wo sie es nicht kann.

### 73.4 Was die Unterscheidung nicht kann

Eine Tangente mit lauter positiven Komponenten und `w = 1` ist von einer
Vertexfarbe **nicht** unterscheidbar — beide liegen in [0,1] mit vollem
vierten Feld. Der Rekorder entscheidet dann für Farbe. Das ist die
ehrlichere Wahl (ein violettes Modell fällt auf, eine fehlende Tangente
nur bei Normal Mapping), und Test 137 hält es fest.

### 73.5 Stand

| Fall | vorher | jetzt |
|---|---|---|
| Tangente ohne UV, 3 Vertices | Vertexfarbe | Tangente |
| Tangente ohne UV, 4 Vertices | Tangente | Tangente |
| Tangente mit UV | Tangente | Tangente |
| echte Vertexfarbe | Farbe | Farbe (Gegenprobe) |
| JS-Tests | 134 | 137 |

---

## 74. Der Puffer, der nur eine Größe war

### 74.1 Der Befund

WebGL kennt zwei Wege, einen Puffer zu füllen. Der übliche ist ein Aufruf:

```js
gl.bufferData(gl.ARRAY_BUFFER, new Float32Array(daten), gl.STATIC_DRAW);
```

Der zweite legt erst den Platz an und füllt ihn später in Teilen — das
Muster, das Engines mit Chunk-Streaming, Worker-Threads oder nachträglich
berechneten Daten verwenden:

```js
gl.bufferData(gl.ARRAY_BUFFER, 36, gl.STATIC_DRAW);   // nur die Größe
gl.bufferSubData(gl.ARRAY_BUFFER,  0, new Float32Array([0, 0, 0]));
gl.bufferSubData(gl.ARRAY_BUFFER, 12, new Float32Array([1, 0, 0]));
gl.bufferSubData(gl.ARRAY_BUFFER, 24, new Float32Array([0, 1, 0]));
```

Der Rekorder verlor diesen zweiten Fall vollständig. Gemessen:

```
bufferData(size = 36) + 3x bufferSubData(0 | 12 | 24)
  -> no-geometry, 0 Payloads
```

### 74.2 Warum

Zwei Zeilen, die zusammen ein Loch ergaben:

```js
// in bufferData:
if (typeof data !== 'number') { remember(...); }   // Zahl -> nichts gemerkt

// in bufferSubData:
if (buffer && buffer.__threedData && chunk) { /* in vorhandene Bytes */ }
else if (chunk) { remember(gl, target, chunk, 0); }   // <- hier landete es
```

Weil `bufferData(size)` keine Bytes ablegte, hatte der Puffer kein
`__threedData`. Der erste `bufferSubData` fiel damit in den `else`-Zweig und
legte **das Teilstück als ganzen Puffer** ab — und zwar an Offset 0,
unabhängig vom echten Offset. Danach hatte der Puffer Daten, also schrieben
alle weiteren Aufrufe in ein 12-Byte-Array hinein, in das nichts mehr passte.

Zwei Fehler in einem Zweig: falsche Länge **und** verlorener Versatz.

### 74.3 Der Fix

`bufferData(target, size)` merkt sich die Größe am Puffer
(`__threedByteSize`). Der erste `bufferSubData` legt den Puffer in voller
Größe an — genullt, wie die Spezifikation es für `bufferData` vorschreibt —
und schreibt das Teilstück an seinen Offset. Jeder weitere Aufruf schreibt in
die vorhandenen Bytes.

Der Offset ist jetzt das, was er ist: eine Position im Puffer. Damit wird
auch die Reihenfolge der Aufrufe gleichgültig — gemessen mit den Vertices in
umgekehrter Folge (4, 3, 2, 1, 0), Ergebnis korrekt.

### 74.4 Warum die Lücke so lange unentdeckt blieb

Alle bisherigen Tests benutzten den Ein-Aufruf-Weg. Er ist der häufigere, und
er funktionierte. Der Zwei-Schritt-Weg trat erst auf, als ich begann, die
**stillen Ausnahmen** im Rekorder durchzugehen: 29 Stellen mit
`catch (e) { /* ignore */ }`. Jede davon ist ein Ort, an dem ein Fehler
verschwindet, ohne dass jemand es merkt — und dieser hier war keine Ausnahme,
sondern ein `else`-Zweig, der etwas Falsches tat, statt nichts zu tun.

`bufferSubData` ohne vorhergehendes `bufferData` bleibt weiterhin
abgelehnt (`no-geometry`): Ohne bekannte Größe ist nicht entscheidbar, ob der
Puffer vollständig ist, und ein geratener Rest wäre schlimmer als nichts.

### 74.5 Stand

| Aufbau | vorher | jetzt |
|---|---|---|
| `bufferData(daten)` | Modell | Modell |
| `bufferData(size)` + `bufferSubData` | `no-geometry` | Modell |
| Teilfüllung in beliebiger Reihenfolge | `no-geometry` | Modell |
| `bufferSubData` ohne `bufferData` | `no-geometry` | `no-geometry` |
| Indexpuffer über `bufferSubData` | kein Index | Index |
| JS-Tests | 137 | 141 |

---

## 75. Der stille `return`

### 75.1 Der Befund

`remember()` hütet drei Grenzen. Zwei davon meldeten ihren Verlust:

```js
if (recorded.length >= MAX_BUFFERS) return;              // 64 — keine Meldung
if (totalRecordedBytes() + size > MAX_PAYLOAD_BYTES) {   // 24 MB
  recorder.oversize = true;
  recorder.droppedBytes = (recorder.droppedBytes || 0) + size;
  return;
}
```

Die erste Zeile war ein nacktes `return`. Ein Puffer jenseits der
Anzahlgrenze verschwand ohne Spur. Gemessen:

```
70 Puffer angelegt, der gezeichnete war der 70.
  -> payload-sent, droppedBytes: 0, oversize: false
```

Ein Modell mit sieben Bauteilen erscheint mit einem — und keine Zahl im
gesamten Export nennt die anderen sechs.

### 75.2 Warum die Anzahlgrenze überhaupt existiert

`MAX_BUFFERS = 64` ist eine Gedächtnisgrenze: Jeder Puffer liegt als Kopie
im Speicher der WebView, und eine Szene mit hunderten kleinen Puffern
(Partikel, Instanz-Attribute, Debug-Daten) würde den Export zum Stehen
bringen. Die Grenze ist berechtigt — ihr **Schweigen** war es nicht.

### 75.3 Der Fix und seine Folge

Der Zweig zählt jetzt wie der darunter: Bytes, `oversize` und zusätzlich die
Zahl der Puffer. Damit war der Verlust sichtbar — und sofort zeigte sich der
nächste Fehler:

```
216 Byte verloren  ->  "Rund 1 MB Geometrie passten nicht in einen
                       Durchgang (Grenze 24 MB)"
```

`megabytes = (droppedBytes / (1024*1024)).coerceAtLeast(1)` — die 1 war
freundlich gemeint und machte aus 216 Byte eine Aussage über die
**Bytegrenze**, die hier gar nicht gegriffen hatte. Sechs fehlende Puffer
und zu wenig Bytes für einen einzigen sind zwei verschiedene Ursachen; sie
in eine Meldung zu zwingen erzeugt eine Zahl, die falsch ist.

Das Feld `droppedBuffers` trennt sie. Die neue Meldung nennt die Zahl der
Puffer und die richtige Grenze (64). Die Byte-Meldung bleibt für den Fall,
den sie beschreibt.

### 75.4 Die Lehre

Ein `return` ohne Zähler ist die kompakteste Form von stillem Verlust. Beim
Durchgehen der 29 `catch (e) { /* ignore */ }`-Stellen war keine dabei, die
etwas verschluckte — der Fehler stand in einem `if`, das gar keinen Fehler
sah. **Stille ist nicht an `catch` gebunden.**

### 75.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| 70 Puffer, 64 erlaubt | `droppedBytes: 0`, keine Meldung | `droppedBuffers: 6`, Meldung |
| Meldungstext | „Rund 1 MB (Grenze 24 MB)" bei 216 Byte | „6 Puffer (Grenze 64)" |
| Export unter der Grenze | 0 | 0 (Gegenprobe) |
| JS-Tests | 141 | 143 |

---

## 76. Der Fehler, den kein Test finden konnte

### 76.1 Der Befund

CI-Lauf 98 war rot. Die Ursache stand in einer Zeile, die ich in Kapitel 75
geschrieben hatte:

```kotlin
Kind.WEBGL_DROPPED_BUFFERS ->
    t.bridgeWebglDroppedBuffersFmt(value)        // value: String, erwartet Int
```

Fünf Nachbarzweige darüber machen es richtig (`value.toIntOrNull() ?: 0`).
Diese eine Zeile nicht.

### 76.2 Warum kein Test das gefunden hat

Drei Prüfungen liefen vor dem Commit, alle grün:

| Prüfung | Was sie sieht | Was sie nicht sieht |
|---|---|---|
| JS-Test 142/143 | Feld `droppedBuffers` im Payload | den Kotlin-Aufruf |
| Kotlin-Test (neu) | Text in DE und EN, Zahl, Grenze | ob der Aufruf typkorrekt ist |
| Quelltext-Inspektion | ob `WEBGL_DROPPED_BUFFERS` irgendwo steht | ob es kompiliert |

Das ist keine Lücke im Testdesign, sondern eine Eigenschaft der Testpyramide:
**Typen prüft der Compiler, nicht der Test.** Ein Test, der `text(Kind, "6", t)`
aufruft, ist selbst typkorrekt — er kann den falschen Aufruf daneben nicht
bemerken.

### 76.3 Die Konsequenz für diese Umgebung

In dieser Sandbox gibt es kein JDK und kein Android-SDK. Kotlin wird
**nicht** kompiliert; geprüft wird per Quelltext-Inspektion. Damit ist die
CI die erste Instanz, die Typfehler sieht — mit rund neun Minuten Latenz
und ohne Logzugriff.

Das ist eine harte Grenze und keine Ausrede. Was daraus folgt:

* Bei jeder Änderung an `BridgeMessages.text` gehört ein Blick auf die
  **Signatur** der aufgerufenen Methode, nicht nur auf ihren Namen.
* `value` ist immer ein `String`. Jede `…Fmt(count: Int)` braucht
  `value.toIntOrNull() ?: 0`; jede `…Fmt(reason: String)` nimmt `value`.
* Ein grüner JS-Test sagt nichts über Kotlin, ein grüner Inspektions-Test
  sagt nichts über Typen.

### 76.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| CI-Lauf 98 | rot (Typfehler) | — |
| CI-Lauf 100 | — | grün |
| JS-Tests | 143 | 143 |
| Doku | Kapitel 75 | Kapitel 76 |

---

## 77. Der Puffer, der in Stücken gezeichnet wird

### 77.1 Der Befund

Ein Puffer, der in mehreren `drawArrays`-Aufrufen stückweise gezeichnet
wird, ist das häufigste Muster **erzeugter** Geometrie: Chunk-Streaming,
Worker-Threads, Text-Atlas, Terrain-Kacheln.

```js
gl.drawArrays(gl.TRIANGLES, 0, 3);   // Dreieck A, Vertices 0..2
gl.drawArrays(gl.TRIANGLES, 3, 3);   // Dreieck B, Vertices 3..5
```

Gemessen:

```
positions: [0,0,0, 1,0,0, 0,1,0]          ← nur drei Vertices
indices:   [0,1,2, 0,1,2]                 ← Dreieck A doppelt, B fehlt
```

Beide Aufrufe landen in **einer** Einheit (gleicher Puffer, gleicher
Stride, gleiche Matrix) — das ist richtig. Aber `readUnit` kannte nur
**einen** `arrays`-Bereich, den ersten:

```js
var arrayChunk = null;
for (...) { if (chunk.kind === 'arrays') { arrayChunk = chunk; break; } }
```

Sein `first` wurde zur Basis für alles. Der zweite Bereich erzeugte seine
Indizes 0..count-1 — relativ zu seinem *eigenen* `first`, also wieder ab
null. Zwei Dreiecke, die auf verschiedene Vertices zeigen, wurden zu einem
doppelten.

### 77.2 Die Ironie

Der Kommentar an dieser Stelle beschrieb den Fall bereits korrekt:

> Ein Viewer, der einen gemeinsamen Puffer in Stücken zeichnet (häufig bei
> erzeugter Geometrie), lieferte damit ein einziges unbrauchbares Mesh
> statt mehrerer richtiger.

Der Fix, der darunter stand, deckte aber nur den **ersten** Bereich ab. Die
Diagnose war richtig, die Reparatur zu eng — und der Test dazu prüfte
genau einen Aufruf.

### 77.3 Der Fix

Die Einheit umfasst jetzt den Bereich vom kleinsten `first` bis zum größten
`first + count`. Jeder Bereich erzeugt seine Indizes relativ zu dieser
gemeinsamen Basis:

```js
var spanFirst = Infinity, spanLast = 0;
for (jeder arrays-Chunk) {
  if (zu kurz fuer den Modus) { chunk.__threedTooShort = true; continue; }
  spanFirst = min(spanFirst, first); spanLast = max(spanLast, first + count);
}
vertexBase = spanFirst; neededVertices = spanLast;
// je Chunk:
var firstOffset = chunk.first - vertexBase;
seq = [firstOffset .. firstOffset + count - 1];
```

### 77.4 Die zwei Regeln, die zusammengehören

Der erste Anlauf des Fixes brach Test 133 (Kapitel 71). Das ist eine
nützliche Kollision, weil sie zeigt, dass zwei Aussagen gleichzeitig gelten
müssen:

1. **Ein zu kurzer Bereich wird übersprungen**, nicht die Einheit — ein
   `drawArrays(TRIANGLES, 0, 2)` neben einem vollständigen Dreieck darf
   das Dreieck nicht mitreißen.
2. **Ist kein Bereich brauchbar, liefert die Einheit nichts** — sonst
   greift der Rückfall „alle Vertices im Puffer", und aus zwei gezeichneten
   Vertices wird ein Dreieck aus einem nie gezeichneten.

Regel 1 allein lässt Kapitel 71 zurückkehren (gemessen: `positions
[0,0,0, 5,0,0, 0,5,0]`, `indices [0,1,2]`). Regel 2 allein lässt 77.1
zurückkehren. Beide zusammen sind der Fall:
`arrayChunkTooSparse && spanNothingUsable`.

### 77.5 Stand

| Aufbau | vorher | jetzt |
|---|---|---|
| Zwei Stücke, TRIANGLES | `[0,1,2,0,1,2]` | `[0,1,2,3,4,5]` |
| Drei Stücke, gemischte Modi | Linie bei 0, Stück 3 fehlt | Dreieck+Linie+Dreieck getrennt |
| Dreieck + zu kurzes Stück | `no-geometry` | Dreieck bleibt |
| Einzelaufruf zu kurz | `no-geometry` | `no-geometry` (gehalten) |
| JS-Tests | 143 | 146 |

---

## 78. Zwei Indexarten in einer Liste

### 78.1 Der Befund

Kapitel 77 machte sichtbar, dass `readUnit` mehrere `drawArrays`-Bereiche
zusammenfassen muss. Dabei entstand ein Fehler, den es vorher nicht gab —
weil vorher nur ein Bereich gelesen wurde:

```js
drawElements(4, 3, [0,1,2]);   // Indizes ABSOLUT: 0,1,2
drawArrays(4, 3, 3);           // Vertices 3,4,5 — Indizes RELATIV zur Basis
```

Gemessen:

```
positions: [10,0,0, 11,0,0, 10,1,0]      ← nur die letzten drei
indices:   [0,1,2, 0,1,2]                ← beide ab null
```

### 78.2 Warum

Die beiden Indexarten haben verschiedene Bezugspunkte, und beides ist für
sich richtig:

* Ein **Element-Index** zeigt direkt in den Vertexpuffer. Er ist absolut;
  er kann auf jeden Vertex zeigen, auch auf den letzten.
* Ein **drawArrays-Index** ist eine Position innerhalb des Aufrufs. `first`
  sagt, wo der Aufruf beginnt — der Index selbst zählt ab dort, also
  relativ.

In einer Einheit mit beiden Sorten gibt es keinen Versatz, der für beide
stimmt. Wird die Basis aus den Arrays-Bereichen bestimmt, verschiebt sich
die Vertexliste unter den Element-Indizes weg: Aus `[0,1,2]` auf die
letzten drei Vertices wird `[0,1,2]` auf die falschen.

### 78.3 Die Lösung

**Sobald ein Element-Chunk in der Einheit ist, muss die Basis 0 sein.**

Seine Indizes können auf jeden Vertex zeigen — also muss die Vertexliste
bei 0 beginnen. Das kostet die Vertices vor dem ersten gezeichneten
Bereich, wenn der Puffer am Anfang ungenutzt ist. In glTF ist ein
Accessor mit unbenutzten Vertices erlaubt, und ein paar Kilobyte sind
billiger als ein verschobenes Modell.

Die Alternative — Element-Indizes um die Basis verschieben — wäre auch
gegangen, aber sie ändert *absolute* Indizes, um sie an eine *relative*
Konvention anzupassen. Die Basis auf 0 zu setzen lässt jede Indexart in
ihrer eigenen Konvention und ist damit die kleinere Annahme.

### 78.4 Eine Zeile, die nichts tat

Der erste Anlauf enthielt zusätzlich:

```js
if (neededVertices < maxVertices) neededVertices = maxVertices;
```

Sie war wirkungslos. Die Zuweisung weiter unten (`maxVertices` gegen
`vertexBase + maxIdx + 1`) setzt den Wert ohnehin — und mit `vertexBase = 0`
liegt `maxIdx + 1` per Definition unter `maxVertices`, also wurde der
frühere Wert überschrieben. Gemessen: entfernt, kein Test ändert sich.

Das ist derselbe Typ wie Kapitel 72: eine Zeile mit plausiblem Kommentar,
die nichts bewirkt. Der Unterschied ist, dass ich sie diesmal vor dem
Commit gemessen habe statt danach.

### 78.5 Stand

| Aufbau | vorher | jetzt |
|---|---|---|
| `drawElements` + `drawArrays`, gleicher Puffer | 3 von 6 Vertices, `[0,1,2,0,1,2]` | 6 Vertices, `[0,1,2,3,4,5]` |
| nur `drawArrays` ab Vertex 3 | Basis = 3 | Basis = 3 (gegengeprüft) |
| JS-Tests | 146 | 148 |

---

## 79. Das Attribut, das für alle wegfiel

### 79.1 Der Befund

Ein Modell mit Textur kam ohne Texturkoordinaten an — und alle acht
Verlustfelder standen auf 0:

```
droppedTriangles=0 droppedBytes=0 skippedDraws=0 skippedPrimitives=0
filteredQuads=0 textureBlocked=false compressedTextures=0 droppedBuffers=0
uvs: FEHLEN
```

Der Aufbau, der das auslöst: ein Positionspuffer mit sechs Vertices, in
zwei Stücken gezeichnet, mit **je eigenem UV-Puffer**:

```js
gl.drawArrays(4, 0, 3);   // UV-Puffer U1 (drei UVs)
gl.drawArrays(4, 3, 3);   // UV-Puffer U2 (drei UVs, andere Werte)
```

### 79.2 Die Ursache

Die beiden Aufrufe teilen den Positionspuffer, also landen sie nach Kapitel
77 in **einer** Einheit. Die Einheit trägt aber nur *ein* Layout-Set — das
des ersten Aufrufs:

```js
uvLayout = U1        // drei UVs, also sechs Werte
vertexCount = 6      // die ganze Einheit
readAttribute(uvLayout, 2, 6)   // braucht zwölf Werte, U1 hat sechs
  -> null
```

`readAttribute` liefert korrekt nichts, weil der Puffer zu kurz ist. Das
Ergebnis ist ebenfalls richtig — was falsch war, ist das **Schweigen**: Ein
Attribut war vorhanden, wurde verworfen, und keine Zahl nannte es.

### 79.3 Zwei verschiedene Stille

Beim Nachgehen fanden sich zwei getrennte Wege, auf denen ein Attribut
verschwinden kann, und beide waren stumm:

1. **Eine Einheit, mehrere Puffer** (dieses Kapitel): Das Layout stammt vom
   ersten Aufruf und ist zu kurz für die ganze Einheit. Der Verlust
   entsteht in `readUnit`.
2. **Mehrere Einheiten, teilweise vorhanden**: `mergeUnits` übernimmt ein
   Attribut nur, wenn *jede* Einheit es hat — sonst bliebe die Ebene halb
   gefüllt, und die fehlenden Einheiten bekämen UV (0,0), also die falsche
   Texturstelle. Die Regel ist richtig, der Verlust war still.

Beide zählen jetzt in `droppedAttributes`.

### 79.4 Warum nicht einfach übernehmen

Die naheliegende Reaktion wäre, den UV-Puffer U2 doch zu lesen. Das geht
nicht: Das Attribut-Layout ist Teil der Einheit, nicht des Aufrufs. Um zwei
verschiedene UV-Puffer in einer Einheit zu unterstützen, müsste jede Einheit
in Aufrufe zerfallen — dann wären es zwei Meshes mit je drei Vertices, und
die Geometrie wäre zerschnitten. Das ist ein eigener Umbau, kein Fix, und
er würde die Fallback-Pfade treffen, die auf ganzen Einheiten arbeiten.

Die ehrliche Zwischenlösung: nicht übernehmen (halb gefüllt wäre falsch),
aber sagen.

### 79.5 Stand

| Aufbau | vorher | jetzt |
|---|---|---|
| Sechs Vertices, zwei UV-Puffer (3+3) | `uvs` fehlt, keine Meldung | `uvs` fehlt, `droppedAttributes: 1`, Meldung |
| Nur ein UV-Puffer für alle Stücke | UVs kommen an | UVs kommen an, Zähler 0 (Gegenprobe) |
| JS-Tests | 148 | 150 |

---

## 80. Dieselbe Stille auf dem anderen Weg

### 80.1 Der Befund

Kapitel 79 hat `droppedAttributes` für den Hauptweg eingeführt. Der
Rückfallweg — die Rekonstruktion ohne Zeichenaufrufe — hat dieselbe
Längenprüfung und dieselbe Stille:

```js
var uvBinding = findBinding(2, 2, used);
var uvs = uvBinding ? readAttribute(uvBinding, 2, vertexCount) : null;
if (uvs && uvs.length !== vertexCount * 2) uvs = null;   // weg, ohne Zähler
```

Gemessen: sechs Positionen, drei UVs, kein `drawArrays`:

```
Status: payload-sent, v: 1
uvs: fehlt
droppedAttributes: 0
```

Ob der Nutzer eine Meldung bekam, hing damit davon ab, **welcher Pfad
gegriffen hat** — und das ist eine Eigenschaft der Seite, nicht des
Verlusts.

### 80.2 Warum das ein eigener Befund ist

Der Hauptweg und der Rückfallweg sind zwei Programme mit demselben
Auftrag. Sie teilen sich Hilfsfunktionen (`readAttribute`,
`findBinding`), aber nicht die Buchführung. Jede Verbesserung an der
Meldung muss beide erreichen — sonst entsteht eine Berichterstattung, die
von Implementierungsdetails abhängt.

Das ist der dritte Fall dieser Art in dieser Runde (nach `droppedBuffers`,
das nur im v2-Payload stand, bevor ich die Stelle prüfte, und
`compressedTextures`, Kapitel 69). Die Lehre ist jedes Mal dieselbe: **Ein
Feld, das nur auf einem Pfad gesetzt wird, ist ein Feld, das manchmal
lügt.**

### 80.3 Der Fix

Drei Zähler im Rückfallweg, an denselben drei Stellen wie im Hauptweg:
Normale, UVs, Farben. Die Bedingung ist jeweils `binding vorhanden &&
Leseergebnis null` — also genau der Fall, in dem ein geprüfter Puffer
verworfen wird. Ein fehlendes Layout zählt nicht: Das ist kein Verlust,
sondern eine Szene ohne dieses Attribut.

### 80.4 Stand

| Pfad | Aufbau | vorher | jetzt |
|---|---|---|---|
| v2 (readUnit) | zwei UV-Puffer in einer Einheit | 0 | 1 |
| v1 (Rückfall) | UV-Puffer zu kurz | 0 | 1 |
| v1, passende Längen | — | 0 | 0 (Gegenprobe) |
| JS-Tests | | 150 | 152 |

---

## 81. Die zweite UV-Ebene, die nur ein Pfad kannte

### 81.1 Der Befund

Der Hauptweg kennt seit Kapitel 67 zwei UV-Ebenen (`uvs`, `uvs2`) — für
Lightmaps und Detailtexturen. Der Rückfallweg las nur **ein** VEC2:

```js
var uvBinding = findBinding(2, 2, used);
var uvs = uvBinding ? readAttribute(uvBinding, 2, vertexCount) : null;
```

Gemessen mit zwei VEC2-Puffern und keinem `drawArrays`:

```
Status: payload-sent, v: 1
uvs:   da
uvs2:  fehlt        ← still
```

Ein Modell mit Lightmap kommt damit ohne zweite Ebene an. Die Textur landet
auf der falschen Ebene oder gar nicht — und nichts sagt es.

### 81.2 Die Reihenfolge war ebenfalls falsch

Der erste Anlauf des Fixes las beide Ebenen, aber vertauscht: `uvs` bekam
die Werte von U2, `uvs2` die von U1. Die Ursache:

```js
findBinding(preferredIndex, ...)   // 1. prüft preferredIndex, 2. die Schleife
findBinding(2, 2, used)            // findet also U2 zuerst
```

`TEXCOORD_0` liegt konventionsgemäß an Attribut 1, `TEXCOORD_1` an 2. Der
Aufruf bevorzugte für die *erste* Ebene den Index 2 und griff damit die
zweite Ebene zuerst ab. Gemessen nach dem Fix: `uvs [0,0,1,0,0,1]`,
`uvs2 [0.5,0.5,…]` — mit vertauschter Bevorzugung genau umgekehrt.

Das ist der Grund, warum die Bevorzugung `findBinding(1, 2, used)` lautet und
nicht `findBinding(2, 2, used)`: Die Zahl im Aufruf ist eine **Vermutung über
die Konvention**, und eine falsche Vermutung tauscht still zwei Ebenen.

### 81.3 Die Prüfung, dass die Bevorzugung nicht zu streng ist

`findBinding` fällt auf die Schleife zurück, wenn der bevorzugte Index nicht
passt. Gemessen mit dem UV-Puffer an Attribut 3 und an Attribut 7: beide
Fälle liefern die UVs korrekt. Die Bevorzugung ordnet nur, sie schließt
nichts aus.

### 81.4 Stand

| Aufbau | vorher | jetzt |
|---|---|---|
| v1, zwei VEC2 an Index 1 und 2 | `uvs` da, `uvs2` fehlt | beide da, richtige Reihenfolge |
| v1, ein VEC2 | `uvs` da | `uvs` da, `uvs2` weg (Gegenprobe) |
| v1, VEC2 an Index 3 oder 7 | `uvs` da | `uvs` da (Bevorzugung schließt nichts aus) |
| JS-Tests | 152 | 154 |

---

## 82. Die Tangente, die auf dem anderen Weg wieder Farbe wurde

### 82.1 Der Befund

Kapitel 73 hat für den Hauptweg geklärt, dass ein VEC4 eine Farbe **oder**
eine Tangente sein kann. Der Rückfallweg hatte diese Unterscheidung nicht:

```js
var colorBinding = findBinding(3, 4, used);
var colors = colorBinding ? readAttribute(colorBinding, 4, vertexCount) : null;
```

Gemessen mit einer Tangente `(-0.7, 0, 0.7, -1)` an Attribut 6:

```
Status: payload-sent, v: 1
colors: [-0.7, 0, 0.7, -1]      ← eine Richtung als Farbe
tangents: (fehlt)
```

Negative Farbkomponenten sind in glTF nicht verboten, aber sie sind ein
sicheres Zeichen: Eine Vertexfarbe liegt in `[0,1]`. Eine **negative**
Farbe kommt praktisch nicht vor — eine Tangente mit `w = -1` schon.

### 82.2 Der zweite, schwierigere Teil

Der naheliegende Fix — „wenn es wie eine Tangente aussieht, ist es eine" —
reicht nicht, denn eine Szene kann **beide** haben. Der erste Anlauf sah
so aus:

```js
var colorBinding = findBinding(3, 4, used);
if (colorBinding && hasTangentShape(colorBinding, vertexCount)) {
  tangentBinding = colorBinding;
  colorBinding = null;
  var freiesVEC4 = findBinding(3, 4, used);   // sucht ERNEUT ab Index 3
  ...
}
```

`findBinding` liefert genau **ein** Layout — und das ist das erste
passende. Lag die Farbe an Index 3 und die Tangente an 6, wurde das
Farb-Layout als Tangente erkannt, und die erneute Suche begann wieder bei
Index 3, wo die Farbe schon „verbraucht" war. Gemessen: `colors da,
tangents FEHLT`.

### 82.3 Die Lösung: erst sammeln, dann verteilen

```js
var vec4Kandidaten = [];         // ALLE freien VEC4-Layouts
for (...) { if (size === 4 && frei) vec4Kandidaten.push(...); }
vec4Kandidaten.sort(...)         // Farbe zuerst, dann nach Index
for (jeder Kandidat) {
  if (hasTangentShape(...)) tangentBinding = ...;
  else                      colorBinding = ...;
}
```

Der Sortierschlüssel ist die Form, nicht die Lage: Was wie eine Farbe
aussieht, zuerst. Die Lage ordnet nur innerhalb der gleichen Form. Damit
ist auch der vertauschte Fall abgedeckt — Tangente an Index 3, Farbe an
6 —, gemessen und in Test 157 gehalten.

### 82.4 Dieselbe Klasse, drittes Mal

Kapitel 73 (Hauptweg), dieses Kapitel (Rückfallweg) und Kapitel 81 (zweite
UV-Ebene) sind derselbe Fehlertyp: **eine Regel, die auf einem Pfad gilt
und auf dem anderen fehlt.** Die drei Kapitel sind der Preis dafür, dass
die beiden Programme getrennt gewachsen sind.

### 82.5 Stand

| Aufbau | vorher | jetzt |
|---|---|---|
| v1: nur Tangente | `colors` = Richtung, `tangents` fehlt | `tangents` da, keine Farbe |
| v1: nur Farbe | `colors` da | `colors` da (Gegenprobe) |
| v1: Farbe@3 + Tangente@6 | nur Farbe | beide |
| v1: Tangente@3 + Farbe@6 | nur Farbe | beide |
| JS-Tests | 154 | 157 |

---

## 83. Die Farbe, die als Leuchtnormale exportiert wurde

### 83.1 Der Befund

Kapitel 82 hat den Rückfallweg für **VEC4** getrennt (Farbe oder Tangente).
Für **VEC3** hatte er dieselbe Unterscheidung nie bekommen:

```js
var normalBinding = findBinding(1, 3, used);
var normals = normalBinding ? readAttribute(normalBinding, 3, vertexCount) : null;
```

glTF erlaubt `COLOR_0` mit **drei** Komponenten. Ein solches Modell hat
also zwei VEC3-Attribute, die nicht zu unterscheiden sind — außer an der
Form. Gemessen mit einer VEC3-Farbe `(0.2, 0.4, 0.6)` an Index 5:

```
Status: payload-sent
normals: [0.20000000298023224, 0.4000000059604645, 0.6000000238418579]
colors:  (fehlt)
```

Das Modell wird also mit einer „Normale" beleuchtet, die keine ist — es
erscheint falsch schattiert und/oder fleckig —, und seine Vertexfarben
fehlen. Es ist derselbe Fehlertyp wie Kapitel 82, nur eine Komponente
kleiner.

### 83.2 Was die Form hergibt

`hasNormalShape` prüft: Einheitslänge (Toleranz 0.05) bei über 80 % der
Vertices, sonst negative Anteile bei über 20 %. Gemessen an je drei
Vertices:

| Werte | Normale? | richtig? |
|---|---|---|
| `(0,0,1)` | ja | ja |
| `(-1,0,0)` | ja | ja |
| `(0.2,0.4,0.6)` | nein | ja |
| weiss `(1,1,1)` | nein | ja |
| `(0.5,0.5,0.5)` | nein | ja |
| schwarz `(0,0,0)` | nein | ja |
| rot `(1,0,0)` | ja | **falsch** |

Der letzte Fall ist die Grenze der Methode, und sie ist unvermeidbar:
`(1,0,0)` **ist** ein gültiger Einheitsvektor. Ein Modell mit einer
einfarbigen roten Vertexfarbe wird als Normale gelesen. Die Entscheidung
bleibt: **im Zweifel Normale**, weil eine falsche Normale nur die
Beleuchtung trifft, eine falsche Farbe aber das ganze Aussehen. Dieselbe
Güterabwägung wie in Kapitel 73.4.

### 83.3 Die Umsetzung — und eine Sortierung, die nichts tat

Die freien VEC3-Layouts werden gesammelt, und **jeder** Kandidat landet
nach seiner Form in einem von zwei Fächern:

```js
for (jeder freie VEC3-Kandidat) {
  if (hasNormalShape(kandidat)) { if (!normalBinding)  normalBinding  = kandidat; }
  else                          { if (!color3Binding)  color3Binding  = kandidat; }
}
if (!normalBinding && !color3Binding && kandidaten.length) normalBinding = kandidaten[0];
```

Der erste Anlauf sortierte die Kandidaten vorher noch nach Form („Normale
zuerst, dann nach Index"). Die Gegenprobe zeigte: **ohne diese Sortierung
bleiben alle Tests grün.** Der Grund ist einleuchtend — die Schleife prüft
die Form ohnehin für jeden Kandidaten selbst, die Sortierung konnte das
Ergebnis gar nicht ändern. Sie ist entfernt; die Lage wirkt nur noch
dadurch, dass die Kandidaten in Index-Reihenfolge gesammelt werden.

Eine VEC3-Farbe wird auf **RGBA** erweitert (Alpha 1), weil der Builder
`COLOR_0` als VEC4 schreibt. Ohne die Erweiterung wäre der Puffer ein
Viertel zu kurz.

### 83.4 Stand

| Aufbau (v1) | vorher | jetzt |
|---|---|---|
| nur Normale `(0,0,1)` | Normale | Normale (Gegenprobe) |
| nur Farbe `(0.2,0.4,0.6)` | Normale = Farbwerte | Farbe RGBA, keine Normale |
| Normale@1 + Farbe@5 | nur Normale | beide |
| Farbe@1 + Normale@5 | nur Normale | beide |
| JS-Tests | 157 | 160 |

Gegenproben: alte Logik (jedes VEC3 ist Normale) ⇒ 2 rot; Form immer
„Normale" ⇒ 2 rot; RGB-Erweiterung entfernt ⇒ 2 rot; Farb-Fach entfernt
⇒ 2 rot; Sortierung entfernt ⇒ **grün** (deshalb entfernt).

---

## 84. Die Farbe, die dieses Mal wirklich verschwand

### 84.1 Der Befund

Kapitel 83 hat dem Rückfallweg die VEC3-Farbe beigebracht — samt
Umwandlung auf RGBA. Was das neue Stück **nicht** hatte, war ein Zähler
für den Fall, dass es nicht funktioniert:

```js
if (!colors && color3Binding) {
  var rgb3 = readAttribute(color3Binding, 3, vertexCount);
  if (rgb3 && rgb3.length === vertexCount * 3) {   // stiller Ausgang
    ...
  }
}
```

Gemessen mit einer VEC3-Farbe, die nur Werte für **zwei von drei**
Vertices hat:

```
Status: payload-sent
colors: (fehlt)
droppedAttributes: 0
```

Die Farbe fehlt, und niemand erfährt es. Genau derselbe Fehler wie in
Kapitel 60 und 80, ein Kapitel später als der Fix, der ihn hätte
verhindern sollen. Das ist die wiederkehrende Eigenheit dieser
Untersuchung: **Jedes neue Lesestück bringt seinen eigenen stillen
Ausgang mit**, wenn man nicht sofort einen Zähler danebenstellt.

### 84.2 Warum der vorhandene Zähler nicht greift

Drei Zeilen weiter oben steht bereits:

```js
if (colorBinding && !colors) recorder.droppedAttributes = ... + 1;
```

Das half hier nicht, und zwar aus einem nachvollziehbaren Grund:
`colorBinding` zeigt auf die **VEC4**-Farbe. Ist eine VEC3-Farbe im
Spiel, ist `colorBinding` `null` — der Zweig wird nie betreten. Der neue
Lesezugriff braucht seinen eigenen Zähler, direkt an seinem eigenen
Ausgang:

```js
if (!rgb3 || rgb3.length !== vertexCount * 3) {
  recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
}
```

### 84.3 Die Meldung ist vollständig

Der Weg zum Nutzer war bereits gebaut (Kapitel 60):

| Stufe | Feld | Zustand |
|---|---|---|
| Recorder (JS) | `droppedAttributes` | jetzt auch für VEC3-Farben |
| Parser (Kotlin) | `HookResult.droppedAttributes` | liest das Feld (Zeile 639) |
| Bridge (Kotlin) | `WEBGL_DROPPED_ATTRIBUTES` | `> 0` ⇒ Meldung (Zeile 389) |
| Text (i18n) | DE/EN | seit Kapitel 79/60 vorhanden |

Ein neuer Zähler ohne Leser wäre keine Information — hier ist der Leser
schon da, es fehlte nur die Zahl.

### 84.4 Stand

| Aufbau (v1) | vorher | jetzt |
|---|---|---|
| VEC3-Farbe, 2 von 3 Vertices | `colors` fehlt, `droppedAttributes` 0 | `droppedAttributes` 1 |
| VEC3-Farbe, vollständig | `colors` da, 0 | `colors` da, 0 (Gegenprobe) |
| JS-Tests | 160 | 162 |

Gegenproben: Zähler entfernt ⇒ 1 rot; Zähler immer ⇒ 1 rot (der
Gegenproben-Test schlägt an, weil eine gelungene Farbe als Verlust
gemeldet würde).

---

## 85. Die Knochen, die als Farbe exportiert wurden

### 85.1 Der Befund

Die Kapitel 73, 82, 83 und 84 haben den VEC4 auf **zwei** Bedeutungen
untersucht: Farbe und Tangente. Ein VEC4 im Vertexpuffer kann aber **vier**
Dinge sein, denn glTF legt Skinning-Daten genauso ab:

| Attribut | Form | Wertebereich |
|---|---|---|
| `COLOR_0` | VEC4 (auch VEC3) | `[0,1]` |
| `TANGENT` | VEC4 | `[-1,1]`, `w` = ±1 |
| `WEIGHTS_0` | VEC4 | `[0,1]`, Summe je Vertex = 1 |
| `JOINTS_0` | VEC4 ganzzahlig | kleine Indizes, 0…~64 |

Gemessen, beide Wege, jeweils drei Vertices:

```
JOINTS_0   UBYTE (0,0,0,0)      -> colors [0,0,0,0]   x3, droppedAttributes 0
WEIGHTS_0  FLOAT (1,0,0,0)      -> colors [1,0,0,0]   x3, droppedAttributes 0
WEIGHTS_0  FLOAT (0.5,0.5,0,0)  -> colors [0.5,0.5,0,0] x3, droppedAttributes 0
```

Zwei sehr unangenehme Ergebnisse, und beide sind **stumm**:

- `JOINTS_0` schreibt eine **schwarze** Vertexfarbe (alle Indizes 0). Das
  Modell wird schwarz — und da glTF eine schwarze Farbe erlaubt, sieht es
  aus wie ein Materialfehler, nicht wie ein Exportfehler.
- `WEIGHTS_0` schreibt die Gewichte als Farbe. Bei der häufigsten
  Ruhepose `(1,0,0,0)` wird das Modell **rot**.

In beiden Fällen fehlt das eigentliche Attribut. Ein GLB ohne Skelett
kann Skinning-Daten ohnehin nicht verwenden — aber es darf nicht
**stattdessen** eine erfundene Farbe bekommen.

### 85.2 Wie man sie unterscheidet

Drei Merkmale, nach Verlässlichkeit geordnet:

**1. Der Typ, mit `normalized` (sicher).** Die glTF-Spezifikation verlangt
für `COLOR_0` aus Ganzzahlen ausdrücklich `normalized: true`; `JOINTS_0`
wird dagegen **roh** gelesen, sonst wäre der Index kein Index. Die
Unterscheidung ist damit keine Heuristik, sondern eine Zusage der Spec:

```js
var info = typeInfo(layout.type);
if (!info || !info.int) return false;   // JOINTS_0 ist ganzzahlig
if (layout.normalized) return false;    // und nie normalized
```

Der zweite Teil ist nicht überflüssig. Eine **weiße** Ganzzahl-Farbe
`(255,255,255,255)` ist normiert lauter Einsen — also vier Ganzzahlen und
damit exakt die Form von `JOINTS_0`. Ohne die `normalized`-Prüfung wird
sie verworfen. Gemessen: mit Prüfung `colors [1,1,1,1]`, ohne Prüfung
`colors` fehlt.

**2. Die Summe (gute Vermutung).** Gewichte summieren sich je Vertex zu 1;
das tut keine Farbe. Gemessen gegen je drei Vertices:

| Werte | Summe = 1? | Farbe? |
|---|---|---|
| `(1,0,0,0)` | ja | nein |
| `(0.5,0.5,0,0)` | ja | nein |
| `(0.25,0.25,0.5,0)` | ja | nein |
| `(0.2,0.4,0.6,1)` | nein | ja |
| `(1,1,1,1)` | nein | ja |

Die Grenze ist offensichtlich: Eine Farbe, deren vier Kanäle sich zu 1
summieren, ist von Gewichten nicht zu unterscheiden. Deshalb steht diese
Prüfung **zuletzt** — Typ und `normalized` entscheiden vorher.

**3. Der Wertebereich (Gürtel und Hosenträger).** Knochen-Indizes sind
kleine, nicht-negative Ganzzahlen.

### 85.3 Der Fehler im Fehler

Die erste Fassung des Fixes wirkte im Hauptweg und **nicht** im
Rückfallweg — dieselbe Doppelspur wie in Kapitel 80 bis 84. Ursache war
zwei Zeilen weiter unten:

```js
// Nichts passt auf „Farbe": das erste bleibt Farbe, damit kein Layout
// ungenutzt liegen bleibt.
if (!colorBinding && !tangentBinding && vec4Kandidaten.length > 0) {
  colorBinding = vec4Kandidaten[0];
}
```

Dieser Rückfall machte die eben getroffene Entscheidung zunichte: Das
`JOINTS_0` war korrekt erkannt und verworfen — und wurde eine Zeile später
doch als Farbe gesetzt. Gemessen: `jointBinding` gesetzt, `colors`
trotzdem `[0,0,0,0]`. Der Rückfall gilt jetzt nur noch, wenn **kein**
Skinning-Attribut erkannt wurde:

```js
if (!colorBinding && !tangentBinding && !jointBinding && !weightBinding && ...)
```

Das ist der lehrreichste Teil dieses Kapitels: Ein neuer Zweig am Anfang
einer Kette kann von einem alten Rückfall am Ende der Kette aufgehoben
werden. Wer nur den neuen Zweig prüft, sieht den Fehler nicht.

### 85.4 `isFloatBinding` heißt nicht, was sie sagt

Der erste Anlauf scheiterte an einer falsch verstandenen Hilfsfunktion:

```js
function isFloatBinding(b) {
  return !!b && typeInfo(b.type) !== null;    // jeder BEKANNTE Typ
}
```

Sie prüft nicht „ist Float", sondern „ist lesbar" — der Name stammt aus
einer Zeit, in der nur Float gelesen werden konnte (der Kommentar an der
Funktion sagt es inzwischen). Für `JOINTS_0` heißt das: Die Bedingung
`!isFloatBinding(cand)` war **nie** wahr, und `UBYTE` fiel gar nicht erst
in die Prüfung. Gebraucht wird `typeInfo(layout.type).int`.

### 85.5 Stand

| Aufbau (je drei Vertices) | vorher (v1 und v2) | jetzt |
|---|---|---|
| `JOINTS_0` UBYTE roh | `colors [0,0,0,0]`, 0 | keine Farbe, `droppedAttributes` 1 |
| `JOINTS_0` UBYTE normiert | `colors [0,0,0,0]`, 0 | Farbe `[1,1,1,1]` (Gegenprobe) |
| `WEIGHTS_0 (1,0,0,0)` | `colors [1,0,0,0]`, 0 | keine Farbe, `droppedAttributes` 1 |
| `WEIGHTS_0 (0.5,0.5,0,0)` | `colors [0.5,0.5,0,0]`, 0 | keine Farbe, `droppedAttributes` 1 |
| Farbe + `WEIGHTS_0` | Farbe | Farbe, kein Verlust gezählt |
| echte Farbe | Farbe | Farbe (Gegenprobe) |
| Tangente | Tangente | Tangente (unverändert) |
| JS-Tests | 162 | 166 |

Gegenproben (jede einzeln, Suite jeweils zurückgesetzt): `hasJointShape`
immer falsch ⇒ 1 rot; `normalized`-Prüfung entfernt ⇒ 1 rot;
`hasWeightShape` immer falsch ⇒ 1 rot; immer wahr ⇒ 6 rot; Rückfall ohne
Skinning-Ausnahme ⇒ 2 rot.

---

## 86. Die Meldung, die etwas Falsches sagte

### 86.1 Der Befund

Kapitel 85 hat Skinning-Attribute erkannt und verworfen — mit einem
Zähler, der gut aussah: `droppedAttributes` erhöht, Meldung erscheint,
alles gemeldet. Nur stimmte der **Text** nicht. Er lautet (Kapitel 60):

> „Ein Teil des Modells kam ohne Texturkoordinaten, Normalen oder Farben
> an: Diese Angaben lagen nicht für alle Bauteile vor […]"

Ein verworfenes `JOINTS_0` ist aber kein Fall von „nicht für alle
Bauteile vorhanden". Es lag vollständig vor, für jeden Vertex — es wurde
**absichtlich nicht übernommen**, weil ein GLB ohne Skelett nichts damit
anfangen kann. Der Satz nennt drei mögliche Ursachen, und keine davon
trifft zu:

| Teil der Meldung | stimmt bei `JOINTS_0`? |
|---|---|
| „Texturkoordinaten, Normalen oder Farben" | nein, es sind Knochen |
| „lagen nicht für alle Bauteile vor" | nein, sie lagen für alle vor |
| „eine halb gefüllte Ebene wäre falsch" | nein, das Problem ist ein anderes |

Das ist unangenehmer als ein fehlender Zähler. Ein **falscher** Satz ist
schlechter als kein Satz: Er schickt den Suchenden in die falsche
Richtung — wer „Texturkoordinaten" liest, prüft die UV-Ebenen und nicht
das Skelett.

### 86.2 Warum ein eigenes Feld und nicht ein anderer Text

Man könnte die Meldung allgemeiner formulieren („einige Angaben fehlen"),
aber dann sagt sie nichts mehr. Die Entscheidung aus Kapitel 60 war
ausdrücklich *ursachengerecht* — und zwei verschiedene Ursachen brauchen
zwei Texte. Also ein eigenes Feld, auf demselben Weg wie alle anderen:

| Stufe | Name | Datei |
|---|---|---|
| Recorder | `recorder.skinningDropped` | `hooks.js` |
| Payload (v1 **und** v2) | `skinningDropped` | `hooks.js` |
| Parser | `HookResult.skinningDropped` | `GlbBuilder.kt` |
| Bridge | `Kind.WEBGL_SKINNING_DROPPED` | `JsBridge.kt`, `BridgeMessages.kt` |
| Text | `bridgeWebglSkinningDroppedFmt` | `StringsDe.kt`, `StringsEn.kt` |

Der neue Text nennt Ursache **und** Ergebnis:

> „Das Modell war für eine Knochenanimation vorbereitet: Seine
> Knochenzuordnung (JOINTS_0) und/oder seine Gewichte (WEIGHTS_0) lagen im
> Puffer, konnten aber nicht übernommen werden — ohne Skelett hätte eine
> halbe Zuordnung falsch gewirkt. Gespeichert ist die starre Pose."

Der letzte Satz ist der wichtigste. Der Nutzer soll nicht rätseln, ob das
Modell kaputt ist: Es ist in Ordnung, es steht nur still.

### 86.3 Was der Test festhält

Zwei Tests halten nicht nur fest, *dass* eine Meldung erscheint, sondern
was sie sagen darf und was nicht:

- Sie muss „Knochen" und „Gewichte" nennen (englisch „joint", „weights").
- Sie darf **nicht** „Texturkoordinaten" oder „colours" enthalten — genau
  das war der Fehler.
- Sie muss das Ergebnis nennen („starre Pose" / „rigid pose").
- Sie muss sich bei gleicher Zahl vom alten Text unterscheiden, sonst wäre
  die Trennung nur im Code vorhanden und nicht in der Anzeige.

### 86.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `JOINTS_0` verworfen | `droppedAttributes` 1, Text über Texturkoordinaten | `skinningDropped` 1, Text über Knochen |
| `WEIGHTS_0` verworfen | dito | dito |
| `droppedAttributes` | — | zählt nur noch echte Teilverluste |
| JS-Tests | 166 | 166 (Feld umgestellt) |
| Kotlin `BridgeMessagesTest` | 17 | 19 |

---

## 87. Die Bedingung, die ihren Grund verloren hatte

### 87.1 Der Befund

Kapitel 86 hat dem Skinning-Verlust ein eigenes Feld gegeben. Eine
Bedingung blieb dabei stehen, und sie war jetzt falsch:

```js
if (jointLayout && !colorLayout) recorder.skinningDropped++;
if (weightLayout && !colorLayout) recorder.skinningDropped++;
```

Gemessen mit einer echten Farbe an Index 3 **und** einem Gewicht an
Index 7 — beide Wege:

```
v1  Farbe@3 + WEIGHTS@7  ->  colors [0.2,0.4,0.6,1], skinningDropped 0
v2  Farbe@3 + WEIGHTS@7  ->  colors [0.2,0.4,0.6,1], skinningDropped 0
v1  Farbe@3 + JOINTS@8   ->  colors [0.2,0.4,0.6,1], skinningDropped 0
```

Das Gewicht wird verworfen — es kommt weder in die Datei noch in einen
Zähler. Derselbe stille Verlust wie in Kapitel 60, 80 und 84, ein Kapitel
später als der Fix, der ihn beseitigen sollte.

### 87.2 Warum die Bedingung einmal richtig war

`!colorLayout` war kein Zufall, sondern eine Notlösung: Solange Skinning
in **`droppedAttributes`** zählte, hätte ein zweiter Zähler für dasselbe
Layout doppelt gezählt — einmal als verworfene Farbe, einmal als
verworfene Knochen. Die Bedingung verhinderte genau das.

Mit dem eigenen Feld in Kapitel 86 ist dieser Grund **entfallen**, die
Bedingung aber geblieben. Sie schützt jetzt nichts mehr und verdeckt einen
echten Verlust. Das ist die allgemeine Form: **Eine Bedingung, die aus
einem Grund entstand, der später wegfällt, wird zur Fehlerquelle.** Sie
sieht weiterhin plausibel aus, weil sie einmal plausibel war.

### 87.3 Derselbe Fehler, andere Stelle

Im Hauptweg steckte die Prüfung nicht als `if`-Bedingung, sondern **in der
Bedingung des Farbe-Zweigs**:

```js
} else if (!colorLayout && !hasWeightShape(cand, vertexCount)) {
  colorLayout = cand;                 // Farbe
} else if (!colorLayout) {
  if (!weightLayout) weightLayout = cand;   // Gewicht — nie erreicht
}
```

Ist `colorLayout` schon gesetzt, springt der erste Zweig nicht — und der
zweite auch nicht, weil `!colorLayout` dort ebenfalls steht. Das
Gewichts-Layout fällt durch **beide** Zweige. Gemessen:
`Farbe@3 + WEIGHTS@7 -> skinningDropped 0`.

Die beiden Wege hatten also denselben Fehler in zwei verschiedenen Formen:
einmal als zusätzliche Bedingung, einmal als doppelte Verneinung in einer
Zweigkette. Beide sind jetzt beseitigt:

```js
// Hauptweg
} else if (hasWeightShape(cand, vertexCount)) {
  if (!weightLayout) weightLayout = cand;   // unabhaengig von der Farbe
} else if (!colorLayout) {
  colorLayout = cand;
}
```

### 87.4 Stand

| Aufbau | vorher | jetzt (v1 **und** v2) |
|---|---|---|
| Farbe@3 + WEIGHTS@7 | Farbe, `skinningDropped` 0 | Farbe, `skinningDropped` 1 |
| Farbe@3 + JOINTS@8 | Farbe, 0 | Farbe, 1 |
| nur Farbe@3 | Farbe, 0 | Farbe, 0 (Gegenprobe) |
| nur WEIGHTS@7 | keine Farbe, 1 | keine Farbe, 1 |
| JS-Tests | 166 | 168 |

Gegenproben: alte Bedingung wieder eingebaut ⇒ 1 rot; Zähler ohne Prüfung
(immer) ⇒ 1 rot.

### 87.5 Die Reihe

| Kapitel | Was still verloren ging |
|---|---|
| 60 | Attribut, das nur ein Teil der Einheiten hatte |
| 80 | dasselbe auf dem anderen Weg (v1) |
| 84 | unlesbare VEC3-Farbe |
| 86 | falscher Text zur richtigen Zahl |
| 87 | Verlust neben einer echten Farbe |

Fünf Kapitel für **einen** Zähler. Das ist keine Wiederholung, sondern
derselbe Fehler in fünf Verkleidungen — und die Lehre ist jedes Mal
dieselbe: Nach jedem Fix muss der Fall **kombiniert** mit dem vorherigen
gemessen werden, nicht nur einzeln.

---

## 88. Die zweite Textur ohne die erste

### 88.1 Der Befund

Der Builder schreibt jede vorhandene UV-Ebene als eigenes Attribut:

```kotlin
uvAccessor?.let { put("TEXCOORD_0", it) }
uv2Accessor?.let { put("TEXCOORD_1", it) }
```

Beide sind unabhängig `?.let` — `TEXCOORD_1` kann also ohne
`TEXCOORD_0` in der Datei landen. Der Payload lässt das zu, denn Parser
und Builder prüfen nur die **Länge** jeder Ebene, nicht ihre **Lage**:

```kotlin
(uvs  == null || uvs.size  == vertexCount * 2) &&
(uvs2 == null || uvs2.size == vertexCount * 2) &&
```

Gemessen (nachgebildete `isValid`-Logik, alter und neuer Stand):

| Geometrie | alt | neu |
|---|---|---|
| `uvs2` ohne `uvs` | **gültig** | ungültig |
| `uvs` und `uvs2` | gültig | gültig |
| nur `uvs` | gültig | gültig |
| `uvs2` zu kurz | ungültig | ungültig |

Die glTF-Spezifikation verlangt, dass Texturkoordinaten-Ebenen
**lückenlos bei `TEXCOORD_0` beginnen**. Eine Datei mit nur
`TEXCOORD_1` ist ungültig; ein Betrachter ignoriert die Ebene dann oder
zeigt die Textur an der falschen Stelle — und es gibt keine Meldung,
weil die Datei „gebaut" wurde.

### 88.2 Warum nur eine Prüfung und keine Reparatur

Naheliegend wäre, die fehlende Ebene **aufzufüllen** — `uvs2` als
`TEXCOORD_0` schreiben und `TEXCOORD_1` weglassen. Das wäre aber eine
stille Umdeutung: Die Werte sind für Ebene 1 gedacht (Lightmap,
Detailtextur), nicht für Ebene 0. Sie auf Ebene 0 zu schieben zeigt die
Lightmap als Haupttextur — sichtbar falsch, aber schwer zu erkennen.

`isValid()` abzulehnen ist die ehrliche Antwort. Der Nutzer bekommt über
`INVALID_GEOMETRY` eine Meldung statt einer Datei, die aussieht wie ein
Modell und keins ist.

### 88.3 Die Meldung nennt jetzt die richtigen Zahlen

`build()` gibt bei ungültiger Geometrie die Größen mit aus:

```kotlin
value = "${vertexCount} (positions=…, normals=…, uvs=…, uvs2=…)"
```

Vorher standen dort nur `positions` und `normals`. Für **genau diesen**
Fehlerfall hätte die Meldung nichts gezeigt: Beide Zahlen sähen richtig
aus, und die Ursache — `uvs` null bei gesetztem `uvs2` — wäre unsichtbar
geblieben. Eine Fehlermeldung, die die entscheidende Zahl weglässt, ist
eine halbe Meldung.

### 88.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `uvs2` ohne `uvs` | Datei mit `TEXCOORD_1`, kein Fehler | abgelehnt |
| beide Ebenen | gültig | gültig (Gegenprobe) |
| nur `uvs` | gültig | gültig (Gegenprobe) |
| Fehlertext | nennt `positions`, `normals` | zusätzlich `uvs`, `uvs2` |
| Kotlin `GlbBuilderTest` | 24 | 25 |

---

## 89. Der Fix, der die Datei abgelehnt hätte

### 89.1 Der Befund kam aus dem eigenen Fix

Kapitel 88 hat `uvs2` ohne `uvs` für ungültig erklärt — richtig, denn glTF
verlangt lückenlose UV-Ebenen. Die Frage, die danach zu stellen war:
**Kann der Recorder so einen Payload überhaupt liefern?** Gemessen, beide
Wege, erste Ebene zu kurz (zwei Vertices statt drei), zweite vollständig:

```
v1  UV0 zu kurz + UV1 ok  ->  uvs: -, uvs2: da, dropped 1
v2  UV0 zu kurz + UV1 ok  ->  uvs: -, uvs2: da, dropped 2
```

Ja. Und das heißt: Der neue `isValid()`-Test hätte diese Szenen **komplett
abgelehnt**. Der Nutzer hätte nicht ein Modell mit einer Textur bekommen,
sondern eine Fehlermeldung und **gar nichts**. Ein Fix, der eine ungültige
Datei verhindert, kann auf diesem Weg schlimmer sein als der Fehler.

### 89.2 Die Regel gehört in den Recorder

Die zweite Ebene fällt mit der ersten — sie allein ist nicht darstellbar:

```js
if (!uvs && uvs2) {
  uvs2 = null;
  recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
}
```

Ein Umdeuten auf Ebene 0 wäre die Alternative, aber falsch: Die Werte
gehören zur Lightmap, nicht zur Haupttextur. Sie auf Ebene 0 zu schieben
zeigt die Lightmap als Haupttextur — sichtbar falsch, und schwer zu
erkennen, weil das Modell „eine Textur hat".

### 89.3 Die zwei stillen Ausgänge daneben

Beim Nachmessen fielen zwei weitere Lücken auf, beide im Hauptweg:

**a) Zu kurze zweite Ebene ohne Zähler.** Der Zähler stand nur am
Wegfallen der **ersten** Ebene:

```
v1  UV1 zu kurz, UV0 ok  ->  uvs: da, uvs2: -, dropped 1
v2  UV1 zu kurz, UV0 ok  ->  uvs: da, uvs2: -, dropped 0   <- still
```

**b) `someUvs2` gab es nicht.** In `mergeUnits` werden fünf Attribute
darauf geprüft, ob sie in **jeder** Einheit liegen; für vier gab es ein
`some…`-Gegenstück, für `uvs2` nicht:

```js
var allUvs2 = true;                                    // vorhanden
var someUvs = false, someColors = false, …;            // someUvs2 fehlt
if (!read[k].uvs2) allUvs2 = false;                    // kein else-Zweig
```

Zwei Einheiten, eine mit vollständiger zweiter Ebene, die andere mit zu
kurzem Puffer — gemessen: `uvs2` fehlt (richtig), `droppedAttributes 0`
(falsch).

### 89.4 Stand

| Aufbau | vorher | jetzt |
|---|---|---|
| UV0 zu kurz, UV1 vollständig | `uvs2` allein → Builder lehnt ab | beide weg, gezählt |
| UV1 zu kurz, UV0 vollständig (v2) | `uvs2` weg, **0** | `uvs2` weg, 1 |
| zwei Einheiten, eine mit UV2 (v2) | `uvs2` weg, **0** | `uvs2` weg, 1 |
| beide Ebenen vollständig | beide da | beide da (Gegenprobe) |
| zwei Einheiten, beide mit UV2 | beide da | beide da (Gegenprobe) |
| JS-Tests | 168 | 173 |

Gegenproben: Regel „ohne erste keine zweite" entfernt ⇒ 1 rot; Regel
löscht **immer** `uvs2` ⇒ 3 rot; `someUvs2`-Meldung entfernt ⇒ 1 rot;
Meldung immer ⇒ 2 rot.

### 89.5 Die Lehre

Ein Fix am **Verbraucher** (Builder) verändert, was der **Erzeuger**
(Recorder) liefern darf. Wer nur eine Seite ändert, verschiebt den Fehler:
aus „ungültige Datei" wird „keine Datei". Beide Seiten gehören in dieselbe
Runde — und die Frage „kann mein Erzeuger das erzeugen?" gehört **vor** den
Fix, nicht danach.

---

## 90. Die Meldung, die etwas erfunden hat

### 90.1 Der Befund

Kapitel 85 hat Knochen von Farben an der **Summe** unterschieden: Gewichte
summieren sich je Vertex zu 1, Farben nicht. Der Test lief mit
Fließkomma-Farben. Mit einer **ganzzahligen** Farbe fällt die Regel um:

```js
gl.bufferData(34962, new Int8Array([0,0,0,127, 0,0,0,127, 0,0,0,127]));
gl.vertexAttribPointer(3, 4, 5120, true, 4, 0);   // BYTE, normalized
```

Byte `127` heißt normiert `1.0`. Nach dem Einlesen ist die Farbe also
`(0,0,0,1)` — und das summiert sich zu **1**. Gemessen, beide Wege:

```
BYTE (0,0,0,127) normiert  ->  colors: -,  skinningDropped: 1
BYTE (0,0,0,0)   normiert  ->  colors [0,0,0,0], 0
BYTE (127,0,0,127) normiert ->  colors [1,0,0,1], 0
```

Eine **schwarze** Vertexfarbe, ganzzahlig gespeichert — in glTF der
Normalfall für `COLOR_0`, weil Ganzzahlen ein Viertel des Platzes
brauchen — verschwindet. Und das Modell bekommt die Meldung, es sei „für
eine Knochenanimation vorbereitet" gewesen.

Das ist die unangenehmste Sorte Fehler in dieser Reihe: nicht ein
fehlender Satz, sondern ein **erfundener**. Wer die Meldung liest, sucht
ein Skelett, das es nie gab.

### 90.2 Die Zuspitzung

Gemessen gegen je drei Vertices, mit der alten Regel (Summe = 1):

| Werte (nach dem Einlesen) | Summe = 1 | aktive Kanäle | alt | richtig |
|---|---|---|---|---|
| `(0.5,0.5,0,0)` Gewicht | ja | 2 | Gewicht | Gewicht |
| `(0.25,0.25,0.5,0)` Gewicht | ja | 3 | Gewicht | Gewicht |
| `(1,0,0,0)` Gewicht | ja | **1** | Gewicht | mehrdeutig |
| `(0,0,0,1)` schwarze Farbe | ja | **1** | Gewicht | Farbe |
| `(1,0,0,1)` rote Farbe | nein | 2 | Farbe | Farbe |
| `(1,1,1,1)` weiße Farbe | nein | 4 | Farbe | Farbe |
| `(0.2,0.4,0.6,1)` Farbe | nein | 4 | Farbe | Farbe |

Die Unterscheidung ist **Anzahl aktiver Kanäle**: Ein Gewicht hat
typischerweise zwei bis vier beteiligte Knochen, eine Farbe kann auch nur
einen haben. Mit „mindestens zwei aktive Kanäle" trennen sich alle obigen
Fälle richtig — bis auf `(1,0,0,0)` und `(0,0,0,1)`, die **identisch**
sind, sobald sie als Zahlen vorliegen.

### 90.3 Die Abwägung

`(1,0,0,0)` und `(0,0,0,1)` lassen sich nicht unterscheiden. Eine der
beiden Deutungen muss falsch sein. Die Entscheidung:

> **Im Zweifel Farbe.** Lieber eine Farbe behalten, die vielleicht ein
> Gewicht ist, als eine Farbe erfinden, die sicher keine ist.

Warum: Ein behaltenes Gewicht als Farbe färbt das Modell rot — sichtbar
falsch, und der Nutzer sieht sofort, dass etwas nicht stimmt. Eine
erfundene Meldung dagegen behauptet etwas über das Modell, das nicht
stimmt, und schickt die Suche in eine falsche Richtung. Sichtbarer Fehler
ist besser als unsichtbarer.

Damit verliert die Erkennung einen Fall: `WEIGHTS_0` in der
Ein-Knochen-Ruhepose `(1,0,0,0)` wird wieder als Farbe gelesen. Das ist
bekannt, gemessen und in Kapitel 90.4 als Grenze festgehalten — nicht als
offener Fehler. Wer ein Modell sieht, das in einer Ruhepose rot ist, weiß
jetzt, warum.

### 90.4 Stand

| Aufbau | vorher | jetzt |
|---|---|---|
| `BYTE (0,0,0,127)` normiert | `colors` fehlt, `skinningDropped` 1 | `colors [0,0,0,1]`, 0 |
| `(0.5,0.5,0,0)` Gewicht | erkannt | erkannt (Gegenprobe) |
| `(0.25,0.25,0.5,0)` Gewicht | erkannt | erkannt (Gegenprobe) |
| `(1,0,0,0)` Gewicht | erkannt | **als Farbe gelesen** (Grenze) |
| übrige Farben | Farbe | Farbe |
| JS-Tests | 173 | 175 |

Gegenproben: Zusatzbedingung entfernt (nur Summe) ⇒ 1 rot;
Zusatzbedingung verschärft (drei aktive Kanäle) ⇒ 2 rot. Die Bedingung ist
damit von beiden Seiten eingeengt.

---

## 91. Der Eckpunkt, der in den Ursprung fiel

### 91.1 Der Befund

`JSON` kennt weder `NaN` noch `Infinity`. `JSON.stringify` macht daraus
still `null`:

```
positions im Recorder: [0,0,0, 1,0,0, NaN,1,0]
nach JSON.stringify:   [0,0,0, 1,0,0, null,1,0]
```

Im Parser stand dann:

```kotlin
out[i] = (el as? JsonPrimitive)?.content?.toFloatOrNull() ?: 0f
```

Gemessen (Wert → was ankommt):

| im Puffer | nach JSON | im GLB |
|---|---|---|
| `NaN` | `null` | `0.0` |
| `Infinity` | `null` | `0.0` |
| alle `NaN` | alles `null` | alles `0.0` |

Zwei Folgen, beide stumm:

- **Ein Vertex** mit `NaN` liegt danach im Ursprung. Das Dreieck, zu dem er
  gehört, ist verbogen — nicht weg, sondern falsch. Kein Zähler, keine
  Meldung.
- **Alle** Werte `NaN` ⇒ alle Positionen `0.0` ⇒ das Modell kollabiert zu
  einem Punkt, und `isValid()` sagt weiterhin „gültig": Länge stimmt,
  Teilbarkeit stimmt, Vertexzahl stimmt.

Der zweite Fall ist der unangenehme: Eine Datei, die formal einwandfrei
ist und beim Öffnen nichts zeigt.

### 91.2 Warum das keine Erfindung ist

`NaN` in einem Vertexpuffer entsteht nicht durch Fantasie, sondern durch
Rechnung: eine Division durch null im Vertex-Shader, ein nicht
initialisierter Puffer (manche Engines schreiben `NaN` als „noch nicht
gesetzt"), ein `normalize()` auf einen Vektor der Länge 0.

Der Recorder kann es nicht abfangen: Er liest Bytes, und `NaN` **ist** ein
gültiges Bitmuster in einem `FLOAT`-Puffer. Erst beim Serialisieren wird
daraus `null` — und genau dort geht die Information verloren, dass hier
etwas kaputt war.

### 91.3 Die Umsetzung

`parseFloatArray` zählt jetzt, was es ersetzen musste:

```kotlin
val wert = (el as? JsonPrimitive)?.content?.toFloatOrNull()
if (wert == null || !wert.isFinite()) {   // null ODER unendlich
    kaputt++
    out[i] = 0f
}
```

`null` und `0` sind dabei **nicht** dasselbe: Eine 0 im Feld ist ein
gültiger Koordinatenwert, ein `null` heißt „nicht lesbar". In `kotlinx`
1.13 ist `JsonNull` kein `JsonPrimitive`, der Typcheck liefert also von
selbst `null` — der Fall wird ohne Sonderbehandlung erkannt.

Die Zahl geht als `nonFinitePositions` durch `HookResult` und `JsBridge`
in eine eigene Meldung:

> „Ein Eckpunkt des Modells hatte keine gültige Position: Im Puffer stand
> eine Zahl, die keine ist (unendlich oder nicht darstellbar). Er wurde in
> den Ursprung gesetzt — das Modell kann an dieser Stelle verbogen oder
> verzerrt aussehen."

Sie sagt, **was** passiert ist, **warum**, und **was der Nutzer sieht**.
Das ist die Form, die sich in Kapitel 86 bewährt hat.

### 91.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| ein `NaN` in den Positionen | Vertex im Ursprung, keine Meldung | `nonFinitePositions` 1, Meldung |
| alle `NaN` | Modell = ein Punkt, „gültig" | Meldung nennt alle Werte |
| brauchbare Positionen | — | 0 (Gegenprobe) |
| Kotlin `GlbBuilderTest` | 25 | 27 |

---

## 92. Der Satz, der mehr behauptete als der Fehler

### 92.1 Der Befund

Die Meldung aus Kapitel 91 lautete in der Einzahl-Fassung:

> „**Ein Eckpunkt** des Modells hatte keine gültige Position: […] **Er**
> wurde in den Ursprung gesetzt"

Der Zähler zählt aber **Werte**, nicht Eckpunkte. Ein Eckpunkt hat drei
Koordinaten. Ein einzelner unbrauchbarer Wert verschiebt ihn in **einer
Achse** — `(NaN, 1, 0)` wird zu `(0, 1, 0)`, nicht zu `(0, 0, 0)`. Der
Satz behauptete damit etwas Stärkeres als der Fehler: Er beschrieb einen
Eckpunkt im Ursprung, wo nur eine Achse auf null gesetzt wurde.

Bei **drei** falschen Werten stimmt die Aussage — dann landet der Eckpunkt
tatsächlich im Ursprung. Bei einem oder zwei nicht.

### 92.2 Warum das zählt

Das ist die zweite Verfeinerung derselben Meldung, und sie ist von
derselben Art wie Kapitel 86: Ein Text, der präzise klingt und es nicht
ist. Der Unterschied ist die Richtung — dort war der Satz **falsch**
(Texturkoordinaten statt Knochen), hier ist er **zu stark** (Eckpunkt statt
Wert). Beides schickt den Lesenden in eine falsche Erwartung: Wer „im
Ursprung" liest, sucht das Loch an der falschen Stelle.

### 92.3 Die neue Fassung

> „**Ein Positionswert** des Modells war keine gültige Zahl (unendlich oder
> nicht darstellbar) und wurde auf 0 gesetzt. Das Modell kann dadurch
> verbogen oder verzerrt aussehen."

Der Text nennt jetzt genau das, was der Zähler zählt, und was getan wurde
(„auf 0 gesetzt"). Die Wirkung bleibt als vorsichtige Aussage („kann
verbogen aussehen") — nicht als Behauptung über einen bestimmten Punkt.

Englisch entsprechend: „One **position value** … was set to 0."

### 92.4 Der Test hält es fest

```kotlin
assertTrue(!de1.contains("Eckpunkt"))     // nicht mehr behaupten
assertTrue(de1.contains("Positionswert")) // sondern das Richtige
assertTrue(de1.contains("0 gesetzt"))     // und was getan wurde
```

Die Verneinung ist dabei so wichtig wie die Behauptung: Ein Test, der nur
prüft, dass „Positionswert" vorkommt, hätte die alte Fassung nicht
erkannt — sie enthielt das Wort „Position" ebenfalls.

### 92.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Einzahl-Fassung | „Ein Eckpunkt … in den Ursprung" | „Ein Positionswert … auf 0" |
| englische Fassung | „One corner … at the origin" | „One position value … set to 0" |
| Kotlin `BridgeMessagesTest` | 19 | 20 |

---

## 93. Die Normale, die zur Vertexfarbe wurde

### 93.1 Der Befund

Kapitel 91 hat `NaN` in den **Positionen** behandelt. Die anderen Attribute
haben dieselbe Lücke — und bei einem davon ist die Folge schlimmer.
Gemessen, beide Wege, je drei Vertices, ein einziger `NaN`:

| Attribut | Ergebnis vorher |
|---|---|
| Positionen | `null` im Payload → `0.0` im GLB (Kapitel 91) |
| **Normale** | **`normals` fehlt, `colors [0,0,1,1]`** |
| UV | `uvs [0,0,null,0,0,1]` |
| Farbe | `colors [0.2,0.4,0.6,1,null,…]` |

Die zweite Zeile ist die interessante: Eine Normale `(0,0,1)` mit **einem**
`NaN` wird nicht nur verworfen — sie wird zur **Vertexfarbe**. Das Modell
bekommt eine grüne Einfärbung und keine Beleuchtungsnormalen.

### 93.2 Warum

`hasNormalShape` fragt zwei Dinge:

```js
var len = Math.sqrt(x * x + y * y + z * z);
if (Math.abs(len - 1) < 0.05) unitCount++;      // Einheitsvektor?
if (x < 0 || y < 0 || z < 0) negCount++;        // negative Anteile?
```

Mit `NaN` ist beides **falsch**: `Math.sqrt(NaN)` ist `NaN`, und jeder
Vergleich mit `NaN` ist `false`. Das Layout ist damit „weder Einheitsvektor
noch negativ" — und genau das ist die Bedingung für „das ist eine Farbe in
`[0,1]`". Die Fehlklassifikation ist nicht Zufall, sondern die logische
Folge einer Prüfung, die `NaN` nicht kennt.

`NaN` ist dabei der einzige Wert, der **nicht gleich sich selbst** ist
(`NaN !== NaN`); `Infinity` bleibt `Infinity`. Beides zählt:

```js
if (v !== v || v === Infinity || v === -Infinity) n++;
```

### 93.3 Die Umsetzung: prüfen vor der Bedeutung

Der naheliegende Fix — die Prüfung in `hasNormalShape` ergänzen — ist
**wirkungslos**. Das habe ich gemessen: Mit und ohne die Zusatzprüfung
bleiben alle Tests grün, weil der Zuordnungszweig die Ebene schon vorher
verwirft.

Die Prüfung gehört deshalb **vor** die Bedeutung, an eine Stelle, die für
alle Attribute gilt:

```js
if (nonFiniteBroken(cand, size, vertexCount)) {
  nonFiniteLayout = cand;            // verworfen, gezaehlt
} else if (!normalLayout && hasNormalShape(cand, vertexCount)) { … }
```

Das ist die eigentliche Lehre dieses Kapitels: **Eine Prüfung an der
falschen Stelle ist so gut wie keine** — und man sieht es nur, wenn man
die Gegenprobe macht. Drei eingefügte Prüfungen in `hasNormalShape`,
`hasTangentShape` und `hasWeightShape` wurden nach der Gegenprobe wieder
entfernt.

### 93.4 Stand

| Aufbau | vorher | jetzt (v1 **und** v2) |
|---|---|---|
| Normale mit `NaN` | `normals` fehlt, `colors [0,0,1,1]` | beides weg, `droppedAttributes` 1 |
| UV mit `NaN` | `uvs` mit `null` | `uvs` weg, gezählt |
| Farbe mit `NaN` | `colors` mit `null` | `colors` weg, gezählt |
| saubere Normale/Farbe | bleiben | bleiben (Gegenprobe) |
| JS-Tests | 175 | 179 |

Gegenproben: `nonFiniteCount` immer 0 ⇒ 3 rot; `nonFiniteCount` findet
alles ⇒ 38 rot (jedes Attribut verschwindet); Prüfung in
`hasNormalShape` entfernt ⇒ **grün** (deshalb entfernt).

### 93.5 Was noch offen ist

Verworfen wird bisher nur im **Recorder**. Der Kotlin-Parser hat für die
Positionen den Zähler `nonFinitePositions` (Kapitel 91); für Normale, UVs
und Farben gibt es ihn noch nicht. Ein `NaN`, das auf einem anderen Weg in
den Payload kommt — etwa aus einem älteren Extraktionslauf oder von Hand —
würde dort weiterhin zu `0.0`. Der Recorder ist die einzige Quelle, also
ist die Lücke derzeit theoretisch; sie zu schließen wäre der nächste
Schritt.

---

## 94. Die zweite Tür

### 94.1 Der Befund

Kapitel 91 hat dem Kotlin-Parser einen Zähler für unbrauchbare
Positionswerte gegeben. Kapitel 93 hat dasselbe Problem im Recorder für
**alle** Attribute behoben. Zwischen beiden lag eine Lücke, die ich selbst
in Kapitel 93.5 notiert hatte:

```kotlin
positions = …,                                        // zaehlt
normals = parseFloatArray(root["normals"]),            // zaehlt nicht
uvs = parseFloatArray(root["uvs"]),                    // zaehlt nicht
colors = parseFloatArray(root["colors"]),              // zaehlt nicht
```

Der Recorder verwirft unbrauchbare Ebenen inzwischen, also kommt über ihn
kein `NaN` mehr durch. Aber der Parser ist eine **zweite Tür**: Ein Payload
aus einem älteren Extraktionslauf, ein nachgebauter Test, eine Datei von
Hand — alles, was nicht durch den aktuellen Recorder lief, käme weiterhin
als `0.0` an. Die Lücke war derzeit theoretisch; ein Zähler, der nur eine
von fünf Quellen kennt, bleibt trotzdem falsch.

### 94.2 Zwei Korrekturen, die zusammengehören

**Der Zähler zählt jetzt alle Attribute.** `unbrauchbar[0]` wird an allen
fünf `parseFloatArray`-Aufrufen mitgeführt:

```kotlin
normals = parseFloatArray(root["normals"], unbrauchbar, 0),
uvs     = parseFloatArray(root["uvs"],     unbrauchbar, 0),
…
```

**Der Name war danach falsch.** `nonFinitePositions` nannte eines von
fünf Attributen. Ein Feldname, der weniger sagt als der Wert bedeutet,
ist genau der Fehler aus Kapitel 92 in anderer Form — ein Text, der zu
eng ist. Er heißt jetzt `nonFiniteValues`.

### 94.3 Derselbe Fehler im Meldungstext

Die Meldung sprach von „einem **Positionswert**". Nach der Erweiterung ist
das wieder zu eng — sie sagt jetzt „ein **Wert**" und nennt die drei
Folgen, die auftreten können:

> „Ein Wert im Modell war keine gültige Zahl (unendlich oder nicht
> darstellbar) und wurde auf 0 gesetzt. Das Modell kann dadurch verbogen,
> falsch beleuchtet oder falsch texturiert aussehen."

Die drei Folgen entsprechen den drei Attributgruppen: Positionen
(verbogen), Normalen (Beleuchtung), UVs (Texturierung). Vorher stand nur
„verbogen" da — richtig für Positionen, falsch für den Rest.

### 94.4 Die Prüfkette in Kapitel 92 musste mitziehen

Der Test aus Kapitel 92 verlangte, dass die Meldung **nicht** „Eckpunkt"
enthält und **„Positionswert"** schon. Nach der Erweiterung ist die zweite
Hälfte falsch geworden. Der Test prüft jetzt beides:

```kotlin
assertTrue (de1.contains("Wert"))            // nennt, was gezaehlt wird
assertFalse(de1.contains("Positionswert"))   // aber nicht zu eng
```

Das ist die nützliche Eigenschaft dieser Testform: Sie hält eine Aussage
**von zwei Seiten** fest, und wenn sich die Sache ändert, fällt eine der
beiden Seiten um. Ein Test, der nur „enthält Wert" prüfte, wäre bei der
alten Fassung ebenfalls grün gewesen.

### 94.5 Der Test hat einen zweiten Fehler gefunden

Der erste Anlauf dieser Runde war grün im Klammerprüfer und rot in CI. Die
Ursache stand seit Kapitel 91 im Code und fiel bei einem einzigen Attribut
nicht auf:

```kotlin
if (nonFinite != null) nonFinite[slot] = kaputt   // setzen
```

Alle fünf Attribute übergeben **denselben Slot** (`0`). Mit `=` gewann
also das zuletzt gelesene Attribut — die Farben. Ein `NaN` in einer
Normale, ein `NaN` in den UVs: beide wurden korrekt gezählt und im
nächsten Aufruf wieder gelöscht. Der Zähler war damit nicht „zu klein",
sondern er zeigte auf ein beliebiges Attribut, nämlich das letzte.

Correct ist `+=`:

```kotlin
if (nonFinite != null) nonFinite[slot] += kaputt
```

Bemerkenswert ist, **welcher** Test das gefunden hat: nicht die paarweise
Prüfung „NaN in einer Normale wird gezählt" (die war grün — die Normale
war das vorletzte Attribut, und nach ihr kam nur noch `colors`, das im
Test fehlte und damit `null` zurückgab, ohne den Zähler anzufassen). Rot
wurde erst `unbrauchbare Werte in mehreren Attributen werden zusammen
gezaehlt`, weil dort drei Werte in zwei Attributen lagen und der letzte
Aufruf einen davon überschrieb.

Die Lehre: Ein Zähler, den mehrere Quellen füllen, braucht einen Test mit
**mehr als einer** Quelle. Ein Test pro Quelle beweist nur, dass die
letzte Quelle ankommt.

### 94.6 Mein eigener neuer Test war auch falsch

Der dritte Test dieser Runde — „saubere Farben dürfen den Normale-Fund
nicht löschen" — fiel in CI durch, und zwar an sich selbst. Die Farben
brauchen in glTF **vier** Werte pro Vertex (RGBA), ich hatte drei gegeben:
neun Werte für drei Vertices. Damit scheiterte `isValid()`:

```kotlin
(colors == null || colors.size == vertexCount * 4) &&
```

`fromHookPayloadDetailed` lieferte `null`, `assertNotNull` schlug fehl —
und der Bericht sagte nur `AssertionError`, nicht „erwartet 1, war 0". Der
Test zeigte damit auf die falsche Stelle: nicht auf den Zähler, sondern
auf das Payload. Ein Test, der `null` nicht von einem falschen Wert
unterscheidet, kostet eine ganze CI-Runde. Die Attrappen müssen **an der
Längenprüfung vorbei** — sonst prüft der Test die Prüfung, nicht die
Sache.

### 94.7 Eine Zahl, die niemand nachzog

Beim Nachziehen der Testzahl fiel auf, dass die Angabe im README seit
Pull Request #17 unverändert stand: **630**. Sie war damals richtig und
blieb danach stehen, während die JS-Zahl in derselben Zeile mehrfach
mitwuchs (92 → 179).

Statisch gezählt — `@Test`-Annotationen unter `app/src/test`, 60 Dateien,
kein `@Ignore`:

```bash
grep -rc "@Test" app/src/test/java --include=*.kt | awk -F: '{s+=$2} END {print s}'
# 698 vor dieser Runde, 701 danach
```

Der erste Anlauf dieser Runde schrieb **633** ins README — 630 plus meine
drei neuen Tests. Das war doppelt falsch: Die 630 war schon vorher zu
klein, und die drei neuen Tests sind nur drei der 71 fehlenden.

Die Lehre ist die alte: Eine Zahl, die niemand prüft, veraltet still. Die
JS-Zahl daneben blieb richtig, weil `tools/js-tests/run.js` sie bei jedem
Lauf ausgibt. Für die Kotlin-Zahl gibt es keinen solchen Ausdruck — sie
entsteht nur in der CI-Ausgabe, und die liest beim Schreiben niemand.

### 94.8 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `NaN` in Positionen | gezählt | gezählt |
| `NaN` in Normalen/UVs/Tangenten/Farben | **still zu 0.0** | gezählt |
| Zähler bei mehreren Attributen | letztes Attribut gewann | Summe |
| Feldname | `nonFinitePositions` | `nonFiniteValues` |
| Meldungstext | „Positionswert … verbogen" | „Wert … verbogen, falsch beleuchtet oder falsch texturiert" |
| Kotlin `GlbBuilderTest` | 27 | 30 |
| Kotlin gesamt | 698 | 740 |
| Kotlin `BridgeMessagesTest` | 20 | 20 (Test umgestellt) |

---

## 95. Ein Zähler, der eine andere Frage beantwortet

### 95.1 Der Befund

Kapitel 94 hat den NaN-Verlust in `droppedAttributes` gemeldet. Der
Meldungstext dazu lautet:

> „$count Arten von Zusatzangaben (Texturkoordinaten, Normalen, Farben) …"

Der Zähler zählt aber **Vorkommnisse**. Gemessen mit dem Recorder gegen
eine WebGL-Attrappe:

| Fall | `droppedAttributes` | Was der Text daraus macht |
|---|---|---|
| zwei Einheiten, die zweite mit einer NaN-Normale | 2 | „zwei Arten" — es ist **eine** Art |
| Normale *und* UV mit NaN | 1 | „eine Art" — es sind **zwei** |
| zwei Einheiten, eine ohne UV | 1 | „eine Art" — richtig, aus Zufall |

Der zweite Fall ist der schlimmere: Der NaN-Zweig merkte sich mit
`if (!nonFiniteLayout) nonFiniteLayout = cand;` nur das **erste** kaputte
Layout. Das ist wörtlich derselbe Fehler wie in Kapitel 93, nur eine Ebene
tiefer — damals stand die Prüfung am falschen Ort, jetzt sammelt sie zu
wenig.

### 95.2 Zwei Zahlen statt einer

Ein Zähler kann nicht gleichzeitig „wie oft" und „wie viele verschiedene"
beantworten. Also zwei:

```js
droppedAttributes:      recorder.droppedAttributes || 0,      // Vorkommnisse
droppedAttributeKinds:  droppedKindCount(),                   // Arten
```

`markDropped('normalen')` merkt sich die Art in einem Objekt — zweimal
dieselbe Art bleibt eine Art. Der Text liest die Artenzahl, das Log die
Vorkommniszahl.

Die Arten sind genau die, die der Text nennen darf: `normalen`,
`texturkoordinaten`, `farben`, `tangenten`, `zweite-uv-ebene`. Die letzten
beiden nannte der alte Text **gar nicht** — er behauptete, es gäbe nur
drei.

### 95.3 Drei weitere Fehler, die beim Umbau auffielen

**Der NaN-Zweig sammelte nur das erste Layout.** Aus `nonFiniteLayout`
wurde eine Liste; jedes kaputte Layout trägt seine Art bei.

**Ein NaN-Layout wurde doppelt gezählt.** Im v2-Weg räumte der NaN-Zweig
`uvLayout` nicht ab, die Prüfung darunter sah darum eine zweite, erfundene
Ursache. Im v1-Weg wurde das Layout nicht als benutzt markiert, und
`findBinding(2, 2, used)` fand **dasselbe** Layout als zweite UV-Ebene.
Beide Wege zählten eine einzige kaputte UV-Ebene als zwei Vorkommnisse.

**Der Tangenten-Zweig hatte gar keinen Zähler.** Bei Normalen und UVs
stand die Prüfung „Layout da, Werte nicht lesbar" daneben, bei Tangenten
fehlte sie in beiden Wegen — und im v2-Weg zusätzlich für **Farben**. Ein
Tangenten-Puffer, der zu kurz ist, wird von `hasTangentShape` nicht als
Tangente erkannt (die Heuristik liest die Werte, und die sind nicht da)
und landet im Farbe-Zweig, wo dieselbe Länge fehlt. Gemessen: sechs
Vertices, vier Tangenten-Vertices → weder `tangents` noch `colors`, und
`droppedAttributes` **0**.

### 95.4 Was die Tests gefunden haben, und was nicht

Drei der fünf neuen JS-Tests waren zuerst falsch gebaut:

1. Eine Tangente mit zwei Vertices — die Heuristik braucht mindestens
   acht Werte, also wurde die Ebene gar nicht erst als Tangente geprüft.
   Der Test maß einen anderen Fehler als den, den er beschreiben sollte.
2. Eine Tangente mit `(0.7, 0, 0.7, 1)` — `hasTangentShape` verlangt auch
   eine negative Richtung, sonst ist es eine Farbe. Die Ebene landete im
   Farbe-Zweig.
3. Eine Tangente für drei Vertices in einem Dreieck — das ist kein Fehler,
   sondern der Normalfall.

Erst der realistische Fall (sechs Vertices in der Einheit, vier im
Tangenten-Puffer) traf die Lücke. Die Lehre aus Kapitel 94.6 gilt weiter:
Eine Attrappe, die an einer anderen Prüfung scheitert, zeigt auf die
falsche Stelle.

### 95.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Arten im Text | Vorkommnisse | Arten (`droppedAttributeKinds`) |
| Normale + UV mit NaN | 1 Art | 2 Arten |
| zwei Einheiten, eine kaputte Normale | 2 Arten | 1 Art |
| eine kaputte UV-Ebene | 2 Vorkommnisse | 1 |
| Tangenten-Zweig ohne Zähler | still | gezählt |
| Farb-Zweig ohne Zähler (v2) | still | gezählt |
| Aufzählung im Text | 3 Arten | 5 Arten |
| JS-Tests | 179 | 184 |
| Kotlin `GlbBuilderTest` | 30 | 32 |
| Kotlin `BridgeMessagesTest` | 20 | 22 |

---

## 96. Die Zahl neben dem Zähler

### 96.1 Der Befund

Kapitel 95 hat gezeigt, dass ein Zähler und sein Text zwei verschiedene
Fragen beantworten können. Diese Runde sucht nach dem Muster — und zwar
systematisch, nicht durch Hinsehen.

Zuerst eine Aufzählung: welche `recorder`-Felder werden **gesetzt**, und
welche stehen im **Payload**?

```python
set_fields     = re.findall(r'recorder\.(\w+)\s*=', js)
payload_fields = re.findall(r'^      (\w+):', js, re.M)
```

Vier Felder werden gesetzt und stehen nicht im Payload: `droppedKinds`
(der neue Zähler aus 95, wird über `droppedKindCount()` gelesen),
`indexCount`, `modelMatrixCaptured`, `oversize` und `tooManyDraws`.
Davon ist `tooManyDraws` redundant (`skippedDraws` deckt es ab), und
`oversize` wirkt über `droppedBytes`. Kein Fehler.

Dann die zweite Richtung: welche Payload-Felder schreiben ein **Literal**,
obwohl daneben ein Zähler steht?

```python
re.match(r'\s*(\w+):\s*(0|false|null),?', line)   # Zaehlerfelder mit Literal
```

Eine Zeile blieb übrig — und sie war falsch.

### 96.2 Der Rückfallweg schrieb eine feste 0

```js
meshCount: 1,
droppedTriangles: 0,          // <— hier
```

Direkt darüber zählt derselbe Weg:

```js
if (dropped > 0) recorder.droppedTriangles = dropped;
```

Der Zähler wurde also gesetzt, und der Payload ignorierte ihn. Gemessen mit
acht Vertices und vier Dreiecken, davon zwei ungültig:

| | vorher | jetzt |
|---|---|---|
| `indices` | `[0,1,2,6,7,8]` | `[0,1,2,6,7,8]` |
| `droppedTriangles` | **0** | 2 |

Die Geometrie war korrekt — zwei Dreiecke fielen weg, zwei blieben. Nur die
Meldung „Dreiecke fehlen" erschien nie. Ein Fehler, der sich in der Datei
nicht sieht, sondern nur darin, dass niemand etwas sagt.

### 96.3 Ein Text, der Bauteile erfindet

Der zweite Fund kam aus derselben Frage, eine Ebene höher: Zählt der Text
dasselbe wie sein Zähler?

`skinningDropped` wird an vier Stellen erhöht, je einmal für JOINTS_0 und
WEIGHTS_0. Der Text sagt:

> „$count **Bauteile** waren für eine Knochenanimation vorbereitet."

Gemessen:

| Fall | `skinningDropped` | Text sagt |
|---|---|---|
| ein Bauteil, JOINTS_0 | 1 | „ein Bauteil" — richtig |
| ein Bauteil, JOINTS + WEIGHTS getrennt | **2** | „zwei Bauteile" — es ist **eines** |
| zwei Bauteile, eines mit JOINTS | **2** | „zwei Bauteile" — es ist **eines** |

Im zweiten Fall liegen beide Attribute im selben Bauteil, und der Zähler
zählt sie einzeln. Im dritten Fall hat das zweite Bauteil gar keine
Knochenangabe — der Zähler zählt es trotzdem mit, weil `readUnit` je
Einheit zählt und das Layout in beiden Einheiten gesetzt war.

Der Zähler ist nicht falsch: „zwei Angaben verworfen" ist die genauere
Aussage als „ein Bauteil betroffen". Falsch war das **Nomen** im Text.

### 96.4 Was ich nicht geändert habe

Man könnte den Zähler auf „betroffene Bauteile" umstellen. Dagegen spricht,
dass die Einheit dann von der Zählstelle abhinge — ein Bauteil mit zwei
Attributen wäre eine Einheit, ein Bauteil mit einem ebenfalls. Die
Attributzahl ist die Zahl, die man im Puffer sieht. Der Text wurde
angepasst, nicht der Zähler.

### 96.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Payload-Felder mit Literal statt Zähler | 2 | 1 (`drawCount`-Init, korrekt) |
| `droppedTriangles` im Rückfallweg | immer 0 | der Zähler |
| Skinning-Text | „$count Bauteile" | „$count Knochen-Angaben" |
| JS-Tests | 184 | 186 |
| Kotlin `BridgeMessagesTest` | 22 | 23 |

---

## 97. Zwei Stellen, zwei Einheiten

### 97.1 Der Befund

`skippedPrimitives` wird an zwei Stellen erhöht:

```js
if (mode === 0) {                                   // POINTS
  recorder.skippedPrimitives += values.length;       // VERTICES
  return;
}
…
recorder.skippedPrimitives += Math.floor(values.length / 2);   // PAARE
```

Dieselben sechs Punkte ergeben damit je nach Weg **6** oder **3**. Gemessen:

| Fall | `skippedPrimitives` |
|---|---|
| `drawArrays(POINTS, 0, 6)` + ein Dreieck | 6 |
| dieselben sechs Punkte ohne Zeichenaufruf | 0 (Rückfallweg leer) |

Der Text nennt eine dritte Einheit, die zu keiner der beiden passt:

> „6 **Linien oder Punkte** fehlen"

Sechs Werte in einem POINTS-Aufruf sind sechs Punkte. Von Linien ist keine
Rede, und „6 Linien" wären zwölf Werte.

### 97.2 Der zweite Befund: eine falsche Diagnose

Beim Messen fiel auf, dass ein Modell aus **nur** Punkten gar keinen Payload
erzeugt — der Status ist `no-geometry`. Das ist richtig: Punkte lassen sich
nicht als Dreiecke schreiben, und ein erfundener Flächenzug wäre schlimmer
als eine ehrliche Absage.

Falsch war, was die App daraus machte:

```kotlin
val started = result.startsWith("exporting") || result == "payload-sent"
if (started) { onFinished?.invoke() }
else { runStage(view, stages, index + 1, onFinished) }
```

`no-geometry` galt als „diese Stufe war nicht zuständig". Die Kette lief
weiter, alle Stufen fielen durch, und am Ende stand:

> „Keine exportierbare Szene gefunden. Lade die Seite neu …"

Das ist eine **falsche Diagnose**. Die Szene ist da; sie besteht aus Punkten.
Wer daraufhin neu lädt, sucht an der falschen Stelle. Jetzt gibt es ein
eigenes `NO_SURFACES_FOUND`:

> „Die Ansicht zeichnet nur Punkte, keine Flächen. Punkte lassen sich nicht
> als Dreiecksnetz speichern — das Modell selbst ist da, es hat nur keine
> Oberfläche."

### 97.3 Warum das zusammengehört

Beide Befunde sind derselbe: Eine Zahl wurde an zwei Stellen mit zwei
Einheiten gefüllt, und der Text beschrieb eine dritte. Der zweite Befund ist
die Folge — hätte der Punkte-Zweig gezählt, was er verwirft (Vertices), wäre
aufgefallen, dass ein reines Punktemodell nur aus Verworfenem besteht.

### 97.4 Der Compiler hat es gefunden, nicht ich

`bridgeNoSurfacesFound` habe ich in `StringsDe` und `StringsEn` angelegt —
aber nicht im Interface `Strings`. Der Kotlin-Compiler brach mit
`UNRESOLVED_REFERENCE` ab, in der CI, nicht hier: In dieser Umgebung läuft
kein Kotlin.

Genau diese Lücke kann ein Test hier nicht schließen (er braucht den
Compiler), aber ein **anderer** Test kann sie sichtbar machen: Jede eigene
Eigenschaft eines Sprachobjekts, die das Interface nicht kennt, ist ein
Text, den die Oberfläche nie erreicht.

```kotlin
val declared = Strings::class.memberProperties.map { it.name }.toSet()
listOf("StringsDe" to StringsDe::class, "StringsEn" to StringsEn::class)
    .forEach { (label, k) ->
        assertEquals(emptyList<String>(), k.memberProperties
            .filter { it.name !in declared }.map { it.name })
    }
```

Der erste Anlauf dieses Tests prüfte, ob jede Interface-Eigenschaft in beiden
Sprachen gefüllt ist — das taten `english/german texts are filled` längst.
Der Fehler war die andere Richtung, und nur die ist neu.

### 97.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Punkte-Zählung, zwei Zweige | `values.length` und `/2` | `values.length` |
| Text der Punktmeldung | „Linien oder Punkte" | „Punkte … je ein Vertex" |
| reines Punktwolken-Modell | „Keine exportierbare Szene gefunden" | eigene Meldung |
| JS-Tests | 186 | 189 |
| Kotlin `BridgeMessagesTest` | 23 | 25 |
| Kotlin `StringsParityTest` | 10 | 12 |

---

## 98. Zu viel statt zu wenig

### 98.1 Der Befund

Bisher ging es immer um Verluste: Was fehlt, und sagt es jemand? Diese Runde
fand das Gegenteil — **doppelte** Geometrie, die niemand meldet.

Gemessen mit dem Recorder: ein Dreieck, dreimal gezeichnet.

```
positions  9 Werte  = 3 Vertices
meshCount  1
indices    [0,1,2, 0,1,2, 0,1,2]
```

Drei deckungsgleiche Flächen. In der Vorschau flimmern sie (Z-Fighting), und
die Datei ist dreimal so groß wie nötig. Keine Meldung, weil alle Zähler auf
„fehlt etwas" schauen.

### 98.2 Warum der Recorder das tut

`splitUnits` fasst Zeichenaufrufe zu Einheiten zusammen. Der Schlüssel ist
Positionspuffer + Stride + Modellmatrix:

```js
if (byPositions[u].buffer === posView.buffer &&
    byPositions[u].stride === (posView.stride || 12) &&
    sameMatrix(byPositions[u].modelMatrix, callMatrix)) { … }
```

Das ist **richtig** für Materialgruppen: Ein Mesh mit zwei Materialien wird
mit zwei `drawElements` auf denselben Puffer gezeichnet, nur mit
verschiedenen Offsets im Indexpuffer. Sie gehören in einen Knoten.

Es ist **falsch** für einen Schattenpass: Der zeichnet dasselbe Mesh noch
einmal, mit demselben Puffer, derselben Matrix, demselben Offset und
derselben Länge — nur mit einem anderen Shader. Der Recorder sieht den
Shader nicht; er sieht zwei identische Aufrufe und hält sie für zwei
Materialgruppen.

### 98.3 Die Unterscheidung

Der Unterschied liegt im Chunk: Materialgruppen haben verschiedene
**Offsets**, ein Schattenpass nicht.

```js
if (alt.offset === neuerChunk.offset &&
    alt.count === neuerChunk.count &&
    alt.indexBuffer === neuerChunk.indexBuffer &&
    alt.indexType === neuerChunk.indexType &&
    alt.mode === neuerChunk.mode &&
    alt.kind === neuerChunk.kind) {
  recorder.repeatedDraws++;
}
```

Gemessen:

| Fall | `repeatedDraws` | `indices` |
|---|---|---|
| ein Dreieck, einmal gezeichnet | 0 | 3 |
| ein Dreieck, dreimal gezeichnet | **2** | 9 |
| zwei Materialgruppen (Offset 0 und 6) | **0** | 6 |
| zwei Meshes, je ein Aufruf | 0 | 6 |

Die dritte Zeile ist die wichtige: Materialgruppen dürfen nicht mitzählen,
sonst meldet jedes Modell mit mehreren Materialien „doppelt gezeichnet" —
und die Meldung wäre wertlos.

### 98.4 Die Geometrie bleibt, wie sie ist

Doppelte Indizes sind in glTF erlaubt. Sie zu entfernen hieße raten, welche
Kopie die richtige ist — und bei einem Spiegelpass ist keine „falsch", sie
liegt nur zufällig gleich. Der Recorder **meldet** die Zahl, er filtert
nicht. Das ist die Maximalfidelity-Regel aus Kapitel 55: kein Filter ohne
Meldung, und kein Filter, der die Absicht der Seite erraten müsste.

### 98.5 Die Meldung ist keine Verlustmeldung

Alle anderen WebGL-Meldungen berichten etwas Fehlendes. Diese nicht:

> „3 Bauteile wurden doppelt gezeichnet (Schatten- oder
> Spiegel-Durchgänge). Die Kopien liegen deckungsgleich übereinander: Die
> Datei ist dadurch größer als nötig, und in der Vorschau kann es flimmern.
> **Es fehlt nichts.**"

Der letzte Satz ist der wichtigste. Ohne ihn liest sich die Meldung wie die
anderen und schickt den Nutzer auf die Suche nach einem fehlenden Bauteil,
das es nie gab. Der Test prüft darum beide Richtungen: dass „fehlt nichts"
dasteht **und** dass das Wort „fehlen" nicht vorkommt.

### 98.6 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| dreimal gezeichnetes Dreieck | `indices` 9, keine Meldung | `repeatedDraws` 2, Meldung |
| Materialgruppen | – | zählen nicht mit |
| JS-Tests | 189 | 191 |
| Kotlin `GlbBuilderTest` | 32 | 34 |
| Kotlin `BridgeMessagesTest` | 25 | 26 |
| Kotlin `ParserFieldCoverageTest` | 11 | 12 |

---

## 99. Die Grenze, die nur eine Meldung deckelt

### 99.1 Der Befund am Kommentar

Über `MAX_INSTANCES` stand seit Runde 53:

```js
// Instanzierte Zeichenaufrufe koennen sehr viel mehr Puffer erzeugen
// (eine Matrix je Instanz). Eigenes, hoeheres Limit — aber begrenzt.
var MAX_INSTANCES = 512;
```

Nachgesehen, was `recordInstanced` tatsächlich anlegt:

```js
if (last) last.instances = instanceCount;      // EIN Feld am Aufruf
recorder.instanceCount = ... Math.min(instanceCount, MAX_INSTANCES);
```

**Je Instanz wird nichts angelegt.** Kein Puffer, keine Matrix, kein Array.
Der Kommentar beschreibt einen Schutz, den es nicht gibt. Was die Grenze
wirklich tut: sie kappt eine **Meldung**.

Gemessen mit einem Aufruf über 1000 Instanzen:

```
instanceCount    512
tatsächlich     1000 gezeichnet
verschluckt      488
```

488 Kopien still. Das ist derselbe Fehler wie das Literal aus Kapitel 96, nur
eine Ebene höher: eine Zahl, die etwas anderes behauptet als die Wirklichkeit,
und niemand sagt es.

### 99.2 Der Fix: kappen ja, schweigen nein

```js
recorder.instanceCount = ... + Math.min(instanceCount, MAX_INSTANCES);
if (instanceCount > MAX_INSTANCES) {
  recorder.instanceOverflow = ... + (instanceCount - MAX_INSTANCES);
}
```

Die Grenze bleibt — ein Payload soll nicht an einer Riesenzahl scheitern —,
aber sie lügt nicht mehr. Gemessen: 1000 + 5 Instanzen ergeben
`instanceCount 517` **und** `instanceOverflow 488`; zusammen 1005, die
gezeichnete Menge.

### 99.3 Der zweite Befund: die falsche Einheit im Text

Beim Nachrechnen fiel auf, dass die Meldung selbst nicht stimmte:

> „Die Ansicht zeichnet **6 Kopien desselben Bauteils**. Gespeichert ist es
> **einmal** …"

Der Zähler summierte Instanzen über **alle** Aufrufe. Zwei Aufrufe mit je drei
Instanzen sind aber zwei Bauteile mit je drei Fassungen: gezeichnet 6,
gespeichert 2 — es fehlen also **4**. Die Meldung sagte „6 Kopien … einmal
gespeichert" und damit 5 fehlend. Zwei Zahlen falsch, in einem Satz (und
„desselben Bauteils" bei zwei Bauteilen gleich mit).

Das ist zum dritten Mal dasselbe Muster wie in Kapitel 95–97: **Der
Meldungstext nennt eine andere Einheit als der Zähler zählt.** Diesmal war die
Einheit „Instanzen" statt „Zusatzkopien".

### 99.4 Die Rechnung

```
Zusatzkopien = (instanceCount + instanceOverflow) − instanceDraws
             = gezeichnet − gespeichert
```

`instanceDraws` stand seit Runde 53 in jedem Payload und wurde von niemandem
gelesen — der dritte Fall dieser Art in dieser Runde. Ohne sie wäre „ein
Aufruf mit drei Instanzen" nicht von „drei Aufrufe mit je einer" zu
unterscheiden, und die Rechnung ginge nicht auf.

Gemessen:

| Szene | gezeichnet | gespeichert | Meldung vorher | jetzt |
|---|---|---|---|---|
| 1 Aufruf, 3 Instanzen | 3 | 1 | „3 Kopien … einmal" | 2 Zusatzkopien |
| 2 Aufrufe, je 3 | 6 | 2 | „6 Kopien … einmal" | 4 Zusatzkopien |
| 1 Aufruf, 1000 | 1000 | 1 | „512 Kopien … einmal" | 999 Zusatzkopien |

Die letzte Zeile ist die Probe aufs Exempel: Ohne `instanceOverflow` hätte die
Rechnung `512 − 1 = 511` ergeben und **488 Kopien unterschlagen**. Mit dem
Feld kommt 999 heraus — die Zahl, die stimmt.

(Die 517 in 99.2 kommen zustande, weil dort ein zweiter Aufruf mit fünf
Instanzen dazukommt. Gerechnet wird immer mit dem, was der Recorder gezählt
hat, nie mit einer runden Zahl aus dem Beispiel.)

Der Einzahl-Fall („1 Kopie") ist ein eigener Zweig: „1 Kopien" wäre der
nächste Fehler gewesen.

### 99.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| 1000 Instanzen | `instanceCount` 512, Rest stumm | `+ instanceOverflow` 488 |
| Text bei 2 Aufrufen × 3 | „6 Kopien desselben Bauteils" | „4 Zusatzkopien" |
| JS-Tests | 191 | 193 |
| Kotlin `GlbBuilderTest` | 34 | 36 |
| Kotlin `BridgeMessagesTest` | 26 | 27 |
| Kotlin `ParserFieldCoverageTest` | 12 | 13 |

---

## 100. Zwei Grenzen, eine Meldung

### 100.1 Der Befund

Das Skript hat zwei Grenzen für Puffer:

| Grenze | Konstante | Zähler | Meldung |
|---|---|---|---|
| Anzahl | `MAX_BUFFERS` = 64 | `droppedBuffers` | „138 Puffer wurden nicht aufgezeichnet (Grenze 64)" |
| Bytes | `MAX_PAYLOAD_BYTES` = 24 MB | `droppedBytes` | „Rund N MB passten nicht in einen Durchgang (Grenze 24 MB)" |

In der Anzahl-Verzweigung stand:

```js
recorder.oversize = true;
recorder.droppedBytes = (recorder.droppedBytes || 0) + size;   // ← hier
recorder.droppedBuffers = (recorder.droppedBuffers || 0) + 1;
```

`droppedBytes` speist die **Byte-Grenzen**-Meldung. Gemessen mit 200 Puffern
à 400 Byte (80 KB, weit unter 24 MB, aber über der 64er-Grenze):

```
droppedBuffers   138
droppedBytes     54442   = 53 KB
=> Meldung: "Rund 1 MB Geometrie passten nicht in einen Durchgang (Grenze 24 MB)"
```

Zwei Meldungen für einen Vorfall — und die zweite nennt eine Ursache, die nie
gegriffen hat, und macht aus 53 KB ein Megabyte. Der Kommentar im Interface
(`Strings.kt`) beschreibt diesen Fehler seit einer früheren Runde als gelöst;
behoben war nur der **Text**, nicht der Zähler, der ihn auslöst.

### 100.2 Die zweite Hälfte: die Rundung

```kotlin
val megabytes = (result.droppedBytes / (1024 * 1024)).coerceAtLeast(1)
```

`coerceAtLeast(1)` war ein Pflaster gegen „Rund **0** MB" — und machte damit
aus jedem Wert unter einem Megabyte ein Megabyte. Für die echte Byte-Grenze
kommt das kaum vor (24 MB), aber die Meldung darf nicht lügen, nur weil die
Zahl unhandlich ist.

### 100.3 Der Fix

Getrennte Felder, getrennte Meldungen, ehrliche Einheiten:

```js
recorder.countLimitBytes = (recorder.countLimitBytes || 0) + size;
```

```
Meldung Anzahl:  "138 Puffer wurden nicht mehr aufgezeichnet (Grenze 64
                  je Durchgang), darin 53 KB. Das Uebrige ist gespeichert."
Meldung Bytes:   "25 MB Geometrie passten nicht in einen Durchgang
                  (Grenze 24 MB)."
```

Die Einheit wählt der Text: unter 1 KB Byte, unter 1 MB KB, darüber MB. Die
Brücke reicht **Bytes** durch und rechnet nicht mehr selbst — die Umrechnung
gehört dorthin, wo die Sprache bekannt ist.

### 100.4 Ein alter Test behauptete die Vermischung

`Puffer jenseits der Anzahlgrenze werden gezaehlt` forderte:

```js
assert.strictEqual(p.droppedBytes, 6 * 36);
```

Das war richtig, solange beide Grenzen in ein Feld schrieben — und genau
falsch, seit sie getrennt sind. Wie in Kapitel 97: **nicht löschen, beidseitig
umstellen.** Die Bytes müssen weiter gezählt werden, nur bei der Meldung, zu
der sie gehören:

```js
assert.strictEqual(p.countLimitBytes, 6 * 36, 'die Bytes muessen mitgezaehlt werden');
assert.strictEqual(p.droppedBytes, 0, 'die 24-MB-Meldung darf hier nicht ausloesen');
```

### 100.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| 200 Puffer à 400 B | „Rund 1 MB (Grenze 24 MB)" | „138 Puffer, 53 KB (Grenze 64)" |
| echte Byte-Grenze | funktionierte | unverändert, eigene Meldung |
| 54 KB in der Meldung | „1 MB" | „53 KB" |
| JS-Tests | 193 | 195 |
| Kotlin `GlbBuilderTest` | 36 | 38 |
| Kotlin `BridgeMessagesTest` | 27 | 29 |
| Kotlin `ParserFieldCoverageTest` | 13 | 14 |

---

## 101. Die Zahl lag vor und wurde weggeworfen

### 101.1 Der Befund

Ein Modell aus lauter Punkten. Der Recorder arbeitet korrekt, die Zähler aus
Kapitel 97 stehen:

```
skippedPrimitives  6
drawCount          1
```

Der Export gibt `no-geometry` zurück, es geht **kein Payload** raus, und die
App meldet „Keine Oberflächen gefunden". Die sechs Punkte erfährt niemand.

Der Grund ist eine Kette, die an einer Stelle abreißt:

```
recordDraw → skippedPrimitives = 6
   ↓
buildPayload → keine Flächen →  return null
   ↓
__THREED_exportWebGLBuffers → return 'no-geometry'      (kein Payload)
   ↓
pushMessages(...)  ←  hängt am Payload, läuft nie
```

`pushMessages` ist der einzige Ort, an dem `skippedPrimitives` zur Meldung
wird. Die Meldung aus Kapitel 97 — „6 Punkte … lassen sich nicht als Flächen
darstellen" — war richtig formuliert und **konnte in genau dem Fall nicht
erscheinen, für den sie geschrieben wurde**. Sie war nur sichtbar, wenn
daneben ein Dreieck existierte.

### 101.2 Die Gegenprobe, die es zeigt

| Szene | Status | Payload | Meldung |
|---|---|---|---|
| 6 Punkte | `no-geometry` | – | **keine** |
| Dreieck + 3 Punkte | `payload-sent` | `skippedPrimitives 3` | ja |

Dieselbe Ursache, zwei Ausgänge — und der schlechtere Fall (nur Punkte)
schweigt.

### 101.3 Der Fix: der Befund reist im Status

```js
return 'no-geometry:' + ng.skippedPrimitives + ':' + ng.droppedTriangles +
  ':' + ng.repeatedDraws;
```

Der Status ist der einzige Kanal, der den Abbruch überlebt. `ExtractorWebViewClient`
liest die Zahlen und schickt sie als Meldungen — die aus Kapitel 97 und die aus
Kapitel 98 (`repeatedDraws`), die im selben Zweig verloren gingen.

Ein Payload mit leerer Geometrie wäre der falsche Weg: Ein Accessor mit
`count 0` ist laut Spec ungültig, und `build()` lehnt ihn ab. Gemeldet wird
ohne Datei.

### 101.4 Zwei Fallen beim Bauen

**Falle 1: der exakte Vergleich.** In der App stand

```kotlin
if (result == "no-geometry") { ... }
```

Mit dem Zusatz wäre der Status in den `else`-Zweig gefallen, die Kette wäre
weitergelaufen und hätte am Ende „Keine exportierbare Szene gefunden" gemeldet
— **die falsche Diagnose aus Kapitel 97, wiederbelebt durch ihre eigene
Verbesserung.** Jetzt `startsWith`.

**Falle 2: zwei Tests aus Kapitel 97.** Beide forderten
`assert.strictEqual(status, 'no-geometry')`. Richtig, solange es keinen Befund
gab. Beidseitig umgestellt: der Anfang muss weiter `no-geometry` sein (daran
hängt die App), und die Zahl steht dabei.

**Falle 3, selbst gebaut:** Ich hatte ein Zurücksetzen an den Funktionsanfang
gesetzt und einen Test dafür geschrieben — der Test baute zwei **verschiedene**
Recorder und prüfte damit nichts. Beim Nachsehen zeigte sich: Das Zurücksetzen
war toter Code, weil jeder Abbruchweg den Wert beim Auslesen schon leert. Test
und Code entfernt, Begründung an die Deklaration geschrieben.

### 101.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| 6 Punkte, kein Dreieck | `no-geometry`, keine Meldung | `no-geometry:6:0:0` → „6 Punkte fehlen" |
| Abbruch ohne Zahlen | `no-geometry` | unverändert |
| JS-Tests | 195 | 196 |
| Kotlin `ExportResultContractTest` | 21 | 21 (zwei Zusicherungen ergänzt) |

---

## 102. Der fünfte Wert

### 102.1 Der Befund

Kapitel 101 hat den Status geöffnet, damit die Zahlen den Abbruch überleben. Ein
Blick auf die Liste der Zähler zeigt, dass noch einer fehlte:

```
300 Zeichenaufrufe, alle GL_POINTS
  Status    no-geometry:768:0:255        ← Kapitel 101
  Recorder  skippedDraws 44              ← nicht im Status
```

`skippedDraws` zählt die Aufrufe jenseits des 256er-Limits, und sie entstehen
**vor** dem Lesen: `recordDraw` prüft das Limit, bevor es den Aufruf überhaupt
in `drawCalls` legt. Ein Modell ohne Flächen verlor sie damit doppelt — keine
Datei und keine Meldung.

Das ist derselbe Fehler wie in Kapitel 101, nur eine Ebene früher: Die Zahl lag
im Recorder, und der Abbruchweg kannte sie nicht.

### 102.2 Der Fix

Ein fünfter Wert im Status:

```
no-geometry:768:0:255:44
             │   │ │   └─ verschluckte Aufrufe (Kapitel 102)
             │   │ └───── Wiederholungen (98)
             │   └─────── verworfene Dreiecke (96)
             └─────────── Punkte (97)
```

Die App liest alle fünf und schickt für jeden eine eigene Meldung — jede nennt
ihre eigene Ursache und ihren eigenen Rat. „Lade die Seite neu" (verschluckte
Aufrufe) ist ein anderer Rat als „Punkte lassen sich nicht als Flächen
darstellen".

### 102.3 Was die Gegenprobe zeigte

Ich nahm den fünften Wert wieder heraus. Ergebnis: **drei** Tests rot, nicht
einer — die beiden aus Kapitel 101 vergleichen den ganzen Status und fallen
mit, sobald das Format kürzer wird. Das ist die Absicherung, die man haben
will: Wer das Format ändert, merkt es sofort.

Der Test für den neuen Wert prüft darum nicht nur, dass eine Zahl da ist,
sondern dass sie **mit dem Recorder übereinstimmt**:

```js
assert.strictEqual(Number(teile[4]), rec.skippedDraws);
```

Eine 0 an dieser Stelle wäre nicht falsch formatiert, sondern falsch.

### 102.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| 300 Punkte-Aufrufe | `no-geometry:768:0:255` | `…:44` → „44 Bauteile fehlen" |
| Abbruch ohne Zahlen | `no-geometry` | unverändert |
| Statusformat | 4 Teile | 5 Teile, alte bleiben lesbar |
| JS-Tests | 196 | 197 |
| Kotlin gesamt | 727 | 727 |

---

## 103. Die unerreichbare Zeile

### 103.1 Der Befund

Drei Zeilen am Anfang des Exports:

```js
if (!bridge) return 'no-bridge';
if (recorded.length === 0) return 'no-buffers';
if (recorder.oversize && recorded.length === 0) return 'too-large';
```

Die dritte Bedingung enthält `recorded.length === 0` — dieselbe Bedingung, die
die zweite Zeile schon geprüft hat. Ist die dritte wahr, ist die zweite immer
wahr, und die Funktion hat längst zurückgegeben. **`too-large` war
unerreichbar.**

Gemessen mit einem Puffer über 24 MB:

```
oversize      true
droppedBytes  28 MB
Status        'no-buffers'      ← statt 'too-large'
```

Und `no-buffers` behandelt die App nicht: Der Status fiel in den `else`-Zweig,
die Kette lief weiter und meldete am Ende **„Keine exportierbare Szene
gefunden"** — obwohl die Szene da war und nur zu groß.

### 103.2 Zwei Fehler in einer Zeile

1. **Die Reihenfolge.** Das Symptom („nichts aufgezeichnet") wurde vor der
   Ursache („weil es zu groß war") geprüft. Jetzt steht die Ursache vorn.
2. **Der fehlende Empfänger.** Selbst mit richtigem Status hätte die App
   nichts gemeldet — `too-large` und `no-buffers` hatten keinen Zweig.

Beides musste zusammen repariert werden. Nur die Reihenfolge zu ändern hätte
den Status korrekt gemacht und die Meldung trotzdem verschluckt.

### 103.3 Warum eine eigene Meldung für `no-buffers`

Beide Zustände endeten vorher in derselben Meldung, aber der Rat ist
verschieden:

> **ohne Szene:** „Keine exportierbare Szene gefunden."
>
> **ohne Puffer:** „Es wurde noch keine Geometrie aufgezeichnet. Lade die Seite
> neu und drehe das Modell einmal im Betrachter, damit es zeichnet — dann
> starte den Export erneut."

Der zweite Fall tritt auf, wenn der Export zu früh läuft oder der Viewer seine
Puffer in einem iframe anlegt. „Lade die Seite neu und such ein Modell" wäre
dort die falsche Suche — das Modell ist bereits da.

Für `too-large` gibt es die Meldung `EXPORT_TOO_LARGE` bereits („Export zu groß
(Grenze 24 MB)"); sie wurde nur von diesem Weg nie erreicht.

### 103.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| 28-MB-Puffer | `no-buffers` → „keine Szene" | `too-large` → „Export zu groß (Grenze 24 MB)" |
| Seite ohne Puffer | „keine Szene" | eigener Rat („neu laden und drehen") |
| JS-Tests | 197 | 199 |
| Kotlin `BridgeMessagesTest` | 29 | 30 |
| Kotlin gesamt | 727 | 728 |

---

## 104. Der Fehler, der als fehlende Szene galt

### 104.1 Der Befund

Nach Kapitel 103 blieben zwei Statuswerte übrig, die die Stufenkette nicht
kannte:

| Status | Bedeutung | Behandlung |
|---|---|---|
| `unavailable` | Die Funktion gibt es auf dieser Seite nicht | keine |
| `error: …` | Das Skript hat eine Ausnahme geworfen | keine |
| *(alles andere)* | – | nächste Stufe |

Beide fielen in den `else`-Zweig, die Kette lief durch alle Stufen und meldete
am Ende **„Keine exportierbare Szene gefunden"**.

Für `error:` heißt das: Ein Fehler in **unserem eigenen Skript** wurde dem
Nutzer als fehlendes Modell verkauft. Die Meldung schickt ihn auf die Suche
nach etwas, das er nicht finden kann — und der eigentliche Grund war in der
Ausnahme stand bereits da, nur nicht sichtbar.

### 104.2 Zwei Fälle, zwei Behandlungen

`error: …` → `WEBGL_FAILED` mit dem Grund aus der Ausnahme. Der Grund ist
technisch und kommt aus dem Skript; die Einordnung („fehlgeschlagen")
übersetzt der Fall.

`unavailable` → eigener Fall `STAGE_UNAVAILABLE`, **nicht** `WEBGL_FAILED` mit
einem Grund-String. Der Grund dafür ist derselbe wie in Kapitel 30:

> „Diese Schicht kennt keine Sprache — sie stand hier aber bisher nur auf
> Deutsch, und die Oberfläche zeigte den Text unverändert an."
> — Kommentar an `pushMessage`

Mein erster Anlauf schrieb genau das hin: `"Stufe nicht verfuegbar"` als
String in `ExtractorWebViewClient`. Ein deutscher Satz an einer Stelle, die
die Sprache nicht kennt — der Fehler, den der Kommentar zwei Dateien weiter
beschreibt.

### 104.3 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `throw new Error("boom")` | „Keine exportierbare Szene gefunden" | „WebGL-Export fehlgeschlagen: boom" |
| `unavailable` | dito | „Diese Seite hat eine ältere Fassung des Export-Skripts …" |
| Kotlin `BridgeMessagesTest` | 30 | 31 |
| Kotlin gesamt | 728 | 729 |

---

## 105. Das Literal, das ich selbst geschrieben habe

### 105.1 Der Befund

Eine Runde nach Kapitel 96 („das Literal im Payload") habe ich dasselbe getan:

```kotlin
} else if (result == "too-large") {
    bridge.pushMessage(
        BridgeMessages.Kind.EXPORT_TOO_LARGE,
        "24"                     // ← getippt, nicht abgeleitet
    )
```

Die 24 ist die Byte-Grenze des WebGL-Recorders. Sie steht in `hooks.js` als
`MAX_PAYLOAD_BYTES = 24 * 1024 * 1024`, und sie stand in zwei Meldungstexten
noch einmal. Jetzt an einer vierten Stelle — und keine davon weiß von den
anderen.

Wird die Grenze im Skript angehoben, meldet die App weiter „Grenze 24 MB". Der
Nutzer bekommt eine Grenze genannt, die nicht mehr gilt, und kann sich auf
einen Export freuen, der längst scheitert.

### 105.2 Der Unterschied zur Doppelung in den Texten

Bei den zwei Meldungstexten ist die Zahl Teil des Satzes („Grenze 24 MB") — sie
gehört dahin, solange sie stimmt. Der Fehler in `ExtractorWebViewClient` war
ein anderer: Eine **Konstante der Logik** wurde zur Anzeige getippt. Die
Wiederholung in einem Satz ist Absicht, die in einem Parameter ist ein Fehler.

### 105.3 Der Fix

```kotlin
internal const val WEBGL_PAYLOAD_LIMIT_MB = 24
```

Und ein Test, der die beiden Konstanten gegeneinander hält — er liest den Wert
**aus `hooks.js`**, statt ihn zu raten:

```kotlin
val m = Regex("MAX_PAYLOAD_BYTES = (\\d+) \\* 1024 \\* 1024").find(hooks)
assertEquals(grenzeMb, WEBGL_PAYLOAD_LIMIT_MB)
```

Der Test prüft außerdem, dass die Meldung die Konstante benutzt und die Zahl
nicht mehr getippt wird. Damit kann die Grenze nur noch an einer Stelle
veraltet sein — und dann wird die CI rot.

### 105.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Grenze im Skript | 24 | 24 |
| Grenze in Kotlin | getippt `"24"` | Konstante, per Test gebunden |
| Stellen, die auseinanderlaufen können | 2 | 1 |
| Kotlin gesamt | 729 | 730 |


---

## 106. Die erste Meldung sah niemand

### 106.1 Der Befund

Kapitel 101–104 haben den `no-geometry`-Weg mit Zahlen ausgestattet. Ein Blick
auf die Anzeige zeigt, dass sie dort nicht ankommen:

```kotlin
LaunchedEffect(messageCount) {
    // Hinweis-Snackbar
    messages.lastOrNull()?.let { snackbar.showSnackbar(bridge.localized(it, t)) }
}
```

**`lastOrNull()`.** Bei einem Punktwolken-Modell mit 300 Aufrufen schickt der
Client jetzt vier Meldungen:

| # | Meldung | Inhalt |
|---|---|---|
| 1 | `NO_SURFACES_FOUND` | „Die Ansicht zeichnet nur Punkte, keine Flächen …" |
| 2 | `WEBGL_SKIPPED_PRIMITIVES` | „768 Punkte fehlen" |
| 3 | `WEBGL_REPEATED_DRAWS` | „255 Bauteile wurden doppelt gezeichnet" |
| 4 | `WEBGL_SKIPPED_MESHES` | „44 Bauteile fehlen" |

Der Nutzer sah **Nummer 4**. Und in diesem Fall ist das nicht bloß unvollständig,
sondern irreführend: „44 Bauteile fehlen" klingt nach einem Modell, dem Teile
abhanden kamen — nicht nach einem Modell, das nur aus Punkten besteht und
deshalb gar nicht gespeichert werden konnte. Nummer 3 („255 Bauteile wurden
doppelt gezeichnet") ist ein Nebenbefund über eine Geometrie, die es in der
Datei nie gab.

Die wichtigste Meldung stand zuerst und wurde von der Anzeige systematisch
verdrängt.

### 106.2 Warum nicht jede einzeln zeigen

Der naheliegende Fix — eine Schleife, die alle Meldungen nacheinander zeigt —
hat dasselbe Problem in Zeitlupe: Eine Snackbar ersetzt die vorige, und der
Nutzer sieht wieder nur die letzte. Zudem kommt die Meldung als ein Effekt; sie
in vier zu zerlegen hieße vier Schnappschüsse übereinander.

Stattdessen wird die Runde zu **einem** Text zusammengefasst, die erste
Meldung zuerst:

```kotlin
fun localizedAll(t: Strings): String =
    _messages.value.joinToString(" - ") { BridgeMessages.localize(it, t) }
```

> „Die Ansicht zeichnet nur Punkte, keine Flächen. … - 768 Punkte fehlen … -
> 255 Bauteile wurden doppelt gezeichnet … - 44 Bauteile fehlen …"

Der Satz beginnt mit dem, was der Nutzer wissen muss, und die Zahlen folgen als
Begründung. Die Reihenfolge der Liste ist die Reihenfolge der Aussage — deshalb
prüft der Test sie (die Regex steht im Test, nicht hier):

- die Anzeige darf `messages.lastOrNull()` nicht mehr enthalten
- sie muss `localizedAll` benutzen
- im Client muss `NO_SURFACES_FOUND` **vor** den Zahlen stehen

### 106.3 Was der Test nicht kann

`JsBridge` braucht `Context` und `CoroutineScope`; ohne Android-Framework lässt
sich hier keine Instanz bauen. Der Test prüft darum den Quelltext — wie
`StateUpdateAtomicityTest` es für die atomaren Updates schon tut. Das prüft
nicht das Verhalten, sondern die Absicht: dass die Anzeige die Liste nimmt und
nicht ihr letztes Element.

### 106.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Punktwolke, 300 Aufrufe | zeigt „44 Bauteile fehlen" | beginnt mit „zeichnet nur Punkte" |
| Anzeige | `lastOrNull()` | alle Meldungen, erste zuerst |
| Fehler-Snackbar | `lastOrNull()` | unverändert (Fehler sind einzeln) |
| Kotlin gesamt | 730 | 734 (`MessageOrderTest`, 4 Tests) |

---


---

## 107. Die Meldung, die niemand lesen konnte

### 107.1 Der Befund

Kapitel 106 hat die Runde zu einem Text zusammengefasst. Ein Blick auf die
Anzeige zeigt, dass sie dadurch unlesbar wurde:

```kotlin
snackbar.showSnackbar(bridge.localizedAll(t))
```

`showSnackbar(message)` ohne weitere Angaben benutzt `SnackbarDuration.Short` —
**vier Sekunden**. Der zusammengefasste Text misst an den vier Meldungen des
`no-geometry`-Wegs:

| Meldung | Zeichen |
|---|---|
| `NO_SURFACES_FOUND` | 209 |
| `WEBGL_SKIPPED_PRIMITIVES` | 239 |
| `WEBGL_REPEATED_DRAWS` | 287 |
| `WEBGL_SKIPPED_MESHES` | 202 |
| **zusammen** | **937** |

Bei einem vorsichtigen Lesetempo von 15 Zeichen je Sekunde passen in vier
Sekunden **60 Zeichen**. Der Nutzer sah den halben ersten Satz — „Die Ansicht
zeichnet nur Punkte, kei…" — und dann war es weg. Allein die erste Meldung
braucht vierzehn Sekunden.

Kapitel 106 hat die Meldung also gerettet und sie dabei unlesbar gemacht. Der
Fehler war nicht die Zusammenfassung, sondern die feste Dauer.

### 107.2 Die Dauer folgt der Länge

```kotlin
object SnackbarTiming {
    const val CHARS_PER_SECOND = 15
    fun durationFor(textLength: Int) = when {
        textLength <= 60  -> SnackbarDuration.Short        //  4 s
        textLength <= 150 -> SnackbarDuration.Long         // 10 s
        else              -> SnackbarDuration.Indefinite   // steht, bis getippt
    }
}
```

Die zwei Grenzen sind keine runden Zahlen, sondern die Lesezeit der Stufen:
60 Zeichen / 15 = 4 s, 150 / 15 = 10 s. Wer sie verschiebt, verschiebt auch
das Verhältnis — der Test prüft beide Seiten:

```kotlin
assertEquals(4, SnackbarTiming.secondsNeeded(60))
assertEquals(10, SnackbarTiming.secondsNeeded(150))
```

Dazu `withDismissAction = true`: Was stehen bleibt, muss sich wegtippen lassen.

### 107.3 Warum nicht einfach immer `Indefinite`

Weil dann jede Meldung stehen bliebe und der Nutzer sie **jedes Mal** wegtippen
müsste — auch „Modell gespeichert". Die Abstufung ist der Punkt: kurze
Bestätigung verschwindet von selbst, lange Erklärung wartet.

### 107.4 Was ich unterwegs verworfen habe

Ich hatte zuerst einen eigenen `SnackbarHost` mit `actionOnNewLine` gebaut,
um mehr Zeilen zu zeigen. Die Parameter habe ich **nicht** gegen die installierte
Material3-Fassung geprüft — geraten. Ein unbekannter Parameter ist ein
Kompilierfehler, und ich hätte es erst in der CI gesehen. Zurückgenommen: Der
belegte Fehler war die Dauer, nicht die Zeilenzahl.

### 107.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| 937 Zeichen | 4 s (60 Zeichen sichtbar) | steht, bis geschlossen |
| 209 Zeichen | 4 s | 10 s (genug für 150) |
| „Modell gespeichert" | 4 s | 4 s (unverändert) |
| Kotlin gesamt | 734 | 757 (`SelectionModelTest` 14, `GlbBuilderTest` +13, `BridgeMessagesTest` +2) |

---


---

## 108. Drei Funktionen, die niemand rief

### 108.1 Der Befund

Statt zu raten, wo noch etwas liegt, habe ich die Skripte nach Funktionen
durchsucht, deren Name genau **einmal** vorkommt — also nur in der eigenen
Definition:

```
hooks.js          56 Funktionen, ohne weitere Erwähnung: 2
decode_glb.js      8 Funktionen, ohne weitere Erwähnung: 1
three_export.js    7 Funktionen, ohne weitere Erwähnung: 0
babylon_export.js  7 Funktionen, ohne weitere Erwähnung: 0
```

Die drei:

| Funktion | Wo | Was sie tut |
|---|---|---|
| `uintsFromBuffer` | `hooks.js` | liest einen Puffer als U32-Liste |
| `ushortsFromBuffer` | `hooks.js` | dasselbe als U16 |
| `blobUrlFromBase64` | `decode_glb.js` | Base64 → Blob-URL |

Keine davon wird irgendwo gerufen — auch nicht in den Tests.

### 108.2 Warum das teurer ist als es aussieht

Der aktuelle Index-Leser heißt `indexValues` und hat eine ausführliche
Begründung, warum er den Typ **aus dem Zeichenaufruf** nimmt statt zu raten.
Daneben lagen zwei Funktionen, die genau das Gegenteil tun: Sie raten die
Breite aus der Pufferlänge.

Wer den Index-Leser anfasst und `ushortsFromBuffer` für den aktuellen hält,
ändert eine Funktion, die nie läuft — und merkt es nicht, weil nichts
fehlschlägt. Toter Code ist nicht nur Ballast; er sieht wie eine Alternative
aus.

`blobUrlFromBase64` ist aus einem anderen Grund irreführend: Es sieht aus wie
der Weg, auf dem die Decoder-Dateien in die Seite kommen. Sie kommen aber über
`https://threed.local/decoders/…` vom WebViewClient (siehe `getDecoderAsset`).
Wer hier ein Speicherleck durch nicht freigegebene Blob-URLs vermutet, sucht an
der falschen Stelle.

### 108.3 Dasselbe in Kotlin

Dieselbe Suche über `app/src/main/java` fand 25 Kandidaten. Die meisten sind
kein toter Code:

- `@JavascriptInterface` — wird von der Seite gerufen, nicht von Kotlin
- öffentliche API mit Tests aber ohne Aufrufer in der App (`needsExplanation`,
  `isModelUrl`, …) — absichtlich testbar
- Compose-Callbacks (`onCreateWindow`)

Drei blieben übrig:

| Funktion | Befund |
|---|---|
| `urlKey(url)` | Delegation an `normalizedKey` — die wird direkt benutzt |
| `resetCounters()` | setzte `_savedCount` und `exportSequence` zurück, wurde nie gerufen |
| `clearDetected()` | Duplikat von `resetDetected()` (das zusätzlich `_savedUrls` leert) |

`clearDetected` ist der interessanteste Fall: Es sah wie die Aufräumfunktion
aus, und `resetDetected` — die tatsächlich gerufene — leert **zwei** Dinge.
Wer `clearDetected` benutzt hätte, hätte die Liste geleert und die Menge der
gespeicherten URLs stehen gelassen; die neue Seite hätte Modelle der alten als
„schon gespeichert" gezeigt.

### 108.4 Der Test

Damit die Liste nicht wieder wächst:

```kotlin
val definiert = Regex("^\\s*function\\s+(\\w+)\\s*\\(", RegexOption.MULTILINE)
    .findAll(hooks).map { it.groupValues[1] }.toSet()
val ungerufen = definiert.filter { name ->
    Regex("\\b" + Regex.escape(name) + "\\b").findAll(hooks).count() <= 1
}
assertTrue("Funktionen ohne Aufrufer: $ungerufen", ungerufen.isEmpty())
```

Gegenprobe: eine Funktion `zzToteProbe` eingesetzt ⇒ der Test wäre rot.

Der Test deckt bewusst nur `hooks.js` ab. Eine Suche über alle vier Skripte
fände auch Funktionen, die von der Seite aus gerufen werden (die Export-Skripte
setzen `window.__THREED_*`) — das wäre eine Ausnahmeliste, die selbst pflegebedürftig
ist.

### 108.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| JS-Funktionen ohne Aufrufer | 3 | 0 |
| Kotlin-Funktionen ohne Aufrufer und ohne Test | 3 | 0 |
| JS-Tests | 199 | 199 |
| Kotlin `ParserFieldCoverageTest` | 15 | 16 |

---


---

## 109. Fünf Meldungen, die niemand sendete — und eine, die jeder falsch las

### 109.1 Der Befund

`BridgeMessages.Kind` hatte 38 Werte. Fünf davon kamen im ganzen Quellbaum
**nur an drei Stellen** vor: im Enum, im eigenen `when`-Zweig und in der
Sprachdatei.

| Meldungsart | Übersetzung | Absender |
|---|---|---|
| `TOO_LARGE` | „Modell ist größer als das Limit von _n_ MB" | keiner |
| `DECODED_OK` | „_name_ entpackt und gespeichert …" | keiner |
| `DECODE_FAILED` | „Modell gespeichert, Entpacken war aber nicht möglich." | keiner |
| `NEEDS_DECODER` | „Zum Anzeigen wird ein Programm mit Decoder-Unterstützung benötigt." | keiner |
| `EMPTY_ANIMATION_CHANNELS` | „_n_ Animationen enthalten keine Kanäle" | keiner |

Das kompiliert, sieht vollständig aus und läuft nie. Ein `when` über alle
`Kind`s ist erschöpfend — es gibt keinen Zweig, der fehlt, also warnt auch
der Compiler nicht.

**Warum es keine Lücke ist, sondern Ballast:** Der Entpack-Lauf meldet sein
Ergebnis nicht über den Meldungskanal, sondern über den Wartenden in
`JsBridge.awaitDecodeResult` — ein `Boolean`, den die Oberfläche in
`unpackedOk` / `unpackFailed` / `unpackTimeout` übersetzt. Der Decoder-Hinweis
kommt über `compressedNeedsDecoderFmt(analysis.summary)`. Die fünf Arten waren
für einen Weg gedacht, der dann anders gebaut wurde.

Besonders `TOO_LARGE`: Es gibt im Repo drei verschiedene `TOO_LARGE`
(`BridgeMessages.Kind`, `DownloadException.Reason`, `SaveFailure.Cause`). Nur
das erste hatte keinen Absender — die anderen beiden sind in Betrieb. Wer
nach „TOO_LARGE wird doch benutzt" sucht, findet die falschen zwei.

### 109.2 Der Test, der sie am Leben hielt

```kotlin
assertTrue(
    BridgeMessages.text(BridgeMessages.Kind.TOO_LARGE, "50", StringsEn)
        .contains("50")
)
```

Dieser Test war der **einzige** Ort, an dem `Kind.TOO_LARGE` noch vorkam. Er
prüfte, dass ein Text richtig formatiert wird — für eine Meldung, die nie
angefordert wird. Ein Test, der nur die Ausgabe prüft und nie den Aufrufer,
kann toten Code zementieren.

### 109.3 Was entfernt wurde

- 5 Enum-Werte samt Doc-Kommentar (`BridgeMessages.kt`, 38 → 33)
- 5 `when`-Zweige
- 5 Eigenschaften × 3 Dateien (`Strings`, `StringsDe`, `StringsEn`)
- 1 Testfall, der nur `TOO_LARGE` formatierte

### 109.4 Der neue Test

```kotlin
val dateien = basis.walkTopDown()
    .filter { it.isFile && (it.extension == "kt" || it.extension == "js") }
    .filter { !it.path.contains("/ui/i18n/") }
    .toList()
val ohneAbsender = BridgeMessages.Kind.entries.filter { kind ->
    val muster = Regex("\\b" + Regex.escape(kind.name) + "\\b")
    inhalte.none { muster.containsMatchIn(it) }
}
```

Das ganze `i18n`-Verzeichnis wird ignoriert: Dort steht der Name **immer**
(Enum, Zweig, Übersetzung). Wer es mitzählt, findet nie einen Fehlenden —
genau der Fehler, der den ursprünglichen Zustand möglich gemacht hat.

Gemessen nach dem Entfernen: 33 Meldungsarten, 0 ohne Absender außerhalb
`i18n`. Gegenprobe mit einem erfundenen Namen ⇒ Test rot.

### 109.5 Der zweite Befund: der Einzelklick las eine andere Sprache

Beim Nachsehen, ob `TOO_LARGE` wirklich nirgends ankommt, fiel eine Stelle auf,
die **schon** eine Fehlermeldung anzeigt — nur nicht die richtige:

```kotlin
} catch (e: Exception) {
    snackbar.showSnackbar("Fehler: ${e.message}")
}
```

In `ModelRepository` standen fünf deutsche Sätze als Ausnahmetext, darunter

```kotlin
"Modell ist größer als das Limit von ${maxBytes / (1024 * 1024)} MB"
```

Damit hatte derselbe Fehlschlag zwei verschiedene Texte:

| Weg | Text (DE) | Text (EN) |
|---|---|---|
| Einzelklick | „Fehler: Modell ist größer als das Limit von 200 MB" | **derselbe deutsche Satz** |
| „Alle speichern" | „1 fehlgeschlagen: die Datei ist größer als das eingestellte Limit" | „1 failed: the file is larger than your size limit" |

Der Doppelklick hatte den Grund schon, der Einzelklick nicht — und in der
englischen Oberfläche war der Einzelklick deutsch.

**Der Fix** in zwei Teilen:

1. `ModelRepository` liefert nur noch sprachneutrale Angaben: `"HTTP 403"`,
   `"200 MB"`, `"text/html"`, `"glTF"`. Die Datenschicht kennt keine Sprache.
2. Der Einzelklick geht denselben Weg wie der Doppelklick:
   `SaveFailure.classify(e)` → `reasonText(t, cause)` →
   `t.saveFailedWithReasonFmt(reason, detail)`.

Der neue Text:

```
DE: Fehler: die Datei ist größer als das eingestellte Limit (200 MB)
EN: Error: the file is larger than your size limit (200 MB)
```

Die Größe kommt als `detail` dazu, wenn es eine gibt — und ohne `detail`
bleibt der Satz ohne leere Klammer.

### 109.6 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Meldungsarten in `BridgeMessages.Kind` | 38 | 33 |
| davon ohne Absender | 5 | 0 |
| Sprach-Eigenschaften ohne Nutzen | 5 × 3 | 0 |
| deutsche Sätze in `ModelRepository` | 5 | 0 |
| Kotlin-Tests | 740 | 743 |
| JS-Tests | 199 | 199 |

---


---

## 110. Die Auswahl, die niemand prüfte — und eine Zahl, die neun zu hoch war

### 110.1 Der Befund: 0 von 6 Methoden geprüft

`SelectionModel` ist reine Logik (kein Compose, kein Android), 107 Zeilen, sechs
Methoden — und **kein einziger Test**. Jede Regel steht als Kommentar daneben:

```kotlin
fun toggleAll(visible: Collection<Long>) {
    val target = visible.toSet()
    // Nichts sichtbar (z. B. leere Suche) → nichts tun. Ohne diese
    // Prüfung würde ein Tipp auf „Alle auswählen" bei leerer Liste die
    // bestehende Auswahl löschen.
    if (target.isEmpty()) return
    ids = if (ids.containsAll(target)) emptySet() else target
}
```

Der Kommentar beschreibt genau den Fehler, den die Zeile verhindert — geprüft
war er nicht. Drei dieser Regeln sind Einzeiler, und jede ist in anderen
Programmen schon falsch gewesen:

| Regel | was schiefgeht |
|---|---|
| `toggleAll` mit leerer Trefferliste | Auswahl verschwindet bei leerer Suche |
| `toggleAll` zweimal | Auswahl lässt sich nicht aufheben |
| `retain` nach dem Löschen | markierte IDs, die es nicht mehr gibt |
| `select` speichert die Sammlung | Aufrufer ändert sie später mit |

Die letzte ist die unauffälligste: `select` macht `newIds.toSet()`. Ohne dieses
`toSet()` würde die Auswahl die hereingegebene Liste mitziehen — Compose merkt
Änderungen nur an einer Neuzuweisung, also bliebe eine stille Mitänderung
unsichtbar.

### 110.2 Die Tests

14 Fälle in `SelectionModelTest`, je einer pro Regel und einer pro Grenze:

- ohne Auswahl ist der Modus aus
- einschalten / zweiter Tipp schaltet ab
- mehrere unabhängig umschalten
- `select` ersetzt
- **die Auswahl ist eine Kopie** (Aufrufer ändert die Quelle danach)
- alle auswählen, zweiter Tipp hebt auf
- **leere Trefferliste lässt die Auswahl stehen**
- alle auswählen wählt nur die sichtbaren
- `remove` genau einer ID / einer nicht gewählten
- `retain` wirft gelöschte raus / leert bei leerer Bibliothek
- `clear`, `contains`

Gegenprobe: die Zeile `if (target.isEmpty()) return` entfernt ⇒ der Test
„leere Trefferliste" wird rot (nachgerechnet: Auswahl `{4,5}` → `{}`).

Die Compose-Hülle `SelectionState` habe ich ebenfalls durchgerechnet — die
Regel `model.select(state.value)` vor jeder Aktion ist richtig: Sie übernimmt
auch Änderungen, die von außen am `MutableState` passiert sind.

### 110.3 Nebenbefund: die Testzahl im README war zu hoch

Beim Nachziehen der Zahl fiel auf, dass die bisherige Zählung nicht stimmt:

```
grep -o  "@Test"  app/src/test/java   →  750
echte Annotationen (Zeile beginnt mit @Test)  →  742
```

Die Differenz sind acht Vorkommen von `@Test` **in Kommentaren und
String-Literalen** — darunter der Selbsttest in `ReleaseCountTest`:

```kotlin
val lines = listOf("    @Test", "// @Test ist keine Annotation", " * @Test auch nicht")
```

`ReleaseCountTest` selbst zählt schon richtig (`trimStart().startsWith("@Test")`);
nur meine Messung in den Kapiteln 105–109 hatte den Anker `^` und damit die
Einrückung nicht erfasst und stattdessen eine zweite, überzählende Variante
benutzt. Die Zahl im README stand dadurch zeitweise auf 743 statt 742 — der
Wächter hätte es in der CI gemeldet, aber erst beim nächsten Lauf.

Ab jetzt gilt eine Zahl:

```kotlin
file.readLines().count { it.trimStart().startsWith("@Test") }
```

### 110.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Tests für `SelectionModel` | 0 | 14 |
| Kotlin-Tests (echte Annotationen) | 728 | 742 |
| JS-Tests | 199 | 199 |
| Zahl im README | 743 | 742 |

---


---

## 111. Indizes, die ins Nichts zeigen

### 111.1 Der Befund

`Geometry.isValid()` prüfte acht Bedingungen — alle betrafen **Längen**:

```kotlin
positions.isNotEmpty() &&
    positions.size % 3 == 0 &&
    vertexCount >= (if (lines != null && indices == null) 2 else 3) &&
    (normals == null || normals.size == positions.size) &&
    ...
```

Was die **Werte** der Indizes angeht: nichts. Ein Index, der auf keinen Vertex
zeigt, ging ungeprüft in die Datei.

Der Recorder schreibt Indizes als `UNSIGNED_INT`. Ein negativer Index wird
damit zu:

```
-1  →  4294967295
```

Im Betrachter ist das ein Lesevorgang außerhalb des Vertexpuffers: Dreiecke
durch den Ursprung, oder der Zeichenaufruf bricht ab — je nach Treiber.
glTF 2.0 verlangt, dass jeder Index kleiner ist als die Vertexanzahl; der
Khronos-Validator meldet den Verstoß als **`ACCESSOR_INDEX_OOB`**:

> Indices accessor element at index `%1` has value `%2` that is greater than
> the maximum vertex index available (`%3`).

Erreichbar ist der Fall ohne böswillige Seite: Der Recorder begrenzt die
Vertexzahl auf die Puffergröße (`neededVertices = Math.min(maxVertices, …)`),
die Indizes selbst kommen aber unverändert aus dem Elementpuffer. Zeichnet eine
Seite mit einem Index über den Puffer hinaus — ein Fehler in der Seite, kein
Angriff —, landet er im Export.

### 111.2 Warum nicht einfach ablehnen

Der erste Anlauf war eine Zeile in `isValid()`:

```kotlin
indices.all { it in 0 until vertexCount } && ...
```

Das ist richtig und falsch zugleich. Richtig, weil es die Regel durchsetzt.
Falsch, weil `build()` bei `isValid() == false` wirft — und `fromHookPayload`
fängt das ab und gibt `null` zurück. **Ein einziger kaputter Index in einem
Modell mit 50 000 Dreiecken hätte den ganzen Export verworfen.** Aus „ein
Dreieck ist kaputt" wäre „das Modell fehlt" geworden.

Stattdessen:

```kotlin
val kaputteDreiecke = invalidIndexTriangles(geometry)
val bereinigt = if (kaputteDreiecke > 0) {
    geometry.copy(indices = dropInvalidIndexTriangles(geometry))
} else geometry
```

Ein Dreieck mit einem ungültigen Index ist nicht halb darstellbar — es fällt
ganz weg, dreiecksweise. Die Zahl steht in `HookResult.invalidIndexTriangles`
und geht in dieselbe Meldung wie `droppedTriangles`: Für den Nutzer ist es
derselbe Verlust, zwei Meldungen hintereinander wären eine Wand aus Text.

### 111.3 Der Folgefehler: eine leere Datei, die formal ungültig war

Fällt **jedes** Dreieck weg, bleibt eine leere Indexliste. Der Builder legte
dafür trotzdem an:

```json
"bufferViews": [{ "byteOffset": 144, "byteLength": 0, "target": 34963 }],
"accessors":   [{ "bufferView": 3, "componentType": 5125, "count": 0, "type": "SCALAR" }]
```

Beide Werte haben laut Spec **Minimum 1** (`count`, `byteLength`); der Validator
meldet `ACCESSOR_COUNT_OUT_OF_RANGE`. Weil kein Primitiv den Accessor
referenzierte, zeigte kein Betrachter einen Fehler — die Datei war trotzdem
formal ungültig. Das ist die unangenehmste Sorte Fehler: unsichtbar, aber
vorhanden.

Behoben, indem View **und** Accessor nur entstehen, wenn es Indizes gibt. Das
Primitiv entstand schon vorher nur dann (der Kommentar dort nannte die Regel
bereits — der Accessor daneben hielt sich nicht daran).

### 111.4 Was geprüft und in Ordnung war

| Validator-Regel | Befund |
|---|---|
| `ACCESSOR_INDEX_OOB` | **Verstoß** — behoben |
| `ACCESSOR_COUNT_OUT_OF_RANGE` | **Verstoß** im Leerfall — behoben |
| `MESH_PRIMITIVE_ACCESSOR_UNALIGNED` | jeder Block ist ein Vielfaches von 4 |
| `ACCESSOR_OFFSET_ALIGNMENT` | alle Offsets 4-aligned, nachgerechnet |
| `MESH_PRIMITIVE_ACCESSOR_WITHOUT_BYTESTRIDE` | jede View hat genau einen Accessor |
| Mipmap-Hinweis (`minFilter` 9987) | **kein** Verstoß: die Spec verlangt `generateMipmap()` zur Laufzeit, nicht Mipmaps in der Datei |

Die letzte Zeile war ein Verdacht, den ich verworfen habe: `minFilter =
LINEAR_MIPMAP_LINEAR` bei einem einzelnen PNG sah nach einem Spec-Verstoß aus.
Die Spec sagt dazu:

> **Mipmapping Implementation Note**: When a sampler's minification filter uses
> mipmapping, any texture referencing the sampler needs to have mipmaps, e.g.,
> by calling GL's `generateMipmap()` function.

Das ist eine Pflicht des Laufzeitsystems, nicht des Exporteurs.

### 111.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Indexgrenzen geprüft | nein | ja, dreiecksweise |
| verworfenes Dreieck wird gemeldet | nein | ja (`invalidIndexTriangles`) |
| Accessor/View mit Größe 0 möglich | ja | nein |
| `GlbBuilderTest` | 38 | 45 |
| Kotlin-Tests | 742 | 749 |

---


---

## 112. Die Stichprobe entschied über mehr als sie konnte

### 112.1 Der Befund

`hasNormalShape` beantwortet eine Frage: Ist dieser Puffer eine Normale oder
eine Vertexfarbe? Sie liest dafür **64 Werte**:

```javascript
function hasNormalShape(layout, vertexCount) {
  var values = readAttribute(layout, 3, Math.min(vertexCount, 64));
  ...
  if (unitCount > total * 0.8) return true;
```

Für die **Entscheidung** ist die Stichprobe richtig: 64 Werte genügen, um
Einheitsvektoren von einer Farbe in `[0,1]` zu unterscheiden, und mehr zu lesen
kostete Zeit für eine Frage, die fast immer eindeutig ist.

Falsch war der zweite Schritt: Das Ergebnis der Stichprobe wurde auf das
**ganze** Array angewendet, ohne es anzusehen. Ein Puffer mit 1000 Vertices,
dessen erste 64 Werte Einheitsvektoren sind und dessen restliche Werte die
Länge 3 tragen, gilt damit als Normale — und die schiefen Vektoren gehen
unverändert in den Export.

Der Khronos-Validator meldet das als **`ACCESSOR_VECTOR3_NON_UNIT`**:

```
Vector3 at accessor indices 4830…4832 is not of unit length: 0.
```

Die Folge ist sichtbar: Die Beleuchtung rechnet mit `dot(N, L)`. Bei einem
Nullvektor ist das 0 — die Fläche wird schwarz oder flackert, je nach Winkel.

### 112.2 Normieren statt verwerfen

Die naheliegende Reaktion wäre, solche Normalen wegzulassen. Das wäre der
schlimmere Fehler: Ohne Normalen beleuchtet jeder Betrachter das ganze Modell
flach. Eine schiefe Normale beschreibt aber **dieselbe Richtung**, nur nicht
genau — sie ist reparierbar:

```javascript
function normalizeNormals(values) {
  // ... für jeden Vektor:
  var len = Math.sqrt(x * x + y * y + z * z);
  if (len === 0) { nullen++; continue; }     // keine Richtung: nicht reparierbar
  if (Math.abs(len - 1) > 0.01) {
    values[i] = x / len; values[i+1] = y / len; values[i+2] = z / len;
    schief++;
  }
}
```

Zwei Zähler, weil zwei verschiedene Dinge passieren:

| Fall | Behandlung | Meldung |
|---|---|---|
| Länge ≠ 1, aber > 0 | normiert | keine — behoben |
| Länge = 0 | bleibt | `WEBGL_ZERO_NORMALS` |

Der Nullvektor ist der einzige Normalenfehler, der sich nicht reparieren lässt.
Deshalb — und nur deshalb — gibt es dafür eine Meldung. Ein Hinweis auf
„973 Normalen waren nicht ganz genau" wäre Lärm.

**Kein zusätzlicher Lesevorgang:** Das Array lag bereits vollständig im
Speicher (`readAttribute(layout, 3, vertexCount)`), die Stichprobe betraf nur
die *Entscheidung*. Die Vollprüfung ist eine Schleife über bereits gelesene
Werte — bei 100 000 Vertices 300 000 Vergleiche, unter 2 ms.

### 112.3 An beiden Lesestellen

Der Recorder liest Normalen an zwei Stellen (Einzelpfad und Sammelpfad über
mehrere Einheiten). Beide hatten dasselbe Muster; beide sind umgestellt. Ein
Fix an nur einer Stelle hätte bei Mehr-Mesh-Szenen nichts geändert — genau der
Fehlertyp aus Kapitel 95, wo eine UV-Ebene an einer Stelle verworfen und an der
anderen wieder gefunden wurde.

### 112.4 Der Testaufbau ist hier die halbe Arbeit

Mein erster Testaufbau war grün-wertlos: Ich hatte drei Vertices mit Normale
`(0,0,2)` gebaut und erwartet, dass sie als Normale erkannt und normiert wird.
`hasNormalShape` sagt dazu **falsch** — drei Werte mit Länge 2 sind für die
Stichprobe weder Einheitsvektoren noch negativ, also eine Farbe. Das Layout
landete als `VEC3`-Farbe, `normals` war `undefined`, und der Test scheiterte an
„Normalen fehlen".

Der Befund liegt **hinter** der Stichprobe. Der Test muss ihn dort aufbauen:
70 Vertices, die ersten 64 sauber, danach Länge 3.

```
Stichprobe (64)  → Einheitsvektoren  → "das ist eine Normale"
Rest (6)         → Länge 3           → müssen normiert werden
```

Gegenprobe: `normalizeNormals` wirkungslos gemacht ⇒ der Test wird rot.

### 112.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| schiefe Normalen | unverändert übernommen | normiert |
| Nullvektoren als Normale | unsichtbar | eigene Meldung |
| Stellen mit dem Muster | 2 | 0 |
| JS-Tests | 199 | 202 |
| Kotlin-Tests | 749 | 753 |

---


---

## 113. Die Tangente blieb stehen, während alles andere sich drehte

### 113.1 Der Befund

`applyModelMatrix` nimmt drei Argumente: Positionen, Normalen, Matrix. Tangenten
waren nicht dabei — sie wurden später unverändert in den Sammelpuffer kopiert:

```javascript
positions.set(unit.positions, vertexBase * 3);
if (normals && unit.normals) normals.set(unit.normals, vertexBase * 3);
if (tangents && unit.tangents) tangents.set(unit.tangents, vertexBase * 4);
```

Gemessen an einer Drehung um 90° um die z-Achse:

| | vor der Drehung | nach der Drehung | exportiert |
|---|---|---|---|
| Position `(1,0,0)` | → | `(0,1,0)` | `(0,1,0)` ✓ |
| Normale `(0,0,1)` | → | `(0,0,1)` | `(0,0,1)` ✓ |
| Tangente `(1,0,0)` | → | `(0,1,0)` | **`(1,0,0)`** ✗ |

Die Tangente zeigt danach nicht mehr entlang der Flächen-U-Richtung. glTF rechnet
die Bitangente als

```
bitangent = cross(normal.xyz, tangent.xyz) * tangent.w
```

Mit einer falschen Tangente zeigt sie irgendwohin. Normal-Mapping beleuchtet
dann falsch — und am Modell „fehlt" nichts, es sieht nur falsch aus. Genau die
Sorte Fehler, die man nicht auf den Export zurückführt.

### 113.2 Zwei verschiedene Anteile in einem Attribut

Eine Tangente ist `VEC4`: `(x, y, z, w)`. Die vier Zahlen sind **nicht
dasselbe**:

| Anteil | Was er ist | Wie er sich unter einer Matrix verhält |
|---|---|---|
| `xyz` | eine Richtung auf der Fläche | wie eine Normale: inverse Transponierte, normiert |
| `w` | eine Handedness, ±1 | **gar nicht** — nur das Vorzeichen dreht sich bei Spiegelung |

`w` zu transformieren wäre der naheliegende Fehler: Eine Translationsmatrix
würde `w` verschieben, eine Skalierung es strecken. Die Information in `w` ist
aber nur das Vorzeichen; `bitangent = cross(n,t)·w` kippt die Bitangente.

Unter einer Spiegelung (Determinante < 0) kehrt `cross(n, t)` sein Vorzeichen
um — also muss `w` mitflippen, damit die Bitangente dieselbe bleibt:

```
vorher:      cross((0,0,1), (1,0,0)) = (0,1,0)     mit w=+1
gespiegelt:  cross((0,0,1), (-1,0,0)) = (0,-1,0)   mit w=-1  →  (0,1,0)
```

### 113.3 Der zweite Befund im selben Attribut

Beim Bauen der Funktion fiel auf: `w` wurde **nie** auf ±1 geprüft. Die Spec ist
dort ungewöhnlich deutlich:

> The W component of each TANGENT accessor element **MUST** be set to 1.0 or
> -1.0.

Durch kommt ein abweichender Wert trotzdem, aus zwei Richtungen:

1. `hasTangentShape` akzeptiert ein Layout, wenn **80 %** der `w`-Werte ±1 sind
   (`signCount > total * 0.8`). Der Rest darf alles sein.
2. Eine Seite kann interpolierte Tangenten liefern.

Ohne Korrektur steht dann `w = 0.3` in der Datei. Betrachter, die MikkTSpace
nachrechnen, verwerfen die Tangente in solchen Fällen ganz — dann fehlt
Normal-Mapping, und niemand weiß warum.

Die Reparatur ist eindeutig, weil das Vorzeichen die ganze Information ist:

```javascript
var sign = tangents[i * 4 + 3] < 0 ? -1 : 1;
out[i * 4 + 3] = mirrored ? -sign : sign;
```

### 113.4 Warum der Aufruf nicht im Matrix-Block steht

Der erste Anlauf setzte den Aufruf dorthin, wo die Matrix angewendet wird —
also hinter `if (unit.modelMatrix)`. Das reparierte Drehen und Spiegeln, aber
nicht die `w`-Korrektur: Ein Modell **ohne** Modellmatrix hätte weiterhin
`w = 0.3` bekommen.

Der Aufruf steht jetzt außerhalb, und die Funktion selbst entscheidet, ob sie
eine Matrix hat:

```javascript
if (unit.tangents) {
  unit.tangents = applyModelMatrixToTangents(
    unit.tangents, unit.modelMatrix, unit.vertexCount,
    !!(unit.modelMatrix) && det3(unit.modelMatrix) < 0
  );
}
```

### 113.5 Der Testaufbau, zum dritten Mal

Zwei Anläufe scheiterten am Aufbau, nicht am Code:

1. **`(1,0,0,1)` für alle drei Vertices** ⇒ „Tangente fehlt".
   `hasTangentShape` verlangt `negCount > total * 0.2` — eine Tangente ohne
   negative Anteile gilt als Farbe. Jetzt wechseln die Vorzeichen.

2. **`w = 0.3` bei 2 von 3 Vertices** ⇒ wieder „Tangente fehlt".
   Die Schwelle ist 80 %; zwei Drittel reichen nicht. Jetzt 12 Vertices, ein
   Abweichler (8 %).

3. **Vertex 9 bei `n = 10`** ⇒ `undefined`. Die Dreiecksschleife
   `for (i; i + 2 < n; i += 3)` erzeugt bei 10 Vertices nur drei Dreiecke
   (Indizes 0…8) — der letzte Vertex wird nie gezeichnet und kommt deshalb
   nicht im Payload an. Jetzt `n = 12` (vier volle Dreiecke).

Gegenprobe: Aufruf abgeschaltet ⇒ drei der vier neuen Tests rot, der vierte
(„ohne Modellmatrix bleibt sie") bleibt grün — das ist seine Aufgabe.

### 113.6 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Tangente unter Drehung | blieb stehen | gedreht |
| `w` unter Spiegelung | unverändert | Vorzeichen gekippt |
| `w` auf ±1 | ungeprüft | erzwungen |
| JS-Tests | 202 | 206 |

---


---

## 114. Farben, die heller als weiss waren

### 114.1 Der Befund

`Geometry.isValid()` prüft Längen, `clampColors` gab es nicht. Vertexfarben
gingen so in die Datei, wie der Puffer sie lieferte.

glTF 2.0 ist an dieser Stelle ungewöhnlich bestimmt:

> All components of each COLOR_0 accessor element **MUST** be clamped to
> [0.0, 1.0] range.

Der Validator meldet den Verstoß als **`ACCESSOR_NON_CLAMPED`**.

Zwei Wege führen dorthin, beide alltäglich:

| Quelle | Wert | Warum |
|---|---|---|
| Seite liefert Byte-Farben (0…255) in einem FLOAT-Puffer | `255` | Die Engine rechnet normalerweise selbst, eine Rohaufzeichnung nicht |
| HDR- oder nachbearbeitete Farben | `2.5` | Der Wert ist „sehr hell", nicht kaputt |

Im Betrachter beschneiden Engines unterschiedlich: manche auf `[0,1]`, manche
gar nicht, manche multiplizieren. Ein Modell mit 255er-Werten erscheint weiß —
ohne dass irgendwo steht, warum.

### 114.2 Begrenzen statt verwerfen

Die Alternative wäre, die Farb-Ebene wegzulassen. Das ist der schlechtere Tausch:
Das Modell würde grau statt farbig, und der Grund („ein Wert war zu groß")
verschwände mit der Ebene.

```kotlin
val neu = if (v < 0f) 0f else if (v > 1f) 1f else v
```

Ein Wert von `2.5` ist „sehr hell" — `1.0` erhält diese Absicht. Ein Wert von
`-0.5` ist „unsichtbar" — `0.0` erhält sie ebenfalls. Nur NaN bleibt außen vor;
das zählt bereits `nonFiniteValues`.

### 114.3 Gezählt wird in Komponenten, nicht Vertices

Ein Vertex hat vier Farbkanäle. Ein Modell mit 1000 Vertices und 255er-Werten
hat **4000** Korrekturen, nicht 1000. Die Meldung nennt die Komponenten, weil
das die Zahl ist, die den Aufwand beschreibt:

> 4000 Farbwerte lagen außerhalb von 0 bis 1 und wurden begrenzt. Die Farben
> stimmen jetzt, können aber kräftiger sein als im Original.

Der zweite Satz ist wichtig: Begrenzen ist **kein** verlustfreier Vorgang. Ein
Wert von 2.5 war doppelt so hell wie 1.0; nach der Begrenzung ist er es nicht
mehr. Das zu sagen ist ehrlicher, als „Farben korrigiert" zu melden.

### 114.4 Wo die Begrenzung sitzt

In `fromHookPayloadDetailed`, vor `build()` — und damit an derselben Stelle wie
die Index-Prüfung aus Kapitel 111. Nicht im Recorder: Der ist JavaScript und
müsste dieselbe Regel ein zweites Mal kennen. Nicht in `build()`: Der Builder
soll ablehnen, was unbrauchbar ist, nicht reparieren, was nur unsauber ist —
sonst verwischt die Grenze zwischen „kaputt" und „korrigiert".

Die Reihenfolge ist wichtig: `clampColors` ändert das Array **in place**, und
`geometry.copy(indices = …)` teilt danach dieselbe Referenz. Ein `copy` vor der
Begrenzung hätte eine Kopie ohne die Korrektur gebaut.

### 114.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Vertexfarben gegen `[0,1]` | ungeprüft | begrenzt |
| Zahl der Korrekturen sichtbar | nein | ja (Komponenten) |
| `GlbBuilderTest` | 45 | 49 |
| `BridgeMessages.Kind` | 34 | 35 |
| Kotlin-Tests | 753 | 757 |

---


---

## 115. Der Renderer stirbt

### 115.1 Der Befund

`ExtractorWebViewClient` überschreibt `onReceivedError`, `onReceivedHttpError`,
`doUpdateVisitedHistory` — aber nicht `onRenderProcessGone`.

Seit Android 8 (API 26) gilt: Ist der Renderer-Prozess einer WebView gestorben,
ist die Instanz **unbrauchbar**. Jeder weitere Aufruf — `loadUrl()`,
`evaluateJavascript()`, `getUrl()` — wirft eine `RuntimeException`. Der
Stacktrace zeigt dabei auf die Zeile, die den Aufruf ausgelöst hat, nicht auf
die Ursache. Der Fehler landet also maximal weit weg von seinem Entstehungsort.

Ohne den Callback entscheidet das System: Es beendet die App.

### 115.2 Warum das kein Randfall ist

WebView-Renderer laufen in einem **eigenen Prozess** mit eigener Speichergrenze —
bewusst, damit ein Absturz einer Seite nicht die App mitreißt. Eine three.js-
Szene mit Texturen und Geometrie ist einer der größten Posten im
Arbeitsspeicher eines Geräts. Genau bei den Modellen, für die diese App gebaut
ist, fällt der Renderer zuerst.

Der bisherige Kommentar in `MainActivity` beschreibt die Folge bereits für den
Prozess-Ende-Fall:

> Bei einem *Prozess-Ende durch das System* ist `isFinishing` aber ebenfalls
> false — und dann blieb eine WebView samt Renderer-Prozess aktiv.

Das war die Betrachtung von außen. Die Betrachtung von innen fehlte.

### 115.3 `return true` ist die eigentliche Aussage

```kotlin
override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
    (view.parent as? ViewGroup)?.removeView(view)
    try { view.destroy() } catch (_: Exception) { }
    onRendererGone?.invoke()
    bridge.pushError(BridgeMessages.Kind.RENDERER_GONE,
        if (detail.didCrash()) "crash" else "memory")
    return true
}
```

`return true` heißt „ich habe das behandelt". `false` heißt „das System soll
die App beenden". Die Rückgabe ist damit die wichtigste Zeile der Methode.

Die drei Schritte davor sind Aufräumen, und die Reihenfolge zählt:

1. **aus der Ansicht entfernen** — sonst hängt eine tote View im Baum
2. **zerstören** — sonst bleibt der Zombie samt Prozess-Handle stehen
3. **Sitzung informieren** — *vor* der Meldung, damit kein Beobachter der
   Meldung mehr die tote WebView anfasst

### 115.4 Vergessen ist Pflicht, nicht Höflichkeit

`BrowserSession.obtain()` beginnt mit:

```kotlin
webView?.let { return it }
```

Solange die Sitzung ihre tote WebView behält, liefert sie **für immer** dieselbe
Instanz. Jeder weitere Ladeversuch würde abstürzen. Deshalb:

```kotlin
fun onRendererGone() {
    webView = null
    client = null
    bridge = null
    bridgeAttached = false
}
```

`lastUrl` bleibt bewusst stehen: Nach einem Renderer-Absturz soll „erneut laden"
dieselbe Seite treffen, nicht die Startseite.

Und die Composition: `remember(session) { session.obtain(…) }` hält die alte
Instanz ebenfalls fest. Die Composition braucht deshalb einen eigenen Schlüssel —
eine Epoche, die hochzählt, wenn die Sitzung vergisst. Ohne sie liefert das
nächste Recomposition wieder die tote Instanz, und der Absturz wandert in die
Composition.

### 115.5 Zwei Ursachen, zwei Ratschläge

`RenderProcessGoneDetail.didCrash()` unterscheidet:

| Ursache | Meldung |
|---|---|
| Absturz | „Die Seite wurde vom System beendet … bitte erneut laden." |
| Speichermangel | „Der Speicher war voll … Schließe andere Apps und lade erneut." |

Der Unterschied ist der einzige Punkt, an dem der Nutzer etwas tun kann. Beide
Fälle gleich zu melden hieße, den einzigen hilfreichen Rat zu verschweigen.

### 115.6 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `onRenderProcessGone` | fehlt | überschrieben, `return true` |
| tote WebView wird vergessen | nein | ja (Sitzung + Epoche) |
| Absturz und Speichermangel getrennt | – | ja |
| `BridgeMessages.Kind` | 35 | 36 |
| Tests | 757 | 766 |

---


---

## 116. „net::ERR_NAME_NOT_RESOLVED"

### 116.1 Der Befund

`onReceivedError` reichte `WebResourceError.getDescription()` unverändert an
die Oberfläche weiter. Die Android-Doku beschreibt diese Beschreibung als
systemseitig lokalisiert:

> Descriptions are localized, and thus can be used for communicating the
> problem to the user.

Genau darin liegt der Fehler — und er ist schärfer als er klingt. Diese App hat
eine **eigene Sprachwahl** (`LanguageStore`, `StringsDe`/`StringsEn`), die von
der Systemsprache unabhängig ist. Wer die App auf Englisch stellt und ein
Telefon mit deutscher Systemsprache benutzt, bekommt an dieser einen Stelle
weiterhin Deutsch; wer beides auf Englisch hat, bekommt Englisch im Ton der
WebView:

| was ankam | was der Nutzer sah |
|---|---|
| `net::ERR_NAME_NOT_RESOLVED` | „Seite konnte nicht geladen werden: net::ERR_NAME_NOT_RESOLVED" |
| `net::ERR_INTERNET_DISCONNECTED` | dito |
| `net::ERR_CONNECTION_REFUSED` | dito |

Drei Zeilen, und keine sagt, was zu tun ist.

### 116.2 Fälle statt Sätze

```kotlin
enum class LoadFailure {
    OFFLINE, HOST_NOT_FOUND, CONNECTION, TIMEOUT, BAD_URL,
    UNSUPPORTED_SCHEME, REDIRECT_LOOP, AUTHENTICATION,
    TOO_MANY_REQUESTS, UNKNOWN
}
```

Die Zuordnung nutzt die `WebViewClient.ERROR_*`-Konstanten **beim Namen**:

```kotlin
fun fromErrorCode(errorCode: Int): LoadFailure = when (errorCode) {
    WebViewClient.ERROR_HOST_LOOKUP -> HOST_NOT_FOUND
    WebViewClient.ERROR_CONNECT,
    WebViewClient.ERROR_IO -> CONNECTION
    …
}
```

Das ist die einzige Stelle, an der ein Fehler entstehen kann, und sie ist
zugleich die am leichtesten prüfbare: Ein vertauschter Name fällt beim
Kompilieren auf.

### 116.3 Warum der Fehlercode allein nicht reicht

Im Flugmodus meldet die WebView **denselben** Fehler wie bei einem Tippfehler in
der Adresse. Ob „prüfe deine Verbindung" oder „prüfe die Schreibweise" der
richtige Rat ist, hängt an einer Information, die nur außerhalb des Callbacks
liegt:

```kotlin
fun refine(failure: LoadFailure, hasNetwork: Boolean): LoadFailure =
    if (!hasNetwork && (failure == HOST_NOT_FOUND || failure == CONNECTION)) OFFLINE
    else failure
```

`hasNetwork` kommt aus dem `ConnectivityManager` (die Berechtigung
`ACCESS_NETWORK_STATE` steht längst im Manifest). Fehler bei der Abfrage werden
als „Netz vorhanden" gewertet — lieber ein Rat zu viel als fälschlich „kein
Internet" behaupten, während der Nutzer online ist.

### 116.4 Der Fachjargon verschwindet — aber nicht überall

Bei einem bekannten Fall wäre das rohe Detail nur Rauschen; es wird deshalb
nicht angehängt. Bei `UNKNOWN` ist es umgekehrt: Dann ist das Detail die
**einzige** Information, die existiert. Sie zu unterdrücken wäre schlimmer als
Jargon.

Deshalb die Kennung `UNKNOWN|…` — und der einzige Weg, auf dem noch ein roher
WebView-Text beim Nutzer ankommt, ist ein Fehler, für den die App keinen Fall
kennt.

### 116.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Sprache des Ladefehlers | Systemsprache (oft falsch) | App-Sprache |
| Rat beim Fehler | keiner | je Fall einer |
| Flugmodus vs. Tippfehler | gleich | unterschieden |
| roher WebView-Text | immer | nur bei `UNKNOWN` |
| `BridgeMessages.Kind` | 36 | 37 |
| Tests | 766 | 774 |

---


---

## 117. Exporte, die still verschwanden

### 117.1 Der Befund

`BrowserSession.destroy()` ruft `bridge.abortAllExports()`, und die rief
`exportStore.abortAll()`:

```kotlin
fun abortAll() {
    jobs.keys.toList().forEach { abort(it) }
}
```

Die laufenden Dateien verschwinden, und **niemand sagt etwas**. Der Nutzer hat
im Browser-Tab „Exportieren" getippt, ist zur Bibliothek gewechselt, hat dort
nichts gefunden und ist zurückgekommen — die Seite ist neu geladen, der Export
weg.

Der Zustand ist von einem Absturz nicht zu unterscheiden. Genau das ist der
Fehler: Ein stiller Abbruch sieht aus wie ein Fehler, für den niemand etwas
kann.

### 117.2 Die Zahl ist die Begründung

```kotlin
fun abortAllForLeave(): Int {
    val offen = jobs.keys.toList()
    offen.forEach { abort(it) }
    abandonedCount += offen.size
    return offen.size
}
```

Ohne die Zahl wäre „abgebrochen" nicht von „nie gestartet" zu unterscheiden —
und eine Meldung bei jedem Tab-Wechsel wäre Rauschen. Die Meldungsliste hält
nur die letzten fünf; eine Meldung ohne Anlass verdrängt eine, die zählt.

> Der laufende Export wurde abgebrochen, als du den Browser verlassen hast.
> Bleib auf der Seite, bis das Modell in der Bibliothek steht.

Der zweite Satz ist der eigentliche Zweck. Der Abbruch lässt sich **vermeiden** —
aber nur, wenn man weiß, dass er passiert.

### 117.3 Ein zweiter Befund: die falsche Grenze

`appendSceneExportChunk` prüfte `isFailed(jobId)` und meldete dann:

```kotlin
pushError(Kind.EXPORT_TOO_LARGE, value = "${JOB_EXPORT_LIMIT_BYTES / (1024 * 1024)}")
```

Also immer **512 MB** — die Grenze *je Export*. Es gibt aber zwei Grenzen:

| Grenze | Wert | wann sie greift |
|---|---|---|
| je Export | 512 MB | ein Modell ist zu groß |
| über alle Exporte | 1 GB | vier Modelle à 300 MB zusammen |

Wurde die Gesamtgrenze erreicht, nannte die Meldung trotzdem 512 MB. Der Nutzer
hätte 512 MB freigeräumt, ohne dass sich etwas ändert. Die Unterscheidung
gehört in den Store, weil nur er beide Zahlen kennt:

```kotlin
enum class Failure { TOO_LARGE, TOTAL_TOO_LARGE, WRITE_ERROR, TOO_MANY }
```

### 117.4 Was hier *nicht* der Befund war

Der erste Anlauf behauptete mehr: `append` schreibe bis zur Grenze und markiere
erst danach, ein zu großer Chunk lande also in der Datei. Das ist **falsch** —
die Prüfung stand schon vorher vor dem Schreiben, und ein Test, der das belegen
sollte, war mit und ohne Änderung grün.

Ein Test ohne Rot-Potential ist wertlos. Er steht jetzt als
Regressionsschutz da, ausdrücklich als solcher benannt — und die Änderung ist
auf das zusammengeschrumpft, was sie wirklich leistet: den **Grund** bewahren.

### 117.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Abbruch beim Tab-Wechsel | still | gemeldet, mit Zahl |
| Grenze in der Meldung | immer 512 MB | die tatsächliche |
| `SceneExportStore.Failure` | 3 Fälle | 4 |
| `BridgeMessages.Kind` | 37 | 38 |
| Tests | 774 | 779 |

---


---

## 118. `<HEAD>` — Hooks, die nicht ankamen

### 118.1 Der Befund

`injectHooks` suchte das Einfügeziel und ersetzte es an zwei Stellen mit
**verschiedenen Regeln**:

```kotlin
html.contains("<head>", ignoreCase = true)          // findet <HEAD>
html.replaceFirst("<head>", "<head>\n$scriptTag")   // findet <HEAD> NICHT
```

`String.replaceFirst` ist literal und beachtet Groß-/Kleinschreibung. Bei einer
Seite mit `<HEAD>` oder `<HTML>` fand die Prüfung also einen Treffer, das
Ersetzen aber keinen — und die Methode gab die Seite **unverändert** zurück.

### 118.2 Der stille Teil ist der schlimme

Das fehlende Einfügen wäre reparabel. Was es zum Fehler macht, steht drei Zeilen
tiefer:

```kotlin
val injected = injectHooks(...)
hooksInjectedForCurrentPage = true   // egal, was passiert ist
```

Die Seite ging ohne Hooks an die WebView, und die App merkte sich „Hooks sind
drin". Der späte Fallback in `onPageFinished` — der genau für solche Fälle
existiert — unterblieb damit.

### 118.3 Warum der Fallback hier ohnehin nicht hilft

Der WebGL-Recorder lässt sich nur **einmal** installieren:

```javascript
if (window.__THREED_GL_RECORDER_INSTALLED__) return;
```

Ersatzlos, und das ist richtig so — ein zweiter Satz Hooks würde jede
Aufzeichnung doppelt führen. Ein Recorder, der erst nach den Skripten der Seite
startet, sieht aber keine Zeichenaufrufe mehr: Die Szene ist längst aufgebaut
und wird nur noch neu gezeichnet, und `bufferData` ist längst durch.

Für Strategie E ist die Injektion damit nicht „besser", sondern der **einzige**
Weg. Ein stiller Fehlschlag kostet genau die Modelle, für die der Recorder
gebaut wurde.

### 118.4 Was beim Reparieren auffiel

Der `<html`-Zweig hatte denselben Fehler in einer zweiten Form:

```
vorher:  <html lang="de">   →   <html> lang="de"
```

Das Attribut steht danach als Text im Dokument, die Spracheinstellung der Seite
ist weg. Beim Selbstbau dieser Änderung wäre mir dasselbe passiert — der erste
Entwurf ersetzte `<html` durch `<html>`. Eingefügt wird deshalb **nach dem
Tag-Namen**, nicht anstelle des Wortes; die Attribute bleiben, wo sie sind.

Damit wird auch `<head >` (Leerzeichen vor der Klammer) erkannt — gültiges
HTML, das ein Suchwort `<head>` nie gefunden hätte.

### 118.5 Die Entscheidung ist jetzt prüfbar

Die Zeichenkettenarbeit liegt in `HookPlacement`, einer Datei ohne
Android-Bezug. Der Aufrufer steckt in einem WebView-Callback und ist ohne Gerät
nicht ausführbar — der Fehler war es aber, weil er reine Zeichenkettenarbeit
war. Genau dort saß er jahrelang unentdeckt.

`HookPlacement.Result` trägt außerdem `placedEarly`. Der Aufrufer fragt jetzt,
statt es anzunehmen: Ein stiller `true`-Wert war die Ursache.

### 118.6 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `<HEAD>` / `<HTML>` | keine Hooks | Hooks gesetzt |
| `<head >` | keine Hooks | erkannt |
| Attribute am `<html>`-Tag | zerstört | erhalten |
| „Hooks sind drin" | angenommen | zurückgemeldet |
| Tests | 779 | 787 |

---


---

## 119. Zwei Exporte zur selben Zeit

### 119.1 Der Befund

Der Knopf „Extrahieren" zeigt während eines Exports einen Fortschrittskreis —
aber er bleibt **klickbar**. `enabled` ist nicht gesetzt.

Ein zweiter Klick startet eine zweite Stufenkette, parallel zur ersten. Und das
ist nicht nur doppelte Arbeit:

Der WebGL-Recorder räumt seine Aufzeichnung nach dem ersten Export auf:

```javascript
bridge.onGeometryPayload(JSON.stringify(payload));
resetRecording();          // die Puffer gehören zum gerade exportierten Modell
return 'payload-sent';
```

Die zweite Kette findet danach `no-buffers` vor. Die Stufenkette läuft weiter
und meldet am Ende:

> Keine exportierbare Szene gefunden

— **während das Modell gerade erfolgreich gespeichert wurde.** Der Nutzer sieht
eine Erfolgsmeldung und eine Fehlermeldung zur selben Sache.

Die drei Engine-Exporter haben dasselbe Problem in anderer Form: Sie exportieren
asynchron (`exporting`), ein zweiter Aufruf startet einen zweiten Export
derselben Szene. Bei Three.js ist das ein zweites `GLTFExporter.parse` — teuer,
und das Ergebnis ist eine Dublette in der Bibliothek.

### 119.2 Die Sperre gehört nicht an den Knopf

Ein `enabled = false` am Knopf verhindert den zweiten **Klick**. Es verhindert
nicht den zweiten **Aufruf** — über eine Wiederholung nach Zeitüberschreitung,
einen künftigen Dienst oder eine programmatische Stelle. Die Sperre sitzt
deshalb dort, wo der Export tatsächlich startet:

```kotlin
if (exportGate.begin() == ExportGate.Outcome.ALREADY_RUNNING) {
    onFinished?.invoke()
    return
}
```

Der abgelehnte Aufruf ruft `onFinished` trotzdem — der laufende Export meldet
sich selbst, ein zweiter Fortschrittsbalken würde nur verwirren.

### 119.3 Der Preis einer Sperre

Eine Sperre, die stehen bleibt, macht den Knopf **für immer** wirkungslos. Das
wäre der schlimmere Fehler als der, den sie behebt. Deshalb fällt sie an drei
Stellen:

1. im Rückruf von `runStage` — in jedem Fall, auch bei Abbruch
2. wenn gar keine Stufe aktiv ist (`stages.isEmpty()`)
3. bei `onPageStarted` — ein Export auf der alten Seite kann nie mehr fertig
   werden, seine Stufenkette hängt an einem Dokument, das gerade ersetzt wird

Punkt 3 ist der wichtigste und der am leichtesten zu vergessende: Ohne ihn
reagiert der Knopf auf der **neuen** Seite nicht mehr, und niemand bringt das
mit einem abgebrochenen Export in Verbindung.

### 119.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| zweiter Export während eines laufenden | startete | abgelehnt |
| falsche Meldung danach | ja | nicht mehr möglich |
| Sperre bei Seitenwechsel | – | fällt |
| Tests | 789 | 795 |

---


---

## 120. Datei-Uploads, die nie stattfanden

### 120.1 Der Befund

Viele 3D-Dienste lassen Modelle **hochladen** — Sketchfab, Spline, jeder
glTF-Viewer im „Open file"-Modus. Alle tun das über ein `<input type="file">`
oder eine JavaScript-API, und alle landen bei
`WebChromeClient.onShowFileChooser`.

Diese App überschreibt den Callback nicht. Die Doku ist dazu eindeutig:

> The default behavior is that WebView will **cancel all file requests**.

Der Nutzer tippt auf „Modell hochladen", und es passiert **nichts**. Kein
Dialog, keine Meldung, kein Fehler im Log. Aus Sicht der App ist alles in
Ordnung — das ist der unangenehmste Fehlertyp.

Für diese App wiegt das schwer: Sie lebt davon, dass der Nutzer auf fremden
Seiten unterwegs ist. Eine Seite, die ihn ohne Rückmeldung aussperrt, sieht wie
ein Fehler der App aus. Und gerade die Seiten mit 3D-Editor sind die Seiten mit
Upload-Knopf.

### 120.2 Was hier **nicht** passiert

Die Datei wird nicht selbst gelesen. Ein Auswahldialog wird geöffnet, der
Nutzer wählt, die URIs gehen zurück an die Seite. Der Intent kommt von
`FileChooserParams.createIntent()` — samt der Rechte-Weitergabe, die ein
selbstgebauter `ACTION_GET_CONTENT` nicht automatisch mitbringt.

Der Dialog wird auch nicht selbst gebaut: `parseResult()` kennt die
Eigenheiten der URIs, die die WebView erwartet.

### 120.3 Verzeichnisse werden abgesagt — und zwar sichtbar

`FileChooserParams` kennt einen Modus für ganze Verzeichnisse. Android kann das
liefern (`ACTION_OPEN_DOCUMENT_TREE`), aber `parseResult()` erwartet Datei-URIs.
Ein Verzeichnis als Datei zurückzugeben wäre ein Fehler, der erst **auf der
Seite** auffällt.

Also: absagen. Aber nicht still — genau der stille Abbruch ist ja der Befund
dieses Kapitels.

### 120.4 Der Rückruf muss immer kommen

```kotlin
val uris = FileChooserParams.parseResult(result.resultCode, result.data)
callback.onReceiveValue(uris)   // auch null
```

Bricht der Nutzer den Dialog ab, liefert `parseResult` `null` — und `null`
**muss** zurückgegeben werden. Wird der Rückruf vergessen, wartet die Seite für
immer, und jeder weitere Upload bleibt hängen.

Dieselbe Regel gilt für einen zweiten Upload, während der erste Dialog noch
offen ist: Der alte Rückruf wird zuerst mit `null` beantwortet.

### 120.5 Ein Detail in der Oberfläche

Der `WebChromeClient` liegt in `remember { }` und wird nur **einmal** gebaut.
Ein lokal gehaltener Launcher aus der ersten Komposition wäre danach veraltet.
Die Referenz läuft deshalb über einen Zustand.

### 120.6 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Datei-Upload der Seite | wird verworfen | Dialog öffnet |
| mehrere Dateien | – | Mehrfach-Dialog |
| Verzeichniswunsch | – | abgesagt + Rückruf |
| Abbruch durch den Nutzer | – | Rückruf mit `null` |
| Tests | 795 | 800 |

---

## 121. Das Limit, das niemand zu sehen bekam

### 121.1 Der Befund

In den Einstellungen steht „Maximale Modellgröße". Wer dort 200 MB einträgt
und ein 300-MB-Modell speichert, bekommt **„Fehler: die Ursache ist unklar"**.

Der Grund liegt in `ModelRepository.download`: Die vorab genannte
`contentLength` wird geprüft — nennt der Server keine Länge, ist der Wert `-1`,
und die Prüfung greift nicht. Das echte Limit sitzt im Dateischreiber, mitten
in der Kopierschleife. Dort stand:

```kotlin
throw IllegalStateException(
    "Modell ist größer als das Limit von ${maxBytes / (1024 * 1024)} MB"
)
```

Der Text ist gut. Er kommt nur nie an: `SaveFailure.classify` ordnet eine
`IllegalStateException` als `UNKNOWN` ein — der Originaltext wird verworfen,
und der Nutzer liest „die Ursache ist unklar".

Die App wusste also genau, was los war. Sie sagte es nur nicht.

Und das ist kein Randfall: `contentLength` fehlt bei signierten URLs, bei
CDNs mit chunked transfer und bei jedem Server, der die Länge nicht kennt.
Genau die Seiten, für die diese App gebaut ist, liefern so aus.

### 121.2 Zwei Gründe, die es schon gab, aber niemand erzeugte

`DownloadException.Reason` hat `NETWORK` — mit Text in beiden Sprachen
(„die Verbindung ist abgebrochen oder hat zu lange gedauert") und einem
eigenen Zweig in `SaveFailure`. Nur: **erzeugt wurde er nie**. `download`
reichte eine `IOException` roh nach oben, und die wurde zu `UNKNOWN`.

Dasselbe Muster wie beim Größenlimit: Die Meldung war fertig, der Weg dorthin
fehlte.

### 121.3 Die Änderung

Die Grenzprüfung zieht aus dem Dateischreiber in eine eigene, Android-freie
Stelle (`StreamCopy`) und wirft `SizeLimitExceeded` mit dem Limit als Feld.
Das Repository übersetzt sie in `TOO_LARGE` und gibt an der Meldung an, dass
es das Limit war, das gegriffen hat.

`download` fängt `IOException` und meldet `NETWORK`.

Zwei Details, die leicht falsch werden:

* Die Grenze ist `total > maxBytes`, nicht `>=`. Mit `>=` wäre eine Datei,
  die **exakt** dem Limit entspricht, abgelehnt worden — das ist der
  Grenzfall, den der Test festhält.
* `maxBytes <= 0` heißt unbegrenzt. Ein versehentlich negativer Wert darf
  nicht jede Übertragung sofort abbrechen, sonst lässt sich gar nichts mehr
  speichern.

### 121.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Limit greift beim Streamen | Abbruch, Grund verworfen | `TOO_LARGE` mit MB-Angabe |
| Verbindungsabbruch | „Ursache unklar" | „Verbindung abgebrochen" |
| Datei exakt am Limit | abgelehnt | gespeichert |
| Tests | 800 | 807 |

---

## 122. „Modell wird geladen …" — für immer

### 122.1 Der Befund

Der Detailbildschirm hatte für seinen Ladezustand genau eine Variable:

```kotlin
var model by remember { mutableStateOf<ExtractedModelEntity?>(null) }
```

In dieser einen `null` steckten **zwei** verschiedene Sachverhalte:

* es wird noch geladen, und
* der Eintrag existiert nicht (mehr).

Der Bildschirm zeigte in beiden Fällen „Modell wird geladen …".

Solange die Abfrage läuft, ist das richtig. Kommt sie zurück und findet
nichts, bleibt es stehen — **für immer**. Ein Ladezustand ohne Ende ist keine
Anzeige, sondern ein Versprechen, das nie eingelöst wird, und für den Nutzer
nicht von einem Hänger zu unterscheiden.

### 122.2 Wie man dorthin kommt

Ohne Trick. Die Bibliothek lädt ihre Liste beobachtend nach, der
Detailbildschirm liest einmal per `getModel`. Wird der Eintrag gelöscht,
während der Detailbildschirm noch offen ist — ein zweiter Weg zur selben
Bibliothek, ein Aufräumlauf (`pruneMissingFiles`), oder schlicht ein Eintrag,
den es beim Öffnen schon nicht mehr gab —, landet man auf einer Seite, die
dauerhaft lädt.

`pruneMissingFiles` entfernt Einträge, deren Datei verschwunden ist. Es gibt
also einen regulären Weg, auf dem ein Detailbildschirm genau diesen Zustand
erreicht.

### 122.3 Die Änderung

Der Zustand ist jetzt dreiwertig (`DetailState`): `Loading`, `Missing`,
`Loaded`. `DetailState.of(...)` ordnet das Ergebnis einer **abgeschlossenen**
Abfrage ein — `null` heißt dort `Missing`, nicht `Loading`.

Der Bildschirm führt zusätzlich `lookupDone` und zeigt im fehlenden Fall eine
Auskunft mit dem Weg zurück statt einer Meldung ohne Handlung.

Wichtig ist die Trennung an der richtigen Stelle: Nicht `model == null` ist
die Bedingung, sondern „die Abfrage ist fertig **und** es gibt kein Modell".
Andersherum gebaut, würde der Bildschirm beim ersten Zusammensetzen für einen
Moment „gibt es nicht" behaupten, bevor überhaupt gefragt wurde.

### 122.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Eintrag gelöscht, Screen offen | „wird geladen" ohne Ende | „gibt es nicht mehr" + Zurück |
| Abfrage läuft | „wird geladen" | „wird geladen" |
| Eintrag da | Modell | Modell |
| Texte | 1 (Ladezustand) | 3, in beiden Sprachen |
| Tests | 807 | 812 |

---


---

## 123. Eine Drehung, die die Seite stumm macht

### 123.1 Der Befund

`BrowserSession` liegt im `AppContainer`, also in der `Application` — sie
überlebt die Activity. Das ist Absicht: Ein Tab-Wechsel darf die WebView samt
Anmeldung und erkannter Modelle nicht verwerfen.

Genau deshalb muss die Sitzung aber **alles** zurücksetzen, was zur WebView
gehört, sobald die WebView verschwindet. Für einen abgestürzten
Renderer-Prozess stand das da (`onRendererGone`). Für ein zerstörtes Fenster
fehlte es:

```kotlin
fun destroy() {
    …
    webView = null
    client = null
    bridge = null
    // bridgeAttached bleibt true
}
```

### 123.2 Was daraus folgt

1. Die Activity wird gedreht. `BrowserSession` und ihr `bridgeAttached = true`
   überleben — sie liegen in der `Application`.
2. `onDestroy()` der alten Activity ruft `releaseForProcessEnd()`, das ist
   `destroy()`. WebView weg, Merkmal bleibt stehen.
3. `obtain()` baut eine frische WebView.
4. `attachBridgeOnce { … }` sieht `true` und tut **nichts**.

Ergebnis: eine Seite, auf der `window.ThreeDBridge` nicht existiert. Kein
erkennbares Modell, kein Melden, keine Speichern-Schaltfläche — bis die App
beendet wird. Kein Absturz, keine Meldung, nichts im Log. Die Seite mit dem
Haken für die Brücke ist einfach stumm.

### 123.3 Warum es nur eine Drehung braucht

`AndroidManifest` setzt für `MainActivity` **kein** `configChanges`. Damit
zerlegt Android die Activity bei jeder Drehung und baut sie neu — der Fall
tritt also nicht irgendwann ein, sondern bei der ersten Drehung im Browser.

### 123.4 Warum das Merken trotzdem richtig ist

`addJavascriptInterface` **zweimal** auf derselben Ansicht ist der umgekehrte
Fehler: jede Meldung käme doppelt an, jede gespeicherte Datei wäre zweimal
gemeldet. Das Merken ist also nötig — es muss nur an *jeder* Stelle
zurückgesetzt werden, an der die WebView verschwindet.

Deshalb liegt die Buchführung jetzt in `BridgeGate` mit genau zwei
Übergängen: `attach` und `forget`. Zwei Aufrufstellen im Code, eine Regel —
statt eines `var`, das an einer Stelle vergessen wird.

### 123.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Drehung im Browser | Seite stumm, keine Modelle | Brücke neu angehängt |
| Renderer-Absturz | Brücke neu angehängt | unverändert |
| zweiter Aufbau derselben Ansicht | nicht doppelt | nicht doppelt |
| Fehler beim Anhängen | galt als angehängt | wird erneut versucht |
| Tests | 812 | 818 |

---


---

## 124. Ein Hinweis, der immer kommt

### 124.1 Der Befund

`BusyStatus` ist die Anzeige für lange Vorgänge. Sie kennt drei Arten:
Speichern, Entpacken, Szene-Export. Eine Schwelle sagt, ab wann ein Vorgang
als langsam gilt:

```kotlin
const val DEFAULT_SLOW_AFTER_MS = 20_000L
```

Und der Bildschirm setzte für **jeden** Vorgang genau diese eine Schwelle:

```kotlin
busy = BusyStatus.State(kind = Kind.UNPACKING, label = t.saveDetectedModel)
```

Das Entpacken hat ein Zeitlimit von 180 Sekunden (`DECODE_TIMEOUT_MS`) — es
gilt als normal, wenn es eine Minute braucht. Nach 20 Sekunden stand dort
trotzdem „dauert länger als üblich". Das sind **11 % des Budgets**.

Ein Hinweis, der immer kommt, informiert nicht. Er macht den Nutzer unruhig
und entwertet sich selbst: Wenn dieselbe Zeile auch beim nächsten Mal
erscheint, bedeutet sie nichts mehr.

### 124.2 Die zweite Zusage, die niemand einlöste

Dieselbe Datei hatte eine ausgearbeitete Antwort auf die Frage, ob ein
Vorgang abbrechbar ist:

```kotlin
fun canCancel(kind: Kind): Boolean = when (kind) {
    Kind.UNPACKING -> true
    Kind.SCENE_EXPORT -> true
    Kind.SAVING -> false
}
```

Getestet, dokumentiert, mit Begründung. Und **von niemandem gefragt**:
`BusyBanner` hat keinen Knopf, der Bildschirm keine Aktion. Die Funktion war
tot.

Eine Zusage ohne Weg ist schlimmer als keine. Wer im Code liest „das kann man
abbrechen", sucht den Knopf, findet ihn nicht und hält die Anzeige für kaputt.

### 124.3 Warum hier kein Knopf entsteht

Ein echter Abbruch greift tiefer, als es aussieht: Der Entpack-Auftrag läuft
im WebView, der Wartende hängt an `awaitDecodeResult`, und ein abgebrochener
Auftrag muss dem JS sagen, dass niemand mehr zuhört — sonst schreibt es in
einen Wartenden, den es nicht mehr gibt. Dazu kommt die Frage, was mit der
halb entpackten Datei passiert.

Das ist ein eigenes Kapitel, kein Zusatz. Bis dahin gilt die ehrliche
Antwort: `false` für alle Arten, an einer Stelle, mit dem Hinweis, wohin die
Unterscheidung gehört, sobald es einen Weg gibt.

### 124.4 Die Änderung

Die Schwelle hängt jetzt an der Art (`slowAfterMs(kind)`): 20 s Speichern,
90 s Entpacken, 60 s Szene-Export. Die Zahlen sind nicht geraten — sie
beziehen sich auf die Zeitlimits, die im Code stehen: 90 s ist die Hälfte von
180 s, und ein Test hält fest, dass die Schwelle **unter** dem Zeitlimit
liegt (sonst käme der Hinweis erst, wenn der Vorgang längst abgebrochen
wurde).

`canCancel` antwortet einheitlich `false`, mit der Begründung im Code statt
einer Behauptung ohne Aufrufstelle.

### 124.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| „dauert länger" beim Entpacken | nach 20 s (11 % Budget) | nach 90 s (50 %) |
| „dauert länger" beim Speichern | nach 20 s | nach 20 s |
| „dauert länger" beim Export | nach 20 s | nach 60 s |
| angebliches Abbrechen | zugesagt, nirgends aufgerufen | ehrlich: nicht möglich |
| Tests | 818 | 821 |

---


---

## 125. Jede Suche mit „{q}" davor

### 125.1 Der Befund

Die Adressleiste entscheidet bei jeder Eingabe, ob eine Seite geladen oder
eine Suche gestartet wird. Für die Suche stand dort:

```kotlin
fun search(query: String, template: String = SEARCH_TEMPLATE): String =
    template + java.net.URLEncoder.encode(query.trim(), "UTF-8")
```

Das ist richtig, solange die Vorlage auf `?q=` **endet**. Genau so sieht die
Testvorlage aus. Die Einstellungen liefern aber eine andere Form:

```kotlin
const val DEFAULT_SEARCH = "https://duckduckgo.com/?q={q}"
```

Daraus wurde `https://duckduckgo.com/?q={q}sketchfab`. Jede Suche über die
Adressleiste ging mit dem Text `{q}` vorneweg an die Suchmaschine.

Und das bei **jeder** Eingabe, die keine Adresse ist: ein einzelnes Wort, ein
Satz, `bildschirm modell laden`.

### 125.2 Warum es nie auffiel

Weil beides für sich stimmte:

* Der Test prüfte `search("katze", "https://search.example/?q=")` — eine
  Vorlage **ohne** Platzhalter. Diesen Fall behandelt der Code richtig.
* `SettingsNormalizeTest` prüft, dass der Standard `{q}` enthält — und
  `AddressInputTest` prüft, dass angehängt wird. Beide Tests sind für sich
  korrekt, zusammen beschreiben sie einen Widerspruch, den keiner von beiden
  sieht.

Dazu kommt die Fehlerform: Eine Suche mit `{q}` davor liefert eine
Ergebnisseite, keine Fehlerseite. Kein Absturz, keine rote Meldung, nichts im
Log — nur ein Ergebnis, das nicht zur Eingabe passt. Wer die Suchmaschine
nicht genau ansieht, merkt es nie.

### 125.3 Die Änderung

Der Platzhalter wird ersetzt, wenn einer da ist; sonst wird angehängt. Die
alte Form bleibt damit gültig — eine Vorlage ohne `{q}` weiss nicht, wohin
der Begriff gehört.

`String.replace(String, String)` ersetzt **alle** Vorkommen, eine Vorlage darf
`{q}` also mehrfach enthalten (etwa in Pfad und Query). Ein `replaceFirst`
wäre hier falsch.

Die Kodierung bleibt `URLEncoder`, also `+` für Leerzeichen — im Query-Teil
ist das die Form-Encoding-Form und wird von Suchmaschinen so erwartet.

### 125.4 Der Test, der den Fehler gefunden hätte

Nicht „eine Vorlage mit Platzhalter", sondern **der Wert, den die
Einstellungen wirklich liefern**. Beide Seiten hatten ihre eigene Annahme
geprüft; erst der Test gegen den echten Standard verbindet sie.

### 125.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Suche mit Standardvorlage | `?q={q}sketchfab` | `?q=sketchfab` |
| Suche mit Leerzeichen | `?q={q}modell+laden` | `?q=modell+laden` |
| Vorlage ohne Platzhalter | angehängt | angehängt |
| Platzhalter mehrfach | – | alle ersetzt |
| Tests | 821 | 825 |

---


---

## 126. Ein Feldname, der das Falsche verspricht

### 126.1 Der Befund

`GlbParser.Stats` hatte ein Feld `generatorVersion` — und füllte es so:

```kotlin
generatorVersion = asset?.stringOrNull("version"),
```

Dazu ein Kommentar in der Datenbank: „glTF-Generatorversion (asset.version)".
Der Satz widerspricht sich selbst.

Das glTF-Schema ist an dieser Stelle eindeutig
(`specification/2.0/schema/asset.schema.json`):

| Feld | Bedeutung laut Schema | Pflicht |
|---|---|---|
| `asset.version` | „The glTF version that the asset targets" | ja |
| `asset.minVersion` | „The minimum glTF version that the asset targets" | nein |
| `asset.generator` | „The tool used to generate the asset" | nein |
| `asset.copyright` | „The copyright message …" | nein |

Es gibt **kein** Feld für eine Generatorversion. Der Generator ist ein Name,
keine Version samt Nummer — wer eine Versionsnummer braucht, müsste sie aus
dem Namen herausschneiden, und das ist Raten.

Die Anzeige war zufällig richtig (`t.gltfVersion` in der Detailansicht, also
„glTF-Version"). Der **Name** war es nicht. Wer ihn liest, erwartet
„Blender 4.1" und bekommt „2.0".

### 126.2 Warum ein falscher Name ein Fehler ist

Kein Nutzer hat etwas Falsches gesehen — diesmal. Der Schaden liegt in der
nächsten Änderung: Wer eine „Generatorversion" anzeigen will, greift genau
dieses Feld, und niemand merkt, dass dort die glTF-Version steht. Ein Name,
der das Falsche verspricht, ist eine Falle, die auf ihren Auslöser wartet.

Deshalb heisst das Feld jetzt `gltfVersion` — so wie die Spalte in der
Datenbank, so wie der Text in der Oberfläche, so wie der Inhalt.

### 126.3 Der zweite Befund: eine Bedingung, die das Gegenteil prüft

```kotlin
val isEmpty: Boolean get() = meshCount == null && nodeCount == null
```

Das beschreibt **eine Datei ohne Meshes und ohne Knoten**, nicht „leer". Eine
reine Punktwolke hat beides — und trotzdem keine Dreiecke.

Beim Nachsehen kam etwas Größeres heraus: Diese Eigenschaft wird von
**keiner** Produktionsstelle gelesen. Alle acht Aufrufstellen sind Tests; sie
prüfen, dass eine kaputte Datei nicht als Modell durchgeht. Der eigentliche
Wächter ist `ModelVerdict.check`.

Damit steht die Eigenschaft in einer Reihe mit `canCancel` aus Kapitel 124 —
mit einem Unterschied: Hier ist die Nutzung als **Testhilfe** in Ordnung. Die
Erwartung gehört dann aber in den Namen und nicht nur in den Kopf. „Leer"
heißt jetzt ausdrücklich „der Parser hat nichts erkannt", und ein Modell aus
Punkten oder Linien ist das Gegenteil.

### 126.4 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Feldname für `asset.version` | `generatorVersion` | `gltfVersion` |
| Kommentar in der Datenbank | „Generatorversion (asset.version)" | glTF-Version |
| Punktwolke als „leer" | möglich | nicht leer |
| Linienmodell als „leer" | möglich | nicht leer |
| Quelle der Feldbedeutung | Vermutung | Schema |
| Tests | 825 | 830 |

---


---

## 127. Linien, die auf keinen Vertex zeigen

### 127.1 Der Befund

Kapitel 111 hatte einen echten Fehler behoben: Indizes, die auf keinen
Vertex zeigen, machen die Datei ungültig (glTF 2.0 verlangt
`index < vertexCount`), und sie gingen ungeprüft durch. Die Lösung war
`invalidIndexTriangles` — und sie prüft **Dreiecke**:

```kotlin
fun invalidIndexTriangles(geometry: Geometry): Int {
    val indices = geometry.indices ?: return 0
    …
}
```

`geometry.lines` kommt darin nicht vor. Die Linien-Indizes (`mode` 1, das
Drahtgitter aus Kapitel 68) gingen weiter ungeprüft in den Accessor.

Gemessen an drei Vertices mit `lines = [0, 1, 1, 99]`: Der Wert `99` steht
im line-Accessor, der Vertices-Puffer hat drei Einträge. Der Khronos-Validator
meldet `ACCESSOR_INDEX_OOB`.

### 127.2 Warum das durchrutschte

Weil die Reparatur an der richtigen Stelle ansetzte, aber zu eng griff. Sie
prüfte die *Dreiecks*-Liste, weil das der Weg war, über den die kaputten
Indizes aufgefallen waren. Die Linien waren zu diesem Zeitpunkt ein neuer
Pfad — sie wurden in Kapitel 68 erst eingeführt —, und der neue Pfad bekam
die Prüfung des alten nicht.

Das ist die typische Form: Eine Grenze wird für einen Fall gezogen und sieht
dort vollständig aus.

### 127.3 Zwei Fallen beim Nachziehen

**Paare zählen, nicht Positionen.** Die Meldung nennt fehlende Linien. Wer
`invalidIndexPositions / 2` rechnet, liegt bei zwei Paaren mit je einem
kaputten Wert daneben: zwei Positionen, aber zwei Paare — die Division sagt
„1". Deshalb eine eigene Zählung, die Paare zählt.

**Getrennt bereinigen.** Dreiecke und Linien teilen sich die Vertexliste. Ein
kaputter Linien-Index darf die Dreiecke nicht mitreißen. Der Test hält genau
das fest: ein Modell mit 100 Dreiecken und einem kaputten Linienpaar behält
alle 100 Dreiecke.

### 127.4 Zwei Funktionen, die ich wieder entfernt habe

Beim Bauen lagen `invalidIndexPositions` und `invalidIndexTrianglesIn` daneben
— auf Verdacht angelegt. Nachgesehen: **keine Aufrufstelle.** Damit wären sie
in dieselbe Kategorie gerutscht wie `canCancel` aus Kapitel 124: getestet,
dokumentiert, nie gerufen. Sie sind wieder weg; was übrig bleibt, hat genau
eine Aufgabe und genau eine Aufrufstelle.

### 127.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Linien-Index außerhalb | landete in der Datei | Paar fällt weg |
| Datei bei kaputtem Linien-Index | formal ungültig | gültig |
| Dreiecke bei kaputtem Linien-Index | – | bleiben erhalten |
| Meldung | keine | Anzahl fehlender Linien |
| Tests | 830 | 836 |

---


---

## 128. Ein Wert, der entstand und versickerte

### 128.1 Der Befund

Kapitel 127 hatte die Prüfung der Linien-Indizes eingebaut: Ein Index, der auf
keinen Vertex zeigt, macht die Datei ungültig, also fallen die betroffenen
Linienpaare weg. Das Ergebnis landete in einem Feld:

```kotlin
val invalidIndexLines: Int = 0
```

Und dieses Feld wird von **keiner** Produktionsstelle gelesen. Nachgesehen mit
einem Scan über `app/src` — es gibt genau zwei Treffer: die Deklaration und
die Zuweisung. Alle anderen sind Tests.

Das ist derselbe Fehler, den Kapitel 126 in `Stats.isEmpty` gefunden und
Kapitel 127 in zwei selbstgebauten Funktionen vermieden hatte. Nur diesmal in
einem Kapitel, das ich selbst eine Runde vorher geschrieben habe: Die Prüfung
wurde gebaut, der Befund aber nie gemeldet. Ein Drahtgitter mit fehlenden
Linien sah vollständig aus.

### 128.2 Warum das die wichtigere Hälfte war

Eine Datei, die stillschweigend weniger Linien enthält, ist genau der
Zustand, den dieses Projekt als Maximalfidelity-Regel ausschließt: Kein
Filter darf still arbeiten. Kapitel 111 hat für Dreiecke beides gebaut —
Entfernen **und** melden:

```kotlin
pushMessage(BridgeMessages.Kind.WEBGL_DROPPED_TRIANGLES, …)
```

Für Linien war nur die erste Hälfte da.

### 128.3 Die Änderung

`BridgeMessages.Kind.WEBGL_DROPPED_LINES` — mit eigenem Text in beiden
Sprachen, nicht dem der Dreiecke. Ein Drahtgitter hat keine Flächen; ein Satz
über fehlende Dreiecke würde über etwas anderes reden als über das Problem.

Dazu ein Test, der genau das festhält: Der Linientext darf das Wort
„Dreieck"/„triangle" nicht enthalten und muss die Zahl zeigen.

### 128.4 Die Prüfung, die ich jetzt immer mache

Ein Feld, das entsteht, braucht einen Leser. Der Scan dafür ist eine Zeile:

```bash
grep -rn "FELDNAME" app/src | grep -v Test
```

Zwei Treffer heissen: Deklaration und Zuweisung — und sonst nichts. Das ist
die Signatur eines versickerten Werts. Sie hätte in Kapitel 126 und 127
sofort angeschlagen, wenn ich sie vorher gemacht hätte statt nachher.

### 128.5 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Linien mit kaputtem Index entfernt | ja | ja |
| … und gemeldet | **nein** | „N Linien fehlen" |
| Text | – | eigener, nicht der Dreiecks-Text |
| Meldungsarten (`Kind`) | 38 | 39 |
| Tests | 836 | 837 |

## 129. Eine Toleranz, die niemand nachgemessen hat

Kapitel 128 endete mit einem Werkzeug, das ich mir selbst gebaut hatte:

```
grep -rn "FELDNAME" app/src | grep -v Test
```

Der Plan für dieses Kapitel war, das letzte Feld ohne Leser abzuräumen —
`HookResult.skewedNormals`. Der Zähler entsteht in `normalizeNormals`, wird
in den Payload geschrieben und von keiner Produktionsstelle gelesen. Die
Entscheidung wäre gewesen: entfernen oder als bewusst stumm kennzeichnen.

Beim Nachlesen der Funktion, die den Zähler füllt, stand die Schwelle im
selben Block:

```js
if (Math.abs(len - 1) > 0.01) {
```

Das ist eine Zahl, die ich irgendwann gewählt habe. Ich habe sie nie
gegen etwas geprüft. Also habe ich das getan, was ich in Kapitel 128
versäumt hatte: nachgesehen, was die Gegenseite verlangt.

### 129.1 Was der Validator verlangt

Der Khronos-Validator prüft in `lib/src/errors.dart`:

```dart
// These values are slightly greater than the maximum error from
// signed 8-bit quantization
const unitLengthThresholdVec3 = 0.00674;
const unitLengthThresholdVec4 = 0.00769;
```

Überschreitet die Länge einer Normale diese Abweichung, meldet er
`ACCESSOR_VECTOR3_NON_UNIT` — als **Fehler**, nicht als Hinweis. Die Datei
gilt dann als ungültig.

Unser Wert war 0.01. Dazwischen liegt ein Fenster von 0.00674 bis 0.01, in
dem die App eine Normale für gut hielt, die der Validator ablehnt.

### 129.2 Gemessen

Eine Normale der Länge 1.008 — alltäglich bei Float32-Rundung aus einer
Modellmatrix, nicht exotisch:

| Abweichung | Länge | normiert (vorher) | Validator-Fehler |
|---|---|---|---|
| 0.0050 | 1.0050 | nein | nein |
| 0.0067 | 1.0067 | nein | nein |
| **0.0068** | 1.0068 | **nein** | **ja** |
| **0.0080** | 1.0080 | **nein** | **ja** |
| **0.0099** | 1.0099 | **nein** | **ja** |
| 0.0101 | 1.0101 | ja | ja |

Drei von sechs Zeilen sind ein Befund. Die Grenze lag nachweislich bei
0.01 und nicht dort, wo der Validator sie zieht.

### 129.3 Dieselbe Frage an die Tangente

Beim Lesen des Nachbarblocks fiel etwas auf, das schlimmer ist als eine
falsche Zahl — es ist eine Inkonsistenz in vier Zeilen Abstand:

```js
} else {
  out[i * 4]     = x;      // xyz: ungeprüft übernommen
  out[i * 4 + 1] = y;
  out[i * 4 + 2] = z;
}
// Handedness: Das Vorzeichen ist die Information, der Betrag nicht.
var sign = tangents[i * 4 + 3] < 0 ? -1 : 1;
out[i * 4 + 3] = mirrored ? -sign : sign;   // w: peinlich genau auf ±1
```

Das Vorzeichen `w` wurde auf exakt ±1 gebracht, mit einem ausführlichen
Kommentar, warum das nötig ist. Die Länge von `xyz` — dieselbe Anforderung,
dieselbe Zeile im glTF-Schema — wurde gar nicht angesehen. Eine Tangente
der Länge 1.02 kam unverändert in die Datei.

Der Kommentar erklärte die halbe Regel. Die andere Hälfte fehlte, und
niemand hat gemerkt, dass beides zusammengehört.

### 129.4 Der Test, der den Fehler festhielt

Der wichtigste Fund kam beim Ausführen der Tests. Ein Test wurde rot:

```
test('Tangente ohne UV-Ebene wird als Tangente erkannt')
  assert.strictEqual(p.tangents[0], -0.699999988079071);
```

Sein Testdatenwert war `(-0.7, 0, 0.7)` — Länge **0.98995**, Abweichung
0.01005, also selbst außerhalb der Validator-Toleranz. Der Test verlangte
wortgenau, dass die **unnormalisierte** Tangente durchkommt.

Er hatte den Fehler nicht gefunden. Er hatte ihn festgeschrieben. Wäre die
Normierung schon dagewesen, hätte dieser Test sie als Regression gemeldet.

Das ist die unangenehmste Sorte Test: einer, der grün ist, weil er dasselbe
falsche Verständnis hat wie der Code.

### 129.5 Der Fix

```js
var UNIT_LENGTH_TOLERANCE_VEC3 = 0.00674;   // glTF-Validator
var UNIT_LENGTH_TOLERANCE_VEC4 = 0.00769;
```

Beide Zweige benutzen jetzt die Zahl des Validators statt einer eigenen.
Eine engere Schwelle ist die sichere Richtung: Sie normiert ein paar
Normalen mehr, und das kostet nichts — die Richtung bleibt dieselbe.

Die Tangente ohne Modellmatrix wird nun ebenfalls normiert, aber nur wenn
ihre Länge überhaupt etwas ist:

```js
var tl = Math.sqrt(x * x + y * y + z * z);
if (tl > 0 && Math.abs(tl - 1) > UNIT_LENGTH_TOLERANCE_VEC4) { … }
```

Eine Tangente der Länge 0 hat keine Richtung. Durch 0 zu teilen erzeugte
`Infinity` in der Datei — schlimmer als der Originalwert. Sie bleibt
stehen, und der Validator meldet sie. Das ist ehrlicher als eine erfundene
Richtung.

### 129.6 Gegenprobe

Neue Tests: 4. Gesamt: **210** JS-Tests (vorher 206).

| Prüfung | ohne Fix | mit Fix |
|---|---|---|
| Normale 1.008 wird normiert | **rot** | grün |
| Normale 1.006 bleibt bit-genau | grün | grün |
| Tangente 1.018 wird normiert | **rot** | grün |
| Tangente Länge 0 → kein `Infinity` | grün | grün |
| bestehender Tangenten-Test | **rot** | grün |

Drei der fünf Zeilen schlagen ohne den Fix an. Die zweite Zeile ist die
Gegenprobe in die andere Richtung: Der Fix darf nicht auf Verdacht
normieren. Eine Normale der Länge 1.006 ist gültig und muss bit-genau
durchkommen.

### 129.7 Was das über die vorigen Kapitel sagt

Kapitel 128 hat einen Wert gefunden, den niemand liest. Dieses Kapitel
sollte denselben Wert abräumen — und fand stattdessen, dass die Funktion
daneben eine Zahl benutzte, die nie geprüft wurde, und einen Test, der
einen Fehler konservierte.

Die Lehre ist nicht „prüfe mehr Zahlen". Sie ist: **Eine selbst gewählte
Konstante ist eine Behauptung.** `0.01` sah aus wie eine Entscheidung, war
aber nur eine Rundung nach Gefühl. Der Validator hat eine Zahl, und sie
lautet 0.00674 — nicht, weil sie besser ist, sondern weil sie die ist,
gegen die gemessen wird.

Der Zähler `skewedNormals` bleibt übrigens stehen. Er ist nicht tot im
Sinne von Kapitel 128: Er beschreibt, wie viele Normalen normiert wurden,
und das ist eine brauchbare Diagnose für später. Nur gemeldet wird er
nicht — schiefe Normalen beschreiben dieselbe Richtung, und eine Meldung
„40 Normalen waren minimal zu lang" wäre für den Nutzer ohne Wert.

### 129.8 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Toleranz Normale | 0.01 (eigene Zahl) | **0.00674** (Validator) |
| Toleranz Tangente | keine Prüfung | 0.00769 (Validator) |
| Tangente Länge 0 | – | bleibt stehen, kein `Infinity` |
| Tangenten-Test | hielt Fehler fest | prüft Einheitslänge |
| JS-Tests | 206 | 210 |

## 130. Eine Tangente, die nach oben zeigt

Kapitel 129 hat eine Zahl gefunden, die nie geprüft wurde. Dieses Kapitel
sollte die nächste nehmen — `hasTangentShape` mit seinen `0.8` und `0.2`.
Der Verdacht war eine geratene Konstante. Gefunden wurde etwas anderes:
eine Regel, die keine Eigenschaft der Sache beschreibt.

### 130.1 Die Regel

```js
return signCount > total * 0.8 && negCount > total * 0.2;
```

Übersetzt: „Mindestens 80 % der `w`-Werte sind ±1, **und** mindestens ein
Fünftel der Komponenten ist negativ." Der Kommentar darüber sagt, was das
soll:

> Tangenten: w fast immer ±1, und die Richtung zeigt auch ins Negative.

Der erste Teil stimmt und steht im glTF-Schema: `w` **muss** ±1 sein. Der
zweite Teil steht nirgends. glTF verlangt einen Einheitsvektor — in welche
Richtung er zeigt, ist der Spezifikation gleichgültig. Ein Modell darf eine
Tangente haben, die nur nach oben zeigt.

### 130.2 Gemessen

Eine Tangente `(0.6, 0.8, 0, 1)` — Länge exakt 1, `w` exakt 1, formal
tadellos:

```
Tangente (0.6, 0.8, 0, 1), rein positiv:
  tangents: FEHLT
  colors  : [0.6000000238418579, 0.800000011920929, 0, 1]
```

Eine Richtung wurde als Vertexfarbe geschrieben. Das Modell wird grünlich,
und die Tangente fehlt — dieselbe Wirkung wie der Fehler aus Kapitel 73,
nur über ein anderes Kriterium. Dasselbe gilt für `(1, 0, 0, 1)` und
`(0, 1, 0, 1)`.

### 130.3 Die Spur führt zurück

Die Regel war nicht zufällig da. In der Doku steht zweimal, dass Tests an
ihr gescheitert sind:

> `(1,0,0,1)` für alle drei Vertices ⇒ „Tangente fehlt". `hasTangentShape`
> verlangt `negCount > total * 0.2` — eine Tangente ohne negative Anteile
> gilt als Farbe. **Jetzt wechseln die Vorzeichen.** (Kapitel 113)

> Eine Tangente mit `(0.7, 0, 0, 7, 1)` — `hasTangentShape` verlangt auch
> eine negative Richtung, sonst ist es eine Farbe. (Kapitel 73)

Beide Male wurde der **Test** angepasst, nicht die Regel. Das ist genau das
Muster aus Kapitel 129: Ein Test, der grün ist, weil er dasselbe falsche
Verständnis hat wie der Code. Zwei unabhängige Kapitel sind darüber
gestolpert und haben jedes Mal an der falschen Stelle nachgegeben.

### 130.4 Warum die Regel trotzdem nicht einfach wegfällt

Die naheliegende Antwort — `negCount` streichen — macht neun Tests rot:

```
not ok 137 - eine echte Vertexfarbe bleibt eine Vertexfarbe
not ok 156 - der Rueckfallweg behaelt eine echte Farbe
not ok 157 - Tangente und Farbe nebeneinander kommen beide an
... 9 Tests
```

Ohne die Regel wird jede Farbe zur Tangente. Sie war also tragend, nur aus
dem falschen Grund: Sie hat nicht Tangenten erkannt, sondern Farben
ausgeschlossen — und dabei die Hälfte der gültigen Tangenten mit
ausgeschlossen.

### 130.5 Der richtige Trenner lag schon bereit

Kapitel 129 hat für die Tangente die Anforderung aus dem Validator
eingeführt: `xyz` muss ein Einheitsvektor sein. Genau das unterscheidet
Tangente und Farbe — und zwar nicht als Vermutung, sondern als Eigenschaft:
Ein Farbpuffer enthält Beleuchtungswerte, kein Richtungsvektor.

Gemessen, Abstand der Länge von 1:

| Werte | Länge | Abweichung |
|---|---|---|
| Tangente, float32-genau | 1.00000 | 0.00001 |
| Tangente mit Rundungsrest | 0.98995 | 0.01005 |
| **Farbe (0.5, 0.5, 0.5, 1)** | 0.86603 | **0.13397** |
| Farbe (0.2, 0.4, 0.6, 1) | 0.74833 | 0.25167 |
| Farbe (1, 1, 1, 1) | 1.73205 | 0.73205 |

Zwischen 0.01005 und 0.13397 liegt eine Lücke — Faktor 13. Die Toleranz
0.05 sitzt darin: Faktor 5 über dem einen, Faktor 2.7 unter dem anderen.

### 130.6 Zwei Toleranzen, zwei Aufgaben

Hier ist die Stelle, an der man es falsch machen kann: Die Toleranz beim
**Schreiben** (0.00769, Kapitel 129) und die beim **Erkennen** (0.05) sind
nicht dieselbe Zahl, und das ist Absicht.

- Beim Schreiben zählt die Anforderung des Validators. Wer zu großzügig
  ist, schreibt eine ungültige Datei.
- Beim Erkennen zählt nur die Frage „Tangente oder Farbe?", und da ist die
  sichere Richtung, im Zweifel eine Tangente anzunehmen: Eine Tangente als
  Farbe geschrieben macht das Modell bunt und die Normal Map falsch. Eine
  Farbe als Tangente wird normiert — falsch, aber als Beleuchtungsfehler
  sichtbar statt als stiller Farbverlust.

Die beiden Zahlen stehen deshalb getrennt im Code, mit getrennten
Begründungen. Eine gemeinsame Konstante wäre bequem und falsch.

### 130.7 Was der Fix nicht kann

`(0.5774, 0.5774, 0.5774, 1)` hat die Länge 1.00003. Das ist ein perfekter
grauer Farbwert und ein perfekter Einheitsvektor. Kein Kriterium kann die
beiden unterscheiden — die Information steht nicht im Puffer.

Der Test dafür prüft deshalb nicht „ist es eine Farbe", sondern nur, dass
nichts kaputtgeht: keine `NaN`, kein `Infinity`. Ein Grenzfall, der sich
nicht auflösen lässt, gehört benannt und nicht versteckt.

### 130.8 Gegenprobe

| Prüfung | ohne Fix | mit Fix |
|---|---|---|
| Tangente `(0.6, 0.8, 0, 1)` kommt an | **rot** | grün |
| Tangenten +X, +Y, +Z mit w = −1 | **rot** | grün |
| neun Farbtests bleiben Farbe | grün | grün |
| vier Tangenten-Tests mit unnormalisierten Daten | **rot** | grün |
| Farbe nahe Einheitslänge: kein `NaN` | grün | grün |

Bemerkenswert: Der Fix hat vier **bestehende** Tangenten-Tests repariert,
die vorher nur grün waren, weil ihre Testdaten zufällig eine negative
Komponente hatten (`-0.7`). Mit der Einheitslänge als Kriterium spielt das
Vorzeichen keine Rolle mehr — sie bestehen jetzt aus dem richtigen Grund.

### 130.9 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Kriterium | `negCount > 20 %` (keine glTF-Eigenschaft) | Einheitslänge |
| Tangente rein positiv | wurde Farbe | bleibt Tangente |
| Toleranzen | eine Regel für alles | 0.00769 schreiben / 0.05 erkennen |
| Farbtests | 9 (trugen die Regel) | 9 (tragen weiter) |
| JS-Tests | 210 | 213 |

## 131. Ein Gewicht mit nur einem Knochen

Kapitel 130 hat eine Regel ersetzt, die keine Eigenschaft beschrieb. Der
nächste Kandidat stand zwei Funktionen weiter: `hasWeightShape`, mit
`multiCount > total * 0.8`.

### 131.1 Die Regel und ihr Widerspruch

```js
return sumCount > total * 0.8 && negCount === 0 && multiCount > total * 0.8;
```

Der KDoc-Absatz direkt darüber sagt:

> Zusatzbedingung: Gewichte haben typischerweise **mehrere** aktive Kanäle
> … Die Grenze bleibt, ist aber deutlich schmaler: Nur eine Farbe mit genau
> einem aktiven Kanal, dessen Wert exakt 1 ist, wird noch als Gewicht
> gelesen.

Der Kommentar beschreibt also, was der Code **nicht** tut: `multiCount >
0.8` verlangt, dass mindestens 80 % der Vertices **zwei oder mehr** aktive
Kanäle haben. Ein Gewicht mit einem aktiven Kanal fällt in den
Farbe-Zweig — genau der Fall, den der Kommentar ausnehmen wollte.

### 131.2 Was die Spezifikation sagt

Die glTF-Spezifikation und das offizielle Tutorial beschreiben den
Ein-Knochen-Fall nicht als Ausnahme, sondern als Normalfall:

> If a vertex is tied to only a single bone, it will still have four bone
> indices, but three of the weights will be 0.

Und das Beispiel im Tutorial selbst beginnt mit:

```
Vertex 0: 1.00, 0.00, 0.0, 0.0,
Vertex 1: 1.00, 0.00, 0.0, 0.0,
```

Ein starrer Knochen, drei Nullen. `multiCount` schließt genau das aus.

### 131.3 Gemessen

| WEIGHTS_0 + JOINTS_0 | colors | skinningDropped |
|---|---|---|
| `(1,0,0,0)` FLOAT | **`[1,0,0,0]`** | **0** |
| `(0,0,0,1)` FLOAT | **`[0,0,0,1]`** | **0** |
| UBYTE `normalized`, 255 | **`[1,0,0,0]`** | **0** |

Das Modell wird rot (`(1,0,0,0)`) oder schwarz (`(0,0,0,1)`), und die
Meldung behauptet, es sei nichts verloren. Der zweite Fall ist besonders
unangenehm: Die Vertexfarbe `(0,0,0,1)` ist ebenfalls schwarz — das Auge
sieht keinen Unterschied, aber es ist eine erfundene Farbe, die die
Beleuchtung überstimmt.

Die dritte Zeile ist der realistische Fall: UE5 exportiert WEIGHTS_0 als
UNSIGNED_BYTE mit `normalized`. Kein Konstrukt für ein Prüfskript.

### 131.4 Warum die Bedingung nicht einfach wegfällt

`multiCount` streichen macht den Kapitel-90-Fall wieder auf: Eine schwarze
Vertexfarbe als BYTE mit `normalized` ist nach dem Einlesen `(0,0,0,1)`,
summiert sich zu 1 — sieht wie ein Gewicht aus. Kapitel 90 hatte dafür die
`multiCount`-Regel eingeführt.

Die Regel war also eine Antwort auf eine echte Frage, nur die falsche
Antwort. Farben und Gewichte sind über ihre **Werte** nicht zu trennen:
`(0,0,0,1)` ist beides.

### 131.5 Was tatsächlich trennt: die Paar-Regel

glTF verlangt JOINTS_0 und WEIGHTS_0 immer zusammen:

> When a node references a skin, its mesh's primitives must contain
> JOINTS_0 and WEIGHTS_0 vertex attributes.

Ein Gewicht ohne Knochen-Indizes ist keins. Diese Information liegt bereits
im Puffer — `hasJointShape` erkennt einen Knochen-Index-Kandidaten seit
Kapitel 85 zuverlässig (ganzzahliger Typ, nicht `normalized`, kleine
nicht-negative Werte). Sie wurde nur nicht befragt.

Der Fix gibt `hasWeightShape` einen dritten Parameter, der diese Frage
beantwortet, und beide Aufrufstellen ermitteln ihn vorab:

```js
return sumCount > total * 0.8 && negCount === 0 && hasJointSibling === true;
```

Das ist kein zusätzliches Kriterium, sondern die Rückkehr zur Struktur:
Ein Gewichts-Layout ist Teil eines Paars, kein Einzelstück.

### 131.6 Zwei bestehende Tests mussten mit

Zwei Tests sendeten WEIGHTS_0 **ohne** JOINTS_0 — eine Kombination, die
glTF nicht erzeugt. Sie prüften damit genau den Fall, den die Paar-Regel
jetzt anders (und richtiger) behandelt. Beide senden nun das Paar, wie ein
echtes Modell es tut. Der Test `ein Gewicht mit zwei aktiven Kanaelen wird
erkannt` heißt weiter so, prüft aber jetzt die Paar-Regel statt der
Kanalzahl.

### 131.7 Gegenprobe

| Prüfung | ohne Fix | mit Fix |
|---|---|---|
| Gewicht `(1,0,0,0)` mit JOINTS erkannt | **rot** | grün |
| Gewicht `(0,0,0,1)` mit JOINTS erkannt | **rot** | grün |
| quantisiertes UBYTE-normalized-Gewicht | **rot** | grün |
| Kapitel-90-Farbe ohne JOINTS bleibt Farbe | grün | grün |
| Farbe `(0.2,0.4,0.6,1)` ohne JOINTS | grün | grün |

Die vierte Zeile ist die Gegenprobe in die andere Richtung: Der Fix darf
die schwarze Vertexfarbe nicht wieder zu einem Gewicht machen.

### 131.8 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Ein-Knochen-Gewicht | wurde Farbe | wird erkannt |
| quantisiertes Gewicht (UE5) | wurde Farbe | wird erkannt |
| Kriterium | `multiCount > 80 %` | Paar-Regel (JOINTS vorhanden) |
| Kapitel-90-Farbe | geschützt durch `multiCount` | geschützt durch Paar-Regel |
| JS-Tests | 213 | 216 |

## 132. Vier Grautöne, die zu Normalen wurden

Kapitel 131 hat eine Regel durch die Struktur ersetzt (JOINTS/WEIGHTS sind
ein Paar). Der nächste Kandidat stand am Anfang derselben Datei:
`hasNormalShape`, mit derselben `0.05`, die Kapitel 130 für Tangenten
ersetzt hat.

### 132.1 Die Zahl, die schon einmal falsch war

Kapitel 130 hat gezeigt, dass `hasTangentShape` eine Regel benutzte, die
keine Eigenschaft der Sache beschrieb. Das Kriterium war dort die
Einheitslänge — und Kapitel 130 hat dafür eine Toleranz von `0.05`
eingeführt, sauber hergeleitet aus dem Abstand zwischen Tangenten und
Farben.

`hasNormalShape` benutzt seit jeher **dieselbe** `0.05`:

```js
if (Math.abs(len - 1) < 0.05) unitCount++;
```

Sie ist dort nie begründet worden. Die Doku nennt sie nur:

> `hasNormalShape` prüft: Einheitslänge (Toleranz 0.05) bei über 80 % der
> Vertices

Für Tangenten ist 0,05 richtig — Farben liegen dort weit weg (0,13 und
mehr). Für Normalen gilt das nicht, weil das Verhältnis ein anderes ist.

### 132.2 Gemessen

| VEC3 (je drei Vertices) | Länge | Abstand zu 1 | gelesen als |
|---|---|---|---|
| `(0.5, 0.5, 0.5)` | 0.8660 | 0.1340 | Farbe ✓ |
| **`(0.56, 0.56, 0.56)`** | 0.9699 | 0.0300 | **Normale** ✗ |
| **`(0.57, 0.57, 0.57)`** | 0.9873 | 0.0127 | **Normale** ✗ |
| **`(0.58, 0.58, 0.58)`** | 1.0046 | 0.0046 | **Normale** ✗ |
| **`(0.60, 0.60, 0.60)`** | 1.0392 | 0.0392 | **Normale** ✗ |
| `(0.65, 0.65, 0.65)` | 1.1258 | 0.1258 | Farbe ✓ |

Vier von sechs Grautönen. `(0.6, 0.6, 0.6)` ist einer der häufigsten
Grautöne überhaupt. Die Vertexfarbe war weg, und das Modell rechnete mit
einer Graustufe als Richtung — sichtbar als falsche Beleuchtung.

### 132.3 Warum 0,05 zu weit ist

Der Validator zieht die Grenze bei **0.00674** (`unitLengthThresholdVec3`,
`ACCESSOR_VECTOR3_NON_UNIT` — dieselbe Zahl, die Kapitel 129 für das
Schreiben eingeführt hat). 0,05 ist **7,4-mal** weiter.

Der Grund, aus dem 0,05 bei Tangenten funktioniert und bei Normalen nicht,
ist die Menge: Es gibt unendlich viele Grautöne `(g,g,g)`, und ihre Länge
`g·√3` wandert mit `g` durch alle Werte um 1. Bei `g ≈ 0.577` liegt sie
genau auf 1. Bei Tangenten gibt es diesen Fall nicht in derselben Dichte.

### 132.4 Der erste Anlauf war falsch

Die erste Idee: „Ein Farbwert liegt in `[0,1]` und hat kein negatives
Vorzeichen — also ist alles in `[0,1]` ohne negatives Vorzeichen eine
Farbe." Gegenprobe:

```
(0.7071, 0, 0.7071)  -> normals NEIN, colors JA
```

Eine völlig normale 45°-Normale wurde zur Farbe. Sie hat keine negativen
Anteile und liegt in `[0,1]` — in den **Werten** ist sie von einem Grauton
nicht zu unterscheiden. Der Unterscheid ist die Länge: 0,00001 gegen
0,03923.

Ein zweiter Anlauf verlangte Achsenparallelität („nur `(0,0,1)`-artige
Vektoren sind Normalen") — und machte damit jede Diagonale zur Farbe.
Ebenfalls falsch.

### 132.5 Der Fix

Die Toleranz wird die des Validators:

```js
if (Math.abs(len - 1) <= UNIT_LENGTH_TOLERANCE_VEC3) unitCount++;
```

Damit ist `(0.7071, 0, 0.7071)` wieder eine Normale und `(0.6,0.6,0.6)`
eine Farbe. Es bleibt ein Fall übrig, den keine Toleranz lösen kann:
`(0.58, 0.58, 0.58)` hat den Abstand 0,00459 — **innerhalb** der
Validator-Grenze. Diesen Grauton als Normale zu lesen ist unvermeidbar; er
ist mathematisch ein Einheitsvektor im erlaubten Rundungsbereich. Der Test
prüft ihn deshalb nicht.

### 132.6 Die Kollision mit Kapitel 129

Mit der engen Toleranz brach ein Test aus Kapitel 129: `(1.008, 0, 0)`
sollte eine Normale sein und normiert werden — fiel aber aus der
Einheitsvektor-Prüfung und wurde zur Farbe, sodass `normals` ganz fehlte.

Die Lösung ist keine Kompromisszahl, sondern ein sicheres Merkmal: **Eine
Vertexfarbe kann keine Komponente über 1 haben.** glTF schreibt COLOR_0 in
`[0,1]`, und ganzzahlige Farben werden auf 0..1 normiert gelesen.

```js
if (ausserhalb01 > total * 0.2) return true;
```

`(1.008, 0, 0)` hat eine Komponente über 1 → Normale. `(0.6, 0.6, 0.6)`
hat keine → Farbe. Die beiden Kapitel widersprechen sich nicht mehr.

Nebenbei hat das den Int16-Test aus der Quantisierungsreihe entschieden:
Rohwert `32767` ohne `normalized` ist keine gültige Farbe (weit über 1),
also eine Normale — mit richtiger Richtung `(0,0,1)` und falschem Betrag,
den Kapitel 129 normiert.

### 132.7 Gegenprobe

| Prüfung | ohne Fix | mit Fix |
|---|---|---|
| sechs Grautöne bleiben Farben | **rot** | grün |
| Diagonalen bleiben Normalen | grün | grün |
| `(1.008,0,0)` Normale und normiert | grün | grün |
| Int16-Rohwert 32767 als Normale | **rot** | grün |
| `(0.5,0.5,0.5)` und `(0.65,...)` bleiben Farben | grün | grün |

### 132.8 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Toleranz Normale | 0.05 (nie begründet) | 0.00674 (Validator) |
| Grauton `(0.6,0.6,0.6)` | wurde Normale | bleibt Farbe |
| 45°-Normale | war Normale | bleibt Normale |
| `(1.008,0,0)` | (nach 132-Anlauf) Farbe | Normale, normiert |
| unvermeidbare Grenze | – | `(0.58,…)`: Abstand 0,0046 |
| JS-Tests | 216 | 219 |

## 133. Ein Skelett mit 100 Knochen

Kapitel 132 hat eine Toleranz auf den Validator-Wert gebracht. Der nächste
Kandidat stand eine Funktion weiter: `hasJointShape`, mit der Zeile

```js
if (v < 0 || v > 64 || ...) return false;
```

### 133.1 Eine Zahl, die nichts über den Typ sagt

Die KDoc begründet sie:

> kleine, nicht-negative Ganzzahlen: Knochen-Indizes zählen von 0 aufwärts,
> selten über ein paar Dutzend.

„Selten über ein paar Dutzend" ist keine Grenze, sondern ein Gefühl. Der
Typ sagt, wie weit der Wertebereich reicht: `UNSIGNED_BYTE` trägt jeden
Index bis 255. Wie groß ein Modell ist, weiß der Puffer nicht.

### 133.2 Gemessen

JOINTS_0 als UBYTE, WEIGHTS_0 daneben — wie ein echtes Rig:

| Indizes | gelesen als | skinningDropped |
|---|---|---|
| `0,1,2,3` | Knochen ✓ | 1 |
| `60,61,62,63` | Knochen ✓ | 1 |
| **`100,101,102,103`** | **Farbe `[100,101,102,103]`** ✗ | **0** |
| **`250,251,252,253`** | **Farbe `[250,251,252,253]`** ✗ | **0** |

Ein Rig mit 100 Knochen ist bei einer Figur nichts Besonderes. Die
Knochen-Indizes wurden als Vertexfarbe geschrieben — das Modell leuchtet in
Grautönen —, und die Meldung behauptete, es sei nichts verloren.

### 133.3 Die naheliegende Antwort ist falsch

Die Grenze einfach auf 255 zu setzen (der Wertebereich von UNSIGNED_BYTE)
macht das Tor in die andere Richtung auf. Eine Vertexfarbe als UBYTE ist
ebenfalls ein VEC4 mit Werten in 0..255:

```
Farbe (255,128,64,255) — ein normales Orange als UBYTE
```

Mit einer Grenze von 255 ist das ein gültiges JOINTS_0. Das Modell verlöre
seine Farbe und bekäme eine erfundene Knochenmeldung — derselbe Fehler wie
in Kapitel 131, nur mit den Rollen vertauscht.

### 133.4 Was tatsächlich trennt

Dieselbe Regel, die Kapitel 131 für WEIGHTS_0 eingeführt hat, in der
Gegenrichtung: glTF verlangt JOINTS_0 und WEIGHTS_0 **immer zusammen**.

> When a node references a skin, its mesh's primitives must contain
> JOINTS_0 and WEIGHTS_0 vertex attributes.

Ein Knochen-Index ohne Gewicht ist keiner. Diese Information liegt im
Puffer, sie wurde nur nicht befragt (`hasJointShape` bekam sie nie zu
sehen).

### 133.5 Der Fix

Zwei Änderungen, die zusammengehören:

```js
var maxIdx = info.bytes === 1 ? 255 : (info.bytes === 2 ? 65535 : 4294967295);
...
return hatWeightKandidat === true;
```

Die Grenze kommt jetzt aus dem Typ statt aus einer Zahl. Und die
Paar-Regel entscheidet, ob es überhaupt ein Knochen-Index sein kann.

`hasJointShape` bekommt dafür einen dritten Parameter; alle vier
Aufrufstellen ermitteln ihn vorab über `hasWeightShape`. Das ist derselbe
Bau wie in Kapitel 131, nur spiegelverkehrt — und die beiden Regeln greifen
jetzt in beide Richtungen:

| Layout | ohne Partner | mit Partner |
|---|---|---|
| VEC4 Ganzzahlen | Farbe | JOINTS_0 |
| VEC4 Summe 1 | Farbe | WEIGHTS_0 |

### 133.6 Ein Test musste mit

`JOINTS_0 wird nicht als Vertexfarbe gelesen` sendete JOINTS ohne WEIGHTS —
eine Kombination, die glTF nicht erzeugt. Er sendet nun das Paar, und weil
nun beide Attribute verworfen werden, zählt der Zähler 2 statt 1. Das ist
die Festlegung aus Kapitel 131.

### 133.7 Gegenprobe

| Prüfung | ohne Fix | mit Fix |
|---|---|---|
| Rig mit 100 Knochen erkannt | **rot** | grün |
| 65 (knapp über der alten Grenze) erkannt | **rot** | grün |
| UBYTE-Farbe ohne WEIGHTS bleibt Farbe | grün | grün |
| UBYTE-Farbe `(123,45,67,89)` bleibt Farbe | grün | grün |

### 133.8 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Obergrenze für Indizes | 64 (geraten) | Typ: 255 / 65535 |
| Rig mit 100 Knochen | wurde Farbe | wird erkannt |
| UBYTE-Farbe | blieb Farbe | bleibt Farbe (Paar-Regel) |
| Regelrichtung | nur WEIGHTS→JOINTS | beide Richtungen |
| JS-Tests | 219 | 222 |

## 134. Ein Viertel der Normalen war kaputt

Kapitel 132 und 133 haben zwei Zahlen auf ihren echten Bezug gebracht. In
`hasNormalShape` standen danach noch drei Schwellen, die nie begründet
wurden:

```js
if (unitCount > total * 0.8) return true;
if (ausserhalb01 > total * 0.2) return true;
return negCount > total * 0.2;
```

Die 0,8 heißt „80 % der Werte müssen Einheitsvektoren sein". Die Frage
dieses Kapitels war, was mit den anderen 20 % passiert.

### 134.1 Gemessen

Eine flache Szene — nur Normalen nach oben `(0,0,1)` — mit degenerierten
Normalen `(0,0,0)` dazwischen. Solche Werte schreibt Blender bei
degenerierten Dreiecken; sie sind ein belegter Fall, kein Konstrukt.

| degeneriert | normals | colors |
|---|---|---|
| 0 % (60/0) | ja | nein |
| 10 % (54/6) | ja | nein |
| 15 % (51/9) | ja | nein |
| **25 % (45/15)** | **nein** | **ja** |
| **50 % (30/30)** | **nein** | **ja** |

Bei einem Viertel degenerierter Normalen gehen **45 gültige Normalen**
verloren, und das Modell bekommt eine erfundene Vertexfarbe — die
`(0,0,0)`-Werte und die `(0,0,1)`-Werte zusammen als RGB gelesen.

Der Auslöser ist ein Sonderfall: `(0,0,0)` hat die Länge 0 und ist damit
kein Einheitsvektor. Es stimmt also **gegen** „Normale" — obwohl es
überhaupt keine Information enthält.

### 134.2 Warum der Nullvektor nicht mitstimmen darf

Ein Nullvektor kann alles sein:

- als Farbe gelesen: reines Schwarz — ein plausibler Farbwert,
- als Normale gelesen: eine degenerierte Normale, wie sie echte Exporter
  schreiben,
- als Tangente gelesen: keine Richtung.

Er sagt nichts darüber, **was das Attribut ist**. Ihn als Gegenstimme zu
zählen heißt, die Entscheidung von einem Wert abhängig zu machen, der keine
Auskunft gibt.

### 134.3 Der Fix

Nullvektoren werden aus der Abstimmung genommen:

```js
if (len > 1e-6) {
  stimmen++;
  if (Math.abs(len - 1) <= UNIT_LENGTH_TOLERANCE_VEC3) unitCount++;
  if (x > 1 || y > 1 || z > 1) ausserhalb01++;
}
```

Die Schwellen beziehen sich jetzt auf `stimmen` statt auf `total`. Enthält
ein Attribut ausschließlich Nullvektoren, gibt es keine einzige Stimme —
dann ist es keine Normale.

Die Nullvektoren verschwinden damit nicht still: Kapitel 112 zählt sie
bereits als `zeroNormals`, und der Zähler bleibt richtig (gemessen:
15 degenerierte Werte ergeben `zeroNormals: 15`).

### 134.4 Was sich nicht ändert

Die Gegenprobe, damit der Fix nicht blind macht: Farben dürfen nicht zu
Normalen werden, nur weil Nullen aus der Abstimmung fallen.

| Werte | normals | colors |
|---|---|---|
| 30 × `(0,0,1)` + 30 × `(0.2,0.4,0.6)` | nein | ja |
| 30 × `(0,0,1)` + 30 × `(0.5,0.5,0.5)` | nein | ja |
| 30 × `(0.2,0.4,0.6)` + 30 × `(0,0,0)` | nein | ja |
| nur `(0.5,0.5,0.5)` | nein | ja |

Die dritte Zeile ist die wichtige: Die Nullen verschwinden aus der
Abstimmung, aber die 30 echten Farben entscheiden weiterhin für „Farbe".

### 134.5 Gegenprobe

| Prüfung | ohne Fix | mit Fix |
|---|---|---|
| flache Szene mit 25 % degenerierten | **rot** | grün |
| flache Szene mit 50 % degenerierten | **rot** | grün |
| `zeroNormals` zählt die Nullen | grün | grün |
| Farben + Nullen bleiben Farben | grün | grün |
| nur Nullvektoren: keine Normale | grün | grün |

### 134.6 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Bezugsgröße der Schwellen | alle Werte | nur die mit Information |
| 25 % degenerierte Normalen | ganze Szene wurde Farbe | Normale bleibt |
| Nullvektoren | stimmten mit | zählen nicht, werden gezählt |
| `zeroNormals` | 15 | 15 (unverändert) |
| JS-Tests | 222 | 225 |

## 135. Kleidungsstücke, die halb geskinnt sind

Kapitel 134 hat einen Nullvektor aus einer Abstimmung genommen. Die
Begründung war allgemein: Ein Wert ohne Information darf nicht mitstimmen.
Dieses Kapitel hat die nächste Funktion mit derselben Bauform geprüft —
`hasWeightShape`:

```js
return sumCount > total * 0.8 && negCount === 0 && hasJointSibling === true;
```

### 135.1 Was die Spezifikation über Nullgewichte sagt

Der Khronos-Validator formuliert es in seiner Prüfung ausdrücklich:

> … or sum more than 1e-5 from 1 (a vertex whose four weights are all zero
> **is allowed**)

Ein Vertex ohne Knochenbindung ist also gültig. In der Praxis kommt er
vor: Requisiten, die an einem Knochen hängen, Kleidungsstücke, die nur
teilweise geskinnt sind, Ränder von Modellen.

Für die Abstimmung heißt das dasselbe wie in Kapitel 134: `(0,0,0,0)`
summiert sich zu 0, nicht zu 1 — es stimmt **gegen** „Gewichte", obwohl es
nichts darüber aussagt.

### 135.2 Gemessen

WEIGHTS_0 `(1,0,0,0)` mit JOINTS_0 daneben, ein Teil der Vertices `(0,0,0,0)`:

| ungebunden | colors | skinningDropped |
|---|---|---|
| 0 % (60/0) | nein | 2 |
| 10 % (54/6) | nein | 2 |
| 15 % (51/9) | nein | 2 |
| **25 % (45/15)** | **ja** | **0** |
| **50 % (30/30)** | **ja** | **0** |

Ab einem Viertel ungebundener Vertices wurden aus den Gewichten
Vertexfarben (`[1,0,0,0]` — das Modell wird rot), und die Meldung
behauptete, es sei nichts verloren.

### 135.3 Der Fix

Dieselbe Form wie in Kapitel 134:

```js
if (a !== 0 || b !== 0 || c !== 0 || d !== 0) {
  stimmen++;
  if (Math.abs(a + b + c + d - 1) < 0.01) sumCount++;
}
...
if (stimmen === 0) return false;
return sumCount > stimmen * 0.8 && ...;
```

Ein WEIGHTS_0 aus lauter Nullen hat keine Stimme und ist kein
Gewichts-Attribut.

### 135.4 Ein Fehler im Testaufbau, der etwas lehrte

Der erste Anlauf der Gegenprobe schlug fehl — aber nicht wegen des Fixes.
Der Test legte eine Farbe `(0.2,0.4,0.6,1)` **und** ein JOINTS_0 in
denselben Puffer. Damit war es nach der Paar-Regel aus Kapitel 131/133 ein
Gewichts-Layout: Ein Knochen-Index lag daneben, also wurde das VEC4 als
WEIGHTS_0 geprüft. Die 30 Nullvektoren stimmten nicht mehr mit, die 30
Farben auch nicht (Summe 2.2) — das Attribut fiel durch und wurde als
Farbe gelesen, aber mit den **Nullen** als Werten.

Der Test prüfte also nicht, was er zu prüfen glaubte. Ohne JOINTS_0 bleibt
die Farbe Farbe (gemessen für 60, 45 und 30 Farbwerte). Die Lehre ist
dieselbe wie in Kapitel 130: Ein Testaufbau kann eine andere Regel treffen
als die, die man untersuchen will.

### 135.5 Gegenprobe

| Prüfung | ohne Fix | mit Fix |
|---|---|---|
| 25 % / 50 % ungebundene Vertices | **rot** | grün |
| 10 % / 15 % ungebundene Vertices | grün | grün |
| Farbe ohne JOINTS bleibt Farbe | grün | grün |
| Farbe mit Nullen daneben | grün | grün |

### 135.6 Was offen bleibt

`hasWeightShape` benutzt weiterhin `negCount === 0` — ein einziges
negatives Gewicht macht das ganze Attribut zur Farbe. Ob das richtig ist,
wäre die nächste Frage; glTF verbietet negative Gewichte, aber die
Behandlung eines einzelnen Ausreißers ist eine andere Entscheidung als die
Erkennung des Attributs.

### 135.7 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Bezugsgröße | alle Werte | nur die mit Information |
| 25 % ungebundene Vertices | ganze Einheit wurde Farbe | Gewichte bleiben |
| Nullgewichte | stimmten mit | zählen nicht |
| `negCount === 0` | ungeprüft | offen, benannt |
| JS-Tests | 225 | 228 |

## 136. Ein Ausreißer unter sechzig

Kapitel 135 hat am Ende die nächste Frage benannt, statt sie zu beantworten:
`negCount === 0` in `hasWeightShape`. Dieses Kapitel beantwortet sie.

### 136.1 Ein Veto unter Mehrheiten

Die Bedingungen der Funktion, nebeneinandergestellt:

```js
sumCount > stimmen * 0.8     // Mehrheit: 80 % der Stimmen
negCount === 0               // Veto: nicht EIN negativer Wert
hasJointSibling === true     // Paar-Regel
```

Zwei davon sind Mehrheitsentscheidungen über die vorliegenden Werte. Die
dritte ist ein Veto mit einer anderen Bezugsgröße (alle Werte, nicht nur
die, die überhaupt etwas aussagen).

### 136.2 Gemessen

WEIGHTS_0 `(1,0,0,0)` mit JOINTS_0, 60 Vertices, ein Teil davon mit einem
negativen Wert (`(-0.25, 1.25, 0, 0)` — Summe 1, aber ungültig):

| negativ | colors | skinningDropped |
|---|---|---|
| 0 | nein | 2 |
| **1 Vertex (59/1)** | **ja** | **0** |
| 3 Vertices (57/3) | ja | 0 |
| 15 Vertices (45/15) | ja | 0 |

Ein einzelner Ausreißer unter sechzig kippt das gesamte Attribut. **59
gültige Gewichte** werden zu einer Vertexfarbe, und die Meldung behauptet,
es sei nichts verloren.

### 136.3 Was der Validator sagt — und was daraus folgt

Negative Gewichte kommen vor; der Validator hat eine eigene Prüfung dafür:

> Weights must be non-negative (`ACCESSOR_WEIGHTS_NEGATIVE` error)

Der Satz taugt aber nicht als Erkennungsregel: Eine **ungültige** Datei
ändert nicht, **was** ein Attribut ist. Ein Gewichts-Attribut mit einem
negativen Wert bleibt ein Gewichts-Attribut — es ist nur ein kaputtes.

Das ist derselbe Unterschied, den Kapitel 132 bei den Normalen benutzt hat:
`(1.008, 0, 0)` ist eine ungültige Normale und trotzdem eine Normale. Die
Erkennung fragt nach der Art, die Gültigkeitsprüfung nach dem Wert.

### 136.4 Die Zeile trug nichts

Vor dem Umbau die Gegenprobe: Was passiert, wenn `negCount === 0` einfach
entfällt?

```
# pass 228
# fail 0
```

**Kein einziger Test** hing an der Bedingung. Sie war nicht nur falsch,
sondern auch unwirksam für alles, was geprüft wurde — ein Veto, das nie
zum Tragen kam, außer bei dem Fall, den es kaputt machte.

Der Grund: Farben mit negativen Anteilen haben eine Summe ungleich 1 und
werden schon durch `sumCount` ausgeschlossen. Das Veto war ein Zufalls-
treffer, der nur bei Werten mit Summe 1 wirkte — und dort genau das
Richtige verhinderte.

### 136.5 Gegenprobe

| Werte (mit JOINTS_0 daneben) | Summe | Ergebnis |
|---|---|---|
| `(-0.2, 1.0, 0.4, 0.5)` | 1.7 | Farbe ✓ |
| `(-0.5, 1.5, 0.5, 0.5)` | 2.0 | Farbe ✓ |
| `(-0.25, 1.25, 0, 0)` | 1.0 | **nicht trennbar** |

Die dritte Zeile ist die ehrliche Grenze: Summe 1, negatives Vorzeichen,
JOINTS daneben — von einem Gewicht nicht zu unterscheiden. Diese Grenze gab
es vorher auch; das Veto traf sie zufällig, aber es traf auch 59 gültige
Gewichte daneben.

### 136.6 Was sich ändert und was nicht

`negCount` wird in `hasWeightShape` nicht mehr gebraucht und ist dort
entfernt. In `hasNormalShape` bleibt es: Dort ist es die letzte
Unterscheidung für Werte ohne negatives Vorzeichen, und es wird von Tests
getragen.

| Prüfung | ohne Fix | mit Fix |
|---|---|---|
| 1 / 3 / 15 negative Werte unter 60 | **rot** | grün |
| negative Werte mit Summe ≠ 1 bleiben Farben | grün | grün |
| Grenze `(-0.25,1.25,0,0)`: kein NaN | grün | grün |

### 136.7 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Bedingung | Veto über alle Werte | Mehrheit über die Stimmen |
| 1 Ausreißer unter 60 | kippte das Attribut | wird ignoriert |
| Traglast der Zeile | 0 Tests | – |
| `negCount` in `hasWeightShape` | ja | entfernt |
| JS-Tests | 228 | 231 |

## 137. Die dritte Funktion mit demselben Fehler

Kapitel 134 hat bei den Normalen entdeckt, dass der Nullvektor aus einer
Abstimmung herausgehört. Kapitel 135 hat dieselbe Regel auf die Gewichte
übertragen. Dieses Kapitel prüft die dritte Funktion der Familie —
`hasTangentShape` — und findet dort **denselben Fehler zum dritten Mal**.

### 137.1 Der Befund

```js
var total = values.length / 4;
for (var i = 0; i < total; i++) {
  ...
}
return signCount > total * 0.8 && unitCount > total * 0.8;
```

`total` zählt **alle** Werte, auch `(0,0,0,0)`. Gemessen, TANGENT
`(0.8,0.6,0,1)`, der Rest `(0,0,0,0)`:

| Tangenten | tangents | colors |
|---|---|---|
| 60/60 | JA | nein |
| 54/60 (90 %) | JA | nein |
| **48/60 (80 %)** | **nein** | **JA** |
| 42/60 (70 %) | nein | JA |
| 36/60 (60 %) | nein | JA |

Die Grenze liegt exakt bei **49/60**: Zwölf Nullvektoren unter sechzig
genügen, um aus dem Attribut eine Vertexfarbe zu machen. Die Normal Map
hat dann keine Tangente mehr, und das Modell bekommt eine Fläche in der
Farbe des Tangens.

### 137.2 Warum ein Vertex ohne Tangente kein Gegenbeispiel ist

Dieselbe Überlegung wie in 134 und 135, nur zum dritten Mal:

> Ein Vertex ohne Tangente ist ein Vertex, für den die Engine keine
> Richtung berechnet hat. Er sagt nichts darüber, ob das Attribut
> **Tangenten sind** — er sagt nur, dass diese Zeile fehlt.

Der Nullvektor ist der einzige Wert, bei dem das Vorhandensein des
Attributs und die Aussage des Werts auseinanderfallen. Er darf darum
weder für noch gegen „Tangente“ stimmen.

### 137.3 Was der Fix nicht ändert

Die Bedingungen selbst bleiben:

```js
signCount > stimmen * 0.8 && unitCount > stimmen * 0.8
```

`signCount` (w nahe ±1) und `unitCount` (xyz ist Einheitsvektor) sind die
Merkmale, die Kapitel 130 als richtig erwiesen hat. Geändert wird nur die
Bezugsgröße: die Zahl der Werte, die überhaupt etwas aussagen.

| | vorher | jetzt |
|---|---|---|
| Bezugsgröße | `total` (alle Werte) | `stimmen` (ohne Nullvektoren) |
| 48/60 Tangenten | Farbe | Tangente |
| 36/60 Tangenten | Farbe | Tangente |
| nur Nullvektoren | — | keine Tangente (ausgesprochen) |

### 137.4 Gegenprobe

| Werte (VEC4) | tangents | colors |
|---|---|---|
| Farbe `(0.2,0.4,0.6,1)` × 60 | nein | **JA** |
| Farbe 48×, 12× Nullen | nein | **JA** |
| Farbe 30×, 30× Nullen | nein | **JA** |
| `(0.3,0.3,0.3,0.1)` × 60 | nein | **JA** |
| nur `(0,0,0,0)` | nein | — |

Der Nullfilter macht keine Farbe zur Tangente: Eine Farbe ist kein
Einheitsvektor und hat kein `w` von ±1. Sie fällt durch beide
Bedingungen, unabhängig davon, wie viele Nullen daneben liegen.

### 137.5 Der gemeinsame Nenner

Drei Kapitel, drei Funktionen, ein Fehler:

| Kapitel | Funktion | Bezugsgröße war | ist |
|---|---|---|---|
| 134 | `hasNormalShape` | `total` | `stimmen` |
| 135 | `hasWeightShape` | `total` | `stimmen` |
| **137** | **`hasTangentShape`** | **`total`** | **`stimmen`** |

Dass es dreimal derselbe Fehler war, ist der eigentliche Befund. Die
Funktionen sind Kopien voneinander, und die Kopie hat den Fehler
mitgetragen. `hasJointShape` (Kapitel 133) hatte ihn nicht, weil sie ihn
über den **Typ** entscheidet und nicht über Werte.

### 137.6 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| 48/60 Tangenten | Farbe | Tangente |
| Grenze | 49/60 | keine (bis 1/60) |
| Farben mit Nullen daneben | Farbe | Farbe |
| JS-Tests | 231 | 234 |

## 138. Eine Grenze über alle, geprüft unter einem Lock für einen

Kapitel 137 hat die JS-Seite abgeschlossen. Dieses Kapitel wechselt auf die
Kotlin-Seite, in den Chunk-Kanal von `SceneExportStore` — den Pfad, über den
jeder Szene-Export läuft.

### 138.1 Der Aufbau

`append` prüfte die Grenzen **zweimal**:

```kotlin
run {                                   // ungesperrt
    val zuGross = jobLimitBytes > 0 && geschrieben + bytes.size > jobLimitBytes
    val gesamtZuGross = totalLimitBytes > 0 && andere + geschrieben + bytes.size > totalLimitBytes
    if (zuGross || gesamtZuGross) {
        job.failureReason = if (zuGross) TOO_LARGE else TOTAL_TOO_LARGE   // richtig
        return true
    }
}
synchronized(job) {                     // gesperrt
    val jobLimitHit = ... next > jobLimitBytes
    val totalLimitHit = ... (others + next) > totalLimitBytes
    if (jobLimitHit || totalLimitHit) {
        job.failureReason = TOO_LARGE   // <-- immer
        return true
    }
}
```

Die beiden Blöcke prüfen **dieselben Bedingungen**. Über 74240 Kombinationen
aus `written`/`size`/`andere`/`jobLimit`/`totalLimit` verglichen, liefern sie
in **14919 Fällen verschiedene Gründe** — immer dann, wenn die Gesamtgrenze
greift und die Grenze je Export nicht.

### 138.2 Warum das im Betrieb auffiel und nicht im Test

Die erste Prüfung kehrt bei einem Treffer sofort zurück. Im Einzelthread ist
die zweite damit **unerreichbar** — sie kann nur greifen, wenn sich zwischen
den beiden Blöcken ein Wert geändert hat. Genau deshalb waren alle Tests
grün: Sie liefen einthreadig, und einthreadig kommen die beiden Blöcke nie
zu verschiedenen Ergebnissen.

Der Fehler ist also nicht „der Grund ist falsch", sondern **„der zweite Block
existiert für einen Fall, den es ohne Nebenläufigkeit nicht gibt"**. Das ist
der Hinweis, dem dieses Kapitel gefolgt ist.

### 138.3 Der eigentliche Befund

Wenn der zweite Block nur unter Nebenläufigkeit greift, dann muss man
fragen, **was** er schützt. Er läuft unter `synchronized(job)` — einem Lock
**je Auftrag**. Die Gesamtgrenze summiert aber über `totalWrittenBytes()`,
also über **alle** Aufträge, und diese Summe liest niemand unter einem
gemeinsamen Lock.

Gemessen mit zwei Threads, die sich vor dem Anmelden treffen (Rendezvous),
je 60 Bytes, Gesamtgrenze 100, 300 Durchläufe:

| Fassung | Grenze überschritten | falscher Grund |
|---|---|---|
| Lock je Auftrag (vorher) | **299 / 300** | 0 |
| ein Lock über alle (nachher) | **0 / 300** | 0 |

Zwei Exports, die gleichzeitig anmelden, sahen beide `andere = 0` und
schrieben beide. Die Gesamtgrenze galt damit nur je Auftrag — also gar
nicht. Bei 512 MB je Export und 1 GB gesamt konnten zwei Exporte 1 GB
schreiben, ohne dass eine der beiden Grenzen anschlug; genau der Fall, für
den die Gesamtgrenze eingeführt wurde.

### 138.4 Der Umbau

Eine Prüfung, an einer Stelle, mit einem Grund — und unter **zwei** Locks in
fester Reihenfolge:

```kotlin
synchronized(job) {          // aussen: dieser Auftrag
    if (job.failed) return true
    synchronized(totalLock) { // innen: die Summe über alle
        ...
        job.failureReason = if (jobLimitHit) TOO_LARGE else TOTAL_TOO_LARGE
    }
}
```

Die Sperrreihenfolge ist überall dieselbe (erst Auftrag, dann Summe), und
`totalLock` wird von keiner anderen Stelle genommen — ein Verklemmen ist
damit ausgeschlossen. Prüfung und Buchführung (`job.written = next`) liegen
im selben kritischen Abschnitt, sonst wäre die Summe zwischen Rechnung und
Eintrag wieder veraltet.

### 138.5 Was der Grund jetzt bedeutet

| Fall | vorher | jetzt |
|---|---|---|
| nur Gesamtgrenze greift | `TOO_LARGE` (Meldung: 512 MB) | `TOTAL_TOO_LARGE` (1 GB) |
| beide greifen | `TOO_LARGE` | `TOO_LARGE` |
| nur Grenze je Export | `TOO_LARGE` | `TOO_LARGE` |
| zwei Exports gleichzeitig | beide schreiben | einer wird abgewiesen |

Wenn beide greifen, gewinnt die Grenze je Export — das ist die genauere
Auskunft: Der Nutzer muss diesen einen Export verkleinern, nicht Speicher
freiräumen.

### 138.6 Gegenprobe

Der neue Nebenläufigkeitstest ist mit dem alten Code rot: 299 von 300
Durchläufen überschritten die Grenze. Mit dem Umbau 0 von 300.

Die drei sequenziellen Tests (Gesamtgrenze, Grenze je Export, kein
Weiterwachsen nach Abbruch) sind mit **beiden** Fassungen grün. Sie stehen
als Regressionsschutz im Code und sind ausdrücklich **kein** Beleg für die
Änderung — ein Test, der vorher und nachher grün ist, beweist nichts.

### 138.7 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Grenzprüfungen in `append` | 2 (gleiche Bedingungen) | 1 |
| Lock für die Gesamtgrenze | je Auftrag | über alle |
| Überschreitung bei 2 Threads | 299/300 | 0/300 |
| Grund bei nur-Gesamt | `TOO_LARGE` | `TOTAL_TOO_LARGE` |
| Kotlin-Tests | 837 | 841 |

## 139. Die Prüfung bewachte die falsche Tür

Kapitel 138 hat den Chunk-Kanal aufgeräumt. Dieses Kapitel nimmt die zweite
vertagte Stelle: die Grant-Verwaltung in `JsBridge.kt`. Sie entscheidet, ob
eine Seite die Dekoder-Dateien der App bekommen darf.

### 139.1 Der Aufbau

`BridgeTrust` ist sauber und gut getestet:

```kotlin
fun mayAccessAppAssets(pageUrl: String, grantOffen: Boolean): Boolean {
    if (!grantOffen) return false
    return NetworkModelFilter.isWebUrl(pageUrl)
}
```

Der Kommentar nennt den Zweck unmissverständlich:

> Vorher hätte jede Seite die ~770 KB Dekoder-Dateien auslesen können.
> Lösung: Die Decoder werden **nur** an Seiten ausgeliefert, die im selben
> Aufruf eine Entpack-Anfrage ausgelöst haben.

Sechs Tests stehen dahinter, inklusive eines Nebenläufigkeitstests für
`takeGrant`. Die Logik ist nicht das Problem. Der **Anschluss** ist es.

### 139.2 Wo die Prüfung hängt

`mayAccessDecoderAssets()` wird an genau einer Stelle aufgerufen:

```
JsBridge.kt:596      fun getDecoderAsset(name: String): String
```

Der Kommentar im Skript sagt, dass diese Methode der Weg ist:

```js
 *   1. ThreeDBridge.getDecoderAsset("draco"|"basis") liefert die
 *      Decoder-Dateien als Base64 (die App liest sie aus ihren Assets).
 *   2. Daraus werden Blob-URLs gebaut — kein Netzwerkzugriff nötig.
```

Gemessen im Skript:

```
grep -rn "getDecoderAsset" app/src/main/assets/
  decode_glb.js:9:  *   1. ThreeDBridge.getDecoderAsset(...)     <- Kommentar
```

Das ist die **einzige** Fundstelle, und sie ist ein Kommentar. Der Code ruft
etwas anderes:

```js
draco: b.getDecoderPath('draco'),
basis: b.getDecoderPath('basis')
```

`getDecoderPath` liefert zwei URLs. Die Dateien dahinter holt der
WebViewClient über `shouldInterceptRequest` — aus `serveDecoderAsset`.

### 139.3 Die zweite Tür

```kotlin
private fun serveDecoderAsset(url: String): WebResourceResponse? {
    val path = url.removePrefix(JsBridge.DECODER_BASE_URL)...
    val file = path.substringAfterLast('/')
    val allowedDraco = setOf("draco_decoder.js", ...)
    ...
    val stream = appContext.assets.open(assetPath)
```

Gemessen: **kein** `mayAccess`, **kein** `BridgeTrust` in dieser Funktion. Die
einzige Grenze ist die Liste erlaubter Dateinamen — ein Schutz gegen
Pfad-Ausbruch, nicht gegen fremde Herkunft.

Damit gilt: Sobald ein Entpack-Job läuft (`appAssetGrantOpen = true`), konnte
**jede** Seite im WebView die fünf Dekoder-Dateien abrufen — auch per iframe,
auch eine fremde Anzeige. Die Prüfung, die genau das verhindern sollte,
bewachte einen Aufruf, den niemand mehr machte.

### 139.4 Ein erster Anlauf, der nichts bewies

Der naheliegende Test wäre gewesen: „das Skript darf `getDecoderAsset` nicht
aufrufen". Er ist **wertlos** — die Fundstelle war ein Kommentar, kein
Aufruf. Der Test wäre vorher und nachher grün gewesen, weil er ein Wort
prüfte, das nur in einer Beschreibung stand.

Der Test, der etwas beweist, liest den Quelltext der **Auslieferung** und
verlangt die Prüfung dort, wo die Bytes das Haus verlassen — und zwar **vor**
dem Öffnen der Datei:

```kotlin
val pruefung = rumpf.indexOf("mayAccessDecoder")
val oeffnen = rumpf.indexOf("assets.open")
assertTrue(pruefung in 1 until oeffnen)
```

Gegenprobe: Ohne die eingefügte Zeile ist `pruefung = -1`, der Test rot.
Mit ihr steht sie vor `assets.open` — grün.

### 139.5 Der Fix

Eine Zeile am richtigen Ort, plus eine öffentliche Fassade:

```kotlin
// JsBridge
fun mayAccessDecoderFiles(): Boolean = mayAccessDecoderAssets()

// ExtractorWebViewClient, serveDecoderAsset
if (!bridge.mayAccessDecoderFiles()) return null
```

Der Name ist absichtlich ein anderer als `mayAccessDecoderAssets`: Die alte
Methode liefert Base64 über die Brücke, die neue liefert Bytes über HTTP. Beide
gehen durch dieselbe Prüfung und dasselbe Kontingent — das ist der Punkt.

Der alte Brückenweg bleibt bestehen. Er wird nicht mehr benutzt, ist aber
weiterhin geschützt; ihn zu entfernen wäre eine eigene Entscheidung
(Hooks, ältere Skripte) und gehört nicht in dieses Kapitel.

### 139.6 Der veraltete Kommentar

Der Kopf von `decode_glb.js` beschrieb einen Ablauf, den es nicht mehr gab:

| | Kommentar sagte | Code tat |
|---|---|---|
| Schritt 1 | `getDecoderAsset` liefert Base64 | `getDecoderPath` liefert URLs |
| Schritt 2 | Blob-URLs, kein Netz | HTTP über `shouldInterceptRequest` |

Das ist derselbe Fehlertyp wie der Befund selbst: Eine Beschreibung, die
niemand nachgezogen hat, und ein Schutz, der an der beschriebenen statt an der
benutzten Tür stand. Beides ist jetzt nachgezogen.

### 139.7 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| `serveDecoderAsset` prüft Herkunft | nein | ja |
| `decode_glb.js`-Kopf beschreibt den echten Weg | nein | ja |
| Kontingent gilt für beide Wege | nur Brücke | Brücke + HTTP |
| Kotlin-Tests | 841 | 843 |

## 140. Der Domainname ist kein Pfad

Kapitel 139 hat die Dekoder-Auslieferung geschlossen. Dieses Kapitel nimmt
sich `ExtractorWebViewClient.kt` vollständig vor — und landet nicht dort,
sondern in der Funktion, die entscheidet, was überhaupt gemeldet wird.

### 140.1 Der Befund

```kotlin
private val MODEL_PATH_HINTS = listOf("model", "mesh", "asset", "3d", "geometry", "scene")

fun looksLikeModelPath(url: String): Boolean {
    val clean = url.substringBefore('?').substringBefore('#').lowercase()
    return MODEL_PATH_HINTS.any { clean.contains(it) }
}
```

`contains` läuft über die **ganze URL** — Schema und Domain eingeschlossen.
Der Kommentar sagt „Pfad enthält Modell-Begriffe (z. B. /models/shoe)", der
Code prüft aber viel mehr als den Pfad. Mit `"3d"` in der Liste:

| URL | gemeldet | warum |
|---|---|---|
| `https://cdn.3dsecure.io/auth/session/abc` | **ja** | „3d" im Domainnamen |
| `https://www.3dhubs.com/quote/step2` | **ja** | „3d" im Domainnamen |
| `https://x.com/v3d/api` | **ja** | „3d" in `v3d` |
| `https://a.com/3dscanner/ping` | **ja** | „3d" als Wortanfang |

Die Domain sagt nichts darüber, was der Pfad ausliefert. Bei „Alle
speichern" wurden diese Adressen als Modellkandidaten gemeldet, base64-kodiert
an die App geschickt und dort verworfen — der Nutzer bekam die Meldung „kein
Modell" für eine Sitzungs-Anfrage.

### 140.2 Dieselbe Prüfung, zweimal

Die Heuristik steht in **zwei** Fassungen, die gleich antworten sollen:

```
ModelDetector.kt   MODEL_PATH_HINTS.any { clean.contains(it) }
hooks.js           /(model|mesh|asset|3d|geometry|scene)/i.test(clean)
```

Der Befund betrifft beide. Eine Korrektur nur auf einer Seite hätte die
beiden auseinanderlaufen lassen — das Skript hätte Kandidaten gemeldet, die
die App danach ablehnt.

### 140.3 Der Fix

Der Begriff muss ein **eigenes Pfadsegment** sein, und die Domain zählt nicht:

```kotlin
private val MODEL_PATH_SEGMENTS = setOf(
    "model", "models", "mesh", "meshes", "asset", "assets",
    "3d", "geometry", "scene", "scenes"
)

fun looksLikeModelPath(url: String): Boolean {
    val ohneSchema = clean.substringAfter("://", clean)
    val pfad = if (ohneSchema != clean) ohneSchema.substringAfter('/', "") else ohneSchema
    return pfad.split('/').any { it.isNotEmpty() && MODEL_PATH_SEGMENTS.contains(it) }
}
```

Die beiden Fälle, für die die Heuristik gebaut wurde, bleiben erhalten —
ihre Begriffe **sind** Segmente:

| URL | Segment | gemeldet |
|---|---|---|
| `https://api.example.com/api/asset/7f3a` | `asset` | ja |
| `https://a.com/models/abc123` | `models` | ja |
| `https://a.com/assets-old/logo` | – (`assets-old` ≠ `assets`) | nein |

### 140.4 Der Beleg, dass es eine Verengung ist

Eine Verengung darf an den Rändern nichts verlieren, was sie vorher nicht
schon verworfen hat. Geprüft über 726 erzeugte Kombinationen aus sechs Domains
und je zwei Pfadsegmenten:

```
Faelle, in denen die Segmentprüfung MEHR meldet als `contains`: 0
```

Für jede geprüfte URL gilt also `segment(url) ⇒ contains(url)`. Die neue
Prüfung meldet immer eine **Teilmenge** — kein Fall kann verloren gehen, den
die alte Prüfung gefunden hätte.

### 140.5 Der Inhaltsschutz hielt das Gröbste ab

Wichtig für die Einordnung: Ein Fehltreffer landete **nicht** in der
Bibliothek. `ModelVerdict.check` prüft die Bytes, bevor gespeichert wird, und
`sniffFormat` läuft vor der MIME-Angabe. Der Schaden war die Meldung und die
übertragenen Bytes — nicht ein falscher Eintrag.

Das ist der Unterschied zu einem echten Datenfehler, und es ist der Grund,
warum dieses Kapitel kleiner ist als Kapitel 139: Die zweite Verteidigungslinie
hat gehalten. Die erste war trotzdem falsch.

### 140.6 Gegenprobe

| Prüfung | ohne Fix | mit Fix |
|---|---|---|
| Domain mit „3d" (`3dsecure`, `3dhubs`) | gemeldet | nicht gemeldet |
| „3d" in `v3d` | gemeldet | nicht gemeldet |
| `/assets-old/logo` | gemeldet | nicht gemeldet |
| `/api/asset/7f3a` | gemeldet | gemeldet |
| `/models/abc123` | gemeldet | gemeldet |
| JS-Test 235 | **rot** | grün |
| Kotlin-Tests (neu) | **6 rot** | grün |

### 140.7 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Prüfbereich | ganze URL | nur der Pfad |
| Treffer | Teilstring | ganzes Segment |
| Fassungen | Kotlin und JS getrennt | gleichlautend |
| Kotlin-Tests | 843 | 846 |
| JS-Tests | 234 | 235 |

## 141. Ein Flag, das nie zurückfällt

Kapitel 140 hat den Pfadfilter verengt. Dieses Kapitel nimmt den Rest von
`ExtractorWebViewClient.kt` — `exportCurrentScene`, `runStage`,
`decodeCompressedGlb`. Der Befund liegt daneben, in `onPageStarted`.

### 141.1 Der Befund

```kotlin
/**
 * true, sobald hooks.js per HTML-Injektion geliefert wurde. Wenn nicht
 * (POST-Formular, Weiterleitung, komprimierte Antwort), werden die
 * Helfer nach dem Laden per evaluateJavascript nachgereicht.
 */
@Volatile
private var hooksInjectedForCurrentPage: Boolean = false
```

Der Name sagt „for current page". Gesetzt wird das Feld an einer Stelle
(`shouldInterceptRequest`, nach erfolgreicher Injektion), gelesen an einer
(`onPageFinished`). **Zurückgesetzt wird es nirgends**:

```
grep -n "hooksInjectedForCurrentPage = false"   ->  keine Treffer
```

Nach der ersten injizierten Seite steht es dauerhaft auf `true`.

### 141.2 Was daran hängt

`onPageFinished` reicht die Hooks per `evaluateJavascript` nach — genau für
die Seiten, bei denen `shouldInterceptRequest` **nicht** injiziert hat:

| Grund für fehlende Injektion | im Code |
|---|---|
| POST-Formular (jede Anmeldung) | `request.method == "GET"` |
| Weiterleitung | `fetched.code !in 200..299` |
| komprimierte Antwort | `!fetched.isHtml` |
| Fehlercode | siehe oben |

Nach dem ersten Treffer greift der Fallback auf **keiner** dieser Seiten mehr.
Die Hooks fehlen dort komplett, und „Extrahieren" findet nichts.

### 141.3 Gemessen

Modell der Zustandsmaschine, Seite 1 injiziert, danach drei Seiten ohne
Injektion:

```
https://a.example/seite1:            keine Injektion — Flag steht auf True
https://a.example/formular (POST):   keine Injektion — Flag steht auf True
https://b.example/weiterleitung:     keine Injektion — Flag steht auf True
https://c.example/modell:            keine Injektion — Flag steht auf True
```

Der Fall ist nicht exotisch: **jede** Seite, die man nach einem Login
erreicht, ist eine POST-Antwort oder eine Weiterleitung.

### 141.4 Der Fix

Die Lebensdauer ist eine eigene Entscheidung, keine Eigenschaft eines
WebView-Callbacks. Sie steht jetzt in `HookLifetime` — ohne Android, also
prüfbar, wie `HookPlacement` für den Nachbarfall (Kapitel 118):

```kotlin
private val hookLifetime = HookLifetime()
```

| Aufruf | wo | Wirkung |
|---|---|---|
| `markInjected(placed)` | `shouldInterceptRequest` | setzt die Lage (auch `false`) |
| `newPage()` | `onPageStarted` | **verwirft** die Lage der vorigen Seite |
| `needsLateInjection(jsHook)` | `onPageFinished` | Fallback nur, wenn nötig |

`markInjected(false)` ist kein Fehler, sondern der Fall aus Kapitel 118:
`HookPlacement` kann eine Seite unverändert zurückgeben, dann stecken die
Hooks **nicht** in der Seite.

### 141.5 Gegenprobe

Die alte Fassung (`newPage()` ohne Wirkung) gegen die sechs neuen Tests:

| Test | alte Fassung | neu |
|---|---|---|
| eine neue Seite verwirft die Injektion | **rot** | grün |
| der Ablauf aus dem Befund | **rot** | grün |
| nicht platzierte Injektion gilt nicht | grün | grün |
| JS-Hooks abgeschaltet | grün | grün |

Die beiden letzten sind mit beiden Fassungen grün und stehen ausdrücklich als
Regressionsschutz im Code — sie beweisen die Änderung nicht.

### 141.6 Was NICHT geändert wurde

`onPageFinished` und `doUpdateVisitedHistory` setzen `currentPageUrl` ohne die
`about:`-Sperre, die `onPageStarted` hat. Das sieht nach derselben Bauform aus,
ist aber ein anderer Fall: In der ganzen App wird keine `about:`-Seite als
Hauptdokument geladen (`grep` nach `loadUrl("about` — keine Treffer). Der
Unterschied bleibt bestehen und ist hier benannt, damit die Inkonsistenz nicht
später als neuer Befund gemeldet wird.

### 141.7 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Flag zurückgesetzt bei Seitenwechsel | nie | `onPageStarted` |
| Lebensdauer prüfbar ohne Gerät | nein | `HookLifetime` |
| Fallback nach injizierter Seite | fehlt | greift |
| Kotlin-Tests | 846 | 852 |

## 142. Eine Fehlerseite ist kein Buffer

Kapitel 141 hat `ExtractorWebViewClient.kt` abgeschlossen. Dieses Kapitel nimmt
`GltfReferences.kt` — und landet beim Nachbarn, `GltfSiblingLoader.kt`.

### 142.1 Der Aufbau

Eine `.gltf` verweist auf Geschwisterdateien (`scene.bin`, Texturen).
`GltfRepacker` bettet sie in ein GLB ein. Damit der Repacker ohne Android und
ohne Netz testbar bleibt, bekommt er nur eine Funktion:

```kotlin
fun repack(root: JsonObject, readFile: (String) -> ByteArray?): Result
```

Gebaut wird sie von `GltfSiblingLoader.reader`, geladen von `fetch`:

```kotlin
if (connection.responseCode !in 200..299) {
    null
} else {
    val bytes = connection.inputStream.use { stream -> stream.readBytes() }
    bytes.takeIf { it.size.toLong() <= MAX_FILE_BYTES }
}
```

Geprüft wird der **Statuscode**. Nicht der Inhalt.

### 142.2 Was mit Status 200 ankommt

| Fall | Status | Inhalt |
|---|---|---|
| CDN verweigert („Access denied") | **200** | HTML |
| Login-Wall | **200** | HTML |
| weiche 404 („Seite nicht gefunden") | **200** | HTML |
| S3 ohne Objekt | **200** | XML (`<Error><Code>NoSuchKey</Code>`) |

Alle vier sind bei Modell-CDNs üblich. Alle vier kamen als Buffer durch.

### 142.3 Die Folge

`GltfRepacker` bettet die Bytes als `bufferView` ins GLB ein — bei Bildern
ebenso wie bei Buffern. Das Ergebnis:

- die Datei **lässt sich öffnen** (gültiges GLB)
- die Geometrie ist Müll: Die Accessors laufen über den HTML-Text
- gemeldet wird ein **Erfolg** (`Result.Repacked`, `packedSiblings` zählt)

Der Nutzer bekommt ein Modell, das aussieht wie ein Modell und keines ist.
Das ist derselbe Schaden wie in Kapitel 139: Die Prüfung war da, sie hing
nur nicht dort, wo die Bytes das Haus verlassen.

### 142.4 Die tote Funktion

```kotlin
/** Erkennt eine HTML-Fehlerseite, die als Buffer angekommen ist. */
fun looksLikeHtml(bytes: ByteArray): Boolean =
    ModelVerdict.looksLikeHtml(bytes.copyOf(minOf(bytes.size, 256)))
```

Der Kommentar beschreibt **genau diesen Fall**. Aufgerufen wurde die Funktion
nirgends:

```
grep -rn "looksLikeHtml" app/src/main/java/ | grep -v ModelVerdict
  -> nur die Definition in GltfSiblingLoader.kt
```

Eine Wache, die gebaut und nie aufgestellt wurde.

### 142.5 Der Fix

```kotlin
val bytes = stream.readBytes()
bytes.takeIf {
    it.size.toLong() <= MAX_FILE_BYTES &&
        !isHtmlInsteadOfData(it, contentType)
}
```

Zwei Merkmale, weil keines allein reicht:

| Merkmal | Quelle | warum nötig |
|---|---|---|
| `Content-Type: text/html` | der Server sagt es | schnell, aber fälschbar |
| Inhalt beginnt mit `<` | die Bytes sagen es | Server behaupten oft `octet-stream` |

Der zweite Punkt ist der wichtige: Genau die Server, die Fehlerseiten liefern,
setzen den Content-Type oft falsch. `looksLikeHtml` prüft zusätzlich auf
`<!doctype`, `<html`, `<head`, `<body`, `<?xml` — ein echter Buffer beginnt
nie damit.

### 142.6 Gegenprobe

| Prüfung | alte Fassung | neu |
|---|---|---|
| „die Lesefunktion kennt looksLikeHtml und benutzt es" | **rot** | grün |
| `isHtmlInsteadOfData` (3 Tests) | Kompilierfehler | grün |

Der erste Test kommt **ohne** den neuen Namen aus und liest den Quelltext von
`fetch`. Er ist der eigentliche Beleg: Die alte Fassung prüfte in der Annahme
nur die Größe.

Randfälle, von `looksLikeHtml` geprüft (10 von 10):

| Eingabe | Ergebnis |
|---|---|
| `<!DOCTYPE html>`, Leerraum + `<html`, BOM + `<html`, `<?xml`, `<body>` | HTML |
| glTF-Header `glTF`, PNG-Signatur, JPEG-Signatur | kein HTML |
| `<a href=x>link</a>` | kein HTML (kein Dokument) |
| leer, nur Leerraum | kein HTML |

### 142.7 Was offen bleibt

`GltfSiblings.resolve` lässt **jedes** Schema mit `://` durch — auch
`file://`, `content://` und `ftp://`. Diese Verweise gehen ungeprüft an
`fetch`. Das ist ein eigener Befund und gehört in ein eigenes Kapitel: Er
verlangt eine Entscheidung darüber, welche Schemata überhaupt erlaubt sind,
und die ist größer als eine Zeile.

### 142.8 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Statuscode 200 mit HTML | als Buffer angenommen | verworfen |
| `looksLikeHtml` | definiert, nie gerufen | entscheidet mit |
| Content-Type geprüft | nein | ja |
| Kotlin-Tests | 852 | 856 |

## 143. Die gemeldete Zahl war zu groß

Kapitel 142 hat den Inhaltsschutz der Geschwisterdateien repariert und einen
Befund benannt: `GltfSiblings.resolve` lässt jedes Schema mit `://` durch.
Dieses Kapitel prüft ihn — und findet beim Nachmessen etwas anderes.

### 143.1 Der benannte Verdacht — und was daraus wurde

`resolve` gibt jede bereits absolute URL unverändert zurück:

```kotlin
if (SCHEME.matches(trimmed)) return trimmed   // Regex: ^[a-zA-Z][a-zA-Z0-9+.-]*://.*
```

Gemessen an fünf Angriffen gegen eine fremde `.gltf`:

| Verweis in der Datei | `resolve` gibt zurück |
|---|---|
| `file:///data/data/com.threed.app/databases/models.db` | unverändert |
| `file:///proc/self/maps` | unverändert |
| `content://com.android.providers.media.documents/x` | unverändert |
| `ftp://intern.example/x.bin` | unverändert |

**Die Lücke ist trotzdem nicht ausnutzbar** — aber aus einem zufälligen Grund:

```
GltfSiblingLoader.fetch:  (URL(url).openConnection() as HttpURLConnection)
  file://    -> FileURLConnection      -> ClassCastException
  ftp://     -> URLConnection          -> ClassCastException
  content:// -> MalformedURLException
  ... alle in catch (_: Exception) -> null
```

Der Schutz hängt an einem **Cast**, nicht an einer Absicht. Wer je
ftp-Unterstützung ergänzt oder auf `URLConnection` verallgemeinert, öffnet
die Lücke — und kein Test würde es merken.

### 143.2 Der Befund, der beim Nachmessen auftauchte

Für die Frage „welche Schemata sind erlaubt" muss man wissen, welche Verweise
überhaupt nachgeladen werden. Dabei fiel eine zweite Stelle auf:

```kotlin
// ModelRepository
val needed = references.external.map { it.uri }
onSiblingsFound?.invoke(needed.size)
```

`external` enthält **alle** nicht eingebetteten Verweise:

```kotlin
val external: List<Reference>
    get() = references.filter { it.kind != Kind.EMBEDDED }   // RELATIVE + REMOTE + UNSAFE
```

Eine **absolute** URL muss aber nicht aufgelöst werden — `resolve` gibt sie
unverändert zurück, `fetch` holt sie direkt. Sie zählt trotzdem mit.

### 143.3 Was der Nutzer sieht

Der Text existiert in beiden Sprachen:

```
"glTF erkannt — $count Begleitdateien werden geladen …"
"glTF found — loading $count companion files…"
```

Gemessen, sechs Verweisarten einzeln:

| Verweis | gemeldet | wirklich nachzuladen |
|---|---|---|
| `scene.bin` | 1 | 1 |
| `tex/base.png` | 1 | 1 |
| `/abs/x.bin` | 1 | 1 |
| `https://cdn2.example/x.bin` | 1 | **0** |
| `//cdn2.example/x.bin` | 1 | **0** |
| `file:///etc/passwd` | 1 | **0** |

**Drei von sechs Fällen** melden eine Datei, die nie geholt wird. Bei einem
Modell, das ausschließlich auf absolute URLs verweist, steht „3
Begleitdateien werden geladen" auf dem Schirm, und es passiert nichts —
danach ist die Datei trotzdem vollständig, was den Widerspruch erklärt.

### 143.4 Der Fix

Die Zählung war längst richtig implementiert — an einer Stelle, die niemand
liest:

```kotlin
/** Geschwisterdateien, die gebraucht wuerden (nur eindeutige, sortiert). */
val neededFiles: List<String>
    get() = external
        .filter { it.kind == Kind.RELATIVE || it.kind == Kind.UNSAFE }
        ...
```

`neededFiles` wird **nur in Tests** benutzt. Der Produktionscode nimmt
`external`. Jetzt gibt es eine Zahl mit demselben Filter und einem Namen, der
sagt, was sie bedeutet:

```kotlin
val loadCount: Int
    get() = external.count { it.kind == Kind.RELATIVE || it.kind == Kind.UNSAFE }
```

`ModelRepository` meldet `references.loadCount` statt `external.size`.

### 143.5 Gegenprobe

| Prüfung | alte Fassung | neu |
|---|---|---|
| „die Meldung zaehlt nur aufzuloesende Verweise" | **rot** | grün |
| `loadCount` (5 Tests) | Kompilierfehler | grün |
| 6 Verweisarten einzeln | 3 falsch | alle richtig |

Der erste Test kommt **ohne** den neuen Namen aus: Er liest den Quelltext von
`ModelRepository` und verlangt, dass die gemeldete Zahl nicht aus `external`
stammt. Gegen `git show origin/main:` nachgerechnet — rot.

### 143.6 Die Sicherheitsfrage bleibt offen

Der Schema-Befund aus 143.1 ist **nicht** behoben. Der Grund ist nicht
Faulheit: Die Entscheidung „nur http/https" wäre richtig, aber sie ändert
Verhalten in einem Fall, den ich nicht gemessen habe — eine `.gltf`, die
legitim auf einen zweiten Host verweist, funktioniert heute und müsste es
weiterhin. Dafür braucht es einen eigenen Beleg, nicht eine Zeile am Rand
eines anderen Kapitels.

Was jetzt feststeht und im Code benannt ist: Der heutige Schutz ist ein
`ClassCastException`, kein Entwurf.

### 143.7 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| „N Begleitdateien" bei nur absoluten URLs | zu groß | 0 |
| Zählung für die Meldung | `external.size` | `loadCount` |
| `neededFiles` im Produktionscode | ungenutzt | Vorbild für `loadCount` |
| Schema-Prüfung in `resolve` | keine | **offen, benannt** |
| Kotlin-Tests | 856 | 862 |

## 144. Komprimiert ist nicht dasselbe wie „braucht einen Decoder“

`CompressedModelReader` (120 Zeilen) ordnet eine GLB nach ihren Erweiterungen
ein. Klein genug, um vollständig zu lesen — und der Fehler liegt im Kern.

### 144.1 Die Unterscheidung ist dokumentiert und geht verloren

`GlbParser` beschreibt die beiden Listen ausdrücklich:

```
extensionsUsed     = "kann vorkommen, ignoriere es notfalls"
extensionsRequired = "ohne Decoder oeffnet die Datei nicht"
```

`CompressedModelReader.analyze` nimmt beide Listen und **mischt sie**:

```kotlin
val all = (extensionsUsed + extensionsRequired).distinct()
...
needsDecoding = compression != Compression.NONE
```

Damit ist `needsDecoding` für beide Fälle `true`. Die Information, die den
Unterschied macht, wird oben sorgfältig getrennt gespeichert und unten
weggeworfen:

```kotlin
data class Analysis(
    val extensionsRequired: List<String> = emptyList(),   // gespeichert ...
```

`grep -rn "analysis\.extensions"` → **keine Lesestelle.** Das Feld steht da
und niemand fragt danach.

### 144.2 Was der Nutzer zu lesen bekommt

Der Satz in beiden Sprachen:

```
"Gespeichert ($summary). Entpacken ist aus — die Datei braucht zum
 Öffnen noch einen Decoder."
```

Für eine `.glb`, die `KHR_draco_mesh_compression` **nur in
`extensionsUsed`** führt, ist das unwahr: Ein Leser darf sie ignorieren, die
Datei öffnet in jedem Viewer — nur mit weniger Details.

| Fall | Aussage der App | zutreffend |
|---|---|---|
| Draco in `extensionsRequired` | braucht einen Decoder | **ja** |
| Draco in `extensionsUsed` | braucht einen Decoder | **nein** |
| webp in `extensionsRequired` | (nicht erwähnt) | ja, nicht komprimiert |

### 144.3 Der Fix

Ein eigenes Feld für die eigentliche Frage:

```kotlin
val decoderRequired: Boolean = false,
```

berechnet aus **nur** `extensionsRequired`. Neu ist außerdem, dass die drei
Erkenner an einer Stelle stehen und von beiden Seiten benutzt werden — vorher
hätte jede Änderung an der Namensliste an zwei Stellen nachgezogen werden
müssen, und genau so entstehen Fehler wie dieser.

Die Anzeige verzweigt jetzt:

```kotlin
if (analysis.decoderRequired) t.compressedNeedsDecoderFmt(analysis.summary)
else                          t.compressedOptionalFmt(analysis.summary)
```

Der zweite Satz sagt, was stimmt: „die Datei öffnet trotzdem, nur mit weniger
Details."

### 144.4 Gegenprobe

| Prüfung | alte Fassung | neu |
|---|---|---|
| „Kompressions-Erweiterung nur in extensionsUsed verlangt KEINEN Decoder" | Kompilierfehler | grün |
| „die Oberflaeche fragt decoderRequired" | **rot** (hängt an `needsDecoding`) | grün |
| „beide Seiten benutzen dieselbe Namensliste" | Kompilierfehler | grün |

Der Verhaltenstest kommt ohne den neuen Namen im Testcode aus: Er liest
`BrowserScreen.kt` und verlangt, dass der Aufruf von
`compressedNeedsDecoderFmt` in einer Verzweigung über `decoderRequired`
steht. Gegen `git show origin/main:` nachgerechnet — rot.

### 144.5 Zwei Nebenbefunde, nicht behoben

1. **`decide()` und `needsDecodingHint()`** werden im Produktionscode
   **nirgends** gerufen — nur in Tests. Die Oberfläche verzweigt selbst in
   `BrowserScreen`. Beide sind damit toter Code mit Testabdeckung; das ist
   nicht derselbe Fehler wie 142 (dort war die Wache *nötig* und hing
   daneben), aber es ist derselbe Geruch.
2. **`EXT_texture_ktx2`** wurde als `NONE` eingeordnet, obwohl es dieselbe
   Kompression bezeichnet wie `KHR_texture_basisu` — nur mit einem Decoder,
   der kein WASM braucht. Der Erkenner prüfte nur auf `basis`. Die
   Klammer `|| name.contains("ktx2")` in `isKtx2` behebt es mit.

### 144.6 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| „braucht einen Decoder" bei nur `extensionsUsed` | behauptet | nicht mehr |
| `Analysis.extensionsRequired` | gespeichert, nie gelesen | entscheidet |
| Erkenner-Namen | 2 Stellen | 1 Stelle |
| `EXT_texture_ktx2` | `NONE` | `KTX2` |
| Kotlin-Tests | 862 | 869 |

## 145. Der fünfte Fall hatte keine Stimme

`AnimationInfo` wertet Animations-, Skin- und Morph-Daten aus. Die
Klassen-Doku nennt fünf Fälle, die „formal vorhanden und praktisch
unbrauchbar" sind. Vier davon erzeugen eine Warnung. Einer nicht.

### 145.1 Die Liste und ihre Stimmen

| Fall aus der Klassen-Doku | Kennung |
|---|---|
| eine Animation ohne Kanäle (`channels: []`) | `EMPTY_CHANNELS` |
| **ein Kanal, dessen Zielknoten es nicht gibt** | **— keine —** |
| ein animierter Knoten mit `matrix` statt TRS | `FIXED_MATRIX` |
| ein Skin, dessen `joints` auf fehlende Knoten zeigen | `SKIN_MISSING_JOINT` |
| ein Skin ohne `inverseBindMatrices` | `SKIN_NO_BIND_POSE` |

Dazu kommt `SKIN_NO_JOINTS` (`joints: []`), das im Code steht, aber nicht in
der Doku — der umgekehrte Fall, harmlos.

### 145.2 Der stille Ausstieg

```kotlin
if (nodeIndex != null && (nodeIndex < 0 || nodeIndex >= nodeCount)) {
    // Zielknoten existiert nicht.
    return@forEach
}
```

Ein Kommentar und ein Sprung. Der Kanal zählt nicht als brauchbar — richtig —
aber **er verschwindet ohne Meldung**. Gemessen:

| Fall | Warnungen | Kanäle gezählt |
|---|---|---|
| Zielknoten 7, aber nur 3 Knoten | 0 | 0 |
| Zielknoten 99, aber nur 3 Knoten | 0 | 0 |
| Zielknoten 1, 3 Knoten da | 0 | 1 |

### 145.3 Die Folge reicht weiter als ein fehlender Satz

```kotlin
val hasUsableAnimation: Boolean
    get() = animationCount > 0 && channelCount > 0
```

Eine Datei mit einer Animation, deren **einziger** Kanal ins Leere zeigt,
hat `animationCount = 1` und `channelCount = 0`. Damit gilt sie als
**statisch** — obwohl die Datei Animationen behauptet. Der Nutzer sieht ein
Modell ohne Animation und erfährt nicht, warum.

### 145.4 Der Test schrieb das Schweigen fest

```kotlin
@Test
fun `channel to missing node does not count`() {
    ...
    assertEquals(0, r.channelCount)
    assertFalse(r.hasUsableAnimation)
}
```

Der Test prüft den Zähler — und **nur** den Zähler. Er hätte nie bemerkt,
dass der Fall ohne Warnung bleibt, weil er nie nach einer fragt. Das ist die
Lehre: Ein Test, der nur die halbe Zusicherung prüft, deckt die andere Hälfte
zu.

### 145.5 Der Fix

Neue Kennung mit demselben Aufbau wie `EMPTY_CHANNELS` — die Anzahl reist im
String mit, die Grammatik bildet die Oberfläche:

```kotlin
const val MISSING_TARGET_NODE = "warn:missing-target-node"
...
missingTargetNode++
...
warnings += "$missingTargetNode$SEP$WARN_MISSING_TARGET_NODE"
```

Anzeige in beiden Sprachen, Parser-Zweig in `AnimationSummary`, Labels in
`ModelDetailScreen`. Der bestehende Test wird **erweitert**, nicht ersetzt.

### 145.6 Gegenprobe

| Prüfung | alte Fassung | neu |
|---|---|---|
| „channel to missing node does not count" (+ Warnung) | **rot** | grün |
| „kein stiller Ausstieg mehr im Kanal-Rumpf" | **rot** | grün |
| „alle Kennungen aus AnimationInfoKeys werden uebersetzt" | **rot** | grün |
| „ein Kanal mit gueltigem Ziel erzeugt keine Warnung" | grün | grün |

### 145.7 Zwei Messfehler auf dem Weg

Beide betrafen **mich**, nicht den Code — und beide hätten einen falschen
Alarm erzeugt:

1. Der Verhaltenstest schnitt den Block mit `start + 600` Zeichen. Mein
   eigener Kommentar im Zweig ist länger; der Test las nur den Kommentar und
   blieb rot. **Derselbe Fehler wie in Kapitel 142** — eine willkürliche
   Zahl statt einer strukturellen Grenze. Jetzt: Klammerbilanz.
2. Der zweite Versuch suchte das `return@forEach` als Blockende — und fand
   das Wort **im eigenen Kommentar**. Die Klammerbilanz löst auch das.
3. Der Klammerzähler zählte `'{'` und `'}'` als Klammern. Die Zeichen-Literale
   im Test selbst brachten die Bilanz auf +1, und ich hielt es für einen
   Fehler im Produktionscode. Nach Korrektur des Zählers: alle vier Dateien
   Bilanz 0.

### 145.8 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Fälle aus der Klassen-Doku ohne Warnung | 1 von 5 | 0 |
| Kanal ins Leere bei `hasUsableAnimation` | stillschweigend statisch | Warnung |
| Kotlin-Tests | 869 | 876 |

## 146. Fünf Verluste, eine Meldung

`ExportFidelity` vergleicht, was die Seite hatte, mit dem, was im exportierten
GLB steht. Die letzte ungelesene Datei im Extraktionspfad — 187 Zeilen.

### 146.1 Die `when`-Kette kehrt beim ersten Treffer zurück

```kotlin
return when {
    animationsLost && skinsLost -> Outcome.Lost(ANIMATIONS_AND_RIGGING)
    animationsLost && (materialsLost || texturesLost) -> Outcome.Lost(ANIMATIONS_AND_MATERIALS)
    animationsLost -> Outcome.Lost(ANIMATIONS_ONLY)
    skinsLost -> Outcome.Lost(RIGGING_ONLY)
    materialsLost -> Outcome.Lost(MATERIALS_ONLY)
    ...
    else -> Outcome.Kept
}
```

Das Ergebnis trägt **genau ein** `What`. Alle weiteren Verluste sind berechnet
und dann verworfen.

Gemessen an einem realistischen Fall — eine Seite mit Materialien, Texturen,
Lichtern, Kameras und Metadaten, deren Export nichts davon schreibt:

| | |
|---|---|
| tatsächliche Verluste | **5** (`mat`, `tex`, `light`, `cam`, `meta`) |
| gemeldet | **1** (`MATERIALS_ONLY`) |
| verschwiegen | **4** |

### 146.2 Ein Nachtrag ist nicht möglich

```
ExportExpectations.take(jobId)   ->  entries.remove(jobId)?.expected
```

„Holt und entfernt die Erwartung — ein Export wird nur einmal geprüft." Der
nächste Export prüft gegen eine **frische** Erwartung. Was hier verworfen wird,
kommt nicht wieder.

### 146.3 Der Kommentar in `Lost` sagt es selbst

```kotlin
/** Mehreres gleichzeitig: Animationen und Materialien. */
ANIMATIONS_AND_MATERIALS
```

Es gibt genau **einen** Fall für „mehreres gleichzeitig", und er deckt nur
Animationen plus Materialien ab. Für Materialien plus Lichter plus Kameras gab
es keinen — und keinen Weg, ihn auszudrücken.

### 146.4 Der Fix

Sammeln statt zurückkehren:

```kotlin
val lost = buildList {
    if (animationsLost && skinsLost) add(ANIMATIONS_AND_RIGGING) else { ... }
    if (materialsLost) add(MATERIALS_ONLY)
    if (texturesLost) add(TEXTURES_ONLY)
    if (morphsLost) add(MORPHS_ONLY)
    if (lightsLost) add(LIGHTS_ONLY)
    if (camerasLost) add(CAMERAS_ONLY)
    if (metadataLost) add(METADATA_ONLY)
}
return if (lost.isEmpty()) Outcome.Kept else Outcome.Lost(lost.first(), lost)
```

`Lost.what` bleibt der schwerwiegendste Fall — für Aufrufer, die eine Zeile
zeigen wollen. `Lost.all` ist die vollständige Liste. `JsBridge` meldet jeden
Eintrag; `pushError` sammelt bis zu fünf, und mehr als fünf Verlustarten
gleichzeitig sind praktisch nicht erreichbar.

### 146.5 Die Rangfolge darf sich nicht verschieben

Ein Fix an einer `when`-Kette ist genau die Stelle, an der man versehentlich
Verhalten ändert. Deshalb gegen **alle** Kombinationen geprüft:

```
256 Kombinationen der acht Verlustarten
  Abweichungen beim ersten Fall:  0     (muss 0 sein)
  Kombinationen mit mehreren Verlusten: 246
```

**0 Abweichungen** — jeder bestehende Test bekommt dasselbe `what` wie vorher.
Und **246 von 256 (96 %)** hatten mehr als einen Verlust, der verfiel.

### 146.6 Gegenprobe

| Prüfung | alte Fassung | neu |
|---|---|---|
| „mehrere Verluste werden alle gemeldet" | **rot** | grün |
| „die Bruecke meldet jeden Verlust einzeln" | **rot** | grün |
| „keine Verlustart faellt aus der Meldung" | grün | grün (Wächter) |
| 256 Kombinationen, erster Fall | — | 0 Abweichungen |

### 146.7 Ein Nebenfund

`engineKeepsAnimations()` wird im Produktionscode **nirgends** gerufen — nur
in Tests. Dritter Fall dieser Art nach `decide()` und `needsDecodingHint()` in
Kapitel 144.

### 146.8 Ein Werkzeug statt eines wiederkehrenden Fehlers

Drei Kapitel hintereinander habe ich die Klammerbilanz mit einem Einzeiler
gerechnet, der Kommentare und Zeichen-Literale falsch behandelt — und zweimal
einen Fehler im Produktionscode gemeldet, den es nicht gab. In diesem Kapitel
zählte er `'{'`/`'}'` als Klammern (+3) und riss ein String-Literal an `"//"`
entzwei.

Jetzt steht der Zähler als `tools/kt-bilanz.py` im Repo, mit einem Lexer, der
Kommentare nur außerhalb von Strings entfernt und Zeichen-Literale
überspringt.

### 146.9 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| gemeldete Verluste bei 5 gleichzeitigen | 1 | 5 |
| Kombinationen mit verworfenem Verlust | 246 von 256 | 0 |
| Rangfolge (erster Fall) | — | unverändert, 256/256 |
| Kotlin-Tests | 876 | 882 |

## 147. Der Knopf wirkt eine Sitzung lang

Beginn der UI-Schicht. `SetupWizard.kt` (255 Zeilen) ist der Einführungs-
Wizard — optional, einmalig, mit dem Verantwortungshinweis als eigenem Schritt.

### 147.1 Zwei Bausteine, die niemand benutzt

```kotlin
/** Für „Einführung erneut zeigen" in den Einstellungen. */
fun reset(context: Context) { ... putBoolean(KEY_DONE, false) ... }
```

```kotlin
override val introReset = "Die Einführung erscheint beim nächsten Start"
```

Beide vorhanden, beide in beiden Sprachen, beide mit der Absicht im Kommentar.
`grep -rn "IntroState.reset"` → **0 Aufrufe.**

Das ist der vierte Fall dieser Art nach `decide()`, `needsDecodingHint()` und
`engineKeepsAnimations()` — mit einem Unterschied: Hier ist der Baustein nicht
nur ungenutzt, sondern **gebraucht**.

### 147.2 Was der Nutzer erlebt

Der Knopf existiert und ist verdrahtet:

```
SettingsScreen:  onClick = onShowIntro
ThreeDNavHost:   onShowIntro = { intro.show() }
SetupWizard:     open = { visible = true }        ← hier fehlt etwas
```

Der Ablauf gemessen:

| Schritt | Zustand nachher |
|---|---|
| Start (intro_done = true) | `visible = false` |
| „Einführung erneut zeigen" | `visible = true` |
| Wizard beendet | `markDone` → intro_done = **true** |
| **Nächster Start** | `visible = false` |

**Der Knopf wirkt für genau eine Sitzung.** Wer die Einführung erneut sehen
will und die App danach schließt, hat sie beim nächsten Start wieder nicht.

Und der Text sagt das Gegenteil: „Die Einführung erscheint beim nächsten
Start."

### 147.3 Der Fix

```kotlin
open = {
    IntroState.reset(context)
    visible = true
}
```

`markDone` beim Abschluss räumt hinterher auf — der gespeicherte Wert ist dann
wieder `true`, sobald der Wizard zu Ende ist. Wer ihn abbricht und die App
schließt, bekommt ihn beim nächsten Start erneut, was der Absicht entspricht.

### 147.4 Warum das kein „unbenutzter Code" ist

Die Unterscheidung ist wichtig für die Bewertung:

| Fall | Bedeutung |
|---|---|
| `decide()` (144) | Die Oberfläche verzweigt selbst — der Baustein ist überflüssig |
| `reset()` (147) | Ohne ihn fehlt ein Verhalten — der Baustein wird gebraucht |

Bei `decide()` ist die richtige Antwort „entfernen oder benutzen". Bei `reset()`
ist sie eindeutig: benutzen.

### 147.5 Zwei geprüfte Verdachtsfälle ohne Befund

1. **`formatHelpText` fehlt beim Sprachschritt.** Die anderen Schritte laufen
   durch den `**fett**`-Parser, `LanguageStep` und `LegalStep` nicht. Gemessen:
   keiner der beiden Texte enthält `**` — heute kein sichtbarer Fehler, nur
   eine Inkonsistenz. Nicht geändert.
2. **Das Überspringen umgeht den Hinweis.** Die Klassen-Doku sagt: „Wer den
   Wizard überspringt, muss den Hinweis weiterhin sehen." Der Wizard setzt ihn
   nicht selbst; getragen wird die Zusicherung von `legalPending` im NavHost,
   das aus `LegalNotice.hasAccepted` kommt. **Hält.** Als Test festgehalten.

### 147.6 Gegenprobe

| Prüfung | alte Fassung | neu |
|---|---|---|
| „open setzt den gespeicherten Zustand zurueck" | **rot** | grün |
| „reset wird im Produktionscode benutzt" | **rot** (0 Aufrufe) | grün (1) |
| „Ueberspringen umgeht den Hinweis nicht" | grün | grün |
| „die Einstellungen zeigen den Knopf" | grün | grün |

Zum ersten Mal in diesem Projekt gab es für diesen Bereich **keinen einzigen
Test** — `grep -rln "IntroState\|SetupWizard" app/src/test/java/` war leer.
Die vier Tests sind die ersten.

### 147.7 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| „Einführung erneut zeigen" nach Neustart | weg | bleibt |
| `IntroState.reset` | 0 Aufrufe | 1 |
| Tests für den Wizard | 0 | 4 |
| Kotlin-Tests | 882 | 887 |

## 148. Die Oberfläche kannte die Grenzen nicht

`SettingsScreen.kt` (356 Zeilen). Zwei Befunde, beide an derselben Naht:
Die Ansicht führt eigene Zahlen, während die Datenquelle andere kennt.

### 148.1 „Gespeichert: Alles in Ordnung — nichts fehlt"

Der Aufräum-Knopf schrieb sein Ergebnis in dasselbe Feld wie die
Speicherangabe:

```kotlin
var storageInfo by remember { mutableStateOf<String?>(null) }
...
storageInfo = if (removed > 0) t.cleanupResultFmt(removed) else t.cleanupNothing
```

Gerendert wird das mit:

```kotlin
Text(t.storedFmt(storageInfo ?: "…"))    // "Gespeichert: $info"
```

Auf dem Schirm stand nach einem Klick:

| Aktion | Anzeige |
|---|---|
| Aufräumen, 3 entfernt | **„Gespeichert: 3 fehlende Datei(en) entfernt"** |
| Aufräumen, nichts fehlt | **„Gespeichert: Alles in Ordnung — nichts fehlt"** |

Und die Zahl der Modelle samt Speichergröße war danach **weg** — sie kam erst
über „Aktualisieren" zurück.

Zwei verschiedene Dinge lagen in einem Feld: eine Kennzahl und eine
Rückmeldung.

### 148.2 Die Slider deckten den erlaubten Bereich nicht ab

| Einstellung | Slider | erlaubt (`ExtractionSettings`) | erreichbar |
|---|---|---|---|
| Zeitlimit | `30f..600f` | `MIN_TIMEOUT`..`MAX_TIMEOUT` = **10..600** | 580 von 590 s |
| Größengrenze | `0f..500f` | 0..`MAX_MAX_SIZE` = **0..2048** | **500 von 2048 MB (24 %)** |

Bei der Größengrenze waren **1548 MB** des erlaubten Bereichs über die
Oberfläche nicht erreichbar. Wer 1200 MB einstellt (per Sicherung, anderer
Weg, ältere Version), sieht den Griff am Anschlag; beim nächsten Ziehen fällt
der Wert auf 500 zurück.

### 148.3 Der Fix

**Zwei Felder statt einem**, und die Kennzahl wird nach dem Aufräumen neu
gelesen statt überschrieben:

```kotlin
var storageNotice by remember { mutableStateOf<String?>(null) }
...
storageNotice = t.cleanupResultFmt(removed)
storageInfo = runCatching { storageSummary(container, locale) }.getOrNull()
```

Die Meldung steht als eigene Zeile; „Aktualisieren" löscht sie, weil eine
Meldung vom letzten Lauf neben einer frischen Zahl irreführend ist.

**Slider an die Datenquelle gebunden** statt an eine zweite Zahlenliste:

```kotlin
range = ExtractionSettings.MIN_TIMEOUT.toFloat()..ExtractionSettings.MAX_TIMEOUT.toFloat()
range = 0f..ExtractionSettings.MAX_MAX_SIZE.toFloat()
```

Damit kann eine Änderung an der Grenze nicht mehr an der Oberfläche
vorbeigehen. Das ist derselbe Grundsatz wie bei `AnimationInfoKeys` (145) und
`CompressedModelReader` (144).

### 148.4 Gegenprobe

| Prüfung | alte Fassung | neu |
|---|---|---|
| „der Raeumlauf schreibt nicht in die Speicherangabe" | **rot** | grün |
| „die Meldung wird nicht durch storedFmt gerendert" | **rot** | grün |
| „Aktualisieren raeumt die alte Meldung weg" | **rot** | grün |
| „der Timeout-Slider deckt den erlaubten Bereich ab" | **rot** | grün |
| „der Groessen-Slider deckt den erlaubten Bereich ab" | **rot** | grün |

### 148.5 Drei eigene Messfehler, alle im Testcode

1. Ein Fenster von 400 Zeichen um `pruneMissingFiles()` griff in den
   **Nachbarknopf** und fand dort `storageNotice = null`.
2. Danach habe ich die Knöpfe verwechselt: `Text(t.cleanup)` steht im
   Aktualisieren-Element, `Text(t.refresh)` im Aufräumen-Element. Ich hatte
   die Beschriftungen andersherum vermutet, als sie im Code stehen.
3. `blockAb(text, "t.timeoutLabel")` schnitt am **Parameter** der Funktion
   statt am **Aufruf** — 57 Zeichen Block, keine `range`-Zeile.

Die Lehre ist dieselbe wie in 142, 145 und 146, nur eine Ebene tiefer:
**Ein Block muss strukturell geschnitten werden, und der Anker muss das
richtige Element sein.** Klammerbilanz allein genügt nicht, wenn sie am
falschen Punkt ansetzt.

### 148.6 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| Anzeige nach Aufräumen | „Gespeichert: 3 entfernt" | Meldung + Kennzahl |
| Größengrenze erreichbar | 500 von 2048 MB | 2048 von 2048 |
| Zeitlimit erreichbar | 580 von 590 s | 590 von 590 |
| Kotlin-Tests | 887 | 895 |

## 149. Zwei Android-Versionen, zwei Ergebnisse

`ModelFileStore.kt` (292 Zeilen) — die letzte ungelesene Datei der
Speicherschicht. Der Export in den Download-Ordner hat zwei Wege, und sie
verhalten sich bei einem belegten Namen unterschiedlich.

### 149.1 Der Befund

```kotlin
// Android 8/9 (exportLegacy)
val target = File(dir, displayName)
source.copyTo(target, overwrite = true)      // überschreibt
```

```kotlin
// Android 10+ (exportViaMediaStore)
put(MediaStore.Downloads.DISPLAY_NAME, displayName)
resolver.insert(...)                          // Android nummeriert selbst
```

Zweiter Export desselben Modells, `chair.glb` liegt schon im Ordner:

| Weg | Ergebnis |
|---|---|
| Android 8/9 | `chair.glb` wird **ersetzt** — still, ohne Hinweis |
| Android 10+ | `chair (1).glb` entsteht daneben |

Dieselbe Handlung. Auf dem einen Gerät verschwindet der frühere Export, auf
dem anderen bleibt er. Für den Nutzer ist das nicht vorhersagbar, und der
Verlust ist der schlechtere Fall.

### 149.2 Der Fix

Eine Regel für beide Wege, in einer eigenen Einheit ohne Android-Abhängigkeit:

```kotlin
object FreeFileName {
    fun inDir(dir: File, displayName: String): File     // fragt das Dateisystem
    fun next(displayName: String, belegt: (String) -> Boolean): String
}
```

`exportLegacy` nimmt jetzt `FreeFileName.inDir(dir, displayName)` statt
`File(dir, displayName)`. `copyTo(..., overwrite = true)` bleibt — es schreibt
auf einen Namen, der gerade als frei geprüft wurde.

Die modernere Variante ist die Vorgabe: Der Legacy-Pfad wird an das
MediaStore-Verhalten **angenähert**, nicht umgekehrt.

### 149.3 Die Randfälle sind der Punkt

Ein Namensgenerator ist ein Ort, an dem kleine Fehler jahrelang niemandem
auffallen. Deshalb acht Fälle im Test, mit echtem Verzeichnis:

| Fall | Ergebnis |
|---|---|
| `chair.glb` frei | `chair.glb` |
| `chair.glb` belegt | `chair (1).glb` |
| `chair.glb` + `chair (1).glb` belegt | `chair (2).glb` |
| `szene.gltf` belegt | `szene (1).gltf` — Endung bleibt |
| `Modell 2.0.glb` belegt | `Modell 2.0 (1).glb` — letzter Punkt trennt |
| `modell` (ohne Endung) belegt | `modell (1)` |
| `.hidden` belegt | `.hidden (1)` — **führender** Punkt ist keine Endung |
| `modell.` belegt | `modell. (1)` — **abschließender** Punkt ist keine Endung |

Die letzten beiden sind die interessanten: Mit `substringAfterLast('.')` wäre
aus `.hidden` ein leerer Rumpf und aus `modell.` eine leere Endung geworden.
Deshalb `punkt > 0 && punkt < length - 1`.

### 149.4 Gegenprobe

| Prüfung | alte Fassung | neu |
|---|---|---|
| „belegter Name bekommt eine Nummer" | Ordner hat die Klasse nicht | grün |
| „Nummer zaehlt hoch statt zu ueberschreiben" | — | grün |
| „der Punkt am Anfang ist keine Endung" | — | grün |
| „der Punkt am Ende ist keine Endung" | — | grün |
| `exportLegacy` benutzt `FreeFileName` | **rot** (ungeprüfter Name) | grün |

Acht Fälle vorher in Python gegen die echte Logik nachgerechnet: 8 von 8.
Dazu 50 Kollisionen hintereinander — alle eindeutig, keiner doppelt.

### 149.5 Was nicht geprüft ist

Der **MediaStore-Pfad selbst** braucht ein Gerät und ist hier nicht getestet.
Getestet ist die gemeinsame Regel und ihre Anwendung im Legacy-Pfad. Die
Aussage „Android nummeriert bei `DISPLAY_NAME`-Konflikt selbst" stammt aus dem
dokumentierten Verhalten des `MediaProvider`, nicht aus einer Messung auf
diesem Gerät.

### 149.6 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| zweiter Export auf Android 8/9 | ersetzt still | zweite Datei |
| Namensregel | 1 Weg, 1 anderer Weg | 1 Regel für beide |
| Tests für den Namenskonflikt | 0 | 10 |
| Kotlin-Tests | 895 | 905 |

## 150. Zwei Wörter, zwei Bedeutungen, eine Zeile

`ModelDetailScreen.kt` (701 Zeilen) — die größte ungelesene Datei der
Oberfläche. Vorschau, Aktionen, Metadaten, Warnungen. Der Befund ist klein
und steht an der sichtbarsten Stelle.

### 150.1 Der Befund

```kotlin
Text(t.metadata, style = MaterialTheme.typography.titleMedium)   // Überschrift
...
if (model.hasExtras) MetadataRow(t.metadata, t.yes)              // Zeile
```

Dieselbe Zeichenkette an zwei Stellen mit zwei Bedeutungen. Auf dem Schirm:

```
Metadaten                    ← Abschnittstitel
Format            GLB
Größe             4,2 MB
...
Metadaten         Ja         ← Zeile
```

„Metadaten: Ja" soll sagen: *das GLB enthält einen nicht-leeren
`extras`-Block.* Unter der Überschrift „Metadaten" gelesen heißt es dagegen
nichts — alles darunter sind Metadaten.

### 150.2 Der Fix

```kotlin
val extrasBlock: String   // DE: "Zusatzangaben (extras)", EN: "Extra data (extras)"
```

Auf dem Schirm steht jetzt:

```
Metadaten                    ← Abschnittstitel
...
Zusatzangaben (extras)   Ja  ← Zeile
```

### 150.3 Der Wächter ist der eigentliche Gewinn

Ein einzelner Fall ist schnell behoben. Interessant ist das **Muster**: Ein
Text, der als Abschnittstitel dient, taucht gleichzeitig als Zeilenlabel auf.
Das lässt sich prüfen, ohne den einen Fall zu kennen:

```kotlin
val titel = Regex("""Text\(\s*t\.(\w+)\s*,\s*style = MaterialTheme\.typography\.title""")
    .findAll(text).map { it.groupValues[1] }.toSet()

val doppelt = titel.filter { name -> text.contains("MetadataRow(t.$name,") }
```

Der Test scheitert, sobald irgendein Überschriftstext auch als Zeilenlabel
verwendet wird — nicht nur `metadata`. Gegen die alte Fassung gerechnet:
`ROT (['metadata'])`.

### 150.4 Zwei geprüfte Verdachtsfälle ohne Befund

1. **`exportMessage` deckt alle `ExportResult`-Fälle ab.** Die `when` ist
   erschöpfend über `Done`, `SourceMissing`, `PermissionNeeded`, `NoSpace`,
   `Rejected` — genau die fünf Typen des `sealed interface`. Geprüft, indem
   die Schnittstelle vollständig gelesen wurde; `classify` erzeugt nur diese.
   **Hält.**
2. **Die Berechtigungsprüfung steht zweimal da** — einmal in
   `ModelFileStore.needsLegacyPermission()`, einmal nachgebaut im
   DetailScreen. Die beiden Ausdrücke sind heute **identisch** (gemessen:
   `SDK_INT < Q && checkSelfPermission(WRITE_EXTERNAL_STORAGE) != GRANTED`),
   also kein Verhaltensfehler. Nicht geändert: Der nachgebaute Ausdruck
   bräuchte ein `@Suppress("DEPRECATION")` in einer Datei ohne
   `allWarningsAsErrors`-Ausnahme, und das Risiko einer Compiler-Warnung im
   Release-Build wäre größer als der Nutzen einer Auslagerung. **Als Befund
   benannt, nicht behoben.**

### 150.5 Gegenprobe

| Prüfung | alte Fassung | neu |
|---|---|---|
| „die extras-Zeile benutzt nicht dasselbe Label" | **rot** | grün |
| „kein Abschnitt benutzt einen Ueberschriftstext als Zeilenlabel" | **rot** | grün |
| „der neue Text existiert in beiden Sprachen" | — | grün |

### 150.6 Stand

| Prüfung | vorher | jetzt |
|---|---|---|
| „Metadaten" doppelt mit zwei Bedeutungen | ja | nein |
| Wächter gegen das Muster | — | 1 Test |
| Kotlin-Tests | 905 | 908 |

---

## 151. Zwei Zustände, die zusammengehören, waren nicht gekoppelt

`BrowserScreen.kt` ist mit 1035 Zeilen die größte Datei im Projekt. Der
Verdacht beim Lesen war „das Vorschaubild hängt am falschen Modell". Die
Messung zeigte etwas anderes — und dann beides.

### Der Aufbau

Die Oberfläche will nach jedem Speichern zwei Dinge tun: eine Meldung zeigen
und einen Screenshot der WebView als Vorschaubild ablegen. Dafür braucht sie
zwei Informationen: **dass** gespeichert wurde, und **welches** Modell.

Beides kam aus zwei verschiedenen Quellen:

```kotlin
// BrowserScreen.kt, vorher
val savedCount by bridge.savedCount.collectAsState()
...
LaunchedEffect(savedCount) {
    if (savedCount > savedBefore) {
        savedBefore = savedCount
        snackbar.showSnackbar(t.sceneSaved)
        captureThumbnail(webView, container, scope)   // liest die ID selbst
    }
    ...
}

private fun captureThumbnail(webView: WebView, container: AppContainer, scope: ...) {
    val modelId = container.repository.lastSavedModelId ?: return
```

Der Zähler wohnte in `JsBridge`, die ID in `ModelRepository`. Zwei Wahrheiten
über einen Vorgang.

### Befund 1: Ein Speicherweg zählt nicht mit

`grep -rn "countSaved()" app/src/main/java/` liefert nur Treffer in
`JsBridge.kt` selbst (fünf Stellen). Der Zweig für „Alle speichern"
(`downloadIfNew`, `BrowserScreen` Z. 573–625) legt Modelle in der Bibliothek
ab, ruft aber keine dieser Stellen.

Folge: `savedCount` bleibt stehen, `LaunchedEffect(savedCount)` läuft nie,
`captureThumbnail` wird nie aufgerufen. **Modelle, die über „Alle speichern"
in die Bibliothek kommen, bekommen kein Vorschaubild** — und es steht nirgends,
dass eines fehlt. Die Bibliothek zeigt sie mit Platzhalter, ohne Unterschied zu
Modellen, die nie ein Bild bekommen konnten.

Bemerkenswert: Der KDoc von `countSaved()` beschreibt genau diese Folge, nur
für den anderen Fall (verlorenes Inkrement bei parallelen Exporten) — „Ein
Modell ist in der Bibliothek, aber niemand sagt es, und es bekommt kein Bild."
Der Text war richtig; er galt nur für einen von zwei Wegen.

### Befund 2: Die ID hat keine Lebensdauer

`lastSavedModelId` wird an **jeder** Speicherstelle gesetzt, auch im Zweig
„Modell ist schon vorhanden" (`ModelRepository` Z. 504) — dort wurde nichts
geschrieben, nur die vorhandene Zeile zurückgegeben. Genullt wird sie nur beim
Löschen des passenden Modells (Z. 608).

`captureThumbnail` liest den Wert **erst beim Ausführen des Effekts**, nicht
beim Speichern. Zwischen beiden liegt ein Coroutine-Sprung. Hat in dieser Zeit
ein anderer Vorgang gespeichert — ein Szenen-Export etwa —, beschreibt der
Screenshot das zuletzt gespeicherte Modell, nicht das, dessen Speicherung den
Effekt ausgelöst hat. Die Zuordnung war zu keinem Zeitpunkt belegt.

### Die Lösung: ein Paar statt zweier Zustände

Der Fehler ist nicht „der Zähler ist falsch" und nicht „die ID ist falsch". Es
ist die **Trennung**. Solange zwei Felder unabhängig gesetzt werden, kann man
sie auseinanderlaufen lassen — und genau das tat der Code an zwei Stellen.

Deshalb kein zweiter Zähler und keine zusätzliche Prüfung, sondern ein Wert,
der beides trägt:

```kotlin
// ModelRepository.kt
data class SavedEvent(val count: Long = 0, val modelId: Long? = null)

private val _saved = MutableStateFlow(SavedEvent())
val saved: StateFlow<SavedEvent> = _saved

fun reportSaved(id: Long) {
    lastSavedModelId = id
    _saved.update { SavedEvent(count = it.count + 1, modelId = id) }
}
```

Der Zähler lässt sich nicht mehr ohne ID erhöhen — es gibt keinen anderen Weg
in `_saved`. Beide Speicherstellen (`existing`-Zweig Z. 512, neuer Eintrag
Z. 565) rufen `reportSaved`; die verstreuten Einzelzuweisungen sind weg.

Die Oberfläche hört auf das Paar und reicht die ID weiter, statt sie lesen zu
lassen:

```kotlin
val savedEvent by container.repository.saved.collectAsState()
LaunchedEffect(savedEvent.count) {
    if (savedEvent.count > savedBefore) {
        savedBefore = savedEvent.count
        snackbar.showSnackbar(t.sceneSaved)
        captureThumbnail(webView, container, scope, savedEvent.modelId)
    }
    ...
}

private fun captureThumbnail(..., modelId: Long? = container.repository.lastSavedModelId)
```

Der Parameter behält einen Vorgabewert, damit die Signatur an anderer Stelle
nicht bricht; die einzige Aufrufstelle reicht jetzt explizit durch.

### Was der Test festhält

`SavedEventTest` (6 `@Test`): Anfangszustand; Zähler und ID wachsen gemeinsam;
dieselbe ID zweimal ist ein neues Ereignis; `reportSaved` setzt beides im selben
Rumpf; **beide** Speicherpfade melden (drei Vorkommen: Definition und zwei
Aufrufe) und `lastSavedModelId` wird nur noch an **einer** Stelle gesetzt; die
Oberfläche beobachtet `repository.saved` und reicht `savedEvent.modelId` durch.

Gegenprobe gegen `origin/main` (Python-Nachbau derselben Prüfungen):

| Prüfung | alt | neu |
|---|---|---|
| `reportSaved` vorhanden | `False` | ja |
| Vorkommen von `reportSaved(` | 0 (erwartet 3) | 3 |
| `SavedEvent(count=…, modelId=…)` | `False` | ja |
| stumme `lastSavedModelId = …` | **2** (`existing.id`, `id`) | 1 (in `reportSaved`) |
| `modelId: Long?` als Parameter | `False` | ja |
| Effect hört auf `repository.saved` | `False` | ja |
| reicht `savedEvent.modelId` durch | `False` | ja |
| alter `LaunchedEffect(savedCount)` | vorhanden | weg |

Kotlin-Tests: 908 → **914**.

### Grenzen

`JsBridge.savedCount` bleibt bestehen und bleibt ungenau — es kennt den
Save-All-Weg weiterhin nicht. Die Oberfläche hört nicht mehr darauf, und ein
bestehender Test (`StateUpdateAtomicityTest`) prüft die Atomarität genau dieses
Feldes. Ein Rückbau wäre ein eigener Schritt, kein Nebeneffekt dieses Kapitels.

Der Test kann nicht ausführen, was er prüft — es gibt in der Sandbox kein JDK
und keinen Emulator. Er prüft den Quelltext und die Datenklasse, nicht das
laufende Verhalten der WebView. Die Zuordnung selbst („der Screenshot zeigt
dieses Modell") bleibt eine Annahme über die Bildschirmaufnahme.

## 152. Die Mehrfachauswahl kam nie bei der Seite an

Kapitel 120 hat den Datei-Upload überhaupt erst möglich gemacht: Ohne
`onShowFileChooser` verwirft die WebView jede Dateianfrage („WebView will
cancel all file requests"). Der Dialog öffnet sich seitdem. Nur: **mehrere
Dateien auswählen geht nicht.**

### Der Mechanismus

Die Aufrufstelle las das Ergebnis so:

```kotlin
val uris = android.webkit.WebChromeClient.FileChooserParams
    .parseResult(result.resultCode, result.data)
callback.onReceiveValue(uris)
```

`parseResult` ist eine Bequemlichkeit des Frameworks und liest **genau eine**
Quelle. Chromiums Implementierung (`AwContentsClient.parseFileChooserResult`)
ist wörtlich:

```java
Uri result = intent == null || resultCode != Activity.RESULT_OK ? null : intent.getData();
Uri[] uris = null;
if (result != null) { uris = new Uri[1]; uris[0] = result; }
return uris;
```

Kein Blick auf `intent.getClipData()`.

Und dort landet eine Mehrfachauswahl: Das System legt die gewählten URIs in
`ClipData` ab und lässt `getData()` **null** — bei mehr als einer Datei immer,
bei manchen Dateianbietern auch schon bei einer.

Folge: `parseResult` gibt `null` zurück. `onReceiveValue(null)` bedeutet laut
API-Doku „abgebrochen". Die Seite sieht einen abgebrochenen Dialog, obwohl der
Nutzer Dateien ausgewählt und bestätigt hat. Fenster schließt sich, nichts
passiert — genau der Zustand, den Kapitel 120 behoben hat, eine Ebene tiefer.

Für diese App wiegt das schwer: Ein `.gltf` wird typischerweise **zusammen mit
seinen Texturen** hochgeladen. Das ist der Mehrfach-Fall.

### Warum Kapitel 120 das nicht bemerkt hat

`UploadPicker.plan` liefert für eine Mehrfachanfrage `OpenMultiple`, und der
Test dazu ist grün. Nur wertet die Aufrufstelle das Ergebnis gar nicht aus:

```kotlin
if (entscheidung == UploadPicker.Plan.RejectDirectory) { ... }
return try { filePicker?.launch(fileChooserParams.createIntent()) ... }
```

`OpenSingle` und `OpenMultiple` werden nie unterschieden — beide führen zu
`createIntent()`. Die Entscheidung war also richtig und folgenlos. Gefunden
wurde der Fehler nicht durch den Test, sondern durch die Frage, wer das
Ergebnis von `plan` liest.

### Der Fix

Eine eigene, Compose-freie Auflösung statt der Bequemlichkeitsfunktion:

```kotlin
val auswahl = UploadResult.chosen(
    hasData = result.resultCode == Activity.RESULT_OK && data?.data != null,
    dataCount = if (data?.data != null) 1 else 0,
    clipCount = data?.clipData?.itemCount ?: 0
)
val uris: Array<Uri>? = when (auswahl) {
    is Selection.None -> null
    is Selection.Many -> {
        val clip = data?.clipData
        if (clip != null && clip.itemCount > 0) Array(clip.itemCount) { i -> clip.getItemAt(i).uri }
        else data?.data?.let { arrayOf(it) }
    }
}
callback.onReceiveValue(uris)
```

`ClipData` steht vorn: Sie kann auch bei einer Auswahl gefüllt sein und ist dann
die vollständige Antwort; `data` enthält nur die erste Datei. `null` bleibt
`null` — der Abbruch muss weiterhin ankommen, sonst wartet die Seite für immer.

Der ungenutzte Parameter `dataCount` ist bewusst nicht entfernt worden: Er
macht die Signatur symmetrisch zu `clipCount` und hält den Einzel-Fall prüfbar.

### Was der Test festhält

`UploadResultTest` (6 `@Test`): Einzelauswahl über `data`; Mehrfachauswahl aus
`ClipData` vollständig gezählt; `ClipData` schlägt `data` bei beiden gefüllt;
Abbruch bleibt Abbruch; der Nachbau der alten Regel liefert 0 statt 3; und ein
Wächter im Quelltext — `FileChooserParams.parseResult` darf nicht mehr
vorkommen, `clipData?.itemCount` muss genau einmal ausgewertet werden.

Gegenprobe gegen `origin/main`:

| Prüfung | alt | neu |
|---|---|---|
| `FileChooserParams.parseResult`-Aufrufe | 1 | **0** |
| `clipData?.itemCount` ausgewertet | 0 | 1 |
| Logik: nur `data` | 1 | 1 (gleich) |
| Logik: nur `ClipData` | **0** | 3 |
| Logik: beides gefüllt | **1** | 2 |
| Logik: Abbruch | 0 | 0 (gleich) |

Die beiden „gleich"-Zeilen sind Absicht: Der Fix darf die Fälle, die vorher
funktionierten, nicht verändern. Nur der verlorene Fall dreht sich.

Kotlin-Tests: 914 → **920**.

### Grenzen

Das Verhalten von `parseResult` ist aus dem Chromium-Quelltext belegt, nicht in
diesem Projekt gemessen — es gibt in der Sandbox kein Gerät. `UploadResult` ist
dafür die testbare Form der Entscheidung; ob der Dateianbieter `ClipData`
tatsächlich füllt, entscheidet das Gerät.

Nicht behoben: `allowDirectory` wird an der Aufrufstelle hart auf `false`
gesetzt, obwohl die Seite über `FileChooserParams` einen Verzeichniswunsch
äußern kann (`MODE_OPEN_FOLDER`). Chromium nutzt dafür
`ACTION_OPEN_DOCUMENT_TREE`, und `parseResult` erwartet Datei-URIs — der Zweig
`RejectDirectory` ist also nicht falsch, aber er ist heute **unerreichbar**.
Das ist ein eigener Befund und ein eigener Schritt.

## 153. Ein Häkchen, das log, und eines, das fehlte

Die Modellliste zeigt pro erkanntem Modell entweder einen Download-Knopf, einen
Kreisel oder ein Häkchen:

```kotlin
when {
    alreadySaved -> Icon(Icons.Filled.Check, contentDescription = t.alreadySaved)
    isSaving -> CircularProgressIndicator(...)
    else -> IconButton(onClick = onSave) { Icon(Icons.Filled.Download, ...) }
}
```

`alreadySaved` kommt aus `savedUrls.contains(model.normalizedKey)`. Die Frage,
die den Befund auslöste, war unspektakulär: **Wer füllt `savedUrls`?**

```bash
grep -rn "markSaved(" app/src/main/java/
```

> `extraction/JsBridge.kt:108` (Definition) · `ui/browser/BrowserScreen.kt:632` —
> **eine** Aufrufstelle.

Und die liegt in der Schleife hinter „Alle speichern". Nicht in
`saveDetectedModel` — dem Weg, den der einzelne Download-Knopf nimmt.

### Befund 1: Das Häkchen fehlte

Wer ein Modell einzeln speichert, sieht danach weiter den Download-Knopf. Die
App weiß längst, dass das Modell in der Bibliothek liegt — sie sagt es nur nicht.
Ein zweiter Klick läuft dann in den `existsForUrl`-Zweig und meldet „schon in der
Bibliothek". Der Nutzer erfährt erst beim Klick, was er hätte sehen sollen.

### Befund 2: Das Häkchen log

In der Sammel-Schleife stand der Aufruf **hinter** dem `catch`:

```kotlin
all.forEachIndexed { index, model ->
    try {
        val outcome = container.repository.downloadIfNew(...)
        if (outcome.wasNew) ok++ else skipped++
    } catch (e: Exception) {
        failed++
        failedBy.add(SaveFailure.classify(e).cause)
    }
    withContext(Dispatchers.Main) {
        bridge.markSaved(model.url)        // auch nach dem Fehler
    }
}
```

Ein fehlgeschlagener Download wurde als gespeichert markiert. Das ist schlimmer
als ein falsches Häkchen, denn das Häkchen ist die **einzige** Anzeige für
„liegt schon da". Ein Modell, das nie ankam, lässt sich über diesen Weg nicht
mehr speichern: Der Knopf ist zu einem Häkchen geworden, und ein erneuter
Versuch ist nicht mehr auslösbar.

### Der Fix

Die Regel steht als eigene, prüfbare Funktion — die Frage lautet nicht „wurde
etwas heruntergeladen", sondern „liegt das Modell jetzt in der Bibliothek":

```kotlin
fun saved(outcome: Outcome): Boolean = when (outcome) {
    is Outcome.Saved -> true
    is Outcome.AlreadyThere -> true      // fürs Häkchen zählt beides
    is Outcome.Failed -> false           // der Knopf muss bleiben
}
```

An den Aufrufstellen:

1. `markSaved` wandert in den `try`-Zweig, unmittelbar nach `wasNew/skipped`.
2. `saveDetectedModel` meldet auf **allen vier** Erfolgspfaden: „schon
   vorhanden" (vor dem Download), „schon vorhanden" (nach dem Download),
   gepackte Geschwister und unkomprimiert gespeichert.

Die beiden Zweige „schon vorhanden" setzen das Häkchen mit Absicht: Dort wurde in
diesem Lauf nichts geschrieben, aber das Modell liegt in der Bibliothek — und
genau das bedeutet das Häkchen.

### Was der Test festhält

`SavedUrlRuleTest` (7 `@Test`): neu gespeichert, schon vorhanden und
fehlgeschlagen werden unterschieden; Fehlschlag und Erfolg sind nicht derselbe
Wert; das Fragment ändert den Schlüssel nicht; und zwei Wächter im Quelltext —
`markSaved` steht **vor** dem `catch` der Sammel-Schleife, und
`saveDetectedModel` meldet auf vier Erfolgspfaden.

Gegenprobe gegen `origin/main`:

| Prüfung | alt | neu |
|---|---|---|
| `markSaved` vor dem `catch` | **False** | True |
| Häkchen-Aufrufe in `saveDetectedModel` | **0** | 4 |
| `markSaved` gesamt | 1 | 5 |

Kotlin-Tests: 920 → **927**.

### Grenzen

Der Test prüft Quelltextstruktur und die Regel — nicht, ob Compose das Häkchen
tatsächlich zeichnet. Es gibt in der Sandbox kein JDK und keinen Emulator.

Der Schlüssel-Vergleich hängt an `UrlKey.of`; `SavedUrlRule.key` benutzt dieselbe
Funktion wie `model.normalizedKey`. Dass beide Wege übereinstimmen, ist damit
belegt — nicht, dass `UrlKey.of` die richtige Normalisierung ist. Das war Kapitel
105 und ist abgeschlossen.

## 154. Der Merksatz driftet von der Bibliothek weg

Kapitel 153 endete mit einem Häkchen, das auf allen vier Erfolgspfaden gesetzt
wird. Dieses Kapitel fragt weiter: **Wer nimmt es zurück?**

```bash
grep -rn "_savedUrls.update\|markSaved(\|resetDetected(" app/src/main/java/
```

Zwei Schreibzugriffe: `markSaved` hängt an, `resetDetected` leert. Und
`resetDetected` hängt an `onPageStarted`. Nichts davon kennt die Bibliothek.

Damit gibt es zwei Wege, auf denen `savedUrls` von `observeModels()` abdriftet —
die Bibliothek und der Merksatz sind zwei Wahrheiten über denselben Sachverhalt.

### Befund 1: Löschen nimmt das Häkchen nicht zurück

```kotlin
suspend fun delete(model: ExtractedModelEntity) = withContext(Dispatchers.IO) {
    fileStore.delete(model.filePath)
    model.thumbnailPath?.let { fileStore.delete(it) }
    dao.delete(model)
    if (lastSavedModelId == model.id) lastSavedModelId = null
}
```

Datei, Vorschaubild, Zeile — alles weg. `savedUrls` bleibt. Wer ein Modell
löscht und auf dieselbe Seite zurückkehrt, sieht dort ein Häkchen für ein
Modell, das nicht mehr existiert. Und weil das Häkchen den Knopf **ersetzt**,
ist der Weg zu diesem Modell versperrt: Er lässt sich nicht einmal mehr
versehentlich erneut speichern.

Das ist derselbe Mechanismus wie in Kapitel 153, nur andersherum: nicht
„Häkchen, wo keines hingehört" durch einen Fehlschlag, sondern durch eine
Löschung.

### Befund 2: Der Seitenwechsel löscht alle Häkchen

```kotlin
override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
    ...
    bridge.resetDetected()     // leert _detected UND _savedUrls
```

Der Kommentar an dieser Stelle begründet das für `_detected` — Modelle der
vorherigen Seite sollen nicht auf der neuen erscheinen. Für `_savedUrls` ist die
Begründung falsch: Ob ein Modell in der Bibliothek liegt, hängt nicht an der
gerade geladenen Seite. Nach einem Seitenwechsel und der Rückkehr sind alle
Häkchen weg, obwohl nichts gelöscht wurde — auch Kapitel 153 rückwärts.

### Fix: ableiten statt pflegen

Ein weiterer Pflegepunkt (`delete` meldet zurück, `resetDetected` fragt nach)
wäre der dritte Ort, der dieselbe Wahrheit führt. Stattdessen wird der Satz
gebildet:

```kotlin
fun fromLibrary(library: List<ExtractedModelEntity>): Set<String> =
    library.mapNotNullTo(HashSet(library.size)) { model ->
        model.sourceUrl.takeIf { it.isNotBlank() }?.let { UrlKey.of(it) }
    }
```

`BrowserScreen` beobachtet die Bibliothek über denselben Flow, den auch
`LibraryScreen` benutzt:

```kotlin
val libraryModels by remember(container.repository) {
    container.repository.observeModels()
}.collectAsState(initial = emptyList())
val savedUrls = SavedUrlRule.fromLibrary(libraryModels)
```

Was nicht in der Bibliothek liegt, kann kein Häkchen haben. Was dort liegt,
bekommt eines. `bridge.savedUrls` wird nicht mehr gelesen.

### Der Fehler in meinem ersten Fix

Der erste Versuch vereinigte den abgeleiteten Satz mit dem Brücken-Satz:

```kotlin
val abgeleitet = library.mapNotNull { ... }
return abgeleitet + extra        // extra = bridge.savedUrls
```

Die Begründung war eine Annahme: Die Bibliothek laufe der Anzeige nach, der
Zuschlag überbrücke den Moment. **Die Gegenprobe widerlegte das** — Befund 1
blieb bei `alt=True`, weil `markSaved` beim Löschen nicht zurückgenommen wird und
der Schlüssel die Vereinigung überlebte. Der Zuschlag brachte genau den Fehler
zurück, den er beheben sollte.

Und er war überflüssig: `dao.insert` läuft **vor** `reportSaved` (Kapitel 151),
und `observeModels()` ist ein Room-Flow, der die neue Zeile selbst emittiert.
Ohne Zuschlag stimmen beide Fälle.

### Was der Test festhält

`LibrarySavedUrlTest` (7 `@Test`): ein Modell in der Bibliothek bekommt ein
Häkchen; ein gelöschtes verliert es; nach einem Seitenwechsel bleiben beide
Häkchen; kein Zuschlag aus der Brücke; leere und fehlende Quell-URLs erzeugen
keinen Schlüssel (sonst wäre `contains("")` für jedes Modell ohne URL wahr);
Fragment und Query ändern den Schlüssel nicht; und ein Wächter im Quelltext —
`val savedUrls by bridge.savedUrls` darf nicht mehr vorkommen, `fromLibrary` und
`observeModels` müssen je genau einmal stehen.

Gegenprobe gegen `origin/main` (Python-Nachbau beider Sätze):

| Fall | alt | neu | |
|---|---|---|---|
| gespeichert, in der Bibliothek | Häkchen | Häkchen | gleich |
| **gelöscht** | Häkchen | **kein Häkchen** | Fehler behoben |
| **nach Seitenwechsel** | kein Häkchen | **Häkchen** | Fehler behoben |

Dazu im Quelltext: Brücken-Satz direkt `1 → 0`, `fromLibrary` `0 → 1`,
`observeModels` `0 → 1`.

Kotlin-Tests: 927 → **934**.

### Grenzen

Der Test kann nicht ausführen, was er prüft — kein JDK, kein Emulator. Geprüft
werden die Ableitung und die Verdrahtung im Quelltext, nicht ob Room tatsächlich
emittiert.

`bridge.savedUrls` bleibt bestehen und wird weiter gefüllt; gelesen wird es nicht
mehr. Ein Rückbau wäre ein eigener Schritt (wie bei `savedCount` in Kapitel 151).

Eine Lücke bleibt bewusst offen: Ein Modell, dessen **Datei** verschwunden ist,
aber dessen Zeile noch steht, gilt weiterhin als gespeichert — bis
`pruneMissingFiles` läuft. Das ist ein eigener Befund.

## 155. Aufräumen kannte nur eine Richtung

Kapitel 154 endete mit einer offengelegten Lücke: Ein Modell, dessen Datei
verschwunden ist, dessen Zeile aber steht, gilt bis `pruneMissingFiles` als
gespeichert. Beim Nachmessen dieser Funktion fiel die andere Richtung auf.

### Der Aufräumlauf

```kotlin
suspend fun pruneMissingFiles(): Int = withContext(Dispatchers.IO) {
    val missing = dao.allOnce().filter { !File(it.filePath).exists() }
    missing.forEach {
        it.thumbnailPath?.let { t -> fileStore.delete(t) }
        dao.delete(it)
    }
    missing.size
}
```

Die eine Frage lautet: **Gibt es zu jedem Eintrag eine Datei?** Wenn nicht, weg
damit. Die umgekehrte Frage wird nirgends gestellt: **Gibt es zu jeder Datei
einen Eintrag?**

### Warum die zweite Richtung zählt

Der Schreibpfad lädt sie ein, denn er schreibt in dieser Reihenfolge:

```kotlin
val file = fileStore.saveModel(bytes, format)   // Datei liegt jetzt da
insertRecord(file = file, …)                    // … und erst jetzt der Eintrag
```

Bricht zwischen den beiden Zeilen etwas ab — der Prozess wird beendet, der
Speicher ist voll, `insertRecord` wirft — dann bleibt die Datei liegen. Sie ist
für den Nutzer unsichtbar, denn die Bibliothek zeigt Einträge. Und keine
Reinigung erfasst sie: `pruneMissingFiles` sucht Dateien zu Einträgen, nicht
Einträge zu Dateien.

Die Folgen sind leise und dauerhaft: Die Datei belegt Platz bis zur
Deinstallation. Die Einstellungen zeigen den Verbrauch, „Aufräumen" meldet
„nichts zu tun" — und der Nutzer kann die Differenz zwischen beiden Zahlen nicht
auflösen. Für diese App mit 512-MB-Exporten und 1-GB-Gesamtlimit ist das
relevant.

Dass die Aufräumfunktion überhaupt selbst aufräumt, war übrigens ein
Unterschied in derselben Klasse: `saveModelStream` löscht die angebrochene Datei
im `catch` (`file.delete()`), `saveModel` tut das nicht. Bei einem Abbruch
*innerhalb* der Funktion bleibt dort also eine Datei zurück, die niemand kennt.

### Der Fix

Eine reine Verzeichnisoperation, absichtlich konservativ:

```kotlin
internal fun orphans(ordner: File, known: Set<String>, now: Long = …): List<File> {
    val bekannt = known.mapNotNullTo(HashSet(known.size)) { File(it).name.takeIf { n -> n.isNotBlank() } }
    return ordner.listFiles()
        ?.filter { it.isFile }
        ?.filter { datei ->
            datei.name !in bekannt &&
                OWN_NAME.matches(datei.name) &&
                now - datei.lastModified() > ORPHAN_GRACE_MS
        }
        ?.sortedBy { it.name }
        .orEmpty()
}
```

Drei Bedingungen, alle drei nötig:

1. **Kein Eintrag** — verglichen über den **Dateinamen**, nicht den Pfad:
   `known` enthält Pfade aus der Datenbank, der Lauf arbeitet im Modellordner.
2. **Eigener Name** — Muster `<millis>_<seq>[_stream].<endung>`. Nur solche
   Dateien legt `ModelFileStore` selbst an. Ein fremder Name kann von einem
   Export, einer älteren Version oder dem System stammen und wird nicht
   angefasst.
3. **Schonfrist von einer Stunde** — der Eintrag entsteht unmittelbar nach dem
   Schreiben. Ein Aufräumlauf im selben Moment sähe eine Datei ohne Eintrag, die
   eine Millisekunde später einen bekommt, und würde ein frisch gespeichertes
   Modell löschen.

Im Aufräumlauf:

```kotlin
val verbliebene = dao.allOnce().mapTo(HashSet()) { it.filePath }
fileStore.deleteOrphans(verbliebene)
```

### Was der Test festhält

`OrphanFileTest` (10 `@Test`) — mit einem echten `TemporaryFolder`, nicht mit
Attrappen: eine Datei ohne Eintrag ist eine Waise; eine mit Eintrag bleibt; der
Vergleich läuft über den Dateinamen (der blosse Name schützt ebenfalls); eine
frische Datei bleibt; fremde Namen bleiben; das `_stream`-Muster wird erkannt;
ein gemischter Ordner meldet genau eine Waise; ohne Waisen ist die Liste leer;
ein fehlendes Verzeichnis ergibt eine leere Liste statt eines Absturzes; und ein
Wächter im Quelltext — `pruneMissingFiles` ruft `deleteOrphans` und liest die
bekannten Pfade aus der Datenbank.

Gegenprobe gegen `origin/main`:

| Prüfung | alt | neu |
|---|---|---|
| `orphans` definiert | **fehlt** | vorhanden |
| `deleteOrphans` definiert | **fehlt** | vorhanden |
| `pruneMissingFiles` ruft `deleteOrphans` | **fehlt** | vorhanden |
| Fall „Datei ohne Eintrag" | **0 gemeldet** | 1 gemeldet |
| Fall „Eintrag ohne Datei" | 1 gemeldet | 1 gemeldet (unverändert) |

Die letzte Zeile ist Absicht: Die bestehende Richtung darf sich nicht ändern.

Kotlin-Tests: 934 → **944**.

### Grenzen

Der Test läuft gegen ein echtes Dateisystem im Temp-Verzeichnis, aber nicht
gegen Androids `filesDir`. Dass `orphans` den richtigen Ordner bekommt, prüft
der Quelltext-Wächter, nicht ein Lauf.

Die Schonfrist ist eine Setzung, keine Messung: Eine Stunde ist großzügig
gewählt, weil Waisen durch Abbrüche entstehen und nicht durch schnelle Abläufe.
Ein Aufräumlauf unmittelbar nach einem Abbruch lässt die Waise also liegen — sie
verschwindet beim nächsten.

Nicht behoben: `saveModel` räumt bei einem Abbruch innerhalb der Funktion nicht
auf, `saveModelStream` schon. Der Aufräumlauf fängt den Fall inzwischen ab, aber
die Asymmetrie in derselben Klasse bleibt — ein eigener Schritt.

Weiterhin offen (aus Kapitel 154): Eine Zeile, deren Datei fehlt, gilt bis zum
nächsten Aufräumlauf als gespeichert. Das Häkchen zeigt dann auf eine Datei, die
sich nicht öffnen lässt.

## 156. 38 von 60 Texten standen ungeprüft da

Der Anlass war ein Verdacht: **Zeigt jede Format-Funktion die Werte, die sie
bekommt?** Ein Satz wie „Speichere 1 von 4 …" hat zwei Parameter; verschluckt
eine Fassung den zweiten, steht dort „Speichere 1 …" — vollständig aussehend und
falsch.

### Die Messung

Ein Skript über alle 60 Format-Funktionen aus dem Interface `Strings.kt`, beide
Sprachdateien, mit Klammerbilanz statt Zeilenmuster (der erste Versuch zog
Literale aus Folgefunktionen mit und meldete elf Fehlalarme):

| Prüfung | Ergebnis |
|---|---|
| Jeder Parameter erscheint im Satz — DE | 0 von 60 abweichend |
| Jeder Parameter erscheint im Satz — EN | 0 von 60 abweichend |
| DE und EN nennen dieselben festen Zahlen | 0 von 60 abweichend |

**Der Verdacht war falsch.** Die Texte sind in Ordnung — in beiden Sprachen,
für alle 60 Funktionen. Dieses Kapitel hat keinen Textfehler gefunden, sondern
eine Lücke im Schutz.

### Nachtrag: die Messung war zu optimistisch

Der erste Testlauf in der CI war **rot** — an `previewUnsupportedFmt`:

```kotlin
override fun previewUnsupportedFmt(format: String) =
    "Das Format ${format.uppercase()} kann die Vorschau nicht laden. " + …
```

Der Wert `format` kommt im Satz vor, er wird nur weiterverarbeitet
(`.uppercase()`). Mein Messskript suchte `$format` und `${format}` — beides steht
dort nicht. Es hatte den Fall vorher als Fehlalarm eingestuft, und die Tabelle
oben meldete „0 von 60", obwohl die Prüfung diesen Text nicht hätte durchgehen
lassen dürfen.

Die Prüfung sucht jetzt `$name` **und** `${name…`, also auch weiterverarbeitete
Werte. Damit sind alle 60 grün — und die frühere Zahl war an genau einer Stelle
zu freundlich. Das ist der zweite Fall in dieser Reihe, in dem die Gegenprobe
einen Fehler im *Fix* fand statt im Code (nach Kapitel 154).

### Die eigentliche Lücke

| | |
|---|---|
| Format-Funktionen im Interface | 60 |
| von Tests **aufgerufen** | **22** |
| von keinem Test genannt | **38** |

`StringsParityTest` prüft, dass die Felder gefüllt sind, dass DE und EN sich
unterscheiden, und ruft eine Stichprobe von zwölf Funktionen auf. Die
übrigen 48 standen da, ohne dass irgendetwas ihre Ausgabe ansah.

Ein verschluckter Wert hätte den Test bestanden. Der Satz sieht vollständig
aus — es fehlt nur eine Zahl.

### Der Wächter

Statt 38 einzelne Stichproben zu schreiben (die nächste Funktion hätte wieder
keine), prüft der Test **alle 60 strukturell** — über den Quelltext, weil die
Parameternamen zur Laufzeit nicht mehr sichtbar sind:

```kotlin
val nichtGezeigt = params.filter { p ->
    !lits.contains("\$$p") && !lits.contains("\${$p}")
}
```

Aus dem Interface kommen Name und Parameterliste, aus der Sprachdatei der
Rumpf (Klammerbilanz bis zur nächsten Member-Deklaration) und daraus die
String-Literale ohne Kommentare.

Vier Tests: die Zahl der Funktionen (damit der Wächter nicht still weniger
prüft), die Prüfung für DE, für EN, und der Gleichlauf der festen Zahlen
zwischen beiden Sprachen. Dazu eine Gegenprobe am Modell, die belegt, dass die
Prüfung überhaupt greifen kann.

### Was der Wächter gefunden hätte

Die Gegenprobe am echten Quelltext, künstlich verfälscht:

```kotlin
override fun savingFmt(index: Int, total: Int) = "Speichere $index …"   // total fehlt
```

| Prüfung | Ergebnis |
|---|---|
| alte Stichprobe (`savingFmt(1, 4).contains("1")`) | **grün** — der Satz zeigt ja eine Zahl |
| neue Prüfung | **rot**: `savingFmt zeigt ['total'] nicht` |

Das ist der Unterschied: Die Stichprobe fragt „kommt *ein* Wert an", der
Wächter fragt „kommt *jeder* Wert an".

Kotlin-Tests: 944 → **949**.

### Grenzen

Der Test liest Quelltext, keine Laufzeitwerte. Er kann nicht sehen, ob ein Satz
den Wert an der *richtigen Stelle* zeigt — `"$total von $index"` bestünde. Ob
der Satz stimmt, entscheidet weiterhin das Lesen.

Für die 38 nie aufgerufenen Funktionen gilt: Der Wächter sagt, dass jeder
Parameter im Text steht — nicht, dass die Funktion bei einem echten Aufruf
sinnvollen Text liefert. Eine Funktion, die `index` und `total` vertauscht,
bliebe unsichtbar.

Die Lücke bei den festen Zahlen ist enger als sie klingt: Verglichen werden nur
Ziffern in den String-Literalen. Ein deutscher Satz, der „drei" schreibt und ein
englischer, der „3" schreibt, fiele nicht auf.

## 157. Die Navigation versprach eine Wiederherstellung, die es nicht gab

`ThreeDNavHost` navigiert zwischen den Tabs so:

```kotlin
navController.navigate(tab.route) {
    popUpTo(Routes.BROWSER) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
```

`saveState` und `restoreState` sind eine Zusage: Der Zustand des Ziels wird
gesichert und beim Zurückkehren wiederhergestellt. Der Code liest sich, als
wäre an den Tab-Wechsel gedacht worden.

### Was tatsächlich gesichert wird

`restoreState` stellt wieder her, **was Compose sichern kann**. Ein `remember`
ist das nicht: Es überlebt Neuzusammensetzungen, nicht das Verlassen des Ziels.

```bash
grep -n "var search by\|var favoritesOnly by\|var sortMode by" LibraryScreen.kt
```

> `var search by remember { mutableStateOf("") }`
> `var favoritesOnly by remember { mutableStateOf(false) }`
> `var sortMode by remember { mutableStateOf(SortMode.NEWEST) }`

Alle drei — und die Mehrfachauswahl — hingen an `remember`. Ebenso sechs weitere
Zustände des Bildschirms.

Folge: Wer in der Bibliothek sucht, zu den Einstellungen wechselt und
zurückkommt, findet eine **leere Suche und die Standardsortierung** vor. Dasselbe
nach dem Öffnen eines Details. Für den Nutzer sieht das aus wie ein Fehler der
App — die Suche ist verschwunden, obwohl er nichts gelöscht hat.

Besonders unangenehm bei der Auswahl: Wer sechs Modelle markiert, in die
Einstellungen wechselt und zurückkommt, hat eine leere Auswahl. Nichts hat sie
beendet.

### Der Gegensatz im selben Projekt

`SetupWizard` und `HelpScreen` machen es richtig:

```bash
grep -n rememberSaveable SetupWizard.kt HelpScreen.kt
```
> `var step by rememberSaveable { mutableIntStateOf(0) }`
> `var query by rememberSaveable { mutableStateOf("") }`

Die Bibliothek war die Ausnahme — und der einzige Bildschirm, für den ein
Tab-Wechsel den Zustand verliert.

### Der Fix

Drei Zustände auf `rememberSaveable`, plus ein Saver für den Sortiermodus:

```kotlin
var search by rememberSaveable { mutableStateOf("") }
var favoritesOnly by rememberSaveable { mutableStateOf(false) }
var sortMode by rememberSaveable(stateSaver = SortModeSaver) { mutableStateOf(SortMode.NEWEST) }
```

Der Saver sichert den **Namen**, nicht `ordinal`:

```kotlin
private val SortModeSaver = Saver<SortMode, String>(
    save = { it.name },
    restore = { name -> runCatching { SortMode.valueOf(name) }.getOrNull() }
)
```

Ein gespeicherter `ordinal` hinge an der Reihenfolge der Enum-Einträge. Ein
späteres Umsortieren änderte stillschweigend die Bedeutung des gesicherten
Werts — die Bibliothek sortierte dann anders als beim letzten Mal, ohne dass
irgendwo ein Fehler aufträte.

Die Auswahl bekommt einen `listSaver`:

```kotlin
rememberSaveable(saver = listSaver(save = { it.toList() }, restore = { it.toSet() })) {
    mutableStateOf(emptySet<Long>())
}
```

Bewusst **nicht** gesichert: `showSortMenu`. Ein Menü, das nach der Rückkehr
unerwartet offen steht, wäre kein wiederhergestellter Zustand, sondern ein
Überrest. Dasselbe gilt für `showDeleteSelection`, `dbError` und die
Dialog-Flags — ein Fehlerbildschirm oder ein Bestätigungsdialog soll nach einem
Tab-Wechsel nicht wieder auftauchen.

### Was der Test festhält

`LibraryStateRestoreTest` (10 `@Test`): Suche, Favoritenfilter und Sortiermodus
hängen an `rememberSaveable`; `showSortMenu` bleibt bewusst bei `remember`; ein
Wächter gegen den Rückfall (kein `search`/`favoritesOnly`/`sortMode` an einem
blossen `remember`); der Saver sichert den Namen und nicht `ordinal`; jeder
Modus kommt durch save/restore unverändert zurück; ein unbekannter Name ergibt
`null` statt eines Absturzes; die Auswahl nutzt `rememberSaveable` mit
`listSaver`; ein gesicherter Satz kommt vollständig und ohne Doppelte zurück;
und die Navigation verspricht noch, was der Test voraussetzt.

Gegenprobe gegen `origin/main`:

| Prüfung | alt | neu |
|---|---|---|
| Zustände an blossem `remember` | `search, favoritesOnly, sortMode, showSortMenu, showDeleteSelection, dbError, …` | `showSortMenu, showDeleteSelection, dbError, …` |
| davon `search`/`favoritesOnly`/`sortMode` | **3** | **0** |
| `SortModeSaver` vorhanden | fehlt | vorhanden |
| `rememberSelectionState` mit `listSaver` | `remember` | `rememberSaveable` |

Die verbleibenden `remember`-Zustände sind Absicht — sie sind flüchtig und
sollen es bleiben.

Kotlin-Tests: 949 → **959**.

### Grenzen

Der Test prüft Quelltext und die Saver-Logik, nicht das laufende Verhalten der
Navigation. Ob `restoreState` den Zustand tatsächlich zurückbringt, entscheidet
Compose zur Laufzeit; es gibt in der Sandbox weder JDK noch Emulator.

Nicht geprüft: ob **andere** Bildschirme dasselbe Problem haben. `BrowserScreen`
hält seinen Zustand in der `BrowserSession` (bewusst, Kapitel 115),
`SettingsScreen` ist nicht durchsucht.

## 158. Die Hilfe-Suche fand nicht, was auf dem Bildschirm stand

Der Erststart-Fluss (`SetupWizard`, `legalPending`, `LegalNoticeGate`) wurde
zuerst geprüft — und ist sauber: „Überspringen" gibt es nur auf dem ersten
Schritt, auf dem Schritt „Rechtliches" führt nur „Weiter" und setzt die
Einwilligung, und das `LegalNoticeGate` fängt jeden Weg ab, der ohne
Zustimmung endet. Der Verdacht war falsch; `ConsentFlowTest` hält die Trennung
fest.

Der Befund lag eine Datei weiter, in `HelpScreen`.

### Der Anlass

Die Hilfetexte enthalten Markdown-Marker. `formatHelpText` entfernt sie beim
Rendern:

```kotlin
formatHelpText("Start **wichtig** Ende").text   // → "Start wichtig Ende"
```

Die Suche lief aber gegen den **rohen** Text:

```kotlin
val visible = remember(topics, query) {
    topics.filter { topic ->
        topic.title.contains(needle, ignoreCase = true) ||
            topic.body.contains(needle, ignoreCase = true)     // ← roh
    }
}
```

### Was das kostet

Im Hilfetext steht:

> „1. Geh in den Tab **Browser** und tippe oder füge die Adresse ein."

Auf dem Bildschirm liest der Nutzer **„Tab Browser"**. Gibt er das in die Suche
ein, prüft der Code gegen `Tab **Browser**` — und findet nichts.

| Suchbegriff | alt | neu |
|---|---|---|
| `Tab Browser` | **kein Treffer** | Treffer |
| `Rundknopf unten` | **kein Treffer** | Treffer |
| `wichtig Ende` | **kein Treffer** | Treffer |
| `Browser` | Treffer | Treffer |
| `ohne Marker` | Treffer | Treffer |

Für den Nutzer ist „kein Treffer" nicht von „dazu gibt es keinen Abschnitt" zu
unterscheiden. Der Abschnitt war da; die Suche sah Zeichen, die niemand sieht.

Besonders unangenehm: Die Treffer, die **funktionieren**, sind genau die
einzelnen Wörter (`Browser`). Je präziser der Nutzer sucht, desto eher scheitert
er — die Suche bestraft die richtige Eingabe.

### Der Fix

```kotlin
HelpSearch.visibleText(topic.body).contains(needle, ignoreCase = true)
```

`HelpSearch.visibleText` bildet dieselbe Regel ab wie `formatHelpText`:
`**` verschwindet **paarweise**, ein einzelner Marker bleibt stehen (so rendert
`formatHelpText` ihn auch — Kapitel 122 hielt fest, dass ein Tippfehler im Text
keine Zeile kosten darf).

Die Äquivalenz ist nicht behauptet, sondern gemessen: Über **90** Hilfe- und
Wizard-Texte (45 je Sprache) liefert `visibleText` genau denselben String wie
`formatHelpText(...).text` — **keine Abweichung**. Der Test prüft das an
denselben Fällen wie `HelpTextTest`.

### Was der Test festhält

`HelpSearchTest` (9 `@Test`): einfacher Text bleibt unverändert; Marker
verschwinden wie beim Rendern; mehrere Marker alle; ein einzelner bleibt stehen;
Text nach einem einzelnen Marker bleibt erhalten; die Suche findet einen
Ausdruck **über** eine Fettmarkierung hinweg (mit der Gegenprobe, dass der
Rohtext ihn nicht enthält); der Marker selbst ist kein Suchbegriff mehr;
`visibleText` stimmt mit `formatHelpText(...).text` überein; und ein Wächter im
Quelltext — `topic.body.contains(` darf nicht mehr vorkommen,
`HelpSearch.visibleText(` genau einmal.

Gegenprobe gegen `origin/main`: `topic.body.contains` `1 → 0`,
`HelpSearch.visibleText` `0 → 1`, `object HelpSearch` fehlte ganz. Im Verhalten
drehen sich drei von fünf Suchbegriffen von „kein Treffer" zu „Treffer"; die
beiden, die vorher funktionierten, bleiben unverändert.

Kotlin-Tests: 959 → **968**.

### Grenzen

Der Test prüft `visibleText` gegen `formatHelpText` — beides im selben Projekt,
also nicht gegen die Compose-Darstellung selbst. Die Suche bleibt eine
`contains`-Prüfung ohne Wortgrenzen: „Browser" trifft auch „Browserverlauf".

Nicht geprüft: ob der Wizard inhaltlich das Richtige erklärt. Acht Schritte,
zwei Sprachen — das ist eine redaktionelle Frage, keine des Codes.

## 159. Vier Schreibwege, zwei Verhalten

Kapitel 155 hatte einen Nebenbefund notiert: `saveModelStream` löscht die
angebrochene Datei im `catch`, `saveModel` nicht. Beim Nachmessen waren es
**vier** Schreibwege:

| Funktion | Sicherung vorher |
|---|---|
| `saveModelStream` | ja — `catch { file.delete() }` |
| `saveModel` | **nein** |
| `saveThumbnail` | **nein** |
| `adoptFile` (Kopier-Zweig) | **nein** |

Drei von vier Stellen hatten keine. Dieselbe Klasse, dieselbe Aufgabe, drei
verschiedene Antworten — je nachdem, ob der Autor beim Schreiben daran gedacht
hatte.

### Was ein Abbruch kostet

`write` kann mitten im Schreiben scheitern. Der realistische Fall ist
`ENOSPC`: Der Speicher läuft voll, nachdem einige hundert Megabyte geschrieben
wurden. Der `use`-Block schließt den Strom, die Ausnahme steigt auf — und die
Datei bleibt liegen.

Sie heisst wie ein Modell, ist keines, und erscheint in keiner Liste. Der
Aufräumlauf aus Kapitel 155 holt sie erst nach einer Stunde, und nur wenn ihr
Name dem Muster von `uniqueFile` entspricht.

Am unangenehmsten bei `adoptFile`: Das ist der Weg für Szene-Exporte. Bricht
das Kopieren ab, liegt eine halbe Datei im Modellordner, und die **Quelle**
bleibt zusätzlich liegen — sie wird nur nach vollständigem Kopieren gelöscht.
Aus einem Abbruch werden zwei Dateien.

### Der Fix: eine Stelle

```kotlin
private fun writeOrDiscard(file: File, schreiben: (FileOutputStream) -> Unit): File {
    try {
        FileOutputStream(file).use { out -> schreiben(out) }
    } catch (e: Exception) {
        runCatching { file.delete() }
        throw e
    }
    return file
}
```

Alle vier Wege benutzen sie jetzt:

```kotlin
fun saveModel(...)        = writeOrDiscard(file) { out -> out.write(bytes) }
fun saveThumbnail(...)    = writeOrDiscard(file) { out -> out.write(bytes) }
fun saveModelStream(...)  = writeOrDiscard(file) { out -> StreamCopy.copy(input, out, maxBytes) }
fun adoptFile(...)        = writeOrDiscard(target) { out -> /* Kopie */ }
```

Zwei Entscheidungen darin:

**`runCatching { file.delete() }`** — der Löschversuch darf den ursprünglichen
Fehler nicht verdecken. Scheitert er (etwa weil das Verzeichnis weg ist), ist die
Ausnahme vom Schreiben die interessante — „kein Speicherplatz" nützt dem Nutzer
mehr als „Löschen fehlgeschlagen".

**Der `FileOutputStream` steht nur noch an einer Stelle.** Vorher an vier. Jedes
neue Schreibziel war damit eine neue Gelegenheit, die Sicherung zu vergessen —
genau das war dreimal passiert.

### Was der Test festhält

`WriteFailureTest` (6 `@Test`), gegen ein echtes `TemporaryFolder`: In das
Lambda wird ein Teil geschrieben, dann geworfen — so lässt sich `ENOSPC`
nachstellen, ohne den Speicher zu füllen. (Der erste Versuch erbte von
`FileOutputStream`, um nach einer Byte-Zahl zu scheitern; das öffnete einen
zweiten Strom auf dieselbe Datei, während die Sicherung sie löschte. Verworfen.)

- ein erfolgreicher Schreibvorgang hinterlässt die Datei (1024 Bytes)
- ein gescheiterter hinterlässt **keine** halbe Datei
- die Gegenprobe: ohne Sicherung bleibt die Datei mit den geschriebenen Bytes
  liegen (angebrochen, >0 und <1000)
- der ursprüngliche Fehler kommt beim Aufrufer an, nicht der Löschfehler
- `FileOutputStream(` kommt im Quelltext **genau einmal** vor
- `writeOrDiscard(` genau fünfmal (vier Aufrufe plus Definition)
- `StreamCopy.copy(input, out, maxBytes)` bleibt erhalten — die Grenzprüfung
  darf beim Umbau nicht mit verschwinden

Gegenprobe gegen `origin/main`:

| Prüfung | alt | neu |
|---|---|---|
| `FileOutputStream(`-Stellen | **4** | 1 |
| `writeOrDiscard` | **fehlt** | 5 (Definition + 4 Aufrufe) |
| `saveModel` gesichert | **nein** | ja |
| `saveModelStream` gesichert | ja | ja |
| `saveThumbnail` gesichert | **nein** | ja |
| `adoptFile` (Kopier-Zweig) gesichert | **nein** | ja |

Kotlin-Tests: 968 → **974**.

### Grenzen

`ENOSPC` ist nachgestellt, nicht erzeugt. Der Test braucht weder Android noch
ein volles Dateisystem — er prüft die Sicherung, nicht den Fehler selbst.

Die Schreibfunktionen leben in einer Klasse mit `Context`-Abhängigkeit und sind
deshalb nicht direkt aufrufbar; der Test prüft `writeOrDiscard` als Nachbau
**derselben Form** und die Struktur im Quelltext. Dass beide übereinstimmen, ist
gelesen, nicht erzwungen — ein Auseinanderlaufen fiele erst auf dem Gerät auf.

Ein Fall bleibt: Stirbt der Prozess mitten im Schreiben, greift kein `catch`.
Dafür ist der Aufräumlauf aus Kapitel 155 da.

## 160. Die Meldung der alten Seite stand auf der neuen

### Befund

`resetDetected()` heißt so, weil es den Zustand der Brücke für eine neue Seite
zurücksetzt. Aufgerufen wird es in `onPageStarted`
(`ExtractorWebViewClient`, Zeile 404). Es leerte zwei Dinge:

```kotlin
fun resetDetected() {
    _detected.update { emptyList() }     // Fundliste
    _savedUrls.update { emptySet() }     // Merksatz
}
```

Die Brücke hält aber **vier** Dinge, die sichtbar werden: dazu `_messages`,
`_errors` und die beiden Zähler `_messageCount`, `_errorCount`. Keine der vier
wurde geleert. Sie werden nur auf die letzten fünf gekürzt — und die
Oberfläche liest sie als **ganzen Satz**:

* `localizedAll(t)` verbindet **alle** Meldungen mit `" - "`,
* die Fehlerzeile nimmt `errors.lastOrNull()`.

Die Folge: Wer auf Seite A einen Export versucht (drei Verluste gemeldet,
Kapitel 146), dann auf Seite B wechselt und dort etwas speichert, sieht:

```
Materialien gingen verloren - Animationen gingen verloren - ... - Modell gespeichert
```

Die Rückmeldung der neuen Seite trägt die Fehler der alten. Beim Fehler-Weg ist
es unangenehmer: Dort steht **nur** der alte Fehler, denn `lastOrNull()` nimmt
den letzten Eintrag — und der ist von der vorigen Seite. Die erste Aktion auf
der neuen Seite sieht aus, als wäre sie gescheitert.

### Fix

`resetDetected()` ruft jetzt `resetMessages()` auf, das beide Listen leert und
beide Zähler auf 0 zieht — per `update`, weil `onPageStarted` im UI-Thread
läuft, `pushMessage`/`pushError` aber aus `Dispatchers.IO` kommen.

Dass die Zähler mit zurückgehen, ist kein Beiwerk: Die Oberfläche hängt an
Zähler **und** Liste (`LaunchedEffect(messageCount)`), und der Zähler ist es,
der eine zweite gleiche Meldung sichtbar macht (Kapitel 106). Bliebe er oben,
gälte `count > savedBefore` für eine Meldung, die es nicht mehr gibt.

### Gegenprobe

Regel gegen beide Stände, `Reset-Rumpf enthält "resetMessages()"`:

| Prüfung | `origin/main` | neu |
|---|---|---|
| `resetDetected` ruft `resetMessages()` | **nein** | ja |
| `_messages` wird geleert | **nein** | ja |
| `_errors` wird geleert | **nein** | ja |
| `_messageCount` → 0 | **nein** | ja |
| `_errorCount` → 0 | **nein** | ja |
| Direktes `value =` auf den vier Flows | nein | nein (bewusst gleich) |

Der Nachbau in `MessageResetTest` zeigt den Unterschied am Zustand: Nach
`pushMessage` + `pushError` und dem **alten** Reset stehen beide Einträge noch
da, und die nächste Rückmeldung enthält `no-geometry`. Nach dem neuen Reset
sind beide Listen leer und beide Zähler 0.

6 neue `@Test` in `MessageResetTest`. 974 → **980** Kotlin-Tests, JS 235/0.

### Grenzen

Geleert wird beim **Beginn** einer neuen Seite, nicht beim Verlassen der alten.
Ein Fehler, der nach `onPageStarted` aus einem noch laufenden Export der alten
Seite eintrifft, landet damit auf der neuen — das Fenster ist klein (die
Export-Kette wird beim Seitenwechsel abgebrochen, Kapitel 119), aber es
existiert. Ganz schließen ließe es sich nur mit einer Seitenkennung an jeder
Meldung; das wäre ein eigener Umbau.

Nicht geändert: `_savedUrls` und `_savedCount` werden weiterhin gefüllt, aber
von niemandem mehr gelesen, seit Kapitel 151/154 den Merksatz aus der
Bibliothek ableiten. Toter Zustand, aber harmlos — er kostet ein `update` pro
Speichervorgang und keine Zeile Verhalten. Ein Rückbau wäre Aufräumen ohne
Befund.

Ein Nebenbefund beim Schreiben des Tests: `tools/kt-bilanz.py` zählt Klammern
**in** Zeichenketten mit, obwohl der Kopfkommentar des Werkzeugs das Gegenteil
behauptet. Ein Test, der `"\n    }"` als Suchmuster braucht, steht damit auf
−1, obwohl der Code stimmt. Umgangen mit `0x7D.toChar()` statt eines Literals.
Das Werkzeug selbst bleibt unangetastet: Es ist bei allen bisherigen Kapiteln
die Grundlage der Zählung, und ein Wechsel der Zählweise würde die Bilanzen
früherer Kapitel nachträglich verändern.

## 161. Acht Verluste gesammelt, einer gezeigt — und das war der kleinste

### Befund

Kapitel 146 hatte `ExportFidelity.check` repariert: Statt beim ersten Verlust
abzubrechen, sammelt es jetzt alle in `outcome.all`, sortiert nach Schwere.
Der Kommentar dort sagt es deutlich — "Alle Verluste melden, nicht nur den
ersten." Und `JsBridge.reportFidelity` tat genau das:

```kotlin
outcome.all.forEach { verlust ->
    pushError(BridgeMessages.Kind.SAVED_WITHOUT_ANIMATION, verlust.name)
}
```

Nur: Die Oberfläche zeigt davon **einen** (`errors.lastOrNull()`, Kapitel 160
hat das gerade erst dokumentiert). Und `lastOrNull()` nimmt den **letzten** —
in einer nach Schwere sortierten Liste also den **unwichtigsten**.

Gemessen an `check` sind acht Verluste gleichzeitig möglich:

| Verlust | Bedingung |
|---|---|
| `ANIMATIONS_AND_RIGGING` | Animationen **und** Skins weg |
| `ANIMATIONS_AND_MATERIALS` | Animationen plus Materialien/Texturen weg |
| `ANIMATIONS_ONLY`, `RIGGING_ONLY` | je einzeln |
| `MATERIALS_ONLY`, `TEXTURES_ONLY` | je einzeln |
| `MORPHS_ONLY`, `LIGHTS_ONLY`, `CAMERAS_ONLY`, `METADATA_ONLY` | je einzeln |

Bei einem Export, der nichts davon mitnimmt, schickte die Brücke sieben
Meldungen. Die Liste hält fünf (`.takeLast(5)`) — die **ersten beiden fielen
also schon in der Brücke weg**, darunter `ANIMATIONS_AND_RIGGING`, der
schwerste Fall. Von den fünf verbliebenen zeigte die Oberfläche den letzten:
`METADATA_ONLY`.

Der Nutzer las:

> Datei gespeichert, aber ohne Animation: Metadaten fehlen

während Animationen, Rigging, Materialien, Texturen, Morphs, Lichter und
Kameras ebenfalls weg waren. Die Formulierung ist zudem irreführend: Der Satz
beginnt mit "ohne Animation", gemeint war "ohne Metadaten".

Zweiter Schaden: Die fünf Einträge verdrängten jede andere Meldung aus der
Liste. Eine Fehlermeldung, die während des Exports auflief, war weg.

### Fix

Die ganze Reihe reist in **einer** Meldung, getrennt durch `|`:

```kotlin
pushError(
    BridgeMessages.Kind.SAVED_WITHOUT_ANIMATION,
    outcome.all.joinToString("|") { it.name }
)
```

`BridgeMessages.lostTextOf` zerlegt sie und übersetzt jeden Teil — in der
Reihenfolge, in der sie kommen, also schwerster Verlust zuerst. Ein einzelner
Wert bleibt unverändert (`lostText` fällt dafür durch), damit der häufige Fall
denselben Wortlaut behält.

Ein Zähler bleibt ein Zähler: Sieben Verluste sind **ein** Vorgang, nicht
sieben. Deshalb eine Meldung, nicht sieben.

### Gegenprobe

| Prüfung | `origin/main` | neu |
|---|---|---|
| `pushError` in Schleife über `outcome.all` | **ja** | nein |
| `outcome.all.joinToString` | **nein** | ja |
| `lostTextOf` / `LOST_SEPARATOR` | **fehlt** | vorhanden |
| Meldungen für sieben Verluste | **7** (5 nach Kürzung) | 1 |
| davon sichtbar | **1** — der unwichtigste | alle |
| Einzelner Verlust, Wortlaut | gleich | gleich *(bewusst)* |

`LostLossTextTest` prüft gegen die echten `StringsDe`/`StringsEn`: dass jede
der zehn Kennungen in beiden Sprachen übersetzt wird (kein roher Name im
Satz), dass die Reihenfolge erhalten bleibt, dass leere Trenner (`"A||B"`)
keinen leeren Satz erzeugen und dass `check` weiterhin alle Verluste liefert.

989 Kotlin-Tests (von 980), JS 235/0.

### Grenzen

Der Text wird lang: Sieben Verluste in einem Satz sind ein Bandwurm. Das ist
die bewusste Wahl gegenüber "einer sichtbar, sechs verschwiegen" — und die
Reihenfolge trägt: Wer nur die erste Zeile liest, sieht den schwersten
Verlust. Eine Aufzählung mit Zeilenumbrüchen wäre die nächste Stufe, verlangt
aber eine mehrzeilige Snackbar.

Nicht behoben: Der Satzanfang bleibt "Datei gespeichert, aber ohne Animation",
auch wenn es um Metadaten geht. Das ist ein Sprachproblem in
`bridgeSavedWithoutAnimationFmt` (DE und EN), kein Logikproblem — ein eigener
Befund für ein späteres Kapitel.

Die Grenze von fünf Einträgen in der Fehlerliste bleibt. Sie ist jetzt
weniger schädlich, weil ein Vorgang nur noch einen Eintrag erzeugt, aber
mehrere Vorgänge hintereinander überschreiben sich weiterhin.

## 162. Der Satz behauptete einen Verlust, den es nicht gab

### Befund

Kapitel 161 hat die Verluste eines Exports in einer Meldung zusammengefasst.
Der Rahmen drumherum blieb dabei unangetastet — und er stammte aus einer Zeit,
in denen es nur einen Verlust gab: Animationen.

```
Datei gespeichert, aber ohne Animation: $reason
```

Drei Probleme in einem Satz, und alle drei sind messbar:

**1. „ohne Animation" ist oft falsch.** Der Rahmen gilt für **zehn** Verlustarten.
Fehlen nur Metadaten, liest der Nutzer:

> Datei gespeichert, aber ohne Animation: Metadaten (extras) fehlen im Export
> — Quellenangaben und Zusatzangaben gehen verloren

Der Export hat die Animationen mitgenommen. Der Satz sagt das Gegenteil, und
der Nutzer sucht den Fehler an der falschen Stelle.

**2. „aber" wiegt gegen das Speichern auf.** Bei fehlenden Metadaten ist die
Datei vollständig — „aber" klingt nach einem größeren Schaden, als es ist.

**3. Bei einem echten Animationsverlust steht der Begriff zweimal:**

> Datei gespeichert, aber ohne Animation: Animationen und Rigging fehlen im Export

Ursache: `reason` ist kein Bruchstück, sondern ein **vollständiger Satz** aus
`lostText` — „Animationen und Rigging fehlen im Export". Der Rahmen davor
braucht und darf keine eigene Aussage über den Inhalt treffen.

### Fix

Der Rahmen sagt nur noch, was er weiß: Die Datei ist gespeichert, und es fehlt
etwas. WAS fehlt, sagt der Grund.

| | DE | EN |
|---|---|---|
| alt | `Datei gespeichert, aber ohne Animation: $reason` | `File saved, but without animation: $reason` |
| neu | `Datei gespeichert. Fehlt im Export: $reason` | `File saved. Missing from the export: $reason` |

Die Trennung ist jetzt sauber: der Rahmen kennt nur „gespeichert" und
„fehlt etwas", der Grund kennt das Was. Damit kann der Rahmen nicht mehr
lügen, egal wie viele Verlustarten dazukommen.

### Gegenprobe

Sechs Regeln, gegen den erzeugten Text beider Stände:

| Regel | alt | neu |
|---|---|---|
| kein Animationsverlust im Rahmen (nur Metadaten fehlen) | **ROT** | grün |
| Rahmen wiederholt „Animation" aus dem Grund nicht | **ROT** | grün |
| kein „aber" im Rahmen | **ROT** | grün |
| alle zehn Gründe stehen im Satz | grün | grün *(bewusst)* |
| sagt weiterhin „gespeichert" | grün | grün *(bewusst)* |
| Rahmen genau einmal bei mehreren Gründen | grün | grün *(bewusst)* |

Die drei „gleich"-Zeilen sind Absicht: Was stimmte, bleibt. Die drei roten
waren der Befund.

8 neue `@Test` in `SavedWithoutAnimationTextTest`: Sie prüfen den Rahmen
**allein** (Meldung ohne den Grund), nicht die Trefferzahl im ganzen Satz —
letztere ist bei zwei Vorkommen noch unauffällig, obwohl genau das der Fehler
war. Der erste Anlauf des Tests maß die Zahl und war auf beiden Ständen grün;
erst die Messung des Rahmens trennt die Fälle.

996 Kotlin-Tests (von 989), JS 235/0.

### Grenzen

Eine reine Textänderung — kein Verhalten geändert, keine Kennung angefasst.
Der Name `bridgeSavedWithoutAnimationFmt` bleibt trotzdem irreführend: Er
stammt aus der Zeit, in der es nur Animationen gab. Umbennnen wäre ein
Eingriff in die `Strings`-Schnittstelle (rund 60 Implementierungen und zwei
Sprachdateien) ohne Verhaltensänderung; das gehört nicht in dieses Kapitel.

Der Satz bleibt lang, wenn mehrere Verluste gemeldet werden (Kapitel 161).
Das ist dort schon als Grenze notiert und wird hier nicht besser.

## 163. Ein Häkchen zeigte auf eine Datei, die nicht mehr da war

### Befund

Kapitel 154 hatte eine offene Lücke festgehalten: Eine Datenbankzeile, deren
Modelldatei verschwunden ist, gilt bis `pruneMissingFiles()` weiter als
„gespeichert". Kapitel 154 hatte die Merkliste (`savedUrls`) korrekt auf
`observeModels()` umgestellt — aber die Beobachtung lieferte **Datenbankzeilen**,
nicht Dateien.

Das führt an zwei Stellen zur falschen Aussage:

1. **Browser-Häkchen.** `BrowserScreen` beobachtet `repository.observeModels()`
   und baut daraus `SavedUrlRule.fromLibrary()`. In `BrowserScreen` läuft kein
   Aufräumlauf. Eine verwaiste Zeile kann dort also weiter ein Häkchen setzen,
   obwohl sich das Modell nicht öffnen lässt.
2. **Erneutes Speichern.** `existsForUrl()` fragte nur Room. `findExisting()`
   lieferte einen URL-Treffer ungeprüft zurück. `downloadIfNew()` beendet sich
   dann mit „schon vorhanden" — die fehlende Datei wird nicht nachgeladen.
   Erst wenn der Nutzer die Bibliothek besucht und `pruneMissingFiles()` die
   Zeile entfernt, funktioniert der erneute Versuch.

Der Eintrag war nicht „gespeichert"; er war nur **in der Datenbank vermerkt**.
Diese zwei Wahrheiten waren gleichgesetzt.

### Fix

**Die Beobachtung filtert fehlende Dateien heraus.** `ModelRepository.observeModels()`
prüft jeden Pfad über `File.isFile` und liefert nur vorhandene Modell-Dateien.
`flowOn(Dispatchers.IO)` hält die Dateisystemprüfung vom UI-Thread fern. Beide
Verbraucher — Browser-Häkchen und Bibliotheksliste — bekommen dieselbe
gefilterte Wahrheit.

**URL-Treffer werden verifiziert.** `existsForUrl()` delegiert an
`findExisting()`. Jeder Treffer wird über dieselbe Dateipräsenz-Regel geprüft;
fehlt die Datei, werden Thumbnail und veraltete Zeile entfernt. Die Suche läuft
weiter, damit ein stale Duplikat keinen weiteren gültigen Treffer verdeckt.
Wenn keiner der Kandidaten eine Datei hat, meldet `downloadIfNew()` keinen
falschen Erfolg und kann den Download ausführen.

`pruneMissingFiles()` bleibt zuständig für den umfassenden Aufräumlauf und
verwaiste Modell-Dateien. Die Beobachtung filtert die Anzeige sofort; der
gezielte URL-Zugriff repariert den stale Datensatz bei Bedarf.

### Gegenprobe

| Weg | vorher | jetzt |
|---|---|---|
| `observeModels()` | Room-Liste ungefiltert | nur Pfade mit `isFile` |
| Browser-Merksatz | verwaiste Zeile → Häkchen | Flow liefert die Zeile nicht |
| `existsForUrl()` | DB-Treffer genügt | muss `findExisting()` bestehen |
| Nachladen gleicher URL | stale Treffer beendet den Weg | stale Zeile entfernt, Suche/Download geht weiter |
| Dateisystem-I/O | keine Prüfung | `flowOn(Dispatchers.IO)` |

7 neue `@Test` in `ModelFilePresenceTest`: echte Temp-Dateien (vorhanden,
fehlend, Verzeichnis statt Datei und gemischte Liste) plus Wächter für Flow-
Filter, IO-Dispatcher und stale-Treffer-Bereinigung. Die DAO-Integration läuft
nur in CI; lokal steht kein Android-SDK/JDK zur Verfügung. Der Unit-Test kann
also die Datei-Regel ausführen und die Repository-Verdrahtung schützen, aber
nicht Room selbst starten.

1003 Kotlin-Tests, JS 235/0.

### Grenzen

Die Flow-Prüfung läuft bei jeder Room-Emission über die aktuelle Liste. Für
übliche Bibliotheksgrößen ist das eine Metadatenabfrage pro Eintrag; bei sehr
großen Bibliotheken müsste man das messen. Ein Dateiverlust, der eintritt,
während ein Flow unverändert bleibt, erzeugt selbst keine Room-Emission —
beim nächsten Emissionsereignis ist der Eintrag gefiltert, und der nächste
Aufräumlauf entfernt ihn dauerhaft.

`getModel(id)` liefert weiterhin die Datenbankzeile direkt. Der Detailbildschirm
prüft die Datei und zeigt bereits `MissingFileNotice`; diese Route ist damit
ein eigener, schon behandelter Pfad. Dieses Kapitel ändert nicht die
Lösch-/Export-Semantik und fasst nicht alle Datenbankzugriffe neu.

## 164. Der Zaehler stimmte — die Zwischenereignisse verschwanden

### Befund

Kapitel 151 koppelte Zaehler und Modell-ID in einem `SavedEvent`. Das schloss
eine echte Race-Condition: Der Zaehler gehoerte nicht mehr zu einer anderen
ID. Aber `saved` ist ein `StateFlow` — sein Vertrag ist **aktueller Zustand**,
nicht ein verlustfreies Ereignisprotokoll. Wenn mehrere `reportSaved()`-Aufrufe
passieren, bevor der UI-Collector weiterlaeuft, darf `StateFlow` Zwischenstaende
zusammenfassen.

Der alte Zustand enthielt nur `count` und die **letzte** `modelId`. Der UI-Effekt
verglich `count` mit `savedBefore` und rief `captureThumbnail` genau einmal mit
dieser letzten ID auf. Sprang der Stand etwa von 4 auf 7, wusste die UI zwar,
dass drei Modelle gespeichert worden waren — aber nur ID 7 war noch da. Fuer
IDs 5 und 6 ging die Thumbnail-Zuordnung verloren.

Das ist eine andere Form desselben Fehlers wie Kapitel 151: Die Daten waren
atomar, aber **nicht vollstaendig**. Zustaende zusammenzufassen ist fuer einen
aktuellen Wert korrekt; fuer Ereignisse ist es Datenverlust.

### Fix

`SavedEvent` behaelt jetzt neben dem Zaehler eine Liste `pending` mit jedem
unquittierten `(count, modelId)`-Paar. `reportSaved()` haengt atomar an diese
Liste an. Die UI sammelt den `StateFlow` direkt und arbeitet alle offenen
Eintraege nacheinander ab; nach dem Start der Thumbnail-Aufnahme quittiert sie
die Ereignisnummer. Die atomare Quittierung entfernt nur Eintraege bis zu
jener Nummer — wenn waehrenddessen neue Speicherungen angehaengt werden,
bleiben diese offen.

So darf der StateFlow beliebig Zwischenstaende ueberspringen: Sein jeweils
neuster Zustand enthaelt weiterhin **alle noch nicht bearbeiteten IDs**.
Beim Verlassen des Browser-Screens bleiben nicht quittierte Eintraege im
Repository und koennen beim naechsten Aufbau weiterbearbeitet werden.

### Gegenprobe

| Test | Was er absichert |
|---|---|
| drei Ereignisse vor dem Lesen des neuesten Zustands | alle drei IDs sind noch in `pending` |
| Teilquittierung bis Ereignis 1 | IDs 2 und 3 bleiben offen |
| Anhaengen waehrend Quittierung | neues Ereignis wird nicht entfernt |
| dieselbe Modell-ID zweimal | zwei Ereignisse mit verschiedenen Nummern |
| Quelltext-Waechter | UI sammelt `saved`, laeuft `pending` durch und quittiert |

3 neue `@Test` in `SavedEventTest`; die bisherigen sechs wurden auf die
Warteschlange umgestellt. Gegenprobe per Modell: drei schnelle Anhaenge ergeben
im neuesten Zustand die Paare `(1,7), (2,12), (3,3)`, nicht nur `(3,3)`.

1006 Kotlin-Tests, JS 235/0.

### Grenzen

Die Warteschlange lebt im Speicher des `ModelRepository`, nicht in Room. Ein
Prozessabbruch zwischen `reportSaved()` und Quittierung verliert deshalb noch
ihr offenes Ende; die gespeicherte Modellzeile bleibt aber erhalten, nur das
optionale Thumbnail fehlt. Ein persistentes Thumbnail-Auftragsjournal waere
unverhaeltnismaessig fuer eine Vorschau.

`captureThumbnail()` startet das Schreiben weiterhin asynchron und quittiert
nach dem Start, nicht nach erfolgreichem Dateischreiben. Ein fehlgeschlagenes
Vorschaubild bleibt optional und wird nicht endlos erneut versucht.

## 165. Ein Thumbnail wurde ersetzt — die Datei blieb liegen

### Befund

Kapitel 164 stellt nach jedem Speichereignis ein Vorschaubild her. `saveThumbnail`
erzeugt fuer jedes PNG einen eindeutigen Namen im Cache-Verzeichnis `thumbs/`.
`setThumbnail()` schrieb anschliessend den neuen Pfad in Room — aber loeschte
den vorherigen nicht.

Die alte Datei wurde unsichtbar: Room kannte nur noch den neuen Pfad.
`pruneMissingFiles()` loescht Thumbnails nur, wenn der Modell-Datensatz entfernt
wird; `deleteOrphans()` sucht ausschliesslich im Modellordner, nicht unter
`cacheDir/thumbs`. Jeder erneute Export desselben Modells liess also ein
zusaetzliches PNG zurueck. Der normale Aufraeumlauf konnte es nie finden.

### Fix

`setThumbnail()` liest den vorherigen Pfad, schreibt zuerst die neue Datei und
committet dann den neuen Room-Pfad. **Erst nach bestaetigtem Update** wird das
alte PNG geloescht. Liefert Room null betroffene Zeilen, wird das neue PNG
verworfen und der Fehler gemeldet. Bei einer Exception waere unklar, ob SQLite
bereits committed hat; in diesem Fall wird die neue Datei bewusst nicht blind
geloescht, damit kein moeglicherweise referenziertes Thumbnail kaputtgeht.

Thumbnail-Austausch, `delete(model)`, stale-Row-Bereinigung,
`replaceExisting` und `pruneMissingFiles()` teilen eine `Mutex`: Mehrere
asynchron gestartete Screenshot-Writes koennen sich nicht gegenseitig den Pfad
oder die Bereinigung ueberschreiben. `delete()` liest unter derselben Sperre
den aktuellen Datensatz erneut und loescht dessen tatsaechlich referenziertes
PNG, nicht einen veralteten Pfad aus der Compose-Liste.

`ExtractedModelDao.setThumbnail()` liefert jetzt die Zahl der aktualisierten
Zeilen, damit ein geloeschtes Modell nicht still ein verwaistes Bild erzeugt.

### Gegenprobe

| Fall | Ergebnis |
|---|---|
| vorheriger, anderer Pfad | nach erfolgreichem Commit ausgewaehlt und geloescht |
| gleicher Pfad | nicht geloescht |
| null/leer | kein Loeschversuch |
| DAO meldet 0 Zeilen | neues PNG verworfen, Fehler statt stiller Erfolg |
| setThumbnail parallel zu delete | gemeinsame Sperre und neu gelesener Room-Pfad |

5 neue `@Test` in `ThumbnailReplacementTest`: Temp-Dateien pruefen, dass nur
der alte Pfad verschwindet; Waechter pruefen die Commit-Reihenfolge, den
Room-Rueckgabewert sowie die gemeinsame Sperre.

1011 Kotlin-Tests, JS 235/0.

### Grenzen

Wird der Room-Aufruf mit einer Exception abgebrochen, bevor sein Ergebnis
bekannt ist, bleibt die neue Datei vorsichtshalber liegen: Das Update koennte
bereits committed haben. Das seltene Fehlerfenster kann also ein PNG-Waisenkind
hinterlassen, aber nie absichtlich eine Datenbankreferenz auf eine geloeschte
Datei erzeugen. Ein Aufraeumlauf fuer den Thumbnail-Cache waere ein eigener
Schritt.

## 166. Die Speicheranzeige zaehlte Modelle, die die Bibliothek ausblendete

### Befund

Kapitel 163 hat den Browser-Merksatz und die Bibliotheksliste auf vorhandene
Dateien begrenzt. Eine Datenbankzeile ohne Datei ist dort kein Modell mehr.
Die Einstellungen benutzten fuer dieselbe Frage aber weiterhin zwei rohe Room-
Abfragen: `COUNT(*)` und `SUM(sizeBytes)`.

Folge: Wenn eine Modelldatei verschwunden war, aber `pruneMissingFiles()` noch
nicht gelaufen war, konnte die Bibliothek beispielsweise **4 Modelle** zeigen,
waehrend Einstellungen **5 · 83 MB** meldeten. Eine Zeile, die auf keine Datei
mehr zeigte, zaehlte trotzdem als Modell und ihr gespeichertes Groessenfeld
wurde weiterhin addiert.

Zusaetzlich las `storageSummary()` Anzahl und Bytes in zwei getrennten
Datenbankaufrufen. Bei einer Speicherung zwischen den Aufrufen konnten die
beiden Zahlen sogar aus unterschiedlichen Datenstaenden stammen.

### Fix

`ModelRepository.storageTotals()` liest einmal `dao.allOnce()` und berechnet
aus diesem Snapshot die Kennzahlen. Es zaehlt nur Pfade, fuer die `File.isFile`
true ist, und summiert die **aktuelle Dateilaenge** statt des beim Speichern
notierten `sizeBytes`. Die Settings-Anzeige liest beide Werte aus diesem einen
Ergebnis. Die vorhandenen `count()`- und `totalSizeBytes()`-Aufrufe delegieren
jetzt ebenfalls an dieselbe Dateiregel.

### Gegenprobe

| Datenbankzeile | Datei | `sizeBytes` notiert | neue Kennzahl |
|---|---|---:|---:|
| vorhanden | 7 Byte | 7 | 1 Modell, 7 Byte |
| vorhanden | fehlt | 900 | nicht gezaehlt |
| vorhanden | 11 Byte | 500 (alt) | 1 Modell, 11 Byte |
| vorhanden | Verzeichnis | 500 | nicht gezaehlt |

5 neue `@Test` in `ModelStorageTotalsTest`: Temp-Dateien pruefen fehlende
Pfade, Verzeichnis statt Datei und echte Dateilaengen; Waechter pruefen den
Room-Snapshot und dass Settings den kombinierten Repository-Aufruf statt
zwei separater Kennzahlen benutzen.

1016 Kotlin-Tests, JS 235/0.

### Grenzen

Die Liste der Room-Zeilen ist ein Snapshot, aber die einzelnen Dateien koennen
waehrend des Summierens verschwinden oder wachsen. Ein Lauf ueber mehrere
Dateien ist keine atomare Dateisystemtransaktion. Fuer die Anzeige reicht die
Messung des aktuellen Zustands; beim naechsten Refresh wird erneut gelesen.

Die Kennzahl umfasst Modell-Dateien, nicht Thumbnails oder andere App-Caches.
Der Name und bisherige Zweck der Zeile beziehen sich auf gespeicherte Modelle;
ein vollstaendiger Android-App-Speicherbericht waere ein anderer Befund.

## 167. Ein Modell von Seite A wurde Seite B zugeschrieben

### Befund

Die JS-Bridge laeuft nicht auf dem Compose-/WebView-UI-Thread. Ihre Callbacks
starten `Dispatchers.IO`-Coroutines. Mehrere davon lasen `currentPageUrl` erst
**innerhalb** der Coroutine:

- `onModelData` dekodiert Base64 und schreibt die Datei, bevor es
  `finalizeDownload(sourcePage = currentPageUrl)` aufruft.
- `onSceneExported` parst die Bytes vor `saveFromBytes`.
- `onGeometryPayload` baut zuerst die GLB.
- Chunk-Exporte koennen zwischen `beginSceneExport` und `finishSceneExport`
  laenger laufen.

Wenn der Nutzer waehrenddessen navigiert, setzt `ExtractorWebViewClient`
`currentPageUrl` auf Seite B. Die noch laufende Arbeit von Seite A liest dann
B als Quelle. Bei Szene- und Geometrie-Exporten landet B sogar im
`SourceUrl`; spaeter sieht es aus, als sei das Modell dort extrahiert worden.
`@Volatile` machte den Wert zwar thread-sichtbar, aber nicht zeitlich stabil.

### Fix

Die kurzen Callbacks sichern `sourcePage = currentPageUrl` **vor** dem
`scope.launch`; die Coroutine verwendet nur diesen Snapshot. Beim Chunk-Kanal
wird die Seiten-URL beim `beginSceneExport` in `SceneExportStore.Job` abgelegt
und beim `finishSceneExport` aus dem Job gelesen. Ein Seitenwechsel waehrend
der Uebertragung kann die Herkunft damit nicht mehr umschreiben.

`currentPageUrl` bleibt `@Volatile`: Das stellt sicher, dass der Snapshot beim
Callback-Eingang den zuletzt vom WebViewClient geschriebenen Wert sieht.

### Gegenprobe

| Fall | alt | neu |
|---|---|---|
| Callback A startet; IO laeuft; Navigation zu B | spaeterer Lesezugriff ergibt B | Snapshot bleibt A |
| GLB aus `onSceneExported` | `SourceUrl` kann B enthalten | `SourceUrl` nutzt Callback-Snapshot |
| WebGL-Geometrie | Builder/Metadaten koennen B lesen | Builder und Datensatz nutzen A |
| Chunk-Export A; Navigation vor `finish` | finish liest aktuelle URL B | Job traegt A von `begin` bis `finish` |

4 neue `@Test`: je ein Snapshot-Waechter fuer die sofortigen Callback-Pfade,
ein Job-Test ueber Start/Abschluss, und Thread-Sichtbarkeit von
`currentPageUrl`.

1020 Kotlin-Tests, JS 235/0.

### Grenzen

Der Snapshot ist die URL, die die Bridge beim Callback-Eingang kennt. Ein
verspaeteter Callback, der erst **nach** dem Seitenwechsel aus einem alten
Dokument ankommt, enthaelt selbst keine Dokument-URL und kann deshalb nicht
zweifelsfrei seiner alten Seite zugeordnet werden. Dafuer muesste das JS-
Protokoll die Herkunft explizit mitsenden; dieser Vertrag bleibt rueckwaerts-
kompatibel und wird hier nicht geaendert.

## 168. Dieselbe Export-ID oeffnete denselben Auftrag zweimal

### Befund

`SceneExportStore` speichert laufende Jobs in einer `ConcurrentHashMap`,
indiziert durch `jobId`. `begin()` schuetze die Parallelgrenze unter einem Lock,
pruefte aber nicht, ob die ID schon offen war. Ein zweiter Aufruf mit derselben
ID oeffnete daher eine weitere `FileOutputStream` und setzte anschliessend
`jobs[jobId] = job` — der alte Eintrag wurde ohne `close()` ueberschrieben.

Danach gingen alle Chunks an den **zweiten** Stream. Die Datei des ersten Jobs
war nicht mehr ueber die Map erreichbar, sein Stream blieb offen. Wenn beide
Aufrufe in derselben Millisekunde lagen, hatten beide Streams sogar denselben
Dateipfad: der zweite Open-Vorgang kuerzte die erste Datei, und der laufende
Export verlor bereits geschriebene Bytes.

Das ID-Format kommt aus JavaScript (`Date.now()` plus Zufall); eine Kollision
ist selten, aber der native Store darf dieselbe ID nicht als zweiten Auftrag
akzeptieren. Die Annahme eines eindeutigen Schluessels war nicht abgesichert.

### Fix

Unter demselben `beginLock` prueft `begin()` jetzt zuerst `jobs.containsKey(jobId)`.
Bei einer offenen ID wird `Failure.DUPLICATE_ID` gesetzt und `null`
zurueckgegeben — bevor eine Datei oder ein Stream geoeffnet wird. Der erste
Auftrag bleibt in der Map und behaelt seine Chunks. Die Bridge meldet den
Start wie bei anderen Ablehnungen als `EXPORT_NOT_STARTED`.

### Gegenprobe

Ein Test mit festem Clock-Wert startet `same-id`, schreibt `first`, versucht
dieselbe ID nochmals und schreibt danach `-second`. Der zweite Start muss
abgelehnt sein; `finish()` liefert genau **`first-second`** aus dem ersten
Stream. Vorher haette der zweite `FileOutputStream` denselben Pfad gekuerzt
und der Inhalt waere unvollstaendig gewesen.

1 neuer `@Test` in `SceneExportStoreTest`.

1021 Kotlin-Tests, JS 235/0.

### Grenzen

Es wird kein neues Format oder Timeout eingefuehrt. Eine ID, die nach
Abschluss/Abbruch erneut verwendet wird, ist wieder frei — nur gleichzeitig
offene IDs sind eindeutig. Eine absichtlich wiederverwendete ID nach Ende
kann eine neue Datei beginnen.

Die Quellseiten-Attribution verspaeteter Callbacks aus Kapitel 167 bleibt ein
eigenstaendiger Protokollbefund; dieser Fix loest nur die sichere Zuordnung
von Chunk-Daten zu einem offenen Job.

## 169. Zwei Legacy-Exporte konnten denselben freien Namen waehlen

### Befund

Auf Android 8/9 waehlt `exportLegacy()` den Zielnamen mit
`FreeFileName.inDir(dir, displayName)`. Diese Funktion prueft `exists()` und
gibt einen freien Pfad zurueck. Das Schreiben beginnt erst danach mit
`copyTo(target, overwrite = true)`.

Zwischen Pruefung und Open liegt ein Race: Zwei Exporte desselben Namens
koennen beide `chair.glb` als frei sehen. Der zweite `copyTo(overwrite = true)`
schreibt dann in dieselbe Datei wie der erste. Beide koennen gleiche Laenge
melden und als Erfolg durchgehen — obwohl am Ende nur ein Inhalt uebrig ist.

Der Detailbildschirm deaktiviert den Exportknopf waehrenddessen nicht; zwei
schnelle Taps starten zwei Coroutines. Der Legacy-Weg war damit die Stelle,
wo die bisherige Regel „Namen nicht ueberschreiben" keine atomare Garantie
hatte. MediaStore (Android 10+) reserviert den Namen selbst und hat dieses
Dateisystem-Race nicht.

### Fix

`FreeFileName.inDir()` bleibt eine lesende Namensvorschau. Fuer einen echten
Schreiber gibt es jetzt `reserveInDir()`: Die Funktion probiert die Namen
`name`, `name (1)`, … und legt den freien Kandidaten atomar mit
`File.createNewFile()` an. Nur der Aufruf, der die Datei tatsaechlich angelegt
hat, erhaelt den Pfad. Der Legacy-Export kopiert danach in diese bereits
reservierte Datei; bei Fehlern oder Laengenabweichung wird sie wie zuvor
entfernt.

Die Nummerierungsregel ist fuer `inDir`, `reserveInDir` und `next` dieselbe
private Funktion — Punkt-/Endungsfaelle koennen nicht auseinanderlaufen.

### Gegenprobe

Ein echter Thread-Test startet acht `reserveInDir("parallel.glb")`-Aufrufe
hinter einer Barriere. Erwartung: acht verschiedene Namen und acht sofort
existierende Reservierungsdateien. Der alte `exists()`-Pfad hatte keine
atomare Schreiboperation, die diese Eindeutigkeit garantierte.

2 neue `@Test` in `FreeFileNameTest`: Parallelreservierung und Waechter,
dass `exportLegacy()` tatsaechlich `reserveInDir()` nutzt.

1023 Kotlin-Tests, JS 235/0.

### Grenzen

Die Reservierung gilt fuer Dateisystem-Schreiber, die `reserveInDir()`
benutzen. `inDir()` bleibt bewusst eine nicht-reservierende Vorschau — wer
damit spaeter schreibt, muss das Race selbst verhindern. MediaStore fuehrt
seine eigene Namensvergabe durch.

## 170. Gleichzeitiges Speichern derselben URL legte doppelte Bibliothekseintraege an

### Befund

`ModelRepository.downloadIfNew()` prueft zuerst `findExisting(url)`. Der eigentliche
Speicherpfad prueft in `insertRecord()` erneut, ob die URL schon vorhanden ist,
und fuegt danach einen Room-Datensatz ein. Diese zweite Pruefung und
`dao.insert()` waren nicht synchronisiert.

Zwei parallele Aufrufe koennen daher dieselbe Folge durchlaufen:

1. Aufruf A: `findExisting()` findet nichts.
2. Aufruf B: `findExisting()` findet ebenfalls nichts.
3. A und B beenden ihren Download und erreichen `insertRecord()`.
4. Beide re-pruefen vor dem jeweils anderen Insert oder finden zeitgleich
   keinen Treffer, weil `extracted_models.sourceUrl` keinen Unique-Index hat.
5. Room legt zwei Zeilen fuer dieselbe logische URL an, mit zwei Datei-Pfaden.

Das ist nicht nur ein doppelt sichtbarer Eintrag: Jede Datei belegt Speicher,
und beide Aufrufe meldeten `SaveOutcome.wasNew = true`. Der Sammel-Speicherpfad
arbeitet zwar sequenziell, aber Bridge-/Netzwerk-Callbacks und weitere
Repository-Aufrufer koennen unabhaengige Coroutines starten. Die fruehe
`existsForUrl()`-Abfrage ist ebenfalls nur eine Momentaufnahme und kann den
Wettlauf nicht ausschliessen.

### Fix

`RecordInsertGate` serialisiert im Repository den entscheidenden
Check-then-insert-Abschnitt. Nach Erwerb des Gates wird der URL-Treffer erneut
geprueft; ist er inzwischen vorhanden, wird die neu erzeugte Datei verworfen
und das vorhandene Modell zurueckgegeben. Nur wenn die zweite Pruefung keinen
Treffer findet, wird die Room-Zeile eingefuegt. Die kritische Sequenz umfasst
auch `replaceExisting`, damit konkurrierende Ersetzungen nicht aneinander
vorbei arbeiten.

`insertRecord()` liefert jetzt intern sowohl das Modell als auch `wasNew`.
Alle `SaveOutcome`-Pfade uebernehmen dieses Flag, einschliesslich der
`gltf`-Repack-Pfade. Ein unterlegener paralleler Speicherversuch wird damit
nicht mehr als neu gemeldet.

### Gegenprobe

- Ein kontrollierter Zwei-Thread-Test haelt den ersten Aufruf im Gate. Der
  zweite darf seine URL-Pruefung erst nach dem ersten Check+Insert betreten.
- Zwei URLs mit unterschiedlichen Cache-Bustern normalisieren zum selben
  Datensatz; die Gegenprobe mit einer anderen Modell-URL wird weiterhin neu
  eingefuegt.
- Ein Verdrahtungstest prueft, dass Lookup und `dao.insert()` innerhalb des
  Repository-Gates liegen und Duplikat-/Neufall ihre `wasNew`-Semantik an die
  Ergebnisse weiterreichen.

2 neue `@Test` in `RecordInsertGateTest`.

1025 Kotlin-Tests, JS 235/0.

### Grenzen

Das Gate liegt im einzelnen Repository-Objekt. `AppContainer` haelt genau ein
Repository fuer die laufende App-Sitzung; mehrere getrennte Prozesse oder
mehrere unabhaengige Repository-Instanzen teilen dieses Gate nicht. Ein
Room-Unique-Index waere dafuer staerker, ist aber mit der bestehenden
URL-Normalisierung und historischen Schreibweisen nicht ohne Migration und
Datenbereinigung sicher einzufuehren. Beide gleichzeitigen Downloads koennen
weiterhin Netzwerk- und Parsing-Arbeit verrichten; der Fix verhindert die
Dubletten in Room und raeumt die unterlegene gespeicherte Datei weg, nicht die
bereits geleistete Uebertragung.

## 171. Die glTF-Groessengrenze griff erst nach dem vollstaendigen Einlesen

### Befund

`GltfSiblingLoader.fetch()` akzeptierte eine bekannte `Content-Length` nur,
wenn sie hoechstens 96 MiB betrug. Bei unbekannter oder zu klein behaupteter
Laenge wurde der Antwort-Stream jedoch mit `readBytes()` bis zum Ende gelesen;
erst danach pruefte `takeIf` die Groesse. Ein grosser, chunked oder falsch
beschrifteter Buffer konnte daher den Heap fuellen und einen OOM ausloesen,
bevor die vorhandene Grenze ueberhaupt griff.

Zusaetzlich lud `GltfRepacker` alle Buffer und Bilder erst vollstaendig in
Listen, bevor es die kumulative 96-MiB-Grenze pruefte. Viele einzelne Dateien
unterhalb der Einzelgrenze konnten sich so zu einer weit groesseren
Zwischensumme addieren.

### Fix

`BoundedInputRead` kopiert den Stream in begrenzten Chunks und verwirft ihn,
sobald mehr als das erlaubte Limit gelesen wird. Es konsumiert hoechstens
**ein Byte ueber** der Grenze, speichert dieses nicht und liest den Rest nicht
weiter. `GltfSiblingLoader.fetch()` verwendet diese Funktion statt
`readBytes()`.

`GltfRepacker` prueft nun die laufende Gesamtsumme unmittelbar nach jedem
Buffer und Bild. Sobald die kumulative Grenze ueberschritten ist, kehrt er
sofort mit `Result.Failed` zurueck und fordert keine weiteren Geschwisterdateien
an.

### Gegenprobe

- Ein 100-Byte-Stream mit einem 5-Byte-Limit und 3-Byte-Puffer wird nach nur
  6 konsumierten Bytes verworfen; die uebrigen 94 Bytes bleiben ungelesen.
- Ein Stream exakt am Limit bleibt erhalten.
- Ein Quellwaechter stellt sicher, dass `fetch()` den begrenzten Leser nutzt
  und kein `readBytes()` zurueckkehrt.
- Ein Repacker-Test mit drei 4-Byte-Buffer-Dateien und 5-Byte-Gesamtlimit
  muss nach der zweiten Datei abbrechen; die dritte wird nicht geladen.

4 neue `@Test` in `GltfSiblingsTest` und `GltfRepackerTest`.

1029 Kotlin-Tests, JS 235/0.

### Grenzen

Der Streamleser begrenzt die gespeicherten Bytes pro Datei. Beim Ueberschreiten
der Einzeldateigrenze wird `null` geliefert; der bestehende Aufrufer ordnet
das weiterhin als fehlende Geschwisterdatei ein statt als eigene
„zu gross"-Ursache. Ausserdem kann die kumulative Grenze um die Groesse der
zuletzt geholten Datei ueberschritten werden, bevor der Repacker abbricht;
die Einzeldateigrenze begrenzt diesen Ueberhang auf hoechstens 96 MiB. Die
Aenderung verhindert unbegrenztes Einlesen und das Laden weiterer Dateien,
aber sie verspricht keine niedrige absolute Spitzenspeichernutzung.

## 172. Das eingestellte Modellgroessenlimit galt nicht fuer JS-Bytes

### Befund

Die Einstellung `maxModelSizeMb` wird im nativen URL-Download in
`ModelRepository.download()` angewandt. Der Browser-Hook hat aber einen
zweiten Weg: `hooks.js` uebertraegt Modellantworten bis 32 MiB direkt als
Base64 an `JsBridge.onModelData()`. Die Bridge dekodierte diese Bytes,
stagte sie und rief `finalizeDownload()` auf — ohne die Einstellung zu
pruefen.

Damit wurde z. B. ein 20-MiB-Modell bei eingestelltem 10-MiB-Limit trotzdem
auf Platte gespeichert. Nur Dateien oberhalb des JS-Bridge-Limits wurden auf
`onDetectedModel()` zurueckgestuft und anschliessend nativ nachgeladen, wo das
Limit dann griff. Das UI nennt die Einstellung allgemein „Maximale
Modellgroesse" und beschreibt sie als Schutz vor einer einzelnen grossen
Datei; der Unterschied zwischen den Transportwegen war nicht sichtbar.

### Fix

Die Umrechnung und Grenzpruefung liegen jetzt zentral in `ModelSizeLimit`.
Der vorhandene Netzwerk-Download nutzt dieselbe Umrechnung. Zusaetzlich
prueft das Repository die Groesse an den Speichergrenzen:

- `saveFromBytes()` und `stageIncoming()` lehnen grosse Byte-Arrays ab, bevor
  sie eine Datei anlegen.
- `saveFromFile()` prueft vor dem Verschieben.
- `finalizeDownload()` und `insertRecord()` pruefen staged und fertig
  umgepackte Dateien erneut; wird ein staged/finaler Pfad abgelehnt, wird
  diese Datei entfernt.

Damit gilt ein eingestelltes Limit unabhaengig davon, ob die Modellbytes ueber
den JS-Hook, einen nativen URL-Download, einen Szene-Export oder einen
Datei-Uebernahmeweg kommen. `0` und negative Werte behalten die bestehende
Bedeutung „unbegrenzt".

### Gegenprobe

- `ModelSizeLimitTest` prueft unbegrenzt, exakt am Limit und ein Byte darueber.
- Ein Verdrahtungstest sichert die Pruefung vor Byte-Schreiben, vor Datei-
  Uebernahme, vor dem Parsen/Repacken und die gemeinsame Umrechnung im
  Netzwerkpfad.
- Der konkrete JS-Transport liegt unter 32 MiB; bei einem kleineren
  konfigurierten Limit muss der Repository-Pfad ihn trotzdem ablehnen.

4 neue `@Test` in `ModelSizeLimitTest`. Der bestehende
`FormatValueTest`-Zaehler wurde von 60 auf 61 Format-Funktionen angehoben;
damit wird die neue lokalisierte Meldung in beiden Sprachen mitgeprueft.

1033 Kotlin-Tests, JS 235/0.

### Grenzen

Beim JS-Pfad muss Android die begrenzte (maximal 32 MiB) Base64-Nachricht
zunaechst entgegennehmen und dekodieren, bevor das Repository die Grenze
pruefen kann. Die Einstellung verhindert hier das Speichern und Staging auf
Platte, nicht den kurzfristigen Transport-/Dekodierspeicher. Der Callback
meldet eine Ueberschreitung jetzt als eigenen, lokalisierten
Modell-Groessenfehler.

*ThreeD — 3D-Modelle aus Online-Viewern extrahieren. Nur freie Komponenten.*

## 173. Buffer-View-Targets muessen zur Nutzung passen

### Befund

Der GLB-Parser pruefte den `target`-Wert nur bei direkten Primitive-Indizes.
Andere Views mit beliebigen Enum-Werten wurden akzeptiert; ein BufferView,
der Mesh-Attribute speichert, konnte sogar als `ELEMENT_ARRAY_BUFFER`
markiert sein. Bei Sparse-Accessors fehlte eine weitere Regel: Deren Index-
und Werte-Views duerfen `target` gar nicht definieren.

Damit konnte die Analyse strukturell ungueltige glTF-Dateien als erfolgreich
analysiert melden. Renderer koennen anhand dieses Hinweises unterschiedliche
GPU-Pufferpfade waehlen; widerspruechliche Werte koennen dazu fuehren, dass
Geometrie falsch verarbeitet oder verworfen wird.

### Fix

- Jeder definierte `bufferView.target` muss einer der beiden glTF-Werte
  `34962` (ARRAY_BUFFER) oder `34963` (ELEMENT_ARRAY_BUFFER) sein.
- Ein direkt von einem Vertex-Attribut oder Morph-Attribut verwendeter
  BufferView darf nur `34962` oder keinen `target` haben.
- Sparse-Index- und Sparse-Werte-Views duerfen `target` nicht definieren.
- Die bereits vorhandene Regel fuer Primitive-Indizes bleibt bestehen:
  dort ist nur `34963` oder kein `target` zulaessig.

### Gegenprobe

`GlbParserFileTest` prueft gueltige und ungueltige Targets sowie falsche
Rollen-Zuordnungen bei Vertex- und Sparse-Views. Jeder Fall wird sowohl ueber
den ByteArray- als auch den Datei-Parser geprueft.

Quelle: KhronosGroup/glTF 2.0, Abschnitte „Sparse Accessor Indices“, „Sparse
Accessor Values“, „Vertex Attributes“ und „Topology and Connectivity“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc

1 neuer `@Test` in `GlbParserFileTest`; insgesamt 1062 Kotlin-Tests, JS
236/236.

## 174. POSITION-Accessors brauchen endliche Komponenten-Grenzen

### Befund

Die Mesh-Pruefung stellte fuer `POSITION` den Typ `VEC3` und passende
Accessor-Verweise sicher. Sie verlangte aber keine `min`- und `max`-Arrays.
Laut glTF 2.0 muessen POSITION-Accessors beide Bounds definieren; beide
Arrays muessen je einen Wert pro Komponente enthalten. Ohne sie konnte ein
strukturell unvollstaendiges Mesh trotzdem als `ANALYZED` gelten.

### Fix

Der Parser verlangt jetzt je drei numerische, endliche und komponentenweise
geordnete Min-/Max-Werte fuer den POSITION-Accessor. Fehlende Felder, falsche
Arraylaengen, Strings, nicht-endliche Werte und `min > max` fuehren zum Status
`INVALID`. Die synthetischen Test-GLBs ergaenzen fuer nicht einschlaegige
Tests realistische Null-Bounds; die Regressionstests koennen diese
Fixture-Ergaenzung gezielt abschalten.

### Gegenprobe und Grenze

`GlbParserFileTest` prueft fehlende, falsch dimensionierte, nichtnumerische,
nicht-endliche und umgekehrte Bounds sowie einen gueltigen Fall ueber beide
Parser-Einstiege. Der Parser prueft hier die Struktur und Ordnung der Bounds,
nicht deren exakte Uebereinstimmung mit jedem aus den Vertexdaten gelesenen
Wert.

Quelle: KhronosGroup/glTF 2.0, Abschnitte „Accessor Bounds“ und „Vertex
Attributes“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc

1 neuer `@Test` in `GlbParserFileTest`; insgesamt 1063 Kotlin-Tests, JS
236/236.

## 175. Animations-Sampler brauchen einen passenden Zeit-Accessor

### Befund

Die Animationspruefung loeste bisher nur `input`- und `output`-Referenzen
auf. Dadurch konnte eine Animation als analysiert gelten, obwohl ihr
Zeit-Accessor nicht `SCALAR`/FLOAT war, seine erforderlichen einwertigen
`min`-/`max`-Bounds fehlten oder er als Stride-/GPU-Target-View deklariert
war. GLTF-Renderer erwarten fuer Sampler-Inputs Zeitstempel in diesem
festgelegten Format; unpassende Eingaben koennen eine Animation unbrauchbar
machen.

### Fix

Fuer verwendete Sampler verlangt der Parser jetzt einen SCALAR-FLOAT-
Input-Accessor mit endlichen, geordneten einwertigen Bounds und einem nicht-
negativen Minimum. Der direkt verwendete Input-BufferView darf weder
`byteStride` noch `target` definieren. Dieselbe Storage-Regel wird auf den
Output-Accessor angewandt; dessen Typ bleibt an dieser Stelle offen, weil er
vom Animationsziel abhaengt.

### Gegenprobe und Grenze

`GlbParserFileTest` prueft korrekte Inputs sowie falschen Typ, falschen
Komponententyp, fehlende und ungueltige Bounds, `byteStride`, `target`,
negative, nicht-endliche, doppelte und absteigende Zeitstempel sowie eine
Abweichung zwischen Daten und Bounds. Dense Zeitstempel aus dem GLB-BIN-Chunk
werden blockweise gelesen; beide Parser-Einstiege werden geprueft. Externe und
Sparse-Accessor-Zeitstempel werden strukturell, aber nicht wertweise
validiert.

Quelle: KhronosGroup/glTF 2.0, Abschnitte „Animation Samplers — Input
Accessor“ und „Output Accessor“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc

1 neuer `@Test` in `GlbParserFileTest`; insgesamt 1064 Kotlin-Tests, JS
236/236.

## 176. Primitive muessen zur Topologie passende Vertexzahlen haben

### Befund

Der Parser akzeptierte einen Primitive-Modus im gueltigen Wertebereich,
pruefte aber nicht, ob die Anzahl der verwendeten Vertices zu dieser Topologie
passt. Die glTF-Spezifikation verlangt beispielsweise mindestens zwei
Vertices fuer Linien, mindestens drei fuer Dreiecke und bei `LINES` bzw.
`TRIANGLES` eine Anzahl, die durch zwei bzw. drei teilbar ist. Ein solcher
Primitive konnte trotz unvollstaendiger Linien- oder Dreiecksdaten als
`ANALYZED` erscheinen.

### Fix und Regressionstest

Der Parser prueft jetzt die Zahl der nicht indizierten Attribut-Vertices bzw.
der Eintraege im Index-Accessor gegen den Modus. Der ausgelassene Modus wird
wie in glTF als `TRIANGLES` behandelt. Abgedeckt sind gueltige und ungueltige
Mindestzahlen/Gruppierungen fuer alle sieben Modi, indizierte und nicht
indizierte Primitive sowie der ausgelassene Standardmodus.

Quelle: KhronosGroup/glTF 2.0, Abschnitt „Topology and Connectivity“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#topology-and-connectivity

1 neuer `@Test` in `GlbParserFileTest`; insgesamt 1065 Kotlin-Tests, JS
236/236.

## 177. Das glTF-Asset braucht eine gueltige Versionsdeklaration

### Befund

Der GLB-Header beschreibt die Version des Containers, nicht die Version des
glTF-Assets. Der Parser pruefte den Container auf GLB 2, akzeptierte aber
JSON ohne `asset`/`asset.version`, nicht-stringfoermige oder syntaktisch
ungueltige Versionswerte. Auch eine `minVersion`, die groesser als `version`
war, wurde nicht erkannt. Solche Dokumente sind laut Khronos-Spezifikation
kein gueltiges glTF-Asset.

### Fix und Regressionstest

Beide Parser-Einstiege verlangen jetzt ein `asset`-Objekt und `version` im
Format zweier Dezimal-Komponenten ohne fuehrende Nullen. Eine vorhandene
`minVersion` muss dasselbe Format haben und kleiner oder gleich `version`
sein. Tests pruefen gueltige mehrstellige Minor-Versionen und fehlende,
falsch typisierte, fehlerhaft formatierte oder widerspruechliche Werte ueber
ByteArray- und Datei-Parser.

Quelle: KhronosGroup/glTF 2.0, Abschnitt „Asset“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#asset

1 neuer `@Test` in `GlbParserFileTest`; insgesamt 1066 Kotlin-Tests, JS
236/236.

## 178. Skin-Joints muessen vorhanden und eindeutig sein

### Befund

Die Scene-Graph-Pruefung behandelte ein fehlendes `skin.joints` wie eine
leere Liste und akzeptierte auch doppelte Node-Indizes. Laut Khronos glTF 2.0
ist `joints` erforderlich, die Joint-Indizes muessen eindeutig sein. Zusaetzlich
verlangt die Spezifikation fuer `inverseBindMatrices` mindestens so viele
Matrizen wie Joint-Eintraege; der Parser forderte bisher stattdessen eine
exakte Anzahl und wies damit gueltige Dateien mit zusaetzlichen Matrizen ab.

### Fix und Regressionstest

`joints` muss nun als nichtleeres Array mit gueltigen, eindeutigen Node-
Referenzen vorliegen. Die Anzahl von `inverseBindMatrices` darf groesser, aber
nicht kleiner als die Joint-Anzahl sein. Tests decken fehlende/leere und
wiederholte Joints, zu wenige Matrizen sowie einen gueltigen Fall mit
zusaetzlichen Matrizen ueber beide Parser-Einstiege ab.

Quelle: KhronosGroup/glTF 2.0, Abschnitt „Skins“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#skins

1 neuer `@Test` in `GlbParserFileTest`; insgesamt 1067 Kotlin-Tests, JS
236/236.

## 179. Inverse-Bind-Matrix-Views duerfen keinen GPU-Hint tragen

### Befund

Der Parser pruefte fuer `inverseBindMatrices` Accessor-Typ, Komponententyp und
Anzahl, aber nicht die Storage-Regel des direkt verwendeten `bufferView`.
glTF verlangt fuer diese Views ausdruecklich, dass `byteStride` und `target`
nicht gesetzt sind. Somit konnten gestreifte oder als GPU-Vertex-/Index-Views
markierte Inverse-Bind-Matrizen als gueltig gelten.

### Fix und Regressionstest

Die Scene-Graph-Pruefung kontrolliert jetzt auch den direkt verwendeten View
und weist beide unerlaubten Felder ab. Regressionstests bestaetigen die
Zurueckweisung von `byteStride` und `target` ueber beide Parser-Einstiege.

Quelle: KhronosGroup/glTF 2.0, Abschnitt „Skins“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#skins

1 neuer `@Test` in `GlbParserFileTest`; insgesamt 1068 Kotlin-Tests, JS
236/236.

## 180. Root-Nodes innerhalb einer Scene muessen eindeutig sein

### Befund

Die Scene-Validierung stellte sicher, dass jeder Eintrag in `scene.nodes` auf
einen gueltigen Node ohne Parent verweist. Doppelte Eintraege innerhalb
desselben Scenes-Arrays blieben aber erlaubt. Die Khronos-Spezifikation
verlangt, dass alle Nodes eines Scenes eindeutig sind. Derselbe Root-Node darf
hingegen in mehreren unterschiedlichen Scenes vorkommen.

### Fix und Regressionstest

Der Parser vergleicht jetzt die Node-Indizes innerhalb jeder einzelnen Scene
auf Duplikate. Ein Test prueft sowohl den abgelehnten Duplikatfall als auch die
weiterhin erlaubte Wiederverwendung desselben Roots ueber mehrere Scenes; beide
Parser-Einstiege werden ausgefuehrt.

Quelle: KhronosGroup/glTF 2.0, Abschnitt „Scenes“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#scenes

1 neuer `@Test` in `GlbParserFileTest`; insgesamt 1069 Kotlin-Tests, JS
236/236.

## 181. Node-Transformationen muessen einen gueltigen TRS- oder Matrixpfad nehmen

### Befund

Node-Transformationsfelder wurden bisher komplett ignoriert. Damit konnte ein
Node gleichzeitig `matrix` und TRS-Felder enthalten, fehlerhaft dimensionierte
oder nicht-endliche Werte verwenden und eine nicht normierte Rotation
mitbringen. Auch affine Matrix-Anforderungen wie die letzte Zeile `(0,0,0,1)`
und die Zerlegbarkeit ohne Scherung wurden nicht geprueft. Die Spezifikation
verlangt genau einen Transformationspfad, eine Einheitsquaternion sowie eine
in TRS zerlegbare Matrix.

### Fix und Regressionstest

Der Parser validiert nun die gegenseitige Ausschliesslichkeit von `matrix` und
TRS, Komponentenzahlen und endliche Werte. Rotationen muessen innerhalb einer
Toleranz von `1e-5` Einheitslaenge haben. Matrizen muessen 16 endliche Werte,
eine affine letzte Zeile, drei nichtleere Achsen und einen normalisierten
3x3-Determinanten mit Betrag nahe eins aufweisen. Tests pruefen gueltige TRS,
Identitaets- und negative-Skalierungs-Matrizen sowie Konflikte, falsche
Dimensionen, Nullquaternion, Perspektive und Scherung ueber beide Parser-
Einstiege.

Quelle: KhronosGroup/glTF 2.0, Abschnitt „Transformations“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#transformations

1 neuer `@Test` in `GlbParserFileTest`; insgesamt 1070 Kotlin-Tests, JS
236/236.

## 182. Animationssampler muessen zum animierten Knotenpfad passen

### Befund

Der Parser loeste Sampler und Accessor-Referenzen auf, pruefte aber nicht,
ob Interpolation und Output-Accessor zum Animationsziel passten. Dadurch
konnten etwa ein `VEC4`-Output fuer `translation`, die falsche Zahl von
Keyframes oder ein unbekannter Interpolationsmodus akzeptiert werden. Auch
`CUBICSPLINE` benoetigt drei Output-Elemente pro Keyframe und mindestens zwei
Zeitstempel; TRS-Eigenschaften eines Matrix-Nodes sind nicht animierbar.

### Fix und Regressionstest

Sampler-Interpolation ist jetzt auf `STEP`, `LINEAR` und `CUBICSPLINE`
begrenzt; bei fehlendem Feld gilt `LINEAR`. Output-Typ und Komponentenkodierung
werden fuer Translation, Rotation, Skalierung und Gewichte gegen glTF-Regeln
geprueft, ebenso die exakte Output-Elementzahl unter Beruecksichtigung von
Keyframe-Anzahl, Morph-Target-Anzahl und CUBICSPLINE. Matrix-Nodes duerfen
keine TRS-Kanaele erhalten; doppelte Node-/Pfad-Ziele innerhalb derselben
Animation werden abgelehnt. Dichte Output-Werte aus dem GLB-BIN werden
blockweise auf endliche Floatwerte und Rotationsquaternionen auf Einheitslaenge
geprueft. Bei Sparse-Accessors werden die in BIN liegenden Indizes und
Ersatzwerte zusammen mit den nicht ersetzten Basiswerten ausgewertet; dadurch
werden ueberschriebene ungueltige Basiswerte nicht faelschlich abgelehnt.
Externe Buffer sowie Sparse-Streams mit externen Index- oder Werte-Views
bleiben strukturell geprueft, aber wertweise ungeprueft. Regressionen pruefen
gueltige Float- und normalisierte Quaternion-Outputs, NaN, nicht-einheitliche
Quaternionen, Sparse-Overrides ueber ungueltige Basisdaten, implizite Nullwerte,
falsche Formen/Kodierungen, Elementzahlen, Interpolationsmodi, ein zu kurzes
CUBICSPLINE sowie Matrix-Ziele ueber beide Parser-Einstiege.

Quelle: KhronosGroup/glTF 2.0, Abschnitte „Animation Samplers“ und „Animation
Channels“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#312-animations

3 neue `@Test` in `GlbParserFileTest`; insgesamt 1073 Kotlin-Tests, JS
236/236.

## 183. Animations benoetigen Kanaele und Sampler

### Befund

Die Khronos-Schemas verlangen fuer jedes Animation-Objekt sowohl `channels`
als auch `samplers`; beide Arrays muessen mindestens einen Eintrag enthalten.
Der Parser uebersprang bisher Animationen ohne `channels` und akzeptierte
leere Arrays. Damit konnten formal ungueltige Animationen als analysiert
erscheinen.

### Fix und Regressionstest

Animationen ohne eines der Pflichtfelder sowie leere `channels`- oder
`samplers`-Arrays werden abgelehnt. Regressionen pruefen fehlende und leere
Arrays ueber beide Parser-Einstiege. Das bestehende Parser-Testfixture wurde
auf einen strukturell gueltigen Ein-Kanal-Sampler umgestellt.

Quelle: KhronosGroup/glTF 2.0, Animation-Schema (`channels` und `samplers`
sind erforderlich und haben `minItems: 1`):
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/animation.schema.json

1 neuer `@Test` in `GlbParserFileTest`; insgesamt 1074 Kotlin-Tests, JS
236/236.

## 184. Topologie-Modi muessen ihre richtigen Gruppierungsregeln verwenden

### Befund

Die Primitive-Modi in glTF sind `0 POINTS`, `1 LINES`, `2 LINE_LOOP`, `3
LINE_STRIP`, `4 TRIANGLES`, `5 TRIANGLE_STRIP` und `6 TRIANGLE_FAN`. Die
Pruefung hatte die Mindestzahl und gerade Anzahl fuer `LINES` irrtuemlich auf
Modus 3 (`LINE_STRIP`) gelegt. Dadurch wurden ungerade Line-Strips abgelehnt
und ungerade Indexzahlen fuer Linienpaare durchgelassen.

### Fix und Regressionstest

Modus 1 verlangt jetzt mindestens zwei Vertices und eine gerade Anzahl;
`LINE_LOOP` und `LINE_STRIP` verlangen mindestens zwei Vertices ohne
Paritaetsbedingung. Die Topologie-Regression prueft zusaetzlich ungerade
Gueltigzaehler fuer Loop/Strip, gerade Gueltigzaehler fuer `LINES` und eine
ungerade ungueltige `LINES`-Anzahl, jeweils mit und ohne Index-Accessor.

Quelle: KhronosGroup/glTF 2.0, Abschnitt „Topology and Connectivity“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#meshes-topology

Keine neuen Testmethoden; insgesamt 1074 Kotlin-Tests, JS 236/236.

## 185. Sparse Primitive-Indizes muessen als effektiver Accessor geprueft werden

### Befund

Ein Sparse-Accessor ersetzt einzelne Werte des Basis-Accessors. Bei
Primitive-Indizes pruefte der Parser bislang trotzdem jeden BIN-Wert der
Basisreihe, auch wenn ein ungueltiger Index an genau dieser Stelle durch
Sparse-Daten ersetzt wurde. Eine Datei mit effektiv gueltiger Geometrie wurde
so faelschlich abgelehnt.

### Fix und Regressionstest

Die Basis-Indizes werden jetzt in begrenzten Bereichen geprueft, wobei
Sparse-Positionen ausgelassen werden. Die Ersatzwerte bleiben weiterhin auf
gueltige Vertex-Indizes und den verbotenen Maximalwert des Komponententyps
geprueft. Regressionen belegen einen gueltigen Ersatz ueber einem ungueltigen
Basiswert und lehnen sowohl ungueltige, nicht ersetzte Basiswerte als auch
ungueltige Ersatzwerte ab — ueber beide Parser-Einstiege. Sind Sparse-Index-Views
extern, kann die Zuordnung der Ersetzungen nicht aufgeloest werden; diese
Wertpruefung bleibt innerhalb der dokumentierten externen-Buffer-Grenze.

Quelle: KhronosGroup/glTF 2.0, Abschnitte „Sparse Accessor Usage“ und
„Topology and Connectivity“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#sparse-accessors

1 neuer `@Test`; insgesamt 1075 Kotlin-Tests, JS 236/236.

## 186. Buffer-Views duerfen keine verschiedenen Datentypen vermischen

### Befund

Die glTF-Spezifikation untersagt, eine Buffer-View fuer mehrere Datenarten zu
verwenden. Insbesondere duerfen Views fuer Vertex-Indizes, Vertex-Attribute
und inverse Bind-Matrizen nicht mit einer anderen Art geteilt werden; eine
Bild-View darf nicht zugleich von einem Accessor referenziert werden. Der
Parser pruefte bisher einzelne `target`- und `byteStride`-Werte, aber nicht
solche Konflikte zwischen Verwendungen. Ausserdem fehlte die Vorgabe, dass
mehrere Vertex-Attribute in derselben View einen `byteStride` benoetigen und
dass dieser die View-Laenge nicht ueberschreiten darf.

### Fix und Regressionstest

Der Parser ordnet Accessor- und Bildverwendungen einer Buffer-View zu und
lehnt gemischte Arten ab. `byteStride` ist nur fuer reine Vertex-Attribut-Views
zulaessig; mehrfach verwendete Attribut-Views muessen ihn setzen, und sein Wert
darf die View-Laenge nicht ueberschreiten. Tests decken ein erlaubtes
interleaved Layout sowie Index/Attribut-Mischung, Accessor/Bild-Sharing,
`target`/`byteStride` auf Bildern, fehlenden Stride bei mehreren Attributen und
einen Stride groesser als die View ab.

Quelle: KhronosGroup/glTF 2.0, Abschnitte „Buffer Views“ und
„Accessing Data from Buffer Views“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#buffer-views-overview

1 neuer `@Test`; insgesamt 1076 Kotlin-Tests, JS 236/236.

## Achtundfünfzigste Prüfrunde: inverse Bind-Matrizen und Skin-Skeleton

Die GLTF-2.0-Spezifikation verlangt für inverse Bind-Matrizen endliche Werte
und die letzte Zeile `[0, 0, 0, 1]`. Außerdem muss ein explizites `skeleton`
Vorfahr (oder identisch) jedes in `joints` referenzierten Nodes sein.

Der Parser prüft die effektiven BIN-basierten MAT4-Werte einschließlich
sparsamer Überschreibungen sowie die Ancestor-Beziehung anhand der validierten
Node-Hierarchie. Regressionstests decken gültige Matrizen und Hierarchien,
NaN/Infinity, eine falsche letzte Zeile sowie nicht verwandte bzw. zu tiefe
Skeleton-Nodes ab; ByteArray- und Dateipfad-Parsing werden jeweils geprüft.
Bei extern referenzierten Buffer-Inhalten kann der GLB-Parser die Werte ohne
die externe Datei nicht auslesen.

Quelle: KhronosGroup/glTF 2.0, Abschnitt „Skins“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc

2 neue `@Test`; insgesamt 1078 Kotlin-Tests, JS 236/236.

## Texture-Infos: UV-Sets muessen zum Material passen

Die Spezifikation verlangt, dass jede von einem Material verwendete
Texture-Info auf ein gueltiges nicht-negatives `texCoord` verweist (Standard
ist `0`), und dass jedes Primitive mit diesem Material das passende
`TEXCOORD_n`-Attribut bereitstellt. Zusaetzlich muss `occlusionTexture.strength`
zwischen 0 und 1 liegen; `normalTexture.scale` muss eine endliche Zahl sein.

Der Parser prueft jetzt diese Werte und loest die von Core-Materialtexturen
benoetigten UV-Sets gegen die Attribute jedes Primitive auf. Der interne
`GlbBuilder` bindet ein eingebettetes Bild nur dann als Materialtextur ein,
wenn auch UV-Daten vorliegen; andernfalls liess er zuvor eine ungültige
Materialreferenz entstehen. Regressionen
pruefen fehlende und vorhandene UV-Sets, den Default `TEXCOORD_0`, negative
oder nicht-ganzzahlige Indizes, nicht-endliche Normal-Scale-Werte und
Occlusion-Staerken ausserhalb des erlaubten Bereichs. ByteArray- und Dateipfad
werden in den Tests abgedeckt.

Quelle: KhronosGroup/glTF 2.0, Material Texture Info und Schema-Dateien
`material.textureInfo.schema.json`, `material.normalTextureInfo.schema.json`
und `material.occlusionTextureInfo.schema.json`:
https://github.com/KhronosGroup/glTF/tree/main/specification/2.0/schema

3 neue `@Test`; insgesamt 1081 Kotlin-Tests, JS 236/236.

## Sampler-Felder muessen Integerwerte sein

Der Parser kontrollierte bisher, ob ein Texture-Sampler auf einen vorhandenen
Sampler verweist, validierte aber die Felder `magFilter`, `minFilter`, `wrapS`
und `wrapT` nicht. Die glTF-Schemas definieren diese Werte als Integer; ihre
`anyOf`-Definition erlaubt auch benutzerdefinierte Integerwerte. Daher werden
jetzt Typ und Ganzzahligkeit geprueft, ohne die Felder auf die bekannten
OpenGL-Konstanten zu beschraenken.

Regressionen lehnen Strings, Dezimalzahlen und Boolesche Werte ab, akzeptieren
Standardwerte und einen benutzerdefinierten Integer. Beide GLB-Parser-Einstiege
sind abgedeckt.

Quelle: KhronosGroup/glTF 2.0, `sampler.schema.json`:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/sampler.schema.json

1 neuer `@Test`; insgesamt 1082 Kotlin-Tests, JS 236/236.

## Material-Faktoren und Core-Feldtypen

Die Material-Referenzpruefung deckte bislang nur Texturen ab. Der Abgleich mit
`material.schema.json` und `material.pbrMetallicRoughness.schema.json` ergab
weitere Muss-Regeln: `emissiveFactor` ist ein dreiteiliges Array im Bereich
[0,1], `baseColorFactor` hat vier Werte in [0,1], Metallic- und Roughness-
Faktoren liegen ebenfalls in [0,1]. `alphaCutoff` muss endlich und nicht
negativ sein; `doubleSided` muss boolean sein. `alphaMode` wird als String
gelesen und bleibt offen fuer benutzerdefinierte Werte, wie es das Schema
zulaesst.

Der Parser validiert nun diese Formen, Typen und Wertebereiche. Die Tests
decken falsche Arraylaengen, negative bzw. zu grosse Faktoren, nicht-endliche
Werte und falsche Feldtypen ab. Gueltige Randwerte, ein `alphaCutoff` groesser
als 1 und ein benutzerdefinierter Alpha-Modus bleiben erlaubt. ByteArray- und
Dateipfad-Parsing werden jeweils geprueft.

Quelle: KhronosGroup/glTF 2.0, `material.schema.json` und
`material.pbrMetallicRoughness.schema.json`:
https://github.com/KhronosGroup/glTF/tree/main/specification/2.0/schema

1 neuer `@Test`; insgesamt 1083 Kotlin-Tests, JS 236/236.

## Image-URIs und optionale MIME-Typen

Der Abgleich mit `image.schema.json` bestaetigt: `uri` und `bufferView` sind
ausschliesslich alternative Bildquellen; bei `bufferView` ist `mimeType`
erforderlich. Der Parser pruefte bereits diese Exklusivitaet und die MIME-
Pflicht, aber behandelte eine URI nur als nicht-leeren String. Ausserdem wurde
ein falsch typisiertes, optionales `mimeType` bei URI-Bildern ignoriert.

Image-URIs werden jetzt syntaktisch als URI-Referenzen geprueft; relative
Referenzen und `data:`-URIs bleiben zulaessig. Wenn `mimeType` angegeben ist,
muss es ein nicht-leerer String sein. Tests decken ungueltige Zeichen und
Prozent-Escapes, falsche Typen sowie gueltige relative und `data:`-Referenzen
ab — ueber ByteArray- und Dateipfad-Parsing.

Quelle: KhronosGroup/glTF 2.0, `image.schema.json`:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/image.schema.json

1 neuer `@Test`; insgesamt 1084 Kotlin-Tests, JS 236/236.

## KHR_texture_transform: Schema und UV-Override

Die Erweiterungs-Spezifikation erlaubt `offset` und `scale` als VEC2-artige
Zahlenfelder, `rotation` als Zahl und `texCoord` als nichtnegative Ganzzahl.
Die Transformationswerte haben keine Wertebereichsbeschraenkung. Der optionale
`texCoord`-Wert der Erweiterung ueberschreibt den Core-Wert der Texture-Info.

Der Parser validiert jetzt die Erweiterungsobjekte, Vektorlaengen, endlichen
Zahlenwerte und den Override-Index. Bei der Materialpruefung wird fuer das
erforderliche `TEXCOORD_n` der Override verwendet; ohne ihn gilt der Core-Wert
mit Default `0`. Unbekannte Texture-Info-Erweiterungen bleiben tolerant.
Regressionen pruefen fehlerhafte und gueltige Erweiterungsfelder sowie den
Fall, in dem der Override ein fehlendes Core-UV-Set ersetzt.

Quelle: KhronosGroup, `KHR_texture_transform` (inkl. Schema):
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_texture_transform

1 neuer `@Test`; insgesamt 1085 Kotlin-Tests, JS 236/236.

## KHR_texture_basisu-Quelle im Texture-Extension-Objekt

Der Abgleich der Khronos-Erweiterung `KHR_texture_basisu` ergab eine Luecke in
der Referenzpruefung: der Core-`texture.source` und `sampler` wurden bereits
auf vorhandene Indizes geprueft, aber der alternative Bildindex unter
`texture.extensions.KHR_texture_basisu.source` blieb unkontrolliert. Die
Erweiterung erlaubt KTX-v2-Bilder und kann mit einem Core-Quellbild als
Fallback oder ohne dieses Core-Fallback verwendet werden. Ohne Core-Fallback muss
die Erweiterung laut Spezifikation sowohl in `extensionsUsed` als auch in
`extensionsRequired` deklariert sein.

Der Parser validiert jetzt, falls `KHR_texture_basisu` angegeben ist, dessen
Objektform sowie den erforderlichen `source`-Index gegen die Image-Liste. Auch
der allgemeine `texture.extensions`-Wert muss ein Objekt sein. Damit bleiben
sowohl Extension-only-Texturen als auch Texturen mit PNG/JPEG-Fallback gueltig;
fehlende, falsch typisierte und ausserhalb der Image-Liste liegende Quellen
werden abgelehnt. Der Inhalt der KTX-Datei selbst (KTX-Header, DFD, KTX-Metadaten)
wird nicht geparst und ist weiterhin ausserhalb dieser JSON-Referenzvalidierung.

Quelle: KhronosGroup/glTF `KHR_texture_basisu` README und Schema
`texture.KHR_texture_basisu.schema.json`:
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_texture_basisu

1 neuer `@Test`; insgesamt 1086 Kotlin-Tests.

## Root-Erweiterungsdeklarationen

Der Khronos-Root-Schema-Abgleich fuer `extensionsUsed` und
`extensionsRequired` bestaetigt: beide optionalen Felder sind Arrays aus
Strings, muessen — falls vorhanden — mindestens einen Eintrag enthalten und
duerfen keine Duplikate enthalten. Die Spezifikation verlangt ausserdem, dass
jede erforderliche Erweiterung auch in `extensionsUsed` aufgefuehrt ist.

Der Parser prueft diese Feldtypen, Mindestlaenge, Eindeutigkeit und die
Teilmenge-Beziehung jetzt vor der weiteren GLB-Validierung. Unbekannte
Erweiterungsnamen bleiben erlaubt; es wird nicht versucht, ihren Inhalt zu
interpretieren. Regressionen umfassen kaputte Feldtypen, leere Arrays,
Nicht-String-Elemente, Duplikate, fehlende Deklarationen erforderlicher
Erweiterungen sowie gueltige optionale und required/used-Kombinationen.

Quellen: KhronosGroup `glTF.schema.json` (`extensionsUsed` und
`extensionsRequired`, inklusive `uniqueItems`/`minItems`) und glTF 2.0
Specification (required extensions muessen auch als used deklariert sein):
https://github.com/KhronosGroup/glTF/tree/main/specification/2.0/schema
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc

1 neuer `@Test`; insgesamt 1087 Kotlin-Tests.

## Material-Extensions: emissive strength und IOR

Der Schema- und Spezifikationsabgleich fuer `KHR_materials_emissive_strength`
ergibt einen optionalen Zahlenwert `emissiveStrength` mit Minimum 0 und ohne
Obergrenze. `KHR_materials_ior.ior` ist ebenfalls optional; erlaubt sind exakt
0 (der Spec-Gloss-Compatibilitaetsmodus) oder Werte ab 1, ohne obere Grenze.
Beide Extensions muessen als Objekte angegeben sein. Die Spezifikation schliesst
`KHR_materials_emissive_strength` zusammen mit `KHR_materials_unlit` aus;
`KHR_materials_ior` ist sowohl mit `KHR_materials_unlit` als auch mit
`KHR_materials_pbrSpecularGlossiness` inkompatibel.

Der Parser validiert jetzt Objektformen, endliche Zahlen, die erlaubten
Wertebereiche und die genannten Extension-Konflikte. Er fuegt keine
physikalischen Obergrenzen fuer IOR oder Emissionsstaerke hinzu. Tests decken
negative bzw. zwischen 0 und 1 liegende Werte, falsche JSON-Typen, nicht-endliche
Zahlen, Konflikte und gueltige Werte 0, 1 und >2 ab.

Quellen: KhronosGroup `KHR_materials_emissive_strength` und
`KHR_materials_ior` READMEs sowie jeweilige Material-Schemas:
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_materials_emissive_strength
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_materials_ior

1 neuer `@Test`; insgesamt 1088 Kotlin-Tests.

## Material-Extensions: transmission und volume

Der Khronos-Abgleich fuer `KHR_materials_transmission` bestaetigt
`transmissionFactor` im geschlossenen Intervall [0,1]. `transmissionTexture`
ist ein `textureInfo`-Objekt. `KHR_materials_volume` erlaubt ein nicht-negatives
`thicknessFactor`, ein strikt positives `attenuationDistance`, ein dreiteiliges
`attenuationColor` im Bereich [0,1] sowie `thicknessTexture` als `textureInfo`.
Beide Erweiterungen schliessen `KHR_materials_unlit` und
`KHR_materials_pbrSpecularGlossiness` aus. Die Volume-Erweiterung setzt in ihrer
Beschreibung eine durchlaessige Oberflaeche voraus, schreibt aber nicht
`KHR_materials_transmission` als einzig moegliche Abhaengigkeit vor; daher wird
keine solche starre Abhaengigkeit erzwungen.

Der Parser validiert die Zahlenfelder und Extension-Objekte, prueft beide
Texture-Info-Referenzen gegen die Texturliste und nimmt deren UV-Set in die
`TEXCOORD_n`-Pflicht jedes verwendenden Primitives auf. Tests decken falsche
Typen, Werte ausserhalb der Grenzen, falsche Referenzen, Extension-Konflikte
sowie fehlende/vorhandene UV-Attribute ab. Keine nicht spezifizierten
Obergrenzen werden hinzugefuegt.

Quellen: KhronosGroup `KHR_materials_transmission` und `KHR_materials_volume`
READMEs und Material-Schemas:
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_materials_transmission
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_materials_volume

1 neuer `@Test`; insgesamt 1089 Kotlin-Tests.

## KHR_materials_clearcoat

Das Khronos-Schema definiert `clearcoatFactor` und
`clearcoatRoughnessFactor` als Zahlen in [0,1]. `clearcoatTexture`,
`clearcoatRoughnessTexture` und `clearcoatNormalTexture` sind optionale
Texture-Info-Objekte; beim Normal-Map-Objekt ist zusaetzlich das optionale
`scale`-Feld eine Zahl ohne Wertebereichsgrenze. Die Extension darf nicht mit
`KHR_materials_unlit` oder `KHR_materials_pbrSpecularGlossiness` kombiniert
werden.

Alle drei Texture-Infos werden jetzt auf Form und Texturreferenz geprueft und
ihre effektiven UV-Sets werden fuer die Mesh-Pruefung beruecksichtigt. Eine
Clearcoat-Normalmap verlangt ausserdem Tangentialraum: laut Extension genuegen
`NORMAL` und `TANGENT` am Primitive oder eine Core-`normalTexture` am Material.
Diese harte Regel ist implementiert; die Empfehlung, bei vorhandenen beiden
Normalmaps dieselben UV-Sets zu waehlen, bleibt ein SHOULD und wird nicht als
Fehler erzwungen.

Regressionen decken Wertebereiche, JSON-Typen, kaputte Texturreferenzen,
Normal-Scale, inkompatible Extensions, UV-Pflicht und fehlenden Tangentialraum
ab. Negative `scale`-Werte bleiben erlaubt, weil das Schema keine Untergrenze
festlegt.

Quelle: KhronosGroup `KHR_materials_clearcoat` README und
`material.KHR_materials_clearcoat.schema.json`:
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_materials_clearcoat

1 neuer `@Test`; insgesamt 1090 Kotlin-Tests.

## Material-Extensions: sheen und anisotropy

`KHR_materials_sheen` definiert `sheenColorFactor` als drei Werte in [0,1],
`sheenRoughnessFactor` in [0,1] und zwei optionale Texture-Info-Objekte fuer
Farbe und Rauheit. `KHR_materials_anisotropy` definiert `anisotropyStrength`
in [0,1], eine endliche `anisotropyRotation` ohne Schema-Wertebereich sowie
eine optionale anisotropy-Textur. Beide Erweiterungen sind laut Khronos mit
`KHR_materials_unlit` und `KHR_materials_pbrSpecularGlossiness` inkompatibel.

Der Parser prueft die numerischen Felder, Objektformen und Texturreferenzen.
UV-Sets der Sheen- und Anisotropy-Texturen muessen vom Primitive geliefert
werden. Anisotropy verlangt, wie Clearcoat-Normalmapping, Tangentialraum via
`NORMAL` + `TANGENT` oder eine Core-`normalTexture`. Fuer Rotation werden keine
Schein-Grenzen etwa auf [0, 2*pi] erzwungen; negative und grosse endliche Werte
bleiben zulaessig.

Regressionen pruefen Faktorgrenzen und Typen, nicht-endliche Werte, fehlende
Texturreferenzen, die verbotenen Kombinationen, UV-Pflicht und die
Tangentialraum-Anforderung. Sheen und Clearcoat koennen laut Sheen-Spezifikation
zusammen verwendet werden; diese Kombination bleibt gueltig.

Quellen: KhronosGroup `KHR_materials_sheen` und `KHR_materials_anisotropy`
READMEs sowie jeweilige Material-Schemas:
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_materials_sheen
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_materials_anisotropy

1 neuer `@Test`; insgesamt 1091 Kotlin-Tests.

## Material-Extensions: specular und iridescence

`KHR_materials_specular.specularFactor` liegt in [0,1].
`specularColorFactor` ist ein dreiteiliges, nicht-negatives RGB-Array — anders
als viele andere Material-Farbwerte setzt das Schema hier keine Obergrenze 1.
Die zugehoerigen `specularTexture`- und `specularColorTexture`-Werte sind
optionale Texture-Infos.

`KHR_materials_iridescence` definiert `iridescenceFactor` in [0,1],
`iridescenceIor` mit Minimum 1 sowie nicht-negative
`iridescenceThicknessMinimum` und `iridescenceThicknessMaximum`. Die
Spezifikation erlaubt explizit, dass die Minimum-Dicke groesser als die
Maximum-Dicke ist; der Parser erzwingt daher keine Reihenfolge. Beide
Iridescence-Texturen und beide Specular-Texturen werden referenziell geprueft
und ihre UV-Sets muessen am Primitive vorhanden sein.

Beide Erweiterungen sind mit `KHR_materials_unlit` und
`KHR_materials_pbrSpecularGlossiness` inkompatibel. Sie koennen untereinander
kombiniert werden; auch Specular-Farbwerte groesser 1 und umgekehrte
Iridescence-Dickenbereiche bleiben nach Schema zulaessig.

Regressionen decken Typen, Grenzen, endliche Zahlen, Texturreferenzen,
Inkompatibilitaeten und erforderliche UV-Sets ab.

Quellen: KhronosGroup `KHR_materials_specular` und
`KHR_materials_iridescence` READMEs und jeweilige Material-Schemas:
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_materials_specular
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_materials_iridescence

1 neuer `@Test`; insgesamt 1092 Kotlin-Tests.

## Material-Extensions: diffuse transmission und dispersion

`KHR_materials_diffuse_transmission` legt `diffuseTransmissionFactor` und
alle drei Komponenten von `diffuseTransmissionColorFactor` auf [0,1] fest.
`diffuseTransmissionTexture` sowie `diffuseTransmissionColorTexture` sind
optionale Core-Texture-Infos. Beide Referenzen und deren effektive UV-Sets
werden geprueft. Die Extension ist laut Khronos inkompatibel mit
`KHR_materials_unlit` und `KHR_materials_pbrSpecularGlossiness`; sie kann
hingegen zusammen mit Transmission und Volume verwendet werden.

`KHR_materials_dispersion.dispersion` hat im Schema nur ein Minimum von 0,
keine Obergrenze. Khronos beschreibt Werte [0,1] als realistisch, laesst aber
auch groessere endliche Werte ausdruecklich zu (z. B. 2.04 fuer Rutile). Die
Extension baut auf `KHR_materials_volume` auf; sie ist inkompatibel mit Unlit
und SpecularGlossiness. Der Parser erzwingt daher Volume am selben Material,
lehnt negative/nicht-endliche Dispersion ab und akzeptiert grosse endliche
Werte. Keine Textur- oder UV-Regel existiert fuer Dispersion selbst.

`KHR_materials_retroreflection` ist eine neue, inzwischen ratifizierte
Khronos-Erweiterung. `retroreflectionFactor` liegt in [0,1],
`retroreflectionTexture` ist eine optionale Core-Texture-Info mit roten
Kanalwerten. Der Parser prueft Faktor, Referenz und UV-Set; unlit und
SpecularGlossiness sind laut Schema inkompatibel. Fuer die Textur werden keine
zusaetzlichen Kanal- oder Wertebereichsgrenzen auf die Texturinfo erfunden.

Regressionen decken Typen, Unter-/Obergrenzen, Texturreferenzen,
Inkompatibilitaeten, das Volume-Erfordernis, gueltige Dispersionen groesser 1,
Retroreflection-Faktor und UV-Pflichten fuer die Texturen ab.

Quellen: KhronosGroup `KHR_materials_diffuse_transmission`,
`KHR_materials_dispersion` und `KHR_materials_retroreflection` READMEs und
Material-Schemas:
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_materials_diffuse_transmission
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_materials_dispersion
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_materials_retroreflection

1 neuer `@Test`; insgesamt 1093 Kotlin-Tests.

## Material-Varianten und unlit

`KHR_materials_variants` ist eine Root-/Mesh-Primitive-Erweiterung. Das Root-
Objekt verlangt ein nicht-leeres `variants`-Array mit Objekten und String-
`name`; leere Namen sind gemaess JSON-Schema zulaessig. Primitive-Mappings
verlangen mindestens einen Eintrag, eine vorhandene Materialreferenz und
nicht-leere Variant-IDs. Variant-IDs muessen gueltig und innerhalb eines
Mappings eindeutig sein; zusaetzlich schreibt die README vor, dass jede
Variant-ID ueber das gesamte Mapping-Array der Primitive hoechstens einmal
verwendet wird. Diese Cross-Referenzen und Einmaligkeitsregeln sind nun
validiert.

`KHR_materials_unlit` fuegt keine Properties hinzu und ist effektiv ein
Objekt-Flag. Das Schema erlaubt zwar zusaetzliche Eintraege, daher werden sie
nicht als Fehler verworfen; der Extension-Wert selbst muss jedoch ein Objekt
sein. Die Unlit-/PBR-Konflikte anderer Material-Extensions bleiben separat
validiert.

Regressionen pruefen fehlerhafte Root- und Primitive-Objekte, Pflichtfelder,
leere Listen, Material-/Variant-Referenzen, doppelte Variant-IDs innerhalb
und zwischen Mappings, die Root-Abhaengigkeit sowie erlaubte leere Namen und
Unlit-Objektzusatzdaten.

Quellen: KhronosGroup `KHR_materials_variants` und `KHR_materials_unlit`
READMEs und Schemas:
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_materials_variants
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_materials_unlit

1 neuer `@Test`; insgesamt 1094 Kotlin-Tests.

## Archiviertes Specular-Glossiness-Materialmodell

`KHR_materials_pbrSpecularGlossiness` ist im Khronos-Repository als ratifiziert,
aber archiviert und durch `KHR_materials_specular` abgeloest markiert. Fuer
Kompatibilitaet mit Altdateien validiert der Parser trotzdem das Schema:
`diffuseFactor` ist RGBA mit vier Komponenten in [0,1], `specularFactor` RGB
mit drei Komponenten in [0,1], `glossinessFactor` liegt in [0,1].
`diffuseTexture` und `specularGlossinessTexture` sind optionale Texture-Infos;
Referenzen und effektive UV-Sets werden geprueft.

Wichtig ist die Abgrenzung zur neuen `KHR_materials_specular`: deren
`specularColorFactor` erlaubt Werte groesser als 1, waehrend das archivierte
Workflow-Schema fuer `specularFactor` explizit [0,1] vorgibt. Die jeweiligen
Regeln bleiben getrennt implementiert.

Regressionen decken falsche Objekt-/Arrayformen, Komponentenanzahlen,
Nichtzahlen, Werte ausserhalb der Grenzen, Texturreferenzen und fehlende UVs
ab; Minimalobjekt und Grenzwerte bleiben gueltig.

Quellen: KhronosGroup archiviertes `KHR_materials_pbrSpecularGlossiness`
README und Schema:
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Archived/KHR_materials_pbrSpecularGlossiness
https://github.com/KhronosGroup/glTF/blob/main/extensions/2.0/Archived/KHR_materials_pbrSpecularGlossiness/schema/glTF.KHR_materials_pbrSpecularGlossiness.schema.json

1 neuer `@Test`; insgesamt 1095 Kotlin-Tests.

## KHR_lights_punctual

Root-Erweiterung `KHR_lights_punctual` verlangt ein nicht-leeres
`lights`-Array. Jede Lichtdefinition braucht ein `type`-Stringfeld; im
Khronos-JSON-Schema gibt es neben den bekannten Werten auch einen generischen
String-Zweig, deshalb wird kein geschlossener Enum erzwungen. `color` ist ein
RGB-Vektor in [0,1], `intensity` eine endliche Zahl >= 0 ohne Obergrenze.
`range` muss positiv sein und ist laut Erweiterung nur fuer Punkt- und
Spot-Lichter zulaessig.

Spot-Lichter muessen ein `spot`-Objekt haben. `innerConeAngle` ist >= 0 und
kleiner als PI/2; `outerConeAngle` ist > 0 und <= PI/2; ausserdem muss der
innere Winkel kleiner als der aeussere sein. Nicht vorhandene Winkel behalten
die Schema-Defaults 0 und PI/4. Die Node-Erweiterung verlangt ein `light`-
Indexfeld, dessen Referenz auf eine Root-Lichtdefinition geprueft wird.

Regressionen decken Schemaobjekte, Farb- und Intensitaetsgrenzen, fehlende
Spotdaten, Winkelgrenzen, Range-Beschraenkungen und gueltige bzw. ungueltige
Node-Referenzen ab. Ein unbekannter, aber schema-konformer Typstring bleibt
erlaubt, sofern keine type-abhaengige Range gesetzt wird.

Quellen: KhronosGroup `KHR_lights_punctual` README sowie Root-, Light-, Spot-
und Node-Schemas:
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_lights_punctual
https://github.com/KhronosGroup/glTF/blob/main/extensions/2.0/Khronos/KHR_lights_punctual/schema/glTF.KHR_lights_punctual.schema.json
https://github.com/KhronosGroup/glTF/blob/main/extensions/2.0/Khronos/KHR_lights_punctual/schema/light.schema.json
https://github.com/KhronosGroup/glTF/blob/main/extensions/2.0/Khronos/KHR_lights_punctual/schema/light.spot.schema.json
https://github.com/KhronosGroup/glTF/blob/main/extensions/2.0/Khronos/KHR_lights_punctual/schema/node.KHR_lights_punctual.schema.json

1 neuer `@Test`; insgesamt 1096 Kotlin-Tests.

## KHR_node_visibility, hoverability und selectability

Die drei ratifizierten Node-Erweiterungen verwenden jeweils ein optionales
Boolean: `visible`, `hoverable` bzw. `selectable` (alle Standardwert `true`).
Die Schemata erlauben weitere Properties, deshalb werden diese nicht als
Fehler abgelehnt. Der Parser prueft, dass Extension-Werte Objekte und die
benannten Eigenschaften, sofern vorhanden, echte JSON-Booleans sind.

Die jeweilige hierarchische Vererbung wird nicht als statische Schema-
Bedingung behandelt: die Spezifikation macht die Eigenschaften durch
`KHR_animation_pointer` veraenderbar und beschreibt ihre Wirkung zur Laufzeit.

Regressionen pruefen alle drei Extensions auf falsche Typen, fehlende
optionale Werte, beide Booleschen Werte und erlaubte Zusatzfelder.

Quellen: KhronosGroup READMEs und Node-Schemas:
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_node_visibility
https://github.com/KhronosGroup/glTF/blob/main/extensions/2.0/Khronos/KHR_node_visibility/schema/node.KHR_node_visibility.schema.json
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_node_hoverability
https://github.com/KhronosGroup/glTF/blob/main/extensions/2.0/Khronos/KHR_node_hoverability/schema/node.KHR_node_hoverability.schema.json
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_node_selectability
https://github.com/KhronosGroup/glTF/blob/main/extensions/2.0/Khronos/KHR_node_selectability/schema/node.KHR_node_selectability.schema.json

1 neuer `@Test`; insgesamt 1097 Kotlin-Tests.

## KHR_animation_pointer

Die ratifizierte Erweiterung erlaubt Animationsziele fuer mutierbare glTF-
Eigenschaften. Das Channel-Target muss `path: "pointer"` enthalten, die
Extension `KHR_animation_pointer` ein Objekt mit einem nicht-leeren JSON Pointer
im RFC 6901-Format; `node` darf bei diesem Target nicht gesetzt sein. Der
Pointer muss auf eine im Asset definierte mutable Eigenschaft zeigen. Der
Parser loest RFC-6901-Tokens inklusive `~0`/`~1` auf und begrenzt bekannte
Targets auf mutable Pfade aus dem Khronos Asset Object Model (Core-TRS,
Materialfaktoren, morph weights, Licht- und Material-Extensions). Vector- und
Scalar-Typen werden aus diesen Pfadtemplates abgeleitet statt aus der zufaelligen
JSON-Arraylaenge. Float-Properties duerfen FLOAT- und laut Extension erlaubte
Integer-Accessor-Komponenten verwenden; boolesche Ziele verlangen
SCALAR/UNSIGNED_BYTE mit STEP-Interpolation. `float[]`-Targets wie Node-Weights
verwenden SCALAR-Ausgaben mit der passenden Wertezahl pro Keyframe. Bekannte
Schema-Defaults (u. a. PBR-Faktoren, Node-TRS, Morph-Weights und Node-Behavior)
werden beruecksichtigt. Doppelte Ziele einschliesslich der gleichzeitigen
Adressierung eines Arrays und seiner Elemente werden abgelehnt.

Die Pruefung bleibt statische GLB-Validierung, keine vollstaendige
Implementierung des Asset Object Model: nicht jeder optionale Default aller
Kamera- und Extension-Pfade wird aufgeloest; Animation-Outputwerte werden nicht
fuer jede Property gegen alle semantischen Wertebereiche validiert. Werte in
`extras` bleiben anwendungsspezifisch und werden nur anhand ihrer vorhandenen
JSON-Form klassifiziert. Read-only `int`- und `ref`-Pfade des Object Models sind
keine unterstuetzten Animationsziele.

Regressionen decken Materialfaktoren einschliesslich PBR- und IOR-Defaults,
boolesche Node-Properties, einen Integer-Accessor fuer Float-Daten, app-
spezifische numerische Arrays, Pointer-Format/-Aufloesung, ungueltige bzw.
immutable Ziele, unpassende Outputtypen, `target.node` und doppelte Ziele ab.

Quellen: KhronosGroup `KHR_animation_pointer` README, Target-Extension-Schema
und glTF Asset Object Model:
https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_animation_pointer
https://github.com/KhronosGroup/glTF/blob/main/extensions/2.0/Khronos/KHR_animation_pointer/schema/animation.channel.target.KHR_animation_pointer.schema.json
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/ObjectModel.adoc

1 neuer `@Test`; insgesamt 1098 Kotlin-Tests.

## 187. Buffer-Laengen und externe Buffer-IRIs muessen schema-konform sein

### Befund

Das Khronos-Buffer-Schema verlangt fuer `byteLength` eine positive ganze
Zahl. Die Parserpruefung akzeptierte bisher `0`; fuer Buffer ab Index 1 wurde
zwar ein URI-String verlangt, dessen `iri-reference`-Syntax aber nicht
validiert. Damit konnten ein leer deklarierter Buffer und malformed relative
URIs als gueltig durchgehen.

### Fix und Regressionen

`byteLength` muss jetzt mindestens 1 sein. Externe Buffer-URIs werden mit dem
vorhandenen IRI-Referenz-Parser geprueft; relative Pfade wie `external.bin`
bleiben zulaessig. Die bestehenden Buffer-Regressionen decken nun auch
`byteLength: 0` und einen URI mit Leerzeichen ueber ByteArray- und Datei-
Parser ab.

Quelle: KhronosGroup glTF 2.0 `buffer.schema.json` (Minimum 1 und Format
`iri-reference`):
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/buffer.schema.json

Keine neue `@Test`-Methode; insgesamt 1098 Kotlin-Tests.

## 188. Integer-Properties akzeptieren ganze Dezimal- und Exponentnotation

### Befund

glTF-Spezifikation 2.0 Abschnitt 2.7 erlaubt fuer Properties mit Integer-
Schema-Typ auch JSON-Zahlen wie `100.0` und `1e2`, sofern der mathematische
Wert ganzzahlig ist. Die gemeinsame Parser-Hilfe las Integer-Properties bisher
nur mit einem ganzzahligen Textparser ein und lehnte diese zulaessigen Formen
ab. Das betraf unter anderem Buffer-Laengen, Indizes, Accessor-Felder,
Komponententypen, Counts und Offsets.

### Fix und Regressionstest

Die zentrale `longOrNull`-Konvertierung nutzt nun exakte Dezimalarithmetik:
Dezimal- und Exponentnotation werden akzeptiert, wenn ihr Wert ohne
Rundungsverlust in `Long` darstellbar ist. Nicht-ganzzahlige Werte und
Ueberlaeufe bleiben ungueltig. Die neue Regression prueft Buffer-Laenge,
Buffer-/View-/Accessor-Referenzen, Offset, Komponententyp und Count in
Integer-aequivalenter Schreibweise sowie einen fractional Buffer-Wert; beide
Parser-Einstiege werden verwendet.

Quelle: KhronosGroup glTF 2.0, Abschnitt „JSON Encoding“, Regel zu Properties
mit Integer-Typ:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#json-encoding

1 neuer `@Test`; insgesamt 1099 Kotlin-Tests.

## 189. Accessor-Offsets erfordern einen Basis-BufferView

### Befund

Das Khronos-Accessor-Schema definiert `dependentRequired`: Wenn `byteOffset`
angegeben ist, muss auch `bufferView` vorhanden sein. Ein sparse Accessor darf
zwar ohne Basis-BufferView existieren, aber dann gibt es keinen BufferView, auf
den sein eigener `byteOffset` bezogen werden koennte. Der Parser pruefte diese
Abhaengigkeit bisher nicht und akzeptierte daher die ungueltige Kombination.

### Fix und Regressionstest

Die Accessor-Bereichsvalidierung lehnt nun `byteOffset` ohne `bufferView` ab,
auch wenn der Accessor sparse Werte enthaelt. Regressionen bestaetigen, dass
sowohl ein gueltiger sparse Accessor ohne Basis-View als auch ein dense View-
Accessor weiterhin akzeptiert werden; der fehlerhafte sparse Fall wird ueber
ByteArray- und Datei-Parser abgelehnt.

Quelle: KhronosGroup glTF 2.0 `accessor.schema.json`, `dependentRequired` fuer
`byteOffset`/`bufferView`:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/accessor.schema.json

1 neuer `@Test`; insgesamt 1100 Kotlin-Tests.

## 190. Vertex-Attribute-Accessoren muessen vier-Byte-ausgerichtet sein

### Befund

Abschnitt 3.7.3.5 der glTF-2.0-Spezifikation verlangt fuer Vertex-Attribute,
dass der Accessor-Offset innerhalb des BufferViews ein Vielfaches von vier ist.
Ist die Komponentenbreite kleiner als vier Bytes, muss ausserdem ein
`byteStride` am BufferView definiert sein. Der Parser pruefte bisher nur die
Komponentenausrichtung und verlangte `byteStride` nur dann, wenn mehrere
Attribute denselben BufferView teilen. Dadurch wurden einzelne UBYTE-/USHORT-
Attribute ohne den vorgeschriebenen Stride sowie nicht vier-Byte-ausgerichtete
Attribut-Offsets akzeptiert.

### Fix und Regressionen

Die Vertex-Attributpruefung verlangt nun einen Offset, der durch vier teilbar
ist, und fuer Komponenten kleiner als vier Bytes einen BufferView-`byteStride`.
Regressionen akzeptieren einen korrekt gestrideten UBYTE-TEXCOORD-Accessor und
weisen sowohl den fehlenden Stride als auch einen Offset von einem Byte ab;
ByteArray- und Datei-Parser werden geprueft.

Quelle: KhronosGroup glTF 2.0, Abschnitt „Accessing Data from Buffer Views“
(3.7.3.5), Vertex-Attribut-Ausrichtung:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#data-alignment

1 neuer `@Test`; insgesamt 1101 Kotlin-Tests.

## 191. Optionale Accessor-Bounds muessen zu Typ und Komponenten passen

### Befund

Die glTF-Spezifikation verlangt, dass jedes vorhandene `min`- oder `max`-Array
genau so viele Werte wie der Accessor Komponenten hat. Die Accessor-Schema-
Definition verlangt numerische Elemente; die Spezifikation legt fuer Integer-
Accessor zudem fest, dass Bounds die tatsaechlich darstellbaren Integerwerte
angeben muessen. Bisher wurden diese Bounds nur fuer POSITION und
Animationsinputs genauer geprueft. Andere Accessoren konnten daher Arrays mit
falscher Laenge, Strings, fractional Integer-Grenzen oder Werte ausserhalb des
Komponententyps enthalten.

### Fix und Regressionen

Alle Accessor-Bounds werden jetzt geprueft, auch wenn nur `min` oder nur `max`
vorhanden ist: Arrayform und Dimensionszahl muessen stimmen, Werte muessen
numerisch und fuer den Komponententyp darstellbar sein; wenn beide Grenzen
vorliegen, muss `min` komponentenweise kleiner oder gleich `max` sein. Fuer
Float32-Bounds werden nicht-endliche Float32-Werte abgelehnt. Regressionen
decken gueltige einzelne Grenzen sowie falsche Dimensionen, Stringwerte,
fraktionale Integer-Grenzen, Werte ausserhalb des Integer-Typs und vertauschte
Bounds ab; ByteArray- und Datei-Parser werden getestet.

Quellen: KhronosGroup glTF 2.0 `accessor.schema.json` (Zahlenfelder) und
Abschnitte „Accessor Bounds“ sowie „Accessor Data Types“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/accessor.schema.json
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#accessor-bounds

1 neuer `@Test`; insgesamt 1102 Kotlin-Tests.

## 192. Accessoren ohne BufferView koennen implizite Nullwerte liefern

### Befund

Die Spezifikation beschreibt fuer Accessoren ohne `bufferView` ausdruecklich
eine Elementquelle: Sofern keine Extension eine andere Quelle bereitstellt,
kommen die Werte aus einer unendlichen Folge von Nullbytes. Das ist insbesondere
bei null-initialisierten Mesh-Attributen gueltig und benoetigt weder Buffer noch
sparse Ersetzungen. Die Parserpruefung verlangte bisher dagegen stets entweder
einen `bufferView` oder ein `sparse`-Objekt und verwarf damit gueltige Assets.

### Fix und Regressionstest

Die Accessor-Bereichspruefung akzeptiert jetzt einen Accessor ohne `bufferView`
und ohne `sparse` als implizite Nullquelle; ein vorhandenes `byteOffset` bleibt
weiterhin unzulaessig. Vorhandene Bounds muessen bei dieser bekannten Nullquelle
Nullwerte beschreiben. Eine Regression baut ein punktfoermiges Mesh, dessen
POSITION-Accessor ausschliesslich aus diesen Nullwerten besteht, und prueft den
ByteArray- sowie den Datei-Parser. Zusaetzlich werden Animationsinputs ohne
Datenquelle nur bei genau einem Keyframe akzeptiert, denn mehrere implizite
Null-Zeitstempel waeren nicht streng steigend.

Quellen: KhronosGroup glTF 2.0, Abschnitt „Accessors“ (3.7.3), Beschreibung von
Accessoren ohne `bufferView`, und „Input Accessor“ (3.10.1):
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#accessors
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#animations-samplers-input

1 neuer `@Test`; insgesamt 1103 Kotlin-Tests.

## 193. Float-Vertexwerte muessen endlich sein; COLOR_0, WEIGHTS_n und TANGENT haben Wertebereichsregeln

### Befund

Die Spezifikation verbietet NaN und Unendlich in Float-Vertexattributen und
Float-Morphdaten. Zusaetzlich muessen alle `COLOR_0`-Komponenten im Bereich
[0, 1] liegen und die W-Komponente von `TANGENT` genau -1 oder +1 sein. Der
Parser validierte bisher zwar Typ, Form und Bufferbereiche, las diese Werte
aber nicht aus dem GLB-BIN-Chunk; fehlerhafte Float-Payloads konnten daher
unbemerkt akzeptiert werden. Auch das normative Verbot negativer `WEIGHTS_n`-
Komponenten wurde nicht fuer float-basierte Payloads geprueft.

### Fix und Regressionen

Der Parser prueft nun dichte Float-Vertex- und Morphwerte sowie sparse
Float-Accessoren, deren Basis-, Index- und Werte-BufferViews alle im GLB-BIN-
Chunk liegen. Die Werte werden in begrenzten Chunks gelesen, ohne komplette
Accessoren im Speicher zu materialisieren. Floatwerte muessen endlich sein; `WEIGHTS_n`-Werte muessen nicht-negativ sein,
fuer `COLOR_0` gelten zusaetzlich [0, 1] und fuer `TANGENT.w` exakt ±1.
Regressionen pruefen dichte und sparse Farbwerte, nichtnegative und negative
Gewichte, beide Tangent-Handedness-Werte sowie negative/zu grosse Farben, NaN,
Unendlich und ungueltige Tangent-Werte ueber ByteArray- und Datei-Parser.

Externe Buffer und sparse Float-Accessoren mit mindestens einem externen
Basis-, Index- oder Werte-BufferView werden an dieser Stelle nicht
materialisiert; deren Struktur bleibt geprueft, aber diese Inhaltsregeln werden
fuer jene Payloads noch nicht vollstaendig verifiziert.

Quellen: KhronosGroup glTF 2.0, Abschnitte „Vertex Attributes“ (3.8.2.2),
„Morph Targets“ (3.8.2.5) und „Skinned Mesh Primitive Attributes“ (3.8.3.1):
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#meshes-attributes
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#morph-targets
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#skinned-mesh-primitive-attributes

1 neuer `@Test`; insgesamt 1104 Kotlin-Tests.

## 194. Skinned Meshes: Attributpaare, Joint-Zuordnungen und quantisierte Gewichtssummen

### Befund

Die Spezifikation verlangt, dass ein Node mit `skin` auch `mesh` definiert;
jeder Primitive dieses Meshes muss `JOINTS_n`/`WEIGHTS_n`-Paare enthalten. Alle
Joint-Indizes in diesen Primitives muessen ausserdem kleiner als die Anzahl der
Joints des referenzierten Skins sein. Joint-Indizes, deren zugehoerige
`WEIGHTS_n`-Komponente ungleich null ist, muessen pro Vertex ueber alle Sets
eindeutig sein. Wiederholungen mit Gewicht null sind erlaubt. Wenn alle
`WEIGHTS_n`-Sets unorm8/unorm16 verwenden, muss die Summe nach Dequantisierung
exakt 1.0 ergeben. Bisher pruefte der Parser nur Referenzen, Paarformen und
Attributtypen.

### Fix und Regressionen

Skinned Nodes muessen jetzt ein Mesh referenzieren, dessen Primitive
Skinning-Attributpaare besitzen. Fuer dense BIN-Accessoren werden Joint-Indizes
in begrenzten Chunks gegen die Joint-Anzahl des Skins geprueft; ausserdem werden
aktive doppelte Einfluesse ueber alle `JOINTS_n`-Sets abgelehnt. Wenn alle
Gewichtssets normalisierte UBYTE/USHORT-Accessoren sind, werden UBYTE-Werte mit
257 auf die gemeinsame 16-Bit-Skala gehoben und die Summe muss 65535 betragen.
Regressionen decken den Khronos-Mischbreiten-Beispielwert und eine Summe knapp
unter 1.0 ab. Ausserdem akzeptieren sie einen doppelten Index mit Nullgewicht
und einen gueltigen Skin-Index; fehlende Skinning-Paare, aktive Duplikate und
Joint-Indizes ausserhalb der Skin-Jointliste werden abgelehnt. ByteArray- und
Datei-Parser werden geprueft.

Sparse und externe JOINTS-/WEIGHTS-Payloads werden fuer diese Inhaltspruefungen
noch uebersprungen; ihre Struktur bleibt weiterhin geprueft.

Quellen: KhronosGroup glTF 2.0, Abschnitte „Skinned Mesh Primitive Attributes“
(3.8.2.6) und „Skinned Mesh Primitives“ (3.10.3):
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#skinned-mesh-primitive-attributes
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#instantiation-skinned

1 neuer `@Test`; insgesamt 1105 Kotlin-Tests.

## 195. Skin-Joints brauchen einen gemeinsamen Vorfahren in der Instanzszene

### Befund

Die glTF-Spezifikation verlangt, dass alle Joint-Nodes eines Skins einen
gemeinsamen Vorfahren haben. Wenn ein Node mit diesem Skin einer Szene angehoert,
muss dieser gemeinsame Vorfahr ebenfalls zu derselben Szene gehoeren. Der
Parser pruefte bisher die Eindeutigkeit der Jointliste und einen optionalen
`skeleton`-Verweis, aber nicht, ob die Joint-Nodes tatsaechlich im selben
Node-Hierarchiebaum liegen oder ob ihr gemeinsamer Vorfahr mit der Szene der
Mesh-Instanz geteilt wird.

### Fix und Regressionen

Der Parser ermittelt nun je Skin den niedrigsten gemeinsamen Vorfahren der
Joint-Nodes und weist Skins mit getrennten Hierarchiewurzeln ab. Fuer jede
Szene werden die von ihren Root-Nodes erreichbaren Nodes gesammelt. Wird ein
Skin an einem Node dieser Szene instanziiert, muss auch der gemeinsame
Joint-Vorfahr in derselben Szene liegen. Regressionen decken getrennte
Joint-Hierarchien, eine gueltige gemeinsame Szene und einen Joint-Vorfahr
ausserhalb der Instanzszene ab; ByteArray- und Datei-Parser werden geprueft.

Quelle: KhronosGroup glTF 2.0, Abschnitte „Joint Hierarchy“ und „Skinned Mesh
Primitives“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#joint-hierarchy
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#instantiation-skinned

1 neuer `@Test`; insgesamt 1106 Kotlin-Tests.

## 196. Morph-Target-Attribute und Gewichtstabellen muessen zusammenpassen

### Befund

Jedes Attribut eines Morph-Targets muss auch im Basis-Primitive vorkommen.
Wenn mehrere Primitive desselben Meshes Morph-Targets definieren, muessen ihre
Target-Anzahlen uebereinstimmen. Die optionalen Defaultgewichte des Meshes und
die optionalen Gewichte eines Node-Overrides muessen jeweils genau so viele
Eintraege wie das Mesh Morph-Targets besitzen. Node-Gewichte setzen ausserdem
eine Mesh-Referenz voraus. Diese Strukturregeln wurden bisher nur teilweise
geprueft, etwa wenn eine Gewichtsanimation die Target-Anzahl benoetigte.

### Fix und Regressionen

Die Mesh-Pruefung validiert jetzt Morph-Target-Attributnamen gegen die
Basisattribute und vergleicht die Target-Anzahlen aller betroffenen Primitive.
Mesh-Defaultgewichte und Node-Overrides werden gegen diese Anzahl geprueft;
vorhandene Gewichtswerte muessen JSON-Zahlen sein. Regressionen akzeptieren
passende Mesh-/Node-Gewichte und weisen ein fehlendes Basisattribut,
uneinheitliche Primitive-Targetzahlen sowie falsch lange Mesh- oder Node-
Gewichtsarrays ab. ByteArray- und Datei-Parser werden geprueft.

Quellen: KhronosGroup glTF 2.0, Abschnitte „Morph Targets“ und
„Instantiation — Morph Targets“ sowie `node.schema.json`:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#morph-targets
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#instantiation-morph-targets
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/node.schema.json

1 neuer `@Test`; insgesamt 1107 Kotlin-Tests.

## 197. Pflichtarrays muessen die Khronos-Mindestlaenge einhalten

### Befund

Die Root-Schemas verlangen fuer jedes vorhandene Asset-Array mindestens ein
Element, darunter `buffers`, `accessors`, `meshes`, `nodes`, `scenes`,
`materials` und `animations`. Auch `mesh.primitives` ist erforderlich und darf
nicht leer sein. Wenn die optionalen Listen `scene.nodes` oder `node.children`
angegeben werden, muessen sie mindestens einen Eintrag enthalten. Der Parser
liess einige dieser Arrays bislang leer oder fehlend passieren; das konnte
unvollstaendige Meshes und leere Szenen-/Node-Strukturen als gueltig einstufen.

### Fix und Regressionen

Eine zentrale Root-Pruefung weist leere oder falsch typisierte optionale
Khronos-Root-Arrays ab. Zusaetzlich werden fehlende/leere `mesh.primitives`,
leere `scene.nodes` und leere `node.children` verworfen. Regressionen testen
alle 13 Root-Array-Eigenschaften sowie diese vier verschachtelten Faelle ueber
ByteArray- und Datei-Parser. Bestehende Metadaten- und Kompressionstests wurden
auf schema-konforme Fixtures umgestellt.

Quellen: KhronosGroup glTF 2.0 `glTF.schema.json`, `mesh.schema.json`,
`scene.schema.json` und `node.schema.json`:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/glTF.schema.json
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/mesh.schema.json
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/scene.schema.json
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/node.schema.json

1 neuer `@Test`; insgesamt 1108 Kotlin-Tests.

## 198. Jedes benutzte Extension-Objekt muss in `extensionsUsed` stehen

### Befund

Die Root-Pruefung stellte bislang nur sicher, dass `extensionsRequired` eine
Teilmenge von `extensionsUsed` ist. Sie suchte aber nicht in den tatsaechlichen
`extensions`-Objekten des Assets nach weiteren verwendeten Erweiterungen.
Dadurch konnten beispielsweise Node-, Material- oder Root-Erweiterungen
auftreten, ohne dass ihr Name in `extensionsUsed` deklariert war.

### Fix und Regressionen

Der Parser durchlaeuft jetzt den JSON-Baum rekursiv. Jedes `extensions`-Objekt
muss ein Objekt sein, und alle darin enthaltenen Extension-Namen muessen in der
Root-Liste `extensionsUsed` vorkommen. Die bestehende Teilmengenregel fuer
`extensionsRequired` bleibt zusaetzlich bestehen. Eine Regression weist ein
nicht deklariertes Node-Extension-Objekt ab und akzeptiert dasselbe Objekt mit
korrekter Deklaration; beide Parser-Einstiegspfade werden getestet. Die
Erweiterungs-Fixtures deklarieren ihre verwendeten Extensions jetzt
schema-konform.

Quelle: KhronosGroup glTF 2.0, Abschnitt „Extensions“ und `glTF.schema.json`:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#extensions
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/glTF.schema.json

1 neuer `@Test`; insgesamt 1109 Kotlin-Tests.

## 199. Kamera-Projektionen muessen Pflichtwerte und Clipping-Regeln einhalten

### Befund

Der Parser pruefte bisher nur, ob Nodes auf vorhandene Kameras verweisen.
Kameraobjekte selbst konnten ohne `type` oder ohne das zur Perspektiv- bzw.
Orthographic-Projektion passende Parametersobjekt durchrutschen. Ebenfalls
ungeprueft waren fehlende Pflichtparameter, nichtpositive Perspektivwerte,
`zfar <= znear` sowie null-grosse orthographische Magnifikationen.

### Fix und Regressionen

Eine neue Kamerapruefung validiert `type`, die erforderlichen
Perspektiv-/Orthographic-Objekte, alle vorgeschriebenen numerischen Felder und
die endlichen Werte. Sie erzwingt positive Perspektiv-`yfov`/`znear` und
`aspectRatio`, prueft bei endlicher Perspektive `zfar > znear`, und verlangt
bei Orthographic-Projektionen `xmag`/`ymag != 0`, `znear >= 0` sowie
`zfar > znear` und `zfar > 0`. Das in der Spezifikation als SHOULD formulierte
`yfov < pi` und positive statt nur nichtnullige `xmag`/`ymag` werden nicht als
harte Ablehnungsregel behandelt. Regressionen decken endliche und unendliche
Perspektive, Orthographic und benutzerdefinierte Projektionstypen sowie
fehlende/fehlerhafte Werte ab; ByteArray- und Datei-Parser werden getestet.

Quellen: KhronosGroup glTF 2.0, Kamera- und Projektionsabschnitte sowie die
Kamera-Schemas:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#cameras
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#projection-matrices
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/camera.schema.json
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/camera.perspective.schema.json
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/camera.orthographic.schema.json

1 neuer `@Test`; insgesamt 1110 Kotlin-Tests.

## 200. Asset-Generator und Copyright muessen Zeichenketten sein

### Befund

Das `asset`-Schema verlangt `version` und definiert `generator` sowie
`copyright` als optionale Zeichenketten. Die Version wurde bereits geprueft,
aber falsch typisierte Generator- oder Copyright-Werte konnten unbeachtet
bleiben und wurden bei der Statistikextraktion lediglich als fehlende Metadaten
behandelt.

### Fix und Regressionen

Die Asset-Pruefung weist jetzt vorhandene `generator`- und `copyright`-Werte
ab, wenn sie keine JSON-Strings sind, akzeptiert dabei aber auch leere Strings.
Regressionen testen Zahlen, Boolean, Array und Objekt als ungueltige Werte
sowie gueltige, auch leere, Textwerte; ByteArray- und Datei-Parser werden
geprueft.

Quelle: KhronosGroup glTF 2.0 `asset.schema.json`:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/asset.schema.json

1 neuer `@Test`; insgesamt 1111 Kotlin-Tests.

## 201. Integer-Accessor-Bounds muessen den tatsaechlichen BIN-Werten entsprechen

### Befund

Das Accessor-Schema und die Spezifikation verlangen, dass Integer-`min`/`max`
die tatsaechlich adressierten Werte exakt wiedergeben. Der Parser pruefte
bisher nur Arrayform, Dimensionszahl, Darstellbarkeit und `min <= max`, nicht
aber den Abgleich mit den Bin-Daten. So konnten Accessoren mit plausiblen, aber
falschen Bounds akzeptiert werden.

### Fix und Regressionen

Fuer dichte, BIN-gespeicherte Integer-Accessoren ermittelt der Parser jetzt in
begrenzten Chunks das rohe komponentenweise Minimum und Maximum und vergleicht
jede vorhandene Grenze mit den deklarierten Bounds. Bei normalisierten
Integer-Accessoren gilt laut Spezifikation der Wert vor der Normalisierung.
Das gilt fuer Scalar-, Vektor- und Matrixlayouts, einschliesslich
Spaltenpadding und Stride, sowie signed/unsigned Byte-, Short- und
Unsigned-Int-Werte. Regressionen decken quantisierte POSITION-Vektoren,
einen normalisierten scalar USHORT-Accessor, eine gepaddete MAT2-UBYTE-Matrix
und einen UINT32-Wert oberhalb des vorzeichenbehafteten Bereichs ab; exakt
passende Grenzen werden akzeptiert, falsche Grenzen abgelehnt. ByteArray- und
Datei-Parser werden geprueft.

Sparse-Werte werden seit Finding 202 fuer vollstaendige und teilweise
Ersetzungen abgeglichen, sofern Sparse-Payloads und ein vorhandener Basisbuffer
in BIN-Buffer 0 liegen. Externe Buffer-Payloads bleiben beim Inhaltsabgleich
ausgenommen. Fuer Accessoren ohne BufferView und ohne Sparse-Overrides duerfen
Bounds laut Spezifikation beliebige darstellbare Werte beschreiben.

Quellen: KhronosGroup glTF 2.0, Abschnitte „Accessor Bounds“ und
„Vertex Attributes“ sowie `accessor.schema.json`:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#accessor-bounds
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#meshes-attributes
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/schema/accessor.schema.json

1 neuer `@Test`; insgesamt 1112 Kotlin-Tests.

## 202. Sparse-Accessor-Werte muessen Bounds einhalten

### Befund

Finding 201 glich dichte Integer-Accessor-Daten mit den deklarierten
`min`/`max`-Werten ab, uebersprang aber Sparse-Payloads. Laut Spezifikation
beziehen sich die Bounds bei Sparse-Accessoren auf die effektiven Werte nach
Anwendung aller Ersetzungen.

### Fix und Regressionen

Der Parser liest nun BIN-gespeicherte Sparse-Indizes und -Werte in begrenzten
Chunks. Bei vollstaendigen Ersetzungen ergeben die Sparse-Werte direkt die
Bounds. Bei Accessoren ohne Basis-`bufferView` werden nicht ersetzte Elemente
als implizite Nullen in das Minimum/Maximum einbezogen. Bei vorhandenem
BIN-Basisbuffer werden ueberschriebene Basiswerte ausgelassen und die
Ersatzwerte an ihrer Stelle beruecksichtigt. Eine streng aufsteigende
Indexfolge wird auf Wertebereich und Eindeutigkeit geprueft; die Pruefung
unterstuetzt skalare, Vektor- und Matrixlayouts einschliesslich Padding.

Regressionen decken vollstaendige Ersetzungen, partielle Overrides eines
impliziten Null-Basis-Accessors sowie interleavte Basisdaten ab. Sie pruefen,
dass ersetzte alte Extremwerte trotz Byte-Stride nicht eingehen und Sparse-
Index-/Wert-Chunks ueber die 128-Element-Grenze hinweg korrekt verarbeitet
werden. Passende Bounds werden akzeptiert, falsche Minima oder Maxima abgelehnt;
ByteArray- und Datei-Parser werden geprueft. Sparse- oder Basis-Payloads in
externen Buffern bleiben ausgenommen, da sie lokal nicht materialisiert werden.

Quelle: KhronosGroup glTF 2.0, Abschnitt „Accessor Bounds“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#accessor-bounds

1 neuer `@Test`; insgesamt 1113 Kotlin-Tests.

## 203. Dichte Float-Accessor-Bounds muessen nach float32-Rundung stimmen

### Befund

Die glTF-2.0-Spezifikation empfiehlt, dass deklarierte `min`- und `max`-Werte
bei Gleitkomma-Accessoren exakt den gelesenen Grenzen entsprechen. Weichen sie
als JSON-Zahlen ab, muessen sie nach Rundung auf den Komponententyp exakt
uebereinstimmen. Der Parser pruefte bislang Struktur, Zahlenbereich und
Reihenfolge der Bounds, verglich sie aber nicht mit dichten Float-Daten im
GLB-BIN-Chunk.

### Fix und Regressionen

Dichte float32-Accessoren mit vorhandenen Bounds werden jetzt chunkweise aus
BIN-Buffer 0 gelesen. Die tatsaechlichen komponentenweisen Extrema werden
ermittelt und mit den JSON-Bounds verglichen, nachdem diese auf float32
gerundet wurden. Nicht-endliche Payloadwerte werden dabei abgelehnt. Tests
pruefen exakt passende Bounds, die zulaessige Rundung von `1.2` auf den
gespeicherten float32-Wert sowie ein falsches Maximum; ByteArray- und
Datei-Parser werden jeweils abgedeckt.

Sparse-Float-Payloads aus BIN-Buffer 0 werden ebenfalls chunkweise geprueft:
bei vollstaendigen Ersetzungen, bei partiellen Ersetzungen eines impliziten
Null-Basis-Accessors und beim Zusammenfuehren mit einer dichten BIN-Basis.
Ueberschriebene Basisextrema werden nicht mitgezaehlt. Externe URI-Payloads
bleiben ausgenommen, weil der Parser sie ohne Download nicht lesen kann.

Zusaetzliche Regressionen pruefen alle drei Sparse-Faelle sowie veraltete Bounds,
die nur auf einem ueberschriebenen Extremwert beruhen. ByteArray- und Datei-
Parser werden abgedeckt.

Quelle: KhronosGroup glTF 2.0, Abschnitt „Accessor Bounds“:
https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc#accessor-bounds

2 neue Tests; insgesamt 1115 Kotlin-Tests.
