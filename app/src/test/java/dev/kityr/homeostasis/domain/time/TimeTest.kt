package dev.kityr.homeostasis.domain.time

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TimeTest {
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    @Test
    fun civilRoundTrip() {
        val days = intArrayOf(-1, 0, 1, 19000, 20000, 29000, -20000)
        for (day in days) {
            val date = LocalDate.fromDays(day)
            assertEquals(day, date.dayNumber)
        }
        assertEquals(0, d(1970, 1, 1).dayNumber)
        assertEquals(d(1970, 1, 1), LocalDate.fromDays(0))
        assertEquals(19782, d(2024, 2, 29).dayNumber)
        assertEquals(d(2024, 2, 29), LocalDate.fromDays(19782))
    }

    @Test
    fun weekdayAndIsoWeeks() {
        assertEquals(Weekday.THU, d(1970, 1, 1).weekday())
        assertEquals(Weekday.MON, d(2024, 1, 1).weekday())
        assertEquals(Weekday.SUN, d(2024, 1, 7).weekday())

        assertEquals(IsoWeek(2024, 1), d(2024, 1, 1).isoWeek())
        assertEquals(IsoWeek(2024, 1), d(2024, 1, 7).isoWeek())
        assertEquals(IsoWeek(2024, 2), d(2024, 1, 8).isoWeek())
        assertEquals(IsoWeek(2022, 52), d(2023, 1, 1).isoWeek())
        assertEquals(IsoWeek(2026, 1), d(2025, 12, 29).isoWeek())
        assertEquals(IsoWeek(2020, 53), d(2020, 12, 31).isoWeek())

        assertEquals(d(2025, 12, 29), d(2025, 12, 29).isoWeekStart())
        assertEquals(d(2025, 12, 29), d(2026, 1, 4).isoWeekStart())
        assertEquals(d(2025, 12, 29), LocalDate.isoWeekStartDate(IsoWeek(2026, 1)))
    }

    @Test
    fun dateDisplayAndParse() {
        val date = d(2026, 3, 9)
        assertEquals("2026-03-09", date.format())
        assertEquals(date, LocalDate.parse("2026-03-09"))
        assertNull(LocalDate.parse("2026-02-30"))
        assertNull(LocalDate.parse("not-a-date"))
    }

    @Test
    fun offsetsAndBuckets() {
        val date = d(2026, 3, 29)
        val ts = Timestamp.fromLocalDate(date, 0, 30, 120)
        assertEquals(date, ts.localDate)
        assertEquals(30, ts.localMinutes)
        assertEquals(date.dayNumber, ts.localDay)

        val utc = Timestamp(ts.epochMs, 0)
        assertEquals(d(2026, 3, 28), utc.localDate)

        val late = Timestamp.fromLocalDate(date, 23, 59, -300)
        assertEquals(date, late.localDate)
        assertEquals(23 * 60 + 59, late.localMinutes)

        val mon = Timestamp.fromLocalDate(d(2026, 1, 5), 8, 0, 60)
        val sun = Timestamp.fromLocalDate(d(2026, 1, 11), 23, 0, 60)
        assertEquals(d(2026, 1, 5), mon.isoWeekStart())
        assertEquals(d(2026, 1, 5), sun.isoWeekStart())
        assertEquals(IsoWeek(2026, 2), mon.isoWeek())
        assertEquals(7 * MS_PER_DAY - 9L * 3600 * 1000, sun.elapsedMsSince(mon))
    }

    @Test
    fun age() {
        val birth = d(1990, 6, 15)
        assertEquals(35, birth.ageOn(d(2026, 6, 14)))
        assertEquals(36, birth.ageOn(d(2026, 6, 15)))
        assertEquals(36, birth.ageOn(d(2026, 12, 31)))
    }

    @Test
    fun parseLocalDateTime() {
        var ts = Timestamp.parseLocalDateTime("2026-03-02", "08:30", 0)
        assertEquals(d(2026, 3, 2), ts!!.localDate)
        assertEquals(8 * 60 + 30, ts.localMinutes)

        ts = Timestamp.parseLocalDateTime("2026-03-02", "8:05", 60)
        assertEquals(60, ts!!.offsetMin)
        assertEquals(d(2026, 3, 2), ts.localDate)
        assertEquals(8 * 60 + 5, ts.localMinutes)

        assertNull(Timestamp.parseLocalDateTime("2026-02-30", "08:30", 0))
        assertNull(Timestamp.parseLocalDateTime("2026-03-02", "24:00", 0))
        assertNull(Timestamp.parseLocalDateTime("2026-03-02", "08:60", 0))
        assertNull(Timestamp.parseLocalDateTime("2026-03-02", "0830", 0))
        assertNull(Timestamp.parseLocalDateTime("bad", "08:30", 0))
    }

    @Test
    fun weekdayAndMonthNames() {
        assertEquals("mon", Weekday.MON.shortName)
        assertEquals("sun", Weekday.SUN.shortName)
        assertEquals("jan", monthShort(1))
        assertEquals("dec", monthShort(12))
        assertEquals("???", monthShort(13))
    }
}
