/*
 * ThreeD — Erkennungsregeln in JS und Kotlin müssen übereinstimmen.
 *
 * Warum das ein eigener Test ist: Dieselbe Frage — "ist diese URL ein
 * Modell?" — wird an drei Stellen beantwortet:
 *
 *   hooks.js                  __THREED_isModelUrl   (im Browser)
 *   ModelDetector.kt          hasModelExtension / isSiblingFile  (Kotlin)
 *   NetworkModelFilter.kt     shouldReport            (Netzwerkverkehr)
 *
 * Laufen die Listen auseinander, entstehen Fehler, die niemand als Fehler
 * erkennt:
 *
 *   - JS kennt ".glb", Kotlin nicht  → die Seite meldet ein Modell, das
 *     die App nicht als Modell annimmt ("kein Modell erkannt").
 *   - Kotlin kennt mehr als JS       → Modelle werden im Netzwerkverkehr
 *     gefunden, aber im Browser nie erkannt.
 *   - Eine Begleitdatei gilt in einer Schicht als Modell → der Nutzer
 *     sieht ".bin" als Eintrag, der sich nicht öffnen lässt.
 *
 * Der Test liest die Listen **aus dem Quelltext** (nicht aus einer Kopie)
 * und vergleicht sie. Damit fällt jede künftige Änderung auf, die nur
 * eine Seite nachzieht.
 */
'use strict';

const test = require('node:test');
const assert = require('node:assert');
const fs = require('fs');
const path = require('path');
const H = require('./harness');

const ROOT = path.join(__dirname, '..', '..');
const DETECTOR = path.join(
  ROOT, 'app', 'src', 'main', 'java', 'com', 'threed', 'app', 'extraction', 'ModelDetector.kt'
);

/** Liest eine Kotlin-Liste: `private val NAME = listOf("a", "b", ...)`. */
function kotlinList(source, name) {
  const re = new RegExp(`val\\s+${name}\\s*=\\s*listOf\\(([\\s\\S]*?)\\)`);
  const match = source.match(re);
  if (!match) throw new Error(`Liste ${name} nicht gefunden`);
  return [...match[1].matchAll(/"([^"]+)"/g)].map((m) => m[1]);
}

function loadDetector() {
  const source = fs.readFileSync(DETECTOR, 'utf8');
  return {
    modelExtensions: kotlinList(source, 'MODEL_EXTENSIONS'),
    siblingExtensions: kotlinList(source, 'SIBLING_EXTENSIONS')
  };
}

/** Startet hooks.js und liefert die Prüffunktion. */
function startHooks(options) {
  const o = options || {};
  const { bridge } = H.createBridge();
  const state = H.runScript({
    script: H.readScript('hooks.js'),
    bridge,
    window: o.window || {},
    domOptions: { title: 'Erkennung', readyState: 'complete' },
    filename: 'hooks.js',
    installFetch: false
  });
  return state.sandbox;
}

test('Erkennung: jede Kotlin-Endung wird auch in JS erkannt', () => {
  const detector = loadDetector();
  const sandbox = startHooks();
  const missing = [];
  detector.modelExtensions.forEach((ext) => {
    const url = `https://cdn.example.com/modell.${ext}`;
    if (!sandbox.__THREED_isModelUrl(url)) missing.push(ext);
  });
  assert.deepStrictEqual(
    missing,
    [],
    `Diese Endungen kennt Kotlin, aber hooks.js nicht: ${missing.join(', ')}`
  );
});

test('Erkennung: jede JS-Endung kennt auch Kotlin', () => {
  const detector = loadDetector();
  // Die Liste aus hooks.js holen, indem eine URL je Endung geprüft wird —
  // so wird der echte Code gefragt und keine zweite Kopie gepflegt.
  const known = [];
  const probes = [
    'glb', 'gltf', 'obj', 'fbx', 'usdz', 'usd', 'stl', 'ply', 'dae',
    '3mf', 'splat', 'spz', 'zip', 'glb2', 'abc', 'xyz'
  ];
  const sandbox = startHooks({ window: { __THREED_CONFIG__: { domScan: false } } });
  probes.forEach((ext) => {
    if (sandbox.__THREED_isModelUrl(`https://cdn.example.com/m.${ext}`)) known.push(ext);
  });
  const extra = known.filter((ext) => !detector.modelExtensions.includes(ext));
  assert.deepStrictEqual(
    extra,
    [],
    `hooks.js erkennt mehr als Kotlin: ${extra.join(', ')}`
  );
});

test('Erkennung: Begleitdateien gelten nirgends als Modell', () => {
  // Der Absturz, den dieser Test verhindert hätte: In hooks.js stand
  // `SIBLING_EXTENSIONS`, ohne dass die Liste definiert war. Jeder Aufruf
  // warf einen ReferenceError — die gesamte Erkennung war funktionslos.
  // Aufgefallen ist das erst, als das Skript wirklich lief.
  const detector = loadDetector();
  const sandbox = startHooks();
  detector.siblingExtensions.forEach((ext) => {
    const url = `https://cdn.example.com/puffer.${ext}`;
    // Kein Absturz:
    assert.strictEqual(
      sandbox.__THREED_isModelUrl(url),
      false,
      `.${ext} ist eine Begleitdatei und darf kein Modell sein`
    );
  });
  // Gegenprobe: Die Funktion tut überhaupt etwas.
  assert.strictEqual(sandbox.__THREED_isModelUrl('https://cdn.example.com/m.glb'), true);
});

test('Erkennung: JS- und Kotlin-Liste der Begleitdateien sind gleich', () => {
  // Die Begleitdateien werden über einen Pfad geprüft, der sonst als
  // Modell Kandidat wäre (/asset/): Nur dann sagt ein `false` etwas aus.
  // Bei `/a.png` wäre `false` auch ohne Begleitdatei-Regel richtig — die
  // Endung ist einfach kein Modell. Genau daran ist der erste Anlauf
  // dieses Tests gescheitert.
  const detector = loadDetector();
  const sandbox = startHooks();
  const mismatched = [];
  detector.siblingExtensions.forEach((ext) => {
    const url = `https://cdn.example.com/asset/modell.${ext}`;
    if (sandbox.__THREED_isModelUrl(url) !== false) mismatched.push(ext);
  });
  // Gegenprobe: Ohne die Begleitdatei-Regel wäre dieselbe URL ein Kandidat.
  assert.strictEqual(
    sandbox.__THREED_isModelUrl('https://cdn.example.com/asset/modell.js'),
    false,
    'js ist kein Modell'
  );
  assert.strictEqual(
    sandbox.__THREED_isModelUrl('https://cdn.example.com/asset/modell'),
    true,
    'ohne Endung mit Modell-Pfad: Kandidat'
  );
  assert.deepStrictEqual(mismatched, [], `Widerspruch bei: ${mismatched.join(', ')}`);
});

test('Erkennung: Query, Fragment und Großschreibung ändern nichts', () => {
  const sandbox = startHooks();
  const variants = [
    'https://x.example.com/MODELL.GLB',
    'https://x.example.com/modell.glb?v=3',
    'https://x.example.com/modell.glb#frag',
    'https://x.example.com/modell.GLB?token=abc'
  ];
  variants.forEach((url) => {
    assert.strictEqual(sandbox.__THREED_isModelUrl(url), true, url);
  });
});

test('Erkennung: kaputte Eingaben werfen nicht', () => {
  // Die Funktion läuft im Netzwerkpfad und wird mit allem aufgerufen, was
  // eine Seite anfragt. Ein Wurf dort hieße: Das Hook-Skript bricht ab
  // und die Seite ist für die App verloren.
  const sandbox = startHooks();
  const inputs = ['', null, undefined, 'data:application/octet-stream;base64,AAA', 'blob:https://x/1', 'https://x.example.com/'];
  inputs.forEach((input) => {
    assert.doesNotThrow(() => sandbox.__THREED_isModelUrl(input), `Eingabe: ${String(input)}`);
    assert.strictEqual(sandbox.__THREED_isModelUrl(input), false, `Eingabe: ${String(input)}`);
  });
});

test('Erkennung: Pfad ohne Endung gilt als Kandidat', () => {
  // `/api/asset/7f3a` — viele CDNs liefern Modelle ohne Endung. Ob wirklich
  // ein Modell ankommt, entscheiden die Bytes; hier geht es nur darum, dass
  // der Kandidat überhaupt gemeldet wird.
  const sandbox = startHooks();
  assert.strictEqual(sandbox.__THREED_isModelUrl('https://api.example.com/asset/7f3a'), true);
  assert.strictEqual(sandbox.__THREED_isModelUrl('https://api.example.com/user/profile'), false);
});

test('Erkennung: fetch-Hook überlebt eine Seite ohne fetch', () => {
  // Der Befund: `window.fetch.bind(window)` stand ohne Prüfung da. Fehlte
  // fetch, brach das GESAMTE Skript ab — keine Erkennung, kein DOM-Scan,
  // keine Pufferaufzeichnung. Auf so einer Seite war die App blind.
  const { bridge, calls } = H.createBridge();
  const state = H.runScript({
    script: H.readScript('hooks.js'),
    bridge,
    domOptions: { title: 'Ohne fetch', readyState: 'complete' },
    filename: 'hooks.js',
    installFetch: false
  });
  assert.strictEqual(typeof state.sandbox.__THREED_isModelUrl, 'function', 'Skript lief durch');
  assert.strictEqual(typeof state.sandbox.__THREED_exportWebGLBuffers, 'function', 'Pufferpfad da');
  assert.ok(calls, 'Brücke vorhanden');
});

test('Signaturliste waechst nicht unbegrenzt', () => {
  // Befund: sentSignatures hatte keine Grenze. Jede erkannte Antwort
  // hinterliess ~80 Zeichen; im WebView lebt das im Speicher des Nutzers.
  const src = H.readScript('hooks.js');
  assert.ok(src.includes('MAX_SIGNATURES'),
    'die Signaturliste braucht eine Grenze');
  // Und sie muss beim Ueberschreiten tatsaechlich geleert werden, nicht nur
  // eine Zahl deklarieren.
  assert.ok(/sentSignatureCount\s*>=\s*MAX_SIGNATURES/.test(src),
    'die Grenze muss geprueft werden');
  assert.ok(/sentSignatures\s*=\s*Object\.create\(null\)/.test(src),
    'beim Erreichen muss die Liste zurueckgesetzt werden');
});

test('Dedupe verliert kein Modell mit gleichem Praefix und gleicher Laenge', async () => {
  const { bridge, calls } = H.createBridge();
  const first = new Uint8Array(64);
  const second = new Uint8Array(64);
  for (let i = 0; i < 24; i++) first[i] = second[i] = i + 1;
  first[24] = 0x31;
  second[24] = 0x72;
  const urlA = 'https://cdn.example.com/a.glb';
  const urlB = 'https://cdn.example.com/b.glb';
  const state = H.runScript({
    script: H.readScript('hooks.js'),
    bridge,
    network: {
      [urlA]: { bytes: first, type: 'model/gltf-binary' },
      [urlB]: { bytes: second, type: 'model/gltf-binary' }
    },
    domOptions: { title: 'Dedupe', readyState: 'complete' },
    filename: 'hooks.js'
  });

  await state.sandbox.fetch(urlA);
  await state.sandbox.fetch(urlB);
  await new Promise((resolve) => setImmediate(resolve));

  assert.strictEqual(
    calls.modelData.length,
    2,
    'unterschiedliche Bytes duerfen trotz gemeinsamem 24-Byte-Praefix nicht zusammenfallen'
  );
});
