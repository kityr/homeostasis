package dev.kityr.homeostasis.domain.model

import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.units.Units
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModelDefaultsTest {
    @Test
    fun profileDefaults() {
        val p = Profile.default()
        assertEquals(LocalDate.of(1990, 1, 1), p.birthDate)
        assertEquals(Sex.MALE, p.sex)
        assertEquals(175.0, p.heightCm)
        assertEquals(ActivityLevel.MODERATE, p.activity)
        assertFalse(p.healthConnect)
    }

    @Test
    fun healthDefaults() {
        val h = HealthSettings.default()
        assertTrue(h.readActiveCalories)
        assertTrue(h.readWeight)
        assertFalse(h.writeWeight)
        assertFalse(h.writeNutrition)
    }

    @Test
    fun goalDefaults() {
        val g = Goal.default()
        assertEquals(75.0, g.targetWeightKg)
        assertEquals(-0.5, g.rateKgPerWeek)
        assertEquals(LocalDate.of(2026, 12, 31), g.targetDate)
        assertEquals(GoalBasis.RATE, g.basis)
    }

    @Test
    fun fastAndAiDefaults() {
        val f = FastSettings.default()
        assertEquals(16 * 60, f.targetMin)
        assertEquals(12 * 60, f.thresholdMin)

        val ai = AiSettings.default()
        assertEquals("https://api.openai.com/v1", ai.baseUrl)
        assertEquals("", ai.apiKey)
        assertEquals("gpt-4o-mini", ai.model)
    }

    @Test
    fun settingsDefaults() {
        val s = Settings.default()
        assertEquals(FastMode.MEAL_LOG, s.mode)
        assertEquals(Units.METRIC, s.units)
        assertFalse(s.weekBudget.present)
        assertNull(s.weekBudget.weekStart)
        assertTrue(s.features.fasting)
        assertTrue(s.features.weighing)
        assertTrue(s.features.calories)
        assertTrue(s.onboardingComplete)
    }

    @Test
    fun featureToggleDefaults() {
        val f = FeatureToggles.default()
        assertTrue(f.fasting)
        assertTrue(f.weighing)
        assertTrue(f.calories)
    }

    @Test
    fun mealAndFastHelpers() {
        val at = Timestamp(1_000_000L, 60)
        val meal = Meal.manual(at, 500)
        assertEquals(MealSource.MANUAL, meal.source)
        assertEquals(500, meal.kcal)
        assertNull(meal.sugarG)

        val open = Fast(start = at)
        assertTrue(open.isOpen)
        assertEquals(0, open.durationMs(Timestamp(at.epochMs - 1000, 60)).toInt())
        assertEquals(90, open.durationMin(Timestamp(at.epochMs + 90 * 60_000L, 60)))

        val closed = open.copy(end = Timestamp(at.epochMs + 8 * 3600_000L, 60))
        assertFalse(closed.isOpen)
        assertEquals(8 * 60, closed.durationMin(Timestamp(at.epochMs + 100 * 3600_000L, 60)))
    }
}
