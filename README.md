# Homeostasis Native

Android-first Kotlin + Jetpack Compose reimplementation of Homeostasis:
intermittent fasting, calorie budgeting, and weight trending in one minimal
monochrome app.

This repository replaces the earlier C / SDL3 implementation
(`../homeostasis_sdl3`). The product behaviour is specified in
[`SPEC.md`](SPEC.md); the port is tracked in [`PLAN.md`](PLAN.md) and
[`PROGRESS.md`](PROGRESS.md).

## Current status

- **M0 (scaffold & build pipeline): complete** — Gradle Kotlin DSL project,
  Compose shell, theme tokens, fonts, fixture, unit/UI test setup, debug APK and
  lint green.
- **M1 (pure domain core): in progress** — `domain.time`, `domain.units`, and
  `domain.model` foundations ported with 15 passing JUnit tests. Remaining
  domain modules are listed in `PLAN.md`.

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
