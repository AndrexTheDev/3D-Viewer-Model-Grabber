/*
 * ThreeD — Tests der WebGL-Puffer-Rekonstruktion (Strategie E).
 *
 * Das ist der Pfad, der bei *fremden* Viewern greift: Seiten ohne Three.js
 * und ohne Babylon.js — also alles, was eine Firma selbst gebaut hat.
 * Wenn hier nur Positionen ankommen, ist das Ergebnis ein Modell ohne
 * Normalen (flach, falsch beleuchtet), ohne UVs (Textur nicht abbildbar)
 * und ohne Indizes (doppelte Vertices).
 *
 * Getestet wird gegen eine WebGL-Attrappe, die genau das tut, was eine
 * echte Engine tut: Puffer hochladen, binden, Attribute setzen, zeichnen.
 */
'use strict';

const test = require('node:test');
const assert = require('node:assert');
const H = require('./harness');

/** WebGL-Kontext-Attrappe, die die Aufrufe der Seite nachvollzieht. */
function createGl(options) {
  const opts = options || {};
  const buffers = [];

  function makeBuffer() {
    return { __type: 'buffer' };
  }

  const gl = {
    ARRAY_BUFFER: 34962,
    ELEMENT_ARRAY_BUFFER: 34963,
    STATIC_DRAW: 35044,
    FLOAT: 5126,
    UNSIGNED_SHORT: 5123,
    UNSIGNED_INT: 5125,

    createBuffer() {
      const b = makeBuffer();
      buffers.push(b);
      return b;
    },
    bindBuffer(target, buffer) {
      // Echte WebGL-Semantik: bindBuffer setzt die Bindung am Kontext.
      if (target === this.ARRAY_BUFFER) this.__boundArray = buffer;
      if (target === this.ELEMENT_ARRAY_BUFFER) this.__boundElement = buffer;
    },
    bufferData(target, data) {
      // `this` ist der Kontext — genau wie in WebGL.
      const buffer = target === this.ARRAY_BUFFER ? this.__boundArray : this.__boundElement;
      if (buffer && data && typeof data !== 'number') {
        buffer.__uploaded = data;
      }
    },
    bufferSubData() {},
    vertexAttribPointer(...args) {
      this.__lastAttrib = args;
    },
    drawElements() {
      this.__draws = (this.__draws || 0) + 1;
    },
    drawArrays() {
      this.__draws = (this.__draws || 0) + 1;
    }
  };

  if (opts.webgl2) {
    gl.vertexAttribIPointer = function () {};
  }

  return gl;
}

/**
 * Baut eine Seite, die einen interleaved Puffer benutzt:
 *   [ px py pz | nx ny nz | u v ]  (Float32, 8 Werte = 32 Byte je Vertex)
 */
function interleavedPage(vertexCount) {
  const stride = 8 * 4;
  const data = new Float32Array(vertexCount * 8);
  for (let i = 0; i < vertexCount; i++) {
    const o = i * 8;
    data[o + 0] = i;
    data[o + 1] = i * 2;
    data[o + 2] = 0;
    // Normale: alle zeigen nach oben
    data[o + 3] = 0;
    data[o + 4] = 0;
    data[o + 5] = 1;
    // UV
    data[o + 6] = i / vertexCount;
    data[o + 7] = 1;
  }
  return { data, stride };
}

/** Startet hooks.js und liefert Kontext + Aufzeichnung. */
function startRecorder(options) {
  const opts = options || {};
  const gl = opts.gl || createGl(opts);
  const canvas = {
    getContext: (type) => (type === 'webgl' || type === 'webgl2' ? gl : null),
    style: {}
  };
  const { bridge, calls } = H.createBridge();
  const domOptions = {
    title: opts.title || 'Fremder Viewer',
    canvases: [canvas],
    readyState: 'complete'
  };
  const state = H.runScript({
    script: H.readScript('hooks.js'),
    bridge,
    domOptions,
    filename: 'hooks.js',
    installFetch: false
  });
  return { gl, state, bridge, calls, canvas };
}

/** Schickt einen Puffer hoch, wie es eine Engine tut. */
function upload(gl, target, data) {
  const buffer = gl.createBuffer();
  gl.bindBuffer(target, buffer);
  gl.bufferData(target, data);
  return buffer;
}

test('Rekonstruktion: interleaved Position, Normale und UV', () => {
  const { gl, state, bridge, calls } = startRecorder({ webgl2: true });
  const { data, stride } = interleavedPage(4);

  const vbo = upload(gl, 34962, data);
  // Layout wie in einer echten Engine: 0 = Position, 1 = Normale, 2 = UV
  gl.vertexAttribPointer(0, 3, 5126, false, stride, 0);
  gl.vertexAttribPointer(1, 3, 5126, false, stride, 12);
  gl.vertexAttribPointer(2, 2, 5126, false, stride, 24);

  // Indizes: zwei Dreiecke
  upload(gl, 34963, new Uint16Array([0, 1, 2, 1, 3, 2]));
  gl.drawElements(4, 6, 5123, 0);

  const status = state.sandbox.__THREED_exportWebGLBuffers();
  assert.strictEqual(status, 'payload-sent');
  assert.strictEqual(calls.geometry.length, 1, 'genau ein Payload');

  const payload = JSON.parse(calls.geometry[0]);
  assert.strictEqual(payload.positions.length, 12, '4 Vertices × 3');
  assert.deepStrictEqual(
    payload.positions.slice(0, 3),
    [0, 0, 0],
    'erster Vertex beginnt am Pufferanfang'
  );

  // Der Kern des Befunds: Normalen und UVs kamen vorher gar nicht an.
  assert.ok(payload.normals, 'Normalen müssen im Payload stehen');
  assert.strictEqual(payload.normals.length, 12);
  assert.deepStrictEqual(payload.normals.slice(0, 3), [0, 0, 1], 'Normale nach oben');

  assert.ok(payload.uvs, 'UVs müssen im Payload stehen');
  assert.strictEqual(payload.uvs.length, 8, '4 Vertices × 2');
  assert.deepStrictEqual(payload.uvs.slice(0, 2), [0, 1]);

  assert.ok(Array.isArray(payload.indices));
  assert.deepStrictEqual(payload.indices, [0, 1, 2, 1, 3, 2]);
});

test('Rekonstruktion: getrennte Puffer ohne Layout (Rückfallebene)', () => {
  // Manche Seiten setzen kein Attribut-Layout, sondern nutzen VAOs oder
  // zeichnen direkt. Dann bleibt die alte Heuristik: der längste durch 12
  // teilbare Puffer ist die Position.
  const { gl, state, calls } = startRecorder();
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  upload(gl, 34963, new Uint16Array([0, 1, 2]));

  const status = state.sandbox.__THREED_exportWebGLBuffers();
  assert.strictEqual(status, 'payload-sent');
  const payload = JSON.parse(calls.geometry[0]);
  assert.strictEqual(payload.positions.length, 9);
  assert.deepStrictEqual(payload.indices, [0, 1, 2]);
});

test('Rekonstruktion: falsch lange Attribute werden verworfen', () => {
  // Ein Puffer mit anderer Vertexzahl gehört zu einem anderen Mesh. Würde
  // er zugeordnet, wären Normalen und Positionen gegeneinander verschoben —
  // das Modell sähe kaputt aus, ohne dass ein Fehler gemeldet würde.
  const { gl, state, calls } = startRecorder();
  const { data, stride } = interleavedPage(4);
  upload(gl, 34962, data);
  gl.vertexAttribPointer(0, 3, 5126, false, stride, 0);
  gl.vertexAttribPointer(1, 3, 5126, false, stride, 12);

  // Zusätzlicher, kürzerer Puffer an einem freien Index
  upload(gl, 34962, new Float32Array([1, 2, 3]));
  gl.vertexAttribPointer(5, 3, 5126, false, 12, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const payload = JSON.parse(calls.geometry[0]);
  assert.strictEqual(payload.positions.length, 12);
  if (payload.normals) {
    assert.strictEqual(
      payload.normals.length,
      payload.positions.length,
      'Normale muss zur Vertexzahl passen, sonst gar nicht'
    );
  }
});

test('Rekonstruktion: bufferSubData ergänzt statt zu ersetzen', () => {
  const { gl, state, calls } = startRecorder();
  const positions = new Float32Array([9, 9, 9, 0, 1, 0, 1, 1, 0]);
  const buffer = gl.createBuffer();
  gl.bindBuffer(34962, buffer);
  gl.bufferData(34962, positions);
  // Erste drei Werte überschreiben, wie es eine Engine nach einem Update tut
  gl.bufferSubData(34962, 0, new Float32Array([0, 0, 0]));

  state.sandbox.__THREED_exportWebGLBuffers();
  const payload = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(
    payload.positions.slice(0, 3),
    [0, 0, 0],
    'bufferSubData muss den Anfang überschrieben haben'
  );
  assert.deepStrictEqual(payload.positions.slice(3, 6), [0, 1, 0], 'Rest bleibt');
});

test('Rekonstruktion: WebGL2-Patch greift ohne globale Konstruktoren', () => {
  // Der Befund: Der getContext-Patch hing an window.WebGLRenderingContext.
  // Fehlte der Name, zeichnete die Seite an der Aufzeichnung vorbei.
  const gl = createGl({ webgl2: true });
  const { bridge, calls } = H.createBridge();
  const state = H.runScript({
    script: H.readScript('hooks.js'),
    bridge,
    canvasContext: gl,
    domOptions: { canvases: [], readyState: 'complete' },
    filename: 'hooks.js',
    installFetch: false
  });
  // Erst JETZT einen Kontext erzeugen — wie eine Seite, die ihr Skript
  // nach der Injektion lädt.
  // Über den Prototyp des Sandbox — das ist der Weg, den der Patch
  // tatsächlich abdeckt (HTMLCanvasElement.prototype.getContext).
  const canvas = new state.sandbox.HTMLCanvasElement();
  const ctx = canvas.getContext('webgl2');
  assert.strictEqual(ctx, gl, 'Kontext kommt unverändert zurück');
  assert.ok(gl.__threedPatched, 'Kontext muss patched sein');
  assert.strictEqual(typeof state.sandbox.__THREED_exportWebGLBuffers, 'function');
  assert.ok(calls, 'Brücke vorhanden');
});

test('Rekonstruktion: kein Puffer ergibt no-buffers, kein Absturz', () => {
  const { state, calls } = startRecorder();
  assert.strictEqual(state.sandbox.__THREED_exportWebGLBuffers(), 'no-buffers');
  assert.strictEqual(calls.geometry.length, 0);
});

test('Rekonstruktion: nach dem Export ist die Aufzeichnung leer', () => {
  // Sonst liefert ein zweiter Export auf derselben Seite die alte
  // Geometrie — ein Modell, das nicht mehr auf dem Bildschirm steht.
  const { gl, state } = startRecorder();
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  assert.strictEqual(state.sandbox.__THREED_exportWebGLBuffers(), 'payload-sent');
  assert.strictEqual(state.sandbox.__THREED_exportWebGLBuffers(), 'no-buffers');
});

test('Rekonstruktion: zwei Meshes mit verschiedenen Puffern kommen beide an', () => {
  // Befund: buildPayload nahm genau EINEN Positionspuffer (den an
  // Attribut 0) und EINEN Indexpuffer (den laengsten). Bei einer Szene mit
  // zwei Meshes — jedes mit eigenem VBO und eigenem Indexpuffer, wie es
  // praktisch jede Engine macht — kam damit nur das **letzte** Mesh an:
  // der letzte Puffer an Attribut 0 ist der des zweiten Meshes, und der
  // laengste Indexpuffer passt nicht mehr zur Vertexzahl des ersten.
  // Ergebnis: ein Modell mit einem Drittel der Teile, ohne Fehlermeldung.
  const { gl, state, calls } = startRecorder({ webgl2: true });

  // Mesh A: 4 Vertices an x/y = 0..1
  const a = new Float32Array([0,0,0, 1,0,0, 1,1,0, 0,1,0]);
  upload(gl, 34962, a);
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint16Array([0,1,2, 0,2,3]));
  gl.drawElements(4, 6, 5123, 0);

  // Mesh B: 3 Vertices bei x/y = 10..11
  const b = new Float32Array([10,10,10, 11,10,10, 10,11,10]);
  upload(gl, 34962, b);
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint16Array([0,1,2]));
  gl.drawElements(3, 3, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.positions.length / 3, 7,
    'beide Meshes: 4 + 3 Vertices');
  assert.ok(p.positions.includes(10), 'Mesh B ist enthalten');
  assert.ok(p.positions.includes(1), 'Mesh A ist enthalten');
  // Die Indizes sind zwei getrennte Bereiche — Mesh B braucht einen Versatz.
  assert.strictEqual(p.indices.length, 9, 'zwei + ein Dreieck');
});

test('PROBE: zwei Draw-Calls mit verschiedenen Puffern', () => {
  const { gl, state, calls } = startRecorder({ webgl2: true });
  // Mesh A: 4 Vertices
  const a = new Float32Array([0,0,0, 1,0,0, 1,1,0, 0,1,0]);
  upload(gl, 34962, a);
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const ia = upload(gl, 34963, new Uint16Array([0,1,2, 0,2,3]));
  gl.drawElements(4, 6, 5123, 0);

  // Mesh B: 3 Vertices, anderer Puffer
  const b = new Float32Array([10,10,10, 11,10,10, 10,11,10]);
  upload(gl, 34962, b);
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const ib = upload(gl, 34963, new Uint16Array([0,1,2]));
  gl.drawElements(3, 3, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  console.log('   vertices im Payload:', p.positions.length / 3);
  console.log('   indices:', p.indices);
  console.log('   erster Vertex:', p.positions.slice(0,3), ' letzter:', p.positions.slice(-3));
});

test('Rekonstruktion: ein ungueltiges Index verschiebt nicht die anderen Dreiecke', () => {
  // Befund: indices.filter(v => v < vertexCount) entfernt ein einzelnes
  // Element und zieht alle folgenden nach vorn. Aus
  //   [0,1,2, 3,999,5, 6,7,8]
  // wurde [0,1,2, 3,5,6, 7,8,9] — die Dreiecke 2 und 3 zeigten danach auf
  // falsche Vertices. Ein Dreieck ist die Einheit: ganz oder gar nicht.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const data = new Float32Array(5 * 3);
  for (let i = 0; i < 5; i++) {
    data[i * 3] = i; data[i * 3 + 1] = i; data[i * 3 + 2] = 0;
  }
  upload(gl, 34962, data);
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 3, 99, 4]));
  gl.drawElements(5, 6, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  // Nur das erste Dreieck ist vollstaendig gueltig.
  assert.deepStrictEqual(p.indices, [0, 1, 2],
    'das gueltige Dreieck bleibt, das kaputte faellt ganz weg');
});

test('Rekonstruktion: ein kaputtes Dreieck am Ende verfaelscht die davor nicht', () => {
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const data = new Float32Array(5 * 3);
  upload(gl, 34962, data);
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 0, 2, 3, 1, 3, 77]));
  gl.drawElements(5, 9, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.indices, [0, 1, 2, 0, 2, 3],
    'die zwei gueltigen Dreiecke bleiben unveraendert');
});

test('Rekonstruktion: zwei UV-Ebenen werden beide gelesen', () => {
  // Der Befund: Die Attribut-Zuordnung nahm nur EIN VEC2 als UV. Modelle
  // mit Lightmap oder Detailtextur tragen zwei; die zweite wurde
  // stillschweigend verworfen, und die Lightmap landete auf Ebene 0 —
  // falsche Beleuchtung, ohne dass es jemand merkt.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const vertexCount = 4;
  // Layout: 0 = Position (3), 1 = Normale (3), 2 = UV0 (2), 3 = UV1 (2)
  const stride = 10 * 4;
  const data = new Float32Array(vertexCount * 10);
  for (let i = 0; i < vertexCount; i++) {
    const o = i * 10;
    data[o + 0] = i; data[o + 1] = i * 2; data[o + 2] = 0;
    data[o + 3] = 0; data[o + 4] = 0; data[o + 5] = 1;
    data[o + 6] = i / vertexCount; data[o + 7] = 1;      // UV0
    data[o + 8] = 0.5; data[o + 9] = 0.25;               // UV1 (Lightmap)
  }
  upload(gl, 34962, data);
  gl.vertexAttribPointer(0, 3, 5126, false, stride, 0);
  gl.vertexAttribPointer(1, 3, 5126, false, stride, 12);
  gl.vertexAttribPointer(2, 2, 5126, false, stride, 24);
  gl.vertexAttribPointer(3, 2, 5126, false, stride, 32);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 1, 3, 2]));
  gl.drawElements(4, 6, 5123, 0);

  assert.strictEqual(state.sandbox.__THREED_exportWebGLBuffers(), 'payload-sent');
  const payload = JSON.parse(calls.geometry[0]);

  assert.ok(payload.uvs, 'erste UV-Ebene');
  assert.strictEqual(payload.uvs.length, 8);
  assert.ok(payload.uvs2, 'zweite UV-Ebene muss im Payload stehen');
  assert.strictEqual(payload.uvs2.length, 8, '4 Vertices × 2');
  assert.strictEqual(payload.uvs2[0], 0.5, 'Lightmap-U');
  assert.strictEqual(payload.uvs2[1], 0.25, 'Lightmap-V');
});

test('Rekonstruktion: eine einzige UV-Ebene bleibt eine', () => {
  // Gegenprobe: uvs2 darf nicht entstehen, wenn es nur ein VEC2 gibt —
  // sonst bekaeme TEXCOORD_1 lauter Nullen.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const { data, stride } = interleavedPage(4);
  upload(gl, 34962, data);
  gl.vertexAttribPointer(0, 3, 5126, false, stride, 0);
  gl.vertexAttribPointer(1, 3, 5126, false, stride, 12);
  gl.vertexAttribPointer(2, 2, 5126, false, stride, 24);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 1, 3, 2]));
  gl.drawElements(4, 6, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const payload = JSON.parse(calls.geometry[0]);
  assert.strictEqual(payload.uvs2, undefined, 'ohne zweite Ebene kein uvs2');
});

test('Rekonstruktion: TANGENT wird nicht als Vertexfarbe gelesen', () => {
  // Der Befund: COLOR_0 (RGBA) und TANGENT (xyz + Vorzeichen) sind beide
  // VEC4. Die Zuordnung nahm das erste VEC4 als Farbe. War es eine
  // Tangente, wurde eine Richtung als Farbe geschrieben — das Modell wird
  // rosa (Tangenten liegen um 0.7/0/0.7) — und die Tangente fehlte.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const vertexCount = 4;
  // 12 Floats je Vertex: Position(3) + Normale(3) + UV0(2) + TANGENT(4).
  // (Mit 10 wäre der Puffer zu kurz — das VEC4 am Ende braucht 4 Floats.)
  const stride = 12 * 4;
  const data = new Float32Array(vertexCount * 12);
  for (let i = 0; i < vertexCount; i++) {
    const o = i * 12;
    data[o + 0] = i; data[o + 1] = i * 2; data[o + 2] = 0;
    // Normale: ein bisschen schräg, damit die Tangente nicht parallel ist
    data[o + 3] = 0.1; data[o + 4] = 0.2; data[o + 5] = 0.97;
    data[o + 6] = i / vertexCount; data[o + 7] = 1;      // UV0
    // Tangente: Richtung mit negativen Anteilen, w = ±1
    data[o + 8] = i % 2 === 0 ? 0.7071 : -0.7071;
    data[o + 9] = 0;
    data[o + 10] = 0.7071;
    data[o + 11] = i % 2 === 0 ? 1 : -1;
  }
  upload(gl, 34962, data);
  gl.vertexAttribPointer(0, 3, 5126, false, stride, 0);
  gl.vertexAttribPointer(1, 3, 5126, false, stride, 12);
  gl.vertexAttribPointer(2, 2, 5126, false, stride, 24);
  gl.vertexAttribPointer(3, 4, 5126, false, stride, 32);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 1, 3, 2]));
  gl.drawElements(4, 6, 5123, 0);

  assert.strictEqual(state.sandbox.__THREED_exportWebGLBuffers(), 'payload-sent');
  const payload = JSON.parse(calls.geometry[0]);

  assert.strictEqual(payload.colors, undefined,
    'eine Tangente darf NICHT als Vertexfarbe erscheinen');
  assert.ok(payload.tangents, 'die Tangente muss als Tangente ankommen');
  assert.strictEqual(payload.tangents.length, 16, '4 Vertices × 4');
  assert.strictEqual(payload.tangents[3], 1, 'w = Handedness');
});

test('Rekonstruktion: echte Vertexfarben bleiben Farben', () => {
  // Gegenprobe: Eine RGBA-Farbe (Werte in [0,1], kein w von ±1) darf nicht
  // als Tangente durchgehen — sonst ginge die Farbe verloren.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const vertexCount = 4;
  const stride = 12 * 4;
  const data = new Float32Array(vertexCount * 12);
  for (let i = 0; i < vertexCount; i++) {
    const o = i * 12;
    data[o + 0] = i; data[o + 1] = i * 2; data[o + 2] = 0;
    data[o + 3] = 0; data[o + 4] = 0; data[o + 5] = 1;
    data[o + 6] = i / vertexCount; data[o + 7] = 1;
    // Farbe: rot/grün wechselnd, Alpha 0.5 — kein ±1, keine negativen Kanäle
    data[o + 8] = i % 2; data[o + 9] = 1 - (i % 2);
    data[o + 10] = 0.25; data[o + 11] = 0.5;
  }
  upload(gl, 34962, data);
  gl.vertexAttribPointer(0, 3, 5126, false, stride, 0);
  gl.vertexAttribPointer(1, 3, 5126, false, stride, 12);
  gl.vertexAttribPointer(2, 2, 5126, false, stride, 24);
  gl.vertexAttribPointer(3, 4, 5126, false, stride, 32);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 1, 3, 2]));
  gl.drawElements(4, 6, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const payload = JSON.parse(calls.geometry[0]);
  assert.ok(payload.colors, 'Vertexfarben müssen erhalten bleiben');
  assert.strictEqual(payload.colors[3], 0.5, 'Alpha der Farbe');
  assert.strictEqual(payload.tangents, undefined, 'keine erfundene Tangente');
});

test('Rekonstruktion: eine RGB-Farbe (VEC3) wird nicht zur Normale', () => {
  // Der Befund: Ein VEC3 galt immer als Normale. glTF erlaubt COLOR_0 aber
  // auch als VEC3. Ein unbeleuchtetes Modell mit Vertexfarben und ohne
  // Normalen bekam seine Farben als Normalen — die Beleuchtung rechnete mit
  // Rot/Grün/Blau als Richtung, und die Farben fehlten.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const vertexCount = 4;
  // Layout: 0 = Position (3), 1 = RGB-Farbe (3), 2 = UV (2)
  const stride = 8 * 4;
  const data = new Float32Array(vertexCount * 8);
  for (let i = 0; i < vertexCount; i++) {
    const o = i * 8;
    data[o + 0] = i; data[o + 1] = i * 2; data[o + 2] = 0;
    // Farben in [0,1], nicht normiert, keine negativen Anteile
    data[o + 3] = i % 2 === 0 ? 1 : 0;
    data[o + 4] = 0.25;
    data[o + 5] = 0.5;
    data[o + 6] = i / vertexCount; data[o + 7] = 1;
  }
  upload(gl, 34962, data);
  gl.vertexAttribPointer(0, 3, 5126, false, stride, 0);
  gl.vertexAttribPointer(1, 3, 5126, false, stride, 12);
  gl.vertexAttribPointer(2, 2, 5126, false, stride, 24);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 1, 3, 2]));
  gl.drawElements(4, 6, 5123, 0);

  assert.strictEqual(state.sandbox.__THREED_exportWebGLBuffers(), 'payload-sent');
  const payload = JSON.parse(calls.geometry[0]);

  assert.strictEqual(payload.normals, undefined,
    'eine Farbe darf nicht als Normale erscheinen');
  assert.ok(payload.colors, 'die Farbe muss als Farbe ankommen');
  assert.strictEqual(payload.colors.length, 16, 'auf RGBA erweitert: 4 × 4');
  assert.strictEqual(payload.colors[0], 1, 'Rot des ersten Vertex');
  assert.strictEqual(payload.colors[3], 1, 'Alpha ergänzt als 1');
});

test('Rekonstruktion: echte Normalen bleiben Normalen', () => {
  // Gegenprobe: Ein Einheitsvektor darf nicht als Farbe durchgehen — sonst
  // fehlten die Normalen und die Beleuchtung wäre flach.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const { data, stride } = interleavedPage(4);   // Normale (0,0,1) je Vertex
  upload(gl, 34962, data);
  gl.vertexAttribPointer(0, 3, 5126, false, stride, 0);
  gl.vertexAttribPointer(1, 3, 5126, false, stride, 12);
  gl.vertexAttribPointer(2, 2, 5126, false, stride, 24);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 1, 3, 2]));
  gl.drawElements(4, 6, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const payload = JSON.parse(calls.geometry[0]);
  assert.ok(payload.normals, 'Normalen müssen erhalten bleiben');
  assert.strictEqual(payload.normals[2], 1, 'z-Anteil der Normale');
  assert.strictEqual(payload.colors, undefined, 'keine erfundene Farbe');
});
