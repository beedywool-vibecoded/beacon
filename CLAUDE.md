# Beacon

Beacon is an Android NFC tag app: write tags (links, Wi-Fi, contacts, calls, messages, e-mail, open an
app, several records on one tag), read and inspect them, run **tag automations** even with Beacon
closed, manage a named library of tags (copy, erase, password, read-only), chores, and **alarms
that only their tag stops**. **Phone only**: no
server, no sign-in, everything stays on the phone.

It is a **Capacitor** app: the UI is the owner's app template on the kit, **`@beedywool/kit`**
([beedywool-vibecoded/kit](https://github.com/beedywool-vibecoded/kit)), built from `web/` and wrapped
by the Android project in `android/`, with Beacon's own Kotlin plugin for NFC and the automations.
**Read the kit's docs/design.md (`web/node_modules/@beedywool/kit/docs/design.md`) before changing
anything visible**, and keep the UI grandpa-simple: one clear path per page, few visible options.

The sibling app **Shield** (`casa.mignon.shield`) copies this setup: same folders, same Gradle
settings, same signing key, same battery rules. Its control contract is [docs/shield-intent.md](docs/shield-intent.md).

## Layout

| Path                                                       | What                                                                                                                                                                     |
| ---------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `web/src/app.ts`, `main.ts`, `icons.ts`, `styles.css`      | Name, mark, sections, theme; the kit's install (`pwa: false`, no sign-in, `updates` from GitHub releases)                                                                |
| `web/src/views/`                                           | Tags (home), Tag (one tag), Write, Automations, Chores, Alarms, Settings (the kit's `SettingsPage`, no-auth form)                                                        |
| `web/src/components/steps/`                                | The automation editor: step rows (sentences), step dialogs, "Add a step" picker, conditions, turns                                                                       |
| `web/src/lib/steps.ts`, `gallery.ts`, `chores.ts`          | Step types, sentences and fields (a contract with `Steps.kt`); ready-made automations; chore schedules                                                                   |
| `web/src/lib/alarms.ts`, `components/AlarmEditor.vue`      | Alarms (a contract with `AlarmPlan.kt`, same next-ring maths and tests); the alarm editor                                                                                |
| `web/src/lib/link.ts`, `components/LinkPicker.vue`         | What a tag does: the automation or chore written on it (`linkOf`), one `writeLink` for every write (library keeps `automation` / `chore`), the tag page's picker         |
| `web/src/lib/presets.ts`, `pwas.ts`                        | Extension points ("Your apps" presets, Lights scenes); the web apps the person adds (none ship)                                                                          |
| `web/src/lib/appLinks.ts`, `appPresets.ts`, `appStore.ts`  | The app connections (Settings → Apps: address + token), what each app offers as presets and gallery entries, their storage and preset sources                            |
| `web/src/components/`                                      | Beacon's pieces: the "hold a tag" dialog, record and action editors, pickers, dialogs                                                                                    |
| `web/src/lib/records.ts`, `actions.ts`                     | What can be written and what automations do: the shapes shared with the native side (a contract)                                                                         |
| `web/src/lib/nfc.ts`                                       | The bridge's TypeScript interface (`registerPlugin('BeaconNfc')`)                                                                                                        |
| `web/src/lib/nfcFake.ts`                                   | The browser's stand-in for the plugin (dev and screenshots), driven by `window.beaconFake`                                                                               |
| `web/src/lib/store.ts`, `library.ts`, `backup.ts`          | Data in Capacitor Preferences; the backup file (Settings → Data → Backup)                                                                                                |
| `web/capacitor.config.ts`                                  | `appId: 'casa.mignon.beacon'`, `webDir: 'dist'`, `android.path: '../android'`                                                                                            |
| `android/app/src/main/java/casa/mignon/beacon/`            | `MainActivity` (WebView), `BeaconNfcPlugin` (the bridge), `AutomationActivity` (tags, UI closed), `Store`                                                                |
| `…/beacon/nfc/`                                            | `Ndef`, `Records`, `Wsc`, `Ntag`: pure Kotlin (JVM tests); `TagOps`: android.nfc on the reader thread                                                                    |
| `…/beacon/automation/`                                     | `Steps`/`Engine`/`Conditions`/`Template` (pure, JVM tests), `Runner` (threads, long waits, run log), `AndroidEffects` (each step on Android), `Shield`                   |
| `…/beacon/chores/`, `lights/`, `ui/`                       | Chore schedule + alarm + notifications; ELK-BLEDOM frames + BLE send; native popups, notifications, palette, icons                                                       |
| `…/beacon/alarms/`                                         | `AlarmPlan` (pure, JVM tests), `Alarms` (the one alarm clock, sunrise steps), `AlarmService` (ringing only), `AlarmActivity` (the ringing screen)                        |
| `…/beacon/ui/Kit*.kt`, `MorphShapeView`, `DriftShapesView` | The kit's shapes, motion and font for native screens, copied from Shield (app files, not kit files); `assets/fonts/google-sans-flex.ttf` (`tools/build-native-font.mjs`) |
| `android/app/src/test/`                                    | JVM unit tests: NDEF bytes, records, Wi-Fi, NTAG pages and passwords, automation parsing, alarm times and rules                                                          |
| `android/app/build.gradle`                                 | Version from `web/package.json`, release signing from `BEACONSHIELD_*` properties, R8 + resource shrink                                                                  |
| `tools/build-app-icons.mjs`, `screenshots.mjs`             | Favicon and adaptive icon (shape at 55 % of the canvas, like the PWAs'); screenshots with the fake bridge                                                                |
| `tools/screenshots-automations.mjs`                        | The 0.2 pages and dialogs (automations, editor, picker, chores, settings) and `spacing.json` (measured)                                                                  |
| `tools/native-icons.sh`                                    | The Material Symbols font and `res/raw/icon_names.txt` for native popups and notification icons                                                                          |
| `.github/workflows/release.yml`                            | A `v*` tag: checks, JVM tests, signed release APK attached to the GitHub release                                                                                         |
| `docs/shield-intent.md`                                    | The broadcast, extras and signature permission Shield must implement                                                                                                     |

## How the pieces talk

- **Web → native**: `BeaconNfc.<method>()` (Capacitor plugin, `@CapacitorPlugin(name = "BeaconNfc")`,
  registered in `MainActivity` before `super.onCreate`). Errors reject with a `code` the web side
  reads (`ScanErrorCode` in `nfc.ts`) and a message already written for people (shown as is).
- **A scan** (`holdTag` in `lib/scan.ts`): `scan({ op, … })` turns NFC **reader mode** on, the first tag
  does the op on the reader's thread (`TagOps.perform`), reader mode goes off, the promise resolves
  with the tag read back. A wrong tag (`uid`/`notUid`) or a tag pulled away early keeps the wait
  going and sends a `scanNote` event (the dialog's line). A write to a password-protected tag rejects
  with `auth`; the dialog asks for the password and the op is sent again with it.
- **Settings** (the kit's `SettingsPage`, `auth: false`, `remember`): General is the kit's alone
  (Appearance, About); Beacon's tabs are **Access** (NFC, notifications, alarms, install updates;
  then what some steps need), **Devices** (light strip, Shield), **Apps** (the owner's apps Beacon
  talks to) and **Data** (backup, run log, remembered values), each two columns of cards (one under
  900 px).
- **Data**: Capacitor Preferences = SharedPreferences `CapacitorStorage`, keys as given, **one writer
  per key**. The web side writes `beacon.tags`, `beacon.automations`, `beacon.chores`, `beacon.light`,
  `beacon.apps` (app connections) and the theme; the native side writes `beacon.scans` (merged into the library),
  `beacon.runs` (the last 50 runs), `beacon.vars` (remembered values), `beacon.turns` and
  `beacon.choreDone` (the web side asks native to append: `choreDone`; it only ever removes runs and
  values, on Clear and Forget all), `beacon.alarmState` and `beacon.alarmNext`. The web side writes
  `beacon.alarms`. Suspended runs live in a
  native-only file, `beacon.native`. Field names in `actions.ts`/`steps.ts`/`records.ts` are a
  contract with `Steps.kt`/`Records.kt`.
- **Chores**: a chore tag carries `casa.mignon.beacon:c` with `<id>.<key>`; a tap marks it done (a
  toast, no UI). When due, an ongoing notification (no Done button: the tag is the proof) stays until
  the tag is tapped; dismissing it posts it again.
- **Automations**: the tag carries one external record `casa.mignon.beacon:a` with `<id>.<key>` (the
  key: 12 random bytes, so an app forging an NFC intent can't trigger it). Android's
  `NDEF_DISCOVERED` filter on `vnd.android.nfc://ext/casa.mignon.beacon:a` starts `AutomationActivity`
  (transparent, own task, no recents), which runs the steps natively (no WebView) and finishes. Actions stay in the app:
  editing them needs no new write. **A tag run is silent**: nothing is shown unless the automation's
  own Show steps say something; a failed step leaves one notification ("A step failed. Tap to see
  which.", it opens that automation's run log), never a toast.
- **Alarms** (`/alarms`, in the hub on a phone): one column of cards in the person's order (dragged
  by the handle, `moveAlarm`), each with its name, time, repeat days (none: once), the tag
  that stops it (from the library or scanned now: kept in Tags as "Alarm tag"), a sound from Android's
  alarm sound picker, its volume (starts at `volStart` %, rises to `volEnd` % over `rampSec`: shares of
  the phone's loudest alarm volume; the alarm stream is set to its max while it rings and put back after,
  `AlarmService.raiseVolume`/`restoreVolume`, kept on disk so a force-stop is undone on the next start;
  `AlarmPlan.loudness` maps % to gain over 40 dB), vibrate, Lights sunrise (the strip fades from dim warm to bright white over 5–30
  min before; skipped silently with no strip or no Bluetooth). `Alarms.sync` (after every change, on
  app start, from `BootReceiver`) arms **one** `setAlarmClock` (status-bar icon, the time in Quick
  Settings and on the lock screen; its show intent opens `/alarms`) for the next alarm or the snooze,
  and cancels it when none is on. A time missed by more than 10 min (phone off) is skipped; a saved or
  turned-on alarm never rings for a time before it was armed (`armed`). Ringing: `AlarmReceiver` starts
  `AlarmService` (foreground `mediaPlayback`: Android 17's audio hardening mutes background alarm sound
  from a `systemExempted` service), the slot recorded as rung first (`Alarms.begin`, pure
  `AlarmPlan.begin`). Android refuses that start from the background without exact alarms allowed: the
  receiver then posts the ringing notification itself on the `alarms_ring` channel (the phone's alarm
  sound, insistent), and `AlarmActivity` starts the service once it is in front (`AlarmService.ensure`).
  The service plays the sound as `USAGE_ALARM` (the alarm's own rise), vibrates, and posts the high-priority notification whose full-screen intent opens
  `AlarmActivity` over the lock screen (Shield's block-screen look, Snooze and Stop as 96 dp buttons).
  Once that screen shows (`AlarmService.screenShown`), the notification moves to the quiet
  `alarms_quiet` channel without its full-screen intent: it stays in the shade, never over the screen.
  `AlarmActivity` handles rotation and folding itself (`configChanges`): a rebuilt screen lost its
  reader mode and the tag did nothing. On an unlocked phone in use Android
  shows that only as a heads-up: with **Show over other apps** allowed (optional, Settings → Access),
  the service also starts `AlarmActivity` directly (`takeOver`), so it always fills the screen. **Only the tag stops it**: reader
  mode in `AlarmActivity` (UID match; another tag says "Not this tag."; the tag's own automation still
  runs), or `AutomationActivity` when the tag carries Beacon's record and the screen is elsewhere. One
  snooze (10 min). While it rings, Beacon's own page has no reader on, so opening Beacon brings
  `AlarmActivity` to the front (`MainActivity.onResume` → `AlarmService.recover`/`open`), and the Alarms
  page shows an "Open the alarm" card (`openAlarm`); the page can't turn it off, edit or delete it, and
  `syncAlarms` never stops it. A ringing left behind with no service (force-stop) is cleared on Beacon's
  start when its alarm is gone or it rang past the hour (`AlarmPlan.stale`), and a ringing notification
  left with nothing ringing is removed. Stop/snooze update the state at once, then end the service. Tag lost: "Lost the tag?" asks to type a random 12-letter code (no I, L, O, Q;
  case and spaces ignored); after 10 minutes of ringing (across the snooze) a plain Stop shows; after
  an hour it goes quiet with a notification. Android 14+ needs Settings → Access → Alarm screen
  (full-screen intents) and Alarms on time (exact alarms); the Alarms page says "Alarms may not ring"
  in red while exact alarms aren't allowed. Times show on the app's 24-hour clock in English
  (`clock24`, `dayClock`; `AlarmPlan.clock` natively), whatever the phone's language.
- **Your apps**: Settings → Apps keeps one connection per app (address typed once, a token made
  in that app: Lights, Stability, Cadence API tokens; Parcel's read token; Recur, Lock; VPS Admin's
  API token as "Servers"). Each connected app registers a preset source: "Add a step" asks it for
  its list (CORS, the WebView's fetch) and picking one adds a `preset` step holding its plain steps
  (a web request with the token, then a popup or notification with the answer's `text`; a Lights
  scene is a light step; Cadence opens at the music with `?play=1`, playback being in its browser
  player). Saving replaces it by those steps (`expandPresets`): the native engine never sees a
  preset. Steps from an app carry `src` (a new token or address reaches them) and `from` (their
  sentence and icon); the native side ignores both. Lock's preset only reads, worded neutrally.
- **Android limits** (said in the UI, one line): Wi-Fi and Bluetooth can't be switched by apps (the
  Wi-Fi panel / Bluetooth settings open instead); Do Not Disturb and silent mode need notification
  policy access (Settings and Automations offer Allow); the flashlight needs no permission.
- **Updates**: the kit's About card checks the latest GitHub release (`githubReleaseUpdater`). The repo
  is public: a newer release's APK is downloaded and Android's installer opens
  (`BeaconNfc.installApk`, `REQUEST_INSTALL_PACKAGES`, FileProvider); the owner taps Install.
- **Status bar**: Capacitor's SystemBars (default `insetsHandling: 'native'`) passes the insets to the
  WebView (WebView 140+ with `viewport-fit=cover`), so `env(safe-area-inset-top)` is real and the
  kit (0.3.9+) keeps the wordmark, sticky bars and full-screen dialog bars under the status bar; 0.3.11+
  paints a `--surface` band over it so scrolled content never shows under the clock.

## Battery and size rules (Beacon and Shield)

- **No standing background work**: no services (foreground or background), no wakelocks, no polling,
  no WorkManager or JobScheduler jobs. The only exceptions, each the smallest possible:
    - **Chores: exactly one alarm**, inexact (`setWindow`, 10 min window), for the next due chore;
      `Chores.sync` re-arms it after every change and cancels it when there are no chores.
    - **A boot receiver only while chores or alarms exist**: `BootReceiver` is disabled in the manifest
      and enabled/disabled by `Chores.sync` and `Alarms.sync` (`BootReceiver.update`, PackageManager); it
      re-arms both after a reboot, a clock or time zone change, an update, or exact alarms allowed.
    - **Alarms: exactly one alarm clock** (`setAlarmClock`, never `setExact*`) for the next alarm or the
      snooze. A sunrise adds one exact wake-up at a time (`setExactAndAllowWhileIdle`, not an alarm
      clock so Quick Settings shows the real time), a 30 s step each until it rings (a short Bluetooth
      write each, like a Lights step).
    - **The one service: `AlarmService`, only while an alarm rings** (foreground, with a partial wake
      lock from its MediaPlayer for the sound). It stops the moment the alarm is stopped or snoozed, and
      after an hour by itself. NFC reader mode in `AlarmActivity` only while it is in front.
    - **Long waits: one alarm per waiting run** (exact if allowed, else `setAndAllowWhileIdle`); waits up
      to 30 s stay in the run's thread. `ResumeReceiver` continues the run (`goAsync`) and is done.
    - **Bluetooth only during a Lights step** (connect, power on first for every step that shows
      something, 400 ms for the strip to wake, then the look; write, disconnect, close; a read-only scan only
      while Settings' "Find the strip" is open). Never a kept connection.
- **Automations run from the NFC intent filter** (or a notification button / confirm popup):
  `AutomationActivity` is transparent and untouchable, never starts the WebView, starts the run on a
  thread and calls `finish()` when it is over. Nothing keeps running after it.
- **NFC reader mode only while a scan waits and the UI is in front**: on in `scan`, off on the answer,
  `cancel` or `handleOnPause` (back on resume only if the scan still waits); and in the ringing
  screen while it is in front. No foreground dispatch otherwise.
- **Lean APK**: release builds use R8 (`minifyEnabled`) and `shrinkResources`; the icon is vector only
  (no PNG mipmaps, minSdk 26); only the Capacitor plugins used (`@capacitor/app` for Back and resume,
  `@capacitor/preferences`). Add a plugin only when a feature needs it. The release APK is about 1.2 MB (the icon font for native popups).
- No service worker inside Capacitor (`pwa: false`): the web files ship in the APK.

## Never

- Put the owner's web addresses (their apps' domains) in the repository: it is public. Addresses are
  typed on the phone (Settings → Apps) and travel only in the backup file.
- Drop `android:permission="android.permission.DISPATCH_NFC_MESSAGE"` from an activity with an NFC
  filter (`AutomationActivity`): since Android 17 (target 37) the NFC service hands a tag only to an
  activity guarded by it, and tags silently do nothing with Beacon closed. That also keeps adb out:
  debug builds start runs through `DebugRunActivity` (`src/debug/`).

- Give an alarm a way to stop other than its tag, the code and the 10-minute Stop (the owner's rule),
  or arm an alarm with anything but `setAlarmClock`.
- Edit, copy or shadow a kit file: use an extension point, or change the kit and release it
  (the kit's CLAUDE.md). The kit's update extension point (`updates`) came from this app.
- Put the keystore or its passwords in the repo. They live in `~/.android/beaconshield-release.jks`,
  `~/.gradle/gradle.properties` and the repo's Actions secrets.
- Sign Beacon or Shield with another key: Shield's signature permission stops working, and Android
  refuses the update over an installed copy.
- Touch real hardware destructively while developing (make read-only, passwords) except on a tag
  meant for it.
- Hard-code a color, use a browser control where a kit component exists, let something pop in, or
  show text that says how the app works inside (the kit's design.md, §7, §9, §14).

## Commands

Every heavy command under the cap, in `background.slice` (an OOM there doesn't pop a desktop alert):
`systemd-run --user --scope -q --slice=background.slice -p MemoryMax=3G -p MemorySwapMax=0 <cmd>`.

```sh
npm install && npm run format && npm run lint                  # root: Prettier and ESLint (web, tools)
cd web && npm install && npm run build && npm test             # vue-tsc + vite, then node:test (src/**/*.test.ts)
cd web && npm run dev                                          # the UI in a browser, fake NFC (auto tap after 1.5 s)
cd web && npx cap sync android                                 # copy web/dist and the plugins into android/
cd android && ./gradlew --no-daemon testDebugUnitTest          # JVM tests (NDEF, records, NTAG, automations)
cd android && ./gradlew --no-daemon assembleDebug assembleRelease  # debug = casa.mignon.beacon.debug, installs next to the release
node tools/build-app-icons.mjs                                 # favicon + adaptive icon from the glyph
PW_MODULES=<node_modules with playwright-core> node tools/screenshots.mjs http://localhost:4173 screenshots/<version>/<feature>
PW_MODULES=… node tools/screenshots-automations.mjs http://localhost:4173 screenshots/<version>/web  # + spacing.json
```

Gradle: JDK 21 (`gradle/gradle-daemon-jvm.properties`; AGP doesn't run on JDK 27), `-Xmx2g`, Kotlin
in process, `--no-daemon`. The SDK path is in `android/local.properties` (not committed). The emulator
needs more than 4.5 GB and has no NFC: test NFC on a real phone.

Debug builds (`applicationIdSuffix ".debug"`, `src/debug/AndroidManifest.xml` drops Shield's
signature permission) install next to the owner's release app and accept `TEST_PAYLOAD` / `TEST_CHORE`
extras through the debug-only `DebugRunActivity` (README). Uninstall the debug app when done: its NDEF filter competes with the release app's.
**No printing**: 0.2.0 had Print steps (a GPL port of foo2hbpl1); the owner removed printing in
0.2.1. A stored print step is shown as "This step isn't available anymore" (Remove) and skipped by
the engine with that line in the run log (`Steps.REMOVED`, `isGone` in `steps.ts`). Don't bring it
back.

## Lists

Rows that belong together are one `.linked` list (20 px outer corners, 6 px between, 2 px apart):
the tags library, the kinds to write or add (`KindRows`), the records on the Write page, the actions
of an automation, the Tag page's tools. Never separate rounded cards stacked with gaps.
`tools/screenshots.mjs` logs every visible linked list's corners and gaps. `docs/audit-0.1.1.md` is
the last page-by-page check against the kit's rules.

## Screenshots

`screenshots/<web version>/<feature>/` (ignored by git), from the built app in Chromium with the fake
bridge (`tools/screenshots.mjs`): 360 px, 1200 px where the layout changes, dark when colors matter.
