// Trusted ORION research runner only. Do not mount these functions as HTTP routes.
const canonical = v => typeof v === 'string' && Number.isFinite(Date.parse(v))
  && new Date(v).toISOString() === v;
const text = (value, max) => typeof value === 'string' && !!value.trim() && value.length <= max;
const outcomes = ['1','X','2','VOID'];

export async function registerSimulation(db, p, options={}) {
  const phase=p?.phase ?? 'PREMATCH';
  if (!['PREMATCH','LIVE'].includes(phase) || !p || !Number.isSafeInteger(p.event_id) || p.event_id < 1
      || !text(p.fixture,240) || !text(p.model_version,100) || !text(p.rationale,1000)
      || !canonical(p.kickoff_utc) || !canonical(p.cutoff_utc)
      || !outcomes.slice(0,3).includes(p.choice)
      || !Number.isSafeInteger(p.odds_bp) || p.odds_bp < 10001 || p.odds_bp > 100000000
      || !Array.isArray(p.evidence?.captures) || p.evidence.captures.length < 1
      || p.evidence.captures.length > 32
      || p.evidence.captures.some(x => !canonical(x?.captured_utc) || x.captured_utc > p.cutoff_utc)) {
    throw new TypeError('Invalid prospective simulation');
  }
  const evidence = JSON.stringify(p.evidence);
  if (new TextEncoder().encode(evidence).length > 16384) throw new RangeError('Evidence exceeds 16 KiB');
  return db.prepare(`INSERT INTO orion_predictions_v1
    (event_id,model_version,fixture,kickoff_utc,cutoff_utc,phase,choice,odds_bp,evidence_json,rationale)
    ${options.enforceCaps ? `SELECT ?,?,?,?,?,?,?,?,?,?
    WHERE NOT EXISTS (SELECT 1 FROM orion_predictions_v1 WHERE event_id=? AND model_version=?)
      AND (SELECT count(*) FROM orion_predictions_v1 WHERE registered_utc>=strftime('%Y-%m-%dT%H:%M:%fZ','now','start of day'))<12
      AND (SELECT count(*) FROM orion_predictions_v1 WHERE registered_utc>=strftime('%Y-%m-%dT%H:%M:%fZ',(CAST(strftime('%s','now') AS INTEGER)/300)*300,'unixepoch'))<2`
      : 'VALUES(?,?,?,?,?,?,?,?,?,?)'} RETURNING id,registered_utc`)
    .bind(p.event_id,p.model_version,p.fixture,p.kickoff_utc,p.cutoff_utc,phase,p.choice,p.odds_bp,
      evidence,p.rationale,...(options.enforceCaps?[p.event_id,p.model_version]:[])).first();
}

export async function recordVerifiedOutcome(db, event) {
  if (!event || !Number.isSafeInteger(event.prediction_id) || event.prediction_id < 1
      || event.verified !== true || !outcomes.includes(event.outcome) || !text(event.evidence_ref,500)) {
    throw new TypeError('Outcome requires verified evidence');
  }
  return db.prepare(`INSERT INTO orion_settlements_v1 (prediction_id,outcome,evidence_ref)
    VALUES(?,?,?) RETURNING id,settled_utc`)
    .bind(event.prediction_id,event.outcome,event.evidence_ref).first();
}
