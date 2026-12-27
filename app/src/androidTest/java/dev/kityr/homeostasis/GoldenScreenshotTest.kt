package dev.kityr.homeostasis

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import dev.kityr.homeostasis.data.store.Store
import dev.kityr.homeostasis.ui.state.HistoryTab
import dev.kityr.homeostasis.ui.state.MainState
import dev.kityr.homeostasis.ui.state.ScreenKind
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test

class GoldenScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val stores = mutableListOf<Store>()
    private val maxDiffRatio = 0.005

    @After
    fun tearDown() {
        stores.forEach { it.close() }
        stores.clear()
    }

    private fun assertGolden(name: String, widthDp: Int, heightDp: Int, state: MainState) {
        val actual = captureApp(composeRule, state, widthDp, heightDp)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val golden = loadGolden(instrumentation.context, name) ?: run {
            saveScreenshot(instrumentation.targetContext, name, actual)
            fail("missing golden assets/goldens/$name; captured actual on device")
            return
        }
        val ratio = goldenDiffRatio(actual, golden)
        if (ratio > maxDiffRatio) {
            saveScreenshot(instrumentation.targetContext, "actual-$name", actual)
            fail("golden mismatch $name: %.4f%% pixels differ".format(ratio * 100.0))
        }
        assertTrue(ratio <= maxDiffRatio)
    }

    @Test
    fun dashboard390x844MatchesGolden() {
        assertGolden("dashboard-390x844.png", 390, 844, screenshotPopulatedState(stores))
    }

    @Test
    fun dashboard420x900MatchesGolden() {
        assertGolden("dashboard-420x900.png", 420, 900, screenshotPopulatedState(stores))
    }

    @Test
    fun mealSheet420x900MatchesGolden() {
        val state = screenshotPopulatedState(stores)
        state.openLogMeal()
        assertGolden("meal-sheet-420x900.png", 420, 900, state)
    }

    @Test
    fun weighInSheet390x844MatchesGolden() {
        val state = screenshotPopulatedState(stores)
        state.openLogWeighIn()
        assertGolden("weigh-in-sheet-390x844.png", 390, 844, state)
    }

    @Test
    fun historyMeals390x844MatchesGolden() {
        val state = screenshotPopulatedState(stores)
        state.openScreen(ScreenKind.HISTORY)
        assertGolden("history-meals-390x844.png", 390, 844, state)
    }

    @Test
    fun historyFasts420x900MatchesGolden() {
        val state = screenshotPopulatedState(stores)
        state.openScreen(ScreenKind.HISTORY)
        state.setHistoryTab(HistoryTab.FASTS)
        assertGolden("history-fasts-420x900.png", 420, 900, state)
    }

    @Test
    fun stats390x844MatchesGolden() {
        val state = screenshotPopulatedState(stores)
        state.openScreen(ScreenKind.STATS)
        assertGolden("stats-390x844.png", 390, 844, state)
    }

    @Test
    fun settings390x844MatchesGolden() {
        val state = screenshotPopulatedState(stores)
        state.openScreen(ScreenKind.SETTINGS)
        assertGolden("settings-390x844.png", 390, 844, state)
    }

    @Test
    fun editMealSheet420x900MatchesGolden() {
        val state = screenshotPopulatedState(stores)
        state.openEditMeal(state.state.value.meals.firstOrNull())
        assertGolden("edit-meal-sheet-420x900.png", 420, 900, state)
    }
}
