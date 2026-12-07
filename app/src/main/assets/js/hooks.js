/*
 * ThreeD — hooks.js
 * Wird VOR den Seitenskripten in die WebView injiziert (siehe
 * ExtractorWebViewClient: HTML-Injektion in shouldInterceptRequest).
 *
 * Aufgaben:
 *  1. fetch() und XMLHttpRequest abfangen und Modell-Antworten als
 *     ArrayBuffer klonen → Base64 → an die native Seite (ThreeDBridge).
 *  2. URL.createObjectURL überwachen, um blob:-URLs aufzulösen.
 *  3. DOM nach Modell-Referenzen scannen (model-viewer, a-asset-item,
 *     data-*-Attribute, JSON in <script>-Tags).
 *
 * Nur freie Komponenten: keine externen Abhängigkeiten, reines Vanilla-JS.
 */
(function () {
  'use strict';

  // ------------------------------------------------------------------
  // 0. Guard: nur einmal installieren
  // ------------------------------------------------------------------
  if (window.__THREED_HOOKS_INSTALLED__) return;
  window.__THREED_HOOKS_INSTALLED__ = true;

  var BRIDGE = function () {
    return (typeof ThreeDBridge !== 'undefined') ? ThreeDBridge : null;
  };

  // Von Android injizierte Konfiguration (Einstellungen der App)
  var CFG = window.__THREED_CONFIG__ || {};
  var JS_HOOK_ENABLED = CFG.jsHook !== false;
  var DOM_SCAN_ENABLED = CFG.domScan !== false;
  var WEBGL_ENABLED = CFG.webGlBuffers !== false;

  // ------------------------------------------------------------------
  // 1. Modell-Erkennung (URL-Endung / Query / Content-Type)
  // ------------------------------------------------------------------
  // Eigenstaendige Modelle. Bewusst ohne '.bin' und '.mtl': Das sind
  // Begleitdateien (Buffer von .gltf, Materialien von .obj). Wurden sie hier
  // gefuehrt, meldete die Seite drei "Modelle", von denen zwei nie zu
  // oeffnen waren.
  var MODEL_EXTENSIONS = [
    '.glb', '.gltf', '.obj', '.fbx', '.usdz', '.usd',
    '.stl', '.ply', '.dae', '.3mf', '.splat', '.spz', '.zip'
  ];

  // Begleitdateien: kein eigenes Modell, auch wenn der Netzwerkfilter sie
  // sieht. (Die native Seite kennt dieselbe Regel: ModelDetector.isSiblingFile.)
  function isSiblingFile(url) {
    if (!url) return false;
    var clean = stripQuery(url);
    for (var i = 0; i < SIBLING_EXTENSIONS.length; i++) {
      if (clean.endsWith(SIBLING_EXTENSIONS[i])) return true;
    }
    return false;
  }

  var MODEL_MIME_TYPES = [
    'model/gltf-binary', 'model/gltf+json', 'model/vnd.usdz+zip',
    'application/octet-stream', 'application/x-fbx', 'application/x-obj',
    'application/x-stl', 'application/x-ply', 'application/zip'
  ];

  function stripQuery(url) {
    return url.split('?')[0].split('#')[0].toLowerCase();
  }

  function hasModelExtension(url) {
    if (!url) return false;
    var clean = stripQuery(url);
    for (var i = 0; i < MODEL_EXTENSIONS.length; i++) {
      if (clean.endsWith(MODEL_EXTENSIONS[i])) return true;
    }
    return false;
  }

  function isModelMime(mime) {
    if (!mime) return false;
    mime = mime.toLowerCase().split(';')[0].trim();
    return MODEL_MIME_TYPES.indexOf(mime) !== -1;
  }

  // Heuristik: URL-Pfad enthält Modell-Begriffe (z. B. /models/, /mesh/)
  function looksLikeModelPath(url) {
    if (!url) return false;
    var clean = stripQuery(url);
    return /(model|mesh|asset|3d|geometry|scene)/i.test(clean);
  }

  window.__THREED_isModelUrl = function (url) {
    if (isSiblingFile(url)) return false;
    return hasModelExtension(url) || looksLikeModelPath(url);
  };

  // ------------------------------------------------------------------
  // 2. ArrayBuffer → Base64 (chunked, für große Modelle)
  // ------------------------------------------------------------------
  function arrayBufferToBase64(buffer) {
    var bytes = new Uint8Array(buffer);
    var chunkSize = 0x8000; // 32 KB Chunks (verhindert Call-Stack-Overflow)
    var binary = '';
    for (var i = 0; i < bytes.length; i += chunkSize) {
      binary += String.fromCharCode.apply(null, bytes.subarray(i, i + chunkSize));
    }
    return btoa(binary);
  }

  // Obergrenze für die Base64-Übertragung über die JS-Brücke.
  // Ein String > ~30 MB kann die Brücke zum Absturz bringen; größere
  // Dateien werden stattdessen als URL gemeldet und nativ nachgeladen.
  var MAX_BRIDGE_BYTES = 32 * 1024 * 1024;

  // Bereits übertragene Blobs merken (gleiche Datei kommt oft mehrfach)
  var sentSignatures = Object.create(null);

  function signatureOf(buffer) {
    var view = new Uint8Array(buffer, 0, Math.min(24, buffer.byteLength));
    var s = '' + buffer.byteLength;
    for (var i = 0; i < view.length; i++) s += ',' + view[i];
    return s;
  }

  function sendModelData(url, buffer, mimeType, source) {
    var bridge = BRIDGE();
    if (!bridge || !buffer) return;
    var size = buffer.byteLength || 0;
    if (size === 0) return;

    // Zu groß für die Brücke → nur die URL melden, nativ nachladen
    if (size > MAX_BRIDGE_BYTES) {
      try { bridge.onDetectedModel(url, '', source || 'js-hook'); } catch (ignored) {}
      return;
    }

    // Duplikat (gleiche Bytes schon übertragen) nicht erneut schicken
    try {
      var sig = signatureOf(buffer);
      if (sentSignatures[sig]) return;
      sentSignatures[sig] = true;
    } catch (ignored) { /* Signatur ist nur eine Optimierung */ }

    try {
      var base64 = arrayBufferToBase64(buffer);
      bridge.onModelData(url, base64, mimeType || '', source || 'js-hook');
    } catch (e) {
      // Base64-Übertragung fehlgeschlagen (z. B. Speicher voll) → URL melden,
      // Android lädt dann nativ (HttpURLConnection) nach.
      delete sentSignatures[signatureOf(buffer)];
      try { bridge.onDetectedModel(url, '', source || 'js-hook'); } catch (ignored) {}
    }
  }

  // ------------------------------------------------------------------
  // 3. fetch() abfangen
  // ------------------------------------------------------------------
  var originalFetch = window.fetch.bind(window);
  if (JS_HOOK_ENABLED) window.fetch = function (input, init) {
    var url = '';
    try {
      url = (typeof input === 'string') ? input : (input && input.url) || '';
    } catch (e) { /* ignore */ }

    return originalFetch(input, init).then(function (response) {
      var contentType = '';
      try { contentType = response.headers.get('content-type') || ''; } catch (e) {}

      if (hasModelExtension(url) || isModelMime(contentType)) {
        // Antwort klonen, damit die Seite sie normal weiterverwenden kann
        response.clone().arrayBuffer().then(function (buf) {
          sendModelData(url, buf, contentType, 'fetch');
        }).catch(function () { /* ignore */ });
      } else if (looksLikeModelPath(url) && isModelMime(contentType)) {
        response.clone().arrayBuffer().then(function (buf) {
          sendModelData(url, buf, contentType, 'fetch-heuristic');
        }).catch(function () { /* ignore */ });
      }
      return response;
    });
  };

  // ------------------------------------------------------------------
  // 4. XMLHttpRequest abfangen
  // ------------------------------------------------------------------
  var originalXhrOpen = XMLHttpRequest.prototype.open;
  var originalXhrSend = XMLHttpRequest.prototype.send;

  if (JS_HOOK_ENABLED) XMLHttpRequest.prototype.open = function (method, url) {
    this.__threedUrl = url;
    this.__threedMethod = method;
    return originalXhrOpen.apply(this, arguments);
  };

  if (JS_HOOK_ENABLED) XMLHttpRequest.prototype.send = function (body) {
    var xhr = this;
    var url = xhr.__threedUrl || '';

    if (hasModelExtension(url) || looksLikeModelPath(url)) {
      xhr.addEventListener('load', function () {
        try {
          var contentType = xhr.getResponseHeader('content-type') || '';
          var buf = null;
          if (xhr.response instanceof ArrayBuffer) {
            buf = xhr.response;
          } else if (typeof xhr.responseText === 'string' && xhr.responseText) {
            // Fallback: Text als Bytes interpretieren
            var enc = new TextEncoder();
            buf = enc.encode(xhr.responseText).buffer;
          }
          if (buf) sendModelData(url, buf, contentType, 'xhr');
        } catch (e) { /* ignore */ }
      });
    }
    return originalXhrSend.apply(this, arguments);
  };

  // ------------------------------------------------------------------
  // 5. blob:-URLs auflösen (URL.createObjectURL überwachen)
  // ------------------------------------------------------------------
  var originalCreateObjectURL = URL.createObjectURL.bind(URL);
  if (JS_HOOK_ENABLED) URL.createObjectURL = function (obj) {
    var blobUrl = originalCreateObjectURL(obj);
    try {
      // Blobs > 8 KB können Modelle sein; Signatur-Dedupe verhindert
      // Mehrfachübertragung desselben Inhalts.
      if (obj instanceof Blob && (isModelMime(obj.type) || obj.size > 8 * 1024)) {
        obj.arrayBuffer().then(function (buf) {
          sendModelData(blobUrl, buf, obj.type, 'blob-url');
        }).catch(function () { /* ignore */ });
      }
    } catch (e) { /* ignore */ }
    return blobUrl;
  };

  // ------------------------------------------------------------------
  // 6. DOM-Scanning nach Modell-Referenzen
  // ------------------------------------------------------------------
  function scanDom() {
    if (!DOM_SCAN_ENABLED) return;
    var bridge = BRIDGE();
    if (!bridge) return;
    var found = {};

    function report(url, format) {
      if (!url || found[url]) return;
      found[url] = true;
      try { bridge.onDetectedModel(url, format || 'unknown', 'dom-scan'); } catch (e) {}
    }

    // <model-viewer src>, <a-asset-item src>, <source src>
    var tags = document.querySelectorAll('model-viewer, a-asset-item, source, a[href]');
    for (var i = 0; i < tags.length; i++) {
      var el = tags[i];
      var src = el.getAttribute('src') || el.getAttribute('href') || '';
      if (hasModelExtension(src)) report(src, 'dom');
    }

    // data-*-Attribute
    var dataAttrs = ['data-src', 'data-url', 'data-model', 'data-glb', 'data-gltf', 'data-asset', 'data-file'];
    var all = document.querySelectorAll('*');
    for (var j = 0; j < all.length; j++) {
      for (var k = 0; k < dataAttrs.length; k++) {
        var val = all[j].getAttribute(dataAttrs[k]);
        if (val && hasModelExtension(val)) report(val, 'dom-attr');
      }
    }

    // JSON in <script>-Tags (z. B. "modelUrl": ".../x.glb")
    var scripts = document.querySelectorAll('script');
    var urlPattern = /https?:\/\/[^\s"'<>]+\.(glb|gltf|obj|fbx|usdz|stl|ply|3mf)(\?[^\s"'<>]*)?/gi;
    for (var s = 0; s < scripts.length; s++) {
      var text = scripts[s].textContent || '';
      var match;
      while ((match = urlPattern.exec(text)) !== null) {
        report(match[0], 'script-json');
      }
    }
  }

  // Scan bei DOM-Ready + MutationObserver für dynamisch geladene Inhalte
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', scanDom);
  } else {
    scanDom();
  }
  var scanTimer = null;
  var observer = DOM_SCAN_ENABLED ? new MutationObserver(function () {
    if (scanTimer) clearTimeout(scanTimer);
    scanTimer = setTimeout(scanDom, 1500); // gedrosselt
  }) : null;
  if (observer && document.documentElement) {
    observer.observe(document.documentElement, { childList: true, subtree: true });
  }
})();

/* ----------------------------------------------------------------------
 * 7. WebGL-Puffer-Erfassung (Strategie E) — Fallback, wenn eine Seite
 *    weder GLTFExporter noch ein abgreifbares Modell liefert.
 *
 *    Idee: bufferData/bufferSubData werden aufgezeichnet. Aus den
 *    VBO-Puffern (Vertexdaten) und IBOs (Indizes) lassen sich
 *    Dreiecksdaten rekonstruieren; die App baut daraus mit dem
 *    GlbBuilder ein gültiges GLB.
 *
 *    Wichtig: maximale Übertragungsgröße begrenzen — sehr große Szenen
 *    würden den WebView-Speicher sprengen. Stattdessen wird gemeldet,
 *    dass ein Puffer zu groß ist (Nutzer kann dann per Netzwerk-Strategie
 *    die Originaldatei laden).
 * ---------------------------------------------------------------------- */
(function installWebGLRecorder() {
  if (window.__THREED_CONFIG__ && window.__THREED_CONFIG__.webGlBuffers === false) return;
  if (window.__THREED_GL_RECORDER_INSTALLED__) return;
  window.__THREED_GL_RECORDER_INSTALLED__ = true;

  var MAX_PAYLOAD_BYTES = 24 * 1024 * 1024;   // 24 MB Rohdaten
  var MAX_BUFFERS = 64;

  var recorded = [];          // {buffer, data, target, usage}
  var recorder = {
    maxBytes: MAX_PAYLOAD_BYTES,
    oversize: false,
    drawCount: 0
  };
  window.__THREED_GL_RECORDER__ = recorder;

  function copyArrayBuffer(src) {
    if (!src) return null;
    try {
      if (src instanceof ArrayBuffer) return src.slice(0);
      if (ArrayBuffer.isView(src)) {
        return src.buffer.slice(src.byteOffset, src.byteOffset + src.byteLength);
      }
    } catch (e) { /* ignore */ }
    return null;
  }

  /** Verwirft die Aufzeichnung (nach erfolgreichem Export). */
  function resetRecording() {
    recorded.length = 0;
    attribBindings.length = 0;
    recorder.oversize = false;
    recorder.drawCount = 0;
  }

  function totalRecordedBytes() {
    var total = 0;
    for (var i = 0; i < recorded.length; i++) total += recorded[i].data.byteLength;
    return total;
  }

  function remember(gl, target, data, usage) {
    if (!data || recorded.length >= MAX_BUFFERS) return;
    var size = data.byteLength;
    if (size === 0) return;
    if (totalRecordedBytes() + size > MAX_PAYLOAD_BYTES) {
      recorder.oversize = true;
      return;
    }
    recorded.push({ target: target || 0, data: data, usage: usage || 0 });
  }

  function installOn(gl) {
    if (!gl || gl.__threedPatched) return;
    gl.__threedPatched = true;

    var origBufferData = gl.bufferData;
    var origBufferSubData = gl.bufferSubData;
    var origDrawElements = gl.drawElements;
    var origDrawArrays = gl.drawArrays;
    var origBindBuffer = gl.bindBuffer;
    var origVertexAttribPointer = gl.vertexAttribPointer;

    // Bindung mitzählen: Ein Puffer, der nie gebunden und gezeichnet wird,
    // ist für die Rekonstruktion wertlos (z. B. ein Zwischenpuffer für
    // Postprocessing). Vorher gewann schlicht der größte Puffer.
    if (origBindBuffer) {
      gl.bindBuffer = function (target, buffer) {
        try {
          if (buffer) {
            buffer.__threedBinds = (buffer.__threedBinds || 0) + 1;
            buffer.__threedTarget = target;
            if (target === 34962 && buffer.__threedBytes) {
              gl.__threedBoundBufferBytes = buffer.__threedBytes;
            }
          }
        } catch (e) { /* ignore */ }
        return origBindBuffer.apply(gl, arguments);
      };
    }

    if (origBufferData) {
      gl.bufferData = function (target, data, usage) {
        try {
          // Größe am Puffer-Objekt vermerken, damit VertexAttribPointer
          // den zugehörigen Puffer zuordnen kann (this = WebGLBuffer)
          if (this && data) {
            var bytes = (typeof data === 'number') ? data : (data.byteLength || 0);
            if (bytes) this.__threedBytes = bytes;
          }
          remember(gl, target, copyArrayBuffer(data), usage);
        } catch (e) { /* ignore */ }
        return origBufferData.apply(gl, arguments);
      };
    }
    if (origBufferSubData) {
      gl.bufferSubData = function (target, offset, data) {
        try { remember(gl, target, copyArrayBuffer(data), 0); } catch (e) { /* ignore */ }
        return origBufferSubData.apply(gl, arguments);
      };
    }
    // Attribut-Layout mitschreiben: welcher Index bekommt wie viele
    // Komponenten welchen Typs? Index 0 ist in praktisch allen Engines
    // POSITION. Damit ist die Positionserkennung keine Vermutung mehr.
    if (origVertexAttribPointer) {
      gl.vertexAttribPointer = function (index, size, type, normalized, stride, offset) {
        try {
          attribBindings[index] = {
            index: index,
            size: size,
            type: type,
            stride: stride,
            offset: offset,
            byteLength: gl.__threedBoundBufferBytes || 0
          };
          if (attribBindings.length > 16) attribBindings.length = 16;
        } catch (e) { /* ignore */ }
        return origVertexAttribPointer.apply(gl, arguments);
      };
    }

    if (origDrawElements) {
      gl.drawElements = function () {
        recorder.drawCount++;
        return origDrawElements.apply(gl, arguments);
      };
    }
    if (origDrawArrays) {
      gl.drawArrays = function () {
        recorder.drawCount++;
        return origDrawArrays.apply(gl, arguments);
      };
    }
  }

  // WebGL-Kontexte abfangen, sobald sie erzeugt werden
  ['WebGLRenderingContext', 'WebGL2RenderingContext'].forEach(function (name) {
    var Ctor = window[name];
    if (!Ctor || !Ctor.prototype) return;
    var origGetContext = HTMLCanvasElement.prototype.getContext;
    HTMLCanvasElement.prototype.getContext = function (type) {
      var ctx = origGetContext.apply(this, arguments);
      try { installOn(ctx); } catch (e) { /* ignore */ }
      return ctx;
    };
  });

  // Bereits vorhandene Kontexte (Canvas im DOM) nachträglich patchen
  try {
    var canvases = document.querySelectorAll('canvas');
    for (var i = 0; i < canvases.length; i++) {
      installOn(canvases[i].getContext('webgl2') || canvases[i].getContext('webgl'));
    }
  } catch (e) { /* ignore */ }

  // ------------------------------------------------------------------
  // Rekonstruktion: Welche Puffer sind Vertexdaten, welche Indizes?
  // Heuristik: ELEMENT_ARRAY_BUFFER (34963) = Indizes,
  //            ARRAY_BUFFER (34962)       = Vertexattribute.
  // Da wir die Attribut-Layouts (VertexAttribPointer) nicht sicher
  // zuordnen können, wird der größte ARRAY_BUFFER als Positionspuffer
  // verwendet (in der Praxis bei drei.js der erste/größte VBO).
  // ------------------------------------------------------------------
  function floatsFromBuffer(data) {
    // Float32-Ansicht; Restbytes (Padding) abschneiden
    var count = Math.floor(data.byteLength / 4);
    return new Float32Array(data, 0, count);
  }

  function uintsFromBuffer(data) {
    var count = Math.floor(data.byteLength / 4);
    var out = new Uint32Array(count);
    var view = new DataView(data);
    for (var i = 0; i < count; i++) out[i] = view.getUint32(i * 4, true);
    return out;
  }

  function ushortsFromBuffer(data) {
    var count = Math.floor(data.byteLength / 2);
    var out = new Uint32Array(count);
    var view = new DataView(data);
    for (var i = 0; i < count; i++) out[i] = view.getUint16(i * 2, true);
    return out;
  }

  // Bekannte Attribut-Layouts des aktuell gebundenen Programms.
  // Ohne VertexAttribPointer-Wissen war die Zuordnung „größter Puffer =
  // Position" reine Vermutung. Hier wird mitgeschrieben, welche
  // Puffergröße an welchem Attributindex (meist 0 = Position) hängt.
  var attribBindings = [];   // { index, size, type, stride, offset }

  function buildPayload() {
    var vertexBuffers = recorded.filter(function (r) { return r.target === 34962; });
    var indexBuffers = recorded.filter(function (r) { return r.target === 34963; });

    if (vertexBuffers.length === 0) return null;

    // Kandidaten für POSITION, beste zuerst:
    //  1. Puffer mit „size 3, type FLOAT" laut VertexAttribPointer
    //  2. Puffer, deren Länge durch 12 teilbar ist (VEC3 float32)
    //  3. längerer Puffer
    var posHint = -1;
    for (var ai = 0; ai < attribBindings.length; ai++) {
      var ab = attribBindings[ai];
      if (ab.index === 0 && ab.size === 3 && ab.type === 5126) {
        posHint = ab.byteLength || -1;
        break;
      }
    }

    vertexBuffers.sort(function (a, b) {
      if (posHint > 0) {
        var aHint = a.data.byteLength === posHint ? 1 : 0;
        var bHint = b.data.byteLength === posHint ? 1 : 0;
        if (aHint !== bHint) return bHint - aHint;
      }
      var aOk = (a.data.byteLength % 12) === 0 ? 1 : 0;
      var bOk = (b.data.byteLength % 12) === 0 ? 1 : 0;
      if (aOk !== bOk) return bOk - aOk;
      return b.data.byteLength - a.data.byteLength;
    });
    var positions = floatsFromBuffer(vertexBuffers[0].data);

    // Nur vollständige VEC3-Tripel verwenden
    var vertexCount = Math.floor(positions.length / 3);
    if (vertexCount < 3) return null;
    positions = positions.subarray(0, vertexCount * 3);

    var indices = null;
    if (indexBuffers.length > 0) {
      indexBuffers.sort(function (a, b) { return b.data.byteLength - a.data.byteLength; });
      var ib = indexBuffers[0].data;
      // Indextyp anhand der größten Indexnummer erraten
      var asU32 = uintsFromBuffer(ib);
      var maxIdx = 0;
      for (var i = 0; i < asU32.length; i++) if (asU32[i] > maxIdx) maxIdx = asU32[i];
      if (maxIdx >= vertexCount) {
        var asU16 = ushortsFromBuffer(ib);
        maxIdx = 0;
        for (var j = 0; j < asU16.length; j++) if (asU16[j] > maxIdx) maxIdx = asU16[j];
        if (maxIdx < vertexCount) indices = Array.prototype.slice.call(asU16);
      } else {
        indices = Array.prototype.slice.call(asU32);
      }
      // Indizes auf gültigen Bereich begrenzen
      if (indices) {
        indices = indices.filter(function (v) { return v < vertexCount; });
        indices = indices.slice(0, indices.length - (indices.length % 3));
        if (indices.length < 3) indices = null;
      }
    }

    return {
      v: 1,
      name: (document.title || 'Extracted').substring(0, 80),
      positions: Array.prototype.slice.call(positions),
      indices: indices,
      doubleSided: true,
      source: 'webgl-buffer',
      drawCount: recorder.drawCount
    };
  }

  /**
   * Von Android aufgerufen (FAB "Extrahieren", zweite Stufe).
   * Liefert die rekonstruierte Geometrie als JSON an die Brücke.
   */
  window.__THREED_exportWebGLBuffers = function () {
    var bridge = (typeof ThreeDBridge !== 'undefined') ? ThreeDBridge : null;
    if (!bridge) return 'no-bridge';
    if (recorded.length === 0) return 'no-buffers';
    if (recorder.oversize && recorded.length === 0) return 'too-large';

    var payload;
    try {
      payload = buildPayload();
    } catch (e) {
      return 'error: ' + e.message;
    }
    if (!payload) return 'no-geometry';

    try {
      bridge.onGeometryPayload(JSON.stringify(payload));
      // Nach erfolgreicher Übergabe zurücksetzen: Die aufgezeichneten Puffer
      // gehören zum gerade exportierten Modell. Ohne das Zurücksetzen
      // liefert ein zweiter Export (anderes Modell auf derselben Seite)
      // erneut die alte Geometrie, und der Speicher läuft voll, weil
      // MAX_BUFFERS bald erreicht ist.
      resetRecording();
      return 'payload-sent';
    } catch (e) {
      return 'error: ' + e.message;
    }
  };
})();
