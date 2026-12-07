/*
 * ThreeD — decode_glb.js
 *
 * Entpackt komprimierte GLBs im WebView mit einem vollständig
 * mitgelieferten Three.js-Bundle (Three.js MIT, Draco Apache 2.0,
 * Basis Universal Apache 2.0, meshoptimizer MIT).
 *
 * Ablauf (von Android ausgelöst):
 *   1. ThreeDBridge.getDecoderAsset("draco"|"basis") liefert die
 *      Decoder-Dateien als Base64 (die App liest sie aus ihren Assets).
 *   2. Daraus werden Blob-URLs gebaut — kein Netzwerkzugriff nötig.
 *   3. Das GLB wird mit GLTFLoader (inkl. DRACOLoader/KTX2Loader/
 *      MeshoptDecoder) geladen; dabei werden Draco-/meshopt-Geometrie
 *      und KTX2-Texturen in normale Buffer und Texturen aufgelöst.
 *   4. GLTFExporter schreibt daraus ein unkomprimiertes GLB (binary).
 *   5. Das Ergebnis geht gechunkt an ThreeDBridge (64 KB).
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

  /** Base64 → Blob-URL (für Decoder-Dateien) */
  function blobUrlFromBase64(base64, mime) {
    var bin = atob(base64);
    var bytes = new Uint8Array(bin.length);
    for (var i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
    return URL.createObjectURL(new Blob([bytes], { type: mime || 'application/octet-stream' }));
  }

  /**
   * Holt die Decoder-Dateien von der App und setzt sie im Bundle.
   * Wird nur einmal pro Seite ausgeführt.
   */
  var decodersReady = false;
  function ensureDecoders() {
    if (decodersReady || !bundleAvailable()) return decodersReady;
    var b = bridge();
    if (!b || typeof b.getDecoderAsset !== 'function') return false;

    try {
      // Draco: Verzeichnis-URL mit abschließendem Slash erwartet
      var dracoWrapper = b.getDecoderAsset('draco_wasm_wrapper.js');
      var dracoWasm = b.getDecoderAsset('draco_decoder.wasm');
      var basisJs = b.getDecoderAsset('basis_transcoder.js');
      var basisWasm = b.getDecoderAsset('basis_transcoder.wasm');

      if (dracoWasm && basisWasm) {
        // Die Loader erwarten Pfade zu Dateien; wir übergeben Blob-URLs.
        // DRACOLoader lädt Wrapper + WASM relativ zum Pfad — deshalb wird
        // hier ein "virtueller Ordner" über Blob-URLs nicht möglich.
        // Stattdessen: Decoder-Code direkt ausführen und global bereitstellen.
        var dracoPath = b.getDecoderPath ? b.getDecoderPath() : null;
        var basisPath = b.getDecoderPath ? b.getDecoderPath('basis') : null;

        window.__THREED_GLTF__.installDecoders({
          draco: dracoPath || null,
          basis: basisPath || null
        });
        decodersReady = true;
        return true;
      }
    } catch (e) {
      try { console.warn('ThreeD: Decoder-Setup fehlgeschlagen', e); } catch (ignored) {}
    }
    return false;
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
      for (var offset = 0; offset < bytes.length; offset += CHUNK) {
        var slice = bytes.subarray(offset, Math.min(offset + CHUNK, bytes.length));
        var bin = '';
        for (var j = 0; j < slice.length; j += 0x8000) {
          bin += String.fromCharCode.apply(null, slice.subarray(j, j + 0x8000));
        }
        b.appendSceneExportChunk(jobId, btoa(bin));
      }
      b.finishSceneExport(jobId);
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
      onlyVisible: false // alle Objekte behalten, auch versteckte
    }).then(function (result) {
      try {
        var out = result instanceof ArrayBuffer ? new Uint8Array(result) : result;
        sendChunked(out, 'decoded:' + (name || 'model'), jobId);
      } catch (e) {
        try { b.onExportError('ThreeD: Übergabe fehlgeschlagen: ' + e.message); } catch (ignored) {}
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
