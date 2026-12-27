# Homeostasis Native

Android-first Kotlin + Jetpack Compose reimplementation of Homeostasis:
intermittent fasting, calorie budgeting, and weight trending in one minimal
monochrome app.

This repository replaces the earlier C / SDL3 implementation
(`../homeostasis_sdl3`). The product behaviour is specified in
[`SPEC.md`](SPEC.md); the port is tracked in [`PLAN.md`](PLAN.md) and
[`PROGRESS.md`](PROGRESS.md).

## Current status

- **M0–M8 complete** — full Kotlin + Jetpack Compose port with exact SQLite
  schema compatibility, JSON backup + Zero import/export (ZipCrypto), Health
  Connect, SAF, AI HTTP/image flows, custom TUI design system, all screens and
  sheets, Lora + JetBrains Mono typography, adaptive launcher icon, and a
  dark splash/launch theme.
- **Tests:** 172 JVM unit tests green; 37 instrumented tests green on Pixel 7
  (including 9 golden screenshot comparisons); lint, debug, and minified
  release builds green.
- **Cutover:** release APK installed over the C-built app on Pixel 7; device
  data flows and existing-C-shaped-DB migration verified. See
  [`MIGRATION.md`](MIGRATION.md).

## Build and test

All compilation and tests run inside the `homeostasis-box` distrobox:

```sh
./scripts/gradle-in-box.sh testDebugUnitTest :app:assembleDebug --console=plain
./scripts/gradle-in-box.sh :app:lintDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

See [`AGENT.md`](AGENT.md) for architecture, conventions, toolchain paths, and
porting rules.

## Layout

- `app/` — Android application (`ui/`, `domain/`, later `data/`, `platform/`)
- `SPEC.md` — product and design specification (behavioural source of truth)
- `PLAN.md` — milestoned migration plan with acceptance criteria
- `PROGRESS.md` — living completion log
- `scripts/gradle-in-box.sh` — Gradle wrapper run inside the build distrobox
- `LICENSE` — GPL-3.0 app license
- `OFL.txt`, `OFL-Lora.txt` — JetBrains Mono and Lora (SIL OFL 1.1) licenses
- `MIGRATION.md` — cutover, signing, and migration notes
