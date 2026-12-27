# Homeostasis Native — progress tracker

Living status of the Kotlin + Jetpack Compose port planned in `PLAN.md` and
specified in `SPEC.md`.

## Status snapshot

| | |
|---|---|
| Milestone | **M0–M3 complete** |
| Unit tests | **126 green** (`testDebugUnitTest`) |
| Build | `:app:assembleDebug` successful — 14 MB debug APK |
| Lint | `:app:lintDebug` green (warnings only) |
| UI test compile | `:app:compileDebugAndroidTestKotlin` successful |
| Toolchain | `homeostasis-box` distrobox — JDK 17, Android SDK 36, build-tools 37 |
| Last verified | 2026-12-27 |

## Milestones

| Milestone | Scope | Status |
|---|---|---|
| M0 | Repo scaffold, Gradle pipeline, Compose shell, theme seed, fixtures | ✅ done |
| M1 | Pure domain core | ✅ done |
| M2 | Store and persistence | ✅ done |
| M3 | Interchange (backup + Zero) | ✅ done |
| M4 | Compose design system + primitives | ⬜ |
| M5 | Dashboard, sheets, state, motion | ⬜ |
| M6 | History, statistics, settings screens | ⬜ |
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
  ViewModel, Health Connect client, AndroidX SQLite + framework,
  kotlinx.serialization JSON, coroutines, OkHttp, JUnit/kotlin-test, Compose UI
  test (androidTest).
- Debug/release build types with R8/resource shrinking, backup exclusion rules,
  edge-to-edge theme entry point, vector launcher mark.
- Compose `MainActivity` + `HomeostasisApp` shell: safe-area/IME padding,
  4-tab bottom nav placeholder, palette/type/dimens tokens ported from C
  `src/ui/theme.h`, square shapes, bundled JetBrains Mono.
- `scripts/gradle-in-box.sh` runs Gradle inside the `homeostasis-box` distrobox
  with JDK 17 and Android SDK paths.
- Instrumented Compose test `HomeostasisAppTest` (wordmark, nav, tab switching)
  compiles; not yet run on device/emulator.

### M1 — Pure domain core (started)
- `domain.time`: `Timestamp`, `LocalDate`, `IsoWeek`, `Weekday`, civil date
  math, ISO weeks, offset-aware local day/minutes, `LocalDate.parse`/`format`,
  `Timestamp.parseLocalDateTime`, weekday/month names. Ported from `time.c` and
  `test_time.c` / `test_time_parse_local_datetime`.
- `domain.units`: metric/imperial weight and height conversions + unit labels.
- `domain.model`: `Meal`, `WeightEntry`, `Fast`, `MoodEntry`, `Profile`,
  `HealthSettings`, `Goal`, `FastSettings`, `AiSettings`, `WeekBudget`,
  `Settings` with exact C defaults and fast helpers.
- 15 JUnit tests across `TimeTest`, `UnitsTest`, `ModelDefaultsTest`.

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

## Next up

1. Start M4: finalize Compose design-system tokens/primitives (segmented meter,
   controls, sheet scaffold, chart canvases) and screenshot/golden test setup.
2. Then M5: dashboard, logging/AI/backfill sheets, single state holder, motion.

## Known caveats / deferred

- Screenshot/golden test tooling (Roborazzi/Paparazzi or instrumented goldens)
  is planned for M4; only UI test compilation is wired in M0.
- Backup/Zero UI wiring (SAF file dialogs, password prompt, DATA card) belongs
  to M6/M7; M3 delivers the pure interchange layer and store methods.
- Store unit tests use `sqlite-jdbc` as a test-only dependency; device/emulator
  SQLite is exercised when UI/platform wiring lands.
- `dl.google.com` returns 404 on this host; Aliyun mirrors are configured as
  fallback repositories in `settings.gradle.kts`.
- Release minification is configured but not yet validated with a release APK.
- The C reference lives at `../homeostasis_sdl3` (commit `934f393`).
