# Releasing

Releases are driven by `.github/workflows/release.yml`. It prepares a release
when either:

- a version bump is pushed to `master` and the resulting tag
  `v<versionName>` does not exist yet (automatic tag + GitHub Release), or
- a tag `v<versionName>` is pushed (or `workflow_dispatch` is run from that
  tag).

The workflow validates `v<versionName>` against `appVersionName` in
`app/build.gradle.kts`, runs tests/lint, builds the minified signed release
APK, and attaches these assets to a GitHub Release:

- `homeostasis-<version>.apk` (release-signed)
- `homeostasis-<version>.apk.sha256`
- `homeostasis-<version>-mapping.txt` (R8 mapping, when produced)

Ordinary commits whose version already has a tag only run `ci.yml`
(tests/lint/debug build) and the release workflow's fast prepare check; they
do not rebuild or publish releases.

## Signing

Release builds are signed only when these environment variables are set:

| Variable | Meaning |
|---|---|
| `RELEASE_KEYSTORE_PATH` | Path to the release keystore (PKCS12) |
| `RELEASE_KEYSTORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_ALIAS` | Key alias (current local key: `homeostasis`) |
| `RELEASE_KEY_PASSWORD` | Key password |

Without all four, `assembleRelease` still produces an unsigned APK for local
debugging. Never commit the keystore or credentials.

The release keystore is stored locally outside the repo at
`~/.android/homeostasis-release.keystore`; local credentials are in
`~/.android/homeostasis-release.env` (mode 600). Back up the keystore securely
— losing it means future releases cannot upgrade existing installs.

### GitHub repository secrets

Add these four secrets under repository **Settings → Secrets and variables →
Actions** (or with `gh secret set`):

- `ANDROID_KEYSTORE_BASE64` — `base64 -w0 ~/.android/homeostasis-release.keystore`
- `ANDROID_KEYSTORE_PASSWORD` — value from the local env file
- `ANDROID_KEY_ALIAS` — `homeostasis`
- `ANDROID_KEY_PASSWORD` — value from the local env file

The workflow decodes the base64 keystore into `$RUNNER_TEMP` and passes the
variables to Gradle; none of this is written into the repo.

## Cutting a release

1. Bump `appVersionName` in `app/build.gradle.kts` (semver; `versionCode` is
   derived automatically — see `VERSIONING.md`).
2. Run local checks and commit:
   `testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug` (and
   connected/golden tests when UI changed).
3. Push the commit to `master`. The Release workflow detects the untagged
   version automatically and creates the `v<versionName>` tag, signed APK,
   checksum, mapping, and GitHub Release.

Manual tagging still works as a fallback:

```sh
git tag -a v0.4.0 -m "v0.4.0"
git push origin v0.4.0
```

`workflow_dispatch` is also supported, but select the tag as the ref when
running it manually. Tag runs fail if the ref is not a tag or if
`v<versionName>` does not match the tag. Automatic branch releases skip
when the version tag already exists.

## Local signed build

```sh
set -a; source ~/.android/homeostasis-release.env; set +a
./scripts/gradle-in-box.sh :app:assembleRelease --console=plain
```

Output: `app/build/outputs/apk/release/app-release.apk`.

Note: the previous local builds were signed with `~/.android/debug.keystore`.
Installing a build signed with the new release key over the old install
requires uninstalling/reinstalling (export a backup first and restore after).
