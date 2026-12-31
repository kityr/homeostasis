# Homeostasis — progress tracker

Living status of the Kotlin + Jetpack Compose app planned in `PLAN.md` and
specified in `SPEC.md`.

## Status snapshot

| | |
|---|---|
| Milestone | **M0–M8 complete; R1–R7 complete (0.5.0); R8–R13 (F23–F34) roadmapped; F13+F17 deferred** |
| Unit tests | **203 green** (`testDebugUnitTest`)
| Build | debug ~15 MB / minified release ~1.9 MB APKs successful |
| Lint | `:app:lintDebug` green (0 errors, 22 pre-existing dependency/icon warnings) |
| UI tests | **47 green on Pixel 7** (`connectedDebugAndroidTest`), incl. 9 golden screenshots |
| Toolchain | `homeostasis-box` distrobox — JDK 17, Android SDK 36, build-tools 37 |
| Last verified | 2026-12-31 (R7 F18–F22: 213 JVM, 47 instrumented/goldens, lint green) |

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
| M7 | Android platform integration | ✅ done |
| M8 | Verification and cutover | ✅ done |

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

### M7 — Android platform integration (complete)
- `platform.health.AndroidHealthService`: Health Connect availability and
  permission status via `checkSelfPermission`, permission requests through
  `PermissionController.createRequestPermissionResultContract`, throttled
  background refresh with paginated 14-day `ActiveCaloriesBurnedRecord`
  aggregation (record start-zone local dates), latest `WeightRecord`, and
  gated weight/nutrition inserts under settings toggles. Manifest declares the
  four health permissions, rationale activity, usage alias, and provider
  queries.
- `platform.files.AndroidDataFileGateway` + `AndroidImagePickerGateway`:
  `OpenDocument` / `CreateDocument` SAF contracts with default names
  `zero-fasting-data.zip` / `homeostasis-backup.json`, background IO, and
  image picking that decodes/downscales to ≤1024 px JPEG data URLs
  (`AiImage`, matching reference scale vectors).
- `platform.ai.AiHttpClient`, `OkHttpAiTestService`, `OkHttpAiEstimateService`:
  OkHttp chat-completions with `/chat/completions` URL normalization, optional
  bearer auth, 8 s connect / 30 s call timeouts, exact config/offline/HTTP error
  prefixes, lenient response parsing, and async callbacks off the main thread.
  `MainState` now drives async AI estimate/test and image-picker selection
  (prefill remains editable and is never auto-saved).
- `MainState` merges health active calories and latest weight (same-day/round
  kg duplicate rule) into dashboard/stats views and performs gated health
  writes after successful saves. `HealthPlatformService` / `AiTestService` /
  `AiEstimateService` seams gained async/default methods so existing fakes and
  UI tests stay compatible.
- Compose: system back closes an open sheet, then returns non-dashboard screens
  to the dashboard; sheet bottom respects navigation-bar insets when the IME is
  closed; background/resume preserves sheet input and refreshes the clock.
- Tests: 14 new JVM unit tests (`AiHttp`, `AiImage` scale/sample, health
  read/write gating, async AI estimate/test, image-picker data URL) and 6 new
  Pixel 7 instrumented tests (AI JPEG downscale file/bitmap, SAF gateway
  contract/cancel, health service status, system back, background/resume
  preservation). Verified on the Pixel 7 (API 37): Health Connect dialog opens
  and resolves to `permission granted`; encrypted Zero fixture imports via SAF
  as `1052 fasts, 3 weights, 3 moods added (2 duplicates skipped)`; backup SAVE
  writes `homeostasis-backup.json`; lint clean (pre-existing version warnings
  only).

### M8 — Verification and cutover (complete)
- **C test parity:** 142 C test functions mapped to 172 JVM unit tests
  (domain, store/DB migration, backup, Zero/ZipCrypto, settings/sheet forms,
  health gating, AI parser/HTTP/image, main state). Added `PlatformSeamTest`
  for the unavailable/offline default service seams. C `test_gesture` and
  `test_anim` arena internals are superseded by Compose pointer/animation
  handling and covered by the instrumented UI suite.
- **Golden screenshots:** added `ScreenshotSupport`, `GoldenScreenshotTest`,
  and 9 checked-in goldens (`app/src/androidTest/assets/goldens`): dashboard
  390×844 and 420×900, history meals/fasts, stats, settings, meal/weigh-in/edit
  sheets. Captures render at density 1 in exact reference pixel sizes and
  compare with a 0.5% pixel tolerance; `ScreenshotCaptureTest` still writes
  captures to the device for regeneration/inspection.
- **Launch polish:** fixed the white launch flash with dark `windowBackground`
  plus `values-v31` `windowSplashScreenBackground` and a white-on-dark Lora
  splash mark; added a theme assertion to `PlatformIntegrationTest`. Verified
  with a 15 fps screen recording of a cold start (no white frames; dark splash
  then app).
- **Icon + typography:** added the Lora Bold lowercase-`h` + dot icon
  (adaptive v26/v33 with monochrome, legacy PNG mipmaps, exact glyph outline
  from `Lora-Bold.ttf`), bundled `lora_bold.ttf` + `OFL-Lora.txt`, and applied
  Lora Bold to screen titles/wordmark and static hero metrics while keeping
  the live fast timer in JetBrains Mono.
- **Release cutover checks on Pixel 7 (API 37):** built minified release
  (`versionName 0.2.0`, `versionCode 20000001`), signed with the local debug
  keystore matching the C APK, and installed with `adb install -r` over the
  C-built `dev.kityr.homeostasis`. Verified release flows: log meal/weigh-in
  with compact keyboard sheet, budget/week lock, history and stats, backup
  export (SAF wrote JSON containing the new meal/weight), encrypted Zero import
  via SAF (`1052 fasts, 3 weights, 3 moods added (2 duplicates skipped)`), Zero
  export save, and Health Connect permission dialog open/cancel handling.
  Existing C-shaped DB migration is covered by
  `StoreTest.upgradesExistingCShapedDatabase`.
- **Release artifact:** `app-release-unsigned.apk` (Gradle) and the locally
  signed cutover APK; release minification validated on device.

### R1 — Trustworthy baseline (post-cutover, complete)
- Fixed weight deletion/trend bug: `MainState` no longer merges a Health
  Connect latest weight that is older than the newest local weight or a
  same-day/kg duplicate, so deleting old local weights cannot resurrect a
  stale Health Connect sample into the trend. Failing-first regression tests
  cover delete-via-history, older-health-weight ignored, and newer-health-
  weight accepted.
- Derived-view invalidation audit: strengthened `MainStateTest` to assert meal
  and weight deletion and backup restore update dashboard views, history, and
  stats (`.chart.trend`, intake, weight stats). Import/restore/edit/delete
  paths all call `reloadData()` + `refresh()`.
- Versioning: added `VERSIONING.md`; app version is `0.2.1` with derived
  `versionCode` `20000201` (`20_000_000 + major*10_000 + minor*100 + patch`);
  settings JSON now carries `version: 1` (`SETTINGS_VERSION`, legacy documents
  without it still parse, future versions rejected); backup `v1` and DB
  `SCHEMA_VERSION = 1` documented; Settings footer shows `BuildConfig.VERSION_NAME`.
- CI: added `.github/workflows/ci.yml` (Java 17, Android SDK 36/build-tools
  37, unit tests + lint + debug assemble on push/PR); instrumented/golden tests
  stay device-local. Configured GitHub remote.
- Tests: 176 JVM unit tests green; 37 instrumented tests green on Pixel 7
  (`connectedDebugAndroidTest`, including all 9 goldens); debug assemble/lint
  re-verified.

### R2 — Quick UX and wording polish (complete)
- Renamed user-facing AI copy to VLM Analysis (meal sheet button/title, error
  copy, settings card/field labels, SPEC, tests); internal JSON keys and
  `MealSource.AI` wire value unchanged.
- Removed the typed image-path field from the VLM sheet; image attachment is
  picker-only with selected filename + change-image action, and text-only
  analysis still works.
- Settings reorganized: Profile top, then Health, Goal, Units, Calories,
  Fasting, VLM Analysis, Data bottom; cancel/save moved into a pinned bottom
  action bar that stays above the keyboard.
- Added `roundCaloriesUp` setting (`round_calories_up`, default on) and a
  Calories compartment with exact / round up 100 chips. When enabled, per-day
  intake totals round up to the next 100 kcal for dashboard, weekly tracker,
  balance, and stats; stored meal kcal and budgets stay exact. Added pure
  `roundKcalUpTo100` boundary tests and view/stats rounding tests.
- App version bumped to `0.3.0` (`20000300`); settings JSON version remains 1
  (additive field, legacy docs default rounding on).
- Refreshed 6 affected goldens on Pixel 7; added rounding toggle UI test.
- Tests: 179 JVM unit tests green; 38 instrumented tests green on Pixel 7
  (incl. 9 goldens); lint (0 errors, 15 pre-existing warnings) and
  assembleDebug green.

### R3 — Feature toggles, onboarding, and reset (complete)
- **F5 complete:** added `FeatureToggles(fasting, weighing, calories)` to
  settings (`features: {fasting, weighing, calories}` in settings JSON, all
  default true for legacy docs/backups); Settings has a FEATURES compartment
  with three toggle chips and settings sections/health options adapt to the
  draft toggles.
- Disabled subsystems hide dashboard cards, log/add/edit actions and entry
  sheets, history tabs/items and add buttons, stats cards, settings
  compartments, health reads/write-back, and VLM settings/meal-sheet entry
  points. Existing records stay in the store untouched. All-off renders an
  explicit `no features enabled` state on dashboard/history/stats.
- Clean combination behavior: with calories off, fasting falls back to classic
  mode and meal-derived fasts disappear from history/stats; with weighing off,
  weight trend/goal/health weight sync hide and budget prompts say to enable
  weighing. Week-budget lock persistence is skipped when calories are off.
- Tests: added model defaults, settings JSON/legacy defaults/partial toggles,
  backup round-trip, form draft/submit (including hidden-field validation),
  MainState persistence/action guards/health gating/data retention, domain
  view/history/stats degradation, and UI hide/show coverage. No golden changed.
- Tests green: 186 JVM, 39 instrumented on Pixel 7 (incl. 9 goldens), lint
  (0 errors, 15 pre-existing warnings).
- **F8 complete:** added `Store.clearData(includeSettings)` (transactional
  delete of records and optionally the settings row), Settings Data reset
  controls with `records only` / `everything` scope chips and a typed `RESET`
  confirmation field, and `MainState.dataReset()` guards. Records-only reloads
  empty views while keeping settings; everything clears settings/state and
  marks onboarding incomplete. Added store/state/form/UI tests and settings
  `onboarding_complete` persistence (legacy JSON defaults true).
- **F1/F9 complete:** fresh installs (no settings row or
  `onboarding_complete: false`) open a four-step onboarding screen: profile
  (birth date/height/sex/activity/units with validation) → features → fasting
  mode (classic fallback when calories off) → optional restore backup/Zero
  import. Finish validates and saves `onboarding_complete: true`; skip saves a
  completed draft; Settings → Data → setup wizard reopens onboarding with
  cancel support. Backup restore is two-tap confirmed and prefills restored
  settings/data; Zero import merges with password retry. Full data reset now
  returns to onboarding. Added `OnboardingForm`/`OnboardingScreen`, state and
  UI tests for fresh onboarding, skip, revisit/cancel, backup restore, and
  Zero password retry.
- App version bumped to `0.4.0` (`20000400`); settings JSON stays version 1
  (`onboarding_complete` additive, legacy/missing defaults true; fresh install
  without a settings row starts false).
- R3 verification: 194 JVM unit tests, 42 instrumented tests on Pixel 7
  (incl. 9 goldens), lint (0 errors, 15 pre-existing warnings), debug build;
  no golden screenshots changed.

### Release automation (complete)
- Added `.github/workflows/release.yml`: originally tag-driven; now also
  triggers from `master` pushes when `v<appVersionName>` is not yet tagged,
  auto-creating the tag/GitHub Release from the version-bump commit. Tag
  pushes and `workflow_dispatch` from a tag remain supported; validation
  checks `appVersionName`, runs JVM tests/lint, builds the minified release
  APK, verifies signature with `apksigner`, writes a SHA-256 checksum and R8
  mapping, and creates/uploads a GitHub Release with generated notes.
- Generated a dedicated 4096-bit RSA release keystore at
  `~/.android/homeostasis-release.keystore` (alias `homeostasis`, PKCS12);
  credentials/env stored outside the repo at `~/.android/homeostasis-release.env`.
  `app/build.gradle.kts` signs release only when all four `RELEASE_*` env vars
  are present (otherwise unsigned).
- Documented secrets and release procedure in `RELEASING.md`; verified local
  signed `0.3.0` release build (certificate `CN=Homeostasis`), correct
  `versionCode 20000300`, and R8 mapping output.
- GitHub repo secrets populated; `v0.3.0` tag published release
  `Homeostasis v0.3.0` (run 52140947070) with
  `homeostasis-0.3.0.apk`, `.apk.sha256`, and `-mapping.txt`. The previous
  device build was debug-keystore-signed, so the first release-key install
  requires uninstall/reinstall + backup restore.

### R4 — Insights and dashboard composition (F4+F12 complete; F13 deferred)
- **F4 + F12 complete:** added pure `domain/stats/Insights.kt` aggregations:
  linear-interpolated quantiles (p25/p50/p75 + mean), fast-day streak with a
  1-day grace period (gaps of ≤2 days), current/longest streak, fast days by
  weekday, completed fasts by weekday, 4-week vs prior 4-week duration trend,
  and intake insights (daily-intake quantiles, 7-day vs prior-7-day rolling
  average, current-ISO-week on-budget adherence, average intake by weekday).
- Stats UI extends the INTAKE and FASTS cards with compact p25/median/p75
  segments, 7-day avg + prior comparison, on-budget adherence, weekday bars,
  4-week fast average/trend, and the stats-only streak readout (`current`/`none`
  + `longest` + fast-day count, "1 day grace"). Streak deliberately not added
  to the dashboard; backfilled stored fasts count and rejoin broken chains.
  Feature toggles still hide cards; empty states unchanged.
- Added `InsightsTest` (quantiles, streak grace/break/duplicate days, window
  averages, intake adherence/weekday) and extended `StatsTest` (fast quantiles
  /streak/weekday/trend, captured-offset fast-day bucketing, backfill rejoin,
  intake quantiles/rolling/adherence/weekday, rounding-aware quantiles).
- Refreshed `stats-390x844.png` golden and extended `statsScreenPopulated`
  UI assertions for the new insight blocks. No dashboard layout changes.
- **F13 deferred indefinitely** by user decision: dashboard element
  arrangement will be redesigned separately later; compaction reverted.
- R4 verification: 203 JVM unit tests, 42 instrumented tests on Pixel 7
  (incl. 9 goldens), lint (0 errors, 22 pre-existing warnings), debug build.

### R6 — Timer motion and VLM field polish
- **F15** `TuiField` gained a `multiline` variant (min height 100 dp, 3–6
  lines, top-aligned, `heightIn` instead of fixed control height); the VLM
  analysis description uses it via `SheetForm.fieldIsMultiline`, and
  `filterText` preserves `\n` (normalising `\r\n`) for multiline fields only
  while meal descriptions keep stripping control characters. Added
  `SheetFormTest.aiDescriptionIsMultiline` and a VLM-sheet UI check for the
  taller field + newline round-trip.
- **F16** Added `FastMeter` (fasting card only): snaps forward progress and
  spring-rewinds on decreases with a critically damped spring
  (`dampingRatio = 1`, `stiffness = 60`), decelerating into the new fast
  length with no overshoot; exposes `progressBarRangeInfo` semantics.
  `FastMeterTest` samples the animation clock and asserts visible (non-snap)
  rewind, monotonic decrease, shrinking late-step velocity, target landing,
  and no overshoot below the new length. No existing golden changed.
- **F17** deferred indefinitely (user decision: rewind effect is enough).
- Verification: 204 JVM unit tests, 44 instrumented tests on Pixel 7 (incl. 9
  goldens), `:app:lintDebug` green.

### R7 — Ergonomics and navigation polish (release 0.5.0)
- **F18** Added pure `backupExportName(now)` in `domain/format` formatting
  captured local date/time as `hs-YYMMDD-HHMM.json` (never a clock/device-TZ
  read); `MainState.dataExportBackup` uses it via `nowProvider`, keeping
  `homeostasis-backup.json` as the picker/read fallback and leaving backup JSON
  body/version untouched. Tests in `FormatTest` and `MainStateTest`.
- **F19** Added pure `DatePickerForm` (year/month/day navigation, Monday-first
  cells, day clamping on month/year shifts, leap years) and a TUI-styled
  `DatePickerOverlay` sheet (year ±1/±10, month arrows, weekday/day grid,
  cancel/select, `all days` for history). Birth date, target date, onboarding
  birth date, and history day selection use the picker; `SettingsForm` keeps
  ISO values in flat fields, date typing filters were removed, and existing
  birth-date validation bounds stay in the form layer. Tests:
  `DatePickerFormTest`, `SettingsFormTest`, `MainStateTest`, UI picker tests.
- **F20** Restructured `SettingsScreen` into a menu index (compact 42 px rows
  with summaries) opening one compartment per page with a `menu` back chip and
  system-back-to-index; disabled features hide their index rows; pinned
  cancel/save bar and draft semantics preserved; version footer on each page.
  Tests: UI settings navigation/back, feature hiding; refreshed
  `settings-390x844.png` golden.
- **F21** Added shared `rememberTuiPress`/`tuiPressable` driven by
  `collectIsPressedAsState` with no ripple and foreground/background inversion
  for `TuiButton`, `TuiChip`, bottom-nav entries, settings menu rows,
  `TuiDateField`, and picker day cells; semantics `stateDescription` exposes
  `idle`/`pressed`. Added UI pressed-state assertions via touch injection.
- **F22** Added pure `historyDayFilter` in `domain/history`, `historyDay` state
  and stepping/picker actions, and a pinned history bottom day bar (`<`/`>`/day
  centre, `all days` action in picker). Filter narrows visible rows across
  enabled tabs using captured local dates; add buttons/tab chips stay above the
  list. Tests: `HistoryTest`, `MainStateTest`, UI day navigator; refreshed
  `history-meals-390x844.png` and `history-fasts-420x900.png` goldens.
- Docs updated (`SPEC.md` §3.5/§3.7/§7.2/§8.1, `README.md`, `AGENTS.md`,
  `ROADMAP.md`). R4/R6/R7 folded into **0.5.0**; release workflow publishes
  `v0.5.0` from the version bump.
- Verification: 213 JVM unit tests, 47 instrumented tests on Pixel 7 (incl. 9
  goldens), `:app:lintDebug`, `:app:assembleDebug`.

### R5 retired (release hardening)
- Treated as done and folded into routine release hygiene instead of a
  milestone: `release.yml` validates `v<versionName>`, runs unit tests + lint +
  minified release assemble, signs with the release keystore, and attaches APK
  / SHA-256 / R8 mapping to a GitHub Release; `ci.yml` guards pushes/PRs.
  `v0.3.0` and `v0.4.0` shipped this way; `RELEASING.md`, `VERSIONING.md`,
  `MIGRATION.md`, `README.md` document the procedure.
- Leftover (not milestone work): one manual on-device upgrade check across
  signed releases; C-shaped DB compatibility remains covered by
  `StoreTest.upgradesExistingCShapedDatabase`.

### Release v0.4.0
- `v0.4.0` tag created at the R3 completion commit and released via the
  auto-release workflow; latest published release is `Homeostasis v0.4.0`
  (`versionCode 20000400`).

## Next up

R7 landed (F18–F22: timestamped backup names, TUI date picker, settings menu
index, uniform press inversion, history day navigator) and is released with
the previously-unreleased R4 (F4+F12) and R6 (F15+F16) work as `v0.5.0`
(`versionCode 20000500`).

Next up is **R8 (F23–F26, 0.6.0)** in `ROADMAP.md`: energy-balance residual
misreporting detection with confounder guardrails and an optional, visible
"ghost calories" tracking-correction offset. New settings block should follow
the R7 compartment structure. Remaining deferred items are F13 (dashboard
height) and F17 (spinning-wheel homage line). See `RELEASING.md` for the
release flow and `MIGRATION.md` for the historical cutover notes.

## Known caveats / deferred

- Debug builds use `applicationIdSuffix = ".debug"` to coexist with the C app
  on the Pixel 7; release keeps `dev.kityr.homeostasis`, with versionCode
  derived from series `20000000 + major*10000 + minor*100 + patch` (current
  `20000500`) to stay above the C app's `20000000`.
- Golden screenshots are bound to the Android font rasterizer/device class
  (generated on Pixel 7 API 37); use the 0.5% tolerance or regenerate via
  `ScreenshotCaptureTest` when the design changes.
- Gradle release output is unsigned unless the `RELEASE_*` env vars are set;
  tagged releases are signed in CI with the dedicated release keystore stored
  in GitHub Actions secrets (see `RELEASING.md`). No keystore is checked in.
  The historical cutover device APK was locally signed with the debug keystore.
- AI real-network flows require a configured base URL/key; unit tests cover
  config/offline/HTTP errors via a fake OkHttp interceptor, and the device UI
  surfaces explicit error/status strings.
- Store unit tests use `sqlite-jdbc` as a test-only dependency; device SQLite
  is exercised by the instrumented UI/platform tests and release smoke checks.
- Calorie rounding applies to derived daily/weekly intake values only; meal
  records, budgets, and backup/export payloads remain exact.
- `dl.google.com` returns 404 on this host; Aliyun mirrors are configured as
  fallback repositories in `settings.gradle.kts`.
- The legacy C/SDL3 reference (commit `934f393`) is not part of this repository.
