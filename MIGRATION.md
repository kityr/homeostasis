# Migration and cutover notes (C/SDL3 → Kotlin/Compose)

Milestone M8 completes the Android-first Kotlin + Jetpack Compose app. The
legacy C / SDL3 implementation remains the behavioural reference and is kept
in the tag history. For the current signing/release procedure see
`RELEASING.md`.

## Compatibility guarantees

- Database file: `files/homeostasis.db` inside the app's internal files dir,
  same schema version table and `meals`, `weights`, `fasts`, `moods`,
  `settings`, `schema_version` tables and column layout.
- Settings JSON keeps the reference snake_case document shape; timestamps keep
  `epoch_ms` + `offset_min` and local bucketing uses the captured offset.
- JSON backup v1 and Zero import/export preserve IDs, §6.3 dedupe rules, and
  ZipCrypto-encrypted Zero archives.
- `StoreTest.upgradesExistingCShapedDatabase` builds a C-shaped database with
  rows and settings and verifies Kotlin reads/writes it unchanged.

## Signing and version

- Release application ID `dev.kityr.homeostasis`; debug adds `.debug` so both
  can coexist.
- Cutover build: `versionName 0.2.0`, `versionCode 20000001` (above the C
  build's `20000000`).
- Gradle's release output is unsigned. For the Pixel 7 cutover check, the
  minified release APK was signed with the existing `~/.android/debug.keystore`
  because the local C test APK was signed with the same key; `adb install -r`
  therefore replaced the C package without uninstalling it. Do not commit a
  keystore; use the chosen production key for any future distribution.

## Device verification (Pixel 7, Android API 37)

Verified on the final minified release APK:

- launch theme/splash has no white flash (screen recording inspected);
- meal + weigh-in logging through compact keyboard sheets, weekly budget lock,
  dashboard/history/stats formatting;
- backup export via SAF wrote JSON with the new records;
- encrypted Zero fixture import via SAF reported
  `1052 fasts, 3 weights, 3 moods added (2 duplicates skipped)`;
- Zero export via SAF saved `zero-fasting-data (1).zip` and showed
  `export saved`;
- Health Connect permission dialog opened; cancelling returned
  `permission denied`;
- automated checks: 172 JVM tests, 37 instrumented tests (including 9 golden
  screenshots), lint green, debug and release builds green.

The complete parity checklist and caveats live in `PLAN.md` and
`PROGRESS.md`.
