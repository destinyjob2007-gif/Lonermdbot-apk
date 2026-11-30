# LONER MD apps (stage 1)

| Folder | What it is |
|---|---|
| `userapp/` | The app your users install: Start / Stop / Restart, link a number, keep-alive (foreground service + wake lock), announcements, bug reports, logs |
| `adminapp/` | Your admin app: overview, active users, user list (block / note), bug reports (read, reply, mark fixed), announcements and update info |
| `common/` | Shared look and the small web helper |
| `hub/` | The server both apps talk to (run it on your Pterodactyl panel, see `hub/README.md`) |

**Stage 1 does not include the bot engine yet.** The user app opens, registers with your server, shows the status, takes the number, and the report / announcement / admin features all work. Pressing Start shows "The bot engine is not included in this build yet". Stage 2 plugs Node (nodejs-mobile) and the LONER MD code into the `BotEngine` interface in `userapp/.../BotRuntime.kt`.

## Build the APKs on GitHub (no computer needed)
1. Deploy `hub/` first and note its https address.
2. Create a new **private** GitHub repo and push this whole folder to the `main` branch.
3. In the repo: Settings > Secrets and variables > Actions > New repository secret:
   - `HUB_URL` = your server address, e.g. `https://my-hub.example.com`
4. Go to the **Actions** tab. The "Build APKs" run starts by itself on every push (or press "Run workflow").
5. When it turns green, open the run and download the two artifacts: `LONER-MD-user-app` and `LONER-Admin-app`. Unzip each to get the `.apk`.
6. Install the APKs on a phone (allow "install unknown apps" when asked).

If the run fails (red), open it, copy the error lines from the failed step and send them to me.

## Optional: your own signing key (so users can update without uninstalling)
Without it the debug key is used: apps install fine, but a later version signed by a different key can't update over the old one.
Make a key once (for example in Termux: `pkg install openjdk-17`), then:
```
keytool -genkeypair -v -keystore loner.jks -alias loner -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 loner.jks
```
Add these repository secrets: `KEYSTORE_BASE64` (the base64 text), `KEYSTORE_PASSWORD`, `KEY_ALIAS` (`loner`), `KEY_PASSWORD`. Keep `loner.jks` and its passwords safe: if you lose them, you can never update the app for existing users.

## Admin app login
Open **LONER Admin**, enter your server address and the `ADMIN_TOKEN` you set on the server.

## Notes
- The server address must be **https**. A normal domain or an ngrok address works.
- The user app tells people what it sends (see the first screen). Keep that screen accurate if you add more data collection.
