package dev.kityr.homeostasis.domain.validate

import dev.kityr.homeostasis.domain.model.MealSource
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.units.Units
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ValidateTest {
    private fun fixedNow() = Timestamp(1772000000000L, 0)

    @Test
    fun mealOk() {
        val r = validateMealForm("520", " oats ", "18.5", "", "12", "4", "3.5", fixedNow())
        assertTrue(r.ok)
        val meal = assertNotNull(r.meal)
        assertEquals(520, meal.kcal)
        assertEquals("oats", meal.description)
        assertEquals(18.5, meal.proteinG)
        assertEquals(0.0, meal.carbsG)
        assertEquals(12.0, meal.fatG)
        assertEquals(4.0, meal.fiberG)
        assertEquals(3.5, meal.sugarG)
        assertEquals(MealSource.MANUAL, meal.source)
        assertEquals(fixedNow().epochMs, meal.at.epochMs)

        val min = validateMealForm("300", "", "", "", "", "", "", fixedNow())
        assertTrue(min.ok)
        assertEquals(300, min.meal!!.kcal)
        assertNull(min.meal!!.description)
        assertNull(min.meal!!.sugarG)

        val tr = validateMealForm("300", "a".repeat(300), "", "", "", "", "", fixedNow())
        assertTrue(tr.ok)
        assertEquals(200, tr.meal!!.description!!.length)
    }

    @Test
    fun mealErrors() {
        val now = fixedNow()
        assertFalse(validateMealForm("", "", "", "", "", "", "", now).ok)
        assertEquals(
            "enter calories",
            validateMealForm("", "", "", "", "", "", "", now).error,
        )
        assertFalse(validateMealForm("abc", "", "", "", "", "", "", now).ok)
        assertFalse(validateMealForm("0", "", "", "", "", "", "", now).ok)
        assertFalse(validateMealForm("20001", "", "", "", "", "", "", now).ok)
        assertEquals(
            "calories must be between 1 and 20000",
            validateMealForm("20001", "", "", "", "", "", "", now).error,
        )
        assertFalse(validateMealForm("500", "", "-1", "", "", "", "", now).ok)
        assertFalse(validateMealForm("500", "", "", "", "", "", "x", now).ok)
        assertFalse(validateMealForm("500", "", "", "", "", "", "1001", now).ok)
    }

    @Test
    fun weight() {
        val now = fixedNow()
        val r = validateWeightForm(" 165 ", Units.IMPERIAL, now)
        assertTrue(r.ok)
        assertEquals(74.8427, r.entry!!.kg, 0.01)

        val m = validateWeightForm("74.5", Units.METRIC, now)
        assertTrue(m.ok)
        assertEquals(74.5, m.entry!!.kg)

        val e = validateWeightForm("", Units.METRIC, now)
        assertFalse(e.ok)
        assertEquals("enter weight in kg", e.error)
        assertFalse(validateWeightForm("10", Units.METRIC, now).ok)
        assertEquals("weight looks out of range", validateWeightForm("10", Units.METRIC, now).error)
        assertFalse(validateWeightForm("heavy", Units.METRIC, now).ok)
        assertEquals(
            "weight must be a number in kg",
            validateWeightForm("heavy", Units.METRIC, now).error,
        )
    }
}
