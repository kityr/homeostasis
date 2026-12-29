package dev.kityr.homeostasis

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import dev.kityr.homeostasis.ui.components.FastMeter
import dev.kityr.homeostasis.ui.theme.HomeostasisTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FastMeterTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun meterValue(): Float =
        composeRule.onNodeWithTag("fast-meter").fetchSemanticsNode()
            .config[SemanticsProperties.ProgressBarRangeInfo].current

    @Test
    fun forwardProgressSnapsAndResetRewindsWithDeceleratingSpring() {
        var progress by mutableFloatStateOf(0.2f)
        composeRule.setContent {
            HomeostasisTheme {
                FastMeter(progress = progress, modifier = Modifier.testTag("fast-meter"))
            }
        }
        composeRule.waitForIdle()
        assertEquals(0.2f, meterValue(), 1e-4f)

        progress = 0.8f
        composeRule.waitForIdle()
        assertEquals(0.8f, meterValue(), 1e-4f)

        composeRule.mainClock.autoAdvance = false
        progress = 0f
        composeRule.mainClock.advanceTimeByFrame()

        val samples = mutableListOf(meterValue())
        repeat(24) {
            composeRule.mainClock.advanceTimeBy(48)
            samples.add(meterValue())
        }
        assertTrue(samples.first() > 0.5f)
        for (i in 1 until samples.size) {
            assertTrue(samples[i] <= samples[i - 1] + 1e-4f)
        }
        assertEquals(0f, samples.last(), 1e-3f)
        assertTrue(samples.takeLast(4).all { it < 0.02f })
        val deltas = (1 until samples.size).map { samples[it - 1] - samples[it] }
        assertTrue(deltas.max() > 0.02f)
        assertTrue(deltas.takeLast(4).max() < deltas.max() * 0.5f)
    }

    @Test
    fun rewindStopsAtNewFastLengthWithoutOvershoot() {
        var progress by mutableFloatStateOf(0.9f)
        composeRule.setContent {
            HomeostasisTheme {
                FastMeter(progress = progress, modifier = Modifier.testTag("fast-meter"))
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        progress = 0.02f
        composeRule.mainClock.advanceTimeByFrame()

        val samples = mutableListOf(meterValue())
        repeat(32) {
            composeRule.mainClock.advanceTimeBy(48)
            samples.add(meterValue())
        }
        assertTrue(samples.first() > 0.5f)
        assertTrue(samples.all { it >= 0.02f - 1e-4f })
        assertEquals(0.02f, samples.last(), 1e-3f)
    }
}
