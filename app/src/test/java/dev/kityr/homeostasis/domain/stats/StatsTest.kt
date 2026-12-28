package dev.kityr.homeostasis.domain.stats

import dev.kityr.homeostasis.domain.fasting.startFast
import dev.kityr.homeostasis.domain.format.EM_DASH
import dev.kityr.homeostasis.domain.format.MIDDLE_DOT
import dev.kityr.homeostasis.domain.format.fmtSignedKcal
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.units.Units
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class StatsTest {
    private fun stts(y: Int, m: Int, day: Int, h: Int, min: Int): Timestamp =
        Timestamp.fromLocalDate(LocalDate.of(y, m, day), h, min, 0)

    private fun statsSettings(): Settings {
        val s = Settings.default()
        return s.copy(
            profile = s.profile.copy(heightCm = 180.0),
            goal = s.goal.copy(
                targetWeightKg = 75.0,
                rateKgPerWeek = -0.5,
            ),
            fast = s.fast.copy(targetMin = 16 * 60, thresholdMin = 12 * 60),
        )
    }

    @Test
    fun weightChartAndBmi() {
        val settings = statsSettings()
        val now = stts(2026, 3, 4, 12, 0)
        val weights = listOf(
            WeightEntry(1, stts(2026, 3, 1, 8, 0), 80.0),
            WeightEntry(2, stts(2026, 3, 2, 8, 0), 79.8),
            WeightEntry(3, stts(2026, 3, 3, 8, 0), 79.6),
        )
        val stats = statsCompute(settings, emptyList(), weights, emptyList(), now)
        assertTrue(stats.weight.hasChart)
        assertTrue(stats.weight.hasWeight)
        assertTrue(stats.weight.raw.startsWith("M"))
        assertTrue(stats.weight.trend.startsWith("M"))
        assertTrue(stats.weight.band.length > 3)
        assertTrue(stats.weight.band.endsWith(" Z"))
        assertTrue(stats.weight.goal.startsWith("M"))
        assertEquals("kg", stats.weight.unit)
        assertTrue(stats.weight.bmi.startsWith("BMI "))
        assertTrue(stats.weight.bmi.contains("normal"))
        assertTrue(stats.weight.healthy.contains("healthy range 59.9\u201380.7 kg"))

        val imperial = settings.copy(units = Units.IMPERIAL)
        val empty = statsCompute(imperial, emptyList(), emptyList(), emptyList(), now)
        assertFalse(empty.weight.hasChart)
        assertFalse(empty.weight.hasWeight)
        assertEquals(EM_DASH, empty.weight.current)
        assertEquals("lb", empty.weight.unit)
        assertTrue(empty.weight.bmi.contains(EM_DASH))
        assertTrue(empty.weight.healthy.contains(" lb"))
    }

    @Test
    fun intakeBarsAndWeekTotals() {
        val settings = statsSettings().let {
            it.copy(
                weekBudget = it.weekBudget.copy(
                    present = true,
                    weekStart = LocalDate.of(2026, 3, 2),
                    dailyBudgetKcal = 2000.0,
                ),
            )
        }
        val now = stts(2026, 3, 4, 12, 0)
        val meals = listOf(
            Meal.manual(stts(2026, 3, 2, 12, 0), 1800),
            Meal.manual(stts(2026, 3, 3, 8, 0), 2200),
            Meal.manual(stts(2026, 3, 4, 9, 0), 600),
        )
        val weights = listOf(
            WeightEntry(1, stts(2026, 2, 20, 8, 0), 80.0),
            WeightEntry(2, stts(2026, 3, 3, 8, 0), 79.6),
        )
        val stats = statsCompute(settings, meals, weights, emptyList(), now)
        assertTrue(stats.intake.hasBudget)
        assertEquals(2000.0, stats.intake.dailyBudgetKcal, 1e-4)
        assertEquals("2,000", stats.intake.budgetText)
        assertTrue(stats.intake.hasWeekBudget)
        assertEquals(4600.0, stats.intake.weekIntakeKcal, 1e-3)
        val tracker = assertNotNull(stats.intake.tracker)
        assertEquals(1800.0, tracker.days[0].intakeKcal, 1e-3)
        assertEquals(2200.0, tracker.days[1].intakeKcal, 1e-3)
        assertEquals(600.0, tracker.days[2].intakeKcal, 1e-3)
        assertTrue(tracker.days[3].isFuture)
        assertFalse(tracker.days[2].isFuture)
        assertEquals("4,600 / 14,000 kcal this week", stats.intake.weekTotal)
        assertEquals(fmtSignedKcal(4600.0 - 14000.0), stats.intake.weekBalance)
        assertTrue(stats.intake.weekDetail.contains("weekly balance"))

        val unlocked = settings.copy(weekBudget = settings.weekBudget.copy(present = false))
        val noBudget = statsCompute(unlocked, meals, emptyList(), emptyList(), now)
        assertFalse(noBudget.intake.hasBudget)
        assertEquals(EM_DASH, noBudget.intake.budgetText)
        assertEquals(4600.0, noBudget.intake.weekIntakeKcal, 1e-3)
        assertEquals("4,600 kcal this week", noBudget.intake.weekTotal)
        assertTrue(noBudget.intake.weekDetail.contains("log a weigh-in"))
    }

    @Test
    fun intakeWithoutBudgetHonorsCalorieRounding() {
        val settings = statsSettings().copy(
            weekBudget = statsSettings().weekBudget.copy(present = false),
            roundCaloriesUp = true,
        )
        val now = stts(2026, 3, 4, 12, 0)
        val meals = listOf(
            Meal.manual(stts(2026, 3, 2, 12, 0), 410),
            Meal.manual(stts(2026, 3, 2, 13, 0), 101),
        )
        val stats = statsCompute(settings, meals, emptyList(), emptyList(), now)
        val tracker = assertNotNull(stats.intake.tracker)
        assertEquals(600.0, stats.intake.weekIntakeKcal, 1e-6)
        assertEquals(600.0, tracker.days[0].intakeKcal, 1e-6)
        assertEquals("600 kcal this week", stats.intake.weekTotal)

        val exact = statsCompute(
            settings.copy(roundCaloriesUp = false),
            meals,
            emptyList(),
            emptyList(),
            now,
        )
        assertEquals(511.0, exact.intake.weekIntakeKcal, 1e-6)
        assertEquals("511 kcal this week", exact.intake.weekTotal)
    }

    @Test
    fun fastsAverageLongestAdherence() {
        val settings = statsSettings()
        val now = stts(2026, 3, 4, 20, 0)
        val fasts = listOf(
            startFast(stts(2026, 3, 2, 20, 0), 16 * 60)
                .copy(id = 1, end = stts(2026, 3, 3, 12, 0)),
            startFast(stts(2026, 3, 3, 19, 0), 16 * 60)
                .copy(id = 2, end = stts(2026, 3, 4, 7, 0)),
            startFast(stts(2026, 3, 4, 0, 0), 16 * 60)
                .copy(id = 3, end = stts(2026, 3, 4, 18, 0)),
        )
        var stats = statsCompute(settings, emptyList(), emptyList(), fasts, now)
        assertTrue(stats.fasts.hasFasts)
        assertEquals(3, stats.fasts.fastCount)
        assertEquals(920, stats.fasts.averageMin)
        assertEquals(1080, stats.fasts.longestMin)
        assertEquals("15 h 20 m", stats.fasts.averageText)
        assertEquals("18 h", stats.fasts.longestText)
        assertEquals(200.0 / 3.0, stats.fasts.adherencePercent, 0.01)
        assertEquals(100.0, stats.fasts.thresholdAdherencePercent, 0.01)
        assertEquals("target 67% $MIDDLE_DOT threshold 100%", stats.fasts.adherenceText)
        assertEquals("3 fasts over 3 days", stats.fasts.countText)

        val meals = listOf(
            Meal.manual(stts(2026, 3, 1, 20, 0), 700),
            Meal.manual(stts(2026, 3, 2, 12, 0), 600),
        )
        stats = statsCompute(settings, meals, emptyList(), emptyList(), stts(2026, 3, 2, 20, 0))
        assertTrue(stats.fasts.hasFasts)
        assertEquals(1, stats.fasts.fastCount)
        assertEquals("16 h", stats.fasts.averageText)
        assertEquals("16 h", stats.fasts.longestText)
        assertEquals(50.0, stats.fasts.adherencePercent, 0.01)
        assertEquals("1 fast over 2 days", stats.fasts.countText)

        stats = statsCompute(settings, emptyList(), emptyList(), emptyList(), now)
        assertFalse(stats.fasts.hasFasts)
        assertEquals(EM_DASH, stats.fasts.averageText)
        assertEquals("no fasts yet", stats.fasts.countText)
    }

    @Test
    fun featureTogglesGateDerivedFastStatsAndBudgetPrompt() {
        val base = statsSettings()
        val now = stts(2026, 3, 2, 20, 0)
        val meals = listOf(
            Meal.manual(stts(2026, 3, 1, 20, 0), 700),
            Meal.manual(stts(2026, 3, 2, 12, 0), 600),
        )
        val noCalories = base.copy(
            features = base.features.copy(calories = false),
        )
        val stats = statsCompute(noCalories, meals, emptyList(), emptyList(), now)
        assertFalse(stats.fasts.hasFasts)

        val noWeighing = base.copy(
            features = base.features.copy(weighing = false),
        )
        val intake = statsCompute(noWeighing, emptyList(), emptyList(), emptyList(), now)
        assertEquals("enable weighing to set your budget", intake.intake.weekDetail)
    }

    @Test
    fun openFastExcludedFromFastStats() {
        val settings = statsSettings()
        val now = stts(2026, 3, 4, 20, 0)
        val open = startFast(stts(2026, 3, 4, 0, 0), 16 * 60)
        val stats = statsCompute(settings, emptyList(), emptyList(), listOf(open), now)
        assertFalse(stats.fasts.hasFasts)
        assertEquals("no completed fasts", stats.fasts.countText)
    }
}
