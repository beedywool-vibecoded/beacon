# Starting a new app

## Optional features: only when asked for

The template shows four features of the kit ready to use (each is off unless the app switches it
on: nothing runs or loads otherwise), but **an app gets them only when its owner asks
for them**. Don't keep them by default, don't add them because they're there: start the app
without them unless the request says it needs them. When one is kept, **adapt it to the app**
(its wording, what it protects or announces, its settings), don't leave the template's example
text and behaviour as is.

| Feature                                                                           | Keep it when the owner asks for…                          | Where it is switched on (turn it off or remove it otherwise)                                                                                                                                                                                                                                                                                                                          |
| --------------------------------------------------------------------------------- | --------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **BlackLight sign-in** (SSO, allowlist, Access card, sign-in inside the Launcher) | accounts, private data, several people                    | The kit's server (on by default in `createServer`; `auth: false` for an app with no accounts at all), `web/src/views/LoginView.vue` and its place in `App.vue`, the kit's Admin tab (Access) and Account tab (`settings: { auth: false }` in `main.ts` without sign-in), `SSO_*` and `ADMINS` in `.env.example`; without it run `AUTH=none` and drop Access and Account from Settings |
| **App lock** (PIN and biometrics on this device)                                  | something to hide from someone holding the phone          | `lock: true` in `web/src/main.ts`, `AppLockScreen` in `App.vue`, its card in Settings → Account (from `lock: true`)                                                                                                                                                                                                                                                                   |
| **Notifications** (Web Push)                                                      | something worth telling while the app is closed           | `push: notifyRouter()` in `server/src/index.ts`, `web-push` in `server/package.json`, `settings: { push: '/push' }` in `main.ts` (Settings → Account), `launcherLink: true` in `main.ts` and `THEME.launcher` in `web/src/app.ts` (leave both out), `VAPID_*` in `.env.example`                                                                                                       |
| **Connections** (Google Drive, Telegram, Nextcloud)                               | Drive files, a Telegram account or a Nextcloud it acts on | `storage: storageRouter()` in `server/src/index.ts` (its options keep only the providers asked for), `telegram` in `server/package.json`, the Storage tab in `views/SettingsView.vue`, `GOOGLE_*`, `TELEGRAM_*`, `NEXTCLOUD_ALLOW_LOCAL` and `STORAGE_SECRET_KEY` in `.env.example`                                                                                                   |

Adapting means, for example: notifications that say what happened in this app's terms (and a
discreet version), a server that only sends what the owner asked to be told; an app lock whose
texts name what it protects; sign-in limited to who should use this app; connections that ask
for the narrowest scope (`drive.file` on Google Drive, the app's own folder on Nextcloud) and name the
account they connected.
Their rules still apply when kept (sign-in through the popup inside the Launcher, signing out of
the app only, notifications turned on from the app opened on its own).

**Nextcloud** needs nothing on the server: the person types their server's address and signs in on
Nextcloud's own page in a popup (Login Flow v2); the server polls Nextcloud for an app password made
for this app ("<appName> server" in their Devices & sessions) and keeps it sealed like the other
secrets. Files go over WebDAV in a folder named after the app (`@beedywool/kit/server/storage`):
`nextcloudFetch(owner, 'path/in/folder', init)` (Range headers pass through) and
`nextcloudMkdir(owner, 'sub/folder')` (WebDAV makes no folder on the way). Addresses must be https and
on the internet (the kit's `address.ts` refuses loopback, private and link-local ranges, before every request);
for a Nextcloud in Docker during development, `NEXTCLOUD_ALLOW_LOCAL=1` lifts that, never with
`NODE_ENV=production`:

```sh
docker run -d -p 8088:80 -e SQLITE_DATABASE=nc -e NEXTCLOUD_ADMIN_USER=admin -e NEXTCLOUD_ADMIN_PASSWORD=<pick one> nextcloud
cd server && AUTH=none NEXTCLOUD_ALLOW_LOCAL=1 npm run dev   # then connect http://localhost:8088 in Settings
```

## Steps

1. **Create the repository from this template** (GitHub: "Use this template"), clone it. The shared
   part comes from `@beedywool/kit` (the release tarball named in `web/`, `server/` and the root
   `package.json`): `npm install` in all three. Never edit a kit file; use an extension point, or
   change the kit and release it (CLAUDE.md, "What is the app, what is the kit").
2. **Name it** in three places:
    - `web/src/app.ts`: `name` ("Parcel"), `brand` ("PARCEL"), `id` ("parcel", the localStorage
      prefix), `description` (one sentence under the name on the sign-in page; empty for an app
      that must stay discreet);
    - `server/src/app.ts`: `appId` (same id: SSO client, cookie and database names) and `appName`;
    - `web/public/sw.js`: `app` (same id) and `name` (the notification title when the server sent none);
    - then `web/public/manifest.webmanifest` (`name`, `short_name`, `description`, `shortcuts`),
      `web/index.html` (`<title>`, apple title) and the `package.json` names. `npm test` in `web/`
      checks the id and name agree everywhere.
3. **Pick its glyph**: a Material Symbols Rounded name for the mark and the icons.
    - `web/src/app.ts`: `MARK` (`{ glyph: 'package_2' }`, or `rotate`, `scale`, `draw` for a mark
      of its own); a name the kit doesn't have goes in `web/src/icons.ts`, then `npm run icons` in `web/`.
    - `tools/build-app-icons.mjs`: `GLYPH`, the outline from
      `python3 node_modules/@beedywool/kit/tools/glyph.py web/src/assets/fonts/material-symbols-rounded.woff2 <name>`;
      then `node tools/build-app-icons.mjs` (favicon, PWA, maskable and Apple icons), then
      `node node_modules/@beedywool/kit/tools/build-badge.mjs` (the white status bar icon of its notifications).
4. **Replace the example**: `server/src/routes/items.ts`, `web/src/views/HomeView.vue`, the `Item`
   type (`web/src/types.ts`) and the items tests become the app's own. Keep their patterns (the
   kit's design.md).
5. **Sections**: edit `NAV` in `web/src/app.ts` and the routes in `web/src/router.ts`. At most four
   in the bottom bar. Remove the Components page before release if the app shouldn't show it (or
   keep it out of `NAV` and reachable by its address). Its pages and dialogs for the scans go in
   `tools/scan.config.mjs`.
6. **Accounts** (only when asked for, see above): keep BlackLight sign-in and the allowlist, or run with `AUTH=none` for an app
   without accounts (then remove Access and Account from Settings). Sign-in already works inside
   the Launcher (launcher `docs/embedding.md`): in a frame, the sign-in button opens a popup that
   sends back a one-time code, traded at `/auth/exchange` for a `SameSite=None; Secure;
Partitioned` cookie; sign-out clears both cookies. Keep that flow as it is. Signing out
   ends the app's session only, never the BlackLight account (the other apps stay signed in).
7. **Offline**: list in `offlineApi` (`web/public/sw.js`) the GET answers worth reading offline.
8. **Launcher**: the kit already follows its theme (`lib/theme.ts`), takes notification links
   (`lib/launcherLink.ts`) and tells it the page it is on (`lib/launcherPath.ts`, launcher
   `docs/embedding.md`, "Back on the same page"), so a reload of the Launcher opens it there again.
   A new route whose address holds a token or a one-time action (an invite, a share link, a
   sign-in callback) must never be sent or restored: when the kit's `SECRET_PAGES` or
   `SECRET_PARAMS` don't cover it, add an option to the kit and release it.
9. **Deploy** with VPS Admin as a Dockerfile app: fill `.env` from `.env.example` (SSO client,
   `ADMINS`, `PUBLIC_URL`, `LAUNCHER_ORIGIN`), HTTPS in front. The build fetches the kit from its
   tarball URL: no git and no token needed.
10. **README**: keep the layout (banner, badges, sections, footer); take screenshots and run
    `python3 node_modules/@beedywool/kit/tools/readme-assets.py <screenshots>` after putting the
    app's texts in `tools/readme-assets.json` (title, tagline, chips, sections, screens; the
    template's are the defaults).

## Moving to a newer kit

Read the kit's release notes (a change that needs the app to pass something new says so), then
replace the tarball URL in `web/`, `server/` and the root `package.json` and `npm install` in each.
Run the checks and look at the Components page at 360 and 1200 px.
