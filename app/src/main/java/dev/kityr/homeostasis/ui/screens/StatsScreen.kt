package dev.kityr.homeostasis.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.kityr.homeostasis.domain.budget.DayStatus
import dev.kityr.homeostasis.domain.time.Weekday
import dev.kityr.homeostasis.domain.time.shortName
import dev.kityr.homeostasis.ui.components.PathChart
import dev.kityr.homeostasis.ui.components.SegmentedMeter
import dev.kityr.homeostasis.ui.components.TuiCard
import dev.kityr.homeostasis.ui.state.UiState
import dev.kityr.homeostasis.ui.theme.BodyStyle
import dev.kityr.homeostasis.ui.theme.DetailStyle
import dev.kityr.homeostasis.ui.theme.HomeostasisColors
import dev.kityr.homeostasis.ui.theme.HomeostasisDimens
import dev.kityr.homeostasis.ui.theme.MetricBigStyle
import dev.kityr.homeostasis.ui.theme.WordmarkStyle

@Composable
fun StatsScreen(state: UiState) {
    val stats = state.stats ?: return
    val scroll = rememberScrollState()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen-stats"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = HomeostasisDimens.maxContentWidth)
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(
                    start = HomeostasisDimens.pagePad,
                    end = HomeostasisDimens.pagePad,
                    top = HomeostasisDimens.topPad,
                    bottom = HomeostasisDimens.bottomPad,
                ),
            verticalArrangement = Arrangement.spacedBy(HomeostasisDimens.gap),
        ) {
            Text("stats", style = WordmarkStyle, color = HomeostasisColors.bright)

            val features = state.settings.features
            if (features.weighing) {
                TuiCard(label = "WEIGHT", trailing = stats.weight.unit) {
                    Text(
                        stats.weight.current,
                        style = MetricBigStyle,
                        color = HomeostasisColors.bright,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(5f)
                            .background(HomeostasisColors.background)
                            .testTag("stats-weight-chart"),
                    ) {
                        if (stats.weight.hasChart) {
                            PathChart(
                                trend = stats.weight.trend,
                                band = stats.weight.band,
                                goal = stats.weight.goal,
                                raw = stats.weight.raw,
                                modifier = Modifier.fillMaxSize(),
                                reveal = 1f,
                            )
                        } else {
                            Text(
                                "log a weigh-in to see the chart",
                                style = DetailStyle,
                                color = HomeostasisColors.muted,
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(start = 10.dp),
                            )
                        }
                    }
                    Text(stats.weight.bmi, style = BodyStyle, color = HomeostasisColors.text)
                    Text(stats.weight.healthy, style = DetailStyle, color = HomeostasisColors.muted)
                }
            }

            if (features.calories) {
                TuiCard(label = "INTAKE", trailing = "${stats.intake.budgetText} / DAY") {
                    Text(stats.intake.weekTotal, style = BodyStyle, color = HomeostasisColors.text)
                    IntakeBars(
                        days = stats.intake.tracker?.days ?: emptyList(),
                        budgetKcal = if (stats.intake.hasBudget) {
                            stats.intake.dailyBudgetKcal
                        } else {
                            0.0
                        },
                    )
                    Text(stats.intake.weekDetail, style = DetailStyle, color = HomeostasisColors.muted)
                    if (stats.intake.loggedDays > 0) {
                        StatTripleRow(
                            labels = listOf("p25", "median", "p75"),
                            values = listOf(
                                stats.intake.p25Text,
                                stats.intake.medianText,
                                stats.intake.p75Text,
                            ),
                            testTag = "stats-intake-quantiles",
                        )
                        StatPairRow(
                            "7-day avg",
                            stats.intake.rollingAvgText,
                            testTag = "stats-intake-rolling",
                        )
                        Text(
                            stats.intake.rollingTrendText,
                            style = DetailStyle,
                            color = HomeostasisColors.muted,
                        )
                        StatPairRow(
                            "on budget",
                            stats.intake.adherenceText,
                            testTag = "stats-intake-adherence",
                        )
                        Text(
                            "avg kcal by weekday",
                            style = DetailStyle,
                            color = HomeostasisColors.muted,
                        )
                        WeekdayBars(
                            values = stats.intake.weekdayAvgKcal.map { (it ?: 0.0).toFloat() },
                            testTag = "stats-intake-weekday",
                        )
                    }
                }
            }

            if (features.fasting) {
                TuiCard(label = "FASTS") {
                    StatPairRow("average", stats.fasts.averageText)
                    StatPairRow("longest", stats.fasts.longestText)
                    Text(
                        stats.fasts.adherenceText,
                        style = DetailStyle,
                        color = HomeostasisColors.text,
                    )
                    SegmentedMeter(progress = (stats.fasts.adherencePercent / 100.0).toFloat())
                    Text(stats.fasts.countText, style = DetailStyle, color = HomeostasisColors.muted)
                    if (stats.fasts.hasFasts) {
                        StatTripleRow(
                            labels = listOf("p25", "median", "p75"),
                            values = listOf(
                                stats.fasts.p25Text,
                                stats.fasts.medianText,
                                stats.fasts.p75Text,
                            ),
                            testTag = "stats-fast-quantiles",
                        )
                        StatPairRow(
                            "streak",
                            stats.fasts.streakText,
                            testTag = "stats-streak",
                        )
                        Text(
                            stats.fasts.streakDetail,
                            style = DetailStyle,
                            color = HomeostasisColors.muted,
                        )
                        StatPairRow(
                            "4-week avg",
                            stats.fasts.recentAvgText,
                            testTag = "stats-fast-trend",
                        )
                        Text(
                            stats.fasts.trendText,
                            style = DetailStyle,
                            color = HomeostasisColors.muted,
                        )
                        Text(
                            "fast days by weekday",
                            style = DetailStyle,
                            color = HomeostasisColors.muted,
                        )
                        WeekdayBars(
                            values = stats.fasts.weekdayCounts.map { it.toFloat() },
                            testTag = "stats-fast-weekday",
                        )
                    }
                }
            }

            if (!features.weighing && !features.calories && !features.fasting) {
                Text(
                    "no features enabled",
                    style = BodyStyle,
                    color = HomeostasisColors.muted,
                    modifier = Modifier.testTag("stats-empty"),
                )
            }
        }
    }
}

@Composable
private fun StatPairRow(label: String, value: String, testTag: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (testTag != null) it.testTag(testTag) else it },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(label, style = DetailStyle, color = HomeostasisColors.muted)
        Text(value, style = BodyStyle, color = HomeostasisColors.text)
    }
}

@Composable
private fun StatTripleRow(
    labels: List<String>,
    values: List<String>,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEachIndexed { index, label ->
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = DetailStyle, color = HomeostasisColors.muted)
                Text(
                    values.getOrElse(index) { "" },
                    style = BodyStyle,
                    color = HomeostasisColors.text,
                )
            }
        }
    }
}

@Composable
private fun WeekdayBars(values: List<Float>, testTag: String) {
    val labels = Weekday.entries.map { it.shortName }
    val maxValue = values.maxOrNull()?.coerceAtLeast(0f) ?: 0f
    val scale = if (maxValue <= 0f) 1f else maxValue
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        values.forEachIndexed { index, value ->
            val ratio = (value / scale).coerceIn(0f, 1f)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(top = 2.dp)
                        .background(HomeostasisColors.border),
                ) {
                    if (ratio > 0.01f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .fillMaxHeight(ratio)
                                .background(HomeostasisColors.bright),
                        )
                    }
                }
                Text(
                    labels.getOrElse(index) { "" },
                    style = DetailStyle,
                    color = HomeostasisColors.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun IntakeBars(days: List<DayStatus>, budgetKcal: Double) {
    if (days.isEmpty()) {
        Box(Modifier.fillMaxWidth().height(92.dp))
        return
    }
    val maxValue = run {
        var maximum = if (budgetKcal > 0.0) budgetKcal else 0.0
        for (day in days) {
            if (day.intakeKcal > maximum) maximum = day.intakeKcal
        }
        if (maximum <= 0.0) 1.0 else maximum
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .testTag("stats-intake-bars"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        days.forEach { day ->
            val ratio = (day.intakeKcal / maxValue).coerceIn(0.0, 1.0).toFloat()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(top = 4.dp)
                        .background(HomeostasisColors.border),
                ) {
                    if (ratio > 0.01f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .fillMaxHeight(ratio)
                                .background(
                                    if (day.isFuture) HomeostasisColors.muted
                                    else HomeostasisColors.bright,
                                ),
                        )
                    }
                }
                Text(
                    day.date.weekday().shortName,
                    style = DetailStyle,
                    color = HomeostasisColors.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
