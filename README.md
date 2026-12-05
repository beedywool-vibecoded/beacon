<div align="center">

<img src=".github/assets/banner-light.svg#gh-light-mode-only" alt="App template | The look, rules and pieces of every app" width="100%">
<img src=".github/assets/banner-dark.svg#gh-dark-mode-only" alt="App template | The look, rules and pieces of every app" width="100%">

<br>
<br>

<a href="https://vuejs.org"><img src="https://img.shields.io/badge/Vue_3-4F378B?style=for-the-badge&logo=vuedotjs&logoColor=D0BCFF" alt="Vue 3"></a>
<a href="https://m3.material.io"><img src="https://img.shields.io/badge/Material_You-4F378B?style=for-the-badge&logo=materialdesign&logoColor=D0BCFF" alt="Material You"></a>
<a href="https://nodejs.org"><img src="https://img.shields.io/badge/Node_24-4F378B?style=for-the-badge&logo=nodedotjs&logoColor=D0BCFF" alt="Node 24"></a>
<a href="https://expressjs.com"><img src="https://img.shields.io/badge/Express_5-4F378B?style=for-the-badge&logo=express&logoColor=D0BCFF" alt="Express 5"></a>
<a href="https://www.sqlite.org"><img src="https://img.shields.io/badge/SQLite-4F378B?style=for-the-badge&logo=sqlite&logoColor=D0BCFF" alt="SQLite"></a>
<a href="https://www.docker.com"><img src="https://img.shields.io/badge/Docker-4F378B?style=for-the-badge&logo=docker&logoColor=D0BCFF" alt="Docker"></a>

<img src="https://img.shields.io/badge/app-PWA-633B48?style=flat-square&logo=pwa&logoColor=white" alt="PWA">
<img src="https://img.shields.io/badge/sign--in-BlackLight_SSO-4F378B?style=flat-square" alt="BlackLight SSO">
<img src="https://img.shields.io/badge/Launcher-theme_sharing-4A4458?style=flat-square" alt="Launcher theme sharing">
<img src="https://img.shields.io/badge/offline-API_copies-633B48?style=flat-square" alt="Offline API copies">
<img src="https://img.shields.io/badge/shared-%40beedywool%2Fkit-4A4458?style=flat-square" alt="@beedywool/kit">
<img src="https://img.shields.io/badge/tests-3_server_%2B_1_web-0cce6b?style=flat-square" alt="Tests">

<br>
<br>

<b>
<a href="#preview">Preview</a> ·
<a href="#features">What's inside</a> ·
<a href="#rules">Design rules</a> ·
<a href="#start">Start a new app</a> ·
<a href="#stack">Stack</a> ·
<a href="#dev">Development</a>
</b>

</div>

<br>

> **App template** is where every new app starts: a **Vue 3 PWA** and an **Express 5** server on Node 24,
> with the look and behaviour of Lock, Parcel and Escale already in place. Material 3 Expressive and
> Material You, the shell, the shared components, the motion, folding and scroll rules, sign-in with
> BlackLight, push notifications, offline copies and **the Launcher's theme sharing**. All of the shared
> part comes from **[@beedywool/kit](https://github.com/beedywool-vibecoded/kit)**: the template holds only
> the app itself (its name and mark, pages, routes, settings). Every rule is written down in the kit's
> [docs/design.md](https://github.com/beedywool-vibecoded/kit/blob/main/docs/design.md), with screenshots.

<br>

<a name="preview"></a>
<img src=".github/assets/section-preview-light.svg#gh-light-mode-only" alt="01 | Preview" width="100%">
<img src=".github/assets/section-preview-dark.svg#gh-dark-mode-only" alt="01 | Preview" width="100%">

<table>
<tr>
<th>Components: everything shared, working</th>
<th>Material You, Teal seed in light theme</th>
</tr>
<tr>
<td><img src=".github/assets/screens/overview-dark.webp" alt="Buttons, groups, chips, fields, switches, tabs, menus, dialogs, folding, loading, shapes and icons"></td>
<td><img src=".github/assets/screens/overview-light.webp" alt="The same page in light theme with a teal seed color"></td>
</tr>
<tr>
<th>The example page</th>
<th>Settings</th>
</tr>
<tr>
<td><img src=".github/assets/screens/home.webp" alt="Add an item, a list with ticks and delete, rail navigation"></td>
<td><img src=".github/assets/screens/settings.webp" alt="Appearance, app, notifications, app lock, account and access"></td>
</tr>
<tr>
<th>Dialog</th>
<th>Confirmation, then snackbar</th>
</tr>
<tr>
<td><img src=".github/assets/screens/dialog.webp" alt="An M3 dialog over the Components page"></td>
<td><img src=".github/assets/screens/snackbar.webp" alt="A snackbar with Undo after an action"></td>
</tr>
</table>

<div align="center">
<img src=".github/assets/screens/m-home.webp" alt="The example page on a phone" width="30%">
<img src=".github/assets/screens/m-launcher.webp" alt="The app inside the Launcher, following its theme" width="30%">
<br>
<sub>On a phone · Inside the Launcher: its theme, "Controlled by an external source"</sub>
</div>

<br>

<a name="features"></a>
<img src=".github/assets/section-features-light.svg#gh-light-mode-only" alt="02 | What's inside" width="100%">
<img src=".github/assets/section-features-dark.svg#gh-dark-mode-only" alt="02 | What's inside" width="100%">

<table>
<tr>
<td width="33%" valign="top">

### Shell and theme

Navigation **rail** on wide screens, **bottom bar** on a phone (the M3 hub only when the sections
don't fit), brand, red **offline icon**, install button. Palette from **one seed** (tonal spot),
light, dark or system, `theme-color` in step. Half-open **foldables** get two panes.

</td>
<td width="33%" valign="top">

### Components

Dialogs (and full screen), confirmations, snackbar, tooltips, menu, select, button groups, tabs,
switch rows, fields, counters, duration pickers, form sections, collapsible cards, expand, reveal,
grow, skeletons, the shape loader, stat tiles, rolling numbers, the app mark, the **app lock** with
PIN and biometrics.

</td>
<td width="33%" valign="top">

### Motion

M3 Expressive **springs** (`lib/motion.ts`), the M3 curves, page transitions that fade through,
content that **folds** instead of popping, rows that rise in, lists that slide, FLIP for rows that
reflow. Reduced motion honored everywhere.

</td>
</tr>
<tr>
<td valign="top">

### Server

Express 5 on Node 24 (TypeScript run directly), **BlackLight SSO** with an allowlist and admins
(or `AUTH=none`), **SQLite** (`node:sqlite`), **Web Push** with discreet notifications, security
headers, an example resource, tests with a fake SSO.

</td>
<td valign="top">

### Offline

The interface opens without a network after one visit. Chosen API answers are **kept as copies**
and marked when they're served offline; the page says "Saved copy". Signing out deletes them.

</td>
<td valign="top">

### Launcher ready

`LAUNCHER_ORIGIN` lets the **Launcher** show the app in a frame and shares its permissions
(camera, passkeys…); the app follows the Launcher's **seed and mode** when it shares them, and says
so in Settings.

</td>
</tr>
</table>

<br>

<a name="rules"></a>
<img src=".github/assets/section-rules-light.svg#gh-light-mode-only" alt="03 | Design rules" width="100%">
<img src=".github/assets/section-rules-dark.svg#gh-dark-mode-only" alt="03 | Design rules" width="100%">

| Document                                                                                        | What's in it                                                                                                                                                                                                                                         |
| ----------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| [CLAUDE.md](CLAUDE.md)                                                                          | The short list: what is the app and what is the kit, never and always, the commands. Read first, by people and AI agents.                                                                                                                            |
| [the kit's docs/design.md](https://github.com/beedywool-vibecoded/kit/blob/main/docs/design.md) | Every rule with its real numbers: color roles, type scale, shape radii, gaps, breakpoints, navigation, motion curves and springs with durations, scroll, folding, components, feedback, forms, icons, writing, offline, the Launcher, accessibility. |
| [docs/reference/](docs/reference/)                                                              | Screenshots of the reference: shell in both themes, phone, every component area, dialogs, menu, snackbar, inside the Launcher.                                                                                                                       |
| [docs/theme-sharing.md](docs/theme-sharing.md)                                                  | The Launcher's theme protocol and its security.                                                                                                                                                                                                      |

<br>

<a name="start"></a>
<img src=".github/assets/section-start-light.svg#gh-light-mode-only" alt="04 | Start a new app" width="100%">
<img src=".github/assets/section-start-dark.svg#gh-dark-mode-only" alt="04 | Start a new app" width="100%">

1. **Use this template** on GitHub, clone the new repository.
2. **Name it** in `web/src/app.ts`, `server/src/app.ts` and `web/public/sw.js`, then the manifest.
3. **Pick its glyph** (`MARK` in `web/src/app.ts`) and run `node tools/build-app-icons.mjs`, then the kit's `build-badge.mjs`.
4. **Replace the example** (items) with the app's own data and pages; keep the patterns.
5. **Deploy** with VPS Admin as a Dockerfile app, `.env` from `.env.example`.

Every step in detail: [docs/new-app.md](docs/new-app.md).

| Variable                                           | Use                                                                           |
| -------------------------------------------------- | ----------------------------------------------------------------------------- |
| `PUBLIC_URL`                                       | The app as browsers see it (SSO return address `<here>/auth/callback`)        |
| `SSO_ISSUER`, `SSO_CLIENT_ID`, `SSO_CLIENT_SECRET` | BlackLight SSO client (`SSO_CLIENT_ID` defaults to `appId`)                   |
| `ADMINS`                                           | Admin e-mails: always allowed, they manage the allowlist                      |
| `AUTH=none`                                        | No sign-in, one local admin account (development, or an app without accounts) |
| `LAUNCHER_ORIGIN`                                  | The Launcher allowed to show the app in a frame                               |
| `VAPID_*`                                          | Web Push keys and contact (generated once in the data volume otherwise)       |
| `BIND`, `PORT`                                     | Address and port on the host (`127.0.0.1:8080`)                               |

<br>

<a name="stack"></a>
<img src=".github/assets/section-stack-light.svg#gh-light-mode-only" alt="05 | Stack" width="100%">
<img src=".github/assets/section-stack-dark.svg#gh-dark-mode-only" alt="05 | Stack" width="100%">

<table>
<tr>
<th align="left">Folder</th>
<th align="left">Contents</th>
</tr>
<tr><td><code>@beedywool/kit</code></td><td>The shared part, from its release tarball: shell and components, lib (theme and the Launcher bridge, API client, motion, folding, tooltips, push, app lock, PWA), styles and fonts, the service worker engine, the server (sign-in, users and allowlist, headers, SQLite, push, connections), the lint and format configs, the scans.</td></tr>
<tr><td><code>server/src/index.ts</code></td><td>The kit's <code>createServer</code>: the permissions the app shares with the Launcher, push and connections, the app's routes.</td></tr>
<tr><td><code>server/src/routes</code></td><td>The example resource (items).</td></tr>
<tr><td><code>web/src/app.ts</code>, <code>main.ts</code>, <code>icons.ts</code></td><td>The app's name, mark, sections and theme, the kit's install, the app's own icon names.</td></tr>
<tr><td><code>web/src/views</code></td><td>Home (example), Components (the living reference), Settings, sign-in.</td></tr>
<tr><td><code>web/public/sw.js</code></td><td>The kit's service worker settings: offline API copies, the notification title.</td></tr>
<tr><td><code>docs/</code></td><td>Starting a new app, reference screenshots, theme sharing (the rules are in the kit).</td></tr>
<tr><td><code>tools/</code></td><td>App icons, reference screenshots, the scans' pages and dialogs (<code>scan.config.mjs</code>).</td></tr>
</table>

<br>

<a name="dev"></a>
<img src=".github/assets/section-dev-light.svg#gh-light-mode-only" alt="06 | Development" width="100%">
<img src=".github/assets/section-dev-dark.svg#gh-dark-mode-only" alt="06 | Development" width="100%">

```sh
npm install && npm run format:check && npm run lint # at the root: Prettier and ESLint (CLAUDE.md, "Code style")
cd server && npm install && AUTH=none npm run dev   # API on :8080, no sign-in
cd web && npm install && npm run dev                # Vite on :5173, /api and /auth proxied
cd server && npm run check && npm test              # types, then node:test with a fake BlackLight SSO
cd web && npm run build && npm test
```

<details>
<summary><b>Icons, screenshots and visuals</b></summary>

<br>

- `npm run icons` in `web/` after adding a name to `web/src/icons.ts`.
- `node tools/build-app-icons.mjs` for the favicon and PWA icons (the kit's `tools/glyph.py` gives a glyph's outline).
- `node tools/screenshots.cjs http://localhost:8080 docs/reference` with the server running (`AUTH=none`).
- `npm run jumpscan -- http://localhost:8080` and `npm run aligncheck -- http://localhost:8080` at the root.
- `python3 node_modules/@beedywool/kit/tools/readme-assets.py docs/reference` rebuilds the visuals of this README.

</details>

<br>

<img src=".github/assets/footer-light.svg#gh-light-mode-only" alt="beedywool.com" width="100%">
<img src=".github/assets/footer-dark.svg#gh-dark-mode-only" alt="beedywool.com" width="100%">
