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
  // ------------------------------------------------------------------
  function findScene() {
    // 1. Three.js DevTools-Hook
    try {
      var devtools = window.__THREE_DEVTOOLS__;
      if (devtools && devtools.scenes && devtools.scenes.length > 0) {
        return devtools.scenes[devtools.scenes.length - 1];
      }
    } catch (e) { /* ignore */ }

    // 2. Häufige Globals
    var candidates = ['scene', 'viewer', 'app', 'world', 'mainScene'];
    for (var i = 0; i < candidates.length; i++) {
      try {
        var obj = window[candidates[i]];
        if (obj && obj.isScene) return obj;
        if (obj && obj.scene && obj.scene.isScene) return obj.scene;
      } catch (e) { /* ignore */ }
    }

    // 3. Über den Renderer (wird in hookRenderer() gesetzt)
    if (window.__THREED_THREE_RENDERER__ && window.__THREED_THREE_RENDERER__.scene) {
      return window.__THREED_THREE_RENDERER__.scene;
    }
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
    try {
      if (scene && typeof scene.traverse === 'function') {
        scene.traverse(function (o) {
          if (o && o.isSkinnedMesh) sceneHasSkins = true;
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
          trs: false,          // Matrix-Transformationen (exakt wie angezeigt)
          maxTextureSize: 4096, // Texturen auf 4K begrenzen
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
  var attempts = 0;
  var timer = setInterval(function () {
    attempts++;
    if (window.THREE) {
      hookRenderer();
      clearInterval(timer);
    } else if (attempts > 50) {
      clearInterval(timer); // nach ~5 s aufgeben
    }
  }, 100);
})();
