# CLAUDE.md

Sievr is a free stock screener and portfolio tracker for Indian markets (NSE and BSE).
**Android only.** Do not add a Windows, desktop, iOS or web app.

## Layout

| Path | What it is |
|---|---|
| `core/` | Plain Kotlin/JVM engine, no Android: metrics, formula language, screens, plain-English parser, valuation, backtest, portfolio, mutual funds, alerts. All tests for app logic live here. |
| `app/` | Jetpack Compose Android app (minSdk 26, target/compile SDK 35). |
| `pipeline/` | Python that builds the data files the app downloads. |
| `.github/workflows/` | `android.yml` (test, build, emulator smoke test, publish), `data.yml` (market snapshot), `mf.yml` (mutual fund NAVs). |
| `ci/smoke-test.sh` | Walks through the app on an emulator. |

Package: `io.github.akrishna87.sievr`.

## How it fits together

- There is no backend. The pipeline uploads `snapshot.json.gz`, `meta.json` and `mf.json.gz` to the GitHub release `data-latest`.
- `MarketRepository` downloads the snapshot, `SnapshotIO` parses it, `Enricher` computes metrics, and everything else runs on the phone.
- `MfRepository` also calls public mutual fund APIs (mfapi.in, the Kuvera mirror at mf.captnemo.in, Capital Friends).
- User data is one JSON file, `user.json`, written only through `UserStore`.
- Dependencies are wired by hand in `SievrApp` (no DI framework, no ViewModel layer to speak of). UI observes `StateFlow`s.
- Navigation routes are in `ui/Nav.kt`; the nav host and bottom tabs are in `ui/SievrRoot.kt`.
- `DailyUpdateWorker` (WorkManager, every 4 hours) refreshes data and sends alerts.

## Build and test

Needs JDK 17 or newer. The app also needs the Android SDK (platform 35), found through `ANDROID_HOME`,
`ANDROID_SDK_ROOT` or `local.properties`. **Without it, `settings.gradle.kts` leaves out `:app`.**

```bash
./gradlew :core:test                 # engine tests
./gradlew :app:assembleDebug         # debug APK
./gradlew :app:assembleRelease       # minified release APK (R8), as CI builds it

cd pipeline && pip install -r requirements.txt pytest && python -m pytest -q   # pipeline tests

# after changing the snapshot format or the engine's loading of it (needs a snapshot file)
./gradlew :core:checkSnapshot -Psnapshot=pipeline/out/snapshot.json.gz
```

`app/` has no unit tests of its own. CI also runs `ci/smoke-test.sh` on an Android 14 emulator.

If Maven Central answers 429, retry later or use a mirror through a temporary init script outside the repo.

## Coding rules

- Put logic in `core/` with a test; keep `app/` to UI, storage, network and Android APIs.
- `core/` must not depend on Android.
- Follow the official Kotlin style and the style of the surrounding file. Comments explain why, in plain English.
- Reuse what is in `ui/components/` (tables, charts, pickers, formatting) before writing new UI.
- Text the user sees is plain English. Failures show a clear message and keep the last good data.

### Don't break existing users

- `UserData` (`data/UserStore.kt`): every new field needs a default. Do not rename or remove fields. Old files and
  backups must still load, and a file that fails to parse is replaced by empty data.
- Snapshot format (`core/model/Snapshot.kt` and `pipeline/build_snapshot.py`): change both sides together. Installed
  apps read the newest file, so only add optional fields.
- Metric ids are used in saved screens and formulas. Do not rename them.
- Release builds are minified. Anything looked up by name or reflection needs a rule in `app/proguard-rules.pro`.

### Privacy

- User data stays on the phone. No accounts, analytics or uploads. Statement PDFs are read on the device.
- Ask before adding a permission, a network destination or a dependency.
- Everything is free: no paywalls or premium tiers.

## Releasing

- A push to any branch runs CI, except when only `*.md` files change.
- **A push to `main` publishes the APK to users** (`app-latest` release) once CI passes. The first line of the head
  commit message is shown in the app as "what's new", so write it for users.
- Releases must be signed with the permanent key held in repository secrets, or phones refuse the update.
  Do not change `applicationId`, the signing setup or how `versionCode` is set.
- Never commit keystores, passwords or `local.properties`.
