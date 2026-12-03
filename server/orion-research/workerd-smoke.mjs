import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';

// Resolve Miniflare from an isolated installation, not the repository.
const require = createRequire(process.env.ORION_MINIFLARE_ROOT || import.meta.url);
const { Miniflare } = require('miniflare');
const dir = new URL('./',import.meta.url);
const [adapter,route,writer,schema] = await Promise.all(['host-adapter.mjs','route.mjs','writer.mjs','schema.sql']
  .map(name => readFile(new URL(name,dir),'utf8')));
const demoToken = 'a'.repeat(43); // Synthetic and local-only.
const mf = new Miniflare({workers:[{
  compatibilityDate:'2026-07-30', modulesRoot:fileURLToPath(dir),
  d1Databases:{ORION_DB:'orion-workerd-smoke'}, bindings:{ORION_RESEARCH_ENABLED:'1'},
  modules:[
    {type:'ESModule',path:'smoke-worker.mjs',contents:`
      import {makeOrionHandler} from './host-adapter.mjs';
      const handler=makeOrionHandler({
        mobileWho:async req=>req.headers.get('Authorization')==='Bearer ${demoToken}'?{device_id:'demo'}:null,
        hasPrivateAnalytics:async(_env,id)=>id==='demo'
      });
      export default {fetch:handler};`},
    {type:'ESModule',path:'host-adapter.mjs',contents:adapter},
    {type:'ESModule',path:'route.mjs',contents:route},
    {type:'ESModule',path:'writer.mjs',contents:writer},
  ],
}]});
try {
  const db = await mf.getD1Database('ORION_DB');
  const sql = schema.replace(/^--.*$/gm,'').trim().split(/\n(?=CREATE|INSERT)/);
  await db.batch(sql.map(s=>db.prepare(s.trim())));
  const url = 'http://localhost/api/orion/research';
  assert.equal((await mf.dispatchFetch(url)).status,401);
  const headers = {Authorization:'Bearer '+demoToken};
  const empty = await mf.dispatchFetch(url,{headers});
  assert.equal(empty.status,200);
  assert.equal(empty.headers.get('Cache-Control'),'private, no-store');
  assert.equal((await empty.json()).state,'empty');
  const {registerSimulation,recordVerifiedOutcome} = await import('./writer.mjs');
  const now=Date.now(), cutoff=new Date(now-1000).toISOString();
  const registered = await registerSimulation(db,{
    event_id:1,fixture:'Fictiv A · Fictiv B',model_version:'smoke-v1',choice:'1',
    odds_bp:21000,cutoff_utc:cutoff,kickoff_utc:new Date(now+2500).toISOString(),
    rationale:'Date fictive local',evidence:{captures:[{captured_utc:cutoff}]}
  });
  const pending = await (await mf.dispatchFetch(url,{headers})).json();
  assert.equal(pending.metrics.pending,1);
  assert.equal(pending.pending[0].status,'PENDING');
  assert.equal(pending.history.length,0);
  assert.equal(pending.metrics.roi,null);
  await new Promise(resolve=>setTimeout(resolve,Math.max(0,now+2550-Date.now())));
  await recordVerifiedOutcome(db,{prediction_id:registered.id,verified:true,outcome:'1',evidence_ref:'fixture sintetic'});
  const finished = await (await mf.dispatchFetch(url,{headers})).json();
  assert.equal(finished.metrics.pending,0);
  assert.equal(finished.history[0].status,'WIN');
  assert.equal(finished.metrics.roi,1.1);
  console.log('PASS: workerd/D1 schema, writer, auth, empty, pending and settlement HTTP contract');
} finally { await mf.dispose(); }
