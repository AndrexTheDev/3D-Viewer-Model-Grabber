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

  // ------------------------------------------------------------------
  // 1. Modell-Erkennung (URL-Endung / Query / Content-Type)
  // ------------------------------------------------------------------
  var MODEL_EXTENSIONS = [
    '.glb', '.gltf', '.bin', '.obj', '.mtl', '.fbx', '.usdz', '.usd',
    '.stl', '.ply', '.dae', '.3mf', '.splat', '.spz', '.zip'
  ];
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

  function sendModelData(url, buffer, mimeType, source) {
    var bridge = BRIDGE();
    if (!bridge) return;
    try {
      var base64 = arrayBufferToBase64(buffer);
      bridge.onModelData(url, base64, mimeType || '', source || 'js-hook');
    } catch (e) {
      // Base64-Übertragung fehlgeschlagen (z. B. zu groß) → URL melden,
      // Android lädt dann nativ (HttpURLConnection) nach.
      try { bridge.onDetectedModel(url, 'unknown', source || 'js-hook'); } catch (ignored) {}
    }
  }

  // ------------------------------------------------------------------
  // 3. fetch() abfangen
  // ------------------------------------------------------------------
  var originalFetch = window.fetch.bind(window);
  window.fetch = function (input, init) {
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

  XMLHttpRequest.prototype.open = function (method, url) {
    this.__threedUrl = url;
    this.__threedMethod = method;
    return originalXhrOpen.apply(this, arguments);
  };

  XMLHttpRequest.prototype.send = function (body) {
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
  URL.createObjectURL = function (obj) {
    var blobUrl = originalCreateObjectURL(obj);
    try {
      if (obj instanceof Blob && (isModelMime(obj.type) || obj.size > 1024 * 50)) {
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
  var observer = new MutationObserver(function () {
    if (scanTimer) clearTimeout(scanTimer);
    scanTimer = setTimeout(scanDom, 1500); // gedrosselt
  });
  if (document.documentElement) {
    observer.observe(document.documentElement, { childList: true, subtree: true });
  }
})();
