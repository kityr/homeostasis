package dev.kityr.homeostasis.domain.budget

import dev.kityr.homeostasis.domain.goal.DAILY_DELTA_PER_RATE
import dev.kityr.homeostasis.domain.goal.DAYS_PER_WEEK
import dev.kityr.homeostasis.domain.goal.GOAL_REACHED_EPSILON_KG
import dev.kityr.homeostasis.domain.goal.GoalNotice
import dev.kityr.homeostasis.domain.goal.deriveDate
import dev.kityr.homeostasis.domain.goal.goalRequestedRate
import dev.kityr.homeostasis.domain.model.Goal
import dev.kityr.homeostasis.domain.model.Sex
import dev.kityr.homeostasis.domain.model.WeekBudget
import dev.kityr.homeostasis.domain.time.LocalDate
import kotlin.math.abs

const val INTAKE_FLOOR_FEMALE = 1200.0
const val INTAKE_FLOOR_MALE = 1500.0
const val MAX_DEFICIT_FRACTION = 0.25

enum class BudgetClamp { NONE, INTAKE_FLOOR, MAX_DEFICIT }

data class BudgetPlan(
    val tdeeKcal: Double,
    val floorKcal: Double,
    val minSafeBudgetKcal: Double,
    val reached: Boolean,
    val requestedRateKgPerWeek: Double,
    val requestedDailyDeltaKcal: Double,
    val requestedDate: LocalDate?,
    val rateKgPerWeek: Double,
    val dailyDeltaKcal: Double,
    val targetDate: LocalDate?,
    val dailyBudgetKcal: Double,
    val weeklyBudgetKcal: Double,
    val clamped: BudgetClamp,
    val notice: GoalNotice,
)

fun intakeFloorKcal(sex: Sex): Double =
    if (sex == Sex.FEMALE) INTAKE_FLOOR_FEMALE else INTAKE_FLOOR_MALE

fun computeBudget(
    sex: Sex,
    tdeeKcal: Double,
    trendWeightKg: Double,
    goal: Goal,
    today: LocalDate,
): BudgetPlan {
    val floorKcal = intakeFloorKcal(sex)
    val maxDeficitBudget = tdeeKcal * (1.0 - MAX_DEFICIT_FRACTION)
    val minSafe = if (floorKcal > maxDeficitBudget) floorKcal else maxDeficitBudget

    val request = goalRequestedRate(goal, today, trendWeightKg)
    val reached = abs(goal.targetWeightKg - trendWeightKg) < GOAL_REACHED_EPSILON_KG

    val requestedDelta = request.rateKgPerWeek * DAILY_DELTA_PER_RATE
    val requestedBudget = tdeeKcal + requestedDelta

    val clamp = if (requestedBudget < minSafe) {
        if (floorKcal >= maxDeficitBudget) BudgetClamp.INTAKE_FLOOR else BudgetClamp.MAX_DEFICIT
    } else {
        BudgetClamp.NONE
    }

    if (clamp != BudgetClamp.NONE) {
        val budget = minSafe
        val delta = budget - tdeeKcal
        val rate = delta / DAILY_DELTA_PER_RATE
        val targetDate = deriveDate(today, trendWeightKg, goal.targetWeightKg, rate)
        return BudgetPlan(
            tdeeKcal = tdeeKcal,
            floorKcal = floorKcal,
            minSafeBudgetKcal = minSafe,
            reached = reached,
            requestedRateKgPerWeek = request.rateKgPerWeek,
            requestedDailyDeltaKcal = requestedDelta,
            requestedDate = if (request.hasDate) request.date else null,
            rateKgPerWeek = rate,
            dailyDeltaKcal = delta,
            targetDate = targetDate,
            dailyBudgetKcal = budget,
            weeklyBudgetKcal = budget * DAYS_PER_WEEK,
            clamped = clamp,
            notice = request.notice,
        )
    }

    return BudgetPlan(
        tdeeKcal = tdeeKcal,
        floorKcal = floorKcal,
        minSafeBudgetKcal = minSafe,
        reached = reached,
        requestedRateKgPerWeek = request.rateKgPerWeek,
        requestedDailyDeltaKcal = requestedDelta,
        requestedDate = if (request.hasDate) request.date else null,
        rateKgPerWeek = request.rateKgPerWeek,
        dailyDeltaKcal = requestedDelta,
        targetDate = if (request.hasDate) request.date else null,
        dailyBudgetKcal = requestedBudget,
        weeklyBudgetKcal = requestedBudget * DAYS_PER_WEEK,
        clamped = clamp,
        notice = request.notice,
    )
}

data class DayIntake(val date: LocalDate, val intakeKcal: Double)

data class DayStatus(
    val date: LocalDate,
    val intakeKcal: Double,
    val budgetKcal: Double,
    val deltaKcal: Double,
    val isFuture: Boolean,
)

data class WeeklyTracker(
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val dailyBudgetKcal: Double,
    val weeklyBudgetKcal: Double,
    val weekIntakeKcal: Double,
    val remainingKcal: Double,
    val days: List<DayStatus>,
)

fun weeklyTrackerForWeek(
    weekStartDate: LocalDate,
    dailyBudgetKcal: Double,
    today: LocalDate,
    intakes: List<DayIntake>,
): WeeklyTracker {
    val weekStart = weekStartDate.isoWeekStart()
    val weekEnd = weekStart.addDays(6)
    val totals = DoubleArray(7)
    for (intake in intakes) {
        if (intake.date >= weekStart && intake.date <= weekEnd) {
            val index = intake.date.daysSince(weekStart)
            if (index in 0..6) {
                totals[index] += if (intake.intakeKcal > 0.0) intake.intakeKcal else 0.0
            }
        }
    }

    var weekIntake = 0.0
    val days = ArrayList<DayStatus>(7)
    for (i in 0..6) {
        val date = weekStart.addDays(i)
        val intake = totals[i]
        weekIntake += intake
        days.add(
            DayStatus(
                date = date,
                intakeKcal = intake,
                budgetKcal = dailyBudgetKcal,
                deltaKcal = intake - dailyBudgetKcal,
                isFuture = date > today,
            ),
        )
    }
    val weeklyBudget = dailyBudgetKcal * DAYS_PER_WEEK
    return WeeklyTracker(
        weekStart = weekStart,
        weekEnd = weekEnd,
        dailyBudgetKcal = dailyBudgetKcal,
        weeklyBudgetKcal = weeklyBudget,
        weekIntakeKcal = weekIntake,
        remainingKcal = weeklyBudget - weekIntake,
        days = days,
    )
}

fun weeklyTracker(
    today: LocalDate,
    dailyBudgetKcal: Double,
    intakes: List<DayIntake>,
): WeeklyTracker = weeklyTrackerForWeek(today.isoWeekStart(), dailyBudgetKcal, today, intakes)

fun weekBudgetWeeklyKcal(dailyBudgetKcal: Double): Double = dailyBudgetKcal * DAYS_PER_WEEK

data class WeekLock(val budget: WeekBudget, val changed: Boolean)

fun weekBudgetLockForWeek(
    existing: WeekBudget?,
    today: LocalDate,
    compute: () -> Double,
): WeekLock {
    val weekStart = today.isoWeekStart()
    if (existing != null && existing.present && existing.weekStart == weekStart) {
        return WeekLock(existing, false)
    }
    return WeekLock(
        WeekBudget(
            present = true,
            weekStart = weekStart,
            dailyBudgetKcal = compute(),
        ),
        true,
    )
}

fun weekBudgetTracker(
    budget: WeekBudget,
    today: LocalDate,
    intakes: List<DayIntake>,
): WeeklyTracker = weeklyTrackerForWeek(
    budget.weekStart ?: today.isoWeekStart(),
    budget.dailyBudgetKcal,
    today,
    intakes,
)
