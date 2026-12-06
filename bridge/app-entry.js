'use strict';
/* Starts LONER MD inside the Android app and exposes a tiny control server on 127.0.0.1 for the app. */
const http = require('http');
const Module = require('module');
const PORT = Number(process.argv[2]);
const KEY = String(process.argv[3] || '');

process.chdir(__dirname);

// ---- small gaps between Node 18 (inside the app) and the newer Node the bot was written for
if (!globalThis.crypto) globalThis.crypto = require('crypto').webcrypto;
if (!Promise.withResolvers) Promise.withResolvers = function () { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b; }); return { promise, resolve, reject }; };
if (!Array.prototype.toSorted) Object.defineProperty(Array.prototype, 'toSorted', { value: function (f) { return [...this].sort(f); }, writable: true, configurable: true });
if (!Array.prototype.toReversed) Object.defineProperty(Array.prototype, 'toReversed', { value: function () { return [...this].reverse(); }, writable: true, configurable: true });

// ---- nodejs-mobile has no ICU: TextDecoder with fatal/other encodings and buffer.transcode throw ERR_NO_ICU
(() => {
  const util = require('util'), buffer = require('buffer'), Orig = util.TextDecoder;
  const map = (l) => { l = String(l || 'utf-8').toLowerCase(); return /latin1|iso-8859-1|us-ascii|ascii|windows-1252/.test(l) ? 'latin1' : /utf-?16/.test(l) ? 'utf16le' : 'utf8'; };
  class SafeTextDecoder {
    constructor(label, opts) {
      this._enc = map(label);
      try { this._d = new Orig(label, opts); } catch { try { this._d = new Orig(this._enc === 'utf16le' ? 'utf-16le' : 'utf-8'); } catch { this._d = null; } }
    }
    get encoding() { return this._enc === 'latin1' ? 'windows-1252' : this._enc === 'utf16le' ? 'utf-16le' : 'utf-8'; }
    decode(input, o) {
      if (input == null) return '';
      if (this._d && this._enc !== 'latin1') return this._d.decode(input, o);
      const b = Buffer.isBuffer(input) ? input : ArrayBuffer.isView(input) ? Buffer.from(input.buffer, input.byteOffset, input.byteLength) : Buffer.from(input);
      return b.toString(this._enc);
    }
  }
  util.TextDecoder = SafeTextDecoder; globalThis.TextDecoder = SafeTextDecoder;
  try { buffer.transcode('a', 'utf8', 'utf16le'); } catch { buffer.transcode = (src, from, to) => Buffer.from(Buffer.from(src).toString(from === 'ucs2' ? 'utf16le' : from), to === 'ucs2' ? 'utf16le' : to); }
})();

delete process.env.TELEGRAM_BOT_TOKEN;      // the Telegram front end is not used inside the app
process.env.LONER_APP = '1';

// ---- native modules that cannot exist on Android: load normally if possible, else a harmless stand-in
const NATIVE = new Set(['sharp', 'sqlite3', 'ffmpeg-static', '@ffmpeg-installer/ffmpeg']);
const realLoad = Module._load;
function standIn(name) {
  if (name === 'ffmpeg-static') return '';
  if (name === '@ffmpeg-installer/ffmpeg') return { path: '', version: '0' };
  const fail = () => { throw new Error(`${name} is not available in the Android app`); };
  const p = new Proxy(fail, { get: (t, k) => (k === 'then' || k === Symbol.toPrimitive ? undefined : p), apply: fail, construct: fail });
  return p;
}
Module._load = function (request, parent, isMain) {
  try { return realLoad.apply(this, arguments); }
  catch (e) { if (NATIVE.has(request)) return standIn(request); throw e; }
};

// ---- log capture
const ring = []; let seq = 0;
const state = { ready: false, code: '', error: '' };
const strip = (s) => String(s).replace(/\x1b\[[0-9;]*[A-Za-z]/g, '').replace(/\r/g, '');
function push(args) {
  const text = strip(args.map((a) => (typeof a === 'string' ? a : (a && a.stack) || JSON.stringify(a))).join(' ')).trim();
  if (!text) return;
  for (const line of text.split('\n').slice(0, 6)) { ring.push({ s: ++seq, t: line.slice(0, 300) }); }
  while (ring.length > 400) ring.shift();
  if (text.includes('LONER MD BOT STARTED')) state.ready = true;
}
for (const k of ['log', 'info', 'warn', 'error']) {
  const orig = console[k].bind(console);
  console[k] = (...a) => { try { push(a); } catch {} orig(...a); };
}
console.clear = () => {};
process.on('uncaughtException', (e) => { state.error = String(e && e.message || e); console.error('uncaught:', e); });
process.on('unhandledRejection', (e) => { console.error('unhandled:', e); });

// ---- control server
const api = () => global.__LONER_API;
const connected = () => { try { for (const s of api().activeWhatsAppConnections.values()) if (s && s.user) return true; } catch {} return false; };
const readBody = (req) => new Promise((r) => { let b = ''; req.on('data', (c) => { b += c; if (b.length > 4096) req.destroy(); }); req.on('end', () => { try { r(JSON.parse(b || '{}')); } catch { r({}); } }); });
const send = (res, code, o) => { const b = JSON.stringify(o); res.writeHead(code, { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(b) }); res.end(b); };

http.createServer(async (req, res) => {
  if (req.headers['x-key'] !== KEY) return send(res, 403, { error: 'no' });
  const u = new URL(req.url, 'http://x');
  if (req.method === 'GET' && u.pathname === '/state') {
    const since = Number(u.searchParams.get('since')) || 0;
    return send(res, 200, { ready: state.ready, connected: connected(), code: state.code, error: state.error, logs: ring.filter((l) => l.s > since).slice(-80) });
  }
  if (req.method === 'POST' && u.pathname === '/pair') {
    const { number } = await readBody(req);
    if (!/^\d{8,16}$/.test(String(number || ''))) return send(res, 400, { error: 'bad number' });
    if (!state.ready || !api()) return send(res, 503, { error: 'not ready' });
    state.code = ''; state.error = '';
    try {
      await api().startWhatsAppBot(String(number), null, {
        onCode: (c) => { state.code = String(c); console.log('Pairing code ready'); },
        onError: (e) => { state.error = String(e && e.message || e); console.log('Pairing failed:', state.error); }
      });
      return send(res, 200, { ok: true });
    } catch (e) { state.error = String(e.message || e); return send(res, 500, { error: state.error }); }
  }
  if (req.method === 'POST' && u.pathname === '/quit') { send(res, 200, { ok: true }); return setTimeout(() => process.exit(0), 100); }
  send(res, 404, { error: 'not found' });
}).listen(PORT, '127.0.0.1', () => {
  console.log('Engine bridge ready, starting LONER MD...');
  // The bot does `makeWASocket = baileys.default`. The CommonJS copy of Baileys made at build time exports its
  // functions by name, so on Node 18 `.default` is the whole module instead of the function. Fix that line once.
  try {
    const fs = require('fs'), f = require('path').join(__dirname, 'index.js');
    const from = 'makeWASocket = baileys.default;';
    let src = fs.readFileSync(f, 'utf8');
    if (src.includes(from)) {
      src = src.replace(from, "makeWASocket = typeof baileys.default === 'function' ? baileys.default : ((baileys.default && baileys.default.default) || baileys.makeWASocket);");
      fs.writeFileSync(f, src);
    }
  } catch (e) { console.error('patch skipped:', e.message); }
  try { require('./index.js'); } catch (e) { state.error = String(e.message || e); console.error('Could not load the bot:', e); }
});
