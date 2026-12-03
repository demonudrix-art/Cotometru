const PATH = '/api/orion/research';
const PAGE = 50;
const HEADERS = {
  'Cache-Control': 'private, no-store',
  'Vary': 'Authorization',
  'X-Content-Type-Options': 'nosniff'
};
const response = (body, status = 200, extra = {}) => Response.json(body, {
  status, headers: { ...HEADERS, ...extra }
});
const ROWS = `SELECT p.id,p.fixture,p.model_version,p.phase,p.choice,p.odds_bp,p.kickoff_utc,p.registered_utc,x.status,x.settled_utc
  FROM orion_projection_v1 x JOIN orion_predictions_v1 p ON p.id=x.prediction_id`;
const row = x => ({
  label: x.fixture, status: x.status, date: x.settled_utc || x.kickoff_utc,
  detail: `Simulare${x.phase==='LIVE'?' LIVE':''} ${x.choice} · cotă arhivată ${new Intl.NumberFormat('ro-RO', {minimumFractionDigits: 2, maximumFractionDigits: 4}).format(x.odds_bp / 10000)} · 1 u virtuală · ${x.model_version}`,
  phase: x.phase, selection: x.choice, archived_odds: x.odds_bp / 10000, virtual_units: 1,
  registered_at: x.registered_utc
});
function cursor(params, name) {
  const values = params.getAll(name);
  if (!values.length) return Number.MAX_SAFE_INTEGER;
  if (values.length !== 1 || !/^[1-9][0-9]{0,15}$/.test(values[0])) return null;
  const n = Number(values[0]);
  return Number.isSafeInteger(n) ? n : null;
}
function page(items) {
  return { data: items.slice(0, PAGE).map(row), next: items.length > PAGE ? items[PAGE - 1].id : null };
}

/**
 * Insert before the host's generic /api/ fallback. Only a licensed owner device
 * may read the private ledger. The existing Worker injects its real verifier;
 * this module deliberately has no alternate credential or permissive fallback.
 */
export async function maybeOrionResearch(request, env, verifyOwnerDevice) {
  const url = new URL(request.url);
  if (url.pathname !== PATH) return null;
  if (env.ORION_RESEARCH_ENABLED !== '1') return response({ error: 'ORION indisponibil' }, 503);
  if (request.method !== 'GET') return response({ error: 'Metodă neacceptată' }, 405, { Allow: 'GET' });
  if (!/^Bearer [A-Za-z0-9_-]{40,128}$/i.test(request.headers.get('Authorization') ?? '')) {
    return response({ error: 'Dispozitiv neautorizat' }, 401);
  }
  if (typeof verifyOwnerDevice !== 'function' || !env.ORION_DB) {
    return response({ error: 'ORION indisponibil' }, 503);
  }
  try {
    const access = await verifyOwnerDevice(request, env);
    if (access === 'unauthenticated') return response({ error: 'Dispozitiv neautorizat' }, 401);
    if (access !== 'owner') return response({ error: 'Acces rezervat proprietarului' }, 403);
    const historyCursor = cursor(url.searchParams, 'before');
    const pendingCursor = cursor(url.searchParams, 'pending_before');
    if (historyCursor === null || pendingCursor === null) return response({ error: 'Cursor invalid' }, 400);
    const db = env.ORION_DB;
    const [summary, pending, history] = await db.batch([
      db.prepare('SELECT win,loss,void,pending,profit_bp,updated_at FROM orion_summary_v1 WHERE singleton=1'),
      db.prepare(ROWS + " WHERE x.status='PENDING' AND x.prediction_id<? ORDER BY x.prediction_id DESC LIMIT ?")
        .bind(pendingCursor, PAGE + 1),
      db.prepare(ROWS + " WHERE x.status<>'PENDING' AND x.prediction_id<? ORDER BY x.prediction_id DESC LIMIT ?")
        .bind(historyCursor, PAGE + 1),
    ]);
    const metrics = summary?.results?.[0];
    if (![summary, pending, history].every(r => r?.success && Array.isArray(r.results))
        || !metrics || !['win','loss','void','pending','profit_bp'].every(k => Number.isSafeInteger(metrics[k]))
        || !Number.isFinite(Date.parse(metrics.updated_at))) {
      return response({ error: 'Registrul ORION indisponibil' }, 503);
    }
    const { win, loss, void: voidCount, pending: pendingCount, profit_bp, updated_at } = metrics;
    const p = page(pending.results), h = page(history.results);
    const exposed = win + loss;
    const total = exposed + voidCount + pendingCount;
    const roi = exposed ? profit_bp / (10000 * exposed) : null;
    return response({
      source: 'ORION_AI', simulation_only: true, updated_at,
      state: total ? 'ready' : 'empty',
      summary: total ? 'Registru prospectiv, exclusiv simulat.' : 'Nu există încă observații în registru.',
      metrics: { win, loss, void: voidCount, pending: pendingCount, roi,
        roi_display: roi === null ? '—' : new Intl.NumberFormat('ro-RO', {
          style: 'percent', maximumFractionDigits: 2
        }).format(roi) },
      pending: p.data, history: h.data,
      next_history_before: h.next, next_pending_before: p.next,
      sections: [{ title: 'Laborator', rows: [{ label: 'ORION AI', status: 'SIMULARE',
        detail: 'Rezultate prospectiv înregistrate. Fără bani reali sau semnale de pariere.' }] }]
    });
  } catch {
    // Don't include SQL, exception messages or device headers in client replies.
    return response({ error: 'Registrul ORION indisponibil' }, 503);
  }
}
