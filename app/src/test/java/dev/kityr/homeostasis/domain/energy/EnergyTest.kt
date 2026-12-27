package dev.kityr.homeostasis.domain.energy

import dev.kityr.homeostasis.domain.model.ActivityLevel
import dev.kityr.homeostasis.domain.model.Profile
import dev.kityr.homeostasis.domain.model.Sex
import dev.kityr.homeostasis.domain.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class EnergyTest {
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    private fun sampleProfile() = Profile(
        birthDate = d(1996, 1, 1),
        sex = Sex.MALE,
        heightCm = 180.0,
        activity = ActivityLevel.SEDENTARY,
        healthConnect = false,
    )

    @Test
    fun mifflin() {
        assertEquals(1780.0, mifflinStJeor(Sex.MALE, 80.0, 180.0, 30), 1e-3)
        assertEquals(1614.0, mifflinStJeor(Sex.FEMALE, 80.0, 180.0, 30), 1e-3)
    }

    @Test
    fun activityMultipliers() {
        assertEquals(1.2, activityMultiplier(ActivityLevel.SEDENTARY), 1e-6)
        assertEquals(1.375, activityMultiplier(ActivityLevel.LIGHT), 1e-6)
        assertEquals(1.55, activityMultiplier(ActivityLevel.MODERATE), 1e-6)
        assertEquals(1.725, activityMultiplier(ActivityLevel.ACTIVE), 1e-6)
        assertEquals(1.9, activityMultiplier(ActivityLevel.VERY_ACTIVE), 1e-6)
    }

    @Test
    fun bmiAndCategories() {
        assertEquals(24.691358, bmi(80.0, 180.0), 1e-3)
        assertEquals(BmiCategory.UNDERWEIGHT, bmiCategory(18.4))
        assertEquals(BmiCategory.NORMAL, bmiCategory(18.5))
        assertEquals(BmiCategory.NORMAL, bmiCategory(24.99))
        assertEquals(BmiCategory.OVERWEIGHT, bmiCategory(25.0))
        assertEquals(BmiCategory.OVERWEIGHT, bmiCategory(29.99))
        assertEquals(BmiCategory.OBESE, bmiCategory(30.0))
    }

    @Test
    fun healthyRangeAndPresets() {
        val (low, high) = healthyWeightRange(180.0)
        assertEquals(18.5 * 3.24, low, 1e-3)
        assertEquals(24.9 * 3.24, high, 1e-3)
        val p = goalWeightPresets(180.0)
        assertEquals(18.5 * 3.24, p.bmi18_5, 1e-3)
        assertEquals(22.0 * 3.24, p.bmi22, 1e-3)
        assertEquals(24.9 * 3.24, p.bmi24_9, 1e-3)
    }

    @Test
    fun profileTdee() {
        val p = sampleProfile()
        val today = d(2026, 1, 1)
        assertEquals(1780.0, profileBmr(p, 80.0, today), 1e-3)
        val t = profileTdee(p, 80.0, today)
        assertEquals(1780.0 * 1.2, t.tdeeKcal, 1e-2)
        assertEquals(TdeeSource.MULTIPLIER, t.source)
    }

    @Test
    fun healthConnectMean14Days() {
        val today = d(2026, 3, 14)
        val samples = (0 until 14).map {
            ActiveCalorieDay(today.addDays(-it), 300.0 + it)
        }
        val result = assertNotNull(healthConnectActiveKcal(samples, today))
        assertEquals(306.5, result.first, 1e-3)
        assertEquals(TdeeSource.HEALTH_CONNECT_MEAN, result.second)
    }

    @Test
    fun healthConnectMeanRequiresSevenDays() {
        val today = d(2026, 3, 14)
        val samples = (0 until 6).map { ActiveCalorieDay(today.addDays(-it), 400.0) }
        val result = assertNotNull(healthConnectActiveKcal(samples, today))
        assertEquals(400.0, result.first, 1e-3)
        assertEquals(TdeeSource.HEALTH_CONNECT_MEDIAN, result.second)
    }

    @Test
    fun healthConnectMedianEvenOdd() {
        val today = d(2026, 3, 14)
        val odd = listOf(
            ActiveCalorieDay(today, 100.0),
            ActiveCalorieDay(today.addDays(-1), 500.0),
            ActiveCalorieDay(today.addDays(-2), 300.0),
        )
        var result = assertNotNull(healthConnectActiveKcal(odd, today))
        assertEquals(300.0, result.first, 1e-3)
        assertEquals(TdeeSource.HEALTH_CONNECT_MEDIAN, result.second)

        val even = listOf(
            ActiveCalorieDay(today, 100.0),
            ActiveCalorieDay(today.addDays(-1), 500.0),
        )
        result = assertNotNull(healthConnectActiveKcal(even, today))
        assertEquals(300.0, result.first, 1e-3)
        assertEquals(TdeeSource.HEALTH_CONNECT_MEDIAN, result.second)
    }

    @Test
    fun healthConnectMedianLastSevenDays() {
        val today = d(2026, 3, 14)
        val samples = listOf(
            ActiveCalorieDay(today.addDays(-13), 900.0),
            ActiveCalorieDay(today, 200.0),
            ActiveCalorieDay(today.addDays(-6), 400.0),
        )
        val result = assertNotNull(healthConnectActiveKcal(samples, today))
        assertEquals(300.0, result.first, 1e-3)
        assertEquals(TdeeSource.HEALTH_CONNECT_MEDIAN, result.second)
    }

    @Test
    fun healthConnectDedupeFutureAndNegative() {
        val today = d(2026, 3, 14)
        val samples = listOf(
            ActiveCalorieDay(today, 150.0),
            ActiveCalorieDay(today, 250.0),
            ActiveCalorieDay(today.addDays(1), 5000.0),
            ActiveCalorieDay(today.addDays(-20), 5000.0),
            ActiveCalorieDay(today.addDays(-2), -10.0),
        )
        val result = assertNotNull(healthConnectActiveKcal(samples, today))
        assertEquals(400.0, result.first, 1e-3)
        assertEquals(TdeeSource.HEALTH_CONNECT_MEDIAN, result.second)
    }

    @Test
    fun profileHealthToggle() {
        val today = d(2026, 1, 1)
        val samples = (0 until 14).map { ActiveCalorieDay(today.addDays(-it), 450.0) }
        var p = sampleProfile().copy(healthConnect = true)
        var t = profileTdee(p, 80.0, today, samples)
        assertEquals(TdeeSource.HEALTH_CONNECT_MEAN, t.source)
        assertEquals(1780.0, t.bmrKcal, 1e-3)
        assertEquals(450.0, t.activeKcal, 1e-3)
        assertEquals(2230.0, t.tdeeKcal, 1e-2)

        p = p.copy(healthConnect = false)
        t = profileTdee(p, 80.0, today, samples)
        assertEquals(TdeeSource.MULTIPLIER, t.source)

        p = p.copy(healthConnect = true)
        t = profileTdee(p, 80.0, today, emptyList())
        assertEquals(TdeeSource.MULTIPLIER, t.source)
        assertNull(healthConnectActiveKcal(emptyList(), today))
    }
}
