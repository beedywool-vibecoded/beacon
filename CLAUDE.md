# App template

A new app starts here: Vue 3 PWA (`web/`) + Express 5 server on Node 24 (`server/`), with the
look and behaviour of Lock, Parcel and Escale. The shared part (components, lib, styles, fonts, the
service worker engine, the server's sign-in, headers, push and connections, the lint and format
configs, the scans) is the kit, **`@beedywool/kit`** ([beedywool-vibecoded/kit](https://github.com/beedywool-vibecoded/kit)),
installed from its release tarball in `web/`, `server/` and the root. **Read the kit's
[docs/design.md](https://github.com/beedywool-vibecoded/kit/blob/main/docs/design.md)
(`web/node_modules/@beedywool/kit/docs/design.md`) before changing anything visible**: it holds every
rule (colors, type, shape, gaps, layout, motion, scroll, folding, components, writing). The
Components page (`/components`) shows them working.

## What is the app, what is the kit

The app keeps only what is its own:

| App file                                       | What                                                                                                   |
| ---------------------------------------------- | ------------------------------------------------------------------------------------------------------ |
| `web/src/app.ts`                               | Name, wordmark, id, description, mark (`MARK`), sections (`NAV`), theme config (`THEME`)               |
| `web/src/main.ts`                              | `app.use(kit, { app, mark, icons, router, theme, lock, launcherLink, settings })`, the styles' imports |
| `web/src/icons.ts`                             | The app's own icon names (and remaps of kit names); `npm run icons` in `web/` builds the font          |
| `web/src/styles.css`                           | The app's own CSS after the kit's: the icon font's `@font-face`                                        |
| `web/src/router.ts`, `web/src/views/`          | Routes and pages (Home is the example, Components the living reference, Settings, sign-in)             |
| `web/src/types.ts`                             | Shapes of the app's own API answers (the kit's are in `@beedywool/kit/lib/types`)                      |
| `web/public/sw.js`                             | `self.KIT_SW = { app, name, offlineApi… }; importScripts('/sw-kit.js')`                                |
| `server/src/app.ts`, `server/src/index.ts`     | `defineApp(...)`, then `createServer({ permissions, push, storage, routes })`                          |
| `server/src/routes/`, `server/test/`           | The app's own API (items, the example) and its tests (`@beedywool/kit/server/testing`)                 |
| `tools/scan.config.mjs`                        | The app's pages, interactions, toolbars and dialogs for the jump scan and alignment check              |
| `tools/build-app-icons.mjs`, `screenshots.cjs` | The app's icons from its glyph; the reference screenshots of `docs/reference/`                         |
| `Dockerfile`, `docker-compose.yml`             | The build (the kit comes from its tarball URL: no git, no token)                                       |

Everything else is imported from the kit by path: `import M3Dialog from '@beedywool/kit/components/M3Dialog.vue'`,
`import { toast } from '@beedywool/kit/lib/ui'`, `import { db, fail } from '@beedywool/kit/server'`.

**Never edit a kit file** (in `node_modules` it is lost at the next install; a copied-and-changed kit
file drifts the way the template's copies did). What differs between apps goes through an extension
point: the install options, a component's props, slots and CSS variables, a `kitText` word,
declaration merging on a kit type, `self.KIT_SW`, `createServer` options (the kit's CLAUDE.md lists
them all). When none fits, **change the kit and release it**: add the extension point in
`beedywool-vibecoded/kit`, pass its checks, bump its version, tag `v<version>` (the release workflow
attaches the tarball), then point `@beedywool/kit` in `web/`, `server/` and the root `package.json`
at the new tarball. An app-only piece stays in the app's own files, under a name that doesn't
shadow a kit file.

## Never

- Edit, copy or shadow a kit file (see above): use an extension point, or change the kit and release it.
- Hard-code a color, a font, a radius that isn't in the kit's design.md. Use the CSS roles (`--sc`,
  `--primary`…) and the existing classes (`.card`, `.btn`, `.tf`, `.chip`, `.segmented`…).
- Let something pop in or out: fold it (`M3Expand`, `M3Reveal`, `M3Grow`, `Collapse`,
  `CollapsibleCard`), fade it, or move it on a spring (`lib/motion.ts`).
- Animate width, padding or height of a row of items to make room: measure and animate the
  difference (FLIP), like the Launcher's app bar.
- Use a browser control where a component exists: `<select>` (→ `M3Select`), `confirm()`
  (→ `confirmDelete`), `title=` tooltips (→ `v-tip`), `<details>` (→ `M3Expand`), alerts
  (→ `toast`).
- Show a tooltip on a touch screen: `v-tip` appears on mouse hover and keyboard focus only, never
  after a tap (`lib/tooltip.ts`); don't add another way to show it.
- Draw an icon in code or use an emoji: add the name to `web/src/icons.ts` and run `npm run icons`
  in `web/`.
- Add the central hub to the bottom bar while every section fits (at most 4 in the bar).
- Show offline as a pill or a banner: the red `cloud_off` icon in the top bar; a page showing a
  saved copy says so in one red note.
- Load anything from a CDN or a third party (fonts and icons are self-hosted).
- Ignore `prefers-reduced-motion`.
- Put secrets in the client, or trust the client: the server checks everything again.
- Send the Launcher's frame to the BlackLight page (it refuses to be framed), or set
  `Cross-Origin-Opener-Policy: same-origin` (the sign-in popup would lose its opener): sign-in in a
  frame goes through the popup and `/auth/exchange` (the kit's server `auth/session.ts`, `LoginView.vue`).
- Sign out of the BlackLight account when someone signs out of the app: only the app's session
  ends, the other apps stay signed in.
- Show the app's title (the wordmark in the top bar) inside the Launcher: its bar already names
  the app. Hide it only there (`isFramed()`); opened directly or installed, the title stays.
- Keep BlackLight sign-in, the app lock, notifications or the Google Drive, Telegram and Nextcloud
  connections in a new app unless its owner asked for them: they are optional (docs/new-app.md,
  "Optional features"). When kept, adapt them (wording, what they protect or announce, settings)
  instead of leaving the template's example.

## Always

- Mobile first: check 360 px wide, the phone bottom bar (≤ 760 px), the rail, and one column
  under 900 px.
- Spacing with `gap` (page 16, cards 16, card padding 20 × 22, rows 14…); see the kit's design.md §5.
- Icon-only buttons have `aria-label` and `v-tip`; current nav section and chosen states use the
  filled icon.
- A skeleton while a card loads, an empty state with the mark when there's nothing, a snackbar
  after an action, a confirmation before deleting.
- Text: sentence case, short, plain, second person, no "please", no "!", messages end with a
  period (the kit's design.md §14). Server errors are written for people: they're shown as is.
- Text is never verbose: say it once, with the fewest words that keep the meaning. Cut what the
  label or the screen already says, how the app works inside, "on this device", "then come back".
  A hint or note is one short line (about 60 characters), a snackbar the outcome alone, a
  confirmation the consequence only (the kit's design.md §14, "Not verbose").
- New permissions the app uses (camera, passkeys…) go in `createServer({ permissions })` in
  `server/src/index.ts`: the kit shares them with the Launcher's frame, so they keep working inside it.
- Data worth reading offline: add its GET path to `offlineApi` in `web/public/sw.js` and show
  `savedCopies[path]` on its page.
- Code comments in English, saying why rather than what. One module per concern in the app's own
  files (`web/src`, `server/src/routes`).

## Screenshots of every feature

Agents always leave screenshots of what they built, so the owner sees it before starting the app:

- Saved in `screenshots/<version>/<feature>/` at the repo root (git ignores the folder): `<version>`
  is `web/package.json`'s version (`0.1.0`), `<feature>` a short kebab-case name (`nextcloud-storage`).
- Taken from the running app, not mocked: at 360 px, plus the rail width (≈ 1200 px) when the
  layout changes there; every state worth seeing (empty, loading, filled, error, a dialog open,
  before and after an action), light theme, and dark when colors changed.
- Files numbered in the order to look at them, named for what they show
  (`01-settings-not-connected-360.png`, `02-dialog-waiting-360.png`).
- The final report lists the folder and each file's path, and says what wasn't captured.
- Screenshots of an earlier version stay as they are: a later change to a feature goes in the new
  version's folder.

## Code style

Prettier formats, ESLint checks correctness; the two never fight (`eslint-config-prettier` is
loaded last). Both configs are the kit's (`eslint.config.mjs` calls `@beedywool/kit/eslint`,
`.prettierrc.json` names `@beedywool/kit/prettier`); they cover `web/`, `server/` and `tools/`.
`.prettierignore` stays the app's own (Prettier can't share it).

- **Formatting** (`@beedywool/kit/prettier`): 4 spaces, no tabs, single quotes, semicolons, 120 columns,
  ES5 trailing commas, parentheses around every arrow parameter, LF line endings. Objects stay on
  one line or several the way they were written (`objectWrap: preserve`). Don't format by hand:
  run `npm run format`.
- **Not formatted** (`.prettierignore`): dependencies, build output, lockfiles, minified files,
  `assets/` folders, test `fixtures/`, `server/data/`, `docs/reference/`, and every dot file or folder (`.github`,
  `.vscode`…).
- **Lint** (`@beedywool/kit/eslint`; `config({ ignores })` for what the app vendors): ESLint recommended + typescript-eslint recommended + Vue
  recommended. Browser and service worker globals in `web/`, Node globals in `server/` and
  `tools/`, `.cjs` files are CommonJS.
- Unused variables are errors, except names starting with `_` (an Express error handler's `_next`).
- No `any`: give the shape a type, even a partial one (see `Item` in `server/src/routes/items.ts`).
- Component names are multi-word (`AppShell`, `M3Select`); `Collapse` and `Icon` are the only
  exceptions. In templates, attributes follow Vue's order: directives like `v-tip` before
  `aria-label` and `class`.
- `no-undef` is off: TypeScript reports undefined names with the real types.
- Editor: `.vscode/settings.json` formats on save and applies ESLint fixes on save (Prettier and
  ESLint extensions).
- Before a commit: `npm run format:check && npm run lint` at the root, both clean.

## Commands

```sh
npm install && npm run format && npm run lint       # at the root: format, then lint everything
cd server && npm install && AUTH=none npm run dev   # API on :8080 without sign-in
cd web && npm install && npm run dev                # Vite on :5173, /api proxied
cd server && npm run check && npm test              # types, then node:test (fake BlackLight SSO)
cd web && npm run build && npm test                 # vue-tsc + vite, then node:test (src/*.test.ts)
cd web && npm run icons                             # the icon font subset, after adding a name to icons.ts
npm run jumpscan -- http://localhost:8080           # at the root: what moves without animating (tools/scan.config.mjs)
npm run aligncheck -- http://localhost:8080         # at the root: toolbars on one centre line
```

Heavy commands (vue-tsc, vite build, a dev server, the scans) one at a time, under
`systemd-run --user --scope -p MemoryMax=3G`.

Starting a new app from this template: [docs/new-app.md](docs/new-app.md).
