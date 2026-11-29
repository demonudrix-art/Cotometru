import { createServer } from 'node:http';
import { timingSafeEqual } from 'node:crypto';
import { openD1 } from './sqlite-d1.mjs';
import { x57Endpoint } from '../workers/sb-radar-x57-corea-v1.mjs';

// Offline archive API only. No ingestion, notifications or cloud calls.
const path = process.env.SBRADAR_DB;
const token = process.env.SBRADAR_API_TOKEN;
const port = Number(process.env.PORT || 8080);
if (!path || !token || token.length < 32 || !Number.isInteger(port) || port < 1 || port > 65535) {
  throw new Error('Set SBRADAR_DB, a private SBRADAR_API_TOKEN (32+ chars), and a valid PORT');
}
const db = openD1(path);
const expected = Buffer.from('Bearer ' + token);
const authorized = value => {
  const actual = Buffer.from(value || '');
  return actual.length === expected.length && timingSafeEqual(actual, expected);
};
// Fail startup on a missing schema rather than displaying false zero counts.
await x57Endpoint({ DB: db });
const server = createServer(async (req, res) => {
  res.setHeader('Cache-Control', 'no-store');
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  const reply = (status, data) => { res.statusCode = status; res.end(JSON.stringify(data)); };
  if (req.method !== 'GET') return reply(405, { error: 'method_not_allowed' });
  if (req.url === '/health') return reply(200, { ok: true, mode: 'archive_readonly', live: false, fcm: false });
  if (!authorized(req.headers.authorization)) return reply(401, { error: 'unauthorized' });
  if (req.url !== '/api/mobile/x57-corea') return reply(404, { error: 'not_found' });
  try {
    const result = await x57Endpoint({ DB: db });
    res.statusCode = result.status;
    res.setHeader('X-SB-Radar-Mode', 'archive-readonly');
    res.end(await result.text());
  } catch { reply(503, { ok: false, error: 'archive_unavailable' }); }
});
server.listen(port, '127.0.0.1');
for (const signal of ['SIGINT', 'SIGTERM']) process.once(signal, () => server.close(() => db.close()));
