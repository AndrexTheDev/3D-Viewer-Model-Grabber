/*
 * ThreeD — engine_export.js
 *
 * Erkennt, welche 3D-Engine auf der Seite läuft, und exportiert Szenen
 * auch dann, wenn die Seite weder Three.js noch Babylon.js benutzt.
 *
 * Warum das nötig war: Die Szene-Erkennung kannte genau zwei Engines.
 * Alles andere — PlayCanvas, Unity WebGL, Godot, Filament, Spline, Cesium —
 * fiel auf die Puffer-Rekonstruktion zurück. Die liefert Dreiecke ohne
 * Hierarchie, ohne Materialien, ohne Animationen. Für „exakte Modelle mit
 * so vielen Informationen, wie eine GLB tragen kann" ist das zu wenig.
 *
 * Der Ansatz hier: **Die Engine der Seite wird nicht gebraucht.** ThreeD
 * bringt sein eigenes Three.js-Bundle mit (`__THREED_GLTF__`, enthält
 * GLTFExporter). Aufgabe dieses Skripts ist nur, die Geometriedaten aus
 * der fremden Engine in Three.js-Objekte zu übertragen. Der Export selbst
 * läuft dann über den offiziellen Exporter — mit Normalen, UVs, Indizes,
 * Vertexfarben, Material und Knotenhierarchie.
 *
 * Abgedeckt:
 *   PlayCanvas   — Mesh-Instanzen, Knotenhierarchie, Weltmatrizen, Material
 *   Unity WebGL  — über die Puffer-Rekonstruktion (eigener Speicher, nicht
 *                  auslesbar); Netzwerkpfad ist hier der richtige Weg
 *   Godot        — dito
 *
 * Wichtig bleibt: Der Netzwerkpfad (Strategie B/C) liefert die *originale*
 * Datei und ist immer besser als jede Rekonstruktion. Dieser Export ist
 * für Seiten gedacht, deren Modell nur clientseitig entsteht.
 */
(function () {
  'use strict';

  if (window.__THREED_ENGINE_EXPORT_INSTALLED__) return;
  window.__THREED_ENGINE_EXPORT_INSTALLED__ = true;

  function bridge() {
    return (typeof ThreeDBridge !== 'undefined') ? ThreeDBridge : null;
  }

  /** Das mitgelieferte Three.js-Bundle (unabhängig von der Seite). */
  function bundle() {
    return window.__THREED_GLTF__ || null;
  }

  function threeFor() {
    var b = bundle();
    if (b && b.THREE) return b.THREE;
    // Rückfall: Die Seite hat Three.js selbst geladen (dann sind wir
    // ohnehin im other Pfad).
    return window.THREE || null;
  }

  // ------------------------------------------------------------------
  // Engine-Erkennung
  //
  // Die Kennung ist bewusst grob und stabil: Die Oberfläche übersetzt sie.
  // Ein Erkennungsmerkmal, das nur „wahrscheinlich" stimmt, wird als
  // `unbekannt` gemeldet statt geraten — eine falsche Engine-Angabe wäre
  // schlimmer als keine.
  // ------------------------------------------------------------------
  function detect() {
    try {
      if (window.BABYLON && (window.BABYLON.Engine || window.BABYLON.Scene)) {
        return 'babylon';
      }
      // Three.js ist an mehreren Merkmalen erkennbar. Die Pruefung auf
      // `Scene` allein genuegt nicht: Manche Seiten laden nur Teile des
      // Pakets (z. B. ueber ES-Module in einer Bibliothek), und dann fehlt
      // genau dieses eine Symbol.
      if (window.THREE && (window.THREE.Scene || window.THREE.WebGLRenderer ||
          window.THREE.BufferGeometry || window.THREE.Object3D || window.THREE.Group)) {
        return 'three';
      }
      if (window.pc && (window.pc.Application || window.pc.AppBase)) {
        return 'playcanvas';
      }
      // Unity WebGL legt sein Laufzeitobjekt unter einem Namen ab, den die
      // Seite wählt; verlässlich ist der Canvas mit dem Unity-Loader.
      if (window.unityInstance || window.UnityLoader || window.createUnityInstance) {
        return 'unity';
      }
      if (window.Engine && window.Engine.isWebGL2 && window.Module) {
        return 'godot';
      }
      if (window.Cesium) return 'cesium';
      if (window.SplineApp || window.spline) return 'spline';
      // model-viewer bringt Three.js mit, meldet sich aber als Element.
      if (typeof document !== 'undefined' && document.querySelector) {
        if (document.querySelector('model-viewer')) return 'modelviewer';
      }
      if (window.__THREED_GL_RECORDER__ && window.__THREED_GL_RECORDER__.drawCount > 0) {
        return 'webgl';
      }
    } catch (e) { /* ignore */ }
    return 'unknown';
  }

  window.__THREED_detectEngine = function () {
    var id = detect();
    try {
      var b = bridge();
      if (b && typeof b.onEngineDetected === 'function') b.onEngineDetected(id);
    } catch (e) { /* ignore */ }
    return id;
  };

  // ------------------------------------------------------------------
  // PlayCanvas → Three.js
  //
  // PlayCanvas (pc) ist die Engine hinter vielen Produktkonfiguratoren und
  // Play-Canvas-Seiten. Aufbau:
  //   pc.Application.getApplication() → app
  //   app.root            → Wurzel des Szenengraphen (pc.GraphNode)
  //   node.children[]     → Kinder
  //   node.meshInstances[]→ { mesh, material, node }
  //   mesh.primitives[]   → { positions, normals, uvs, indices, type }
  //   node.getWorldTransform() → pc.Mat4 mit .data (16 Zahlen)
  //
  // Das ist genau die Information, die eine GLB braucht. Der Export wird
  // nicht nachgebaut — die Daten werden in Three.js-Objekte übertragen und
  // vom offiziellen GLTFExporter geschrieben.
  // ------------------------------------------------------------------

  /** Die App-Instanz von PlayCanvas, oder null. */
  function playCanvasApp() {
    try {
      var pc = window.pc;
      if (!pc) return null;
      if (pc.Application && typeof pc.Application.getApplication === 'function') {
        var app = pc.Application.getApplication();
        if (app) return app;
      }
      // Ältere/neuere Varianten
      if (pc.app) return pc.app;
      if (window.app && window.app.root && window.app.systems) return window.app;
    } catch (e) { /* ignore */ }
    return null;
  }

  /** Wandelt ein PlayCanvas-Material in eine Three.js-Farbe. */
  function materialFor(THREE, pcMaterial) {
    var color = [1, 1, 1, 1];
    var opacity = 1;
    var unlit = false;
    try {
      if (pcMaterial && pcMaterial.diffuse) {
        var d = pcMaterial.diffuse;
        color = [d.r, d.g, d.b, pcMaterial.opacity != null ? pcMaterial.opacity : 1];
      }
      if (pcMaterial && typeof pcMaterial.opacity === 'number') opacity = pcMaterial.opacity;
      // `useLighting === false` heißt: unbeleuchtet. Das entspricht
      // KHR_materials_unlit — der Exporter schreibt das selbst.
      if (pcMaterial && pcMaterial.useLighting === false) unlit = true;
    } catch (e) { /* ignore */ }
    var mat = unlit
      ? new THREE.MeshBasicMaterial({ color: new THREE.Color(color[0], color[1], color[2]) })
      : new THREE.MeshStandardMaterial({
          color: new THREE.Color(color[0], color[1], color[2]),
          metalness: 0,
          roughness: 0.85
        });
    mat.name = (pcMaterial && pcMaterial.name) || 'PlayCanvas Material';
    if (opacity < 1) {
      mat.transparent = true;
      mat.opacity = opacity;
    }
    return mat;
  }

  /** Ein PlayCanvas-Primitive als Three.js-Geometrie. */
  function geometryFor(THREE, primitive) {
    if (!primitive || !primitive.positions || primitive.positions.length < 9) return null;
    var geometry = new THREE.BufferGeometry();
    geometry.setAttribute(
      'position',
      new THREE.Float32BufferAttribute(Array.prototype.slice.call(primitive.positions), 3)
    );
    if (primitive.normals && primitive.normals.length === primitive.positions.length) {
      geometry.setAttribute(
        'normal',
        new THREE.Float32BufferAttribute(Array.prototype.slice.call(primitive.normals), 3)
      );
    } else {
      // Ohne Normalen berechnen statt flach ausliefern: Der Exporter
      // schreibt sonst gar keine, und jeder Betrachter beleuchtet falsch.
      try { geometry.computeVertexNormals(); } catch (e) { /* ignore */ }
    }
    if (primitive.uvs && primitive.uvs.length === (primitive.positions.length / 3) * 2) {
      geometry.setAttribute(
        'uv',
        new THREE.Float32BufferAttribute(Array.prototype.slice.call(primitive.uvs), 2)
      );
    }
    if (primitive.indices && primitive.indices.length >= 3) {
      geometry.setIndex(
        new THREE.BufferAttribute(
          primitive.indices.length > 65535
            ? new Uint32Array(primitive.indices)
            : new Uint16Array(primitive.indices),
          1
        )
      );
    }
    geometry.computeBoundingBox();
    geometry.computeBoundingSphere();
    return geometry;
  }

  /** Setzt die Weltmatrix eines PlayCanvas-Knotens auf ein Three.js-Objekt. */
  /**
   * Uebertraegt Knotendaten, die PlayCanvas am Knoten haelt.
   *
   * Der Befund: Der Konverter legte threeNode und threeMesh an, kopierte
   * aber nichts ausser Name und Matrix. PlayCanvas legt eigene Daten in
   * `tags` ab; der three.js-Exporter schreibt `userData` nach `extras`.
   * Ohne diesen Schritt ging jede Knotenangabe verloren — und seit die
   * Bestandsaufnahme `tags` als Metadaten meldet, haette die Pruefung das
   * bei jedem PlayCanvas-Modell als Verlust gemeldet. Uebertragen ist
   * besser als melden.
   */
  function copyNodeData(obj, node) {
    try {
      if (!obj || !node) return;

      // Erst sammeln, dann anlegen: Ein leeres userData waere als
      // `extras: {}` in der Datei ein Block ohne Inhalt — und ein leerer
      // Block ist kein Metadatum. Genau das darf nicht entstehen.
      var data = {};
      var hasAny = false;
      if (node.tags && node.tags.length > 0) {
        data.tags = Array.prototype.slice.call(node.tags);
        hasAny = true;
      }
      // Eigene Felder, die PlayCanvas-Entwickler haeufig setzen.
      var keys = ['resourceId', 'templateId', 'label'];
      for (var k = 0; k < keys.length; k++) {
        var v = node[keys[k]];
        if (typeof v === 'string' && v.length > 0) {
          data[keys[k]] = v;
          hasAny = true;
        }
      }
      if (!hasAny) return;
      data.source = 'playcanvas';

      // Jetzt anlegen — und ein vorhandenes userData nicht ueberschreiben.
      if (!obj.userData || typeof obj.userData !== 'object') obj.userData = {};
      for (var key in data) {
        if (data.hasOwnProperty(key)) obj.userData[key] = data[key];
      }
    } catch (e) { /* ignore */ }
  }

  function applyTransform(obj, node) {
    try {
      if (!node || typeof node.getWorldTransform !== 'function') return;
      var world = node.getWorldTransform();
      var d = world && world.data;
      if (!d || d.length !== 16) return;
      // PlayCanvas speichert column-major, Three.js ebenfalls — die
      // Reihenfolge stimmt. Matrix4.fromArray erwartet genau das.
      obj.matrix.fromArray(d);
      obj.matrix.decompose(obj.position, obj.quaternion, obj.scale);
      obj.matrixAutoUpdate = false;
      obj.updateMatrixWorld(true);
    } catch (e) { /* ignore */ }
  }

  /**
   * Baut aus der PlayCanvas-Szene einen Three.js-Graphen.
   * @return {{ root: object, meshes: number, triangles: number }|null}
   */
  function playCanvasToThree(THREE, app) {
    var root = new THREE.Group();
    root.name = 'ThreeD Scene';
    var stats = { meshes: 0, triangles: 0 };
    var seenNames = {};

    function uniqueName(base) {
      var name = base || 'Node';
      if (!seenNames[name]) {
        seenNames[name] = 1;
        return name;
      }
      seenNames[name] += 1;
      return name + ' #' + seenNames[name];
    }

    function walk(node, parent) {
      if (!node) return;
      var threeNode = null;

      // Mesh-Instanzen dieses Knotens
      var instances = node.meshInstances || [];
      for (var i = 0; i < instances.length; i++) {
        var mi = instances[i];
        var mesh = mi && mi.mesh;
        var primitives = (mesh && mesh.primitives) || [];
        for (var p = 0; p < primitives.length; p++) {
          var geometry = geometryFor(THREE, primitives[p]);
          if (!geometry) continue;
          var material = materialFor(THREE, mi.material);
          var threeMesh = new THREE.Mesh(geometry, material);
          threeMesh.name = uniqueName(node.name || (mesh && mesh.name) || 'Mesh');
          // Die Weltmatrix des Knotens gilt auch fürs Mesh — sonst steht
          // das Modell an der falschen Stelle (Ursprung statt Position).
          applyTransform(threeMesh, node);
          if (!threeNode) {
            threeNode = new THREE.Group();
            threeNode.name = uniqueName(node.name || 'Node');
            applyTransform(threeNode, node);
            // Knotendaten mitnehmen, nicht nur die Matrix.
            copyNodeData(threeNode, node);
            parent.add(threeNode);
          }
          threeNode.add(threeMesh);
          stats.meshes += 1;
          var index = geometry.getIndex();
          var count = index ? index.count : geometry.getAttribute('position').count;
          stats.triangles += Math.floor(count / 3);
        }
      }

      // Kinder
      var children = node.children || [];
      for (var c = 0; c < children.length; c++) {
        walk(children[c], threeNode || parent);
      }

      // Ein Knoten ohne eigene Meshes und ohne Kinder ist eine leere
      // Gruppe — sie wird nicht angelegt (sonst wächst der Graph mit
      // hunderten bedeutungslosen Knoten).
      if (threeNode && threeNode.children.length === 0) {
        parent.remove(threeNode);
      }
    }

    try {
      walk(app.root, root);
    } catch (e) {
      return null;
    }

    if (stats.meshes === 0) return null;
    return { root: root, meshes: stats.meshes, triangles: stats.triangles };
  }

  /**
   * Hatten die PlayCanvas-Meshes Materialien und Texturen?
   *
   * Dieselbe Begruendung wie bei den anderen Export-Pfaden: Ohne diese
   * Angaben kann die Treuepruefung einen Material- oder Texturverlust
   * nicht bemerken. Der Adapter uebernimmt die Materialfarbe, aber keine
   * Texturen — das ist ein bekannter, benennbarer Verlust.
   */
  function playCanvasContent(app) {
    var hasMaterials = false;
    var hasTextures = false;
    // Der Befund: Gezaehlt wurden nur Material und Textur. Morph Targets,
    // Lichter, Kameras und Metadaten kennt ExportFidelity aber als eigenes
    // Ergebnis. Der Adapter uebernimmt Morph Targets gar nicht (siehe
    // materialFor/playCanvasToThree) — meldet aber `hadMorphTargets: false`,
    // also "hatte keine". Ein Modell mit Gesichtern oder Kleidungsvarianten
    // verliert damit seine Formen, und die Pruefung sagt "Kept".
    var hasMorphs = false;
    var hasLights = false;
    var hasCameras = false;
    var hasMetadata = false;
    try {
      var queue = [app.root];
      var guard = 0;
      while (queue.length > 0 && guard++ < 20000) {
        var node = queue.shift();
        if (!node) continue;
        // Morph Targets: PlayCanvas haelt sie am Mesh als
        // `morph`-Instanz mit `morph.targets`.
        var instances0 = node.meshInstances || [];
        for (var m0 = 0; m0 < instances0.length && !hasMorphs; m0++) {
          var morph = instances0[m0] && instances0[m0].mesh &&
            instances0[m0].mesh.morph;
          if (morph && morph.targets && morph.targets.length > 0) hasMorphs = true;
        }
        // Knoten-Metadaten: PlayCanvas legt eigene Daten in `tags` und in
        // eigenen Feldern ab; der Exporter schreibt sie als `extras`.
        if (!hasMetadata && node.tags && node.tags.length > 0) hasMetadata = true;

        var instances = node.meshInstances || [];
        for (var i = 0; i < instances.length; i++) {
          var material = instances[i] && instances[i].material;
          if (!material) continue;
          hasMaterials = true;
          // PlayCanvas haelt Texturen als Eigenschaft am Material
          // (diffuseMap, normalMap, …). Ein `texture`-Objekt mit
          // `getSource` ist eine echte Textur.
          for (var key in material) {
            if (!material.hasOwnProperty(key)) continue;
            var value = material[key];
            if (value && typeof value.getSource === 'function') {
              hasTextures = true;
            }
          }
        }
        var children = node.children || [];
        for (var c = 0; c < children.length; c++) queue.push(children[c]);
      }
      // Lichter und Kameras haengen als Komponenten an Knoten und als
      // eigene Listen an der App; beide Formen werden geprueft.
      var lights = (app.root && app.root.lights) || app.lights || [];
      if (lights.length > 0) hasLights = true;
      var cameras = (app.root && app.root.cameras) || app.cameras || [];
      if (cameras.length > 0) hasCameras = true;
      if (!hasLights && app.systems && app.systems.light) hasLights = true;
      if (!hasCameras && app.systems && app.systems.camera) hasCameras = true;
    } catch (e) { /* ignore */ }
    return {
      hasMaterials: hasMaterials,
      hasTextures: hasTextures,
      hasMorphs: hasMorphs,
      hasLights: hasLights,
      hasCameras: hasCameras,
      hasMetadata: hasMetadata
    };
  }

  /** Wie viele Animationen hat die PlayCanvas-Szene? */
  function playCanvasAnimationNames(app) {
    var names = [];
    try {
      var list = (app.root && app.root.animations) || [];
      for (var i = 0; i < list.length; i++) {
        if (list[i] && list[i].name) names.push(list[i].name);
      }
      if (names.length === 0 && app.systems && app.systems.animation) {
        // Manche Versionen halten sie am Animationssystem
        var comps = app.systems.animation.data || {};
        for (var key in comps) {
          if (!comps.hasOwnProperty(key)) continue;
          var state = comps[key];
          var anims = (state && state.animations) || [];
          for (var a = 0; a < anims.length; a++) {
            if (anims[a] && anims[a].name) names.push(anims[a].name);
          }
        }
      }
    } catch (e) { /* ignore */ }
    return names;
  }

  // ------------------------------------------------------------------
  // Gemeinsame Übergabe (identisch zum Three.js-Pfad: gechunkt, damit
  // große Szenen den WebView-Speicher nicht sprengen)
  // ------------------------------------------------------------------
  function sendScene(THREE, exporter, root, engine, animations, expectation) {
    var b = bridge();
    if (!b) return 'no-bridge';

    var jobId = 'job' + Date.now() + '_' + Math.floor(Math.random() * 1e6);
    try {
      if (typeof b.setExportExpectation === 'function') {
        b.setExportExpectation(
          jobId,
          !!(expectation && expectation.hadAnimations),
          !!(expectation && expectation.hadSkins)
        );
        if (typeof b.setExportContent === 'function') {
          b.setExportContent(
            jobId,
            !!expectation.hadMaterials,
            !!expectation.hadTextures,
            !!expectation.hadMorphTargets
          );
        }
        // Lichter, Kameras, Metadaten: eigene Methode, damit eine aeltere
        // Bruecke den Export nicht verhindert.
        if (typeof b.setExportSceneContent === 'function') {
          b.setExportSceneContent(
            jobId,
            !!expectation.hadLights,
            !!expectation.hadCameras,
            !!expectation.hadMetadata
          );
        }
      }
    } catch (e) { /* ignore */ }

    try {
      var inst = new exporter();
      inst.parse(
        root,
        function (result) {
          var bytes = new Uint8Array(result);
          var CHUNK = 64 * 1024;
          var total = Math.ceil(bytes.length / CHUNK);
          if (typeof b.beginSceneExport !== 'function') {
            var binary = '';
            for (var i = 0; i < bytes.length; i += 0x8000) {
              binary += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
            }
            b.onSceneExportedWithJob(btoa(binary), engine, jobId);
            return;
          }
          b.beginSceneExport(jobId, engine, bytes.length);
          var c = 0;
          function pushNext() {
            if (c >= total) {
              b.finishSceneExport(jobId);
              return;
            }
            try {
              var slice = bytes.subarray(c * CHUNK, Math.min((c + 1) * CHUNK, bytes.length));
              var bin = '';
              for (var j = 0; j < slice.length; j += 0x8000) {
                bin += String.fromCharCode.apply(null, slice.subarray(j, j + 0x8000));
              }
              b.appendSceneExportChunk(jobId, btoa(bin));
            } catch (e) {
              try { b.onExportError(engine + ': Übertragung abgebrochen: ' + e.message); } catch (ignored) {}
              return;
            }
            c++;
            setTimeout(pushNext, 0);
          }
          pushNext();
        },
        function (error) {
          try {
            b.onExportError(engine + ': ' + (error && error.message ? error.message : error));
          } catch (e) { /* ignore */ }
        },
        {
          binary: true,
          onlyVisible: false,
          trs: false,
          maxTextureSize: 4096,
          // Fremde Materialien tragen oft eigene Daten in userData; ohne
          // diese Option gingen sie verloren.
          includeCustomExtensions: true,
          animations: (animations && animations.length) ? animations : undefined
        }
      );
      return 'exporting';
    } catch (e) {
      return 'error: ' + e.message;
    }
  }

  /**
   * PlayCanvas-Szene als GLB.
   * @return {string} Status wie bei den anderen Exportern
   */
  window.__THREED_exportPlayCanvasScene = function () {
    if (!bridge()) return 'no-bridge';
    var app = playCanvasApp();
    if (!app) return 'no-scene';
    var THREE = threeFor();
    var b = bundle();
    if (!THREE) return 'no-three';
    var Exporter = (b && b.GLTFExporter) || THREE.GLTFExporter;
    if (!Exporter) return 'no-exporter';

    var converted;
    try {
      converted = playCanvasToThree(THREE, app);
    } catch (e) {
      return 'error: ' + e.message;
    }
    if (!converted) return 'no-geometry';

    var animationNames = playCanvasAnimationNames(app);
    var content = playCanvasContent(app);
    return sendScene(
      THREE,
      Exporter,
      converted.root,
      'playcanvas',
      null, // PlayCanvas-Animationen sind keine AnimationClips; die
            // Übernahme wäre Raten — der Verlust wird stattdessen gemeldet.
      {
        hadAnimations: animationNames.length > 0,
        hadSkins: false,
        // Der Adapter uebernimmt die Materialfarbe, aber keine Texturen.
        // Beides wird gemeldet: Hatte die Szene Materialien, muss im
        // Export eines stehen (sonst ist etwas schiefgegangen); hatte sie
        // Texturen, ist deren Fehlen ein bekannter Verlust.
        hadMaterials: content.hasMaterials,
        hadTextures: content.hasTextures,
        // Ehrlich statt bequem: Der Adapter uebernimmt keine Morph Targets.
        // Hatte die Szene welche, ist ihr Fehlen ein benennbarer Verlust —
        // und genau das soll die Pruefung sagen, statt "hatte keine".
        hadMorphTargets: content.hasMorphs,
        hadLights: content.hasLights,
        hadCameras: content.hasCameras,
        hadMetadata: content.hasMetadata
      }
    );
  };

  // ------------------------------------------------------------------
  // Selbstauskunft: Was kann auf dieser Seite exportiert werden?
  //
  // Wird von der Oberfläche abgefragt, bevor der Nutzer auf „Extrahieren"
  // drückt. Damit bekommt er eine Aussage statt einer Fehlermeldung:
  // „PlayCanvas erkannt, Szenen-Export verfügbar" oder „Unity WebGL —
  // Modell nur über die Netzwerk-Sicherung".
  // ------------------------------------------------------------------
  window.__THREED_exportCapability = function () {
    var engine = detect();
    var sceneExport = false;
    try {
      if (engine === 'three') sceneExport = typeof window.__THREED_exportThreeScene === 'function';
      else if (engine === 'babylon') sceneExport = typeof window.__THREED_exportBabylonScene === 'function';
      else if (engine === 'playcanvas') {
        sceneExport = !!(bundle() || window.THREE) && !!playCanvasApp();
      }
      else if (engine === 'modelviewer') {
        sceneExport = typeof window.__THREED_exportThreeScene === 'function';
      }
    } catch (e) { /* ignore */ }
    var buffers = false;
    try {
      var rec = window.__THREED_GL_RECORDER__;
      buffers = !!(rec && rec.drawCount > 0);
    } catch (e) { /* ignore */ }
    return JSON.stringify({ engine: engine, sceneExport: sceneExport, buffers: buffers });
  };
})();
