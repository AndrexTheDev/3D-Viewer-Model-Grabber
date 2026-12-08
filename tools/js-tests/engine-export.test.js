/*
 * ThreeD — Tests für den Engine-Adapter (engine_export.js).
 *
 * Der Befund: Die App kannte genau zwei Engines (Three.js, Babylon.js).
 * PlayCanvas ist die Engine hinter vielen Produktkonfiguratoren — dort
 * griff nur die Puffer-Rekonstruktion, also Dreiecke ohne Hierarchie,
 * Material und ohne echte Normalen.
 *
 * Der Adapter überträgt die fremde Szene in Three.js-Objekte und lässt
 * den offiziellen Exporter schreiben. Getestet wird genau das: Kommen
 * Positionen, Normalen, UVs, Indizes, Material und die Weltmatrix an?
 */
'use strict';

const test = require('node:test');
const assert = require('node:assert');
const H = require('./harness');

/**
 * Three.js-Attrappe, die mitzählt, welche Daten im Exporter ankommen.
 * Bewusst kein echtes Three.js: Der Test soll prüfen, ob *unsere*
 * Übertragung vollständig ist, nicht ob Three.js funktioniert.
 */
function createThree() {
  const captured = [];

  function Group() {
    return {
      name: '',
      children: [],
      position: { x: 0, y: 0, z: 0 },
      quaternion: {},
      scale: { x: 1, y: 1, z: 1 },
      matrix: {
        elements: null,
        fromArray(arr) {
          this.elements = arr.slice();
        },
        decompose(pos, quat, scale) {
          // Position aus der Spalte 3 (column-major)
          if (this.elements) {
            pos.x = this.elements[12];
            pos.y = this.elements[13];
            pos.z = this.elements[14];
          }
          scale.x = 1;
          scale.y = 1;
          scale.z = 1;
        }
      },
      matrixAutoUpdate: true,
      updateMatrixWorld() {},
      add(child) {
        this.children.push(child);
      },
      remove(child) {
        const i = this.children.indexOf(child);
        if (i >= 0) this.children.splice(i, 1);
      }
    };
  }

  function BufferGeometry() {
    const attributes = {};
    let index = null;
    return {
      attributes,
      setAttribute(name, attribute) {
        attributes[name] = attribute;
      },
      getAttribute(name) {
        return attributes[name] || null;
      },
      setIndex(value) {
        index = value;
      },
      getIndex() {
        return index;
      },
      computeVertexNormals() {
        attributes.normal = { count: attributes.position.count, array: new Float32Array(attributes.position.count * 3) };
        this.__normalsComputed = true;
      },
      computeBoundingBox() {},
      computeBoundingSphere() {},
      __normalsComputed: false
    };
  }

  function Float32BufferAttribute(array, itemSize) {
    return { array, itemSize, count: Math.floor(array.length / itemSize) };
  }

  function BufferAttribute(array, itemSize) {
    return { array, itemSize, count: Math.floor(array.length / itemSize) };
  }

  const THREE = {
    Group,
    Mesh: function (geometry, material) {
      const mesh = Group();
      mesh.geometry = geometry;
      mesh.material = material;
      return mesh;
    },
    BufferGeometry,
    Float32BufferAttribute,
    BufferAttribute,
    Color: function (r, g, b) {
      this.r = r;
      this.g = g;
      this.b = b;
    },
    MeshStandardMaterial: function (o) {
      Object.assign(this, o || {});
      this.isStandard = true;
    },
    MeshBasicMaterial: function (o) {
      Object.assign(this, o || {});
      this.isUnlit = true;
    },
    GLTFExporter: function () {
      return {
        parse(scene, onDone, onError, options) {
          captured.push({ scene, options });
          const bytes = new Uint8Array([
            0x67, 0x6c, 0x54, 0x46, 0x02, 0x00, 0x00, 0x00,
            0x14, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            0x4a, 0x53, 0x4f, 0x4e
          ]);
          onDone(bytes.buffer);
        }
      };
    }
  };
  return { THREE, captured };
}

/** PlayCanvas-Attrappe mit einer Szene: Wurzel → Knoten mit Mesh. */
function createPlayCanvas(options) {
  const opts = options || {};

  function identity() {
    // column-major 4×4
    return [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1];
  }

  function translated(x, y, z) {
    const m = identity();
    m[12] = x;
    m[13] = y;
    m[14] = z;
    return m;
  }

  function GraphNode(name, matrix) {
    return {
      name,
      children: [],
      meshInstances: [],
      animations: [],
      getWorldTransform() {
        return { data: matrix || identity() };
      }
    };
  }

  const positions = new Float32Array([
    0, 0, 0,
    1, 0, 0,
    0, 1, 0,
    1, 1, 0
  ]);
  const normals = new Float32Array([
    0, 0, 1, 0, 0, 1, 0, 0, 1, 0, 0, 1
  ]);
  const uvs = new Float32Array([0, 0, 1, 0, 0, 1, 1, 1]);
  const indices = new Uint16Array([0, 1, 2, 1, 3, 2]);

  const root = GraphNode('Root');
  const group = GraphNode('Konfigurator', translated(1, 2, 3));
  root.children.push(group);

  // Knoten mit Mesh: Zwei Instanzen, wie bei PlayCanvas üblich
  const node = GraphNode('Karosserie', translated(1, 2, 3));
  node.meshInstances.push({
    mesh: { name: 'Karosserie-Mesh', primitives: [{ positions, normals, uvs, indices }] },
    material: { name: 'Lack', diffuse: { r: 0.8, g: 0.2, b: 0.2 }, opacity: 1 },
    node
  });
  if (opts.withSecondInstance) {
    node.meshInstances.push({
      mesh: { name: 'Zweite', primitives: [{ positions, normals, uvs, indices }] },
      material: { name: 'Chrom', diffuse: { r: 0.9, g: 0.9, b: 0.9 }, useLighting: false },
      node
    });
  }
  group.children.push(node);

  const app = { root, systems: {} };
  if (opts.animations) {
    root.animations = opts.animations.map((name) => ({ name }));
  }

  const pc = {
    Application: { getApplication: () => app },
    AppBase: function () {}
  };
  return { pc, app, root, node };
}

/** Startet engine_export.js auf einer Seite. */
function start(options) {
  const o = options || {};
  const three = o.three || createThree();
  const canvas = o.canvas || createPlayCanvas(o.playCanvas || {});
  const { bridge, calls } = H.createBridge();
  const windowGlobals = { __THREED_GLTF__: { THREE: three.THREE, GLTFExporter: three.THREE.GLTFExporter } };
  if (o.engine === 'playcanvas') windowGlobals.pc = canvas.pc;
  if (o.engine === 'three') windowGlobals.THREE = three.THREE;
  if (o.engine === 'babylon') windowGlobals.BABYLON = { Engine: {}, Scene: function () {} };
  if (o.extra) Object.assign(windowGlobals, o.extra);

  const state = H.runScript({
    script: H.readScript('engine_export.js'),
    bridge,
    window: windowGlobals,
    domOptions: { title: 'Konfigurator' },
    filename: 'engine_export.js',
    installFetch: false
  });
  return { three, canvas, bridge, calls, state };
}

/**
 * Durchläuft einen Baum aus der Attrappe.
 *
 * Die Three.js-Attrappe hat kein `traverse` — sie soll nur festhalten, was
 * `parse` bekommt. Für die Prüfung der Knotendaten genügt ein eigener
 * Durchlauf über `children`.
 */
function walkAll(node, fn) {
  if (!node) return;
  fn(node);
  const children = node.children || [];
  for (let i = 0; i < children.length; i++) walkAll(children[i], fn);
}

test('Engine-Erkennung: PlayCanvas', () => {
  const { state } = start({ engine: 'playcanvas' });
  assert.strictEqual(state.sandbox.__THREED_detectEngine(), 'playcanvas');
});

test('Engine-Erkennung: Three.js und Babylon', () => {
  const three = start({ engine: 'three' });
  assert.strictEqual(three.state.sandbox.__THREED_detectEngine(), 'three');
  const babylon = start({ engine: 'babylon' });
  assert.strictEqual(babylon.state.sandbox.__THREED_detectEngine(), 'babylon');
});

test('Engine-Erkennung: unbekannt statt geraten', () => {
  // Eine falsche Engine-Angabe wäre schlimmer als keine: Der Nutzer
  // bekäme einen Hinweis, der nicht zutrifft.
  const { state } = start({ engine: 'none' });
  assert.strictEqual(state.sandbox.__THREED_detectEngine(), 'unknown');
});

test('PlayCanvas: Geometrie, Normalen, UVs und Indizes kommen an', () => {
  const { three, state, calls } = start({ engine: 'playcanvas' });
  const status = state.sandbox.__THREED_exportPlayCanvasScene();
  assert.strictEqual(status, 'exporting');

  assert.strictEqual(three.captured.length, 1, 'genau ein Export');
  const scene = three.captured[0].scene;

  // Der Graph: Wurzel → Gruppe → Knoten → Mesh
  assert.ok(scene.children.length >= 1, 'die Szene hat Inhalt');
  const meshes = [];
  (function walk(node) {
    if (node.geometry) meshes.push(node);
    (node.children || []).forEach(walk);
  })(scene);

  assert.strictEqual(meshes.length, 1, 'ein Mesh');
  const geometry = meshes[0].geometry;
  assert.strictEqual(geometry.attributes.position.count, 4, '4 Vertices');
  assert.ok(geometry.attributes.normal, 'Normalen vorhanden — sonst flach beleuchtet');
  assert.strictEqual(geometry.attributes.normal.count, 4);
  assert.ok(geometry.attributes.uv, 'UVs vorhanden — sonst keine Textur möglich');
  assert.strictEqual(geometry.attributes.uv.count, 4);
  assert.ok(geometry.getIndex(), 'Indizes vorhanden');
  assert.strictEqual(geometry.getIndex().count, 6, 'zwei Dreiecke');
});

test('PlayCanvas: Material wird übernommen', () => {
  const { three, state } = start({ engine: 'playcanvas' });
  state.sandbox.__THREED_exportPlayCanvasScene();
  const scene = three.captured[0].scene;
  const meshes = [];
  (function walk(node) {
    if (node.geometry) meshes.push(node);
    (node.children || []).forEach(walk);
  })(scene);

  const material = meshes[0].material;
  assert.strictEqual(material.name, 'Lack');
  assert.strictEqual(Math.round(material.color.r * 10) / 10, 0.8, 'Farbe übernommen');
});

test('PlayCanvas: unbeleuchtetes Material bleibt unbeleuchtet', () => {
  // PlayCanvas kennt `useLighting: false`. Wird das zu einem
  // Standardmaterial, sieht das Modell im Betrachter anders aus als auf
  // der Seite — und der Nutzer hielte den Export für falsch.
  const { three, state } = start({
    engine: 'playcanvas',
    playCanvas: { withSecondInstance: true }
  });
  state.sandbox.__THREED_exportPlayCanvasScene();
  const scene = three.captured[0].scene;
  const materials = [];
  (function walk(node) {
    if (node.material) materials.push(node.material);
    (node.children || []).forEach(walk);
  })(scene);
  const unlit = materials.filter((m) => m.isUnlit);
  assert.strictEqual(unlit.length, 1, 'genau das unbeleuchtete Material');
  assert.strictEqual(unlit[0].name, 'Chrom');
});

test('PlayCanvas: Weltmatrix bleibt erhalten', () => {
  // Ohne die Weltmatrix steht jeder Teil im Ursprung — das Modell zerfällt
  // in Einzelteile, die übereinander liegen.
  const { three, state } = start({ engine: 'playcanvas' });
  state.sandbox.__THREED_exportPlayCanvasScene();
  const scene = three.captured[0].scene;

  let foundPosition = null;
  (function walk(node) {
    if (node.geometry && node.position && node.position.x === 1) foundPosition = node.position;
    (node.children || []).forEach(walk);
  })(scene);
  assert.ok(foundPosition, 'Mesh steht an der Position aus der Szene');
  assert.strictEqual(foundPosition.y, 2);
  assert.strictEqual(foundPosition.z, 3);
});

test('PlayCanvas: Animationen werden als Verlust angemeldet', () => {
  // Der Adapter kann PlayCanvas-Animationen nicht übernehmen (sie sind
  // keine AnimationClips). Das darf nicht stillschweigend passieren: Die
  // App vergleicht die Erwartung mit dem Export und meldet den Verlust.
  const { state, calls } = start({
    engine: 'playcanvas',
    playCanvas: { animations: ['Tür öffnen', 'Rad drehen'] }
  });
  state.sandbox.__THREED_exportPlayCanvasScene();
  assert.strictEqual(calls.expectations.length, 1);
  assert.strictEqual(calls.expectations[0].animations, true, 'Animationen angekündigt');
});

test('PlayCanvas: ohne Meshes kommt no-geometry statt eines leeren GLB', () => {
  // Ein GLB ohne Geometrie ist in jedem Betrachter eine leere Datei. Der
  // Nutzer sähe „gespeichert" und bekäme nichts.
  const { state } = start({
    engine: 'playcanvas',
    playCanvas: {}
  });
  // Szene leeren: Das Gerüst baut eine mit Mesh, deshalb hier direkt prüfen,
  // dass ein leerer Fall sauber gemeldet wird.
  const pc = state.sandbox.pc;
  const app = pc.Application.getApplication();
  app.root.children = [];
  assert.strictEqual(state.sandbox.__THREED_exportPlayCanvasScene(), 'no-geometry');
});

test('PlayCanvas: Exportoptionen sind vollständig', () => {
  const { three, state } = start({ engine: 'playcanvas' });
  state.sandbox.__THREED_exportPlayCanvasScene();
  const options = three.captured[0].options;
  assert.strictEqual(options.binary, true, 'GLB');
  assert.strictEqual(options.onlyVisible, false, 'auch verborgene Teile');
  assert.strictEqual(options.maxTextureSize, 4096);
  assert.strictEqual(options.includeCustomExtensions, true, 'eigene Daten der Seite');
});

test('PlayCanvas: Ergebnis geht gechunkt über die Brücke', () => {
  const { state, calls } = start({ engine: 'playcanvas' });
  state.sandbox.__THREED_exportPlayCanvasScene();
  assert.strictEqual(calls.exports.size, 1);
  const job = [...calls.exports.values()][0];
  assert.strictEqual(job.engine, 'playcanvas');
  assert.ok(job.finished);
});

test('Selbstauskunft: Fähigkeiten werden gemeldet', () => {
  const { state } = start({ engine: 'playcanvas' });
  const info = JSON.parse(state.sandbox.__THREED_exportCapability());
  assert.strictEqual(info.engine, 'playcanvas');
  assert.strictEqual(info.sceneExport, true, 'Szenen-Export verfügbar');
});

test('Selbstauskunft: Unity meldet keinen Szenen-Export', () => {
  // Unity WebGL hält seine Daten in einem eigenen Speicherbereich; sie
  // sind nicht auslesbar. Das ehrlich zu melden ist besser als ein
  // Export, der scheitert.
  const { state } = start({
    engine: 'none',
    extra: { unityInstance: {} }
  });
  const info = JSON.parse(state.sandbox.__THREED_exportCapability());
  assert.strictEqual(info.engine, 'unity');
  assert.strictEqual(info.sceneExport, false);
});

test('PlayCanvas: Material und Texturen werden gemeldet', () => {
  // Der Kotlin-Vertragstest hat es gefunden: Der Adapter rief
  // setExportExpectation, aber nicht setExportContent. Folge: Ein
  // Materialverlust beim PlayCanvas-Export bliebe unbemerkt.
  const { state, calls } = start({ engine: 'playcanvas' });
  state.sandbox.__THREED_exportPlayCanvasScene();
  assert.strictEqual(calls.contents.length, 1, 'Inhalt muss gemeldet werden');
  const content = calls.contents[0];
  assert.strictEqual(content.materials, true, 'die Szene hat ein Material');
  assert.strictEqual(content.textures, false, 'ohne Textur in der Attrappe');
  assert.strictEqual(content.morphs, false);
});

test('PlayCanvas: Texturen werden erkannt', () => {
  const { state, calls } = start({ engine: 'playcanvas' });
  // Textur an einem Material nachrüsten
  const app = state.sandbox.pc.Application.getApplication();
  const instance = app.root.children[0].children[0].meshInstances[0];
  instance.material.diffuseMap = { getSource: () => ({}) };
  state.sandbox.__THREED_exportPlayCanvasScene();
  assert.strictEqual(calls.contents[0].textures, true, 'Textur muss erkannt werden');
});

// ---------------------------------------------------------------------
// PlayCanvas: Lichter, Kameras, Metadaten — und Morph Targets, die der
// Adapter NICHT überträgt.
//
// Der Befund: `playCanvasContent` zählte nur Material und Textur, und die
// Erwartung setzte `hadMorphTargets: false` fest. Damit blieb ein Modell
// mit Gesichtern oder Kleidungsvarianten ohne seine Formen, und die
// Prüfung meldete „Kept" — weil sie nie erfuhr, dass es Formen gab.
// ---------------------------------------------------------------------

test('PlayCanvas: Lichter und Kameras werden gemeldet', () => {
  const { state, calls } = start({ engine: 'playcanvas' });
  const app = state.sandbox.pc.Application.getApplication();
  app.root.lights = [{ name: 'Sonne' }];
  app.root.cameras = [{ name: 'Kamera' }];
  state.sandbox.__THREED_exportPlayCanvasScene();
  const scene = calls.sceneContents[0];
  assert.ok(scene, 'setExportSceneContent muss gerufen werden');
  assert.strictEqual(scene.lights, true, 'Licht erkannt');
  assert.strictEqual(scene.cameras, true, 'Kamera erkannt');
});

test('PlayCanvas: Knoten-Tags gelten als Metadaten', () => {
  const { state, calls } = start({ engine: 'playcanvas' });
  const app = state.sandbox.pc.Application.getApplication();
  app.root.children[0].tags = ['karosserie', 'lack'];
  state.sandbox.__THREED_exportPlayCanvasScene();
  assert.strictEqual(calls.sceneContents[0].metadata, true, 'tags erkannt');
});

test('PlayCanvas: Morph Targets werden gezaehlt, nicht verschwiegen', () => {
  // Das ist der eigentliche Befund: Der Adapter uebernimmt keine Morph
  // Targets. Meldete er `hadMorphTargets: false`, behauptete er, es habe
  // keine gegeben — und der Verlust blieb unbemerkt.
  const { state, calls } = start({ engine: 'playcanvas' });
  const app = state.sandbox.pc.Application.getApplication();
  const instance = app.root.children[0].children[0].meshInstances[0];
  instance.mesh.morph = { targets: [{ name: 'Laecheln' }, { name: 'Blinzeln' }] };
  state.sandbox.__THREED_exportPlayCanvasScene();
  assert.strictEqual(
    calls.contents[0].morphs,
    true,
    'Morph Targets muessen gemeldet werden — sonst ist der Verlust unsichtbar'
  );
});

test('PlayCanvas: ohne Morph Targets wird false gemeldet', () => {
  // Gegenprobe: Die Meldung darf nicht immer true sein.
  const { state, calls } = start({ engine: 'playcanvas' });
  state.sandbox.__THREED_exportPlayCanvasScene();
  assert.strictEqual(calls.contents[0].morphs, false);
  assert.strictEqual(calls.sceneContents[0].lights, false);
  assert.strictEqual(calls.sceneContents[0].cameras, false);
  assert.strictEqual(calls.sceneContents[0].metadata, false);
});

test('PlayCanvas: Knoten-Tags landen als userData im Export', () => {
  // Der Befund: Der Konverter kopierte nur Name und Matrix. PlayCanvas legt
  // eigene Daten in `tags` ab; der three.js-Exporter schreibt userData nach
  // `extras`. Ohne diesen Schritt ging jede Knotenangabe verloren — und seit
  // die Bestandsaufnahme `tags` als Metadaten meldet, hätte die Prüfung das
  // bei jedem PlayCanvas-Modell als Verlust gemeldet.
  const { three, state } = start({ engine: 'playcanvas' });
  const app = state.sandbox.pc.Application.getApplication();
  const node = app.root.children[0].children[0];
  node.tags = ['lack', 'karosserie'];
  node.templateId = '1234';

  state.sandbox.__THREED_exportPlayCanvasScene();

  const scene = three.captured[0].scene;
  // Den Knoten mit den Daten suchen.
  let found = null;
  walkAll(scene, (o) => {
    if (o.userData && o.userData.tags) found = o.userData;
  });
  assert.ok(found, 'userData.tags muss am Knoten stehen');
  // Kein deepStrictEqual: Das Array entsteht in der vm-Sandbox und hat
  // dortigen Array-Prototyp; verglichen wird der Inhalt.
  assert.strictEqual(found.tags.length, 2);
  assert.strictEqual(found.tags[0], 'lack');
  assert.strictEqual(found.tags[1], 'karosserie');
  assert.strictEqual(found.templateId, '1234');
  assert.strictEqual(found.source, 'playcanvas');
});

test('PlayCanvas: Knoten ohne Daten bekommen kein leeres userData-Objekt', () => {
  // Gegenprobe: Ein leeres userData würde als `extras: {}` in der Datei
  // stehen — und ein leerer Block ist kein Metadatum. Geprüft wird an den
  // Knoten, die der Konverter aus PlayCanvas-Knoten baut (Wurzel und
  // Gruppe), nicht an der Wurzel des Exports.
  const { three, state } = start({ engine: 'playcanvas' });
  state.sandbox.__THREED_exportPlayCanvasScene();
  const scene = three.captured[0].scene;
  const leere = [];
  walkAll(scene, (o) => {
    // Nur Knoten, deren Name aus der PlayCanvas-Szene stammt.
    if (o.name && /Konfigurator|Karosserie/.test(o.name) &&
        o.userData && Object.keys(o.userData).length === 0) {
      leere.push(o.name);
    }
  });
  assert.strictEqual(leere.length, 0, 'kein Knoten mit leerem userData: ' + leere.join(', '));
});
