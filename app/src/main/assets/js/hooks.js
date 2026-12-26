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

  // Heuristik: Der PFAD enthält ein Modell-Segment (z. B. /models/, /mesh/).
  //
  // Kapitel 140: Hier stand ein Regex auf der GANZEN URL, Schema und Domain
  // eingeschlossen. Mit "3d" darin traf das jede Domain mit den Zeichen "3d":
  // cdn.3dsecure.io, www.3dhubs.com, x.com/v3d/api. Die Domain sagt nichts
  // darüber, was der Pfad ausliefert.
  //
  // Dieselbe Verengung steht in ModelDetector.kt; gemessen ist sie eine reine
  // Verengung (0 von 726 Kombinationen meldet mehr als vorher), und die
  // beiden Fälle, für die die Heuristik gedacht ist, bleiben erhalten:
  // /api/asset/7f3a und /models/abc123.
  var MODEL_PATH_SEGMENTS = {
    model: 1, models: 1, mesh: 1, meshes: 1, asset: 1, assets: 1,
    '3d': 1, geometry: 1, scene: 1, scenes: 1
  };

  function looksLikeModelPath(url) {
    if (!url) return false;
    var clean = stripQuery(url);
    var ohneSchema = clean.indexOf('://') >= 0 ? clean.split('://')[1] : clean;
    var pfad = ohneSchema.indexOf('/') >= 0 ? ohneSchema.slice(ohneSchema.indexOf('/')) : '';
    if (!pfad) return false;
    var teile = pfad.split('/');
    for (var i = 0; i < teile.length; i++) {
      if (teile[i] && MODEL_PATH_SEGMENTS[teile[i]] === 1) return true;
    }
    return false;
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
    // Laenge plus die ersten 24 Bytes war keine Inhalts-Signatur: GLBs mit
    // gleichem Header und gleicher Groesse kollidierten, auch wenn der Rest
    // verschieden war. Zwei unabhaengige 32-Bit-Hashes ueber den gesamten
    // Inhalt halten den Schluessel klein, ohne den Modell-Buffer zu kopieren.
    var view = new Uint8Array(buffer);
    var hashA = 0x811c9dc5;
    var hashB = 0x9e3779b9;
    for (var i = 0; i < view.length; i++) {
      hashA = Math.imul(hashA ^ view[i], 0x01000193);
      hashB = Math.imul(hashB ^ view[i], 0x5bd1e995);
    }
    return buffer.byteLength + ':' + (hashA >>> 0).toString(16) + ':' +
      (hashB >>> 0).toString(16);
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
  var CFG = window.__THREED_CONFIG__ || {};
  if (CFG.webGlBuffers === false) return;
  if (window.__THREED_GL_RECORDER_INSTALLED__) return;
  window.__THREED_GL_RECORDER_INSTALLED__ = true;

  var MAX_PAYLOAD_BYTES = 24 * 1024 * 1024;   // 24 MB Rohdaten
  var MAX_BUFFERS = 64;
  // Obergrenze fuer die GEZAEHLTEN Instanzen, nicht fuer den Speicher.
  //
  // Der Befund (Kapitel 99): Hier stand "Instanzierte Zeichenaufrufe koennen
  // sehr viel mehr Puffer erzeugen (eine Matrix je Instanz). Eigenes,
  // hoeheres Limit". Das stimmt nicht — `recordInstanced` legt je Instanz
  // nichts an: ein Attribut am Aufruf, sonst nur Zahlen. Das Limit schuetzt
  // also keinen Speicher, es DECKELT EINE MELDUNG: 1000 gezeichnete
  // Instanzen wurden als 512 gemeldet, die restlichen 488 still verschluckt.
  //
  // Die Grenze bleibt, aber sie luegt nicht mehr: `instanceOverflow` merkt
  // sich, wie viele nicht mehr in die Zahl passten. Eine gekappte Zahl ohne
  // Hinweis ist genau der Fehler aus Kapitel 96.
  var MAX_INSTANCES = 512;

  // WebGL-Konstanten. Als Zahlen, weil sie in jeder Implementierung gleich
  // sind (Spec, Tabelle 6.1) — und weil die Pruefung des Indextyps sie
  // braucht, bevor irgendein Kontext existiert.
  var GL_ARRAY_BUFFER = 34962;
  var GL_ELEMENT_ARRAY_BUFFER = 34963;
  var GL_FLOAT = 5126;
  var GL_BYTE = 5120;
  var GL_UNSIGNED_BYTE = 5121;
  var GL_SHORT = 5122;
  var GL_UNSIGNED_SHORT = 5123;
  var GL_UNSIGNED_INT = 5125;
  var GL_HALF_FLOAT = 5131;
  var GL_INT = 5124;

  // ------------------------------------------------------------------
  // Attribut-Typen: Breite und Deutung.
  //
  // Der Befund: Die Rekonstruktion kannte nur FLOAT sowie UNSIGNED_BYTE und
  // UNSIGNED_SHORT. `typeSize` lautete fuer JEDEN anderen Typ 4 (FLOAT),
  // und `readUnit` verwarf Attribute, deren Typ nicht FLOAT war. Quantisierte
  // Geometrie — SHORT-Normalen, HALF_FLOAT-UVs, wie sie Kompressoren und
  // mobile Engines standardmaessig schreiben — kam damit entweder gar nicht
  // an oder als Byte-Salat: Ein half ist 2 Byte breit und wurde als Float32
  // gelesen, also stand jeder zweite Vertex auf einem halben Wert.
  //
  // Die Wahrheit steht in der WebGL-Spec (Tabelle 6.1 fuer Typen, Abschnitt
  // 5.4.2 fuer die Normalisierung) und wird hier vollstaendig abgebildet.
  // `normalized` sagt, ob der ganzzahlige Wertebereich auf [-1,1] (mit
  // Vorzeichen) bzw. [0,1] (ohne) abzubilden ist. Fehlt die Angabe, wird
  // sie NICHT geraten: Ganzzahlige Typen ohne normalized bleiben roh
  // gelesen — das ist die treue Uebertragung, nicht die huebschere.
  // ------------------------------------------------------------------
  var ATTRIB_TYPES = {};
  ATTRIB_TYPES[GL_BYTE] = { bytes: 1, int: true, signed: true };
  ATTRIB_TYPES[GL_UNSIGNED_BYTE] = { bytes: 1, int: true, signed: false };
  ATTRIB_TYPES[GL_SHORT] = { bytes: 2, int: true, signed: true };
  ATTRIB_TYPES[GL_UNSIGNED_SHORT] = { bytes: 2, int: true, signed: false };
  ATTRIB_TYPES[GL_INT] = { bytes: 4, int: true, signed: true };
  ATTRIB_TYPES[GL_UNSIGNED_INT] = { bytes: 4, int: true, signed: false };
  ATTRIB_TYPES[GL_HALF_FLOAT] = { bytes: 2, int: false, signed: true, half: true };
  ATTRIB_TYPES[GL_FLOAT] = { bytes: 4, int: false, signed: true };

  function typeInfo(type) {
    return ATTRIB_TYPES[type] || null;
  }

  /** liest ein IEEE-754-half (2 Byte) als Zahl. */
  function readHalf(view, at) {
    var h = view.getUint16(at, true);
    var sign = (h & 0x8000) ? -1 : 1;
    var exp = (h >> 10) & 0x1f;
    var frac = h & 0x03ff;
    if (exp === 0) return sign * Math.pow(2, -14) * (frac / 1024);
    if (exp === 0x1f) return frac ? NaN : sign * Infinity;
    return sign * Math.pow(2, exp - 15) * (1 + frac / 1024);
  }

  var recorded = [];          // {buffer, data, target, usage}
  var recorder = {
    maxBytes: MAX_PAYLOAD_BYTES,
    oversize: false,
    // Verworfene Bytes wegen der Groessengrenze.
    //
    // Der Befund: `oversize` wurde nur gemeldet, wenn GAR KEIN Puffer
    // durchkam (`recorded.length === 0`). Ueberschritt die Szene die
    // Grenze nur teilweise, entstand ein Modell mit fehlenden Teilen, das
    // wie ein vollstaendiges aussah. Gemessen: erster Puffer klein und
    // gezeichnet, zweiter 25 MB verworfen -> Status 'payload-sent',
    // kein Feld im Payload, das den Verlust nennt.
    droppedBytes: 0,
    // Komprimierte Textur-Uploads (ETC2, ASTC, S3TC).
    //
    // Der Befund: `compressedTexImage2D` wurde gar nicht angehaengt. Die
    // Dokumentation behauptete, solche Uploads wuerden ueber
    // `textureBlocked` gemeldet — gemessen: der Hook existierte nicht, der
    // Zaehler blieb leer. Ein Viewer mit ASTC-Texturen lieferte ein Modell
    // ohne Textur und ohne Grund.
    //
    // Dekodieren ist keine Option: Die Bytes sind GPU-Kompression, ein
    // Dekoder waere eine eigene Bibliothek (gegen die Leitplanke "keine
    // externen Abhaengigkeiten"). glTF kennt diese Formate nur ueber
    // KHR_texture_basisu (Basis Universal), das ist ein anderes Format.
    // Also: erkennen und melden.
    compressedTextures: 0,
    drawCount: 0,
    // Derselbe Zeichenaufruf mehrfach (Schattenpass, Spiegelung, Reflexion).
    //
    // Der Befund (Kapitel 98): Ein Viewer mit Schattenpass zeichnet jedes
    // Mesh zweimal — einmal fuers Bild, einmal fuer die Schattenkarte. Beide
    // Aufrufe haben denselben Positionspuffer, dieselbe Modellmatrix, denselben
    // Indexpuffer und dieselbe Laenge; sie unterscheiden sich nur im Shader.
    // `splitUnits` fasst sie darum als Materialgruppen EINES Meshes zusammen
    // und haengt die Indizes zweimal an. Gemessen: ein Dreieck, dreimal
    // gezeichnet -> indices [0,1,2,0,1,2,0,1,2] bei DREI Vertices. Drei
    // deckungsgleiche Flaechen: Z-Fighting, dreifache Groesse, und niemand
    // sagt etwas.
    //
    // Materialgruppen eines Meshes haben VERSCHIEDENE Offsets (je Gruppe ein
    // Abschnitt im Indexpuffer) — sie werden nicht gezaehlt.
    repeatedDraws: 0,
    // Gezeichnete Instanzen, die nicht mehr in `instanceCount` passten
    // (siehe MAX_INSTANCES). Ohne dieses Feld waere die gekappte Zahl eine
    // stille Falschaussage.
    instanceOverflow: 0,
    // Bytes, die an der ANZAHL-Grenze (MAX_BUFFERS) verloren gingen —
    // getrennt von `droppedBytes` (Byte-Grenze), siehe oben.
    countLimitBytes: 0,
    // Welche ATTRIBUTARTEN verworfen wurden — je Art hoechstens einmal.
    //
    // Der Befund (Kapitel 95): `droppedAttributes` zaehlt VORKOMMNISSE, der
    // Meldungstext nennt aber ARTEN ("Texturkoordinaten, Normalen oder
    // Farben"). Gemessen: ein NaN in einer einzigen Normale ergab 1, zwei
    // Einheiten mit je einer NaN-Normale ergaben 2 — und "zwei Arten von
    // Zusatzangaben" war gelogen, es war eine Art in zwei Einheiten. Noch
    // schlimmer: Normale UND UV mit NaN ergaben ebenfalls 1 (der NaN-Zweig
    // zaehlt je Einheit nur einmal, egal wie viele Attribute betroffen sind).
    //
    // Dieses Objekt zaehlt die Arten. `droppedAttributes` bleibt die Summe
    // der Vorkommnisse — beide Zahlen sind wahr, sie beantworten
    // verschiedene Fragen.
    droppedKinds: {}
  };
  window.__THREED_GL_RECORDER__ = recorder;

  /**
   * Merkt sich, dass eine ATTRIBUTART verworfen wurde.
   *
   * Die Arten sind genau die, die der Meldungstext nennt (Normalen,
   * Texturkoordinaten, Farben) plus die beiden, die der Text nicht nennt und
   * darum auch nie behaupten darf: Tangenten und die zweite UV-Ebene.
   *
   * Getrennt von `droppedAttributes` gefuehrt, weil dieser Zaehler die ART
   * nur einmal zaehlt: Zwei Einheiten mit derselben kaputten Normale sind
   * ein Grund, nicht zwei.
   */
  function markDropped(kind) {
    if (!kind) return;
    if (!recorder.droppedKinds) recorder.droppedKinds = {};
    recorder.droppedKinds[kind] = true;
  }

  /**
   * Welche Art ein NaN-Layout ist — an seiner Breite erkannt.
   *
   * Die Zuordnung ist nicht in jedem Fall eindeutig: Ein VEC3 mit NaN ist
   * entweder Normale oder RGB-Farbe, ein VEC4 Farbe oder Tangente. Beide
   * landen unter 'farben' bzw. 'farben-oder-tangenten'? Nein — eine falsche
   * Behauptung waere schlimmer als eine vorsichtige: VEC3/VEC4 heisst
   * 'normalen-oder-farben' und wird im Text als moegliche Farbe genannt.
   * Der Text nennt ohnehin alle Arten; entscheidend ist, dass eine
   * unbekannte Breite NICHT still bleibt.
   */
  function nonFiniteKind(layout) {
    if (!layout) return null;
    if (layout.size === 2) return 'texturkoordinaten';
    if (layout.size === 3) return 'normalen';
    if (layout.size === 4) return 'farben';
    return 'unbekannt';
  }

  /** Wie viele verschiedene Attributarten verworfen wurden. */
  function droppedKindCount() {
    var kinds = recorder.droppedKinds;
    if (!kinds) return 0;
    var n = 0;
    for (var k in kinds) {
      if (Object.prototype.hasOwnProperty.call(kinds, k) && kinds[k]) n++;
    }
    return n;
  }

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
  /**
   * Textur aus einer Bildquelle (ImageBitmap, Canvas, Image).
   *
   * Warum ein 2D-Canvas: Aus einem ImageBitmap kommt man ohne
   * `createImageBitmap`-Optionen nicht an die Bytes, und ein Image kann aus
   * einer anderen Quelle stammen. `drawImage` auf ein 2D-Canvas ist der
   * einzige Weg, der fuer alle drei Quellen gleich funktioniert — und er
   * liefert genau die Pixel, die die GPU hochgeladen bekommt.
   *
   * Die Rueckgewinnung ist asynchron (drawImage wartet auf das Laden eines
   * Image). Deshalb wird die Textur erst **nach** dem Frame gesetzt; der
   * Export fragt sie beim Zusammenbau ab und wartet einen Tick, falls sie
   * noch fehlt.
   */
  var pendingTextures = 0;

  // WebGL-Konstanten an den ANFANG, nicht in den Hook-Block.
  //
  // Der Befund: `GL_TEXTURE_2D`, `GL_RGBA`, `GL_UNSIGNED_BYTE` und
  // `GL_UNPACK_FLIP_Y_WEBGL` standen rund 450 Zeilen weiter unten, innerhalb
  // der Textur-Hooks. `captureImageSource` benutzt `GL_RGBA` aber schon
  // vorher. Wegen `var`-Hoisting ist die Variable dann `undefined` — kein
  // Fehler, kein Wurf, nur ein Vergleich, der nie stimmt:
  //
  //   if (format !== undefined && format !== GL_RGBA && format !== 6407)
  //     return;
  //
  // Bei format = 6408 (RGBA) ist `6408 !== undefined` wahr und
  // `6408 !== 6407` auch — also kehrte JEDE Bildquelle hier um. Gemessen:
  // texImage2D(TEXTURE_2D, 0, RGBA, RGBA, UNSIGNED_BYTE, bild) erzeugte
  // kein Canvas, setzte kein `textureCaptured`, und auch der CORS-Fall
  // (`textureBlocked`) wurde nie erreicht.
  var GL_TEXTURE_2D = 3553;
  var GL_RGBA = 6408;
  var GL_UNSIGNED_BYTE = 5121;
  var GL_UNPACK_FLIP_Y_WEBGL = 37440;

  /**
   * Die erfasste Basistextur: { width, height, bytes, source, flipped }.
   *
   * Auf Funktionsebene, nicht je Kontext: Der Export baut **ein** GLB, und
   * das hat genau eine Basisfarbe. Zwei Kontexte (etwa Vorschau-Canvas und
   * Haupt-Canvas) wuerden sonst gegeneinander antreten.
   */
  var capturedTexture = null;

  /**
   * Merkt sich die erste Textur.
   *
   * Der Befund: Diese Funktion stand INNERHALB von `installOn(gl)` —
   * `captureImageSource` steht aber AUSSERHALB und rief sie auf. Ein
   * `ReferenceError: rememberTexture is not defined`, jedes Mal, bei jedem
   * Bild-Upload. Der umgebende `try/catch` fing ihn ab und tat nichts:
   * kein Fehler, keine Meldung, keine Textur.
   *
   * Die Pixel- und Teil-Upload-Wege lagen innerhalb von `installOn` und
   * funktionierten deshalb — nur der Weg ueber HTMLImageElement,
   * ImageBitmap und Canvas nicht. Also genau der Weg, den die meisten
   * Viewer nehmen.
   */
  function rememberTexture(info) {
    if (!info) return;
    // Die erste Textur gewinnt: Sie ist in praktisch allen Engines die
    // Basisfarbe (Textur 0) des ersten Materials. Spaetere sind
    // Normal-/Roughness-Maps; sie gehoeren nicht in dasselbe Feld, und
    // ein Ersetzen wuerde die Basisfarbe durch eine Normal Map ersetzen.
    if (capturedTexture) return;
    capturedTexture = info;
    recorder.textureCaptured = true;
  }

  /**
   * Die zuletzt gebundene Modellmatrix (16 Zahlen, spaltenweise wie in
   * WebGL) oder null. Sie gilt fuer den naechsten Zeichenaufruf; mehrere
   * Meshes mit eigener Matrix hinterlassen also nur die letzte. Das ist
   * eine bewusste Grenze: Die Zuordnung Matrix→Mesh braeuchte den
   * Zeichenaufruf, und der kommt erst danach. Wer es genauer will, muesste
   * den Zustand je Draw-Call sichern — dann aber die Matrix in
   * `recordDraw` mitnehmen, nicht hier.
   */
  var capturedModelMatrix = null;

  function captureImageSource(source, format) {
    try {
      if (capturedTexture) return;
      // Nur 2D-Texturen mit RGBA: Andere Formate wuerden beim Zuruecklesen
      // umgedeutet, und das waere geraten, nicht gemessen.
      if (format !== undefined && format !== GL_RGBA && format !== 6407) return;
      var width = source.width || source.videoWidth || 0;
      var height = source.height || source.videoHeight || 0;
      if (!width || !height) return;   // noch nicht geladen — das Bild
                                      // meldet sich beim naechsten Upload
      var maxSide = 2048;
      var scale = Math.min(1, maxSide / Math.max(width, height));
      var w = Math.max(1, Math.round(width * scale));
      var h = Math.max(1, Math.round(height * scale));

      pendingTextures++;
      var canvas = document.createElement('canvas');
      canvas.width = w;
      canvas.height = h;
      var ctx = canvas.getContext('2d');
      if (!ctx) { pendingTextures--; return; }
      // FLIP_Y: Das Canvas zeichnet mit Zeile 0 oben. Ist FLIP_Y gesetzt,
      // liegt die erste Zeile im GPU-Puffer unten — also wird hier
      // gespiegelt, damit die gespeicherten Bytes dieselbe Lage haben.
      if (gl4Flip()) {
        ctx.translate(0, h);
        ctx.scale(1, -1);
      }
      ctx.drawImage(source, 0, 0, w, h);
      var imageData;
      try {
        imageData = ctx.getImageData(0, 0, w, h);
      } catch (e) {
        // Tainted canvas (Bild von einer anderen Domain ohne CORS): Die
        // Bytes sind aus Sicherheitsgruenden nicht lesbar. Das ist eine
        // harte Grenze des Browsers, keine Luecke bei uns.
        recorder.textureBlocked = true;
        pendingTextures--;
        return;
      }
      rememberTexture({
        width: w, height: h,
        bytes: new Uint8Array(imageData.data.buffer),
        source: 'image', flipped: gl4Flip(), downscaled: scale < 1
      });
      pendingTextures--;
    } catch (e) {
      pendingTextures = Math.max(0, pendingTextures - 1);
    }
  }

  /** FLIP_Y des zuletzt benutzten Kontexts. */
  function gl4Flip() {
    return !!(recordingGl && recordingGl.__threedFlipY);
  }

  function resetRecording() {
    recorded.length = 0;
    attribBindings.length = 0;
    drawCalls.length = 0;
    recorder.indexType = 0;
    recorder.indexCount = 0;
    recorder.droppedTriangles = 0;
    recorder.repeatedDraws = 0;
    recorder.tooManyDraws = false;
    recorder.oversize = false;
    recorder.droppedBytes = 0;
    recorder.drawCount = 0;
    recorder.skippedDraws = 0;
    recorder.skippedPrimitives = 0;
    capturedTexture = null;
    capturedModelMatrix = null;
    pendingTextures = 0;
    recorder.textureCaptured = false;
    recorder.textureBlocked = false;
    recorder.compressedTextures = 0;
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

    if (recorded.length >= MAX_BUFFERS) {
      // Der Befund: Hier stand nur `return;`. Ein Puffer jenseits der
      // Grenze (64) verschwand ohne jede Spur — `droppedBytes` blieb 0,
      // `oversize` false. Gemessen: 70 Puffer angelegt, der gezeichnete
      // war der 70. und am Ende fehlte er, ohne dass irgendwo eine Zahl
      // stand. Nach der Maximalfidelity-Vorgabe darf kein Verlust still
      // sein; die Bytes gehoeren in dieselbe Meldung wie der Fall darunter.
      recorder.oversize = true;
      // Die Bytes der ANZAHL-Grenze gehoeren nicht in `droppedBytes`.
      //
      // Der Befund (Kapitel 100): Hier stand `droppedBytes += size`, und
      // `droppedBytes` speist die Meldung "Rund N MB Geometrie passten nicht
      // in einen Durchgang (Grenze 24 MB)". Gemessen: 200 Puffer mit je
      // 400 Byte (weit unter 24 MB, aber ueber der 64er-Grenze) ergaben
      // `droppedBuffers 138` und `droppedBytes 54442` = 54 KB. Der Nutzer
      // hoerte "Anzahlgrenze 64" UND "Rund 1 MB passten nicht (Grenze
      // 24 MB)" — zwei Meldungen, von denen die zweite eine Ursache nennt,
      // die nie gegriffen hat, und aus 54 KB ein MB macht.
      recorder.countLimitBytes = (recorder.countLimitBytes || 0) + size;
      recorder.droppedBuffers = (recorder.droppedBuffers || 0) + 1;
      return;
    }
    if (totalRecordedBytes() + size > MAX_PAYLOAD_BYTES) {
      recorder.oversize = true;
      recorder.droppedBytes = (recorder.droppedBytes || 0) + size;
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

  function recordDraw(kind, count, offset, type, mode) {
    if (!count) return;
    if (drawCalls.length >= MAX_DRAW_CALLS) {
      recorder.tooManyDraws = true;
      // Wie viele Aufrufe fielen weg? Das ist die Zahl, die der Nutzer
      // erfahren muss — "es fehlt etwas" ohne Zahl ist keine Auskunft.
      recorder.skippedDraws = (recorder.skippedDraws || 0) + 1;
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
        // `normalized` und `divisor` gehoeren zum Layout: Ohne die erste
        // Angabe wird quantisierte Geometrie falsch skaliert, ohne die
        // zweite wird ein Instanz-Attribut als Vertexattribut gelesen.
        // Vorher fielen beide hier heraus — die Rekonstruktion sah nur
        // Typ und Form und musste raten.
        normalized: !!b.normalized,
        divisor: b.divisor || 0,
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
      indexBuffer: ib,
      // Der Zeichenmodus (Dreiecke, Streifen, Fächer, Linien).
      //
      // Der Befund: Er wurde nirgends gespeichert. Ein TRIANGLE_STRIP mit
      // vier Indizes — laut Spec zwei Dreiecke — wurde als EINE Dreiecksliste
      // gelesen: [0,1,2]. Das zweite Dreieck fehlte, und bei Linien
      // (LINES, LINE_STRIP) entstand aus zwei Punkten ein "Dreieck", das
      // nie gezeichnet wurde.
      mode: mode || 0,
      // Der Indextyp gilt JE AUFRUF.
      //
      // Der Befund: Er stand nur global in `recorder.indexType`, also
      // zuletzt gesetzter Wert. Zeichnet ein Viewer ein grosses Mesh mit
      // UNSIGNED_INT und danach ein kleines mit UNSIGNED_SHORT, wurde der
      // U32-Puffer als U16 gelesen. Gemessen: Aus [0,1,2] (12 Byte) wurde
      // [0,0,1,0,2,0], geschnitten [0,0,1] — zwei Vertices, das Mesh fiel
      // ganz weg (meshCount 1 statt 2), ohne Meldung.
      indexType: type || 0,
      // Die Modellmatrix gilt **je Zeichenaufruf**: Viewer setzen sie
      // zwischen zwei Meshes neu. Sie hier einzufrieren ist der einzige
      // Zeitpunkt, an dem die Zuordnung Matrix→Mesh feststeht.
      modelMatrix: capturedModelMatrix ? capturedModelMatrix.slice() : null
    });
  }

  // Nur fuer Tests: Die Aufzeichnung einsehen, ohne sie zu veraendern.
  window.__THREED_DRAW_CALLS__ = drawCalls;

  /** Der Kontext, dessen Bindung fuer recordDraw gerade gilt. */
  var recordingGl = null;

  /**
   * Bis zu so viele Zeichenaufrufe werden unterschieden.
   *
   * Der Befund: Der Wert war 16. Eine Szene mit zwanzig Bauteilen — ein
   * Regal, ein Gebaeude mit Fenstern, ein Fahrzeug mit Raedern — verlor
   * damit vier Meshes, **ohne dass es jemand erfuhr**: `tooManyDraws` wurde
   * gesetzt, aber nie in den Payload geschrieben. Gemessen: 20 Meshes
   * gezeichnet, meshCount 16.
   *
   * Ein hoeheres Limit ist billig (je Aufruf werden nur Layout-Referenzen
   * gehalten, keine Bytes), aber es ist keine Loesung fuer unbegrenzte
   * Szenen. Deshalb beides: mehr Platz UND eine Meldung, wenn es nicht
   * reicht.
   */
  var MAX_DRAW_CALLS = 256;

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

    // Divisor je Attributindex: 0 = je Vertex, >0 = je Instanz.
    // Wird gebraucht, um Instanz-Attribute von Vertexdaten zu trennen.
    gl.__threedDivisors = gl.__threedDivisors || {};

    /**
     * vertexAttribDivisor — WebGL2, ohne Pendant in WebGL1.
     *
     * Der Befund: Der Aufruf wurde nicht mitgeschrieben. Ein instanziierter
     * Viewers zeichnet 7 Kopien eines Bauteils, von denen eine im
     * Vertexpuffer steht; die Positionen der anderen sechs liegen in einem
     * zweiten Puffer mit Divisor 1. Ohne die Angabe galt dieser Puffer als
     * Vertexattribut — und weil er kuerzer ist als die Vertexzahl, wurde er
     * verworfen. Ergebnis: eine Kopie statt sieben, ohne Meldung.
     */
    // ------------------------------------------------------------------
    // Vertex-Array-Objekte (VAOs).
    //
    // Der Befund: `createVertexArray`/`bindVertexArray` wurden nicht
    // abgefangen. Ein VAO speichert die Attribut-Bindungen, und WebGL2-
    // Engines setzen ihr Layout **einmal** in ein VAO und binden es je
    // Mesh nur noch. Der Kommentar am Aufzeichnungs-Abschnitt behauptete
    // schon "WebGL2: dasselbe fuer Vertex-Array-Objekte" — gemeint war
    // aber nur `vertexAttribIPointer`, das Attribut selbst. Das VAO fehlte.
    //
    // Folge: Bei mehreren Meshes mit je eigenem VAO beschreibt
    // `attribBindings` nur den Zustand des **zuletzt** gebundenen VAOs.
    // Die Zeichenaufrufe davor werden mit dem falschen Layout ausgewertet.
    //
    // Die Loesung ist billig, weil der Inhalt eines VAO nichts weiter ist
    // als eine Momentaufnahme der Attribut-Bindungen: Beim Binden wird der
    // Zustand gesichert und der Zielzustand wiederhergestellt.
    // ------------------------------------------------------------------
    var vaoBindings = new WeakMap();   // VAO -> gespeicherte Bindungen
    var origCreateVertexArray = gl.createVertexArray;
    var origBindVertexArray = gl.bindVertexArray;
    var origDeleteVertexArray = gl.deleteVertexArray;

    if (origBindVertexArray) {
      gl.bindVertexArray = function (vao) {
        try {
          // 1. Den Zustand des bisher gebundenen VAO sichern.
          var previous = gl.__threedCurrentVao;
          if (previous && vaoBindings.has(previous)) {
            vaoBindings.set(previous, attribBindings.slice());
          }
          // 2. Ziel-Zustand herstellen.
          if (vao && vaoBindings.has(vao)) {
            attribBindings = vaoBindings.get(vao).slice();
          } else if (vao) {
            // Neues VAO: Es bekommt seine Bindungen erst durch die
            // folgenden vertexAttribPointer-Aufrufe.
            attribBindings = [];
            vaoBindings.set(vao, []);
          } else {
            // bindVertexArray(null): zurueck zum Kontext-Zustand. Den
            // gibt es nicht mehr, wenn VAOs benutzt werden; mit einem
            // leeren Layout ist die Aussage "unbekannt" ehrlicher als
            // ein fremdes Layout zu behaupten.
            attribBindings = [];
          }
          gl.__threedCurrentVao = vao || null;
        } catch (e) { /* ignore */ }
        return origBindVertexArray.apply(gl, arguments);
      };
    }

    if (origCreateVertexArray) {
      gl.createVertexArray = function () {
        var vao = origCreateVertexArray.apply(gl, arguments);
        try {
          // Anlegen allein aendert NICHTS: Laut Spec wird das neue VAO
          // nicht gebunden. Hier stand anfangs ein Zustandswechsel — und
          // damit gingen die Bindungen des zuletzt benutzten VAO verloren,
          // sobald die Engine das naechste anlegte (gemessen: von zwei
          // Meshes kam nur das zweite an).
          vaoBindings.set(vao, []);
        } catch (e) { /* ignore */ }
        return vao;
      };
    }

    if (origDeleteVertexArray) {
      gl.deleteVertexArray = function (vao) {
        try { if (vao) vaoBindings.delete(vao); } catch (e) { /* ignore */ }
        return origDeleteVertexArray.apply(gl, arguments);
      };
    }

    // ------------------------------------------------------------------
    // Texturen (Strategie E, Ergaenzung).
    //
    // Der Befund: Der Rekonstruktionspfad kannte keine Texturen. Die
    // Kotlin-Seite liest `imageBase64`/`imageMime` aus dem Payload und
    // `GlbBuilder` bettet sie ein — der JS-Pfad fuellte diese Felder nie.
    // Gemessen: Der Payload enthielt nach `texImage2D` kein einziges
    // Texturfeld. Ein reiner Netzwerk-Sniff haette hier nichts, wenn die
    // Seite ihre Texturen nach der Entschluesselung direkt an die GPU gibt.
    //
    // Erfasst wird nur, was sich ohne Rendern auswerten laesst:
    //   - TypedArray / ArrayBufferView (RGBA-Bytes, Sofortfall)
    //   - ImageBitmap / HTMLCanvasElement / HTMLImageElement (asynchron)
    // Fuer Bildquellen wird `drawImage` auf ein 2D-Canvas benutzt — das ist
    // der einzige Weg, Pixeldaten zurueckzulesen, und er funktioniert fuer
    // alle drei Quellen gleich.
    //
    // Bewusst begrenzt: Eine erfasste Textur, max. 2048 px Kantenlaenge bei
    // der Rueckgewinnung von Bildquellen (mehr ist bei rekonstruierter
    // Geometrie selten sinnvoll und sprengt den WebView-Speicher).
    // ------------------------------------------------------------------
    // ------------------------------------------------------------------
    // Modell-Matrizen (uniformMatrix4fv).
    //
    // Der Befund: Eine Vertauschung wurde nie erfasst. Ein Viewer, der seine
    // Meshes ueber die Modellmatrix platziert — also praktisch jeder, der
    // Bauteile aus einem wiederverwendeten Puffer an verschiedene Stellen
    // setzt — lieferte alle Teile uebereinander am Ursprung. Gemessen: Eine
    // Verschiebung um x=5 im Uniform landete nicht im Payload; die
    // Positionen blieben (0,0,0),(1,0,0),(0,1,0).
    //
    // Die Zuordnung ist NICHT geraten: `getUniformLocation(program, name)`
    // enthaelt den Namen. Er wird am Location-Objekt gemerkt, und
    // `uniformMatrix4fv(location, ...)` schlaegt ihn dort nach. Damit ist
    // belegt, welche Matrix gebunden wurde — nicht geschlossen.
    //
    // Was hier NICHT passiert: eine Unterscheidung zwischen Modell- und
    // View-/Projektionsmatrix. Welche der vier Matrizen welche ist, steht
    // im Shader, und den liest niemand. Deshalb wird nur nach Namen
    // gesucht (model/Model/object/Object/u_model/...), und der letzte Wert
    // VOR einem Zeichenaufruf gilt. Alles andere bleibt unangetastet.
    // ------------------------------------------------------------------
    var MODELL_MATRIX_NAME = /^(u_?)?(model|object)(_?matrix|matrix_?[a-z0-9]*|^)$/i;

    function isModelMatrixName(name) {
      if (!name) return false;
      // Explizit die haeufigen Schreibweisen; ein zu breiter Treffer
      // (etwa "modelViewMatrix") wuerde die Kamera mitrechnen.
      if (/view|proj|camera/i.test(name)) return false;
      return /model|object|world/i.test(name) && /matrix|transform/i.test(name) ||
        /^u?model$/i.test(name);
    }

    var origGetUniformLocation = gl.getUniformLocation;
    if (origGetUniformLocation) {
      gl.getUniformLocation = function (program, name) {
        var loc = origGetUniformLocation.apply(gl, arguments);
        try {
          // Der Name wird am Location-Objekt gemerkt. Das ist ein
          // Host-Objekt; eine eigene Eigenschaft daran ist zulaessig.
          if (loc && typeof loc === 'object' && !(name in loc)) loc.__threedName = name;
        } catch (e) { /* ignore */ }
        return loc;
      };
    }

    var origUniformMatrix4fv = gl.uniformMatrix4fv;
    if (origUniformMatrix4fv) {
      gl.uniformMatrix4fv = function (location, transpose, value) {
        try {
          if (location && location.__threedName && isModelMatrixName(location.__threedName) &&
              value && value.length === 16) {
            // Kopie: Das Array darf der Aufrufer weiterbenutzen (die
            // meisten Engines schreiben in denselben Puffer).
            capturedModelMatrix = Array.prototype.slice.call(value);
            recorder.modelMatrixCaptured = true;
          }
        } catch (e) { /* ignore */ }
        return origUniformMatrix4fv.apply(gl, arguments);
      };
    }

    /** Wandelt Pixeldaten in RGBA-Bytes (immer 4 Byte je Pixel). */
    function rgbaFromPixels(data, width, height, format, type) {
      try {
        if (!data || !width || !height) return null;
        // Der haeufigste Fall: RGBA + UNSIGNED_BYTE als Ansicht.
        if (format === GL_RGBA && type === GL_UNSIGNED_BYTE) {
          if (data instanceof Uint8Array) return data;
          if (ArrayBuffer.isView(data)) {
            return new Uint8Array(data.buffer, data.byteOffset, data.byteLength);
          }
          return new Uint8Array(data);
        }
        return null;   // andere Formate: nicht umdeuten, sondern melden
      } catch (e) {
        return null;
      }
    }


    var origTexImage2D = gl.texImage2D;
    if (origTexImage2D) {
      gl.texImage2D = function () {
        try {
          var a = arguments;
          // Zwei Signaturen:
          //   texImage2D(target, level, internalformat, width, height, border, format, type, pixels)
          //   texImage2D(target, level, internalformat, format, type, source)
          if (a[0] === GL_TEXTURE_2D && a[1] === 0) {
            // Die beiden Signaturen unterscheiden sich in der ARGUMENTZAHL:
            //   texImage2D(target, level, internalformat, width, height,
            //              border, format, type, pixels)          -> 9
            //   texImage2D(target, level, internalformat, format,
            //              type, source)                          -> 6
            //
            // Der Befund: Hier stand `typeof a[3] === 'number' &&
            // typeof a[4] === 'number'`. Bei der kurzen Variante ist a[3]
            // aber das FORMAT (RGBA = 6408) und a[4] der TYP — beide
            // Zahlen. Also lief jeder Bild-Upload in den Pixelzweig, las
            // `a[8]` (undefined) und verwarf die Textur kommentarlos.
            // Gemessen: texImage2D(TEXTURE_2D, 0, RGBA, RGBA,
            // UNSIGNED_BYTE, bild) setzte kein `textureCaptured`.
            if (a.length >= 9) {
              var rgba = rgbaFromPixels(a[8], a[3], a[4], a[6], a[7]);
              if (rgba) {
                rememberTexture({
                  width: a[3], height: a[4], bytes: rgba,
                  source: 'pixels', flipped: !!gl.__threedFlipY
                });
              }
            } else if (a.length >= 6 && a[5]) {
              captureImageSource(a[5], a[3]);
            }
          }
        } catch (e) { /* ignore */ }
        return origTexImage2D.apply(gl, arguments);
      };
    }

    var origTexSubImage2D = gl.texSubImage2D;
    if (origTexSubImage2D) {
      gl.texSubImage2D = function () {
        try {
          var a = arguments;
          // Nur ein vollstaendiger Upload ohne Versatz ist als *die*
          // Textur brauchbar. Ein Teil-Update (xoffset/yoffset > 0) wuerde
          // sonst als ganze Textur gelten — ein Ausschnitt statt des Bildes.
          //
          // Signaturen:
          //   texSubImage2D(target, level, xoffset, yoffset, width, height,
          //                 format, type, pixels)
          //   texSubImage2D(target, level, xoffset, yoffset, format, type, source)
          //
          // Der Befund: Hier standen die Argumente um eins verschoben und
          // Format/Typ vertauscht — `rgbaFromPixels(a[9], ..., a[7], a[8])`.
          // `a[9]` gibt es nicht, also war `data` immer `undefined`, die
          // Funktion gab `null` zurueck und die Textur wurde nie erfasst.
          // Gemessen an einem vollstaendigen Upload (2x2, RGBA, x=y=0):
          // `textureCaptured` blieb leer, der Payload enthielt kein Bild.
          // Der Fehler konnte niemandem auffallen, weil beide Wege —
          // Teil-Update und Voll-Update — still nichts taten.
          if (a[0] === GL_TEXTURE_2D && a[1] === 0 && a[2] === 0 && a[3] === 0) {
            if (typeof a[4] === 'number' && typeof a[5] === 'number') {
              var rgba = rgbaFromPixels(a[8], a[4], a[5], a[6], a[7]);
              if (rgba) {
                rememberTexture({
                  width: a[4], height: a[5], bytes: rgba,
                  source: 'subimage', flipped: !!gl.__threedFlipY
                });
              }
            } else if (a[6]) {
              // Bildquelle: Breite steht in a[6], nicht in a[5].
              captureImageSource(a[6], a[6] && a[6].width);
            }
          }
        } catch (e) { /* ignore */ }
        return origTexSubImage2D.apply(gl, arguments);
      };
    }

    // Komprimierte Texturen: nur zaehlen, nicht dekodieren.
    //
    // Signaturen:
    //   compressedTexImage2D(target, level, internalformat, width, height,
    //                        border, data)
    //   compressedTexSubImage2D(target, level, xoffset, yoffset, width,
    //                           height, format, data)
    var origCompressedTexImage2D = gl.compressedTexImage2D;
    if (origCompressedTexImage2D) {
      gl.compressedTexImage2D = function () {
        try {
          var a = arguments;
          if (a[0] === GL_TEXTURE_2D) {
            recorder.compressedTextures = (recorder.compressedTextures || 0) + 1;
          }
        } catch (e) { /* ignore */ }
        return origCompressedTexImage2D.apply(gl, arguments);
      };
    }

    var origCompressedTexSubImage2D = gl.compressedTexSubImage2D;
    if (origCompressedTexSubImage2D) {
      gl.compressedTexSubImage2D = function () {
        try {
          if (arguments[0] === GL_TEXTURE_2D) {
            recorder.compressedTextures = (recorder.compressedTextures || 0) + 1;
          }
        } catch (e) { /* ignore */ }
        return origCompressedTexSubImage2D.apply(gl, arguments);
      };
    }

    // FLIP_Y ist ein Zustand, der die **Bedeutung** der Byte-Reihenfolge
    // aendert: Mit FLIP_Y steht die erste Zeile im Puffer unten. Wer das
    // ignoriert, bekommt ein kopfstehendes Modell — sichtbar, aber erst
    // nach dem Export, und dann ohne erkennbare Ursache.
    var origPixelStorei = gl.pixelStorei;
    if (origPixelStorei) {
      gl.pixelStorei = function (pname, param) {
        try {
          if (pname === GL_UNPACK_FLIP_Y_WEBGL) gl.__threedFlipY = !!param;
        } catch (e) { /* ignore */ }
        return origPixelStorei.apply(gl, arguments);
      };
    }

    var origDivisor = gl.vertexAttribDivisor;
    if (origDivisor) {
      gl.vertexAttribDivisor = function (index, divisor) {
        try {
          gl.__threedDivisors[index] = divisor || 0;
          if (attribBindings[index]) attribBindings[index].divisor = divisor || 0;
        } catch (e) { /* ignore */ }
        return origDivisor.apply(gl, arguments);
      };
    }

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
          } else if (data > 0) {
            // Die Groesse trotzdem merken: Ein spaeterer bufferSubData kann
            // den Puffer damit vollstaendig anlegen (siehe dort).
            var allocBuffer = (target === GL_ELEMENT_ARRAY_BUFFER)
              ? gl.__threedBoundElementBuffer
              : gl.__threedBoundBuffer;
            if (allocBuffer && !allocBuffer.__threedData) {
              allocBuffer.__threedByteSize = data;
            }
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
          var buffer = (target === GL_ELEMENT_ARRAY_BUFFER)
            ? gl.__threedBoundElementBuffer
            : gl.__threedBoundBuffer;
          var chunk = copyArrayBuffer(data);
          if (buffer && !buffer.__threedData && chunk) {
            // Der Befund: Ein Puffer, der mit `bufferData(target, size)`
            // nur der GROESSE nach angelegt und danach per bufferSubData
            // gefuellt wurde, hatte keine Bytes am Objekt. Der Zweig fiel
            // auf `remember(...)` und legte das ERSTE Teilstueck als
            // ganzen Puffer ab — bei Offset 0 also die Bytes von Vertex 0
            // an Position 0, danach wurde nie mehr geschrieben (der
            // Puffer hatte ja jetzt Daten). Gemessen:
            //   bufferData(36) + 3x bufferSubData(0|12|24) -> no-geometry
            // Bei offset 0 kam sogar ein falscher Vertex heraus, weil das
            // Teilstueck ohne Versatz abgelegt wurde.
            //
            // Jetzt wird der Puffer bei bekanntem `size` vollstaendig
            // angelegt (genullt, wie die Spezifikation es vorschreibt) und
            // das Teilstueck an seinen Offset geschrieben.
            var hint = buffer.__threedByteSize || 0;
            var need = (offset || 0) + chunk.byteLength;
            var total = Math.max(hint, need);
            if (total > 0) {
              var fresh = new ArrayBuffer(total);
              new Uint8Array(fresh).set(new Uint8Array(chunk), offset || 0);
              remember(gl, target, fresh, 0);
            }
          } else if (buffer && buffer.__threedData && chunk) {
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
            // `normalized` wird jetzt mitgeschrieben. Vorher fiel die Angabe
            // weg, und jeder ganzzahlige Typ wurde roh gelesen — eine
            // quantisierte Normale (SHORT, 32767 = 1.0) ergab damit
            // 32767 statt 1.
            normalized: !!normalized,
            stride: stride,
            offset: offset,
            divisor: (gl.__threedDivisors && gl.__threedDivisors[index]) || 0,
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
            // vertexAttribIPointer ist per Definition NICHT normalisiert
            // (Spec: keine Normalisierung fuer ganzzahlige Attribute).
            normalized: false,
            integer: true,
            stride: stride,
            offset: offset,
            divisor: (gl.__threedDivisors && gl.__threedDivisors[index]) || 0,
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
          recordDraw('elements', count, offset, type, mode);
        } catch (e) { /* ignore */ }
        recorder.drawCount++;
        return origDrawElements.apply(gl, arguments);
      };
    }
    if (origDrawArrays) {
      gl.drawArrays = function (mode, first, count) {
        try {
          recorder.indexType = 0;
          recordDraw('arrays', count, first || 0, 0, mode);
        } catch (e) { /* ignore */ }
        recorder.drawCount++;
        return origDrawArrays.apply(gl, arguments);
      };
    }

    // ------------------------------------------------------------------
    // Instanzierte Zeichenaufrufe (WebGL2 / ANGLE-Instancing).
    //
    // Der Befund: `drawElementsInstanced` und `drawArraysInstanced` wurden
    // gar nicht abgefangen. Gemessen an einer Attrappe, die wie ein
    // instanziierender Viewer zeichnet: `recorder.drawCount` blieb 0. Ein
    // Viewer, der seine Bauteile instanziert zeichnet — bei Vegetation,
    // Zaeunen, Gebaeuden, jeglicher Wiederholung der Normalfall — lieferte
    // damit **nichts**, und zwar ohne Fehlermeldung: Der Export lief,
    // `buildPayload` fand keine Zeichen-Einheiten und fiel auf den alten
    // Ein-Puffer-Weg zurueck.
    //
    // Instanzen werden als eigene Einheiten aufgenommen. Geometrisch ist
    // eine Instanz eine Kopie desselben Vertexbereichs; die Positionen der
    // weiteren Kopien stecken in Instanz-Attributen (divisor > 0), die
    // `readUnit` bewusst ueberspringt. Die Zahl der Aufrufe bleibt damit
    // ehrlich: Was in der Datei landet, sind die gezeichneten Vertexbereiche
    // — die Verschiebung je Instanz ist ohne Zugriff auf die Uniforms nicht
    // rekonstruierbar (siehe Kapitel 53.4). Gemeldet wird das.
    // ------------------------------------------------------------------
    function recordInstanced(kind, count, offset, type, instanceCount, mode) {
      if (!count) return;
      if (!instanceCount || instanceCount < 1) return;
      recordDraw(kind, count, offset, type, mode);
      // Vermerken, dass dieser Aufruf mehrfach gezeichnet wurde. Die Zahl
      // ist eine Aussage ueber die Szene, auch wenn wir die Kopien nicht
      // auseinanderhalten koennen.
      var last = drawCalls[drawCalls.length - 1];
      if (last) last.instances = instanceCount;
      recorder.instanceDraws = (recorder.instanceDraws || 0) + 1;
      recorder.instanceCount = (recorder.instanceCount || 0) +
        Math.min(instanceCount, MAX_INSTANCES);
      // Was nicht mehr in `instanceCount` passt, wird eigens vermerkt.
      if (instanceCount > MAX_INSTANCES) {
        recorder.instanceOverflow = (recorder.instanceOverflow || 0) +
          (instanceCount - MAX_INSTANCES);
      }
    }

    var origDrawElementsInstanced = gl.drawElementsInstanced;
    if (origDrawElementsInstanced) {
      gl.drawElementsInstanced = function (mode, count, type, offset, instanceCount) {
        try {
          recorder.indexType = type;
          recorder.indexCount = count;
          recordInstanced('elements', count, offset, type, instanceCount, mode);
        } catch (e) { /* ignore */ }
        recorder.drawCount++;
        return origDrawElementsInstanced.apply(gl, arguments);
      };
    }

    var origDrawArraysInstanced = gl.drawArraysInstanced;
    if (origDrawArraysInstanced) {
      gl.drawArraysInstanced = function (mode, first, count, instanceCount) {
        try {
          recorder.indexType = 0;
          recordInstanced('arrays', count, first || 0, 0, instanceCount, mode);
        } catch (e) { /* ignore */ }
        recorder.drawCount++;
        return origDrawArraysInstanced.apply(gl, arguments);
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

  // OffscreenCanvas im Hauptthread.
  //
  // Der Befund: Gepatcht wurde nur HTMLCanvasElement. Ein Viewer, der im
  // Hauptthread in ein OffscreenCanvas zeichnet (Hintergrund-Rendering,
  // Preview-Canvas, WebGL2-Standard bei neueren Engines), lief an der
  // Aufzeichnung vorbei. Gemessen: drawCount blieb 0.
  //
  // Was hier NICHT geht: ein OffscreenCanvas, der in einen Worker gegeben
  // wurde (`transferControlToOffscreen`). Der Worker hat einen eigenen
  // globalen Kontext; von hier ist er nicht erreichbar. Das bleibt eine
  // offene Grenze (Doku 53.8).
  try {
    if (typeof OffscreenCanvas !== 'undefined' && OffscreenCanvas.prototype &&
        OffscreenCanvas.prototype.getContext) {
      var origOffscreenGetContext = OffscreenCanvas.prototype.getContext;
      if (!origOffscreenGetContext.__threedPatched) {
        OffscreenCanvas.prototype.getContext = function (type) {
          var ctx = origOffscreenGetContext.apply(this, arguments);
          try {
            if (ctx && (type === 'webgl' || type === 'webgl2')) installOn(ctx);
          } catch (e) { /* ignore */ }
          return ctx;
        };
        OffscreenCanvas.prototype.getContext.__threedPatched = true;
      }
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
      var ausserhalb01 = 0;
      var stimmen = 0;
      for (var i = 0; i < total; i++) {
        var x = values[i * 3], y = values[i * 3 + 1], z = values[i * 3 + 2];
        var len = Math.sqrt(x * x + y * y + z * z);
        // Kapitel 134: Der Nullvektor enthaelt keine Information. Eine
        // degenerierte Normale ist (0,0,0) — als Farbe gelesen waere das
        // reines Schwarz, ein plausibler Farbwert. Er darf darum weder fuer
        // noch gegen "Normale" stimmen.
        if (len > 1e-6) {
          stimmen++;
          if (Math.abs(len - 1) <= UNIT_LENGTH_TOLERANCE_VEC3) unitCount++;
          if (x > 1 || y > 1 || z > 1) ausserhalb01++;
        }
        if (x < 0 || y < 0 || z < 0) negCount++;
      }
      if (stimmen === 0) return false;   // nur Nullvektoren: keine Normale
      // Ein Einheitsvektor fast immer — das ist das starke Merkmal.
      // Negative Anteile sind ein Zusatz: Eine flache Szene hat oft nur
      // Normalen nach oben (0,0,1), und die ist trotzdem eine Normale.
      // Kapitel 132: Die Toleranz war 0.05 — 7.4-mal weiter als die Grenze
      // des Validators (0.00674, ACCESSOR_VECTOR3_NON_UNIT). Dadurch fielen
      // Vertexfarben hinein, deren Laenge zufaellig nahe 1 liegt: gemessen
      // wurden (0.56,0.56,0.56) mit Laenge 0.9699, (0.57,...) 0.9873 und
      // (0.58,...) 1.0046 als NORMALE gelesen — vier von sechs Grautoenen.
      // Die Farbe war damit weg, und das Modell rechnete mit einer
      // Graustufe als Richtung.
      //
      // Mit der Validator-Grenze bleibt eine echte Diagonale
      // (0.7071,0,0.7071: Abstand 0.00001) eine Normale, waehrend ein
      // Grauton (0.6,0.6,0.6: Abstand 0.03923) eine Farbe bleibt.
      if (unitCount > stimmen * 0.8) return true;
      // Kein Einheitsvektor — dann entscheiden die Wertebereiche.
      //
      // Kapitel 132: Ein Wert ausserhalb [0,1] kann keine Vertexfarbe sein.
      // glTF schreibt COLOR_0 in [0,1], und ganzzahlige Farben werden auf
      // 0..1 normiert gelesen. Eine Normale der Laenge 1.008 — etwa
      // (1.008, 0, 0) — liegt mit einer Komponente > 1 ausserhalb. Ohne
      // diese Zeile fiel sie mit der engen Toleranz aus der
      // Einheitsvektor-Pruefung und wurde zur Farbe: `normals` fehlte
      // ganz, statt normiert zu werden (Kapitel 129).
      if (ausserhalb01 > stimmen * 0.2) return true;
      // Alles in [0,1] und kein Einheitsvektor: Farbe. Das trifft
      // (0.5,0.5,0.5), (0.6,0.6,0.6) und (0.65,0.65,0.65) — Grautoene, die
      // vorher als Normale gelesen wurden.
      return negCount > stimmen * 0.2;
    } catch (e) {
      return false;
    }
  }

  /**
   * Zaehlt Werte, die keine endliche Zahl sind (NaN, Infinity, -Infinity).
   *
   * Der Befund (Kapitel 93): `NaN` in einer Normale machte aus ihr eine
   * VERTEXFARBE. Der Grund liegt in `hasNormalShape`: `Math.sqrt(NaN)` ist
   * NaN, `Math.abs(NaN - 1) < 0.05` ist falsch, und `NaN < 0` ist ebenfalls
   * falsch — also „weder Einheitsvektor noch negativ", und damit fiel das
   * Layout in den Farbe-Zweig. Gemessen: Normale (0,0,1)x3 mit einem NaN
   * ergab `normals: -`, `colors: [0,0,1,1]` (Alpha aus der RGB-Erweiterung).
   * Das Modell bekommt eine gruene Vertexfarbe statt einer Normale.
   *
   * Geprueft wird VOR der Bedeutung, in `nonFiniteBroken`: Ein Attribut mit
   * unbrauchbaren Werten ist keine Normale, keine Farbe, keine Tangente und
   * keine UV-Ebene — es wird verworfen. Eine Pruefung in `hasNormalShape`
   * selbst war wirkungslos (in einer Gegenprobe nachgewiesen), weil der
   * Zuordnungszweig schon vorher verwirft.
   *
   * `NaN` ist der einzige Wert, der nicht gleich sich selbst ist; `Infinity`
   * bleibt Infinity. Beides wird hier gezaehlt.
   */
  /**
   * Hat dieses Layout unbrauchbare Werte in den ersten `size` Komponenten?
   *
   * Anders als `hasNormalShape` & Co. fragt diese Funktion nicht nach der
   * BEDEUTUNG, sondern nur nach der Brauchbarkeit — sie gilt fuer jedes
   * Attribut gleich.
   */
  function nonFiniteBroken(layout, size, vertexCount) {
    try {
      var values = readAttribute(layout, size, Math.min(vertexCount, 64));
      if (!values) return false;
      return nonFiniteCount(values) > 0;
    } catch (e) {
      return false;
    }
  }

  function nonFiniteCount(values) {
    if (!values) return 0;
    var n = 0;
    for (var i = 0; i < values.length; i++) {
      var v = values[i];
      if (v !== v || v === Infinity || v === -Infinity) n++;
    }
    return n;
  }

  /**
   * Bringt eine gelesene Normale auf Laenge 1 — und sagt, wie viele es nötig
   * hatten.
   *
   * Der Befund: `hasNormalShape` prueft eine STICHPROBE von 64 Vertices.
   * Ein Puffer, dessen erste 64 Werte Einheitsvektoren sind und dessen
   * restliche Werte (0,0,0) tragen, galt damit als Normale. Im Export
   * landeten dann 936 Nullvektoren von 1000 — der Khronos-Validator meldet
   * das als ACCESSOR_VECTOR3_NON_UNIT ("not of unit length: 0"), und die
   * Beleuchtung ist auf diesen Flaechen undefiniert: `dot(N, L) = 0`, also
   * schwarz oder flackernd.
   *
   * Die Stichprobe bleibt fuer die ENTSCHEIDUNG richtig (64 Werte genuegen,
   * um Normale von Farbe zu unterscheiden — mehr zu lesen kostete Zeit fuer
   * eine Frage, die fast immer eindeutig ist). Falsch war, den Rest
   * ungeprueft zu uebernehmen. Hier wird deshalb das bereits gelesene
   * Array vollstaendig durchgegangen: kein zusaetzlicher Lesevorgang,
   * nur eine Schleife.
   *
   * Normiert wird, nicht verworfen: Eine Normale, die nicht ganz die Laenge
   * 1 hat, beschreibt dieselbe Richtung. Sie wegzuwerfen hiesse, das ganze
   * Modell flach zu beleuchten — der schlimmere Fehler. Nur der Nullvektor
   * hat keine Richtung; dort bleibt nichts zu normieren.
   */
  /**
   * Toleranz des Khronos-Validators fuer die Laenge einer VEC3.
   *
   * Wörtlich aus `glTF-Validator/lib/src/errors.dart`:
   *   const unitLengthThresholdVec3 = 0.00674;
   * Der Wert ist "etwas groesser als der maximale Fehler aus
   * 8-Bit-Quantisierung" — also die Grenze, ab der der Validator eine
   * Normale als nicht-einheitslang meldet (ACCESSOR_VECTOR3_NON_UNIT).
   *
   * Diese App benutzt denselben Wert, statt einen eigenen zu erfinden: Eine
   * eigene Zahl ist entweder zu gross (Fehler rutschen durch) oder zu klein
   * (normiert Normalen, die niemand beanstandet haette).
   */
  var UNIT_LENGTH_TOLERANCE_VEC3 = 0.00674;

  /** Dasselbe fuer VEC4 — Tangenten (xyz + Vorzeichen). */
  var UNIT_LENGTH_TOLERANCE_VEC4 = 0.00769;

  /**
   * Wie weit die Laenge danebenliegen darf, damit ein VEC4 noch als
   * TANGENTE erkannt wird — bewusst grosszuegiger als der Schreibwert.
   *
   * Die beiden Zahlen haben verschiedene Aufgaben: Beim Schreiben muss die
   * Tangente der Anforderung des Validators genuegen (0.00769, sonst
   * ACCESSOR_VECTOR3_NON_UNIT). Beim Erkennen geht es nur um die Frage
   * "Tangente oder Farbe?" — und da ist die sichere Richtung, im Zweifel
   * eine Tangente anzunehmen: Wird eine Tangente als Farbe geschrieben,
   * wird das Modell bunt und die Normal Map falsch. Wird eine Farbe als
   * Tangente gelesen, wird sie normiert und landet als Tangente in der
   * Datei — falsch, aber sichtbar als Beleuchtungsfehler statt als
   * Farbverlust.
   *
   * Gemessen (Kapitel 130), Abstand der Laenge von 1:
   *   Tangente, float32-genau ......... 0.00001
   *   Tangente mit Rundungsrest ....... 0.01005
   *   Farbe (0.5, 0.5, 0.5, 1) ........ 0.13397   <- naechste Farbe
   *   Farbe (0.2, 0.4, 0.6, 1) ........ 0.25167
   *   Farbe (1, 1, 1, 1) .............. 0.73205
   * 0.05 liegt zwischen 0.01005 und 0.13397: Faktor 5 ueber dem einen,
   * Faktor 2.7 unter dem anderen.
   */
  var TANGENT_DETECT_TOLERANCE = 0.05;

  function normalizeNormals(values) {
    if (!values) return { values: values, schief: 0, nullen: 0 };
    var schief = 0;
    var nullen = 0;
    for (var i = 0; i + 2 < values.length; i += 3) {
      var x = values[i], y = values[i + 1], z = values[i + 2];
      if (x !== x || y !== y || z !== z) continue;   // NaN: anderswo gezaehlt
      var len = Math.sqrt(x * x + y * y + z * z);
      if (len === 0) { nullen++; continue; }
      // Die Schwelle ist die des Khronos-Validators, nicht eine eigene.
      //
      // Der Befund (Kapitel 129): Hier stand 0.01. Der Validator meldet
      // ACCESSOR_VECTOR3_NON_UNIT ab 0.00674 (unitLengthThresholdVec3 in
      // glTF-Validator/lib/src/errors.dart). Eine Normale der Laenge 1.008
      // galt damit als "gerade noch gut" und blieb stehen — die Datei ist
      // formal ungueltig, obwohl diese App sie gerade geprueft hat.
      // Gemessen: 0.0068, 0.0080 und 0.0099 lagen alle im Fehlerfenster.
      //
      // Eine ENGERE Schwelle ist die sichere Richtung: Sie normiert ein paar
      // mehr Normalen und kostet nichts — die Richtung bleibt dieselbe. Eine
      // weitere haette Fehler durchgelassen.
      if (Math.abs(len - 1) > UNIT_LENGTH_TOLERANCE_VEC3) {
        values[i] = x / len;
        values[i + 1] = y / len;
        values[i + 2] = z / len;
        schief++;
      }
    }
    return { values: values, schief: schief, nullen: nullen };
  }

  function hasTangentShape(layout, vertexCount) {
    try {
      // `vertexCount` wird hereingereicht, nicht aus `unit` gelesen: Die
      // Zahl entsteht erst in readUnit und steht am Einheit-Objekt nicht.
      // (Beim ersten Anlauf stand hier unit.vertexCount — undefined, und
      // die Erkennung lief nie.)
      var values = readAttribute(layout, 4, Math.min(vertexCount, 64));
      // Der Befund: Hier stand `values.length < 16` — also „mindestens vier
      // Vertices". Ein einzelnes Dreieck (drei Vertices, 12 Werte) fiel
      // damit durch die Tangens-Erkennung und landete im Farbe-Zweig:
      // Gemessen bei (-0.7, 0, 0.7, -1) je Vertex — 3 Vertices: keine
      // Tangente, colors gesetzt; 4 Vertices: Tangente da. Die 16 war eine
      // Pruefstands-Groesse (ein halbes Sample), keine Anforderung der
      // Geometrie. Zwei Vertices genuegen, um „w ist fast immer ±1" zu
      // sehen; darunter gibt es keine Verteilung.
      if (!values || values.length < 8) return false;
      var signCount = 0;
      var unitCount = 0;
      var total = values.length / 4;
      var stimmen = 0;
      for (var i = 0; i < total; i++) {
        var w = values[i * 4 + 3];
        var x = values[i * 4], y = values[i * 4 + 1], z = values[i * 4 + 2];
        var len = Math.sqrt(x * x + y * y + z * z);
        // Kapitel 137: Der Nullvektor (0,0,0,0) enthaelt keine Information und
        // darf weder fuer noch gegen "Tangente" stimmen — dieselbe
        // Ueberlegung wie Kapitel 134 (Normalen) und 135 (Gewichte). Er ist
        // ein Vertex ohne Tangente, kein Gegenbeispiel.
        if (len > 1e-6 || w !== 0) {
          stimmen++;
          if (Math.abs(Math.abs(w) - 1) < 1e-3) signCount++;
          if (Math.abs(len - 1) <= TANGENT_DETECT_TOLERANCE) unitCount++;
        }
      }
      if (stimmen === 0) return false;   // nur Nullvektoren: keine Tangente
      // Tangenten: w fast immer ±1, und xyz ist ein Einheitsvektor.
      //
      // Der Befund (Kapitel 130): Hier stand statt der Einheitslaenge
      // `negCount > total * 0.2` — "mindestens ein Fuenftel der Komponenten
      // ist negativ". Das ist keine Eigenschaft einer Tangente: glTF
      // schreibt einen Einheitsvektor vor, in welche Richtung er zeigt, ist
      // frei. Gemessen mit der gueltigen Tangente (0.6, 0.8, 0, 1):
      // tangents FEHLT, colors [0.6, 0.8, 0, 1] — das Modell wird gruenlich,
      // die Normal Map rechnet mit einer Farbe. Ebenso (1, 0, 0, 1) und
      // (0, 1, 0, 1).
      //
      // Die Regel war eine Verlegenheitsloesung: Ohne sie wurden Farben zu
      // Tangenten (9 Tests kippten). Der richtige Trenner war die Zahl, die
      // Kapitel 129 ohnehin eingefuehrt hat — die Laenge. Farben sind
      // praktisch nie Einheitsvektoren, Tangenten immer.
      return signCount > stimmen * 0.8 && unitCount > stimmen * 0.8;
    } catch (e) {
      return false;
    }
  }

  /**
   * Sieht das Layout wie Skinning-Gewichte aus (WEIGHTS_0)?
   *
   * Der Befund: Ein WEIGHTS_0 (1,0,0,0) — die häufigste Ruhepose — wurde als
   * Vertexfarbe gelesen: colors [1,0,0,0] x3, das Modell wird rot, und die
   * Gewichte fehlen. Gewichte erfüllen eine Eigenschaft, die keine Farbe
   * hat: Sie summieren sich **je Vertex zu 1** (glTF verlangt es, die GPU
   * nicht — aber jede Engine liefert es so). Gemessen an je drei Vertices:
   * (0.5,0.5,0,0) und (0.25,0.25,0.5,0) summieren zu 1, die Farben
   * (0.2,0.4,0.6,1) und (1,1,1,1) nicht.
   *
   * Grenze: Eine Farbe, deren vier Kanäle sich zu 1 summieren, ist von
   * Gewichten nicht zu unterscheiden. Deshalb entscheidet diese Form
   * zuletzt — Lage und normalized bleiben die stärkeren Kriterien.
   *
   * Der Befund (Kapitel 90): Die Summe allein reichte nicht. Eine echte
   * schwarze Vertexfarbe, als BYTE mit `normalized` gespeichert, ist nach
   * dem Einlesen (0,0,0,1) — und das summiert sich zu 1. Gemessen: colors
   * fehlte, skinningDropped 1. Das Modell verlor seine schwarzen
   * Vertexfarben und bekam stattdessen die Meldung, es sei für eine
   * Knochenanimation vorbereitet gewesen. Das ist die unangenehmste Sorte
   * Fehler: eine Meldung, die etwas erfindet.
   *
   * Der Befund (Kapitel 131): Hier stand zusätzlich
   * `multiCount > total * 0.8` — „mindestens 80 % der Vertices haben zwei
   * oder mehr aktive Kanäle". Der Absatz darüber behauptete das Gegenteil
   * („nur eine Farbe mit genau einem aktiven Kanal … wird noch als Gewicht
   * gelesen") — der Code tat es nicht.
   *
   * Die Bedingung ist keine Eigenschaft von Gewichten, sondern ihr
   * Gegenteil: glTF-Tutorial und -Spezifikation beschreiben den Normalfall
   * ausdrücklich als „If a vertex is tied to only a single bone, it will
   * still have four bone indices, but three of the weights will be 0." Das
   * offizielle Beispiel selbst enthält (1.00, 0.00, 0.0, 0.0).
   *
   * Gemessen, WEIGHTS_0 mit einem Knochen:
   *   (1,0,0,0) FLOAT ....... colors [1,0,0,0]  skinningDropped 0
   *   (0,0,0,1) FLOAT ....... colors [0,0,0,1]  skinningDropped 0
   *   UBYTE normalized 255 .. colors [1,0,0,0]  skinningDropped 0
   * Das Modell wird rot oder schwarz, und die Meldung behauptet, es sei
   * nichts verloren.
   *
   * Warum die Bedingung trotzdem nicht einfach wegfällt: Ohne sie wird die
   * schwarze Vertexfarbe aus Kapitel 90 (BYTE normalized (0,0,0,127) —
   * nach dem Einlesen (0,0,0,1), Summe 1) wieder zum Gewicht. Die
   * Unterscheidung leistet stattdessen die **Paar-Regel**: glTF verlangt
   * JOINTS_0 und WEIGHTS_0 immer zusammen — „When a node references a
   * skin, its mesh's primitives must contain JOINTS_0 and WEIGHTS_0".
   * Ein Gewicht ohne Knochen-Indizes ist keins.
   */
  function hasWeightShape(layout, vertexCount, hasJointSibling) {
    try {
      var values = readAttribute(layout, 4, Math.min(vertexCount, 64));
      if (!values || values.length < 8) return false;
      var total = values.length / 4;
      var sumCount = 0;
      var stimmen = 0;
      for (var i = 0; i < total; i++) {
        var a = values[i * 4], b = values[i * 4 + 1];
        var c = values[i * 4 + 2], d = values[i * 4 + 3];
        // Kapitel 135: Ein Vertex mit vier Gewichten 0 ist keine
        // Gegenstimme. glTF erlaubt ihn ausdruecklich — "a vertex whose
        // four weights are all zero is allowed" —, er ist nur an keinen
        // Knochen gebunden. Der Nullvektor sagt nichts darueber, ob das
        // Attribut Gewichte sind (dieselbe Ueberlegung wie Kapitel 134
        // fuer Normalen).
        if (a !== 0 || b !== 0 || c !== 0 || d !== 0) {
          stimmen++;
          if (Math.abs(a + b + c + d - 1) < 0.01) sumCount++;
        }
      }
      if (stimmen === 0) return false;   // nur Nullen: keine Gewichte
      // Kapitel 136: Hier stand zusaetzlich `negCount === 0` — ein einziges
      // negatives Gewicht machte das ganze Attribut zur Farbe.
      //
      // Gemessen, WEIGHTS_0 (1,0,0,0) + JOINTS_0, 60 Vertices:
      //   0 negativ            -> Knochen, skinningDropped 2
      //   1 Vertex negativ     -> colors JA, skinningDropped 0
      //   25% negativ (45/15)  -> colors JA, skinningDropped 0
      // Ein einzelner Ausreisser unter 60 kippte also 59 gueltige Gewichte
      // in eine Vertexfarbe — und die Meldung behauptete, nichts sei
      // verloren.
      //
      // Der Validator kennt den Fall (ACCESSOR_WEIGHTS_NEGATIVE, ein
      // Fehler), negative Gewichte kommen in echten Dateien also vor. Aber
      // eine ungueltige Datei aendert nicht, WAS ein Attribut ist: Es sind
      // Gewichte, nur falsche.
      //
      // Die Zeile war zudem neben den anderen Bedingungen ein Fremdkoerper:
      // `sumCount` und `stimmen` sind Mehrheiten, `negCount === 0` war ein
      // Veto ueber alle Werte. Sie trug keinen einzigen Test — die
      // Gegenprobe zeigt, dass negativ+Summe-1-Farben schon durch
      // `sumCount` ausgeschlossen werden (Summe 2.0 statt 1).
      return sumCount > stimmen * 0.8 && hasJointSibling === true;
    } catch (e) {
      return false;
    }
  }

  /**
   * Ist das Layout ein JOINTS_0?
   *
   * JOINTS_0 enthält Knochen-Indizes. Als Vertexfarbe gelesen wird daraus
   * eine schwarze Farbe (alle Indizes 0) — das Modell wird schwarz, ohne
   * dass etwas fehlt. Zwei Merkmale, die eine Farbe nie hat:
   *  - ganzzahliger Typ und **nicht** normalized. glTF verlangt für
   *    ganzzahlige COLOR_0 ausdrücklich `normalized: true`; JOINTS_0
   *    dagegen wird roh gelesen (sonst wäre der Index kein Index).
   *  - kleine, nicht-negative Ganzzahlen: Knochen-Indizes zählen von 0
   *    aufwärts, selten über ein paar Dutzend.
   * Gemessen: UBYTE VEC4 (0,0,0,0) an 8 wurde colors [0,0,0,0] x3.
   */
  function hasJointShape(layout, vertexCount, hatWeightKandidat) {
    try {
      // `isFloatBinding` prueft nur, ob der Typ BEKANNT ist — sie heisst
      // irrefuehrend. Gebraucht wird `int`.
      var info = typeInfo(layout.type);
      if (!info || !info.int) return false;          // JOINTS_0 ist immer ganzzahlig
      if (layout.normalized) return false;           // und nie normalized
      var values = readAttribute(layout, 4, Math.min(vertexCount, 64));
      if (!values || values.length < 8) return false;
      // Die Obergrenze haengt am Typ, nicht an einer geratenen Zahl.
      //
      // Der Befund (Kapitel 133): Hier stand `v > 64`. Ein Rig mit mehr als
      // 64 Knoechen — bei Figuren voellig normal — fiel damit durch die
      // Erkennung: Gemessen mit JOINTS_0 = (100,101,102,103) und WEIGHTS_0
      // daneben ergab sich colors [100,101,102,103] und skinningDropped 0.
      // Die Knochen-Indizes wurden als Vertexfarbe geschrieben, und die
      // Meldung behauptete, es sei nichts verloren.
      //
      // UNSIGNED_BYTE kann jeden Index bis 255 tragen — der Typ sagt, wie
      // weit der Wertebereich reicht, nicht wie gross das Modell ist.
      var maxIdx = info.bytes === 1 ? 255 : (info.bytes === 2 ? 65535 : 4294967295);
      for (var i = 0; i < values.length; i++) {
        var v = values[i];
        if (v < 0 || v > maxIdx || Math.abs(v - Math.round(v)) > 1e-3) return false;
      }
      // Kapitel 133: Ohne WEIGHTS_0 ist es kein JOINTS_0.
      //
      // Ein weiter Wertebereich allein macht ein VEC4 nicht zum
      // Knochen-Index: Eine UBYTE-Farbe (255,128,64,255) — ein normales
      // Orange — liegt ebenfalls in 0..255. Was sie unterscheidet, ist die
      // Paar-Regel aus Kapitel 131: glTF verlangt JOINTS_0 und WEIGHTS_0
      // immer zusammen. Gemessen: dieselbe Farbe bleibt ohne WEIGHTS eine
      // Farbe, waehrend (100,101,102,103) mit WEIGHTS als Knochen erkannt
      // wird.
      //
      // Ohne diese Bedingung wuerde die Grenze 255 jede UBYTE-Farbe zum
      // Knochen-Index machen — dieselbe Falle, nur in die andere Richtung.
      return hatWeightKandidat === true;
    } catch (e) {
      return false;
    }
  }

  function bindingFor(index) {
    var b = attribBindings[index];
    return b || null;
  }

  /**
   * Ist dieses Layout ein lesbares Vertex-Attribut?
   *
   * Vorher hiess die Frage "ist der Typ FLOAT?" — und damit fielen alle
   * quantisierten Attribute heraus (SHORT-Normalen, HALF_FLOAT-UVs,
   * BYTE-Farben), obwohl `readAttribute` sie seit der Typtabelle korrekt
   * lesen kann. Der Name bleib, die Bedeutung hat sich praezisiert:
   * "als float lesbar", nicht "als float gespeichert".
   */
  function isFloatBinding(b) {
    return !!b && typeInfo(b.type) !== null;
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
    return readAttributeFrom(binding, componentCount, count, 0);
  }

  /**
   * Wie `readAttribute`, aber ab einem Vertex-Versatz.
   *
   * Gebraucht fuer `drawArrays(first, count)`: Der Vertexbereich beginnt
   * bei `first`, nicht bei 0. Ohne diesen Versatz las das Modell die
   * falschen Vertices (siehe readUnit).
   */
  function readAttributeFrom(binding, componentCount, count, startVertex) {
    if (!binding || !binding.buffer || !binding.buffer.__threedData) return null;
    var data = binding.buffer.__threedData;
    var size = binding.size || componentCount;
    if (size !== componentCount) return null;

    // Der Typ entscheidet ueber Breite UND Deutung. Unbekannte Typen (und
    // es gibt in WebGL keine weiteren) werden abgelehnt, statt mit 4 Byte
    // FLOAT angenommen zu werden — falsch gelesene Bytes sind schlimmer als
    // ein fehlendes Attribut, weil sie nicht als Fehler auffallen.
    var info = typeInfo(binding.type);
    if (!info) return null;
    var typeSize = info.bytes;

    // stride 0 heisst laut Spec "tightly packed" — die Engine hat dann
    // KEINEN Stride uebergeben, und der Abstand ist size * typeSize. Das
    // ist nicht dasselbe wie "Stride absichtlich 0": Auch dann gilt
    // derselbe Wert, die Formel ist also in beiden Faellen richtig.
    var stride = binding.stride || (size * typeSize);
    var offset = (binding.offset || 0) + (startVertex || 0) * (binding.stride || (size * typeSize));
    var needed = offset + stride * (count - 1) + size * typeSize;
    if (needed > data.byteLength) return null;

    var out = new Float32Array(count * componentCount);
    var view = new DataView(data);
    var normalized = !!binding.normalized && info.int;

    // Normalisierungs-Faktoren gemaess Spec: vorzeichenbehaftet auf [-1,1]
    // mit Divisor (MAX+1) bzw. bei BYTE/SHORT faelschlich mit MAX — die
    // Spec sagt: c / (2^(b-1) - 1), und der Wert -1 ergibt genau -1.
    var denom = 1;
    if (normalized) {
      if (typeSize === 1) denom = info.signed ? 127 : 255;
      else if (typeSize === 2) denom = info.signed ? 32767 : 65535;
      else denom = info.signed ? 2147483647 : 4294967295;
    }

    for (var i = 0; i < count; i++) {
      var base = offset + i * stride;
      for (var c = 0; c < componentCount; c++) {
        var at = base + c * typeSize;
        out[i * componentCount + c] = readComponent(view, at, info, normalized, denom);
      }
    }
    return out;
  }

  /**
   * Ein Wert aus dem Puffer, in der Deutung, die WebGL ihm gibt.
   *
   * Ganzzahlige Typen ohne `normalized` bleiben roh: So liest auch die GPU.
   * Ein Attribut, das die Engine unnormalisiert an einen float-Shader gibt,
   * wird dort per Konvertierung zum Zahlenwert — genau das passiert hier.
   */
  function readComponent(view, at, info, normalized, denom) {
    if (info.half) return readHalf(view, at);
    if (info.bytes === 4 && !info.int) return view.getFloat32(at, true);
    if (info.bytes === 1) {
      var b = info.signed ? view.getInt8(at) : view.getUint8(at);
      return normalized ? b / denom : b;
    }
    if (info.bytes === 2) {
      var s = info.signed ? view.getInt16(at, true) : view.getUint16(at, true);
      return normalized ? s / denom : s;
    }
    var l = info.signed ? view.getInt32(at, true) : view.getUint32(at, true);
    return normalized ? l / denom : l;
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
   * Sieht dieser Zeichenaufruf wie ein Vollbild-Quad aus?
   *
   * Sechs Indizes (zwei Dreiecke) auf vier Vertices, deren xy-Koordinaten
   * genau [-1,-1] und [1,1] aufspannen — das ist die Signatur eines
   * Blit-Quads. Ein echtes Modell mit vier Vertices in genau dieser Lage
   * waere selbst flach und bildschirmfuellend; die Verwechslung ist dann
   * unschaedlich, weil beide dasselbe darstellen.
   */
  function isLikelyFullscreenQuad(posView, call) {
    try {
      var data = posView.buffer.__threedData;
      var stride = posView.stride || 12;
      var offset = posView.offset || 0;
      var count = Math.floor((data.byteLength - offset) / stride);
      if (count !== 4) return false;
      var view = new DataView(data);
      var minX = Infinity, maxX = -Infinity, minY = Infinity, maxY = -Infinity;
      for (var i = 0; i < 4; i++) {
        var at = offset + i * stride;
        var x = view.getFloat32(at, true);
        var y = view.getFloat32(at + 4, true);
        if (x < minX) minX = x; if (x > maxX) maxX = x;
        if (y < minY) minY = y; if (y > maxY) maxY = y;
      }
      // Toleranz: Ein Blit-Quad wird oft mit 0.9999 statt 1.0 gebaut.
      return Math.abs(minX + 1) < 0.01 && Math.abs(maxX - 1) < 0.01 &&
        Math.abs(minY + 1) < 0.01 && Math.abs(maxY - 1) < 0.01;
    } catch (e) {
      return false;
    }
  }

  /**
   * Sind zwei Modellmatrizen gleich? (Beide null gilt als gleich.)
   *
   * Zahlengleichheit mit kleiner Toleranz: Ein Viewer rechnet die Matrix
   * jeden Frame neu, und Float-Rundung wuerde sonst jede Materialgruppe
   * zu einem eigenen Mesh machen — ein Modell mit hundert Kopien.
   */
  function sameMatrix(a, b) {
    if (!a && !b) return true;
    if (!a || !b) return false;
    if (a.length !== b.length) return false;
    for (var i = 0; i < a.length; i++) {
      if (Math.abs(a[i] - b[i]) > 1e-5) return false;
    }
    return true;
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
        // Position darf quantisiert sein (HALF_FLOAT ist bei mobilen
        // Engines verbreitet); nur ein unbekannter Typ scheidet aus.
        if (lay.index === 0 && lay.size === 3 && typeInfo(lay.type) &&
            lay.divisor === 0 && lay.buffer && lay.buffer.__threedData) {
          posView = lay;
          break;
        }
      }
      if (!posView) continue;

      // Vollbild-Quad filtern.
      //
      // Der Befund: Ein Viewer mit Postprocessing zeichnet einen oder
      // mehrere Quads, die den ganzen Bildschirm abdecken (Bloom, Tonemap,
      // FXAA, Schatten-Blit). Sie liegen in einem eigenen Puffer mit Clip-
      // Koordinaten (-1..1) und vier Vertices — und landeten als "Mesh" im
      // Modell. Gemessen: Ein Wuerfel plus ein Postprocessing-Quad ergab
      // meshCount 2 und ein zusaetzliches flaches Quad zwischen -1 und 1,
      // das im Modell nichts zu suchen hat.
      //
      // Kriterium: GENAU vier Vertices, deren xy in [-1,1] liegt, und die
      // den Bereich [(-1,-1) .. (1,1)] aufspannen. Das ist die Form eines
      // Blit-Quads. Ein Modell mit vier Vertices in diesem Bereich ist
      // denkbar — dann ist das Quad aber ein flaches Modell, und der
      // Unterschied ist ohne Renderziel nicht zu treffen. Deshalb: nur
      // filtern, wenn der Puffer VIER Vertices hat (nicht mehr).
      if (call.count === 6 && call.kind === 'elements' &&
          isLikelyFullscreenQuad(posView, call)) {
        recorder.filteredQuads = (recorder.filteredQuads || 0) + 1;
        continue;
      }

      var unit = null;
      // Der Schluessel enthaelt die Modellmatrix.
      //
      // Der Befund: Hier stand nur Puffer + Stride, und der Kommentar
      // darunter behauptete "mehrere Zeichenaufrufe auf denselben Puffer
      // sind Materialgruppen eines Meshes und haben dieselbe Modellmatrix".
      // Das stimmt nicht immer: Ein Viewer kann denselben Puffer fuer
      // mehrere Bauteile an verschiedenen Stellen benutzen (eine Bank, drei
      // Mal aufgestellt). Gemessen: Zwei Dreiecke in einem Puffer, das
      // zweite mit y+10 — es blieb bei y=0, weil die Matrix des ersten
      // Aufrufs fuer beide galt.
      //
      // Materialgruppen *eines* Meshes haben tatsaechlich dieselbe Matrix;
      // sie werden durch den Schluessel weiterhin zusammengefasst.
      var callMatrix = call.modelMatrix || null;
      for (var u = 0; u < byPositions.length; u++) {
        if (byPositions[u].buffer === posView.buffer &&
            byPositions[u].stride === (posView.stride || 12) &&
            sameMatrix(byPositions[u].modelMatrix, callMatrix)) {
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
      // Nur Linien/Punkte in dieser Einheit? Dann ist sie kein Mesh.
      if (call.mode === 0 || call.mode === 1 || call.mode === 2 || call.mode === 3) {
        unit.nonTriangles = (unit.nonTriangles || 0) + 1;
      } else {
        unit.triangles = (unit.triangles || 0) + 1;
      }
      // Die Matrix steht schon im Schluessel (siehe oben); hier nur
      // uebernehmen, falls die Einheit noch keine hat.
      if (!unit.modelMatrix && callMatrix) unit.modelMatrix = callMatrix;
      // Jede Materialgruppe bringt ihren eigenen Indexpuffer und ihren
      // eigenen Typ mit. Der Befund: Hier stand nur `offset` und `count`,
      // und der Indexpuffer der Einheit war der erste — eine zweite
      // Materialgruppe mit eigenem Indexpuffer fiel damit still weg.
      // Ist dieser Aufruf eine Wiederholung? Gleicher Puffer, gleiche
      // Matrix, gleicher Indexpuffer, gleicher Offset, gleiche Laenge,
      // gleicher Modus — dann beschreibt er dieselben Dreiecke noch einmal.
      // Der Chunk wird trotzdem angehaengt; er ist nicht schaedlich (glTF
      // erlaubt doppelte Indizes), aber er ist eine Verschwendung, die der
      // Nutzer erfahren soll. Siehe `repeatedDraws`.
      var neuerChunk = {
        offset: call.offset || 0,
        count: call.count,
        indexBuffer: call.indexBuffer || null,
        indexType: call.indexType || 0,
        mode: call.mode || 0,
        kind: call.kind
      };
      for (var cu = 0; cu < unit.chunks.length; cu++) {
        var alt = unit.chunks[cu];
        if (alt.offset === neuerChunk.offset &&
            alt.count === neuerChunk.count &&
            alt.indexBuffer === neuerChunk.indexBuffer &&
            alt.indexType === neuerChunk.indexType &&
            alt.mode === neuerChunk.mode &&
            alt.kind === neuerChunk.kind) {
          recorder.repeatedDraws = (recorder.repeatedDraws || 0) + 1;
          break;
        }
      }
      unit.chunks.push(neuerChunk);
      if (!unit.indexBuffer && call.indexBuffer) unit.indexBuffer = call.indexBuffer;
    }

    // Einheiten, in denen nur Linien/Punkte gezeichnet wurden, sind keine
    // Flaechen. Sie werden markiert und fallen in readUnit weg.
    for (var k = 0; k < units.length; k++) {
      units[k].hasOnlyNonTriangles = !units[k].triangles &&
        !!units[k].nonTriangles;
    }

    // Rueckfallebene: Seiten ohne Attribut-Layout (VAOs, kein
    // vertexAttribPointer) haben keine Zeichen-Einheiten. Dort bleibt die
    // alte Heuristik — aber nur dort.
    if (units.length === 0) return null;
    return units;
  }

  /**
   * Haengt die Dreiecke eines Zeichenaufrufs an `out` — gemaess `mode`.
   *
   * Der Befund: Der Modus wurde nicht gespeichert, jeder Aufruf galt als
   * Dreiecksliste. Gemessen an einem TRIANGLE_STRIP mit vier Indizes: Es
   * kam [0,1,2] an (ein Dreieck) statt [0,1,2, 2,1,3] (zwei).
   *
   * Die Winding-Regel im Streifen ist keine Zierde: Ab dem zweiten Dreieck
   * wechselt die Reihenfolge, weil der Streifen abwechselnd vorwaerts und
   * rueckwaerts laeuft. Ohne den Tausch zeigen bei jedem zweiten Dreieck
   * die Flaechennormalen nach innen — das Modell sieht gestreift aus.
   *
   * Linien und Punkte werden **nicht** zu Dreiecken: Aus zwei Linienpunkten
   * ein Dreieck zu bauen, hiesse Geometrie zu erfinden.
   */
  function appendTriangles(out, values, mode, lines) {
    var GL_TRIANGLES = 4;
    var GL_TRIANGLE_STRIP = 5;
    var GL_TRIANGLE_FAN = 6;
    var i;
    // Nur `undefined` gilt als Dreiecksliste (Rueckfall fuer alte Aufrufer).
    //
    // Der Befund: Hier stand `if (!mode || mode === GL_TRIANGLES)`. `!mode`
    // ist auch bei `mode === 0` wahr — und 0 ist GL_POINTS. Eine Punktwolke
    // wurde damit als Dreiecksliste kopiert: Aus vier Punkten wurden ein
    // Dreieck plus ein ueberzaehliger Index. Gemessen:
    // drawElements(POINTS, 4) ergab indices [0,1,2].
    if (mode === undefined || mode === null || mode === GL_TRIANGLES) {
      for (i = 0; i < values.length; i++) out.push(values[i]);
      return;
    }
    if (mode === GL_TRIANGLE_STRIP) {
      for (i = 2; i < values.length; i++) {
        // Ungerade i: Reihenfolge tauschen (Spec, Abschnitt 3.7.2).
        if (i % 2 === 1) {
          out.push(values[i - 1], values[i - 2], values[i]);
        } else {
          out.push(values[i - 2], values[i - 1], values[i]);
        }
      }
      return;
    }
    if (mode === GL_TRIANGLE_FAN) {
      for (i = 2; i < values.length; i++) {
        out.push(values[0], values[i - 1], values[i]);
      }
      return;
    }
    // POINTS (0), LINES (1), LINE_LOOP (2), LINE_STRIP (3): keine Flaechen.
    //
    // Sie werden NICHT zu Dreiecken umgedeutet — aber auch nicht mehr
    // verworfen: glTF 2.0 kennt die Modi selbst (`primitive.mode` 0..3).
    // Der Befund: Der Export warf Linien weg und meldete nur die Zahl. Ein
    // Drahtgittermodell ergab eine leere Datei, obwohl die Datei es haette
    // aufnehmen koennen.
    //
    // Gesammelt wird in `lines` (Indizes in derselben Vertexliste wie die
    // Dreiecke). `skippedPrimitives` zaehlt weiter mit — fuer PUNKTE, die
    // kein Primitiv ergeben (glTF kennt POINTS, aber ein einzelner Punkt
    // ohne Groesse ist in keinem Betrachter sichtbar; das bleibt eine
    // Meldung).
    if (mode === 0) {
      recorder.skippedPrimitives = (recorder.skippedPrimitives || 0) +
        values.length;
      return;
    }
    if (lines) {
      if (mode === 1) {                       // LINES: Paare
        for (i = 0; i + 1 < values.length; i += 2) {
          lines.push(values[i], values[i + 1]);
        }
        return;
      }
      if (mode === 2) {                       // LINE_LOOP: geschlossen
        for (i = 0; i + 1 < values.length; i++) {
          lines.push(values[i], values[i + 1]);
        }
        if (values.length > 2) lines.push(values[values.length - 1], values[0]);
        return;
      }
      if (mode === 3) {                       // LINE_STRIP: fortlaufend
        for (i = 0; i + 1 < values.length; i++) {
          lines.push(values[i], values[i + 1]);
        }
        return;
      }
    }
    // Ohne Sammler (Rueckfallweg) bleibt es beim Zaehlen.
    //
    // Der Befund (Kapitel 97): Hier stand `values.length / 2`, oben im
    // Punkte-Zweig `values.length`. Dieselben sechs Punkte ergaben damit
    // je nach Weg 6 oder 3 — und der Text nennt eine Einheit, die zu keiner
    // von beiden passt ("6 Linien oder Punkte" bei sechs PUNKTEN).
    //
    // Gezaehlt werden jetzt VERTICES, in beiden Zweigen. Das ist die Zahl,
    // die im Puffer steht, und der Text nennt sie beim Namen.
    recorder.skippedPrimitives = (recorder.skippedPrimitives || 0) +
      values.length;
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
    // Zwei Vertices genuegen fuer eine Linie, drei fuer ein Dreieck.
    //
    // Der Befund: Hier stand `if (maxVertices < 3) return null;`. Ein
    // Puffer mit genau zwei Vertices — also eine einzelne Linie — wurde
    // abgelehnt, bevor die Linien ueberhaupt geprueft waren. Gemessen:
    // drawArrays(LINES, 0, 2) auf einem Zwei-Vertex-Puffer ergab
    // 'no-geometry'. Ein Drahtgitter aus wenigen Linien ist selten, aber
    // die Grenze gehoert an die Stelle, die sie begruendet (die
    // Zeichenmodi), nicht an den Puffer.
    if (maxVertices < 2) return null;

    // Indizes zuerst: Sie bestimmen, wie viele Vertices wirklich gebraucht
    // werden.
    var indices = null;
    var neededVertices = maxVertices;
    var vertexBase = 0;   // erster benutzter Vertex (bei drawArrays)

    // drawArrays ohne Indexpuffer: `first` und `count` bestimmen den
    // Vertexbereich.
    //
    // Der Befund: `first` wurde in recordDraw abgelegt, aber nie benutzt.
    // Gemessen an sechs Vertices mit `drawArrays(MODE, 3, 3)`: Es kamen
    // alle sechs, statt der drei ab Index 3 — also die falschen plus die
    // richtigen, verschmolzen zu einem Modell, das so nie gezeichnet wurde.
    // Ein Viewer, der einen gemeinsamen Puffer in Stuecken zeichnet (haeufig
    // bei erzeugter Geometrie), lieferte damit ein einziges unbrauchbares
    // Mesh statt mehrerer richtiger.
    // ALLE drawArrays-Bereiche, nicht nur den ersten.
    //
    // Der Befund: Hier stand `arrayChunk` (Einzahl) — der erste Bereich
    // bestimmte `vertexBase` fuer die ganze Einheit, und jeder weitere
    // Bereich bekam seine Indizes relativ zu SEINEM `first`, also ab 0.
    // Gemessen an sechs Vertices (zwei Dreiecke) mit
    // drawArrays(4,0,3) + drawArrays(4,3,3): indices [0,1,2,0,1,2] statt
    // [0,1,2,3,4,5] — das zweite Dreieck fehlte, das erste stand doppelt.
    // Ein Puffer, der stueckweise gezeichnet wird, ist das haeufigste
    // Muster erzeugter Geometrie (Chunk-Streaming, Worker, Text-Atlas).
    //
    // Die Einheit umfasst jetzt den Bereich vom kleinsten `first` bis zum
    // groessten `first + count`; die Indizes jedes Bereichs sind relativ
    // zu dieser gemeinsamen Basis.
    var arrayChunks = [];
    for (var ac = 0; ac < unit.chunks.length; ac++) {
      if (unit.chunks[ac].kind === 'arrays') arrayChunks.push(unit.chunks[ac]);
    }
    var hasArrays = arrayChunks.length > 0;
    var arrayChunkTooSparse = false;
    var spanNothingUsable = false;
    if (hasArrays) {
      var spanFirst = Infinity;
      var spanLast = 0;
      for (var ac2 = 0; ac2 < arrayChunks.length; ac2++) {
        var acChunk = arrayChunks[ac2];
        var acFirst = Math.floor(acChunk.offset || 0);
        var acEnd = Math.min(maxVertices, acFirst + (acChunk.count || 0));
        var acNeed = (acChunk.mode === 1 || acChunk.mode === 2 ||
          acChunk.mode === 3) ? 2 : 3;
        if (acEnd - acFirst < acNeed) {
          // Diesen Bereich ueberspringen, nicht die ganze Einheit: Ein zu
          // kurzer Aufruf sagt nichts ueber die anderen.
          acChunk.__threedTooShort = true;
          arrayChunkTooSparse = true;
          continue;
        }
        if (acFirst < spanFirst) spanFirst = acFirst;
        if (acEnd > spanLast) spanLast = acEnd;
      }
      if (spanFirst !== Infinity) {
        vertexBase = spanFirst;
        neededVertices = spanLast;
      } else {
        // Kein einziger Bereich war lang genug fuer seinen Modus.
        spanNothingUsable = true;
      }
    }

    // Gemischte Einheit: Element-Indizes und drawArrays-Bereiche im
    // SELBEN Puffer.
    //
    // Der Befund: Element-Indizes sind ABSOLUT (sie zeigen direkt in den
    // Puffer), drawArrays-Indizes sind RELATIV zur gemeinsamen Basis. Wird
    // die Basis aus den Arrays-Bereichen bestimmt, verschiebt sich die
    // Vertexliste unter den Element-Indizes weg. Gemessen:
    //   drawElements(4,3,[0,1,2]) + drawArrays(4,3,3) auf 6 Vertices
    //   -> positions [10,0,0, 11,0,0, 10,1,0]   (nur die letzten drei)
    //      indices   [0,1,2, 0,1,2]
    // Erwartet: alle sechs Vertices und [0,1,2, 3,4,5].
    //
    // Sobald ein Element-Chunk dabei ist, MUSS die Basis 0 sein: Seine
    // Indizes koennen auf jeden Vertex zeigen, also muss die Vertexliste
    // bei 0 beginnen. Das kostet ein paar unbenutzte Vertices am Anfang —
    // in glTF erlaubt und billiger als ein verschobenes Modell.
    var hasElementChunk = false;
    for (var eh = 0; eh < unit.chunks.length; eh++) {
      if (unit.chunks[eh].kind === 'elements') { hasElementChunk = true; break; }
    }
    if (hasElementChunk && hasArrays) {
      // Nur die Basis. Eine zusaetzliche Anhebung von `neededVertices` auf
      // `maxVertices` stand hier kurz und war wirkungslos: Die Zuweisung
      // weiter unten (`maxVertices` gegen `vertexBase + maxIdx + 1`) setzt
      // den Wert ohnehin, und mit `vertexBase = 0` liegt sie per
      // Definition darunter. Gemessen: entfernt, kein Test aendert sich.
      vertexBase = 0;
    }

    // Zwei Regeln, die zusammengehoeren:
    //
    //   1. Ein zu kurzer Bereich wird uebersprungen, nicht die Einheit.
    //      Vorher stand hier `if (arrayChunkTooSparse) return null;` — das
    //      war richtig, solange es nur EINEN Bereich gab. Jetzt gibt es
    //      mehrere, und ein zu kurzer Aufruf sagt nichts ueber die anderen.
    //      Gemessen: Dreieck + zu kurzer Zweitaufruf ergab 'no-geometry',
    //      obwohl das Dreieck vollstaendig gezeichnet war.
    //
    //   2. Ist KEIN Bereich brauchbar, liefert die Einheit nichts.
    //      Ohne diese Sperre greift der Rueckfall „alle Vertices im
    //      Puffer" — und aus einem Dreiecksaufruf mit zwei Vertices wird
    //      ein Dreieck aus einem nie gezeichneten Vertex. Genau der
    //      Befund aus Kapitel 71 kehrte zurueck, als ich (1) einbaute:
    //      gemessen positions [0,0,0, 5,0,0, 0,5,0], indices [0,1,2] bei
    //      drawArrays(TRIANGLES, 0, 2).
    if (arrayChunkTooSparse && spanNothingUsable) return null;

    // Indizes je Materialgruppe lesen.
    //
    // Der Befund: Hier wurde EIN Indexpuffer mit EINEM globalen Typ
    // gelesen und der Bereich aus dem Offset des ersten Chunks gebildet.
    // Das setzt voraus, dass alle Zeichenaufrufe einer Einheit denselben
    // Indexpuffer benutzen — was fuer Materialgruppen eines Meshes stimmt
    // und sonst nicht:
    //   - eine zweite Gruppe mit **eigenem** Indexpuffer fiel still weg
    //     (gemessen: indices [0,1,2] statt [0,1,2,3,4,5]),
    //   - ein U32-Puffer wurde als U16 gelesen, wenn der naechste Aufruf
    //     U16 meldete (gemessen: meshCount 1 statt 2, Mesh ganz verloren).
    //
    // Jeder Chunk traegt daher seinen eigenen Puffer und Typ. Der
    // Byte-Offset wird durch die Elementbreite geteilt — `offset` in
    // drawElements ist ein Byte-Wert (Spec), die Indexliste ist in
    // Elementen indiziert.
    var collected = [];
    var lineIndices = [];
    for (var ci = 0; ci < unit.chunks.length; ci++) {
      var chunk = unit.chunks[ci];
      // drawArrays: Es gibt keinen Indexpuffer — die Indizes sind der
      // Vertexbereich first..first+count.
      //
      // Der Befund: Hier stand `if (chunk.kind !== 'elements') continue;`.
      // Damit wurde jeder drawArrays-Aufruf bei den Indizes uebersprungen.
      // Fuer Dreiecke fiel das nicht auf (der Rueckfall "alle Vertices"
      // trifft oft dasselbe). Fuer Linien war es Totalverlust: Gemessen
      // ergab drawArrays(LINES, 0, 4) den Status 'no-geometry' — ein
      // Drahtgitter, das per drawArrays gezeichnet wird (haeufig bei
      // erzeugter Geometrie), verschwand vollstaendig.
      if (chunk.kind === 'arrays') {
        // Indizes RELATIV zur gemeinsamen Basis (`vertexBase`), nicht zum
        // eigenen `first` und nicht absolut.
        //
        // Der Befund: Hier standen die Indizes 0..count-1 je Bereich. Bei
        // einem einzigen Bereich stimmt das, weil `vertexBase` sein `first`
        // war. Bei mehreren Bereichen bekam jeder seine 0..count-1 —
        // gemessen an drawArrays(4,0,3) + drawArrays(4,3,3):
        // indices [0,1,2,0,1,2] statt [0,1,2,3,4,5]. Das zweite Dreieck
        // fehlte, das erste stand doppelt.
        //
        // `firstOffset` ist der Abstand des Bereichsanfangs von der
        // gemeinsamen Basis. Die absoluten Indizes 3..5 zeigen nach dem
        // Versatz von `vertexBase` (= 0 hier) korrekt auf Vertex 3..5;
        // der Leser (`readAttributeFrom`) verschiebt um `vertexBase`.
        if (chunk.__threedTooShort) continue;
        var firstOffset = Math.floor(chunk.offset || 0) - vertexBase;
        if (firstOffset < 0) firstOffset = 0;
        var seq = [];
        for (var si = 0; si < (chunk.count || 0); si++) seq.push(firstOffset + si);
        appendTriangles(collected, seq, chunk.mode, lineIndices);
        continue;
      }
      if (chunk.kind !== 'elements') continue;
      var ibData = chunk.indexBuffer && chunk.indexBuffer.__threedData;
      if (ibData === undefined || ibData === null) continue;
      var chunkRead = indexValues(ibData, chunk.indexType);
      var start = Math.floor((chunk.offset || 0) / chunkRead.width);
      var part = chunkRead.values.slice(start, start + (chunk.count || 0));
      appendTriangles(collected, part, chunk.mode, lineIndices);
    }
    if (collected.length >= 3 || lineIndices.length >= 2) {
      // Beide Listen zeigen in dieselbe Vertexliste; der Vertexbereich ist
      // das Maximum aus beiden.
      indices = collected.length >= 3 ? collected : null;
      var maxIdx = 0;
      var scan = collected.concat(lineIndices);
      for (var m = 0; m < scan.length; m++) if (scan[m] > maxIdx) maxIdx = scan[m];
      // Bei drawArrays sind die Indizes RELATIV zu `vertexBase`; der
      // Bereich endet also bei base + maxIdx. Wer nur maxIdx nimmt,
      // bekommt einen negativen vertexCount — gemessen:
      // drawArrays(TRIANGLES, 3, 3) ergab keinen Payload mehr.
      neededVertices = Math.min(
        maxVertices, (hasArrays ? vertexBase : 0) + maxIdx + 1);
    } else if (unit.hasOnlyNonTriangles && lineIndices.length < 2) {
      // Nur Punkte gezeichnet (oder Linien ohne brauchbare Paare): Das ist
      // kein Mesh. Ohne diese Sperre fiel die Einheit in den Rueckfallweg
      // "ohne Indizes -> alle Vertices als Dreiecksliste" und erfand aus
      // einem Liniennetz Flaechen. Gemessen: drawElements(LINES, 4) ergab
      // ein Dreieck.
      //
      // Linien selbst sind inzwischen erlaubt (siehe appendTriangles):
      // glTF kann sie als eigenes Primitiv aufnehmen. Nur wenn weniger als
      // zwei Linienpunkte herauskommen, bleibt nichts uebrig.
      return null;
    }

    // Anzahl der benutzten Vertices: bei Indizes ergibt sie sich aus dem
    // groessten Index (ab 0), bei drawArrays aus first..first+count.
    var vertexCount = hasArrays ? (neededVertices - vertexBase) : neededVertices;
    // Drei Vertices fuer Dreiecke, zwei fuer Linien.
    if (vertexCount < (indices ? 3 : 2)) return null;

    var positions = readAttributeFrom(posLayout, 3, vertexCount, vertexBase);
    if (!positions || positions.length !== vertexCount * 3) return null;

    var used = {};
    used[0] = true;

    var normalLayout = null, uvLayout = null, uv2Layout = null, colorLayout = null;
    // Skinning-Attribute: erkannt, nicht als Farbe missbraucht (Kapitel 85).
    var jointLayout = null, weightLayout = null;
    // Ein Layout, dessen Werte keine Zahlen sind: weder Normale noch Farbe
    // noch UV noch Tangente — verworfen und gezaehlt (Kapitel 93).
    // Kapitel 95: eine LISTE, kein einzelnes Layout. Mit
    // `if (!nonFiniteLayout)` wurde nur das ERSTE kaputte Layout gemerkt —
    // gemessen: Normale UND UV mit NaN ergab eine Art statt zwei. Dieselbe
    // Form von Fehler wie in Kapitel 93, eine Ebene tiefer.
    var nonFiniteLayouts = [];
    var color3Layout = null, tangentLayout = null;
    // Kapitel 131: Die Paar-Regel braucht Vorwissen. glTF verlangt
    // JOINTS_0 und WEIGHTS_0 immer zusammen, also wird hier vorab gesucht,
    // ob die Einheit ueberhaupt einen Knochen-Index-Kandidaten hat. Ohne
    // dieses Vorwissen waere ein Gewicht mit nur einem Knochen (der
    // Normalfall!) nicht von einer Vertexfarbe zu unterscheiden.
    // Kapitel 133: Die Gegenrichtung derselben Regel. Ein JOINTS_0 gibt es
    // nur mit WEIGHTS_0 daneben — sonst ist ein VEC4 aus Ganzzahlen eine
    // Vertexfarbe (etwa das Orange (255,128,64,255)).
    var unitHatWeightKandidat = false;
    for (var wc = 0; wc < unit.layouts.length; wc++) {
      var wcand = unit.layouts[wc];
      if (wcand.size === 4 && !used[wcand.index] && wcand.divisor === 0 &&
          hasWeightShape(wcand, vertexCount, true)) {
        unitHatWeightKandidat = true;
        break;
      }
    }
    var unitHatJointKandidat = false;
    for (var jc = 0; jc < unit.layouts.length; jc++) {
      var jcand = unit.layouts[jc];
      if (jcand.size === 4 && !used[jcand.index] && jcand.divisor === 0 &&
          hasJointShape(jcand, vertexCount, unitHatWeightKandidat)) {
        unitHatJointKandidat = true;
        break;
      }
    }
    for (var nl = 0; nl < unit.layouts.length; nl++) {
      var cand = unit.layouts[nl];
      // Kein Typ-Filter mehr: Quantisierte Attribute sind Geometrie wie
      // jede andere. `readAttribute` deutet den Typ (siehe ATTRIB_TYPES).
      if (used[cand.index] || !typeInfo(cand.type)) continue;
      // Instanz-Attribute gehoeren NICHT zu den Vertexdaten: Sie gelten je
      // Instanz, nicht je Vertex (`vertexAttribDivisor > 0`). Wer sie als
      // Vertexattribut liest, verschiebt Normale und UVs gegeneinander.
      if (cand.divisor > 0) continue;
      // Zwei VEC2-Attribute sind zwei UV-Ebenen, keine Doppelung: Modelle
      // mit Lightmap oder Detailtextur tragen beide. Vorher wurde die
      // zweite stillschweigend verworfen.
      if (cand.size === 3 && cand.index !== 0) {
        // VEC3 ist Normale ODER RGB-Farbe. Unterschieden an der Lage und
        // den Werten (siehe hasNormalShape).
        //
        // Der Befund (Kapitel 93): Ein einziger NaN-Wert in einer Normale
        // liess `hasNormalShape` falsch antworten (jeder Vergleich mit NaN
        // ist falsch), und das Layout landete im Farbe-Zweig. Gemessen:
        // Normale (0,0,1) mit einem NaN ergab `normals: -`,
        // `colors: [0,0,1,1]`. Verworfen wird nur noch, wenn die Werte
        // unbrauchbar sind — dann ist das Attribut weder Normale noch
        // Farbe, und es wird gezaehlt.
        if (nonFiniteBroken(cand, 3, vertexCount)) {
          nonFiniteLayouts.push(cand);
        } else if (!normalLayout && hasNormalShape(cand, vertexCount)) normalLayout = cand;
        else if (!color3Layout) color3Layout = cand;
      }
      else if (cand.size === 2) {
        // Kapitel 93: auch eine UV-Ebene mit NaN ist unbrauchbar.
        if (nonFiniteBroken(cand, 2, vertexCount)) {
          nonFiniteLayouts.push(cand);
        } else if (!uvLayout) {
          uvLayout = cand;
        } else if (!uv2Layout) {
          uv2Layout = cand;
        }
      }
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
        // Der Befund: Hier stand `uvLayout &&` in der Bedingung. Ein Modell
        // mit Tangente, aber ohne UV (keine Normal Map, aber TANGENT im
        // Puffer) fiel damit in den Farbe-Zweig: Eine Tangente
        // (0.707, 0, 0.707, 1) wurde als Vertexfarbe geschrieben — das
        // Modell wird hellviolett, und die Tangente fehlt. Gemessen:
        // colors [0.707, 0, 0.707, 1] x3, tangents undefined.
        //
        // Die UV-Ebene ist fuer die Unterscheidung nicht noetig:
        // hasTangentShape prueft die Werteverteilung (w fast immer ±1,
        // Richtung auch negativ), und das gilt mit wie ohne UVs. Die
        // Reihenfolge-Heuristik bleibt als zweites Kriterium, wenn es eine
        // UV-Ebene gibt.
        // Ein VEC4 ist nicht nur Farbe oder Tangente: JOINTS_0 (Knochen-
        // Indizes) und WEIGHTS_0 (Gewichte) haben dieselbe Form. Beide
        // wurden bisher als Farbe gelesen — ein Modell im Ruhezustand
        // wurde rot (Gewichte 1,0,0,0) oder schwarz (Indizes 0,0,0,0).
        // Gemessen: WEIGHTS (1,0,0,0) -> colors [1,0,0,0] x3;
        // UBYTE VEC4 (0,0,0,0) -> colors [0,0,0,0] x3.
        //
        // Die Prüfungen stehen in dieser Reihenfolge, weil sie
        // unterschiedlich verlässlich sind: Ganzzahlig-und-nicht-normalized
        // ist ein sicheres Merkmal (glTF verlangt für COLOR_0 aus
        // Ganzzahlen `normalized: true`), die Summe-zu-1-Regel dagegen nur
        // eine gute Vermutung.
        if (nonFiniteBroken(cand, 4, vertexCount)) {
          // Kapitel 93: unbrauchbare Werte sind weder Farbe noch Tangente
          // noch Gewicht noch Knochen.
          nonFiniteLayouts.push(cand);
        } else if (!tangentLayout && hasTangentShape(cand, vertexCount) &&
            (!uvLayout || cand.index > uvLayout.index)) {
          tangentLayout = cand;
        } else if (hasJointShape(cand, vertexCount, unitHatWeightKandidat)) {
          // JOINTS_0 ohne Farbe: verworfen, aber nicht still (siehe unten).
          if (!jointLayout) jointLayout = cand;
        } else if (hasWeightShape(cand, vertexCount, unitHatJointKandidat)) {
          // Sieht wie Gewichte aus: keine Farbe — auch dann, wenn schon
          // eine Farbe gefunden ist. Der Befund (Kapitel 87): Die Pruefung
          // stand in der Bedingung des Farbe-Zweigs (`!colorLayout &&
          // !hasWeightShape`). Lag eine echte Farbe vor, wurde der Zweig
          // uebersprungen und das Gewichts-Layout fiel durch — ohne Zaehler.
          // Gemessen: Farbe@3 + WEIGHTS@7 -> colors korrekt,
          // skinningDropped 0.
          if (!weightLayout) weightLayout = cand;
        } else if (!colorLayout) {
          colorLayout = cand;
        }
      }
    }

    var normals = normalLayout ? readAttribute(normalLayout, 3, vertexCount) : null;
    if (normals && normals.length !== vertexCount * 3) normals = null;
    if (normals) {
      // Kapitel 112: Die Stichprobe in hasNormalShape entscheidet nur, ob
      // das Layout eine Normale IST. Ob alle Werte brauchbar sind, entscheidet
      // sie nicht — hier wird das bereits gelesene Array normiert.
      var nm = normalizeNormals(normals);
      normals = nm.values;
      if (nm.schief > 0) {
        recorder.skewedNormals = (recorder.skewedNormals || 0) + nm.schief;
      }
      if (nm.nullen > 0) {
        recorder.zeroNormals = (recorder.zeroNormals || 0) + nm.nullen;
      }
    }
    if (normalLayout && !normals) {
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('normalen');
    }
    var uvs = uvLayout ? readAttribute(uvLayout, 2, vertexCount) : null;
    if (uvs && uvs.length !== vertexCount * 2) uvs = null;
    // Ein Layout war da, die Laenge passt aber nicht: Das Attribut wird
    // verworfen. Der haeufigste Grund ist der, der auch hier stand — die
    // Einheit umfasst mehrere Zeichenaufrufe mit EIGENEN Attributpuffern
    // (siehe Kapitel 77), und `unit.layouts` stammt vom ersten Aufruf.
    // Dessen Puffer ist zu kurz fuer die ganze Einheit, also faellt das
    // Attribut fuer alle weg. Gemessen: zwei UV-Puffer zu je drei Vertices
    // in einer Einheit mit sechs Vertices -> uvs null, ohne Meldung.
    // Kapitel 95: Das NaN-Layout raeumt `uvLayout` NICHT ab — die Pruefung
    // hier sah darum eine zweite, erfundene Ursache ("Layout da, Laenge
    // passt nicht") und zaehlte dasselbe Layout ein zweites Mal. Gemessen:
    // eine UV-Ebene mit NaN ergab Vorkommnisse 2 statt 1, waehrend die
    // Artenzahl mit 1 richtig blieb. Der Fehler war nur in der Summe.
    if (uvLayout && !uvs && nonFiniteLayouts.indexOf(uvLayout) < 0) {
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('texturkoordinaten');
    }
    var uvs2 = uv2Layout ? readAttribute(uv2Layout, 2, vertexCount) : null;
    if (uvs2 && uvs2.length !== vertexCount * 2) {
      uvs2 = null;
      // Der Befund (Kapitel 89): Der Zaehler darunter griff nur, wenn die
      // ERSTE Ebene wegfiel. Eine zu kurze ZWEITE verschwand still.
      // Gemessen: UV1 zu kurz, UV0 vollstaendig -> uvs2 null,
      // droppedAttributes 0 (der Rueckfallweg zaehlte 1).
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('zweite-uv-ebene');
    }
    // Der Befund (Kapitel 89): glTF verlangt, dass die UV-Ebenen lueckenlos
    // bei TEXCOORD_0 beginnen. Faellt die erste Ebene weg (zu kurzer Puffer)
    // und die zweite bleibt, entstuende eine Datei mit nur TEXCOORD_1 — die
    // der Builder seit Kapitel 88 zu Recht ablehnt. Dann bekaeme der Nutzer
    // GAR NICHTS statt eines Modells mit einer Textur. Gemessen: UV0 zu
    // kurz (2 Vertices), UV1 vollstaendig -> uvs null, uvs2 gesetzt.
    // Die zweite Ebene faellt mit der ersten: Sie allein ist nicht
    // darstellbar, und ein Umdeuten auf Ebene 0 waere falsch (die Werte
    // gehoeren zur Lightmap, nicht zur Haupttextur).
    if (!uvs && uvs2) {
      uvs2 = null;
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('zweite-uv-ebene');
    }
    // Ein erkanntes JOINTS_0/WEIGHTS_0 wird nicht uebernommen: Ein GLB ohne
    // Skelett und ohne Animation kann damit nichts anfangen, und als Farbe
    // geschrieben war es falsch. Es wird aber gezaehlt — sonst waere der
    // Verlust still, und genau das war der Befund.
    // Eigener Zaehler, nicht `droppedAttributes`: Dort landen Attribute, die
    // fuer einen TEIL der Bauteile fehlten. Hier ist die Ursache eine
    // andere — absichtlich verworfen, weil ein GLB ohne Skelett damit
    // nichts anfangen kann (Kapitel 86, gemessen: die Meldung sprach von
    // "Texturkoordinaten, Normalen oder Farben", obwohl es Knochen waren).
    // Der Befund (Kapitel 87): Hier stand `&& !colorLayout`. Die Bedingung
    // stammte aus der Zeit, als Skinning noch in `droppedAttributes`
    // zaehlte — dort haette ein zweiter Zaehler fuer dasselbe Layout
    // doppelt gezaehlt. Mit einem eigenen Feld ist sie falsch: Das
    // JoINTS_0 wird AUCH dann verworfen, wenn eine echte Farbe daneben
    // liegt, und der Verlust war dann still. Gemessen: Farbe an Index 3
    // und JOINTS an 8 -> colors korrekt, skinningDropped 0.
    if (jointLayout) recorder.skinningDropped = (recorder.skinningDropped || 0) + 1;
    if (weightLayout) recorder.skinningDropped = (recorder.skinningDropped || 0) + 1;
    // Ein Attribut mit NaN/Infinity: verworfen und gemeldet (Kapitel 93).
    //
    // Kapitel 95: Die Art haengt am Layout, nicht am Zaehler. Die Liste
    // enthaelt JEDES kaputte Layout der Einheit, also traegt jedes seine
    // eigene Art bei: 2 = UV, 3 = Normale oder Farbe, 4 = Farbe oder
    // Tangente.
    // Je kaputtem Layout ein Vorkommnis (wie bisher: der Zaehler zaehlt
    // Layouts, nicht Einheiten) — und JEDE Art wird vermerkt.
    if (nonFiniteLayouts.length) {
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + nonFiniteLayouts.length;
      for (var nfl = 0; nfl < nonFiniteLayouts.length; nfl++) {
        markDropped(nonFiniteKind(nonFiniteLayouts[nfl]));
      }
    }
    var colors = colorLayout ? readAttribute(colorLayout, 4, vertexCount) : null;
    if (colors && colors.length !== vertexCount * 4) colors = null;
    // Der Befund (Kapitel 95): Diese Pruefung fehlte im v2-Weg, waehrend
    // Normale und UV sie daneben hatten. Ein VEC4, das die
    // Tangenten-Heuristik nicht als Tangente erkennt (zu kurzer Puffer!),
    // landet im Farbe-Zweig — und `readAttribute` liefert dann `null`, weil
    // derselbe Puffer zu kurz ist. Gemessen: 4 Tangenten-Vertices in einer
    // Einheit mit 6 Vertices ergaben weder `tangents` noch `colors` und
    // `droppedAttributes` 0. Der Verlust war vollstaendig still.
    if (colorLayout && !colors) {
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('farben');
    }
    var tangents = tangentLayout ? readAttribute(tangentLayout, 4, vertexCount) : null;
    if (tangents && tangents.length !== vertexCount * 4) tangents = null;
    // Der Befund (Kapitel 95): Dieser Zweig hatte gar keinen Zaehler. Eine
    // Tangente, die zu kurz gelesen wurde, verschwand still — bei Normalen
    // und UVs stand die Pruefung daneben, hier fehlte sie. Gemessen: eine
    // Einheit mit Tangenten-Layout, dessen Puffer zu kurz ist, ergab
    // `tangents` fehlend und `droppedAttributes` 0.
    if (tangentLayout && !tangents) {
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('tangenten');
    }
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
      modelMatrix: unit.modelMatrix || null,
      normals: normals,
      uvs: uvs,
      uvs2: uvs2,
      colors: colors,
      tangents: tangents,
      indices: indices,
      lineIndices: lineIndices.length >= 2 ? lineIndices : null,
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
  /**
   * Wendet eine Modellmatrix auf Positionen (und Normalen) an.
   *
   * WebGL nimmt Matrizen **spaltenweise** (column-major), wie glTF auch.
   * Ein Punkt p wird zu M·p, ein Richtungsvektor (Normale) nur mit dem
   * oberen 3x3-Teil — er darf nicht verschoben werden. Ohne diese
   * Unterscheidung wanderten die Normalen davon, sobald eine Verschiebung
   * in der Matrix steht: Das Modell waere an der richtigen Stelle, aber
   * falsch beleuchtet.
   */
  /**
   * Determinante der oberen 3x3-Matrix.
   *
   * Das Vorzeichen sagt, ob die Modellmatrix die Orientierung umkehrt
   * (Spiegelung). In dem Fall dreht sich das Winding der Dreiecke, und sie
   * muessen umgestellt werden — sonst zeigt die Vorderseite nach innen.
   */
  function det3(m) {
    return m[0] * (m[5] * m[10] - m[6] * m[9]) -
      m[4] * (m[1] * m[10] - m[2] * m[9]) +
      m[8] * (m[1] * m[6] - m[2] * m[5]);
  }

  /**
   * Inverse Transponierte der oberen 3x3-Matrix.
   *
   * Die richtige Transformation fuer Normalen. Der Befund: Hier wurde nur
   * der 3x3-Teil angewandt und normiert. Bei gleichfoermiger Skalierung ist
   * das folgenlos, bei einer **nicht** gleichfoermigen nicht: Skaliert die
   * Matrix x mit 2, kommt aus der Normale (1,1,0) mit dem alten Weg
   * (0.894, 0.447, 0) statt (0.447, 0.894, 0) — nachgemessen 36,9 Grad
   * falsch. Die Beleuchtung zeigt dann in eine andere Richtung als die
   * Oberflaeche.
   */
  function normalMatrix3(m) {
    // Adjunkte (transponierte Kofaktoren) = Inverse * Determinante.
    // Da normiert wird, genuegt die Adjunkte.
    var a0 = m[5] * m[10] - m[6] * m[9];
    var a1 = m[6] * m[8] - m[4] * m[10];
    var a2 = m[4] * m[9] - m[5] * m[8];
    var a3 = m[2] * m[9] - m[1] * m[10];
    var a4 = m[0] * m[10] - m[2] * m[8];
    var a5 = m[1] * m[8] - m[0] * m[9];
    var a6 = m[1] * m[6] - m[2] * m[5];
    var a7 = m[2] * m[4] - m[0] * m[6];
    var a8 = m[0] * m[5] - m[1] * m[4];
    return [a0, a1, a2, a3, a4, a5, a6, a7, a8];
  }

  /**
   * Wie [applyModelMatrix], aber fuer Tangenten (VEC4: XYZ + Handedness).
   *
   * Der Befund (Kapitel 113): Der Export transformierte Positionen und
   * Normalen, die Tangenten aber NICHT. Gemessen an einer Drehung um 90 Grad
   * um z: Tangente (1,0,0) stand danach unveraendert da, waehrend die Normale
   * mitgedreht hatte — die Tangente zeigte also nicht mehr entlang der
   * Flaechen-U-Richtung.
   *
   * Folge: glTF rechnet die Bitangente als cross(N, T) * w. Mit einer
   * falschen Tangente zeigt sie in eine beliebige Richtung; Normal-Mapping
   * beleuchtet dann falsch, ohne dass am Modell etwas "fehlt".
   *
   * Die XYZ-Anteile folgen derselben Regel wie Normalen (inverse
   * Transponierte, normiert) — sie sind Richtungen auf der Flaeche.
   *
   * Das W-Anteil ist eine HANDEDNESS, keine Richtung: Sie darf nicht
   * transformiert werden, sondern nur das Vorzeichen wechseln, wenn die
   * Matrix spiegelt. Sonst kehrte sich die Bitangente um.
   *
   * Rueckgabe null, wenn es keine Tangenten gibt — der Aufrufer soll nicht
   * zwischen "keine" und "unveraendert" raten muessen.
   */
  function applyModelMatrixToTangents(tangents, m, vertexCount, mirrored) {
    if (!tangents) return null;
    // Auch OHNE Matrix laeuft die Funktion: Die Handedness muss trotzdem auf
    // ±1 gebracht werden (siehe unten). Ein frueher Ausstieg hier hiesse,
    // dass nur Modelle mit Modellmatrix eine gueltige Datei bekaemen.
    var hasMatrix = !!(m && m.length === 16);
    var out = new Float32Array(vertexCount * 4);
    var nm = hasMatrix ? normalMatrix3(m) : null;
    for (var i = 0; i < vertexCount; i++) {
      var x = tangents[i * 4], y = tangents[i * 4 + 1], z = tangents[i * 4 + 2];
      if (hasMatrix) {
        var tx = nm[0] * x + nm[3] * y + nm[6] * z;
        var ty = nm[1] * x + nm[4] * y + nm[7] * z;
        var tz = nm[2] * x + nm[5] * y + nm[8] * z;
        var len = Math.sqrt(tx * tx + ty * ty + tz * tz) || 1;
        out[i * 4] = tx / len;
        out[i * 4 + 1] = ty / len;
        out[i * 4 + 2] = tz / len;
      } else {
        // Kapitel 129: Ohne Modellmatrix wurde xyz unveraendert uebernommen
        // — das Vorzeichen unten aber peinlich genau auf +-1 gebracht.
        // Dieselbe Anforderung gilt fuer beide Teile: glTF schreibt eine
        // Tangente als Einheitsvektor in xyz UND w = +-1 vor. Der Validator
        // meldet beides (ACCESSOR_VECTOR3_NON_UNIT, ACCESSOR_INVALID_SIGN);
        // gemessen an einer Tangente der Laenge 1.02 kam die Datei mit
        // ungueltiger Tangente durch, waehrend w korrekt war.
        //
        // Normiert wird nur, wenn die Laenge ueberhaupt etwas ist: Eine
        // Tangente der Laenge 0 hat keine Richtung, und eine Division waere
        // Infinity. Dieser Fall bleibt stehen und wird vom Validator
        // gemeldet — besser als eine erfundene Richtung.
        var tl = Math.sqrt(x * x + y * y + z * z);
        if (tl > 0 && Math.abs(tl - 1) > UNIT_LENGTH_TOLERANCE_VEC4) {
          out[i * 4] = x / tl;
          out[i * 4 + 1] = y / tl;
          out[i * 4 + 2] = z / tl;
        } else {
          out[i * 4] = x;
          out[i * 4 + 1] = y;
          out[i * 4 + 2] = z;
        }
      }
      // Handedness: Das Vorzeichen ist die Information, der Betrag nicht.
      // glTF verlangt fuer w genau 1.0 oder -1.0 ("MUST"); die
      // Tangenten-Erkennung laesst aber bis 20% Abweichler durch
      // (hasTangentShape: signCount > total*0.8), und eine Seite kann
      // ohnehin interpolierte Werte liefern. Ohne diese Zeile stuende
      // w = 0.3 in der Datei — formal ungueltig, und Betrachter, die
      // MikkTSpace nachrechnen, verwerfen die Tangente dann ganz.
      var sign = tangents[i * 4 + 3] < 0 ? -1 : 1;
      out[i * 4 + 3] = mirrored ? -sign : sign;
    }
    return out;
  }

  function applyModelMatrix(positions, normals, m, vertexCount) {
    if (!m || m.length !== 16) return { positions: positions, normals: normals };
    var outP = new Float32Array(vertexCount * 3);
    for (var i = 0; i < vertexCount; i++) {
      var x = positions[i * 3], y = positions[i * 3 + 1], z = positions[i * 3 + 2];
      outP[i * 3] = m[0] * x + m[4] * y + m[8] * z + m[12];
      outP[i * 3 + 1] = m[1] * x + m[5] * y + m[9] * z + m[13];
      outP[i * 3 + 2] = m[2] * x + m[6] * y + m[10] * z + m[14];
    }
    var outN = null;
    if (normals) {
      outN = new Float32Array(vertexCount * 3);
      // Inverse Transponierte statt der Matrix selbst — siehe normalMatrix3.
      // Die Adjunkte ist das Transponierte davon bis auf den Faktor
      // Determinante, und der faellt beim Normieren heraus.
      var nm = normalMatrix3(m);
      for (var n = 0; n < vertexCount; n++) {
        var nx = normals[n * 3], ny = normals[n * 3 + 1], nz = normals[n * 3 + 2];
        var tx = nm[0] * nx + nm[3] * ny + nm[6] * nz;
        var ty = nm[1] * nx + nm[4] * ny + nm[7] * nz;
        var tz = nm[2] * nx + nm[5] * ny + nm[8] * nz;
        var len = Math.sqrt(tx * tx + ty * ty + tz * tz) || 1;
        outN[n * 3] = tx / len;
        outN[n * 3 + 1] = ty / len;
        outN[n * 3 + 2] = tz / len;
      }
    }
    return { positions: outP, normals: outN };
  }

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
    // Eine Linie hat zwei Vertices, ein Dreieck drei.
    //
    // Der Befund: Hier stand `if (totalVertices < 3) return null;`. Eine
    // Szene aus einer einzigen Linie (zwei Vertices) fiel damit weg, obwohl
    // `readUnit` sie durchlaesst und glTF sie darstellen kann. Gemessen:
    // drawArrays(LINES, 2, 2) ergab keinen Payload.
    var hasAnyLine = false;
    for (var rl = 0; rl < read.length; rl++) {
      if (read[rl].lineIndices) { hasAnyLine = true; break; }
    }
    if (totalVertices < (hasAnyLine ? 2 : 3)) return null;

    var positions = new Float32Array(totalVertices * 3);
    var allNormals = true, allUvs = true, allUvs2 = true, allColors = true, allTangents = true;
    var someNormals = false, someUvs = false, someColors = false, someTangents = false;
    // Der Befund (Kapitel 89): Fuer die zweite UV-Ebene gab es `allUvs2`,
    // aber kein `someUvs2` — einer von fuenf Faellen hatte keinen Zeugen.
    // Gemessen: zwei Einheiten, eine mit zweiter Ebene -> uvs2 null,
    // droppedAttributes 0.
    var someUvs2 = false;
    for (var k = 0; k < read.length; k++) {
      if (!read[k].normals) allNormals = false; else someNormals = true;
      if (!read[k].uvs) allUvs = false; else someUvs = true;
      if (!read[k].uvs2) allUvs2 = false; else someUvs2 = true;
      if (!read[k].colors) allColors = false; else someColors = true;
      if (!read[k].tangents) allTangents = false; else someTangents = true;
    }
    // Teilweise vorhandene Attribute: NICHT uebernehmen, aber MELDEN.
    //
    // Der Befund: Die Regel „nur wenn JEDE Einheit das Attribut hat" ist
    // richtig — eine halb gefuellte UV-Ebene setzt die fehlenden Einheiten
    // auf (0,0) und damit auf die falsche Texturstelle. Aber sie arbeitete
    // still: Gemessen an zwei Einheiten mit je eigenem UV-Puffer (die
    // Layouts gehoeren je Einheit, siehe splitUnits) verschwanden die UVs
    // vollstaendig, und alle acht Verlustfelder standen auf 0. Ein Modell
    // mit Textur kommt dann ohne Texturkoordinaten an, und niemand sagt
    // warum.
    //
    // Nach der Maximalfidelity-Vorgabe darf kein Filter still arbeiten:
    // Der Verlust wird gezaehlt (Einheiten, die das Attribut hatten) und
    // ueber `droppedAttributes` gemeldet. Uebernommen wird weiter nichts.
    if (!allUvs && someUvs) {
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('texturkoordinaten');
    }
    if (!allNormals && someNormals) {
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('normalen');
    }
    if (!allColors && someColors) {
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('farben');
    }
    if (!allTangents && someTangents) {
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('tangenten');
    }
    if (!allUvs2 && someUvs2) {
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('zweite-uv-ebene');
    }
    // (Der Fall „eine Einheit, mehrere Puffer" wird schon in readUnit
    // gezaehlt; hier steht nur der Fall „mehrere Einheiten, teilweise
    // vorhanden".)
    var normals = allNormals ? new Float32Array(totalVertices * 3) : null;
    var uvs = allUvs ? new Float32Array(totalVertices * 2) : null;
    // Zweite UV-Ebene nur, wenn JEDE Einheit eine hat — eine teilweise
    // gefuellte Ebene waere schlimmer als keine (die fehlenden Einheiten
    // bekaemen UV 0,0 und damit die falsche Texturstelle).
    var uvs2 = allUvs2 ? new Float32Array(totalVertices * 2) : null;
    var colors = allColors ? new Float32Array(totalVertices * 4) : null;
    var tangents = allTangents ? new Float32Array(totalVertices * 4) : null;
    var indices = [];
    var lines = [];      // Linien-Indizes, gleiche Vertexliste
    var dropped = 0;
    var vertexBase = 0;

    for (var u = 0; u < read.length; u++) {
      var unit = read[u];
      // Modellmatrix anwenden, falls eine bekannt ist. Ohne sie stehen
      // alle Teile, die der Viewer ueber die Matrix platziert, uebereinander
      // am Ursprung — sichtbar falsch, aber ohne Fehlermeldung.
      if (unit.modelMatrix) {
        var moved = applyModelMatrix(unit.positions, unit.normals, unit.modelMatrix, unit.vertexCount);
        unit.positions = moved.positions;
        if (moved.normals) unit.normals = moved.normals;
        // Spiegelung: Die Determinante ist negativ, also kehrt sich die
        // Orientierung um und das Winding der Dreiecke dreht sich mit. Wer
        // nichts tut, liefert ein Modell, dessen Vorderseite nach innen
        // zeigt — es sieht von aussen wie ein Loch aus, oder die
        // Beleuchtung liegt verkehrt. Gemessen an einer Spiegelung an x:
        // Die Flaechennormale des Dreiecks zeigte vorher +z, danach -z.
        // Die Korrektur ist billig: zwei Indizes je Dreieck tauschen.
        if (det3(unit.modelMatrix) < 0) unit.flipWinding = true;
      }
      // Kapitel 113: Die Tangente wurde hier nicht mitgenommen. Sie zeigt
      // entlang der Flaechen-U-Richtung und muss wie eine Richtung
      // transformiert werden; ihre Handedness dreht sich bei Spiegelung.
      //
      // Bewusst AUSSERHALB des Matrix-Blocks: Auch ohne Modellmatrix muss die
      // Handedness auf ±1 gebracht werden (glTF: "MUST be 1.0 or -1.0").
      // Stuende der Aufruf im Block, bekaemen nur Modelle mit Matrix eine
      // gueltige Datei.
      if (unit.tangents) {
        unit.tangents = applyModelMatrixToTangents(
          unit.tangents, unit.modelMatrix, unit.vertexCount,
          !!(unit.modelMatrix) && det3(unit.modelMatrix) < 0
        );
      }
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
            // Bei gespiegelter Modellmatrix die Reihenfolge tauschen,
            // damit die Vorderseite vorn bleibt.
            if (unit.flipWinding) {
              indices.push(a0 + vertexBase, a2 + vertexBase, a1 + vertexBase);
            } else {
              indices.push(a0 + vertexBase, a1 + vertexBase, a2 + vertexBase);
            }
          } else {
            dropped++;
          }
        }
      } else if (!unit.lineIndices) {
        // Ohne Indizes: alle Vertices als Dreiecksliste.
        //
        // Nur wenn die Einheit NICHT aus Linien besteht: Bei einem
        // Liniennetz waeren die Vertices als Dreiecke eine erfundene
        // Flaeche (siehe appendTriangles).
        for (var v = 0; v + 2 < unit.vertexCount; v += 3) {
          indices.push(vertexBase + v, vertexBase + v + 1, vertexBase + v + 2);
        }
      }
      // Linien des Mesh in die gemeinsame Vertexliste verschieben.
      if (unit.lineIndices) {
        for (var li = 0; li < unit.lineIndices.length; li++) {
          lines.push(unit.lineIndices[li] + vertexBase);
        }
      }
      vertexBase += unit.vertexCount;
    }

    if (dropped > 0) recorder.droppedTriangles = dropped;
    // Ein Modell darf aus lauter Linien bestehen (Drahtgitter).
    if (indices.length < 3 && lines.length < 2) return null;

    return {
      v: 2,
      name: (document.title || 'Extracted').substring(0, 80),
      positions: Array.prototype.slice.call(positions),
      normals: normals ? Array.prototype.slice.call(normals) : undefined,
      uvs: uvs ? Array.prototype.slice.call(uvs) : undefined,
      uvs2: uvs2 ? Array.prototype.slice.call(uvs2) : undefined,
      colors: colors ? Array.prototype.slice.call(colors) : undefined,
      tangents: tangents ? Array.prototype.slice.call(tangents) : undefined,
      indices: indices.length >= 3 ? indices : null,
      // Linien als eigenes Primitiv (glTF mode 1). Der Befund: Sie wurden
      // verworfen und nur gezaehlt — ein Drahtgittermodell ergab eine leere
      // Datei, obwohl glTF Linien aufnehmen kann.
      lines: lines.length >= 2 ? lines : null,
      doubleSided: true,
      source: 'webgl-buffer',
      meshCount: read.length,
      droppedTriangles: dropped,
      repeatedDraws: recorder.repeatedDraws || 0,
      drawCount: recorder.drawCount,
      // Instanz-Aufrufe: Wie oft wurde mehrfach gezeichnet? Die Zahl ist
      // eine Aussage ueber die Szene; die Kopien selbst sind ohne Zugriff
      // auf die Uniforms nicht rekonstruierbar.
      instanceDraws: recorder.instanceDraws || 0,
      instanceOverflow: recorder.instanceOverflow || 0,
      instanceCount: recorder.instanceCount || 0,
      // Wie viele Zeichenaufrufe fielen wegen des Limits weg? Ohne diese
      // Zahl war der Verlust unsichtbar (siehe MAX_DRAW_CALLS).
      skippedDraws: recorder.skippedDraws || 0,
      // Linien und Punkte: Sie werden nicht zu Dreiecken (siehe
      // appendTriangles). Bisher verschwanden sie still — ein Modell aus
      // Linien sah aus wie ein Modell ohne Geometrie.
      skippedPrimitives: recorder.skippedPrimitives || 0,
      // Bytes, die die Groessengrenze nicht mehr durchgelassen hat. Jeder
      // fehlende Puffer ist ein Bauteil, das im Export fehlt.
      droppedBytes: recorder.droppedBytes || 0,
      // Puffer jenseits der Anzahlgrenze (MAX_BUFFERS): eigenes Feld, weil
      // die Bytes allein die Ursache verschweigen — 216 Byte sehen nach
      // Rundungsfehler aus, 6 fehlende Puffer nicht.
      droppedBuffers: recorder.droppedBuffers || 0,
      countLimitBytes: recorder.countLimitBytes || 0,
      // Attribute, die nur ein Teil der Einheiten hatte: nicht uebernommen
      // (halb gefuellt waere falsch), aber gezaehlt.
      //
      // ACHTUNG (Kapitel 95): Das ist die Zahl der VORKOMMNISSE. Der
      // Meldungstext nennt ARTEN und passte darum nicht — gemessen: zwei
      // Einheiten mit je einer kaputten Normale ergaben 2 und damit "zwei
      // Arten von Zusatzangaben", obwohl es eine Art war.
      droppedAttributes: recorder.droppedAttributes || 0,
      // Wie viele verschiedene Attributarten wirklich verworfen wurden.
      // Diese Zahl gehoert zum Text, `droppedAttributes` bleibt fuer die
      // genaue Summe (und fuer die Meldung im Log).
      droppedAttributeKinds: droppedKindCount(),
      // Kapitel 112: Normalen, die nicht die Laenge 1 hatten und beim
      // Export normiert wurden. Getrennt vom Nullvektor: Eine schiefe
      // Normale beschreibt dieselbe Richtung (nur nicht ganz genau), ein
      // Nullvektor hat gar keine. Fuer den Nutzer ist das ein Unterschied —
      // der eine Fall ist behoben, der andere fehlt.
      skewedNormals: recorder.skewedNormals || 0,
      zeroNormals: recorder.zeroNormals || 0,
      // Skinning-Attribute: eigene Ursache, eigene Meldung (Kapitel 86).
      skinningDropped: recorder.skinningDropped || 0,
      // Vollbild-Quads, die als Blit-Schritt erkannt und verworfen wurden.
      //
      // Der Befund: Der Filter lief (recorder.filteredQuads), aber der
      // Zaehler erreichte weder Payload noch Oberflaeche. Nach der
      // Maximalfidelity-Vorgabe darf ein Filter nicht still arbeiten: Wer
      // ein flaches Modell mit vier Vertices in [-1,1] exportiert, soll
      // erfahren, dass es als Blit-Quad eingeordnet wurde.
      filteredQuads: recorder.filteredQuads || 0,
      // Textur nicht lesbar (Canvas durch fremde Quelle gesperrt).
      textureBlocked: !!recorder.textureBlocked,
      // Komprimierte Uploads: gezaehlt, nicht dekodiert (siehe Hook).
      compressedTextures: recorder.compressedTextures || 0
    };
  }

  /**
   * Pixel als PNG kodieren.
   *
   * Warum PNG und nicht rohe RGBA-Bytes: `GlbBuilder` erwartet unter
   * `imageMime` einen der glTF-Mimes. `image/png` ist der einzige, den der
   * Browser ohne Fremdbibliothek erzeugen kann — Canvas liefert
   * `toDataURL('image/png')` als Base64. Rohe RGBA waere kleiner als
   * dekodiertes PNG, aber als `image/vnd.…` nicht standardkonform und von
   * keinem Betrachter zu oeffnen.
   *
   * Asynchron, weil Canvas-Kodierung ein eigener Task ist. Deshalb bekommt
   * der Payload die Textur erst ueber den Promise-Pfad in
   * `__THREED_exportWebGLBuffers`.
   */
  function encodeTexturePng(texture, callback) {
    try {
      if (!texture || !texture.bytes || !texture.width || !texture.height) {
        callback(null);
        return;
      }
      var canvas = document.createElement('canvas');
      canvas.width = texture.width;
      canvas.height = texture.height;
      var ctx = canvas.getContext('2d');
      if (!ctx) { callback(null); return; }
      // Spiegeln, falls der Upload mit UNPACK_FLIP_Y_WEBGL lief.
      //
      // Der Befund: `flipped` wurde bei jeder erfassten Textur gesetzt —
      // und nirgends gelesen. Weder hier noch auf der Kotlin-Seite. Mit
      // FLIP_Y liegt die **erste** Zeile im GPU-Puffer unten; ohne die
      // Spiegelung landet die Textur in der GLB kopfstehend. Sichtbar,
      // aber erst nach dem Export, und dann ohne erkennbare Ursache:
      // Ein Gesicht traegt die Augen am Kinn.
      //
      // glTF kennt kein FLIP_Y — die Bilddaten muessen in der Lage
      // gespeichert werden, in der sie gelesen werden sollen.
      var flipped = !!texture.flipped;
      var imgData = ctx.createImageData(texture.width, texture.height);
      if (flipped) {
        var rowBytes = texture.width * 4;
        var rows = texture.height;
        for (var r = 0; r < rows; r++) {
          var from = (rows - 1 - r) * rowBytes;
          var to = r * rowBytes;
          imgData.data.set(
            texture.bytes.subarray ? texture.bytes.subarray(from, from + rowBytes)
              : Array.prototype.slice.call(texture.bytes, from, from + rowBytes),
            to
          );
        }
      } else {
        imgData.data.set(texture.bytes);
      }
      ctx.putImageData(imgData, 0, 0);
      // PNG statt JPEG: verlustfrei. Die Textur wird nicht neu kompressioniert,
      // und ein Alpha-Kanal bleibt erhalten.
      var url = canvas.toDataURL('image/png');
      var comma = url.indexOf(',');
      if (comma < 0) { callback(null); return; }
      callback({ base64: url.substring(comma + 1), mime: 'image/png' });
    } catch (e) {
      callback(null);
    }
  }

  // Was der Recorder wusste, als `buildPayload` ohne Flaechen abbrach
  // (Kapitel 101). Wird im `no-geometry`-Zweig gelesen und dort sofort
  // wieder geleert — ein zweiter Export darf die Punkte des ersten nicht
  // melden. (Ein Zuruecksetzen am Funktionsanfang waere toter Code: Jeder
  // Abbruchweg raeumt selbst, und ein erfolgreicher Payload liest den Wert
  // nie.)
  var _lastNoGeometry = null;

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
      // Es gab Zeichen-Einheiten, aber keine hat ein Mesh ergeben (nur
      // Linien/Punkte, oder alle Daten unbrauchbar). Dann ist der
      // Rueckfallweg unten FALSCH: Er nimmt den groessten Puffer und baut
      // daraus eine Dreiecksliste — bei einem Liniennetz erfindet er
      // Flaechen, die nie gezeichnet wurden. Gemessen:
      // drawElements(LINES, 4) ergab ein Dreieck.
      //
      // "Nichts" ist hier die ehrliche Antwort. Der Nutzer erfaehrt ueber
      // den Status `no-geometry`, dass dieser Viewer nichts hergibt.
      //
      // Der Befund (Kapitel 101): Der Recorder wusste mehr. Bei einer reinen
      // Punktwolke stand `skippedPrimitives` 6 im Recorder — sechs Punkte,
      // die verworfen wurden —, aber der Export brach hier ab, `sendPayload`
      // lief nie, und `pushMessages` haengt am Payload. Gemessen: Der Nutzer
      // hoerte nur "Keine Oberflaechen" und erfuhr nicht, dass es sechs
      // Punkte waren. Die Zahl lag vor und wurde weggeworfen.
      //
      // Warum ein eigener Zweig und nicht ein Payload mit leerer Geometrie:
      // Ein Payload ohne Flaechen ist laut Spec ungueltig (Accessor mit
      // count 0), und `build()` lehnt ihn ab. Gemeldet wird darum ohne Datei.
      _lastNoGeometry = {
        skippedPrimitives: recorder.skippedPrimitives || 0,
        droppedTriangles: recorder.droppedTriangles || 0,
        repeatedDraws: recorder.repeatedDraws || 0,
        // Auch die Aufrufe, die das 256er-Limit verschluckt hat (Kapitel 102).
        // Sie entstehen VOR dem Lesen — ein Modell, das ohnehin keine
        // Flaechen hat, verliert sie sonst doppelt: keine Datei UND keine
        // Meldung.
        skippedDraws: recorder.skippedDraws || 0
      };
      return null;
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
        // Drei Vertices: dieser Zweig kennt keinen Zeichenmodus und baut
      // immer ein Dreiecksnetz. Zwei Vertices hier zu lesen brachte nichts
      // (die Pruefung unterhalb lehnt sie ohnehin ab, und die Heuristik
      // darunter liest denselben Puffer) — gemessen, siehe Kapitel 72.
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
    // Dieser Weg baut IMMER ein Dreiecksnetz (er kennt den Modus nicht).
    // Dafuer braucht es drei Vertices — bei zweien waere es eine erfundene
    // Flaeche. Die Ausnahme gilt nur im Hauptweg (readUnit), wo der
    // Zeichenmodus bekannt ist.
    if (vertexCount < 3) return null;
    positions = positions.subarray(0, vertexCount * 3);

    // Attribute werden ueber ihren Index entdoppelt (siehe findBinding).
    var used = {};
    used[0] = true;

    // --- NORMAL, TEXCOORD_0, COLOR_0 ---
    // Nur uebernehmen, wenn die Laenge exakt zur Vertexzahl passt. Ein
    // Puffer mit anderer Laenge gehoert zu einem anderen Mesh — ihn
    // zuzuordnen wuerde die Geometrie stillschweigend verfaelschen.
    // Der Befund: Auch dieser Weg verwarf Attribute still. Ein UV-Puffer,
    // der zu kurz fuer die Vertexzahl ist (haeufig, wenn eine Seite den
    // Positionspuffer fuer mehrere Meshes teilt und je Mesh eigene UVs
    // hochlaedt), fiel weg — `droppedAttributes` blieb 0. Gemessen: sechs
    // Positionen, drei UVs -> uvs fehlt, Zaehler 0. Der Hauptweg zaehlt
    // seit Kapitel 79; dieser Weg muss dieselbe Aussage liefern, sonst
    // haengt die Meldung davon ab, welcher Pfad gegriffen hat.
    // VEC3 ist nicht eindeutig: NORMAL und COLOR_0 als RGB haben dieselbe
    // Form (glTF erlaubt COLOR_0 mit drei Komponenten).
    //
    // Der Befund: Dieser Weg nahm jedes VEC3 als Normale. Eine VEC3-Farbe
    // (0.2, 0.4, 0.6) wurde damit als Normale geschrieben: Das Modell
    // bekommt falsche Beleuchtung, und die Vertexfarben fehlen. Gemessen:
    // colors undefined, normals [0.2, 0.4, 0.6]. Der Hauptweg
    // unterscheidet seit langem (hasNormalShape).
    //
    // Die Form entscheidet (hasNormalShape: Einheitsvektor oder negative
    // Anteile), die Lage ordnet nur. Ein VEC3 direkt hinter der Position
    // (Index 1) ist konventionsgemaess die Normale.
    var vec3Kandidaten = [];
    for (var v3 = 0; v3 < attribBindings.length; v3++) {
      var c3 = attribBindings[v3];
      if (!c3 || c3.size !== 3 || !isFloatBinding(c3)) continue;
      if (!c3.buffer || used[v3] || c3.divisor > 0) continue;
      vec3Kandidaten.push(c3);
    }
    // Keine Sortierung: Die Schleife prueft je Kandidat die Form selbst.
    // Eine Sortierung nach Form waere wirkungslos (in einer Gegenprobe
    // nachgewiesen) — jeder Kandidat landet in genau einem der beiden
    // Faecher. Die Lage wirkt nur ueber die Reihenfolge, in der
    // vec3Kandidaten gefuellt wird (Index aufsteigend).
    var normalBinding = null, color3Binding = null;
    // Kapitel 95: eine Liste, siehe Kommentar im v2-Zweig.
    var nonFiniteBindings = [];
    for (var v3k = 0; v3k < vec3Kandidaten.length; v3k++) {
      // Kapitel 93: unbrauchbare Werte sind weder Normale noch Farbe.
      if (nonFiniteBroken(vec3Kandidaten[v3k], 3, vertexCount)) {
        nonFiniteBindings.push(vec3Kandidaten[v3k]);
      } else if (hasNormalShape(vec3Kandidaten[v3k], vertexCount)) {
        if (!normalBinding) normalBinding = vec3Kandidaten[v3k];
      } else if (!color3Binding) {
        color3Binding = vec3Kandidaten[v3k];
      }
    }
    if (!normalBinding && !color3Binding && !nonFiniteBindings.length && vec3Kandidaten.length > 0) {
      normalBinding = vec3Kandidaten[0];   // im Zweifel Normale (Doku 73.4)
    }
    var normals = normalBinding ? readAttribute(normalBinding, 3, vertexCount) : null;
    if (normals && normals.length !== vertexCount * 3) normals = null;
    if (normals) {
      var nm1 = normalizeNormals(normals);
      normals = nm1.values;
      if (nm1.schief > 0) {
        recorder.skewedNormals = (recorder.skewedNormals || 0) + nm1.schief;
      }
      if (nm1.nullen > 0) {
        recorder.zeroNormals = (recorder.zeroNormals || 0) + nm1.nullen;
      }
    }
    if (normalBinding && !normals) {
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('normalen');
    }
    if (normalBinding) used[normalBinding.index] = true;

    var uvBinding = findBinding(1, 2, used);
    // Kapitel 93: eine UV-Ebene mit NaN ist unbrauchbar.
    //
    // Kapitel 95: Sie wird trotzdem als BENUTZT markiert. Sonst fand
    // `findBinding(2, 2, used)` gleich danach DASSELBE Layout als zweite
    // UV-Ebene, verwarf es ein zweites Mal und zaehlte es ein zweites Mal.
    // Gemessen: eine UV-Ebene mit NaN ergab v1 Vorkommnisse 2 statt 1 bei
    // richtiger Artenzahl.
    if (uvBinding && nonFiniteBroken(uvBinding, 2, vertexCount)) {
      nonFiniteBindings.push(uvBinding);
      used[uvBinding.index] = true;
      uvBinding = null;
    }
    var uvs = uvBinding ? readAttribute(uvBinding, 2, vertexCount) : null;
    if (uvs && uvs.length !== vertexCount * 2) uvs = null;
    if (uvBinding && !uvs) {
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('texturkoordinaten');
    }
    if (uvBinding) used[uvBinding.index] = true;

    // Zweite UV-Ebene (TEXCOORD_1).
    //
    // Der Befund: Dieser Weg las nur EIN VEC2-Attribut. Modelle mit
    // Lightmap oder Detailtextur tragen zwei, und der Hauptweg kann beide
    // seit Kapitel 67 (`uvs2`). Der Rueckfallweg verwarf die zweite Ebene
    // still — gemessen: zwei VEC2-Puffer, kein drawArrays -> uvs da,
    // uvs2 fehlt. Eine Lightmap-Textur landet damit auf der falschen Ebene
    // oder gar nicht.
    var uv2Binding = findBinding(2, 2, used);
    if (uv2Binding && nonFiniteBroken(uv2Binding, 2, vertexCount)) {
      nonFiniteBindings.push(uv2Binding);
      used[uv2Binding.index] = true;
      uv2Binding = null;
    }
    var uvs2 = uv2Binding ? readAttribute(uv2Binding, 2, vertexCount) : null;
    if (uvs2 && uvs2.length !== vertexCount * 2) uvs2 = null;
    // Dieselbe Regel auf diesem Weg (Kapitel 89): ohne erste Ebene keine
    // zweite. Gemessen: UV0 zu kurz, UV1 vollstaendig -> uvs null,
    // uvs2 gesetzt, und die Datei haette nur TEXCOORD_1.
    if (!uvs && uvs2) {
      uvs2 = null;
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('zweite-uv-ebene');
    }
    if (uv2Binding && !uvs2) {
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('zweite-uv-ebene');
    }
    if (uv2Binding) used[uv2Binding.index] = true;

    // VEC4 ist nicht eindeutig: COLOR_0 (RGBA) und TANGENT (xyz + Vorzeichen
    // in w) haben dieselbe Form.
    //
    // Der Befund: Dieser Weg nahm das erste VEC4 als Farbe — war es eine
    // Tangente, wurde eine Richtung als Farbe geschrieben (das Modell wird
    // rosa) und die Tangente fehlte. Genau der Fehler aus Kapitel 73, nur
    // auf dem anderen Pfad. Gemessen: VEC4 (-0.7, 0, 0.7, -1) an Index 6
    // ergab colors [-0.7, 0, 0.7, -1] und tangents undefined.
    //
    // Unterschieden wird wie im Hauptweg an der Werteverteilung
    // (hasTangentShape): w fast immer ±1 und die Richtung auch negativ.
    // Ein VEC4 mit negativen Komponenten kann keine Farbe sein — glTF
    // erlaubt Farben ausserhalb [0,1] zwar, aber nicht als Regelfall.
    // ERST suchen, DANN zuordnen.
    //
    // Der erste Anlauf nahm `findBinding(3, 4, used)` und fragte danach, ob
    // es eine Tangente ist. Lag ausserdem eine echte Farbe vor, war sie an
    // dieser Stelle schon uebersprungen — `findBinding` liefert nur EIN
    // Layout, und `used` markiert es erst danach. Gemessen: Farbe an Index
    // 3, Tangente an Index 6 -> colors da, tangents FEHLT.
    //
    // Jetzt werden alle freien VEC4-Layouts durchgesehen und nach Form
    // verteilt: was wie eine Tangente aussieht (w fast immer ±1, Richtung
    // auch negativ), wird Tangente; der Rest ist Farbe.
    var vec4Kandidaten = [];
    for (var v4 = 0; v4 < attribBindings.length; v4++) {
      var cand4 = attribBindings[v4];
      // `isFloatBinding` prueft nur, ob der Typ bekannt ist — trotz des
      // Namens. JOINTS_0 ist UBYTE und muss mitgesammelt werden, sonst
      // bleibt es unerkannt und wird gar nicht erst geprueft.
      if (!cand4 || cand4.size !== 4 || !typeInfo(cand4.type)) continue;
      if (!cand4.buffer || used[v4] || cand4.divisor > 0) continue;
      vec4Kandidaten.push(cand4);
    }
    // Ein VEC4 an Index 3 ist konventionsgemaess COLOR_0; eine Tangente
    // steht bei Engines hinter den UV-Ebenen. Die Form entscheidet, die
    // Lage ordnet nur.
    vec4Kandidaten.sort(function (a, b) {
      var at = hasTangentShape(a, vertexCount) ? 1 : 0;
      var bt = hasTangentShape(b, vertexCount) ? 1 : 0;
      if (at !== bt) return at - bt;      // Farbe zuerst
      return a.index - b.index;
    });
    // Kapitel 131: dieselbe Paar-Regel wie im Hauptweg — vorab klaeren, ob
    // es einen Knochen-Index-Kandidaten gibt.
    // Kapitel 133: und die Gegenrichtung — ein Index braucht ein Gewicht.
    var hatWeightKandidat = false;
    for (var hw = 0; hw < vec4Kandidaten.length; hw++) {
      var wkand = vec4Kandidaten[hw];
      if (hasWeightShape(wkand, vertexCount, true)) { hatWeightKandidat = true; break; }
    }
    var hatJointKandidat = false;
    for (var hj = 0; hj < vec4Kandidaten.length; hj++) {
      if (hasJointShape(vec4Kandidaten[hj], vertexCount, hatWeightKandidat)) { hatJointKandidat = true; break; }
    }
    var colorBinding = null;
    var tangentBinding = null;
    var jointBinding = null, weightBinding = null;
    for (var vk = 0; vk < vec4Kandidaten.length; vk++) {
      var kandidat = vec4Kandidaten[vk];
      if (nonFiniteBroken(kandidat, 4, vertexCount)) {
        nonFiniteBindings.push(kandidat);
      } else if (hasTangentShape(kandidat, vertexCount)) {
        if (!tangentBinding) tangentBinding = kandidat;
      } else if (hasJointShape(kandidat, vertexCount, hatWeightKandidat)) {
        // Knochen-Indizes als Farbe geschrieben sind eine schwarze
        // Vertexfarbe (alle Indizes 0). Erkannt, verworfen, gezaehlt.
        if (!jointBinding) jointBinding = kandidat;
      } else if (!colorBinding && !hasWeightShape(kandidat, vertexCount, hatJointKandidat)) {
        colorBinding = kandidat;
      } else if (!weightBinding) {
        // Gewichte summieren sich je Vertex zu 1 — das tut keine Farbe.
        weightBinding = kandidat;
      }
    }
    // Nichts passt auf „Farbe" (etwa zwei Tangenten): das erste bleibt
    // Farbe, damit kein Layout ungenutzt liegen bleibt.
    //
    // NICHT, wenn das erste als JOINTS_0/WEIGHTS_0 erkannt wurde: Dann war
    // die Verwerfung Absicht, und der Rueckfall machte sie zunichte.
    // Gemessen: JOINTS UBYTE@8 -> jointBinding gesetzt, danach setzte
    // dieser Zweig colorBinding auf dasselbe Layout, und colors enthielt
    // wieder [0,0,0,0] (droppedAttributes 0).
    if (!colorBinding && !tangentBinding && !jointBinding && !weightBinding &&
        !nonFiniteBindings.length && vec4Kandidaten.length > 0) {
      colorBinding = vec4Kandidaten[0];
    }
    // Eine VEC3-Farbe ist auch eine Farbe: glTF erlaubt COLOR_0 mit drei
    // Komponenten. Sie wird auf RGBA erweitert wie im Hauptweg; ohne
    // Alpha waere der Puffer zu kurz.
    // Verworfene Skinning-Attribute zaehlen: Ein GLB ohne Skelett kann mit
    // JOINTS_0/WEIGHTS_0 nichts anfangen, aber der Verlust darf nicht still
    // sein (Kapitel 85).
    // Ohne `!colorBinding`: siehe die Begruendung im Hauptweg. Das
    // Skinning-Attribut wird unabhaengig davon verworfen, ob eine Farbe
    // daneben liegt.
    if (jointBinding) recorder.skinningDropped = (recorder.skinningDropped || 0) + 1;
    if (weightBinding) recorder.skinningDropped = (recorder.skinningDropped || 0) + 1;
    // Kapitel 93: unbrauchbare Werte verworfen und gemeldet.
    if (nonFiniteBindings.length) {
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + nonFiniteBindings.length;
      for (var nfb = 0; nfb < nonFiniteBindings.length; nfb++) {
        markDropped(nonFiniteKind(nonFiniteBindings[nfb]));
      }
    }
    var colors = colorBinding ? readAttribute(colorBinding, 4, vertexCount) : null;
    if (colors && colors.length !== vertexCount * 4) colors = null;
    if (colorBinding && !colors) {
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('farben');
    }
    var tangents = tangentBinding ? readAttribute(tangentBinding, 4, vertexCount) : null;
    if (tangents && tangents.length !== vertexCount * 4) tangents = null;
    // Dieselbe Luecke wie im v2-Zweig (Kapitel 95): kein Zaehler.
    if (tangentBinding && !tangents) {
      recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
      markDropped('tangenten');
    }
    if (tangentBinding) used[tangentBinding.index] = true;
    // RGB-Farbe auf RGBA erweitern (glTF erlaubt beides, der Builder
    // schreibt COLOR_0 als VEC4).
    if (!colors && color3Binding) {
      var rgb3 = readAttribute(color3Binding, 3, vertexCount);
      if (!rgb3 || rgb3.length !== vertexCount * 3) {
        // Der Befund: Ein VEC3-Layout, das als Farbe erkannt wurde, aber
        // nicht (vollstaendig) lesbar ist, verschwand ohne Meldung —
        // `droppedAttributes` blieb 0. Gemessen: VEC3-Farbe mit Werten fuer
        // zwei von drei Vertices -> colors fehlt, droppedAttributes 0.
        // Gemeldet wird hier, nicht am VEC4-Zaehler oben: Dort haette
        // colorBinding auf ein VEC4 gezeigt, das es nicht gibt.
        recorder.droppedAttributes = (recorder.droppedAttributes || 0) + 1;
        markDropped('farben');
      }
      if (rgb3 && rgb3.length === vertexCount * 3) {
        colors = new Float32Array(vertexCount * 4);
        for (var ci = 0; ci < vertexCount; ci++) {
          colors[ci * 4] = rgb3[ci * 3];
          colors[ci * 4 + 1] = rgb3[ci * 3 + 1];
          colors[ci * 4 + 2] = rgb3[ci * 3 + 2];
          colors[ci * 4 + 3] = 1;
        }
      }
    }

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
      // Zweite UV-Ebene: Der Hauptweg kann sie, dieser Weg jetzt auch
      // (siehe Kommentar oben). Ohne das Feld fehlte eine Lightmap
      // vollstaendig, ohne Meldung.
      uvs2: uvs2 ? Array.prototype.slice.call(uvs2) : undefined,
      colors: colors ? Array.prototype.slice.call(colors) : undefined,
      // Tangente: VEC4 wie eine Farbe, aber andere Bedeutung — ohne
      // diese Unterscheidung wurde eine Richtung als Farbe geschrieben.
      tangents: tangents ? Array.prototype.slice.call(tangents) : undefined,
      indices: indices,
      doubleSided: true,
      source: 'webgl-buffer',
      drawCount: recorder.drawCount,
      // Verlustmeldungen auch auf diesem Weg.
      //
      // Der Befund: Dieser Rueckfallweg (Seiten ohne Attribut-Layout, etwa
      // mit Vertex-Array-Objekten) schrieb nur `drawCount`. Gemessen: 300
      // Zeichenaufrufe, davon 44 ueber dem Limit -> `skippedDraws` stand im
      // Recorder, der Payload enthielt das Feld nicht, der Parser setzte 0.
      // 44 fehlende Meshes, kein Wort. Die Verlustfelder wurden bei den
      // anderen Meldungen (Kapitel 55, 58, 61, 62) nachgezogen — hier nicht.
      meshCount: 1,
      // Der Befund (Kapitel 96): Hier stand eine feste 0. Der Zaehler
      // darueber (Zeile ~3468) setzt `recorder.droppedTriangles`, aber
      // dieser Payload schrieb das Literal — gemessen: acht Vertices, vier
      // Dreiecke davon zwei ungueltig -> `indices` enthielt korrekt zwei
      // Dreiecke, `droppedTriangles` war 0, und die Meldung "Dreiecke
      // fehlen" erschien nie. Der Verlust war still, obwohl der Zaehler
      // direkt daneben stand.
      droppedTriangles: recorder.droppedTriangles || 0,
      repeatedDraws: recorder.repeatedDraws || 0,
      instanceDraws: recorder.instanceDraws || 0,
      instanceOverflow: recorder.instanceOverflow || 0,
      instanceCount: recorder.instanceCount || 0,
      skippedDraws: recorder.skippedDraws || 0,
      skippedPrimitives: recorder.skippedPrimitives || 0,
      droppedBytes: recorder.droppedBytes || 0,
      // Puffer jenseits der Anzahlgrenze (MAX_BUFFERS): eigenes Feld, weil
      // die Bytes allein die Ursache verschweigen — 216 Byte sehen nach
      // Rundungsfehler aus, 6 fehlende Puffer nicht.
      droppedBuffers: recorder.droppedBuffers || 0,
      countLimitBytes: recorder.countLimitBytes || 0,
      // Attribute, die nur ein Teil der Einheiten hatte: nicht uebernommen
      // (halb gefuellt waere falsch), aber gezaehlt.
      //
      // ACHTUNG (Kapitel 95): Das ist die Zahl der VORKOMMNISSE. Der
      // Meldungstext nennt ARTEN und passte darum nicht — gemessen: zwei
      // Einheiten mit je einer kaputten Normale ergaben 2 und damit "zwei
      // Arten von Zusatzangaben", obwohl es eine Art war.
      droppedAttributes: recorder.droppedAttributes || 0,
      // Wie viele verschiedene Attributarten wirklich verworfen wurden.
      // Diese Zahl gehoert zum Text, `droppedAttributes` bleibt fuer die
      // genaue Summe (und fuer die Meldung im Log).
      droppedAttributeKinds: droppedKindCount(),
      // Kapitel 112: Normalen, die nicht die Laenge 1 hatten und beim
      // Export normiert wurden. Getrennt vom Nullvektor: Eine schiefe
      // Normale beschreibt dieselbe Richtung (nur nicht ganz genau), ein
      // Nullvektor hat gar keine. Fuer den Nutzer ist das ein Unterschied —
      // der eine Fall ist behoben, der andere fehlt.
      skewedNormals: recorder.skewedNormals || 0,
      zeroNormals: recorder.zeroNormals || 0,
      // Skinning-Attribute: eigene Ursache, eigene Meldung (Kapitel 86).
      skinningDropped: recorder.skinningDropped || 0,
      filteredQuads: recorder.filteredQuads || 0,
      textureBlocked: !!recorder.textureBlocked,
      compressedTextures: recorder.compressedTextures || 0
    };
  }

  /**
   * Von Android aufgerufen (FAB "Extrahieren", zweite Stufe).
   * Liefert die rekonstruierte Geometrie als JSON an die Brücke.
   */
  window.__THREED_exportWebGLBuffers = function () {
    var bridge = (typeof ThreeDBridge !== 'undefined') ? ThreeDBridge : null;
    if (!bridge) return 'no-bridge';
    // Reihenfolge: erst die URSACHE, dann das Symptom (Kapitel 103).
    //
    // Der Befund: Hier stand
    //   if (recorded.length === 0) return 'no-buffers';
    //   if (recorder.oversize && recorded.length === 0) return 'too-large';
    // Die erste Zeile ist immer wahr, wenn die zweite wahr waere — `too-large`
    // war damit UNERREICHBAR. Gemessen: ein Puffer mit 28 MB (ueber der
    // 24-MB-Grenze) ergab `oversize true`, `droppedBytes 28 MB` und den
    // Status `no-buffers`. Die App behandelt `no-buffers` nicht, die Kette
    // lief weiter und meldete am Ende "Keine exportierbare Szene gefunden" —
    // obwohl die Szene da war und nur zu gross.
    if (recorder.oversize && recorded.length === 0) return 'too-large';
    if (recorded.length === 0) return 'no-buffers';

    var payload;
    try {
      payload = buildPayload();
    } catch (e) {
      return 'error: ' + e.message;
    }
    if (!payload) {
      // Der Befund gehoert zum Status, nicht in eine eigene Bruecke: Der
      // Rueckgabewert ist der einzige Kanal, der den Abbruch ueberlebt
      // (Kapitel 101). Format: "no-geometry:6:0:0:0" — Punkte, verworfene
      // Dreiecke, Wiederholungen, verschluckte Aufrufe (Kapitel 102). Ohne
      // Befund bleibt es beim alten Wort.
      var ng = _lastNoGeometry;
      _lastNoGeometry = null;
      if (ng && (ng.skippedPrimitives || ng.droppedTriangles ||
                 ng.repeatedDraws || ng.skippedDraws)) {
        return 'no-geometry:' + ng.skippedPrimitives + ':' +
          ng.droppedTriangles + ':' + ng.repeatedDraws + ':' + ng.skippedDraws;
      }
      return 'no-geometry';
    }

    // Textur anhaengen, falls eine erfasst wurde. Die Kodierung ist
    // asynchron (Canvas), die Bruecke synchron — deshalb wird der Payload
    // erst im Rueckruf abgeschickt. Ist keine Textur da, geht er sofort
    // raus: Der haeufige Fall darf nicht auf einen Timer warten.
    if (!capturedTexture) {
      return sendPayload(bridge, payload);
    }
    // Der Rueckruf laeuft synchron (Canvas kodiert im selben Task) und wird
    // in jedem Fall genau einmal gerufen — auch wenn die Kodierung
    // scheitert, dann mit null. Geometrie ist wichtiger als die Textur:
    // Der Payload geht immer raus.
    try {
      encodeTexturePng(capturedTexture, function (encoded) {
        if (encoded) {
          payload.imageBase64 = encoded.base64;
          payload.imageMime = encoded.mime;
        }
        sendPayload(bridge, payload);
      });
    } catch (e) {
      return sendPayload(bridge, payload);
    }
    return 'payload-sent';
  };

  /**
   * Payload an die Bruecke geben und die Aufzeichnung zuruecksetzen.
   * Ausgelagert, damit der Textur-Pfad denselben Abschluss benutzt.
   */
  function sendPayload(bridge, payload) {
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
  }
})();
