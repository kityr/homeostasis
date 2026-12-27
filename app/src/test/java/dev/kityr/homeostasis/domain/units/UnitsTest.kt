package dev.kityr.homeostasis.domain.units

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UnitsTest {
    private fun assertNear(expected: Double, actual: Double, tolerance: Double) {
        assertTrue(kotlin.math.abs(expected - actual) <= tolerance, "expected $expected, got $actual")
    }

    @Test
    fun metricIdentity() {
        assertNear(72.5, Units.METRIC.weightDisplay(72.5), 1e-6)
        assertNear(72.5, Units.METRIC.weightToKg(72.5), 1e-6)
        assertNear(180.0, Units.METRIC.heightDisplay(180.0), 1e-6)
        assertNear(180.0, Units.METRIC.heightToCm(180.0), 1e-6)
        assertEquals("kg", Units.METRIC.weightUnit)
        assertEquals("cm", Units.METRIC.heightUnit)
    }

    @Test
    fun imperialRoundTrip() {
        assertNear(154.3236, Units.IMPERIAL.weightDisplay(70.0), 1e-3)
        assertNear(70.0, Units.IMPERIAL.weightToKg(154.3236), 1e-3)
        assertNear(70.86614, Units.IMPERIAL.heightDisplay(180.0), 1e-3)
        assertNear(180.0, Units.IMPERIAL.heightToCm(70.86614), 1e-3)
        assertEquals("lb", Units.IMPERIAL.weightUnit)
        assertEquals("in", Units.IMPERIAL.heightUnit)
    }
}
