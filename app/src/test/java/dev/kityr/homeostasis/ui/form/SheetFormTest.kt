package dev.kityr.homeostasis.ui.form

import dev.kityr.homeostasis.domain.fasting.startFast
import dev.kityr.homeostasis.domain.model.FastOrigin
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.MealSource
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.units.Units
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SheetFormTest {
    private fun testNow() = Timestamp(1767225600000L, 0)
    private fun hts(y: Int, m: Int, d: Int, h: Int, min: Int) =
        Timestamp.fromLocalDate(LocalDate.of(y, m, d), h, min, 0)

    private fun type(form: SheetForm, text: String): SheetForm =
        form.insertText(text) ?: form

    private fun clearField(form: SheetForm, index: Int): SheetForm {
        var f = form.setFocus(index)
        while (true) {
            val next = f.backspace() ?: break
            f = next
        }
        return f
    }

    @Test
    fun openAndMetadata() {
        var form = sheetFormClear()
        assertEquals(SheetKind.NONE, form.kind)
        assertEquals(0, form.fieldCount)

        form = sheetFormOpen(SheetKind.LOG_MEAL, Units.METRIC)
        assertEquals(SheetKind.LOG_MEAL, form.kind)
        assertEquals(MealField.COUNT, form.fieldCount)
        assertEquals(0, form.focus)
        assertEquals("KCAL", form.fieldLabel(MealField.KCAL))
        assertEquals("DESCRIPTION (OPTIONAL)", form.fieldLabel(MealField.DESCRIPTION))
        assertEquals("PROTEIN G", form.fieldLabel(MealField.PROTEIN))
        assertEquals("CARBS G", form.fieldLabel(MealField.CARBS))
        assertEquals("FAT G", form.fieldLabel(MealField.FAT))
        assertEquals("FIBER G", form.fieldLabel(MealField.FIBER))
        assertEquals("SUGAR G", form.fieldLabel(MealField.SUGAR))
        assertEquals("500", form.fieldPlaceholder(MealField.KCAL))
        assertEquals("oats and coffee", form.fieldPlaceholder(MealField.DESCRIPTION))
        assertEquals("0", form.fieldPlaceholder(MealField.SUGAR))
        assertTrue(form.fieldIsNumeric(MealField.KCAL))
        assertFalse(form.fieldIsNumeric(MealField.DESCRIPTION))
        assertTrue(form.fieldIsNumeric(MealField.SUGAR))

        form = sheetFormOpen(SheetKind.LOG_WEIGH_IN, Units.METRIC)
        assertEquals(1, form.fieldCount)
        assertEquals("WEIGHT (KG)", form.fieldLabel(WeightField.WEIGHT))
        assertEquals("78.4", form.fieldPlaceholder(WeightField.WEIGHT))

        form = sheetFormOpen(SheetKind.LOG_WEIGH_IN, Units.IMPERIAL)
        assertEquals("WEIGHT (LB)", form.fieldLabel(WeightField.WEIGHT))
        assertEquals("172.8", form.fieldPlaceholder(WeightField.WEIGHT))
    }

    @Test
    fun numericFilteringAndDescription() {
        var form = sheetFormOpen(SheetKind.LOG_MEAL, Units.METRIC)
        assertNotNull(form.insertText("12a.3 4"))
        form = form.insertText("12a.3 4")!!
        assertEquals("1234", form.fieldText(MealField.KCAL))

        form = form.setFocus(MealField.PROTEIN)
        assertNotNull(form.insertText("12.3.4x,"))
        form = form.insertText("12.3.4x,")!!
        assertEquals("12.34", form.fieldText(MealField.PROTEIN))
        assertNull(form.insertText("abcdef"))
        assertEquals("12.34", form.fieldText(MealField.PROTEIN))

        form = form.setFocus(MealField.FIBER)
        form = form.insertText("0000000000000000123456789")!!
        assertEquals("0000000000000000", form.fieldText(MealField.FIBER))

        form = form.setFocus(MealField.DESCRIPTION)
        form = form.insertText("oats, coffee\n")!!
        assertEquals("oats, coffee", form.fieldText(MealField.DESCRIPTION))
        form = form.insertText(" \u00E9")!!
        assertEquals("oats, coffee \u00E9", form.fieldText(MealField.DESCRIPTION))

        var form2 = sheetFormOpen(SheetKind.LOG_MEAL, Units.METRIC)
        form2 = form2.setFocus(MealField.DESCRIPTION)
        form2 = form2.insertText("a".repeat(250))!!
        assertEquals(200, form2.fieldText(MealField.DESCRIPTION).length)
    }

    @Test
    fun aiDescriptionIsMultiline() {
        val ai = sheetFormOpen(SheetKind.AI_ESTIMATE, Units.METRIC)
            .setFocus(AiEstimateField.DESCRIPTION)
        assertTrue(ai.fieldIsMultiline(AiEstimateField.DESCRIPTION))
        assertFalse(ai.fieldIsNumeric(AiEstimateField.DESCRIPTION))
        val typed = ai.insertText("chicken salad\nand coffee")!!
        assertEquals("chicken salad\nand coffee", typed.fieldText(AiEstimateField.DESCRIPTION))
        assertEquals(
            "chicken salad\nand coffee",
            ai.replaceFieldText(AiEstimateField.DESCRIPTION, "chicken salad\r\nand coffee")
                .fieldText(AiEstimateField.DESCRIPTION),
        )

        val meal = sheetFormOpen(SheetKind.LOG_MEAL, Units.METRIC)
            .setFocus(MealField.DESCRIPTION)
        assertFalse(meal.fieldIsMultiline(MealField.DESCRIPTION))
        assertEquals(
            "oatscoffee",
            meal.insertText("oats\ncoffee")!!.fieldText(MealField.DESCRIPTION),
        )

        assertFalse(
            sheetFormOpen(SheetKind.EDIT_MEAL, Units.METRIC)
                .fieldIsMultiline(EditMealField.DESCRIPTION),
        )
        assertFalse(
            sheetFormOpen(SheetKind.LOG_WEIGH_IN, Units.METRIC)
                .fieldIsMultiline(WeightField.WEIGHT),
        )
        assertFalse(
            sheetFormOpen(SheetKind.EDIT_FAST, Units.METRIC)
                .fieldIsMultiline(EditFastField.TARGET_HOURS),
        )
    }

    @Test
    fun backspaceAndFocus() {
        var form = sheetFormOpen(SheetKind.LOG_MEAL, Units.METRIC)
        form = form.setFocus(MealField.DESCRIPTION)
        form = form.insertText("ab\u00E9")!!
        val afterBackspace = form.backspace()
        assertNotNull(afterBackspace)
        form = afterBackspace
        assertEquals("ab", form.fieldText(MealField.DESCRIPTION))
        form = form.backspace()!!
        assertEquals("a", form.fieldText(MealField.DESCRIPTION))

        form = form.setFocus(MealField.CARBS)
        form = form.insertText("4.5")!!
        form = form.backspace()!!
        assertEquals("4.", form.fieldText(MealField.CARBS))

        form = form.setFocus(0)
        form = form.focusPrev()
        assertEquals(MealField.SUGAR, form.focus)
        form = form.focusNext()
        assertEquals(MealField.KCAL, form.focus)
        form = form.setFocus(99)
        assertEquals(MealField.SUGAR, form.focus)
        form = form.setFocus(-5)
        assertEquals(0, form.focus)
        assertNull(form.backspace())
    }

    @Test
    fun mealValidationPreservesData() {
        var form = sheetFormOpen(SheetKind.LOG_MEAL, Units.METRIC)
        val now = testNow()
        var out = form.submit(now)
        assertNull(out.result)
        assertEquals("enter calories", out.form.error)
        assertEquals(SheetKind.LOG_MEAL, out.form.kind)
        form = out.form

        form = form.insertText("0")!!
        form = form.focusNext()
        form = form.insertText("oats")!!
        out = form.submit(now)
        assertNull(out.result)
        assertEquals("calories must be between 1 and 20000", out.form.error)
        assertEquals("0", out.form.fieldText(MealField.KCAL))
        assertEquals("oats", out.form.fieldText(MealField.DESCRIPTION))
        form = out.form

        form = form.setFocus(MealField.KCAL)
        form = form.backspace()!!
        form = form.insertText("450")!!
        out = form.submit(now)
        assertNotNull(out.result)
        assertEquals("", out.form.error)
        assertEquals(450, out.result.meal!!.kcal)
    }

    @Test
    fun mealSuccessBuildsRecord() {
        var form = sheetFormOpen(SheetKind.LOG_MEAL, Units.METRIC)
        val now = testNow()
        form = form.insertText("650")!!
        form = form.focusNext().insertText("  oats and coffee  ")!!
        form = form.focusNext().insertText("12.5")!!
        form = form.focusNext().insertText("40")!!
        form = form.focusNext().insertText("5")!!
        form = form.focusNext().insertText("3")!!
        form = form.focusNext().insertText("2")!!

        val out = form.submit(now)
        val meal = assertNotNull(out.result?.meal)
        assertEquals("", out.form.error)
        assertEquals(650, meal.kcal)
        assertEquals("oats and coffee", meal.description)
        assertEquals(12.5, meal.proteinG, 1e-4)
        assertEquals(40.0, meal.carbsG, 1e-4)
        assertEquals(5.0, meal.fatG, 1e-4)
        assertEquals(3.0, meal.fiberG, 1e-4)
        assertEquals(2.0, meal.sugarG!!, 1e-4)
        assertEquals(MealSource.MANUAL, meal.source)
        assertEquals(now.epochMs, meal.at.epochMs)
        assertEquals(now.offsetMin, meal.at.offsetMin)

        var minimal = sheetFormOpen(SheetKind.LOG_MEAL, Units.METRIC)
        minimal = minimal.insertText("300")!!
        val out2 = minimal.submit(now)
        val meal2 = assertNotNull(out2.result?.meal)
        assertNull(meal2.description)
        assertNull(meal2.sugarG)
        assertEquals(0.0, meal2.proteinG, 1e-6)
    }

    @Test
    fun weightValidationAndSuccess() {
        var form = sheetFormOpen(SheetKind.LOG_WEIGH_IN, Units.METRIC)
        val now = testNow()

        var out = form.submit(now)
        assertNull(out.result)
        assertEquals("enter weight in kg", out.form.error)
        form = out.form

        form = form.insertText("5")!!
        out = form.submit(now)
        assertNull(out.result)
        assertEquals("weight looks out of range", out.form.error)
        assertEquals("5", out.form.fieldText(WeightField.WEIGHT))
        assertEquals(SheetKind.LOG_WEIGH_IN, out.form.kind)
        form = out.form

        form = form.backspace()!!
        form = form.insertText("78.4")!!
        assertEquals("78.4", form.fieldText(WeightField.WEIGHT))
        out = form.submit(now)
        val entry = assertNotNull(out.result?.weight)
        assertEquals("", out.form.error)
        assertEquals(78.4, entry.kg, 1e-3)
        assertEquals(now.epochMs, entry.at.epochMs)

        form = sheetFormOpen(SheetKind.LOG_WEIGH_IN, Units.IMPERIAL)
        form = form.insertText("154.3")!!
        assertEquals("154.3", form.fieldText(WeightField.WEIGHT))
        val entry2 = assertNotNull(form.submit(now).result?.weight)
        assertEquals(69.999, entry2.kg, 0.01)
    }

    @Test
    fun editMealAndWeightBackfill() {
        val now = hts(2026, 3, 2, 12, 0)
        val original = Meal.manual(hts(2026, 3, 1, 18, 30), 500).copy(
            id = 42,
            description = "pasta",
            proteinG = 20.0,
            source = MealSource.AI,
        )
        var form = sheetFormOpenEditMeal(original, Units.METRIC, now)
        assertEquals(SheetKind.EDIT_MEAL, form.kind)
        assertEquals("EDIT MEAL", form.title)
        assertEquals("2026-03-01", form.fieldText(EditMealField.DATE))
        assertEquals("18:30", form.fieldText(EditMealField.TIME))
        assertEquals("500", form.fieldText(EditMealField.KCAL))
        assertEquals("pasta", form.fieldText(EditMealField.DESCRIPTION))
        assertEquals("20.0", form.fieldText(EditMealField.PROTEIN))

        form = form.setFocus(EditMealField.KCAL)
        form = form.backspace()!!.backspace()!!.backspace()!!
        form = form.insertText("620")!!
        form = clearField(form, EditMealField.DATE).insertText("2026-03-02")!!
        form = clearField(form, EditMealField.TIME).insertText("25:00")!!
        var out = form.submit(now)
        assertNull(out.result)
        assertEquals("date and time must be YYYY-MM-DD HH:MM", out.form.error)
        form = out.form
        form = clearField(form, EditMealField.TIME).insertText("09:15")!!
        out = form.submit(now)
        val meal = assertNotNull(out.result?.meal)
        assertEquals(42L, meal.id)
        assertEquals(620, meal.kcal)
        assertEquals(MealSource.AI, meal.source)
        assertEquals(LocalDate.of(2026, 3, 2), meal.at.localDate)
        assertEquals(9 * 60 + 15, meal.at.localMinutes)

        form = clearField(form, EditMealField.DATE).insertText("2026-03-03")!!
        out = form.submit(now)
        assertNull(out.result)
        assertEquals("entry cannot be in the future", out.form.error)

        form = sheetFormOpenEditMeal(null, Units.METRIC, now)
        assertEquals("ADD MEAL", form.title)
        out = form.submit(now)
        assertNull(out.result)
        assertEquals("enter calories", out.form.error)

        val weight = WeightEntry(7, hts(2026, 3, 1, 8, 0), 80.0)
        form = sheetFormOpenEditWeight(weight, Units.IMPERIAL, now)
        assertEquals("EDIT WEIGH-IN", form.title)
        assertEquals("176.4", form.fieldText(EditWeightField.WEIGHT))
        form = clearField(form, EditWeightField.WEIGHT).insertText("175.0")!!
        out = form.submit(now)
        val updatedWeight = assertNotNull(out.result?.weight)
        assertEquals(7L, updatedWeight.id)
        assertEquals(79.3787, updatedWeight.kg, 0.01)
    }

    @Test
    fun editFastValidation() {
        val now = hts(2026, 3, 2, 12, 0)
        val original = startFast(hts(2026, 3, 1, 20, 0), 16 * 60).copy(
            id = 11,
            end = hts(2026, 3, 2, 10, 0),
            notes = "keep note",
        )
        var form = sheetFormOpenEditFast(original, 16 * 60, now)
        assertEquals("EDIT FAST", form.title)
        assertEquals("2026-03-01", form.fieldText(EditFastField.START_DATE))
        assertEquals("20:00", form.fieldText(EditFastField.START_TIME))
        assertEquals("2026-03-02", form.fieldText(EditFastField.END_DATE))
        assertEquals("10:00", form.fieldText(EditFastField.END_TIME))
        assertEquals("16.0", form.fieldText(EditFastField.TARGET_HOURS))

        var out = form.submit(now)
        val fast = assertNotNull(out.result?.fast)
        assertEquals(11L, fast.id)
        assertEquals("keep note", fast.notes)
        assertNotNull(fast.end)
        assertEquals(14 * 60, fast.durationMin(now))

        form = clearField(form, EditFastField.END_TIME).insertText("19:00")!!
        form = clearField(form, EditFastField.END_DATE).insertText("2026-03-01")!!
        out = form.submit(now)
        assertNull(out.result)
        assertEquals("end must be after start", out.form.error)

        form = sheetFormOpenEditFast(null, 16 * 60, now)
        assertEquals("ADD FAST", form.title)
        assertEquals("", form.fieldText(EditFastField.END_DATE))
        out = form.submit(now)
        val added = assertNotNull(out.result?.fast)
        assertNull(added.end)
        assertEquals(FastOrigin.MANUAL, added.origin)
    }
}
