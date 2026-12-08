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
    '.stl', '.ply', '.dae', '.3mf', '.splat', '.spz', '.ksplat', '.zip'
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
  /**
   * Schon uebertragene Inhalte (Signatur → true).
   *
   * Der Befund: Diese Liste wuchs ohne Grenze. Jede erkannte Antwort
   * hinterliess einen Eintrag von etwa 80 Zeichen; nach ein paar Stunden in
   * einem Viewer mit Ladevorgaengen im Sekundentakt sind das hunderttausend
   * Eintraege — in einem Skript, das im WebView-Kontext lebt, also im
   * Speicher des Nutzers.
   *
   * Die Grenze ist bewusst groesser als jede realistische Sitzung: Es geht
   * nicht um Feinabstimmung, sondern darum, dass es *eine* Grenze gibt.
   * Beim Ueberschreiten wird die Liste geleert; ein doppelt uebertragenes
   * Modell ist hoechstens unnoetig, kein Fehler.
   */
  var MAX_SIGNATURES = 20000;
  var sentSignatures = Object.create(null);
  var sentSignatureCount = 0;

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
      if (sentSignatureCount >= MAX_SIGNATURES) {
        sentSignatures = Object.create(null);
        sentSignatureCount = 0;
      }
      sentSignatures[sig] = true;
      sentSignatureCount++;
    } catch (ignored) { /* Signatur ist nur eine Optimierung */ }

    try {
      var base64 = arrayBufferToBase64(buffer);
      bridge.onModelData(url, base64, mimeType || '', source || 'js-hook');
    } catch (e) {
      // Base64-Übertragung fehlgeschlagen (z. B. Speicher voll) → URL melden,
      // Android lädt dann nativ (HttpURLConnection) nach.
      var failedSig = signatureOf(buffer);
      if (sentSignatures[failedSig]) {
        delete sentSignatures[failedSig];
        sentSignatureCount--;
      }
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

  // WebGL-Konstanten. Als Zahlen, weil sie in jeder Implementierung gleich
  // sind (Spec, Tabelle 6.1) — und weil die Pruefung des Indextyps sie
  // braucht, bevor irgendein Kontext existiert.
  var GL_ARRAY_BUFFER = 34962;
  var GL_ELEMENT_ARRAY_BUFFER = 34963;
  var GL_FLOAT = 5126;
  var GL_UNSIGNED_BYTE = 5121;
  var GL_UNSIGNED_SHORT = 5123;
  var GL_UNSIGNED_INT = 5125;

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
    drawCalls.length = 0;
    recorder.indexType = 0;
    recorder.indexCount = 0;
    recorder.droppedTriangles = 0;
    recorder.tooManyDraws = false;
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
    // Welcher Puffer ist gebunden? Fuer ARRAY_BUFFER der Attribut-Puffer,
    // fuer ELEMENT_ARRAY_BUFFER der Indexpuffer. Der Befund: Hier stand nur
    // `target === 34962` — die Bytes des Indexpuffers wurden damit nie am
    // Puffer-Objekt abgelegt, und die Mehr-Mesh-Rekonstruktion konnte die
    // Indizes nicht lesen (`__threedData` fehlte).
    var buffer = null;
    if (gl) {
      if (target === 34962) buffer = gl.__threedBoundBuffer;
      else if (target === 34963) buffer = gl.__threedBoundElementBuffer;
    }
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

  /**
   * Zeichenaufrufe in der Reihenfolge, in der sie passiert sind.
   *
   * Ein Eintrag haelt fest, welche Attribut-Layouts und welcher
   * Indexpuffer zu diesem Zeitpunkt gebunden waren. Das ist die
   * Information, die aus mehreren Puffern mehrere Meshes macht.
   *
   * Warum nicht einfach "alle Puffer aneinanderhaengen": Die Puffer
   * enthalten auch Zwischenergebnisse (Postprocessing, Schatten,
   * Simulationsdaten). Nur was gezeichnet wird, ist Geometrie der Szene.
   */
  var drawCalls = [];   // { kind, count, offset, type, layouts, indexBuffer }

  function recordDraw(kind, count, offset, type) {
    if (!count) return;
    if (drawCalls.length >= MAX_DRAW_CALLS) {
      recorder.tooManyDraws = true;
      return;
    }
    // Layout-Schnappschuss: welches Attribut lag auf welchem Puffer?
    var layouts = [];
    for (var i = 0; i < attribBindings.length; i++) {
      var b = attribBindings[i];
      if (!b) continue;
      layouts.push({
        index: i,
        size: b.size,
        type: b.type,
        stride: b.stride,
        offset: b.offset,
        buffer: b.buffer || null
      });
    }
    var ib = (kind === 'elements')
      ? (recordingGl ? recordingGl.__threedBoundElementBuffer : null)
      : null;
    drawCalls.push({
      kind: kind,
      count: count,
      offset: offset || 0,
      type: type || 0,
      layouts: layouts,
      indexBuffer: ib
    });
  }

  // Nur fuer Tests: Die Aufzeichnung einsehen, ohne sie zu veraendern.
  window.__THREED_DRAW_CALLS__ = drawCalls;

  /** Der Kontext, dessen Bindung fuer recordDraw gerade gilt. */
  var recordingGl = null;

  /** Bis zu so viele Zeichenaufrufe werden unterschieden. */
  var MAX_DRAW_CALLS = 16;

  function installOn(gl) {
    if (!gl || gl.__threedPatched) return;
    gl.__threedPatched = true;
    recordingGl = gl;

    var origBufferData = gl.bufferData;
    var origBufferSubData = gl.bufferSubData;
    var origDrawElements = gl.drawElements;
    var origDrawArraysAlready = null; // (nur zur Lesbarkeit)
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
            if (target === 34963) {
              gl.__threedBoundElementBuffer = buffer;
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
      gl.drawElements = function (mode, count, type, offset) {
        // Der Indextyp steht im Aufruf — das ist die verlaessliche Quelle.
        // Ohne ihn blieb nur Raten, und Raten liefert bei einem einzigen
        // ungueltigen Index gar keine Indizes mehr (siehe indexValues).
        try {
          recorder.indexType = type;
          recorder.indexCount = count;
          // Was wurde gezeichnet? Das ist die einzige Stelle, an der die
          // Zuordnung Puffer→Zeichenaufruf zweifelsfrei bekannt ist.
          // Ohne sie bleibt nur "der letzte gebundene Puffer" — und damit
          // kam bei mehreren Meshes nur das letzte an.
          recordDraw('elements', count, offset, type);
        } catch (e) { /* ignore */ }
        recorder.drawCount++;
        return origDrawElements.apply(gl, arguments);
      };
    }
    if (origDrawArrays) {
      gl.drawArrays = function (mode, first, count) {
        try {
          recorder.indexType = 0;
          recordDraw('arrays', count, first || 0, 0);
        } catch (e) { /* ignore */ }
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

  /**
   * Liest einen Indexpuffer als **vorzeichenlose Zahlen der richtigen Breite**.
   *
   * Der Befund: Der Typ wurde geraten — erst als Uint32 gelesen, und nur
   * wenn der groesste Wert >= Vertexzahl war, als Uint16. Das scheitert an
   * zwei Stellen:
   *   - Ein ungueltiges Index in einem Uint16-Puffer hebt den U32-Maximalwert
   *     ueber die Vertexzahl, und der U16-Zweig lehnt dann ebenfalls ab.
   *     Ergebnis: **keine** Indizes statt "viele gueltige, eines kaputt".
   *   - Zwei Uint16-Werte werden beim Lesen als Uint32 zu einem Wert
   *     verklebt, wodurch die Pruefung zufaellig das Richtige tut — oder
   *     auch nicht, je nach Zahlenlage.
   *
   * Der Typ steht im Puffertyp: WebGL erlaubt fuer Elementpuffer nur
   * UNSIGNED_BYTE, UNSIGNED_SHORT und UNSIGNED_INT. Die Ansicht auf den
   * Bytes ist damit eindeutig, und ein einzelner kaputter Index bleibt ein
   * einzelner kaputter Index.
   */
  function indexValues(data, type) {
    var bytes = data.byteLength;
    if (type === GL_UNSIGNED_BYTE) {
      var b8 = new Uint8Array(data, 0, Math.floor(bytes));
      return { values: Array.prototype.slice.call(b8), width: 1 };
    }
    if (type === GL_UNSIGNED_INT && (bytes % 4) === 0 && bytes > 0) {
      // Uint32 nur, wenn es nicht offensichtlich ein Uint16-Puffer ist:
      // Bei Uint16 waeren ungerade Byte-Laengen selten, aber der Beweis
      // ist der Aufruf von drawElements (siehe unten) — hier wird die
      // Breite nur angenommen, wenn die andere Lesung unbrauchbar ist.
      var u32 = new Uint32Array(data, 0, Math.floor(bytes / 4));
      return { values: Array.prototype.slice.call(u32), width: 4 };
    }
    var u16 = new Uint16Array(data, 0, Math.floor(bytes / 2));
    return { values: Array.prototype.slice.call(u16), width: 2 };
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

  // GL_*-Konstanten stehen oben im Aufzeichnungs-Abschnitt; hier werden sie
  // nur benutzt.

  /**
   * Sieht das VEC4 wie eine Tangente aus?
   *
   * Eine Tangente ist eine Richtung plus Handedness: xyz in [-1,1], w fast
   * immer genau ±1. Eine Vertexfarbe liegt in [0,1] (mit Alpha 1 als
   * haeufigstem Wert, aber die drei Farbkanaele streuen).
   *
   * Geprueft wird an einer Stichprobe der gelesenen Werte, nicht an allen —
   * die Entscheidung soll billig bleiben.
   */
  /**
   * Sieht das VEC3 wie Normalen aus?
   *
   * Der Befund: Ein VEC3 galt immer als Normale. glTF erlaubt COLOR_0 aber
   * auch als VEC3 (RGB). Ein unbeleuchtetes Modell mit Vertexfarben und
   * ohne Normalen — bei flaechig gezeichneten Szenen haeufig — bekam damit
   * seine Farben als Normalen: Die Beleuchtung rechnete mit Rot/Gruen/Blau
   * als Richtung, und die Farben fehlten.
   *
   * Eine Normale ist ein Einheitsvektor (|v| ~ 1) MIT negativen Anteilen —
   * Flaechen zeigen in alle Richtungen. Eine Farbe liegt in [0,1] und ist
   * nicht normiert. Beides zusammen ist die Unterscheidung; im Zweifel
   * gewinnt die Normale, weil fehlende Normalen schlimmer aussehen als
   * fehlende Farben.
   */
  function hasNormalShape(layout, vertexCount) {
    try {
      var values = readAttribute(layout, 3, Math.min(vertexCount, 64));
      if (!values || values.length < 9) return false;
      var total = values.length / 3;
      var unitCount = 0;
      var negCount = 0;
      for (var i = 0; i < total; i++) {
        var x = values[i * 3], y = values[i * 3 + 1], z = values[i * 3 + 2];
        var len = Math.sqrt(x * x + y * y + z * z);
        if (Math.abs(len - 1) < 0.05) unitCount++;
        if (x < 0 || y < 0 || z < 0) negCount++;
      }
      // Ein Einheitsvektor fast immer — das ist das starke Merkmal.
      // Negative Anteile sind ein Zusatz: Eine flache Szene hat oft nur
      // Normalen nach oben (0,0,1), und die ist trotzdem eine Normale.
      if (unitCount > total * 0.8) return true;
      // Kein Einheitsvektor UND keine negativen Anteile: Das ist eine
      // Farbe in [0,1]. Im Zweifel (beides teils/teils) gewinnt die
      // Normale — fehlende Normalen sehen schlimmer aus als fehlende
      // Farben.
      return negCount > total * 0.2;
    } catch (e) {
      return false;
    }
  }

  function hasTangentShape(layout, vertexCount) {
    try {
      // `vertexCount` wird hereingereicht, nicht aus `unit` gelesen: Die
      // Zahl entsteht erst in readUnit und steht am Einheit-Objekt nicht.
      // (Beim ersten Anlauf stand hier unit.vertexCount — undefined, und
      // die Erkennung lief nie.)
      var values = readAttribute(layout, 4, Math.min(vertexCount, 64));
      if (!values || values.length < 16) return false;
      var signCount = 0;
      var negCount = 0;
      var total = values.length / 4;
      for (var i = 0; i < total; i++) {
        var w = values[i * 4 + 3];
        if (Math.abs(Math.abs(w) - 1) < 1e-3) signCount++;
        if (values[i * 4] < 0 || values[i * 4 + 1] < 0 || values[i * 4 + 2] < 0) negCount++;
      }
      // Tangenten: w fast immer ±1, und die Richtung zeigt auch ins Negative.
      return signCount > total * 0.8 && negCount > total * 0.2;
    } catch (e) {
      return false;
    }
  }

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

  /**
   * Zerlegt die Aufzeichnung in **Zeichen-Einheiten** (Meshes).
   *
   * Ein Eintrag entsteht je Zeichenaufruf mit eigenem Positionspuffer.
   * Mehrere Zeichenaufrufe auf denselben Puffer (etwa je Materialgruppe)
   * bleiben ein Mesh — sie unterscheiden sich nur in den Indizes, und ein
   * Mesh mit getrennten Primitiven ist in glTF derselbe Knoten.
   *
   * @return {Array<{positions, normals, uvs, colors, indices, dropped}>}
   */
  function splitUnits() {
    var units = [];
    var byPositions = [];

    for (var d = 0; d < drawCalls.length; d++) {
      var call = drawCalls[d];
      // Position: Layout an Index 0 des Zeichenaufrufs.
      var posView = null;
      for (var l = 0; l < call.layouts.length; l++) {
        var lay = call.layouts[l];
        if (lay.index === 0 && lay.size === 3 && lay.type === GL_FLOAT &&
            lay.buffer && lay.buffer.__threedData) {
          posView = lay;
          break;
        }
      }
      if (!posView) continue;

      var unit = null;
      for (var u = 0; u < byPositions.length; u++) {
        if (byPositions[u].buffer === posView.buffer &&
            byPositions[u].stride === (posView.stride || 12)) {
          unit = byPositions[u];
          break;
        }
      }
      if (!unit) {
        unit = {
          buffer: posView.buffer,
          stride: posView.stride || 12,
          layouts: call.layouts,
          indexBuffer: call.indexBuffer,
          chunks: []      // je Zeichenaufruf: {offset, count}
        };
        byPositions.push(unit);
        units.push(unit);
      }
      unit.chunks.push({ offset: call.offset || 0, count: call.count });
      if (!unit.indexBuffer && call.indexBuffer) unit.indexBuffer = call.indexBuffer;
    }

    // Rueckfallebene: Seiten ohne Attribut-Layout (VAOs, kein
    // vertexAttribPointer) haben keine Zeichen-Einheiten. Dort bleibt die
    // alte Heuristik — aber nur dort.
    if (units.length === 0) return null;
    return units;
  }

  /**
   * Liest ein Mesh aus einer Zeichen-Einheit.
   *
   * Bei `drawElements` zaehlt `count` **Indizes**, nicht Vertices: Der
   * Vertexbereich ist durch die Indizes bestimmt, und die Zahl der Vertices
   * ergibt sich aus dem groessten benutzten Index. Wer `count` als
   * Vertexzahl nimmt, liest zu viele Vertices (Indexzahl > Vertexzahl) und
   * bekommt Muell am Ende des Puffers.
   */
  function readUnit(unit) {
    var posLayout = null;
    for (var l = 0; l < unit.layouts.length; l++) {
      if (unit.layouts[l].index === 0) { posLayout = unit.layouts[l]; break; }
    }
    if (!posLayout || !posLayout.buffer || !posLayout.buffer.__threedData) return null;

    var byteLength = posLayout.buffer.__threedData.byteLength;
    var stride = posLayout.stride || 12;
    var maxVertices = Math.floor((byteLength - (posLayout.offset || 0)) / stride);
    if (maxVertices < 3) return null;

    // Indizes zuerst: Sie bestimmen, wie viele Vertices wirklich gebraucht
    // werden.
    var indices = null;
    var neededVertices = maxVertices;
    if (unit.indexBuffer && unit.indexBuffer.__threedData !== undefined) {
      var type = recorder.indexType;
      var read = indexValues(unit.indexBuffer.__threedData, type);
      var all = read.values;
      // Bei mehreren Zeichenaufrufen auf denselben Puffer: nur der
      // ausgewaehlte Bereich gehoert zu diesem Mesh.
      //
      // `offset` in drawElements ist ein **Byte**-Offset (Spec), die
      // Indexliste ist aber in **Elementen** indiziert. Der Fehler waere
      // ein Faktor 2 bzw. 4: Aus [0,1,2,1,3,2] mit offset 12 wurde
      // [2,1,3,2] statt [1,3,2] — und mit `start + count` als Laenge
      // zusaetzlich ein Element zu weit. Deshalb: Byte-Offset durch die
      // Elementbreite, Laenge in Elementen.
      var start = Math.floor((unit.chunks[0].offset || 0) / read.width);
      var length = 0;
      for (var c = 0; c < unit.chunks.length; c++) length += unit.chunks[c].count;
      var slice = (start === 0 && length >= all.length)
        ? all.slice()
        : all.slice(start, start + length);
      if (slice.length >= 3) {
        indices = slice;
        var maxIdx = 0;
        for (var m = 0; m < indices.length; m++) if (indices[m] > maxIdx) maxIdx = indices[m];
        neededVertices = Math.min(maxVertices, maxIdx + 1);
      }
    }

    var vertexCount = neededVertices;
    if (vertexCount < 3) return null;

    var positions = readAttribute(posLayout, 3, vertexCount);
    if (!positions || positions.length !== vertexCount * 3) return null;

    var used = {};
    used[0] = true;

    var normalLayout = null, uvLayout = null, uv2Layout = null, colorLayout = null;
    var color3Layout = null, tangentLayout = null;
    for (var nl = 0; nl < unit.layouts.length; nl++) {
      var cand = unit.layouts[nl];
      if (used[cand.index] || cand.type !== GL_FLOAT) continue;
      // Zwei VEC2-Attribute sind zwei UV-Ebenen, keine Doppelung: Modelle
      // mit Lightmap oder Detailtextur tragen beide. Vorher wurde die
      // zweite stillschweigend verworfen.
      if (cand.size === 3 && cand.index !== 0) {
        // VEC3 ist Normale ODER RGB-Farbe. Unterschieden an der Lage und
        // den Werten (siehe hasNormalShape).
        if (!normalLayout && hasNormalShape(cand, vertexCount)) normalLayout = cand;
        else if (!color3Layout) color3Layout = cand;
      }
      else if (cand.size === 2 && !uvLayout) uvLayout = cand;
      else if (cand.size === 2 && !uv2Layout) uv2Layout = cand;
      // VEC4 ist nicht eindeutig: COLOR_0 (RGBA) und TANGENT (xyz + Vorzeichen)
      // haben dieselbe Form. Der Kommentar oben nannte den Konflikt schon,
      // der Code loeste ihn nicht — ein TANGENT wurde als Farbe gelesen und
      // geschrieben. Eine Tangente (0.71, 0, 0.71, 1) ergibt dann eine
      // hellviolette Vertexfarbe: das ganze Modell wird rosa, und die
      // Normal Map hat keine Tangente mehr.
      //
      // Unterschieden wird an der Werteverteilung: Eine Tangente hat ein
      // w fast immer nahe ±1 und sonst Werte in [-1,1]; eine Vertexfarbe
      // liegt in [0,1] und hat kein so ausgepraegtes viertes Feld. Sicher
      // ist das nicht — deshalb wird die Ebene nach der UV-Ebene gesucht:
      // Engines legen TANGENT direkt hinter TEXCOORD_0, COLOR_0 dagegen
      // meist davor oder ganz hinten.
      else if (cand.size === 4) {
        if (!tangentLayout && uvLayout && cand.index > uvLayout.index &&
            hasTangentShape(cand, vertexCount)) {
          tangentLayout = cand;
        } else if (!colorLayout) {
          colorLayout = cand;
        }
      }
    }

    var normals = normalLayout ? readAttribute(normalLayout, 3, vertexCount) : null;
    if (normals && normals.length !== vertexCount * 3) normals = null;
    var uvs = uvLayout ? readAttribute(uvLayout, 2, vertexCount) : null;
    if (uvs && uvs.length !== vertexCount * 2) uvs = null;
    var uvs2 = uv2Layout ? readAttribute(uv2Layout, 2, vertexCount) : null;
    if (uvs2 && uvs2.length !== vertexCount * 2) uvs2 = null;
    var colors = colorLayout ? readAttribute(colorLayout, 4, vertexCount) : null;
    if (colors && colors.length !== vertexCount * 4) colors = null;
    var tangents = tangentLayout ? readAttribute(tangentLayout, 4, vertexCount) : null;
    if (tangents && tangents.length !== vertexCount * 4) tangents = null;
    // RGB-Farbe auf RGBA erweitern: glTF erlaubt beides, der Builder
    // schreibt COLOR_0 als VEC4. Ohne Alpha waere der Puffer zu kurz.
    if (!colors && color3Layout) {
      var rgb = readAttribute(color3Layout, 3, vertexCount);
      if (rgb && rgb.length === vertexCount * 3) {
        colors = new Float32Array(vertexCount * 4);
        for (var ci = 0; ci < vertexCount; ci++) {
          colors[ci * 4] = rgb[ci * 3];
          colors[ci * 4 + 1] = rgb[ci * 3 + 1];
          colors[ci * 4 + 2] = rgb[ci * 3 + 2];
          colors[ci * 4 + 3] = 1;
        }
      }
    }

    return {
      positions: positions,
      normals: normals,
      uvs: uvs,
      uvs2: uvs2,
      colors: colors,
      tangents: tangents,
      indices: indices,
      vertexCount: vertexCount
    };
  }

  /**
   * Fuehrt Zeichen-Einheiten zu **einem** Payload zusammen.
   *
   * Die Indizes der zweiten Einheit muessen um die Vertexzahl der ersten
   * verschoben werden — sonst zeigt Mesh B auf die Vertices von Mesh A.
   * Genau das ist derselbe Fehlertyp wie beim Indexfilter: eine Zahl, die
   * stimmt, solange es nur ein Mesh gibt.
   *
   * Fehlen einem Mesh die Normalen, werden fuer das *zusammengefuehrte*
   * Modell keine geschrieben: Eine halb gefuellte Normalenliste wuerde in
   * jedem Betrachter flache Flaechen mit falscher Beleuchtung ergeben.
   * Die Information, dass Normalen fehlen, bleibt erhalten — sie fehlt
   * dann eben fuer alle.
   */
  function mergeUnits(units) {
    var read = [];
    for (var i = 0; i < units.length; i++) {
      var one;
      try { one = readUnit(units[i]); } catch (e) { one = null; }
      if (one) read.push(one);
    }
    if (read.length === 0) return null;

    var totalVertices = 0;
    for (var r = 0; r < read.length; r++) totalVertices += read[r].vertexCount;
    if (totalVertices < 3) return null;

    var positions = new Float32Array(totalVertices * 3);
    var allNormals = true, allUvs = true, allUvs2 = true, allColors = true, allTangents = true;
    for (var k = 0; k < read.length; k++) {
      if (!read[k].normals) allNormals = false;
      if (!read[k].uvs) allUvs = false;
      if (!read[k].uvs2) allUvs2 = false;
      if (!read[k].colors) allColors = false;
      if (!read[k].tangents) allTangents = false;
    }
    var normals = allNormals ? new Float32Array(totalVertices * 3) : null;
    var uvs = allUvs ? new Float32Array(totalVertices * 2) : null;
    // Zweite UV-Ebene nur, wenn JEDE Einheit eine hat — eine teilweise
    // gefuellte Ebene waere schlimmer als keine (die fehlenden Einheiten
    // bekaemen UV 0,0 und damit die falsche Texturstelle).
    var uvs2 = allUvs2 ? new Float32Array(totalVertices * 2) : null;
    var colors = allColors ? new Float32Array(totalVertices * 4) : null;
    var tangents = allTangents ? new Float32Array(totalVertices * 4) : null;
    var indices = [];
    var dropped = 0;
    var vertexBase = 0;

    for (var u = 0; u < read.length; u++) {
      var unit = read[u];
      positions.set(unit.positions, vertexBase * 3);
      if (normals && unit.normals) normals.set(unit.normals, vertexBase * 3);
      if (uvs && unit.uvs) uvs.set(unit.uvs, vertexBase * 2);
      if (uvs2 && unit.uvs2) uvs2.set(unit.uvs2, vertexBase * 2);
      if (colors && unit.colors) colors.set(unit.colors, vertexBase * 4);
      if (tangents && unit.tangents) tangents.set(unit.tangents, vertexBase * 4);

      if (unit.indices) {
        // Nur gueltige Dreiecke, dreiecksweise (siehe unten im alten Weg).
        for (var t = 0; t + 2 < unit.indices.length; t += 3) {
          var a0 = unit.indices[t], a1 = unit.indices[t + 1], a2 = unit.indices[t + 2];
          if (a0 < unit.vertexCount && a1 < unit.vertexCount && a2 < unit.vertexCount) {
            indices.push(a0 + vertexBase, a1 + vertexBase, a2 + vertexBase);
          } else {
            dropped++;
          }
        }
      } else {
        // Ohne Indizes: alle Vertices als Dreiecksliste
        for (var v = 0; v + 2 < unit.vertexCount; v += 3) {
          indices.push(vertexBase + v, vertexBase + v + 1, vertexBase + v + 2);
        }
      }
      vertexBase += unit.vertexCount;
    }

    if (dropped > 0) recorder.droppedTriangles = dropped;
    if (indices.length < 3) return null;

    return {
      v: 2,
      name: (document.title || 'Extracted').substring(0, 80),
      positions: Array.prototype.slice.call(positions),
      normals: normals ? Array.prototype.slice.call(normals) : undefined,
      uvs: uvs ? Array.prototype.slice.call(uvs) : undefined,
      uvs2: uvs2 ? Array.prototype.slice.call(uvs2) : undefined,
      colors: colors ? Array.prototype.slice.call(colors) : undefined,
      tangents: tangents ? Array.prototype.slice.call(tangents) : undefined,
      indices: indices,
      doubleSided: true,
      source: 'webgl-buffer',
      meshCount: read.length,
      droppedTriangles: dropped,
      drawCount: recorder.drawCount
    };
  }

  function buildPayload() {
    // --- Weg 1: Zeichen-Einheiten (mehrere Meshes) ---
    // Greift, wenn die Seite ein Attribut-Layout setzt und zeichnet — also
    // praktisch immer. Der alte Weg unten kennt nur *einen* Puffer und
    // liefert bei mehreren Meshes nur das letzte.
    var units = null;
    try {
      units = splitUnits();
    } catch (e) { units = null; }
    if (units && units.length > 0) {
      var merged = mergeUnits(units);
      if (merged) return merged;
    }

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
      // Typ aus drawElements, sonst aus der Puffergroesse ableiten.
      // (Siehe indexValues: Raten ueber den Maximalwert ist gescheitert.)
      var read = indexValues(ib, recorder.indexType);
      indices = read.values;
      // Indizes auf gueltigen Bereich begrenzen — **dreiecksweise**.
      //
      // Der Befund: Hier stand
      //   indices = indices.filter(function (v) { return v < vertexCount; });
      // Ein einziges ungueltiges Index entfernt nur dieses eine Element und
      // zieht damit **alle folgenden** eine Position nach vorn. Aus
      //   [0,1,2, 3,999,5, 6,7,8]
      // wird
      //   [0,1,2, 3,5,6, 7,8,9]
      // — die Dreiecke 2 und 3 zeigen danach auf falsche Vertices, und das
      // Ergebnis ist eine verschobene, verbogene Oberflaeche. Kein Fehler,
      // keine Meldung. Ein Dreieck ist die Einheit: Ist eines ungueltig,
      // faellt es ganz weg, die anderen bleiben unveraendert.
      if (indices) {
        var kept = [];
        var dropped = 0;
        for (var t = 0; t + 2 < indices.length; t += 3) {
          var a0 = indices[t], a1 = indices[t + 1], a2 = indices[t + 2];
          if (a0 < vertexCount && a1 < vertexCount && a2 < vertexCount) {
            kept.push(a0, a1, a2);
          } else {
            dropped++;
          }
        }
        indices = kept.length >= 3 ? kept : null;
        if (dropped > 0) recorder.droppedTriangles = dropped;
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
