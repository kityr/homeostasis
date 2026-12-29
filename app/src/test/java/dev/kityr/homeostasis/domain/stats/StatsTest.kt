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
        assertEquals(1, stats.intake.loggedDays)
        assertEquals("600", stats.intake.medianText)

        val exact = statsCompute(
            settings.copy(roundCaloriesUp = false),
            meals,
            emptyList(),
            emptyList(),
            now,
        )
        assertEquals(511.0, exact.intake.weekIntakeKcal, 1e-6)
        assertEquals("511 kcal this week", exact.intake.weekTotal)
        assertEquals("511", exact.intake.medianText)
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
        assertEquals(3, stats.fasts.fastDays)
        assertEquals(920, stats.fasts.averageMin)
        assertEquals(960, stats.fasts.medianMin)
        assertEquals(840, stats.fasts.p25Min)
        assertEquals(1020, stats.fasts.p75Min)
        assertEquals("14 h", stats.fasts.p25Text)
        assertEquals("16 h", stats.fasts.medianText)
        assertEquals("17 h", stats.fasts.p75Text)
        assertEquals(3, stats.fasts.currentStreakDays)
        assertEquals(3, stats.fasts.longestStreakDays)
        assertEquals("current 3 $MIDDLE_DOT longest 3", stats.fasts.streakText)
        assertEquals("3 fast days $MIDDLE_DOT 1 day grace", stats.fasts.streakDetail)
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

    private fun completedFast(
        id: Long,
        start: Timestamp,
        durationMin: Int,
    ): Fast = Fast(
        id = id,
        start = start,
        end = Timestamp(start.epochMs + durationMin * 60_000L, start.offsetMin),
        targetMin = 16 * 60,
    )

    @Test
    fun fastQuantilesWeekdayAndTrend() {
        val settings = statsSettings()
        val now = stts(2026, 3, 10, 20, 0)
        val fasts = listOf(
            completedFast(1, stts(2026, 3, 1, 20, 0), 960),
            completedFast(2, stts(2026, 3, 2, 20, 0), 840),
            completedFast(3, stts(2026, 3, 5, 18, 0), 1080),
            completedFast(4, stts(2026, 3, 6, 20, 0), 720),
            completedFast(5, stts(2026, 1, 25, 20, 0), 600),
        )
        val stats = statsCompute(settings, emptyList(), emptyList(), fasts, now)
        val f = stats.fasts
        assertEquals(5, f.fastCount)
        assertEquals(5, f.fastDays)
        assertEquals(0, f.currentStreakDays)
        assertEquals(2, f.longestStreakDays)
        assertEquals("none $MIDDLE_DOT longest 2", f.streakText)
        assertEquals("12 h", f.p25Text)
        assertEquals("14 h", f.medianText)
        assertEquals("16 h", f.p75Text)
        assertEquals(840, f.medianMin)
        assertEquals(15 * 60, f.recentAvgMin)
        assertEquals(10 * 60, f.priorAvgMin)
        assertEquals("15 h", f.recentAvgText)
        assertEquals("prior 4 wk 10 h $MIDDLE_DOT +5 h", f.trendText)
        assertEquals(5, f.weekdayCounts.sum())
        assertEquals(2, f.weekdayCounts[LocalDate.of(2026, 3, 1).weekday().ordinal])
        assertEquals(1, f.weekdayCounts[LocalDate.of(2026, 3, 2).weekday().ordinal])
        assertEquals(1, f.weekdayCounts[LocalDate.of(2026, 3, 5).weekday().ordinal])
        assertEquals(1, f.weekdayCounts[LocalDate.of(2026, 3, 6).weekday().ordinal])
    }

    @Test
    fun backfillRejoinsStreakAndCapturedOffsetsDefineFastDays() {
        val settings = statsSettings()
        val now = stts(2026, 3, 8, 20, 0)
        val fasts = listOf(
            completedFast(1, stts(2026, 3, 1, 20, 0), 960),
            completedFast(2, stts(2026, 3, 2, 20, 0), 960),
            completedFast(3, stts(2026, 3, 5, 20, 0), 960),
            completedFast(4, stts(2026, 3, 6, 20, 0), 960),
        )
        var stats = statsCompute(settings, emptyList(), emptyList(), fasts, now)
        assertEquals(2, stats.fasts.currentStreakDays)
        assertEquals(2, stats.fasts.longestStreakDays)

        val backfilled = fasts + completedFast(5, stts(2026, 3, 3, 20, 0), 960)
        stats = statsCompute(settings, emptyList(), emptyList(), backfilled, now)
        assertEquals(5, stats.fasts.fastDays)
        assertEquals(5, stats.fasts.currentStreakDays)
        assertEquals(5, stats.fasts.longestStreakDays)
        assertEquals("current 5 $MIDDLE_DOT longest 5", stats.fasts.streakText)

        val lateLocal = Timestamp.fromLocalDate(LocalDate.of(2026, 3, 2), 0, 30, 120)
        val earlyUtc = Timestamp.fromLocalDate(LocalDate.of(2026, 3, 1), 20, 0, 0)
        val offsetFasts = listOf(
            completedFast(1, earlyUtc, 600),
            completedFast(2, lateLocal, 600),
        )
        val offsetStats = statsCompute(settings, emptyList(), emptyList(), offsetFasts, stts(2026, 3, 4, 20, 0))
        assertEquals(2, offsetStats.fasts.fastDays)
        assertEquals(2, offsetStats.fasts.currentStreakDays)
        assertEquals(1, offsetStats.fasts.weekdayCounts[LocalDate.of(2026, 3, 1).weekday().ordinal])
        assertEquals(1, offsetStats.fasts.weekdayCounts[LocalDate.of(2026, 3, 2).weekday().ordinal])
    }

    @Test
    fun intakeQuantilesRollingTrendAdherenceAndWeekday() {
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
            Meal.manual(stts(2026, 3, 3, 12, 0), 2200),
            Meal.manual(stts(2026, 3, 4, 9, 0), 2000),
            Meal.manual(stts(2026, 2, 24, 12, 0), 2100),
            Meal.manual(stts(2026, 2, 23, 12, 0), 1500),
            Meal.manual(stts(2026, 2, 22, 12, 0), 1900),
        )
        val stats = statsCompute(settings, meals, emptyList(), emptyList(), now)
        val intake = stats.intake
        assertEquals(6, intake.loggedDays)
        assertEquals("1,825", intake.p25Text)
        assertEquals("1,950", intake.medianText)
        assertEquals("2,075", intake.p75Text)
        assertEquals(2000.0, intake.rollingAvgKcal!!, 1e-9)
        assertEquals(5500.0 / 3.0, intake.priorAvgKcal!!, 1e-9)
        assertEquals("2,000 kcal", intake.rollingAvgText)
        assertEquals("vs prior 7 d +167 kcal", intake.rollingTrendText)
        assertEquals(3, intake.weekLoggedDays)
        assertEquals(2, intake.weekOnBudgetDays)
        assertEquals(200.0 / 3.0, intake.weekAdherencePercent!!, 0.01)
        assertEquals("2 / 3 d $MIDDLE_DOT 67% on budget", intake.adherenceText)
        assertEquals(2150.0, intake.weekdayMaxKcal, 1e-9)
        assertEquals(1650.0, intake.weekdayAvgKcal[LocalDate.of(2026, 3, 2).weekday().ordinal]!!, 1e-9)

        val empty = statsCompute(settings, emptyList(), emptyList(), emptyList(), now).intake
        assertEquals(0, empty.loggedDays)
        assertEquals(EM_DASH, empty.p25Text)
        assertEquals(EM_DASH, empty.medianText)
        assertEquals(EM_DASH, empty.p75Text)
        assertEquals(EM_DASH, empty.rollingAvgText)
        assertEquals("no intake logged in the last 7 days", empty.rollingTrendText)
        assertEquals("no days logged this week", empty.adherenceText)
    }

    @Test
    fun openFastExcludedFromFastStats() {
        val settings = statsSettings()
        val now = stts(2026, 3, 4, 20, 0)
        val open = startFast(stts(2026, 3, 4, 0, 0), 16 * 60)
        val stats = statsCompute(settings, emptyList(), emptyList(), listOf(open), now)
        assertFalse(stats.fasts.hasFasts)
        assertEquals("no completed fasts", stats.fasts.countText)
        assertEquals(EM_DASH, stats.fasts.streakText)
        assertEquals(0, stats.fasts.fastDays)
    }
}
