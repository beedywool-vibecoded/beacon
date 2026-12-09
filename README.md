# Beacon

An Android app for NFC tags.

- **Write** links, text, Wi-Fi, contacts, calls, messages, e-mail, or "open an app". A tag can hold several of them.
- **Read** a tag: its type, ID, memory, what's written on it, and whether it's locked.
- **Automations**: a tag runs a list of steps that read like sentences: phone settings, media, lights
  (an ELK-BLEDOM strip over Bluetooth), apps and links, web requests, Tasker and MacroDroid, popups and
  notifications, Shield. Waits, repeats, conditions (time, days,
  Wi-Fi, battery…), turns (each tap does the next list) and remembered values. Start from a ready-made
  one. They work even when Beacon is closed, and quietly: only their own popups and notifications
  show (a failed step leaves one notification).
- **Your apps**: connect your own apps once in Settings → Apps (their address and a token made there)
  and their steps show under Your apps: Lights scenes, Stability habits, meals and moods, a Cadence
  playlist, Parcel's parcels, Recur's next payments, Lock's time left, a server's status or restarting
  one app.
- **Chores**: tap a chore's tag when it's done; Beacon reminds you when it's due again.
- **Manage** a named list of your tags. You can copy, erase, set a password, or make a tag read-only.

Everything stays on the phone. There is no account and no server. **Settings → Data → Backup**
exports your tags and automations to one file and imports them back.

Beacon is a Capacitor app. The UI is Vue 3 on the shared kit (`@beedywool/kit`), and the NFC work
and automations are in Kotlin. [CLAUDE.md](CLAUDE.md) explains the structure.

## Install

Every release on GitHub has a signed `beacon-<version>.apk`
([Releases](https://github.com/beedywool-vibecoded/beacon/releases)). Download it on the phone and
open it. The first time, Android asks you to allow installs from the browser.

The About card in Settings checks for a new release. The repository is private, so the app can't
download the update itself. It opens the releases page instead, where you sign in to GitHub and
download the APK.

After installing:

- **NFC** must be on. Settings → Access opens the right screen.
- **Do Not Disturb** and silent-mode automations need notification policy access. Tap Allow in
  Settings or on Automations.
- Wi-Fi and Bluetooth can't be switched by an app. Those automations open the Wi-Fi panel or the
  Bluetooth settings instead.

## Prerequisites (to build)

- **Bun** 1.4
- **JDK 21** (Android Gradle Plugin 9 doesn't run on newer JDKs). Gradle finds it through
  `android/gradle/gradle-daemon-jvm.properties`.
- **Android SDK** with platform 37 and build tools, for example in `~/Android/Sdk`. Put
  `sdk.dir=/home/<you>/Android/Sdk` in `android/local.properties`. That file is not committed.

## Build

```sh
bun install                                   # root: lint and format tools, the kit
cd web && bun install && bun run build && bun run test
bunx --bun cap sync android                   # copies web/dist into the Android project
cd ../android
./gradlew --no-daemon testDebugUnitTest       # JVM tests: NDEF, records, NTAG, automations
./gradlew --no-daemon assembleDebug           # app/build/outputs/apk/debug/app-debug.apk
./gradlew --no-daemon assembleRelease         # signed if the keystore properties are set (below)
adb install -r app/build/outputs/apk/release/app-release.apk
```

To work on the UI without a phone, run `cd web && bun run dev` (or `bun run build && bunx --bun vite preview`).
The browser uses a fake NFC bridge that taps a tag 1.5 s after a scan starts. You can control it from
the console with `window.beaconFake`.

### Testing an automation without a tag

Debug builds are `casa.mignon.beacon.debug` and install next to the release app. They also accept the
tag's payload as an extra. Get the automation's (or chore's) `id` and `key` from a backup file
(Settings → Data → Backup → Export). Then run:

```sh
adb shell am start -n casa.mignon.beacon.debug/casa.mignon.beacon.DebugRunActivity \
    --es casa.mignon.beacon.TEST_PAYLOAD '<id>.<key>'      # an automation
adb shell am start -n casa.mignon.beacon.debug/casa.mignon.beacon.DebugRunActivity \
    --es casa.mignon.beacon.TEST_CHORE '<id>.<key>'        # a chore marked done
```

Release builds ignore these extras. Only a real tag can run an automation there. Uninstall the debug
app afterwards: it also answers Beacon tags.

## Releases

1. Bump `version` in `web/package.json`. The Android `versionName` and `versionCode` come from it.
2. Commit, then tag and push: `git tag v0.2.0 && git push origin main v0.2.0`.
3. The **Release** workflow (`.github/workflows/release.yml`) runs the checks, the web tests and the
   JVM tests, builds the signed release APK, and attaches it to the GitHub release as `beacon-0.2.0.apk`.

The workflow needs these repository secrets:

| Secret                           | Value                                            |
| -------------------------------- | ------------------------------------------------ |
| `BEACONSHIELD_KEYSTORE_BASE64`   | `base64 -w0 ~/.android/beaconshield-release.jks` |
| `BEACONSHIELD_KEYSTORE_PASSWORD` | the keystore password                            |
| `BEACONSHIELD_KEY_ALIAS`         | `beaconshield`                                   |
| `BEACONSHIELD_KEY_PASSWORD`      | the key password                                 |

Local release builds read the same names (without `_BASE64`, with `BEACONSHIELD_KEYSTORE` as the
file path) from `~/.gradle/gradle.properties`.

## The signing key: back it up

> [!WARNING]
> Beacon and Shield are signed with **one key**, `~/.android/beaconshield-release.jks`. Its passwords
> are in `~/.gradle/gradle.properties` as `BEACONSHIELD_*`. **Back up both somewhere safe, off this
> computer** (a password manager, for example).
>
> If you lose the key, no update can ever install over the apps on your phone. You would have to
> uninstall them, which deletes their data unless you exported a backup first. Shield would also
> stop accepting commands from Beacon until both apps are reinstalled with a new key. The copy in
> the GitHub secrets can't be read back.

## Shield

Beacon's "Shield on / off" action sends a signature-protected broadcast to the sibling app Shield.
The contract is in [docs/shield-intent.md](docs/shield-intent.md).
