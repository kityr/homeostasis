package dev.kityr.homeostasis.domain.goal

import dev.kityr.homeostasis.domain.model.Goal
import dev.kityr.homeostasis.domain.model.GoalBasis
import dev.kityr.homeostasis.domain.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GoalTest {
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    @Test
    fun deriveHelpers() {
        val today = d(2026, 3, 2)

        assertEquals(today.addDays(140), deriveDate(today, 90.0, 80.0, -0.5))
        assertEquals(today, deriveDate(today, 80.0, 80.0, -0.5))
        assertNull(deriveDate(today, 90.0, 80.0, 0.0))
        assertNull(deriveDate(today, 90.0, 80.0, 0.5))

        assertEquals(-0.5, assertNotNull(deriveRate(today, 90.0, 80.0, today.addDays(140))), 1e-4)
        assertNull(deriveRate(today, 90.0, 80.0, today))
        assertNull(deriveRate(today, 90.0, 80.0, today.addDays(-1)))
        assertEquals(0.0, assertNotNull(deriveRate(today, 80.0, 80.0, today.addDays(30))), 1e-6)
    }

    @Test
    fun fromRateAndDate() {
        val today = d(2026, 3, 2)
        val g = goalFromRate(80.0, -0.5, today, 90.0)
        assertEquals(GoalBasis.RATE, g.basis)
        assertEquals(today.addDays(140), g.targetDate)

        val dGoal = goalFromDate(80.0, today.addDays(100), today, 90.0)
        assertEquals(GoalBasis.DATE, dGoal.basis)
        assertEquals(-0.7, dGoal.rateKgPerWeek, 1e-4)
    }

    @Test
    fun requestedRateNotices() {
        val today = d(2026, 3, 2)

        val opposes = goalFromRate(80.0, 0.5, today, 90.0)
        assertEquals(today, opposes.targetDate)
        var req = goalRequestedRate(opposes, today, 90.0)
        assertEquals(GoalNotice.RATE_OPPOSES_GOAL, req.notice)
        assertEquals(0.0, req.rateKgPerWeek, 1e-6)
        assertFalse(req.hasDate)

        val reached = goalFromRate(80.0, -0.5, today, 80.0)
        req = goalRequestedRate(reached, today, 80.0)
        assertEquals(GoalNotice.TARGET_REACHED, req.notice)
        assertTrue(req.hasDate)
        assertEquals(today, req.date)

        val zeroRate = goalFromRate(80.0, 0.0, today, 90.0)
        req = goalRequestedRate(zeroRate, today, 90.0)
        assertEquals(GoalNotice.NONE, req.notice)
        assertEquals(0.0, req.rateKgPerWeek, 1e-6)
        assertFalse(req.hasDate)

        val past = Goal(
            targetWeightKg = 80.0,
            rateKgPerWeek = 0.0,
            targetDate = today.addDays(-5),
            basis = GoalBasis.DATE,
        )
        req = goalRequestedRate(past, today, 90.0)
        assertEquals(GoalNotice.TARGET_DATE_IN_PAST, req.notice)
        assertTrue(req.hasDate)
        assertEquals(today, req.date)
        assertEquals(-70.0, req.rateKgPerWeek, 1e-3)
    }
}
