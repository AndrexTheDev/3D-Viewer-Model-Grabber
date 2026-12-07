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
  //
  // Der Befund: Hier stand `SIBLING_EXTENSIONS`, ohne dass die Liste je
  // definiert wurde. Jeder Aufruf warf eine ReferenceError — und weil
  // `isSiblingFile()` aus `__THREED_isModelUrl` aufgerufen wird, war die
  // gesamte Modell-Erkennung funktionslos, sobald die Liste erreicht wurde.
  // Auffindbar war das nur, indem das Skript wirklich lief; syntaktisch ist
  // ein undefinierter Bezeichner einwandfrei.
  var SIBLING_EXTENSIONS = ['.bin', '.mtl'];

  function isSiblingFile(url) {
    if (!url) return false;
    var clean = stripQuery(url);
    for (var i = 0; i < SIBLING_EXTENSIONS.length; i++) {
      if (clean.endsWith(SIBLING_EXTENSIONS[i])) return true;
    }
    return false;
  }

  // Endungen, die niemals ein Modell sind — auch wenn der Pfad passt.
  //
  // Der Befund: Diese Regel gab es nur auf der Kotlin-Seite
  // (NetworkModelFilter.NON_MODEL_EXTENSIONS). Im Browser fehlte sie.
  // Folge im fetch-Hook: Ein JavaScript-Bundle, das als
  // `application/octet-stream` ausgeliefert wird, galt als Modell — es
  // wurde gelesen, Base64-kodiert und an die App geschickt, wo es dann
  // verworfen wurde. Bei Single-Page-Apps passiert das bei jedem Laden.
  //
  // Dieselbe Liste wie in Kotlin; der Test
  // tools/js-tests/url-detection.test.js vergleicht beide.
  var NON_MODEL_EXTENSIONS = [
    '.js', '.mjs', '.cjs', '.css', '.map', '.html', '.htm', '.php', '.asp',
    '.aspx', '.jsp', '.json', '.xml', '.txt', '.csv', '.pdf', '.md',
    '.png', '.jpg', '.jpeg', '.webp', '.gif', '.svg', '.ico', '.avif', '.bmp',
    '.woff', '.woff2', '.ttf', '.otf', '.eot',
    '.mp4', '.webm', '.mkv', '.mp3', '.wav', '.ogg', '.m4a',
    '.wasm', '.swf', '.exe', '.apk', '.dmg'
  ];

  function hasNonModelExtension(url) {
    if (!url) return false;
    var clean = stripQuery(url);
    for (var i = 0; i < NON_MODEL_EXTENSIONS.length; i++) {
      if (clean.endsWith(NON_MODEL_EXTENSIONS[i])) return true;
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
    if (!url || typeof url !== 'string') return false;
    if (isSiblingFile(url)) return false;
    if (hasNonModelExtension(url)) return false;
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
  // Der Befund: `window.fetch.bind(window)` steht ohne Pruefung da. Fehlt
  // fetch (aeltere WebView, oder die Seite hat es entfernt), wirft diese
  // Zeile einen TypeError — und damit bricht das **gesamte** Skript ab.
  // Folge: keine Modellerkennung, kein DOM-Scan, keine Pufferaufzeichnung.
  // Auf so einer Seite war die App komplett blind, ohne einen Hinweis.
  // Jetzt wird der Hook nur gelegt, wenn es fetch gibt.
  var originalFetch = (typeof window.fetch === 'function') ? window.fetch.bind(window) : null;
  if (JS_HOOK_ENABLED && originalFetch) window.fetch = function (input, init) {
    var url = '';
    try {
      url = (typeof input === 'string') ? input : (input && input.url) || '';
    } catch (e) { /* ignore */ }

    return originalFetch(input, init).then(function (response) {
      var contentType = '';
      try { contentType = response.headers.get('content-type') || ''; } catch (e) {}

      // Ausgeschlossene Typen zuerst: sonst wird ein JS-Bundle mit
      // Content-Type application/octet-stream als Modell gelesen und
      // base64-kodiert an die App geschickt (siehe NON_MODEL_EXTENSIONS).
      if (hasNonModelExtension(url)) {
        return response;
      }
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
  // Dasselbe fuer XMLHttpRequest: Ohne die Pruefung stirbt das Skript,
  // wenn die Seite XHR nicht anbietet.
  var hasXhr = (typeof XMLHttpRequest !== 'undefined' && XMLHttpRequest.prototype);
  var originalXhrOpen = hasXhr ? XMLHttpRequest.prototype.open : null;
  var originalXhrSend = hasXhr ? XMLHttpRequest.prototype.send : null;

  if (JS_HOOK_ENABLED && hasXhr) XMLHttpRequest.prototype.open = function (method, url) {
    this.__threedUrl = url;
    this.__threedMethod = method;
    return originalXhrOpen.apply(this, arguments);
  };

  if (JS_HOOK_ENABLED && hasXhr) XMLHttpRequest.prototype.send = function (body) {
    var xhr = this;
    var url = xhr.__threedUrl || '';

    if (!hasNonModelExtension(url) && (hasModelExtension(url) || looksLikeModelPath(url))) {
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
  var originalCreateObjectURL = (URL && typeof URL.createObjectURL === 'function')
    ? URL.createObjectURL.bind(URL) : null;
  if (JS_HOOK_ENABLED && originalCreateObjectURL) URL.createObjectURL = function (obj) {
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

  var bufferIdCounter = 0;

  /**
   * Merkt sich einen hochgeladenen Puffer.
   *
   * Der Befund: `bufferData(target, data)` wird *ohne* Bezug zum
   * WebGLBuffer-Objekt aufgerufen — `this` ist beim Aufruf der Kontext.
   * Wer die Daten spaeter einem Attribut zuordnen will, braucht aber den
   * Puffer: `vertexAttribPointer` bindet ihn vorher. Deshalb wird hier der
   * gerade gebundene Puffer (`gl.__threedBoundBuffer`) mitgegeben und die
   * Bytes **am Puffer-Objekt** abgelegt. Vorher lagen sie nur in der
   * Aufzeichnungsliste, ohne Verbindung zum Layout — die Attribut-Zuordnung
   * konnte damit nichts anfangen.
   */
  function remember(gl, target, data, usage) {
    if (!data) return;
    var buffer = gl && target === 34962 ? gl.__threedBoundBuffer : null;
    var size = data.byteLength || 0;
    if (size === 0) return;

    if (buffer) {
      if (!buffer.__threedId) buffer.__threedId = 'buf' + (++bufferIdCounter);
      // Der Puffer behaelt die Bytes — auch wenn die Aufzeichnung voll ist.
      // Ohne das waere ein Layout auf einen Puffer ohne Daten verwiesen.
      buffer.__threedData = data;
      buffer.__threedBytes = size;
    }

    if (recorded.length >= MAX_BUFFERS) return;
    if (totalRecordedBytes() + size > MAX_PAYLOAD_BYTES) {
      recorder.oversize = true;
      return;
    }
    recorded.push({
      target: target || 0,
      data: data,
      usage: usage || 0,
      bufferRef: buffer
    });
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
            // Nur ARRAY_BUFFER ist ein Attribut-Puffer. Den gebundenen
            // Puffer selbst merken, damit VertexAttribPointer ihn zuordnen
            // kann (siehe oben).
            if (target === 34962) {
              gl.__threedBoundBuffer = buffer;
            }
          }
        } catch (e) { /* ignore */ }
        return origBindBuffer.apply(gl, arguments);
      };
    }

    if (origBufferData) {
      gl.bufferData = function (target, data, usage) {
        try {
          // Bei gl.bufferData(target, size, usage) ist `data` eine Zahl —
          // dort gibt es keine Bytes zu merken. Nur echte Daten aufzeichnen.
          if (typeof data !== 'number') {
            remember(gl, target, copyArrayBuffer(data), usage);
          }
        } catch (e) { /* ignore */ }
        return origBufferData.apply(gl, arguments);
      };
    }
    if (origBufferSubData) {
      gl.bufferSubData = function (target, offset, data) {
        try {
          // bufferSubData schreibt nur einen Teil. Bisher wurde der Teil
          // als eigener Puffer abgelegt — die Rekonstruktion sah dann
          // mehrere Bruchstuecke statt eines Puffers. Jetzt wird in die
          // vorhandenen Bytes des gebundenen Puffers geschrieben.
          var buffer = gl.__threedBoundBuffer;
          var chunk = copyArrayBuffer(data);
          if (buffer && buffer.__threedData && chunk) {
            var view = new Uint8Array(buffer.__threedData);
            var start = offset || 0;
            var end = Math.min(start + chunk.byteLength, view.length);
            if (end > start) {
              view.set(new Uint8Array(chunk).subarray(0, end - start), start);
            }
          } else if (chunk) {
            remember(gl, target, chunk, 0);
          }
        } catch (e) { /* ignore */ }
        return origBufferSubData.apply(gl, arguments);
      };
    }
    // Attribut-Layout mitschreiben: welcher Index bekommt wie viele
    // Komponenten welchen Typs? Index 0 ist in praktisch allen Engines
    // POSITION. Damit ist die Positionserkennung keine Vermutung mehr.
    if (origVertexAttribPointer) {
      gl.vertexAttribPointer = function (index, size, type, normalized, stride, offset) {
        try {
          // Der gebundene Puffer ist das eigentliche Attribut — die reine
          // Byte-Laenge (__threedBoundBufferBytes) verlor ihn, sobald zwei
          // Puffer gleich gross waren. Deshalb hier die Puffer-Identitaet
          // mitschreiben: Damit laesst sich ein Attribut (UV, Normale)
          // genau dem Puffer zuordnen, aus dem es gelesen wird.
          attribBindings[index] = {
            index: index,
            size: size,
            type: type,
            stride: stride,
            offset: offset,
            buffer: gl.__threedBoundBuffer || null,
            byteLength: gl.__threedBoundBufferBytes || 0
          };
        } catch (e) { /* ignore */ }
        return origVertexAttribPointer.apply(gl, arguments);
      };
    }

    // WebGL2: dasselbe fuer Vertex-Array-Objekte, die ueber
    // vertexAttribPointer laufen. Ohne diese Weiterleitung gingen
    // WebGL2-Viewer (die meisten neuen) leer aus, weil sie ihre Layouts
    // ausschliesslich so setzen.
    var origVertexAttribIPointer = gl.vertexAttribIPointer;
    if (origVertexAttribIPointer) {
      gl.vertexAttribIPointer = function (index, size, type, stride, offset) {
        try {
          attribBindings[index] = {
            index: index,
            size: size,
            type: type,
            stride: stride,
            offset: offset,
            buffer: gl.__threedBoundBuffer || null,
            byteLength: gl.__threedBoundBufferBytes || 0
          };
        } catch (e) { /* ignore */ }
        return origVertexAttribIPointer.apply(gl, arguments);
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

  // WebGL-Kontexte abfangen, sobald sie erzeugt werden.
  //
  // Der Befund: Der Patch hing an einer Schleife ueber
  // `window.WebGLRenderingContext` / `window.WebGL2RenderingContext`. Fehlt
  // nur einer der beiden Namen, wurde `getContext` gar nicht ersetzt — und
  // dann zeichnete die Seite voellig unbemerkt an der Aufzeichnung vorbei.
  // Der Patch gehoert an `HTMLCanvasElement.prototype.getContext`, weil dort
  // *jeder* Kontext entsteht; die Existenz der Konstruktoren ist dafuer
  // ohne Bedeutung.
  try {
    var origGetContext = HTMLCanvasElement.prototype.getContext;
    if (origGetContext && !origGetContext.__threedPatched) {
      HTMLCanvasElement.prototype.getContext = function (type) {
        var ctx = origGetContext.apply(this, arguments);
        // Nur echte WebGL-Kontexte; "2d" hat keine Puffer.
        try {
          if (ctx && (type === 'webgl' || type === 'webgl2' ||
              type === 'experimental-webgl')) {
            installOn(ctx);
          }
        } catch (e) { /* ignore */ }
        return ctx;
      };
      HTMLCanvasElement.prototype.getContext.__threedPatched = true;
    }
  } catch (e) { /* ignore */ }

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

  // ------------------------------------------------------------------
  // Attribut-Zuordnung
  //
  // Der Befund: Der Payload enthielt bisher nur `positions` und `indices`.
  // GlbBuilder kann aber Normalen, UVs und Vertexfarben schreiben — und
  // eine GLB ohne Normalen bekommt in jedem Betrachter flache, falsch
  // beleuchtete Flaechen. Die Daten *waren* vorhanden (sie liegen in den
  // Puffern, aus denen gezeichnet wird), sie wurden nur nicht gelesen.
  //
  // Zuordnung ohne Raten: WebGL schreibt die Attribut-Reihenfolge nicht
  // vor, aber in der Praxis belegt praktisch jede Engine die Indizes in
  // dieser Reihenfolge:
  //   index 0 → POSITION (VEC3)
  //   index 1 → NORMAL   (VEC3)
  //   index 2 → TEXCOORD_0 (VEC2)
  //   index 3 → COLOR_0  (VEC4/VEC3) oder TANGENT
  // Verlaesslicher als der Index ist jedoch die Kombination aus
  // Komponentenzahl und Typ: Ein VEC2 mit FLOAT ist eine UV, ein VEC3 mit
  // FLOAT kann Position oder Normale sein (unterschieden ueber den Index).
  // Beides wird zusammen ausgewertet; bei Widerspruch gewinnt das Layout.
  // ------------------------------------------------------------------

  var GL_FLOAT = 5126;
  var GL_UNSIGNED_BYTE = 5121;
  var GL_UNSIGNED_SHORT = 5123;

  function bindingFor(index) {
    var b = attribBindings[index];
    return b || null;
  }

  function isFloatBinding(b) {
    return !!b && b.type === GL_FLOAT;
  }

  /**
   * Liest ein Attribut aus seinem Puffer.
   *
   * Beruecksichtigt `stride` und `offset`: Viele Engines legen alle
   * Attribute **interleaved** in einen Puffer (one buffer, mehrere
   * Attribute). Ohne Stride/Offset kaeme dabei Byte-Salat heraus — genau
   * deshalb stand hier vorher nur der Positionspuffer, bei dem das
   * zufaellig stimmte.
   *
   * @return {Float32Array|null} komponentenweise, Laenge = count * size
   */
  function readAttribute(binding, componentCount, count) {
    if (!binding || !binding.buffer || !binding.buffer.__threedData) return null;
    var data = binding.buffer.__threedData;
    var size = binding.size || componentCount;
    if (size !== componentCount) return null;
    var typeSize = binding.type === GL_UNSIGNED_BYTE ? 1 :
      (binding.type === GL_UNSIGNED_SHORT ? 2 : 4);
    var stride = binding.stride || (size * typeSize);
    var offset = binding.offset || 0;
    var needed = offset + stride * (count - 1) + size * typeSize;
    if (needed > data.byteLength) return null;

    var out = new Float32Array(count * componentCount);
    var view = new DataView(data);
    var isUnsigned = binding.type === GL_UNSIGNED_BYTE || binding.type === GL_UNSIGNED_SHORT;

    for (var i = 0; i < count; i++) {
      var base = offset + i * stride;
      for (var c = 0; c < componentCount; c++) {
        var at = base + c * typeSize;
        var value;
        if (!isUnsigned && typeSize === 4) {
          value = view.getFloat32(at, true);
        } else if (typeSize === 1) {
          value = view.getUint8(at) / 255;
        } else if (typeSize === 2) {
          value = view.getUint16(at, true) / 65535;
        } else {
          value = 0;
        }
        out[i * componentCount + c] = value;
      }
    }
    return out;
  }

  /**
   * Kandidat fuer ein Attribut: gebundenes Layout mit passender Form.
   *
   * Wichtig: Der Schluessel ist der **Attribut-Index**, nicht der Puffer.
   * Bei interleaved Daten stecken Position, Normale und UV in *einem*
   * Puffer — verschiedene Layouts, dieselben Bytes. Wer hier nach Puffer
   * entdoppelt, verwirft genau das, was das Modell ausmacht. (Das war beim
   * ersten Anlauf dieser Aenderung der Fehler: die Normalen fehlten, weil
   * ihr Puffer „schon benutzt" war.)
   */
  function findBinding(preferredIndex, componentCount, usedIndexes) {
    // 1. Der erwartete Index, wenn die Form passt.
    var direct = bindingFor(preferredIndex);
    if (direct && direct.size === componentCount && isFloatBinding(direct) &&
        direct.buffer && !usedIndexes[preferredIndex]) {
      return direct;
    }
    // 2. Sonst das erste freie Layout mit derselben Komponentenzahl.
    for (var i = 0; i < attribBindings.length; i++) {
      var b = attribBindings[i];
      if (!b || b.size !== componentCount || !isFloatBinding(b)) continue;
      if (!b.buffer || usedIndexes[i]) continue;
      return b;
    }
    return null;
  }

  function buildPayload() {
    var vertexBuffers = recorded.filter(function (r) { return r.target === 34962; });
    var indexBuffers = recorded.filter(function (r) { return r.target === 34963; });

    if (vertexBuffers.length === 0) return null;

    // --- POSITION ---
    // Beste Quelle: das Layout an Index 0 (POSITION ist in WebGL-Konvention
    // immer Attribut 0). Danach: Puffer mit "size 3, type FLOAT", dann der
    // laengste durch 12 teilbare Puffer — die alte Heuristik bleibt als
    // Rueckfallebene fuer Seiten, die kein Layout setzen (z. B. weil sie
    // Vertex-Array-Objekte verwenden).
    var positions = null;
    var positionBuffer = null;
    var posBinding = bindingFor(0);
    if (posBinding && posBinding.size === 3 && isFloatBinding(posBinding) &&
        posBinding.buffer && posBinding.buffer.__threedData) {
      // Die Vertexzahl ergibt sich aus dem **Stride**, nicht aus der
      // Pufferlaenge/12: Bei interleaved Daten stecken in jedem Vertex
      // mehrere Attribute (Position, Normale, UV). Wer hier durch 12 teilt,
      // bekommt ein Vielfaches der echten Vertexzahl — und die Positionen
      // enthielten dann Normalen und UVs als Koordinaten.
      var posStride = posBinding.stride || 12;
      var hintedCount = Math.floor(posBinding.buffer.__threedData.byteLength / posStride);
      if (hintedCount >= 3) {
        positions = readAttribute(posBinding, 3, hintedCount);
        positionBuffer = posBinding.buffer;
      }
    }

    if (!positions) {
      var sorted = vertexBuffers.slice().sort(function (a, b) {
        var aOk = (a.data.byteLength % 12) === 0 ? 1 : 0;
        var bOk = (b.data.byteLength % 12) === 0 ? 1 : 0;
        if (aOk !== bOk) return bOk - aOk;
        return b.data.byteLength - a.data.byteLength;
      });
      positions = floatsFromBuffer(sorted[0].data);
      positionBuffer = sorted[0].bufferRef || null;
    }

    // Nur vollstaendige VEC3-Tripel verwenden
    var vertexCount = Math.floor(positions.length / 3);
    if (vertexCount < 3) return null;
    positions = positions.subarray(0, vertexCount * 3);

    // Attribute werden ueber ihren Index entdoppelt (siehe findBinding).
    var used = {};
    used[0] = true;

    // --- NORMAL, TEXCOORD_0, COLOR_0 ---
    // Nur uebernehmen, wenn die Laenge exakt zur Vertexzahl passt. Ein
    // Puffer mit anderer Laenge gehoert zu einem anderen Mesh — ihn
    // zuzuordnen wuerde die Geometrie stillschweigend verfaelschen.
    var normalBinding = findBinding(1, 3, used);
    var normals = normalBinding ? readAttribute(normalBinding, 3, vertexCount) : null;
    if (normals && normals.length !== vertexCount * 3) normals = null;
    if (normalBinding) used[normalBinding.index] = true;

    var uvBinding = findBinding(2, 2, used);
    var uvs = uvBinding ? readAttribute(uvBinding, 2, vertexCount) : null;
    if (uvs && uvs.length !== vertexCount * 2) uvs = null;
    if (uvBinding) used[uvBinding.index] = true;

    var colorBinding = findBinding(3, 4, used);
    var colors = colorBinding ? readAttribute(colorBinding, 4, vertexCount) : null;
    if (colors && colors.length !== vertexCount * 4) colors = null;

    // --- Indizes ---
    var indices = null;
    if (indexBuffers.length > 0) {
      indexBuffers.sort(function (a, b) { return b.data.byteLength - a.data.byteLength; });
      var ib = indexBuffers[0].data;
      // Indextyp anhand der groessten Indexnummer bestimmen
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
      // Indizes auf gueltigen Bereich begrenzen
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
      normals: normals ? Array.prototype.slice.call(normals) : undefined,
      uvs: uvs ? Array.prototype.slice.call(uvs) : undefined,
      colors: colors ? Array.prototype.slice.call(colors) : undefined,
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
