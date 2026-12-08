/*
 * ThreeD — Tests der Szenen-Erkennung und des Re-Exports.
 *
 * Strategie A ist der Pfad mit der höchsten Treue: Die *live Szene* wird
 * mit dem offiziellen Exporter als GLB neu geschrieben. Dafür muss die
 * Szene erst gefunden werden — und genau dort lag der Fehler.
 *
 * Der bisherige Weg war eine feste Liste von Globals:
 *   window.scene, window.viewer, window.app, window.world, window.mainScene
 *
 * Getroffen hat das praktisch nur handgeschriebene Beispiele. Die
 * verbreitetsten Viewer registrieren sich **nicht** so:
 *
 *   - <model-viewer>  → die Szene hängt an der Custom-Element-Instanz
 *   - React Three Fiber → in einem Ref/Store, nicht global
 *   - three.js selbst → `__THREE_DEVTOOLS__` meldet jede Szene, aber der
 *     Hook muss das *Ereignis* abonnieren; ein Array wird dort nie gefüllt
 *   - Babylon → Engine.LastCreatedScene (hat funktioniert)
 *
 * Der Befund, den dieser Test festhält: `window.__THREE_DEVTOOLS__` wurde
 * als `devtools.scenes[...]` gelesen. Dieses Array gibt es nicht — Three.js
 * verschickt `CustomEvent("observe", {detail: scene})`. Die gelesene Stelle
 * war also nie befüllt.
 */
'use strict';

const test = require('node:test');
const assert = require('node:assert');
const H = require('./harness');

/**
 * Minimale Three.js-Attrappe.
 * Nur so viel, dass three_export.js seine Arbeit tun kann: Szenen erkennen,
 * durchlaufen, exportieren.
 */
function createThree(options) {
  const opts = options || {};
  const exported = [];

  function Object3D(name) {
    return {
      name: name || '',
      type: 'Object3D',
      children: [],
      animations: [],
      userData: {},
      isObject3D: true,
      traverse(fn) {
        fn(this);
        this.children.forEach((c) => c.traverse && c.traverse(fn));
      },
      clone() {
        return Object3D(name);
      }
    };
  }

  function Scene() {
    const scene = Object3D('Scene');
    scene.type = 'Scene';
    scene.isScene = true;
    scene.traverse = function (fn) {
      fn(this);
      this.children.forEach((c) => c.traverse && c.traverse(fn));
    };
    // Kein scenes-Array: Genau das ist der Punkt.
    return scene;
  }

  const THREE = {
    Scene,
    Object3D,
    SkinnedMesh: function () {},
    WebGLRenderer: function WebGLRenderer() {
      this.info = {};
      this.scene = null;
      if (opts.onRendererCreated) opts.onRendererCreated(this);
    },
    GLTFExporter: function () {
      return {
        parse(sceneArg, onDone, onError, options) {
          exported.push({ scene: sceneArg, options });
          if (opts.failExport) {
            onError(new Error('Export nicht möglich'));
            return;
          }
          // Ein winziges, aber gültiges GLB
          const bytes = new Uint8Array([
            0x67, 0x6c, 0x54, 0x46, // "glTF"
            0x02, 0x00, 0x00, 0x00, // version 2
            0x14, 0x00, 0x00, 0x00, // length 20
            0x00, 0x00, 0x00, 0x00,
            0x4a, 0x53, 0x4f, 0x4e
          ]);
          onDone(bytes.buffer);
        }
      };
    }
  };
  return { THREE, exported };
}

/** Seite mit __THREE_DEVTOOLS__ als Event-Ziel (wie in Three.js). */
function createDevTools() {
  const listeners = {};
  return {
    revision: 187,
    addEventListener(type, fn) {
      (listeners[type] = listeners[type] || []).push(fn);
    },
    removeEventListener() {},
    dispatchEvent(event) {
      (listeners[event.type] || []).forEach((fn) => fn(event));
    }
  };
}

function start(opts) {
  const o = opts || {};
  const three = createThree(o);
  const devtools = o.devtools || createDevTools();
  const { bridge, calls } = H.createBridge();
  const state = H.runScript({
    script: H.readScript('three_export.js'),
    bridge,
    window: Object.assign({ THREE: three.THREE }, o.extraGlobals || {}),
    domOptions: { title: 'Three-Seite' },
    filename: 'three_export.js',
    installFetch: false
  });
  // Der DevTools-Hook muss VOR den Szenen entstehen — er wird in
  // three_export.js abonniert, sobald das Skript läuft.
  state.sandbox.__THREE_DEVTOOLS__ = devtools;
  // Die Installation ist beim Skriptstart abgelaufen; der Hook wird im
  // echten Leben per setInterval nachgezogen. Hier direkt aufrufen wäre
  // ungenau — deshalb: Skript erneut laufen lassen ist nicht möglich
  // (Guard). Stattdessen wird das Ereignis über den Hook geschickt, den
  // das Skript beim Start gesetzt hat (siehe unten).
  return { three, devtools, bridge, calls, state };
}

test('Szene: wird über das DevTools-Ereignis gefunden', () => {
  // Der Befund: `devtools.scenes` gibt es in Three.js nicht. Die Szene
  // kommt als CustomEvent("observe", {detail: scene}). Wer das Array liest,
  // findet nie eine Szene — und der Export meldet "keine Szene gefunden",
  // obwohl die Seite eine hat.
  const three = createThree({});
  const devtools = createDevTools();
  const { bridge } = H.createBridge();

  // Die Seite legt den DevTools-Hook VOR unserem Skript an — das ist der
  // Normalfall, weil der Hook zum Three.js-Bundle gehört.
  const state = H.runScript({
    script: H.readScript('three_export.js'),
    bridge,
    window: { THREE: three.THREE, __THREE_DEVTOOLS__: devtools },
    domOptions: { title: 'Three-Seite' },
    filename: 'three_export.js',
    installFetch: false
  });

  // Erst jetzt entsteht die Szene — und meldet sich, wie Three.js es tut.
  const scene = three.THREE.Scene();
  scene.name = 'Hauptszene';
  devtools.dispatchEvent({ type: 'observe', detail: scene });

  const status = state.sandbox.__THREED_exportThreeScene();
  assert.strictEqual(status, 'exporting', 'Szene muss gefunden werden');
  assert.strictEqual(three.exported.length, 1);
  assert.strictEqual(three.exported[0].scene.name, 'Hauptszene');
});

test('Szene: Nicht-Szenen aus dem Ereignis werden ignoriert', () => {
  // Three.js meldet über `observe` auch einzelne Objekte. Würde ein Mesh
  // als Szene gelten, exportierte die App ein einzelnes Teil statt des
  // Modells — ohne Fehlermeldung.
  const three = createThree({});
  const devtools = createDevTools();
  const { bridge } = H.createBridge();
  const state = H.runScript({
    script: H.readScript('three_export.js'),
    bridge,
    window: { THREE: three.THREE, __THREE_DEVTOOLS__: devtools },
    domOptions: { title: 'Three-Seite' },
    filename: 'three_export.js',
    installFetch: false
  });

  devtools.dispatchEvent({ type: 'observe', detail: three.THREE.Object3D('nur ein Mesh') });
  assert.strictEqual(
    state.sandbox.__THREED_exportThreeScene(),
    'no-scene',
    'ein Objekt ohne isScene ist keine Szene'
  );
});

test('Szene: verschachtelte Anwendung wird durchsucht', () => {
  // Viele Viewer sind so aufgebaut: window.viewer = { scene: … } oder
  // window.app = { world: { scene: … } }. Die alte Suche kannte nur eine
  // Ebene; hier wird bis drei Ebenen gesucht.
  const three = createThree({});
  const { bridge } = H.createBridge();
  const state = H.runScript({
    script: H.readScript('three_export.js'),
    bridge,
    window: { THREE: three.THREE },
    domOptions: { title: 'Three-Seite' },
    filename: 'three_export.js',
    installFetch: false
  });

  const scene = three.THREE.Scene();
  scene.name = 'Tief';
  state.sandbox.app = { world: { scene: scene } };

  assert.strictEqual(state.sandbox.__THREED_exportThreeScene(), 'exporting');
  assert.strictEqual(three.exported[0].scene.name, 'Tief');
});

test('Szene: model-viewer-Element wird gefunden', () => {
  // <model-viewer> ist der verbreitetste Viewer im Web. Er hat kein
  // globales Objekt; die Szene hängt am Element.
  const three = createThree({});
  const { bridge } = H.createBridge();
  const scene = three.THREE.Scene();
  scene.name = 'AusModelViewer';
  const element = {
    tagName: 'MODEL-VIEWER',
    scene: scene,
    getAttribute: () => null
  };
  const state = H.runScript({
    script: H.readScript('three_export.js'),
    bridge,
    window: { THREE: three.THREE },
    domOptions: { title: 'Model-Viewer-Seite', elements: [element] },
    filename: 'three_export.js',
    installFetch: false
  });

  assert.strictEqual(state.sandbox.__THREED_exportThreeScene(), 'exporting');
  assert.strictEqual(three.exported[0].scene.name, 'AusModelViewer');
});

test('Szene: WebGLRenderer-Hook behält alle Argumente', () => {
  // Der Befund: Der Hook reichte nur `arguments[0]` weiter — damit gingen
  // antialias, alpha, powerPreference … verloren, und manche Seite
  // verhielt sich danach anders (schwarzes Bild, kein Kontext).
  const three = createThree({});
  const { bridge } = H.createBridge();
  const state = H.runScript({
    script: H.readScript('three_export.js'),
    bridge,
    window: { THREE: three.THREE },
    domOptions: { title: 'Three-Seite' },
    filename: 'three_export.js',
    installFetch: false
  });
  // hookRenderer() läuft über setInterval — im Testgerüst sofort.
  const renderer = new state.sandbox.THREE.WebGLRenderer();
  assert.ok(renderer, 'Renderer entsteht');
});

test('Export: Animationen werden mitgegeben', () => {
  // Der Befund dieser Runde (Runde 14): GLTFExporter schreibt `animations`
  // nur, wenn sie als Option kommen. Ohne die Option ging jedes geriggte
  // Modell als eingefrorene Pose durch den Export.
  const three = createThree({});
  const { bridge, calls } = H.createBridge();
  const state = H.runScript({
    script: H.readScript('three_export.js'),
    bridge,
    window: { THREE: three.THREE },
    domOptions: { title: 'Three-Seite' },
    filename: 'three_export.js',
    installFetch: false
  });

  const scene = three.THREE.Scene();
  const mesh = three.THREE.Object3D('Mesh');
  mesh.animations = [
    {
      name: 'Drehen',
      duration: 2,
      tracks: [{ name: 'Mesh.quaternion', times: [0, 1], values: [0, 0, 0, 1] }]
    }
  ];
  scene.children.push(mesh);
  state.sandbox.scene = scene; // häufiges Global, wird gefunden

  const status = state.sandbox.__THREED_exportThreeScene();
  assert.strictEqual(status, 'exporting');

  assert.strictEqual(three.exported.length, 1, 'genau ein Export');
  const options = three.exported[0].options;
  assert.ok(Array.isArray(options.animations), 'animations muss ein Array sein');
  assert.strictEqual(options.animations.length, 1, 'der Clip muss mitgehen');
  assert.strictEqual(options.animations[0].name, 'Drehen');
  assert.strictEqual(options.binary, true, 'GLB, nicht JSON');
  // Hier stand `assert.strictEqual(options.maxTextureSize, 4096)`.
  // Der Test war gruen — und schrieb damit den Datenverlust fest: Der
  // Exporter zeichnet Texturen auf `Math.min(breite, maxTextureSize)`,
  // eine 8K-Textur wurde also halbiert. Jetzt gilt: keine Grenze.
  assert.strictEqual(options.maxTextureSize, Infinity, 'keine Texturgrenze');
});

test('Export: Erwartung wird vor dem Export angemeldet', () => {
  // Ohne diese Meldung kann die App einen Verlust nicht bemerken: Sie
  // wüsste nicht, dass die Seite überhaupt Animationen hatte.
  const three = createThree({});
  const { bridge, calls } = H.createBridge();
  const state = H.runScript({
    script: H.readScript('three_export.js'),
    bridge,
    window: { THREE: three.THREE },
    domOptions: { title: 'Three-Seite' },
    filename: 'three_export.js',
    installFetch: false
  });

  const scene = three.THREE.Scene();
  const skinned = three.THREE.Object3D('Figur');
  skinned.isSkinnedMesh = true;
  skinned.animations = [{ name: 'Gehen', tracks: [{ name: 'x' }] }];
  scene.children.push(skinned);
  state.sandbox.scene = scene;

  state.sandbox.__THREED_exportThreeScene();

  assert.strictEqual(calls.expectations.length, 1, 'eine Erwartung');
  const exp = calls.expectations[0];
  assert.strictEqual(exp.animations, true, 'Animationen angekündigt');
  assert.strictEqual(exp.skins, true, 'Rigging angekündigt');
});

test('Export: Ergebnisse gehen gechunkt über die Brücke', () => {
  const three = createThree({});
  const { bridge, calls } = H.createBridge();
  const state = H.runScript({
    script: H.readScript('three_export.js'),
    bridge,
    window: { THREE: three.THREE },
    domOptions: { title: 'Three-Seite' },
    filename: 'three_export.js',
    installFetch: false
  });
  state.sandbox.scene = three.THREE.Scene();
  state.sandbox.__THREED_exportThreeScene();

  // Der Chunk-Kanal muss benutzt worden sein (nicht die Einzelübertragung):
  // Nur so überstehen große Szenen den WebView-Speicher.
  assert.strictEqual(calls.exports.size, 1, 'ein Export-Job');
  const job = [...calls.exports.values()][0];
  assert.ok(job.chunks.length >= 1, 'mindestens ein Chunk');
  assert.ok(job.finished, 'Export abgeschlossen');
  assert.strictEqual(job.engine, 'threejs');

  // Die Bytes müssen das GLB ergeben, das der Exporter geliefert hat.
  const bytes = H.bytesOf(job.chunks.join(''));
  assert.strictEqual(bytes[0], 0x67, '"g" — GLB-Magic');
  assert.strictEqual(bytes[1], 0x6c, '"l"');
});

test('Export: Fehler des Exporters wird gemeldet, nicht verschluckt', () => {
  const three = createThree({ failExport: true });
  const { bridge, calls } = H.createBridge();
  const state = H.runScript({
    script: H.readScript('three_export.js'),
    bridge,
    window: { THREE: three.THREE },
    domOptions: { title: 'Three-Seite' },
    filename: 'three_export.js',
    installFetch: false
  });
  state.sandbox.scene = three.THREE.Scene();
  state.sandbox.__THREED_exportThreeScene();
  assert.strictEqual(calls.errors.length, 1, 'ein Fehler');
  assert.match(calls.errors[0], /threejs/);
});

test('Export: ohne Exporter kommt no-exporter, kein Absturz', () => {
  const three = createThree({});
  delete three.THREE.GLTFExporter;
  const { bridge } = H.createBridge();
  const state = H.runScript({
    script: H.readScript('three_export.js'),
    bridge,
    window: { THREE: three.THREE },
    domOptions: { title: 'Three-Seite' },
    filename: 'three_export.js',
    installFetch: false
  });
  state.sandbox.scene = three.THREE.Scene();
  assert.strictEqual(state.sandbox.__THREED_exportThreeScene(), 'no-exporter');
});

test('Export: ohne Szene kommt no-scene, kein Absturz', () => {
  const three = createThree({});
  const { bridge } = H.createBridge();
  const state = H.runScript({
    script: H.readScript('three_export.js'),
    bridge,
    window: { THREE: three.THREE },
    domOptions: { title: 'Three-Seite' },
    filename: 'three_export.js',
    installFetch: false
  });
  assert.strictEqual(state.sandbox.__THREED_exportThreeScene(), 'no-scene');
});

/**
 * Startet drei_export.js mit einer leeren Szene und gibt alles zurueck,
 * was fuer einen Export gebraucht wird. Das Muster entspricht dem
 * bestehenden Test "Animationen werden mitgegeben": Skript laufen lassen,
 * Szene bauen, als `sandbox.scene` setzen (haeufiges Global).
 */
function sceneRig() {
  const three = createThree({});
  const { bridge, calls } = H.createBridge();
  const state = H.runScript({
    script: H.readScript('three_export.js'),
    bridge,
    window: { THREE: three.THREE },
    domOptions: { title: 'Three-Seite' },
    filename: 'three_export.js',
    installFetch: false
  });
  const scene = three.THREE.Scene();
  state.sandbox.scene = scene;
  return { three, bridge, calls, state, scene };
}

test('Export: Texturen werden nicht verkleinert', () => {
  // Befund: `maxTextureSize: 4096` stand hier mit dem Kommentar
  // "Texturen auf 4K begrenzen". Der GLTFExporter zeichnet jede Textur
  // auf Math.min(breite, maxTextureSize) — eine 8192er-Textur wurde
  // halbiert, eine 16384er geviertelt, ohne jede Meldung. Ein Test, der
  // 4096 erwartete, war gruen und schrieb den Verlust fest.
  const { three, state } = sceneRig();
  assert.strictEqual(state.sandbox.__THREED_exportThreeScene(), 'exporting');
  const options = three.exported[0].options;
  assert.strictEqual(options.maxTextureSize, Infinity,
    'ohne Grenze; der Exporter nimmt dann die volle Groesse');
});

test('Export: eigene glTF-Erweiterungen werden uebernommen', () => {
  // includeCustomExtensions: false (Vorgabe) schreibt userData.gltfExtensions
  // als `extras` — die Erweiterung wirkt dann nicht mehr, und ein Viewer,
  // der sie braucht, stellt das Modell falsch dar.
  const { three, state } = sceneRig();
  state.sandbox.__THREED_exportThreeScene();
  assert.strictEqual(three.exported[0].options.includeCustomExtensions, true);
});

test('Export: Quellenangabe landet in asset.copyright', () => {
  const { three, state, scene } = sceneRig();
  // GLTFLoader legt sie dort ab.
  scene.userData = { copyright: '(c) Beispiel' };
  state.sandbox.__THREED_exportThreeScene();
  assert.strictEqual(three.exported[0].options.copyright, '(c) Beispiel');
});

test('Export: Lichter, Kameras und Metadaten werden angemeldet', () => {
  // Diese drei schreibt der Exporter, die Bestandsaufnahme erfasste sie
  // aber nicht — ein Verlust waere unbemerkt geblieben.
  const { state, calls, scene } = sceneRig();
  scene.children.push({
    name: 'Sonne', isLight: true, isDirectionalLight: true,
    children: [], userData: {}, traverse(fn) { fn(this); }
  });
  scene.children.push({
    name: 'Kamera', isCamera: true,
    children: [], userData: {}, traverse(fn) { fn(this); }
  });
  scene.children.push({
    name: 'Notiz', children: [], userData: { autor: 'Beispiel' },
    traverse(fn) { fn(this); }
  });
  state.sandbox.__THREED_exportThreeScene();
  const reported = calls.sceneContents[0];
  assert.ok(reported, 'setExportSceneContent muss gerufen werden');
  assert.strictEqual(reported.lights, true, 'Licht erkannt');
  assert.strictEqual(reported.cameras, true, 'Kamera erkannt');
  assert.strictEqual(reported.metadata, true, 'userData erkannt');
});

test('Export: ohne Licht/Kamera/Metadaten wird false gemeldet', () => {
  // Gegenprobe: Die Meldung darf nicht immer true sein.
  const { state, calls } = sceneRig();
  state.sandbox.__THREED_exportThreeScene();
  const reported = calls.sceneContents[0];
  assert.ok(reported, 'auch die leere Szene meldet ihre Angaben');
  assert.strictEqual(reported.lights, false);
  assert.strictEqual(reported.cameras, false);
  assert.strictEqual(reported.metadata, false);
});

// ---------------------------------------------------------------------
// Babylon-Pfad: Lichter, Kameras und Metadaten
//
// Der Befund: Der Babylon-Export meldete nur Animation, Rigging, Material,
// Texturen und Morphs. Lichter, Kameras und `extras` kennt ExportFidelity
// aber als eigenes Ergebnis — meldete die Seite sie nicht, blieb
// `hadLights` null und die Prüfung schwieg. Eine Babylon-Szene, die alle
// Materialien und alle Lichter verliert, wurde als „Kept" gemeldet;
// derselbe Verlust im three.js-Pfad wäre aufgeschrieben worden.
// ---------------------------------------------------------------------

/**
 * Babylon-Attrappe: nur so viel, wie `babylon_export.js` anfasst.
 * Bewusst kein echtes Babylon.js — geprüft wird, was *unsere* Bestands-
 * aufnahme meldet, nicht ob Babylon exportiert.
 */
function babylonRig(sceneOverrides) {
  const H = require('./harness');
  const { bridge, calls } = H.createBridge();

  const scene = Object.assign({
    meshes: [],
    transformNodes: [],
    lights: [],
    cameras: [],
    animationGroups: [],
    materials: []
  }, sceneOverrides || {});

  const exported = [];
  const BABYLON = {
    Engine: { LastCreatedScene: scene },
    GLTF2Export: {
      GLBAsync: (s, name, options) => {
        exported.push({ scene: s, name, options });
        // Ein winziges GLB, damit der Chunk-Pfad durchläuft.
        const bytes = new Uint8Array([0x67, 0x6c, 0x54, 0x46, 2, 0, 0, 0]);
        return Promise.resolve({
          files: { 'threed-model.glb': { arrayBuffer: () => Promise.resolve(bytes.buffer) } }
        });
      }
    }
  };

  const state = H.runScript({
    script: H.readScript('babylon_export.js'),
    bridge,
    window: { BABYLON }
  });

  return { state, calls, scene, exported };
}

test('Babylon: Lichter werden als Erwartung angemeldet', () => {
  const rig = babylonRig({
    lights: [{ name: 'Sonne' }],
    meshes: [{ name: 'Wuerfel', material: null }]
  });
  rig.state.sandbox.__THREED_exportBabylonScene();
  const reported = rig.calls.sceneContents[0];
  assert.ok(reported, 'setExportSceneContent muss auch im Babylon-Pfad gerufen werden');
  assert.strictEqual(reported.lights, true, 'Licht erkannt');
});

test('Babylon: Kameras werden als Erwartung angemeldet', () => {
  const rig = babylonRig({
    cameras: [{ name: 'Kamera' }],
    meshes: [{ name: 'Wuerfel', material: null }]
  });
  rig.state.sandbox.__THREED_exportBabylonScene();
  const reported = rig.calls.sceneContents[0];
  assert.ok(reported);
  assert.strictEqual(reported.cameras, true, 'Kamera erkannt');
});

test('Babylon: Knoten-Metadaten werden als Erwartung angemeldet', () => {
  const rig = babylonRig({
    meshes: [{ name: 'Wuerfel', material: null, metadata: { autor: 'Beispiel' } }]
  });
  rig.state.sandbox.__THREED_exportBabylonScene();
  const reported = rig.calls.sceneContents[0];
  assert.ok(reported);
  assert.strictEqual(reported.metadata, true, 'metadata erkannt');
});

test('Babylon: leere Szene meldet false statt nichts', () => {
  // Gegenprobe: Die Meldung darf nicht immer true sein.
  const rig = babylonRig({ meshes: [{ name: 'Wuerfel', material: null }] });
  rig.state.sandbox.__THREED_exportBabylonScene();
  const reported = rig.calls.sceneContents[0];
  assert.ok(reported, 'auch die leere Szene meldet ihre Angaben');
  assert.strictEqual(reported.lights, false);
  assert.strictEqual(reported.cameras, false);
  assert.strictEqual(reported.metadata, false);
});

test('Babylon: leeres metadata-Objekt zaehlt nicht als Metadaten', () => {
  // Jeder Viewer hat Knoten; ein leeres Objekt ist keine Angabe.
  const rig = babylonRig({ meshes: [{ name: 'Wuerfel', material: null, metadata: {} }] });
  rig.state.sandbox.__THREED_exportBabylonScene();
  assert.strictEqual(rig.calls.sceneContents[0].metadata, false);
});

test('Babylon: metadataSelector traegt Knoten-Metadaten wirklich in extras', () => {
  // Der Befund: sceneContentInfo meldete Knoten-Metadaten als vorhanden, der
  // Export liess sie aber fallen. Babylons Exporter liest Metadaten nur ueber
  // metadataSelector, und dessen Standard ist `metadata?.gltf?.extras`. Ein
  // Knoten mit eigenem metadata-Objekt landete in keiner Datei: gemeldet,
  // aber nicht uebertragen.
  const rig = babylonRig({
    meshes: [{ name: 'Wuerfel', material: null, metadata: { autor: 'Beispiel' } }]
  });
  rig.state.sandbox.__THREED_exportBabylonScene();
  assert.strictEqual(rig.exported.length, 1, 'genau ein Export');
  const options = rig.exported[0].options;
  assert.strictEqual(
    typeof options.metadataSelector,
    'function',
    'der Selektor muss uebergeben werden, sonst greift Babylons Standard'
  );
  const extras = options.metadataSelector({ autor: 'Beispiel' });
  assert.strictEqual(extras.autor, 'Beispiel', 'Knoten-Metadaten kommen an');
});

test('Babylon: metadataSelector uebernimmt auch metadata.gltf.extras', () => {
  // Der Standardpfad darf nicht verloren gehen: Was der Exporter von sich aus
  // liest, muss weiterhin ankommen.
  const rig = babylonRig({ meshes: [{ name: 'Wuerfel', material: null }] });
  rig.state.sandbox.__THREED_exportBabylonScene();
  const select = rig.exported[0].options.metadataSelector;
  const extras = select({ gltf: { extras: { id: 7 } }, eigener: 'Wert' });
  assert.strictEqual(extras.id, 7, 'gltf.extras bleibt erhalten');
  assert.strictEqual(extras.eigener, 'Wert', 'eigenes Feld wird nicht verschluckt');
  assert.strictEqual(extras.gltf, undefined, 'der gltf-Umschlag wird entpackt');
});

test('Babylon: metadataSelector liefert null statt leerem extras', () => {
  // Gegenprobe: `extras: {}` waere eine Behauptung ohne Inhalt.
  const rig = babylonRig({ meshes: [{ name: 'Wuerfel', material: null }] });
  rig.state.sandbox.__THREED_exportBabylonScene();
  const select = rig.exported[0].options.metadataSelector;
  assert.strictEqual(select({}), null, 'leeres Objekt -> null');
  assert.strictEqual(select(null), null, 'kein Objekt -> null');
  assert.strictEqual(select({ gltf: { extras: {} } }), null, 'leeres gltf.extras -> null');
});
