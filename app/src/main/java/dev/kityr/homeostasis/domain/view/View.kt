package dev.kityr.homeostasis.domain.view

import dev.kityr.homeostasis.domain.budget.BudgetPlan
import dev.kityr.homeostasis.domain.budget.DayIntake
import dev.kityr.homeostasis.domain.budget.WeeklyTracker
import dev.kityr.homeostasis.domain.budget.computeBudget
import dev.kityr.homeostasis.domain.budget.weeklyTrackerForWeek
import dev.kityr.homeostasis.domain.energy.ActiveCalorieDay
import dev.kityr.homeostasis.domain.energy.profileTdee
import dev.kityr.homeostasis.domain.fasting.ClassicTimerKind
import dev.kityr.homeostasis.domain.fasting.MealLogTimerKind
import dev.kityr.homeostasis.domain.fasting.classicTimer
import dev.kityr.homeostasis.domain.fasting.mealLogTimer
import dev.kityr.homeostasis.domain.format.EM_DASH
import dev.kityr.homeostasis.domain.format.MIDDLE_DOT
import dev.kityr.homeostasis.domain.format.fmtClock
import dev.kityr.homeostasis.domain.format.fmtDaysLeft
import dev.kityr.homeostasis.domain.format.fmtHms
import dev.kityr.homeostasis.domain.format.fmtKcalRound
import dev.kityr.homeostasis.domain.format.fmtRate
import dev.kityr.homeostasis.domain.format.fmtRatioLabel
import dev.kityr.homeostasis.domain.format.fmtSignedKcal
import dev.kityr.homeostasis.domain.format.fmtSpan
import dev.kityr.homeostasis.domain.format.fmtTimeOfDay
import dev.kityr.homeostasis.domain.format.fmtWeight
import dev.kityr.homeostasis.domain.format.roundKcalUpTo100
import dev.kityr.homeostasis.domain.goal.deriveDate
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastMode
import dev.kityr.homeostasis.domain.model.Goal
import dev.kityr.homeostasis.domain.model.GoalBasis
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.WeekBudget
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.trend.Trend
import dev.kityr.homeostasis.domain.trend.TrendPoint
import dev.kityr.homeostasis.domain.trend.TrendStatus
import dev.kityr.homeostasis.domain.trend.WeightSample
import dev.kityr.homeostasis.domain.trend.dampedExtrapolate
import dev.kityr.homeostasis.domain.trend.fitTrend
import dev.kityr.homeostasis.domain.trend.goalLineWeightAt
import dev.kityr.homeostasis.domain.trend.trendEtaToGoal
import dev.kityr.homeostasis.domain.trend.trendGoalLine
import dev.kityr.homeostasis.domain.units.Units
import dev.kityr.homeostasis.domain.units.weightDisplay
import java.util.Locale

const val VIEW_CHART_WIDTH = 100.0
const val VIEW_CHART_HEIGHT = 20.0
const val VIEW_MAX_CHART_POINTS = 48

data class FastView(
    val elapsedMs: Long,
    val elapsedMin: Int,
    val progress: Double,
    val active: Boolean,
    val elapsed: String,
    val status: String,
    val window: String,
    val trailing: String,
)

data class CaloriesView(
    val todayIntakeKcal: Double,
    val hasTodayBudget: Boolean,
    val todayBudgetKcal: Double,
    val todayProgress: Double,
    val hasWeekIntake: Boolean,
    val weekIntakeKcal: Double,
    val hasWeeklyBudget: Boolean,
    val weeklyBudgetKcal: Double,
    val hasWeekBalance: Boolean,
    val weekBalanceKcal: Double,
    val weekProgress: Double,
    val hasTracker: Boolean,
    val tracker: WeeklyTracker?,
    val hasWeekBudget: Boolean,
    val weekBudget: WeekBudget?,
    val todayIntake: String,
    val todayBudget: String,
    val weekBalance: String,
    val weekDetail: String,
    val trailing: String,
)

data class WeightChart(
    val trend: String = "",
    val band: String = "",
    val goal: String = "",
)

data class WeightView(
    val hasCurrent: Boolean,
    val currentKg: Double,
    val goalKg: Double,
    val hasRate: Boolean,
    val trendRateKgPerWeek: Double,
    val hasEta: Boolean,
    val eta: LocalDate?,
    val status: TrendStatus,
    val current: String,
    val goal: String,
    val detail: String,
    val trailing: String,
    val chart: WeightChart,
)

private fun pathPoint(x: Double, y: Double, move: Boolean): String =
    String.format(Locale.ROOT, if (move) "M %.2f %.2f" else " L %.2f %.2f", x, y)

fun viewFast(
    settings: Settings,
    meals: List<Meal>,
    fasts: List<Fast>,
    now: Timestamp,
): FastView {
    val targetMin = settings.fast.targetMin
    val thresholdMin = settings.fast.thresholdMin
    val effectiveMode = if (settings.features.calories) settings.mode else FastMode.CLASSIC
    val modeLabel = if (effectiveMode == FastMode.CLASSIC) "CLASSIC" else "MEAL-LOG"
    val trailing = "${fmtRatioLabel(targetMin)} $MIDDLE_DOT $modeLabel"

    if (effectiveMode == FastMode.MEAL_LOG) {
        val timer = mealLogTimer(meals, now, targetMin, thresholdMin)
        if (timer.kind == MealLogTimerKind.NO_MEALS) {
            return FastView(
                elapsedMs = 0,
                elapsedMin = 0,
                progress = 0.0,
                active = false,
                elapsed = fmtHms(0),
                status = "no meals logged yet",
                window = "target ${fmtSpan(targetMin.toLong())} $MIDDLE_DOT threshold ${fmtSpan(thresholdMin.toLong())}",
                trailing = trailing,
            )
        }
        val gapStart = timer.gapStart!!
        val elapsedMs = (now.epochMs - gapStart.epochMs).coerceAtLeast(0)
        val status = if (timer.isFast) {
            if (timer.remainingMin > 0) {
                "fasting $MIDDLE_DOT ${fmtSpan(timer.remainingMin.toLong())} left"
            } else {
                "fast $MIDDLE_DOT target reached"
            }
        } else {
            val until = if (thresholdMin > timer.elapsedMin) thresholdMin - timer.elapsedMin else 0
            "since last meal $MIDDLE_DOT fast in ${fmtSpan(until.toLong())}"
        }
        val ends = Timestamp(gapStart.epochMs + targetMin.toLong() * 60_000L, gapStart.offsetMin)
        val window = "last meal ${fmtTimeOfDay(gapStart)} $MIDDLE_DOT target ${fmtSpan(targetMin.toLong())} $MIDDLE_DOT ends ${fmtTimeOfDay(ends)}"
        return FastView(
            elapsedMs = elapsedMs,
            elapsedMin = timer.elapsedMin,
            progress = timer.progress,
            active = false,
            elapsed = fmtHms(elapsedMs),
            status = status,
            window = window,
            trailing = trailing,
        )
    }

    val timer = classicTimer(fasts, targetMin, now)
    if (timer.kind == ClassicTimerKind.ACTIVE) {
        val active = timer.active!!
        val elapsedMs = (now.epochMs - active.fastStart.epochMs).coerceAtLeast(0)
        val status = if (active.remainingMin > 0) {
            "fasting $MIDDLE_DOT ${fmtSpan(active.remainingMin.toLong())} left"
        } else {
            "fast $MIDDLE_DOT target reached"
        }
        val ends = Timestamp(
            active.fastStart.epochMs + active.targetMin.toLong() * 60_000L,
            active.fastStart.offsetMin,
        )
        val window = "started ${fmtTimeOfDay(active.fastStart)} $MIDDLE_DOT target ${fmtSpan(active.targetMin.toLong())} $MIDDLE_DOT ends ${fmtTimeOfDay(ends)}"
        return FastView(
            elapsedMs = elapsedMs,
            elapsedMin = active.elapsedMin,
            progress = active.progress,
            active = true,
            elapsed = fmtHms(elapsedMs),
            status = status,
            window = window,
            trailing = trailing,
        )
    }

    val elapsedMs = timer.lastFastEnd?.let { (now.epochMs - it.epochMs).coerceAtLeast(0) } ?: 0
    val status = if (timer.hasSinceLast) {
        "idle $MIDDLE_DOT ${fmtSpan(timer.sinceLastFastMin.toLong())} since last fast"
    } else {
        "idle $MIDDLE_DOT no fasts yet"
    }
    return FastView(
        elapsedMs = elapsedMs,
        elapsedMin = if (timer.hasSinceLast) timer.sinceLastFastMin else 0,
        progress = 0.0,
        active = false,
        elapsed = fmtHms(elapsedMs),
        status = status,
        window = "target ${fmtSpan(targetMin.toLong())} $MIDDLE_DOT classic mode",
        trailing = trailing,
    )
}

fun dailyIntakeTotals(meals: List<Meal>, roundUp: Boolean): List<DayIntake> {
    val totals = LinkedHashMap<LocalDate, Double>()
    for (meal in meals) {
        val date = meal.at.localDate
        val kcal = meal.kcal.toDouble()
        totals[date] = (totals[date] ?: 0.0) + if (kcal > 0.0) kcal else 0.0
    }
    return totals.entries
        .sortedBy { it.key.dayNumber }
        .map { (date, raw) ->
            DayIntake(date, if (roundUp) roundKcalUpTo100(raw) else raw)
        }
}

private fun trendWeightKg(
    trend: Trend,
    weights: List<WeightEntry>,
): Double? {
    trend.estimate?.let { return it.weightKg }
    return weights.maxByOrNull { it.at.epochMs }?.kg
}

fun viewCaloriesWithHealth(
    settings: Settings,
    meals: List<Meal>,
    weights: List<WeightEntry>,
    activeCalories: List<ActiveCalorieDay>,
    now: Timestamp,
): CaloriesView {
    val today = now.localDate
    val samples = weights.map { WeightSample.fromTimestamp(it.at, it.kg) }
    val trend = fitTrend(samples, today)
    val trendWeight = trendWeightKg(trend, weights)

    var plan: BudgetPlan? = null
    if (trendWeight != null) {
        val healthSamples = if (settings.profile.healthConnect && settings.health.readActiveCalories) {
            activeCalories
        } else {
            emptyList()
        }
        val tdee = profileTdee(settings.profile, trendWeight, today, healthSamples)
        plan = computeBudget(settings.profile.sex, tdee.tdeeKcal, trendWeight, settings.goal, today)
    }

    val weekStart = today.isoWeekStart()
    var weekBudget: WeekBudget? = null
    if (settings.weekBudget.present && settings.weekBudget.weekStart == weekStart) {
        weekBudget = settings.weekBudget
    } else if (plan != null) {
        weekBudget = WeekBudget(
            present = true,
            weekStart = weekStart,
            dailyBudgetKcal = plan.dailyBudgetKcal,
        )
    }
    val hasWeekBudget = weekBudget != null

    val dailyBudget: Double? = when {
        hasWeekBudget -> weekBudget!!.dailyBudgetKcal
        plan != null -> plan.dailyBudgetKcal
        else -> null
    }

    val intakes = dailyIntakeTotals(meals, settings.roundCaloriesUp)
    val todayIntake = intakes.firstOrNull { it.date == today }?.intakeKcal ?: 0.0

    val tracker = if (hasWeekBudget) {
        weeklyTrackerForWeek(weekBudget!!.weekStart!!, weekBudget.dailyBudgetKcal, today, intakes)
    } else {
        null
    }

    var hasWeekIntake = false
    var weekIntakeKcal = 0.0
    var hasWeeklyBudget = false
    var weeklyBudgetKcal = 0.0
    var hasWeekBalance = false
    var weekBalanceKcal = 0.0
    var weekProgress = 0.0
    var weekDetail: String
    var weekBalanceText: String

    if (tracker != null) {
        hasWeekIntake = true
        weekIntakeKcal = tracker.weekIntakeKcal
        hasWeeklyBudget = true
        weeklyBudgetKcal = tracker.weeklyBudgetKcal
        hasWeekBalance = true
        val net = tracker.weekIntakeKcal - tracker.weeklyBudgetKcal
        weekBalanceKcal = net
        weekProgress = if (tracker.weeklyBudgetKcal > 0.0) {
            (tracker.weekIntakeKcal / tracker.weeklyBudgetKcal).coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        val daysLeft = tracker.weekEnd.daysSince(today).coerceAtLeast(0)
        weekDetail = "${fmtKcalRound(tracker.weekIntakeKcal)} / ${fmtKcalRound(tracker.weeklyBudgetKcal)} kcal this week $MIDDLE_DOT ${fmtDaysLeft(daysLeft)}"
        weekBalanceText = fmtSignedKcal(net)
    } else {
        weekProgress = 0.0
        weekDetail = if (settings.features.weighing) {
            "log a weigh-in to set your budget"
        } else {
            "enable weighing to set your budget"
        }
        weekBalanceText = EM_DASH
    }

    val todayProgress = if (dailyBudget != null && dailyBudget > 0.0) {
        (todayIntake / dailyBudget).coerceIn(0.0, 1.0)
    } else {
        0.0
    }

    val todayBudgetText: String
    val trailing: String
    val hasTodayBudget = dailyBudget != null
    if (dailyBudget != null) {
        todayBudgetText = fmtKcalRound(dailyBudget)
        trailing = "${fmtKcalRound(dailyBudget)} / DAY"
    } else {
        todayBudgetText = EM_DASH
        trailing = "$EM_DASH / DAY"
    }

    return CaloriesView(
        todayIntakeKcal = todayIntake,
        hasTodayBudget = hasTodayBudget,
        todayBudgetKcal = dailyBudget ?: 0.0,
        todayProgress = todayProgress,
        hasWeekIntake = hasWeekIntake,
        weekIntakeKcal = weekIntakeKcal,
        hasWeeklyBudget = hasWeeklyBudget,
        weeklyBudgetKcal = weeklyBudgetKcal,
        hasWeekBalance = hasWeekBalance,
        weekBalanceKcal = weekBalanceKcal,
        weekProgress = weekProgress,
        hasTracker = tracker != null,
        tracker = tracker,
        hasWeekBudget = hasWeekBudget,
        weekBudget = weekBudget,
        todayIntake = fmtKcalRound(todayIntake),
        todayBudget = todayBudgetText,
        weekBalance = weekBalanceText,
        weekDetail = weekDetail,
        trailing = trailing,
    )
}

fun viewCalories(
    settings: Settings,
    meals: List<Meal>,
    weights: List<WeightEntry>,
    now: Timestamp,
): CaloriesView = viewCaloriesWithHealth(settings, meals, weights, emptyList(), now)

private fun downsamplePoints(points: List<TrendPoint>, max: Int): List<TrendPoint> {
    if (points.size <= max || max < 2) return points
    return (0 until max).map { i -> points[i * (points.size - 1) / (max - 1)] }
}

private fun weightChart(trend: Trend, goal: Goal, today: LocalDate): WeightChart {
    val history = trend.daily
    if (history.isEmpty()) return WeightChart()
    val first = history.first()
    val last = history.last()
    val sampled = downsamplePoints(history, VIEW_MAX_CHART_POINTS)

    var goalDate = goal.targetDate
    if (goal.basis == GoalBasis.RATE && trend.hasEstimate) {
        val estimate = trend.estimate!!
        val derived = deriveDate(today, estimate.weightKg, goal.targetWeightKg, goal.rateKgPerWeek)
        if (derived != null) goalDate = derived
    }

    val line = trendGoalLine(trend, goal.targetWeightKg, goalDate)
    var goalStartWeight = 0.0
    var goalEndWeight = 0.0
    if (line != null) {
        goalStartWeight = goalLineWeightAt(line, first.date)
        goalEndWeight = goalLineWeightAt(line, last.date)
    }

    var minWeight = Double.POSITIVE_INFINITY
    var maxWeight = Double.NEGATIVE_INFINITY
    for (point in sampled) {
        val low = point.weightKg - point.sigmaKg
        val high = point.weightKg + point.sigmaKg
        if (low.isFinite()) {
            if (low < minWeight) minWeight = low
            if (low > maxWeight) maxWeight = low
        }
        if (high.isFinite()) {
            if (high < minWeight) minWeight = high
            if (high > maxWeight) maxWeight = high
        }
    }
    if (line != null) {
        for (candidate in doubleArrayOf(goalStartWeight, goalEndWeight)) {
            if (candidate.isFinite()) {
                if (candidate < minWeight) minWeight = candidate
                if (candidate > maxWeight) maxWeight = candidate
            }
        }
    }
    if (!minWeight.isFinite() || !maxWeight.isFinite()) return WeightChart()

    if (maxWeight - minWeight < 1.0) {
        val center = (maxWeight + minWeight) / 2.0
        minWeight = center - 0.5
        maxWeight = center + 0.5
    }
    val padding = (maxWeight - minWeight) * 0.08
    minWeight -= padding
    maxWeight += padding
    val spanWeight = (maxWeight - minWeight).let { if (it <= 0.0) 1e-6 else it }
    val spanDays = last.date.daysSince(first.date).coerceAtLeast(1).toDouble()

    val trendPath = buildString {
        for ((i, point) in sampled.withIndex()) {
            val x = (point.date.daysSince(first.date) / spanDays * VIEW_CHART_WIDTH).coerceIn(0.0, VIEW_CHART_WIDTH)
            val y = VIEW_CHART_HEIGHT - 1.0 -
                ((point.weightKg - minWeight) / spanWeight) * (VIEW_CHART_HEIGHT - 2.0)
            append(pathPoint(x, y, i == 0))
        }
    }
    val bandPath = buildString {
        for ((i, point) in sampled.withIndex()) {
            val x = (point.date.daysSince(first.date) / spanDays * VIEW_CHART_WIDTH).coerceIn(0.0, VIEW_CHART_WIDTH)
            val y = VIEW_CHART_HEIGHT - 1.0 -
                ((point.weightKg + point.sigmaKg - minWeight) / spanWeight) * (VIEW_CHART_HEIGHT - 2.0)
            append(pathPoint(x, y, i == 0))
        }
        for (i in sampled.indices.reversed()) {
            val point = sampled[i]
            val x = (point.date.daysSince(first.date) / spanDays * VIEW_CHART_WIDTH).coerceIn(0.0, VIEW_CHART_WIDTH)
            val y = VIEW_CHART_HEIGHT - 1.0 -
                ((point.weightKg - point.sigmaKg - minWeight) / spanWeight) * (VIEW_CHART_HEIGHT - 2.0)
            append(pathPoint(x, y, false))
        }
        append(" Z")
    }
    val goalPath = if (line != null) {
        val gy0 = VIEW_CHART_HEIGHT - 1.0 -
            ((goalStartWeight - minWeight) / spanWeight) * (VIEW_CHART_HEIGHT - 2.0)
        val gy1 = VIEW_CHART_HEIGHT - 1.0 -
            ((goalEndWeight - minWeight) / spanWeight) * (VIEW_CHART_HEIGHT - 2.0)
        pathPoint(0.0, gy0, true) + pathPoint(VIEW_CHART_WIDTH, gy1, false)
    } else {
        ""
    }
    return WeightChart(trend = trendPath, band = bandPath, goal = goalPath)
}

fun viewWeight(
    settings: Settings,
    weights: List<WeightEntry>,
    now: Timestamp,
): WeightView {
    val today = now.localDate
    val units = settings.units
    val unit = units.weightUnit
    val samples = weights.map { WeightSample.fromTimestamp(it.at, it.kg) }
    val trend = fitTrend(samples, today)

    val currentKg = trendWeightKg(trend, weights)
    val hasCurrent = currentKg != null
    val currentText = if (currentKg != null) fmtWeight(currentKg, units) else EM_DASH
    val goalText = "\u2192 ${fmtWeight(settings.goal.targetWeightKg, units)} $unit"

    val hasRate = trend.hasEstimate
    val rate = trend.estimate?.rateKgPerWeek ?: 0.0
    val eta = if (trend.hasEstimate) trendEtaToGoal(trend, settings.goal.targetWeightKg) else null
    val hasEta = eta != null
    val etaText = eta?.format() ?: EM_DASH

    val detail = when (trend.status) {
        TrendStatus.READY -> {
            val rateText = if (hasRate) fmtRate(units.weightDisplay(rate)) else "0.00"
            "trend $rateText $unit/wk $MIDDLE_DOT eta $etaText"
        }
        TrendStatus.STALE -> {
            "stale $MIDDLE_DOT last weigh-in ${trend.staleDays} d ago $MIDDLE_DOT eta $etaText"
        }
        TrendStatus.INSUFFICIENT_DATA -> {
            val count = weights.count { it.at.localDate <= today }
            if (count == 0) "log two weigh-ins to see your trend" else "one more weigh-in for a trend"
        }
    }

    return WeightView(
        hasCurrent = hasCurrent,
        currentKg = currentKg ?: 0.0,
        goalKg = settings.goal.targetWeightKg,
        hasRate = hasRate,
        trendRateKgPerWeek = rate,
        hasEta = hasEta,
        eta = eta,
        status = trend.status,
        current = currentText,
        goal = goalText,
        detail = detail,
        trailing = unit.uppercase(Locale.ROOT),
        chart = weightChart(trend, settings.goal, today),
    )
}

fun viewClock(now: Timestamp): String = fmtClock(now)

@Suppress("unused")
private fun unusedExtrapolationReference(): Double = dampedExtrapolate(0.0, 0.0, 0.0)
