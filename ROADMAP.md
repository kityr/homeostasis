# Homeostasis — post-cutover roadmap

Living roadmap built from the first round of hands-on feedback after the M8
cutover. `SPEC.md` remains the behavioural source of truth; this file tracks
*what comes next* and why. Update the status table whenever a milestone starts
or lands and mirror completed work in `PROGRESS.md`.

Status: `todo` · `in progress` · `done` · `blocked` (note reason).

## Feedback themes

### 1. Settings IA and save flow
- **F1** — Split settings into compartments; profile at the top, data at the
  very bottom.
- **F7** — Make “save settings” a floating action button so it stays reachable
  in a long form.

### 2. Feature modularity
- **F5** — Let people disable parts of the experience (fasting, weighing,
  calorie counting) from settings. Someone trying to gain has little reason to
  fast.

### 3. Onboarding, data lifecycle, safety
- **F8** — Add a guarded data reset (destructive, behind explicit
  confirmation).
- **F9** — Onboarding flow: fill profile, restore backup, choose active app
  elements, choose fasting mode (meal log vs classic).

### 4. AI → VLM analysis
- **F2** — Remove the “image path” option from meal AI analysis.
- **F3** — Rename “AI” to “VLM Analysis” in the UI.
- **F15** — Make the VLM analysis description field a multi-line field rather
  than a single line, so users can write more elaborate food descriptions.

### 5. Insights and dashboard composition
- **F4** — More statistics for data nerds: quantiles, trends, etc. for fasts
  and meals. Includes **F12** (folded in): stats-only streak metrics — fasts
  logged count plus current/longest unbroken fast-day streak. Deliberately
  **not** on the dashboard (no gamification); streak allows a 1-day grace
  period (one missed day) and backfilled fasts count, so filling a missed day
  rejoins the streak.
- **F13** — Main page is slightly too long to fit without scrolling; make the
  primary dashboard actions fit on a typical Pixel 7 screen without scroll.

### 6. Correctness and trust
- **F11** — Deleting old weight measurements removed them from history but not
  from the trend. Audit for similar stale-derived-view bugs.
- **F14** — Round calories *up* within 100 kcal to keep numbers round and
  absorb estimation error in the safer direction.

### 7. Release engineering and versioning
- **F6** — Add a GitHub remote, CI, and a build workflow/action.
- **F10** — Set up versioning.

### 8. Timer motion and feel
- **F16** — When the fasting timer resets, visibly rewind it with a spring
  (non-constant rewind velocity) instead of a constant-speed rewind.
- **F17** — Add a moving line under/over the timer to illustrate time passing,
  evoking the spinning-wheel meter under old counters, while keeping it a
  thin line that fits the monochrome TUI aesthetic. **Deferred indefinitely**:
  the F16 rewind effect is considered enough flourish for now.

> F15–F16 come from the second feedback round and are scheduled as R6; F17 is
> deferred indefinitely.

### 9. Everyday ergonomics (third feedback round)
- **F18** — Backup export is offered as `homeostasis-backup.json`; make it a
  short, glanceable timestamped name with a Homeostasis marker, e.g.
  `hs-301226-1000.json` (date + time, `hs-` prefix).
- **F19** — Birth date is a typed `YYYY-MM-DD` string, and the format is
  ambiguous at a glance (which of day/month comes first). Replace date entry
  with a date picker widget.
- **F20** — Settings is getting long to scroll; restructure it into a proper
  settings menu.
- **F21** — Press feedback is inconsistent: bright (white) buttons show none
  (their press overlay is white on white), and dark controls such as inactive
  bottom-nav entries do not react either. Every pressable control should
  visibly respond — e.g. the outline thickens.
- **F22** — History is one huge scroll. Add day navigation: a date selector
  that narrows the list to one day and/or a bottom day bar with arrow buttons
  stepping one day at a time, a centre date readout that opens a date picker
  to teleport to any day.

> F15–F16 (second round) are complete as R6; F18–F22 (third round) are
> scheduled as R7 and ship together with the already-landed R4/R6 work in
> **0.5.0**.

## Milestones

### R1 — Trustworthy baseline (CI + bug audit) ✅
**Goal:** make regressions visible before touching behaviour.

- [x] **F11** Weight deletion vs trend. Root cause: the Health Connect latest
      weight was merged into view weights whenever it was not a same-day/kg
      duplicate, so deleting a locally stored weight resurrected its Health
      Connect copy as an extra trend sample. Fixed by only accepting a health
      weight that is newer than the newest local weight. Added failing-first
      regression tests in `MainStateTest`.
- [x] **F11b** Audited derived views: delete/edit/import/restore all reload +
      refresh; added assertions that weight/meal deletion and backup restore
      refresh dashboard, history, and stats views (trend/chart, calories,
      weight stats).
- [x] **F10** Versioning: `VERSIONING.md` defines app semver + derived
      `versionCode` (`20_000_000 + major*10_000 + minor*100 + patch`),
      settings JSON `version` (`SETTINGS_VERSION = 1`, legacy docs still
      accepted), backup `BACKUP_VERSION = 1`, DB `SCHEMA_VERSION = 1`, and a
      Settings footer version readout. Current app version `0.2.1` /
      `20000201`.
- [x] **F6** GitHub remote + `.github/workflows/ci.yml` running JVM unit tests,
      lint, and debug assemble on push/PR. Instrumented/golden tests stay
      device-local (`connectedDebugAndroidTest`).
- [x] Updated `AGENTS.md`/`PROGRESS.md`.

**Exit:** CI green on a clean checkout; regression tests fail on the old
weight-delete bug and pass on the fix.

### R2 — Quick UX and wording polish ✅
**Goal:** low-risk wins that do not change data shape.

- [x] **F3** Renamed user-facing “AI” to “VLM Analysis” across the meal-log
      button, sheet title/error text, settings card and field labels, offline
      copy, SPEC, and tests. Internal/settings JSON keys and DB source values
      stay unchanged for compatibility.
- [x] **F2** Removed `AiEstimateField.IMAGE_PATH` and the typed image-path
      field from the VLM sheet; only the image picker can attach an image, and
      the picked filename is shown with a change-image action. Text-only
      analysis still works via description.
- [x] **F1** Settings reordered and compartmentalized: Profile top, then
      Health, Goal, Units, Calories, Fasting, VLM Analysis, and Data at the
      very bottom; added a Calories compartment for rounding.
- [x] **F7** Pinned bottom action bar with cancel/save always visible; scroll
      content stops above it and IME resizing keeps it above the keyboard.
- [x] **F14** Calorie rounding is now a setting (`round_calories_up`, default
      on). When on, each day's raw intake total is rounded up to the next
      100 kcal for dashboard display/progress, weekly tracker/balance, and
      stats bars/totals; stored meal kcal, budgets, backups, and exports stay
      exact. Pure helper `roundKcalUpTo100` has boundary tests (0/1/100/101/
      1482) and view/stats tests cover enabled/disabled and tracker rollup.
- [x] Refreshed affected screenshot goldens (dashboard, stats, settings,
      meal/weigh-in sheets) and updated UI tests (pinned buttons, settings
      order, VLM sheet, rounding toggle).

**Exit:** 179 JVM tests and 38 instrumented tests (all 9 goldens) green;
settings field is additive (settings JSON version stays 1, backup v1 unchanged).

### R3 — Feature toggles, onboarding, and reset (data-aware) ✅
**Goal:** let the app be shaped to the user without losing data.

- [x] **F5** Add feature toggles (fasting, weighing, calorie counting) to
      settings (`features: { fasting, weighing, calories }`, all default on
      when absent from legacy JSON). Disabled features hide their dashboard
      cards, log buttons/sheets, history tabs/items, stats sections, settings
      compartments, health reads/write-back, and VLM entry points; existing
      records are retained. Without calories, fasting falls back to classic
      mode and meal-derived fasts are hidden; without weighing, weight
      trend/goal/health weight sync are hidden and budget copy asks to enable
      weighing.
- [x] **F8** Data reset: guarded destructive action under the Data compartment
      with scope chips (`records only` / `everything`) and typed `RESET`
      confirmation; store `clearData(includeSettings)` clears records and
      optionally settings. Records-only keeps settings and reloads cleared
      views; everything clears all data, resets state, and sets onboarding
      incomplete. Added store, state, and confirmation UI tests.
- [x] **F1/F9** Onboarding flow: four steps profile → active features →
      fasting mode (meal-log/classic with classic fallback when calories are
      off) → optional restore backup (JSON)/Zero import. Fresh installs with
      no stored settings or `onboarding_complete: false` start onboarding;
      legacy settings default the flag to true. Backup restore is two-tap
      confirmed and prefills the remaining settings from the restored backup;
      Zero import merges records with password retry. Skip saves the draft as
      complete; Settings Data has a `setup wizard` entry for revisit/cancel.
- [x] Added model/settings JSON/store/backup/form/MainState/domain tests for
      toggle defaults, reset, onboarding flag, restore flows, and settings
      round-trips; added UI coverage for fresh onboarding, skip/revisit, and
      reset confirmation.
- [x] Updated `SPEC.md`, `README.md`, `VERSIONING.md`, `AGENT.md`, and
      `PROGRESS.md`; bumped app version to `0.4.0` (`20000400`).

**Exit:** fresh install can onboard end-to-end; all three subsystems can be
disabled independently; reset is confirm-gated and tested.

### R4 — Insights and dashboard composition
**Goal:** reward data-focused users without cluttering the home screen.
Status: F4+F12 complete; F13 deferred indefinitely (dashboard arrangement
to be redesigned later).

- [x] **F4 + F12** Add nerd statistics (stats-only streak, no dashboard
      streak):
      - Fasting: completed fast count + fast-day count, current/longest
        fast-day streak with a 1-day grace period, quantiles (p25/p50/p75),
        mean/median duration, distribution by weekday, 4-week trend over time.
      - Meals/calories: daily-intake quantiles (p25/p50/p75, median/mean),
        7-day rolling average/trend, weekly on-budget adherence, day-of-week
        patterns.
      - Streak rule: a fast day is a local start day with a completed fast
        (captured offset); chains allow gaps of at most 2 days (1 missed day);
        current streak stays alive through the grace day after the latest
        fast day and resets to 0 after that. Backfilled stored fasts count.
      Implement aggregations in pure `domain/stats` with fixed-`now` tests;
      render as compact segments/cards in `StatsScreen`, respecting feature
      toggles.
- [ ] **F13** Dashboard height pass — **deferred indefinitely** by user
      decision: the dashboard element arrangement will be reconsidered
      separately later; no dashboard compaction or streak section for now.
- [ ] Update screenshot goldens and UI tests.

**Exit:** streak rule documented/tested (incl. grace + backfill); stats have
quantile + trend tests; F13 deferred pending a later dashboard arrangement
pass.

### R5 — Release hardening ✅
Retired as a milestone: the substance landed piecemeal in R1–R4 and now runs
as routine release hygiene (`RELEASING.md`) rather than roadmap work.

- [x] Versioned release tag + signed build: `.github/workflows/release.yml`
      validates `v<versionName>` against `app/build.gradle.kts`, runs
      `testDebugUnitTest :app:lintDebug :app:assembleRelease`, signs with the
      release keystore, and publishes APK + SHA-256 + R8 mapping to a GitHub
      Release (auto-tag from `master`, tag push, or `workflow_dispatch`).
      Shipped: `v0.3.0`, `v0.4.0`.
- [x] Verification gates: `ci.yml` runs unit tests/lint/debug assemble on
      push/PR; the release workflow rebuilds minified release; instrumented +
      golden tests stay device-local (Pixel 7, last green at R4 with 42 tests
      / 9 goldens).
- [x] Docs: `RELEASING.md` (signing secrets, cut-a-release steps),
      `VERSIONING.md` (semver + derived `versionCode`, settings/backup/DB
      version policy), `MIGRATION.md`, `README.md`, `PROGRESS.md` updated.
- [ ] Leftover, not milestone work: one manual on-device upgrade sanity check
      for a signed release over the previous signed install, and a note that
      the release keystore differs from the old debug key (so C-era installs
      need export → reinstall → restore, already recorded in `RELEASING.md`).
      C-shaped DB compatibility stays covered by
      `StoreTest.upgradesExistingCShapedDatabase`.

**Exit (met):** tagged releases with green CI and a documented
release/versioning procedure.

### R6 — Timer motion and VLM field polish ✅
**Goal:** clear the second feedback round without touching data shape.
Status: F15 + F16 done; F17 deferred indefinitely.

- [x] **F15** VLM description is now a multi-line field (3–6 visible lines,
      top-aligned, newlines preserved in the AI-estimate sheet only; other
      fields stay single-line and keep stripping control characters).
      `TuiField(multiline = …)` variant; `SheetForm.fieldIsMultiline`;
      `filterText` keeps `\n` (normalising `\r\n`) for multiline fields.
- [x] **F16** `FastMeter` wraps `SegmentedMeter` for the fasting card:
      forward progress jumps to the value, while decreases (timer reset after
      a logged meal / fast end) animate with a critically damped spring
      (`dampingRatio = 1`, `stiffness = 60`) that decelerates as it nears the
      new fast length and stops there without overshoot. Pure visual effect —
      timestamps, progress math, and stored data unchanged.
- ~~**F17**~~ Deferred indefinitely by user decision: the rewind effect may be
      enough flair; the spinning-wheel homage line is not scheduled.
- [x] Tests/docs: `SheetFormTest.aiDescriptionIsMultiline`, VLM sheet UI
      height + newline check, `FastMeterTest` (rewind samples: monotonic,
      decelerating, no overshoot, settles at new length). No layout change to
      existing goldens (all 9 unchanged). `SPEC.md` updated.

### R7 — Ergonomics and navigation polish (release 0.5.0)
**Goal:** fold the third feedback round in with the unreleased R4 (F4+F12) and
R6 (F15+F16) work and ship the lot as `0.5.0`. Status: todo.

- [ ] **F18** Timestamped backup export names. `dataExportBackup` currently
      passes the fixed `DataFileKind.JSON_BACKUP.defaultName`
      (`homeostasis-backup.json`) to the SAF picker; suggest
      `hs-<YYMMDD>-<HHMM>.json` (e.g. `hs-301226-1000.json`) instead, built by
      a pure helper from an injected `now` (local time using the captured
      offset, never a clock read in `domain/`). Keep `defaultName` for the
      read/picker fallback, and leave the backup JSON body and version
      untouched.
- [ ] **F19** Date picker for date fields. Replace free-text `YYYY-MM-DD`
      entry for `SettingsField.BIRTH_DATE` (and, per the decision below,
      `TARGET_DATE`) with a picker sheet that writes the same ISO `LocalDate`
      into the draft. Preferred: a freestylable TUI-styled picker that fits
      the monochrome design; Material's calendar grid is acceptable only if
      restyled to match (palette, square corners, 1 px borders, type) and it
      measurably beats the freestyle option UX-wise. Keep the existing
      validation bounds (no future birth date, age ≤ 150) and keep
      parse/format in the form layer so flat-key draft storage and
      `SettingsForm` tests stay unchanged; drop the date-character text
      filters where the field is no longer typed.
- [ ] **F20** Settings menu restructure. `SettingsScreen` is a single scroll
      of nine cards (Profile, Features, Health, Goal, Units, Calories,
      Fasting, VLM Analysis, Data) plus the pinned save bar. Split it into a settings index
      that opens one compartment per page (or the shape chosen below) with
      back navigation, preserving the explicit-save draft semantics and the
      pinned cancel/save bar. Keep or migrate the `settings-*` test tags and
      refresh the settings golden.
- [ ] **F21** Press feedback for all controls. `TuiButton` draws a white
      overlay on press (invisible on bright/primary buttons), `TuiChip` has no
      pressed state, and bottom-nav entries use `indication = null` with no
      state. Give buttons, chips, nav entries (and other clickables that opt
      out of ripple) a shared press visual driven by `collectIsPressedAsState`:
      **inversion** (bright ↔ dark/normal foreground-background swap on press),
      no ripple, with UI assertions for the pressed state.
- [ ] **F22** History day navigator. `HistoryScreen` is one long capped scroll
      (`HISTORY_MAX_VISIBLE` + "more" hint). Add a bottom day bar: arrow
      buttons step one day back/forward, the centre reads the selected day (or
      `all days`) and opens the F19 date picker to teleport anywhere;
      selecting a day narrows the visible list to that local day across the
      enabled tabs via a pure day-filter helper in `domain/history`. Keep the
      add buttons and tab chips above the list.
- [ ] Tests/docs: pure tests for backup name and history day filtering;
      settings/picker tests; UI tests for settings navigation, press states,
      and day stepping; refresh affected goldens; update `SPEC.md` §3.5, §3.7,
      §7.2, §8.1 and `README.md`.
- [ ] Release `0.5.0`: bump `appVersionName` to `0.5.0` (`versionCode
      20000500`) **last**, once F18–F22 are on `master` — pushing the bump
      auto-tags `v0.5.0` and publishes through `release.yml`, folding in the
      already-landed but unreleased R4 (F4+F12) and R6 (F15+F16) commits. Do
      not bump early or the workflow will publish an unfinished release.

**Exit:** backup exports are timestamp-named; date fields use the picker;
settings fit without a long scroll; every pressable control responds visually;
history can be navigated by day; JVM + instrumented/golden tests green;
`v0.5.0` published with the R4/R6/R7 contents.

## Dependencies and suggested order

1. **R1** first: CI and the weight-delete regression make every later change
   safe; versioning sets the release frame.
2. **R2** can run in parallel with R1 UI-wise (wording/rounding are isolated).
3. **R3** before **R4**: feature toggles change what stats/dashboard should
   compose; onboarding should expose the toggles.
4. **R4** then R5 (retired — release hygiene now lives in `RELEASING.md`).
5. **R6** is independent of data shape and can start anytime; goldens must be
   refreshed for the motion/field changes.
6. **R7** ships 0.5.0: F19 (date picker) should land before F22, which reuses
   it for the history day bar; F21 touches shared primitives, so do it before
   refreshing goldens/screens in F20/F22. Bump `appVersionName` only after all
   R7 items land.

## Decisions to confirm before/while building

- **F18 backup filename:** confirm `hs-<YYMMDD>-<HHMM>.json` (local time of
  export, 24-hour clock) and what happens when two exports land in the same
  minute (accept the SAF overwrite prompt vs. add seconds). Also: should the
  Zero `.zip` export get the same `hs-` timestamp treatment or stay
  `zero-fasting-data.zip`?
- **F19 picker scope and shape:** resolved — Material's calendar grid is
  allowed *if* it is themed to the monochrome design and beats a freestyle
  picker on UX; otherwise prefer a freestyle TUI picker. Remaining: birth date
  only or `TARGET_DATE` too (likely both), layout details for the freestyle
  option (year/month/day stepper vs. month grid), minimum year, and whether
  the target date keeps only its past/future notice or gains hard picker
  bounds.
- **F20 settings IA:** hub index → one page per compartment vs. collapsible
  sections on one screen; where the pinned save/cancel bar lives per page;
  whether Data keeps the setup wizard and guarded reset together.
- **F21 press visual:** resolved — full inversion on press for buttons, chips,
  and nav entries (bright surface ↔ dark surface on press), still no ripple.
  Remaining: whether the transition is instant or a short animation/animated
  press, and whether disabled controls stay static.
- **F22 history day navigation:** filter to a single day vs. jump within the
  full list; default state (`all days` vs. today); bottom day bar vs. top date
  input (user suggested either — bottom bar preferred); whether the selected
  day persists across tabs and how it interacts with `HISTORY_MAX_VISIBLE`;
  wrap or clamp at today; copy for a day with no entries.
- **F13 dashboard height:** deferred indefinitely — user will propose a better
  element arrangement; do not compact the dashboard meanwhile.
- **F17 spinning-wheel line:** deferred indefinitely — the F16 rewind effect is
  the intended flourish for now.
- **F16 rewind:** resolved — simple visual spring on the fasting meter: it
  decelerates as it nears 0 and stops at the current new fast length (a few
  seconds of elapsed time in practice).
- **F12 streak:** resolved — stats only (not dashboard); fast-day chains with
  a 1-day grace period (gaps of ≤ 2 days), timezone-safe via captured offsets,
  backfilled fasts count and rejoin broken chains. Counts fast days (one per
  local day), alongside total completed fasts logged.
- **F5 toggles:** resolved — hide-only UI plus gated health reads/writes and
  AI entry points; existing records retained; calories off falls back to
  classic fasting and hides meal-derived fasts; weighing off hides
  trend/goal/health weight and shows an enable-weighing budget hint.
- **F7/F1:** exact compartment order and whether settings are auto-applied or
  remain explicit-save with a floating save bar.
- **F9 ordering:** resolved — profile/features/fasting first, restore last
  with explicit two-tap overwrite confirmation that prefills the remaining
  settings; onboarding can be skipped and revisited from Settings → Data →
  setup wizard.
- **F14:** whether rounding applies to the displayed daily intake, the budget
  target, meal estimates only, or all of them; unit tests must lock the rule.
- **F11 audit scope:** whether stale derived views also affect backup/Zero
  import and Health Connect merge paths.
- **F6 CI:** GitHub-hosted runner only, or self-hosted; instrumented tests in
  CI vs device script only.
