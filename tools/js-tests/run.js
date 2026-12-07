/*
 * Einstieg für die JS-Tests. Sammelt alle *.test.js in diesem Ordner.
 * Aufruf: node tools/js-tests/run.js
 */
'use strict';
const fs = require('fs');
const path = require('path');
const { spawnSync } = require('child_process');

const dir = __dirname;
const files = fs.readdirSync(dir).filter((f) => f.endsWith('.test.js')).sort();
if (files.length === 0) {
  console.error('Keine Testdateien gefunden.');
  process.exit(1);
}
const result = spawnSync(process.execPath, ['--test', ...files.map((f) => path.join(dir, f))], {
  stdio: 'inherit',
  cwd: dir
});
process.exit(result.status === null ? 1 : result.status);
