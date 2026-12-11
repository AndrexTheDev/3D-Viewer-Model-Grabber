/*
 * ThreeD — decode_glb.js
 *
 * Entpackt komprimierte GLBs im WebView mit einem vollständig
 * mitgelieferten Three.js-Bundle (Three.js MIT, Draco Apache 2.0,
 * Basis Universal Apache 2.0, meshoptimizer MIT).
 *
 * Ablauf (von Android ausgelöst):
 *   1. ThreeDBridge.getDecoderPath("draco"|"basis") liefert zwei URLs.
 *   2. Die Dateien dahinter holt der WebViewClient aus den App-Assets
 *      (shouldInterceptRequest, https://threed.local/decoders/...).
 *      Die Herkunftsprüfung sitzt dort — siehe Kapitel 139.
 *   3. Das GLB wird mit GLTFLoader (inkl. DRACOLoader/KTX2Loader/
 *      MeshoptDecoder) geladen; dabei werden Draco-/meshopt-Geometrie
 *      und KTX2-Texturen in normale Buffer und Texturen aufgelöst.
 *   4. GLTFExporter schreibt daraus ein unkomprimiertes GLB (binary).
 *   5. Das Ergebnis geht gechunkt an ThreeDBridge (64 KB).
 *
 * Der frühere Weg stand hier bis Kapitel 139: getDecoderAsset lieferte die
 * Dateien als Base64, und daraus wurden Blob-URLs gebaut. Diesen Aufruf gibt
 * es im Skript nicht mehr; der Kommentar beschrieb einen Weg, den niemand
 * ging — und die Prüfung, die ihn schützte, bewachte damit die falsche Tür.
 *
 * Wird dieses Skript in eine fremde Seite injiziert, läuft es in deren
 * Kontext — deshalb bewusst defensiv programmiert (keine Globals außer
 * __THREED_DECODE_*).
 */
(function () {
  'use strict';

  if (window.__THREED_DECODE_INSTALLED__) return;
  window.__THREED_DECODE_INSTALLED__ = true;

  var CHUNK = 64 * 1024;

  function bridge() {
    return (typeof ThreeDBridge !== 'undefined') ? ThreeDBridge : null;
  }

  function bundleAvailable() {
    return !!(window.__THREED_GLTF__ && typeof window.__THREED_GLTF__.repack === 'function');
  }

  /**
   * Setzt die Decoder-Pfade. Die Dateien liefert der WebViewClient unter
   * https://threed.local/decoders/... aus den App-Assets aus — kein Netz.
   */
  var decodersReady = false;
  function ensureDecoders() {
    if (decodersReady || !bundleAvailable()) return decodersReady;
    var b = bridge();
    if (!b || typeof b.getDecoderPath !== 'function') return false;

    try {
      window.__THREED_GLTF__.installDecoders({
        draco: b.getDecoderPath('draco'),
        basis: b.getDecoderPath('basis')
      });
      decodersReady = true;
      return true;
    } catch (e) {
      try { console.warn('ThreeD: Decoder-Setup fehlgeschlagen', e); } catch (ignored) {}
    }
    return false;
  }

  /**
   * Erzeugt einen abgespeckten WebGL-Renderer, der nur zur Format-
   * erkennung dient. KTX2Loader.detectSupport() braucht ihn, um zu
   * entscheiden, in welches GPU-Format (ASTC/ETC2/BC) transkodiert wird.
   * Ohne diese Erkennung schlägt das Entpacken von KTX2-Texturen fehl.
   */
  var supportRenderer = null;
  function getSupportRenderer() {
    if (supportRenderer) return supportRenderer;
    try {
      var THREE = window.__THREED_GLTF__ && window.__THREED_GLTF__.THREE;
      if (!THREE) return null;
      var canvas = document.createElement('canvas');
      canvas.width = 1;
      canvas.height = 1;
      supportRenderer = new THREE.WebGLRenderer({
        canvas: canvas,
        context: canvas.getContext('webgl2') || canvas.getContext('webgl'),
        antialias: false,
        alpha: true
      });
      supportRenderer.setSize(1, 1, false);
      // Datenmüll aus der Seite nicht in die Ausgabe übernehmen
      supportRenderer.outputEncoding = undefined;
      return supportRenderer;
    } catch (e) {
      try { console.warn('ThreeD: Renderer für Formaterkennung nicht verfügbar', e); } catch (ignored) {}
      return null;
    }
  }

  /** Base64 → Uint8Array */
  function base64ToBytes(base64) {
    var bin = atob(base64);
    var bytes = new Uint8Array(bin.length);
    for (var i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
    return bytes;
  }

  /** Bytes → gechunkte Übergabe an Android */
  function sendChunked(bytes, engine, jobId) {
    var b = bridge();
    if (!b) return false;

    if (typeof b.beginSceneExport === 'function') {
      b.beginSceneExport(jobId, engine, bytes.length);
      // Chunks zeitversetzt senden — eine synchrone Schleife blockiert den
      // Render-Thread und lässt Browser/Android die Seite als hängend
      // einstufen (ANR). Ein entpacktes Modell kann mehrere hundert
      // Chunks umfassen.
      var offset = 0;
      function pushNext() {
        if (offset >= bytes.length) {
          b.finishSceneExport(jobId);
          return;
        }
        try {
          var slice = bytes.subarray(offset, Math.min(offset + CHUNK, bytes.length));
          var bin = '';
          for (var j = 0; j < slice.length; j += 0x8000) {
            bin += String.fromCharCode.apply(null, slice.subarray(j, j + 0x8000));
          }
          b.appendSceneExportChunk(jobId, btoa(bin));
        } catch (e) {
          try { b.onExportError('ThreeD: Übertragung abgebrochen: ' + e.message); } catch (ignored) {}
          try { b.onDecodeFinished(jobId, false, 'Übertragung abgebrochen'); } catch (ignored) {}
          return;
        }
        offset += CHUNK;
        setTimeout(pushNext, 0);
      }
      pushNext();
      return true;
    }

    // Fallback ohne Chunk-API
    var all = '';
    for (var k = 0; k < bytes.length; k += 0x8000) {
      all += String.fromCharCode.apply(null, bytes.subarray(k, k + 0x8000));
    }
    b.onSceneExported(btoa(all), engine);
    return true;
  }

  /**
   * Entpackt ein GLB (Base64) und liefert ein unkomprimiertes GLB zurück.
   * @param {string} base64Glb  Quelldaten
   * @param {string} jobId      Kennung für den Chunk-Transfer
   * @param {string} name       Anzeigename
   * @return {string} Status
   */
  window.__THREED_decodeGlb = function (base64Glb, jobId, name) {
    var b = bridge();
    if (!b) return 'no-bridge';
    if (!bundleAvailable()) return 'no-bundle';

    try {
      ensureDecoders();
    } catch (e) {
      return 'decoder-error: ' + e.message;
    }

    var bytes;
    try {
      bytes = base64ToBytes(base64Glb);
    } catch (e) {
      return 'bad-base64';
    }

    var info = window.__THREED_GLTF__.readExtensions(bytes.buffer);
    var maxTexture = (window.__THREED_MAX_TEXTURE__ || 4096);

    window.__THREED_GLTF__.repack(bytes.buffer, {
      maxTextureSize: maxTexture,
      onlyVisible: false,        // alle Objekte behalten, auch versteckte
      renderer: getSupportRenderer() // nötig für KTX2-Formaterkennung
    }).then(function (result) {
      try {
        var out = result instanceof ArrayBuffer ? new Uint8Array(result) : result;
        // Der Erfolg wird NICHT hier gemeldet: sendChunked ruft am Ende
        // finishSceneExport auf, und erst dort kennt Android das gespeicherte
        // Modell (Name, ID). Ein zusätzliches onDecodeFinished würde die
        // Coroutine in BrowserScreen mit dem falschen Wert (true) auflösen,
        // bevor das Speichern fertig ist.
        sendChunked(out, 'decoded:' + (name || 'model'), jobId);
      } catch (e) {
        try { b.onExportError('ThreeD: Übergabe fehlgeschlagen: ' + e.message); } catch (ignored) {}
        try { b.onDecodeFinished(jobId, false, 'Übergabe fehlgeschlagen'); } catch (ignored) {}
      }
    }).catch(function (err) {
      var msg = (err && err.message) ? err.message : String(err);
      try { b.onExportError('ThreeD: Entpacken fehlgeschlagen: ' + msg); } catch (ignored) {}
      try { b.onDecodeFinished(jobId, false, msg); } catch (ignored) {}
    });

    return 'decoding';
  };

  // Info über die Kompression eines GLB (ohne Entpacken)
  window.__THREED_readGlbInfo = function (base64Glb) {
    if (!bundleAvailable()) return null;
    try {
      var bytes = base64ToBytes(base64Glb);
      return JSON.stringify(window.__THREED_GLTF__.readExtensions(bytes.buffer));
    } catch (e) {
      return null;
    }
  };

  // Meldet Android, ob das Bundle einsatzbereit ist
  window.__THREED_decodeReady = function () {
    return bundleAvailable() ? 'ready' : 'no-bundle';
  };
})();
