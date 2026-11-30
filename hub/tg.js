/* Telegram admin panel for LONER HUB. Long polling, so no public webhook is needed. */
module.exports = function startTelegram({ db, now, esc, clip, getSetting, setSetting, ACTIVE_SECS, TG_TOKEN, TG_API, ADMIN_IDS }) {
  const api = async (method, body) => {
    const r = await fetch(`${TG_API}/bot${TG_TOKEN}/${method}`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body || {}) });
    const j = await r.json().catch(() => ({}));
    if (!j.ok) throw new Error(`${method}: ${j.description || r.status}`);
    return j.result;
  };
  const isAdminId = (id) => ADMIN_IDS.includes(String(id));
  const pending = new Map(); // chatId -> { type:'reply'|'announce'|'note', id }
  const kb = (rows) => ({ inline_keyboard: rows.map((r) => r.map(([text, data]) => ({ text, callback_data: data }))) });
  const say = (chat, text, rows, edit) => {
    const body = { chat_id: chat, text: text.slice(0, 3900), parse_mode: 'HTML', disable_web_page_preview: true, reply_markup: rows ? kb(rows) : undefined };
    if (edit) return api('editMessageText', { ...body, message_id: edit }).catch(() => api('sendMessage', body));
    return api('sendMessage', body);
  };
  const ago = (t) => { const s = now() - t; return s < 60 ? 'now' : s < 3600 ? `${Math.floor(s / 60)}m ago` : s < 86400 ? `${Math.floor(s / 3600)}h ago` : `${Math.floor(s / 86400)}d ago`; };
  const one = (sql, ...a) => db.prepare(sql).get(...a).c;
  const sid = (d) => d.id.slice(0, 8);
  const dev = (key) => db.prepare('SELECT * FROM devices WHERE id LIKE ? OR number=? ORDER BY last_seen DESC LIMIT 1').get(`${String(key).replace(/[%_]/g, '')}%`, String(key).replace(/\D/g, '') || '-');

  const MAIN = [[['📊 Stats', 'm:stats'], ['🟢 Active', 'm:active:0']], [['👥 All users', 'm:users:0'], ['🐞 Reports', 'm:reports:new:0']], [['📣 Announcement', 'm:ann'], ['⬆️ Update info', 'm:ver']]];
  const home = (chat, edit) => {
    const t = now();
    return say(chat, `<b>LONER MD admin</b>\n\n👥 ${one('SELECT COUNT(*) c FROM devices')} devices · 🟢 ${one('SELECT COUNT(*) c FROM devices WHERE last_seen>=?', t - ACTIVE_SECS)} online\n🐞 ${one("SELECT COUNT(*) c FROM reports WHERE status='new'")} new reports`, MAIN, edit);
  };
  const stats = (chat, edit) => {
    const t = now();
    return say(chat, [
      '<b>📊 Stats</b>', '',
      `Devices: <b>${one('SELECT COUNT(*) c FROM devices')}</b>  (new in 24h: ${one('SELECT COUNT(*) c FROM devices WHERE first_seen>=?', t - 86400)})`,
      `Online now: <b>${one('SELECT COUNT(*) c FROM devices WHERE last_seen>=?', t - ACTIVE_SECS)}</b>`,
      `Bot running: <b>${one("SELECT COUNT(*) c FROM devices WHERE status='running' AND last_seen>=?", t - ACTIVE_SECS)}</b>`,
      `Numbers linked: <b>${one("SELECT COUNT(*) c FROM devices WHERE number IS NOT NULL AND number<>''")}</b>`,
      `Blocked: <b>${one('SELECT COUNT(*) c FROM devices WHERE blocked=1')}</b>`,
      `Reports: <b>${one("SELECT COUNT(*) c FROM reports WHERE status='new'")}</b> new / ${one('SELECT COUNT(*) c FROM reports')} total`
    ].join('\n'), [[['⬅️ Menu', 'm:home']]], edit);
  };
  const PAGE = 8;
  const devLine = (d) => `${d.last_seen >= now() - ACTIVE_SECS ? '🟢' : '⚪'}${d.blocked ? '⛔' : ''} ${d.number ? '+' + esc(d.number) : '<i>no number</i>'} · ${esc(d.model || '?')} · ${ago(d.last_seen)}`;
  const list = (chat, kind, page, edit) => {
    const where = kind === 'active' ? 'WHERE last_seen>=?' : '', args = kind === 'active' ? [now() - ACTIVE_SECS] : [];
    const total = db.prepare(`SELECT COUNT(*) c FROM devices ${where}`).get(...args).c;
    const rows = db.prepare(`SELECT * FROM devices ${where} ORDER BY last_seen DESC LIMIT ${PAGE} OFFSET ${page * PAGE}`).all(...args);
    const nav = [];
    if (page > 0) nav.push(['◀️', `m:${kind}:${page - 1}`]);
    if ((page + 1) * PAGE < total) nav.push(['▶️', `m:${kind}:${page + 1}`]);
    const buttons = rows.map((d) => [[(d.number ? '+' + d.number : d.model || sid(d)).slice(0, 30), `d:${sid(d)}`]]);
    return say(chat, `<b>${kind === 'active' ? '🟢 Active' : '👥 All'} devices</b> (${total})\n\n` + (rows.map(devLine).join('\n') || 'Nobody yet.') + '\n\n<i>Tap one to open it.</i>', [...buttons, ...(nav.length ? [nav] : []), [['⬅️ Menu', 'm:home']]], edit);
  };
  const showDevice = (chat, key, edit) => {
    const d = dev(key); if (!d) return say(chat, 'Device not found.', [[['⬅️ Menu', 'm:home']]], edit);
    const nrep = one('SELECT COUNT(*) c FROM reports WHERE device_id=?', d.id);
    const lines = [`<b>${d.number ? '+' + esc(d.number) : 'No number yet'}</b> ${d.blocked ? '⛔ blocked' : ''}`, '',
      `Phone: ${esc(d.model || '?')} (Android ${esc(d.android || '?')})`, `App: ${esc(d.app_version || '?')}`,
      `Bot: ${esc(d.status || '?')}${d.bot_uptime ? ` · up ${Math.floor(d.bot_uptime / 3600)}h ${Math.floor((d.bot_uptime % 3600) / 60)}m` : ''}`,
      `Battery exempt: ${d.battery_ok == null ? '?' : d.battery_ok ? 'yes' : 'no ⚠️'}`, `Last seen: ${ago(d.last_seen)}`, `First seen: ${new Date(d.first_seen * 1000).toISOString().slice(0, 10)}`,
      `Reports: ${nrep}`, d.note ? `Note: ${esc(d.note)}` : '', `ID: <code>${esc(sid(d))}</code>`].filter((x) => x !== '');
    return say(chat, lines.join('\n'), [[[d.blocked ? '✅ Unblock' : '⛔ Block', `d:${sid(d)}:${d.blocked ? 'u' : 'b'}`], ['📝 Note', `d:${sid(d)}:n`]], [['⬅️ All users', 'm:users:0'], ['Menu', 'm:home']]], edit);
  };
  const reportText = (r) => {
    const d = db.prepare('SELECT model,android FROM devices WHERE id=?').get(r.device_id) || {};
    return [`<b>🐞 Report #${r.id}</b> · ${esc(r.status)}`, '', `From: ${r.number ? '+' + esc(r.number) : 'unlinked'} · ${esc(d.model || '?')} · app ${esc(r.app_version || '?')}`,
      r.contact ? `Contact: ${esc(r.contact)}` : '', `When: ${ago(r.created)}`, '', esc(r.message),
      r.log_tail ? `\n<pre>${esc(r.log_tail.slice(-1200))}</pre>` : '', r.reply ? `\n↩️ Your reply: ${esc(r.reply)}` : ''].filter((x) => x !== '').join('\n');
  };
  const reportKb = (r) => [[['👀 Seen', `r:${r.id}:seen`], ['✅ Fixed', `r:${r.id}:fixed`], ['🚫 Won\'t fix', `r:${r.id}:wontfix`]], [['↩️ Reply to user', `r:${r.id}:reply`], ['🗑 Delete', `r:${r.id}:del`]], [['📱 Device', `d:${(r.device_id || '').slice(0, 8)}`], ['⬅️ Reports', 'm:reports:new:0']]];
  const reports = (chat, st, page, edit) => {
    const where = st === 'new' ? "WHERE status='new'" : '';
    const total = one(`SELECT COUNT(*) c FROM reports ${where}`);
    const rows = db.prepare(`SELECT * FROM reports ${where} ORDER BY id DESC LIMIT ${PAGE} OFFSET ${page * PAGE}`).all();
    const nav = [];
    if (page > 0) nav.push(['◀️', `m:reports:${st}:${page - 1}`]);
    if ((page + 1) * PAGE < total) nav.push(['▶️', `m:reports:${st}:${page + 1}`]);
    return say(chat, `<b>🐞 ${st === 'new' ? 'New reports' : 'All reports'}</b> (${total})` + (rows.length ? '' : '\n\nNothing here.'),
      [...rows.map((r) => [[`#${r.id} ${r.status === 'new' ? '🆕' : ''} ${(r.message || '').replace(/\s+/g, ' ').slice(0, 34)}`, `r:${r.id}`]]), ...(nav.length ? [nav] : []), [[st === 'new' ? 'Show all' : 'Show new only', `m:reports:${st === 'new' ? 'all' : 'new'}:0`], ['⬅️ Menu', 'm:home']]], edit);
  };
  const ann = (chat, edit) => say(chat, `<b>📣 Announcement</b>\n\nShown on every user's home screen.\n\nCurrent: ${getSetting('announcement') ? esc(getSetting('announcement')) : '<i>none</i>'}`, [[['✏️ Set new', 'a:set'], ['🧹 Clear', 'a:clear']], [['⬅️ Menu', 'm:home']]], edit);
  const ver = (chat, edit) => say(chat, `<b>⬆️ Update info</b>\n\nLatest version code: <b>${esc(getSetting('latestVersion') || 'not set')}</b>\nDownload link: ${esc(getSetting('updateUrl') || 'not set')}\n\nUsers on an older build see an "Update available" card.\nSet with:\n<code>/version 12 https://link-to-apk</code>`, [[['⬅️ Menu', 'm:home']]], edit);

  async function onMessage(m) {
    const chat = m.chat.id, text = (m.text || '').trim();
    if (!isAdminId(m.from?.id)) return say(chat, 'This bot is private.');
    const p = pending.get(chat);
    if (p && text && !text.startsWith('/')) {
      pending.delete(chat);
      if (p.type === 'announce') { setSetting('announcement', clip(text, 1000)); await say(chat, '📣 Announcement is live.'); return ann(chat); }
      if (p.type === 'reply') { db.prepare('UPDATE reports SET reply=?, status=CASE WHEN status=\'new\' THEN \'seen\' ELSE status END WHERE id=?').run(clip(text, 2000), p.id); await say(chat, '↩️ Reply saved. The user sees it in the app.'); return reportOne(chat, p.id); }
      if (p.type === 'note') { db.prepare('UPDATE devices SET note=? WHERE id LIKE ?').run(clip(text, 500), p.id + '%'); await say(chat, '📝 Note saved.'); return showDevice(chat, p.id); }
    }
    const [cmd, ...rest] = text.split(/\s+/), arg = rest.join(' ');
    switch (cmd.replace(/@\w+$/, '')) {
      case '/start': case '/menu': case '/help': return home(chat);
      case '/stats': return stats(chat);
      case '/users': return list(chat, 'users', 0);
      case '/active': return list(chat, 'active', 0);
      case '/reports': return reports(chat, 'new', 0);
      case '/report': return reportOne(chat, Number(arg));
      case '/user': return showDevice(chat, arg);
      case '/announce': if (!arg) { pending.set(chat, { type: 'announce' }); return say(chat, 'Send the announcement text now.'); } setSetting('announcement', clip(arg, 1000)); return say(chat, '📣 Announcement is live.');
      case '/clearannounce': setSetting('announcement', ''); return say(chat, 'Announcement cleared.');
      case '/block': case '/unblock': { const d = dev(arg); if (!d) return say(chat, 'Use: ' + cmd + ' <number or id>'); db.prepare('UPDATE devices SET blocked=? WHERE id=?').run(cmd === '/block' ? 1 : 0, d.id); return showDevice(chat, sid(d)); }
      case '/version': { const [code, url] = rest; if (!/^\d+$/.test(code || '')) return say(chat, 'Use: /version 12 https://link'); setSetting('latestVersion', code); if (url) setSetting('updateUrl', clip(url, 500)); return ver(chat); }
      case '/broadcast': return say(chat, 'Use /announce, it shows inside the app for everyone.');
      default: return home(chat);
    }
  }
  const reportOne = (chat, id, edit) => { const r = db.prepare('SELECT * FROM reports WHERE id=?').get(id); return r ? say(chat, reportText(r), reportKb(r), edit) : say(chat, 'Report not found.'); };

  async function onCallback(q) {
    const chat = q.message?.chat.id, mid = q.message?.message_id;
    if (!isAdminId(q.from?.id)) return api('answerCallbackQuery', { callback_query_id: q.id, text: 'Not allowed' });
    api('answerCallbackQuery', { callback_query_id: q.id }).catch(() => {});
    const [k, a, b, c] = q.data.split(':');
    if (k === 'm') {
      if (a === 'home') return home(chat, mid);
      if (a === 'stats') return stats(chat, mid);
      if (a === 'active' || a === 'users') return list(chat, a, Number(b) || 0, mid);
      if (a === 'reports') return reports(chat, b || 'new', Number(c) || 0, mid);
      if (a === 'ann') return ann(chat, mid);
      if (a === 'ver') return ver(chat, mid);
    }
    if (k === 'd') {
      if (!b) return showDevice(chat, a, mid);
      const d = dev(a); if (!d) return;
      if (b === 'b' || b === 'u') { db.prepare('UPDATE devices SET blocked=? WHERE id=?').run(b === 'b' ? 1 : 0, d.id); return showDevice(chat, a, mid); }
      if (b === 'n') { pending.set(chat, { type: 'note', id: a }); return say(chat, 'Send the note for this device.'); }
    }
    if (k === 'r') {
      const id = Number(a);
      if (!b) return reportOne(chat, id, mid);
      if (['seen', 'fixed', 'wontfix'].includes(b)) { db.prepare('UPDATE reports SET status=? WHERE id=?').run(b, id); return reportOne(chat, id, mid); }
      if (b === 'reply') { pending.set(chat, { type: 'reply', id }); return say(chat, `Type your reply to report #${id}. The user will see it inside the app.`); }
      if (b === 'del') return say(chat, `Delete report #${id}?`, [[['Yes, delete', `r:${id}:delyes`], ['Cancel', `r:${id}`]]], mid);
      if (b === 'delyes') { db.prepare('DELETE FROM reports WHERE id=?').run(id); return reports(chat, 'new', 0, mid); }
    }
    if (k === 'a') {
      if (a === 'set') { pending.set(chat, { type: 'announce' }); return say(chat, 'Send the announcement text now.'); }
      if (a === 'clear') { setSetting('announcement', ''); return ann(chat, mid); }
    }
  }

  async function notifyAdmins(text, rows) { for (const id of ADMIN_IDS) await say(id, text, rows).catch((e) => console.error('[tg] send failed:', e.message)); }
  async function notifyReport(id) {
    const r = db.prepare('SELECT * FROM reports WHERE id=?').get(id); if (!r) return;
    await notifyAdmins(reportText(r), reportKb(r));
  }

  let offset = 0, stopped = false;
  (async function loop() {
    while (!stopped) {
      try {
        const ups = await api('getUpdates', { offset, timeout: 50, allowed_updates: ['message', 'callback_query'] });
        for (const u of ups) {
          offset = u.update_id + 1;
          try { if (u.message) await onMessage(u.message); else if (u.callback_query) await onCallback(u.callback_query); }
          catch (e) { console.error('[tg] handler error:', e.message); }
        }
      } catch (e) {
        console.error('[tg] poll error:', e.message);
        await new Promise((r) => setTimeout(r, /409/.test(e.message) ? 15000 : 4000));
      }
    }
  })();
  api('setMyCommands', { commands: [['menu', 'Open the admin panel'], ['stats', 'Numbers at a glance'], ['users', 'All devices'], ['active', 'Online now'], ['reports', 'New bug reports'], ['announce', 'Set announcement'], ['block', 'Block a number or id'], ['unblock', 'Unblock']].map(([command, description]) => ({ command, description })) }).catch(() => {});
  console.log('Telegram admin panel running for', ADMIN_IDS.length, 'admin(s)');
  return { notifyAdmins, notifyReport, stop: () => { stopped = true; } };
};
