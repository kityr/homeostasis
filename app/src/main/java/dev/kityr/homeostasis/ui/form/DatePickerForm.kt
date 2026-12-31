package dev.kityr.homeostasis.ui.form

import dev.kityr.homeostasis.domain.time.LocalDate

enum class DatePickerTarget { BIRTH_DATE, TARGET_DATE, ONBOARDING_BIRTH_DATE, HISTORY_DAY }

data class DatePickerForm(
    val target: DatePickerTarget,
    val selected: LocalDate,
) {
    val year: Int get() = selected.year
    val month: Int get() = selected.month

    fun cells(): List<Int?> {
        val leading = LocalDate.of(year, month, 1).weekday().ordinal
        val total = leading + daysInMonth(year, month)
        val padded = ((total + 6) / 7) * 7
        return List(padded) { index ->
            val day = index - leading + 1
            if (day in 1..daysInMonth(year, month)) day else null
        }
    }

    fun selectDay(day: Int): DatePickerForm {
        if (day !in 1..daysInMonth(year, month)) return this
        return copy(selected = LocalDate.of(year, month, day))
    }

    fun shiftMonth(delta: Int): DatePickerForm {
        val total = year * 12 + (month - 1) + delta
        val nextYear = Math.floorDiv(total, 12)
        val nextMonth = Math.floorMod(total, 12) + 1
        val clampedDay = selected.day.coerceAtMost(daysInMonth(nextYear, nextMonth))
        return copy(selected = LocalDate.of(nextYear, nextMonth, clampedDay))
    }

    fun shiftYear(delta: Int): DatePickerForm {
        val nextYear = (year + delta).coerceIn(1, 9999)
        val clampedDay = selected.day.coerceAtMost(daysInMonth(nextYear, month))
        return copy(selected = LocalDate.of(nextYear, month, clampedDay))
    }
}

fun daysInMonth(year: Int, month: Int): Int = when (month) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if (isLeapYear(year)) 29 else 28
    else -> 30
}

fun isLeapYear(year: Int): Boolean =
    (year % 4 == 0 && year % 100 != 0) || year % 400 == 0
