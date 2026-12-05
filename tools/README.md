# Tools

The template's own tools. The shared ones ship in the kit (`node_modules/@beedywool/kit/tools`):
the icon font subset (`build-icons.sh`, run with `npm run icons` in `web/`), the jump scan and the
alignment check (`npm run jumpscan` / `npm run aligncheck` at the root), the notification badge
(`build-badge.mjs`), a glyph's outline (`glyph.py`) and the README visuals (`readme-assets.py`).

| Script                | What it does                                                                                                                                                                                                     |
| --------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `scan.config.mjs`     | The app's part of the kit's scans: its port, the pages and interactions the jump scan plays (`jumpscan`), the pages, toolbars and dialogs the alignment check measures (`aligncheck`). Add the app's pages here. |
| `build-app-icons.mjs` | Writes `favicon.svg` and the PNG icons (PWA, maskable, Apple) from the 12-wave shape and `GLYPH`. Uses rsvg-convert, ImageMagick, or Playwright's Chromium.                                                      |
| `screenshots.cjs`     | Takes the reference screenshots of `docs/reference/` from a running app: `node tools/screenshots.cjs http://localhost:8080 docs/reference` (start the server with `AUTH=none`).                                  |

Shared tools, from the repo root:

```sh
npm run jumpscan -- http://localhost:8080 [--only components-select,dialog] [--dialogs]
npm run aligncheck -- http://localhost:8080
node node_modules/@beedywool/kit/tools/build-badge.mjs
python3 node_modules/@beedywool/kit/tools/glyph.py web/src/assets/fonts/material-symbols-rounded.woff2 <name>
python3 node_modules/@beedywool/kit/tools/readme-assets.py docs/reference
```
