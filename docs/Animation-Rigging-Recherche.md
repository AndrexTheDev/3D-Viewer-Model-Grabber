# Animationen und Rigging: Ist-Zustand, Soll-Zustand, Befunde

Systematische Prüfung der Frage „kommt die App mit Animationen und Rigging
klar?" — entlang der ganzen Kette, nicht nur an einer Stelle.

Anlass: Die App warb an mehreren Stellen mit Animationsunterstützung
(`model.animationCount`, `hasSkins`, `hasMorphTargets`, `autoAnimate = true`,
Strategie-A-Beschreibung „mit Materialien, Animationen und Texturen"). Geprüft
wurde, ob das über die ganze Kette stimmt: Erkennung → Speicherung →
Anzeige → Export → Vorschau.

---

## 1. Was glTF 2.0 für Animationen und Skins verlangt

Quellen: Khronos glTF 2.0 Spezifikation (§ Animations, § Skins, § Meshes),
glTF-Tutorial 020 (Skins), Quick Reference Guide.

### 1.1 Animation

Eine Animation besteht aus `channels` und `samplers`.

- **channel.target** = `{ node, path }`, `path` ∈ `translation` | `rotation` |
  `scale` | `weights`. **`path: "weights"` animiert Morph-Target-Gewichte** —
  das ist der häufigste Fall bei Gesichtern, Kleidung und Blendshapes.
- **sampler** = `{ input, output, interpolation }`, `interpolation` ∈ `LINEAR` |
  `STEP` | `CUBICSPLINE`.
- **Harte Anforderungen an die Daten:**
  - `input` (Zeitstempel): FLOAT/SCALAR, **beginnend bei ≥ 0.0, streng
    aufsteigend**.
  - Bei LINEAR/STEP: Anzahl Output-Elemente **=** Anzahl Input-Elemente.
  - Bei CUBICSPLINE: Output hat **dreifach** so viele Elemente
    (in-tangent, value, out-tangent).
  - Rotationen sind Quaternionen in **(x, y, z, w)**.
  - Ein animierter Knoten darf **kein `matrix`** haben, nur TRS.

Diese Regeln sind der Grund, warum „Animationen mitnehmen" nicht heißt
„irgendwas exportieren, das `animations` enthält": Ein Exporter, der die
Zeitstempel nicht monoton hält oder die CUBICSPLINE-Dreifachregel verletzt,
erzeugt eine Datei, die formal glTF ist und beim Laden still nichts
animiert.

### 1.2 Skin (Rigging)

- `skin.joints` = Knotenindizes, **Reihenfolge ist bindend**: 
  `inverseBindMatrices[i]` gehört zu `joints[i]`.
- `inverseBindMatrices` ist **optional**. Fehlt es, gelten **Identitätsmatrizen**
  — das ist ausdrücklich erlaubt und bedeutet „die Gelenke stehen schon in
  Bind-Pose".
- Ein Knoten mit `skin` **muss** `JOINTS_0` und `WEIGHTS_0` in **allen**
  Primitiven seines Meshes haben.
- Alle Gelenke eines Skins müssen **derselben Szene** angehören.
- `skeleton` ist optional: der gemeinsame Wurzelknoten der Gelenkhierarchie
  (oder ein direkter/indirekter Elternteil davon).
- Bis zu 4 Einflüsse pro Vertex über `JOINTS_0`/`WEIGHTS_0`; mehr braucht
  `JOINTS_1`/`WEIGHTS_1` (Erweiterungs-/Mehrfachsatz-Fall).

**Konsequenz für ThreeD:** Ob ein Modell „animierbar" ist, hängt nicht nur an
`animations.length`, sondern an drei Dingen, die einzeln fehlen können:
Animationen ohne Skin (Kamera, Objektbahn), Skin ohne Animationen (Pose
gespeichert, aber starr) und Morph-Targets ohne jede Animation (Blendshapes
zum Selbstregeln).

---

## 2. Befunde in ThreeD (Ist-Zustand)

### F1 — Strategie A verliert **alle** Animationen (three.js)

`app/src/main/assets/js/three_export.js`, `GLTFExporter.parse()`:

```js
exporter.parse(scene, onDone, onError, {
  binary: true,
  onlyVisible: false,
  trs: false,
  maxTextureSize: 4096
});
```

Die Option `animations` **fehlt**. Three.js' GLTFExporter schreibt
`animations` nur, wenn sie als Option übergeben werden — sie werden nicht aus
der Szene automatisch gesammelt. Ergebnis: Ein geriggtes Modell geht als
**statische Pose** durch den Export. Der Nutzer lädt es in Blender und wundert
sich, dass nichts läuft.

Das mitgelieferte Vendor-Bundle macht es richtig und zeigt, dass es geht
(`__THREED_GLTF__.repack`):

```js
exporter.parse(data.scene, ok, err, {
  animations: data.animations.length > 0 ? data.animations : undefined
});
```

Der Szene-Exportpfad nutzt dieses Wissen nicht.

**Schwere:** hoch. Es ist der Pfad, der als „höchste Fidelity" beworben wird.

### F2 — Babylon-Pfad: Animationen kommen mit, sind aber nicht abgesichert

`babylon_export.js` nutzt `BABYLON.GLTF2Export.GLBAsync(scene, …)`. Der
babylonische Exporter nimmt `scene.animationGroups` mit — dieser Pfad ist
also grundsätzlich in Ordnung.

Aber:

- Es gibt **keine Prüfung**, ob das erzeugte GLB tatsächlich `animations` /
  `skins` enthält, obwohl die Szene welche hatte. Ein Export, der still
  Animationen verliert (etwa weil `shouldExportNode` den Trägerknoten
  ausschließt), fällt niemandem auf.
- `shouldExportNode` filtert nach Namen (`skybox|background`). Ein Gelenk oder
  Mesh, das zufällig so heißt, bricht die Kette — und `removeNoopRootNodes`
  kann Wurzelknoten entfernen, an denen Animationen hängen.

**Schwere:** mittel. Kein Beweis für einen Fehler, aber keine Absicherung.

### F3 — Die App behauptet Animationen, ohne es zu prüfen

`ModelRepository.insertRecord()` übernimmt `stats.animationCount` aus dem
Parser. Der Parser liest `animations.length` — das ist korrekt für „die Datei
enthält Animationsdaten". Es sagt aber nichts darüber, ob diese Animationen
**brauchbar** sind:

- Animation mit `path: "rotation"` auf einen Knoten, der `matrix` hat →
  ungültig nach Spezifikation.
- Animation mit leerem `channels`-Array.
- Skin, dessen `joints` auf Knoten zeigt, die es nicht gibt.

Heute wird all das als „N Animationen" angezeigt. Der Nutzer bekommt eine
Zusage, die die App nicht geprüft hat.

**Schwere:** mittel. Es ist eine falsche Aussage über die Daten.

### F4 — Animation + Skin + Morph werden nicht unterschieden

Die Detailansicht zeigt drei Zeilen:

```
Animationen        3
Skins              ja
Morph Targets      ja
```

Das beantwortet nicht die Frage, die der Nutzer wirklich hat: *Läuft das
Modell?* Die drei Angaben stehen unverbunden nebeneinander, obwohl erst ihre
Kombination die Antwort gibt:

| Animationen | Skin | Morph | Bedeutung |
|---|---|---|---|
| 0 | ja | – | eingefrorene Pose, rigging vorhanden |
| 0 | nein | ja | Blendshapes ohne Animation (manuell regelbar) |
| >0 | ja | – | **lauffähiges Rigging** |
| >0 | nein | ja | Morph-Animation |
| >0 | nein | nein | Objekt-/Kamera-Animation |

**Schwere:** mittel. Keine Fehlfunktion, aber die Anzeige beantwortet die
Frage nicht, für die sie da ist.

### F5 — Keine Wiedergabesteuerung, kein Hinweis bei Mehrfachanimationen

`ModelDetailScreen`:

```kotlin
ModelNode(modelInstance = loadState.instance, autoAnimate = true, animationLoop = true)
```

Es gibt genau einen Modus: alle Animationen automatisch, in Schleife. Bei
einem Modell mit 12 Animationen (Idle, Walk, Run, …) läuft alles gleichzeitig
oder die erste — je nach Filament-Verhalten. Der Nutzer kann nicht wählen.
Und: Bei einem rigging-Modell ohne Animationen sieht der Nutzer eine starre
Pose ohne Erklärung — er denkt, der Export sei kaputt.

**Schwere:** mittel (Bedienbarkeit), niedrig (Korrektheit).

### F6 — Objektanimation ohne Skin ist ein Sonderfall, der nicht erkannt wird

Eine Animation, die nur `translation` eines Knotens animiert (Tür, Rad,
Kameraflug), braucht keinen Skin. Solche Modelle sind häufig und werden vom
Export genauso behandelt wie geriggte. Für die Anzeige ist der Unterschied
relevant: „0 Skins" heißt nicht „nichts animiert".

---

## 3. Was daraus folgt (Soll-Zustand)

### S1 — three.js-Export: Animationen mitgeben

`animations` an `GLTFExporter.parse()` übergeben, gesammelt aus der Szene
über `THREE.AnimationClip`-Bestände:

- `scene.animations` (falls vorhanden)
- `THREE.AnimationClip`-Sammlungen an Objekten (`obj.animations`)
- global registrierte Clips, falls die Seite sie hält (`window.animations`,
  `mixer._actions` → `clip`)

Vor dem Export prüfen: Sind Clips da, aber der Export enthält keine, ist das
ein Fehler, der gemeldet werden muss statt still zu passieren.

### S2 — Export prüfen statt hoffen

Nach jedem Szene-Export das erzeugte GLB **auf der Kotlin-Seite** nachzählen:
`animations`, `skins`, `morphTargets`. Hatte die Quelle welche (bekannt aus
dem JS) und das Ergebnis nicht, ist das eine Meldung wert („Animationen
konnten nicht übernommen werden") — nicht ein stiller Verlust.

### S3 — Animationen bewerten, nicht nur zählen

Ein reiner Zähler reicht nicht. Sinnvoll ist eine kleine, testbare Bewertung
der Animationsdaten:

- Anzahl Animationen, Anzahl Kanäle, abgedeckte Pfade
  (translation/rotation/scale/weights)
- Dauer (aus dem `input`-Accessor: min/max)
- Auffälligkeiten: leere `channels`, Kanal ohne gültiges Ziel, Knoten mit
  `matrix` als Ziel, Skin mit ungültigen Gelenkindizes, `inverseBindMatrices`
  fehlend (erlaubt, aber erwähnenswert)

Daraus ein **Status**: spielbar / nur Pose / nur Blendshapes / Objektanimation
/ unbrauchbar. Das ist die Aussage, die in die Detailansicht gehört.

### S4 — Detailansicht: eine Aussage statt drei Zeilen

Statt „Animationen 3 / Skins ja / Morph Targets ja" eine Zeile, die die
Frage beantwortet („Läuft: 3 Animationen, Rigging"), plus die Einzelwerte
darunter für alle, die es genau wissen wollen. Bei „Rigging ohne Animation"
gehört ein Satz dazu, warum nichts läuft.

### S5 — Wiedergabe steuerbar machen

Mindestens: Animationen an/aus, und bei mehreren Animationen eine Auswahl.
Bei Rigging ohne Animation ein Hinweis statt einer stummen starren Pose.

### S6 — Animationsdaten in der Datenbank

Heute werden nur `animationCount`, `hasSkins`, `hasMorphTargets` gespeichert.
Für S3/S4 braucht es mehr: Dauer, Kanäle, Pfade, Status. Das gehört in die
Entität (mit Migration) — sonst muss bei jeder Anzeige neu geparst werden,
und bei 96-MB-Modellen ist das keine Option.

---

## 4. Reihenfolge der Umsetzung

1. **Parser: Animationsdaten auswerten** (`AnimationInfo`) — reine Kotlin-Logik,
   ohne Android testbar, Grundlage für alles Weitere.
2. **Status ableiten** (`AnimationStatus`) — ebenso rein und getestet.
3. **Datenbank + Migration** — Dauer/Kanäle/Pfade/Status speichern.
4. **Detailansicht** — eine Aussage statt drei Zeilen.
5. **three.js-Export** — `animations` übergeben (F1, der schwerste Fehler).
6. **Export-Prüfung** — nachzählen und melden (F2).
7. **Wiedergabe** — an/aus, Auswahl, Hinweis bei starrer Pose (F5).

Die Schritte 1–4 sind ohne Gerät prüfbar (Unit-Tests + CI) und beheben die
falschen Aussagen. Schritt 5 behebt den eigentlichen Datenverlust.

---

## 5. Nachtrag: Was das Umpacken mit Animationen und Rigging macht

Die Runde „Dateien, die allein nicht funktionieren" (Kapitel 25 in
`ThreeD-Recherche.md`) hat eine Stelle berührt, an der Animationen und Rigging
**leicht verloren gehen könnten**: Eine `.gltf` mit externem Buffer wird zu
einem GLB umgepackt. Dafür werden Buffer verschoben, BufferViews neu
geschrieben und Bilder als BufferViews angehängt.

Warum dabei nichts verloren geht — und warum das geprüft wird:

- Ein Accessor zeigt auf einen **BufferView-Index**, ein BufferView auf
  `{buffer, byteOffset}`. Verschoben wird nur `byteOffset`; der Index bleibt.
- Ein Animations-Sampler zeigt auf **Accessor-Indizes** (`input`, `output`).
  Damit bleibt die Kette Accessor → BufferView → Buffer intakt.
- Ein Skin zeigt auf Knoten und auf einen Accessor für
  `inverseBindMatrices`. Auch das sind Indizes.
- `JOINTS_0`/`WEIGHTS_0` sind Vertex-Attribute in einem BufferView — sie
  werden als Bytes mitkopiert, nicht umgeschrieben.

Der Test dafür ist ein Rundlauf, kein Sichtvergleich:
`GltfRepackerTest.animations and skins survive repacking` packt eine glTF mit
Skin und Rotationskanal um, liest das Ergebnis mit `GlbParser`/`AnimationInfo`
zurück und verlangt `hasUsableAnimation == true` sowie `skinCount == 1`. Dazu
prüfen zwei weitere Tests, dass Geometrie- und Indexbytes **byteweise** gleich
bleiben — denn ein GLB, das nur wie ein Modell aussieht, wäre schlimmer als
keines.

Für die Oberfläche heißt das: Eine umgepackte glTF meldet
„Als GLB gespeichert ✓ — n Begleitdatei(en) eingebettet" und wird danach wie
jedes andere GLB behandelt — inklusive Animationsauswertung, Wiedergabeschalter
und Export-Treueprüfung.

---

## 6. Nachtrag: Der Babylon-Pfad prüfte nicht

Befund aus der Durchsicht der Export-Pfade (Kapitel 26 in
`ThreeD-Recherche.md`): Die Treueprüfung aus Runde 14 war nur an den
three.js-Pfad angeschlossen. Auf einer Babylon-Seite mit Animationen lief sie
nie — und weil sie im Erfolgsfall schweigt, sah das aus wie „alles in
Ordnung". Ein Verlust blieb genau dort unbemerkt, wo er gemeldet werden
sollte.

Behoben:

- `babylon_export.js` meldet vor `GLBAsync`, ob die Szene Animationsgruppen
  und Skins hat.
- Gezählt werden nur Gruppen mit `targetedAnimations`. Eine `AnimationGroup`
  ohne Ziel bewegt nichts — sie mitzuzählen erzeugt eine Erwartung, die kein
  Export erfüllen kann, und damit eine falsche Verlustmeldung.
- Beide Engines geben die `jobId` auch im Ein-Aufruf-Pfad zurück, sonst
  findet die Prüfung ihre Erwartung nicht.
- Ein Vertragstest in der CI liest beide Skripte und verlangt beides. Die
  Prüfung ist damit nicht mehr davon abhängig, dass jemand beim nächsten
  Export-Skript daran denkt.
