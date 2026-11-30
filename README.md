# LONER MD app

| Folder | What it is |
|---|---|
| `userapp/` | The Android app: power button, link number (pairing code), logs, bug reports, keep-alive (foreground service + wake lock), Node.js engine running your bot inside the app |
| `bridge/` | `app-entry.js` (starts your bot inside the app) and `encrypt.js` (packs the bot into the app) |
| `common/` | Shared look |
| `hub/` | Small server + **your Telegram admin panel**. See `hub/README.md` |

There is no admin APK any more: everything (stats, users, block, bug reports with reply, announcements, update info) is in your Telegram bot.

## How a build works
The GitHub workflow checks out your private `LONER-MD` repo (branch `main`), installs its packages, removes the parts that cannot run on Android (sharp, sqlite3, ffmpeg binaries), packs and encrypts it into the APK, downloads Node for Android and builds `LONER-MD-app`. **Every push or manual run uses the newest bot code from GitHub.** Users install the new APK to get an update.

## Secrets (repo > Settings > Secrets and variables > Actions)
- `BOT_REPO_TOKEN` : fine-grained GitHub token, access to the `LONER-MD` repo only, permission Contents: read. (Make a NEW one, never reuse the one you pasted in chat.)
- `HUB_URL` : https address of your hub (see `hub/README.md`)
- Optional signing: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` (keep the key safe; without it updates need an uninstall).

## Build
Actions tab > "Build LONER MD app" > Run workflow. Download the artifact `LONER-MD-app`, unzip, install the APK.
To make the APK smaller you can build only for modern phones: add `-PABIS=arm64-v8a` to the gradle line in the workflow.

## Known limits (be honest with users)
- The engine is Node 18 (nodejs-mobile). If your Baileys fork needs Node 20+ it may refuse to start; the Logs screen shows why.
- Commands that need `sharp`, `sqlite3` or the bundled ffmpeg (stickers from images, some media/AI image tools) cannot work on Android until they are rewritten without native code. Text commands, groups, `.saudio`, `.vv`, etc. do not need them.
- "Encrypted" bot files are obfuscation only. Anything inside an APK can be extracted. Do not put secret API keys in the bot code.
- Some phone makers (Xiaomi, Oppo, Vivo, Huawei, Samsung "sleeping apps") still kill background apps even with the battery setting allowed. The app shows a reminder; users may need to lock the app in recents.
