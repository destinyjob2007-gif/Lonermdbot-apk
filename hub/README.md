# LONER HUB

The small server behind the LONER MD user app and the admin app.
It stores: which phones are running the app (device, number, status, last seen), bug reports, and a few settings (announcement, update info).

## Run it on your Pterodactyl panel
1. Create a new server with the **Node.js** egg (Node 22 or newer, e.g. "Nodejs 24").
2. Upload `server.js` and `package.json` (or push them to a GitHub repo and use the Git variables).
3. Set the main file to `server.js`.
4. Add a variable **ADMIN_TOKEN** - a long random secret (at least 16 characters). This is the password for the admin app. Keep it private.
5. Start it. The console says `LONER HUB listening on :PORT`.
6. Give the server a public address (a domain, or ngrok as before). Test: open `https://your-address/health` - it should show `{"ok":true}`.

Back up `hub.db` now and then (Files tab): it holds all devices and reports.

## What the apps send (privacy)
The user app must tell users, before first use, that it sends: the device model, app version, bot status, the paired WhatsApp number, and any bug report they choose to send (with the last log lines). Nothing else is sent.

## API (JSON)
Device side (headers `X-Device-Id` and `Authorization: Bearer <device token>`):
- `POST /api/register` {deviceId, model, android, appVersion} -> {token}
- `POST /api/heartbeat` {number, status, botUptime, batteryOk, ...} -> {allowed, announcement, minVersion, latestVersion, updateUrl}
- `POST /api/reports` {message, contact, logTail}
- `GET /api/reports/mine`

Admin side (header `Authorization: Bearer <ADMIN_TOKEN>`):
- `GET /api/admin/stats`
- `GET /api/admin/devices?filter=active|blocked&q=search`, `GET /api/admin/devices/:id`
- `POST /api/admin/devices/:id` {blocked, note}   (a blocked device stops its bot at the next heartbeat)
- `GET /api/admin/reports?status=new`, `POST /api/admin/reports/:id` {status: new|seen|fixed|wontfix, reply}, `DELETE /api/admin/reports/:id`
- `GET|POST /api/admin/settings` {announcement, minVersion, latestVersion, updateUrl}
