/*
 * ThreeD — three_export.js
 * Szene-Re-Export für Three.js-Seiten (Strategie A, höchste Fidelity).
 *
 * Wird injiziert, wenn die Seite Three.js lädt. Auf Knopfdruck
 * ("Extrahieren" in der App) wird die Live-Szene mit dem offiziellen
 * GLTFExporter (Three.js Addon, MIT) als GLB serialisiert und an
 * ThreeDBridge.onSceneExported() übergeben.
 *
 * Szenen-Fundreihenfolge:
 *  1. window.__THREE_DEVTOOLS__ (Three.js DevTools-Hook)
 *  2. window.scene / window.viewer / window.app (häufige Globals)
 *  3. Renderer über Canvas-Hook (WebGL-Kontext → Renderer-Instanz)
 *
 * Benötigt: GLTFExporter — wird von ThreeD mitgeliefert (assets/js/vendor/)
 * oder von der Seite selbst bereitgestellt. Siehe README im Repo.
 */
(function () {
  'use strict';

  if (window.__THREED_THREE_EXPORT_INSTALLED__) return;
  window.__THREED_THREE_EXPORT_INSTALLED__ = true;

  // ------------------------------------------------------------------
  // Szene finden
  //
  // Der Befund: Hier stand als erste Quelle
  //   devtools.scenes[devtools.scenes.length - 1]
  // Dieses Array gibt es in Three.js nicht. Der DevTools-Hook ist ein
  // *Ereignisziel*: Three.js ruft beim Anlegen jeder Szene
  //   __THREE_DEVTOOLS__.dispatchEvent(new CustomEvent("observe", {detail: scene}))
  // auf (nachweisbar im mitgelieferten Bundle). Wer `scenes` liest, findet
  // dort nie etwas — die Suche fiel also immer auf die Global-Liste zurück,
  // und die trifft bei React/Viewer-Bibliotheken praktisch nie zu.
  //
  // Deshalb jetzt: Ereignis abonnieren (das ist der verlässliche Weg), die
  // gemeldeten Szenen mitschreiben, und die Suche nach Globals deutlich
  // breiter fassen. Zusätzlich werden Szenen aus geschachtelten
  // Anwendungs-Objekten gesucht (`viewer.scene`, `app.world.scene`, …),
  // weil viele Viewer genau so aufgebaut sind.
  // ------------------------------------------------------------------

  /** Von Three.js gemeldete Szenen, neueste zuletzt. */
  var observedScenes = [];
  var MAX_OBSERVED = 8;

  /**
   * Abonniert den DevTools-Hook.
   *
   * Wird mehrfach versucht: Die Seite kann `__THREE_DEVTOOLS__` erst
   * anlegen, nachdem unser Skript lief (Reihenfolge hängt davon ab, wann
   * Three.js geladen wird). Ein einzelner Versuch beim Start wäre zu früh.
   */
  function hookDevTools() {
    try {
      var devtools = window.__THREE_DEVTOOLS__;
      if (!devtools || typeof devtools.addEventListener !== 'function') return false;
      if (devtools.__threedHooked) return true;
      devtools.__threedHooked = true;
      devtools.addEventListener('observe', function (event) {
        try {
          var detail = event && event.detail;
          if (!detail) return;
          // `observe` meldet Szenen, aber auch andere Objekte. Nur Szenen
          // behalten — sonst würde ein einzelnes Mesh als "Szene" gelten.
          if (detail.isScene) {
            if (observedScenes.indexOf(detail) < 0) {
              observedScenes.push(detail);
              if (observedScenes.length > MAX_OBSERVED) observedScenes.shift();
            }
          }
        } catch (e) { /* ignore */ }
      });
      return true;
    } catch (e) { /* ignore */ }
    return false;
  }

  /** Läuft eine Objektkette ab und liefert die erste Szene. */
  function sceneIn(obj, depth) {
    if (!obj || depth > 3) return null;
    try {
      if (obj.isScene) return obj;
      // Häufige Halter: .scene, .world, .viewer, .app, .three, .stage
      var keys = ['scene', 'world', 'viewer', 'app', 'three', 'stage', 'root'];
      for (var i = 0; i < keys.length; i++) {
        var child = obj[keys[i]];
        if (child && child !== obj) {
          var found = sceneIn(child, depth + 1);
          if (found) return found;
        }
      }
    } catch (e) { /* ignore */ }
    return null;
  }

  function findScene() {
    // 1. Vom DevTools-Hook gemeldete Szenen (verlässlichste Quelle)
    if (observedScenes.length > 0) return observedScenes[observedScenes.length - 1];

    // 2. Renderer aus dem Konstruktor-Hook — er hält seine Szene
    try {
      var hooked = window.__THREED_THREE_RENDERER__;
      if (hooked && hooked.scene && hooked.scene.isScene) return hooked.scene;
    } catch (e) { /* ignore */ }

    // 3. Globals, breit gefasst und auch verschachtelt
    var candidates = [
      'scene', 'viewer', 'app', 'world', 'mainScene', 'stage', 'three',
      'viewerApp', 'experience', 'canvas', 'root', 'gallery', 'model'
    ];
    for (var i = 0; i < candidates.length; i++) {
      try {
        var found = sceneIn(window[candidates[i]], 0);
        if (found) return found;
      } catch (e) { /* ignore */ }
    }

    // 4. model-viewer: das Custom Element hält die Szene an sich selbst.
    //    Verbreiteter als jede andere Viewer-Bibliothek im Web.
    try {
      if (typeof document !== 'undefined' && document.querySelectorAll) {
        var mv = document.querySelectorAll('model-viewer');
        for (var m = 0; m < mv.length; m++) {
          var el = mv[m];
          var candidates2 = ['scene', 'model', '_scene', 'threeScene'];
          for (var c2 = 0; c2 < candidates2.length; c2++) {
            var sub = sceneIn(el[candidates2[c2]], 0);
            if (sub) return sub;
          }
          // Manche Versionen legen die Szene auf dem internen Renderer ab
          var loader = sceneIn(el, 1);
          if (loader) return loader;
        }
      }
    } catch (e) { /* ignore */ }

    return null;
  }

  // ------------------------------------------------------------------
  // Renderer abfangen (Canvas-Hook), falls THREE global verfügbar ist
  // ------------------------------------------------------------------
  function hookRenderer() {
    try {
      var THREE = window.THREE;
      if (!THREE || !THREE.WebGLRenderer) return;
      var OriginalRenderer = THREE.WebGLRenderer;
      // Konstruktor-Weiterleitung: new.target sorgt dafür, dass der
      // Original-Konstruktor mit demselben this läuft. `arguments[0]` als
      // einziges Argument zu übergeben hätte alle weiteren Optionen
      // (antialias, alpha, …) verloren.
      THREE.WebGLRenderer = function () {
        var renderer = Reflect.construct(OriginalRenderer, arguments, new.target || OriginalRenderer);
        try { window.__THREED_THREE_RENDERER__ = renderer; } catch (e) { /* ignore */ }
        return renderer;
      };
      THREE.WebGLRenderer.prototype = OriginalRenderer.prototype;
      // Statische Eigenschaften (z. B. .isWebGLRenderer) übernehmen
      try {
        Object.setPrototypeOf(THREE.WebGLRenderer, OriginalRenderer);
      } catch (e) { /* ignore */ }
    } catch (e) { /* ignore */ }
  }

  // ------------------------------------------------------------------
  // Animationen einsammeln
  //
  // Der Grund, warum das nötig ist: THREE.GLTFExporter schreibt
  // `animations` NUR, wenn sie als Option übergeben werden. Sie werden
  // nicht aus der Szene gesammelt. Ohne diesen Schritt ging jedes
  // geriggte Modell als eingefrorene Pose durch den Export — und die
  // Oberfläche behauptete vorher "n Animationen".
  //
  // Gesucht wird an den Stellen, an denen echte Seiten Clips halten:
  //   1. clip.animations an Objekten (nach GLTFLoader.parse üblich)
  //   2. AnimationMixer: aus dessen Aktionen lassen sich Clips auslesen
  //   3. globale Sammlungen, die manche Viewer anlegen
  // ------------------------------------------------------------------
  function collectAnimations(scene) {
    var clips = [];
    var seen = [];

    function add(clip) {
      if (!clip || !clip.tracks || clip.tracks.length === 0) return;
      // Doppelte über die Signatur erkennen (Name + Track-Anzahl).
      var key = (clip.name || '') + '|' + clip.tracks.length;
      if (seen.indexOf(key) >= 0) return;
      seen.push(key);
      clips.push(clip);
    }

    // 1. Clips an Objekten
    try {
      if (scene && typeof scene.traverse === 'function') {
        scene.traverse(function (obj) {
          if (!obj) return;
          if (obj.animations && obj.animations.length) {
            for (var i = 0; i < obj.animations.length; i++) add(obj.animations[i]);
          }
          // Manche Setups hängen Clips direkt an `geometry` oder `userData`
          if (obj.userData && obj.userData.animations && obj.userData.animations.length) {
            for (var j = 0; j < obj.userData.animations.length; j++) {
              add(obj.userData.animations[j]);
            }
          }
        });
      }
    } catch (e) { /* ignore */ }

    // 2. AnimationMixer — über die Aktionen an die Clips kommen
    var mixers = [];
    try {
      if (window.__THREED_MIXERS__ && window.__THREED_MIXERS__.length) {
        mixers = window.__THREED_MIXERS__;
      }
      // Mixer an Objekten, falls die Seite sie dort ablegt
      if (scene && typeof scene.traverse === 'function') {
        scene.traverse(function (obj) {
          if (obj && obj._mixer) mixers.push(obj._mixer);
        });
      }
    } catch (e) { /* ignore */ }

    for (var m = 0; m < mixers.length; m++) {
      try {
        var mixer = mixers[m];
        var actions = (mixer && mixer._actions) ? mixer._actions : [];
        for (var a = 0; a < actions.length; a++) {
          var action = actions[a];
          if (action && action._clip) add(action._clip);
          else if (action && action.getClip) add(action.getClip());
        }
      } catch (e) { /* ignore */ }
    }

    // 3. Globale Sammlungen
    var globals = ['animations', 'clips', 'animationClips'];
    for (var g = 0; g < globals.length; g++) {
      try {
        var arr = window[globals[g]];
        if (arr && arr.length) {
          for (var k = 0; k < arr.length; k++) add(arr[k]);
        }
      } catch (e) { /* ignore */ }
    }

    // 4. Szene selbst (GLTFLoader legt sie auf scene.animations)
    try {
      if (scene && scene.animations && scene.animations.length) {
        for (var s2 = 0; s2 < scene.animations.length; s2++) add(scene.animations[s2]);
      }
    } catch (e) { /* ignore */ }

    return clips;
  }

  // ------------------------------------------------------------------
  // Export auslösen (wird von Android per evaluateJavascript aufgerufen)
  // ------------------------------------------------------------------
  window.__THREED_exportThreeScene = function () {
    var bridge = (typeof ThreeDBridge !== 'undefined') ? ThreeDBridge : null;
    if (!bridge) return 'no-bridge';

    var scene = findScene();
    if (!scene) return 'no-scene';

    // GLTFExporter muss verfügbar sein (Seite oder ThreeD-Vendor)
    var ExporterClass = null;
    try {
      if (window.THREE && THREE.GLTFExporter) ExporterClass = THREE.GLTFExporter;
      if (!ExporterClass && window.GLTFExporter) ExporterClass = window.GLTFExporter;
    } catch (e) { /* ignore */ }

    if (!ExporterClass) return 'no-exporter';

    // Erwartung an Android melden: Hat die Szene Animationen und Skins?
    // Nur die Seite kann das wissen. Ohne diese Angabe kann die App einen
    // stillen Verlust beim Export nicht bemerken.
    var collectedClips = collectAnimations(scene);
    var sceneHasSkins = false;
    // Material, Texturen und Morph-Targets: Ohne diese Angaben kann die
    // Treuepruefung nur Animationen und Rigging vergleichen. Ein Export,
    // der die Materialien verliert (eigene Shader kennt der Exporter
    // nicht), galt dann als "alles erhalten" — das Modell kam grau an.
    var sceneHasMaterials = false;
    var textureNames = {};
    var textureCount = 0;
    var sceneHasMorphs = false;
    // Diese drei fehlten in der Bestandsaufnahme, obwohl der Exporter sie
    // schreibt: Lichter (KHR_lights_punctual), Kameras (`cameras`) und
    // Metadaten aus `userData` (→ `extras`). Die Treuepruefung konnte sie
    // deshalb nicht bemerken.
    var sceneHasLights = false;
    var sceneHasCameras = false;
    var sceneHasMetadata = false;
    try {
      if (scene && typeof scene.traverse === 'function') {
        scene.traverse(function (o) {
          if (!o) return;
          if (o.isSkinnedMesh) sceneHasSkins = true;
          if (o.isLight) {
            // Nur die drei Typen, die der Exporter kennt. Ein RectAreaLight
            // kann nicht geschrieben werden — der Verlust wird gemeldet,
            // statt still zu geschehen.
            if (o.isDirectionalLight || o.isPointLight || o.isSpotLight) {
              sceneHasLights = true;
            }
          }
          if (o.isCamera) sceneHasCameras = true;
          if (o.userData && typeof o.userData === 'object' &&
              Object.keys(o.userData).length > 0) {
            sceneHasMetadata = true;
          }
          if (o.material) {
            var mats = Array.isArray(o.material) ? o.material : [o.material];
            for (var mi = 0; mi < mats.length; mi++) {
              var mat = mats[mi];
              if (!mat) continue;
              sceneHasMaterials = true;
              // Texturen werden ueber ihre uuid gezaehlt: dasselbe Bild an
              // zehn Materialien ist **eine** Textur im GLB und nicht zehn.
              for (var key in mat) {
                if (!mat.hasOwnProperty(key)) continue;
                var value = mat[key];
                if (value && value.isTexture && value.uuid && !textureNames[value.uuid]) {
                  textureNames[value.uuid] = true;
                  textureCount++;
                }
              }
            }
          }
          if (o.geometry) {
            var morph = o.geometry.morphAttributes;
            if (morph) {
              for (var mk in morph) {
                if (morph.hasOwnProperty(mk) && morph[mk] && morph[mk].length > 0) {
                  sceneHasMorphs = true;
                }
              }
            }
          }
        });
      }
    } catch (e) { /* ignore */ }

    try {
      if (typeof bridge.setExportExpectation === 'function') {
        // jobId muss dieselbe sein wie beim Export — deshalb hier erzeugen
        // und unten wiederverwenden.
        window.__THREED_PENDING_JOB__ = 'job' + Date.now() + '_' +
          Math.floor(Math.random() * 1e6);
        bridge.setExportExpectation(
          window.__THREED_PENDING_JOB__,
          collectedClips.length > 0,
          sceneHasSkins
        );
        // Zusatzangaben getrennt: Eine Bruecke ohne diese Methode (aeltere
        // App-Fassung, fremde Umgebung) darf den Export nicht verhindern.
        if (typeof bridge.setExportContent === 'function') {
          bridge.setExportContent(
            window.__THREED_PENDING_JOB__,
            sceneHasMaterials,
            textureCount > 0,
            sceneHasMorphs
          );
        }
        // Zweite Erweiterung, getrennt aus demselben Grund wie oben: Eine
        // aeltere Bruecke kennt diese Methode nicht und darf den Export
        // nicht verhindern.
        if (typeof bridge.setExportSceneContent === 'function') {
          bridge.setExportSceneContent(
            window.__THREED_PENDING_JOB__,
            sceneHasLights,
            sceneHasCameras,
            sceneHasMetadata
          );
        }
      }
    } catch (e) { /* ignore */ }

    // Quellenangabe aus der Seite ziehen: `asset.copyright` gehoert zu den
    // Informationen, die eine GLB aufnehmen kann. Woher? GLTFLoader legt
    // sie in `scene.userData.copyright` bzw. `gltf.asset.copyright` ab;
    // model-viewer bietet sie als Attribut an.
    var sceneCopyright = null;
    try {
      if (scene && scene.userData && typeof scene.userData.copyright === 'string') {
        sceneCopyright = scene.userData.copyright;
      }
      if (!sceneCopyright && scene && scene.parser && scene.parser.json &&
          scene.parser.json.asset && typeof scene.parser.json.asset.copyright === 'string') {
        sceneCopyright = scene.parser.json.asset.copyright;
      }
      if (!sceneCopyright && typeof document !== 'undefined' && document.querySelector) {
        var mv = document.querySelector('model-viewer');
        if (mv && typeof mv.getAttribute === 'function') {
          sceneCopyright = mv.getAttribute('copyright') || null;
        }
      }
    } catch (e) { /* ignore */ }

    try {
      var exporter = new ExporterClass();
      exporter.parse(
        scene,
        function (result) {
          // result ist ArrayBuffer (binary: true).
          // Übertragung an Android in Chunks (64 KB) — vermeidet es,
          // eine riesige Base64-Zeichenkette gleichzeitig im Speicher zu
          // halten (WebView-Speicherlimit, OOM bei großen Szenen).
          var bytes = new Uint8Array(result);
          var CHUNK = 64 * 1024; // 64 KB Rohdaten pro Chunk
          var total = Math.ceil(bytes.length / CHUNK);
          var jobId = window.__THREED_PENDING_JOB__ ||
            ('job' + Date.now() + '_' + Math.floor(Math.random() * 1e6));
          window.__THREED_PENDING_JOB__ = null;

          if (typeof bridge.beginSceneExport !== 'function') {
            // Ältere Brücke ohne Chunk-API: einzelne Übertragung
            var binary = '';
            for (var i = 0; i < bytes.length; i += 0x8000) {
              binary += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
            }
            // Die jobId mitgeben, sonst findet die Treuepruefung die
            // angemeldete Erwartung nicht (siehe ExportExpectations).
            if (typeof bridge.onSceneExportedWithJob === 'function') {
              bridge.onSceneExportedWithJob(btoa(binary), 'threejs', jobId);
            } else {
              bridge.onSceneExported(btoa(binary), 'threejs');
            }
            return;
          }

          if (typeof bridge.beginSceneExport === 'function') {
            bridge.beginSceneExport(jobId, 'threejs', bytes.length);
          }

          // Chunks zeitversetzt senden: Jeder Aufruf über die JS-Brücke ist
          // synchron. Eine Schleife über hunderte Chunks blockiert den
          // Render-Thread, bis der Browser „Keine Rückmeldung" meldet und
          // Android die App als hängend einstuft (ANR). Deshalb läuft die
          // Übertragung über eine Makrotask-Kette.
          var c = 0;
          function pushNextChunk() {
            if (c >= total) {
              bridge.finishSceneExport(jobId);
              return;
            }
            try {
              var slice = bytes.subarray(c * CHUNK, Math.min((c + 1) * CHUNK, bytes.length));
              var bin = '';
              for (var j = 0; j < slice.length; j += 0x8000) {
                bin += String.fromCharCode.apply(null, slice.subarray(j, j + 0x8000));
              }
              bridge.appendSceneExportChunk(jobId, btoa(bin));
            } catch (e) {
              try { bridge.onExportError('threejs: Übertragung abgebrochen: ' + e.message); } catch (ignored) {}
              return;
            }
            c++;
            setTimeout(pushNextChunk, 0);
          }
          pushNextChunk();
        },
        function (error) {
          try { bridge.onExportError('threejs: ' + (error && error.message ? error.message : error)); } catch (e) {}
        },
        {
          binary: true,        // GLB (Binär)
          // Alle Objekte exportieren, auch ausgeblendete. Ein Viewer blendet
          // häufig Teile aus (LOD-Stufen, künftige Bauteile) — sie gehören
          // zum Modell und sollen erhalten bleiben.
          onlyVisible: false,
          // Matrix statt TRS. Der Grund ist nicht die Genauigkeit — beides
          // ist exakt — sondern die Kompaktheit: eine Matrix je Knoten
          // statt drei Feldern. Wird `animations` uebergeben, erzwingt der
          // Exporter ohnehin `trs`, weil glTF ansonsten keine Animation
          // eines Knotens mit Matrix zulaesst (Spec, § Animations).
          trs: false,
          // KEINE Texturgrenze.
          //
          // Hier stand `maxTextureSize: 4096` mit dem Kommentar „Texturen
          // auf 4K begrenzen". Der Exporter zeichnet jede Textur in eine
          // Leinwand mit `Math.min(width, maxTextureSize)` — eine
          // 8192er-Textur wurde damit ohne Meldung halbiert, eine 16384er
          // geviertelt. Genau das ist der stille Datenverlust, den diese
          // App nicht machen darf. Ohne Angabe gilt `Infinity`: die
          // Textur behaelt ihre Groesse. Eine GLB darf das; die Datei wird
          // groesser, aber vollstaendig.
          maxTextureSize: Infinity,
          // Eigene glTF-Erweiterungen aus `userData.gltfExtensions`
          // uebernehmen. Ohne das landete die Angabe als `extras` und
          // verlor ihre Wirkung — manche Viewer schreiben dort aber genau
          // die Erweiterungen, die das Modell erst richtig darstellen.
          includeCustomExtensions: true,
          // Quellenangabe, falls die Seite eine hat. Sie gehoert in
          // `asset.copyright` (glTF-2.0-Feld) und ist bei CC-Modellen
          // Lizenzpflicht.
          copyright: sceneCopyright,
          // Ohne diese Zeile gingen ALLE Animationen verloren: der
          // GLTFExporter sammelt sie nicht selbst. Vorher war das der
          // Unterschied zwischen "rigging erkannt" und "rigging erhalten".
          animations: (collectedClips.length > 0 ? collectedClips : undefined)
        }
      );
      return 'exporting';
    } catch (e) {
      return 'error: ' + e.message;
    }
  };

  // ------------------------------------------------------------------
  // Init: Renderer-Hook installieren, sobald THREE verfügbar ist
  // ------------------------------------------------------------------
  // Der Renderer-Hook und der DevTools-Hook werden getrennt versucht:
  // `window.THREE` kann früh da sein, `__THREE_DEVTOOLS__` erst später
  // (oder umgekehrt). Beides an eine Bedingung zu hängen hieß, den
  // jeweils anderen Hook zu verpassen.
  var attempts = 0;
  var rendererHooked = false;
  var timer = setInterval(function () {
    attempts++;
    if (!rendererHooked && window.THREE) {
      hookRenderer();
      rendererHooked = true;
    }
    hookDevTools();
    // Aufhören, wenn beides erledigt ist — oder nach ~15 s. Vorher wurde
    // nach 5 s abgebrochen; Seiten, die Three.js nachladen, waren dann
    // dauerhaft ohne Hook.
    if ((rendererHooked && window.__THREE_DEVTOOLS__) || attempts > 150) {
      clearInterval(timer);
    }
  }, 100);
  hookDevTools();
})();
