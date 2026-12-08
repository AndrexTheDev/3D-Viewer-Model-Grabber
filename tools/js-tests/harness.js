/*
 * ThreeD — Testgerüst für die JavaScript-Schicht.
 *
 * Warum das nötig war: `hooks.js`, `three_export.js`, `babylon_export.js` und
 * `decode_glb.js` liefen bisher in *keinem* automatisierten Test. Sie wurden
 * nur mit `node --check` auf Syntax geprüft. Genau dort lag aber eine ganze
 * Klasse von Fehlern, die nichts mit Syntax zu tun hat:
 *
 *  - ein Bezeichner, der nie definiert wurde (`SIBLING_EXTENSIONS`)
 *  - eine Szene, die nur unter einem Namen gesucht wird, den die Seite
 *    nicht benutzt
 *  - ein Export, der Animationen fallen lässt, weil eine Option fehlt
 *
 * Solche Fehler sind syntaktisch einwandfrei. Man sieht sie erst, wenn das
 * Skript gegen eine Seite läuft.
 *
 * Dieses Gerüst baut eine Seitenumgebung so weit nach, dass die Skripte
 * wirklich ausgeführt werden: `window`, `document`, `fetch`, Blob-URLs,
 * Canvas und eine WebGL-Attrappe, die Puffer aufzeichnet. Der Aufruf läuft
 * in einem eigenen `vm`-Kontext, damit ein Skript die Testumgebung nicht
 * verändern kann.
 *
 * Aufruf über tools/test-js.sh (Node.js, keine Abhängigkeiten).
 */
'use strict';

const fs = require('fs');
const path = require('path');
const vm = require('vm');

const ASSETS = path.join(__dirname, '..', '..', 'app', 'src', 'main', 'assets', 'js');

/** Liest ein Skript aus den App-Assets. */
function readScript(name) {
  return fs.readFileSync(path.join(ASSETS, name), 'utf8');
}

/**
 * Zeichnet auf, was über die Brücke an die App geht.
 * Entspricht `ThreeDBridge` in JsBridge.kt — dieselben 13 Methoden.
 */
function createBridge() {
  const calls = {
    modelData: [],
    detected: [],
    errors: [],
    messages: [],
    sceneExported: [],
    geometry: [],
    expectations: [],
    contents: [],
    sceneContents: [],
    exports: new Map(),
    decodes: []
  };

  const bridge = {
    // from hooks.js
    onModelData: (url, base64, mime, source) =>
      calls.modelData.push({ url, base64, mime, source }),
    onDetectedModel: (url, format, source) => calls.detected.push({ url, format, source }),

    // from the scene exporters
    onSceneExported: (base64, engine) => calls.sceneExported.push({ base64, engine, jobId: '' }),
    onSceneExportedWithJob: (base64, engine, jobId) =>
      calls.sceneExported.push({ base64, engine, jobId }),
    setExportExpectation: (jobId, animations, skins) =>
      calls.expectations.push({ jobId, animations, skins }),
    setExportContent: (jobId, materials, textures, morphs) =>
      calls.contents.push({ jobId, materials, textures, morphs }),
    setExportSceneContent: (jobId, lights, cameras, metadata) =>
      calls.sceneContents.push({ jobId, lights, cameras, metadata }),

    // chunked transfer
    beginSceneExport: (jobId, engine, bytes) => {
      calls.exports.set(jobId, { engine, expected: bytes, chunks: [] });
      return true;
    },
    appendSceneExportChunk: (jobId, base64) => {
      const job = calls.exports.get(jobId);
      if (job) job.chunks.push(base64);
      return !!job;
    },
    finishSceneExport: (jobId) => {
      const job = calls.exports.get(jobId);
      if (job) job.finished = true;
      return !!job;
    },

    // errors and the WebGL fallback
    onExportError: (message) => calls.errors.push(message),
    onGeometryPayload: (json) => calls.geometry.push(json),
    onDecodeFinished: (jobId, ok, message) => calls.decodes.push({ jobId, ok, message }),

    // decoders
    getDecoderAsset: () => '',
    getDecoderPath: (kind) => `https://threed.local/decoders/${kind}/`
  };

  return { bridge, calls };
}

/**
 * Baut einen minimalen DOM-Knoten.
 * `querySelectorAll` liefert die Kinder, die zum Selektor passen — mehr
 * brauchen die Skripte nicht, und mehr nachzubauen würde die Tests an
 * Attrappen koppeln statt an Verhalten.
 */
function createDom(options) {
  const opts = options || {};
  const listeners = {};

  /**
   * Minimale 2D-Canvas-Attrappe.
   *
   * Sie haelt die Pixel, damit `getImageData` genau das zurueckgibt, was
   * `putImageData` geschrieben hat. `toDataURL` liefert einen festen
   * PNG-Kopf — die Bytes selbst sind fuer die Tests ohne Bedeutung, wohl
   * aber, dass ein gueltiger data-URL-Strom entsteht.
   */
  function make2d(canvas) {
    const state = { pixels: null, width: canvas.width || 0, height: canvas.height || 0 };
    // `toDataURL` haengt am Canvas, nicht am Kontext (echte API).
    if (!canvas.toDataURL) {
      canvas.toDataURL = () =>
        'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==';
    }
    // Die zuletzt geschriebenen Pixel bleiben am Canvas haengen.
    //
    // Warum: Ein Test, der nur prueft, DASS eine Textur ankommt, merkt
    // nicht, wenn sie kopfsteht. Der Fehler ist aber genau das — ein
    // FLIP_Y-Upload ohne Spiegelung. Dafuer muss der Test die Pixel sehen.
    // `canvas.__pixels` ist { width, height, data } wie ImageData.
    const ctx = {
      createImageData(w, h) {
        return { width: w, height: h, data: new Uint8ClampedArray(w * h * 4) };
      },
      putImageData(img) {
        state.pixels = img;
        canvas.__pixels = img;
      },
      getImageData(x, y, w, h) {
        // Gesperrtes Canvas: Der Browser wirft hier einen SecurityError,
        // wenn das Bild von einer fremden Adresse ohne CORS stammt. Der
        // Hook faengt das ab und setzt `textureBlocked` — ohne diesen
        // Schalter waere der Fall nicht testbar.
        if (opts.taintedCanvas) {
          const err = new Error('The canvas has been tainted by cross-origin data.');
          err.name = 'SecurityError';
          throw err;
        }
        if (state.pixels && state.pixels.width === w && state.pixels.height === h) {
          return state.pixels;
        }
        return { width: w, height: h, data: new Uint8ClampedArray(w * h * 4) };
      },
      drawImage() { /* Attrappe: Inhalt egal, nur der Aufruf zaehlt */ },
      translate() {}, scale() {}
    };
    canvas.__ctx2d = ctx;
    return ctx;
  }

  function makeElement(tag, attrs) {
    const attributes = Object.assign({}, attrs || {});
    const el = {
      tagName: String(tag).toUpperCase(),
      nodeType: 1,
      textContent: attributes.__text || '',
      style: {},
      children: [],
      getAttribute: (name) => (name in attributes ? attributes[name] : null),
      setAttribute: (name, value) => {
        attributes[name] = value;
      },
      hasAttribute: (name) => name in attributes,
      appendChild(child) {
        this.children.push(child);
        return child;
      },
      addEventListener() {},
      removeEventListener() {},
      // Kein echtes WebGL: Die Attrappe merkt sich, was hochgeladen wird.
      // Fuer '2d' gibt es eine minimale Pixel-Attrappe (createImageData,
      // putImageData, toDataURL) — sie braucht der Texturpfad in hooks.js,
      // um RGBA-Bytes in PNG zu kodieren.
      getContext: (type) => {
        if (type === '2d') { make2d(el); return el.__ctx2d; }
        return opts.canvasContext && (type === 'webgl' || type === 'webgl2' ||
          type === 'experimental-webgl')
          ? opts.canvasContext
          : null;
      }
    };
    if (attributes.__children) {
      attributes.__children.forEach((child) => el.children.push(child));
    }
    return el;
  }

  const scripts = (opts.scripts || []).map((text) => makeElement('script', { __text: text }));

  const document = {
    title: opts.title || 'Testseite',
    readyState: opts.readyState || 'complete',
    __created: [],
    documentElement: makeElement('html'),
    body: makeElement('body'),
    // Erzeugte Elemente werden gesammelt (`document.__created`), damit ein
    // Test an die Canvas herankommt, die hooks.js zum Kodieren anlegt.
    // Ohne das laesst sich die gespiegelte Textur nicht pruefen — und genau
    // das ist der Fehler, um den es geht.
    createElement: (tag) => {
      const el = makeElement(tag);
      document.__created.push(el);
      return el;
    },
    createElementNS: (ns, tag) => {
      const el = makeElement(tag);
      document.__created.push(el);
      return el;
    },
    querySelectorAll(selector) {
      if (selector === 'script') return scripts;
      if (selector === 'canvas') return opts.canvases || [];
      if (selector === '*') return [document.documentElement, document.body].concat(opts.all || []);
      // model-viewer, a-asset-item, source, a[href] — eine Liste genügt
      return (opts.elements || []).filter((el) => {
        const wanted = selector.split(',').map((s) => s.trim().toLowerCase());
        const tag = el.tagName.toLowerCase();
        return wanted.some((w) => w === tag || w.replace(/\[href\]$/, '') === tag ||
          (w === 'source' && tag === 'source'));
      });
    },
    getElementById: () => null,
    addEventListener(type, fn) {
      (listeners[type] = listeners[type] || []).push(fn);
    },
    removeEventListener() {}
  };

  return { document, listeners, makeElement };
}

/**
 * Führt ein Skript in einer nachgebauten Seite aus.
 *
 * @param {object} o
 * @param {string} o.script      Quelltext
 * @param {object} o.bridge      ThreeDBridge-Attrappe
 * @param {object} [o.window]    zusätzliche Globals für die Seite (THREE, BABYLON …)
 * @param {object} [o.dom]       Ergebnis von createDom()
 * @param {boolean} [o.installFetch] eine fetch-Attrappe bereitstellen
 * @returns {{ sandbox: object, dom: object, run: Function }}
 */
function runScript(o) {
  const domOptions = Object.assign({ canvasContext: o.canvasContext }, o.domOptions || {});
  const domState = o.dom || createDom(domOptions);
  const sandbox = {};

  // --- Browser-Grundlagen ------------------------------------------------
  sandbox.console = { log() {}, warn() {}, error() {}, info() {} };
  sandbox.setTimeout = (fn) => {
    // Aufgaben sofort ausführen: Die Chunk-Übertragung läuft über eine
    // Makrotask-Kette, die sonst den Test nie beenden würde.
    try {
      fn();
    } catch (e) {
      /* Fehler gehören dem Skript, nicht dem Test */
    }
    return 0;
  };
  sandbox.clearTimeout = () => {};
  sandbox.setInterval = () => 0;
  sandbox.clearInterval = () => {};
  sandbox.performance = { now: () => Date.now() };
  sandbox.navigator = { userAgent: 'Mozilla/5.0 (X11; Linux x86_64) Chrome/126.0.0.0' };
  sandbox.document = domState.document;
  sandbox.location = { href: o.pageUrl || 'https://example.com/viewer' };
  sandbox.MutationObserver = function () {
    this.observe = () => {};
    this.disconnect = () => {};
  };
  // Canvas: Mit `canvasContext` liefert getContext einen echten
  // (Attrappen-)WebGL-Kontext. Das braucht der Test, der prüft, ob der
  // getContext-Patch greift — dort entsteht der Kontext erst nach dem
  // Laden des Skripts, wie auf einer echten Seite.
  sandbox.HTMLCanvasElement = function () {};
  sandbox.HTMLCanvasElement.prototype.getContext = function (type) {
    if (o.canvasContext && (type === 'webgl' || type === 'webgl2' ||
        type === 'experimental-webgl')) {
      return o.canvasContext;
    }
    return null;
  };

  // Blob + Blob-URLs: hooks.js liest Blobs über arrayBuffer(), und
  // URL.createObjectURL wird überwacht. Beides wird nachgebaut, damit der
  // Pfad „Modell kommt als blob:-URL" wirklich durchläuft.
  const blobs = new Map();
  let blobCounter = 0;
  sandbox.Blob = function (parts, opts) {
    this.parts = parts || [];
    this.type = (opts && opts.type) || '';
    this.size = this.parts.reduce((n, p) => n + (p.byteLength || p.length || 0), 0);
    this.arrayBuffer = () => {
      const arrays = this.parts.map((p) =>
        p instanceof Uint8Array ? p : new Uint8Array(p)
      );
      const total = arrays.reduce((n, a) => n + a.length, 0);
      const out = new Uint8Array(total);
      let off = 0;
      arrays.forEach((a) => {
        out.set(a, off);
        off += a.length;
      });
      return Promise.resolve(out.buffer);
    };
  };
  sandbox.URL = {
    createObjectURL: (obj) => {
      const url = `blob:https://example.com/${++blobCounter}`;
      blobs.set(url, obj);
      return url;
    },
    revokeObjectURL: (url) => blobs.delete(url)
  };
  sandbox.TextEncoder = TextEncoder;
  sandbox.TextDecoder = TextDecoder;
  sandbox.atob = (s) => Buffer.from(s, 'base64').toString('binary');
  sandbox.btoa = (s) => Buffer.from(s, 'binary').toString('base64');

  // --- Netzwerk ----------------------------------------------------------
  // `window.fetch` ist nicht in jedem Browser vorhanden (alte WebViews,
  // Seiten mit überschriebenem fetch). hooks.js ruft `window.fetch.bind` —
  // das muss auch dann funktionieren, wenn die Seite kein fetch hat.
  const network = o.network || {};
  if (o.installFetch === false) {
    sandbox.fetch = undefined;
  } else {
    sandbox.fetch = (input) => {
      const url = typeof input === 'string' ? input : input && input.url;
      const reply = network[url];
      if (!reply) {
        return Promise.reject(new Error(`unerwartete Anfrage: ${url}`));
      }
      return Promise.resolve({
        status: 200,
        headers: {
          get: (name) => (name.toLowerCase() === 'content-type' ? reply.type || '' : null)
        },
        clone() {
          return {
            arrayBuffer: () => Promise.resolve(reply.bytes.buffer.slice(0)),
            text: () => Promise.resolve(reply.text || '')
          };
        }
      });
    };
  }
  // XMLHttpRequest: nur so weit, dass open/send/load durchläuft.
  sandbox.XMLHttpRequest = function () {
    const handlers = {};
    this.open = () => {};
    this.send = () => {
      const reply = network[this.__url];
      this.response = reply ? reply.bytes.buffer.slice(0) : new ArrayBuffer(0);
      this.getResponseHeader = () => (reply && reply.type) || '';
      (handlers.load || []).forEach((fn) => fn());
    };
    this.addEventListener = (type, fn) => {
      (handlers[type] = handlers[type] || []).push(fn);
    };
    this.getResponseHeader = () => '';
  };
  sandbox.XMLHttpRequest.prototype.open = function (m, u) {
    this.__url = u;
  };
  sandbox.XMLHttpRequest.prototype.send = sandbox.XMLHttpRequest.prototype.send || function () {};
  sandbox.XMLHttpRequest.prototype.addEventListener = function () {};

  // --- Globals der Seite ------------------------------------------------
  Object.assign(sandbox, o.window || {});
  sandbox.window = sandbox;
  sandbox.self = sandbox;
  sandbox.globalThis = sandbox;
  if (o.bridge) sandbox.ThreeDBridge = o.bridge;

  vm.createContext(sandbox);
  vm.runInContext(o.script, sandbox, { timeout: 20000, filename: o.filename || 'script.js' });

  return { sandbox, dom: domState, blobs };
}

/** Base64 → Bytes (für Prüfungen an der Brücke). */
function bytesOf(base64) {
  return new Uint8Array(Buffer.from(base64, 'base64'));
}

module.exports = { readScript, createBridge, createDom, runScript, bytesOf, ASSETS };
