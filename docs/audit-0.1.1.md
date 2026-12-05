# Audit 0.1.1: every page and dialog against the kit's rules

Checked against the kit's `docs/design.md` (§2 to §17), the app template's and the kit's CLAUDE.md,
and the owner's standing preferences (grandpa-simple, linked rows, no holes or stretched cards,
small dialogs floating and big ones full screen, nothing pops, no em dash, no emoji, no kit file
edited). Browser checks: `tools/screenshots.mjs` at 360 and 1200 px, light and dark, with the fake
bridge; it also logs every visible `.linked` list's computed corners and gaps. Phone checks: Pixel 10
Pro Fold, outer screen.

**Fix** = missed in 0.1.0 and fixed in 0.1.1 (the status band followed in 0.1.2 with kit 0.3.11, the
update install in 0.1.3, both found on the phone). **Pass** = already right. **n/a** = the rule has
nothing to apply to there.

## Across the app

| Rule                                                                       | Result | What                                                                                                                                                                                                                                                                                                                                                                                                                                           |
| -------------------------------------------------------------------------- | ------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| §4 app icon: sunny shape `#4f378b`, glyph `#eaddff`, template's proportion | Fix    | The adaptive icon put the shape at 66 % of the 108 dp canvas, larger than every PWA's on the launcher. Now 55 % (the PWAs' maskable 72 % shape once Chrome maps its 80 % safe zone onto 66 dp: 0.72 × 82.5 = 59.4 dp). Glyph-to-shape scale unchanged (0.05625, the template's). Monochrome follows.                                                                                                                                           |
| §6 top bar under the status bar (native shell)                             | Fix    | Kit 0.3.9 (`env(safe-area-inset-top)` in AppShell and M3FullscreenDialog). On the phone, scrolled content still showed under the clock (the status bar is transparent edge to edge): kit 0.3.11 adds a `--surface` band as tall as the status bar (0 in a browser); Beacon ships it in 0.1.2. Capacitor's SystemBars (default `native`) passes real insets to WebView 140+ with `viewport-fit=cover` (the phone has 149), so no hard-coded px. |
| §7 state layer on every pressable (`.st`)                                  | Fix    | No Beacon button had `.st`: no hover or press tint anywhere. Added to every `.btn`, `.icon-btn`, segmented choice, option row, tool row, tag row and icon pick.                                                                                                                                                                                                                                                                                |
| §4 linked rows: 6 px, 20 px outer ends, 2 px apart                         | Fix    | See Tags list, Write, Add an action / Add to the tag; the automation's actions and Tag tools already were (corners measured).                                                                                                                                                                                                                                                                                                                  |
| §2 colors from roles only, no hard-coded color                             | Pass   | No hex or rgb in `web/src`.                                                                                                                                                                                                                                                                                                                                                                                                                    |
| §2 surfaces one step up (card `--sc`, rows `--sch`, fields above)          | Fix    | Fields inside a record or an action now sit one step above their row (`--schh`, or `--sect-row` in an M3Dialog, like FormSection); the dialogs' own `.tf { --schh }` overrides were removed (M3Dialog already raises `--sch`).                                                                                                                                                                                                                 |
| §3 type sizes                                                              | Pass   | Kit classes only (`h1`, `.card-head h2`, `.small`, `.sec-label`).                                                                                                                                                                                                                                                                                                                                                                              |
| §5 spacing from `gap`, not sibling margins                                 | Fix    | Tag page (`.foot`, Remove from Tags, memory bar), Automations cards (`margin` on the list): now flex columns with gaps. Remaining margins pull an icon onto an edge only.                                                                                                                                                                                                                                                                      |
| §8 dialogs: small floating, big full screen                                | Pass   | Hold, password, save, confirms: `M3Dialog`. Add to the tag / Add an action: `M3Dialog sheet` (large floating card). Automation: `M3FullscreenDialog`.                                                                                                                                                                                                                                                                                          |
| §9 nothing pops                                                            | Pass   | NFC and DND notices fold (`Collapse`); lists use `TransitionGroup` + `.rise-in`; Write's card swap rises in.                                                                                                                                                                                                                                                                                                                                   |
| §10 kit components over browser controls                                   | Pass   | No `<select>`, `confirm()`, `title=`, `<details>`, range input. Apps: `M3Select searchable`; volume: `M3Slider`; confirms: `confirmDelete`/`confirmAction`.                                                                                                                                                                                                                                                                                    |
| §13 icons: Material Symbols Rounded subset, sizes 22/20/18                 | Pass   | 20 px in rows and option rows, 18 px in buttons, filled for the chosen tag icon and the tag badge.                                                                                                                                                                                                                                                                                                                                             |
| §13 icon-only buttons: `aria-label` + `v-tip`                              | Pass   | Back, Edit, Remove, Scan again (new), menus.                                                                                                                                                                                                                                                                                                                                                                                                   |
| §14 writing: sentence case, short, no "please", no "!", periods            | Fix    | "Android only lets you switch it" (unclear) → "apps can't switch it."; "Opens an app on any Android phone" → "Any app on the phone"; kit's "Saved in this browser" (wrong in an APK) → "System follows the phone" (kit text extension point). No em dash, no emoji.                                                                                                                                                                            |
| Never edit, copy or shadow a kit file                                      | Pass   | Settings uses the kit's `settingRows.css` by import instead of its own copy of the rows' CSS.                                                                                                                                                                                                                                                                                                                                                  |

## Tags (home): empty and list

| Rule                             | Result | What                                                                                                                                                                       |
| -------------------------------- | ------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| §6 title row, main action filled | Pass   | `Tags` + "3 saved", Scan filled in `.acts`.                                                                                                                                |
| §11 empty state                  | Pass   | Card, mark 72 px, `h2`, one sentence, one large filled button.                                                                                                             |
| §4 linked rows / no gaps         | Fix    | The library was separate rounded cards 12 px apart (a `.card-grid` of one-line rows). Now one `.linked` list on `--sc`, max 720 px: 20 20 6 6 / 6 / 6 6 20 20, 2 px apart. |
| No holes, no stretched cards     | Fix    | Same change: one column, every row the same anatomy.                                                                                                                       |
| §7 state layer                   | Fix    | Rows `.st`.                                                                                                                                                                |

## Tag page

| Rule                                    | Result | What                                                                                                                                                              |
| --------------------------------------- | ------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| §6 back page title (`.back`, `.titles`) | Pass   | Kit classes; Save filled for a new tag, Edit icon button for a kept one.                                                                                          |
| §5 columns, no holes                    | Pass   | `.cols`/`.col`, one column under 900 px; cards keep their height.                                                                                                 |
| One clear path                          | Fix    | "On the tag" had two buttons wrapping on a phone (Edit and write, Scan again). Scan again is now the card head's icon button; the foot keeps Edit and write only. |
| §4 Tools as linked rows                 | Pass   | Measured: 20 20 6 6 / 6 / 6 / 6 6 20 20, 2 px apart.                                                                                                              |
| §12 unavailable options stay, at 38 %   | Pass   | Password on a Classic tag, read-only tag: disabled rows with the reason as hint.                                                                                  |
| §5 gaps                                 | Fix    | Card bodies are flex columns (12 px) instead of `margin-top`; memory bar spaced by gap.                                                                           |

## Hold a tag (scan, write, copy, erase, password ops)

| Rule                    | Result | What                                                                    |
| ----------------------- | ------ | ----------------------------------------------------------------------- |
| §10 small dialog        | Pass   | `M3Dialog no-close`, shape loader (`contained`), one line, Cancel.      |
| Password asked mid-scan | Pass   | Same small dialog family; field one step up comes from M3Dialog itself. |
| §7 state layer          | Fix    | Cancel and Continue `.st`.                                              |

## Save / Edit tag dialog

| Rule                      | Result | What                                                          |
| ------------------------- | ------ | ------------------------------------------------------------- |
| §10 small floating dialog | Pass   | Name, place, icon grid, Cancel + Save (disabled until named). |
| §13 chosen state filled   | Pass   | Chosen icon filled on `--secc`, rounds to a pill.             |
| §7 state layer            | Fix    | Icon picks and buttons `.st`.                                 |

## Erase and read-only confirms

| Rule                                                              | Result | What                                                                                        |
| ----------------------------------------------------------------- | ------ | ------------------------------------------------------------------------------------------- |
| §11 confirm: title repeats the verb, consequence only, red action | Pass   | "Erase this tag?" / Erase; "Make this tag read-only?" / Make read-only (kit ConfirmDialog). |

## Password dialog

| Rule             | Result | What                                                         |
| ---------------- | ------ | ------------------------------------------------------------ |
| §10 small dialog | Pass   | One note line, Password + Again, inline error, Set disabled. |
| §7 state layer   | Fix    | Buttons `.st`.                                               |

## Write page, add-record dialog, writing states

| Rule                                   | Result | What                                                                                                                                                                                                                                        |
| -------------------------------------- | ------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| §4 linked rows                         | Fix    | The kinds were separate 16 px tiles 10 px apart; the records were separate cards 16 px apart. Now `KindRows` (one `.linked` list) and the records as linked rows inside one "On the tag" card. Measured: 20 20 6 6 / 6 6 20 20, 2 px apart. |
| §6 page's main action in the title row | Fix    | "Write to a tag" (filled) moved to `.acts`; "Start over" is the card's text action; "Add another" sits under the list. Nothing wraps at 360 px.                                                                                             |
| Grandpa-simple                         | Fix    | One card, one main button; the kind list is one column of plain rows.                                                                                                                                                                       |
| §11 validation message                 | Fix    | A record's problem is now `--error` (was `--on-sv`, read as a hint), like the automation dialog's.                                                                                                                                          |
| §10 add-record dialog                  | Pass   | `M3Dialog sheet`, rows raised one step by the dialog.                                                                                                                                                                                       |
| Writing states                         | Pass   | Hold dialog while writing; snackbar "Written." / "Written. Keep it in Tags?" with Open / Save.                                                                                                                                              |

## Automations, automation dialog, action picker

| Rule                           | Result | What                                                                                                                                                                                                          |
| ------------------------------ | ------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| §11 empty state                | Pass   | Mark, `h2`, one sentence, New automation.                                                                                                                                                                     |
| No stretched cards in the grid | Fix    | Cards listed every action as a bulleted list, so side-by-side cards had different heights and the shorter one stretched. Now one ellipsized line of actions: every card the same anatomy and height.          |
| §10 automation dialog          | Pass   | `M3FullscreenDialog` (Close, title, Save), discard check.                                                                                                                                                     |
| §4 actions as linked rows      | Pass   | Measured in the browser: 20 20 6 6 / 6 / 6 / 6 6 20 20, 2 px apart (ActionEditor reads `--row-radius`, nothing overrides it). Rows now on `--sch` with the kind's icon in a 36 px chip, like the record rows. |
| §4 action picker linked        | Fix    | "Add an action" was separate rounded tiles stacked with gaps; now `KindRows`, measured 20 20 6 6 / 6 … / 6 6 20 20, 2 px apart.                                                                               |
| DND notice                     | Pass   | Tertiary note card, folds in, Allow.                                                                                                                                                                          |

## Settings (General tab), About card

| Rule                      | Result | What                                                                                                                                                                                                                                                                                       |
| ------------------------- | ------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| §5 settings rows          | Fix    | Beacon's own copy of the rows' CSS lacked the kit's first-row padding; it now imports the kit's `settingRows.css`.                                                                                                                                                                         |
| Backup row                | Fix    | Export and Import were a separate button row under a control-less setting; now the row's own `.acts`.                                                                                                                                                                                      |
| §5 two columns, no holes  | Pass   | Kit `SettingsPage` columns.                                                                                                                                                                                                                                                                |
| About: updates            | Fix    | The public repo's release is found ("Version 0.1.2 is out.", Install). On the phone, Install opened the unknown-sources settings: Android's newer "Ask always" choice reports `canRequestPackageInstalls()` false. 0.1.3 hands the APK to Android's installer directly, which asks itself. |
| §14 kit wording in an APK | Fix    | Theme line "Saved in this browser" → "System follows the phone".                                                                                                                                                                                                                           |

## NFC off notice

| Rule                | Result | What                                                                       |
| ------------------- | ------ | -------------------------------------------------------------------------- |
| §9 folds in and out | Pass   | `Collapse`.                                                                |
| §2 tertiary note    | Pass   | `--tc` / `--on-tc`, one line and a hint, Turn on (Android's NFC settings). |
| §7 state layer      | Fix    | Turn on `.st`.                                                             |
