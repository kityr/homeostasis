# Homeostasis

A minimal, monochrome, terminal-flavoured Android app for intermittent fasting,
calorie budgeting, and weight trending — all in one place.

Homeostasis is built for people who want their health data on their own device,
in a format they can read, back up, and move around. No icons, no
gamification, no accounts.

## What it does

- **Fasting** — a classic fasting timer or a meal-log mode, whichever fits how
  you track.
- **Calories** — daily budgeting, meal logging, and optional VLM analysis of
  meals from a photo or a written description. Estimates are never saved
  automatically.
- **Weight** — history and trend tracking, including Health Connect import,
  with the ability to delete individual measurements.
- **Insights** — stats and trends across fasts, meals, and weighings, plus
  day-by-day history navigation with a date picker.
- **Yours to keep** — everything lives in on-device SQLite. Export and import
  JSON backups with timestamped filenames, import/export Zero archives
  (ZipCrypto), and use SAF for file access. Existing database, settings, and
  backup formats stay compatible.
- **Ergonomics** — a compact settings menu, date pickers for date fields, and
  consistent pressed feedback on every control.

Not every part has to be on: fasting, weighing, and calorie counting can each
be switched off from settings. A short first-run flow sets up your profile,
chooses features and fasting mode, and can restore an existing backup.

## Build

Requires JDK 17 and the Android SDK (`compileSdk`/`targetSdk` 36, `minSdk` 26).

```sh
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest
./gradlew :app:lintDebug
```

On machines that keep Android tooling inside a distrobox, the repository ships a
wrapper that pins `JAVA_HOME` and `ANDROID_HOME`:

```sh
./scripts/gradle-in-box.sh :app:assembleDebug --console=plain
./scripts/gradle-in-box.sh testDebugUnitTest --console=plain
```

The debug APK lands at `app/build/outputs/apk/debug/app-debug.apk`.

## Project layout

| Path | What's there |
|---|---|
| `app/` | Android app — `ui/`, `domain/`, `data/`, `platform/` |
| `SPEC.md` | Product and design specification |
| `ROADMAP.md` | Feedback themes and what's coming next |
| `PROGRESS.md` | What's been built and verified |
| `AGENT.md` | Architecture, conventions, and toolchain notes |
| `RELEASING.md` | Signing setup and the tag-driven release flow |
| `VERSIONING.md` | Version policy for app, schema, settings, and backups |
| `MIGRATION.md` | Cutover and data migration notes |

## License

Homeostasis is free software, licensed under the
[GNU General Public License v3.0](LICENSE).

The bundled fonts are under the SIL Open Font License 1.1 — see
[`OFL.txt`](OFL.txt) and [`OFL-Lora.txt`](OFL-Lora.txt).
