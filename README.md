# Homeostasis Native

Android-first Kotlin + Jetpack Compose reimplementation of Homeostasis:
intermittent fasting, calorie budgeting, and weight trending in one minimal
monochrome app.

This repository replaces the earlier C / SDL3 implementation
(`../homeostasis_sdl3`). The product behaviour is specified in
[`SPEC.md`](SPEC.md); the port is tracked in [`PLAN.md`](PLAN.md) and
[`PROGRESS.md`](PROGRESS.md).

## Current status

- **M0–M5 complete** — Gradle/Compose scaffold, full pure domain core, SQLite
  store with exact C schema compatibility, JSON backup + Zero import/export
  (ZipCrypto), Compose design-system primitives, dashboard, logging/backfill/AI
  sheets, state holder, 1 s refresh + weekly lock, and motion.
- **Tests:** 144 JVM unit tests green; 7 instrumented Compose tests green on
  Pixel 7; lint and debug build green.
- **Next:** M6 History/Statistics/Settings screens, then M7 Android platform
  integration and M8 cutover verification.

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
