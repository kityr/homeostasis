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

### 10. Energy-balance tracking and misreporting correction ("ghost calories")
- **F23** — Detect when reported calorie intake and observed weight change
  tell different stories beyond a margin of error, and notify of possible
  under- or over-reporting (energy-balance residual).
- **F24** — When the discrepancy is stable/reliable, propose an optional
  "ghost calories" offset: a visible tracking correction applied to the daily
  calorie budget (cut for under-reporting, raised conservatively for
  over-reporting), never mutating logged meals or budgets' safety clamps.
- **F25** — Confounder-aware guardrails: water/glycogen/sodium shifts,
  menstrual cycle, new training/creatine, illness, medications and health
  conditions can mimic misreporting. Require persistence, show alternative
  explanations, never diagnose, keep safety floors, offer atypical-day
  handling.
- **F26** — Research notes, spec, pure tests with synthetic data, UI/goldens,
  and release as **0.6.0**.

> F23–F26 (energy-balance / ghost calories) are scheduled as R8 after R7, and
> ship as **0.6.0**.

### 11. Intake safety and nutrition insight
- **F27** — Display a warning when logged intake shows severe under-eating,
  without shaming or diagnosing.
- **F28** — Nutrition analysis (scope deferred): flag excessive nutrients
  (e.g. sodium). Details to be decided later.

### 12. Energy-calculation source choice
- **F29** — Make the TDEE/energy source an explicit switch: activity-level
  multiplier vs Health Connect active calories, and fix/compose the
  "BMR + active calories" estimate properly (TEF, coverage, fallback,
  visibility) instead of silently replacing the multiplier system.

### 13. Calculation model review
- **F30** — Calculation algorithm review (scope deferred): review options
  for more modern/better calculation methods. Approach and criteria to be
  decided later.

### 14. Knowledge section
- **F31** — In-app Knowledge section (scope deferred): a small bank of
  simple nutrition-concept articles (IF, etc.), sourced from peer-reviewed
  and internally vetted studies with quotes/citations. Editorial rules, UI,
  and content format to be decided later.

### 15. Hydration tracking
- **F32** — Hydration tracking (scope deferred): potential future feature for
  logging/monitoring fluid intake. Details to be decided later.

> F27–F32 are requested alongside R8; F27/F29 sit in R9 (0.7.0), while F28,
> R11 (calculation review), R12 (Knowledge section) and R13 (hydration
> tracking) are placeholders with implementation details deferred to a later
> scoping pass. The scheduled milestones run R7–R10 → 0.5.0–0.8.0 and the
> deferred placeholders follow as R11–R13.

### 16. Backup automation and VLM image picking
- **F33** — Regular/scheduled backups: automatically write the JSON backup on
  a schedule to a user-chosen location — local folder or a cloud service
  (Google Drive, Nextcloud, OneDrive, etc.) — plus “back up now”, retention of
  recent timestamped copies, and last-backup status in Settings → Data.
  Today backup is manual-only export/import; the app is otherwise local-only
  with no accounts or cloud sync.
- **F34** — VLM image picking UX: replace the SAF document picker
  (`ActivityResultContracts.OpenDocument` with `image/*`) with Android’s
  standard photo picker dialog (`ActivityResultContracts.PickVisualMedia`),
  which shows recent pictures and offers a “take a photo” entry (with a
  separate `TakePicture` fallback where the picker lacks it), so the user can
  pick a recent picture or capture a new one in one standard Android flow
  instead of browsing the file system.

> F33–F34 are scheduled as R10 (0.8.0) after R9; they are independent of the
> energy/calculation work, so F34 may be pulled into an earlier release if
> desired, but the scheduled default is 0.8.0.

## Milestones

Scheduled milestones map one-to-one to releases: R7 → 0.5.0, R8 → 0.6.0,
R9 → 0.7.0, R10 → 0.8.0. R11–R13 are deferred-scope placeholders with no fixed
release and no version assigned.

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
R6 (F15+F16) work and ship the lot as `0.5.0`. Status: done.

- [x] **F18** Timestamped backup export names. `dataExportBackup` currently
      passes the fixed `DataFileKind.JSON_BACKUP.defaultName`
      (`homeostasis-backup.json`) to the SAF picker; suggest
      `hs-<YYMMDD>-<HHMM>.json` (e.g. `hs-301226-1000.json`) instead, built by
      a pure helper from an injected `now` (local time using the captured
      offset, never a clock read in `domain/`). Keep `defaultName` for the
      read/picker fallback, and leave the backup JSON body and version
      untouched.
- [x] **F19** Date picker for date fields. Replace free-text `YYYY-MM-DD`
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
- [x] **F20** Settings menu restructure. `SettingsScreen` is a single scroll
      of nine cards (Profile, Features, Health, Goal, Units, Calories,
      Fasting, VLM Analysis, Data) plus the pinned save bar. Split it into a settings index
      that opens one compartment per page (or the shape chosen below) with
      back navigation, preserving the explicit-save draft semantics and the
      pinned cancel/save bar. Keep or migrate the `settings-*` test tags and
      refresh the settings golden.
- [x] **F21** Press feedback for all controls. `TuiButton` draws a white
      overlay on press (invisible on bright/primary buttons), `TuiChip` has no
      pressed state, and bottom-nav entries use `indication = null` with no
      state. Give buttons, chips, nav entries (and other clickables that opt
      out of ripple) a shared press visual driven by `collectIsPressedAsState`:
      **inversion** (bright ↔ dark/normal foreground-background swap on press),
      no ripple, with UI assertions for the pressed state.
- [x] **F22** History day navigator. `HistoryScreen` is one long capped scroll
      (`HISTORY_MAX_VISIBLE` + "more" hint). Add a bottom day bar: arrow
      buttons step one day back/forward, the centre reads the selected day (or
      `all days`) and opens the F19 date picker to teleport anywhere;
      selecting a day narrows the visible list to that local day across the
      enabled tabs via a pure day-filter helper in `domain/history`. Keep the
      add buttons and tab chips above the list.
- [x] Tests/docs: pure tests for backup name and history day filtering;
      settings/picker tests; UI tests for settings navigation, press states,
      and day stepping; refresh affected goldens; update `SPEC.md` §3.5, §3.7,
      §7.2, §8.1 and `README.md`.
- [x] Release `0.5.0`: bump `appVersionName` to `0.5.0` (`versionCode
      20000500`) **last**, once F18–F22 are on `master` — pushing the bump
      auto-tags `v0.5.0` and publishes through `release.yml`, folding in the
      already-landed but unreleased R4 (F4+F12) and R6 (F15+F16) commits. Do
      not bump early or the workflow will publish an unfinished release.

**Exit:** backup exports are timestamp-named; date fields use the picker;
settings fit without a long scroll; every pressable control responds visually;
history can be navigated by day; JVM + instrumented/golden tests green;
`v0.5.0` published with the R4/R6/R7 contents.

- Implemented decisions: freestylable TUI date picker (year ±1/±10, month
  arrows, Monday-first day grid, cancel/select, all-days for history) rather
  than Material calendar; settings menu index with one compartment per page
  and a `menu` back chip + system-back to index; press feedback is a shared
  `collectIsPressedAsState` inversion with semantics `stateDescription`
  (`idle`/`pressed`).

### R8 — Ghost calories: energy-balance residual and misreporting correction (release 0.6.0)
**Goal:** when logged intake and weight trend disagree beyond noise for long
enough to be trusted, tell the user plainly (no shaming, no medical claims)
and offer a stable, reversible "ghost calories" offset to the daily budget.
Status: todo. Ships as `0.6.0` after R7/0.5.0; coordinate F20 (settings IA) so
the new settings block lands in the new structure.

**Why this is not just adaptive TDEE (and the key epistemic limit).** An
energy-balance residual cannot distinguish "I under-reported 300 kcal/day"
from "my formula TDEE is 300 kcal/day too high" or "my NEAT/adaptive
thermogenesis lowered my burn". MacroFactor resolves this by treating the
residual as an *expenditure* estimate; the "ghost calories" framing instead
attributes it to *tracking*. Pick one ledger only — applying both an adaptive
TDEE correction *and* a ghost offset would double-count the same discrepancy.
Recommendation: keep the existing formula/Health TDEE as the baseline and
make the ghost offset a separate, visible, opt-in **tracking correction**
ledger; if the app later gains an adaptive-expenditure mode, that mode
supersedes ghost calories (documented in `SPEC.md`).

**Core estimator (pure `domain/expenditure`).** Reuse the Kalman local-linear
trend (already `σ_w = 0.35 kg`, `σ_r = 0.03 kg/day²`), the local-day meal
bucketing used by stats, and `DAILY_DELTA_PER_RATE = 7700/7` from
`domain/goal`.

For a window ending **yesterday** (today is incomplete and must never enter):
```
observed_rate = (trend_weight_end − trend_weight_start) / days      // kg/day
predicted_rate = (mean_logged_intake − tdee_model) / 7700          // kg/day
ghost_kcal_per_day = (observed_rate − predicted_rate) × 7700
```
- Positive ghost = weight is falling less / rising more than logs predict →
  likely **under-reported intake** (or overestimated expenditure) → budget cut.
- Negative ghost = weight falling more / rising less than logs predict →
  likely **over-reported intake** (or underestimated expenditure) → budget
  could rise (more conservative; under-reporting is far more common).
- Mean intake must be averaged over exactly the same days the trend slope spans
  (energy balance of two different periods is meaningless).
- Windows: 14-day and 28-day primary, optional 42-day confirmation. Data
  gates: 28d needs ≥ 21 logged meal days (75%) and ≥ 8 weigh-ins spanning
  ≥ 14 days; 14d needs ≥ 10 logged days (70%) and ≥ 5 weigh-ins; no
  unlogged gap > 3 consecutive days inside the window. Window ends yesterday.
- Uncertainty: combine Kalman endpoint/rate covariance with a water-noise floor
  (research says ±0.5 kg endpoints ≈ ±140 kcal/day over 28 days, worse over
  14) and intake uncertainty (VLM/manual logs ~±10–15%/day; systematic bias
  does not shrink with N). Notify only when `|ghost| ≥ max(100 kcal/day,
  1.5 × SE)` and only after the persistence test below.
- Stability state machine, evaluated on the weekly budget cycle: `NOISE` →
  `SUSPECTED` (one window over threshold) → `STABLE_UNDER` / `STABLE_OVER`
  (14d and 28d agree in sign and threshold, plus either 3 consecutive weekly
  evaluations agree or the two halves of the 28-day window agree within ±50%).
  Sign flips or large swings revert to `NOISE`. Report rounded (nearest 25 or
  50 kcal/day) and as a range.
- Sanity guards: `|ghost| > 40% of mean logged intake` or `> 1200 kcal/day`,
  or an impossible implied expenditure, is a **data-quality** flag (unlogged
  days, bad weigh-in), not a ghost-calorie suggestion. First evaluation
  requires ≥ 14 days of history and is skipped right after starting a new
  deficit (early water/glycogen loss and mixed-tissue energy density of
  6000–6500 kcal/kg otherwise mimic over-reporting; sustained deficits can
  lower TEE ~10–15% via adaptive thermogenesis, mimicking under-reporting).

**Settings / budget mechanics (F24).** Additive settings JSON block with safe
legacy defaults (follow the R3 `features` precedent; `SETTINGS_VERSION` stays
1, backup v1 round-trips):
```
"ghost_calories": {
  "mode": "suggest",          // off | suggest | apply (absent → suggest)
  "offset_kcal_per_day": 0,   // signed; + ghost = cut, − ghost = raise
  "applied_at": null,         // ISO local date/week of acceptance
  "dismissed_until": null     // ISO local date for snoozing notices
}
```
- Effective budget = baseline budget (including weekly lock) − ghost offset,
  re-checked against the existing safety clamps (`min_safe_budget =
  max(floor, 0.75 × TDEE)`, floors 1200 F / 1500 M). If the clamp binds, cap
  the offset and show why; never silently breach the floor. Show the correction
  as an explicit line in the budget breakdown ("tracking correction −250
  kcal/day"), while stored meals/budget records stay exact and exports untouched.
- Detection/notification on by default when calories + weighing are enabled
  and the trend is `READY`; applying an offset is always explicit user opt-in.
  Accepting mid-week recomputes that week's lock (record `applied_at`);
  re-evaluation happens on the weekly cycle. If the stable estimate later
  drifts (> 50 kcal/day) or disappears for 2 consecutive weeks, prompt to
  update/remove rather than silently changing the target.

**Notification and UI (F24, F26).** Neutral, non-shaming TUI copy (monochrome,
no emoji/icon packs), e.g. "weight trend is ~300 kcal/day slower than your
logs predict — possible unlogged snacks, or your burn estimate running high."
Show estimate as a range with sample size ("21 logged days, 9 weigh-ins") and
actions: `apply correction (−250 kcal/day)`, `not now`, `turn off`. Provide
a compact card in the Stats/insights area and a one-time inline notice when a
state becomes `STABLE_*` (final placement to confirm; F13 dashboard height is
deferred, so avoid permanently growing the dashboard). Respect feature
toggles and stale-trend status. Never label the user deceptive; include the
alternative hypothesis and, when Health active calories are available, note
that the logging hypothesis is strengthened. Add a clear "not a medical
assessment" note.

**Confounders and health conditions (F25).** Both the estimator and the UI
must treat these as plausible mimics of misreporting:
- Fluid/glycogen: sodium load, carbohydrate refeeds (3–4 g water per g
  glycogen), creatine loading, DOMS/new exercise, menstrual cycle (luteal
  water retention ~0.5–2 kg, up to 1–3 kg), illness/inflammation, alcohol,
  sleep debt, gut contents, travel/heat, hydration; total body water swings
  ±5% daily; ~84% of 2-week weight variance in free-living adults is fat-free
  mass/water, not fat.
- Metabolic/medical: hypothyroidism, Cushing's, PCOS/insulin resistance,
  diabetes/insulin therapy, edema from cardiac/renal/hepatic disease,
  malabsorption (celiac, IBD, bariatric surgery), pregnancy/lactation,
  menopause, GLP-1 or other medication changes, adaptive thermogenesis
  (~10–15% TEE reduction in sustained loss), spontaneous NEAT drops.
- Logging artefacts: forgotten snacks/drinks/oils/sauces, portion/unit and
  food-database errors, VLM estimate error (±20–30%/entry), weekend/holiday
  drift, skipped or partial days, changing logging accuracy.
Guardrails: require ≥ 2 weeks persistence and multi-window agreement; prefer
slow step-change detection over single weigh-in reactions (Kalman outlier gate
already rejects one-off jumps, and a water step should not be flagged);
show a confounder checklist near the notice and advise waiting 1–2 weeks and
rechecking logging before applying; allow a weigh-in to be marked "atypical"
(see open decision on storage) and exclude/under-weight flagged days in
residual windows while keeping them in history/trend; optional cycle-phase
awareness (scope decision). No diagnostic logic, ever.

**Research synthesis (sources consulted).**
- Adaptive expenditure: MacroFactor expenditure V3 (stability/responsiveness
trade-off, 3500 kcal/lb ≈ 78% fat/22% lean assumption, prediction-error
updates, step-informed modifiers, ~4× target-rate initial-bias correction,
~10–15% adaptive thermogenesis after loss) — https://macrofactor.com/expenditure-v3/ ,
https://macrofactor.com/algorithm-accuracy/ ,
https://macrofactor.com/expenditure-modifiers/ ,
https://help.macrofactorapp.com/en/articles/26-how-should-i-interpret-changes-to-my-energy-expenditure .
- Practical guards: Macros-Calculator PR #17 (window ends yesterday; mean
intake over fitted days; clamp measured TDEE around BMR; gates ~10 weigh-ins,
14-day span, 70% logged) — https://github.com/Abdulla1x/Macros-Calculator/pull/17 ;
MacroWeb (multi-window 10–42 days weighted by logging completeness, Kalman +
RTS smoother, blend to Mifflin until ~18 logged days/9 weigh-ins, wait 2 weeks
on water shifts) — https://github.com/cghuisunshine/macrofactor .
- Rolling-bias calibration: garmin-mcp-gt issue #24 (28-day window, 21 logged
days/8 weigh-ins, bias = (actual − predicted) × 7700/days, water noise ≈
±140 kcal/day, round to nearest 50, test tolerance ±50 noise-free / ±150 with
±0.5 kg noise) — https://github.com/JamesWoolfenden/garmin-mcp-gt/issues/24 .
- Misreporting screening: Goldberg cut-off (1.35 × BMR) / Black / McCrory and
the DLW-derived TEE prediction equation (Nature Food 2025; reported intake
vs TEE; under-reporting 20–70% vs over-reporting 2–10%) —
https://link.springer.com/article/10.1038/s43016-024-01089-5 .
- Physiology: Hall energy-balance model (fat/lean partitioning, glycogen and
extracellular-fluid/sodium compartments, adaptive thermogenesis β_AT ≈ 0.14,
τ_AT ≈ 14 days) — https://journals.physiology.org/doi/10.1152/ajpendo.00559.2009 ;
2-week free-living weight variance mostly water/FFM —
https://physoc.onlinelibrary.wiley.com/doi/full/10.14814/phy2.13336 .
- Prior art concept: Kalman-filter data correction for intake/expenditure
streams with root-cause likelihoods and user confirmation (US10585739 /
US11119842).

- [ ] **F23** Pure `domain/expenditure` estimator: windowed energy-balance
      residual, data gates, uncertainty, stability state machine, sanity
      clamp, fixed-`now` and fixed-offset tests. Synthetic vectors: true
      burn 2400, logged 2000, true intake 2300 (+300 ghost) recovers +300
      ±50 noise-free and ±150 with ±0.5 kg daily noise; no data → null;
      water step-change → `NOISE`; over-reporting direction; gate/window
      boundary cases (today partial day excluded, gaps, first-14-days rule).
- [ ] **F24** Settings block, store/settings-JSON legacy defaults and backup
      round-trip tests, budget integration with safety clamp capping and
      explicit correction line, weekly-lock interaction on accept, state
      machine persisted/recomputed, opt-in/dismiss/re-evaluate actions.
- [ ] **F25** Confounder guardrails: step-change/water guards, confounder
      checklist copy, alternative-hypothesis wording, atypical-day handling
      (storage decision below), optional cycle scope, non-medical disclaimer.
- [ ] **F26** Notification UI (Stats card + one-time dashboard notice), budget
      breakdown line, settings controls (off/suggest/apply, remove offset),
      UI tests for actions/state wording, refreshed goldens; update `SPEC.md`
      (§4.x energy-balance/ghost algorithm, §7 budget breakdown + notice,
      §3.2/§3.8), `VERSIONING.md` if settings shape notes change, `README.md`,
      `PROGRESS.md`.
- [ ] Release `0.6.0`: bump `appVersionName` to `0.6.0` (`versionCode
      20000600`) last, after R7/0.5.0 and R8 are on `master`.

**Exit:** with reliable synthetic/long-run data the app detects a stable
under- or over-reporting residual, explains it neutrally with its uncertainty
and confounders, and offers a reversible ghost-calorie offset that visibly
adjusts the budget without breaching safety clamps or mutating records; water
step-changes and sparse logging do not trigger suggestions; JVM +
instrumented/golden tests green; `v0.6.0` published.

### R9 — Intake safety, nutrition flags, and energy-source choice (release 0.7.0)
**Goal:** protect against dangerously low reported intake and make the energy
calculator honest about what it is using. Status: todo. Ships as `0.7.0`
after R8/0.6.0 (can start independent pieces earlier if R8 slips).

- [ ] **F27** Severe under-eating warning (display only). Detect when logged
      intake over completed local days is severely low, distinct from planned
      fasting or an incomplete log:
      - Signals: a single fully-logged day below the existing intake floor
        (1200 kcal F / 1500 kcal M) with a stronger tier when sustained over
        3+ days or below ~50% of BMR/TDEE; rolling 3–7 day average below the
        floor or far below BMR. Reuse `intakeFloorKcal` and BMR from
        `domain/energy`; pure helper in a new `domain/safety` (or `domain/stats`)
        with fixed `now` + offset tests.
      - Must not false-alarm on: today (partial), days with no meal entries
        (missing log ≠ zero intake), planned/extended fasting days when the
        fasting feature is on, or very low user budgets prescribed by the app's
        own clamp. Distinguish "no log" from "logged very little".
      - UI: neutral, non-shaming, monochrome notice on dashboard/stats with
        logged days and sample count, links to adjust goals/settings and to
        the F31 Knowledge entry (or safety copy); dismiss/snooze with cooldown,
        no blocking of logging, never auto-raise the budget. Avoid any
        eating-disorder-shaming wording; include a "not medical advice, talk to
        a clinician if this is unintentional or persistent" line. Respect
        `features.calories`.
      - Settings/state: snooze date or dismissed state stored additively
        (legacy-safe defaults); pure thresholds documented in `SPEC.md`.
- [ ] **F28** Nutrition analysis (scope deferred). Intent only: flag
      excessive nutrient intake (e.g. sodium) from logged meals in a neutral,
      estimate-aware way. Do not pre-design here — nutrient list, thresholds,
      data model, confidence labelling, and UI are all to be decided in a
      later scoping pass before implementation.
- [ ] **F29** Health Connect active-calorie TDEE mode switch + correctness.
      Current behaviour: `profile.healthConnect` plus any available active
      calories silently switches `profileTdee` to `BMR + rolling active kcal`
      (14-day mean, else 7-day median, else multiplier fallback), ignoring the
      activity-level multiplier whenever data exists. Problems: the two models
      are not equivalent — multiplier TDEE already includes activity + TEF
      (and approximate NEAT), while Health Connect "active calories"
      typically excludes BMR and often TEF, may miss non-wear time, and
      wearables overestimate; BMR + active can therefore under- or
      over-shoot, and the source can flip week to week. Also
      `health.read_active_calories` exists but the active-calorie method is
      not a user-visible choice. Add an additive `energy_source` setting
      (`multiplier` default | `health_connect_active`, absent → current
      behaviour or multiplier — decide), show the active source + coverage
      (days with data / 14) in the UI, require sufficient coverage before
      switching, handle TEF (~10% of intake or ×1.1 factor — decide), define
      fallback policy (stay on multiplier until coverage good; never silently
      swap mid-week lock), preview budget impact, and add pure tests for both
      sources, sparse data, TEF composition, and settings/backup round-trips.
      Keep `factors` explicit in copy: "activity level" vs "watch active
      calories".
- [ ] Tests/docs: pure safety/source tests, UI tests for warning tiers and
      source display, refresh goldens, update `SPEC.md` §3.2/§4.1/§4.3/§7,
      `VERSIONING.md` if settings schema changes, `PROGRESS.md`. Release
      `0.7.0` (`versionCode 20000700`) last (F28 not required for this
      release unless scoped by then).

**Exit:** severely low logged intake triggers a calm, accurate warning that
spares planned fasts/missing logs; the energy source is an explicit, visible
switch with sane composition/fallback; F28 remains a deferred placeholder.

### R10 — Scheduled backups and VLM photo picker (release 0.8.0)
**Goal:** make backups a routine that does not depend on remembering to export,
and match the standard Android image-picking experience for VLM meals. Status:
todo. Ships as `0.8.0` after R9/0.7.0 (independent of R8/R9, so F34 may be
pulled into an earlier release if desired); F33 is the larger platform piece
and F34 is small and self-contained.

- [ ] **F33** Scheduled/automatic backups. Keep backup format v1 and manual
      export/restore untouched; add an opt-in schedule writing timestamped
      `hs-*.json` backups to a destination chosen once by the user:
      - Destination: prefer SAF persisted tree access
        (`ACTION_OPEN_DOCUMENT_TREE` + `takePersistableUriPermission`) so any
        local folder and any `DocumentsProvider` cloud (Google Drive,
        Nextcloud, OneDrive, Proton Drive, etc.) works without in-app
        accounts/OAuth and keeps the local-only stance. An explicit Google
        Drive REST API option (sign-in, `appDataFolder` or chosen folder) is a
        decision to confirm below — if chosen it must stay opt-in, revocable,
        and store only the minimum account metadata locally.
      - Scheduling: `WorkManager` periodic work (daily/weekly, configurable;
        note its ≥15-minute minimum interval) with battery-not-low and,
        for cloud destinations, unmetered-network constraints, backoff/retry,
        catch-up after missed runs, reboot-safe, and a manual “back up now”.
      - Retention: keep the newest N backups (e.g. 7/14/30) and prune only
        files matching the generated `hs-*.json` pattern inside the chosen
        destination; never touch unrelated files. Touch nothing if retention
        is off. Surface last-backup time + result (success/failure reason)
        in Settings → Data, and a non-intrusive failure notification.
      - Settings JSON: additive `backup` block (`enabled`, `frequency`,
        `destination_uri`, `retention_count`, `last_backup_at`, `last_error`)
        with safe legacy defaults (absent → manual-only); destination URI and
        permission loss must degrade to “manual export” with a clear status,
        never crash. Backup body/version unchanged and existing restore paths
        unchanged. Privacy note: backups contain health/profile data in plain
        JSON — confirm whether to add optional password encryption (open
        decision).
      - Pure helpers for filename selection/pruning/scheduling decisions in
        `domain/`/`platform/` with fixed-`now` tests; scheduler abstraction so
        platform code needs no Android test runner; settings store/JSON/backup
        round-trip tests; UI test for enabling/configuring the schedule and
        the status readout. Backup controls live in the F20 settings structure
        shipped in R7.
- [ ] **F34** VLM image picker. `AndroidPlatformUi.pickImage` currently launches
      `ActivityResultContracts.OpenDocument()` with `arrayOf("image/*")` — the
      SAF document browser, not the photo picker. Replace it with
      `ActivityResultContracts.PickVisualMedia` (`ImageOnly`) so the sheet
      opens Android’s photo picker bottom sheet showing recent photos (and,
      where the system provides it, a camera tile), backported through Google
      Play services on API 26–32 when present (`isPhotoPickerAvailable`) and
      falling back to `OpenDocument` otherwise. If the picker has no camera
      entry on a device, add a separate “take a photo” action via
      `ActivityResultContracts.TakePicture()` + a `FileProvider` cache URI
      (no `CAMERA` permission needed when delegating to the system camera).
      Copy/cache the chosen image the same way the current picker result is
      consumed so VLM analysis is unchanged; handle cancel, config change, and
      no-image-picker devices. Keep the description field and the existing
      change-image affordance. Tests: platform contract/result tests and a UI
      test for picking/cancelling; update `SPEC.md` VLM sheet section.
- [ ] Tests/docs: F34 picker tests and F33 retention/scheduling/settings
      tests; refresh any affected goldens; update `SPEC.md` §3.5/§3.7/§6 and
      the VLM section, `VERSIONING.md` (settings shape note; backup v1 stays
      unchanged), `README.md`, `PROGRESS.md`.
- [ ] Release `0.8.0`: bump `appVersionName` to `0.8.0` (`versionCode
      20000800`) last, after F33/F34 land on `master`.

**Exit:** the VLM image flow opens the standard Android photo picker (recent /
photo / camera where available); users can enable periodic backups to a local
or cloud folder, retain a rolling set, see last-backup status, and restore those
files with the existing restore flow; JVM + instrumented/golden tests green;
`v0.8.0` published.

### R11 — Calculation model review (scope deferred, no fixed release)
**Goal:** later, review whether more modern/better calculation algorithms are
worth adopting. Status: todo (details deferred).

- [ ] **F30** Review options for modern/better calculation algorithms (BMR/
      TDEE, weight trend, energy density, adaptive expenditure, etc.) and
      decide whether/what to adopt. Approach, comparison criteria,
      deliverables, and any follow-up implementation are to be defined when
      this item is picked up.

**Exit:** a scoping note exists; implementation details remain deferred until
then.

### R12 — Knowledge section (scope deferred, no fixed release)
**Goal:** later, add an in-app Knowledge section with a small bank of simple
articles on key nutrition concepts (e.g. IF), sourced from peer-reviewed and
internally vetted studies with quotes/citations. Status: todo (details
deferred).

- [ ] **F31** Knowledge section. Editorial policy, source-vetting rules,
      article list, storage format, UI, and update process are all to be
      designed later; only the intent is recorded now.

**Exit:** the feature is scoped and designed before implementation begins.

### R13 — Hydration tracking (scope deferred, no fixed release)
**Goal:** later, consider hydration tracking as a potential part of the app.
Status: todo (details deferred).

- [ ] **F32** Hydration tracking. Scope, data model, UI, and interaction with
      existing features (nutrition, weight/water-weight, reminders) are to be
      decided later; only the intent is recorded now.

**Exit:** the feature is scoped and designed before implementation begins.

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
7. **R8** ships 0.6.0 after R7: F23's pure estimator is independent and can be
   built/tested first; F24 depends on the F20 settings structure and existing
   budget/weekly-lock code; F25 needs the F23 state machine; F26 last. Decide
   the ledger/double-counting policy before writing the estimator.
8. **R9** ships 0.7.0 after R8: F27 (under-eating warning) and F29 (energy
   source switch) are independent of F23 and can land early; F28 is a deferred
   placeholder whose details are to be scoped later. F29 overlaps with R8's
   residual attribution (which TDEE is the baseline) — settle the
   energy-source policy before F23/F24 tuning.
9. **R10** ships 0.8.0 after R9: F34 (photo picker) is independent and can
   land first; F33 (scheduled backups) depends on the F18 timestamped backup
   names (R7) for retention pruning and on the F20 settings structure from R7
   for its controls.
10. **R11** is a deferred-scope review item; pick it up before committing to
    any calculation changes.
11. **R12** Knowledge section is independent of the energy/calc work; details
    (editorial policy, content, format, UI) are deferred to a later scoping
    pass.
12. **R13** hydration tracking is a deferred-scope placeholder; scope it only
    when/if prioritised.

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
- **F23/F24 attribution and double counting:** confirm the recommendation —
  ghost calories are a separate opt-in *tracking correction* line on top of the
  existing formula/Health TDEE, not an adaptive-TDEE replacement, and the two
  corrections never apply simultaneously. Also confirm neutral dual-hypothesis
  wording ("possible under-reporting, or burn estimate running high") versus
  asserting misreporting, and whether over-reporting suggestions should be
  opt-in-only like under-reporting (recommended: yes, both explicit).
- **F23 thresholds and windows:** proposed 14d + 28d windows (optional 42d),
  gates ≥21 logged days + ≥8 weigh-ins for 28d and ≥10 + ≥5 for 14d, notify
  at `|ghost| ≥ max(100 kcal/day, 1.5 × SE)`, 2–3 week persistence, round to
  25 vs 50 kcal/day, sanity caps 40% of intake / 1200 kcal/day. Confirm or
  loosen after testing on real data; also confirm the first-14-days and
  new-deficit skip rule.
- **F24 offset lifecycle:** whether accepting an offset applies it mid-week to
  the current week's lock or starts the next week; how drift is handled
  (prompt vs auto-suspend vs decay); whether the offset is capped at 25% of
  TDEE or simply clamped by the existing safety floor; whether History/Stats
  show the effective budget line or only dashboard/settings.
- **F25 atypical weigh-ins and cycle tracking:** storing a per-weigh-in
  "atypical" flag needs either a DB schema change (`SCHEMA_VERSION` bump +
  migration, e.g. new column/table) or a settings-side list of flagged dates;
  decide which, or ship MVP without flags and infer outliers purely from the
  Kalman gate/step detection. Decide whether cycle-phase awareness is a
  manual date flag, a small cycle log, or out of scope for R8.
- **F26 notice placement:** Stats/insights card plus one-time inline dashboard
  notice (recommended) vs settings-only or dashboard banner; confirm copy and
  whether the notice is dismissible only with an explicit "not now" snooze
  until the next weekly evaluation.
- **F27 under-eating warning thresholds and copy:** confirm tiers (single
  day below 1200/1500 vs sustained 3+ days vs <50% BMR/TDEE), whether the
  warning shows numbers or only guidance, how planned fast days and
  unlogged days are classified, snooze/cooldown length, and exact non-medical
  wording incl. support/clinician note.
- **F28 nutrition analysis:** deferred — open questions to be defined in a
  later scoping pass.
- **F29 energy-source switch:** default method (`multiplier` vs keep current
  auto Health Connect behaviour), setting key shape (`energy_source`), TEF
  handling (×1.1 factor vs +10% intake vs none), minimum coverage before
  switching (e.g. ≥7/14 days), fallback policy on lost/short data, and
  whether the activity-level field stays visible/greyed when Health Connect
  active calories are selected.
- **F30 calculation review:** deferred — scope, criteria, and deliverables
  to be defined later.
- **F31 Knowledge section:** deferred — editorial policy, source rules,
  content, storage, and UI to be decided later.
- **F32 hydration tracking:** deferred — scope, data model, UI, and feature
  interactions to be defined in a later scoping pass.
- **F33 backup destinations and scheduling:** confirm destination strategy —
  SAF persisted tree only (covers local + Drive/Nextcloud/OneDrive without
  accounts/OAuth) vs an explicit Google Drive REST API integration with
  sign-in (breaks the no-accounts/local-only stance; needs scopes, token
  storage, and a revocation story). Confirm backup cadence and constraints
  (daily/weekly; unmetered-only for cloud; battery-not-low), retention count
  and pruning scope (delete only generated `hs-*.json`), whether Zero exports
  are included, whether to offer optional password encryption given backups
  contain health data, and what happens on permission loss/
  uninstalled-cloud-app (status + manual fallback).
- **F34 VLM photo picker details:** confirm using Android Photo Picker
  (`PickVisualMedia`) plus a separate “take a photo” action
  (`TakePicture` + FileProvider) vs relying on the picker’s built-in camera
  tile where present; whether one combined dialog (“choose picture / take a
  photo / cancel”) or two separate buttons is clearest; how the picked image is
  stored/persisted for the estimate call (cache copy vs URI); and fallback copy
  when no photo picker is available (Google Play services backport missing).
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
