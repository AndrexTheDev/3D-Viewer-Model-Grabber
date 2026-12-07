#!/usr/bin/env bash
#
# Baut das selbst-enthaltene Three.js-Bundle inklusive aller Decoder.
#
# Ergebnis (wird eingecheckt, damit der Android-Build ohne npm auskommt):
#   app/src/main/assets/js/vendor/three_bundle.js
#   app/src/main/assets/decoders/draco/{draco_decoder.js,draco_decoder.wasm,draco_wasm_wrapper.js}
#   app/src/main/assets/decoders/basis/{basis_transcoder.js,basis_transcoder.wasm}
#
# Alle Komponenten sind frei:
#   three.js        MIT
#   Draco           Apache 2.0
#   Basis Universal Apache 2.0
#   meshoptimizer   MIT
#   esbuild         MIT (nur Build-Werkzeug, nicht im APK)
#
# Aufruf:  tools/build-three-bundle.sh [three-version]
#
set -euo pipefail

THREE_VERSION="${1:-0.187.0}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK="${TMPDIR:-/tmp}/threed-three-bundle"

echo "==> ThreeD: Three.js-Bundle bauen (three $THREE_VERSION)"
rm -rf "$WORK"
mkdir -p "$WORK"
cd "$WORK"

npm init -y >/dev/null 2>&1
npm install --no-audit --no-fund "three@${THREE_VERSION}" "esbuild@0.25.0" >/dev/null

cat > entry.js <<'ENTRY'
import * as THREE from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { DRACOLoader } from 'three/addons/loaders/DRACOLoader.js';
import { KTX2Loader } from 'three/addons/loaders/KTX2Loader.js';
import { MeshoptDecoder } from 'three/addons/libs/meshopt_decoder.module.js';
import { GLTFExporter } from 'three/addons/exporters/GLTFExporter.js';

// Decoder-Pfade werden zur Laufzeit von der App injiziert (Blob-URLs).
const decoderUrls = { draco: null, basis: null };

function installDecoders(urls) {
  if (!urls) return;
  if (urls.draco) decoderUrls.draco = urls.draco;
  if (urls.basis) decoderUrls.basis = urls.basis;
}

function decoderUrlFromBase64(base64, mime) {
  if (!base64) return null;
  const bin = atob(base64);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
  return URL.createObjectURL(new Blob([bytes], { type: mime || 'application/octet-stream' }));
}

function createPipeline(renderer) {
  const dracoLoader = new DRACOLoader();
  try { dracoLoader.setDecoderConfig({ type: 'wasm' }); } catch (e) { /* ignore */ }
  if (decoderUrls.draco) dracoLoader.setDecoderPath(decoderUrls.draco);

  const ktx2Loader = new KTX2Loader();
  if (decoderUrls.basis) ktx2Loader.setTranscoderPath(decoderUrls.basis);
  if (renderer) {
    try { ktx2Loader.detectSupport(renderer); } catch (e) { /* ignore */ }
  }

  const loader = new GLTFLoader();
  loader.setDRACOLoader(dracoLoader);
  loader.setKTX2Loader(ktx2Loader);
  loader.setMeshoptDecoder(MeshoptDecoder);

  return { loader, exporter: new GLTFExporter(), dracoLoader, ktx2Loader };
}

function readExtensions(arrayBuffer) {
  try {
    const view = new DataView(arrayBuffer);
    if (view.getUint32(0, true) !== 0x46546C67) return null;
    if (view.getUint32(16, true) !== 0x4E4F534A) return null;
    const len = view.getUint32(12, true);
    const json = JSON.parse(new TextDecoder('utf-8').decode(new Uint8Array(arrayBuffer, 20, len)));
    return {
      extensionsUsed: json.extensionsUsed || [],
      extensionsRequired: json.extensionsRequired || [],
      generator: json.asset && json.asset.generator,
      copyright: json.asset && json.asset.copyright,
      counts: {
        meshes: (json.meshes || []).length,
        nodes: (json.nodes || []).length,
        materials: (json.materials || []).length,
        textures: (json.textures || []).length,
        images: (json.images || []).length,
        animations: (json.animations || []).length,
        skins: (json.skins || []).length
      }
    };
  } catch (e) {
    return null;
  }
}

function needsDecoder(info) {
  if (!info) return false;
  const all = (info.extensionsUsed || []).concat(info.extensionsRequired || []);
  return all.some((e) => /draco|meshopt|basis|ktx/i.test(e));
}

/** Lädt ein (ggf. komprimiertes) GLB und exportiert es unkomprimiert neu. */
function repack(arrayBuffer, options) {
  const opts = options || {};
  const pipe = createPipeline(opts.renderer || null);
  return pipe.loader.parseAsync(arrayBuffer, '').then((gltf) =>
    new Promise((resolve, reject) => {
      pipe.exporter.parse(
        gltf.scene,
        (result) => resolve(result),
        (err) => reject(err),
        {
          binary: true,
          onlyVisible: opts.onlyVisible !== false,
          maxTextureSize: opts.maxTextureSize || 4096,
          animations: gltf.animations && gltf.animations.length ? gltf.animations : undefined
        }
      );
    })
  );
}

function isGlb(buffer) {
  if (!buffer || buffer.byteLength < 12) return false;
  const view = new DataView(buffer);
  return view.getUint32(0, true) === 0x46546C67 && view.getUint32(4, true) === 2;
}

const api = {
  version: 'THREE_VERSION_PLACEHOLDER',
  THREE, GLTFLoader, GLTFExporter, DRACOLoader, KTX2Loader, MeshoptDecoder,
  createPipeline, installDecoders, decoderUrlFromBase64,
  readExtensions, needsDecoder, repack, isGlb
};

globalThis.__THREED_GLTF__ = api;
export default api;
ENTRY

sed -i "s/THREE_VERSION_PLACEHOLDER/${THREE_VERSION}/" entry.js

echo "==> Bündeln"
npx esbuild entry.js \
  --bundle --format=iife --platform=browser --target=es2020 \
  --minify --external:fs --external:path \
  --outfile=bundle.min.js

echo "==> In das Projekt kopieren"
DEST="$ROOT/app/src/main/assets"
mkdir -p "$DEST/js/vendor" "$DEST/decoders/draco" "$DEST/decoders/basis"
cp bundle.min.js "$DEST/js/vendor/three_bundle.js"
cp node_modules/three/examples/jsm/libs/draco/gltf/draco_decoder.js "$DEST/decoders/draco/"
cp node_modules/three/examples/jsm/libs/draco/gltf/draco_decoder.wasm "$DEST/decoders/draco/"
cp node_modules/three/examples/jsm/libs/draco/gltf/draco_wasm_wrapper.js "$DEST/decoders/draco/"
cp node_modules/three/examples/jsm/libs/basis/basis_transcoder.js "$DEST/decoders/basis/"
cp node_modules/three/examples/jsm/libs/basis/basis_transcoder.wasm "$DEST/decoders/basis/"
cp node_modules/three/LICENSE "$DEST/js/vendor/LICENSE-three.txt"

echo "==> Fertig:"
du -h "$DEST/js/vendor/three_bundle.js" "$DEST/decoders/draco/"* "$DEST/decoders/basis/"*
