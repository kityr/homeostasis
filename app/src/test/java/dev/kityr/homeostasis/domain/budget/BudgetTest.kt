package dev.kityr.homeostasis.domain.budget

import dev.kityr.homeostasis.domain.goal.GoalNotice
import dev.kityr.homeostasis.domain.goal.goalFromDate
import dev.kityr.homeostasis.domain.goal.goalFromRate
import dev.kityr.homeostasis.domain.model.Goal
import dev.kityr.homeostasis.domain.model.GoalBasis
import dev.kityr.homeostasis.domain.model.Sex
import dev.kityr.homeostasis.domain.model.WeekBudget
import dev.kityr.homeostasis.domain.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BudgetTest {
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)
    private val today = d(2026, 3, 2)

    @Test
    fun rateBased() {
        val goal = goalFromRate(80.0, -0.5, today, 90.0)
        val plan = computeBudget(Sex.MALE, 2600.0, 90.0, goal, today)
        assertEquals(-0.5, plan.requestedRateKgPerWeek, 1e-4)
        assertEquals(-550.0, plan.requestedDailyDeltaKcal, 1e-2)
        assertEquals(-550.0, plan.dailyDeltaKcal, 1e-2)
        assertEquals(2050.0, plan.dailyBudgetKcal, 1e-2)
        assertEquals(14350.0, plan.weeklyBudgetKcal, 1e-1)
        assertEquals(BudgetClamp.NONE, plan.clamped)
        assertEquals(GoalNotice.NONE, plan.notice)
        assertFalse(plan.reached)
        assertEquals(today.addDays(140), plan.targetDate)
    }

    @Test
    fun dateBasedMaxDeficit() {
        val goal = goalFromDate(80.0, today.addDays(100), today, 90.0)
        assertEquals(-0.7, goal.rateKgPerWeek, 1e-4)
        val plan = computeBudget(Sex.MALE, 2600.0, 90.0, goal, today)
        assertEquals(-0.7, plan.requestedRateKgPerWeek, 1e-4)
        assertEquals(-770.0, plan.requestedDailyDeltaKcal, 1e-2)
        assertEquals(today.addDays(100), plan.requestedDate)
        assertEquals(BudgetClamp.MAX_DEFICIT, plan.clamped)
        assertEquals(1950.0, plan.dailyBudgetKcal, 1e-2)
        assertEquals(-650.0, plan.dailyDeltaKcal, 1e-2)
        assertEquals(-650.0 / 1100.0, plan.rateKgPerWeek, 1e-4)
        assertEquals(today.addDays(118), plan.targetDate)
        assertEquals(13650.0, plan.weeklyBudgetKcal, 1e-1)
    }

    @Test
    fun modestDeficitUnclamped() {
        val goal = goalFromDate(88.0, today.addDays(100), today, 90.0)
        val plan = computeBudget(Sex.MALE, 2600.0, 90.0, goal, today)
        assertEquals(BudgetClamp.NONE, plan.clamped)
        assertEquals(-0.14, plan.rateKgPerWeek, 1e-4)
        assertEquals(-154.0, plan.dailyDeltaKcal, 1e-2)
        assertEquals(2446.0, plan.dailyBudgetKcal, 1e-2)
        assertEquals(today.addDays(100), plan.targetDate)
    }

    @Test
    fun femaleFloor() {
        val goal = goalFromRate(55.0, -1.0, today, 60.0)
        val plan = computeBudget(Sex.FEMALE, 1500.0, 60.0, goal, today)
        assertEquals(1200.0, plan.floorKcal, 1e-3)
        assertEquals(1200.0, plan.minSafeBudgetKcal, 1e-3)
        assertEquals(BudgetClamp.INTAKE_FLOOR, plan.clamped)
        assertEquals(-1100.0, plan.requestedDailyDeltaKcal, 1e-2)
        assertEquals(1200.0, plan.dailyBudgetKcal, 1e-2)
        assertEquals(-300.0, plan.dailyDeltaKcal, 1e-2)
        assertEquals(-300.0 / 1100.0, plan.rateKgPerWeek, 1e-4)
    }

    @Test
    fun maleFloor() {
        val goal = goalFromRate(55.0, -1.0, today, 60.0)
        val plan = computeBudget(Sex.MALE, 1900.0, 60.0, goal, today)
        assertEquals(1500.0, plan.floorKcal, 1e-3)
        assertEquals(1500.0, plan.minSafeBudgetKcal, 1e-3)
        assertEquals(BudgetClamp.INTAKE_FLOOR, plan.clamped)
        assertEquals(1500.0, plan.dailyBudgetKcal, 1e-2)
        assertEquals(-400.0, plan.dailyDeltaKcal, 1e-2)
    }

    @Test
    fun maleMaxDeficit() {
        val goal = goalFromRate(70.0, -1.0, today, 80.0)
        val plan = computeBudget(Sex.MALE, 2200.0, 80.0, goal, today)
        assertEquals(1650.0, plan.minSafeBudgetKcal, 1e-3)
        assertEquals(BudgetClamp.MAX_DEFICIT, plan.clamped)
        assertEquals(1650.0, plan.dailyBudgetKcal, 1e-2)
        assertEquals(-550.0, plan.dailyDeltaKcal, 1e-2)
    }

    @Test
    fun floorOnMaintenanceLowTdee() {
        val goal = goalFromRate(70.0, 0.0, today, 70.0)
        val plan = computeBudget(Sex.FEMALE, 1000.0, 70.0, goal, today)
        assertTrue(plan.reached)
        assertEquals(GoalNotice.TARGET_REACHED, plan.notice)
        assertEquals(1200.0, plan.dailyBudgetKcal, 1e-2)
    }

    @Test
    fun targetReached() {
        val goal = goalFromRate(80.0, -0.5, today, 80.0)
        val plan = computeBudget(Sex.MALE, 2600.0, 80.0, goal, today)
        assertTrue(plan.reached)
        assertEquals(GoalNotice.TARGET_REACHED, plan.notice)
        assertEquals(2600.0, plan.dailyBudgetKcal, 1e-2)
        assertEquals(0.0, plan.dailyDeltaKcal, 1e-3)
        assertEquals(today, plan.targetDate)
        assertEquals(BudgetClamp.NONE, plan.clamped)
    }

    @Test
    fun rateOpposes() {
        val goal = goalFromRate(80.0, 0.5, today, 90.0)
        assertEquals(today, goal.targetDate)
        val plan = computeBudget(Sex.MALE, 2600.0, 90.0, goal, today)
        assertEquals(GoalNotice.RATE_OPPOSES_GOAL, plan.notice)
        assertEquals(0.0, plan.rateKgPerWeek, 1e-4)
        assertEquals(2600.0, plan.dailyBudgetKcal, 1e-2)
        assertEquals(null, plan.targetDate)
    }

    @Test
    fun pastTargetDate() {
        val goal = Goal(
            targetWeightKg = 80.0,
            rateKgPerWeek = 0.0,
            targetDate = today.addDays(-5),
            basis = GoalBasis.DATE,
        )
        val plan = computeBudget(Sex.MALE, 2600.0, 90.0, goal, today)
        assertEquals(GoalNotice.TARGET_DATE_IN_PAST, plan.notice)
        assertEquals(BudgetClamp.MAX_DEFICIT, plan.clamped)
        assertEquals(1950.0, plan.dailyBudgetKcal, 1e-2)
        assertEquals(-650.0 / 1100.0, plan.rateKgPerWeek, 1e-4)
        assertNotNull(plan.targetDate)
        assertTrue(plan.targetDate!! > today)
    }

    @Test
    fun weightGainNoClamp() {
        val goal = goalFromRate(70.0, 0.25, today, 65.0)
        val plan = computeBudget(Sex.FEMALE, 1800.0, 65.0, goal, today)
        assertEquals(BudgetClamp.NONE, plan.clamped)
        assertEquals(275.0, plan.dailyDeltaKcal, 1e-2)
        assertEquals(2075.0, plan.dailyBudgetKcal, 1e-2)
        assertEquals(today.addDays(140), plan.targetDate)
    }

    @Test
    fun weeklyTracker() {
        val intakes = listOf(
            DayIntake(d(2026, 3, 1), 9999.0),
            DayIntake(d(2026, 3, 2), 1900.0),
            DayIntake(d(2026, 3, 3), 2500.0),
            DayIntake(d(2026, 3, 4), 1600.0),
            DayIntake(d(2026, 3, 9), 9999.0),
        )
        val t = weeklyTracker(today, 2000.0, intakes)
        assertEquals(d(2026, 3, 2), t.weekStart)
        assertEquals(d(2026, 3, 8), t.weekEnd)
        assertEquals(d(2026, 3, 2), t.days[0].date)
        assertEquals(d(2026, 3, 8), t.days[6].date)
        assertEquals(6000.0, t.weekIntakeKcal, 1e-3)
        assertEquals(14000.0, t.weeklyBudgetKcal, 1e-3)
        assertEquals(8000.0, t.remainingKcal, 1e-3)
        assertEquals(-100.0, t.days[0].deltaKcal, 1e-3)
        assertEquals(500.0, t.days[1].deltaKcal, 1e-3)
        assertEquals(-400.0, t.days[2].deltaKcal, 1e-3)
        assertEquals(0.0, t.days[3].intakeKcal, 1e-3)
        assertEquals(-2000.0, t.days[3].deltaKcal, 1e-3)
        assertTrue(t.days[3].isFuture)
        assertFalse(t.days[0].isFuture)
    }

    @Test
    fun overshootLightDay() {
        val today4 = d(2026, 3, 4)
        val intakes = listOf(
            DayIntake(d(2026, 3, 2), 3200.0),
            DayIntake(d(2026, 3, 3), 1700.0),
            DayIntake(d(2026, 3, 4), 1700.0),
        )
        val t = weeklyTracker(today4, 2000.0, intakes)
        assertEquals(1200.0, t.days[0].deltaKcal, 1e-3)
        assertEquals(-300.0, t.days[1].deltaKcal, 1e-3)
        assertEquals(14000.0 - 6600.0, t.remainingKcal, 1e-3)
        assertTrue(t.remainingKcal > 0.0)
    }

    @Test
    fun overspendNoRollover() {
        val intakes = listOf(DayIntake(d(2026, 3, 8), 15000.0))
        val t = weeklyTracker(d(2026, 3, 8), 2000.0, intakes)
        assertEquals(-1000.0, t.remainingKcal, 1e-3)
        val next = weeklyTracker(d(2026, 3, 9), 2000.0, intakes)
        assertEquals(0.0, next.weekIntakeKcal, 1e-3)
        assertEquals(14000.0, next.remainingKcal, 1e-3)
    }

    @Test
    fun weekLock() {
        val monday = d(2026, 3, 2)
        val empty = WeekBudget()
        var lock = weekBudgetLockForWeek(empty, monday) { 2000.0 }
        assertTrue(lock.changed)
        assertTrue(lock.budget.present)
        assertEquals(monday, lock.budget.weekStart)
        assertEquals(2000.0, lock.budget.dailyBudgetKcal, 1e-3)
        assertEquals(14000.0, weekBudgetWeeklyKcal(lock.budget.dailyBudgetKcal), 1e-3)

        var same = weekBudgetLockForWeek(lock.budget, d(2026, 3, 4)) { 1800.0 }
        assertFalse(same.changed)
        assertEquals(monday, same.budget.weekStart)
        assertEquals(2000.0, same.budget.dailyBudgetKcal, 1e-3)

        same = weekBudgetLockForWeek(lock.budget, d(2026, 3, 8)) { 1700.0 }
        assertFalse(same.changed)
        assertEquals(2000.0, same.budget.dailyBudgetKcal, 1e-3)

        val refreshed = weekBudgetLockForWeek(lock.budget, d(2026, 3, 9)) { 1900.0 }
        assertTrue(refreshed.changed)
        assertEquals(d(2026, 3, 9), refreshed.budget.weekStart)
        assertEquals(1900.0, refreshed.budget.dailyBudgetKcal, 1e-3)

        val t = weekBudgetTracker(lock.budget, d(2026, 3, 4), emptyList())
        assertEquals(monday, t.weekStart)
        assertEquals(2000.0, t.dailyBudgetKcal, 1e-3)
    }
}
