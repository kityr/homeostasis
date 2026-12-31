package dev.kityr.homeostasis.domain.history

import dev.kityr.homeostasis.domain.fasting.derivedFasts
import dev.kityr.homeostasis.domain.format.MIDDLE_DOT
import dev.kityr.homeostasis.domain.format.fmtGrouped
import dev.kityr.homeostasis.domain.format.fmtSpan
import dev.kityr.homeostasis.domain.format.fmtTimeOfDay
import dev.kityr.homeostasis.domain.format.fmtWeight
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastOrigin
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.units.Units

enum class HistoryItemKind { MEAL, WEIGHT, FAST_STORED, FAST_DERIVED }

data class HistoryItem(
    val kind: HistoryItemKind,
    val recordId: Long,
    val at: Timestamp,
    val whenText: String,
    val summary: String,
)

private fun formatWhen(at: Timestamp): String =
    "${at.localDate.format()} $MIDDLE_DOT ${fmtTimeOfDay(at)}"

private fun fastOriginLabel(origin: FastOrigin): String = when (origin) {
    FastOrigin.ZERO -> "zero"
    FastOrigin.DERIVED -> "derived"
    FastOrigin.MANUAL -> "manual"
}

private fun describeFast(fast: Fast, now: Timestamp, derived: Boolean): String {
    val span = fmtSpan(fast.durationMin(now).toLong())
    return when {
        derived -> "$span $MIDDLE_DOT derived"
        fast.isOpen -> "$span $MIDDLE_DOT ${fastOriginLabel(fast.origin)} $MIDDLE_DOT open"
        else -> "$span $MIDDLE_DOT ${fastOriginLabel(fast.origin)}"
    }
}

fun historyBuild(
    settings: Settings,
    meals: List<Meal>,
    weights: List<WeightEntry>,
    fasts: List<Fast>,
    now: Timestamp,
): List<HistoryItem> {
    val derived = if (settings.features.calories && meals.isNotEmpty()) {
        derivedFasts(meals, now, settings.fast.thresholdMin, settings.fast.targetMin)
    } else {
        emptyList()
    }
    val total = meals.size + weights.size + fasts.size + derived.size
    if (total == 0) return emptyList()

    val items = ArrayList<HistoryItem>(total)
    val units = settings.units
    val unit = units.weightUnit

    for (meal in meals) {
        val kcal = fmtGrouped(meal.kcal.toLong())
        val summary = if (!meal.description.isNullOrEmpty()) {
            "$kcal kcal $MIDDLE_DOT ${meal.description}"
        } else {
            "$kcal kcal"
        }
        items.add(
            HistoryItem(
                kind = HistoryItemKind.MEAL,
                recordId = meal.id,
                at = meal.at,
                whenText = formatWhen(meal.at),
                summary = summary,
            ),
        )
    }
    for (weight in weights) {
        items.add(
            HistoryItem(
                kind = HistoryItemKind.WEIGHT,
                recordId = weight.id,
                at = weight.at,
                whenText = formatWhen(weight.at),
                summary = "${fmtWeight(weight.kg, units)} $unit",
            ),
        )
    }
    for (fast in fasts) {
        items.add(
            HistoryItem(
                kind = HistoryItemKind.FAST_STORED,
                recordId = fast.id,
                at = fast.start,
                whenText = formatWhen(fast.start),
                summary = describeFast(fast, now, false),
            ),
        )
    }
    for (fast in derived) {
        items.add(
            HistoryItem(
                kind = HistoryItemKind.FAST_DERIVED,
                recordId = 0,
                at = fast.start,
                whenText = formatWhen(fast.start),
                summary = describeFast(fast, now, true),
            ),
        )
    }

    return items.sortedWith(
        compareByDescending<HistoryItem> { it.at.epochMs }
            .thenBy { it.kind.ordinal }
            .thenBy { it.recordId },
    )
}

@Suppress("unused")
private val suppressUnusedUnits: Units = Units.METRIC

fun historyDayFilter(items: List<HistoryItem>, day: LocalDate?): List<HistoryItem> =
    if (day == null) items else items.filter { it.at.localDate == day }
