# TV Limpia: clean up an Android TV from the TV itself

**English** | [Español](README.es.md)

[![CI](https://github.com/DanielMino19/tv-limpia/actions/workflows/ci.yml/badge.svg)](https://github.com/DanielMino19/tv-limpia/actions/workflows/ci.yml)

TV Limpia is an **Android TV / Google TV app** that you install on the TV itself (for example from a
USB stick) and that makes it lighter by disabling the ads, tracking, store demos and factory
bloatware nobody asked for. It uninstalls nothing, needs no root and no PC, and everything can be undone.

## Why

Cheap smart TVs ship with dozens of pre-installed apps that run in the background, eat the little RAM
they have, and phone home. Existing tools ("debloaters") need a computer, `adb` on the command line and
knowledge of package names. The goal here was something a non-technical owner can run with the TV remote,
safely, and with a guaranteed way back.

## Highlights

- **Multi-model.** Ships 173 community per-model lists, plus my own lists tested on real TVs
  (`core/spec/listas-propias/`), plus safe per-brand fallbacks. If a model has no list, a generic one marks
  only ads, tracking and demos.
- **Safe by construction.** Every package goes through the planner's protection rules (Wi-Fi, Play Store,
  remote control, HDMI inputs, keyboard, current launcher, setup wizard, anything persistent or required
  by the system). Voice, cast, updates and streaming are only disabled if the user opts in.
- **Reversible.** Before touching anything it stores a restore point inside the app and a copy on the TV
  (`/sdcard/tvlimpia/`). Restore from the app (one by one or all) or from a PC with `tools/restaurar.sh`.
  A watchdog re-enables the stock launcher if the home screen does not come back.
- **No internet.** The only socket the app opens is to the TV's own `adbd` at `127.0.0.1:5555`
  (`LoopbackSocketFactory` rejects any other address). No analytics, no crash reporting, no auto-update.

## How it works

The app connects over ADB to the same TV it is running on (after the user enables debugging in Developer
options), reads brand/model/installed apps, builds a plan and runs `pm disable-user --user 0` for each
selected package. To keep the dependency surface at zero it ships its **own ADB client in Kotlin**
(protocol, RSA auth, shell v2, sync) instead of bundling a native `adb` binary.

```mermaid
flowchart TD
    UI[Compose TV UI<br/>D-pad navigable] --> L[core/limpieza<br/>analyse, choose, clean, restore]
    L --> PL[core/planner<br/>protection rules]
    SPEC[core/spec<br/>per-model debloat lists] --> PL
    PR[core/probe<br/>read brand, model, packages] --> PL
    PL --> OPS[core/ops<br/>typed ops rendered to shell lines]
    OPS --> S[adb/session<br/>queue, watchdog, retries]
    S --> W[adb/wire<br/>ADB protocol, auth, streams]
    W -->|127.0.0.1:5555 only| ADBD[(adbd on the same TV)]
    L --> RP[(Restore point<br/>app storage + /sdcard/tvlimpia)]
```

Instructions for end users are in [`LEEME.txt`](LEEME.txt) (Spanish).

## Safety and privacy design

- Loopback-only networking enforced in code and covered by a test (`SinInternetTest`).
- Operations are modelled as typed values (`Op`) with an explicit inverse; the renderer is covered by golden
  files and property tests, and a hostile-frame fuzz test hardens the ADB wire layer.
- A restore point is written before the first change, and a rollback watchdog runs on the TV while the
  launcher is being touched.
- Conformance fixtures from real devices are redacted (serials, MACs, IPs); a test fails if any leaks back in.

## Optional: from a PC

Some TVs only offer "Wireless debugging" with a pairing code. `tools/habilitar-5555.sh` makes it listen on
5555 until next reboot. Then:

- `tools/optimizar.sh IP:PORT [packages]`: 0.5x animations, background-run limits for streaming apps, cache trim.
  Undo with `tools/deshacer-optimizacion.sh`.
- `tools/instalar-smarttube.sh IP:PORT`: installs [SmartTube](https://github.com/yuliskov/SmartTube) (stable
  release, per-CPU APK, SHA-256 verified).
- `tools/restaurar.sh IP[:PORT]`: re-enables everything listed in the on-TV restore point.

## Project structure

| Module | What it is |
| :- | :- |
| `tv/app` | The Android TV app (Jetpack Compose, remote-control navigation) |
| `core/limpieza` | Analyse, choose, clean, restore; the restore point |
| `core/planner`, `core/ops`, `core/probe`, `core/spec`, `core/model` | Planner, protection rules, TV probing, per-model lists, domain model |
| `adb/wire`, `adb/session` | Own Kotlin ADB client (protocol, RSA auth, shell v2, sync) and session manager |
| `testing/*`, `fixtures/` | Fake `adbd` and redacted captures from real TVs, used by the tests |
| `third_party/cleanyourtv` | Community `debloat.txt` lists (pinned) |
| `tools/` | PC helper scripts |

## Tech stack

Kotlin 2.4, Jetpack Compose for TV, Coroutines and kotlinx.serialization, Gradle (Kotlin DSL, convention
plugins in `build-logic`, version catalog), JDK 21, minSdk 28. Tests: kotlin.test / JUnit with a fake `adbd`,
golden files, property and fuzz tests. CI: GitHub Actions.

## Build

Requires JDK 21 and the Android SDK (platform 37, build-tools 36).

```bash
export JAVA_HOME=~/.local/jdk-21 ANDROID_HOME=~/Android/Sdk
./gradlew test                     # core, ADB and cleaning tests
./gradlew :tv:app:assembleRelease  # APK in tv/app/build/outputs/apk/release/
```

To sign the release, create `keystore.properties` in the repo root (git-ignored):

```properties
storeFile=/path/to/tv-limpia-release.jks
storePassword=...
keyAlias=tvlimpia
keyPassword=...
```

## Screenshots

<!-- TODO: add images under docs/screenshots/ and reference them here -->

| Screenshot | File |
|---|---|
| Home / start screen on the TV | `docs/screenshots/home.png` |
| Analysis result: list of detected apps with checkboxes | `docs/screenshots/analysis.png` |
| Cleaning in progress | `docs/screenshots/cleaning.png` |
| "Restore disabled apps" screen | `docs/screenshots/restore.png` |
| Before/after RAM or boot-time comparison (optional) | `docs/screenshots/before-after.png` |

## Credits and license

Based on [cleanyourtv-app](https://github.com/udhaykumarbala/cleanyourtv-app) (MIT) and the lists from
[Clean Your TV](https://github.com/Gathin23/cleanyourtv) (MIT). The phone app, launcher, remote modules,
update checks and all internet access were removed. See [`LICENSE`](LICENSE),
[`third_party/cleanyourtv/LICENSE`](third_party/cleanyourtv/LICENSE) and [`THIRD-PARTY-NOTICES`](THIRD-PARTY-NOTICES).
