# AGENTS.md — session bootstrap

Read this first every session, then skim the linked docs for the task at hand.
`AGENT.md` (singular) is the detailed architecture/convention guide; this file
is the quick catch-up and working agreement. Keep both in sync when the
architecture or workflow changes.

## What this repo is

- Android-first Kotlin + Jetpack Compose app: intermittent fasting, calorie
  budgeting, and weight trending in one minimal monochrome TUI-styled app.
- Package/app id: `dev.kityr.homeostasis` (debug `.debug`). `compileSdk = 36`,
  `targetSdk = 36`, `minSdk = 26`, JVM 17.
- PostgreSQL is **not** used; persistence is SQLite through a `SqlDriver`
  abstraction over the legacy C `files/homeostasis.db` schema.
- Current build: `versionName = "0.4.0"`, `versionCode = 20000400` (derived
  from the semver policy in `VERSIONING.md`).
- Existing tests: JVM unit tests (`testDebugUnitTest`) and Compose
  instrumented/golden tests (`app/src/androidTest`).

## Docs map (source of truth)

| File | Role |
|---|---|
| `SPEC.md` | Product/behaviour specification — source of truth |
| `AGENT.md` | Architecture, dependencies, conventions, build machine notes |
| `PLAN.md` | Original M0–M8 migration plan (all complete) |
| `PROGRESS.md` | Living status / detailed completion log |
| `ROADMAP.md` | Post-cutover feedback themes, milestones R1–R6 (done), open decisions |
| `VERSIONING.md` | App, DB schema, settings JSON, and backup version policy |
| `RELEASING.md` | Signing keystore/secrets, tag-driven GitHub release workflow |
| `MIGRATION.md` | Cutover, signing, device migration notes |

## Catch-up routine

1. Read the **State** section below and the top of `PROGRESS.md`.
2. Open `ROADMAP.md` for the current milestone and open items; check `git log
   --oneline -10` and `git status --short` to see what landed since.
3. For any change, read the relevant `SPEC.md` section and `AGENT.md` rules
   before editing.
4. After work: update `PROGRESS.md` (what landed + verification) and tick
   `ROADMAP.md` items; update `SPEC.md`/`AGENT.md` if behaviour/architecture
   changed.

## State (current)

- M0–M8 complete: full Kotlin/Compose app, schema-compatible SQLite store,
  JSON backup + Zero import/export (ZipCrypto), Health Connect, SAF, VLM
  HTTP/image flows, design system, screens/sheets, typography, icon, splash.
- Latest verification: 204 JVM unit tests, 44 instrumented tests including 9
  golden screenshots on Pixel 7, lint, debug. Latest published release:
  `v0.4.0` (`versionName = "0.4.0"`, `versionCode = 20000400`).
- Git remote `origin` is `https://github.com/kityr/homeostasis.git`; GitHub
  Actions CI (`.github/workflows/ci.yml`) runs unit tests, lint, and debug
  assemble on push/PR. Instrumented/golden tests remain device-local.
- Tag-driven release workflow (`.github/workflows/release.yml`, see
  `RELEASING.md`) builds a release-keystore-signed APK on `v<versionName>`
  tags and attaches APK/SHA-256/R8 mapping to a GitHub Release. Release
  signing env vars `RELEASE_KEYSTORE_PATH`, `RELEASE_KEYSTORE_PASSWORD`,
  `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` are required for signed local
  release builds; GitHub secrets hold the base64 keystore and passwords
  (configured; `v0.3.0` and `v0.4.0` published).
- **R1 complete** — F11 weight-delete/trend bug fixed (stale Health Connect
  weight no longer merged as a trend sample), derived-view invalidation audit
  covered, versioning set up (`VERSIONING.md`, Settings footer), CI added.
- **R2 complete** — VLM Analysis rename, image-path field removed in favor of
  picker attachment, settings reordered (Profile top → Data bottom) with pinned
  save bar, calorie rounding setting (default round daily intake up to 100),
  affected goldens refreshed.
- **R3 complete** — feature toggles (`features: {fasting, weighing, calories}`),
  guarded data reset with scope + typed `RESET` confirmation, and four-step
  onboarding (profile → features → fasting mode → optional backup/Zero restore,
  skip/revisit via Settings → Data → setup wizard), with `onboarding_complete`
  in settings JSON defaulting true for legacy documents. App version `0.4.0`
  tagged and released as `v0.4.0`.
- **R4 F4+F12 complete** — pure `domain/stats/Insights.kt` quantiles/trends/
  weekday + intake adherence and the stats-only fast-day streak with a 1-day
  grace period (backfilled fasts count; no dashboard streak/gamification);
  rendered in `StatsScreen`, stats golden refreshed. **F13 deferred
  indefinitely** pending a user-designed dashboard arrangement.
- **R5 retired** — release hardening is routine hygiene (`RELEASING.md`), not
  a milestone: versioned auto-release + signed builds + CI shipped in R1–R4,
  `v0.3.0` and `v0.4.0` published.
- R6 complete — F15 multi-line VLM description field, F16 spring rewind on
  fasting timer reset; F17 deferred indefinitely.
- Active roadmap: `ROADMAP.md` — F13 remains deferred indefinitely; next up is
  **R7** (F18–F22, third feedback round: timestamped backup filenames, date
  picker for date fields, settings menu restructure, uniform press feedback,
  history day navigator), releasing as **0.5.0** together with the unreleased
  R4 (F4+F12) and R6 (F15+F16) work. Bump `appVersionName` only after R7
  lands: pushing a bumped version to `master` auto-tags and publishes.
  **R8 (F23–F26, 0.6.0)** is roadmapped after R7: energy-balance residual
  detection with a neutral misreporting notice and an opt-in "ghost calories"
  tracking-correction offset to the daily budget, with confounder guardrails
  (water/glycogen/sodium, menstrual cycle, training, illness/meds/health
  conditions). After R8, **R9 (F27–F29, 0.7.0)** covers a severe under-eating
  warning, deferred-scope nutrition analysis (e.g. sodium flags), and an explicit
  Health Connect active-calorie vs activity-multiplier TDEE source switch.
  **R10 (F33–F34, 0.8.0)** schedules regular/scheduled backups to a local or
  cloud folder (SAF tree / optional Drive API) and the standard Android
  photo-picker flow (pick recent or take a photo) for VLM images. Scheduled
  milestones map to releases: R7→0.5.0, R8→0.6.0, R9→0.7.0, R10→0.8.0;
  **R11 (F30)**, **R12 (F31)**, and **R13 (F32)** are deferred-scope
  placeholders with no fixed release (calculation-model review, cited/
  quality-vetted in-app Knowledge section, hydration tracking; implementation
  details to be decided later). Feedback items F1–F34 are tracked there with
  milestones and open decisions.

## Build, test, lint (this machine)

Compilation/tests/Gradle **must** run inside the `homeostasis-box` distrobox:

```sh
./scripts/gradle-in-box.sh testDebugUnitTest --console=plain
./scripts/gradle-in-box.sh :app:compileDebugKotlin :app:compileDebugUnitTestKotlin :app:compileDebugAndroidTestKotlin
./scripts/gradle-in-box.sh :app:lintDebug
./scripts/gradle-in-box.sh :app:assembleDebug
./scripts/gradle-in-box.sh :app:connectedDebugAndroidTest   # Pixel 7 over adb
```

- Wrapper sets `JAVA_HOME=$HOME/.local/share/jdk/jdk-17.0.21.1+2`,
  `ANDROID_HOME=$HOME/Android/Sdk`.
- Keep the Aliyun mirror fallbacks in `settings.gradle.kts` on this machine
  (`dl.google.com` 404s here).
- No ktlint/detekt configured; match `.editorconfig` and Kotlin style.
- Run the checks yourself before claiming done; state any tool you could not
  run.

## Non-negotiable conventions (see `AGENT.md` for details)

- **Domain purity:** `domain/` has no Android imports, no I/O, no clock reads;
  pass `now`/`LocalDate` explicitly.
- **Time:** `Timestamp(epochMs, offsetMin)`; local days use the captured
  offset, never the device timezone.
- **Compatibility:** never casually change SQLite table/column names, IDs, or
  snake_case JSON wire shapes; settings JSON and backup/Zero round-trips must
  stay backward compatible (new fields need safe defaults).
- **Formatting:** exact strings from `SPEC.md` §4.6/§7.6 (unicode minus,
  grouping, em dash, error prefixes).
- **UI:** custom monochrome TUI; square corners, 1 px borders, Lora Bold for
  titles/hero metrics, JetBrains Mono for data/chat, no icon packs/emoji.
- **Safety:** never auto-save AI/VLM estimates; never block main thread on
  health/HTTP; destructive actions like data reset must be explicitly guarded.
- **Tests:** port/extend domain tests for behaviour changes; update golden
  screenshots whenever layout changes.

## Working agreement for roadmap work

- One milestone/theme at a time, with its acceptance criteria in `ROADMAP.md`.
- Bug fixes: add a failing regression test first (especially derived-view
  invalidation like F11).
- Wording renames must not rename persisted JSON keys.
- Any new feature toggle, onboarding flag, or version field needs: settings
  JSON encoding with old-default handling, store tests, UI gate checks, and a
  `SPEC.md` note.
- Before finishing a session, leave `PROGRESS.md`/`ROADMAP.md` accurate so the
  next session can pick up from the files alone.
