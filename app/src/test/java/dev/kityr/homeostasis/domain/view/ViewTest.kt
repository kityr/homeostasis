package dev.kityr.homeostasis.domain.view

import dev.kityr.homeostasis.domain.format.EM_DASH
import dev.kityr.homeostasis.domain.format.MIDDLE_DOT
import dev.kityr.homeostasis.domain.format.fmtKcalRound
import dev.kityr.homeostasis.domain.format.fmtSignedKcal
import dev.kityr.homeostasis.domain.fasting.startFast
import dev.kityr.homeostasis.domain.model.ActivityLevel
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastMode
import dev.kityr.homeostasis.domain.model.GoalBasis
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.Sex
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.trend.TrendStatus
import dev.kityr.homeostasis.domain.units.Units
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ViewTest {
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    private fun ts(y: Int, m: Int, day: Int, h: Int, min: Int): Timestamp =
        Timestamp.fromLocalDate(d(y, m, day), h, min, 0)

    private fun sampleSettings(mode: FastMode): Settings {
        val base = Settings.default()
        return base.copy(
            profile = base.profile.copy(
                birthDate = d(1996, 1, 1),
                sex = Sex.MALE,
                heightCm = 180.0,
                activity = ActivityLevel.MODERATE,
                healthConnect = false,
            ),
            goal = base.goal.copy(
                targetWeightKg = 75.0,
                rateKgPerWeek = -0.5,
                targetDate = d(2026, 12, 31),
                basis = GoalBasis.RATE,
            ),
            mode = mode,
        )
    }

    private fun kcal(value: Int): Meal = Meal.manual(ts(2026, 3, 2, 12, 0), value)

    @Test
    fun mealLogGapAndNextFast() {
        val now = ts(2026, 3, 2, 9, 0)
        val meals = listOf(Meal.manual(ts(2026, 3, 1, 20, 0), 700))
        val s = sampleSettings(FastMode.MEAL_LOG)
        val view = viewFast(s, meals, emptyList(), now)
        assertEquals("13:00:00", view.elapsed)
        assertEquals("fasting $MIDDLE_DOT 3 h left", view.status)
        assertEquals("16:8 $MIDDLE_DOT MEAL-LOG", view.trailing)
        assertEquals("last meal 20:00 $MIDDLE_DOT target 16 h $MIDDLE_DOT ends 12:00", view.window)
        assertEquals(13.0 / 16.0, view.progress, 1e-3)
    }

    @Test
    fun mealLogBeforeThresholdCountsDown() {
        val s = sampleSettings(FastMode.MEAL_LOG)
        val meals = listOf(Meal.manual(ts(2026, 3, 1, 20, 0), 700))
        var view = viewFast(s, meals, emptyList(), ts(2026, 3, 2, 8, 0))
        assertEquals("12:00:00", view.elapsed)
        assertTrue(view.status.startsWith("fasting"))

        view = viewFast(s, meals, emptyList(), ts(2026, 3, 2, 7, 0))
        assertTrue(view.status.contains("fast in 1 h"))
        assertEquals("last meal 20:00 $MIDDLE_DOT target 16 h $MIDDLE_DOT ends 12:00", view.window)
    }

    @Test
    fun mealLogWithoutMeals() {
        val s = sampleSettings(FastMode.MEAL_LOG)
        val view = viewFast(s, emptyList(), emptyList(), ts(2026, 3, 2, 9, 0))
        assertEquals("00:00:00", view.elapsed)
        assertEquals("no meals logged yet", view.status)
        assertEquals("target 16 h $MIDDLE_DOT threshold 12 h", view.window)
        assertEquals("16:8 $MIDDLE_DOT MEAL-LOG", view.trailing)
        assertEquals(0.0, view.progress, 1e-6)
    }

    @Test
    fun classicActiveAndIdle() {
        val now = ts(2026, 3, 2, 9, 30)
        val open = startFast(ts(2026, 3, 2, 8, 0), 16 * 60)
        val s = sampleSettings(FastMode.CLASSIC)
        var view = viewFast(s, emptyList(), listOf(open), now)
        assertEquals("01:30:00", view.elapsed)
        assertTrue(view.active)
        assertEquals("fasting $MIDDLE_DOT 14 h 30 m left", view.status)
        assertEquals("16:8 $MIDDLE_DOT CLASSIC", view.trailing)
        assertEquals("started 08:00 $MIDDLE_DOT target 16 h $MIDDLE_DOT ends 00:00", view.window)

        val closed = startFast(ts(2026, 3, 1, 6, 0), 16 * 60)
            .copy(end = ts(2026, 3, 1, 22, 0))
        view = viewFast(s, emptyList(), listOf(closed), ts(2026, 3, 2, 2, 0))
        assertFalse(view.active)
        assertEquals("04:00:00", view.elapsed)
        assertEquals("idle $MIDDLE_DOT 4 h since last fast", view.status)
        assertEquals("target 16 h $MIDDLE_DOT classic mode", view.window)
        assertEquals(0.0, view.progress, 1e-6)

        view = viewFast(s, emptyList(), emptyList(), ts(2026, 3, 2, 2, 0))
        assertEquals("idle $MIDDLE_DOT no fasts yet", view.status)
    }

    @Test
    fun caloriesSumsTodayAndWeek() {
        val now = ts(2026, 3, 4, 12, 0)
        val weights = listOf(
            WeightEntry(1, ts(2026, 2, 20, 8, 0), 80.0),
            WeightEntry(2, ts(2026, 3, 3, 8, 0), 79.6),
        )
        val meals = listOf(
            Meal.manual(ts(2026, 3, 2, 12, 0), 1000),
            Meal.manual(ts(2026, 3, 4, 8, 0), 500),
            Meal.manual(ts(2026, 3, 4, 11, 0), 300),
        )
        val s = sampleSettings(FastMode.MEAL_LOG)
        val view = viewCalories(s, meals, weights, now)
        assertEquals("800", view.todayIntake)
        assertEquals(800.0, view.todayIntakeKcal, 1e-3)
        assertTrue(view.hasTracker)
        assertEquals(1800.0, view.tracker!!.weekIntakeKcal, 1e-3)
        assertTrue(view.hasTodayBudget)
        val budget = view.todayBudgetKcal
        assertTrue(budget > 0.0)
        val budgetText = fmtKcalRound(budget)
        assertEquals(budgetText, view.todayBudget)
        assertEquals("$budgetText / DAY", view.trailing)
        assertEquals(
            fmtSignedKcal(1800.0 - view.tracker!!.weeklyBudgetKcal),
            view.weekBalance,
        )
        assertTrue(view.weekDetail.contains("1,800 /"))
        assertTrue(view.weekDetail.contains("days left"))
        assertTrue(view.hasWeekBudget)
        assertEquals(800.0 / budget, view.todayProgress, 1e-4)
    }

    @Test
    fun calorieRoundingCanBeEnabledOrDisabled() {
        val now = ts(2026, 3, 4, 12, 0)
        val weights = listOf(
            WeightEntry(1, ts(2026, 2, 20, 8, 0), 80.0),
            WeightEntry(2, ts(2026, 3, 3, 8, 0), 79.6),
        )
        val meals = listOf(
            Meal.manual(ts(2026, 3, 4, 8, 0), 410),
            Meal.manual(ts(2026, 3, 4, 11, 0), 101),
        )
        val rounded = viewCalories(
            sampleSettings(FastMode.MEAL_LOG).copy(roundCaloriesUp = true),
            meals,
            weights,
            now,
        )
        assertEquals("600", rounded.todayIntake)
        assertEquals(600.0, rounded.todayIntakeKcal, 1e-6)
        assertEquals(600.0, rounded.tracker!!.weekIntakeKcal, 1e-6)
        assertEquals(600.0, rounded.tracker!!.days[2].intakeKcal, 1e-6)

        val exact = viewCalories(
            sampleSettings(FastMode.MEAL_LOG).copy(roundCaloriesUp = false),
            meals,
            weights,
            now,
        )
        assertEquals("511", exact.todayIntake)
        assertEquals(511.0, exact.todayIntakeKcal, 1e-6)
        assertEquals(511.0, exact.tracker!!.weekIntakeKcal, 1e-6)
    }

    @Test
    fun caloriesKeepsLockedWeekBudget() {
        val now = ts(2026, 3, 4, 12, 0)
        val weights = listOf(
            WeightEntry(1, ts(2026, 2, 20, 8, 0), 80.0),
            WeightEntry(2, ts(2026, 3, 3, 8, 0), 79.6),
        )
        val s = sampleSettings(FastMode.MEAL_LOG).let {
            it.copy(
                weekBudget = it.weekBudget.copy(
                    present = true,
                    weekStart = d(2026, 3, 2),
                    dailyBudgetKcal = 1850.0,
                ),
            )
        }
        var view = viewCalories(s, emptyList(), weights, now)
        assertEquals("1,850", view.todayBudget)
        assertTrue(view.hasTodayBudget)
        assertEquals(1850.0, view.todayBudgetKcal, 1e-6)

        val stale = s.copy(
            weekBudget = s.weekBudget.copy(weekStart = d(2026, 2, 23)),
        )
        view = viewCalories(stale, emptyList(), weights, now)
        assertFalse(view.hasTodayBudget && kotlin.math.abs(view.todayBudgetKcal - 1850.0) < 0.001)
        assertTrue(view.hasWeekBudget)
        assertEquals(d(2026, 3, 2), view.weekBudget!!.weekStart)
    }

    @Test
    fun caloriesWithoutWeightsUnknownBudget() {
        val s = sampleSettings(FastMode.MEAL_LOG)
        val now = ts(2026, 3, 4, 12, 0)
        val meals = listOf(Meal.manual(ts(2026, 3, 4, 8, 0), 500))
        val view = viewCalories(s, meals, emptyList(), now)
        assertEquals("500", view.todayIntake)
        assertEquals(EM_DASH, view.todayBudget)
        assertFalse(view.hasTodayBudget)
        assertFalse(view.hasTracker)
        assertEquals("$EM_DASH / DAY", view.trailing)
        assertEquals(EM_DASH, view.weekBalance)
        assertEquals("log a weigh-in to set your budget", view.weekDetail)
        assertFalse(view.hasWeekBudget)
    }

    @Test
    fun weightInsufficientStaleReady() {
        val s = sampleSettings(FastMode.MEAL_LOG)
        val now = ts(2026, 3, 10, 8, 0)

        var view = viewWeight(s, emptyList(), now)
        assertEquals(EM_DASH, view.current)
        assertEquals("log two weigh-ins to see your trend", view.detail)
        assertEquals("", view.chart.trend)
        assertEquals("\u2192 75.0 kg", view.goal)
        assertEquals("KG", view.trailing)

        val one = listOf(WeightEntry(1, ts(2026, 3, 9, 8, 0), 80.0))
        view = viewWeight(s, one, now)
        assertEquals("80.0", view.current)
        assertEquals("one more weigh-in for a trend", view.detail)

        val weights = ArrayList<WeightEntry>()
        weights.add(WeightEntry(1, ts(2026, 2, 20, 8, 0), 81.0))
        for (day in 0 until 7) {
            weights.add(WeightEntry(2L + day, ts(2026, 2, 24 + day, 8, 0), 80.5 - day * 0.05))
        }

        view = viewWeight(s, weights, ts(2026, 3, 10, 8, 0))
        assertEquals(TrendStatus.STALE, view.status)
        assertTrue(view.detail.startsWith("stale $MIDDLE_DOT last weigh-in"))
        assertTrue(view.detail.contains("eta"))

        view = viewWeight(s, weights, ts(2026, 3, 1, 8, 0))
        assertEquals(TrendStatus.READY, view.status)
        assertTrue(view.detail.startsWith("trend "))
        assertTrue(view.detail.contains("kg/wk"))
        assertTrue(view.detail.contains("eta"))
        assertEquals("KG", view.trailing)
        assertTrue(view.chart.trend.startsWith("M"))
        assertTrue(view.chart.band.length > 3)
        assertTrue(view.chart.band.endsWith(" Z"))
        assertTrue(view.chart.goal.startsWith("M"))
    }

    @Test
    fun weightImperialUnits() {
        val s = sampleSettings(FastMode.MEAL_LOG).copy(units = Units.IMPERIAL)
        val now = ts(2026, 3, 2, 8, 0)
        val weights = listOf(
            WeightEntry(1, ts(2026, 2, 20, 8, 0), 80.0),
            WeightEntry(2, ts(2026, 3, 1, 8, 0), 79.5),
        )
        val view = viewWeight(s, weights, now)
        assertEquals("LB", view.trailing)
        assertTrue(view.goal.length > 3)
        assertTrue(view.goal.endsWith("lb"))
        assertTrue(view.detail.contains("lb/wk"))
    }

    @Test
    fun clockFormat() {
        assertEquals(
            "sat 26 dec $MIDDLE_DOT 18:58",
            viewClock(ts(2026, 12, 26, 18, 58)),
        )
    }

    @Test
    fun emptyCaloriesAndWeightPlaceholders() {
        val s = Settings.default()
        val now = ts(2026, 3, 4, 12, 0)
        val calories = viewCalories(s, emptyList(), emptyList(), now)
        assertEquals("0", calories.todayIntake)
        assertEquals(EM_DASH, calories.todayBudget)
        assertEquals("$EM_DASH / DAY", calories.trailing)
        assertEquals("log a weigh-in to set your budget", calories.weekDetail)

        val fast = viewFast(s, emptyList(), emptyList(), now)
        assertEquals("00:00:00", fast.elapsed)
        assertEquals("no meals logged yet", fast.status)
    }

    @Test
    fun featureTogglesDegradeDerivedViews() {
        val base = sampleSettings(FastMode.MEAL_LOG)
        val now = ts(2026, 3, 2, 9, 0)
        val meals = listOf(Meal.manual(ts(2026, 3, 1, 20, 0), 700))
        val noCalories = base.copy(
            features = base.features.copy(calories = false),
        )
        val fast = viewFast(noCalories, meals, emptyList(), now)
        assertEquals("16:8 $MIDDLE_DOT CLASSIC", fast.trailing)
        assertEquals("idle $MIDDLE_DOT no fasts yet", fast.status)

        val noWeighing = base.copy(features = base.features.copy(weighing = false))
        val calories = viewCalories(noWeighing, emptyList(), emptyList(), now)
        assertEquals("enable weighing to set your budget", calories.weekDetail)
    }

    @Test
    fun unusedHelpersCompile() {
        assertEquals(1, kcal(1).kcal)
    }
}
