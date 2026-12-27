# Homeostasis Native — progress tracker

Living status of the Kotlin + Jetpack Compose port planned in `PLAN.md` and
specified in `SPEC.md`.

## Status snapshot

| | |
|---|---|
| Milestone | **M0 complete; M1 in progress** |
| Unit tests | **15 green** (`testDebugUnitTest`) |
| Build | `:app:assembleDebug` successful — 14 MB debug APK |
| Lint | `:app:lintDebug` green (warnings only) |
| UI test compile | `:app:compileDebugAndroidTestKotlin` successful |
| Toolchain | `homeostasis-box` distrobox — JDK 17, Android SDK 36, build-tools 37 |
| Last verified | 2026-12-27 |

## Milestones

| Milestone | Scope | Status |
|---|---|---|
| M0 | Repo scaffold, Gradle pipeline, Compose shell, theme seed, fixtures | ✅ done |
| M1 | Pure domain core | 🚧 in progress |
| M2 | Store and persistence | ⬜ |
| M3 | Interchange (backup + Zero) | ⬜ |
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

## Next up

1. Continue M1: port `validate`, `format`, `energy`, `goal`, `budget`, `trend`,
   `fasting`, `view`, `history`, `stats`, `ai_parse` with their C test vectors.
2. Start M2 store DDL/CRUD + settings JSON and the C-DB upgrade test.

## Known caveats / deferred

- Screenshot/golden test tooling (Roborazzi/Paparazzi or instrumented goldens)
  is planned for M4; only UI test compilation is wired in M0.
- `dl.google.com` returns 404 on this host; Aliyun mirrors are configured as
  fallback repositories in `settings.gradle.kts`.
- Release minification is configured but not yet validated with a release APK.
- The C reference lives at `../homeostasis_sdl3` (commit `934f393`).
