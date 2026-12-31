# Homeostasis — Product & Design Specification

Stack-agnostic specification of the **Homeostasis** intermittent-fasting,
calorie-budget, and weight-tracking app. It describes *what* the app does,
*how* it computes things, and *how* it looks and behaves — without prescribing
language, UI toolkit, database, or platform APIs. Use it to re-implement the
same product in another stack.

Platform context: mobile-first (Android primary, Linux desktop for development),
offline-first, single-user, local data only.

---

## 1. Product overview

Homeostasis is a minimal, monochrome, dark-only personal tracker combining:

1. **Intermittent fasting** (manual timer *or* automatic from meal logging)
2. **Calorie budgeting** based on a personal weight goal and energy needs
3. **Weight trending** with statistical smoothing, goal ETA, and a chart

Everything lives on one scrollable dashboard of three cards — **fasting**,
**calories**, **weight** — with entry sheets and (planned) drill-in
settings/history/statistics screens.

Design language: "coder" minimal — ivory on dark grey, monospace typography,
tabular numerals, high readability, no decoration, no colour hue except semantic
warnings if needed.

---

## 2. Core principles

- **Timestamp-driven, never tick-driven.** All timers, gaps, and stale states
  are recomputed from stored timestamps against the wall clock, so
  backgrounding, killing, or suspension cannot drift state.
- **Local-day stability.** Every record stores an instant plus the local UTC
  offset at creation time, so day bucketing stays stable across travel and DST.
  "Today" and week boundaries use the *current* device offset.
- **Deterministic domain logic.** All calculations take `now` and settings
  explicitly; no hidden clock reads. Same input → same output (testable,
  screenshot-able without a device).
- **Calories and budget are fixed for the whole ISO week.** The daily budget
  never shifts mid-week; a new budget is computed on Monday (device local).
- **Manual fallback everywhere.** Every derived value can be corrected by
  entering/backfilling a record with a past timestamp.
- **Local-only.** No accounts, no cloud sync; API key for optional AI feature
  stored locally only. Backup/restore via file export.

---

## 3. Feature list

### 3.1 Fasting engine

Two modes, chosen in settings:

**Classic**
- Manual start/stop fast timer.
- Presets: 12 / 14 / 16 / 18 / 20 / 24 h + custom duration.
- While active: elapsed time (h:m:s), target, remaining (or overtime),
  progress bar (0–1 of target).
- Idle: time since last completed fast (or "no fasts yet").
- Only manual/imported fasts participate in the timer.

**Meal-log**
- No start/stop; logging a meal closes the gap.
- Live gap from the end of the last eating occasion to now.
- Shows elapsed h:m:s, progress toward target, and status:
  - below fast threshold: `since last meal · fast in <remaining to threshold>`
  - at/above threshold, before target: `fasting · <remaining to target> left`
  - past target: `fast · target reached`
- No meals yet: `00:00:00`, `no meals logged yet`.

**Shared rules**
- Meals within 30 minutes of the previous meal are merged into one **eating
  occasion** (chained: 12:00, 12:20, 12:40 is one occasion).
- Gaps are computed between consecutive occasions across any number of days,
  plus the ongoing gap from the last occasion to `now`. Future meals are ignored.
- A gap is a **fast** when duration ≥ threshold (default 12 h; configurable).
- Gaps below threshold are not fasts and don't appear in history.
- A gap is **owned** by the local day it starts. If a day has several
  qualifying gaps, the day's fast is the largest one.
- No upper cap on fast length; forgotten logging is fixed by backfilling meals
  or a manual fast with a past timestamp.
- Derived fasts (from meal-log gaps) are computed, never stored; only manual
  and imported fasts are stored.

### 3.2 Calorie budget & weekly tracker

- Per-day budget derived from goal + energy expenditure.
- Today card: intake vs budget, progress bar, weekly tracker (weekly budget −
  week intake), days left in the week.
- **Weekly budget is locked to Mon–Sun (device-local ISO week).** The locked
  daily budget persists across app restarts; the next Monday recomputes from
  current trend weight, profile, goal.
- Overshoot is allowed: weekly tracker shows remaining/overshoot so a social
  event followed by a lighter day still meets the weekly goal. Each day shows
  intake vs the same daily budget. No rollover into the next week.
- "No rollover" rule: an over/under day does not change future daily budgets.

### 3.3 Weight trend & goal

- Log weigh-ins (kg or lb depending on units; stored internally in kg).
- Smoothed trend weight and rate (kg/week), ±1σ uncertainty band.
- Damped extrapolation for forecasting; ETA to target; comparison of forecast
  against the straight planned line from current trend weight to target date.
- Chart: trend line, ±1σ band fill, straight goal line; raw points in
  statistics view (planned).
- Status states: `insufficient data` (< 2 points), `stale` (newest point > 7
  days old), `ready`.
- Goal model: target weight + either weekly rate *or* target date as the
  authoritative basis; the other value is derived and displayed.

### 3.4 Meal logging

- Fields: calories (required, integer 1–20000), description (optional, max 200
  chars), protein / carbs / fat / fiber (grams, optional number 0–1000), sugar
  (grams, optional number 0–1000).
- Source: manual or AI-estimated.
- Entry sheet prefilled by AI result stays editable; nothing auto-saves.

### 3.5 Data import / export

- **Zero export adapter**: import from / export to the Zero fasting app's zip
  format. Details in §6.2.
- **JSON backup**: full backup with `format: homeostasis-backup`, version 1;
  merge-import (dedupe) and restore/replace (preserves IDs). Export suggests a
  short timestamped filename `hs-<YYMMDD>-<HHMM>.json` (e.g.
  `hs-301226-1000.json`) derived from the captured local time at export;
  `homeostasis-backup.json` stays the read/picker fallback name. The backup
  JSON body and version are unchanged.
- Dedupe rules for import merges in §6.3.

### 3.6 VLM analysis for meals (planned)

- OpenAI-compatible chat-completions endpoint, configurable base URL, API key,
  model.
- Text and/or picked image input (image downscaled to ≤ 1024 px JPEG before
  sending; no typed image-path field). The description field is multi-line
  (3–6 visible lines, newlines preserved) so elaborate meal descriptions fit.
- Strict JSON response schema, lenient parse (fenced/embedded JSON accepted).
- Result prefills an editable meal form; never auto-saved. Explicit offline /
  error states.

### 3.7 Settings (planned UI)

- Features: enable/disable fasting, weighing, and calorie counting
  independently (all default on). Disabled subsystems hide their dashboard
  cards, entry actions/sheets, history tabs/items, stats sections, settings
  compartments, health reads/write-back, and VLM entry points; stored records
  are retained, never deleted. With calories disabled, fasting falls back to
  classic mode and meal-derived fasts are hidden; with weighing disabled,
  weight trend/goal/health weight sync are hidden and missing budget copy asks
  to enable weighing.
- Settings use a menu index of compartments (profile, features, health, goal,
  units, calories, fasting, VLM Analysis, data) with one compartment per page
  and back/menu navigation; the explicit-save draft semantics and pinned
  cancel/save bar stay available on every page. Disabled features hide their
  compartments from the index.
- Date fields (birth date and target date) use a TUI-styled date picker sheet
  (year ±1 / ±10, month prev/next, Monday-first day grid, cancel/select)
  writing the same ISO `YYYY-MM-DD` value into the draft; they are not
  free-typed. Birth-date bounds (no future date, age ≤ 150) are unchanged.
- Profile: birth date, sex, height, activity level, health-platform toggle.
- Goal: target weight, rate or date (basis selectable), BMI-based weight
  presets (18.5 / 22 / 24.9), healthy weight range display.
- Units: metric (kg/cm) or imperial (lb/in) — display only, internal metric.
- Calories: calorie rounding preference — exact or round daily intake up to
  the next 100 kcal (default on).
- Fasting: mode (classic / meal-log), target duration, threshold duration,
  preset picker (12/14/16/18/20/24 h + custom) — lives here, not on the card.
- VLM Analysis configuration + test button.
- Data: import/export Zero and JSON backup; guarded data reset under the
  Data compartment with scope choice (`records only` or `everything`) and typed
  `RESET` confirmation. Records-only clears meals/weights/fasts/moods and keeps
  settings; everything also clears settings and restarts onboarding.
- Profile sits at the top of the index; Data sits at the very bottom. Settings
  use a pinned bottom cancel/save bar, and the app version footer stays at the
  bottom of each settings page.

### 3.8 Statistics screen

- Weight chart with raw points, trend, band, goal line + BMI and healthy range.
- Daily intake bars vs budget + weekly totals; intake insights: daily-intake
  quantiles (p25 / median / p75), 7-day rolling average vs prior 7 days,
  current-week on-budget adherence (days at/under daily budget among days with
  logged intake in the current ISO week), and average intake by weekday.
- Fast duration history (average, longest, adherence) + duration quantiles
  (p25 / median / p75), completed fast count and fast-day count, fast days by
  weekday, 4-week average duration vs prior 4 weeks, and the streak readout.
- Streak rule (stats only — deliberately not shown on the dashboard):
  - A fast day is a local calendar day with at least one completed fast,
    using the fast start's captured offset; multiple fasts on one day count
    once. Open fasts are excluded.
  - Chains tolerate a gap of up to 2 days between fast days (1 missed day
    grace). `current` is the chain ending at the most recent fast day when
    today is at most 2 days after it, otherwise 0; `longest` is the largest
    chain length. Backfilled stored fasts count normally, so adding a fast on
    a missed day rejoins a broken chain.
- Respect feature toggles (weighing/calories/fasting sections hidden when
  disabled).

### 3.9 Health platform integration (planned)

- Read active calories burned (and optionally weight) from the platform health
  store; read-only initially, write weight/nutrition later via setting toggles.
- TDEE uses rolling mean of active calories when enabled and data exists
  (fallback chain in §4.2).
- Health reads and writes only run for enabled features: active calories and
  nutrition write-back require calorie counting; weight read/write require
  weighing.

### 3.10 Onboarding (first run)

- Fresh installs (no stored settings, or `onboarding_complete: false`) launch
  a four-step onboarding flow: profile (birth date via the date picker, height,
  sex, activity, units) → active features → fasting mode (meal-log/classic,
  with classic fallback when calories are off) → optional restore backup
  (JSON/Zero).
- Profile fields validate before advancing; final finish validates the full
  settings document and persists `onboarding_complete: true`.
- Backup restore in onboarding is two-tap confirmed because it replaces
  records and settings, then prefills the remaining settings from the backup;
  Zero import merges records and supports the encrypted-export password retry.
- `skip setup` saves the current draft with onboarding complete. Settings Data
  has a `setup wizard` action to revisit onboarding; in revisit mode the first
  step offers `cancel` and leaves saved settings untouched.

---

## 4. Algorithms & calculation rules

All formulas take `now` (and timezone offset) explicitly. Constants are fixed
as given.

### 4.1 Energy (BMR, TDEE, BMI)

**Mifflin-St Jeor BMR** (kcal/day):

```
base = 10*kg + 6.25*cm − 5*age
male:   base + 5
female: base − 161
```

Age = age in years on `today` from birth date.

**Activity multipliers** (5 levels):

| Level | Multiplier |
|---|---|
| Sedentary | 1.2 |
| Light | 1.375 |
| Moderate | 1.55 |
| Active | 1.725 |
| Very active | 1.9 |

- Without health integration: `TDEE = BMR × multiplier`.
- With health integration: `TDEE = BMR + rolling active calories`, where active
  calories come from:
  1. rolling **14-day mean** if ≥ 7 distinct days have data in the 14-day window
     (days without data are excluded from the mean; duplicate entries for a day
     are summed);
  2. else **median of the last 7 days** (only days with data; even count →
     average of middle two);
  3. else fall back to the multiplier.
- BMR/TDEE use **trend weight**; if no trend estimate exists, use the latest
  weight. If no weight at all, no budget can be computed.

**BMI** = kg / m²; categories: `<18.5` underweight, `<25` normal, `<30`
overweight, `≥30` obese. Healthy range = BMI 18.5–24.9 × height²; goal presets
at BMI 18.5 / 22 / 24.9.

### 4.2 Goal resolution

Goal holds `target_weight_kg`, `rate_kg_per_week` (signed, negative = losing),
`target_date`, and `basis` (Rate | Date).

- `daily_delta_per_rate = 7700 / 7` (kcal/day per kg/week).
- Target weight within 0.05 kg of current → treated as **target reached**.
- **Rate basis:** requested rate = stored rate. If rate is 0 or opposes the
  direction to target → effective rate 0, no target date, notice shown.
  Otherwise date = `today + round(delta / rate * 7)` days (minimum 1 day).
- **Date basis:** if date is today or in the past → requested rate =
  `delta * 7` (per week), date = today, notice "target date in past".
  Else rate = `delta * 7 / days_remaining`.
- Derivation helpers:
  - `derive_date(today, current, target, rate)`: `None` if reached (returns
    today), rate 0, or rate opposes target direction; else
    `round((target−current)/rate*7)` days, min 1.
  - `derive_rate(today, current, target, date)`: `None` if date ≤ today (unless
    already reached → 0); else `(target−current)*7/days`.

### 4.3 Calorie budget & safety clamps

```
requested_daily_delta = requested_rate_kg_per_week * 7700 / 7
requested_budget      = TDEE + requested_daily_delta
floor                 = 1200 kcal (female) / 1500 kcal (male)
min_safe_budget       = max(floor, 0.75 * TDEE)       // deficit ≤ 25% TDEE
```

If `requested_budget < min_safe_budget`:
- clamp budget to `min_safe_budget`;
- clamp reason is `IntakeFloor` if `floor ≥ 0.75*TDEE`, otherwise `MaxDeficit`;
- effective delta = budget − TDEE; effective rate = delta / (7700/7);
- effective target date derived from that effective rate;
- UI exposes the fastest safe rate/date (effective values), while the
  originally requested rate/date are kept in the plan.
- Clamp applies even to maintenance when TDEE is so low that floor binds.

Outputs: `tdee`, `floor`, `min_safe_budget`, `reached`, requested/effective
rate, delta, date, `daily_budget`, `weekly_budget = 7 × daily_budget`, clamp
kind, notice (`TargetReached`, `TargetDateInPast`, `RateOpposesGoal`).

**Weekly lock:**

```
week_start = ISO Monday of today (device local)
if locked.week_start == week_start: reuse locked.daily_budget
else: compute new from current inputs and persist lock
```

**Weekly tracker** for the week of `week_start`:
- Daily budget is identical for all 7 days.
- Sum intakes per local day within the week (negative/zero ignored per day
  clamp: `max(intake, 0)`).
- Per day: `delta = intake − daily_budget`, `is_future = date > today`.
- `week_intake = sum`, `weekly_budget = 7 × daily_budget`,
  `remaining = weekly_budget − week_intake` (negative = overspent).
- UI shows `week_intake − weekly_budget` as signed balance
  (negative = under budget, shown with unicode minus).

### 4.4 Weight trend (Kalman local-linear-trend)

State: `[weight_kg, rate_kg_per_day]` with covariance.

Constants:
- observation noise σ_w = **0.35 kg** (day-to-day water/glycogen)
- rate process noise σ_r = **0.03 kg/day²** (acceleration noise)
- initial rate σ = **0.15 kg/day**
- initial covariance: `p00 = σ_w²`, `p11 = σ_init²`, `p01 = 0`
- outlier gate = **3σ** innovation
- min points = **2**
- stale threshold = newest weigh-in older than **7 days**
- damping horizon = **90 days**, damping factor = **0.7**
- max ETA search = 36,500 days (~100 y)

Processing:
1. Filter to finite positive weights, date ≤ now; sort by date.
2. Predict forward by elapsed days between points, correcting on each *accepted*
   observation. Covariance prediction for step `dt`:
   ```
   q   = σ_r²
   p00' = p00 + 2·dt·p01 + dt²·p11 + q·dt³/3
   p01' = p01 + dt·p11 + q·dt²/2
   p11' = p11 + q·dt
   w'   = w + r·dt
   ```
   (daily `dt = 1` between days)
3. Innovation `v = observed − w`; `S = p00 + σ_w²`.
   Gate if `accepted ≥ 2` **and** previous point was not rejected **and**
   `|v| > 3·sqrt(S)`. A gated observation is skipped; a second consecutive
   large innovation is accepted (so a real step change re-acquires).
4. Kalman update:
   ```
   K0 = p00/S;  K1 = p01/S
   w += K0·v;   r += K1·v
   p00' = p00 − K0·p00
   p01' = p01 − K0·p01
   p11' = p11 − K1·p01
   ```
5. After last observation, predict forward to `now` so estimate is at today.
6. Build daily smoothed history from first accepted point through today.
7. Status: `< 2` accepted points → insufficient (no estimate, empty history);
   newest weigh-in > 7 days → stale; else ready.

Outputs:
- estimate: smoothed `w`, rate `r` (per day and ×7 per week), `σ = sqrt(p00)`,
  band `[w−σ, w+σ]`.
- **Damped extrapolation** `damped(weight, rate, days)`:
  - `days ≤ 0`: `weight + rate*days`
  - `0 < days ≤ H` (H=90): rate fades linearly from 100% to 70% of original;
    average fraction = `1 − (1−0.7)*days/(2H)`; result
    `weight + rate*days*avg_fraction`
  - `days > H`: `weight + rate*(H*(1+0.7)/2 + 0.7*(days−H))`
- **ETA to goal:** if already within 0.05 kg → today; if rate 0, non-finite,
  or opposes direction → none. Search day 1..90 with damped extrapolation for
  crossing target; if not yet, continue after horizon at constant 70% rate;
  reject if negative extra days or total > 36,500 days; ceil to date.
- **Goal line:** straight line from `(as_of, trend_weight)` to
  `(goal_date, goal_weight)` clamped to span.
- **Goal projection:** projected weight at goal date via damped extrapolation;
  `on_track = reached || eta ≤ goal_date`; deviation = projected − goal
  weight.

### 4.5 Fasting computations

Constants: meal merge window **30 min**; default target **16 h**; default fast
threshold **12 h**; presets **12/14/16/18/20/24 h**.

- **Eating occasions:** sort meals by instant; if next meal within `merge_min`
  (≤, inclusive) of previous occasion's *end*, extend that occasion's end and
  increment count; else start new occasion (chained merging).
- **Meal gaps:** occasions from meals with `at ≤ now`; gap between
  `occasion[i].end` and `occasion[i+1].start`, owned by the local date of
  `occasion[i].end`; plus ongoing gap from last occasion end to `now` when
  `now > last.end`.
- **Derived fasts:** gaps with duration ≥ threshold; group by owner date, keep
  the longest; sort by (date, start); materialize as fast records with
  `end = None` for ongoing.
- **Classic timer:** stored non-derived fasts only. If any open fast exists, use
  the most recently started one: elapsed vs now, target (fall back to default
  if stored target is 0), remaining = target − elapsed (negative = overtime),
  progress = clamped elapsed/target (target 0 → 1.0). Otherwise idle with time
  since the latest finished fast (or none).
- **Meal-log timer:** last occasion from meals ≤ now; elapsed since its end;
  remaining to target; progress; `is_fast = elapsed ≥ threshold`; no meals →
  NoMeals state.
- **Backfill validation:** entries must not be in the future; fast end must be
  ≥ start; end may be omitted (open fast). Stopping a fast requires end ≥ start.
- **Insight statistics:** quantiles use linear interpolation on the sorted
  values at position `p * (n - 1)` for p25/p50/p75; mean is arithmetic.
  Intake insights use calorie-rounded daily totals when rounding is enabled and
  ignore future days. Rolling windows are relative to `now` local date
  (7-day for intake, 28-day for fast duration) and compared with the preceding
  window of the same size; future records are excluded. Fast-day bucketing and
  weekday distribution use the fast start's captured-offset local date.
  Fast-day streaks allow gaps of ≤2 days (1 missed day); a current streak stays
  alive through the grace day after the latest fast day, then resets to 0.

### 4.6 Units

Internal: kg, cm, kcal. Imperial display: 1 kg = 2.20462262 lb
(1 lb = 0.45359237 kg), 1 in = 2.54 cm. Weight entered in display units,
converted to kg and validated to **20–400 kg**. Meal nutrient fields validate
0–1000 g; calories validate 1–20000 integer; description trimmed and truncated
to 200 chars.

---

## 5. Data model (conceptual)

Timestamps are an instant (`epoch_ms: i64`) plus captured local offset
(`offset_min: i32`). Local date = civil date in that offset. Day bucketing uses
the stored offset; "today"/week boundaries use current device offset.

### 5.1 Records

| Record | Fields |
|---|---|
| **Meal** | `id`, `at` (timestamp), `description?`, `kcal: u32`, `protein_g`, `carbs_g`, `fat_g`, `fiber_g`, `sugar_g?`, `source: Manual \| Ai` |
| **WeightEntry** | `id`, `at` (timestamp), `kg: f32` |
| **Fast** | `id`, `start` (timestamp), `end?` (timestamp), `target_min: u32`, `origin: Manual \| Zero \| Derived`, `notes?`, `mood?`; only manual/imported stored, derived computed |
| **MoodEntry** | `id`, `at`, `emotion: int`, `note?` |
| **Profile** | `birth_date`, `sex: Male \| Female`, `height_cm`, `activity` (5 levels), `health_connect: bool` |
| **Goal** | `target_weight_kg`, `rate_kg_per_week`, `target_date`, `basis: Rate \| Date` |
| **Settings** | `profile`, `goal`, `mode: Classic \| MealLog`, `units: Metric \| Imperial`, `round_calories_up: bool`, `features: { fasting, weighing, calories }`, `onboarding_complete: bool`, `fast: { target_min, threshold_min }`, `ai: { base_url, api_key, model }` (legacy key name for VLM settings), `week_budget?: { week_start, daily_budget_kcal }` |

Defaults: profile (1990-01-01, Male, 175 cm, Moderate, health off); goal
(75 kg, −0.5 kg/week, 2026-12-31, Rate basis); mode MealLog; metric; calorie
rounding up to 100 on; fasting/weighing/calories features all on; onboarding
complete true; fast target 16 h, threshold 12 h; VLM (OpenAI base URL
`https://api.openai.com/v1`, `gpt-4o-mini`, empty key). A fresh install with no
stored settings starts onboarding; legacy settings JSON without `features`
defaults all three toggles on and without `onboarding_complete` defaults true.

### 5.2 Persistence expectations

- Local single-user store with schema versioning/migrations.
- CRUD repositories for meals, weights, fasts, moods; settings persisted as one
  document.
- Store data in app-private storage; allow a data-directory override for
  development/tests (desktop `$XDG_DATA_HOME/homeostasis` by convention).
- Keep `week_budget` lock persisted so weekly budget survives restarts.
- JSON backup export/import and Zero import/export (see §6).

---

## 6. Data interchange formats

### 6.1 JSON backup

- Format marker `homeostasis-backup`, version `1`.
- Contains all records (meals, weights, fasts, moods) + settings.
- **Merge import**: dedupe against existing data (see §6.3), add only new.
- **Restore/replace**: wipe and replace, preserving record IDs.

### 6.2 Zero export adapter

Zero exports a zip. Inside:
`data/zero-fasting-data_<uuid>/biodata.json` with:
- `fast_data[]`: `{ FastID, StartDTM, EndDTM, GoalHours, IsEnded, GoalID }` —
  ISO-8601 UTC timestamps (optional fractional seconds); `IsEnded: false` for
  open fasts; GoalID examples `sixteen-intermittent`, `eighteen-intermittent`,
  `custom-fast`.
- `weight_data[]`: `{ id, userID, log_dtm, weightKG }`.
- `mood_data[]`: `{ ID, Timestamp, Emotion (int 1..3+), Note }`.
- `meal_data[]`: `{ id, timestamp, composition, portionSize, mealSource,
  servingQuantity, containsCaffeine, containsAlcohol }` — metadata only, no
  calories (import ignores or stores metadata as appropriate).
- `active_minutes_data[]`, `user_attributes_data`.

Optional `firestore.json`: richer per-fast docs under `fasts[] → data` with
same ids plus `start`, `end`, `endTimeZone`/`startTimeZone` (IANA zone names),
`goal{goalId,hours,adjustedGoalHours,name}`, `isEnded`, `mood`, `notes`.
Use for notes/mood and IANA timezone offsets (fallback UTC).

Telemetry files (`amplitude`, `customerio`, `revenuecat`, `recombee`) are
ignored.

Import maps:
- `fast_data` → stored Fast (origin `Zero`), using firestore goal hours if
  present else GoalHours/GoalID; notes/mood if present; mood rows also become
  MoodEntry when global mood data exists.
- `weight_data` → WeightEntry.
- `mood_data` → MoodEntry.
- Zip may be encrypted (ZipCrypto + deflate) with a password supplied at
  import; unencrypted also supported. Export writes the same JSON shape
  **unencrypted** plus a `firestore.json` so notes/mood/timezones round-trip.

### 6.3 Merge / dedupe keys

- Fasts: `(start instant, end instant or none)`.
- Weights: `(local date, round(kg*100))`.
- Moods: `(timestamp, emotion, note or empty)`.
- Meals (backup): dedupe on a stable key (e.g. timestamp + kcal + description).

### 6.4 VLM analysis contract

Request to `/chat/completions` with text and/or image (image base64 JPEG
≤ 1024 px). Model must return JSON:

```json
{
  "items": [
    { "name": "…", "kcal": 0, "protein_g": 0, "carbs_g": 0,
      "fat_g": 0, "fiber_g": 0, "sugar_g": 0 }
  ],
  "total_kcal": 0,
  "confidence": 0.0,
  "notes": "…"
}
```

Parse leniently (accept fenced code block or JSON embedded in prose; all
nutrient fields optional). Prefill meal form; user edits/confirms before save.

---

## 7. UI design specification

### 7.1 Visual language

- **Dark only.** No light theme.
- **Monochrome palette:**
  | Token | Value | Use |
  |---|---|---|
  | `bg` | `#0F0F0E` | window background, input fields, chart background |
  | `surface` | `#171716` | cards, sheets |
  | `surface-raised` | `#1F1F1D` | secondary buttons |
  | `border` | `#2A2A28` | 1 px card/input/button borders, meter track |
  | `muted` | `#87867F` | labels, metadata, secondary text, goal line |
  | `text` | `#E6E2D6` | body text |
  | `bright` (accent) | `#F5F1E6` | primary values, primary buttons, meter fill, trend line, active chip, wordmark |
  - No hue except semantic warnings if needed later. Errors shown in `bright`
    with `! ` prefix (no red).
  - Band fill: `bright` at 10% alpha. Goal line stroke: `muted`. Trend stroke:
    `bright`.
- **Typography:** monospace everywhere (JetBrains Mono OFL bundled; fallback
  any monospace), tabular numerals, unicode minus `−` for negative numbers,
  em dash `—` for missing values. Sizes:
  - wordmark 18 px bold; clock 11 px muted
  - card label / trailing: 11 px muted, uppercase, letter-spacing 1.5 px
  - big metric: 40 px bold (fast elapsed), 28 px bold (calories today,
    weight current)
  - body/detail: 11–13 px; buttons 12 px; field labels 10 px uppercase,
    letter-spacing 1 px; inputs 13 px; input placeholder 13 px muted
- **Spacing / shape:** page padding 16 px (plus device safe-area insets),
  top 12 px, bottom 24 px, gap 12 px; card padding 16 px, internal spacing
  12 px, radius 10 px, 1 px border; controls radius 6 px; meter height 4 px
  radius 2 px; input/button height 36 px; chip height 30 px.
- **Page structure:** vertically scrollable, max ~420 px content width on
  desktop preview, min height ~900 px. Header row: wordmark `homeostasis`
  (left, bright bold) and local clock (right, muted, format
  `sat 26 dec · 18:58`).
- **Safe areas:** Android edge-to-edge — apply system-bar/display-cutout/IME
  insets as extra padding around the page (left/right/top/bottom).

### 7.2 Reusable components

- **Card**: surface background, 1 px border, radius 10 px, padding 16 px;
  header row = uppercase label (left, muted 11 px) + trailing metadata (right,
  muted 11 px); vertical content stack with 12 px gaps.
- **Meter**: 4 px track in `border`; fill in `bright`, width = clamp(ratio,
  0..1) of track.
- **Chip**: 30 px height, radius 6 px; unselected = transparent bg, `border`
  outline, `text` color; selected = `bright` bg, `bg` text, `border` outline.
- **Press feedback**: every pressable control (action buttons, chips, bottom-nav
  entries, settings menu rows, date fields, picker day cells) inverts its
  foreground/background while pressed, with no ripple; idle/pressed state is
  exposed through semantics state description for UI tests.
- **Date field & picker sheet**: date fields render as a bordered pressable
  field (label, ISO value, `pick` hint) opening a sheet-style overlay with
  title, selected-date readout (`YYYY-MM-DD · ddd d mmm`), year controls
  (`-10y`, `-1y`, `+1y`, `+10y`), month `<`/`>` controls, a Monday-first
  weekday grid of bordered day cells (selected day bright), `cancel`/`select`
  buttons, and an `all days` action when picking a history day.
- **Field**: uppercase 10 px muted label above 36 px input box (bg `bg`,
  border, radius 6 px) with 13 px text; placeholder in muted when empty;
  numeric fields request numeric keyboard/input type. The multi-line variant
  (used by the VLM description field) keeps the same style but grows to at
  least 3 text lines with top-aligned text; other fields stay single-line.
- **Action button**: 36 px height, radius 6 px; primary = `bright` bg / `bg`
  text; secondary = `surface-raised` bg / `text`; both 1 px border. Pressing
  inverts background and foreground.
- **Sheet**: centered overlay panel (width = min(screen−32 px, 380 px)),
  surface bg, border, radius 10 px, padding 16 px, gap 12 px; backdrop
  `rgba(0,0,0,0.6)` tapping backdrop cancels; tap inside does not close;
  error text line prefixed `! `; button row: `cancel` (secondary) + primary
  action, equal stretch.

### 7.3 Dashboard cards (top to bottom)

Cards render only for enabled features (fasting, calories, weighing); if all
three are disabled show a `no features enabled` placeholder.

**1. Fasting card**
- Label `FASTING`; trailing `16:8 · MEAL-LOG` or `16:8 · CLASSIC` (target
  ratio label when target is whole hours ≤24 h: `H:(24−H)`, else span like
  `16 h 30 m`; mode uppercased).
- Big elapsed `HH:MM:SS` (40 px bold bright).
- Progress meter. Forward progress jumps to the current value; when the timer
  resets (e.g. a meal is logged or the fast ends) the meter visibly rewinds
  with a spring: it decelerates as it nears 0 and settles at the new fast
  length, without overshooting. Pure visual effect on the displayed ratio.
- Status line (12 px text):
  - meal-log below threshold: `since last meal · fast in 1 h 28 m`
  - meal-log fasting: `fasting · 3 h left` or `fast · target reached`
  - meal-log empty: `no meals logged yet`
  - classic active: `fasting · 14 h 30 m left` / `fast · target reached`
  - classic idle: `idle · 4 h since last fast` or `idle · no fasts yet`
- Window/detail line (11 px muted):
  - meal-log: `last meal 20:00 · target 16 h · ends 12:00`
  - classic active: `started 20:00 · target 16 h · ends 12:00`
  - classic idle: `target 16 h · classic mode`
  - no meals: `target 16 h · threshold 12 h`

**2. Calories card**
- Label `CALORIES`; trailing `2,100 / DAY` (or `— / DAY`).
- Row: today intake (28 px bold bright, thousands grouped) + `/ <budget> kcal
  today` (11 px muted, baseline-aligned). With calorie rounding enabled,
  each day's intake total is rounded up to the next 100 kcal for display,
  trackers, progress, and stats; stored meal kcal remains exact.
- Meter: today intake / budget (clamped).
- Weekly row: `weekly tracker` (11 px muted) left, signed week balance right
  (12 px text): format `−1,240 kcal` (negative = under budget; `+x kcal` over;
  `0 kcal` zero).
- Meter: week intake / weekly budget.
- Detail line (11 px muted): `6,820 / 14,700 kcal this week · 1 day left`
  (`last day` when 0 days left). If no budget: `log a weigh-in to set your
  budget`.
- Primary action: `+ log meal` (full width).

**3. Weight card**
- Label `WEIGHT`; trailing unit uppercase `KG` (or `LB`).
- Row: current trend weight (28 px bold bright, 1 decimal, unicode minus) +
  `kg` (11 px muted) left; goal `→ 72.0 kg` right (12 px text).
- Chart box: background `bg`, radius 6 px, height = width / 5, viewbox 100×20:
  - band polygon fill `bright` @ 10% alpha (trend ±1σ)
  - goal line polyline stroke `muted`, 0.6 px
  - trend polyline stroke `bright`, 1 px
  - Auto-scaling: include band and goal line in min/max; if range < 1 kg,
    center at ±0.5 kg; pad 8% each side; y uses inner margin 1 unit top/bottom;
    x spans first→last history date; downsample to ≤ 48 points; empty if no
    data.
- Detail line (11 px muted):
  - ready: `trend −0.42 kg/wk · eta 2027-04-03` (rate 2 decimals with sign,
    eta or `—`)
  - stale: `stale · last weigh-in 9 d ago · eta <date|—>`
  - insufficient: `log two weigh-ins to see your trend` (0 weigh-ins) or
    `one more weigh-in for a trend` (1 weigh-in, counting entries dated ≤ today)
- Action: `+ log weigh-in` (secondary).

### 7.4 Existing entry sheets

**Log meal sheet**
- Title `LOG MEAL` (uppercase 11 px muted, letter-spacing 1.5 px).
- Fields: `KCAL` (numeric, required, placeholder 500), `DESCRIPTION (OPTIONAL)`
  (placeholder `oats and coffee`), 2-column grid: `PROTEIN G`, `CARBS G`,
  `FAT G`, `FIBER G`, `SUGAR G` (numeric, placeholder 0, optional).
- Buttons: `cancel`, `save meal` (primary).
- Validation errors shown inline prefixed `! `; on success clear error and
  close sheet, refresh dashboard.

**Log weigh-in sheet**
- Title `LOG WEIGH-IN`.
- One field `WEIGHT (KG)` or `WEIGHT (LB)` depending on units (numeric,
  placeholder 78.4 in metric).
- Buttons: `cancel`, `save weigh-in` (primary).

### 7.5 Refresh & lifecycle behavior

- Refresh dashboard from wall clock every 1 s (or on foreground resume); never
  accumulate ticks. All strings/progress/chart geometries derived from stored
  data + settings + now.
- On refresh, if the week budget lock is stale/new, compute and persist it.
- Storage read failure: log and continue with empty data rather than crash.
- Storage open failure: continue with volatile in-memory store (desktop dev
  fallback).
- Errors from save show in sheet error line; sheet stays open; data not lost.

### 7.6 Formatting rules

- Times: 24-hour `HH:MM`; clock `ddd d mmm · HH:MM`, lowercase day/month
  abbreviations (`mon tue wed thu fri sat sun`, `jan…dec`).
- Durations: `HH:MM:SS` for timers; human span `X h Y m`, `X h`, `Y m`.
- Calories: rounded integer with thousands separators; signed balance with
  unicode minus; no separator for under 1000.
- Weight: 1 decimal in display unit; rate: 2 decimals with explicit `+` for
  positive, `−` for negative; ETA date ISO `YYYY-MM-DD`.
- Goal text: `→ <weight> <unit>`.
- Backup export filename: `hs-YYMMDD-HHMM.json` (captured local date and time).

### 7.7 Content gaps / placeholder behavior

The dashboard must render meaningfully with zero data:
- fast card shows `00:00:00`, `no meals logged yet` (meal-log) or idle state
  (classic)
- calories shows `0` intake, `—` budget, `— / DAY` trailing, placeholder
  detail `log a weigh-in to set your budget`
- weight shows `—` current, goal from settings, chart empty, detail prompt to
  log weigh-ins.

---

## 8. Planned feature behavior (not yet implemented in reference)

### 8.1 History & backfill UI

- Lists for meals, weights, fasts (classic + derived), with edit/delete.
- Add/edit entry with custom past date+time; future rejected; validation
  errors surfaced inline.
- Bottom day bar: `<`/`>` buttons step the selected local day by one day
  back/forward; the centre button reads the selected date (`YYYY-MM-DD`) or
  `all days` and opens the date picker to teleport anywhere (with `all days`
  to clear). Selecting a day filters the visible list to that local day
  across the enabled tabs using the item's captured offset; add buttons and
  tab chips stay above the list. Empty filtered day shows `no entries on this
  day`.
- Fast preset picker + custom duration lives in Settings.

### 8.2 Statistics

- Weight chart: raw points + trend + band + goal line.
- Daily intake bars vs daily budget + weekly totals.
- Fast duration history: average, longest, adherence (% of days meeting
  target or threshold), BMI with category.
- Insights (implemented; see §3.8): fast/intake quantiles, rolling/4-week
  trends, weekday distributions, weekly intake adherence, and the stats-only
  fast-day streak with a 1-day grace period.

### 8.3 Platform bridges

- File picker for import/export/AI image selection.
- Back handling: close open sheet before exiting.
- Lifecycle pause/resume recompute from clock.
- Health integration permission flow, read active calories/weight, optional
  write-back toggles in settings.

---

## 9. Acceptance criteria (stack-portable)

1. Timers do not drift across background/resume/kill; computed solely from
   timestamps vs clock.
2. Records entered near midnight/travel keep their creation-day bucketing.
3. Budget calculation matches §4.1–4.3 including both clamp types and floor
   precedence; weekly budget stays fixed Mon–Sun across restarts and mid-week
   goal/profile changes; new week recomputes.
4. Weekly tracker sums days correctly, shows remaining/overshoot, no rollover.
5. Trend fit matches §4.4 on noisy/sparse/plateau/gain series, gates single
   outliers but re-acquires after two large consecutive innovations, reports
   insufficient/stale/ready correctly, and forecasts with 90-day/70% damping.
6. Fasting: 30-min chained occasion merge, gap ownership by start day, largest
   qualifying gap per day, threshold gating, ongoing gap live, both Classic and
   MealLog status strings and progress exactly as in §7.3.
7. Import/export round-trips notes, mood, timestamps/timezones for Zero and
   backup; merges dedupe per §6.3.
8. UI matches palette, typography, spacing, and component specs in §7;
   renders cleanly with empty data and with all sheets/overlays.
9. All validation limits in §4.6 enforced with clear inline errors and no data
   loss.
10. All numeric/date formatting follows §7.6 (unicode minus, thousands
    separators, em dash for missing).
