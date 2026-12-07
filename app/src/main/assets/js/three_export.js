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
          var jobId = 'job' + Date.now() + '_' + Math.floor(Math.random() * 1e6);

          if (typeof bridge.beginSceneExport !== 'function') {
            // Ältere Brücke ohne Chunk-API: einzelne Übertragung
            var binary = '';
            for (var i = 0; i < bytes.length; i += 0x8000) {
              binary += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
            }
            bridge.onSceneExported(btoa(binary), 'threejs');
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
          maxTextureSize: 4096 // Texturen auf 4K begrenzen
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
