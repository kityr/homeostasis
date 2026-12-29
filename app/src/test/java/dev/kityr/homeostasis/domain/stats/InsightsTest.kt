package dev.kityr.homeostasis.domain.stats

import dev.kityr.homeostasis.domain.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class InsightsTest {
    private fun d(month: Int, day: Int) = LocalDate.of(2026, month, day)

    @Test
    fun quantilesInterpolateSortedValues() {
        assertNull(quantiles(emptyList()))
        val single = assertNotNull(quantiles(listOf(42.0)))
        assertEquals(42.0, single.p25, 1e-9)
        assertEquals(42.0, single.p50, 1e-9)
        assertEquals(42.0, single.p75, 1e-9)
        assertEquals(42.0, single.mean, 1e-9)

        val q = assertNotNull(quantiles(listOf(40.0, 10.0, 30.0, 20.0)))
        assertEquals(17.5, q.p25, 1e-9)
        assertEquals(25.0, q.p50, 1e-9)
        assertEquals(32.5, q.p75, 1e-9)
        assertEquals(25.0, q.mean, 1e-9)

        val pair = assertNotNull(quantiles(listOf(10.0, 20.0)))
        assertEquals(12.5, pair.p25, 1e-9)
        assertEquals(15.0, pair.p50, 1e-9)
        assertEquals(17.5, pair.p75, 1e-9)
    }

    @Test
    fun streakAllowsOneMissedDayAndBreaksOnTwo() {
        val today = d(3, 10)
        val consecutive = fastDayStreak(
            listOf(d(3, 7), d(3, 8), d(3, 9), d(3, 10)),
            today,
        )
        assertEquals(4, consecutive.fastDays)
        assertEquals(4, consecutive.currentDays)
        assertEquals(4, consecutive.longestDays)

        val oneMissed = fastDayStreak(
            listOf(d(3, 6), d(3, 8), d(3, 10)),
            today,
        )
        assertEquals(3, oneMissed.fastDays)
        assertEquals(3, oneMissed.currentDays)
        assertEquals(3, oneMissed.longestDays)

        val broken = fastDayStreak(
            listOf(d(3, 1), d(3, 2), d(3, 3), d(3, 6), d(3, 7)),
            today,
        )
        assertEquals(5, broken.fastDays)
        assertEquals(0, broken.currentDays)
        assertEquals(3, broken.longestDays)

        val duplicates = fastDayStreak(
            listOf(d(3, 9), d(3, 9), d(3, 10)),
            today,
        )
        assertEquals(2, duplicates.fastDays)
        assertEquals(2, duplicates.currentDays)
        assertEquals(2, duplicates.longestDays)
    }

    @Test
    fun currentStreakSurvivesGraceDayThenResets() {
        val onGraceDay = fastDayStreak(
            listOf(d(3, 6), d(3, 7)),
            d(3, 9),
        )
        assertEquals(2, onGraceDay.currentDays)
        assertEquals(2, onGraceDay.longestDays)

        val afterGrace = fastDayStreak(
            listOf(d(3, 6), d(3, 7)),
            d(3, 10),
        )
        assertEquals(0, afterGrace.currentDays)
        assertEquals(2, afterGrace.longestDays)
    }

    @Test
    fun fastInsightsWeekdayAndWindowAverages() {
        val today = d(3, 10)
        val records = listOf(
            FastDayDuration(d(3, 8), 960),
            FastDayDuration(d(3, 8), 1000),
            FastDayDuration(d(1, 25), 840),
            FastDayDuration(d(1, 24), 720),
            FastDayDuration(d(1, 5), 600),
        )
        val insights = fastInsights(records, today)
        assertEquals(4, insights.fastDays)
        assertEquals(1, insights.currentStreakDays)
        assertEquals(2, insights.longestStreakDays)
        assertEquals(980.0, insights.recentAvgMin!!, 1e-9)
        assertEquals(780.0, insights.priorAvgMin!!, 1e-9)
        val q = assertNotNull(insights.durationQuantiles)
        assertEquals(840.0, q.p50, 1e-9)
        assertEquals(824.0, q.mean, 1e-9)
        assertEquals(2, insights.weekdayDays[d(3, 8).weekday().ordinal])
        assertEquals(4, insights.weekdayDays.sum())
    }

    @Test
    fun intakeInsightsQuantilesAdherenceAndWeekdayAverages() {
        val today = d(3, 4)
        val weekStart = d(3, 2)
        val points = listOf(
            DailyIntakePoint(d(3, 2), 1800.0),
            DailyIntakePoint(d(3, 3), 2200.0),
            DailyIntakePoint(d(3, 4), 2000.0),
            DailyIntakePoint(d(2, 24), 2100.0),
            DailyIntakePoint(d(2, 23), 1500.0),
            DailyIntakePoint(d(2, 22), 1900.0),
            DailyIntakePoint(d(3, 5), 9999.0),
        )
        val insights = intakeInsights(points, today, 2000.0, weekStart)
        assertEquals(6, insights.loggedDays)
        val q = assertNotNull(insights.intakeQuantiles)
        assertEquals(1825.0, q.p25, 1e-9)
        assertEquals(1950.0, q.p50, 1e-9)
        assertEquals(2075.0, q.p75, 1e-9)
        assertEquals(3, insights.weekLoggedDays)
        assertEquals(2, insights.weekOnBudgetDays)
        assertEquals(200.0 / 3.0, insights.weekAdherencePercent!!, 1e-9)
        assertEquals(2000.0, insights.recentAvgKcal!!, 1e-9)
        assertEquals(5500.0 / 3.0, insights.priorAvgKcal!!, 1e-9)
        assertEquals(1650.0, insights.weekdayAvgKcal[d(3, 2).weekday().ordinal]!!, 1e-9)
        assertEquals(2150.0, insights.weekdayAvgKcal[d(3, 3).weekday().ordinal]!!, 1e-9)
        assertEquals(4, insights.weekdayAvgKcal.count { it != null })
    }

    @Test
    fun intakeInsightsWithoutBudgetOrData() {
        val today = d(3, 4)
        val empty = intakeInsights(emptyList(), today, 2000.0, d(3, 2))
        assertEquals(0, empty.loggedDays)
        assertNull(empty.intakeQuantiles)
        assertNull(empty.weekAdherencePercent)
        assertNull(empty.recentAvgKcal)
        assertNull(empty.priorAvgKcal)

        val points = listOf(DailyIntakePoint(d(3, 4), 1500.0))
        val noBudget = intakeInsights(points, today, null, d(3, 2))
        assertNull(noBudget.weekAdherencePercent)
        assertEquals(0, noBudget.weekOnBudgetDays)
        assertEquals(1, noBudget.weekLoggedDays)
    }
}
