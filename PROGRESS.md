# Homeostasis Native — progress tracker

Living status of the Kotlin + Jetpack Compose port planned in `PLAN.md` and
specified in `SPEC.md`.

## Status snapshot

| | |
|---|---|
| Milestone | **M0–M6 complete** |
| Unit tests | **156 green** (`testDebugUnitTest`) |
| Build | `:app:assembleDebug` successful — 14 MB debug APK |
| Lint | `:app:lintDebug` green (warnings only) |
| UI tests | **19 green on Pixel 7** (`connectedDebugAndroidTest`) |
| Toolchain | `homeostasis-box` distrobox — JDK 17, Android SDK 36, build-tools 37 |
| Last verified | 2026-12-27 |

## Milestones

| Milestone | Scope | Status |
|---|---|---|
| M0 | Repo scaffold, Gradle pipeline, Compose shell, theme seed, fixtures | ✅ done |
| M1 | Pure domain core | ✅ done |
| M2 | Store and persistence | ✅ done |
| M3 | Interchange (backup + Zero) | ✅ done |
| M4 | Compose design system + primitives | ✅ done |
| M5 | Dashboard, sheets, state, motion | ✅ done |
| M6 | History, statistics, settings screens | ✅ done |
| M7 | Android platform integration | ⬜ |
| M8 | Verification and cutover | ⬜ |

## Completed detail

### M0 — Repository scaffold and build pipeline
- Initialized git repository; copied `SPEC.md`, `LICENSE` (GPL-3.0),
  JetBrains Mono Regular/Bold + `OFL.txt`, and the Zero fixture
  (`app/src/test/resources/fixtures/zero/`).
- Gradle Kotlin DSL project with version catalog (`gradle/libs.versions.toml`):
  AGP 8.13.2, Kotlin 2.2.21, Compose BOM 2025.12.01, compile/target SDK 36,
  minSdk 26, build-tools 37.0.0, package `dev.kityr.homeostasis`.
- Dependencies wired: Compose UI/Material3, Activity Compose, Lifecycle/Compose,
  ViewModel, Health Connect client, kotlinx.serialization JSON, coroutines,
  OkHttp, JUnit/kotlin-test, Compose UI test (androidTest), sqlite-jdbc
  (test-only).
- Debug/release build types with R8/resource shrinking, backup exclusion rules,
  edge-to-edge theme entry point, vector launcher mark.
- Compose `MainActivity` + `HomeostasisApp` shell: safe-area/IME padding,
  4-tab bottom nav placeholder, palette/type/dimens tokens ported from C
  `src/ui/theme.h`, square shapes, bundled JetBrains Mono.
- `scripts/gradle-in-box.sh` runs Gradle inside the `homeostasis-box` distrobox
  with JDK 17 and Android SDK paths.
- Instrumented Compose tests now live in M4/M5 and run on the Pixel 7.

### M1 — Pure domain core (complete)
- Ported all pure domain modules with their C test vectors: `format`, `validate`,
  `energy`, `goal`, `budget`, `trend` (Kalman, outlier gate/reacquire, damping,
  ETA, goal line/projection, forecast), `fasting` (occasions, gaps, derived
  fasts, classic/meal-log timers, backfill), `view` (dashboard strings and chart
  paths), `history`, `stats` (weight chart/BMI, intake bars, fast stats),
  `ai_parse` (lenient contract parser, request builders, totals/prefill),
  and `tz` offset lookup via `java.time`.
- Settings JSON codec lives in `data.settings` with the reference document
  shape (snake_case enums, ISO dates, nullable `week_budget`).
- 106 domain unit tests green across 14 test classes.

### M2 — Store and persistence (complete)
- `data.store.Store` uses a small `SqlDriver` abstraction: Android driver on
  `android.database.sqlite.SQLiteDatabase`, JVM test driver on `sqlite-jdbc`
  (test-only dependency) so real SQLite runs under JUnit.
- Exact schema v1 DDL and `schema_version` migration runner; CRUD for meals,
  weights, fasts, moods with reference ordering/failure semantics; settings
  JSON persistence; data-dir resolution; volatile in-memory fallback on open or
  migration failure.
- Migration test builds a C-shaped database (same DDL, rows, IDs, settings
  document), opens it with the Kotlin store, verifies reads and writes.
- 9 store tests green.

### M3 — Interchange (complete)
- `data.backup`: pretty JSON backup v1 encode/decode, §6.3 dedupe keys, merge
  import, restore preserving explicit record IDs, settings payload, error
  mapping (format/version/JSON). 4 backup tests green.
- `data.zero`: ISO-8601 parse/format, biodata + `firestore.json` overlay
  (notes/mood/goal hours/timezones), stable IDs via FNV-1a, merge dedupe,
  unencrypted Zero export zip, and a custom zip central-directory reader with
  ZipCrypto decryption + raw deflate for encrypted fixtures.
- Real encrypted Zero fixture verified: 1054 fasts / 3 weights / 3 moods after
  password unlock; self-merge skips 1060 duplicates. 7 Zero tests green.

### M4 — Compose design system and primitives (complete)
- `ui.components` primitives: square bordered `TuiCard`, blocky `SegmentedMeter`
  (8 dp cells, 2 dp gaps, ceil fill matching C), 48 dp `TuiButton` with press
  spring, 42 dp `TuiChip`, labelled `TuiField` with bright focus border and
  numeric keyboard, `! ` error line, and `PathChart` Canvas renderer for the
  C viewbox paths (quantized 2 px coordinates, ±1σ band fill, goal line, trend,
  reveal clipping).
- Device screenshot capture harness (`ScreenshotCaptureTest`) captures
  dashboard/sheet at 390×844 and 420×900 using `captureToImage`; Pixel 7 GUI
  screenshots visually verified for dashboard, meal sheet, and compact sheet
  above the numeric keyboard.

### M5 — Dashboard, sheets, state and motion (complete)
- `ui.form.SheetForm`: full Kotlin port of C `sheet_form` (log meal, log
  weight, edit meal/weight/fast backfill, AI estimate; metadata, numeric/date/
  time filtering, 200-codepoint description cap, backspace/focus, validation
  errors, record construction). 8 JUnit tests.
- `ui.state.MainState` + `MainViewModel`: single state holder with StateFlow
  mirroring app state — loaded records, dashboard/history/stats snapshots,
  screen/sheet state, 1 s wall-clock refresh on resume ticker, weekly budget
  lock persistence, sheet submit/update/insert, AI estimate service seam with
  offline default, AI prefill without auto-save. 10 JUnit tests.
- Compose app: dashboard cards wired to view models, persistent bottom nav
  (`home`/`history`/`stats`/`settings`) hidden when a sheet or keyboard is
  open, bottom-sheet overlay with backdrop, compact IME layout, error shake,
  press springs and chart reveal; placeholder tabs for M6 screens.
- Instrumented Compose tests on Pixel 7: dashboard/nav render, meal sheet
  validation + save, weigh-in save + week lock, cancel/navigation, AI offline
  error, screenshot capture.

### M6 — History, statistics, settings screens (complete)
- `ui.form.SettingsForm`: pure port of the C settings form (11 fields,
  filtering/backspace/focus cycling, units conversion, BMI presets, fast
  presets, health/AI toggles, validation strings, submit/persistence). 6 JUnit
  tests port the C settings/form vectors plus AI config and health settings.
- `ui.state.MainState`: settings draft lifecycle (open on entering settings,
  cancel discard, save + refresh + return dashboard), history tabs/filter/cap
  (100-row notice), history add/edit/delete (inserting when `recordId == 0`),
  DATA actions with two-tap restore confirmation and Zero password retry,
  status-line reloads, injectable `DataFileGateway`/`HealthPlatformService`/
  `AiTestService` seams, and pending health permission refresh.
- Compose screens replace the placeholder tabs: `HistoryScreen` (wordmark,
  3 add buttons, meals/weights/fasts chips, item cards with edit/delete,
  derived fasts without actions, cap footer), `StatsScreen` (weight chart with
  raw dots added to `PathChart`, BMI/healthy range, intake card with budget
  trailing and 7-day bars, fast stats card), `SettingsScreen` (DATA first, then
  PROFILE/HEALTH/GOAL/UNITS/FASTING/AI cards, bottom cancel/save row, focus
  bring-into-view above the keyboard).
- Instrumented Compose tests expanded to 19 green on Pixel 7 (history CRUD,
  stats empty/populated, settings validation/save/cancel, AI/health statuses,
  restore backup two-tap, settings focus scroll); screenshot harness captures
  history meals/fasts, stats, settings and edit-meal sheet at 390×844 / 420×900
  and captures were visually inspected.

## Next up

1. Start M7: wire Android platform services behind the M6 seams — Health
   Connect (`HealthPlatformService` + calories/weight read + gated write-back),
   SAF (`DataFileGateway` with `OpenDocument`/`CreateDocument` default names),
   AI HTTP (`AiTestService` + estimate service via OkHttp) and image picker.
2. Then M8: remaining C test parity, device upgrade/cutover verification, and
   final docs/tag.

## Known caveats / deferred

- Screenshot capture harness exists in `ScreenshotCaptureTest` (device captures
  at 390×844 and 420×900); automated pixel-golden diffing is not enforced yet.
- Debug builds use `applicationIdSuffix = ".debug"` to coexist with the C app
  on the Pixel 7; release keeps `dev.kityr.homeostasis` and versionCode
  `20000001` for the upgrade path.
- M5 AI estimate sheet uses an injectable service with offline default; HTTP
  and image picker land in M7.
- M6 DATA/health/AI-test actions are wired through injectable gateways with
  offline/unavailable defaults; real SAF file pickers, Health Connect and
  OkHttp transport land in M7.
- M6 screenshot harness captures all main screens/sheets (no automated
  pixel-golden diffing enforced yet).
- Store unit tests use `sqlite-jdbc` as a test-only dependency; device/emulator
  SQLite is exercised when UI/platform wiring lands.
- `dl.google.com` returns 404 on this host; Aliyun mirrors are configured as
  fallback repositories in `settings.gradle.kts`.
- Release minification is configured but not yet validated with a release APK.
- The C reference lives at `../homeostasis_sdl3` (commit `934f393`).
