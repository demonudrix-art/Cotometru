import assert from 'node:assert/strict';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { openD1 } from './sqlite-d1.mjs';
const dir = mkdtempSync(join(tmpdir(), 'sbradar-test-'));
const path = join(dir, 'fixture.sqlite');
let db;
try {
  db = openD1(path, { readOnly: false });
  await db.prepare('CREATE TABLE fixture (id INTEGER PRIMARY KEY, label TEXT UNIQUE)').run();
  const inserted = await db.prepare('INSERT INTO fixture VALUES (?,?)').bind(1, 'test').run();
  assert.equal(inserted.meta.changes, 1);
  assert.equal(await db.prepare('SELECT label FROM fixture WHERE id=?').bind(1).first('label'), 'test');
  assert.equal(await db.prepare('SELECT label FROM fixture WHERE id=?').bind(2).first(), null);
  assert.deepEqual((await db.prepare('SELECT * FROM fixture').all()).results, [{ id: 1, label: 'test' }]);
  await assert.rejects(db.batch([db.prepare('INSERT INTO fixture VALUES (?,?)').bind(2, 'two'), db.prepare('INSERT INTO fixture VALUES (?,?)').bind(3, 'test')]));
  assert.equal(await db.prepare('SELECT count(*) AS n FROM fixture').first('n'), 1);
  const result = await db.batch([db.prepare('INSERT INTO fixture VALUES (?,?)').bind(2, 'two'), db.prepare('SELECT count(*) AS n FROM fixture')]);
  assert.equal(result[1].results[0].n, 2);
  db.close(); db = openD1(path);
  await assert.rejects(db.prepare('DELETE FROM fixture').run());
  assert.equal(await db.prepare('SELECT count(*) AS n FROM fixture').first('n'), 2);
  console.log('PASS: bindings, first, all, changes, batch, rollback, persistence, read-only protection');
} finally { if (db) db.close(); rmSync(dir, { recursive: true, force: true }); }
