package dev.kityr.homeostasis.domain.stats

import dev.kityr.homeostasis.domain.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor

const val STREAK_GRACE_DAYS = 1
const val INSIGHT_WINDOW_DAYS = 7
const val FAST_TREND_WINDOW_DAYS = 28

data class Quantiles(
    val p25: Double,
    val p50: Double,
    val p75: Double,
    val mean: Double,
)

fun quantiles(values: List<Double>): Quantiles? {
    if (values.isEmpty()) return null
    val sorted = values.sorted()
    return Quantiles(
        p25 = quantileOfSorted(sorted, 0.25),
        p50 = quantileOfSorted(sorted, 0.50),
        p75 = quantileOfSorted(sorted, 0.75),
        mean = sorted.sum() / sorted.size,
    )
}

private fun quantileOfSorted(sorted: List<Double>, p: Double): Double {
    if (sorted.size == 1) return sorted[0]
    val position = p * (sorted.size - 1)
    val lower = floor(position).toInt()
    val upper = ceil(position).toInt()
    if (lower == upper) return sorted[lower]
    val fraction = position - lower
    return sorted[lower] + (sorted[upper] - sorted[lower]) * fraction
}

data class StreakSummary(
    val fastDays: Int,
    val currentDays: Int,
    val longestDays: Int,
)

fun fastDayStreak(
    dates: List<LocalDate>,
    today: LocalDate,
    graceDays: Int = STREAK_GRACE_DAYS,
): StreakSummary {
    val days = dates.filter { it <= today }.distinct().sorted()
    if (days.isEmpty()) return StreakSummary(0, 0, 0)
    val maxGapDays = graceDays + 1
    var longest = 1
    var chainLength = 1
    var lastChainLength = 1
    for (i in 1 until days.size) {
        val gap = days[i].daysSince(days[i - 1])
        if (gap <= maxGapDays) {
            chainLength++
        } else {
            chainLength = 1
        }
        lastChainLength = chainLength
        if (chainLength > longest) longest = chainLength
    }
    val latest = days.last()
    val current = if (today.daysSince(latest) <= maxGapDays) lastChainLength else 0
    return StreakSummary(
        fastDays = days.size,
        currentDays = current,
        longestDays = longest,
    )
}

data class FastDayDuration(
    val date: LocalDate,
    val durationMin: Int,
)

data class FastInsights(
    val fastDays: Int,
    val currentStreakDays: Int,
    val longestStreakDays: Int,
    val durationQuantiles: Quantiles?,
    val weekdayDays: List<Int>,
    val recentAvgMin: Double?,
    val priorAvgMin: Double?,
)

fun fastInsights(
    records: List<FastDayDuration>,
    today: LocalDate,
    graceDays: Int = STREAK_GRACE_DAYS,
): FastInsights {
    val completed = records.filter { it.durationMin > 0 && it.date <= today }
    val days = completed.map { it.date }.distinct().sorted()
    val streak = fastDayStreak(days, today, graceDays)
    val weekdayDays = MutableList(7) { 0 }
    for (day in days) weekdayDays[day.weekday().ordinal]++

    val recent = completed.filter {
        val age = today.daysSince(it.date)
        age in 0 until FAST_TREND_WINDOW_DAYS
    }
    val prior = completed.filter {
        val age = today.daysSince(it.date)
        age in FAST_TREND_WINDOW_DAYS until 2 * FAST_TREND_WINDOW_DAYS
    }
    return FastInsights(
        fastDays = streak.fastDays,
        currentStreakDays = streak.currentDays,
        longestStreakDays = streak.longestDays,
        durationQuantiles = quantiles(completed.map { it.durationMin.toDouble() }),
        weekdayDays = weekdayDays,
        recentAvgMin = averageMin(recent),
        priorAvgMin = averageMin(prior),
    )
}

private fun averageMin(records: List<FastDayDuration>): Double? {
    if (records.isEmpty()) return null
    return records.sumOf { it.durationMin } / records.size.toDouble()
}

data class DailyIntakePoint(
    val date: LocalDate,
    val kcal: Double,
)

data class IntakeInsights(
    val loggedDays: Int,
    val intakeQuantiles: Quantiles?,
    val recentAvgKcal: Double?,
    val priorAvgKcal: Double?,
    val weekLoggedDays: Int,
    val weekOnBudgetDays: Int,
    val weekAdherencePercent: Double?,
    val weekdayAvgKcal: List<Double?>,
)

fun intakeInsights(
    intakes: List<DailyIntakePoint>,
    today: LocalDate,
    dailyBudgetKcal: Double?,
    weekStart: LocalDate,
): IntakeInsights {
    val days = intakes.filter { it.kcal > 0.0 && it.date <= today }.sortedBy { it.date }
    val recent = days.filter {
        val age = today.daysSince(it.date)
        age in 0 until INSIGHT_WINDOW_DAYS
    }
    val prior = days.filter {
        val age = today.daysSince(it.date)
        age in INSIGHT_WINDOW_DAYS until 2 * INSIGHT_WINDOW_DAYS
    }
    val budget = dailyBudgetKcal?.takeIf { it > 0.0 }
    val weekDays = days.filter { it.date >= weekStart && it.date <= today }
    val onBudget = if (budget != null) {
        weekDays.count { it.kcal <= budget + 1e-6 }
    } else {
        0
    }
    val adherence = if (budget != null && weekDays.isNotEmpty()) {
        onBudget * 100.0 / weekDays.size
    } else {
        null
    }
    val sums = DoubleArray(7)
    val counts = IntArray(7)
    for (day in days) {
        val index = day.date.weekday().ordinal
        sums[index] += day.kcal
        counts[index]++
    }
    val weekdayAvg = (0..6).map { index ->
        if (counts[index] == 0) null else sums[index] / counts[index]
    }
    return IntakeInsights(
        loggedDays = days.size,
        intakeQuantiles = quantiles(days.map { it.kcal }),
        recentAvgKcal = averageKcal(recent),
        priorAvgKcal = averageKcal(prior),
        weekLoggedDays = weekDays.size,
        weekOnBudgetDays = onBudget,
        weekAdherencePercent = adherence,
        weekdayAvgKcal = weekdayAvg,
    )
}

private fun averageKcal(days: List<DailyIntakePoint>): Double? {
    if (days.isEmpty()) return null
    return days.sumOf { it.kcal } / days.size.toDouble()
}
