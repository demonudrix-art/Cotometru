import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { DatabaseSync } from 'node:sqlite';
import { makeOrionHandler } from './host-adapter.mjs';

const schema = readFileSync(new URL('./schema.sql', import.meta.url), 'utf8');
const URL_BASE = 'https://staging.invalid/api/orion/research';
const token = type => type.repeat(40);
const auth = type => ({Authorization: 'Bearer ' + token(type)});
function setup({ fakeClock = true } = {}) {
  const local = new DatabaseSync(':memory:');
  let now = '2026-01-01T00:00:00.000Z';
  if (fakeClock) local.function('strftime', (_fmt, value) => {
    if (value === 'now') return now;
    return Number.isNaN(Date.parse(value)) ? null : new Date(value).toISOString();
  });
  local.exec(schema);
  const statement = (sql, params = []) => ({
    sql, params, bind: (...args) => statement(sql, args)
  });
  const read = {
    prepare: sql => statement(sql),
    batch: async statements => statements.map(({sql, params}) => ({
      success: true, results: local.prepare(sql).all(...params)
    }))
  };
  const make = ({ enabled = '1', db = read, error = false } = {}) => {
    const run = makeOrionHandler({
      mobileWho: async req => {
        if (error) throw Error('internal auth detail');
        const t = req.headers.get('Authorization');
        if (t === 'Bearer ' + token('a')) return { device_id: 'owner' };
        if (t === 'Bearer ' + token('b')) return { device_id: 'visitor' };
        return null;
      },
      hasPrivateAnalytics: async (env, id) => id === 'owner'
    });
    return (query = '', options = {headers: auth('a')}, base = URL_BASE) =>
      run(new Request(base + query, options), {ORION_RESEARCH_ENABLED: enabled, ORION_DB: db});
  };
  const add = (eventId, { choice = '1', odds = 25000,
      kickoff = '2026-01-01T01:00:00.000Z', cutoff = now } = {}) =>
    local.prepare(`INSERT INTO orion_predictions_v1(event_id,fixture,model_version,kickoff_utc,
      cutoff_utc,choice,odds_bp,evidence_json,rationale) VALUES(?,?,'v1',?,?,?,?,'{}','probe')`)
      .run(eventId,`Match ${eventId}`,kickoff,cutoff,choice,odds).lastInsertRowid;
  const settle = (id, result) => local.prepare(`INSERT INTO orion_settlements_v1
    (prediction_id,outcome,evidence_ref) VALUES(?,?,'test')`).run(id,result);
  return {local, make, add, settle, at: value => { now = value; }};
}

test('only matches ORION route; disabled, write and unauthenticated requests are denied', async () => {
  const {make} = setup();
  assert.equal(await make()('', {}, 'https://staging.invalid/api/status'), null);
  assert.equal((await make({enabled:'0'})()).status,503);
  assert.equal((await make()('', {method:'POST', headers:auth('a')})).status,405);
  assert.equal((await make()('', {})).status,401);
  assert.equal((await make()('', {headers:auth('c')})).status,401);
  assert.equal((await make()('', {headers:auth('b')})).status,403);
});

test('missing or broken dependencies and missing summary fail closed without leaking detail', async () => {
  const {make,local} = setup();
  assert.equal((await make({db:null})()).status,503);
  const bad = await make({error:true})();
  assert.equal(bad.status,503);
  assert.doesNotMatch(await bad.text(), /internal auth detail/);
  local.exec('DELETE FROM orion_summary_v1');
  assert.equal((await make()()).status,503);
});

test('native contract: actual empty is private and has zero counts, undefined ROI', async () => {
  const res = await setup().make()();
  assert.equal(res.headers.get('Cache-Control'),'private, no-store');
  assert.equal(res.headers.get('Vary'),'Authorization');
  const j = await res.json();
  assert.equal(j.source,'ORION_AI');
  assert.equal(j.simulation_only,true);
  assert.equal(j.state,'empty');
  assert.deepEqual(j.metrics,{win:0,loss:0,void:0,pending:0,roi:null,roi_display:'—'});
  assert.deepEqual(j.history,[]);
  assert.deepEqual(j.pending,[]);
});

test('settlement and append-only correction keep ROI correct with VOID and PENDING excluded', async () => {
  const {make,add,settle,at} = setup();
  const won=add(1), lost=add(2), voided=add(3); add(4);
  assert.throws(() => settle(won,'1'), /cannot precede kickoff/);
  at('2026-01-01T03:00:00.000Z');
  settle(won,'1'); settle(lost,'2'); settle(voided,'VOID');
  let j = await (await make()()).json();
  assert.equal(j.state,'ready');
  assert.deepEqual(j.metrics,{win:1,loss:1,void:1,pending:1,roi:0.25,roi_display:j.metrics.roi_display});
  assert.equal(j.history.length,3);
  assert.ok(j.history.every(r => ['label','status','date','detail'].every(k => !!r[k])));
  assert.equal(j.pending[0].status,'PENDING');
  assert.equal(j.pending[0].selection,'1');
  assert.equal(j.pending[0].archived_odds,2.5);
  assert.equal(j.pending[0].virtual_units,1);
  assert.match(j.pending[0].detail,/Simulare 1 · cotă arhivată 2,50/);
  settle(won,'VOID');
  j = await (await make()()).json();
  assert.equal(j.metrics.roi,-1);
  assert.equal(j.metrics.void,2);
  assert.equal(j.metrics.win,0);
});

test('keyset pagination is bounded and totals do not depend on pages', async () => {
  const {make,add} = setup();
  for(let i=1;i<=53;i++) add(i);
  const first = await (await make()()).json();
  assert.equal(first.pending.length,50);
  assert.equal(first.pending[0].label,'Match 53');
  assert.equal(first.next_pending_before,4);
  const second = await (await make()('?pending_before=4')).json();
  assert.equal(second.pending.length,3);
  assert.equal(second.metrics.pending,53);
  assert.equal(second.next_pending_before,null);
  assert.equal((await make()('?before=3&before=4')).status,400);
  assert.equal((await make()('?pending_before=-4')).status,400);
});

test('clock, deduplication and immutability prevent retroactive editing or replacement', () => {
  const {local,add,at,settle} = setup();
  const id=add(1);
  assert.throws(() => add(1), /already registered/);
  assert.throws(() => local.exec('UPDATE orion_predictions_v1 SET odds_bp=70000'), /immutable/);
  assert.throws(() => local.exec('DELETE FROM orion_predictions_v1'), /immutable/);
  assert.throws(() => local.exec('INSERT OR REPLACE INTO orion_predictions_v1 SELECT * FROM orion_predictions_v1'), /already registered/);
  at('2026-01-01T01:01:00.000Z');
  assert.throws(() => add(2), /CHECK constraint/);
  assert.throws(() => local.exec(`INSERT INTO orion_predictions_v1(event_id,model_version,fixture,kickoff_utc,
    cutoff_utc,registered_utc,choice,odds_bp,evidence_json,rationale)
    VALUES(2,'v','Match','2026-01-01T01:00:00.000Z','2026-01-01T00:00:00.000Z',
    '2026-01-01T00:00:01.000Z','1',20000,'{}','probe')`), /assigned by database/);
  settle(id,'VOID');
  assert.throws(() => local.exec('INSERT OR REPLACE INTO orion_settlements_v1 SELECT * FROM orion_settlements_v1'), /already registered/);
  assert.throws(() => local.exec('DELETE FROM orion_settlements_v1'), /immutable/);
});

test('SQLite real clock and schema reapply create one usable summary row', () => {
  const {local,add} = setup({fakeClock:false});
  local.exec(schema);
  const t = Date.now();
  add(1,{kickoff:new Date(t+60000).toISOString(),cutoff:new Date(t-60000).toISOString()});
  assert.equal(local.prepare('SELECT pending FROM orion_summary_v1').get().pending,1);
});

test('trusted writer takes auditable evidence; no future features or unverified outcome', async () => {
  const {registerSimulation,recordVerifiedOutcome} = await import('./writer.mjs');
  const {local,at} = setup();
  const db = {prepare: sql => ({bind: (...params) => ({first: async () => local.prepare(sql).get(...params)})})};
  const p = {event_id:9,model_version:'v1',fixture:'Test',choice:'X',odds_bp:33000,
    rationale:'Frozen inputs',kickoff_utc:'2026-01-01T01:00:00.000Z',
    cutoff_utc:'2026-01-01T00:00:00.000Z',
    evidence:{captures:[{captured_utc:'2025-12-31T23:59:00.000Z'}]}};
  await assert.rejects(registerSimulation(db,{...p,evidence:{captures:[{captured_utc:p.kickoff_utc}]}}),/Invalid prospective/);
  const pred = await registerSimulation(db,p);
  assert.equal(pred.registered_utc,p.cutoff_utc);
  at('2026-01-01T03:00:00.000Z');
  const result = {prediction_id:pred.id,outcome:'X',evidence_ref:'fixture result 9'};
  await assert.rejects(recordVerifiedOutcome(db,{...result,verified:false}),/requires verified evidence/);
  assert.equal((await recordVerifiedOutcome(db,{...result,verified:true})).id,1);
});
