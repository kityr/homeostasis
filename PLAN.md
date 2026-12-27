# Homeostasis — migration plan (M0–M8, complete)

Historical plan: replaced the legacy C / SDL3 app (reference commit `934f393`)
with a single Android-first Kotlin + Jetpack Compose application. Desktop is
not a target. `SPEC.md` is the behavioural source of truth; the legacy C
implementation, its 141-test suite, and `tests/fixtures/zero/` were the
behavioural reference during the port. See `AGENTS.md`, `PROGRESS.md`, and
`ROADMAP.md` for current status and next steps.

## Milestone overview

| Milestone | Scope | Status |
|---|---|---|
| **M0** | Repo scaffold, Gradle build pipeline, Compose shell, theme seed, fixtures | ✅ done |
| **M1** | Pure domain core: port `src/domain/` module by module with tests | ✅ done |
| **M2** | Persistence: SQLite schema compatibility, CRUD, settings JSON, fallback | ✅ done |
| **M3** | Interchange: JSON backup, Zero import/export, ZipCrypto, dedupe | ✅ done |
| **M4** | Compose design system and UI primitives, screenshot test setup | ✅ done |
| **M5** | Dashboard, logging/AI/backfill sheets, single state holder, motion | ✅ done |
| **M6** | History, statistics, settings screens (incl. DATA card) | ✅ done |
| **M7** | Android platform integration: Health Connect, SAF, AI HTTP/image | ✅ done |
| **M8** | Full verification, device upgrade test, parity sign-off, documentation | ✅ done |

## Non-negotiable compatibility (must hold before cutover)

- Open the existing database at Android internal storage `files/homeostasis.db`
  with the same file name, directory, schema version table, tables, and column
  layout created by the C build.
- Preserve `Timestamp` semantics: `epochMs: Long` + `offsetMin: Int`; local-day
  bucketing uses the captured offset, never the device timezone directly.
- Match all formatting/validation strings from `SPEC.md` §4.6 / §7.6 and the C
  tests: unicode minus, grouping, em dash, error text, etc.
- Round-trip the existing fixture and ZipCrypto-encrypted Zero archives;
  preserve stored IDs and §6.3 dedupe rules during backup/Zero merges.
- Keep existing device data intact across upgrade from the C-built APK
  (same `applicationId`, same data dir, same DB/settings shape).

## M0 — Repository scaffold and build pipeline ✅

- [x] Gradle Kotlin DSL project with `gradle/libs.versions.toml` version catalog.
- [x] AGP 8.13.2, Kotlin 2.2.21, Compose BOM 2025.12.01; `compileSdk = 36`,
      `targetSdk = 36`, `minSdk = 26`, `buildToolsVersion = 37.0.0`, namespace
      and applicationId `dev.kityr.homeostasis`.
- [x] Dependencies: Compose UI/Material3, Activity Compose, Lifecycle/ViewModel,
      Health Connect client, AndroidX SQLite, kotlinx.serialization, coroutines,
      OkHttp.
- [x] Debug/release build types, R8 + resource shrinking config, backup rules,
      edge-to-edge manifest/theme entry point.
- [x] Compose `MainActivity` shell with bottom navigation and palette/type/dimens
      tokens from `src/ui/theme.h`; JetBrains Mono Regular/Bold bundled.
- [x] Unit-test configuration (JUnit + kotlin-test) and instrumented Compose UI
      test configuration.
- [x] Copied `SPEC.md`, JetBrains Mono fonts + OFL, and the Zero fixture into
      `app/src/test/resources/fixtures/zero/`; GPL-3.0 `LICENSE`.
- [x] Verified `testDebugUnitTest`, `assembleDebug`, `compileDebugAndroidTestKotlin`,
      and `lintDebug` inside the `homeostasis-box` distrobox.
- [x] Convenience wrapper `scripts/gradle-in-box.sh` for builds in the container.

Exit criterion met: debug APK builds, unit tests pass, lint is clean, and the
Compose shell compiles with an instrumented UI test ready for a device/emulator.

## M1 — Pure domain core ✅

Port `src/domain/` module by module, carrying test vectors immediately. Do not
start UI work beyond the M0 shell until `format`/`view` tests are green.

### Status

- [x] `domain.time` — `time.c` civil date math, ISO weeks, offsets, local
      parsing; `time.h`/`test_time.c` vectors ported.
- [x] `domain.units` — kg/lb, cm/in conversions and labels; `test_units.c`.
- [x] `domain.model` — records, defaults, fast helpers; defaults covered.
- [x] `domain.validate` — `validate.c`, exact §4.6 error strings, trims/limits.
- [x] `domain.format` — `format.c`, all §7.6 edge cases.
- [x] `domain.energy` — Mifflin-St Jeor, activity multipliers, BMI, health
      fallback chain (14-day active calories, latest weight).
- [x] `domain.goal` — rate/date derivation, notices, target-reached ±0.05.
- [x] `domain.budget` — floors, max-deficit, clamp precedence, weekly lock
      inputs, weekly tracker sums.
- [x] `domain.trend` — Kalman local-linear trend, outlier gate + reacquire,
      damping, ETA, projection, goal line.
- [x] `domain.fasting` — 30-min occasion merge, day ownership, threshold,
      classic/meal-log timers, backfill.
- [x] `domain.view` — exact dashboard strings, progress, chart paths.
- [x] `domain.history` — ordering, edit/delete eligibility, derived fasts.
- [x] `domain.stats` — chart data, intake bars, fast stats, BMI.
- [x] `domain.ai_parse` — lenient JSON contract, request builders, totals.

### Porting rules

- Keep all calculations pure: explicit `now` parameter, no clock reads inside
  domain functions, no Android dependencies (`domain` stays JVM-only testable).
- Prefer `Long`/`Double` internally where C used `int64_t`/`float`; apply the
  same explicit rounding (`round`, `floor`, half-up where C used `lroundf`)
  before formatting/comparing.
- Use `java.time` where it reduces risk for calendar/zone math, but map back to
  the existing `LocalDate`/`Timestamp` semantics so vectors stay identical.
- Port test vectors literally and keep fixture-driven tests under JUnit
  (`app/src/test/resources/fixtures/zero/`).
- Use explicit `enum class` + data classes; do not silently widen defaults
  (birth date, target weight/rate/date, fast target/threshold, AI URL/model,
  metric units, meal-log mode, absent week lock).

Exit criteria: all ported domain tests pass; `view`/`history`/`stats` produce
byte-identical strings for fixed inputs.

## M2 — Store and persistence ✅

- [x] Port schema DDL exactly (`meals`, `weights`, `fasts`, `moods`, `settings`,
      `schema_version`, `schema_version.version = 1`) via a `SqlDriver` abstraction
      (Android `SQLiteDatabase`; JVM tests use `sqlite-jdbc`).
- [x] Implement CRUD with the same ordering and failure semantics.
- [x] Open existing `files/homeostasis.db` directly; never rename or migrate
      the layout away from the C schema.
- [x] Implement settings JSON encode/decode matching the reference document
      shape (snake_case enums, `YYYY-MM-DD` dates, nullable `week_budget`).
- [x] Persist and reload the Mon–Sun week-budget lock.
- [x] Keep a volatile in-memory fallback when open/migrate fails (SPEC §7.5).
- [x] Preserve explicit IDs on restore/replace and reset sequences as the C
      implementation did.
- [x] Migration test: copy a DB produced by the current C build, open it with
      the Kotlin store, verify all rows and settings load unchanged.

Exit criteria: store tests pass; upgrade test proves existing device data is
readable and writable.

## M3 — Interchange ✅

- [x] Port backup JSON export/import/restore with §6.3 dedupe keys and summary
      counts; restore confirmation is two-tap.
- [x] Port Zero mapping: `biodata.json`, optional `firestore.json` overlay,
      notes/mood/goal hours/timezones, ISO-8601 parse/format, telemetry ignore.
- [x] Port Zip central-directory reader, ZipCrypto decryption, stored + deflate
      entries, and unencrypted Zero export zip (do not rely on `java.util.zip`
      for ZipCrypto).
- [x] Keep `fixtures/zero/` tests: password-protected fixture yields
      1054 fasts / 3 weights / 3 moods and self-merge skips duplicates.
- [x] Round-trip export → re-import preserves notes, mood, timestamps, settings.

Exit criteria: backup + Zero tests pass; encrypted fixture imports on device.

## M4 — Compose design system and UI primitives ✅

- [x] Finalize palette/type/spacing tokens from `theme.h` (seeded in M0) with
      zero corner radius, crisp 1.dp `drawBehind`/`Canvas` borders, no Material
      elevation/ripples, font-scale behavior locked to spec.
- [x] Blocky segmented meter, 48.dp controls/fields, 42.dp chips, ~58.dp nav +
      inset handling, inline `! ` error line, focus borders.
- [x] Bottom-sheet scaffold with backdrop, IME padding, safe-area insets.
- [x] Chart primitives: quantized weight polyline, ±1σ band, goal line, raw
      dots, 7-day intake bars (matching C viewbox/downsample semantics).
- [x] Screenshot capture harness (instrumented `captureToImage`) at 390×844 and
      420×900, writing PNGs; verified on Pixel 7 (automated pixel-golden diff not
      yet enforced).

Exit criteria: component screenshots match the current TUI design at both
reference sizes; UI tests compile and pass on device/emulator.

## M5 — Dashboard, sheets, state and motion ✅

- [x] Single `MainViewModel`/state holder mirroring `app_state`: loaded records,
      derived dashboard/stats/history snapshots, current tab/sheet, settings
      draft, scroll/reset state.
- [x] Refresh derived state from one wall-clock read per 1 s tick and on resume;
      never accumulate ticks; persist weekly budget lock when changed.
- [x] Persistent bottom nav (`home`, `history`, `stats`, `settings`), hidden
      when a sheet/keyboard is open.
- [x] Dashboard cards: fasting (classic + meal-log states), calories/budget +
      weekly tracker, weight with chart; log meal/weigh-in actions.
- [x] Log meal and weigh-in sheets: field metadata, numeric filtering,
      validation, clear+close on success; edit meal/weight/fast backfill sheets.
- [x] AI estimate sheet UI + injectable estimate-service seam + prefilled
      editable meal form, never auto-saves (platform image picker and HTTP land
      in M7, now complete).
- [x] Presentation-only animations: press springs, sheet open/close, error
      shake, chart reveal, scroll/fling; animations never change displayed
      calculations.

Exit criteria: dashboard and every sheet match reference screenshots at
390×844 / 420×900; keyboard-compact sheet verified on Pixel 7.

## M6 — History, statistics and settings screens ✅

- [x] History: meals/weights/fasts tabs, add/edit/delete, derived fasts,
      100-row cap notice.
- [x] Statistics: weight chart + dots/band/goal/BMI, current-week intake bars,
      fast stats (average, longest, adherence).
- [x] Settings: DATA card first, then profile/health/goal/units/fasting/AI;
      validation, save/reset, scroll focused field above keyboard.
- [x] DATA card: ephemeral Zero password, import/export Zero zip, export/import
      JSON backup, two-tap restore confirmation, status summary lines.
- [x] AI config/test-connection card with explicit offline/config/HTTP states.
- [x] Health card: master toggle, read/write toggles, permission/status UI.

Exit criteria: navigation, sheets, validation errors, settings save/reset, and
data actions covered by Compose UI tests and golden screenshots.

## M7 — Android platform integration ✅

- [x] Health Connect via AndroidX `health-connect-client`: manifest
      permissions, rationale activity/alias, permission request, 14-day active
      calories + latest weight reads, optional weight/nutrition write-back
      gated by settings toggles.
- [x] SAF via `ActivityResultContracts.OpenDocument` / `CreateDocument` with
      default names `zero-fasting-data.zip` / `homeostasis-backup.json`.
- [x] AI HTTP via OkHttp chat-completions; reuse ported parser/prefill contract;
      image picker + Bitmap downscale ≤1024 px JPEG data URL.
- [x] Insets/IME/system back: Compose `imePadding`/`navigationBarsPadding`, back
      closes sheet/screen appropriately.
- [x] Lifecycle: refresh on resume/focus; preserve sheet/input state or close
      sheets cleanly when backgrounded.

Exit criteria: Health Connect dialog opens and resolves; encrypted Zero import
via SAF works; backup save works; AI config/test returns success or explicit
offline/config errors.

## M8 — Verification and cutover ✅

- [x] Port all C tests to JUnit; keep fixture vectors and temp-DB tests.
      C domain/store/interchange/form/health vectors are covered by 172 JVM
      tests; platform-only C gesture/anim arena tests are superseded by Compose
      pointer handling and animation (covered by instrumented UI tests).
- [x] Compose UI tests: navigation, sheets, validation errors, settings, data
      actions. Screenshot goldens: dashboard, history, stats, settings, sheets
      (`GoldenScreenshotTest`, 9 PNG goldens under
      `app/src/androidTest/assets/goldens`).
- [x] Install final APK over the current C-built app on the Pixel 7 and verify
      (release 0.2.0 / versionCode 20000001, minified and signed for the upgrade
      path; see `MIGRATION.md`):
      - existing C-shaped DB rows/settings migration verified in
        `StoreTest.upgradesExistingCShapedDatabase`; release also installed
        cleanly over the C-built APK;
      - fast timer, budget, charts and formatting match;
      - Zero import/export and backup flows work;
      - Health Connect permission + reads/writes work;
      - keyboard sheets remain usable;
      - scroll/fling and touch targets feel right.
- [x] Update `AGENT.md`, `PLAN.md`, `PROGRESS.md`, and record migration notes
      (`MIGRATION.md`); ensure `SPEC.md` references remain accurate.
- [x] Tag the cutover release; keep the C repo commit as the behavioural
      reference in history.

Exit criteria: parity checklist green on Pixel 7, upgrade preserves real data,
and all automated checks pass.

## Domain source mapping (for M1/M2)

| Kotlin package | C source | Required tests |
|---|---|---|
| `domain.time` | `time.c`, `tz.c` | civil date math, ISO week, offsets, local parsing, IANA zones via `java.time` |
| `domain.model` | `model.h/.c`, `settings_json.h/.c` | defaults and record invariants, settings document shape |
| `domain.units` | `units.c` | kg/lb, cm/in, validation limits |
| `domain.validate` | `validate.c` | exact error strings, trims/truncation, form rules |
| `domain.format` | `format.c` | all §7.6 formatting edge cases |
| `domain.energy` | `energy.c` | Mifflin-St Jeor, activity multipliers, BMI, health fallback chain |
| `domain.goal` | `goal.c` | rate/date derivation, notices, target-reached ±0.05 |
| `domain.budget` | `budget.c` | floors, max-deficit, clamp precedence, weekly lock/tracker |
| `domain.trend` | `trend.c` | Kalman filter, outlier gate + reacquire, damping, ETA, projection |
| `domain.fasting` | `fasting.c` | 30-min merge, day ownership, threshold, timers, backfill |
| `domain.view` | `view.c` | exact dashboard strings/progress/chart paths |
| `domain.history` | `history.c` | ordering, edit/delete eligibility, derived fasts |
| `domain.stats` | `stats.c` | chart data, intake bars, fast stats, BMI |
| `domain.ai_parse` | `ai_parse.c` | lenient JSON contract, request builders, totals |
| `data.store` | `store.h`, `sqlite_store.c` | schema/CRUD/order/fallback/settings |
| `data.backup` | `json_backup.h/.c` | encode/decode v1, dedupe keys, restore IDs |
| `data.zero` | `zero.h/.c` | fixture import, firestore overlay, ZipCrypto, export |

## Risks and watch items

1. **Floating-point/rounding drift** — trend Kalman filter, budget clamps, unit
   conversions and formatting must reproduce C values; reuse vectors and
   explicit rounding.
2. **ZipCrypto** — requires a real port + encrypted fixture test; `java.util.zip`
   cannot open the encrypted Zero export.
3. **DB upgrade path** — test opening an actual C-created `homeostasis.db` with
   the same schema/file path before cutover.
4. **Compose defaults** — Material shapes/elevation/ripples/font scaling can
   break the crisp TUI look; use custom draw/theme and lock font scale.
5. **Permission/health async flows** — keep pending states visible; never block
   the UI thread.
6. **Data-loss safety** — backup/restore/replace must validate input and require
   two-tap confirmation for restore.
7. **Repository availability** — `dl.google.com` returned 404 on this machine;
   project repositories include Aliyun Google/Central mirrors as fallbacks.
