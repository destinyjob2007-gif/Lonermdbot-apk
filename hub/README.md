# LONER HUB (Telegram admin)

A tiny always-on server. The app talks to it; you run the whole admin panel from a Telegram bot.
No `npm install` needed. Needs Node 22.5+.

## Set up
1. In Telegram open @BotFather -> /newbot -> copy the token. **Make a NEW bot** (the one your WhatsApp bot uses can't be shared).
2. Open @userinfobot to get your numeric Telegram id.
3. Run it (on your VPS):

```bash
export TELEGRAM_BOT_TOKEN="123456:ABC..."
export ADMIN_IDS="your_telegram_id"
node server.js
```
Keep it running with pm2: `npm i -g pm2 && pm2 start server.js --name loner-hub && pm2 save`
(set the two variables with `pm2 start ... --update-env` or in an ecosystem file).

4. The phones must reach it over https. Easiest on your VPS:
   - with a domain: `caddy reverse-proxy --from hub.yourdomain.com --to localhost:3000`
   - without a domain: `cloudflared tunnel --url http://localhost:3000` (the link changes if it restarts, so a domain is better).
5. Put that https address in the GitHub secret `HUB_URL` of the app repo and rebuild the app.

Open your bot in Telegram and send /start.

## What you get in Telegram
Stats, online/all users (tap one to see phone, app version, bot status, battery setting, block/unblock, note),
instant alerts for **new bug reports** (with logs, buttons: Seen / Fixed / Won't fix / Reply / Delete) and for **newly linked numbers**,
announcement shown in every app, update info (/version 12 https://apk-link).

Commands: /menu /stats /users /active /reports /user <id|number> /block <id|number> /unblock <id|number> /announce <text> /clearannounce /version <code> <url>

Data is kept in `hub.db` (back it up).
