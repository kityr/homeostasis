# Homeostasis Native — post-cutover roadmap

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

### 5. Insights and dashboard composition
- **F4** — More statistics for data nerds: quantiles, trends, etc. for fasts
  and meals.
- **F12** — Track a streak on the main page.
- **F13** — Main page is slightly too long to fit without scrolling; either
  make it fit or make the scroll justified (e.g. with a new section such as
  streak).

### 6. Correctness and trust
- **F11** — Deleting old weight measurements removed them from history but not
  from the trend. Audit for similar stale-derived-view bugs.
- **F14** — Round calories *up* within 100 kcal to keep numbers round and
  absorb estimation error in the safer direction.

### 7. Release engineering and versioning
- **F6** — Add a GitHub remote, CI, and a build workflow/action.
- **F10** — Set up versioning.

## Milestones

### R1 — Trustworthy baseline (CI + bug audit)
**Goal:** make regressions visible before touching behaviour.

- [ ] **F11** Weight deletion vs trend: reproduce, add a failing domain/store
      test, fix. Expected suspect area: derived views recomputed from stale
      cached samples or missing invalidation after `deleteWeight`/`reloadData`.
- [ ] **F11b** Audit all derived views (dashboard weight trend, calorie
      budget/trend, history derived fasts, stats charts) for the same class of
      bug: create a shared “derived data depends only on current records”
      regression test per view; verify edit, delete, backup restore, and Zero
      import all invalidate/recompute identically.
- [ ] **F10** Define and implement versioning: app `versionName`/`versionCode`
      policy (release starts at current `0.2.0` / `20000001` scheme),
      settings JSON version, backup version (currently v1), DB schema version,
      and an About/footer readout of app version. Keep upgrade compatibility
      rules from `AGENT.md`.
- [ ] **F6** Add GitHub remote, `.github/workflows/ci.yml`: JVM unit tests,
      debug assemble, lint. Decide whether instrumented tests run on an
      emulator in CI or stay local/device-only. Keep `homeostasis-box` paths
      out of CI.
- [ ] Update `AGENTS.md`/`PROGRESS.md` after landing.

**Exit:** CI green on a clean checkout; regression tests fail on the old
weight-delete bug and pass on the fix.

### R2 — Quick UX and wording polish
**Goal:** low-risk wins that do not change data shape.

- [ ] **F3** Rename “AI” → “VLM Analysis” consistently across dashboard sheet
      labels, settings card/test button, error text, tests, and `SPEC.md`
      wording notes. Keep settings JSON/wire field names unchanged.
- [ ] **F2** Remove `AiEstimateField.IMAGE_PATH` from the VLM sheet; replace
      with (or defer to) the existing image picker path. No hand-typed paths.
      Keep text-only estimates working.
- [ ] **F1** Reorganize settings into compartments: profile first, then
      health/goal/units/fasting/VLM, data last. Keep focus order/tags stable
      enough for UI tests or update them.
- [ ] **F7** Floating save action: pinned bottom bar/button on settings,
      visible while scrolling; keep cancel reachable; respect IME/insets.
- [ ] **F14** Calorie rounding-up policy: specify exact rule (display vs
      stored/budget math) and apply via a pure domain helper with boundary
      tests (0, 100, 101 kcal; weekly tracker/remaining interactions). Keep
      backup/wire values unchanged unless spec says otherwise.
- [ ] Refresh/expand screenshot goldens affected by layout changes.

**Exit:** UI goldens updated; domain tests cover rounding boundaries; no
schema/backup changes.

### R3 — Feature toggles, onboarding, and reset (data-aware)
**Goal:** let the app be shaped to the user without losing data.

- [ ] **F5** Add feature toggles (fasting, weighing, calorie counting) to
      settings with a persisted settings-JSON shape (backward compatible
      defaults: all enabled). Decide which subsystems are fully hideable vs
      merely de-emphasized: dashboard cards, log buttons/sheets,
      history tabs/items, stats sections, health sync, onboarding, and AI
      entry points must all respect the toggle. Existing data is retained and
      hidden, never deleted automatically. Without calories, budget/energy
      outputs must degrade cleanly; without fasting, fasting-mode fields are
      hidden; without weighing, weight-trend/health write-back is hidden.
- [ ] **F8** Data reset: guarded destructive action under the Data compartment
      with typed/confirmed acknowledgement, clears DB records + settings (or
      offers “records only”), then resets in-memory state and onboarding flag.
      Add store tests and a confirmation UI test.
- [ ] **F1/F9** Onboarding flow: profile → active elements → fasting mode
      (meal log vs classic) → optional restore backup (JSON/Zero). Resolve
      ordering: restoring a backup can populate profile/settings, so either
      run restore first and prefill the rest, or confirm overwrite. Persist an
      `onboarding_complete` flag (settings JSON default true for upgrades so
      existing users are not shown onboarding).
- [ ] Add domain/store tests for toggle defaults, reset, onboarding flag, and
      backup round-trip of the new settings fields.
- [ ] Update `SPEC.md` (settings/onboarding semantics), `PLAN.md`/`PROGRESS.md`.

**Exit:** fresh install can onboard end-to-end; all three subsystems can be
disabled independently; reset is confirm-gated and tested.

### R4 — Insights and dashboard composition
**Goal:** reward data-focused users without cluttering the home screen.

- [ ] **F4** Add nerd statistics:
      - Fasting: streak, longest, quantiles (p25/p50/p75), mean/median,
        distribution by weekday or month, trend over time.
      - Meals/calories: intake quantiles, rolling average/trend, weekly
        adherence, day-of-week patterns.
      Implement aggregations in pure `domain/stats` with fixed-`now` tests;
      render as compact segments/cards in `StatsScreen`, respecting feature
      toggles.
- [ ] **F12** Add a streak metric (likely logging/fasting/adherence streak —
      define exact rule, timezone-safe via captured offsets, grace/backfill
      behavior) and show it on the dashboard and stats.
- [ ] **F13** Dashboard height pass: target fitting the primary actions on a
      typical Pixel 7 screen without scroll, or, if the content genuinely
      deserves scrolling, make the scroll justified (e.g. streak summary,
      compact card layout, collapsible chart; respect feature toggles). Check
      with/without health and chart sections, and in both units.
- [ ] Update screenshot goldens and UI tests.

**Exit:** streak rule documented/tested; stats have quantile + trend tests;
dashboard layout verified on target device/screenshot.

### R5 — Release hardening
- [ ] Versioned release tag + signed build notes; verify upgrade from current
      device data and from C-shaped DB still holds.
- [ ] Full JVM + instrumented + lint + minified release verification.
- [ ] Update `README.md`, `MIGRATION.md`, `PROGRESS.md`; close roadmap items.

**Exit:** a tagged release with green CI and documented release/versioning
procedure.

## Dependencies and suggested order

1. **R1** first: CI and the weight-delete regression make every later change
   safe; versioning sets the release frame.
2. **R2** can run in parallel with R1 UI-wise (wording/rounding are isolated).
3. **R3** before **R4**: feature toggles change what stats/dashboard should
   compose; onboarding should expose the toggles.
4. **R4** then **R5**.

## Decisions to confirm before/while building

- **F5 toggles:** hide-only vs also disable related health permissions/AI
  actions; what happens to an active fast or goals when fasting/weight is
  disabled.
- **F7/F1:** exact compartment order and whether settings are auto-applied or
  remain explicit-save with a floating save bar.
- **F9 ordering:** profile-first vs restore-backup-first; whether onboarding
  can be skipped and revisited from settings.
- **F14:** whether rounding applies to the displayed daily intake, the budget
  target, meal estimates only, or all of them; unit tests must lock the rule.
- **F11 audit scope:** whether stale derived views also affect backup/Zero
  import and Health Connect merge paths.
- **F6 CI:** GitHub-hosted runner only, or self-hosted; instrumented tests in
  CI vs device script only.
