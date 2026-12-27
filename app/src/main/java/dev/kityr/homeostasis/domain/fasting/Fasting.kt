package dev.kityr.homeostasis.domain.fasting

import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastOrigin
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.MS_PER_MINUTE
import dev.kityr.homeostasis.domain.time.Timestamp

const val MEAL_MERGE_MIN = 30
const val DEFAULT_FAST_THRESHOLD_MIN = 12 * 60
const val DEFAULT_FAST_TARGET_MIN = 16 * 60
val FAST_PRESETS_HOURS = intArrayOf(12, 14, 16, 18, 20, 24)

data class EatingOccasion(
    val start: Timestamp,
    val end: Timestamp,
    val mealCount: Int,
)

data class MealGap(
    val start: Timestamp,
    val end: Timestamp?,
    val startDate: LocalDate,
) {
    val hasEnd: Boolean get() = end != null
    val isOngoing: Boolean get() = end == null

    fun durationMs(now: Timestamp): Long {
        val endMs = end?.epochMs ?: now.epochMs
        val d = endMs - start.epochMs
        return if (d > 0) d else 0
    }

    fun durationMin(now: Timestamp): Int = (durationMs(now) / MS_PER_MINUTE).toInt()
}

fun eatingOccasions(meals: List<Meal>, mergeMin: Int): List<EatingOccasion> {
    if (meals.isEmpty()) return emptyList()
    val sorted = meals.sortedBy { it.at.epochMs }
    val mergeMs = mergeMin.toLong() * MS_PER_MINUTE
    val occasions = ArrayList<EatingOccasion>()
    for (meal in sorted) {
        if (occasions.isNotEmpty()) {
            val last = occasions.last()
            if (meal.at.epochMs - last.end.epochMs <= mergeMs) {
                occasions[occasions.size - 1] = last.copy(
                    end = meal.at,
                    mealCount = last.mealCount + 1,
                )
                continue
            }
        }
        occasions.add(EatingOccasion(meal.at, meal.at, 1))
    }
    return occasions
}

fun mealGaps(
    meals: List<Meal>,
    mergeMin: Int,
    now: Timestamp,
): List<MealGap> {
    val current = meals.filter { it.at.epochMs <= now.epochMs }
    val occasions = eatingOccasions(current, mergeMin)
    if (occasions.isEmpty()) return emptyList()

    val gaps = ArrayList<MealGap>()
    for (i in 0 until occasions.size - 1) {
        val start = occasions[i].end
        gaps.add(
            MealGap(
                start = start,
                end = occasions[i + 1].start,
                startDate = start.localDate,
            ),
        )
    }
    val last = occasions.last()
    if (now.epochMs > last.end.epochMs) {
        gaps.add(
            MealGap(
                start = last.end,
                end = null,
                startDate = last.end.localDate,
            ),
        )
    }
    return gaps
}

fun derivedFasts(
    meals: List<Meal>,
    now: Timestamp,
    thresholdMin: Int,
    targetMin: Int,
): List<Fast> {
    val gaps = mealGaps(meals, MEAL_MERGE_MIN, now)
    if (gaps.isEmpty()) return emptyList()

    val thresholdMs = thresholdMin.toLong() * MS_PER_MINUTE
    data class Largest(var date: LocalDate, var duration: Long, var gap: MealGap)

    val largest = ArrayList<Largest>()
    for (gap in gaps) {
        val duration = gap.durationMs(now)
        if (duration < thresholdMs) continue
        val existingIndex = largest.indexOfFirst { it.date == gap.startDate }
        if (existingIndex >= 0) {
            if (duration > largest[existingIndex].duration) {
                largest[existingIndex] = Largest(gap.startDate, duration, gap)
            }
        } else {
            largest.add(Largest(gap.startDate, duration, gap))
        }
    }
    largest.sortWith(
        compareBy<Largest> { it.date }.thenBy { it.gap.start.epochMs },
    )
    return largest.map { entry ->
        Fast(
            id = 0,
            start = entry.gap.start,
            end = entry.gap.end,
            targetMin = targetMin,
            origin = FastOrigin.DERIVED,
        )
    }
}

data class ActiveTimer(
    val fastStart: Timestamp,
    val targetMin: Int,
    val elapsedMin: Int,
    val remainingMin: Int,
    val progress: Double,
    val overtime: Boolean,
)

enum class ClassicTimerKind { IDLE, ACTIVE }

data class ClassicTimer(
    val kind: ClassicTimerKind,
    val hasSinceLast: Boolean = false,
    val sinceLastFastMin: Int = 0,
    val lastFastEnd: Timestamp? = null,
    val active: ActiveTimer? = null,
) {
    val isActive: Boolean get() = kind == ClassicTimerKind.ACTIVE
}

fun classicTimer(
    fasts: List<Fast>,
    defaultTargetMin: Int,
    now: Timestamp,
): ClassicTimer {
    val open = fasts
        .filter { it.origin != FastOrigin.DERIVED && it.isOpen }
        .maxByOrNull { it.start.epochMs }
    if (open != null) {
        val targetMin = if (open.targetMin > 0) open.targetMin else defaultTargetMin
        val elapsedMs = (now.epochMs - open.start.epochMs).coerceAtLeast(0)
        val elapsedMin = (elapsedMs / MS_PER_MINUTE).toInt()
        val remainingMin = targetMin - elapsedMin
        val progress = if (targetMin == 0) {
            1.0
        } else {
            (elapsedMin.toDouble() / targetMin.toDouble()).coerceIn(0.0, 1.0)
        }
        return ClassicTimer(
            kind = ClassicTimerKind.ACTIVE,
            active = ActiveTimer(
                fastStart = open.start,
                targetMin = targetMin,
                elapsedMin = elapsedMin,
                remainingMin = remainingMin,
                progress = progress,
                overtime = remainingMin < 0,
            ),
        )
    }

    val lastEnd = fasts
        .filter { it.origin != FastOrigin.DERIVED && it.end != null }
        .mapNotNull { it.end }
        .maxByOrNull { it.epochMs }
    if (lastEnd != null) {
        val sinceMs = (now.epochMs - lastEnd.epochMs).coerceAtLeast(0)
        return ClassicTimer(
            kind = ClassicTimerKind.IDLE,
            hasSinceLast = true,
            sinceLastFastMin = (sinceMs / MS_PER_MINUTE).toInt(),
            lastFastEnd = lastEnd,
        )
    }
    return ClassicTimer(kind = ClassicTimerKind.IDLE)
}

enum class MealLogTimerKind { NO_MEALS, GAP }

data class MealLogTimer(
    val kind: MealLogTimerKind,
    val gapStart: Timestamp? = null,
    val elapsedMin: Int = 0,
    val targetMin: Int = 0,
    val remainingMin: Int = 0,
    val progress: Double = 0.0,
    val isFast: Boolean = false,
)

fun mealLogTimer(
    meals: List<Meal>,
    now: Timestamp,
    targetMin: Int,
    thresholdMin: Int,
): MealLogTimer {
    val current = meals.filter { it.at.epochMs <= now.epochMs }
    val occasions = eatingOccasions(current, MEAL_MERGE_MIN)
    if (occasions.isEmpty()) return MealLogTimer(MealLogTimerKind.NO_MEALS)

    val last = occasions.last()
    val elapsedMs = (now.epochMs - last.end.epochMs).coerceAtLeast(0)
    val elapsedMin = (elapsedMs / MS_PER_MINUTE).toInt()
    val remainingMin = targetMin - elapsedMin
    val progress = if (targetMin == 0) {
        1.0
    } else {
        (elapsedMin.toDouble() / targetMin.toDouble()).coerceIn(0.0, 1.0)
    }
    return MealLogTimer(
        kind = MealLogTimerKind.GAP,
        gapStart = last.end,
        elapsedMin = elapsedMin,
        targetMin = targetMin,
        remainingMin = remainingMin,
        progress = progress,
        isFast = elapsedMs >= thresholdMin.toLong() * MS_PER_MINUTE,
    )
}

enum class BackfillError { OK, FUTURE_TIMESTAMP, END_BEFORE_START }

fun validatePastTimestamp(at: Timestamp, now: Timestamp): BackfillError =
    if (at.epochMs > now.epochMs) BackfillError.FUTURE_TIMESTAMP else BackfillError.OK

fun validateFastSpan(start: Timestamp, end: Timestamp?, now: Timestamp): BackfillError {
    val startError = validatePastTimestamp(start, now)
    if (startError != BackfillError.OK) return startError
    if (end != null) {
        val endError = validatePastTimestamp(end, now)
        if (endError != BackfillError.OK) return endError
        if (end.epochMs < start.epochMs) return BackfillError.END_BEFORE_START
    }
    return BackfillError.OK
}

fun startFast(start: Timestamp, targetMin: Int): Fast = Fast(
    id = 0,
    start = start,
    end = null,
    targetMin = targetMin,
    origin = FastOrigin.MANUAL,
)

data class StopFastResult(val error: BackfillError, val fast: Fast?)

fun stopFast(fast: Fast, end: Timestamp): StopFastResult =
    if (end.epochMs < fast.start.epochMs) {
        StopFastResult(BackfillError.END_BEFORE_START, null)
    } else {
        StopFastResult(BackfillError.OK, fast.copy(end = end))
    }
