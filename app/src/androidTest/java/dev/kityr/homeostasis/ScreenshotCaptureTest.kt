package dev.kityr.homeostasis

import dev.kityr.homeostasis.data.store.Store
import dev.kityr.homeostasis.ui.state.HistoryTab
import dev.kityr.homeostasis.ui.state.MainState
import dev.kityr.homeostasis.ui.state.ScreenKind
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ScreenshotCaptureTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val stores = mutableListOf<Store>()

    @After
    fun tearDown() {
        stores.forEach { it.close() }
        stores.clear()
    }

    private fun capture(name: String, widthDp: Int, heightDp: Int, state: MainState) {
        val bitmap = captureApp(composeRule, state, widthDp, heightDp)
        assertTrue(bitmap.width == widthDp && bitmap.height == heightDp)
        assertTrue(hasNonBackgroundContent(bitmap))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        saveScreenshot(context, name, bitmap)
    }

    @Test
    fun captureDashboard390x844() {
        capture("dashboard-390x844.png", 390, 844, screenshotPopulatedState(stores))
    }

    @Test
    fun captureDashboard420x900() {
        capture("dashboard-420x900.png", 420, 900, screenshotPopulatedState(stores))
    }

    @Test
    fun captureMealSheet420x900() {
        val state = screenshotPopulatedState(stores)
        state.openLogMeal()
        capture("meal-sheet-420x900.png", 420, 900, state)
    }

    @Test
    fun captureWeighInSheet390x844() {
        val state = screenshotPopulatedState(stores)
        state.openLogWeighIn()
        capture("weigh-in-sheet-390x844.png", 390, 844, state)
    }

    @Test
    fun captureHistory390x844() {
        val state = screenshotPopulatedState(stores)
        state.openScreen(ScreenKind.HISTORY)
        capture("history-meals-390x844.png", 390, 844, state)
    }

    @Test
    fun captureHistoryFasts420x900() {
        val state = screenshotPopulatedState(stores)
        state.openScreen(ScreenKind.HISTORY)
        state.setHistoryTab(HistoryTab.FASTS)
        capture("history-fasts-420x900.png", 420, 900, state)
    }

    @Test
    fun captureStats390x844() {
        val state = screenshotPopulatedState(stores)
        state.openScreen(ScreenKind.STATS)
        capture("stats-390x844.png", 390, 844, state)
    }

    @Test
    fun captureSettings390x844() {
        val state = screenshotPopulatedState(stores)
        state.openScreen(ScreenKind.SETTINGS)
        capture("settings-390x844.png", 390, 844, state)
    }

    @Test
    fun captureEditMealSheet420x900() {
        val state = screenshotPopulatedState(stores)
        state.openEditMeal(state.state.value.meals.firstOrNull())
        capture("edit-meal-sheet-420x900.png", 420, 900, state)
    }
}
