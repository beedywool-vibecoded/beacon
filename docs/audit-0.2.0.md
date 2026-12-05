# Audit 0.2.0: the new pages and dialogs against the kit's rules

> **Printing was removed in 0.2.1** (the owner's decision): the Print steps, their dialog and
> Settings → Printer described below no longer exist, and Settings moved into tabs. See
> [audit-0.2.1.md](audit-0.2.1.md).

Checked against the kit's `docs/design.md` (§2 to §17), the kit's and the app template's CLAUDE.md,
and the owner's standing rules: grandpa-simple, one `.linked` list for rows that belong together, no
holes or stretched cards, small dialogs floating and big ones full screen, nothing pops, spacing from
`gap` (never sibling margins) at the §5 values exactly, no em dash, no emoji, no kit file edited.
Pages already audited in [audit-0.1.1.md](audit-0.1.1.md) (Tags, Tag, Write) didn't change in 0.2.0.

Browser checks: `tools/screenshots-automations.mjs` against the built app with the fake bridge, at
360 px, 1200 px and dark, into `screenshots/0.2.0/web/`. The same script reads every value in the
spacing sections below from **computed styles** (`getComputedStyle`) into `spacing.json`: the main
column's padding, `.page` and `.card-grid` gaps, each card's padding and card head, each dialog's
padding, body, gaps and footer, each visible `.linked` list's corner radii and gaps, every button
row's gap, and every margin that isn't 0 (tagged `[kit]` when it comes from a kit class, or "auto"
when it only pushes an item to the end). Phone checks: Pixel 10 Pro Fold, outer screen, debug build,
into `screenshots/0.2.0/phone/`.

**Fix** = found during this audit and fixed before the release. **Pass** = right as built. **n/a** =
nothing to apply the rule to.

## The §5 values the spacing sections compare to

| Where                          | Kit value (px)                                                  |
| ------------------------------ | --------------------------------------------------------------- |
| Main column, phone / wide      | padding 16 16 96 / 24 32 48                                     |
| `.page`                        | gap 16                                                          |
| `.card`                        | padding 20 22; card head gap 12, 12 below                       |
| `.card-grid`                   | gap 12                                                          |
| Button rows (`.acts`, footers) | gap 8                                                           |
| `M3Dialog` (small)             | padding 20 0, body 0 24 8, body gap 16, header gap 12, footer 8 |
| `M3Dialog sheet` on a phone    | padding 0, body 20, body gap 16, header gap 12                  |
| `M3FullscreenDialog`           | top bar gap 8, content 16 16 24, the content's form gap 16      |
| `.linked`                      | outer corners 20, inner 6, 2 apart                              |
| `.sec-label`                   | margin 2 0 -4 (the kit's own: a label sits closer to its list)  |

A one-row list reads 20 20 20 20 (its only row is both ends). Every measured value below matches this table. The only margins left are the kit's own (`[kit]`:
`.card-head`, `.sec-label`, the sheet's header and footer bleeding to its edges) and `auto` margins
that push the title row's actions to the end.

## Across the 0.2 pages

| Rule                                          | Result | What                                                                                                                                                                                                                                   |
| --------------------------------------------- | ------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| §2 colors from roles only                     | Pass   | No hex or rgb in a style except the held step's drop shadow (`rgb(0 0 0 / 0.18)`, like the kit's own AppShell shadow). Lights colors in steps are data (the strip's color), shown in a swatch.                                         |
| §3 type                                       | Pass   | Kit classes only: `h1`, `.card-head h2`, `h2` in empty states and chore cards, `.small`, `.sec-label`.                                                                                                                                 |
| §4 linked rows                                | Pass   | The steps of an automation (and of each If branch), the conditions, the run log, the chore history, the light strips found: one `.linked` list each, 20 / 6 corners, 2 px apart (measured below).                                      |
| §5 spacing from `gap`                         | Fix    | `ConditionList` and `RecordEditor` heads pulled their remove button out with `margin-right: -8px`: removed (the button sits in the row's padding like every other row). All other spacing is flex/grid `gap`.                          |
| §7 state layer on every pressable             | Fix    | The step row's state layer only covered the text part (`.main.st` was `position: relative; overflow: hidden` inside the row): now it covers the whole row. Every button, chip, tile and row has `.st`.                                 |
| §8 small dialogs float, big ones full screen  | Pass   | Floating: Do Not Disturb, volume, toast… (small steps), New chore, history, Find the strip, the gallery and Add a step (sheets). Full screen: the automation editor, big steps (If, Lights, Web request, Print, Notification, Repeat). |
| §9 nothing pops                               | Pass   | Step list and chore cards use `TransitionGroup` + `.rise-in`; More options folds (`Collapse`); dragging a step moves the others aside.                                                                                                 |
| §10 kit components over browser controls      | Fix    | The step search was `type="search"`: Chromium drew its own blue clear button. Now `type="text" inputmode="search" enterkeyhint="search"`. No `<select>`, `confirm()`, `<details>` or range input. Time and color use the kit's fields. |
| §13 icons                                     | Pass   | Material Symbols Rounded from the kit's subset plus Beacon's (`icons.ts`): 22 in step rows and card heads, 20 in rows, 18 in buttons, 24 in picker tiles. Icon-only buttons have `aria-label` + `v-tip`.                               |
| §14 writing                                   | Fix    | "Media volume 20 %" could break before "%": every sentence uses a no-break space. The errors choice's default "As the automation" overflowed its chip: now "Usual". No em dash, no emoji, sentence case, periods.                      |
| Grandpa-simple: one path, few visible options | Pass   | A step dialog shows only what the step needs; waits, errors, conditions and repeats sit behind **More options**. Taking turns sits in the editor's More options.                                                                       |
| Never edit, copy or shadow a kit file         | Pass   | No kit file touched; the kit stayed at 0.3.11.                                                                                                                                                                                         |

## Automations (list, empty)

| Rule                             | Result | What                                                                                                                                                       |
| -------------------------------- | ------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------- |
| §6 title row, main action filled | Pass   | `Automations`, Run log (icon button with tip), **New** filled in `.acts`.                                                                                  |
| §11 empty state                  | Pass   | Card, mark, `h2`, one sentence, one filled button that opens the gallery.                                                                                  |
| Cards: same anatomy, no holes    | Pass   | Every card: head (icon + name + menu), one line of steps, one line (tags · last run) and Write to a tag. 1200 px: `.card-grid` columns with equal anatomy. |

| Shot                    | Measured (computed styles, px)                                                                                                                                                                                        |
| ----------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `automations-360`       | main column padding 16 16 96<br>`.page` gap 16<br>`.card-grid` gap 12<br>3 cards, padding 20 22, card head gap 12, 12 below<br>margins: div.acts margin auto (pushed to the end); div.card-head margin 0 0 12 0 [kit] |
| `automations-1200`      | main column padding 24 32 48<br>`.page` gap 16<br>`.card-grid` gap 12<br>3 cards, padding 20 22, card head gap 12, 12 below<br>margins: div.acts margin auto (pushed to the end); div.card-head margin 0 0 12 0 [kit] |
| `automations-empty-360` | main column padding 16 16 96<br>`.page` gap 16<br>1 cards, padding 32 16                                                                                                                                              |

## New automation (gallery)

| Rule            | Result | What                                                                                                          |
| --------------- | ------ | ------------------------------------------------------------------------------------------------------------- |
| §8 sheet dialog | Pass   | `M3Dialog sheet`: Blank first, then 12 ready-made automations as tiles (icon, name, one-line hint).           |
| No holes        | Pass   | Two equal columns; every tile the same anatomy (hints are at most two lines, tiles stretch to the row's own). |

| Shot          | Measured (computed styles, px)                                                                                                     |
| ------------- | ---------------------------------------------------------------------------------------------------------------------------------- |
| `gallery-360` | dialog floating, 336 wide, radius 28: padding 0, body 20, body gap 16, header gap 12<br>margins: header margin -20 -20 0 -20 [kit] |

## Edit automation (full screen)

| Rule                                | Result | What                                                                                                                                                                                 |
| ----------------------------------- | ------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| §8 big dialog full screen on phones | Pass   | `M3FullscreenDialog`; at 1200 px a 720 px floating card (the kit's behaviour).                                                                                                       |
| Steps read as sentences, one list   | Pass   | One `.linked` list: drag handle, 22 px icon in a tonal circle, the sentence ("Turn on Do Not Disturb", "If it is between 22:00 and 07:00 / Then 1 step"), chevron. Add a step below. |
| Drag to reorder                     | Pass   | The handle drags (pointer events, works with touch); the held row rises (`--schh`, shadow), the others move aside.                                                                   |
| More options                        | Pass   | Confirm before running (no / popup / notification), take turns, stop or continue on error; folded by default.                                                                        |

| Shot                      | Measured (computed styles, px)                                                                                                                                                                                                                                               |
| ------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `editor-360`              | dialog full screen: top bar gap 8, content 16 16 24, content's form gap 16<br>linked list corners 20 20 6 6 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 20 20 gap 2<br>margins: div.sec-label margin 2 0 -4 0 [kit]                                |
| `editor-more-options-360` | dialog full screen: top bar gap 8, content 16 16 24, content's form gap 16<br>linked list corners 20 20 6 6 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 20 20 gap 2<br>margins: div.sec-label margin 2 0 -4 0 [kit]                                |
| `editor-turns-360`        | dialog full screen: top bar gap 8, content 16 16 24, content's form gap 16<br>linked list corners 20 20 6 6 / 6 6 20 20 gap 2<br>margins: div.sec-label margin 2 0 -4 0 [kit]                                                                                                |
| `editor-1200`             | dialog floating, 720 wide, radius 28: padding 20 0, body 0 24 8, body gap 16, header gap 12, footer gap 8<br>linked list corners 20 20 6 6 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 20 20 gap 2<br>margins: div.sec-label margin 2 0 -4 0 [kit] |
| `editor-dark-360`         | dialog full screen: top bar gap 8, content 16 16 24, content's form gap 16<br>linked list corners 20 20 6 6 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 20 20 gap 2<br>margins: div.sec-label margin 2 0 -4 0 [kit]                                |

## Step dialogs (small floating, big full screen)

| Rule                     | Result | What                                                                                                                               |
| ------------------------ | ------ | ---------------------------------------------------------------------------------------------------------------------------------- |
| §8 size by content       | Pass   | Small steps (one choice or one field) in `M3Dialog`; big steps (If, Lights, Web request, Print, Notification, Repeat) full screen. |
| Head shows the sentence  | Pass   | The first row repeats the step's sentence with its icon, updated as fields change.                                                 |
| More options             | Pass   | Wait before, on error (Usual / stop / continue), only if…: folded.                                                                 |
| Footer                   | Pass   | Remove (text, error color) and Done (filled), 8 apart.                                                                             |
| Android 17 local network | Pass   | Print and Web request say it in one line with Allow when the permission is missing.                                                |

| Shot                    | Measured (computed styles, px)                                                                                                                                                                   |
| ----------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `step-small-360`        | dialog floating, 324 wide, radius 28: padding 20 0, body 0 24 8, body gap 16, header gap 12, footer gap 8<br>margins: div.sec-label margin 2 0 -4 0 [kit]                                        |
| `step-more-options-360` | dialog floating, 324 wide, radius 28: padding 20 0, body 0 24 8, body gap 16, header gap 12, footer gap 8<br>margins: div.sec-label margin 2 0 -4 0 [kit]                                        |
| `step-if-360`           | dialog full screen: top bar gap 8, content 16 16 24, content's form gap 16<br>linked list corners 20 20 20 20<br>linked list corners 20 20 20 20<br>margins: div.sec-label margin 2 0 -4 0 [kit] |
| `step-lights-360`       | dialog full screen: top bar gap 8, content 16 16 24, content's form gap 16<br>margins: div.sec-label margin 2 0 -4 0 [kit]                                                                       |
| `step-http-360`         | dialog full screen: top bar gap 8, content 16 16 24, content's form gap 16<br>margins: div.sec-label margin 2 0 -4 0 [kit]                                                                       |
| `step-print-360`        | dialog full screen: top bar gap 8, content 16 16 24, content's form gap 16<br>form gap 16<br>margins: div.sec-label margin 2 0 -4 0 [kit]                                                        |

## Add a step (picker)

| Rule                 | Result | What                                                                                                                                     |
| -------------------- | ------ | ---------------------------------------------------------------------------------------------------------------------------------------- |
| Searchable icon grid | Pass   | Search field, category chips (All, Phone, Media, Lights, Apps, Web, Show, Logic, Your apps, Print), tiles with a 24 px icon and a label. |
| Your apps            | Pass   | An empty state (nothing registered yet), no fake entries.                                                                                |
| No holes             | Pass   | Three equal columns; labels wrap to two lines inside equal tiles.                                                                        |

| Shot                | Measured (computed styles, px)                                                                                                                                          |
| ------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `picker-360`        | dialog floating, 336 wide, radius 28: padding 0, body 20, body gap 16, header gap 12<br>margins: header margin -20 -20 0 -20 [kit]; div.sec-label margin 2 0 -4 0 [kit] |
| `picker-web-360`    | dialog floating, 336 wide, radius 28: padding 0, body 20, body gap 16, header gap 12<br>margins: header margin -20 -20 0 -20 [kit]; div.sec-label margin 2 0 -4 0 [kit] |
| `picker-search-360` | dialog floating, 336 wide, radius 28: padding 0, body 20, body gap 16, header gap 12<br>margins: header margin -20 -20 0 -20 [kit]; div.sec-label margin 2 0 -4 0 [kit] |
| `picker-1200`       | dialog floating, 480 wide, radius 28: padding 20 0, body 0 24 8, body gap 16, header gap 12<br>margins: div.sec-label margin 2 0 -4 0 [kit]                             |
| `picker-dark-360`   | dialog floating, 336 wide, radius 28: padding 0, body 20, body gap 16, header gap 12<br>margins: header margin -20 -20 0 -20 [kit]; div.sec-label margin 2 0 -4 0 [kit] |

## Run log

| Rule     | Result | What                                                                                                         |
| -------- | ------ | ------------------------------------------------------------------------------------------------------------ |
| §8 sheet | Pass   | `M3Dialog sheet`: the last 50 runs, one `.linked` list; a failed run shows its step and note in error color. |
| §14      | Pass   | "Ran 2 min ago · tag", "Try it now".                                                                         |

| Shot         | Measured (computed styles, px)                                                                                                                                                                                                                                                                                           |
| ------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `runlog-360` | dialog floating, 336 wide, radius 28: padding 0, body 20, body gap 16, header gap 12<br>linked list corners 20 20 6 6 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 20 20 gap 2<br>linked list corners 20 20 6 6 / 6 6 20 20 gap 2<br>margins: header margin -20 -20 0 -20 [kit] |

## Chores (list, empty)

| Rule                | Result | What                                                                                                                             |
| ------------------- | ------ | -------------------------------------------------------------------------------------------------------------------------------- |
| §6 title row        | Pass   | `Chores` + "2 due", **New** filled.                                                                                              |
| §11 empty state     | Pass   | Card, mark, `h2`, one sentence ("Tap a tag when it's done…"), one filled button.                                                 |
| Cards: same anatomy | Pass   | Progress ring (22 px icon inside), name, due line, menu; then schedule · last done, and Done (filled when due, tonal otherwise). |
| Text fits           | Fix    | Names were ellipsized at 360 px ("Take the bins …"): they wrap now.                                                              |
| Due color           | Pass   | "Overdue by 2 h" in `--error`, 600.                                                                                              |

| Shot               | Measured (computed styles, px)                                                                                                                       |
| ------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------- |
| `chores-360`       | main column padding 16 16 96<br>`.page` gap 16<br>`.card-grid` gap 12<br>3 cards, padding 20 22<br>margins: div.acts margin auto (pushed to the end) |
| `chores-1200`      | main column padding 24 32 48<br>`.page` gap 16<br>`.card-grid` gap 12<br>3 cards, padding 20 22<br>margins: div.acts margin auto (pushed to the end) |
| `chores-dark-360`  | main column padding 16 16 96<br>`.page` gap 16<br>`.card-grid` gap 12<br>3 cards, padding 20 22<br>margins: div.acts margin auto (pushed to the end) |
| `chores-empty-360` | main column padding 16 16 96<br>`.page` gap 16<br>1 cards, padding 32 16                                                                             |

## New chore, history

| Rule      | Result | What                                                                                                                          |
| --------- | ------ | ----------------------------------------------------------------------------------------------------------------------------- |
| §8        | Pass   | New chore: `M3Dialog sheet` (name, Every… / On days, the schedule, icon grid). History: `M3Dialog sheet`, one `.linked` list. |
| Text fits | Fix    | "4 days ago" wrapped onto two lines in the history rows: it stays on one now.                                                 |

| Shot                   | Measured (computed styles, px)                                                                                                                                                                                           |
| ---------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `chore-new-360`        | dialog floating, 336 wide, radius 28: padding 0, body 20, body gap 16, header gap 12, footer gap 8<br>margins: header margin -20 -20 0 -20 [kit]; div.sec-label margin 2 0 -4 0 [kit]; footer margin 0 -20 -20 -20 [kit] |
| `chore-new-weekly-360` | dialog floating, 336 wide, radius 28: padding 0, body 20, body gap 16, header gap 12, footer gap 8<br>margins: header margin -20 -20 0 -20 [kit]; div.sec-label margin 2 0 -4 0 [kit]; footer margin 0 -20 -20 -20 [kit] |
| `chore-history-360`    | dialog floating, 336 wide, radius 28: padding 0, body 20, body gap 16, header gap 12<br>linked list corners 20 20 6 6 / 6 6 6 6 gap 2 / 6 6 20 20 gap 2<br>margins: header margin -20 -20 0 -20 [kit]                    |

## Settings (new cards) and Find the strip

| Rule              | Result | What                                                                                                                                                                                                                                      |
| ----------------- | ------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Kit setting rows  | Pass   | Phone access (NFC, Do Not Disturb, notifications, system settings, nearby devices, location, local network, calls, messages, alarms on time), Light strip, Printer, Remembered values: the kit's `settingRows.css`, one line of why each. |
| §8 Find the strip | Pass   | `M3Dialog`: a read-only Bluetooth scan, strips first, one `.linked` list, "Close / Far" from the signal, Look again.                                                                                                                      |

| Shot                | Measured (computed styles, px)                                                                                                                                     |
| ------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `settings-360`      | main column padding 16 16 96<br>`.page` gap 16<br>7 cards, padding 20 22, card head gap 12, 12 below<br>acts gap 8<br>margins: div.card-head margin 0 0 12 0 [kit] |
| `settings-1200`     | main column padding 24 32 48<br>`.page` gap 16<br>7 cards, padding 20 22, card head gap 12, 12 below<br>acts gap 8<br>margins: div.card-head margin 0 0 12 0 [kit] |
| `settings-dark-360` | main column padding 16 16 96<br>`.page` gap 16<br>7 cards, padding 20 22, card head gap 12, 12 below<br>acts gap 8<br>margins: div.card-head margin 0 0 12 0 [kit] |
| `light-scan-360`    | dialog floating, 324 wide, radius 28: padding 20 0, body 0 24 8, body gap 16, header gap 12, footer gap 8<br>linked list corners 20 20 6 6 / 6 6 20 20 gap 2       |

## Native screens (no WebView)

`PopupActivity` (popup step, "Run this automation?", what a tag holds) draws the kit's dialog in
Android views with the app's own color roles (`Palette`, from the theme and seed color the web side
stored). Notifications (steps, confirm, chores) use the system's layout with the step's icon.

| Rule                           | Result | What                                                                                                                                                                                                                                                                                           |
| ------------------------------ | ------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Icon and title on one head row | Fix    | The icon sat in a chip above the title. Now a head row like `.card-head`: a 22 dp symbol, 12 dp, the 22 sp title, vertically centered. Every card has an icon: the step's or automation's, else bolt / contactless / popup.                                                                    |
| Kit dialog spacing             | Fix    | Card padding 20 dp top, 24 dp sides, 20 + 8 dp bottom (the kit's dialog padding and body bottom); 16 dp between head, body, rows and buttons; buttons 40 dp pills, 8 dp apart.                                                                                                                 |
| The dim behind                 | Fix    | The dim stopped at the status and navigation bars (a dark band at the top, black at the bottom: the legacy theme drew no bar backgrounds and the translucent flags added a scrim). Now `windowDrawsSystemBarBackgrounds`, transparent bars and the window's own dim (0.45): even edge to edge. |
| Tag rows                       | Pass   | One linked list (20 / 6 dp corners, 2 dp apart, like `.linked`), 20 dp icon, title over value, Copy.                                                                                                                                                                                           |
| Blank card                     | Fix    | A popup task brought back without extras (after an update) showed an empty "Beacon" card: it closes itself now.                                                                                                                                                                                |
| Notifications                  | Pass   | Chore: ongoing, no Done button ("Tap its tag when it's done."), posts again if dismissed. Confirm: Run / Cancel, gone after 5 min. Step: title, text, up to 3 buttons that run other automations.                                                                                              |

### Measured on the phone (density 401 dpi, 2.506 px per dp; `screenshots/0.2.0/phone/21-confirm-head-v2.png`)

| What                                    | Measured                              | Expected                             |
| --------------------------------------- | ------------------------------------- | ------------------------------------ |
| Card side margin                        | 12.0 dp                               | 12 dp                                |
| Button right inset (card side padding)  | 23.9 dp                               | 24 dp                                |
| Space under the buttons                 | 27.9 dp                               | 28 dp                                |
| Button height                           | 39.9 dp                               | 40 dp                                |
| Icon box                                | 23.9 dp                               | 22 dp + the glyph's ink rounding     |
| Icon ink to title ink                   | 14.4 dp                               | 12 dp gap + the glyph's side bearing |
| Icon and title centers                  | 2 dp apart                            | centered                             |
| Dim: status bar, middle, navigation bar | the same 0.55 × the launcher's pixels | even                                 |

Phone shots: `12-popup-head.png`, `13-confirm-head.png`, `21-confirm-head-v2.png` (confirm), `22-read-tag-popup.png`
(what a tag holds), `08-notifications.png`, `15-chore-and-resume.png`, `16-chore-stays.png`.

## Left as is

- At 360 px the title row's actions wrap under the title when there are two (Automations: Run log +
  New). That's the kit's title row (§6); the order and spacing stay right.
- Settings at 360 px puts each Allow button under its row's text: the kit's setting rows do that
  under 400 px.
