# Homeostasis

Intermittent fasting, calorie budgeting, and weight trending in one minimal
monochrome Android app.

The final stack is Kotlin + Jetpack Compose, backed by SQLite on-device. It
keeps the existing database, settings, backup, and Zero archive formats
compatible so existing data carries over. The product behaviour is specified in
[`SPEC.md`](SPEC.md); status and next steps live in [`PROGRESS.md`](PROGRESS.md)
and [`ROADMAP.md`](ROADMAP.md).

## Current status

- **Initial app complete** — Kotlin + Jetpack Compose UI with the custom TUI
  design system, SQLite store, JSON backup + Zero import/export (ZipCrypto),
  Health Connect, SAF, VLM Analysis HTTP/image flows, all screens and sheets,
  Lora + JetBrains Mono typography, adaptive launcher icon, and a dark
  splash/launch theme.
- **R3 complete** — feature toggles (fasting/weighing/calories), guarded
  data reset, and first-run onboarding with backup/Zero restore.
- **Tests:** 194 JVM unit tests green; 42 instrumented tests green on Pixel 7
  (including 9 golden screenshot comparisons); lint, debug, and minified
  release builds green.
- **Cutover:** release APK installed over the previous app on Pixel 7; device
  data flows and existing-database migration verified. See
  [`MIGRATION.md`](MIGRATION.md).

## Build and test

All compilation and tests run inside the `homeostasis-box` distrobox:

```sh
./scripts/gradle-in-box.sh testDebugUnitTest :app:assembleDebug --console=plain
./scripts/gradle-in-box.sh :app:lintDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

See [`AGENTS.md`](AGENTS.md) for the per-session bootstrap and
[`AGENT.md`](AGENT.md) for architecture, conventions, and toolchain paths.

## Layout

- `app/` — Android application (`ui/`, `domain/`, `data/`, `platform/`)
- `SPEC.md` — product and design specification (behavioural source of truth)
- `PLAN.md` — original development milestones with acceptance criteria
- `PROGRESS.md` — living completion log
- `ROADMAP.md` — post-cutover feedback themes and milestones
- `VERSIONING.md` — app, schema, settings, and backup version policy
- `RELEASING.md` — release keystore/secrets setup and tag-driven release flow
- `AGENTS.md`, `AGENT.md` — session bootstrap and architecture/conventions
- `scripts/gradle-in-box.sh` — Gradle wrapper run inside the build distrobox
- `LICENSE` — GPL-3.0 app license
- `OFL.txt`, `OFL-Lora.txt` — JetBrains Mono and Lora (SIL OFL 1.1) licenses
- `MIGRATION.md` — cutover, signing, and migration notes
