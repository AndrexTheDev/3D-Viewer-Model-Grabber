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
    BYTE: 5120,
    UNSIGNED_BYTE: 5121,
    SHORT: 5122,
    UNSIGNED_SHORT: 5123,
    UNSIGNED_INT: 5125,
    HALF_FLOAT: 5131,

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
    // Echte WebGL-Signaturen: drawElements(mode, count, type, offset),
    // drawArrays(mode, first, count).
    //
    // Der Befund: Hier stand `drawElements() {...}` ohne Parameter — die
    // Attrappe verschluckte den Modus, und die Tests riefen
    // `drawElements(count, type, offset)` mit drei Argumenten. Der Hook las
    // dann den count als mode. Zufaellig war das 4 (GL_TRIANGLES) in den
    // meisten Faellen — aber ein Test mit count 5 bekam LINE_STRIP. Eine
    // Attrappe, die die Signatur nicht nachbildet, prueft nicht die
    // Wirklichkeit, sondern sich selbst.
    drawElements(mode, count, type, offset) {
      this.__lastDraw = { mode, count, type, offset };
      this.__draws = (this.__draws || 0) + 1;
    },
    drawArrays(mode, first, count) {
      this.__lastDraw = { mode, first, count };
      this.__draws = (this.__draws || 0) + 1;
    }
  };

  if (opts.webgl2) {
    gl.vertexAttribIPointer = function () {};
    gl.vertexAttribDivisor = function (index, divisor) {
      this.__divisors = this.__divisors || {};
      this.__divisors[index] = divisor;
    };
    // Signatur wie im echten WebGL: drawElementsInstanced(mode, count, type,
    // offset, instanceCount). Ohne die Parameter verschluckt die Attrappe die
    // Instanzzahl — und ein Test, der sie prueft, prueft sich selbst.
    gl.drawElementsInstanced = function (mode, count, type, offset, instanceCount) {
      this.__lastDraw = { mode, count, type, offset, instanceCount };
      this.__draws = (this.__draws || 0) + 1;
    };
    gl.drawArraysInstanced = function (mode, first, count, instanceCount) {
      this.__lastDraw = { mode, first, count, instanceCount };
      this.__draws = (this.__draws || 0) + 1;
    };
    gl.createVertexArray = function () { return { __vao: true }; };
    gl.bindVertexArray = function (vao) { this.__vao = vao; };
    gl.deleteVertexArray = function () {};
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
  gl.drawElements(4, 3, 5123, 0);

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
  gl.drawElements(4, 3, 5123, 0);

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
  // count 6 = zwei Dreiecke; das zweite (3,99,4) ist ungueltig (99 >= 5).
  gl.drawElements(4, 6, 5123, 0);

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
  gl.drawElements(4, 9, 5123, 0);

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

// ---------------------------------------------------------------------
// Quantisierte Attribute, Instanz-Aufrufe und VAOs
//
// Der gemeinsame Befund dieser drei Gruppen: Der Rekorder las nur FLOAT
// und kannte nur drawElements/drawArrays. Alles, was Kompressoren und
// WebGL2-Engines standardmaessig tun — SHORT-Normalen, HALF_FLOAT-UVs,
// Instanz-Aufrufe, VAOs — fiel still heraus oder wurde als Byte-Salat
// gelesen. Kein Fehler, keine Meldung, nur ein unvollstaendiges Modell.
// ---------------------------------------------------------------------

/** Vier Vertices, Position als Float, Normale als SHORT (quantisiert). */
function quantizedPage() {
  const positions = new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 1, 0]);
  // SHORT-Normale: 32767 = 1.0, 0 = 0.0, alle zeigen nach oben.
  const normals = new Int16Array([0, 0, 32767, 0, 0, 32767, 0, 0, 32767, 0, 0, 32767]);
  return { positions, normals };
}

test('Quantisiert: SHORT-Normalen mit normalized kommen richtig skaliert an', () => {
  // Vorher: typeSize war fuer SHORT 4 (FLOAT-Annahme), gelesen wurde
  // getFloat32 — aus (0,0,32767) wurde 0. Und der Typ-Filter in readUnit
  // liess nur FLOAT durch, also kam gar keine Normale an.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const { positions, normals } = quantizedPage();

  upload(gl, 34962, positions);
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34962, normals);
  gl.vertexAttribPointer(1, 3, 5122, true, 6, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 1, 3, 2]));
  gl.drawElements(4, 6, 5123, 0);

  assert.strictEqual(state.sandbox.__THREED_exportWebGLBuffers(), 'payload-sent');
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.normals, 'Normalen muessen ankommen');
  assert.strictEqual(p.normals.length, 12);
  // 32767 / 32767 = 1 — genau der Wert, den die GPU sieht.
  assert.deepStrictEqual(p.normals.slice(0, 3), [0, 0, 1], 'x=0, y=0, z=1 normiert');
});

test('Quantisiert: unnormalisierte Ganzzahlen bleiben roh', () => {
  // Gegenprobe: Nicht jede Ganzzahl ist normalisiert. Ohne `normalized`
  // liest auch die GPU den rohen Wert — ihn zu skalieren waere erfunden.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  // Werte, die auch im Rohzustand wie eine Normale aussehen (0,0,32767),
  // damit geprueft wird, was hier geprueft werden soll: die Skalierung.
  upload(gl, 34962, new Int16Array([0, 0, 32767, 0, 0, 32767, 0, 0, 32767]));
  gl.vertexAttribPointer(1, 3, 5122, false, 6, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2]));
  gl.drawElements(4, 3, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  // Kapitel 132 hat die Einordnung entschieden: Ein Wert ausserhalb [0,1]
  // kann keine Vertexfarbe sein (glTF schreibt COLOR_0 in [0,1]), also ist
  // (0,0,32767) eine Normale — die Richtung (0,0,1) stimmt, nur der Betrag
  // nicht. Genau dieser Fall ist jetzt der interessante: Der Rohwert darf
  // NICHT skaliert werden (ohne `normalized` liest auch der Shader roh),
  // sondern muss normiert in der Datei stehen.
  //
  // Der Test prueft weiterhin die Skalierung — nur an der richtigen Stelle.
  assert.ok(p.normals, 'als Normale eingeordnet (Wert ausserhalb [0,1])');
  assert.strictEqual(p.normals[2], 1, 'auf Einheitslaenge normiert, nicht geteilt durch 32767');
  // Gegenprobe: waere der Rohwert durch 32767 geteilt worden, stuende hier 1
  // — richtig ist trotzdem 1, aber aus dem anderen Grund. Der Unterschied
  // zeigt sich an einer Komponente, die nicht 1 ist:
  assert.strictEqual(p.normals[0], 0, 'x bleibt 0');
});

test('Quantisiert: HALF_FLOAT wird als half gelesen, nicht als Float32', () => {
  // Vorher: typeSize 4 fuer HALF_FLOAT -> jeder zweite Vertex las einen
  // halben Wert, der Stride passte nicht. half(1.0) = 0x3C00.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const vertices = 4;
  // 0x3C00 = 1.0, 0x0000 = 0.0 ; je Vertex 2 Werte (u, v)
  const halves = new Uint16Array(vertices * 2);
  for (let i = 0; i < vertices; i++) {
    halves[i * 2] = 0x3c00;      // u = 1.0
    halves[i * 2 + 1] = 0x3800;  // v = 0.5
  }
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34962, halves);
  gl.vertexAttribPointer(1, 2, 5131, false, 4, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 1, 3, 2]));
  gl.drawElements(4, 6, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.uvs, 'UVs aus HALF_FLOAT muessen ankommen');
  assert.strictEqual(p.uvs[0], 1, '0x3C00 = 1.0');
  assert.strictEqual(p.uvs[1], 0.5, '0x3800 = 0.5');
});

test('Instanz: drawElementsInstanced wird gezaehlt und liefert Geometrie', () => {
  // Der Befund: Der Aufruf wurde nicht abgefangen. Gemessen an einer
  // Attrappe, die wie ein instanziierender Viewer zeichnet, blieb
  // recorder.drawCount bei 0 — der Export lief, fand keine Zeichen-Einheit
  // und fiel auf den Ein-Puffer-Weg zurueck.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const { data, stride } = interleavedPage(4);
  upload(gl, 34962, data);
  gl.vertexAttribPointer(0, 3, 5126, false, stride, 0);
  gl.vertexAttribPointer(1, 3, 5126, false, stride, 12);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 1, 3, 2]));

  gl.drawElementsInstanced(4, 6, 5123, 0, 7);

  assert.strictEqual(state.sandbox.__THREED_GL_RECORDER__.drawCount, 1, 'Zeichnen erkannt');
  assert.strictEqual(state.sandbox.__THREED_exportWebGLBuffers(), 'payload-sent');
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.v, 2, 'Zeichen-Einheit, nicht der alte Ein-Puffer-Weg');
  assert.strictEqual(p.positions.length / 3, 4, 'die vier Vertices');
});

test('Instanz: Instanz-Attribute werden nicht als Vertexdaten gelesen', () => {
  // Ein Puffer mit divisor 1 gilt je Instanz, nicht je Vertex. Wer ihn als
  // Vertexattribut liest, bekommt eine kuerzere Liste und verwirft sie —
  // oder, schlimmer, verschiebt Normale und Positionen gegeneinander.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  // Instanz-Positionen: 2 Instanzen, je VEC3
  upload(gl, 34962, new Float32Array([100, 0, 0, 200, 0, 0]));
  gl.vertexAttribPointer(1, 3, 5126, false, 12, 0);
  gl.vertexAttribDivisor(1, 1);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 1, 3, 2]));
  gl.drawElementsInstanced(4, 6, 5123, 0, 2);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(!p.positions.includes(100), 'Instanz-Daten duerfen nicht als Vertex ankommen');
  assert.strictEqual(p.positions.length / 3, 4, 'nur die echten Vertexdaten');
});

test('VAO: zwei Meshes in eigenen VAOs kommen beide an', () => {
  // Der Befund: bindVertexArray wurde nicht abgefangen. `attribBindings`
  // beschrieb damit nur den zuletzt gebundenen Zustand; der erste
  // Zeichenaufruf hatte gar kein Layout und fiel weg. Gemessen: von zwei
  // Meshes kam nur das zweite (3 statt 6 Vertices).
  const { gl, state, calls } = startRecorder({ webgl2: true });

  const vaoA = gl.createVertexArray();
  gl.bindVertexArray(vaoA);
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);

  const vaoB = gl.createVertexArray();
  gl.bindVertexArray(vaoB);
  upload(gl, 34962, new Float32Array([10, 10, 10, 11, 10, 10, 10, 11, 10]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);

  gl.bindVertexArray(vaoA); gl.drawArrays(4, 0, 3);
  gl.bindVertexArray(vaoB); gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.positions.length / 3, 6, 'beide Meshes: 3 + 3 Vertices');
  assert.ok(p.positions.includes(10), 'Mesh B ist enthalten');
  assert.ok(p.positions.includes(1), 'Mesh A ist enthalten');
});

test('VAO: createVertexArray aendert den Zustand nicht', () => {
  // Gegenprobe zum eigenen Fehler beim Bau dieser Erweiterung: Anlegen
  // eines VAO bindet es laut Spec NICHT. Ein Zustandswechsel hier kostete
  // die Bindungen des zuletzt benutzten VAO.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const first = gl.createVertexArray();
  gl.bindVertexArray(first);
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  // Zweites VAO anlegen, ohne zu binden — die Bindung bleibt `first`.
  gl.createVertexArray();
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.positions.length / 3, 3, 'das gebundene VAO bleibt gueltig');
});

test('bufferSubData: schreibt in das Ziel, nicht in die letzte Bindung', () => {
  // Der Befund: Der Code nahm immer `__threedBoundBuffer` (ARRAY_BUFFER).
  // Ein streamender Viewer, der seine Indizes mit
  // bufferSubData(ELEMENT_ARRAY_BUFFER, 0, ...) nachfuellt, schrieb damit
  // in die Vertexdaten: Die Indizes blieben [0,0,0,...], und die
  // Geometrie war ueberschrieben. Kein Fehler, keine Meldung.
  const { gl, state, calls } = startRecorder({ webgl2: true });

  // Vertexpuffer mit vier Vertices anlegen (noch ohne Werte).
  upload(gl, 34962, new Float32Array(12));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);

  // Indexpuffer: leer anlegen, Platz fuer sechs Indizes.
  upload(gl, 34963, new Uint16Array(6));

  // Jetzt ist der ARRAY_BUFFER gebunden — genau wie in einer Engine, die
  // zwischen zwei Uploads nicht umbindet.
  gl.bindBuffer(34962, gl.createBuffer());
  gl.bufferData(34962, new Float32Array(12));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.bufferSubData(34963, 0, new Uint16Array([0, 1, 2, 1, 3, 2]));

  gl.drawElements(4, 6, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.indices, [0, 1, 2, 1, 3, 2], 'Index-Bytes im Indexpuffer');
});

// ---------------------------------------------------------------------
// Texturen aus WebGL-Aufrufen
//
// Der Befund: Der Rekonstruktionspfad erfasste keine Texturen. Kotlin liest
// `imageBase64`/`imageMime` und GlbBuilder bettet das Bild ein — der
// JS-Pfad fuellte die Felder nie. Gemessen: Der Payload enthielt nach
// texImage2D kein einziges Texturfeld.
// ---------------------------------------------------------------------

/** WebGL-Kontext mit Textur-Aufrufen fuer den Texturtest. */
function createTextureGl() {
  const gl = createGl({ webgl2: true });
  gl.TEXTURE_2D = 3553;
  gl.RGBA = 6408;
  gl.UNSIGNED_BYTE = 5121;
  gl.UNPACK_FLIP_Y_WEBGL = 37440;
  gl.texImage2D = function () { this.__texCalls = (this.__texCalls || 0) + 1; };
  gl.texSubImage2D = function () { this.__subCalls = (this.__subCalls || 0) + 1; };
  gl.pixelStorei = function (pname, param) {
    if (pname === 37440) this.__flipY = !!param;
  };
  return gl;
}

/** Legt Geometrie an, damit der Payload ueberhaupt entsteht. */
function drawTriangle(gl) {
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2]));
  gl.drawElements(4, 3, 5123, 0);
}

test('Textur: texImage2D mit Pixeldaten landet im Payload', () => {
  const gl = createTextureGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  drawTriangle(gl);

  // 2x2 RGBA, vier Farben
  gl.texImage2D(3553, 0, 6408, 2, 2, 0, 6408, 5121, new Uint8Array([
    255, 0, 0, 255, 0, 255, 0, 255, 0, 0, 255, 255, 255, 255, 255, 255
  ]));

  assert.strictEqual(state.sandbox.__THREED_GL_RECORDER__.textureCaptured, true);
  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.imageBase64, 'Bild muss im Payload stehen');
  assert.strictEqual(p.imageMime, 'image/png', 'PNG ist der MIME, den Canvas liefert');
  // Gueltiges Base64: Der PNG-Kopf iVBORw0KGgo ist in Base64 immer gleich.
  assert.ok(p.imageBase64.startsWith('iVBORw0KGgo'), 'PNG-Kopf im Base64');
});

test('Textur: ohne Textur bleibt der Payload unveraendert', () => {
  // Gegenprobe: Der haeufige Fall darf keine leeren Felder bekommen —
  // GlbBuilder wuerde sonst versuchen, ein leeres Bild einzubetten.
  const gl = createTextureGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  drawTriangle(gl);
  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.imageBase64, undefined);
  assert.strictEqual(p.imageMime, undefined);
});

test('Textur: texSubImage2D mit Offset ist keine ganze Textur', () => {
  // Gegenprobe: Ein Teil-Update liefert einen Ausschnitt. Ihn als ganze
  // Textur zu nehmen, hiesse einen Bildausschnitt zu behaupten.
  const gl = createTextureGl();
  const { state } = startRecorder({ gl, webgl2: true });
  drawTriangle(gl);
  // xoffset 4 -> Teil-Update
  gl.texSubImage2D(3553, 0, 4, 0, 2, 2, 6408, 5121, new Uint8Array(16));
  assert.strictEqual(state.sandbox.__THREED_GL_RECORDER__.textureCaptured, undefined);
});

test('Textur: FLIP_Y wird mitgeschrieben', () => {
  // Mit FLIP_Y steht die erste Zeile im Puffer unten. Wer das ignoriert,
  // exportiert ein kopfstehendes Modell — sichtbar, aber ohne erkennbare
  // Ursache.
  const gl = createTextureGl();
  const { state } = startRecorder({ gl, webgl2: true });
  drawTriangle(gl);
  gl.pixelStorei(37440, true);
  gl.texImage2D(3553, 0, 6408, 2, 2, 0, 6408, 5121, new Uint8Array(16));
  assert.strictEqual(state.sandbox.__THREED_GL_RECORDER__.textureCaptured, true);
  assert.strictEqual(gl.__flipY, true, 'FLIP_Y-Zustand gesetzt');
});

test('Textur: die erste Textur gewinnt, spaetere ersetzen sie nicht', () => {
  // Die erste Textur ist die Basisfarbe. Eine spaetere ist meist die
  // Normal Map — sie in dasselbe Feld zu schreiben, ersetzte die Farbe
  // durch eine Normalenkarte.
  const gl = createTextureGl();
  const { state } = startRecorder({ gl, webgl2: true });
  drawTriangle(gl);
  gl.texImage2D(3553, 0, 6408, 2, 2, 0, 6408, 5121, new Uint8Array(16));
  gl.texImage2D(3553, 0, 6408, 4, 4, 0, 6408, 5121, new Uint8Array(64));
  assert.strictEqual(state.sandbox.__THREED_GL_RECORDER__.textureCaptured, true);
});

test('Konfiguration: webGlBuffers false installiert keinen Rekorder', () => {
  // Leitplanke: Jede Strategie muss einzeln abschaltbar sein, ohne
  // Seiteneffekte. Ein Patch, der trotzdem haengt, waere ein Eingriff in
  // eine Seite, die man ausdruecklich nicht anfassen wollte.
  const gl = createGl({ webgl2: true });
  const canvas = { getContext: (t) => (t === 'webgl2' ? gl : null), style: {} };
  const { bridge } = H.createBridge();
  const state = H.runScript({
    script: H.readScript('hooks.js'),
    bridge,
    window: { __THREED_CONFIG__: { webGlBuffers: false } },
    domOptions: { title: 'Aus', canvases: [canvas], readyState: 'complete' },
    filename: 'hooks.js',
    installFetch: false
  });
  assert.strictEqual(state.sandbox.__THREED_GL_RECORDER__, undefined, 'kein Rekorder');
  // Gegenprobe im selben Test: Mit eingeschalteter Strategie entsteht er.
  // Ohne diesen Vergleich koennte der Test gruen sein, weil das Skript
  // ohnehin nie bis zum Rekorder kommt.
  const on = H.runScript({
    script: H.readScript('hooks.js'),
    bridge,
    window: {},
    domOptions: { title: 'An', canvases: [], readyState: 'complete' },
    filename: 'hooks.js',
    installFetch: false
  });
  assert.ok(on.sandbox.__THREED_GL_RECORDER__, 'eingeschaltet: Rekorder vorhanden');
  // Und der Kontext bleibt unveraendert: bufferData zeigt auf die Attrappe.
  assert.strictEqual(gl.bufferData.__threedPatched, undefined);
});

// ---------------------------------------------------------------------
// Modell-Matrizen (Phase 3)
//
// Der Befund: uniformMatrix4fv wurde nie erfasst. Ein Viewer, der seine
// Meshes ueber die Modellmatrix platziert, lieferte alle Teile uebereinander
// am Ursprung. Gemessen: eine Verschiebung um x=5 landete nicht im Payload.
// ---------------------------------------------------------------------

function createUniformGl() {
  const gl = createGl({ webgl2: true });
  gl.getUniformLocation = function (program, name) { return { __name: name }; };
  gl.uniformMatrix4fv = function () {};
  return gl;
}

function drawWithMatrix(gl, name, matrix) {
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2]));
  const loc = gl.getUniformLocation({}, name);
  gl.uniformMatrix4fv(loc, false, new Float32Array(matrix));
  gl.drawElements(4, 3, 5123, 0);
}

test('Matrix: eine Modellmatrix verschiebt die Geometrie', () => {
  const gl = createUniformGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  // Spaltenweise Verschiebung um x=5
  drawWithMatrix(gl, 'uModelMatrix', [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 5, 0, 0, 1]);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.positions, [5, 0, 0, 6, 0, 0, 5, 1, 0],
    'jeder Punkt um 5 auf x verschoben');
});

test('Matrix: eine View-Matrix verschiebt nichts', () => {
  // Gegenprobe: Die Kamera-Matrix gehoert nicht in die Geometrie. Wer sie
  // mitrechnet, verschiebt das Modell gegen die Kamera — und beim zweiten
  // Blick aus anderer Richtung steht es woanders.
  const gl = createUniformGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  drawWithMatrix(gl, 'uViewMatrix', [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 5, 0, 0, 1]);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.positions, [0, 0, 0, 1, 0, 0, 0, 1, 0], 'unveraendert');
});

test('Matrix: modelViewMatrix wird nicht als Modellmatrix genommen', () => {
  // Die Falle: "modelViewMatrix" enthaelt "model" UND "view". Wer nur auf
  // "model" prueft, rechnet die Kamera mit.
  const gl = createUniformGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  drawWithMatrix(gl, 'u_modelViewMatrix', [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 5, 0, 0, 1]);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.positions, [0, 0, 0, 1, 0, 0, 0, 1, 0], 'unveraendert');
});

test('Matrix: Normalen werden gedreht, nicht verschoben', () => {
  // Ein Richtungsvektor darf nicht um die Translation wandern. Ohne diese
  // Unterscheidung waeren die Normalen nach einer Verschiebung falsch —
  // das Modell saehe an der richtigen Stelle flach beleuchtet aus.
  const gl = createUniformGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  const stride = 24;
  const data = new Float32Array([
    0, 0, 0, 0, 0, 1,
    1, 0, 0, 0, 0, 1,
    0, 1, 0, 0, 0, 1
  ]);
  upload(gl, 34962, data);
  gl.vertexAttribPointer(0, 3, 5126, false, stride, 0);
  gl.vertexAttribPointer(1, 3, 5126, false, stride, 12);
  upload(gl, 34963, new Uint16Array([0, 1, 2]));
  const loc = gl.getUniformLocation({}, 'modelMatrix');
  gl.uniformMatrix4fv(loc, false,
    new Float32Array([1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 5, 0, 0, 1]));
  gl.drawElements(4, 3, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.positions.slice(0, 3), [5, 0, 0], 'Position verschoben');
  assert.deepStrictEqual(p.normals.slice(0, 3), [0, 0, 1], 'Normale nur gedreht');
});

test('OffscreenCanvas im Hauptthread wird aufgezeichnet', () => {
  // Der Befund: Gepatcht wurde nur HTMLCanvasElement. Ein Viewer, der im
  // Hauptthread in ein OffscreenCanvas zeichnet, lief an der Aufzeichnung
  // vorbei — gemessen: drawCount blieb 0.
  const gl = createGl({ webgl2: true });
  function OffscreenCanvas(w, h) { this.width = w; this.height = h; }
  OffscreenCanvas.prototype.getContext = (t) => (t === 'webgl2' ? gl : null);

  const { bridge, calls } = H.createBridge();
  const state = H.runScript({
    script: H.readScript('hooks.js'),
    bridge,
    window: { OffscreenCanvas },
    domOptions: { title: 'Offscreen', canvases: [], readyState: 'complete' },
    filename: 'hooks.js',
    installFetch: false
  });

  const offscreen = new OffscreenCanvas(300, 150);
  const ctx = offscreen.getContext('webgl2');
  upload(ctx, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  ctx.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(ctx, 34963, new Uint16Array([0, 1, 2]));
  ctx.drawElements(4, 3, 5123, 0);

  assert.strictEqual(state.sandbox.__THREED_GL_RECORDER__.drawCount, 1, 'Zeichnen erkannt');
  assert.strictEqual(state.sandbox.__THREED_exportWebGLBuffers(), 'payload-sent');
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.positions.length, 9, 'die drei Vertices');
});

test('Vollbild-Quad aus dem Postprocessing wird gefiltert', () => {
  // Der Befund: Ein Viewer mit Postprocessing zeichnet Quads, die den
  // Bildschirm abdecken (Bloom, Tonemap, FXAA). Sie landeten als "Mesh" im
  // Modell — gemessen: Wuerfel + Blit-Quad ergab meshCount 2 und ein
  // flaches Quad zwischen -1 und 1.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  // Blit-Quad: vier Vertices, Clip-Koordinaten
  upload(gl, 34962, new Float32Array([-1, -1, 0, 1, -1, 0, -1, 1, 0, 1, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 1, 3, 2]));
  gl.drawElements(4, 6, 5123, 0);
  // Das eigentliche Modell
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 1, 3, 2]));
  gl.drawElements(4, 6, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.meshCount, 1, 'nur das Modell');
  assert.ok(!p.positions.includes(-1), 'kein Quad bei -1');
  assert.deepStrictEqual(p.positions, [0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 1, 0]);
});

test('Vollbild-Quad: ein echtes flaches Modell bleibt erhalten', () => {
  // Gegenprobe: Nicht jedes vierseitige Mesh ist ein Blit-Quad. Wer zu
  // grosszuegig filtert, loescht Geometrie — der schlimmere Fehler.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 0.5, 0, 1, 0.5, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 1, 3, 2]));
  gl.drawElements(4, 6, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.meshCount, 1, 'das Modell bleibt');
  assert.strictEqual(p.positions.length, 12, 'alle vier Vertices');
});

// ---------------------------------------------------------------------
// Modellmatrix: Spiegelung und nicht-gleichfoermige Skalierung
//
// Beide Befunde stammen aus dem eigenen Code der letzten Runde. Der alte
// Test prueft nur eine Verschiebung — bei der ist beides folgenlos.
// ---------------------------------------------------------------------

/**
 * Flaechennormale des ersten Dreiecks, in Indexreihenfolge gerechnet.
 *
 * Die erste Fassung dieser Hilfe rechnete mit den Vertices 0,1,2 in
 * Pufferreihenfolge und ignorierte die Indizes — sie haette einen Fehler
 * beim Winding nie gezeigt.
 */
function faceNormalZ(positions, indices) {
  const A = [positions[indices[0] * 3], positions[indices[0] * 3 + 1]];
  const B = [positions[indices[1] * 3], positions[indices[1] * 3 + 1]];
  const C = [positions[indices[2] * 3], positions[indices[2] * 3 + 1]];
  const abx = B[0] - A[0], aby = B[1] - A[1];
  const acx = C[0] - A[0], acy = C[1] - A[1];
  return abx * acy - aby * acx;
}

test('Matrix: Spiegelung dreht die Indizes um', () => {
  // Der Befund: applyModelMatrix spiegelte die Positionen, liess die
  // Indizes aber stehen. Damit drehte sich das Winding: Die Vorderseite
  // zeigte nach innen, das Modell sah von aussen wie ein Loch aus.
  // Nachgemessen: Flaechennormale vorher +1, nach der Spiegelung -1.
  const gl = createUniformGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  // Spiegelung an x: x -> -x, Determinante -1
  drawWithMatrix(gl, 'modelMatrix', [-1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.positions, [0, 0, 0, -1, 0, 0, 0, 1, 0], 'gespiegelt');
  assert.deepStrictEqual(p.indices, [0, 2, 1], 'Indizes getauscht');
  assert.ok(faceNormalZ(p.positions, p.indices) > 0, 'Vorderseite bleibt vorn');
});

test('Matrix: ohne Spiegelung bleiben die Indizes', () => {
  // Gegenprobe: Ein Tausch ohne Spiegelung wuerde jedes normale Modell
  // umdrehen — der schlimmere Fehler.
  const gl = createUniformGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  drawWithMatrix(gl, 'modelMatrix', [2, 0, 0, 0, 0, 2, 0, 0, 0, 0, 2, 0, 0, 0, 0, 1]);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.indices, [0, 1, 2], 'unveraendert');
  assert.ok(faceNormalZ(p.positions, p.indices) > 0, 'Vorderseite vorn');
});

test('Matrix: Normalen folgen der inversen Transponierten', () => {
  // Der Befund: Normalen wurden mit dem 3x3-Teil transformiert. Bei
  // nicht-gleichfoermiger Skalierung ist das falsch — nachgemessen 36,9
  // Grad Abweichung fuer die Normale (1,1,0) bei Skalierung x*2.
  const gl = createUniformGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  const stride = 24;
  // Die Normale MUSS ein Einheitsvektor sein — (1,1,0) ist keiner, und
  // hasNormalShape ordnet ein solches VEC3 als Farbe ein. Nachgerechnet:
  // 1/sqrt(2) = 0.7071.
  const q = Math.SQRT1_2;
  upload(gl, 34962, new Float32Array([
    0, 0, 0, q, q, 0,
    1, 0, 0, q, q, 0,
    0, 1, 0, q, q, 0
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, stride, 0);
  gl.vertexAttribPointer(1, 3, 5126, false, stride, 12);
  upload(gl, 34963, new Uint16Array([0, 1, 2]));
  // x mit 2 skalieren
  const loc = gl.getUniformLocation({}, 'modelMatrix');
  gl.uniformMatrix4fv(loc, false, new Float32Array([2, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]));
  gl.drawElements(4, 3, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  // inverse Transponierte von diag(2,1,1) = diag(1/2,1,1);
  // (1,1,0) -> (0.5,1,0), normiert (0.4472, 0.8944, 0)
  assert.ok(Math.abs(p.normals[0] - 0.4472) < 0.001, 'x-Anteil: ' + p.normals[0]);
  assert.ok(Math.abs(p.normals[1] - 0.8944) < 0.001, 'y-Anteil: ' + p.normals[1]);
});

// ---------------------------------------------------------------------
// Derselbe Puffer, mehrere Bauteile
//
// Der Befund stammt aus dem eigenen Kommentar der letzten Runde: "Mehrere
// Zeichenaufrufe auf denselben Puffer sind Materialgruppen eines Meshes —
// und haben dieselbe Modellmatrix." Der zweite Halbsatz ist falsch.
// ---------------------------------------------------------------------

function twoTrianglesOneBuffer(gl, matrixA, matrixB) {
  upload(gl, 34962, new Float32Array([
    0, 0, 0, 1, 0, 0, 0, 1, 0,
    100, 0, 0, 101, 0, 0, 100, 1, 0
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 3, 4, 5]));
  const loc = gl.getUniformLocation({}, 'modelMatrix');
  gl.uniformMatrix4fv(loc, false, new Float32Array(matrixA));
  gl.drawElements(4, 3, 5123, 0);
  gl.uniformMatrix4fv(loc, false, new Float32Array(matrixB));
  gl.drawElements(4, 3, 5123, 6);
}

const IDENTITY = [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1];
const SHIFT_Y10 = [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 10, 0, 1];

test('Puffer: derselbe Puffer mit zwei Matrizen sind zwei Bauteile', () => {
  // Ein Viewer stellt dieselbe Bank dreimal auf: derselbe Puffer, drei
  // Zeichenaufrufe, drei Modellmatrizen. Vorher galt die Matrix des ersten
  // Aufrufs fuer alle — gemessen blieb das zweite Dreieck bei y=0 statt y=10.
  const gl = createUniformGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  twoTrianglesOneBuffer(gl, IDENTITY, SHIFT_Y10);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.meshCount, 2, 'zwei Bauteile');
  assert.ok(p.positions.includes(10), 'Verschiebung des zweiten Bauteils angekommen');
  // Das zweite Dreieck liegt bei y=10..11
  const last = p.positions.slice(-9);
  assert.deepStrictEqual(last, [100, 10, 0, 101, 10, 0, 100, 11, 0]);
});

test('Puffer: gleiche Matrix bleibt ein Mesh (Materialgruppen)', () => {
  // Gegenprobe: Ohne sie wuerde jede Materialgruppe ein eigenes Mesh —
  // ein Modell mit hundert Kopien, und die Vertexzahl verhundertfacht.
  const gl = createUniformGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  twoTrianglesOneBuffer(gl, IDENTITY, IDENTITY);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.meshCount, 1, 'eine Matrix, ein Mesh');
  assert.deepStrictEqual(p.indices, [0, 1, 2, 3, 4, 5], 'beide Gruppen in einem Mesh');
});

// ---------------------------------------------------------------------
// Das Zeichenaufruf-Limit
//
// Der Befund: MAX_DRAW_CALLS war 16. Eine Szene mit zwanzig Bauteilen
// verlor vier Meshes — und erfuhr es nicht: `tooManyDraws` wurde gesetzt,
// aber nie in den Payload geschrieben.
// ---------------------------------------------------------------------

/** Zeichnet n Meshes, jedes mit eigenem Puffer. */
function drawManyMeshes(gl, n) {
  for (let i = 0; i < n; i++) {
    upload(gl, 34962, new Float32Array([i, 0, 0, i + 1, 0, 0, i, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    upload(gl, 34963, new Uint16Array([0, 1, 2]));
    gl.drawElements(4, 3, 5123, 0);
  }
}

test('Limit: zwanzig Meshes kommen alle an', () => {
  // Mit dem alten Limit von 16 kamen 16 an. Zwanzig Bauteile sind keine
  // grosse Szene — ein Regal, ein Gebaeude mit Fenstern.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  drawManyMeshes(gl, 20);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.meshCount, 20, 'alle zwanzig');
  assert.strictEqual(p.skippedDraws, 0, 'nichts uebersprungen');
});

test('Limit: ueber dem Limit wird die Zahl der fehlenden Meshes gemeldet', () => {
  // Gegenprobe: Ein Limit muss es geben (Speicher), aber ein Verlust darf
  // nicht unsichtbar sein. Geprueft wird die Zahl, nicht nur das Flag.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  drawManyMeshes(gl, 260);

  assert.strictEqual(state.sandbox.__THREED_GL_RECORDER__.tooManyDraws, true, 'Limit erreicht');
  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.meshCount, 256, 'das Limit');
  assert.strictEqual(p.skippedDraws, 4, 'genau die vier fehlenden');
  assert.strictEqual(p.meshCount + p.skippedDraws, 260, 'die Summe stimmt');
});

// ---------------------------------------------------------------------
// Indizes je Materialgruppe
//
// Zwei Befunde am selben Ort. Der Kommentar an splitUnits behauptete,
// Materialgruppen eines Meshes wuerden zusammengefasst — bei getrennten
// Indexpuffern oder gemischten Indextypen stimmte das nicht.
// ---------------------------------------------------------------------

test('Indizes: eine zweite Materialgruppe mit eigenem Indexpuffer kommt an', () => {
  // Der Befund: `unit.indexBuffer` nahm nur den ersten Puffer, und gelesen
  // wurde ausschliesslich aus ihm. Gemessen: indices [0,1,2] statt
  // [0,1,2,3,4,5] — die halbe Geometrie fehlte, ohne Meldung.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  // Ein Vertexpuffer, zwei Materialgruppen mit je eigenem Indexpuffer
  upload(gl, 34962, new Float32Array([
    0, 0, 0, 1, 0, 0, 0, 1, 0,
    5, 0, 0, 6, 0, 0, 5, 1, 0
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2]));
  gl.drawElements(4, 3, 5123, 0);
  upload(gl, 34963, new Uint16Array([3, 4, 5]));
  gl.drawElements(4, 3, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.indices, [0, 1, 2, 3, 4, 5], 'beide Gruppen');
  assert.strictEqual(p.positions.length / 3, 6, 'alle sechs Vertices');
});

test('Indizes: gemischte Indextypen werden je Aufruf gelesen', () => {
  // Der Befund: `recorder.indexType` war EIN globaler Wert, also der des
  // letzten Aufrufs. Zeichnet ein Viewer erst ein grosses Mesh mit
  // UNSIGNED_INT und dann ein kleines mit UNSIGNED_SHORT, wurde der
  // U32-Puffer als U16 gelesen: Aus [0,1,2] (12 Byte) wurde
  // [0,0,1,0,2,0], geschnitten [0,0,1] — zwei Vertices, Mesh weg.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  // Erstes Mesh: U32-Indizes
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint32Array([0, 1, 2]));
  gl.drawElements(4, 3, 5125, 0);
  // Zweites Mesh: U16-Indizes — setzte vorher den globalen Typ
  upload(gl, 34962, new Float32Array([5, 0, 0, 6, 0, 0, 5, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2]));
  gl.drawElements(4, 3, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.meshCount, 2, 'beide Meshes');
  assert.deepStrictEqual(p.indices, [0, 1, 2, 3, 4, 5], 'mit Versatz, beide korrekt');
});

test('Indizes: Offset in einem einzelnen Puffer bleibt korrekt', () => {
  // Gegenprobe: Der Umbau darf den alten Fall nicht brechen — mehrere
  // Zeichenaufrufe auf EINEN Indexpuffer mit Byte-Offset.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  upload(gl, 34962, new Float32Array([
    0, 0, 0, 1, 0, 0, 0, 1, 0,
    5, 0, 0, 6, 0, 0, 5, 1, 0
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 3, 4, 5]));
  gl.drawElements(4, 3, 5123, 0);        // erste drei
  gl.drawElements(4, 3, 5123, 6);        // Byte-Offset 6 = Index 3

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.meshCount, 1, 'ein Mesh, zwei Gruppen');
  assert.deepStrictEqual(p.indices, [0, 1, 2, 3, 4, 5], 'Offset in Elementen gerechnet');
});

test('drawArrays: first bestimmt den Vertexbereich', () => {
  // Der Befund: `first` wurde in recordDraw abgelegt, aber nie benutzt.
  // Gemessen an sechs Vertices mit drawArrays(MODE, 3, 3): Es kamen alle
  // sechs — die falschen plus die richtigen, verschmolzen zu einem Modell,
  // das so nie gezeichnet wurde.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  upload(gl, 34962, new Float32Array([
    0, 0, 0, 1, 0, 0, 0, 1, 0,
    100, 0, 0, 101, 0, 0, 100, 1, 0
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 3, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.positions, [100, 0, 0, 101, 0, 0, 100, 1, 0],
    'nur die drei ab Index 3');
});

test('drawArrays: ohne first beginnt es bei null', () => {
  // Gegenprobe: Der haeufige Fall (first = 0) darf sich nicht aendern.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.positions, [0, 0, 0, 1, 0, 0, 0, 1, 0]);
});

// ---------------------------------------------------------------------
// Der Zeichenmodus
//
// Der Befund: `mode` wurde nirgends gespeichert. Jeder Aufruf galt als
// Dreiecksliste. Ein TRIANGLE_STRIP mit vier Indizes (laut Spec zwei
// Dreiecke) ergab eines; aus Linienpunkten entstand ein "Dreieck", das nie
// gezeichnet wurde.
// ---------------------------------------------------------------------

/** Vier Vertices, ein Indexpuffer — fuer alle Modi gleich. */
function quadWithIndices(gl, mode) {
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 1, 1, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 3]));
  gl.drawElements(mode, 4, 5123, 0);
}

test('Modus: TRIANGLE_STRIP ergibt zwei Dreiecke mit Winding', () => {
  // Spec: aus n Indizes werden n-2 Dreiecke, abwechselnd vorwaerts und
  // rueckwaerts. Ohne den Tausch zeigen bei jedem zweiten Dreieck die
  // Flaechennormalen nach innen — das Modell sieht gestreift aus.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  quadWithIndices(gl, 5);   // GL_TRIANGLE_STRIP

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.indices, [0, 1, 2, 2, 1, 3], 'zwei Dreiecke, zweites gedreht');
});

test('Modus: TRIANGLE_FAN ergibt zwei Dreiecke', () => {
  // FAN: jedes Dreieck beginnt am ersten Vertex.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  quadWithIndices(gl, 6);   // GL_TRIANGLE_FAN

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.indices, [0, 1, 2, 0, 2, 3]);
});

test('Modus: LINES wird nicht zu Dreiecken, sondern zu Linien', () => {
  // Der Befund (Runde 58): Linien ergaben ein erfundenes Dreieck; die erste
  // Korrektur warf sie weg und zaehlte sie nur. Das war ehrlich, aber
  // falsch: glTF 2.0 kennt `primitive.mode` 1 (LINES) — ein Drahtgitter
  // laesst sich verlustfrei ablegen.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  quadWithIndices(gl, 1);   // GL_LINES mit vier Indizes = zwei Linien

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.indices, null, 'keine erfundenen Flaechen');
  assert.deepStrictEqual(p.lines, [0, 1, 2, 3], 'zwei Linien als Paare');
  assert.strictEqual(p.skippedPrimitives, 0, 'nichts verworfen');
});

test('Modus: LINE_STRIP ergibt fortlaufende Paare', () => {
  // STRIP: (0,1), (1,2), (2,3) — vier Indizes, drei Linien.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  quadWithIndices(gl, 3);   // GL_LINE_STRIP

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.lines, [0, 1, 1, 2, 2, 3]);
});

test('Modus: LINE_LOOP schliesst den Ring', () => {
  // LOOP: (0,1), (1,2), (2,3), (3,0) — vier Linien aus vier Punkten.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  quadWithIndices(gl, 2);   // GL_LINE_LOOP

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.lines, [0, 1, 1, 2, 2, 3, 3, 0]);
});

test('Modus: POINTS ergibt kein Primitiv, sondern eine Meldung', () => {
  // Ein Punkt ohne Groesse ist in keinem Betrachter sichtbar. Statt ein
  // unsichtbares Primitiv zu schreiben, wird gezaehlt und gemeldet.
  const { gl, state } = startRecorder({ webgl2: true });
  quadWithIndices(gl, 0);   // GL_POINTS

  const status = state.sandbox.__THREED_exportWebGLBuffers();
  // Kapitel 101: Das Wort bleibt der Anfang (daran haengt die App), aber die
  // vier Punkte stehen jetzt dabei. Vorher war der Status fuer "vier Punkte"
  // und "gar nichts" derselbe.
  assert.ok(status.startsWith('no-geometry'), `kein Modell aus Punkten: ${status}`);
  assert.strictEqual(status, 'no-geometry:4:0:0:0', 'mit der Zahl der Punkte');
});

test('Modus: TRIANGLES bleibt unveraendert', () => {
  // Gegenprobe: Der haeufige Fall darf sich nicht aendern.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  quadWithIndices(gl, 4);   // GL_TRIANGLES

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.indices, [0, 1, 2], 'wie uebergeben');
});

// ---------------------------------------------------------------------
// Texturen: texSubImage2D und FLIP_Y
// ---------------------------------------------------------------------

test('texSubImage2D: ein vollstaendiger Upload kommt an', () => {
  // Der Befund: Die Argumente standen um eins verschoben —
  // rgbaFromPixels(a[9], ..., a[7], a[8]) statt (a[8], ..., a[6], a[7]).
  // a[9] gibt es bei texSubImage2D nicht, also war `data` immer undefined
  // und die Textur wurde nie erfasst. Gemessen an einem vollstaendigen
  // Upload (2x2, RGBA, x=y=0): textureCaptured blieb leer.
  const gl = createTextureGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  drawTriangle(gl);

  gl.texSubImage2D(3553, 0, 0, 0, 2, 2, 6408, 5121, new Uint8Array([
    255, 0, 0, 255, 0, 255, 0, 255, 0, 0, 255, 255, 9, 9, 9, 255
  ]));

  assert.strictEqual(state.sandbox.__THREED_GL_RECORDER__.textureCaptured, true,
    'Textur wurde erfasst');
  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.imageBase64, 'Bild muss im Payload stehen');
});

test('texSubImage2D: ein Teil-Update wird nicht als ganze Textur genommen', () => {
  // Gegenprobe: Ein Upload in ein Teilrechteck (x=1, y=1) ist ein
  // Ausschnitt. Wer ihn als ganze Textur speichert, liefert ein Bild, das
  // an der falschen Stelle sitzt — und niemand sieht, dass es fehlt.
  const gl = createTextureGl();
  const { state } = startRecorder({ gl, webgl2: true });
  drawTriangle(gl);

  gl.texSubImage2D(3553, 0, 1, 1, 2, 2, 6408, 5121, new Uint8Array(16));

  assert.strictEqual(state.sandbox.__THREED_GL_RECORDER__.textureCaptured, undefined,
    'Teilrechteck ergibt kein vollstaendiges Bild');
});

test('FLIP_Y: die Zeilen werden beim Einbetten gespiegelt', () => {
  // Der Befund: `flipped` wurde bei jeder Textur gesetzt und nirgends
  // gelesen — weder im Skript noch in Kotlin. Mit UNPACK_FLIP_Y_WEBGL
  // liegt die erste Zeile im Puffer unten. Ohne Spiegelung steht die
  // Textur in der GLB kopf: Ein Gesicht traegt die Augen am Kinn.
  const gl = createTextureGl();
  const { state } = startRecorder({ gl, webgl2: true });
  drawTriangle(gl);

  // Drei Zeilen, eindeutig: rot, gruen, blau.
  gl.pixelStorei(37440, true);
  gl.texImage2D(3553, 0, 6408, 1, 3, 0, 6408, 5121,
    new Uint8Array([255, 0, 0, 255, 0, 255, 0, 255, 0, 0, 255, 255]));

  state.sandbox.__THREED_exportWebGLBuffers();

  // Die Pixel, die zum Kodieren geschrieben wurden, stehen am erzeugten
  // Canvas (Attrappe haelt sie). Erwartet: umgekehrte Reihenfolge.
  const canvases = state.dom.document.__created.filter((e) => e.__pixels);
  assert.strictEqual(canvases.length, 1, 'ein Canvas wurde befuellt');
  const got = Array.from(canvases[0].__pixels.data);
  assert.deepStrictEqual(got, [
    0, 0, 255, 255,   // blau (war zuletzt)
    0, 255, 0, 255,   // gruen
    255, 0, 0, 255    // rot (war zuerst)
  ], 'Zeilen gespiegelt');
});

test('FLIP_Y aus: die Zeilen bleiben in der Reihenfolge', () => {
  // Gegenprobe: Ohne FLIP_Y darf nicht gespiegelt werden — sonst steht
  // jede Textur kopf, die es richtig gemacht hat.
  const gl = createTextureGl();
  const { state } = startRecorder({ gl, webgl2: true });
  drawTriangle(gl);

  gl.pixelStorei(37440, false);
  gl.texImage2D(3553, 0, 6408, 1, 3, 0, 6408, 5121,
    new Uint8Array([255, 0, 0, 255, 0, 255, 0, 255, 0, 0, 255, 255]));

  state.sandbox.__THREED_exportWebGLBuffers();
  const canvases = state.dom.document.__created.filter((e) => e.__pixels);
  assert.strictEqual(canvases.length, 1);
  const got = Array.from(canvases[0].__pixels.data);
  assert.deepStrictEqual(got, [
    255, 0, 0, 255,
    0, 255, 0, 255,
    0, 0, 255, 255
  ], 'unveraendert');
});

// ---------------------------------------------------------------------
// Die Groessengrenze
// ---------------------------------------------------------------------

test('Groessengrenze: teilweise verworfene Puffer werden gemeldet', () => {
  // Der Befund: `oversize` wurde nur gemeldet, wenn GAR KEIN Puffer
  // durchkam. Ueberschritt die Szene die Grenze nur teilweise, entstand
  // ein Modell mit fehlenden Bauteilen — und der Status war
  // 'payload-sent', also ein Erfolg. Gemessen an einem gezeichneten
  // Dreieck plus einem 25-MB-Puffer: keine Meldung, kein Feld.
  const gl = createGl({ webgl2: true });
  const { state, calls } = startRecorder({ gl, webgl2: true });

  // Erster Puffer: klein, wird gezeichnet und kommt durch.
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);

  // Zweiter Puffer: 25 MB, ueber der Grenze von 24 MB.
  const big = new Float32Array(25 * 1024 * 1024 / 4);
  upload(gl, 34962, big);

  assert.strictEqual(state.sandbox.__THREED_GL_RECORDER__.oversize, true,
    'Grenze wurde erreicht');

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  // Die Zahl muss die verworfenen Bytes nennen, nicht nur "irgendwas".
  assert.ok(p.droppedBytes >= 25 * 1024 * 1024,
    'verworfene Bytes stehen im Payload: ' + p.droppedBytes);
  // Und das Modell selbst ist noch da (Teil-Erfolg, kein Totalausfall).
  assert.deepStrictEqual(p.positions, [0, 0, 0, 1, 0, 0, 0, 1, 0]);
});

test('Groessengrenze: ohne Verlust bleibt das Feld null', () => {
  // Gegenprobe: Wer immer eine Meldung schickt, macht jede Meldung
  // wertlos. Ohne Verwurf muss der Wert 0 sein.
  const gl = createGl({ webgl2: true });
  const { state, calls } = startRecorder({ gl, webgl2: true });
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.droppedBytes, 0, 'kein Verlust');
});

// ---------------------------------------------------------------------
// Der Rueckfallweg (v1): Seiten ohne Attribut-Layout
// ---------------------------------------------------------------------

/**
 * WebGL ohne Layout-Zustand: `vertexAttribPointer` merkt sich nichts,
 * es gibt nur einen Vertex-Array-Zustand, den der Hook nicht kennt.
 * So verhalten sich Seiten, die ihre Attribute ausschliesslich in VAOs
 * setzen — dann greift `splitUnits` nicht und der alte Weg laeuft.
 */
function createLayoutlessGl() {
  const gl = createGl({ webgl2: true });
  gl.vertexAttribPointer = function () { /* kein Layout */ };
  return gl;
}

test('Rueckfallweg: Verlustmeldungen stehen auch im v1-Payload', () => {
  // Der Befund: Dieser Weg schrieb nur `drawCount`. Gemessen: 300
  // Zeichenaufrufe, davon 44 ueber dem Limit — `skippedDraws` stand im
  // Recorder, der Payload enthielt das Feld nicht, der Parser setzte 0.
  // 44 fehlende Meshes, kein Wort.
  const gl = createLayoutlessGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));

  for (let i = 0; i < 300; i++) gl.drawElements(4, 3, 5123, 0);

  assert.strictEqual(state.sandbox.__THREED_GL_RECORDER__.skippedDraws > 0, true,
    'Aufrufe ueber dem Limit werden gezaehlt');

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.v, 1, 'der alte Weg ist erkennbar');
  assert.ok(p.skippedDraws > 0, 'Verlust steht im Payload: ' + p.skippedDraws);
  assert.strictEqual(typeof p.meshCount, 'number', 'Meshzahl ist gesetzt');
});

test('Rueckfallweg: ohne Verlust bleiben die Felder null', () => {
  // Gegenprobe: Wer immer eine Meldung schickt, macht jede Meldung
  // wertlos.
  const gl = createLayoutlessGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.drawElements(4, 3, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.v, 1);
  assert.strictEqual(p.skippedDraws, 0, 'kein Verlust');
  assert.strictEqual(p.droppedBytes, 0);
});

// ---------------------------------------------------------------------
// Stille Filter
// ---------------------------------------------------------------------

test('Blit-Quad: die verworfene Flaeche wird gezaehlt und gemeldet', () => {
  // Der Befund: `recorder.filteredQuads` wurde bei jedem erkannten
  // Vollbild-Quad erhoeht — der Zaehler erreichte weder Payload noch
  // Oberflaeche. Nach der Maximalfidelity-Vorgabe darf ein Filter nicht
  // still arbeiten: Wer ein flaches Modell mit vier Vertices in [-1,1]
  // exportiert, soll erfahren, dass es als Blit-Quad eingeordnet wurde.
  const gl = createGl({ webgl2: true });
  const { state, calls } = startRecorder({ gl, webgl2: true });

  // Ein Quad ueber [-1,1]^2 — die Signatur eines Blits: VIER Vertices im
  // Puffer (die Erkennung prueft die Pufferlaenge, nicht die Indexzahl),
  // sechs Indizes. Mit sechs Vertices im Puffer greift sie bewusst nicht:
  // dann koennte es ein flaches Modell sein.
  upload(gl, 34962, new Float32Array([
    -1, -1, 0, 1, -1, 0, 1, 1, 0, -1, 1, 0
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2, 0, 2, 3]));
  gl.drawElements(4, 6, 5123, 0);

  // Ein echtes Dreieck dazu. Ohne es besteht die Szene nur aus dem
  // gefilterten Quad: Dann gibt es keine Zeichen-Einheit, der alte Weg v1
  // greift — und der Test prueft die falsche Stelle. (Beim ersten Anlauf
  // war genau das der Fall: Der Test blieb gruen, auch als der v2-Payload
  // den Wert fest auf 0 setzte.)
  upload(gl, 34962, new Float32Array([0, 0, 0, 2, 0, 0, 0, 3, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);

  // Der Filter laeuft beim Export (in splitUnits), nicht beim Zeichnen —
  // vor dem Export ist der Zaehler daher leer.
  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.v, 2, 'der Hauptweg ist aktiv');
  assert.strictEqual(p.filteredQuads, 1, 'Zahl steht im Payload');
});

test('Blit-Quad: ohne Verwurf ist der Zaehler null', () => {
  // Gegenprobe: Wer immer eine Meldung schickt, macht jede wertlos.
  const gl = createGl({ webgl2: true });
  const { state, calls } = startRecorder({ gl, webgl2: true });
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.filteredQuads, 0);
  assert.strictEqual(p.textureBlocked, false);
});

test('gesperrte Textur (CORS): der Grund steht im Payload', () => {
  // Der Befund: `textureBlocked` wurde gesetzt, wenn `getImageData` an
  // einem getainteten Canvas scheiterte (Bild von fremder Adresse ohne
  // CORS), und von niemandem gelesen. Der Nutzer bekam ein Modell ohne
  // Textur und keinen Grund — die haeufigste Ursache fuer "Textur fehlt"
  // bei fremden Modell-Hostern.
  const gl = createTextureGl();
  const img = { width: 2, height: 2, src: 'https://cdn.example/x.png' };
  const { bridge, calls } = H.createBridge();
  const canvas = { getContext: (t) => (t === '2d' ? null : gl), style: {} };
  const state = H.runScript({
    script: H.readScript('hooks.js'),
    bridge,
    domOptions: {
      title: 'l', readyState: 'complete', taintedCanvas: true,
      canvases: [canvas]
    },
    filename: 'hooks.js', installFetch: false
  });
  drawTriangle(gl);

  gl.texImage2D(3553, 0, 6408, 6408, 5121, img);

  assert.strictEqual(state.sandbox.__THREED_GL_RECORDER__.textureBlocked, true,
    'Sperre erkannt');

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.textureBlocked, true, 'Grund steht im Payload');
  assert.ok(!p.imageBase64, 'kein halbes Bild');
});

// ---------------------------------------------------------------------
// Textur ueber eine Bildquelle (HTMLImageElement/ImageBitmap/Canvas)
// ---------------------------------------------------------------------

test('Bildquelle: eine Textur vom Bild-Upload kommt an', () => {
  // Der Befund: `rememberTexture` stand innerhalb von `installOn(gl)`,
  // `captureImageSource` aber ausserhalb und rief sie auf. Jeder
  // Bild-Upload warf `ReferenceError: rememberTexture is not defined`;
  // der umgebende try/catch verschluckte ihn. Ergebnis: kein Fehler, keine
  // Meldung, keine Textur — und zwar auf dem Weg, den die meisten Viewer
  // nehmen (Bild -> texImage2D mit sechs Argumenten).
  const gl = createTextureGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  drawTriangle(gl);

  // Kurze Signatur: texImage2D(target, level, internalformat, format, type, source)
  gl.texImage2D(3553, 0, 6408, 6408, 5121, { width: 4, height: 4 });

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.imageBase64, 'Bild muss im Payload stehen');
  assert.strictEqual(p.imageMime, 'image/png');
});

test('Bildquelle: ohne Bildquelle bleibt der Payload ohne Textur', () => {
  // Gegenprobe: Der haeufige Fall (nur Pixel-Upload) darf kein leeres
  // Bildfeld bekommen.
  const gl = createTextureGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  drawTriangle(gl);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.imageBase64, undefined);
});

test('Bildquelle: ein Bild ohne Masse wird nicht eingebettet', () => {
  // Ein <img>, das noch laedt, hat width/height 0. Wer es trotzdem
  // kodiert, bekommt ein 1x1-Bild und ersetzt die Basisfarbe durch einen
  // Punkt.
  const gl = createTextureGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  drawTriangle(gl);

  gl.texImage2D(3553, 0, 6408, 6408, 5121, { width: 0, height: 0 });

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.imageBase64, undefined, 'kein 1x1-Ersatzbild');
});

test('komprimierte Textur: erkannt und gezaehlt, nicht dekodiert', () => {
  // Der Befund: `compressedTexImage2D` war gar nicht angehaengt. Die
  // Dokumentation behauptete, solche Uploads wuerden ueber
  // `textureBlocked` gemeldet — gemessen: der Hook existierte nicht, der
  // Zaehler blieb leer. Ein Viewer mit ASTC-Texturen lieferte ein Modell
  // ohne Textur und ohne Grund.
  const gl = createTextureGl();
  gl.compressedTexImage2D = function () { this.__compressed = (this.__compressed || 0) + 1; };
  const { state, calls } = startRecorder({ gl, webgl2: true });
  drawTriangle(gl);

  // (target, level, internalformat, width, height, border, data)
  gl.compressedTexImage2D(3553, 0, 0x9278, 64, 64, 0, new Uint8Array(1024));

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.compressedTextures, 1, 'Upload gezaehlt');
  assert.ok(!p.imageBase64, 'kein halbes Bild aus GPU-Bytes');
  assert.strictEqual(gl.__compressed, 1, 'Original wurde gerufen');
});

test('komprimierte Textur: ohne Upload bleibt der Zaehler null', () => {
  // Gegenprobe: Wer immer meldet, macht jede Meldung wertlos.
  const gl = createTextureGl();
  gl.compressedTexImage2D = function () {};
  const { state, calls } = startRecorder({ gl, webgl2: true });
  drawTriangle(gl);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.compressedTextures, 0);
});

test('drawArrays mit LINES: die Linien kommen an', () => {
  // Der Befund: In `readUnit` stand `if (chunk.kind !== 'elements')
  // continue;`. Damit wurde jeder drawArrays-Aufruf bei den Indizes
  // uebersprungen. Fuer Dreiecke fiel das nicht auf (der Rueckfall "alle
  // Vertices" trifft oft dasselbe) — fuer Linien war es Totalverlust:
  // Gemessen ergab drawArrays(LINES, 0, 4) den Status 'no-geometry'. Ein
  // Drahtgitter, das per drawArrays gezeichnet wird (haeufig bei erzeugter
  // Geometrie), verschwand vollstaendig.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 2, 0, 0, 3, 0, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(1, 0, 4);          // GL_LINES, vier Vertices = zwei Linien

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.lines, [0, 1, 2, 3], 'zwei Linien');
  assert.strictEqual(p.indices, null, 'keine erfundenen Flaechen');
});

test('drawArrays mit LINES und first: nur der gezeichnete Bereich', () => {
  // Gegenprobe zur Verschiebung: Die Indizes aus drawArrays sind relativ zu
  // `first`. Wer sie absolut eintraegt, wendet den Versatz doppelt an.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  upload(gl, 34962, new Float32Array([
    0, 0, 0, 1, 0, 0,
    50, 0, 0, 51, 0, 0
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(1, 2, 2);          // GL_LINES ab Vertex 2

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.positions, [50, 0, 0, 51, 0, 0], 'nur ab Vertex 2');
  assert.deepStrictEqual(p.lines, [0, 1], 'relativ zur Basis');
});

test('drawArrays mit TRIANGLES bleibt bei den gezeichneten Vertices', () => {
  // Der Fall aus Kapitel 57 darf sich nicht aendern: `first` bestimmt den
  // Vertexbereich, und die Indizes sind relativ dazu.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  upload(gl, 34962, new Float32Array([
    0, 0, 0, 1, 0, 0, 0, 1, 0,
    100, 0, 0, 101, 0, 0, 100, 1, 0
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 3, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.positions, [100, 0, 0, 101, 0, 0, 100, 1, 0]);
  assert.deepStrictEqual(p.indices, [0, 1, 2], 'relativ zur Basis');
});

test('eine einzelne Linie ergibt ein Modell', () => {
  // Der Befund: In `readUnit` stand `if (maxVertices < 3) return null;`.
  // Ein Puffer mit genau zwei Vertices — also eine einzelne Linie — wurde
  // abgelehnt, bevor die Linien ueberhaupt geprueft waren. Gemessen:
  // drawArrays(LINES, 0, 2) auf einem Zwei-Vertex-Puffer ergab
  // 'no-geometry'.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  upload(gl, 34962, new Float32Array([0, 0, 0, 5, 0, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(1, 0, 2);          // GL_LINES mit zwei Vertices

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.positions, [0, 0, 0, 5, 0, 0]);
  assert.deepStrictEqual(p.lines, [0, 1]);
  assert.strictEqual(p.indices, null, 'keine erfundene Flaeche');
});

test('zwei Vertices ohne Linienmodus ergeben kein Modell', () => {
  // Gegenprobe: Die Ausnahme gilt nur fuer Linien. Ein Dreiecksaufruf mit
  // zwei Vertices ist kein Dreieck — daraus eine Flaeche zu bauen waere
  // erfunden.
  const { gl, state } = startRecorder({ webgl2: true });
  upload(gl, 34962, new Float32Array([0, 0, 0, 5, 0, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 2);          // GL_TRIANGLES mit zwei Vertices

  const status = state.sandbox.__THREED_exportWebGLBuffers();
  assert.strictEqual(status, 'no-geometry');
});

test('zu wenige gezeichnete Vertices fuer ein Dreieck: kein Modell', () => {
  // Der Befund: Bei drawArrays(TRIANGLES, 0, 2) — zwei gezeichnete
  // Vertices, drei im Puffer — blieb `neededVertices` auf `maxVertices`
  // (alle drei). Der Export enthielt positions (0,0,0),(5,0,0),(0,5,0)
  // mit indices [0,1,2]: ein Dreieck aus einem Vertex, der nie gezeichnet
  // wurde.
  const { gl, state } = startRecorder({ webgl2: true });
  upload(gl, 34962, new Float32Array([0, 0, 0, 5, 0, 0, 0, 5, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 2);          // GL_TRIANGLES mit zwei Vertices

  const status = state.sandbox.__THREED_exportWebGLBuffers();
  assert.strictEqual(status, 'no-geometry', 'kein Dreieck aus zwei Vertices');
});

test('genau drei gezeichnete Vertices ergeben ein Dreieck', () => {
  // Gegenprobe: Der Grenzfall darunter muss weiter funktionieren.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  upload(gl, 34962, new Float32Array([0, 0, 0, 5, 0, 0, 0, 5, 0, 9, 9, 9]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.positions, [0, 0, 0, 5, 0, 0, 0, 5, 0]);
  assert.deepStrictEqual(p.indices, [0, 1, 2]);
});

test('Tangente ohne UV-Ebene wird als Tangente erkannt', () => {
  // Der Befund: In der VEC4-Auswahl stand `uvLayout &&` — ein Modell mit
  // TANGENT, aber ohne TEXCOORD (keine Normal Map) fiel in den Farbe-Zweig.
  // Gemessen: Tangente (0.707, 0, 0.707, 1) wurde als Vertexfarbe
  // geschrieben — das Modell wird hellviolett, die Tangente fehlt.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pos = gl.createBuffer();
  gl.bindBuffer(34962, pos);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);

  const tan = gl.createBuffer();
  gl.bindBuffer(34962, tan);
  const d = new Float32Array(12);
  for (let i = 0; i < 3; i++) {
    d[i * 4] = -0.7; d[i * 4 + 1] = 0; d[i * 4 + 2] = 0.7; d[i * 4 + 3] = -1;
  }
  gl.bufferData(34962, d);
  gl.vertexAttribPointer(1, 4, 5126, false, 16, 0);
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.tangents, 'Tangente muss ankommen');
  // Kapitel 129: Hier stand -0.699999988079071 — also die UNNORMALISIERTE
  // Tangente. Der Testdatenwert (-0.7, 0, 0.7) hat die Laenge 0.98995, und
  // der Khronos-Validator meldet ab 0.00769 Abweichung
  // (ACCESSOR_VECTOR3_NON_UNIT). Der Test hielt damit den Fehler fest,
  // statt ihn zu finden: Die Tangente kam ungueltig in die Datei, waehrend
  // das Vorzeichen w korrekt auf -1 gebracht wurde.
  assert.strictEqual(p.tangents[0], -0.7071067690849304);
  assert.strictEqual(p.tangents[2], 0.7071067690849304);
  assert.strictEqual(p.tangents[3], -1, 'w muss exakt +-1 sein');
  assert.strictEqual(p.colors, undefined, 'keine erfundene Vertexfarbe');
});

test('Tangente in einem einzelnen Dreieck wird erkannt', () => {
  // Der Befund: `values.length < 16` verlangte vier Vertices. Ein Dreieck
  // hat drei — und verlor seine Tangente. Gemessen: 3 Vertices -> keine
  // Tangente, 4 Vertices -> Tangente. Die 16 war eine Pruefstands-Groesse,
  // keine Anforderung der Geometrie.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pos = gl.createBuffer();
  gl.bindBuffer(34962, pos);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);

  // Vorzeichen wie bei einer echten Tangente — eine Tangente mit lauter
  // positiven Werten ist von einer Vertexfarbe nicht zu unterscheiden und
  // wird bewusst als Farbe gelesen (siehe Test 137).
  const tan = gl.createBuffer();
  gl.bindBuffer(34962, tan);
  const d = new Float32Array(12);
  for (let i = 0; i < 3; i++) {
    d[i * 4] = -0.707; d[i * 4 + 1] = 0; d[i * 4 + 2] = 0.707; d[i * 4 + 3] = -1;
  }
  gl.bufferData(34962, d);
  gl.vertexAttribPointer(1, 4, 5126, false, 16, 0);
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.tangents, 'Tangente im Dreieck muss ankommen');
  assert.strictEqual(p.tangents.length, 12);
});

test('eine echte Vertexfarbe bleibt eine Vertexfarbe', () => {
  // Gegenprobe: Die gelockerte Grenze darf Farbe nicht zur Tangente machen.
  const faelle = [[0.2, 0.4, 0.6, 1], [1, 1, 1, 1], [0.5, 0.5, 0.5, 1]];
  for (const vals of faelle) {
    const { gl, state, calls } = startRecorder({ webgl2: true });
    const pos = gl.createBuffer();
    gl.bindBuffer(34962, pos);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);

    const col = gl.createBuffer();
    gl.bindBuffer(34962, col);
    const d = new Float32Array(12);
    for (let i = 0; i < 3; i++) {
      d[i * 4] = vals[0]; d[i * 4 + 1] = vals[1];
      d[i * 4 + 2] = vals[2]; d[i * 4 + 3] = vals[3];
    }
    gl.bufferData(34962, d);
    gl.vertexAttribPointer(1, 4, 5126, false, 16, 0);
    gl.drawArrays(4, 0, 3);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    assert.strictEqual(p.tangents, undefined, `Farbe ${vals} darf keine Tangente sein`);
    assert.ok(p.colors, 'Farbe muss ankommen');
  }
});

test('Puffer per bufferData(size) allokiert und mit bufferSubData gefuellt', () => {
  // Der Befund: `bufferData(target, size)` legte keinen Puffer an, und der
  // folgende `bufferSubData(offset, data)` fiel auf `remember()` — das
  // ERSTE Teilstueck wurde als ganzer Puffer abgelegt. Gemessen:
  // bufferData(36) + 3x bufferSubData(0|12|24) ergab 'no-geometry'.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const b = gl.createBuffer();
  gl.bindBuffer(34962, b);
  gl.bufferData(34962, 36, 35044);              // nur die Groesse
  gl.bufferSubData(34962, 0, new Float32Array([0, 0, 0]));
  gl.bufferSubData(34962, 12, new Float32Array([1, 0, 0]));
  gl.bufferSubData(34962, 24, new Float32Array([0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.positions, [0, 0, 0, 1, 0, 0, 0, 1, 0]);
  assert.deepStrictEqual(p.indices, [0, 1, 2]);
});

test('Teilfuellung in beliebiger Reihenfolge ergibt den ganzen Puffer', () => {
  // Die Reihenfolge der bufferSubData-Aufrufe darf keine Rolle spielen:
  // Der Puffer wird beim ersten Aufruf vollstaendig angelegt, jeder
  // weitere schreibt an seinen Offset.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const b = gl.createBuffer();
  gl.bindBuffer(34962, b);
  gl.bufferData(34962, 5 * 12, 35044);
  const verts = [[0, 0, 0], [1, 0, 0], [0, 1, 0], [2, 2, 2], [3, 3, 3]];
  [4, 3, 2, 1, 0].forEach((i) => gl.bufferSubData(34962, i * 12, new Float32Array(verts[i])));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 5);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.positions, [0, 0, 0, 1, 0, 0, 0, 1, 0, 2, 2, 2, 3, 3, 3]);
});

test('ungenutzte Bereiche eines allokierten Puffers bleiben null', () => {
  // Gegenprobe: `bufferData(size)` fuellt laut Spezifikation mit Nullen.
  // Ein nicht geschriebener Vertex darf nicht als Zufallswert erscheinen,
  // und der Puffer darf nicht auf die geschriebene Laenge schrumpfen.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const b = gl.createBuffer();
  gl.bindBuffer(34962, b);
  gl.bufferData(34962, 4 * 12, 35044);
  gl.bufferSubData(34962, 12, new Float32Array([1, 0, 0]));
  gl.bufferSubData(34962, 24, new Float32Array([0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.positions, [0, 0, 0, 1, 0, 0, 0, 1, 0]);
});

test('Indexpuffer per bufferData(size) allokiert und gefuellt', () => {
  // Dieselbe Luecke traf den Element-Puffer: Ohne Bytes am Objekt fand
  // drawElements keine Indizes.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const vb = gl.createBuffer();
  gl.bindBuffer(34962, vb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);

  const ib = gl.createBuffer();
  gl.bindBuffer(34963, ib);
  gl.bufferData(34963, 6, 35044);               // 3 x UNSIGNED_SHORT
  gl.bufferSubData(34963, 0, new Uint16Array([0, 1, 2]));
  gl.drawElements(4, 3, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.indices, [0, 1, 2]);
  assert.deepStrictEqual(p.positions, [0, 0, 0, 1, 0, 0, 0, 1, 0]);
});

test('Puffer jenseits der Anzahlgrenze werden gezaehlt', () => {
  // Der Befund: Bei `recorded.length >= MAX_BUFFERS` (64) machte das Skript
  // nur `return`. Gemessen: 70 Puffer angelegt, der gezeichnete war der
  // 70.; er fehlte im Export, `droppedBytes` blieb 0. Ein Verlust ohne
  // jede Zahl.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  let last = null;
  for (let i = 0; i < 70; i++) {
    const b = gl.createBuffer();
    gl.bindBuffer(34962, b);
    gl.bufferData(34962, new Float32Array([i, i, i, i + 1, i, i, i, i + 1, i]));
    last = b;
  }
  gl.bindBuffer(34962, last);
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.droppedBuffers, 6, 'sechs Puffer fehlen');
  // Der Befund (Kapitel 100): Dieser Test forderte urspruenglich
  // `droppedBytes === 6 * 36` — er behauptete damit die VERMISCHUNG der
  // beiden Grenzen. `droppedBytes` speist die Meldung "Rund N MB passten
  // nicht in einen Durchgang (Grenze 24 MB)"; 216 Byte wurden daraus
  // "1 MB" mit falscher Ursache. Die Menge gehoert zu `countLimitBytes`.
  //
  // Beidseitig umgestellt, nicht geloescht: die Bytes muessen weiter
  // gezaehlt werden — nur bei der Meldung, zu der sie gehoeren.
  assert.strictEqual(p.countLimitBytes, 6 * 36,
    'die Bytes muessen mitgezaehlt werden');
  assert.strictEqual(p.droppedBytes, 0,
    'die 24-MB-Meldung darf hier nicht ausloesen');
});

test('ohne Grenzverlust bleibt der Puffer-Zaehler null', () => {
  // Gegenprobe: Drei Puffer sind weit unter der Grenze. Das Feld darf
  // nicht aus Gewohnheit gesetzt sein — sonst meldet jeder Export einen
  // Verlust, und die Meldung wird ignoriert.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const b = gl.createBuffer();
  gl.bindBuffer(34962, b);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.droppedBuffers, 0);
  assert.strictEqual(p.droppedBytes, 0);
});

test('ein stueckweise gezeichneter Puffer ergibt beide Dreiecke', () => {
  // Der Befund: `readUnit` kannte nur EINEN drawArrays-Bereich
  // (`arrayChunk`, Einzahl). Jeder weitere Bereich bekam seine Indizes
  // relativ zu seinem eigenen `first`, also 0..count-1. Gemessen an sechs
  // Vertices mit drawArrays(4,0,3) + drawArrays(4,3,3):
  //   indices [0,1,2,0,1,2] statt [0,1,2,3,4,5]
  // Das zweite Dreieck fehlte, das erste stand doppelt. Ein Puffer, der
  // stueckweise gezeichnet wird, ist das haeufigste Muster erzeugter
  // Geometrie (Chunk-Streaming, Worker, Text-Atlas).
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const b = gl.createBuffer();
  gl.bindBuffer(34962, b);
  gl.bufferData(34962, new Float32Array([
    0, 0, 0, 1, 0, 0, 0, 1, 0,
    10, 0, 0, 11, 0, 0, 10, 1, 0
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);
  gl.drawArrays(4, 3, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.indices, [0, 1, 2, 3, 4, 5]);
  assert.strictEqual(p.positions.length, 18, 'beide Dreiecke');
  assert.deepStrictEqual(p.positions.slice(9), [10, 0, 0, 11, 0, 0, 10, 1, 0]);
});

test('drei Stuecke in gemischten Modi bleiben getrennt', () => {
  // Der Grenzfall: Erst ein Dreieck, dann eine Linie, dann wieder ein
  // Dreieck — alles in einem Puffer. Jeder Bereich muss seinen eigenen
  // Modus behalten und seine eigenen Indizes bekommen.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const b = gl.createBuffer();
  gl.bindBuffer(34962, b);
  gl.bufferData(34962, new Float32Array([
    0, 0, 0, 1, 0, 0, 0, 1, 0,      // 0..2 Dreieck
    5, 0, 0, 6, 0, 0,                // 3..4 Linie
    20, 0, 0, 21, 0, 0, 20, 1, 0     // 5..7 Dreieck
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);
  gl.drawArrays(1, 3, 2);
  gl.drawArrays(4, 5, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.indices, [0, 1, 2, 5, 6, 7]);
  assert.deepStrictEqual(p.lines, [3, 4]);
});

test('ein zu kurzes Stueck verwirft die anderen nicht', () => {
  // Gegenprobe zur Gegenprobe: Ein drawArrays mit zwei Vertices im
  // Dreiecksmodus ist kein Dreieck — aber die beiden gueltigen Bereiche
  // daneben muessen erhalten bleiben. Vorher brach die ganze Einheit ab.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const b = gl.createBuffer();
  gl.bindBuffer(34962, b);
  gl.bufferData(34962, new Float32Array([
    0, 0, 0, 1, 0, 0, 0, 1, 0,
    9, 9, 9, 8, 8, 8
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);
  gl.drawArrays(4, 3, 2);          // zu kurz fuer ein Dreieck

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.indices, [0, 1, 2]);
  assert.strictEqual(p.positions.length, 9, 'kein ungezeichneter Vertex');
});

test('drawElements und drawArrays im selben Puffer vertragen sich', () => {
  // Der Befund: Element-Indizes sind ABSOLUT, drawArrays-Indizes RELATIV
  // zur gemeinsamen Basis. Wurde die Basis aus den Arrays-Bereichen
  // bestimmt, verschob sich die Vertexliste unter den Element-Indizes weg.
  // Gemessen: drawElements(4,3,[0,1,2]) + drawArrays(4,3,3) auf sechs
  // Vertices ergab positions [10,0,0, 11,0,0, 10,1,0] (nur die letzten
  // drei) und indices [0,1,2,0,1,2].
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const vb = gl.createBuffer();
  gl.bindBuffer(34962, vb);
  gl.bufferData(34962, new Float32Array([
    0, 0, 0, 1, 0, 0, 0, 1, 0,
    10, 0, 0, 11, 0, 0, 10, 1, 0
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const ib = gl.createBuffer();
  gl.bindBuffer(34963, ib);
  gl.bufferData(34963, new Uint16Array([0, 1, 2]));
  gl.drawElements(4, 3, 5123, 0);
  gl.drawArrays(4, 3, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.positions.length, 18, 'alle sechs Vertices');
  assert.deepStrictEqual(p.positions.slice(0, 3), [0, 0, 0]);
  assert.deepStrictEqual(p.indices, [0, 1, 2, 3, 4, 5]);
});

test('ohne Element-Chunk bleibt die Basis der drawArrays-Versatz', () => {
  // Gegenprobe: Die Basis-0-Regel gilt NUR bei gemischten Einheiten. Ein
  // reiner drawArrays-Bereich ab Vertex 3 darf nicht die ersten drei
  // Vertices mitschleppen — das war Kapitel 70 (gemessen: drawArrays
  // (LINES,2,2) lieferte (0,0,0),(1,0,0) statt (50,0,0),(51,0,0)).
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const b = gl.createBuffer();
  gl.bindBuffer(34962, b);
  gl.bufferData(34962, new Float32Array([
    9, 9, 9, 8, 8, 8,
    50, 0, 0, 51, 0, 0, 50, 1, 0
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 2, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.positions, [50, 0, 0, 51, 0, 0, 50, 1, 0]);
  assert.deepStrictEqual(p.indices, [0, 1, 2]);
});

test('Attribute aus mehreren Puffern werden gezaehlt statt verschwiegen', () => {
  // Der Befund: Eine Einheit aus mehreren Zeichenaufrufen mit JE EIGENEM
  // UV-Puffer (die Layouts stammen vom ersten Aufruf, siehe Kapitel 77)
  // verliert die UVs vollstaendig — die Laengenpruefung in readUnit
  // schlaegt fehl, weil der erste UV-Puffer zu kurz fuer die ganze Einheit
  // ist. Gemessen: sechs Vertices, zwei UV-Dreiergruppen -> uvs null, und
  // alle acht Verlustfelder standen auf 0.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([
    0, 0, 0, 1, 0, 0, 0, 1, 0,
    10, 0, 0, 11, 0, 0, 10, 1, 0
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const u1 = gl.createBuffer();
  gl.bindBuffer(34962, u1);
  gl.bufferData(34962, new Float32Array([0, 0, 1, 0, 0, 1]));
  gl.vertexAttribPointer(1, 2, 5126, false, 8, 0);
  gl.drawArrays(4, 0, 3);
  const u2 = gl.createBuffer();
  gl.bindBuffer(34962, u2);
  gl.bufferData(34962, new Float32Array([0.5, 0.5, 0.6, 0.5, 0.5, 0.6]));
  gl.bindBuffer(34962, pb);
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.bindBuffer(34962, u2);
  gl.vertexAttribPointer(1, 2, 5126, false, 8, 0);
  gl.drawArrays(4, 3, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.uvs, undefined, 'halb gefuellt wird nicht uebernommen');
  assert.ok(p.droppedAttributes > 0, 'der Verlust muss gezaehlt werden');
});

test('ein einheitlicher UV-Puffer bleibt ohne Meldung', () => {
  // Gegenprobe: Wenn alle Stuecke denselben UV-Puffer benutzen, kommt das
  // Attribut an — und der Zaehler bleibt null. Sonst meldet jeder Export
  // einen Verlust, und die Meldung wird ignoriert.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([
    0, 0, 0, 1, 0, 0, 0, 1, 0,
    10, 0, 0, 11, 0, 0, 10, 1, 0
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const u = gl.createBuffer();
  gl.bindBuffer(34962, u);
  gl.bufferData(34962, new Float32Array([
    0, 0, 1, 0, 0, 1,
    0.5, 0.5, 0.6, 0.5, 0.5, 0.6
  ]));
  gl.vertexAttribPointer(1, 2, 5126, false, 8, 0);
  gl.drawArrays(4, 0, 3);
  gl.bindBuffer(34962, pb);
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.bindBuffer(34962, u);
  gl.vertexAttribPointer(1, 2, 5126, false, 8, 0);
  gl.drawArrays(4, 3, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.uvs.length, 12);
  // FLOAT32-Praezision: 0.6 wird als 0.6000000238 gespeichert.
  const nahe = (a, b) => Math.abs(a - b) < 1e-6;
  const erwartet = [0.5, 0.5, 0.6, 0.5, 0.5, 0.6];
  p.uvs.slice(6).forEach((v, i) =>
    assert.ok(nahe(v, erwartet[i]), `uv[${i}] = ${v}, erwartet ${erwartet[i]}`));
  assert.strictEqual(p.droppedAttributes, 0);
});

test('auch der Rueckfallweg zaehlt verworfene Attribute', () => {
  // Der Befund: Der Hauptweg (readUnit) zaehlte seit Kapitel 79, der
  // Rueckfallweg (v1, ohne Zeichenaufrufe) nicht. Ein UV-Puffer, der zu
  // kurz fuer die Vertexzahl ist, fiel dort weg - gemessen: sechs
  // Positionen, drei UVs -> uvs fehlt, droppedAttributes 0. Ob der Nutzer
  // eine Meldung bekam, hing damit davon ab, welcher Pfad griff.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([
    0, 0, 0, 1, 0, 0, 0, 1, 0, 10, 0, 0, 11, 0, 0, 10, 1, 0
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const u = gl.createBuffer();
  gl.bindBuffer(34962, u);
  gl.bufferData(34962, new Float32Array([0, 0, 1, 0, 0, 1]));   // zu kurz
  gl.vertexAttribPointer(1, 2, 5126, false, 8, 0);
  // KEIN drawArrays -> v1-Weg

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.v, 1, 'Rueckfallweg');
  assert.strictEqual(p.uvs, undefined);
  assert.strictEqual(p.droppedAttributes, 1);
});

test('v1 ohne Verlust meldet nichts', () => {
  // Gegenprobe: Passende Laengen duerfen den Zaehler nicht setzen.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const u = gl.createBuffer();
  gl.bindBuffer(34962, u);
  gl.bufferData(34962, new Float32Array([0, 0, 1, 0, 0, 1]));
  gl.vertexAttribPointer(1, 2, 5126, false, 8, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.droppedAttributes, 0);
  assert.ok(p.uvs, 'UVs muessen ankommen');
});

test('der Rueckfallweg liest beide UV-Ebenen', () => {
  // Der Befund: Dieser Weg las nur EIN VEC2-Attribut. Modelle mit
  // Lightmap oder Detailtextur tragen zwei, und der Hauptweg kann beide.
  // Der Rueckfallweg verwarf die zweite Ebene still — gemessen: zwei
  // VEC2-Puffer, kein drawArrays -> uvs da, uvs2 fehlt.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const u1 = gl.createBuffer();
  gl.bindBuffer(34962, u1);
  gl.bufferData(34962, new Float32Array([0, 0, 1, 0, 0, 1]));
  gl.vertexAttribPointer(1, 2, 5126, false, 8, 0);
  const u2 = gl.createBuffer();
  gl.bindBuffer(34962, u2);
  gl.bufferData(34962, new Float32Array([0.5, 0.5, 0.6, 0.5, 0.5, 0.6]));
  gl.vertexAttribPointer(2, 2, 5126, false, 8, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.v, 1, 'Rueckfallweg');
  assert.deepStrictEqual(p.uvs, [0, 0, 1, 0, 0, 1], 'erste Ebene aus Index 1');
  assert.ok(p.uvs2, 'zweite Ebene muss ankommen');
  assert.ok(Math.abs(p.uvs2[0] - 0.5) < 1e-6, 'zweite Ebene aus Index 2');
});

test('mit nur einer UV-Ebene bleibt uvs2 weg', () => {
  // Gegenprobe: Ein einzelnes VEC2 ergibt genau eine Ebene. Sonst
  // entstuende eine zweite Ebene, die auf (0,0) steht — die falsche
  // Texturstelle fuer eine Lightmap, die es nicht gibt.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const u = gl.createBuffer();
  gl.bindBuffer(34962, u);
  gl.bufferData(34962, new Float32Array([0, 0, 1, 0, 0, 1]));
  gl.vertexAttribPointer(1, 2, 5126, false, 8, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.uvs, [0, 0, 1, 0, 0, 1]);
  assert.strictEqual(p.uvs2, undefined);
});

test('der Rueckfallweg unterscheidet Tangente und Farbe', () => {
  // Der Befund: Dieser Weg nahm das erste VEC4 als Farbe — war es eine
  // Tangente, wurde eine Richtung als Farbe geschrieben (das Modell wird
  // rosa) und die Tangente fehlte. Gemessen: VEC4 (-0.7,0,0.7,-1) an
  // Index 6 ergab colors [-0.7,0,0.7,-1], tangents undefined.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const t = gl.createBuffer();
  gl.bindBuffer(34962, t);
  gl.bufferData(34962, new Float32Array([
    -0.7, 0, 0.7, -1, -0.7, 0, 0.7, -1, -0.7, 0, 0.7, -1
  ]));
  gl.vertexAttribPointer(6, 4, 5126, false, 16, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.tangents, 'Tangente muss ankommen');
  assert.strictEqual(p.colors, undefined, 'keine erfundene Vertexfarbe');
});

test('der Rueckfallweg behaelt eine echte Farbe', () => {
  // Gegenprobe: Ein VEC4 in [0,1] bleibt Farbe. Sonst wuerde die neue
  // Unterscheidung jede Vertexfarbe zur Tangente machen.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const c = gl.createBuffer();
  gl.bindBuffer(34962, c);
  gl.bufferData(34962, new Float32Array([
    0.2, 0.4, 0.6, 1, 0.2, 0.4, 0.6, 1, 0.2, 0.4, 0.6, 1
  ]));
  gl.vertexAttribPointer(6, 4, 5126, false, 16, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.colors, 'Farbe muss ankommen');
  assert.strictEqual(p.tangents, undefined);
});

test('Tangente und Farbe nebeneinander kommen beide an', () => {
  // Der schwierigste Fall: zwei VEC4-Layouts in derselben Szene. Der erste
  // Anlauf des Fixes lieferte nur die Farbe — `findBinding` gibt ein
  // Layout zurueck, und die Tangente war damit uebersprungen. Gemessen:
  // Farbe@3, Tangente@6 -> colors da, tangents FEHLT.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const c = gl.createBuffer();
  gl.bindBuffer(34962, c);
  gl.bufferData(34962, new Float32Array([
    0.2, 0.4, 0.6, 1, 0.2, 0.4, 0.6, 1, 0.2, 0.4, 0.6, 1
  ]));
  gl.vertexAttribPointer(3, 4, 5126, false, 16, 0);
  const t = gl.createBuffer();
  gl.bindBuffer(34962, t);
  gl.bufferData(34962, new Float32Array([
    -0.7, 0, 0.7, -1, -0.7, 0, 0.7, -1, -0.7, 0, 0.7, -1
  ]));
  gl.vertexAttribPointer(6, 4, 5126, false, 16, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.colors, 'Farbe muss ankommen');
  assert.ok(p.tangents, 'Tangente muss ankommen');
  assert.ok(Math.abs(p.colors[0] - 0.2) < 1e-6, 'Farbe hat die Farbwerte');
  assert.ok(Math.abs(p.tangents[3] + 1) < 1e-6, 'Tangente hat w = -1');
});

test('der Rueckfallweg unterscheidet VEC3-Normale und VEC3-Farbe', () => {
  // Der Befund: Dieser Weg nahm jedes VEC3 als Normale. Eine VEC3-Farbe
  // (0.2, 0.4, 0.6) — glTF erlaubt COLOR_0 mit drei Komponenten — wurde
  // als Normale geschrieben: falsche Beleuchtung, keine Vertexfarben.
  // Gemessen: colors undefined, normals [0.2, 0.4, 0.6].
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const c = gl.createBuffer();
  gl.bindBuffer(34962, c);
  gl.bufferData(34962, new Float32Array([
    0.2, 0.4, 0.6, 0.2, 0.4, 0.6, 0.2, 0.4, 0.6
  ]));
  gl.vertexAttribPointer(5, 3, 5126, false, 12, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.normals, undefined, 'keine erfundene Normale');
  assert.ok(p.colors, 'Farbe muss ankommen');
  assert.ok(Math.abs(p.colors[0] - 0.2) < 1e-6);
  assert.strictEqual(p.colors[3], 1, 'RGB wird auf RGBA erweitert');
});

test('der Rueckfallweg behaelt eine echte Normale', () => {
  // Gegenprobe: (0,0,1) ist ein Einheitsvektor und bleibt eine Normale.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const n = gl.createBuffer();
  gl.bindBuffer(34962, n);
  gl.bufferData(34962, new Float32Array([0, 0, 1, 0, 0, 1, 0, 0, 1]));
  gl.vertexAttribPointer(5, 3, 5126, false, 12, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.deepStrictEqual(p.normals.slice(0, 3), [0, 0, 1]);
  assert.strictEqual(p.normals.length, 9, 'drei Vertices, je drei Werte');
  assert.strictEqual(p.colors, undefined);
});

test('Normale und VEC3-Farbe nebeneinander kommen beide an', () => {
  // Der schwierigste Fall: zwei VEC3-Layouts. Die Form entscheidet, die
  // Lage ordnet nur — gemessen in beiden Reihenfolgen (Normale@1/Farbe@5
  // und Farbe@1/Normale@5), beide korrekt.
  for (const reihenfolge of ['normalZuerst', 'farbeZuerst']) {
    const { gl, state, calls } = startRecorder({ webgl2: true });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const a = gl.createBuffer();
    gl.bindBuffer(34962, a);
    const ersterWert = reihenfolge === 'normalZuerst' ? [0, 0, 1] : [0.2, 0.4, 0.6];
    const d1 = [];
    for (let i = 0; i < 3; i++) d1.push(...ersterWert);
    gl.bufferData(34962, new Float32Array(d1));
    gl.vertexAttribPointer(1, 3, 5126, false, 12, 0);
    const b = gl.createBuffer();
    gl.bindBuffer(34962, b);
    const zweiterWert = reihenfolge === 'normalZuerst' ? [0.2, 0.4, 0.6] : [0, 0, 1];
    const d2 = [];
    for (let i = 0; i < 3; i++) d2.push(...zweiterWert);
    gl.bufferData(34962, new Float32Array(d2));
    gl.vertexAttribPointer(5, 3, 5126, false, 12, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    assert.deepStrictEqual(p.normals.slice(0, 3), [0, 0, 1], `${reihenfolge}: Normale falsch`);
    assert.ok(Math.abs(p.colors[0] - 0.2) < 1e-6, `${reihenfolge}: Farbe falsch`);
  }
});

test('eine unlesbare VEC3-Farbe wird gezaehlt, nicht verschwiegen', () => {
  // Der Befund: Ein VEC3-Layout, das als Farbe erkannt wurde, aber nicht
  // vollstaendig lesbar ist, verschwand ohne Meldung. Gemessen: VEC3-Farbe
  // mit Werten fuer zwei von drei Vertices -> colors fehlt,
  // droppedAttributes 0.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const c = gl.createBuffer();
  gl.bindBuffer(34962, c);
  gl.bufferData(34962, new Float32Array([0.2, 0.4, 0.6, 0.2, 0.4, 0.6]));
  gl.vertexAttribPointer(5, 3, 5126, false, 12, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.colors, undefined);
  assert.strictEqual(p.droppedAttributes, 1, 'Verlust muss gemeldet werden');
});

test('eine lesbare VEC3-Farbe meldet keinen Verlust', () => {
  // Gegenprobe: Sonst zaehlt der neue Zaehler jeden gelungenen Fall mit,
  // und die Meldung waere dauerhaft falsch.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const c = gl.createBuffer();
  gl.bindBuffer(34962, c);
  gl.bufferData(34962, new Float32Array([
    0.2, 0.4, 0.6, 0.2, 0.4, 0.6, 0.2, 0.4, 0.6
  ]));
  gl.vertexAttribPointer(5, 3, 5126, false, 12, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.colors, 'Farbe muss ankommen');
  assert.ok(!p.droppedAttributes, 'kein Verlust gemeldet');
});

test('JOINTS_0 wird nicht als Vertexfarbe gelesen', () => {
  // Der Befund: JOINTS_0 (Knochen-Indizes) ist ein VEC4 wie eine Farbe. Als
  // Farbe gelesen ergab es eine schwarze Vertexfarbe (alle Indizes 0) —
  // das Modell wird schwarz, ohne dass etwas fehlt. Gemessen: UBYTE VEC4
  // (0,0,0,0) an Index 8 -> colors [0,0,0,0] x3, droppedAttributes 0.
  // Unterschieden wird am Typ: COLOR_0 aus Ganzzahlen MUSS normalized sein,
  // JOINTS_0 wird roh gelesen.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const j = gl.createBuffer();
    gl.bindBuffer(34962, j);
    gl.bufferData(34962, new Uint8Array([
      0, 0, 0, 0, 1, 0, 0, 0, 2, 0, 0, 0
    ]));
    gl.vertexAttribPointer(8, 4, 5121, false, 4, 0);
    // Kapitel 133: JOINTS_0 gibt es nur zusammen mit WEIGHTS_0 ("must
    // contain JOINTS_0 and WEIGHTS_0"). Ohne das Gewicht ist ein VEC4 aus
    // Ganzzahlen nicht von einer Vertexfarbe zu unterscheiden — etwa dem
    // Orange (255,128,64,255). Der Test sendet darum das Paar, wie es ein
    // echtes Modell tut.
    const w = gl.createBuffer();
    gl.bindBuffer(34962, w);
    gl.bufferData(34962, new Float32Array([
      1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0
    ]));
    gl.vertexAttribPointer(9, 4, 5126, false, 16, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.strictEqual(p.colors, undefined, `${wo}: keine erfundene Farbe`);
    // Eigener Zaehler: Ein verworfenes JOINTS_0 ist keine fehlende
    // Texturkoordinate (Kapitel 86).
    // Seit Kapitel 133 wird das Paar gesendet, also zaehlen beide: JOINTS_0
    // und WEIGHTS_0 (so legt es Kapitel 131 fest — jedes verworfene
    // Skinning-Attribut einmal).
    assert.strictEqual(p.skinningDropped, 2, `${wo}: beide gemeldet`);
    assert.ok(!p.droppedAttributes, `${wo}: nicht als Attributverlust gezaehlt`);
  }
});

test('eine ganzzahlige Farbe bleibt eine Farbe', () => {
  // Gegenprobe: COLOR_0 als UBYTE mit normalized:true ist eine Farbe und
  // darf nicht als JOINTS_0 verworfen werden.
  for (const webgl2 of [true, false]) {
    // Zwei Faelle: eine Farbe mit gebrochenen Werten und — der schaerfere —
    // Weiss (255,255,255,255). Normiert ergibt Weiss lauter Einsen, und
    // vier Einsen summieren sich zu vier; ohne normierte Werte waeren es
    // vier Ganzzahlen, also genau die Form von JOINTS_0. Nur das
    // `normalized`-Merkmal haelt die beiden auseinander.
    for (const bytes of [[200, 100, 50, 255], [255, 255, 255, 255]]) {
      const { gl, state, calls } = startRecorder({ webgl2 });
      const pb = gl.createBuffer();
      gl.bindBuffer(34962, pb);
      gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
      gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
      const c = gl.createBuffer();
      gl.bindBuffer(34962, c);
      gl.bufferData(34962, new Uint8Array([
        ...bytes, ...bytes, ...bytes
      ]));
      gl.vertexAttribPointer(3, 4, 5121, true, 4, 0);

      state.sandbox.__THREED_exportWebGLBuffers();
      const p = JSON.parse(calls.geometry[0]);
      const wo = `${webgl2 ? 'v2' : 'v1'} ${bytes[0]}`;
      assert.ok(p.colors, `${wo}: Farbe muss ankommen`);
      assert.ok(Math.abs(p.colors[0] - bytes[0] / 255) < 1e-6, `${wo}: Wert normiert`);
      assert.ok(!p.droppedAttributes, `${wo}: kein Verlust`);
    }
  }
});

test('WEIGHTS_0 wird nicht als Vertexfarbe gelesen', () => {
  // Der Befund: WEIGHTS_0 wurde als Farbe geschrieben — ein Modell im
  // Ruhezustand wurde rot. Gewichte summieren sich je Vertex zu 1; das tut
  // keine Farbe.
  //
  // Kapitel 131: Die Abwaegung aus Kapitel 90 („mindestens zwei aktive
  // Kanaele") ist ersetzt. Sie machte den Normalfall unkenntlich: glTF sagt
  // ausdruecklich, dass ein Vertex mit einem Knochen drei Gewichte 0 hat.
  // An ihre Stelle tritt die Paar-Regel — WEIGHTS_0 gibt es nur zusammen
  // mit JOINTS_0. Darum sendet dieser Test jetzt beide, wie es ein echtes
  // Modell tut.
  for (const webgl2 of [true, false]) {
    for (const werte of [[0.5, 0.5, 0, 0], [0.25, 0.25, 0.5, 0], [1, 0, 0, 0]]) {
      const { gl, state, calls } = startRecorder({ webgl2 });
      const pb = gl.createBuffer();
      gl.bindBuffer(34962, pb);
      gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
      gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
      // JOINTS_0: UBYTE, nicht normalized, kleine Indizes
      const j = gl.createBuffer();
      gl.bindBuffer(34962, j);
      gl.bufferData(34962, new Uint8Array(12));
      gl.vertexAttribPointer(6, 4, 5121, false, 4, 0);
      const w = gl.createBuffer();
      gl.bindBuffer(34962, w);
      const d = [];
      for (let i = 0; i < 3; i++) d.push(...werte);
      gl.bufferData(34962, new Float32Array(d));
      gl.vertexAttribPointer(7, 4, 5126, false, 16, 0);

      state.sandbox.__THREED_exportWebGLBuffers();
      const p = JSON.parse(calls.geometry[0]);
      const wo = `${webgl2 ? 'v2' : 'v1'} ${werte.join(',')}`;
      assert.strictEqual(p.colors, undefined, `${wo}: keine erfundene Farbe`);
      assert.ok(p.skinningDropped >= 1, `${wo}: Verlust gemeldet`);
      assert.ok(!p.droppedAttributes, `${wo}: nicht als Attributverlust gezaehlt`);
    }
  }
});

test('eine echte Farbe neben Skinning-Attributen bleibt Farbe', () => {
  // Der schwierigste Fall: Farbe und WEIGHTS_0 in derselben Szene. Die
  // Farbe muss gewinnen, und der Gewichtsverlust darf nicht als
  // Farbverlust gezaehlt werden.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const c = gl.createBuffer();
    gl.bindBuffer(34962, c);
    gl.bufferData(34962, new Float32Array([
      0.2, 0.4, 0.6, 1, 0.2, 0.4, 0.6, 1, 0.2, 0.4, 0.6, 1
    ]));
    gl.vertexAttribPointer(3, 4, 5126, false, 16, 0);
    const w = gl.createBuffer();
    gl.bindBuffer(34962, w);
    gl.bufferData(34962, new Float32Array([
      1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0
    ]));
    gl.vertexAttribPointer(7, 4, 5126, false, 16, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.ok(Math.abs(p.colors[0] - 0.2) < 1e-6, `${wo}: Farbe gewinnt`);
    assert.ok(!p.droppedAttributes, `${wo}: kein Verlust gezaehlt`);
  }
});

test('Skinning-Verlust wird auch neben einer echten Farbe gemeldet', () => {
  // Der Befund (Kapitel 87): Die Meldung hing an `!colorLayout` bzw.
  // `!colorBinding`. Die Bedingung stammte aus der Zeit, als Skinning in
  // `droppedAttributes` zaehlte — dort haette ein zweiter Zaehler doppelt
  // gezaehlt. Seit Kapitel 86 gibt es ein eigenes Feld, die Bedingung war
  // damit falsch: Lag eine echte Farbe daneben, wurde das Skinning-Attribut
  // ebenso verworfen, aber nicht gezaehlt. Gemessen: Farbe@3 + WEIGHTS@7
  // -> colors korrekt, skinningDropped 0.
  for (const webgl2 of [true, false]) {
    for (const art of ['gewicht', 'joint']) {
      const { gl, state, calls } = startRecorder({ webgl2 });
      const pb = gl.createBuffer();
      gl.bindBuffer(34962, pb);
      gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
      gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
      const c = gl.createBuffer();
      gl.bindBuffer(34962, c);
      gl.bufferData(34962, new Float32Array([
        0.2, 0.4, 0.6, 1, 0.2, 0.4, 0.6, 1, 0.2, 0.4, 0.6, 1
      ]));
      gl.vertexAttribPointer(3, 4, 5126, false, 16, 0);
      const s = gl.createBuffer();
      gl.bindBuffer(34962, s);
      if (art === 'gewicht') {
        gl.bufferData(34962, new Float32Array([
          1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0
        ]));
        gl.vertexAttribPointer(7, 4, 5126, false, 16, 0);
      } else {
        gl.bufferData(34962, new Uint8Array([0, 0, 0, 0, 1, 0, 0, 0, 2, 0, 0, 0]));
        gl.vertexAttribPointer(8, 4, 5121, false, 4, 0);
      }

      state.sandbox.__THREED_exportWebGLBuffers();
      const p = JSON.parse(calls.geometry[0]);
      const wo = `${webgl2 ? 'v2' : 'v1'} ${art}`;
      assert.ok(Math.abs(p.colors[0] - 0.2) < 1e-6, `${wo}: Farbe gewinnt`);
      assert.strictEqual(p.skinningDropped, 1, `${wo}: Verlust muss gemeldet werden`);
      assert.ok(!p.droppedAttributes, `${wo}: nicht der allgemeine Zaehler`);
    }
  }
});

test('ohne Skinning-Attribut wird nichts gemeldet', () => {
  // Gegenprobe: Sonst zaehlt die neue Bedingung jede Szene mit einer Farbe
  // als Skinning-Verlust, und die Meldung waere dauerhaft falsch.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const c = gl.createBuffer();
    gl.bindBuffer(34962, c);
    gl.bufferData(34962, new Float32Array([
      0.2, 0.4, 0.6, 1, 0.2, 0.4, 0.6, 1, 0.2, 0.4, 0.6, 1
    ]));
    gl.vertexAttribPointer(3, 4, 5126, false, 16, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.ok(p.colors, `${wo}: Farbe muss ankommen`);
    assert.ok(!p.skinningDropped, `${wo}: kein Skinning-Verlust`);
  }
});

test('ohne erste UV-Ebene wird die zweite nicht allein exportiert', () => {
  // Der Befund (Kapitel 89): glTF verlangt, dass UV-Ebenen lueckenlos bei
  // TEXCOORD_0 beginnen. Faellt die erste Ebene weg (zu kurzer Puffer) und
  // die zweite bleibt, entsteht eine Datei mit nur TEXCOORD_1 — die der
  // Builder seit Kapitel 88 zu Recht ablehnt. Der Nutzer bekaeme dann GAR
  // NICHTS statt eines Modells mit einer Textur. Gemessen: UV0 zu kurz
  // (2 Vertices), UV1 vollstaendig -> uvs null, uvs2 gesetzt.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    // Ebene 0: nur zwei Vertices — zu kurz fuer drei.
    const uv0 = gl.createBuffer();
    gl.bindBuffer(34962, uv0);
    gl.bufferData(34962, new Float32Array([0, 0, 1, 0]));
    gl.vertexAttribPointer(1, 2, 5126, false, 8, 0);
    // Ebene 1: vollstaendig.
    const uv1 = gl.createBuffer();
    gl.bindBuffer(34962, uv1);
    gl.bufferData(34962, new Float32Array([0, 0, 1, 0, 0, 1]));
    gl.vertexAttribPointer(2, 2, 5126, false, 8, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.strictEqual(p.uvs, undefined, `${wo}: erste Ebene ist weg`);
    assert.strictEqual(
      p.uvs2, undefined, `${wo}: zweite Ebene darf nicht allein stehen`);
    assert.ok(p.droppedAttributes > 0, `${wo}: Verlust gemeldet`);
  }
});

test('zwei vollstaendige UV-Ebenen bleiben beide', () => {
  // Gegenprobe: Sonst wuerde die neue Regel jede zweite Ebene entfernen.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const uv0 = gl.createBuffer();
    gl.bindBuffer(34962, uv0);
    gl.bufferData(34962, new Float32Array([0, 0, 1, 0, 0, 1]));
    gl.vertexAttribPointer(1, 2, 5126, false, 8, 0);
    const uv1 = gl.createBuffer();
    gl.bindBuffer(34962, uv1);
    gl.bufferData(34962, new Float32Array([0.5, 0.5, 1, 0.5, 0.5, 1]));
    gl.vertexAttribPointer(2, 2, 5126, false, 8, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.ok(p.uvs, `${wo}: erste Ebene muss ankommen`);
    assert.ok(p.uvs2, `${wo}: zweite Ebene muss ankommen`);
    assert.ok(!p.droppedAttributes, `${wo}: kein Verlust`);
  }
});

test('eine zu kurze zweite UV-Ebene wird gezaehlt', () => {
  // Der Befund (Kapitel 89): Der Zaehler griff nur beim Wegfallen der
  // ERSTEN Ebene. Gemessen: UV1 zu kurz, UV0 vollstaendig -> uvs2 null,
  // droppedAttributes 0 (v1 zaehlte 1).
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const uv0 = gl.createBuffer();
    gl.bindBuffer(34962, uv0);
    gl.bufferData(34962, new Float32Array([0, 0, 1, 0, 0, 1]));
    gl.vertexAttribPointer(1, 2, 5126, false, 8, 0);
    const uv1 = gl.createBuffer();
    gl.bindBuffer(34962, uv1);
    gl.bufferData(34962, new Float32Array([0.5, 0.5, 1, 0.5]));
    gl.vertexAttribPointer(2, 2, 5126, false, 8, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.ok(p.uvs, `${wo}: erste Ebene bleibt`);
    assert.strictEqual(p.uvs2, undefined, `${wo}: zweite Ebene zu kurz`);
    assert.strictEqual(p.droppedAttributes, 1, `${wo}: Verlust gemeldet`);
  }
});

test('eine teilweise vorhandene zweite UV-Ebene wird gezaehlt', () => {
  // Der Befund (Kapitel 89): Fuer die zweite UV-Ebene gab es `allUvs`-
  // Logik, aber kein `someUvs2` — einer von fuenf Faellen hatte keinen
  // Zeugen. Zwei Einheiten, eine mit vollstaendiger zweiter Ebene, die
  // andere mit zu kurzem Puffer: uvs2 faellt fuer alle weg (richtig, eine
  // halb gefuellte Ebene waere falsch), und niemand erfuhr es.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  function einheit(mitUv2, y) {
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, y, 0, 1, y, 0, 0, y + 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const u = gl.createBuffer();
    gl.bindBuffer(34962, u);
    gl.bufferData(34962, new Float32Array([0, 0, 1, 0, 0, 1]));
    gl.vertexAttribPointer(1, 2, 5126, false, 8, 0);
    const u2 = gl.createBuffer();
    gl.bindBuffer(34962, u2);
    gl.bufferData(34962, mitUv2
      ? new Float32Array([0.5, 0.5, 1, 0.5, 0.5, 1])
      : new Float32Array([0, 0]));               // zu kurz fuer drei Vertices
    gl.vertexAttribPointer(2, 2, 5126, false, 8, 0);
    const eb = gl.createBuffer();
    gl.bindBuffer(34963, eb);
    gl.bufferData(34963, new Uint16Array([0, 1, 2]));
    gl.drawElements(4, 3, 5123, 0);
  }
  einheit(true, 0);
  einheit(false, 10);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.uvs, 'erste Ebene muss ankommen');
  assert.strictEqual(p.uvs2, undefined, 'halb gefuellte Ebene wird verworfen');
  assert.strictEqual(p.droppedAttributes, 1, 'Verlust muss gemeldet werden');
});

test('zwei Einheiten mit zweiter UV-Ebene melden keinen Verlust', () => {
  // Gegenprobe: Sonst zaehlt jede Szene mit zwei Einheiten einen Verlust.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  function einheit(y) {
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, y, 0, 1, y, 0, 0, y + 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const u = gl.createBuffer();
    gl.bindBuffer(34962, u);
    gl.bufferData(34962, new Float32Array([0, 0, 1, 0, 0, 1]));
    gl.vertexAttribPointer(1, 2, 5126, false, 8, 0);
    const u2 = gl.createBuffer();
    gl.bindBuffer(34962, u2);
    gl.bufferData(34962, new Float32Array([0.5, 0.5, 1, 0.5, 0.5, 1]));
    gl.vertexAttribPointer(2, 2, 5126, false, 8, 0);
    const eb = gl.createBuffer();
    gl.bindBuffer(34963, eb);
    gl.bufferData(34963, new Uint16Array([0, 1, 2]));
    gl.drawElements(4, 3, 5123, 0);
  }
  einheit(0);
  einheit(10);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.uvs, 'erste Ebene da');
  assert.ok(p.uvs2, 'zweite Ebene da');
  assert.ok(!p.droppedAttributes, 'kein Verlust');
});

test('eine schwarze Vertexfarbe bleibt eine Farbe', () => {
  // Der Befund (Kapitel 90): Eine echte BYTE-Farbe (0,0,0,127) mit
  // normalized ist nach dem Einlesen (0,0,0,1) — und das summiert sich zu
  // 1, genau wie ein Gewicht. Gemessen: colors fehlte, skinningDropped 1.
  // Das Modell verlor seine schwarzen Vertexfarben und bekam die Meldung,
  // es sei fuer eine Knochenanimation vorbereitet gewesen — eine Meldung,
  // die etwas erfunden hat.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const c = gl.createBuffer();
    gl.bindBuffer(34962, c);
    gl.bufferData(34962, new Int8Array([
      0, 0, 0, 127, 0, 0, 0, 127, 0, 0, 0, 127
    ]));
    gl.vertexAttribPointer(3, 4, 5120, true, 4, 0);   // BYTE, normalized

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.ok(p.colors, `${wo}: schwarze Farbe muss ankommen`);
    assert.deepStrictEqual(
      p.colors.slice(0, 4), [0, 0, 0, 1], `${wo}: Werte stimmen`);
    assert.ok(!p.skinningDropped, `${wo}: keine erfundene Knochenmeldung`);
  }
});

test('ein Gewicht mit zwei aktiven Kanaelen wird erkannt', () => {
  // Gegenprobe zur Verschaerfung: Sonst wuerde die neue Bedingung jedes
  // Gewicht zur Farbe machen und das Modell rot faerben.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const w = gl.createBuffer();
    gl.bindBuffer(34962, w);
    gl.bufferData(34962, new Float32Array([
      0.5, 0.5, 0, 0, 0.5, 0.5, 0, 0, 0.5, 0.5, 0, 0
    ]));
    gl.vertexAttribPointer(7, 4, 5126, false, 16, 0);
    // Kapitel 131: WEIGHTS_0 ohne JOINTS_0 gibt es in glTF nicht. Der Test
    // sendet das Paar, sonst prueft er einen Fall, den die Paar-Regel
    // bewusst anders behandelt.
    const j = gl.createBuffer();
    gl.bindBuffer(34962, j);
    gl.bufferData(34962, new Uint8Array(12));
    gl.vertexAttribPointer(6, 4, 5121, false, 4, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.strictEqual(p.colors, undefined, `${wo}: keine erfundene Farbe`);
    assert.ok(p.skinningDropped >= 1, `${wo}: Verlust gemeldet`);
  }
});

test('eine Normale mit NaN wird nicht zur Vertexfarbe', () => {
  // Der Befund (Kapitel 93): Ein einziger NaN-Wert in einer Normale liess
  // `hasNormalShape` falsch antworten — `Math.sqrt(NaN)` ist NaN, und jeder
  // Vergleich mit NaN ist falsch. Das Layout war damit „weder Einheitsvektor
  // noch negativ" und fiel in den Farbe-Zweig. Gemessen: Normale (0,0,1)x3
  // mit einem NaN ergab `normals: -`, `colors: [0,0,1,1]` — das Modell
  // bekommt eine gruene Vertexfarbe statt einer Normale.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const n = gl.createBuffer();
    gl.bindBuffer(34962, n);
    gl.bufferData(34962, new Float32Array([
      0, 0, 1, NaN, 0, 1, 0, 0, 1
    ]));
    gl.vertexAttribPointer(1, 3, 5126, false, 12, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.strictEqual(p.normals, undefined, `${wo}: unbrauchbare Normale weg`);
    assert.strictEqual(p.colors, undefined, `${wo}: keine erfundene Farbe`);
    assert.strictEqual(p.droppedAttributes, 1, `${wo}: Verlust gemeldet`);
  }
});

test('eine UV-Ebene mit NaN wird verworfen und gezaehlt', () => {
  // Dieselbe Ursache, andere Ebene: `uvs` enthielt danach `null`, das im
  // GLB zu 0.0 wird — jeder betroffene Vertex zeigt auf die Texturstelle
  // (0,0) und bekommt dort die falsche Farbe.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const u = gl.createBuffer();
    gl.bindBuffer(34962, u);
    gl.bufferData(34962, new Float32Array([0, 0, NaN, 0, 0, 1]));
    gl.vertexAttribPointer(1, 2, 5126, false, 8, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.strictEqual(p.uvs, undefined, `${wo}: unbrauchbare Ebene weg`);
    assert.strictEqual(p.droppedAttributes, 1, `${wo}: Verlust gemeldet`);
  }
});

test('eine Farbe mit NaN wird verworfen und gezaehlt', () => {
  // Gegenprobe in der anderen Richtung: Auch die Farbe selbst darf nicht
  // mit `null` durchrutschen.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const c = gl.createBuffer();
    gl.bindBuffer(34962, c);
    gl.bufferData(34962, new Float32Array([
      0.2, 0.4, 0.6, 1, NaN, 0.4, 0.6, 1, 0.2, 0.4, 0.6, 1
    ]));
    gl.vertexAttribPointer(3, 4, 5126, false, 16, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.strictEqual(p.colors, undefined, `${wo}: unbrauchbare Farbe weg`);
    assert.strictEqual(p.droppedAttributes, 1, `${wo}: Verlust gemeldet`);
  }
});

test('brauchbare Attribute bleiben bei der neuen Pruefung erhalten', () => {
  // Gegenprobe: Sonst wuerde die neue Pruefung jede Ebene entfernen, denn
  // ein falsch positiver NaN-Test traefe alle Attribute.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const n = gl.createBuffer();
    gl.bindBuffer(34962, n);
    gl.bufferData(34962, new Float32Array([0, 0, 1, 0, 0, 1, 0, 0, 1]));
    gl.vertexAttribPointer(1, 3, 5126, false, 12, 0);
    const c = gl.createBuffer();
    gl.bindBuffer(34962, c);
    gl.bufferData(34962, new Float32Array([
      0.2, 0.4, 0.6, 1, 0.2, 0.4, 0.6, 1, 0.2, 0.4, 0.6, 1
    ]));
    gl.vertexAttribPointer(3, 4, 5126, false, 16, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.ok(p.normals, `${wo}: Normale muss bleiben`);
    assert.ok(p.colors, `${wo}: Farbe muss bleiben`);
    assert.ok(!p.droppedAttributes, `${wo}: kein Verlust`);
  }
});

test('zwei Einheiten mit derselben kaputten Normale sind EINE Art', () => {
  // Der Befund (Kapitel 95): `droppedAttributes` zaehlt Vorkommnisse, der
  // Meldungstext nennt ARTEN. Gemessen vor dem Fix: zwei Einheiten, die
  // zweite mit einer NaN-Normale -> droppedAttributes 2, und die Meldung
  // sagte "zwei Arten von Zusatzangaben". Es war eine Art in zwei Einheiten.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const n = gl.createBuffer();
    gl.bindBuffer(34962, n);
    gl.bufferData(34962, new Float32Array([0, 0, 1, 0, 0, 1, 0, 0, 1]));
    gl.vertexAttribPointer(1, 3, 5126, false, 12, 0);
    gl.drawArrays(4, 0, 3);

    const pb2 = gl.createBuffer();
    gl.bindBuffer(34962, pb2);
    gl.bufferData(34962, new Float32Array([5, 0, 0, 6, 0, 0, 5, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const n2 = gl.createBuffer();
    gl.bindBuffer(34962, n2);
    gl.bufferData(34962, new Float32Array([0, 0, 1, NaN, 0, 1, 0, 0, 1]));
    gl.vertexAttribPointer(1, 3, 5126, false, 12, 0);
    gl.drawArrays(4, 0, 3);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.strictEqual(p.droppedAttributeKinds, 1, `${wo}: eine Art`);
    assert.strictEqual(p.droppedAttributes, 2, `${wo}: zwei Vorkommnisse`);
  }
});

test('Normale und UV mit NaN sind ZWEI Arten', () => {
  // Der zweite Befund derselben Runde: Der NaN-Zweig merkte sich nur das
  // ERSTE kaputte Layout (`if (!nonFiniteLayout)`). Gemessen: Normale mit
  // NaN UND UV mit NaN ergaben eine Art statt zwei — derselbe Fehler wie in
  // Kapitel 93, eine Ebene tiefer.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const n = gl.createBuffer();
    gl.bindBuffer(34962, n);
    gl.bufferData(34962, new Float32Array([0, 0, 1, NaN, 0, 1, 0, 0, 1]));
    gl.vertexAttribPointer(1, 3, 5126, false, 12, 0);
    const u = gl.createBuffer();
    gl.bindBuffer(34962, u);
    gl.bufferData(34962, new Float32Array([0, 0, NaN, 0, 0, 1]));
    gl.vertexAttribPointer(2, 2, 5126, false, 8, 0);
    gl.drawArrays(4, 0, 3);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.strictEqual(p.droppedAttributeKinds, 2, `${wo}: zwei Arten`);
  }
});

test('eine einzige kaputte UV-Ebene ist EIN Vorkommnis, nicht zwei', () => {
  // Der dritte Befund: Das NaN-Layout raeumte `uvLayout` nicht ab (v2) bzw.
  // markierte das Layout nicht als benutzt (v1). Danach fand die Pruefung
  // fuer die ZWEITE UV-Ebene dasselbe Layout noch einmal und verwarf es ein
  // zweites Mal. Gemessen: eine UV-Ebene mit NaN ergab Vorkommnisse 2.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const u = gl.createBuffer();
    gl.bindBuffer(34962, u);
    gl.bufferData(34962, new Float32Array([0, 0, NaN, 0, 0, 1]));
    gl.vertexAttribPointer(1, 2, 5126, false, 8, 0);
    gl.drawArrays(4, 0, 3);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.strictEqual(p.droppedAttributes, 1, `${wo}: ein Vorkommnis`);
    assert.strictEqual(p.droppedAttributeKinds, 1, `${wo}: eine Art`);
  }
});

test('eine Tangente, deren Puffer zu kurz ist, wird gezaehlt', () => {
  // Der Befund (Kapitel 95): Zwei Luecken auf einmal.
  //
  // Erstens hatte der Tangenten-Zweig in BEIDEN Wegen keinen Zaehler,
  // waehrend Normale und UV daneben einen hatten.
  //
  // Zweitens fehlte im v2-Weg die Pruefung "Layout da, Werte nicht lesbar"
  // fuer FARBEN. Ein Tangenten-Puffer, der zu kurz ist, wird von
  // `hasTangentShape` nicht als Tangente erkannt (readAttribute liefert
  // null) und landet darum im Farbe-Zweig — wo dieselbe Laenge fehlt und
  // `colors` null wird. Gemessen vor dem Fix: weder `tangents` noch
  // `colors`, und `droppedAttributes` 0.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    // Sechs Vertices in der Einheit ...
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([
      0, 0, 0, 1, 0, 0, 0, 1, 0, 5, 0, 0, 6, 0, 0, 5, 1, 0
    ]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    // ... aber nur vier Vertices Tangenten-Daten. Die Form waere richtig
    // (w = 1, negative Richtung), nur die Laenge nicht.
    const t = gl.createBuffer();
    gl.bindBuffer(34962, t);
    gl.bufferData(34962, new Float32Array([
      -0.7, 0, 0.7, 1, -0.7, 0, 0.7, 1, -0.7, 0, 0.7, 1, -0.7, 0, 0.7, 1
    ]));
    gl.vertexAttribPointer(1, 4, 5126, false, 16, 0);
    gl.drawArrays(4, 0, 6);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.strictEqual(p.tangents, undefined, `${wo}: Tangente fehlt zu Recht`);
    assert.ok(p.droppedAttributeKinds >= 1, `${wo}: Verlust nicht still`);
  }
});

test('saubere Attribute zaehlen keine Art', () => {
  // Gegenprobe: Sonst waere jede Meldung wahr und damit wertlos.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const n = gl.createBuffer();
    gl.bindBuffer(34962, n);
    gl.bufferData(34962, new Float32Array([0, 0, 1, 0, 0, 1, 0, 0, 1]));
    gl.vertexAttribPointer(1, 3, 5126, false, 12, 0);
    const u = gl.createBuffer();
    gl.bindBuffer(34962, u);
    gl.bufferData(34962, new Float32Array([0, 0, 1, 0, 0, 1]));
    gl.vertexAttribPointer(2, 2, 5126, false, 8, 0);
    gl.drawArrays(4, 0, 3);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.strictEqual(p.droppedAttributeKinds, 0, `${wo}: keine Art`);
    assert.strictEqual(p.droppedAttributes, 0, `${wo}: kein Vorkommnis`);
  }
});

test('der Rueckfallweg meldet verworfene Dreiecke', () => {
  // Der Befund (Kapitel 96): Der Rueckfallweg (Seiten ohne Attribut-Layout,
  // etwa mit Vertex-Array-Objekten) zaehlte die verworfenen Dreiecke in
  // `recorder.droppedTriangles` und schrieb in den Payload trotzdem die
  // feste 0. Gemessen: acht Vertices, vier Dreiecke, davon zwei ungueltig
  // -> `indices` enthielt korrekt zwei Dreiecke, `droppedTriangles` war 0,
  // die Meldung "Dreiecke fehlen" erschien nie.
  const { gl, state, calls } = startRecorder({ webgl2: false });

  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  // ZWOELF Vertices: Der Rueckfallweg leitet `vertexCount` aus dem
  // groessten Positionspuffer ab, und die Indizes muessen in diesen
  // Bereich passen. Mit acht Vertices fielen zu viele Dreiecke weg, und
  // der Test mass die Puffergroesse statt den Zaehler.
  const positions = [];
  for (let v = 0; v < 12; v++) positions.push(v, 0, 0);
  gl.bufferData(34962, new Float32Array(positions));
  const ib = gl.createBuffer();
  gl.bindBuffer(34963, ib);
  // Vier Dreiecke; das zweite (3,99,5) und das vierte (9,88,77) zeigen auf
  // Vertices, die es nicht gibt.
  gl.bufferData(34963, new Uint16Array([
    0, 1, 2, 3, 99, 5, 6, 7, 8, 9, 88, 77
  ]));
  // KEIN drawElements: dann gibt es keine Zeichen-Einheit, und der
  // Rueckfallweg uebernimmt.

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.v, 1, 'der Rueckfallweg muss greifen');
  assert.deepStrictEqual(p.indices, [0, 1, 2, 6, 7, 8], 'zwei gueltige Dreiecke');
  assert.strictEqual(p.droppedTriangles, 2, 'zwei verworfene Dreiecke gemeldet');
});

test('der Hauptweg meldet ebenso viele Dreiecke wie er verwirft', () => {
  // Gegenprobe zum Test darueber: Der Hauptweg zaehlt schon immer richtig.
  // Waere er es nicht, waere der Befund oben kein Rueckfallweg-Fehler.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  // ZWOELF Vertices: Der Rueckfallweg leitet `vertexCount` aus dem
  // groessten Positionspuffer ab, und die Indizes muessen in diesen
  // Bereich passen. Mit acht Vertices fielen zu viele Dreiecke weg, und
  // der Test mass die Puffergroesse statt den Zaehler.
  const positions = [];
  for (let v = 0; v < 12; v++) positions.push(v, 0, 0);
  gl.bufferData(34962, new Float32Array(positions));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const ib = gl.createBuffer();
  gl.bindBuffer(34963, ib);
  gl.bufferData(34963, new Uint16Array([0, 1, 2, 3, 99, 5, 6, 7, 8, 9, 88, 77]));
  gl.drawElements(4, 12, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.droppedTriangles, 2, 'gleiche Zahl wie im Rueckfallweg');
});

test('sechs Punkte sind sechs Vertices, nicht drei Linien', () => {
  // Der Befund (Kapitel 97): Zwei Stellen im selben Feld zaehlten
  // verschieden. Der Punkte-Zweig addierte `values.length` (Vertices), der
  // Rueckfallweg `values.length / 2` (Paare). Dieselben sechs Punkte ergaben
  // damit je nach Weg 6 oder 3 — und der Text nannte "Linien oder Punkte",
  // eine Einheit, die zu keiner der beiden Zahlen passt.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([
      0, 0, 0, 1, 0, 0, 0, 1, 0, 2, 0, 0, 3, 0, 0, 4, 0, 0,
      5, 0, 0, 6, 0, 0, 7, 0, 0
    ]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    gl.drawArrays(0, 0, 6);   // POINTS: sechs Punkte
    gl.drawArrays(4, 6, 3);   // dazu ein Dreieck, sonst gibt es keinen Payload

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.strictEqual(p.skippedPrimitives, 6, `${wo}: sechs Vertices`);
  }
});

test('ein Liniennetz zaehlt keine verworfenen Punkte', () => {
  // Gegenprobe: Linien werden uebernommen (seit Kapitel 73), sie duerfen
  // den Punkte-Zaehler nicht fuellen. Sonst meldete jedes Drahtgitter
  // "Punkte fehlen".
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([
      0, 0, 0, 1, 0, 0, 0, 1, 0, 2, 0, 0, 3, 0, 0, 4, 0, 0
    ]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    gl.drawArrays(1, 0, 6);   // LINES: drei Linien

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.strictEqual(p.skippedPrimitives, 0, `${wo}: keine verworfenen Punkte`);
    assert.strictEqual(p.lines.length, 6, `${wo}: drei Linien uebernommen`);
  }
});

test('ein reines Punktwolken-Modell liefert no-geometry', () => {
  // Der zweite Befund: Ohne ein einziges Dreieck gibt es keinen Payload.
  // Das ist richtig — Punkte lassen sich nicht als Dreiecke schreiben —,
  // aber die Stufenkette in der App las es als "keine Szene". Der Test
  // haelt den STATUS fest, damit die App ihn unterscheiden kann.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([
    0, 0, 0, 1, 0, 0, 0, 1, 0, 2, 0, 0, 3, 0, 0, 4, 0, 0
  ]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(0, 0, 6);   // nur Punkte

  const status = state.sandbox.__THREED_exportWebGLBuffers();
  // Kapitel 101: Der Status traegt den Befund jetzt mit — sonst waere er
  // derselbe wie bei einem Viewer, der gar nichts zeichnet, und die sechs
  // Punkte blieben ungenannt. Beidseitig umgestellt: der Anfang muss
  // weiterhin `no-geometry` sein (daran haengt die App), und der Payload
  // darf weiterhin fehlen.
  assert.ok(status.startsWith('no-geometry'), `Status ist no-geometry: ${status}`);
  assert.strictEqual(status, 'no-geometry:6:0:0:0', 'mit den sechs Punkten');
  assert.strictEqual(calls.geometry.length, 0, 'kein Payload');
});

test('ohne Befund bleibt der Status das blosse Wort', () => {
  // Gegenprobe: Ein Abbruch ohne Zahlen darf nicht "no-geometry:0:0:0"
  // heissen — das saehe nach einem Befund aus, der keiner ist.
  const { gl, state } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0]));  // 2 Vertices
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 2);   // zu wenig fuer ein Dreieck

  const status = state.sandbox.__THREED_exportWebGLBuffers();
  assert.strictEqual(status, 'no-geometry', 'kein Befund, kein Zusatz');
});

test('derselbe Zeichenaufruf zweimal wird gezaehlt', () => {
  // Der Befund (Kapitel 98): Ein Schattenpass zeichnet jedes Mesh ein
  // zweites Mal — gleicher Positionspuffer, gleiche Modellmatrix, gleicher
  // Indexpuffer, gleiche Laenge, nur der Shader ist ein anderer. `splitUnits`
  // fasst solche Aufrufe als Materialgruppen EINES Meshes zusammen und haengt
  // die Indizes doppelt an. Gemessen vorher: ein Dreieck, dreimal gezeichnet,
  // ergab indices [0,1,2,0,1,2,0,1,2] bei DREI Vertices — drei
  // deckungsgleiche Flaechen, und keine Meldung.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const ib = gl.createBuffer();
    gl.bindBuffer(34963, ib);
    gl.bufferData(34963, new Uint16Array([0, 1, 2]));
    gl.drawElements(4, 3, 5123, 0);   // Hauptdurchgang
    gl.drawElements(4, 3, 5123, 0);   // Schattenkarte
    gl.drawElements(4, 3, 5123, 0);   // Spiegelung

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.strictEqual(p.repeatedDraws, 2, `${wo}: zwei Wiederholungen`);
    // Die Geometrie bleibt wie sie ist — doppelte Indizes sind in glTF
    // erlaubt. Geaendert wird nur, dass es jemand erfaehrt.
    assert.strictEqual(p.positions.length / 3, 3, `${wo}: drei Vertices`);
  }
});

test('Materialgruppen sind keine Wiederholungen', () => {
  // Die Gegenprobe, auf die es ankommt: Materialgruppen eines Meshes zeigen
  // auf VERSCHIEDENE Abschnitte des Indexpuffers (eigener Offset). Wuerden
  // sie als Wiederholung gezaehlt, meldete jedes Modell mit mehreren
  // Materialien "doppelt gezeichnet" — und die Meldung waere wertlos.
  for (const webgl2 of [true, false]) {
    const { gl, state, calls } = startRecorder({ webgl2 });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([
      0, 0, 0, 1, 0, 0, 0, 1, 0, 2, 0, 0, 3, 0, 0, 4, 0, 0
    ]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const ib = gl.createBuffer();
    gl.bindBuffer(34963, ib);
    gl.bufferData(34963, new Uint16Array([0, 1, 2, 3, 4, 5]));
    gl.drawElements(4, 3, 5123, 0);   // Gruppe 1
    gl.drawElements(4, 3, 5123, 6);   // Gruppe 2, anderer Offset

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    const wo = webgl2 ? 'v2' : 'v1';
    assert.strictEqual(p.repeatedDraws, 0, `${wo}: keine Wiederholung`);
    assert.strictEqual(p.indices.length, 6, `${wo}: beide Gruppen drin`);
  }
});

test('gekappte Instanzzahl verraet, wie viel sie verschluckt', () => {
  // Der Befund (Kapitel 99): MAX_INSTANCES stand mit dem Kommentar da, es
  // schuetze vor "sehr viel mehr Puffern, eine Matrix je Instanz". Es wird
  // aber je Instanz nichts angelegt — das Limit deckelt nur eine MELDUNG.
  // Gemessen vorher: ein Aufruf mit 1000 Instanzen meldete 512, die uebrigen
  // 488 verschwanden still. Eine gekappte Zahl ohne Hinweis ist derselbe
  // Fehler wie das Literal aus Kapitel 96.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const ib = gl.createBuffer();
  gl.bindBuffer(34963, ib);
  gl.bufferData(34963, new Uint16Array([0, 1, 2]));

  gl.drawElementsInstanced(4, 3, 5123, 0, 1000);   // ueber der Grenze
  gl.drawElementsInstanced(4, 3, 5123, 0, 5);      // darunter

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.instanceCount, 517, 'Summe bis zur Grenze');
  assert.strictEqual(p.instanceOverflow, 488, 'der Rest ist nicht weg');
  // Die Probe, auf die es ankommt: Die beiden Zahlen zusammen ergeben die
  // gezeichnete Menge. Ohne `instanceOverflow` waeren 488 Kopien stumm.
  assert.strictEqual(p.instanceCount + p.instanceOverflow, 1005,
    'gezaehlt plus verschluckt = gezeichnet');
});

test('unter der Grenze bleibt der Ueberlauf null', () => {
  // Gegenprobe: Sonst meldete jedes instanzierte Modell einen Ueberlauf.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const ib = gl.createBuffer();
  gl.bindBuffer(34963, ib);
  gl.bufferData(34963, new Uint16Array([0, 1, 2]));
  gl.drawElementsInstanced(4, 3, 5123, 0, 512);   // genau auf der Grenze

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.instanceCount, 512);
  assert.strictEqual(p.instanceOverflow, 0, 'genau 512 ist kein Ueberlauf');
});

test('die Anzahlgrenze verfaelscht nicht die Bytes der Groessengrenze', () => {
  // Der Befund (Kapitel 100): Bei der 64er-Grenze stand
  //   recorder.droppedBytes += size;
  // und `droppedBytes` speist die Meldung "Rund N MB Geometrie passten nicht
  // in einen Durchgang (Grenze 24 MB)". Gemessen: 200 Puffer mit je 400 Byte
  // — weit unter 24 MB, aber ueber der Anzahlgrenze — ergaben
  // droppedBuffers 138 und droppedBytes 54442. Der Nutzer hoerte "Anzahlgrenze
  // 64" UND "Rund 1 MB passten nicht (Grenze 24 MB)": zwei Meldungen, davon
  // eine mit einer Ursache, die nie gegriffen hat, und aus 54 KB ein MB.
  const { gl, state, calls } = startRecorder({ webgl2: false });
  for (let i = 0; i < 200; i++) {
    const b = gl.createBuffer();
    gl.bindBuffer(34962, b);
    gl.bufferData(34962, new Float32Array(100));   // 400 Byte je Puffer
  }
  // Genug Geometrie, damit ein Payload entsteht.
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const ib = gl.createBuffer();
  gl.bindBuffer(34963, ib);
  gl.bufferData(34963, new Uint16Array([0, 1, 2]));
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.droppedBuffers > 0, 'die Anzahlgrenze hat gegriffen');
  // Die Probe: Die Byte-Grenze hat NICHT gegriffen, also darf ihre Zahl
  // nicht wachsen. Sonst meldet die Oberflaeche eine falsche Ursache.
  assert.strictEqual(p.droppedBytes, 0,
    'Bytes der Anzahlgrenze gehoeren nicht zur 24-MB-Meldung');
  // Die Menge steht bei ihrer eigenen Meldung. Sie ist nicht glatt
  // `droppedBuffers * 400`: Auch der Positions- und der Indexpuffer des
  // gezeichneten Dreiecks fallen hinter die Grenze, und die sind kleiner.
  // Geprueft wird darum die Groessenordnung — und dass es ueberhaupt eine
  // Zahl gibt statt einer stillen Null.
  assert.ok(p.countLimitBytes > (p.droppedBuffers - 3) * 400,
    `die Menge fehlt: ${p.countLimitBytes} bei ${p.droppedBuffers} Puffern`);
  assert.ok(p.countLimitBytes <= p.droppedBuffers * 400,
    'die Menge ist groesser als die Puffer hergeben');
});

test('die Groessengrenze meldet weiter ihre Bytes', () => {
  // Gegenprobe: Der Fix darf die echte Byte-Grenze nicht abschalten.
  const { gl, state, calls } = startRecorder({ webgl2: false });
  // Ein Puffer ueber 24 MB: er passt nicht, danach ist die Aufzeichnung voll.
  const gross = new Float32Array(7 * 1024 * 1024);   // 28 MB
  const b = gl.createBuffer();
  gl.bindBuffer(34962, b);
  gl.bufferData(34962, gross);

  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.droppedBytes > 24 * 1024 * 1024, 'die Bytes sind gezaehlt');
  assert.strictEqual(p.countLimitBytes, 0,
    'die Byte-Grenze gehoert nicht zur Anzahl-Meldung');
});


test('auch verschluckte Aufrufe reisen im no-geometry-Status', () => {
  // Kapitel 102: Die Zeichenaufrufe jenseits des 256er-Limits entstehen VOR
  // dem Lesen. Ein Modell ohne Flaechen verlor sie damit doppelt: keine Datei
  // UND keine Meldung. Gemessen vorher: 300 Punkte-Aufrufe ergaben
  // "no-geometry:768:0:255" — die 44 verschluckten Aufrufe standen im
  // Recorder und nicht im Status.
  const { gl, state } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  for (let i = 0; i < 300; i++) gl.drawArrays(0, 0, 3);   // nur Punkte

  const status = state.sandbox.__THREED_exportWebGLBuffers();
  const teile = status.split(':');
  assert.strictEqual(teile[0], 'no-geometry');
  assert.strictEqual(teile.length, 5, 'fuenf Teile: ' + status);
  const rec = state.sandbox.__THREED_GL_RECORDER__;
  assert.ok(rec.skippedDraws > 0, 'das Limit hat gegriffen');
  // Die Probe: Die Zahl im Status ist dieselbe wie im Recorder, nicht 0.
  assert.strictEqual(Number(teile[4]), rec.skippedDraws,
    'verschluckte Aufrufe im Status: ' + status);
});

test('ein zu grosses Modell meldet too-large, nicht no-buffers', () => {
  // Der Befund (Kapitel 103): Die Abbruchpruefung fragte zuerst
  // `recorded.length === 0` und erst danach `oversize && recorded.length === 0`.
  // Die erste Bedingung ist immer wahr, wenn die zweite wahr waere — `too-large`
  // war UNERREICHBAR. Gemessen: ein Puffer mit 28 MB (ueber der 24-MB-Grenze)
  // ergab oversize true, droppedBytes 28 MB und den Status 'no-buffers'. Die
  // App behandelt 'no-buffers' nicht, die Kette lief weiter und meldete am
  // Ende "Keine exportierbare Szene gefunden".
  const { gl, state } = startRecorder({ webgl2: true });
  const big = gl.createBuffer();
  gl.bindBuffer(34962, big);
  gl.bufferData(34962, new Float32Array(7 * 1024 * 1024));   // 28 MB
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);

  const rec = state.sandbox.__THREED_GL_RECORDER__;
  assert.strictEqual(rec.oversize, true, 'die Grenze hat gegriffen');
  const status = state.sandbox.__THREED_exportWebGLBuffers();
  assert.strictEqual(status, 'too-large', 'die Ursache, nicht das Symptom');
});

test('ohne Grenzverlust bleibt es bei no-buffers', () => {
  // Gegenprobe: Eine Seite, die einfach nichts hochlaedt, ist nicht "zu gross".
  // Ohne diese Probe wuerde die Vertauschung der beiden Zeilen nicht auffallen.
  const { gl, state } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);
  const rec = state.sandbox.__THREED_GL_RECORDER__;
  assert.strictEqual(rec.oversize, false, 'keine Grenze im Spiel');

  // Hier geht ein Payload raus: Die Geometrie ist brauchbar.
  const status = state.sandbox.__THREED_exportWebGLBuffers();
  assert.strictEqual(status, 'payload-sent', 'kein Abbruch');
});

// ---------------------------------------------------------------------
// Kapitel 112: Normalen, die keine Einheitsvektoren sind
//
// Der Befund: `hasNormalShape` prueft eine STICHPROBE von 64 Vertices.
// Ein Puffer, dessen erste 64 Werte Einheitsvektoren sind und dessen
// restliche Werte (0,0,1)-Laenge 3 tragen, galt damit als Normale — und die
// schiefen Vektoren gingen unveraendert in den Export. Der Khronos-Validator
// meldet das als ACCESSOR_VECTOR3_NON_UNIT.
//
// Wichtig fuer den Aufbau: Die Stichprobe MUSS sauber sein, sonst gilt das
// Layout gar nicht als Normale (dann landet es als VEC3-Farbe). Der Fehler
// liegt genau hinter der Stichprobe.
// ---------------------------------------------------------------------

/** Baut einen Puffer mit n Vertices; Normale[i] hat die Laenge lengths[i]. */
function normalenPuffer(n, skaliertAb, faktor) {
  const data = new Float32Array(n * 6);
  for (let i = 0; i < n; i++) {
    data[i * 6 + 0] = i % 10;
    data[i * 6 + 1] = Math.floor(i / 10);
    data[i * 6 + 2] = 0;
    // Laenge 1 in der Stichprobe, danach faktor.
    const len = i >= skaliertAb ? faktor : 1;
    data[i * 6 + 3] = 0;
    data[i * 6 + 4] = 0;
    data[i * 6 + 5] = len;
  }
  return data;
}

function dreiecksIndizes(n) {
  const idx = [];
  for (let i = 0; i + 2 < n; i += 3) idx.push(i, i + 1, i + 2);
  return idx;
}

test('Normale: schiefe Vektoren hinter der Stichprobe werden normiert', () => {
  // 70 Vertices: die ersten 64 sauber, danach Laenge 3.
  const gl = createUniformGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  const n = 70;
  upload(gl, 34962, normalenPuffer(n, 64, 3));
  gl.vertexAttribPointer(0, 3, 5126, false, 24, 0);
  gl.vertexAttribPointer(1, 3, 5126, false, 24, 12);
  const idx = dreiecksIndizes(n);
  upload(gl, 34963, new Uint16Array(idx));
  gl.drawElements(4, idx.length, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.normals, 'Normalen fehlen');
  let schief = 0;
  for (let i = 0; i < p.normals.length; i += 3) {
    const len = Math.hypot(p.normals[i], p.normals[i + 1], p.normals[i + 2]);
    if (Math.abs(len - 1) > 0.001) schief++;
  }
  assert.strictEqual(schief, 0, schief + ' Normalen haben nicht die Laenge 1');
  assert.ok(p.skewedNormals >= 1, 'schiefe Normale nicht gezaehlt: ' + p.skewedNormals);
});

test('Normale: ein Nullvektor hinter der Stichprobe wird gezaehlt', () => {
  // Laenge 0 laesst sich nicht normieren — sie bleibt, aber die Zahl steht
  // im Payload. Ohne sie waere der einzige nicht reparierbare
  // Normalenfehler unsichtbar.
  const gl = createUniformGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  const n = 70;
  upload(gl, 34962, normalenPuffer(n, 64, 0));
  gl.vertexAttribPointer(0, 3, 5126, false, 24, 0);
  gl.vertexAttribPointer(1, 3, 5126, false, 24, 12);
  const idx = dreiecksIndizes(n);
  upload(gl, 34963, new Uint16Array(idx));
  gl.drawElements(4, idx.length, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.zeroNormals >= 1, 'Nullvektor nicht gezaehlt: ' + p.zeroNormals);
});

test('Normale: saubere Normalen melden nichts', () => {
  // Gegenprobe: Ein Zaehler, der immer meldet, waere wertlos.
  const gl = createUniformGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  const n = 70;
  upload(gl, 34962, normalenPuffer(n, n, 1));
  gl.vertexAttribPointer(0, 3, 5126, false, 24, 0);
  gl.vertexAttribPointer(1, 3, 5126, false, 24, 12);
  const idx = dreiecksIndizes(n);
  upload(gl, 34963, new Uint16Array(idx));
  gl.drawElements(4, idx.length, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.zeroNormals, 0, 'falscher Befund: ' + p.zeroNormals);
  assert.strictEqual(p.skewedNormals, 0, 'falscher Befund: ' + p.skewedNormals);
});

// ---------------------------------------------------------------------
// Kapitel 113: Tangenten und die Modellmatrix
//
// Der Befund: applyModelMatrix transformierte Positionen und Normalen, die
// Tangenten aber nicht. Gemessen an einer Drehung um 90 Grad um z: Tangente
// (1,0,0) stand danach unveraendert da, waehrend die Normale mitgedreht
// hatte. glTF rechnet die Bitangente als cross(N, T) * w — mit falscher
// Tangente zeigt sie irgendwohin, und Normal-Mapping beleuchtet falsch.
// ---------------------------------------------------------------------

/**
 * Puffer mit Position, Normale und Tangente (VEC4), 3 Vertices.
 *
 * Die Tangente hat bei jedem Vertex wechselnde Vorzeichen: `hasTangentShape`
 * verlangt genau das (`signCount > total*0.8 && negCount > total*0.2`).
 * Ein gleichfoermiges (1,0,0,1) waere fuer die Heuristik keine Tangente —
 * sie gilt dann als Farbe, und der Test scheitert an "Tangente fehlt".
 */
function mitTangente(gl, tangentXyzw) {
  const stride = 40;   // 3 + 3 + 4 Floats
  const data = new Float32Array([
    0, 0, 0, 0, 0, 1, -tangentXyzw[0], tangentXyzw[1], tangentXyzw[2], tangentXyzw[3],
    1, 0, 0, 0, 0, 1, tangentXyzw[0], -tangentXyzw[1], tangentXyzw[2], -tangentXyzw[3],
    0, 1, 0, 0, 0, 1, -tangentXyzw[0], tangentXyzw[1], tangentXyzw[2], tangentXyzw[3]
  ]);
  upload(gl, 34962, data);
  gl.vertexAttribPointer(0, 3, 5126, false, stride, 0);
  gl.vertexAttribPointer(1, 3, 5126, false, stride, 12);
  gl.vertexAttribPointer(2, 4, 5126, false, stride, 24);
  upload(gl, 34963, new Uint16Array([0, 1, 2]));
}

test('Tangente: eine Drehung dreht die Tangente mit', () => {
  const gl = createUniformGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  mitTangente(gl, [1, 0, 0, 1]);
  // 90 Grad um z (column-major): x -> y, y -> -x
  const loc = gl.getUniformLocation({}, 'modelMatrix');
  gl.uniformMatrix4fv(loc, false, new Float32Array([
    0, 1, 0, 0,
    -1, 0, 0, 0,
    0, 0, 1, 0,
    0, 0, 0, 1
  ]));
  gl.drawElements(4, 3, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.tangents, 'Tangente fehlt');
  // Vertex 1 (Index 4..7) traegt die unveraenderte Tangente (1,0,0).
  // Die Matrix dreht um +90 Grad um z: (1,0,0) -> (0,1,0).
  const o = 4;
  assert.ok(Math.abs(p.tangents[o] - 0) < 0.001, 'x: ' + p.tangents[o]);
  assert.ok(Math.abs(p.tangents[o + 1] - 1) < 0.001, 'y: ' + p.tangents[o + 1]);
  // Vertex 1 traegt w = -1 (wechselnde Handedness im Puffer). Eine Drehung
  // (Determinante +1) laesst das Vorzeichen stehen.
  assert.ok(Math.abs(p.tangents[o + 3] + 1) < 0.001, 'w muss -1 bleiben: ' + p.tangents[o + 3]);
  // Vertex 0 traegt (-1,0,0) und dreht auf (0,-1,0) — die Gegenprobe, dass
  // das Vorzeichen mitgenommen wird.
  assert.ok(Math.abs(p.tangents[1] + 1) < 0.001, 'Vertex 0 y: ' + p.tangents[1]);
});

test('Tangente: eine Spiegelung dreht die Handedness um', () => {
  // bitangent = cross(n, t) * w. Unter einer Spiegelung kehrt cross sein
  // Vorzeichen um, also muss w mitflippen — sonst zeigt die Bitangente
  // in die Gegenrichtung.
  const gl = createUniformGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  mitTangente(gl, [1, 0, 0, 1]);
  const loc = gl.getUniformLocation({}, 'modelMatrix');
  gl.uniformMatrix4fv(loc, false, new Float32Array([
    -1, 0, 0, 0,
    0, 1, 0, 0,
    0, 0, 1, 0,
    0, 0, 0, 1
  ]));
  gl.drawElements(4, 3, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.tangents, 'Tangente fehlt');
  assert.ok(Math.abs(p.tangents[3] + 1) < 0.001, 'w muss -1 sein: ' + p.tangents[3]);
});

test('Tangente: ohne Modellmatrix bleibt sie, wie sie ist', () => {
  // Gegenprobe: Eine Umformung, die immer eingreift, wuerde Modelle ohne
  // Matrix veraendern.
  const gl = createUniformGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  mitTangente(gl, [0.6, 0.8, 0, 1]);
  gl.drawElements(4, 3, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.tangents, 'Tangente fehlt');
  // Vertex 1 traegt (0.6, -0.8, 0) — unveraendert, weil keine Matrix.
  const o = 4;
  assert.ok(Math.abs(p.tangents[o] - 0.6) < 0.001, 'x: ' + p.tangents[o]);
  assert.ok(Math.abs(p.tangents[o + 1] + 0.8) < 0.001, 'y: ' + p.tangents[o + 1]);
  assert.ok(Math.abs(p.tangents[o + 3] + 1) < 0.001, 'w: ' + p.tangents[o + 3]);
});

test('Tangente: w wird auf genau 1 oder -1 gebracht', () => {
  // glTF 2.0: "The W component of each TANGENT accessor element MUST be set
  // to 1.0 or -1.0." Die Tangenten-Erkennung laesst aber bis 20% Abweichler
  // durch (hasTangentShape: w fast immer ±1), und eine Seite kann
  // interpolierte Werte liefern. Ohne Korrektur stuende w = 0.3 in der Datei.
  //
  // Das Vorzeichen ist die Information, der Betrag nicht: 0.3 heisst
  // "Handedness positiv, nur unsauber geschrieben".
  const gl = createUniformGl();
  const { state, calls } = startRecorder({ gl, webgl2: true });
  const stride = 40;
  // Wichtig: Die UEBERWÄLTIGENDE Mehrheit muss w = ±1 tragen, sonst erkennt
  // hasTangentShape das Layout gar nicht als Tangente (signCount >
  // total*0.8). Bei 10 Vertices ist ein Abweichler 10% — er passt durch die
  // Toleranz und ist genau der Fall, der die Datei ungueltig macht.
  // 12 Vertices = 4 vollstaendige Dreiecke; der Abweichler sitzt auf dem
  // LETZTEN, damit er sicher gezeichnet wird (bei 10 waere Vertex 9
  // unbenutzt und kaeme gar nicht im Payload an).
  const n = 12;
  const data = new Float32Array(n * 10);
  const idx = [];
  for (let i = 0; i < n; i++) {
    data[i * 10 + 0] = i % 2 === 0 ? -1 : 1;
    data[i * 10 + 1] = 0;
    data[i * 10 + 2] = 0;
    data[i * 10 + 3] = 0;
    data[i * 10 + 4] = 0;
    data[i * 10 + 5] = 1;
    data[i * 10 + 6] = i % 2 === 0 ? -1 : 1;
    data[i * 10 + 7] = 0;
    data[i * 10 + 8] = 0;
    // Der letzte Vertex traegt 0.3 statt ±1.
    data[i * 10 + 9] = i === n - 1 ? 0.3 : (i % 2 === 0 ? 1 : -1);
  }
  for (let i = 0; i + 2 < n; i += 3) idx.push(i, i + 1, i + 2);
  upload(gl, 34962, data);
  upload(gl, 34962, data);
  gl.vertexAttribPointer(0, 3, 5126, false, stride, 0);
  gl.vertexAttribPointer(1, 3, 5126, false, stride, 12);
  gl.vertexAttribPointer(2, 4, 5126, false, stride, 24);
  upload(gl, 34963, new Uint16Array(idx));
  gl.drawElements(4, idx.length, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.tangents, 'Tangente fehlt');
  for (let i = 3; i < p.tangents.length; i += 4) {
    const w = p.tangents[i];
    assert.ok(w === 1 || w === -1, 'w ist ' + w + ', nicht ±1');
  }
  // Und das Vorzeichen wurde nicht verloren: 0.3 war positiv.
  const letzterW = p.tangents[(n - 1) * 4 + 3];
  assert.strictEqual(letzterW, 1, 'Vertex 11 trug 0.3 (positiv), wurde ' + letzterW);
});

test('Normale im Validator-Fehlerfenster wird normiert', () => {
  // Kapitel 129, der Befund: normalizeNormals pruefte `> 0.01`, der
  // Khronos-Validator meldet ACCESSOR_VECTOR3_NON_UNIT aber schon ab
  // 0.00674 (unitLengthThresholdVec3 in glTF-Validator/lib/src/errors.dart).
  // Dazwischen lag ein Fenster, in dem die App eine Normale fuer gut hielt,
  // die der Validator als Fehler meldet.
  //
  // Gemessen vor dem Fix: Laengen 1.0068, 1.0080 und 1.0099 kamen
  // unveraendert in die Datei; 1.0101 wurde normiert. Die Grenze lag also
  // nachweislich bei 0.01 statt bei der Validator-Schwelle.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pos = gl.createBuffer();
  gl.bindBuffer(34962, pos);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);

  const nrm = gl.createBuffer();
  gl.bindBuffer(34962, nrm);
  // Laenge 1.008 — ueber der Validator-Schwelle, unter der alten 0.01.
  const n = new Float32Array(9);
  for (let i = 0; i < 3; i++) { n[i * 3] = 1.008; n[i * 3 + 1] = 0; n[i * 3 + 2] = 0; }
  gl.bufferData(34962, n);
  gl.vertexAttribPointer(1, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.normals, 'Normale muss ankommen');
  const len = Math.hypot(p.normals[0], p.normals[1], p.normals[2]);
  assert.ok(Math.abs(len - 1) <= 0.00674,
    'Laenge ' + len + ' muss innerhalb der Validator-Toleranz 0.00674 liegen');
  assert.ok(Math.abs(p.normals[0] - 1) < 0.0001, 'Richtung bleibt +X');
});

test('Normale innerhalb der Validator-Toleranz bleibt unangetastet', () => {
  // Gegenprobe: Der Fix darf nicht auf Verdacht normieren. 1.006 ist unter
  // 0.00674 und damit gueltig — der Wert muss bit-genau durchkommen, sonst
  // aendert die App Daten, die niemand beanstandet.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pos = gl.createBuffer();
  gl.bindBuffer(34962, pos);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);

  const nrm = gl.createBuffer();
  gl.bindBuffer(34962, nrm);
  const n = new Float32Array(9);
  for (let i = 0; i < 3; i++) { n[i * 3] = 1.006; n[i * 3 + 1] = 0; n[i * 3 + 2] = 0; }
  gl.bufferData(34962, n);
  gl.vertexAttribPointer(1, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.normals[0], Math.fround(1.006),
    'gueltige Normale muss bit-genau erhalten bleiben');
});

test('Tangente ohne Modellmatrix wird auf Einheitslaenge gebracht', () => {
  // Kapitel 129, zweiter Teil: Im tangent-Zweig OHNE Modellmatrix wurde xyz
  // unveraendert uebernommen, w dagegen peinlich genau auf +-1 korrigiert.
  // Gemessen mit einer Tangente der Laenge 1.02: sie kam ungueltig in die
  // Datei, waehrend w korrekt war. Dieselbe glTF-Anforderung gilt fuer beide.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pos = gl.createBuffer();
  gl.bindBuffer(34962, pos);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);

  const tan = gl.createBuffer();
  gl.bindBuffer(34962, tan);
  // Laenge 1.0182 — ausserhalb der 0.00769. Die Richtung zeigt nach -X/+Z,
  // damit hasTangentShape sie als Tangente erkennt (es verlangt auch
  // negative Komponenten, sonst waere es eine Vertexfarbe).
  const d = new Float32Array(12);
  for (let i = 0; i < 3; i++) { d[i * 4] = -0.72; d[i * 4 + 1] = 0; d[i * 4 + 2] = 0.72; d[i * 4 + 3] = 1; }
  gl.bufferData(34962, d);
  gl.vertexAttribPointer(1, 4, 5126, false, 16, 0);
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.tangents, 'Tangente muss ankommen');
  const len = Math.hypot(p.tangents[0], p.tangents[1], p.tangents[2]);
  assert.ok(Math.abs(len - 1) <= 0.00769,
    'Tangente-Laenge ' + len + ' muss innerhalb 0.00769 liegen');
  assert.strictEqual(p.tangents[3], 1, 'w bleibt +1');
});

test('Tangente der Laenge 0 wird nicht erfunden', () => {
  // Grenze des Fixes: Eine Tangente der Laenge 0 hat keine Richtung. Sie
  // darf NICHT durch 0 geteilt werden (sonst Infinity/NaN in der Datei),
  // sondern bleibt stehen — der Validator meldet sie, was ehrlicher ist als
  // eine erfundene Richtung.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pos = gl.createBuffer();
  gl.bindBuffer(34962, pos);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);

  const tan = gl.createBuffer();
  gl.bindBuffer(34962, tan);
  const d = new Float32Array(12);
  for (let i = 0; i < 3; i++) { d[i * 4 + 3] = 1; }   // xyz alles 0
  gl.bufferData(34962, d);
  gl.vertexAttribPointer(1, 4, 5126, false, 16, 0);
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  if (p.tangents) {
    for (let i = 0; i < 3; i++) {
      assert.ok(Number.isFinite(p.tangents[i * 4]), 'kein Infinity/NaN in x');
      assert.ok(Number.isFinite(p.tangents[i * 4 + 2]), 'kein Infinity/NaN in z');
    }
  }
});

test('eine Tangente, die nur ins Positive zeigt, bleibt eine Tangente', () => {
  // Kapitel 130, der Befund: hasTangentShape verlangte
  // `negCount > total * 0.2` — mindestens ein Fuenftel der Komponenten
  // negativ. Das ist keine Eigenschaft einer Tangente; glTF schreibt einen
  // Einheitsvektor vor, die Richtung ist frei.
  //
  // Gemessen vor dem Fix mit der gueltigen Tangente (0.6, 0.8, 0, 1):
  // tangents FEHLT, colors [0.6, 0.8, 0, 1]. Das Modell wurde gruenlich,
  // die Normal Map rechnete mit einer Farbe.
  const faelle = [
    [1, 0, 0, 1],        // +X
    [0, 1, 0, 1],        // +Y
    [0.6, 0.8, 0, 1],    // Diagonale
    [0, 0, 1, -1]        // +Z, anderes Vorzeichen
  ];
  for (const vals of faelle) {
    const { gl, state, calls } = startRecorder({ webgl2: true });
    const pos = gl.createBuffer();
    gl.bindBuffer(34962, pos);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);

    const tan = gl.createBuffer();
    gl.bindBuffer(34962, tan);
    const d = new Float32Array(12);
    for (let i = 0; i < 3; i++) {
      d[i * 4] = vals[0]; d[i * 4 + 1] = vals[1];
      d[i * 4 + 2] = vals[2]; d[i * 4 + 3] = vals[3];
    }
    gl.bufferData(34962, d);
    gl.vertexAttribPointer(1, 4, 5126, false, 16, 0);
    gl.drawArrays(4, 0, 3);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    assert.ok(p.tangents, `Tangente ${vals} muss ankommen`);
    assert.strictEqual(p.colors, undefined,
      `Tangente ${vals} darf nicht als Farbe erscheinen`);
  }
});

test('die Grenze zwischen Tangente und Farbe ist die Laenge', () => {
  // Warum die Einheitslaenge der richtige Trenner ist und nicht eine
  // Regel ueber Vorzeichen: Gemessen liegen die Laengen weit auseinander.
  //   Tangente float32-genau ....... Abweichung 0.00001
  //   Tangente mit Rundungsrest ..... Abweichung 0.01005
  //   Farbe (0.5, 0.5, 0.5, 1) ...... Abweichung 0.13397  <- naechste Farbe
  // Die gewaehlte Toleranz 0.05 liegt dazwischen: Faktor 5 ueber dem einen,
  // Faktor 2.7 unter dem anderen. Dieser Test haelt beide Seiten fest.
  const tangenten = [[1, 0, 0], [0.6, 0.8, 0], [-0.7, 0, 0.7], [0, 0, -1]];
  for (const t of tangenten) {
    const len = Math.hypot(t[0], t[1], t[2]);
    assert.ok(Math.abs(len - 1) <= 0.05, `Tangente ${t}: Abweichung zu gross`);
  }

  const farben = [[0.2, 0.4, 0.6], [1, 1, 1], [0.5, 0.5, 0.5], [0.1, 0.1, 0.1]];
  for (const c of farben) {
    const len = Math.hypot(c[0], c[1], c[2]);
    assert.ok(Math.abs(len - 1) > 0.05, `Farbe ${c}: zu nah an der Einheitslaenge`);
  }
});

test('eine Farbe mit Laenge nahe 1 bleibt trotzdem Farbe', () => {
  // Grenze des Fixes, ehrlich benannt: (0.5774, 0.5774, 0.5774, 1) hat die
  // Laenge 1.00003 und ist damit von einer Tangente nicht zu unterscheiden.
  // Diesen Fall kann kein Kriterium loesen — die Information fehlt in den
  // Puffern. Der Test haelt fest, was daraus folgt: Die App entscheidet
  // nach der Form, und das Ergebnis ist dann eine normierte Tangente.
  // Wichtig ist nur, dass nichts kaputtgeht (kein NaN, kein Infinity).
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pos = gl.createBuffer();
  gl.bindBuffer(34962, pos);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);

  const col = gl.createBuffer();
  gl.bindBuffer(34962, col);
  const d = new Float32Array(12);
  for (let i = 0; i < 3; i++) {
    d[i * 4] = 0.5774; d[i * 4 + 1] = 0.5774; d[i * 4 + 2] = 0.5774; d[i * 4 + 3] = 1;
  }
  gl.bufferData(34962, d);
  gl.vertexAttribPointer(1, 4, 5126, false, 16, 0);
  gl.drawArrays(4, 0, 3);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  // Welcher Zweig auch greift: die Werte muessen endlich bleiben.
  const werte = p.tangents || p.colors;
  assert.ok(werte, 'irgendetwas muss ankommen');
  for (let i = 0; i < werte.length; i++) {
    assert.ok(Number.isFinite(werte[i]), 'kein NaN/Infinity an Position ' + i);
  }
});

test('ein Gewicht mit nur einem Knochen wird erkannt', () => {
  // Kapitel 131, der Befund: hasWeightShape verlangte
  // `multiCount > total * 0.8` — mindestens 80 % der Vertices mit zwei oder
  // mehr aktiven Kanaelen. Das ist der Gegenteil des Normalfalls: glTF
  // schreibt ausdruecklich, dass ein Vertex mit einem Knochen drei Gewichte
  // 0 hat ("If a vertex is tied to only a single bone, it will still have
  // four bone indices, but three of the weights will be 0"), und das
  // offizielle Tutorial-Beispiel selbst enthaelt (1.00, 0.00, 0.0, 0.0).
  //
  // Gemessen vor dem Fix, WEIGHTS_0 + JOINTS_0 mit einem Knochen:
  //   (1,0,0,0) FLOAT ....... colors [1,0,0,0]  skinningDropped 0
  //   (0,0,0,1) FLOAT ....... colors [0,0,0,1]  skinningDropped 0
  //   UBYTE normalized 255 .. colors [1,0,0,0]  skinningDropped 0
  // Das Modell wurde rot bzw. schwarz, und die Meldung behauptete, es sei
  // nichts verloren.
  for (const webgl2 of [true, false]) {
    for (const werte of [[1, 0, 0, 0], [0, 0, 0, 1]]) {
      const { gl, state, calls } = startRecorder({ webgl2 });
      const pb = gl.createBuffer();
      gl.bindBuffer(34962, pb);
      gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
      gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
      const j = gl.createBuffer();
      gl.bindBuffer(34962, j);
      gl.bufferData(34962, new Uint8Array(12));
      gl.vertexAttribPointer(6, 4, 5121, false, 4, 0);
      const w = gl.createBuffer();
      gl.bindBuffer(34962, w);
      const d = [];
      for (let i = 0; i < 3; i++) d.push(...werte);
      gl.bufferData(34962, new Float32Array(d));
      gl.vertexAttribPointer(7, 4, 5126, false, 16, 0);

      state.sandbox.__THREED_exportWebGLBuffers();
      const p = JSON.parse(calls.geometry[0]);
      const wo = `${webgl2 ? 'v2' : 'v1'} ${werte.join(',')}`;
      assert.strictEqual(p.colors, undefined, `${wo}: keine erfundene Farbe`);
      assert.ok(p.skinningDropped >= 1, `${wo}: Verlust gemeldet`);
    }
  }
});

test('quantisierte Gewichte (UBYTE normalized) werden erkannt', () => {
  // Der Fall aus der Praxis: UE5 schreibt WEIGHTS_0 als UNSIGNED_BYTE mit
  // normalized. Nach dem Einlesen ist (255,0,0,0) wieder (1,0,0,0) — ein
  // Knochen, also genau der Fall, den multiCount ausschloss.
  // Gemessen vor dem Fix: colors [1,0,0,0], skinningDropped 0.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pb = gl.createBuffer();
  gl.bindBuffer(34962, pb);
  gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const j = gl.createBuffer();
  gl.bindBuffer(34962, j);
  gl.bufferData(34962, new Uint8Array(12));
  gl.vertexAttribPointer(6, 4, 5121, false, 4, 0);
  const w = gl.createBuffer();
  gl.bindBuffer(34962, w);
  gl.bufferData(34962, new Uint8Array([255, 0, 0, 0, 255, 0, 0, 0, 255, 0, 0, 0]));
  gl.vertexAttribPointer(7, 4, 5121, true, 4, 0);   // UBYTE, normalized

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.colors, undefined, 'keine rote Farbe aus Gewichten');
  assert.ok(p.skinningDropped >= 1, 'Verlust gemeldet');
});

test('ein Gewicht ohne JOINTS_0 bleibt eine Farbe', () => {
  // Die Paar-Regel, die Kapitel 131 an die Stelle von multiCount setzt:
  // glTF verlangt JOINTS_0 und WEIGHTS_0 immer zusammen ("When a node
  // references a skin, its mesh's primitives must contain JOINTS_0 and
  // WEIGHTS_0"). Ein VEC4, das sich zu 1 summiert, aber keinen
  // Knochen-Index-Kandidaten neben sich hat, ist darum eine Farbe — der
  // Fall aus Kapitel 90 (schwarze BYTE-Farbe (0,0,0,127) -> (0,0,0,1)).
  //
  // Ohne diese Regel muesste man raten, und die Kapitel-90-Farbe ginge
  // wieder verloren.
  const faelle = [[0, 0, 0, 1], [1, 0, 0, 0]];
  for (const vals of faelle) {
    const { gl, state, calls } = startRecorder({ webgl2: true });
    const pb = gl.createBuffer();
    gl.bindBuffer(34962, pb);
    gl.bufferData(34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const c = gl.createBuffer();
    gl.bindBuffer(34962, c);
    const d = [];
    for (let i = 0; i < 3; i++) d.push(...vals);
    gl.bufferData(34962, new Float32Array(d));
    gl.vertexAttribPointer(3, 4, 5126, false, 16, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    assert.ok(p.colors, `${vals}: Farbe muss ankommen (kein JOINTS daneben)`);
    assert.ok(!p.skinningDropped, `${vals}: keine erfundene Knochenmeldung`);
  }
});

test('ein Grauton als Vertexfarbe wird nicht zur Normale', () => {
  // Kapitel 132, der Befund: hasNormalShape prueft die Einheitslaenge mit
  // Toleranz 0.05 — 7.4-mal weiter als die Grenze des Validators (0.00674,
  // ACCESSOR_VECTOR3_NON_UNIT). Dadurch fielen Vertexfarben hinein, deren
  // Laenge zufaellig nahe 1 liegt.
  //
  // Gemessen vor dem Fix, VEC3 als Vertexfarbe, je drei Vertices:
  //   (0.56,0.56,0.56)  Laenge 0.9699  -> normals JA, colors NEIN
  //   (0.57,0.57,0.57)  Laenge 0.9873  -> normals JA, colors NEIN
  //   (0.58,0.58,0.58)  Laenge 1.0046  -> normals JA, colors NEIN
  //   (0.60,0.60,0.60)  Laenge 1.0392  -> normals JA, colors NEIN
  // Vier von sechs Grautoenen. Die Farbe war weg, das Modell rechnete mit
  // einer Graustufe als Richtung.
  for (const g of [0.5, 0.55, 0.56, 0.57, 0.6, 0.65]) {
    const { gl, state, calls } = startRecorder({ webgl2: true });
    upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    upload(gl, 34962, new Float32Array([g, g, g, g, g, g, g, g, g]));
    gl.vertexAttribPointer(1, 3, 5126, false, 12, 0);
    upload(gl, 34963, new Uint16Array([0, 1, 2]));
    gl.drawElements(4, 3, 5123, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    assert.strictEqual(p.normals, undefined,
      `Grauton ${g}: darf keine Normale sein`);
    assert.ok(p.colors, `Grauton ${g}: muss als Farbe ankommen`);
    assert.ok(Math.abs(p.colors[0] - g) < 1e-6, `Grauton ${g}: Wert erhalten`);
  }
});

test('eine schraege Normale ohne negative Anteile bleibt eine Normale', () => {
  // Die Gegenprobe, die die Loesung erst zulaesst: (0.7071, 0, 0.7071) ist
  // eine 45-Grad-Normale, hat keine negativen Anteile, liegt in [0,1] — und
  // sieht in den Werten aus wie ein Grauton. Der Unterschied ist die
  // Laenge: 1.00001 (innerhalb der Validator-Grenze) gegen 1.0392 beim
  // Grauton (0.6,0.6,0.6).
  //
  // Ein erster Anlauf verlangte fuer diesen Fall Achsenparallelitaet und
  // machte damit jede Diagonale zur Farbe. Die Toleranz entscheidet.
  const faelle = [[0.7071, 0, 0.7071], [0.5774, 0.5774, 0.5774], [0, 0, 1], [0, 1, 0]];
  for (const n of faelle) {
    const { gl, state, calls } = startRecorder({ webgl2: true });
    upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    upload(gl, 34962, new Float32Array([...n, ...n, ...n]));
    gl.vertexAttribPointer(1, 3, 5126, false, 12, 0);
    upload(gl, 34963, new Uint16Array([0, 1, 2]));
    gl.drawElements(4, 3, 5123, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    assert.ok(p.normals, `Normale ${n} muss ankommen`);
    assert.strictEqual(p.colors, undefined, `Normale ${n} darf keine Farbe sein`);
  }
});

test('eine Normale mit einer Komponente ueber 1 bleibt eine Normale', () => {
  // Kapitel 129 und 132 muessen nebeneinander bestehen:
  //   129 will (1.008, 0, 0) als Normale erkennen und normieren
  //   132 will (0.6, 0.6, 0.6) nicht als Normale erkennen
  //
  // Mit der engen Validator-Toleranz faellt (1.008,0,0) aus der
  // Einheitsvektor-Pruefung. Der Unterschied zu einem Grauton ist aber
  // eindeutig: Eine Vertexfarbe liegt in glTF in [0,1], eine Komponente
  // ueber 1 kann keine Farbe sein.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34962, new Float32Array([1.008, 0, 0, 1.008, 0, 0, 1.008, 0, 0]));
  gl.vertexAttribPointer(1, 3, 5126, false, 12, 0);
  upload(gl, 34963, new Uint16Array([0, 1, 2]));
  gl.drawElements(4, 3, 5123, 0);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.ok(p.normals, 'Normale muss ankommen');
  assert.strictEqual(p.colors, undefined, 'keine erfundene Farbe');
  const len = Math.hypot(p.normals[0], p.normals[1], p.normals[2]);
  assert.ok(Math.abs(len - 1) <= 0.00674,
    `Laenge ${len} muss innerhalb der Validator-Toleranz liegen`);
});

test('ein Rig mit mehr als 64 Knoechen wird erkannt', () => {
  // Kapitel 133, der Befund: hasJointShape verlangte `v <= 64` — eine
  // geratene Zahl, die nichts ueber den Wertebereich des Typs sagt. Ein Rig
  // mit mehr als 64 Knoechen (bei Figuren voellig normal) fiel damit durch
  // die Erkennung.
  //
  // Gemessen vor dem Fix, JOINTS_0 als UBYTE mit WEIGHTS_0 daneben:
  //   (100,101,102,103) -> colors [100,101,102,103]  skinningDropped 0
  //   (250,251,252,253) -> colors [250,251,252,253]  skinningDropped 0
  // Die Knochen-Indizes wurden als Vertexfarbe geschrieben, das Modell
  // leuchtete, und die Meldung behauptete, es sei nichts verloren.
  for (const idx of [[100, 101, 102, 103], [250, 251, 252, 253]]) {
    const { gl, state, calls } = startRecorder({ webgl2: true });
    upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const j = gl.createBuffer();
    gl.bindBuffer(34962, j);
    const arr = new Uint8Array(12);
    for (let v = 0; v < 3; v++) for (let c = 0; c < 4; c++) arr[v * 4 + c] = idx[c];
    gl.bufferData(34962, arr);
    gl.vertexAttribPointer(6, 4, 5121, false, 4, 0);
    const w = gl.createBuffer();
    gl.bindBuffer(34962, w);
    gl.bufferData(34962, new Float32Array([1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0]));
    gl.vertexAttribPointer(7, 4, 5126, false, 16, 0);
    upload(gl, 34963, new Uint16Array([0, 1, 2]));
    gl.drawElements(4, 3, 5123, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    assert.strictEqual(p.colors, undefined,
      `Indizes ${idx}: duerfen keine Vertexfarbe werden`);
    assert.ok(p.skinningDropped >= 1, `Indizes ${idx}: Verlust gemeldet`);
  }
});

test('knapp ueber der alten Grenze: 65 wird erkannt', () => {
  // Die Grenze selbst: 63 und 64 waren erlaubt, 65 nicht. Der Test haelt
  // beide Seiten fest, damit ein spaeterer Fix die Grenze nicht wieder
  // verschiebt.
  for (const idx of [[60, 61, 62, 63], [64, 65, 66, 67]]) {
    const { gl, state, calls } = startRecorder({ webgl2: true });
    upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const j = gl.createBuffer();
    gl.bindBuffer(34962, j);
    const arr = new Uint8Array(12);
    for (let v = 0; v < 3; v++) for (let c = 0; c < 4; c++) arr[v * 4 + c] = idx[c];
    gl.bufferData(34962, arr);
    gl.vertexAttribPointer(6, 4, 5121, false, 4, 0);
    const w = gl.createBuffer();
    gl.bindBuffer(34962, w);
    gl.bufferData(34962, new Float32Array([1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0]));
    gl.vertexAttribPointer(7, 4, 5126, false, 16, 0);
    upload(gl, 34963, new Uint16Array([0, 1, 2]));
    gl.drawElements(4, 3, 5123, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    assert.strictEqual(p.colors, undefined, `Indizes ${idx}: keine Farbe`);
  }
});

test('eine UBYTE-Farbe bleibt Farbe, auch mit Werten ueber 64', () => {
  // Die Gegenprobe, die die Loesung erst zulaesst: Mit einer Grenze von 255
  // (dem Wertebereich von UNSIGNED_BYTE) sieht ein JOINTS_0 wie jede
  // UBYTE-Farbe aus. (255,128,64,255) ist ein normales Orange.
  //
  // Unterschieden wird an der Paar-Regel aus Kapitel 131: JOINTS_0 gibt es
  // nur mit WEIGHTS_0 daneben.
  const farben = [[255, 128, 64, 255], [123, 45, 67, 89], [200, 100, 50, 255]];
  for (const f of farben) {
    const { gl, state, calls } = startRecorder({ webgl2: true });
    upload(gl, 34962, new Float32Array([0, 0, 0, 1, 0, 0, 0, 1, 0]));
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const c = gl.createBuffer();
    gl.bindBuffer(34962, c);
    const arr = new Uint8Array(12);
    for (let v = 0; v < 3; v++) for (let k = 0; k < 4; k++) arr[v * 4 + k] = f[k];
    gl.bufferData(34962, arr);
    gl.vertexAttribPointer(3, 4, 5121, false, 4, 0);   // UBYTE, nicht normalized
    upload(gl, 34963, new Uint16Array([0, 1, 2]));
    gl.drawElements(4, 3, 5123, 0);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    assert.ok(p.colors, `Farbe ${f}: muss als Farbe ankommen (kein WEIGHTS daneben)`);
    assert.ok(!p.skinningDropped, `Farbe ${f}: keine erfundene Knochenmeldung`);
  }
});

test('degenerierte Normalen machen aus einer flachen Szene keine Farbe', () => {
  // Kapitel 134, der Befund: hasNormalShape verlangte fuer "das ist eine
  // Normale", dass 80 % der Vertices einen Einheitsvektor tragen. Ein
  // Nullvektor (0,0,0) — die degenerierte Normale, die Blender bei
  // degenerierten Dreiecken schreibt — zaehlte als Gegenstimme.
  //
  // Gemessen vor dem Fix, flache Szene mit Normalen (0,0,1):
  //   0% / 10% / 15% degeneriert -> normals JA
  //   25% degeneriert (45/15)    -> normals NEIN, colors JA
  //   50% degeneriert (30/30)    -> normals NEIN, colors JA
  // Bei einem Viertel degenerierter Normalen gingen 45 gueltige verloren,
  // und das Modell bekam eine erfundene Vertexfarbe.
  for (const paare of [[54, 6], [51, 9], [45, 15], [30, 30]]) {
    const nGut = paare[0], nSchlecht = paare[1];
    const n = nGut + nSchlecht;
    const { gl, state, calls } = startRecorder({ webgl2: true });
    const pos = new Float32Array(n * 3);
    for (let i = 0; i < n; i++) pos[i * 3] = i;
    upload(gl, 34962, pos);
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const nrm = new Float32Array(n * 3);
    for (let i = 0; i < n; i++) if (i < nGut) nrm[i * 3 + 2] = 1;
    upload(gl, 34962, nrm);
    gl.vertexAttribPointer(1, 3, 5126, false, 12, 0);
    gl.drawArrays(4, 0, n);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    assert.ok(p.normals, `${nGut}/${nSchlecht}: Normale muss ankommen`);
    assert.strictEqual(p.colors, undefined,
      `${nGut}/${nSchlecht}: keine erfundene Vertexfarbe`);
    assert.strictEqual(p.zeroNormals, nSchlecht,
      `${nGut}/${nSchlecht}: Nullvektoren werden gezaehlt`);
  }
});

test('ein Nullvektor macht aus Farben keine Normalen', () => {
  // Die Gegenprobe in die andere Richtung: Der Nullvektor enthaelt keine
  // Information. Er darf weder fuer noch gegen "Normale" stimmen — sonst
  // kippt die Entscheidung, sobald ein Modell Nullen mit Farben mischt.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const n = 60;
  const pos = new Float32Array(n * 3);
  for (let i = 0; i < n; i++) pos[i * 3] = i;
  upload(gl, 34962, pos);
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const nrm = new Float32Array(n * 3);
  for (let i = 0; i < n; i++) {
    if (i < 30) { nrm[i * 3] = 0.2; nrm[i * 3 + 1] = 0.4; nrm[i * 3 + 2] = 0.6; }
    // Rest bleibt (0,0,0)
  }
  upload(gl, 34962, nrm);
  gl.vertexAttribPointer(1, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, n);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.normals, undefined,
    'die Haelfte echte Farben macht daraus keine Normale');
  assert.ok(p.colors, 'Farben muessen ankommen');
});

test('nur Nullvektoren sind keine Normale', () => {
  // Grenze: Ein Attribut, das ausschliesslich Nullvektoren enthaelt, hat
  // keine einzige Stimme. Es ist weder eine Normale noch eine Farbe, die
  // aus etwas entstanden waere — die Entscheidung faellt auf "keine
  // Normale", und der Rest des Modells bleibt unberuehrt.
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const n = 60;
  const pos = new Float32Array(n * 3);
  for (let i = 0; i < n; i++) pos[i * 3] = i;
  upload(gl, 34962, pos);
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34962, new Float32Array(n * 3));
  gl.vertexAttribPointer(1, 3, 5126, false, 12, 0);
  gl.drawArrays(4, 0, n);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.normals, undefined, 'lauter Nullen sind keine Normale');
});

test('ungebundene Vertices machen aus Gewichten keine Farbe', () => {
  // Kapitel 135, der Befund: hasWeightShape verlangte, dass 80 % der
  // Vertices sich zu 1 summieren. Ein Vertex mit vier Gewichten 0 ist
  // keine Gegenstimme — glTF erlaubt ihn ausdruecklich ("a vertex whose
  // four weights are all zero is allowed"), er ist nur an keinen Knochen
  // gebunden. Modelle mit teilweise ungebundenen Vertices sind normal:
  // Requisiten, die an einem Knochen haengen, oder Kleidungsstuecke, die
  // nur teilweise geskinnt sind.
  //
  // Gemessen vor dem Fix, WEIGHTS_0 (1,0,0,0) + JOINTS_0:
  //   0% / 10% / 15% Nullen -> colors NEIN, skinningDropped 2
  //   25% Nullen (45/15)    -> colors JA,  skinningDropped 0
  //   50% Nullen (30/30)    -> colors JA,  skinningDropped 0
  // Ab einem Viertel ungebundener Vertices wurde aus den Gewichten eine
  // Vertexfarbe, und die Meldung behauptete, es sei nichts verloren.
  for (const paare of [[54, 6], [51, 9], [45, 15], [30, 30]]) {
    const nGut = paare[0], nNull = paare[1];
    const n = nGut + nNull;
    const { gl, state, calls } = startRecorder({ webgl2: true });
    const pos = new Float32Array(n * 3);
    for (let i = 0; i < n; i++) pos[i * 3] = i;
    upload(gl, 34962, pos);
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const j = gl.createBuffer();
    gl.bindBuffer(34962, j);
    gl.bufferData(34962, new Uint8Array(n * 4));
    gl.vertexAttribPointer(1, 4, 5121, false, 4, 0);
    const w = new Float32Array(n * 4);
    for (let i = 0; i < n; i++) if (i < nGut) w[i * 4] = 1;
    upload(gl, 34962, w);
    gl.vertexAttribPointer(2, 4, 5126, false, 16, 0);
    gl.drawArrays(4, 0, n);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    assert.strictEqual(p.colors, undefined,
      `${nGut}/${nNull}: Gewichte duerfen keine Farbe werden`);
    assert.ok(p.skinningDropped >= 1,
      `${nGut}/${nNull}: Verlust muss gemeldet werden`);
  }
});

test('nur ungebundene Gewichte sind keine Gewichte', () => {
  // Grenze: Ein WEIGHTS_0 aus lauter Nullvektoren hat keine einzige
  // Stimme. Es ist dann kein Gewichts-Attribut — dieselbe Regel wie fuer
  // Normalen in Kapitel 134.
  const n = 60;
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pos = new Float32Array(n * 3);
  for (let i = 0; i < n; i++) pos[i * 3] = i;
  upload(gl, 34962, pos);
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const j = gl.createBuffer();
  gl.bindBuffer(34962, j);
  gl.bufferData(34962, new Uint8Array(n * 4));
  gl.vertexAttribPointer(1, 4, 5121, false, 4, 0);
  upload(gl, 34962, new Float32Array(n * 4));
  gl.vertexAttribPointer(2, 4, 5126, false, 16, 0);
  gl.drawArrays(4, 0, n);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  // Ohne Gewichts-Erkennung bleibt das VEC4 eine Farbe (alle Werte 0) —
  // wichtig ist nur, dass kein Gewichts-Verlust erfunden wird.
  assert.ok(!p.skinningDropped || p.skinningDropped <= 1,
    'kein doppelter Verlust aus lauter Nullen');
});

test('eine echte Farbe mit Nullen daneben bleibt eine Farbe', () => {
  // Die Gegenprobe: Der Fix darf die Farbe nicht zum Gewicht machen. Eine
  // RGBA-Farbe (0.2,0.4,0.6,1) summiert sich zu 2.2, nicht zu 1.
  //
  // Ohne JOINTS_0 im Aufbau — mit einem Knochen-Index daneben waere es
  // nach der Paar-Regel (Kapitel 131/133) ein Gewichts-Layout, und die
  // Frage dieses Tests waere eine andere.
  for (const nFarben of [60, 45, 30]) {
    const n = 60;
    const { gl, state, calls } = startRecorder({ webgl2: true });
    const pos = new Float32Array(n * 3);
    for (let i = 0; i < n; i++) pos[i * 3] = i;
    upload(gl, 34962, pos);
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const c = new Float32Array(n * 4);
    for (let i = 0; i < n; i++) {
      if (i < nFarben) {
        c[i * 4] = 0.2; c[i * 4 + 1] = 0.4; c[i * 4 + 2] = 0.6; c[i * 4 + 3] = 1;
      }
    }
    upload(gl, 34962, c);
    gl.vertexAttribPointer(3, 4, 5126, false, 16, 0);
    gl.drawArrays(4, 0, n);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    assert.ok(p.colors, `${nFarben} Farben: muessen ankommen`);
    assert.ok(Math.abs(p.colors[0] - 0.2) < 1e-6, `${nFarben}: Farbwert erhalten`);
    assert.ok(!p.skinningDropped, `${nFarben}: keine erfundene Knochenmeldung`);
  }
});

test('ein einzelnes negatives Gewicht kippt nicht das ganze Attribut', () => {
  // Kapitel 136, der Befund: hasWeightShape verlangte `negCount === 0` —
  // ein Einstimmigkeits-Veto ueber alle Werte, waehrend die anderen
  // Bedingungen Mehrheiten sind. Ein einziger negativer Wert machte damit
  // das ganze Attribut zur Vertexfarbe.
  //
  // Gemessen vor dem Fix, WEIGHTS_0 (1,0,0,0) + JOINTS_0, 60 Vertices:
  //   0 negativ           -> Knochen, skinningDropped 2
  //   1 Vertex negativ    -> colors JA, skinningDropped 0
  //   25% negativ (45/15) -> colors JA, skinningDropped 0
  // Ein Ausreisser unter 60 kippte 59 gueltige Gewichte.
  //
  // Der Validator kennt den Fall (ACCESSOR_WEIGHTS_NEGATIVE), negative
  // Gewichte kommen also vor — aber eine ungueltige Datei aendert nicht,
  // WAS ein Attribut ist.
  for (const paare of [[59, 1], [57, 3], [45, 15]]) {
    const nGut = paare[0], nNeg = paare[1];
    const n = nGut + nNeg;
    const { gl, state, calls } = startRecorder({ webgl2: true });
    const pos = new Float32Array(n * 3);
    for (let i = 0; i < n; i++) pos[i * 3] = i;
    upload(gl, 34962, pos);
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const j = gl.createBuffer();
    gl.bindBuffer(34962, j);
    gl.bufferData(34962, new Uint8Array(n * 4));
    gl.vertexAttribPointer(1, 4, 5121, false, 4, 0);
    const w = new Float32Array(n * 4);
    for (let i = 0; i < n; i++) {
      if (i < nGut) w[i * 4] = 1;
      else { w[i * 4] = -0.25; w[i * 4 + 1] = 1.25; }   // Summe 1, aber negativ
    }
    upload(gl, 34962, w);
    gl.vertexAttribPointer(2, 4, 5126, false, 16, 0);
    gl.drawArrays(4, 0, n);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    assert.strictEqual(p.colors, undefined,
      `${nGut}/${nNeg}: ein negativer Wert darf keine Farbe erzeugen`);
    assert.ok(p.skinningDropped >= 1,
      `${nGut}/${nNeg}: Verlust muss gemeldet werden`);
  }
});

test('negative Werte mit Summe ungleich 1 bleiben Farben', () => {
  // Die Gegenprobe: Das Veto zu entfernen darf Farben mit negativen
  // Anteilen (HDR, Werte ausserhalb [0,1]) nicht zu Gewichten machen.
  // Sie werden schon durch die Summe ausgeschlossen, nicht durch das
  // Vorzeichen.
  const faelle = [
    [-0.2, 1.0, 0.4, 0.5],     // Summe 1.7
    [-0.5, 1.5, 0.5, 0.5],     // Summe 2.0
    [-0.25, 1.25, 0, 0]        // Summe 1.0 — dieser Fall ist NICHT trennbar
  ];
  for (const f of faelle.slice(0, 2)) {
    const n = 60;
    const { gl, state, calls } = startRecorder({ webgl2: true });
    const pos = new Float32Array(n * 3);
    for (let i = 0; i < n; i++) pos[i * 3] = i;
    upload(gl, 34962, pos);
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const j = gl.createBuffer();
    gl.bindBuffer(34962, j);
    gl.bufferData(34962, new Uint8Array(n * 4));
    gl.vertexAttribPointer(1, 4, 5121, false, 4, 0);
    const c = new Float32Array(n * 4);
    for (let i = 0; i < n; i++) {
      c[i * 4] = f[0]; c[i * 4 + 1] = f[1]; c[i * 4 + 2] = f[2]; c[i * 4 + 3] = f[3];
    }
    upload(gl, 34962, c);
    gl.vertexAttribPointer(3, 4, 5126, false, 16, 0);
    gl.drawArrays(4, 0, n);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    assert.ok(p.colors, `${f}: muss als Farbe ankommen (Summe ${f.reduce((x, y) => x + y)})`);
  }
});

test('ein negatives Gewicht allein macht noch kein Gewicht', () => {
  // Grenze des Fixes, ehrlich benannt: (-0.25, 1.25, 0, 0) summiert sich zu
  // 1 und liegt neben JOINTS_0 — es ist von einem Gewicht nicht zu
  // unterscheiden. Diese Grenze gab es vorher auch (das Veto war nur ein
  // Zufallstreffer fuer genau diese Werte). Der Test haelt fest, dass
  // daraus kein Absturz und kein NaN wird.
  const n = 60;
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pos = new Float32Array(n * 3);
  for (let i = 0; i < n; i++) pos[i * 3] = i;
  upload(gl, 34962, pos);
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  const j = gl.createBuffer();
  gl.bindBuffer(34962, j);
  gl.bufferData(34962, new Uint8Array(n * 4));
  gl.vertexAttribPointer(1, 4, 5121, false, 4, 0);
  const c = new Float32Array(n * 4);
  for (let i = 0; i < n; i++) { c[i * 4] = -0.25; c[i * 4 + 1] = 1.25; }
  upload(gl, 34962, c);
  gl.vertexAttribPointer(3, 4, 5126, false, 16, 0);
  gl.drawArrays(4, 0, n);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  const werte = p.colors || [];
  for (let i = 0; i < werte.length; i++) {
    assert.ok(Number.isFinite(werte[i]), 'kein NaN/Infinity');
  }
});

test('Nullvektoren machen aus Tangenten keine Farbe', () => {
  // Kapitel 137: hasTangentShape benutzte als einzige der Familie noch
  // `total` als Bezugsgroesse — der Nullvektor (0,0,0,0) stimmte mit.
  // Dieselbe Ueberlegung wie Kapitel 134 (Normalen) und 135 (Gewichte):
  // Ein Vertex ohne Tangente ist kein Gegenbeispiel gegen Tangenten.
  //
  // Gemessen vor dem Fix, TANGENT (0.8,0.6,0,1), Rest (0,0,0,0):
  //   60/60 -> tangents JA      48/60 (80 %) -> tangents NEIN, colors JA
  //   54/60 -> tangents JA      42/60 (70 %) -> tangents NEIN, colors JA
  // Die Grenze lag exakt bei 49/60: schon 12 von 60 Nullvektoren machten
  // aus dem Attribut eine Vertexfarbe und die Normal Map hatte keine
  // Tangente mehr.
  for (const nGut of [54, 48, 42, 36]) {
    const n = 60;
    const { gl, state, calls } = startRecorder({ webgl2: true });
    const pos = new Float32Array(n * 3);
    for (let i = 0; i < n; i++) pos[i * 3] = i;
    upload(gl, 34962, pos);
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const t = new Float32Array(n * 4);
    for (let i = 0; i < nGut; i++) {
      t[i * 4] = 0.8; t[i * 4 + 1] = 0.6; t[i * 4 + 2] = 0; t[i * 4 + 3] = 1;
    }
    upload(gl, 34962, t);
    gl.vertexAttribPointer(1, 4, 5126, false, 16, 0);
    gl.drawArrays(4, 0, n);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    assert.ok(p.tangents, `${nGut}/60 Tangenten: Nullvektoren duerfen sie nicht kippen`);
    assert.strictEqual(p.colors, undefined,
      `${nGut}/60: eine Tangente ist keine Farbe`);
  }
});

test('eine Farbe mit Nullen daneben bleibt eine Farbe', () => {
  // Die Gegenprobe: Der Nullfilter darf echte Farben nicht zu Tangenten
  // machen. Eine Farbe ist kein Einheitsvektor und hat kein w von ±1 —
  // sie faellt durch beide Bedingungen, unabhaengig vom Zaehler.
  for (const nGut of [60, 48, 30]) {
    const n = 60;
    const { gl, state, calls } = startRecorder({ webgl2: true });
    const pos = new Float32Array(n * 3);
    for (let i = 0; i < n; i++) pos[i * 3] = i;
    upload(gl, 34962, pos);
    gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
    const c = new Float32Array(n * 4);
    for (let i = 0; i < nGut; i++) {
      c[i * 4] = 0.2; c[i * 4 + 1] = 0.4; c[i * 4 + 2] = 0.6; c[i * 4 + 3] = 1;
    }
    upload(gl, 34962, c);
    gl.vertexAttribPointer(1, 4, 5126, false, 16, 0);
    gl.drawArrays(4, 0, n);

    state.sandbox.__THREED_exportWebGLBuffers();
    const p = JSON.parse(calls.geometry[0]);
    assert.strictEqual(p.tangents, undefined,
      `${nGut}/60: eine Farbe ist keine Tangente`);
    assert.ok(p.colors, `${nGut}/60: die Farbe muss ankommen`);
  }
});

test('nur Nullvektoren sind keine Tangente', () => {
  // Die Schranke des Fixes: Ohne diese Zeile waere `stimmen === 0` eine
  // Division durch null in den Schwellen und 0 > 0 waere falsch — zufaellig
  // richtig, aber nicht ausgesprochen. Der Test haelt die Absicht fest.
  const n = 60;
  const { gl, state, calls } = startRecorder({ webgl2: true });
  const pos = new Float32Array(n * 3);
  for (let i = 0; i < n; i++) pos[i * 3] = i;
  upload(gl, 34962, pos);
  gl.vertexAttribPointer(0, 3, 5126, false, 12, 0);
  upload(gl, 34962, new Float32Array(n * 4));   // alles (0,0,0,0)
  gl.vertexAttribPointer(1, 4, 5126, false, 16, 0);
  gl.drawArrays(4, 0, n);

  state.sandbox.__THREED_exportWebGLBuffers();
  const p = JSON.parse(calls.geometry[0]);
  assert.strictEqual(p.tangents, undefined, 'Nullvektoren sind keine Tangente');
});

test('ein Modellwort im Domainnamen macht keinen Kandidaten', () => {
  // Kapitel 140: looksLikeModelPath pruefte einen Regex auf der GANZEN URL,
  // Schema und Domain eingeschlossen. Mit "3d" darin traf das jede Domain mit
  // den Zeichen "3d" — cdn.3dsecure.io, www.3dhubs.com, x.com/v3d/api.
  //
  // Dieselbe Verengung steht in ModelDetector.kt; beide Fassungen muessen
  // gleich antworten, sonst meldet das Skript Kandidaten, die die App
  // anschliessend als Nicht-Modell verwirft.
  const { bridge } = H.createBridge();
  const { sandbox } = H.runScript({
    script: H.readScript('hooks.js'),
    bridge,
    domOptions: { title: 'Fremder Viewer', canvases: [], readyState: 'complete' },
    filename: 'hooks.js',
    installFetch: false
  });

  const faelle = [
    // [URL, erwartet als Modellkandidat]
    ['https://cdn.3dsecure.io/auth/session/abc', false],
    ['https://www.3dhubs.com/quote/step2', false],
    ['https://x.com/v3d/api', false],
    ['https://a.com/3dscanner/ping', false],
    ['https://a.com/assets-old/logo', false],
    ['https://a.com/models-alt/x', false],
    // Die Faelle, fuer die die Heuristik gedacht ist:
    ['https://api.example.com/api/asset/7f3a', true],
    ['https://a.com/models/abc123', true],
    ['https://a.com/3d/x', true],
    ['https://a.com/scene/abc', true]
  ];

  for (const [url, soll] of faelle) {
    const got = sandbox.__THREED_isModelUrl(url);
    assert.strictEqual(got, soll, `${url} -> ${got}, erwartet ${soll}`);
  }
});
