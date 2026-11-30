/**
 * LONER HUB - small backend for the LONER MD user app and the admin app.
 * No packages to install: uses Node's own http + node:sqlite (Node 22.5 or newer).
 *
 * Environment variables:
 *   ADMIN_TOKEN   (required) secret for the admin app. Long and random.
 *   PORT          port to listen on (default 3000)
 *   DB_FILE       database file (default ./hub.db)
 *   ACTIVE_SECS   a device counts as "active" if it checked in within this many seconds (default 180)
 */
const http = require('http');
const crypto = require('crypto');
const { DatabaseSync } = require('node:sqlite');

const PORT = Number(process.env.PORT || process.env.SERVER_PORT || 3000);
const ADMIN_TOKEN = process.env.ADMIN_TOKEN || '';
const ACTIVE_SECS = Number(process.env.ACTIVE_SECS || 180);
if (ADMIN_TOKEN.length < 16) { console.error('Set ADMIN_TOKEN (at least 16 characters) before starting.'); process.exit(1); }

const db = new DatabaseSync(process.env.DB_FILE || './hub.db');
db.exec(`
CREATE TABLE IF NOT EXISTS devices (
  id TEXT PRIMARY KEY, token_hash TEXT NOT NULL, model TEXT, android TEXT, app_version TEXT,
  number TEXT, status TEXT, bot_uptime INTEGER, battery_ok INTEGER,
  first_seen INTEGER, last_seen INTEGER, blocked INTEGER DEFAULT 0, note TEXT
);
CREATE TABLE IF NOT EXISTS reports (
  id INTEGER PRIMARY KEY AUTOINCREMENT, device_id TEXT, number TEXT, contact TEXT, message TEXT, log_tail TEXT,
  app_version TEXT, created INTEGER, status TEXT DEFAULT 'new', reply TEXT
);
CREATE TABLE IF NOT EXISTS settings (key TEXT PRIMARY KEY, value TEXT);
CREATE INDEX IF NOT EXISTS idx_reports_created ON reports(created);
`);

const now = () => Math.floor(Date.now() / 1000);
const sha = (s) => crypto.createHash('sha256').update(s).digest('hex');
const safeEq = (a, b) => { const x = Buffer.from(String(a)), y = Buffer.from(String(b)); return x.length === y.length && crypto.timingSafeEqual(x, y); };
const getSetting = (k, d = '') => db.prepare('SELECT value FROM settings WHERE key=?').get(k)?.value ?? d;
const setSetting = (k, v) => db.prepare('INSERT INTO settings(key,value) VALUES(?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value').run(k, String(v));

// ---- tiny rate limiter (per IP + route group)
const hits = new Map();
function limited(ip, group, max, windowSec) {
  const k = group + '|' + ip, t = now(), e = hits.get(k);
  if (!e || t - e.t > windowSec) { hits.set(k, { t, n: 1 }); return false; }
  return ++e.n > max;
}
setInterval(() => { const t = now(); for (const [k, e] of hits) if (t - e.t > 3600) hits.delete(k); }, 600000).unref();

function send(res, code, obj) {
  const body = JSON.stringify(obj);
  res.writeHead(code, { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(body), 'Cache-Control': 'no-store' });
  res.end(body);
}
function readJson(req, max = 64 * 1024) {
  return new Promise((resolve, reject) => {
    let size = 0; const chunks = [];
    req.on('data', (c) => { size += c.length; if (size > max) { reject(Object.assign(new Error('too large'), { code: 413 })); req.destroy(); } else chunks.push(c); });
    req.on('end', () => { try { resolve(chunks.length ? JSON.parse(Buffer.concat(chunks).toString('utf8')) : {}); } catch { reject(Object.assign(new Error('bad json'), { code: 400 })); } });
    req.on('error', reject);
  });
}
const clip = (v, n) => (v == null ? null : String(v).slice(0, n));
const isAdmin = (req) => { const h = req.headers.authorization || ''; return h.startsWith('Bearer ') && safeEq(h.slice(7), ADMIN_TOKEN); };
function device(req) {
  const id = clip(req.headers['x-device-id'], 64), tok = (req.headers.authorization || '').replace(/^Bearer /, '');
  if (!id || !tok) return null;
  const row = db.prepare('SELECT * FROM devices WHERE id=?').get(id);
  return row && safeEq(row.token_hash, sha(tok)) ? row : null;
}
const publicDevice = (d) => ({
  id: d.id, model: d.model, android: d.android, appVersion: d.app_version, number: d.number, status: d.status,
  botUptime: d.bot_uptime, batteryOk: d.battery_ok == null ? null : !!d.battery_ok,
  firstSeen: d.first_seen, lastSeen: d.last_seen, blocked: !!d.blocked, note: d.note, active: now() - d.last_seen <= ACTIVE_SECS
});

const routes = [];
const route = (method, pattern, fn) => routes.push({ method, re: new RegExp('^' + pattern.replace(/:(\w+)/g, '(?<$1>[^/]+)') + '$'), fn });

// ===================== device side =====================
// First start of the app: get a secret token (shown once, kept on the phone).
route('POST', '/api/register', async (req, res, p, body, ip) => {
  if (limited(ip, 'register', 20, 3600)) return send(res, 429, { error: 'slow down' });
  const id = clip(body.deviceId, 64);
  if (!id || id.length < 8) return send(res, 400, { error: 'deviceId required' });
  if (db.prepare('SELECT 1 FROM devices WHERE id=?').get(id)) return send(res, 409, { error: 'already registered' });
  const token = crypto.randomBytes(24).toString('hex'), t = now();
  db.prepare('INSERT INTO devices(id,token_hash,model,android,app_version,status,first_seen,last_seen) VALUES(?,?,?,?,?,?,?,?)')
    .run(id, sha(token), clip(body.model, 80), clip(body.android, 20), clip(body.appVersion, 20), 'new', t, t);
  send(res, 201, { token });
});

// Every minute or so while the app is running.
route('POST', '/api/heartbeat', async (req, res, p, body, ip) => {
  const d = device(req); if (!d) return send(res, 401, { error: 'unknown device' });
  if (limited(ip, 'hb', 120, 60)) return send(res, 429, { error: 'slow down' });
  db.prepare('UPDATE devices SET model=?, android=?, app_version=?, number=?, status=?, bot_uptime=?, battery_ok=?, last_seen=? WHERE id=?')
    .run(clip(body.model, 80) ?? d.model, clip(body.android, 20) ?? d.android, clip(body.appVersion, 20) ?? d.app_version,
      clip(body.number, 24) ?? d.number, clip(body.status, 20) ?? d.status, Number.isFinite(body.botUptime) ? Math.floor(body.botUptime) : d.bot_uptime,
      body.batteryOk == null ? d.battery_ok : (body.batteryOk ? 1 : 0), now(), d.id);
  send(res, 200, { allowed: !d.blocked, announcement: getSetting('announcement'), minVersion: getSetting('minVersion'), latestVersion: getSetting('latestVersion'), updateUrl: getSetting('updateUrl') });
});

// "Report a bug" button.
route('POST', '/api/reports', async (req, res, p, body, ip) => {
  const d = device(req); if (!d) return send(res, 401, { error: 'unknown device' });
  if (limited(ip, 'report', 10, 3600)) return send(res, 429, { error: 'too many reports, try again later' });
  const message = clip(body.message, 4000);
  if (!message || message.trim().length < 5) return send(res, 400, { error: 'describe the problem (at least 5 characters)' });
  const r = db.prepare('INSERT INTO reports(device_id,number,contact,message,log_tail,app_version,created) VALUES(?,?,?,?,?,?,?)')
    .run(d.id, d.number, clip(body.contact, 120), message, clip(body.logTail, 8000), d.app_version, now());
  send(res, 201, { id: Number(r.lastInsertRowid) });
});

// The user can see replies you wrote to their reports.
route('GET', '/api/reports/mine', async (req, res) => {
  const d = device(req); if (!d) return send(res, 401, { error: 'unknown device' });
  const rows = db.prepare('SELECT id,message,status,reply,created FROM reports WHERE device_id=? ORDER BY id DESC LIMIT 30').all(d.id);
  send(res, 200, { reports: rows });
});

// ===================== admin side =====================
const admin = (fn) => async (req, res, p, body, ip) => {
  if (limited(ip, 'admin-auth', 60, 60)) return send(res, 429, { error: 'slow down' });
  if (!isAdmin(req)) return send(res, 401, { error: 'wrong admin token' });
  return fn(req, res, p, body, ip);
};

route('GET', '/api/admin/stats', admin(async (req, res) => {
  const t = now(), one = (sql, ...a) => db.prepare(sql).get(...a).c;
  send(res, 200, {
    totalDevices: one('SELECT COUNT(*) c FROM devices'),
    activeNow: one('SELECT COUNT(*) c FROM devices WHERE last_seen>=?', t - ACTIVE_SECS),
    running: one("SELECT COUNT(*) c FROM devices WHERE status='running' AND last_seen>=?", t - ACTIVE_SECS),
    paired: one("SELECT COUNT(*) c FROM devices WHERE number IS NOT NULL AND number<>''"),
    newToday: one('SELECT COUNT(*) c FROM devices WHERE first_seen>=?', t - 86400),
    newReports: one("SELECT COUNT(*) c FROM reports WHERE status='new'"),
    blocked: one('SELECT COUNT(*) c FROM devices WHERE blocked=1'),
    serverTime: t
  });
}));

route('GET', '/api/admin/devices', admin(async (req, res) => {
  const u = new URL(req.url, 'http://x'), q = (u.searchParams.get('q') || '').trim(), only = u.searchParams.get('filter');
  let sql = 'SELECT * FROM devices', where = [], args = [];
  if (q) { where.push('(number LIKE ? OR model LIKE ? OR id LIKE ?)'); args.push(`%${q}%`, `%${q}%`, `%${q}%`); }
  if (only === 'active') { where.push('last_seen>=?'); args.push(now() - ACTIVE_SECS); }
  if (only === 'blocked') where.push('blocked=1');
  if (where.length) sql += ' WHERE ' + where.join(' AND ');
  sql += ' ORDER BY last_seen DESC LIMIT 500';
  send(res, 200, { devices: db.prepare(sql).all(...args).map(publicDevice) });
}));

route('GET', '/api/admin/devices/:id', admin(async (req, res, p) => {
  const d = db.prepare('SELECT * FROM devices WHERE id=?').get(p.id);
  if (!d) return send(res, 404, { error: 'not found' });
  const reports = db.prepare('SELECT id,message,status,created FROM reports WHERE device_id=? ORDER BY id DESC LIMIT 20').all(d.id);
  send(res, 200, { device: publicDevice(d), reports });
}));

// block / unblock / add a note. A blocked device is told "allowed:false" on its next heartbeat and stops its bot.
route('POST', '/api/admin/devices/:id', admin(async (req, res, p, body) => {
  const d = db.prepare('SELECT 1 FROM devices WHERE id=?').get(p.id);
  if (!d) return send(res, 404, { error: 'not found' });
  if (body.blocked != null) db.prepare('UPDATE devices SET blocked=? WHERE id=?').run(body.blocked ? 1 : 0, p.id);
  if (body.note != null) db.prepare('UPDATE devices SET note=? WHERE id=?').run(clip(body.note, 500), p.id);
  send(res, 200, { ok: true });
}));

route('GET', '/api/admin/reports', admin(async (req, res) => {
  const u = new URL(req.url, 'http://x'), st = u.searchParams.get('status');
  const rows = st
    ? db.prepare('SELECT * FROM reports WHERE status=? ORDER BY id DESC LIMIT 200').all(st)
    : db.prepare('SELECT * FROM reports ORDER BY id DESC LIMIT 200').all();
  send(res, 200, { reports: rows });
}));

// mark as seen / fixed, and write a reply the user can read in the app
route('POST', '/api/admin/reports/:id', admin(async (req, res, p, body) => {
  const r = db.prepare('SELECT 1 FROM reports WHERE id=?').get(Number(p.id));
  if (!r) return send(res, 404, { error: 'not found' });
  if (body.status && ['new', 'seen', 'fixed', 'wontfix'].includes(body.status)) db.prepare('UPDATE reports SET status=? WHERE id=?').run(body.status, Number(p.id));
  if (body.reply != null) db.prepare('UPDATE reports SET reply=? WHERE id=?').run(clip(body.reply, 2000), Number(p.id));
  send(res, 200, { ok: true });
}));

route('DELETE', '/api/admin/reports/:id', admin(async (req, res, p) => {
  db.prepare('DELETE FROM reports WHERE id=?').run(Number(p.id));
  send(res, 200, { ok: true });
}));

// announcement shown inside every user's app, plus update info
route('GET', '/api/admin/settings', admin(async (req, res) => {
  send(res, 200, { announcement: getSetting('announcement'), minVersion: getSetting('minVersion'), latestVersion: getSetting('latestVersion'), updateUrl: getSetting('updateUrl') });
}));
route('POST', '/api/admin/settings', admin(async (req, res, p, body) => {
  for (const k of ['announcement', 'minVersion', 'latestVersion', 'updateUrl']) if (body[k] != null) setSetting(k, clip(body[k], 1000));
  send(res, 200, { ok: true });
}));

route('GET', '/health', async (req, res) => send(res, 200, { ok: true }));

const server = http.createServer(async (req, res) => {
  const ip = (req.headers['x-forwarded-for'] || req.socket.remoteAddress || '').toString().split(',')[0].trim();
  try {
    const path = new URL(req.url, 'http://x').pathname.replace(/\/+$/, '') || '/';
    for (const r of routes) {
      if (r.method !== req.method) continue;
      const m = r.re.exec(path); if (!m) continue;
      const body = (req.method === 'POST' || req.method === 'PUT') ? await readJson(req) : {};
      return await r.fn(req, res, m.groups || {}, body, ip);
    }
    send(res, 404, { error: 'not found' });
  } catch (e) {
    if (e.code === 413 || e.code === 400) return send(res, e.code, { error: e.message });
    console.error('[hub] error:', e);
    send(res, 500, { error: 'server error' });
  }
});
server.listen(PORT, '0.0.0.0', () => console.log(`LONER HUB listening on :${PORT}`));
