package dev.kityr.homeostasis.domain.fasting

import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastOrigin
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FastingTest {
    private val offset = 120

    private fun t(y: Int, m: Int, day: Int, h: Int, min: Int): Timestamp =
        Timestamp.fromLocalDate(LocalDate.of(y, m, day), h, min, offset)

    private fun meal(at: Timestamp, kcal: Int): Meal = Meal.manual(at, kcal)

    @Test
    fun occasionsMerge30Min() {
        val meals = listOf(
            meal(t(2026, 3, 2, 12, 0), 400),
            meal(t(2026, 3, 2, 12, 20), 200),
            meal(t(2026, 3, 2, 12, 40), 100),
            meal(t(2026, 3, 2, 13, 11), 500),
            meal(t(2026, 3, 2, 13, 30), 100),
        )
        val occasions = eatingOccasions(meals, MEAL_MERGE_MIN)
        assertEquals(2, occasions.size)
        assertEquals(t(2026, 3, 2, 12, 0).epochMs, occasions[0].start.epochMs)
        assertEquals(t(2026, 3, 2, 12, 40).epochMs, occasions[0].end.epochMs)
        assertEquals(3, occasions[0].mealCount)
        assertEquals(t(2026, 3, 2, 13, 11).epochMs, occasions[1].start.epochMs)
        assertEquals(t(2026, 3, 2, 13, 30).epochMs, occasions[1].end.epochMs)
        assertEquals(2, occasions[1].mealCount)
    }

    @Test
    fun exact30MinMerges() {
        val meals = listOf(
            meal(t(2026, 3, 2, 12, 0), 300),
            meal(t(2026, 3, 2, 12, 30), 300),
        )
        val occasions = eatingOccasions(meals, MEAL_MERGE_MIN)
        assertEquals(1, occasions.size)
        assertEquals(t(2026, 3, 2, 12, 30).epochMs, occasions[0].end.epochMs)
    }

    @Test
    fun gapsCrossDaysOwnerStart() {
        val meals = listOf(
            meal(t(2026, 3, 2, 18, 0), 700),
            meal(t(2026, 3, 3, 10, 0), 500),
            meal(t(2026, 3, 3, 18, 0), 700),
        )
        val now = t(2026, 3, 3, 18, 0)
        val gaps = mealGaps(meals, MEAL_MERGE_MIN, now)
        assertEquals(2, gaps.size)
        assertEquals(t(2026, 3, 2, 18, 0).epochMs, gaps[0].start.epochMs)
        assertTrue(gaps[0].hasEnd)
        assertEquals(t(2026, 3, 3, 10, 0).epochMs, gaps[0].end!!.epochMs)
        assertEquals(16 * 60, gaps[0].durationMin(now))
        assertEquals(LocalDate.of(2026, 3, 2), gaps[0].startDate)
        assertFalse(gaps[0].isOngoing)
        assertEquals(8 * 60, gaps[1].durationMin(now))
    }

    @Test
    fun midnightOwnedByStartDay() {
        val meals = listOf(
            meal(t(2026, 3, 2, 19, 30), 300),
            meal(t(2026, 3, 3, 8, 0), 400),
        )
        val now = t(2026, 3, 3, 8, 0)
        val fasts = derivedFasts(meals, now, 720, 960)
        assertEquals(1, fasts.size)
        assertEquals(t(2026, 3, 2, 19, 30).epochMs, fasts[0].start.epochMs)
        assertEquals(LocalDate.of(2026, 3, 2), fasts[0].start.localDate)
        assertEquals(12 * 60 + 30, fasts[0].durationMin(now))
        assertEquals(FastOrigin.DERIVED, fasts[0].origin)
    }

    @Test
    fun thresholdFilters() {
        val meals = listOf(
            meal(t(2026, 3, 2, 8, 0), 300),
            meal(t(2026, 3, 2, 19, 0), 600),
            meal(t(2026, 3, 3, 9, 0), 300),
        )
        val now = t(2026, 3, 3, 9, 0)
        var fasts = derivedFasts(meals, now, 720, 960)
        assertEquals(1, fasts.size)
        assertEquals(t(2026, 3, 2, 19, 0).epochMs, fasts[0].start.epochMs)
        assertEquals(14 * 60, fasts[0].durationMin(now))
        fasts = derivedFasts(meals, now, 900, 960)
        assertEquals(0, fasts.size)
    }

    @Test
    fun exactThresholdCounts() {
        val meals = listOf(
            meal(t(2026, 3, 2, 18, 0), 600),
            meal(t(2026, 3, 3, 6, 0), 300),
        )
        val now = t(2026, 3, 3, 6, 0)
        val fasts = derivedFasts(meals, now, 720, 960)
        assertEquals(1, fasts.size)
        assertEquals(720, fasts[0].durationMin(now))
    }

    @Test
    fun largestPerDayWins() {
        val meals = listOf(
            meal(t(2026, 3, 2, 0, 0), 200),
            meal(t(2026, 3, 2, 14, 0), 500),
            meal(t(2026, 3, 3, 6, 0), 300),
        )
        val now = t(2026, 3, 3, 6, 0)
        val fasts = derivedFasts(meals, now, 720, 960)
        assertEquals(1, fasts.size)
        assertEquals(t(2026, 3, 2, 14, 0).epochMs, fasts[0].start.epochMs)
        assertEquals(16 * 60, fasts[0].durationMin(now))
    }

    @Test
    fun multidayNoCap() {
        val meals = listOf(
            meal(t(2026, 3, 2, 18, 0), 600),
            meal(t(2026, 3, 5, 8, 0), 400),
        )
        val now = t(2026, 3, 5, 8, 0)
        val fasts = derivedFasts(meals, now, 720, 960)
        assertEquals(1, fasts.size)
        assertEquals(62 * 60, fasts[0].durationMin(now))
        assertEquals(LocalDate.of(2026, 3, 2), fasts[0].start.localDate)
    }

    @Test
    fun backfillSplitsGap() {
        val breakfast = meal(t(2026, 3, 2, 8, 0), 300)
        val dinner = meal(t(2026, 3, 3, 20, 0), 700)
        val now = t(2026, 3, 3, 20, 0)

        var fasts = derivedFasts(listOf(breakfast, dinner), now, 720, 960)
        assertEquals(1, fasts.size)
        assertEquals(36 * 60, fasts[0].durationMin(now))

        val lunch = meal(t(2026, 3, 2, 12, 0), 500)
        fasts = derivedFasts(listOf(breakfast, lunch, dinner), now, 720, 960)
        assertEquals(1, fasts.size)
        assertEquals(32 * 60, fasts[0].durationMin(now))
    }

    @Test
    fun ongoingGapLive() {
        val meals = listOf(meal(t(2026, 3, 2, 18, 0), 600))
        var fasts = derivedFasts(meals, t(2026, 3, 3, 5, 0), 720, 960)
        assertEquals(0, fasts.size)

        val later = t(2026, 3, 3, 8, 0)
        fasts = derivedFasts(meals, later, 720, 960)
        assertEquals(1, fasts.size)
        assertEquals(t(2026, 3, 2, 18, 0).epochMs, fasts[0].start.epochMs)
        assertNull(fasts[0].end)
        assertTrue(fasts[0].isOpen)
        assertEquals(14 * 60, fasts[0].durationMin(later))

        val evenLater = t(2026, 3, 3, 10, 0)
        fasts = derivedFasts(meals, evenLater, 720, 960)
        assertEquals(16 * 60, fasts[0].durationMin(evenLater))
    }

    @Test
    fun futureMealsIgnored() {
        val now = t(2026, 3, 2, 12, 0)
        val meals = listOf(
            meal(t(2026, 3, 2, 8, 0), 300),
            meal(t(2026, 3, 2, 20, 0), 600),
        )
        assertEquals(0, derivedFasts(meals, now, 720, 960).size)
        assertEquals(1, mealGaps(meals, MEAL_MERGE_MIN, now).size)
    }

    @Test
    fun classicIdle() {
        val now = t(2026, 3, 5, 12, 0)
        val fasts = listOf(
            Fast(
                id = 1,
                start = t(2026, 3, 4, 20, 0),
                end = t(2026, 3, 5, 9, 0),
                targetMin = 960,
                origin = FastOrigin.MANUAL,
            ),
        )
        val timer = classicTimer(fasts, 960, now)
        assertEquals(ClassicTimerKind.IDLE, timer.kind)
        assertTrue(timer.hasSinceLast)
        assertEquals(180, timer.sinceLastFastMin)
        assertEquals(t(2026, 3, 5, 9, 0).epochMs, timer.lastFastEnd!!.epochMs)

        val empty = classicTimer(emptyList(), 960, now)
        assertEquals(ClassicTimerKind.IDLE, empty.kind)
        assertFalse(empty.hasSinceLast)
        assertNull(empty.lastFastEnd)
    }

    @Test
    fun classicActive() {
        val start = t(2026, 3, 5, 12, 0)
        val fast = startFast(start, 960)

        var timer = classicTimer(listOf(fast), 960, t(2026, 3, 5, 20, 0))
        assertEquals(ClassicTimerKind.ACTIVE, timer.kind)
        assertEquals(480, timer.active!!.elapsedMin)
        assertEquals(480, timer.active!!.remainingMin)
        assertFalse(timer.active!!.overtime)
        assertEquals(0.5, timer.active!!.progress, 1e-3)

        timer = classicTimer(listOf(fast), 960, t(2026, 3, 6, 6, 0))
        assertEquals(ClassicTimerKind.ACTIVE, timer.kind)
        assertEquals(18 * 60, timer.active!!.elapsedMin)
        assertEquals(-120, timer.active!!.remainingMin)
        assertTrue(timer.active!!.overtime)
        assertEquals(1.0, timer.active!!.progress, 1e-6)

        val stopped = stopFast(fast, t(2026, 3, 6, 6, 0))
        assertEquals(BackfillError.OK, stopped.error)
        val closed = assertNotNull(stopped.fast)
        assertFalse(closed.isOpen)
        assertEquals(t(2026, 3, 6, 6, 0).epochMs, closed.end!!.epochMs)
        timer = classicTimer(listOf(closed), 960, t(2026, 3, 6, 9, 0))
        assertEquals(ClassicTimerKind.IDLE, timer.kind)
        assertEquals(180, timer.sinceLastFastMin)
        assertEquals(t(2026, 3, 6, 6, 0).epochMs, timer.lastFastEnd!!.epochMs)
    }

    @Test
    fun classicIgnoresDerivedUsesTarget() {
        val now = t(2026, 3, 5, 12, 0)
        val fasts = listOf(
            Fast(
                id = 1,
                start = t(2026, 3, 5, 4, 0),
                end = null,
                targetMin = 1080,
                origin = FastOrigin.MANUAL,
            ),
            Fast(
                id = 2,
                start = t(2026, 3, 1, 0, 0),
                end = t(2026, 3, 1, 16, 0),
                targetMin = 960,
                origin = FastOrigin.DERIVED,
            ),
        )
        val timer = classicTimer(fasts, 960, now)
        assertEquals(ClassicTimerKind.ACTIVE, timer.kind)
        assertEquals(1080, timer.active!!.targetMin)
        assertEquals(480, timer.active!!.elapsedMin)
        assertEquals(600, timer.active!!.remainingMin)
    }

    @Test
    fun mealLogTimerStates() {
        val meals = listOf(meal(t(2026, 3, 2, 18, 0), 600))
        var timer = mealLogTimer(meals, t(2026, 3, 3, 2, 0), 960, 720)
        assertEquals(MealLogTimerKind.GAP, timer.kind)
        assertEquals(t(2026, 3, 2, 18, 0).epochMs, timer.gapStart!!.epochMs)
        assertEquals(480, timer.elapsedMin)
        assertEquals(960, timer.targetMin)
        assertEquals(480, timer.remainingMin)
        assertEquals(0.5, timer.progress, 1e-3)
        assertFalse(timer.isFast)

        timer = mealLogTimer(meals, t(2026, 3, 3, 7, 0), 960, 720)
        assertEquals(13 * 60, timer.elapsedMin)
        assertTrue(timer.isFast)

        val more = listOf(
            meal(t(2026, 3, 2, 18, 0), 600),
            meal(t(2026, 3, 3, 7, 0), 400),
        )
        timer = mealLogTimer(more, t(2026, 3, 3, 7, 0), 960, 720)
        assertEquals(MealLogTimerKind.GAP, timer.kind)
        assertEquals(t(2026, 3, 3, 7, 0).epochMs, timer.gapStart!!.epochMs)
        assertEquals(0, timer.elapsedMin)
        assertFalse(timer.isFast)
    }

    @Test
    fun mealLogNoMeals() {
        val timer = mealLogTimer(emptyList(), t(2026, 3, 2, 12, 0), 960, 720)
        assertEquals(MealLogTimerKind.NO_MEALS, timer.kind)
    }

    @Test
    fun backfillValidation() {
        val now = t(2026, 3, 2, 12, 0)
        assertEquals(BackfillError.OK, validatePastTimestamp(now, now))
        assertEquals(BackfillError.OK, validatePastTimestamp(t(2026, 3, 2, 11, 59), now))
        assertEquals(
            BackfillError.FUTURE_TIMESTAMP,
            validatePastTimestamp(t(2026, 3, 2, 12, 1), now),
        )
        val start = t(2026, 3, 1, 20, 0)
        val goodEnd = t(2026, 3, 2, 9, 0)
        assertEquals(BackfillError.OK, validateFastSpan(start, goodEnd, now))
        val badEnd = t(2026, 3, 1, 19, 0)
        assertEquals(BackfillError.END_BEFORE_START, validateFastSpan(start, badEnd, now))
        val future = t(2026, 3, 2, 13, 0)
        assertEquals(BackfillError.FUTURE_TIMESTAMP, validateFastSpan(future, null, now))
        assertEquals(BackfillError.FUTURE_TIMESTAMP, validateFastSpan(start, future, now))
        assertEquals(BackfillError.OK, validateFastSpan(start, null, now))
    }

    @Test
    fun presetsAndDefaults() {
        assertEquals(12, FAST_PRESETS_HOURS[0])
        assertEquals(14, FAST_PRESETS_HOURS[1])
        assertEquals(16, FAST_PRESETS_HOURS[2])
        assertEquals(18, FAST_PRESETS_HOURS[3])
        assertEquals(20, FAST_PRESETS_HOURS[4])
        assertEquals(24, FAST_PRESETS_HOURS[5])
        assertEquals(16 * 60, DEFAULT_FAST_TARGET_MIN)
        assertEquals(12 * 60, DEFAULT_FAST_THRESHOLD_MIN)
    }
}
