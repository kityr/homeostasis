package dev.kityr.homeostasis.ui.form

import dev.kityr.homeostasis.domain.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DatePickerFormTest {
    @Test
    fun cellsAreMondayFirstAndPadTrailingSlots() {
        val form = DatePickerForm(DatePickerTarget.BIRTH_DATE, LocalDate.of(1992, 5, 6))
        val cells = form.cells()
        assertEquals(35, cells.size)
        assertTrue(cells.take(4).all { it == null })
        assertEquals(1, cells[4])
        assertEquals(31, cells[34])
        assertEquals(5, cells.chunked(7).size)

        val feb = DatePickerForm(DatePickerTarget.TARGET_DATE, LocalDate.of(2024, 2, 1))
        assertEquals(29, daysInMonth(2024, 2))
        assertEquals(28, daysInMonth(2025, 2))
        assertEquals(28, daysInMonth(1900, 2))
        assertEquals(29, daysInMonth(2000, 2))
        assertNull(feb.cells().lastOrNull { it == 30 })
    }

    @Test
    fun monthAndYearShiftsClampDay() {
        var form = DatePickerForm(DatePickerTarget.TARGET_DATE, LocalDate.of(2023, 1, 31))
        form = form.shiftMonth(1)
        assertEquals(LocalDate.of(2023, 2, 28), form.selected)
        form = form.shiftMonth(-1)
        assertEquals(LocalDate.of(2023, 1, 28), form.selected)
        form = form.shiftMonth(-11)
        assertEquals(LocalDate.of(2022, 2, 28), form.selected)
        form = form.shiftMonth(11)
        assertEquals(LocalDate.of(2023, 1, 28), form.selected)

        var leap = DatePickerForm(DatePickerTarget.BIRTH_DATE, LocalDate.of(2024, 2, 29))
        leap = leap.shiftYear(1)
        assertEquals(LocalDate.of(2025, 2, 28), leap.selected)
        leap = leap.shiftYear(-10)
        assertEquals(LocalDate.of(2015, 2, 28), leap.selected)
    }

    @Test
    fun selectDayRejectsOutOfRange() {
        val form = DatePickerForm(DatePickerTarget.BIRTH_DATE, LocalDate.of(1992, 5, 6))
        assertEquals(LocalDate.of(1992, 5, 15), form.selectDay(15).selected)
        assertEquals(form, form.selectDay(0))
        assertEquals(form, form.selectDay(32))
    }
}
