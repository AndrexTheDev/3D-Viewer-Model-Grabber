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
