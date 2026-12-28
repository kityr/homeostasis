# Homeostasis — project guide for agents

Android-first Kotlin + Jetpack Compose app implementing the product described
in `SPEC.md`. The legacy C / SDL3 implementation (behavioural reference commit
`934f393`, 141 tests green) is not part of this repository; see `AGENTS.md`
for the current session bootstrap and `RELEASING.md` for releases.

`SPEC.md` is the behavioural source of truth. This file is the source of truth
for architecture, dependencies, conventions, and build instructions. `PLAN.md`
holds the milestoned migration plan and checklists; `PROGRESS.md` is the living
status log; `ROADMAP.md` holds post-cutover milestones and open decisions.
`AGENTS.md` is the short per-session bootstrap that points here. Update these
documents on every architectural change.

## Stack and conventions

- **Language**: Kotlin (JVM 17 target), idiomatic data classes/enums over C
  structs. No C/C++ or NDK code.
- **UI**: Jetpack Compose + Material3 components used only as a foundation;
  the visual language is the custom modern TUI: monochrome palette, JetBrains
  Mono for chat/data and Lora Bold for screen titles and static hero metrics
  (timer stays mono), square corners, crisp 1 px borders, blocky segmented
  meters, no elevation/ripples, text glyphs only (no icon packs/emoji).
- **Package / app id**: release is `dev.kityr.homeostasis` with versionCode
  above the C app's `20000000` for eventual upgrade; debug adds `.debug` so it
  coexists with the C app installed on the Pixel 7 (whose signing key differs).
- **SDK**: `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`, build-tools
  37.0.0.
- **Persistence**: `SqlDriver` abstraction over the existing
  `files/homeostasis.db` schema: Android uses `android.database.sqlite.SQLiteDatabase`,
  JVM tests use the test-only `sqlite-jdbc` driver. Do not switch to Room unless
  schema/ID and migration tests stay exact. Settings stored as a JSON document
  in the `settings` table. Volatile in-memory fallback on open/migrate failure.
- **Time**: `domain.time` uses the captured-offset `Timestamp(epochMs,
  offsetMin)` model; local bucketing must never read the device timezone.
  `java.time` may be used internally when semantics match.
- **Serialization**: `kotlinx.serialization` JSON for settings/backups/AI
  contracts; data classes must match the reference snake_case wire shape.
- **HTTP / images (AI)**: OkHttp chat-completions; Android Bitmap downscale
  ≤1024 px → JPEG → base64 data URL.
- **Health**: AndroidX `health-connect-client`, permissions declared in the
  manifest plus rationale activity; reads/writes gated by settings toggles.
- **Files**: Storage Access Framework via `ActivityResultContracts` with
  default names `zero-fasting-data.zip` and `homeostasis-backup.json`.
- **Testing**: JUnit4 + `kotlin-test` for pure domain/store/interchange tests
  (JVM, fast; store tests run real SQLite via test-only `sqlite-jdbc`); Compose
  UI tests under `app/src/androidTest`; screenshot goldens to be added in M4.
- **JSON/zip**: `kotlinx.serialization` for JSON; ZipCrypto + raw deflate must
  be ported explicitly for Zero archives (`java.util.zip` cannot decrypt them).
- **License**: GPL-3.0-only (see `LICENSE`); bundled JetBrains Mono and Lora
  are SIL OFL 1.1 (`OFL.txt`, `OFL-Lora.txt`).

## Dependency rule

- `domain/` is pure Kotlin/JVM: no Android imports, no I/O, no clock reads.
  Every function that depends on "now" takes an explicit `now`/`LocalDate`.
- `data/` owns SQLite, file access, backup/Zero interchange, settings JSON.
- `platform/` owns Android-specific adapters (Health Connect, SAF, HTTP/image,
  time zone).
- `ui/` owns Compose screens/components and only consumes domain/data models.

## Repo layout

```
app/
  build.gradle.kts
  src/main/
    AndroidManifest.xml
    java/dev/kityr/homeostasis/
      MainActivity.kt
      ui/                 Compose shell, screens, components, theme
        screens/          HistoryScreen, StatsScreen, SettingsScreen, OnboardingScreen
        theme/            palette (Color.kt), dimens, typography, theme
        components/       TuiCard, SegmentedMeter, TuiButton/Chip/Field, chart
        form/             SheetForm (log/edit/backfill/AI form state), SettingsForm,
                          OnboardingForm
        state/            MainState (StateFlow state holder, refresh/lock/AI seam),
                          Services.kt (data/health/AI-test platform seams)
        HomeostasisApp.kt root scaffold, dashboard, bottom nav
        SheetOverlay.kt   backdrop + compact bottom-sheet renderer
        MainViewModel.kt  Android ViewModel wiring store + 1 s ticker
      domain/
        time/             LocalDate, Timestamp, ISO weeks, parsing, Zone.kt (java.time)
        units/            kg/lb, cm/in conversions
        model/            Meal, WeightEntry, Fast, MoodEntry, Settings defaults
        format/           §7.6 formatting strings (unicode minus, grouping, clock)
        validate/         §4.6 form parsing/validation and exact errors
        energy/           BMR, TDEE fallbacks, BMI, healthy range/presets
        goal/             rate/date derivation, notices
        budget/           clamps, weekly tracker, week-budget lock
        trend/            Kalman local-linear trend, damping, ETA, forecast
        fasting/          occasions, gaps, derived fasts, timers, backfill
        view/             dashboard view models, chart paths
        history/          newest-first timeline model
        stats/            weight chart/BMI, intake bars, fast stats
        ai/               lenient AI estimate parser, request builders, totals
      data/
        settings/         settings JSON codec (reference document shape)
        store/            SqlDriver, Android SQL driver, Store (schema/CRUD/settings)
        backup/           JSON backup v1 encode/decode + §6.3 dedupe
        zero/             Zero mapping, merge, ISO-8601, ZipCrypto + zip reader/writer
      platform/           Health Connect service, SAF/file + image gateways,
                          OkHttp AI transport/image scaling, PlatformUi bridge
    res/
      font/               jetbrains_mono_regular.ttf, jetbrains_mono_bold.ttf,
                          lora_bold.ttf
      drawable/           adaptive icon foreground, splash mark
      mipmap-*            legacy launcher PNGs + adaptive icon XML (v26/v33)
      values/             strings, colors, base theme
      values-v31/         dark splash-screen theme attributes
  src/test/
    java/                 JUnit domain/store/interchange tests (+ JdbcSqlDriver)
    resources/fixtures/   zero fixture zip (copied from C repo)
  src/androidTest/        Compose UI tests, screenshot capture harness,
                          assets/goldens/ golden PNGs
gradle/libs.versions.toml version catalog
scripts/gradle-in-box.sh  run Gradle inside the homeostasis-box distrobox
SPEC.md                   product/behaviour specification (source of truth)
PLAN.md                   milestoned port plan and checklists
PROGRESS.md               living status / completed detail
MIGRATION.md              cutover, signing, and device migration notes
```

## Machine notes (this machine)

Host is Fedora Silverblue; **use the `homeostasis-box` distrobox for all
compilation, tests, and Gradle commands** (do not install host packages):

```sh
./scripts/gradle-in-box.sh testDebugUnitTest :app:assembleDebug --console=plain
./scripts/gradle-in-box.sh :app:compileDebugAndroidTestKotlin
./scripts/gradle-in-box.sh :app:lintDebug
```

The wrapper sets:
- `JAVA_HOME=$HOME/.local/share/jdk/jdk-17.0.21.1+2`
- `ANDROID_HOME=$HOME/Android/Sdk` (platforms/android-36, build-tools/37.0.0)
- cwd to this repository inside the container (paths are shared).

Direct equivalent if needed:

```sh
distrobox enter homeostasis-box -- bash -lc '
  export JAVA_HOME=$HOME/.local/share/jdk/jdk-17.0.21.1+2
  export PATH=$JAVA_HOME/bin:$PATH
  export ANDROID_HOME=$HOME/Android/Sdk
  cd /var/home/kityr/Projects/homeostasis && ./gradlew :app:assembleDebug
'
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.
AVD: `homeostasis` (x86_64). Pixel 7 is the device target for platform checks.

Repository note: `dl.google.com` returns 404 on this host; `settings.gradle.kts`
keeps `google()`/`mavenCentral()` first and includes Aliyun mirrors as fallback.
Do not remove the mirrors while building on this machine.

## Behavioural reference

- Spec: `SPEC.md` is the source of truth (originally copied from the legacy
  C/SDL3 project, which is not part of this repository).
- Legacy C domain/store sources and test vectors lived under
  `../homeostasis_sdl3/` during the M0–M8 port; keep fixture vectors in
  `app/src/test/resources/fixtures/zero/`.
- Fixture expected counts: see `PROGRESS.md` (1054 fasts / 3 weights / 3 moods).

## Porting rules

1. Port module by module, carrying the JUnit test vectors immediately; do not
   write UI on top of unported domain behaviour.
2. Prefer `Long`/`Double` internally where C used `int64_t`/`float`; apply the
   same explicit rounding before comparing/formatting.
3. No hidden clock reads in domain; pass `now` explicitly.
4. Match exact output strings from `SPEC.md` §4.6/§7.6 and the C tests
   (unicode minus, grouping, em dash, error prefixes, units labels).
5. Preserve wire/DB compatibility: snake_case JSON fields, ISO dates, SQLite
   column names/types, explicit IDs on restore, §6.3 dedupe keys.
6. Never auto-save AI estimates; never block the main thread on health/HTTP.

## LSP and lint checks

- **Compiler**: `./scripts/gradle-in-box.sh :app:compileDebugKotlin
  :app:compileDebugUnitTestKotlin :app:compileDebugAndroidTestKotlin`
- **Tests**: `./scripts/gradle-in-box.sh testDebugUnitTest`
- **Instrumented UI tests / screenshots** (Pixel 7 over adb):
  `./scripts/gradle-in-box.sh :app:connectedDebugAndroidTest`;
  `ScreenshotCaptureTest` writes PNGs under the app's `files/screenshots`,
  `GoldenScreenshotTest` compares 9 captures against
  `app/src/androidTest/assets/goldens` (0.5% pixel tolerance).
- **Android Lint (static check)**: `./scripts/gradle-in-box.sh :app:lintDebug`
  (treat errors as blocking; fix warnings introduced by your change).
- **Build**: `./scripts/gradle-in-box.sh :app:assembleDebug`
- No `ktlint`/`detekt` is configured yet; keep formatting consistent with
  `.editorconfig` and Kotlin official style.
- Run the checks yourself before reporting done; if a tool is unavailable, say
  so explicitly instead of claiming clean.
