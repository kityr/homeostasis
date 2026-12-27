package dev.kityr.homeostasis.domain.goal

import dev.kityr.homeostasis.domain.format.cRound
import dev.kityr.homeostasis.domain.model.Goal
import dev.kityr.homeostasis.domain.model.GoalBasis
import dev.kityr.homeostasis.domain.time.LocalDate
import kotlin.math.abs

const val KCAL_PER_KG = 7700.0
const val DAYS_PER_WEEK = 7.0
const val DAILY_DELTA_PER_RATE = KCAL_PER_KG / DAYS_PER_WEEK
const val GOAL_REACHED_EPSILON_KG = 0.05

enum class GoalNotice { NONE, TARGET_REACHED, TARGET_DATE_IN_PAST, RATE_OPPOSES_GOAL }

data class GoalRequest(
    val rateKgPerWeek: Double,
    val hasDate: Boolean,
    val date: LocalDate,
    val notice: GoalNotice,
)

fun deriveDate(
    today: LocalDate,
    currentKg: Double,
    targetKg: Double,
    rateKgPerWeek: Double,
): LocalDate? {
    val delta = targetKg - currentKg
    if (abs(delta) < GOAL_REACHED_EPSILON_KG) return today
    if (rateKgPerWeek == 0.0) return null
    if ((rateKgPerWeek > 0.0) != (delta > 0.0)) return null
    val days = cRound(delta / rateKgPerWeek * DAYS_PER_WEEK).toInt().coerceAtLeast(1)
    return today.addDays(days)
}

fun deriveRate(
    today: LocalDate,
    currentKg: Double,
    targetKg: Double,
    targetDate: LocalDate,
): Double? {
    val delta = targetKg - currentKg
    if (abs(delta) < GOAL_REACHED_EPSILON_KG) return 0.0
    val days = targetDate.daysSince(today)
    if (days <= 0) return null
    return delta * DAYS_PER_WEEK / days.toDouble()
}

fun goalFromRate(
    targetWeightKg: Double,
    rateKgPerWeek: Double,
    today: LocalDate,
    currentKg: Double,
): Goal = Goal(
    targetWeightKg = targetWeightKg,
    rateKgPerWeek = rateKgPerWeek,
    targetDate = deriveDate(today, currentKg, targetWeightKg, rateKgPerWeek) ?: today,
    basis = GoalBasis.RATE,
)

fun goalFromDate(
    targetWeightKg: Double,
    targetDate: LocalDate,
    today: LocalDate,
    currentKg: Double,
): Goal = Goal(
    targetWeightKg = targetWeightKg,
    rateKgPerWeek = deriveRate(today, currentKg, targetWeightKg, targetDate) ?: 0.0,
    targetDate = targetDate,
    basis = GoalBasis.DATE,
)

fun goalRequestedRate(goal: Goal, today: LocalDate, currentKg: Double): GoalRequest {
    val delta = goal.targetWeightKg - currentKg
    if (abs(delta) < GOAL_REACHED_EPSILON_KG) {
        return GoalRequest(
            rateKgPerWeek = 0.0,
            hasDate = true,
            date = today,
            notice = GoalNotice.TARGET_REACHED,
        )
    }
    if (goal.basis == GoalBasis.RATE) {
        val rate = goal.rateKgPerWeek
        if (rate == 0.0) {
            return GoalRequest(0.0, false, today, GoalNotice.NONE)
        }
        if ((rate > 0.0) != (delta > 0.0)) {
            return GoalRequest(0.0, false, today, GoalNotice.RATE_OPPOSES_GOAL)
        }
        val date = deriveDate(today, currentKg, goal.targetWeightKg, rate)
        return GoalRequest(
            rateKgPerWeek = rate,
            hasDate = date != null,
            date = date ?: today,
            notice = GoalNotice.NONE,
        )
    }
    val days = goal.targetDate.daysSince(today)
    return if (days <= 0) {
        GoalRequest(
            rateKgPerWeek = delta * DAYS_PER_WEEK,
            hasDate = true,
            date = today,
            notice = GoalNotice.TARGET_DATE_IN_PAST,
        )
    } else {
        GoalRequest(
            rateKgPerWeek = delta * DAYS_PER_WEEK / days.toDouble(),
            hasDate = true,
            date = goal.targetDate,
            notice = GoalNotice.NONE,
        )
    }
}
