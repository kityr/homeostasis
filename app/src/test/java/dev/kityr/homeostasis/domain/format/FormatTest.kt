package dev.kityr.homeostasis.domain.format

import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.units.Units
import kotlin.test.Test
import kotlin.test.assertEquals

class FormatTest {
    @Test
    fun clock() {
        val now = Timestamp.fromLocalDate(LocalDate.of(2026, 12, 26), 18, 58, 0)
        assertEquals("sat 26 dec \u00B7 18:58", fmtClock(now))
        assertEquals("18:58", fmtTimeOfDay(now))
    }

    @Test
    fun groupedSpanHms() {
        assertEquals("1,480", fmtGrouped(1480))
        assertEquals(UNICODE_MINUS + "12,345", fmtGrouped(-12345))
        assertEquals("0", fmtGrouped(0))
        assertEquals("16 h", fmtSpan(16L * 60))
        assertEquals("1 h 30 m", fmtSpan(90))
        assertEquals("0 m", fmtSpan(0))
        assertEquals(
            "14:32:07",
            fmtHms(14L * 3_600_000 + 32 * 60_000 + 7000),
        )
        assertEquals("16:8", fmtRatioLabel(16 * 60))
        assertEquals("24:0", fmtRatioLabel(24 * 60))
        assertEquals("1 h 30 m", fmtRatioLabel(90))
    }

    @Test
    fun signedKcal() {
        assertEquals(UNICODE_MINUS + "1,240 kcal", fmtSignedKcal(-1240.0))
        assertEquals("+80 kcal", fmtSignedKcal(80.0))
        assertEquals("0 kcal", fmtSignedKcal(0.0))
        assertEquals("0 kcal", fmtSignedKcal(-0.2))
        assertEquals("2,100", fmtKcalRound(2099.6))
    }

    @Test
    fun roundKcalUpTo100Boundaries() {
        assertEquals(0.0, roundKcalUpTo100(0.0), 1e-9)
        assertEquals(0.0, roundKcalUpTo100(-5.0), 1e-9)
        assertEquals(100.0, roundKcalUpTo100(1.0), 1e-9)
        assertEquals(100.0, roundKcalUpTo100(100.0), 1e-9)
        assertEquals(200.0, roundKcalUpTo100(101.0), 1e-9)
        assertEquals(1500.0, roundKcalUpTo100(1482.0), 1e-9)
    }

    @Test
    fun weightAndRate() {
        assertEquals("72.5", fmtWeight(72.46, Units.METRIC))
        assertEquals("154.3", fmtWeight(70.0, Units.IMPERIAL))
        assertEquals(UNICODE_MINUS + "0.42", fmtRate(-0.42))
        assertEquals("+0.40", fmtRate(0.4))
        assertEquals("0.00", fmtRate(0.0))
    }

    @Test
    fun daysLeft() {
        assertEquals("last day", fmtDaysLeft(0))
        assertEquals("1 day left", fmtDaysLeft(1))
        assertEquals("3 days left", fmtDaysLeft(3))
    }

    @Test
    fun backupExportNameUsesCapturedOffset() {
        val now = Timestamp.fromLocalDate(LocalDate.of(2030, 12, 26), 10, 0, 0)
        assertEquals("hs-301226-1000.json", backupExportName(now))
        val shifted = Timestamp.fromLocalDate(LocalDate.of(2026, 1, 2), 3, 4, -120)
        assertEquals("hs-260102-0304.json", backupExportName(shifted))
    }
}
