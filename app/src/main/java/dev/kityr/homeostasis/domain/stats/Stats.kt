package dev.kityr.homeostasis.domain.stats

import dev.kityr.homeostasis.domain.budget.WeeklyTracker
import dev.kityr.homeostasis.domain.budget.weeklyTrackerForWeek
import dev.kityr.homeostasis.domain.energy.ActiveCalorieDay
import dev.kityr.homeostasis.domain.energy.BmiCategory
import dev.kityr.homeostasis.domain.energy.bmi
import dev.kityr.homeostasis.domain.energy.bmiCategory
import dev.kityr.homeostasis.domain.energy.healthyWeightRange
import dev.kityr.homeostasis.domain.fasting.derivedFasts
import dev.kityr.homeostasis.domain.format.EM_DASH
import dev.kityr.homeostasis.domain.format.MIDDLE_DOT
import dev.kityr.homeostasis.domain.format.cRound
import dev.kityr.homeostasis.domain.format.fmtKcalRound
import dev.kityr.homeostasis.domain.format.fmtSignedKcal
import dev.kityr.homeostasis.domain.format.fmtSignedSpan
import dev.kityr.homeostasis.domain.format.fmtSpan
import dev.kityr.homeostasis.domain.format.fmtWeight
import dev.kityr.homeostasis.domain.goal.deriveDate
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.GoalBasis
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.trend.Trend
import dev.kityr.homeostasis.domain.trend.WeightSample
import dev.kityr.homeostasis.domain.trend.fitTrend
import dev.kityr.homeostasis.domain.trend.goalLineWeightAt
import dev.kityr.homeostasis.domain.trend.trendGoalLine
import dev.kityr.homeostasis.domain.units.Units
import dev.kityr.homeostasis.domain.view.VIEW_CHART_HEIGHT
import dev.kityr.homeostasis.domain.view.VIEW_CHART_WIDTH
import dev.kityr.homeostasis.domain.view.VIEW_MAX_CHART_POINTS
import dev.kityr.homeostasis.domain.view.dailyIntakeTotals
import dev.kityr.homeostasis.domain.view.viewCaloriesWithHealth
import java.util.Locale

data class StatsWeight(
    val hasChart: Boolean = false,
    val hasWeight: Boolean = false,
    val current: String = "",
    val unit: String = "",
    val bmi: String = "",
    val healthy: String = "",
    val raw: String = "",
    val trend: String = "",
    val band: String = "",
    val goal: String = "",
)

data class StatsIntake(
    val hasBudget: Boolean = false,
    val dailyBudgetKcal: Double = 0.0,
    val hasWeekBudget: Boolean = false,
    val weeklyBudgetKcal: Double = 0.0,
    val weekIntakeKcal: Double = 0.0,
    val tracker: WeeklyTracker? = null,
    val budgetText: String = "",
    val weekTotal: String = "",
    val weekBalance: String = "",
    val weekDetail: String = "",
    val loggedDays: Int = 0,
    val intakeQuantiles: Quantiles? = null,
    val p25Text: String = EM_DASH,
    val medianText: String = EM_DASH,
    val p75Text: String = EM_DASH,
    val rollingAvgKcal: Double? = null,
    val priorAvgKcal: Double? = null,
    val rollingAvgText: String = EM_DASH,
    val rollingTrendText: String = "",
    val weekLoggedDays: Int = 0,
    val weekOnBudgetDays: Int = 0,
    val weekAdherencePercent: Double? = null,
    val adherenceText: String = EM_DASH,
    val weekdayAvgKcal: List<Double?> = List(7) { null },
    val weekdayMaxKcal: Double = 0.0,
)

data class StatsFast(
    val hasFasts: Boolean = false,
    val fastCount: Int = 0,
    val averageMin: Int = 0,
    val longestMin: Int = 0,
    val adherencePercent: Double = 0.0,
    val thresholdAdherencePercent: Double = 0.0,
    val averageText: String = "",
    val longestText: String = "",
    val adherenceText: String = "",
    val countText: String = "",
    val fastDays: Int = 0,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val durationQuantiles: Quantiles? = null,
    val medianMin: Int = 0,
    val p25Min: Int = 0,
    val p75Min: Int = 0,
    val p25Text: String = EM_DASH,
    val medianText: String = EM_DASH,
    val p75Text: String = EM_DASH,
    val streakText: String = EM_DASH,
    val streakDetail: String = "",
    val recentAvgMin: Int? = null,
    val priorAvgMin: Int? = null,
    val recentAvgText: String = EM_DASH,
    val trendText: String = "",
    val weekdayCounts: List<Int> = List(7) { 0 },
)

data class StatsView(
    val weight: StatsWeight = StatsWeight(),
    val intake: StatsIntake = StatsIntake(),
    val fasts: StatsFast = StatsFast(),
)

private fun bmiCategoryLabel(category: BmiCategory): String = when (category) {
    BmiCategory.UNDERWEIGHT -> "underweight"
    BmiCategory.NORMAL -> "normal"
    BmiCategory.OVERWEIGHT -> "overweight"
    BmiCategory.OBESE -> "obese"
}

private fun collectWeightSamples(
    weights: List<WeightEntry>,
    today: LocalDate,
): List<WeightSample> = weights
    .map { WeightSample.fromTimestamp(it.at, it.kg) }
    .filter { it.kg.isFinite() && it.kg > 0.0 && it.date <= today }
    .sortedWith(compareBy<WeightSample> { it.date }.thenBy { it.kg })

private fun downsampleIndices(count: Int, max: Int): List<Int> {
    if (count <= max || max < 2) return (0 until count).toList()
    return (0 until max).map { i -> i * (count - 1) / (max - 1) }
}

private fun pathPoint(x: Double, y: Double, move: Boolean): String =
    String.format(Locale.ROOT, if (move) "M %.2f %.2f" else " L %.2f %.2f", x, y)

private fun computeWeightStats(
    settings: Settings,
    weights: List<WeightEntry>,
    now: Timestamp,
): StatsWeight {
    val today = now.localDate
    val units = settings.units
    val unit = units.weightUnit

    val samples = collectWeightSamples(weights, today)
    val trend = fitTrend(samples, today)

    val currentKg: Double?
    val hasCurrent: Boolean
    if (trend.hasEstimate) {
        currentKg = trend.estimate!!.weightKg
        hasCurrent = true
    } else if (samples.isNotEmpty()) {
        currentKg = samples.last().kg
        hasCurrent = true
    } else {
        currentKg = null
        hasCurrent = false
    }

    val currentText: String
    val bmiText: String
    if (hasCurrent && currentKg != null) {
        currentText = fmtWeight(currentKg, units)
        val bmiValue = bmi(currentKg, settings.profile.heightCm)
        bmiText = String.format(
            Locale.ROOT,
            "BMI %.1f $MIDDLE_DOT %s",
            bmiValue,
            bmiCategoryLabel(bmiCategory(bmiValue)),
        )
    } else {
        currentText = EM_DASH
        bmiText = "BMI $EM_DASH"
    }

    val (lowKg, highKg) = healthyWeightRange(settings.profile.heightCm)
    val healthyText = "healthy range ${fmtWeight(lowKg, units)}\u2013${fmtWeight(highKg, units)} $unit"

    if (samples.isEmpty()) {
        return StatsWeight(
            hasChart = false,
            hasWeight = hasCurrent,
            current = currentText,
            unit = unit,
            bmi = bmiText,
            healthy = healthyText,
        )
    }

    var firstDate = samples.first().date
    var lastDate = samples.last().date
    if (trend.daily.isNotEmpty()) {
        firstDate = trend.daily.first().date
        lastDate = trend.daily.last().date
    }
    val spanDays = lastDate.daysSince(firstDate).coerceAtLeast(1).toDouble()

    var goalDate = settings.goal.targetDate
    if (settings.goal.basis == GoalBasis.RATE && trend.hasEstimate) {
        val estimate = trend.estimate!!
        val derived = deriveDate(
            today,
            estimate.weightKg,
            settings.goal.targetWeightKg,
            settings.goal.rateKgPerWeek,
        )
        if (derived != null) goalDate = derived
    }
    val line = trendGoalLine(trend, settings.goal.targetWeightKg, goalDate)
    var goalStart = 0.0
    var goalEnd = 0.0
    if (line != null) {
        goalStart = goalLineWeightAt(line, firstDate)
        goalEnd = goalLineWeightAt(line, lastDate)
    }

    var minWeight = Double.POSITIVE_INFINITY
    var maxWeight = Double.NEGATIVE_INFINITY
    for (sample in samples) {
        if (sample.kg < minWeight) minWeight = sample.kg
        if (sample.kg > maxWeight) maxWeight = sample.kg
    }
    if (trend.daily.isNotEmpty()) {
        val indices = downsampleIndices(trend.daily.size, VIEW_MAX_CHART_POINTS)
        for (index in indices) {
            val point = trend.daily[index]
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
    }
    if (line != null && trend.hasEstimate) {
        for (candidate in doubleArrayOf(goalStart, goalEnd)) {
            if (candidate.isFinite()) {
                if (candidate < minWeight) minWeight = candidate
                if (candidate > maxWeight) maxWeight = candidate
            }
        }
    }
    if (!minWeight.isFinite() || !maxWeight.isFinite()) {
        return StatsWeight(
            hasChart = false,
            hasWeight = hasCurrent,
            current = currentText,
            unit = unit,
            bmi = bmiText,
            healthy = healthyText,
        )
    }
    if (maxWeight - minWeight < 1.0) {
        val center = (minWeight + maxWeight) / 2.0
        minWeight = center - 0.5
        maxWeight = center + 0.5
    }
    val padding = (maxWeight - minWeight) * 0.08
    minWeight -= padding
    maxWeight += padding
    val spanWeight = (maxWeight - minWeight).let { if (it <= 0.0) 1e-6 else it }

    val rawPath = buildString {
        for ((i, sample) in samples.withIndex()) {
            val x = (sample.date.daysSince(firstDate) / spanDays * VIEW_CHART_WIDTH)
                .coerceIn(0.0, VIEW_CHART_WIDTH)
            val y = VIEW_CHART_HEIGHT - 1.0 -
                ((sample.kg - minWeight) / spanWeight) * (VIEW_CHART_HEIGHT - 2.0)
            append(pathPoint(x, y, i == 0))
        }
    }

    var trendPath = ""
    var bandPath = ""
    if (trend.daily.isNotEmpty()) {
        val indices = downsampleIndices(trend.daily.size, VIEW_MAX_CHART_POINTS)
        trendPath = buildString {
            for ((i, index) in indices.withIndex()) {
                val point = trend.daily[index]
                val x = (point.date.daysSince(firstDate) / spanDays * VIEW_CHART_WIDTH)
                    .coerceIn(0.0, VIEW_CHART_WIDTH)
                val y = VIEW_CHART_HEIGHT - 1.0 -
                    ((point.weightKg - minWeight) / spanWeight) * (VIEW_CHART_HEIGHT - 2.0)
                append(pathPoint(x, y, i == 0))
            }
        }
        bandPath = buildString {
            for ((i, index) in indices.withIndex()) {
                val point = trend.daily[index]
                val x = (point.date.daysSince(firstDate) / spanDays * VIEW_CHART_WIDTH)
                    .coerceIn(0.0, VIEW_CHART_WIDTH)
                val high = point.weightKg + point.sigmaKg
                val hy = VIEW_CHART_HEIGHT - 1.0 -
                    ((high - minWeight) / spanWeight) * (VIEW_CHART_HEIGHT - 2.0)
                append(pathPoint(x, hy, i == 0))
            }
            for (index in indices.reversed()) {
                val point = trend.daily[index]
                val x = (point.date.daysSince(firstDate) / spanDays * VIEW_CHART_WIDTH)
                    .coerceIn(0.0, VIEW_CHART_WIDTH)
                val low = point.weightKg - point.sigmaKg
                val ly = VIEW_CHART_HEIGHT - 1.0 -
                    ((low - minWeight) / spanWeight) * (VIEW_CHART_HEIGHT - 2.0)
                append(pathPoint(x, ly, false))
            }
            append(" Z")
        }
    }

    val goalPath = if (line != null && trend.hasEstimate) {
        val gy0 = VIEW_CHART_HEIGHT - 1.0 -
            ((goalStart - minWeight) / spanWeight) * (VIEW_CHART_HEIGHT - 2.0)
        val gy1 = VIEW_CHART_HEIGHT - 1.0 -
            ((goalEnd - minWeight) / spanWeight) * (VIEW_CHART_HEIGHT - 2.0)
        pathPoint(0.0, gy0, true) + pathPoint(VIEW_CHART_WIDTH, gy1, false)
    } else {
        ""
    }

    return StatsWeight(
        hasChart = true,
        hasWeight = hasCurrent,
        current = currentText,
        unit = unit,
        bmi = bmiText,
        healthy = healthyText,
        raw = rawPath,
        trend = trendPath,
        band = bandPath,
        goal = goalPath,
    )
}

private fun computeIntakeStats(
    settings: Settings,
    meals: List<Meal>,
    weights: List<WeightEntry>,
    activeCalories: List<ActiveCalorieDay>,
    now: Timestamp,
    out: StatsIntake,
): StatsIntake {
    val today = now.localDate
    val calories = viewCaloriesWithHealth(settings, meals, weights, activeCalories, now)
    val daily = dailyIntakeTotals(meals, settings.roundCaloriesUp)

    val hasBudget = calories.hasTodayBudget
    val dailyBudgetKcal = if (calories.hasTodayBudget) calories.todayBudgetKcal else 0.0
    val hasWeekBudget = calories.hasWeeklyBudget
    val weeklyBudgetKcal = if (calories.hasWeeklyBudget) calories.weeklyBudgetKcal else 0.0

    var tracker: WeeklyTracker
    var weekIntakeKcal: Double
    if (calories.hasTracker && calories.tracker != null) {
        tracker = calories.tracker
        weekIntakeKcal = tracker.weekIntakeKcal
    } else {
        val weekStart = today.isoWeekStart()
        val base = weeklyTrackerForWeek(weekStart, 0.0, today, emptyList())
        val byDate = daily.associateBy { it.date }
        val days = base.days.map { day ->
            val intake = byDate[day.date]?.intakeKcal ?: 0.0
            day.copy(intakeKcal = intake, deltaKcal = intake - day.budgetKcal)
        }
        val total = days.sumOf { it.intakeKcal }
        tracker = base.copy(
            weekIntakeKcal = total,
            remainingKcal = -total,
            dailyBudgetKcal = 0.0,
            weeklyBudgetKcal = 0.0,
            days = days,
        )
        weekIntakeKcal = total
    }

    val budgetText = if (hasBudget) fmtKcalRound(dailyBudgetKcal) else EM_DASH
    val intakeText = fmtKcalRound(weekIntakeKcal)
    val weekTotal: String
    val weekBalance: String
    val weekDetail: String
    if (hasWeekBudget) {
        val budgetTextWeek = fmtKcalRound(weeklyBudgetKcal)
        weekTotal = "$intakeText / $budgetTextWeek kcal this week"
        val net = weekIntakeKcal - weeklyBudgetKcal
        weekBalance = fmtSignedKcal(net)
        weekDetail = "weekly balance $weekBalance"
    } else {
        weekTotal = "$intakeText kcal this week"
        weekBalance = EM_DASH
        weekDetail = if (settings.features.weighing) {
            "log a weigh-in to set your budget"
        } else {
            "enable weighing to set your budget"
        }
    }

    val insights = intakeInsights(
        daily.map { DailyIntakePoint(it.date, it.intakeKcal) },
        today,
        if (hasBudget) dailyBudgetKcal else null,
        today.isoWeekStart(),
    )
    val intakeQuantiles = insights.intakeQuantiles
    val rollingAvgText = insights.recentAvgKcal?.let { "${fmtKcalRound(it)} kcal" } ?: EM_DASH
    val rollingTrendText = when {
        insights.recentAvgKcal == null -> "no intake logged in the last 7 days"
        insights.priorAvgKcal == null -> "no prior 7-day window to compare"
        else -> "vs prior 7 d ${fmtSignedKcal(insights.recentAvgKcal - insights.priorAvgKcal)}"
    }
    val adherenceText = when {
        !hasBudget -> EM_DASH
        insights.weekLoggedDays == 0 -> "no days logged this week"
        else -> {
            val pct = insights.weekAdherencePercent ?: 0.0
            "${insights.weekOnBudgetDays} / ${insights.weekLoggedDays} d $MIDDLE_DOT ${cRound(pct)}% on budget"
        }
    }
    val weekdayAvg = insights.weekdayAvgKcal
    val weekdayMax = weekdayAvg.filterNotNull().maxOrNull() ?: 0.0

    return StatsIntake(
        hasBudget = hasBudget,
        dailyBudgetKcal = dailyBudgetKcal,
        hasWeekBudget = hasWeekBudget,
        weeklyBudgetKcal = weeklyBudgetKcal,
        weekIntakeKcal = weekIntakeKcal,
        tracker = tracker,
        budgetText = budgetText,
        weekTotal = weekTotal,
        weekBalance = weekBalance,
        weekDetail = weekDetail,
        loggedDays = insights.loggedDays,
        intakeQuantiles = intakeQuantiles,
        p25Text = intakeQuantiles?.p25?.let { fmtKcalRound(it) } ?: EM_DASH,
        medianText = intakeQuantiles?.p50?.let { fmtKcalRound(it) } ?: EM_DASH,
        p75Text = intakeQuantiles?.p75?.let { fmtKcalRound(it) } ?: EM_DASH,
        rollingAvgKcal = insights.recentAvgKcal,
        priorAvgKcal = insights.priorAvgKcal,
        rollingAvgText = rollingAvgText,
        rollingTrendText = rollingTrendText,
        weekLoggedDays = insights.weekLoggedDays,
        weekOnBudgetDays = insights.weekOnBudgetDays,
        weekAdherencePercent = insights.weekAdherencePercent,
        adherenceText = adherenceText,
        weekdayAvgKcal = weekdayAvg,
        weekdayMaxKcal = weekdayMax,
    )
}

private fun computeFastStats(
    settings: Settings,
    meals: List<Meal>,
    fasts: List<Fast>,
    now: Timestamp,
): StatsFast {
    val today = now.localDate
    var source: List<Fast> = fasts
    if (fasts.isEmpty() && settings.features.calories && meals.isNotEmpty()) {
        source = derivedFasts(meals, now, settings.fast.thresholdMin, settings.fast.targetMin)
    }
    if (source.isEmpty()) {
        return StatsFast(
            averageText = EM_DASH,
            longestText = EM_DASH,
            adherenceText = EM_DASH,
            countText = "no fasts yet",
        )
    }

    val records = ArrayList<FastDayDuration>()
    var totalMin = 0L
    var longest = 0
    for (fast in source) {
        if (fast.end == null) continue
        val minutes = fast.durationMin(now)
        if (minutes == 0) continue
        records.add(FastDayDuration(fast.start.localDate, minutes))
        totalMin += minutes
        if (minutes > longest) longest = minutes
    }
    if (records.isEmpty()) {
        return StatsFast(
            averageText = EM_DASH,
            longestText = EM_DASH,
            adherenceText = EM_DASH,
            countText = "no completed fasts",
        )
    }
    val n = records.size
    val average = (totalMin / n).toInt()
    val averageText = fmtSpan(average.toLong())
    val longestText = fmtSpan(longest.toLong())

    val firstDate = records.minOf { it.date }
    val periodDays = today.daysSince(firstDate).plus(1).coerceAtLeast(1)
    var targetDays = 0
    var thresholdDays = 0
    val target = if (settings.fast.targetMin > 0) settings.fast.targetMin else settings.fast.thresholdMin
    for (offset in 0 until periodDays) {
        val date = firstDate.addDays(offset)
        var maxMinutes = 0
        for (record in records) {
            if (record.date == date && record.durationMin > maxMinutes) {
                maxMinutes = record.durationMin
            }
        }
        if (maxMinutes == 0) continue
        if (maxMinutes >= target) targetDays++
        if (maxMinutes >= settings.fast.thresholdMin) thresholdDays++
    }
    val adherencePercent = targetDays * 100.0 / periodDays
    val thresholdPercent = thresholdDays * 100.0 / periodDays
    val adherenceText = "target ${cRound(adherencePercent)}% $MIDDLE_DOT threshold ${cRound(thresholdPercent)}%"
    val countText = "$n fast${if (n == 1) "" else "s"} over $periodDays day${if (periodDays == 1) "" else "s"}"

    val insights = fastInsights(records, today)
    val durationQuantiles = insights.durationQuantiles
    val p25Min = durationQuantiles?.p25?.let { cRound(it).toInt() } ?: 0
    val medianMin = durationQuantiles?.p50?.let { cRound(it).toInt() } ?: 0
    val p75Min = durationQuantiles?.p75?.let { cRound(it).toInt() } ?: 0
    val streakText = when {
        insights.fastDays == 0 -> EM_DASH
        insights.currentStreakDays > 0 ->
            "current ${insights.currentStreakDays} $MIDDLE_DOT longest ${insights.longestStreakDays}"
        else -> "none $MIDDLE_DOT longest ${insights.longestStreakDays}"
    }
    val fastDayLabel = "${insights.fastDays} fast day${if (insights.fastDays == 1) "" else "s"}"
    val recentAvgMin = insights.recentAvgMin?.let { cRound(it).toInt() }
    val priorAvgMin = insights.priorAvgMin?.let { cRound(it).toInt() }
    val trendText = when {
        recentAvgMin == null -> "no fasts in the last 4 weeks"
        priorAvgMin == null -> "no prior 4-week window to compare"
        else -> "prior 4 wk ${fmtSpan(priorAvgMin.toLong())} $MIDDLE_DOT " +
            fmtSignedSpan((recentAvgMin - priorAvgMin).toLong())
    }

    return StatsFast(
        hasFasts = true,
        fastCount = n,
        averageMin = average,
        longestMin = longest,
        adherencePercent = adherencePercent,
        thresholdAdherencePercent = thresholdPercent,
        averageText = averageText,
        longestText = longestText,
        adherenceText = adherenceText,
        countText = countText,
        fastDays = insights.fastDays,
        currentStreakDays = insights.currentStreakDays,
        longestStreakDays = insights.longestStreakDays,
        durationQuantiles = durationQuantiles,
        medianMin = medianMin,
        p25Min = p25Min,
        p75Min = p75Min,
        p25Text = if (durationQuantiles != null) fmtSpan(p25Min.toLong()) else EM_DASH,
        medianText = if (durationQuantiles != null) fmtSpan(medianMin.toLong()) else EM_DASH,
        p75Text = if (durationQuantiles != null) fmtSpan(p75Min.toLong()) else EM_DASH,
        streakText = streakText,
        streakDetail = "$fastDayLabel $MIDDLE_DOT 1 day grace",
        recentAvgMin = recentAvgMin,
        priorAvgMin = priorAvgMin,
        recentAvgText = recentAvgMin?.let { fmtSpan(it.toLong()) } ?: EM_DASH,
        trendText = trendText,
        weekdayCounts = insights.weekdayDays,
    )
}

fun statsComputeWithHealth(
    settings: Settings,
    meals: List<Meal>,
    weights: List<WeightEntry>,
    fasts: List<Fast>,
    activeCalories: List<ActiveCalorieDay>,
    now: Timestamp,
): StatsView {
    val weight = computeWeightStats(settings, weights, now)
    val intake = computeIntakeStats(settings, meals, weights, activeCalories, now, StatsIntake())
    val fastStats = computeFastStats(settings, meals, fasts, now)
    return StatsView(weight = weight, intake = intake, fasts = fastStats)
}

fun statsCompute(
    settings: Settings,
    meals: List<Meal>,
    weights: List<WeightEntry>,
    fasts: List<Fast>,
    now: Timestamp,
): StatsView = statsComputeWithHealth(settings, meals, weights, fasts, emptyList(), now)

@Suppress("unused")
private val suppressUnits: Units = Units.METRIC
