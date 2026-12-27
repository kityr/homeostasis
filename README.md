# Homeostasis Native

Android-first Kotlin + Jetpack Compose reimplementation of Homeostasis:
intermittent fasting, calorie budgeting, and weight trending in one minimal
monochrome app.

This repository replaces the earlier C / SDL3 implementation
(`../homeostasis_sdl3`). The product behaviour is specified in
[`SPEC.md`](SPEC.md); the port is tracked in [`PLAN.md`](PLAN.md) and
[`PROGRESS.md`](PROGRESS.md).

## Current status

- **M0–M3 complete** — Gradle/Compose scaffold, the full pure domain core
  (106 domain tests, 126 total), SQLite store with exact C schema compatibility, and
  JSON backup + Zero import/export (including ZipCrypto) ported and green.
- **Next:** M4 Compose design system and UI primitives, then M5–M8 screens,
  Android platform integration, and device verification.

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
- `LICENSE`, `OFL.txt` — GPL-3.0 app license, JetBrains Mono font license
