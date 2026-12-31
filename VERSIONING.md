# Versioning

Four independent version surfaces exist. Bump only the ones a change actually
affects, and never reuse or decrease a value.

## App version

`versionName` is semantic `major.minor.patch` (currently `0.5.0`), defined once
in `app/build.gradle.kts`. `versionCode` is derived from it:

```
versionCode = 20_000_000 + major * 10_000 + minor * 100 + patch
```

The `20_000_000` base keeps codes above the previous release (`20000000`).
Minor and patch components must stay below 100. Change `appVersionName` and
rebuild; never hand-edit `versionCode`.

- patch: bug fixes, copy/layout polish, CI-only changes
- minor: user-visible features or settings/backup additions
- major: breaking product or data-format changes

The Settings footer shows `BuildConfig.VERSION_NAME`.

## Database schema

`SCHEMA_VERSION` in `data/store/Store.kt` (`schema_version.version`, currently
`1`). Increment only when adding a SQL migration step to the schema migration
list, and keep opening legacy databases intact.

## Settings document

`SETTINGS_VERSION` in `domain/model/Models.kt` (currently `1`), stored as the
top-level `version` field of the settings JSON document. Missing `version`
means version 1, so old documents remain readable. Reject unknown/future
versions; decode new fields additively with safe defaults so older screens and
backups keep working. `settingsToJson` / `settingsFromJson` own the format.

## Backup format

`BACKUP_FORMAT = "homeostasis-backup"` and `BACKUP_VERSION` in
`domain/model/Models.kt` (currently `1`). Increment `BACKUP_VERSION` only for
incompatible backup shapes; prefer additive fields with defaults. The parser
rejects versions newer than the app supports.

## Zero archive

Zero import/export tracks the external Zero format, not an app version. Do not
reuse app/backup version numbers for it.

## Release checklist

1. Pick the new app version and update `appVersionName` in
   `app/build.gradle.kts`.
2. Run JVM tests, lint, debug build, and device instrumented/golden tests when
   behavior or layout changed.
3. Update `README.md` / `PROGRESS.md` as needed and push a `v<versionName>`
   tag; `.github/workflows/release.yml` builds the signed release and creates
   the GitHub Release (see `RELEASING.md`).
