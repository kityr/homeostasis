package dev.kityr.homeostasis

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import dev.kityr.homeostasis.data.store.AndroidSqlDriverFactory
import dev.kityr.homeostasis.data.store.Store
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.ui.HomeostasisApp
import dev.kityr.homeostasis.ui.state.MainState
import dev.kityr.homeostasis.ui.theme.HomeostasisTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test

class HomeostasisAppTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val stores = mutableListOf<Store>()
    private val fixedNow = Timestamp(1_770_000_000_000L, 0)

    @After
    fun tearDown() {
        stores.forEach { it.close() }
        stores.clear()
    }

    private fun newState(): MainState {
        val store = Store.openInMemory(AndroidSqlDriverFactory)
        stores.add(store)
        val state = MainState(store, { fixedNow })
        state.load()
        return state
    }

    private fun setApp(state: MainState) {
        composeRule.setContent {
            HomeostasisTheme { HomeostasisApp(state) }
        }
    }

    @Test
    fun shellShowsDashboardAndNav() {
        setApp(newState())
        composeRule.onNodeWithText("homeostasis").assertIsDisplayed()
        composeRule.onNodeWithText("FASTING").assertIsDisplayed()
        composeRule.onNodeWithText("CALORIES").assertIsDisplayed()
        composeRule.onNodeWithText("WEIGHT").assertIsDisplayed()
        composeRule.onNodeWithTag("log-meal").assertIsDisplayed()
        composeRule.onNodeWithTag("log-weigh-in").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-history").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-stats").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-settings").assertIsDisplayed()
    }

    @Test
    fun logMealSheetValidationAndSave() {
        val state = newState()
        setApp(state)
        composeRule.onNodeWithTag("log-meal").performClick()
        composeRule.onNodeWithTag("sheet-title").assertTextContains("LOG MEAL")
        composeRule.onNodeWithTag("nav-home").assertDoesNotExist()

        composeRule.onNodeWithTag("sheet-save").performClick()
        composeRule.onNodeWithText("! enter calories").assertIsDisplayed()

        composeRule.onNodeWithTag("field-0").performTextInput("450")
        composeRule.onNodeWithTag("field-1").performTextInput("oats")
        composeRule.onNodeWithTag("sheet-save").performClick()
        composeRule.onNodeWithTag("sheet-panel").assertDoesNotExist()
        composeRule.onNodeWithTag("nav-home").assertIsDisplayed()

        val meals = state.state.value.meals
        assert(meals.size == 1 && meals[0].kcal == 450 && meals[0].description == "oats")
    }

    @Test
    fun logWeighInSheetSavesAndLocksWeekBudget() {
        val state = newState()
        setApp(state)
        composeRule.onNodeWithTag("log-weigh-in").performClick()
        composeRule.onNodeWithTag("sheet-title").assertTextContains("LOG WEIGH-IN")
        composeRule.onNodeWithTag("field-0").performTextInput("80")
        composeRule.onNodeWithTag("sheet-save").performClick()
        composeRule.onNodeWithTag("sheet-panel").assertDoesNotExist()
        val s = state.state.value
        assert(s.weights.size == 1)
        assert(s.settings.weekBudget.present)
        composeRule.onNodeWithText("80.0").assertIsDisplayed()
    }

    @Test
    fun cancelSheetAndNavigateTabs() {
        setApp(newState())
        composeRule.onNodeWithTag("log-meal").performClick()
        composeRule.onNodeWithTag("sheet-cancel").performClick()
        composeRule.onNodeWithTag("sheet-panel").assertDoesNotExist()
        composeRule.onNodeWithTag("nav-settings").performClick()
        composeRule.onNodeWithText("SETTINGS").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-history").performClick()
        composeRule.onNodeWithText("HISTORY").assertIsDisplayed()
    }

    @Test
    fun aiSheetShowsOfflineError() {
        val state = newState()
        setApp(state)
        composeRule.onNodeWithTag("log-meal").performClick()
        composeRule.onNodeWithTag("sheet-ai").performClick()
        composeRule.onNodeWithTag("sheet-title").assertTextContains("AI ESTIMATE")
        composeRule.onNodeWithTag("field-0").performTextInput("lunch")
        composeRule.onNodeWithTag("sheet-save").performClick()
        composeRule.onNodeWithText("offline:", substring = true).assertIsDisplayed()
    }
}
