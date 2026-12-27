package dev.kityr.homeostasis.domain.trend

import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrendTest {
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    private fun linearSeries(
        start: LocalDate,
        days: Int,
        startKg: Double,
        perDay: Double,
    ): List<WeightSample> = (0..days).map {
        WeightSample(start.addDays(it), startKg + perDay * it)
    }

    @Test
    fun emptyAndSingleInsufficient() {
        val today = d(2026, 3, 2)
        val empty = fitTrend(emptyList(), today)
        assertEquals(TrendStatus.INSUFFICIENT_DATA, empty.status)
        assertFalse(empty.hasEstimate)
        assertEquals(0, empty.daily.size)
        assertEquals(0, empty.acceptedPoints)
        assertFalse(empty.hasLastWeighIn)

        val one = fitTrend(listOf(WeightSample(today.addDays(-1), 80.0)), today)
        assertEquals(TrendStatus.INSUFFICIENT_DATA, one.status)
        assertFalse(one.hasEstimate)
        assertEquals(0, one.daily.size)
        assertEquals(1, one.acceptedPoints)
        assertTrue(one.hasLastWeighIn)
        assertEquals(today.addDays(-1), one.lastWeighIn)
    }

    @Test
    fun twoPointsEstimateRate() {
        val today = d(2026, 3, 2)
        val t = fitTrend(
            listOf(
                WeightSample(today.addDays(-30), 90.0),
                WeightSample(today, 87.0),
            ),
            today,
        )
        assertEquals(TrendStatus.READY, t.status)
        assertTrue(t.hasEstimate)
        val e = assertNotNull(t.estimate)
        assertEquals(-0.7, e.rateKgPerWeek, 0.2)
        assertEquals(87.0, e.weightKg, 0.35)
        assertTrue(e.sigmaKg > 0.0)
        assertTrue(e.bandLowKg < e.weightKg)
        assertTrue(e.bandHighKg > e.weightKg)
    }

    @Test
    fun noisyLinearLoss() {
        val today = d(2026, 6, 30)
        val start = today.addDays(-89)
        val samples = (0 until 90).map { day ->
            val wave = ((day * 37) % 11) / 10.0 - 0.5
            val noise = wave * 0.6
            WeightSample(start.addDays(day), 90.0 - 5.0 * day / 90.0 + noise)
        }
        val t = fitTrend(samples, today)
        assertEquals(TrendStatus.READY, t.status)
        assertEquals(90, t.acceptedPoints)
        assertEquals(0, t.rejectedPoints)
        val e = assertNotNull(t.estimate)
        assertEquals(85.0, e.weightKg, 0.4)
        assertEquals(-5.0 / 90.0 * 7.0, e.rateKgPerWeek, 0.2)
        assertTrue(e.sigmaKg < 0.35)
    }

    @Test
    fun irregularSpacing() {
        val today = d(2026, 4, 1)
        val days = intArrayOf(0, 3, 4, 10, 17, 30, 55)
        val samples = days.map {
            WeightSample(today.addDays(-55 + it), 88.0 - 0.1 * it)
        }
        val t = fitTrend(samples, today)
        assertTrue(t.hasEstimate)
        val e = assertNotNull(t.estimate)
        assertEquals(-0.7, e.rateKgPerWeek, 0.12)
        assertEquals(88.0 - 5.5, e.weightKg, 0.4)
    }

    @Test
    fun plateauNearZero() {
        val today = d(2026, 5, 1)
        val start = today.addDays(-60)
        val samples = (0..60).map { day ->
            val noise = (((day * 17) % 7) - 3) * 0.1
            WeightSample(start.addDays(day), 75.0 + noise)
        }
        val t = fitTrend(samples, today)
        val e = assertNotNull(t.estimate)
        assertTrue(abs(e.rateKgPerWeek) < 0.15)
        assertEquals(75.0, e.weightKg, 0.3)
    }

    @Test
    fun gainSeriesPositiveRateEta() {
        val today = d(2026, 5, 1)
        val samples = linearSeries(today.addDays(-40), 40, 60.0, 0.1)
        val t = fitTrend(samples, today)
        val e = assertNotNull(t.estimate)
        assertEquals(0.7, e.rateKgPerWeek, 0.12)
        val eta = assertNotNull(trendEtaToGoal(t, 70.0))
        assertTrue(eta > today)
    }

    @Test
    fun outlierGated() {
        val today = d(2026, 5, 1)
        val samples = (0..20).map {
            WeightSample(today.addDays(-20 + it), 80.0 - 0.05 * it)
        }.toMutableList()
        samples.add(WeightSample(today.addDays(-2), 95.0))
        val sorted = samples.sortedBy { it.date }
        val t = fitTrend(sorted, today)
        assertEquals(1, t.rejectedPoints)
        assertEquals(21, t.acceptedPoints)
        val e = assertNotNull(t.estimate)
        assertEquals(80.0 - 0.05 * 20.0, e.weightKg, 0.35)
        assertTrue(e.rateKgPerWeek < 0.0)
    }

    @Test
    fun reacquiresAfterTwoOutliers() {
        val today = d(2026, 5, 10)
        val samples = (0..30).map {
            WeightSample(today.addDays(-30 + it), 80.0)
        }.toMutableList()
        samples.add(WeightSample(today.addDays(1), 83.0))
        samples.add(WeightSample(today.addDays(2), 83.0))
        val t = fitTrend(samples, today.addDays(2))
        assertEquals(1, t.rejectedPoints)
        assertEquals(32, t.acceptedPoints)
        assertTrue(t.estimate!!.weightKg > 80.5)
    }

    @Test
    fun staleAfterSevenDays() {
        val today = d(2026, 6, 1)
        val samples = linearSeries(today.addDays(-9), 1, 80.0, 0.0)
        val stale = fitTrend(samples, today)
        assertEquals(TrendStatus.STALE, stale.status)
        assertEquals(8, stale.staleDays)
        assertTrue(stale.hasEstimate)

        val fresh = fitTrend(samples, today.addDays(-1))
        assertEquals(TrendStatus.READY, fresh.status)
        assertEquals(7, fresh.staleDays)
    }

    @Test
    fun dampedExtrapolation() {
        val w = 80.0
        val r = 0.1
        assertEquals(w, dampedExtrapolate(w, r, 0.0), 1e-4)
        val horizon = DAMPING_HORIZON_DAYS.toDouble()
        assertEquals(
            w + r * horizon * 0.85,
            dampedExtrapolate(w, r, horizon),
            1e-3,
        )
        assertEquals(
            w + r * (horizon * 0.85 + 10.0 * DAMPING_FACTOR),
            dampedExtrapolate(w, r, horizon + 10.0),
            1e-3,
        )
        assertTrue(dampedExtrapolate(w, r, 30.0) < w + r * 30.0)
    }

    @Test
    fun etaDampedForecast() {
        val today = d(2026, 7, 1)
        val samples = listOf(
            WeightSample(today.addDays(-20), 92.0),
            WeightSample(today, 90.0),
        )
        val t = fitTrend(samples, today)
        val e = assertNotNull(t.estimate)
        val w = e.weightKg
        val r = e.rateKgPerDay
        assertTrue(r < 0.0)

        val eta = assertNotNull(trendEtaToGoal(t, 80.0))
        val days = eta.daysSince(today)
        val valueOnEta = dampedExtrapolate(w, r, days.toDouble())
        val valueBefore = dampedExtrapolate(w, r, (days - 1).toDouble())
        assertTrue(valueOnEta <= 80.0 + 1e-4)
        assertTrue(valueBefore > 80.0 + 1e-4)

        assertNull(trendEtaToGoal(t, 100.0))
        assertEquals(today, trendEtaToGoal(t, e.weightKg))
    }

    @Test
    fun goalLineProjection() {
        val today = d(2026, 7, 1)
        val samples = listOf(
            WeightSample(today.addDays(-30), 92.0),
            WeightSample(today, 90.0),
        )
        val t = fitTrend(samples, today)
        val goalDate = today.addDays(200)
        val line = assertNotNull(trendGoalLine(t, 80.0, goalDate))
        assertEquals(90.0, goalLineWeightAt(line, today), 1.0)
        assertEquals(80.0, goalLineWeightAt(line, goalDate), 1e-4)
        assertEquals(
            (line.startWeightKg + 80.0) / 2.0,
            goalLineWeightAt(line, today.addDays(100)),
            1e-3,
        )
        val atStart = goalLineWeightAt(line, today.addDays(-10))
        val atEnd = goalLineWeightAt(line, today)
        assertEquals(atStart, atEnd, 1e-4)
        assertEquals(80.0, goalLineWeightAt(line, today.addDays(300)), 1e-4)

        val p = assertNotNull(trendProjectGoal(t, 80.0, goalDate))
        assertTrue(p.hasEta)
        assertTrue(p.onTrack)
        assertTrue(p.projectedWeightKg < 80.0)
        assertTrue(p.deviationKg < 0.0)

        val aggressive = assertNotNull(trendProjectGoal(t, 80.0, today.addDays(10)))
        assertFalse(aggressive.onTrack)
        assertTrue(aggressive.projectedWeightKg > 80.0)
        assertTrue(aggressive.deviationKg > 0.0)
    }

    @Test
    fun forecastAndHistory() {
        val today = d(2026, 7, 1)
        val samples = linearSeries(today.addDays(-30), 30, 85.0, -0.1)
        val t = fitTrend(samples, today)
        assertEquals(31, t.daily.size)
        assertEquals(today.addDays(-30), t.daily.first().date)
        assertEquals(today, t.daily.last().date)

        val forecast = assertNotNull(trendForecast(t, today.addDays(120)))
        assertEquals(120, forecast.size)
        assertEquals(today.addDays(1), forecast.first().date)
        assertEquals(today.addDays(120), forecast.last().date)
        assertTrue(forecast.last().weightKg < forecast.first().weightKg)
        assertTrue(forecast.last().sigmaKg > forecast.first().sigmaKg)
        val atHorizon = forecast[DAMPING_HORIZON_DAYS - 1]
        assertEquals(
            t.estimate!!.rateKgPerWeek * DAMPING_FACTOR,
            atHorizon.rateKgPerWeek,
            1e-3,
        )
        val beforeHorizon = forecast[DAMPING_HORIZON_DAYS - 2]
        assertTrue(abs(beforeHorizon.rateKgPerWeek) > abs(atHorizon.rateKgPerWeek))
        assertEquals(atHorizon.rateKgPerWeek, forecast.last().rateKgPerWeek, 1e-3)
    }

    @Test
    fun stalePredictsForwardWiderBand() {
        val last = d(2026, 5, 1)
        val samples = linearSeries(last.addDays(-20), 20, 85.0, -0.1)
        val fresh = fitTrend(samples, last)
        val later = fitTrend(samples, last.addDays(14))
        assertEquals(TrendStatus.STALE, later.status)
        assertTrue(fresh.hasEstimate && later.hasEstimate)
        assertTrue(later.estimate!!.weightKg < fresh.estimate!!.weightKg)
        assertTrue(later.estimate!!.sigmaKg > fresh.estimate!!.sigmaKg)
    }

    @Test
    fun sameDayAndInvalidValues() {
        val today = d(2026, 3, 2)
        val samples = listOf(
            WeightSample(today, 80.0),
            WeightSample(today, 79.0),
            WeightSample(today.addDays(-5), Double.NaN),
            WeightSample(today.addDays(-4), -5.0),
            WeightSample(today.addDays(3), 70.0),
        )
        val t = fitTrend(samples, today)
        assertEquals(TrendStatus.READY, t.status)
        assertEquals(2, t.acceptedPoints)
        assertTrue(t.hasLastWeighIn)
        assertEquals(today, t.lastWeighIn)
        assertTrue(t.hasEstimate)
        assertEquals(79.5, t.estimate!!.weightKg, 0.35)
        assertEquals(today, t.daily.last().date)
    }

    @Test
    fun weightSampleBucketsByOffset() {
        val date = d(2026, 3, 2)
        val late = Timestamp.fromLocalDate(date, 0, 30, 120)
        val utc = Timestamp(late.epochMs, 0)
        assertEquals(date, WeightSample.fromTimestamp(late, 80.0).date)
        assertEquals(date.addDays(-1), WeightSample.fromTimestamp(utc, 80.0).date)
    }
}
