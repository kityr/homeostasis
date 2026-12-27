package dev.kityr.homeostasis.domain.trend

import dev.kityr.homeostasis.domain.goal.GOAL_REACHED_EPSILON_KG
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sqrt

const val OBSERVATION_SIGMA_KG = 0.35
const val RATE_NOISE_KG_PER_DAY2 = 0.03
const val INITIAL_RATE_SIGMA_KG_PER_DAY = 0.15
const val OUTLIER_GATE_SIGMA = 3.0
const val MIN_POINTS = 2
const val STALE_AFTER_DAYS = 7
const val DAMPING_HORIZON_DAYS = 90
const val DAMPING_FACTOR = 0.7
const val MAX_ETA_DAYS = 36500

data class WeightSample(val date: LocalDate, val kg: Double) {
    companion object {
        fun fromTimestamp(at: Timestamp, kg: Double): WeightSample =
            WeightSample(at.localDate, kg)
    }
}

enum class TrendStatus { INSUFFICIENT_DATA, STALE, READY }

data class TrendEstimate(
    val weightKg: Double,
    val rateKgPerWeek: Double,
    val rateKgPerDay: Double,
    val sigmaKg: Double,
    val bandLowKg: Double,
    val bandHighKg: Double,
)

data class TrendPoint(
    val date: LocalDate,
    val weightKg: Double,
    val sigmaKg: Double,
    val rateKgPerWeek: Double,
)

data class GoalLine(
    val startDate: LocalDate,
    val startWeightKg: Double,
    val goalDate: LocalDate,
    val goalWeightKg: Double,
)

data class GoalProjection(
    val goalWeightKg: Double,
    val goalDate: LocalDate,
    val hasEta: Boolean,
    val etaDate: LocalDate?,
    val projectedWeightKg: Double,
    val onTrack: Boolean,
    val deviationKg: Double,
)

data class Trend(
    val status: TrendStatus,
    val asOf: LocalDate,
    val hasLastWeighIn: Boolean,
    val lastWeighIn: LocalDate?,
    val staleDays: Int,
    val acceptedPoints: Int,
    val rejectedPoints: Int,
    val hasEstimate: Boolean,
    val estimate: TrendEstimate?,
    val daily: List<TrendPoint>,
    val cov00: Double,
    val cov01: Double,
    val cov11: Double,
)

private class State(
    var w: Double,
    var r: Double,
    var p00: Double,
    var p01: Double,
    var p11: Double,
) {
    fun predict(dt: Double) {
        val q = RATE_NOISE_KG_PER_DAY2 * RATE_NOISE_KG_PER_DAY2
        val dt2 = dt * dt
        val dt3 = dt2 * dt
        val newP00 = p00 + 2.0 * dt * p01 + dt2 * p11 + q * dt3 / 3.0
        val newP01 = p01 + dt * p11 + q * dt2 / 2.0
        val newP11 = p11 + q * dt
        w += r * dt
        p00 = newP00
        p01 = newP01
        p11 = newP11
    }

    fun correct(observedKg: Double) {
        val rVar = OBSERVATION_SIGMA_KG * OBSERVATION_SIGMA_KG
        val innovationVar = p00 + rVar
        val innovation = observedKg - w
        val k0 = p00 / innovationVar
        val k1 = p01 / innovationVar
        w += k0 * innovation
        r += k1 * innovation
        val oldP00 = p00
        val oldP01 = p01
        p00 = oldP00 - k0 * oldP00
        p01 = oldP01 - k0 * oldP01
        p11 -= k1 * oldP01
    }

    fun toPoint(date: LocalDate): TrendPoint = TrendPoint(
        date = date,
        weightKg = w,
        sigmaKg = sqrt(if (p00 > 0.0) p00 else 0.0),
        rateKgPerWeek = r * 7.0,
    )
}

private fun initialState(weightKg: Double): State = State(
    w = weightKg,
    r = 0.0,
    p00 = OBSERVATION_SIGMA_KG * OBSERVATION_SIGMA_KG,
    p01 = 0.0,
    p11 = INITIAL_RATE_SIGMA_KG_PER_DAY * INITIAL_RATE_SIGMA_KG_PER_DAY,
)

private fun pushOrReplace(points: MutableList<TrendPoint>, point: TrendPoint) {
    if (points.isNotEmpty() && points.last().date == point.date) {
        points[points.size - 1] = point
    } else {
        points.add(point)
    }
}

fun fitTrend(samples: List<WeightSample>, now: LocalDate): Trend {
    val sorted = samples
        .filter { it.kg.isFinite() && it.kg > 0.0 && it.date <= now }
        .sortedBy { it.date }

    if (sorted.isEmpty()) {
        return Trend(
            status = TrendStatus.INSUFFICIENT_DATA,
            asOf = now,
            hasLastWeighIn = false,
            lastWeighIn = null,
            staleDays = 0,
            acceptedPoints = 0,
            rejectedPoints = 0,
            hasEstimate = false,
            estimate = null,
            daily = emptyList(),
            cov00 = 0.0,
            cov01 = 0.0,
            cov11 = 0.0,
        )
    }

    val lastWeighIn = sorted.last().date
    val staleDays = now.daysSince(lastWeighIn)
    val daily = mutableListOf<TrendPoint>()

    val state = initialState(sorted[0].kg)
    var stateDate = sorted[0].date
    var accepted = 1
    var rejected = 0
    var consecutiveRejects = 0
    pushOrReplace(daily, state.toPoint(stateDate))

    for (i in 1 until sorted.size) {
        val sample = sorted[i]
        val elapsed = sample.date.daysSince(stateDate)
        for (step in 1..elapsed) {
            state.predict(1.0)
            val date = stateDate.addDays(step)
            if (date < sample.date) {
                pushOrReplace(daily, state.toPoint(date))
            }
        }
        stateDate = sample.date

        val innovation = sample.kg - state.w
        val innovationVar = state.p00 + OBSERVATION_SIGMA_KG * OBSERVATION_SIGMA_KG
        val gate = OUTLIER_GATE_SIGMA * sqrt(if (innovationVar > 0.0) innovationVar else 0.0)
        val gated = accepted >= MIN_POINTS &&
            consecutiveRejects == 0 &&
            abs(innovation) > gate
        if (gated) {
            rejected++
            consecutiveRejects++
        } else {
            state.correct(sample.kg)
            accepted++
            consecutiveRejects = 0
        }
        pushOrReplace(daily, state.toPoint(stateDate))
    }

    val remaining = now.daysSince(stateDate)
    for (step in 1..remaining) {
        state.predict(1.0)
        val date = stateDate.addDays(step)
        pushOrReplace(daily, state.toPoint(date))
    }

    val insufficient = accepted < MIN_POINTS
    val dailyOut = if (insufficient) emptyList() else daily.toList()
    val status = when {
        insufficient -> TrendStatus.INSUFFICIENT_DATA
        staleDays > STALE_AFTER_DAYS -> TrendStatus.STALE
        else -> TrendStatus.READY
    }
    val estimate = if (insufficient) {
        null
    } else {
        val sigma = sqrt(if (state.p00 > 0.0) state.p00 else 0.0)
        TrendEstimate(
            weightKg = state.w,
            rateKgPerWeek = state.r * 7.0,
            rateKgPerDay = state.r,
            sigmaKg = sigma,
            bandLowKg = state.w - sigma,
            bandHighKg = state.w + sigma,
        )
    }
    return Trend(
        status = status,
        asOf = now,
        hasLastWeighIn = true,
        lastWeighIn = lastWeighIn,
        staleDays = staleDays,
        acceptedPoints = accepted,
        rejectedPoints = rejected,
        hasEstimate = estimate != null,
        estimate = estimate,
        daily = dailyOut,
        cov00 = state.p00,
        cov01 = state.p01,
        cov11 = state.p11,
    )
}

fun dampedExtrapolate(weightKg: Double, rateKgPerDay: Double, days: Double): Double {
    if (days <= 0.0) return weightKg + rateKgPerDay * days
    val horizon = DAMPING_HORIZON_DAYS.toDouble()
    if (days <= horizon) {
        val averageFraction = 1.0 - (1.0 - DAMPING_FACTOR) * days / (2.0 * horizon)
        return weightKg + rateKgPerDay * days * averageFraction
    }
    val firstPart = horizon * (1.0 + DAMPING_FACTOR) / 2.0
    val rest = DAMPING_FACTOR * (days - horizon)
    return weightKg + rateKgPerDay * (firstPart + rest)
}

fun trendDampingFactor(day: Double): Double {
    if (day <= 0.0) return 1.0
    val horizon = DAMPING_HORIZON_DAYS.toDouble()
    if (day <= horizon) return 1.0 - (1.0 - DAMPING_FACTOR) * day / horizon
    return DAMPING_FACTOR
}

fun trendExtrapolateDays(trend: Trend, days: Int): Double? {
    val estimate = trend.estimate ?: return null
    return dampedExtrapolate(estimate.weightKg, estimate.rateKgPerDay, days.toDouble())
}

fun trendExtrapolateWeightAt(trend: Trend, date: LocalDate): Double? =
    trendExtrapolateDays(trend, date.daysSince(trend.asOf))

fun trendEtaToGoal(trend: Trend, targetKg: Double): LocalDate? {
    val estimate = trend.estimate ?: return null
    val weight = estimate.weightKg
    val delta = targetKg - weight
    if (abs(delta) < GOAL_REACHED_EPSILON_KG) return trend.asOf
    val rate = estimate.rateKgPerDay
    if (rate == 0.0 || !rate.isFinite()) return null
    if ((rate > 0.0) != (delta > 0.0)) return null

    for (day in 1..DAMPING_HORIZON_DAYS) {
        val value = dampedExtrapolate(weight, rate, day.toDouble())
        val crossed = if (delta > 0.0) value >= targetKg else value <= targetKg
        if (crossed) return trend.asOf.addDays(day)
    }
    val horizon = DAMPING_HORIZON_DAYS.toDouble()
    val weightAtHorizon = dampedExtrapolate(weight, rate, horizon)
    val rateAfterHorizon = rate * DAMPING_FACTOR
    val extraDays = (targetKg - weightAtHorizon) / rateAfterHorizon
    if (!extraDays.isFinite() || extraDays < 0.0) return null
    val totalDays = horizon + extraDays
    if (totalDays > MAX_ETA_DAYS.toDouble()) return null
    return trend.asOf.addDays(ceil(totalDays).toInt())
}

fun trendGoalLine(trend: Trend, goalWeightKg: Double, goalDate: LocalDate): GoalLine? {
    val estimate = trend.estimate ?: return null
    return GoalLine(
        startDate = trend.asOf,
        startWeightKg = estimate.weightKg,
        goalDate = goalDate,
        goalWeightKg = goalWeightKg,
    )
}

fun goalLineWeightAt(line: GoalLine, date: LocalDate): Double {
    val span = line.goalDate.daysSince(line.startDate)
    if (span <= 0) return line.goalWeightKg
    var t = date.daysSince(line.startDate).toDouble() / span.toDouble()
    if (t < 0.0) t = 0.0
    if (t > 1.0) t = 1.0
    return line.startWeightKg + (line.goalWeightKg - line.startWeightKg) * t
}

fun trendProjectGoal(trend: Trend, goalWeightKg: Double, goalDate: LocalDate): GoalProjection? {
    val estimate = trend.estimate ?: return null
    val days = goalDate.daysSince(trend.asOf)
    val projected = if (days <= 0) {
        estimate.weightKg
    } else {
        dampedExtrapolate(estimate.weightKg, estimate.rateKgPerDay, days.toDouble())
    }
    val eta = trendEtaToGoal(trend, goalWeightKg)
    val reached = abs(goalWeightKg - estimate.weightKg) < GOAL_REACHED_EPSILON_KG
    val onTrack = reached || (eta != null && eta <= goalDate)
    return GoalProjection(
        goalWeightKg = goalWeightKg,
        goalDate = goalDate,
        hasEta = eta != null,
        etaDate = eta,
        projectedWeightKg = projected,
        onTrack = onTrack,
        deviationKg = projected - goalWeightKg,
    )
}

fun trendForecast(trend: Trend, through: LocalDate): List<TrendPoint>? {
    val estimate = trend.estimate ?: return null
    val days = through.daysSince(trend.asOf)
    if (days <= 0) return null
    val base = State(
        w = estimate.weightKg,
        r = estimate.rateKgPerDay,
        p00 = trend.cov00,
        p01 = trend.cov01,
        p11 = trend.cov11,
    )
    val points = ArrayList<TrendPoint>(days)
    for (day in 1..days) {
        val predicted = State(base.w, base.r, base.p00, base.p01, base.p11)
        predicted.predict(day.toDouble())
        points.add(
            TrendPoint(
                date = trend.asOf.addDays(day),
                weightKg = dampedExtrapolate(estimate.weightKg, estimate.rateKgPerDay, day.toDouble()),
                sigmaKg = sqrt(if (predicted.p00 > 0.0) predicted.p00 else 0.0),
                rateKgPerWeek = estimate.rateKgPerDay * trendDampingFactor(day.toDouble()) * 7.0,
            ),
        )
    }
    return points
}
