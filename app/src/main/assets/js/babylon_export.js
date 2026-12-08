/*
 * ThreeD — babylon_export.js
 * Szene-Re-Export für Babylon.js-Seiten (Strategie A, höchste Fidelity).
 *
 * Nutzt den offiziellen glTF-Exporter von Babylon.js:
 *   BABYLON.GLTF2Export.GLBAsync(scene, "model")
 * aus @babylonjs/serializers (Apache 2.0). Der Exporter muss von der
 * Seite geladen sein oder wird von ThreeD mitgeliefert (siehe README).
 *
 * Unterstützt: PBRMaterial, StandardMaterial (→ MetallicRoughness),
 * SpecularGlossiness (→ MetallicRoughness), Node-Animationen,
 * Skinning, Morph Targets, optional Draco-Kompression.
 */
(function () {
  'use strict';

  if (window.__THREED_BABYLON_EXPORT_INSTALLED__) return;
  window.__THREED_BABYLON_EXPORT_INSTALLED__ = true;

  // ------------------------------------------------------------------
  // Szene finden
  // ------------------------------------------------------------------
  function findScene() {
    try {
      var BABYLON = window.BABYLON;
      if (!BABYLON) return null;

      // 1. Zuletzt erstellte Szene der Engine
      if (BABYLON.Engine && BABYLON.Engine.LastCreatedScene) {
        return BABYLON.Engine.LastCreatedScene;
      }

      // 2. Über die Engine-Instanz
      if (BABYLON.Engine && BABYLON.Engine.Instances && BABYLON.Engine.Instances.length > 0) {
        var engine = BABYLON.Engine.Instances[0];
        if (engine.scenes && engine.scenes.length > 0) {
          return engine.scenes[engine.scenes.length - 1];
        }
      }

      // 3. Häufige Globals
      var candidates = ['scene', 'viewer', 'app'];
      for (var i = 0; i < candidates.length; i++) {
        var obj = window[candidates[i]];
        if (obj && obj.getEngine && obj.meshes) return obj;
      }
    } catch (e) { /* ignore */ }
    return null;
  }

  // ------------------------------------------------------------------
  // Was hat die Szene an Animation und Rigging?
  //
  // Die Treuepruefung auf der Android-Seite (ExportFidelity) kann nur
  // vergleichen, wenn sie weiss, was zu erwarten war. Der three.js-Pfad
  // meldet das seit Runde 14; der Babylon-Pfad nicht — Folge: Bei einer
  // Babylon-Seite mit Animationen lief die Pruefung ins Leere
  // (NothingToCheck), und ein Verlust blieb unbemerkt.
  // ------------------------------------------------------------------
  function collectClips(scene) {
    var groups = [];
    try {
      var manager = scene.animationGroups || [];
      for (var i = 0; i < manager.length; i++) {
        var group = manager[i];
        // Eine Gruppe ohne Ziel-Tracks bewegt nichts — zaehlt nicht.
        if (group && group.targetedAnimations && group.targetedAnimations.length > 0) {
          groups.push(group);
        }
      }
    } catch (e) { /* ignore */ }
    return groups;
  }

  /**
   * Materialien, Texturen und Morph-Targets.
   *
   * Dieselbe Begruendung wie beim three.js-Pfad: Ohne diese Angaben kann
   * die Treuepruefung nur Animation und Rigging vergleichen. Verliert der
   * Export die Materialien, bleibt das unbemerkt.
   */
  function contentInfo(scene) {
    var hasMaterials = false;
    var textureKeys = {};
    var textureCount = 0;
    var hasMorphs = false;
    try {
      var meshes = scene.meshes || [];
      for (var i = 0; i < meshes.length; i++) {
        var mesh = meshes[i];
        if (!mesh) continue;
        var material = mesh.material;
        if (material) {
          hasMaterials = true;
          // Babylon legt Texturen als Eigenschaften am Material ab
          // (diffuseTexture, bumpTexture, …). Gezaehlt wird jedes
          // eindeutige Textur-Objekt.
          for (var key in material) {
            if (!material.hasOwnProperty(key)) continue;
            var value = material[key];
            if (value && value.getInternalTexture && value.uniqueId != null) {
              var id = String(value.uniqueId);
              if (!textureKeys[id]) {
                textureKeys[id] = true;
                textureCount++;
              }
            }
          }
        }
        if (mesh.morphTargetManager && mesh.morphTargetManager.numTargets > 0) {
          hasMorphs = true;
        }
      }
    } catch (e) { /* ignore */ }
    return {
      hasMaterials: hasMaterials,
      hasTextures: textureCount > 0,
      hasMorphs: hasMorphs
    };
  }

  /**
   * Lichter, Kameras und Metadaten.
   *
   * Der Befund: Der Babylon-Pfad meldete nur Animation, Rigging, Material,
   * Texturen und Morphs. Lichter, Kameras und `extras` kennt
   * ExportFidelity aber auch — und zwar als eigenes Ergebnis. Meldete die
   * Seite sie nicht, blieb `hadLights` usw. `null`, und die Pruefung
   * schwieg: Eine Babylon-Szene, die alle Materialien und alle Lichter
   * verliert, wurde als "Kept" gemeldet. Derselbe Verlust waere im
   * three.js-Pfad aufgeschrieben worden.
   *
   * Gezaehlt wird, was der Exporter auch schreiben kann: `Light`-Instanzen
   * (Babylon schreibt sie als KHR_lights_punctual) und `Camera`-Instanzen.
   * Metadaten sind alles, was am Knoten in `metadata` oder in einem
   * nicht-leeren `extras`-Feld steht.
   */
  // Metadaten-Auswahl fuer den glTF-Exporter.
  //
  // Der Befund: `sceneContentInfo` meldet Knoten-Metadaten als vorhanden,
  // der Export liess sie aber fallen. Babylons Exporter liest Metadaten
  // ausschliesslich ueber `metadataSelector`; der Standard darin ist
  // `metadata?.gltf?.extras`. Ein Knoten mit eigenem `metadata`-Objekt
  // landet damit in keiner Datei — gemeldet, aber nicht uebertragen.
  //
  // Die Regel aus Kapitel 49: Melden ist kein Ersatz fuer Uebertragen.
  // Der Selektor uebernimmt daher beides — `metadata.gltf.extras`, wie der
  // Exporter es erwartet, und das eigene `metadata`-Objekt, damit nichts
  // verschwindet. Leere Objekte werden zu null: `extras: {}` waere eine
  // Behauptung ohne Inhalt.
  function metadataToExtras(metadata) {
    if (!metadata || typeof metadata !== 'object') return null;
    var merged = {};
    var count = 0;
    try {
      var standard = metadata.gltf && metadata.gltf.extras;
      if (standard && typeof standard === 'object') {
        for (var a in standard) {
          if (Object.prototype.hasOwnProperty.call(standard, a)) {
            merged[a] = standard[a];
            count++;
          }
        }
      }
      for (var b in metadata) {
        if (!Object.prototype.hasOwnProperty.call(metadata, b)) continue;
        if (b === 'gltf') continue;          // bereits oben uebernommen
        if (merged[b] !== undefined) continue; // Standardwert gewinnt nicht
        merged[b] = metadata[b];
        count++;
      }
    } catch (e) { return null; }
    return count > 0 ? merged : null;
  }

  function sceneContentInfo(scene) {
    var hasLights = false;
    var hasCameras = false;
    var hasMetadata = false;
    try {
      // Lichter und Kameras haengen als eigene Listen an der Szene.
      if (scene.lights && scene.lights.length > 0) {
        for (var i = 0; i < scene.lights.length; i++) {
          if (scene.lights[i]) hasLights = true;
        }
      }
      if (scene.cameras && scene.cameras.length > 0) {
        for (var c = 0; c < scene.cameras.length; c++) {
          if (scene.cameras[c]) hasCameras = true;
        }
      }
      // Knoten-Metadaten: Babylon schreibt `metadata` je Knoten nach
      // `extras`. Ein leeres Objekt zaehlt nicht — sonst meldete jeder
      // Viewer mit Standardknoten Metadaten, die keine sind.
      var nodes = scene.transformNodes || [];
      var all = (scene.meshes || []).concat(nodes);
      for (var n = 0; n < all.length && !hasMetadata; n++) {
        var o = all[n];
        if (!o) continue;
        if (o.metadata && typeof o.metadata === 'object' &&
            Object.keys(o.metadata).length > 0) {
          hasMetadata = true;
        } else if (o.extras && typeof o.extras === 'object' &&
            Object.keys(o.extras).length > 0) {
          hasMetadata = true;
        }
      }
    } catch (e) { /* ignore */ }
    return { hasLights: hasLights, hasCameras: hasCameras, hasMetadata: hasMetadata };
  }

  function hasSkins(scene) {
    try {
      var meshes = scene.meshes || [];
      for (var i = 0; i < meshes.length; i++) {
        if (meshes[i] && meshes[i].skeleton) return true;
      }
    } catch (e) { /* ignore */ }
    return false;
  }

  // ------------------------------------------------------------------
  // Export auslösen (wird von Android per evaluateJavascript aufgerufen)
  // ------------------------------------------------------------------
  window.__THREED_exportBabylonScene = function () {
    var bridge = (typeof ThreeDBridge !== 'undefined') ? ThreeDBridge : null;
    if (!bridge) return 'no-bridge';

    var BABYLON = window.BABYLON;
    if (!BABYLON) return 'no-babylon';

    var scene = findScene();
    if (!scene) return 'no-scene';

    var exporter = BABYLON.GLTF2Export;
    if (!exporter || !exporter.GLBAsync) return 'no-exporter';

    // Erwartung anmelden, bevor der Export startet. Dieselbe jobId wird
    // unten fuer die Chunk-Uebertragung benutzt — sonst findet die Pruefung
    // die Erwartung nicht.
    var jobId = 'job' + Date.now() + '_' + Math.floor(Math.random() * 1e6);
    try {
      if (typeof bridge.setExportExpectation === 'function') {
        var clips = collectClips(scene);
        bridge.setExportExpectation(jobId, clips.length > 0, hasSkins(scene));
        if (typeof bridge.setExportContent === 'function') {
          var info = contentInfo(scene);
          bridge.setExportContent(
            jobId,
            info.hasMaterials,
            info.hasTextures,
            info.hasMorphs
          );
        }
        // Lichter, Kameras, Metadaten: eigene Meldung, eigene Methode —
        // genau wie im three.js-Pfad, damit eine aeltere Bruecke den Export
        // nicht verhindert.
        if (typeof bridge.setExportSceneContent === 'function') {
          var sceneInfo = sceneContentInfo(scene);
          bridge.setExportSceneContent(
            jobId,
            sceneInfo.hasLights,
            sceneInfo.hasCameras,
            sceneInfo.hasMetadata
          );
        }
      }
    } catch (e) { /* ignore */ }

    try {
      exporter.GLBAsync(scene, 'threed-model', {
        // Kein Namensfilter.
        //
        // Hier stand `!/skybox|background/i.test(node.name)`. Das war ein
        // stiller Datenverlust: Ein Knoten, der „Background" heißt, kann
        // ein echtes Bauteil sein — ein Hintergrundmodell, eine Kulisse,
        // ein „Skybox"-Objekt des eigentlichen Assets. Der Nutzer sieht es
        // in der App und bekommt es nicht in der Datei.
        //
        // Eine Himmelssphäre ist erkennbar an ihrer Geometrie, nicht an
        // ihrem Namen: winzige Kamera-Distanz, `infiniteDistance` gesetzt,
        // kein Material mit Textur, das zum Modell gehört. Diese
        // Unterscheidung ist zu unsicher fuer einen Filter — deshalb wird
        // nichts gefiltert. Was die Seite zeigt, kommt in die Datei.
        removeNoopRootNodes: true,
        // Metadaten wirklich uebertragen (siehe metadataToExtras oben).
        metadataSelector: metadataToExtras,
        meshCompressionMethod: 'None' // unkomprimiert = maximal kompatibel
      }).then(function (result) {
        // result.files["threed-model.glb"] ist ein Blob
        var blob = result.files['threed-model.glb'];
        if (!blob) {
          try { bridge.onExportError('babylon: keine GLB-Datei im Export'); } catch (e) {}
          return;
        }
        blob.arrayBuffer().then(function (buf) {
          var bytes = new Uint8Array(buf);

          // Chunked-Übertragung (64 KB) — schont den WebView-Speicher
          if (typeof bridge.beginSceneExport === 'function') {
            var CHUNK = 64 * 1024;
            var total = Math.ceil(bytes.length / CHUNK);
            bridge.beginSceneExport(jobId, 'babylonjs', bytes.length);

            // Zeitversetzt senden: synchrone Brückenaufrufe in einer
            // Schleife blockieren den Render-Thread (ANR bei großen Szenen).
            var c = 0;
            function pushNextChunk() {
              if (c >= total) {
                bridge.finishSceneExport(jobId);
                return;
              }
              try {
                var slice = bytes.subarray(c * CHUNK, Math.min((c + 1) * CHUNK, bytes.length));
                var bin = '';
                for (var j = 0; j < slice.length; j += 0x8000) {
                  bin += String.fromCharCode.apply(null, slice.subarray(j, j + 0x8000));
                }
                bridge.appendSceneExportChunk(jobId, btoa(bin));
              } catch (e) {
                try { bridge.onExportError('babylon: Übertragung abgebrochen: ' + e.message); } catch (ignored) {}
                return;
              }
              c++;
              setTimeout(pushNextChunk, 0);
            }
            pushNextChunk();
            return;
          }

          var chunkSize = 0x8000;
          var binary = '';
          for (var i = 0; i < bytes.length; i += chunkSize) {
            binary += String.fromCharCode.apply(null, bytes.subarray(i, i + chunkSize));
          }
          // Mit jobId, damit die Treuepruefung die Erwartung findet.
          if (typeof bridge.onSceneExportedWithJob === 'function') {
            bridge.onSceneExportedWithJob(btoa(binary), 'babylonjs', jobId);
          } else {
            bridge.onSceneExported(btoa(binary), 'babylonjs');
          }
        }).catch(function (e) {
          try { bridge.onExportError('babylon: ' + e.message); } catch (ignored) {}
        });
      }).catch(function (e) {
        try { bridge.onExportError('babylon: ' + (e && e.message ? e.message : e)); } catch (ignored) {}
      });
      return 'exporting';
    } catch (e) {
      return 'error: ' + e.message;
    }
  };
})();
