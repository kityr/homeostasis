package dev.kityr.homeostasis

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import dev.kityr.homeostasis.data.store.AndroidSqlDriverFactory
import dev.kityr.homeostasis.data.store.Store
import dev.kityr.homeostasis.domain.format.MIDDLE_DOT
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastOrigin
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.units.Units
import dev.kityr.homeostasis.ui.HomeostasisApp
import dev.kityr.homeostasis.ui.state.DataFileGateway
import dev.kityr.homeostasis.ui.state.DataFileKind
import dev.kityr.homeostasis.ui.state.DataReadResult
import dev.kityr.homeostasis.ui.state.DataWriteResult
import dev.kityr.homeostasis.ui.state.MainState
import dev.kityr.homeostasis.ui.theme.HomeostasisTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    private class FakeGateway(
        var readResult: DataReadResult = DataReadResult.Cancelled,
        var writeResult: DataWriteResult = DataWriteResult.Cancelled,
    ) : DataFileGateway {
        override fun read(kind: DataFileKind, onResult: (DataReadResult) -> Unit) {
            onResult(readResult)
        }

        override fun write(
            kind: DataFileKind,
            suggestedName: String,
            bytes: ByteArray,
            onResult: (DataWriteResult) -> Unit,
        ) {
            onResult(writeResult)
        }
    }

    private fun newState(gateway: DataFileGateway? = null): MainState {
        val store = Store.openInMemory(AndroidSqlDriverFactory)
        stores.add(store)
        store.saveSettings(Settings.default())
        val state = if (gateway == null) {
            MainState(store, { fixedNow })
        } else {
            MainState(store, { fixedNow }, dataGateway = gateway)
        }
        state.load()
        return state
    }

    private fun newOnboardingState(gateway: DataFileGateway? = null): MainState {
        val store = Store.openInMemory(AndroidSqlDriverFactory)
        stores.add(store)
        val state = if (gateway == null) {
            MainState(store, { fixedNow })
        } else {
            MainState(store, { fixedNow }, dataGateway = gateway)
        }
        state.load()
        return state
    }

    private fun populatedState(): MainState {
        val store = Store.openInMemory(AndroidSqlDriverFactory)
        stores.add(store)
        store.saveSettings(Settings.default())
        val day = 86_400_000L
        for (i in 0..5) {
            store.insertWeight(
                WeightEntry(at = Timestamp(fixedNow.epochMs - (6 - i) * day, 0), kg = 81.5 - i * 0.25),
            )
        }
        store.insertMeal(
            Meal.manual(Timestamp(fixedNow.epochMs - 3_600_000L, 0), 420)
                .copy(description = "oats"),
        )
        store.insertMeal(
            Meal.manual(Timestamp(fixedNow.epochMs - 5 * 3_600_000L, 0), 650)
                .copy(description = "chicken salad"),
        )
        store.insertFast(
            Fast(
                start = Timestamp(fixedNow.epochMs - 16 * 3_600_000L, 0),
                end = Timestamp(fixedNow.epochMs - 4 * 3_600_000L, 0),
                targetMin = 16 * 60,
                origin = FastOrigin.MANUAL,
            ),
        )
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
        composeRule.onNodeWithTag("screen-settings").assertIsDisplayed()
        composeRule.onNodeWithText("PROFILE").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-history").performClick()
        composeRule.onNodeWithTag("screen-history").assertIsDisplayed()
        composeRule.onNodeWithText("no entries yet").assertIsDisplayed()
    }

    @Test
    fun aiSheetShowsOfflineError() {
        val state = newState()
        setApp(state)
        composeRule.onNodeWithTag("log-meal").performClick()
        composeRule.onNodeWithTag("sheet-ai").performClick()
        composeRule.onNodeWithTag("sheet-title").assertTextContains("VLM ANALYSIS")
        composeRule.onNodeWithTag("field-1").assertDoesNotExist()
        composeRule.onNodeWithTag("sheet-pick-image").assertIsDisplayed()
        composeRule.onNodeWithTag("field-0").assertHeightIsAtLeast(45.dp)
        composeRule.onNodeWithTag("field-0").performTextInput("chicken salad\nand coffee")
        assertEquals("chicken salad\nand coffee", state.state.value.sheet?.fieldText(0))
        composeRule.onNodeWithTag("sheet-save").performClick()
        composeRule.onNodeWithText("offline:", substring = true).assertIsDisplayed()
    }

    @Test
    fun historyTabsAddEditAndDelete() {
        val state = newState()
        setApp(state)
        composeRule.onNodeWithTag("nav-history").performClick()
        composeRule.onNodeWithTag("screen-history").assertIsDisplayed()
        composeRule.onNodeWithText("no entries yet").assertIsDisplayed()

        composeRule.onNodeWithTag("history-add-meal").performClick()
        composeRule.onNodeWithTag("sheet-title").assertTextContains("ADD MEAL")
        composeRule.onNodeWithTag("field-2").performTextInput("300")
        composeRule.onNodeWithTag("sheet-save").performClick()
        composeRule.onNodeWithTag("sheet-panel").assertDoesNotExist()
        composeRule.onNodeWithText("300 kcal").assertIsDisplayed()
        assertEquals(1, state.state.value.meals.size)

        composeRule.onNodeWithTag("history-edit-0").performClick()
        composeRule.onNodeWithTag("sheet-title").assertTextContains("EDIT MEAL")
        composeRule.onNodeWithTag("field-2").performTextClearance()
        composeRule.onNodeWithTag("field-2").performTextInput("550")
        composeRule.onNodeWithTag("sheet-save").performClick()
        composeRule.onNodeWithText("550 kcal").assertIsDisplayed()
        assertEquals(550, state.state.value.meals[0].kcal)

        composeRule.onNodeWithTag("history-delete-0").performClick()
        composeRule.onNodeWithText("no entries yet").assertIsDisplayed()
        assertTrue(state.state.value.meals.isEmpty())

        composeRule.onNodeWithTag("history-tab-fasts").performClick()
        composeRule.onNodeWithText("no entries yet").assertIsDisplayed()
        composeRule.onNodeWithTag("history-add-fast").performClick()
        composeRule.onNodeWithTag("sheet-title").assertTextContains("ADD FAST")
        composeRule.onNodeWithTag("sheet-save").performClick()
        composeRule.onNodeWithTag("sheet-panel").assertDoesNotExist()
        assertEquals(1, state.state.value.fasts.size)
        composeRule.onNodeWithTag("history-tab-fasts").performClick()
        composeRule.onNodeWithTag("history-item-0").assertIsDisplayed()
    }

    @Test
    fun statsScreenEmpty() {
        setApp(newState())
        composeRule.onNodeWithTag("nav-stats").performClick()
        composeRule.onNodeWithTag("screen-stats").assertIsDisplayed()
        composeRule.onNodeWithText("log a weigh-in to see the chart").assertIsDisplayed()
        composeRule.onNodeWithText("no fasts yet").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun statsScreenPopulated() {
        val populated = populatedState()
        populated.openScreen(dev.kityr.homeostasis.ui.state.ScreenKind.STATS)
        setApp(populated)
        composeRule.onNodeWithTag("stats-weight-chart").assertIsDisplayed()
        composeRule.onNodeWithText("BMI ", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("stats-intake-bars").assertIsDisplayed()
        composeRule.onNodeWithTag("stats-intake-quantiles").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("stats-intake-rolling").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("stats-intake-adherence").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("stats-intake-weekday").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("average").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("stats-fast-quantiles").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("stats-streak").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("current 1 $MIDDLE_DOT longest 1")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("stats-fast-trend").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("stats-fast-weekday").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun settingsValidationSaveAndCancel() {
        val state = newState()
        setApp(state)
        composeRule.onNodeWithTag("nav-settings").performClick()
        composeRule.onNodeWithTag("screen-settings").assertIsDisplayed()
        composeRule.onNodeWithText("PROFILE").assertIsDisplayed()
        composeRule.onNodeWithTag("settings-save").assertIsDisplayed()

        composeRule.onNodeWithTag("settings-field-0").performScrollTo()
            .performTextClearance()
        composeRule.onNodeWithTag("settings-field-0").performTextInput("2030-01-01")
        composeRule.onNodeWithTag("settings-save").performClick()
        composeRule.onNodeWithText("! birth date cannot be in the future").assertIsDisplayed()
        assertEquals(dev.kityr.homeostasis.ui.state.ScreenKind.SETTINGS, state.state.value.screen)

        composeRule.onNodeWithTag("settings-field-0").performScrollTo()
            .performTextClearance()
        composeRule.onNodeWithTag("settings-field-0").performTextInput("1992-05-06")
        composeRule.onNodeWithTag("settings-units-imperial").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings-save").performClick()
        composeRule.onNodeWithTag("screen-settings").assertDoesNotExist()
        composeRule.onNodeWithText("homeostasis").assertIsDisplayed()
        val s = state.state.value
        assertEquals(Units.IMPERIAL, s.settings.units)
        assertEquals(1992, s.settings.profile.birthDate.year)

        composeRule.onNodeWithTag("nav-settings").performClick()
        composeRule.onNodeWithTag("settings-units-metric").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings-cancel").performClick()
        composeRule.onNodeWithTag("nav-home").assertIsDisplayed()
        assertEquals(Units.IMPERIAL, state.state.value.settings.units)
    }

    @Test
    fun settingsCardsAiAndHealthStatus() {
        val state = newState()
        setApp(state)
        composeRule.onNodeWithTag("nav-settings").performClick()
        for (label in listOf("PROFILE", "HEALTH", "GOAL", "UNITS", "CALORIES", "FASTING", "VLM ANALYSIS", "DATA")) {
            composeRule.onNodeWithText(label).performScrollTo().assertIsDisplayed()
        }
        composeRule.onNodeWithText("platform unavailable on this device")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("ai-test").performScrollTo().performClick()
        composeRule.onNodeWithText("offline:", substring = true)
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("data-import-zero").performScrollTo().performClick()
        composeRule.onNodeWithTag("data-status").performScrollTo()
            .assertTextContains("file picker unavailable")
    }

    @Test
    fun settingsRestoreBackupTwoTap() {
        val store = Store.openInMemory(AndroidSqlDriverFactory)
        stores.add(store)
        store.saveSettings(Settings.default())
        store.insertMeal(Meal.manual(fixedNow, 480).copy(description = "original"))
        val backup = store.exportBackup().second!!
        val gateway = FakeGateway(
            readResult = DataReadResult.Data("backup.json", backup.toByteArray()),
        )
        val state = MainState(store, { fixedNow }, dataGateway = gateway)
        state.load()
        setApp(state)
        composeRule.onNodeWithTag("nav-settings").performClick()
        composeRule.onNodeWithTag("data-restore-backup").performScrollTo().performClick()
        composeRule.onNodeWithText("tap restore backup again to replace all data")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("data-restore-backup").performScrollTo().performClick()
        composeRule.onNodeWithText("backup restored:", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        assertEquals(1, store.meals().items.size)
        assertEquals(1, state.state.value.meals.size)
    }

    @Test
    fun systemBackClosesSheetThenReturnsToDashboard() {
        val state = newState()
        setApp(state)
        composeRule.onNodeWithTag("log-meal").performClick()
        composeRule.onNodeWithTag("sheet-panel").assertIsDisplayed()
        Espresso.pressBack()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sheet-panel").assertDoesNotExist()
        assertNull(state.state.value.sheet)

        composeRule.onNodeWithTag("nav-settings").performClick()
        composeRule.onNodeWithTag("screen-settings").assertIsDisplayed()
        Espresso.pressBack()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("screen-settings").assertDoesNotExist()
        composeRule.onNodeWithTag("nav-home").assertIsDisplayed()
        assertEquals(
            dev.kityr.homeostasis.ui.state.ScreenKind.DASHBOARD,
            state.state.value.screen,
        )
    }

    @Test
    fun settingsCalorieRoundingToggleSaves() {
        val state = newState()
        setApp(state)
        composeRule.onNodeWithTag("nav-settings").performClick()
        assertTrue(state.state.value.settings.roundCaloriesUp)
        composeRule.onNodeWithTag("settings-rounding-exact").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings-save").performClick()
        assertTrue(!state.state.value.settings.roundCaloriesUp)
    }

    @Test
    fun freshInstallOnboardingSavesAndShowsDashboard() {
        val state = newOnboardingState()
        setApp(state)
        composeRule.onNodeWithTag("screen-onboarding").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding-step").assertTextContains("setup 1 / 4")
        composeRule.onNodeWithTag("onboarding-field-0").performTextClearance()
        composeRule.onNodeWithTag("onboarding-field-0").performTextInput("1992-05-06")
        composeRule.onNodeWithTag("onboarding-sex-female").performClick()
        composeRule.onNodeWithTag("onboarding-next").performClick()
        composeRule.onNodeWithTag("onboarding-step").assertTextContains("setup 2 / 4")
        composeRule.onNodeWithTag("onboarding-feature-fasting").performClick()
        composeRule.onNodeWithTag("onboarding-next").performClick()
        composeRule.onNodeWithTag("onboarding-step").assertTextContains("setup 3 / 4")
        composeRule.onNodeWithTag("onboarding-next").performClick()
        composeRule.onNodeWithTag("onboarding-step").assertTextContains("setup 4 / 4")
        composeRule.onNodeWithTag("onboarding-finish").performClick()
        composeRule.onNodeWithTag("screen-onboarding").assertDoesNotExist()
        composeRule.onNodeWithTag("nav-home").assertIsDisplayed()
        composeRule.onNodeWithText("FASTING").assertDoesNotExist()
        composeRule.onNodeWithText("CALORIES").assertIsDisplayed()
        val s = state.state.value
        assertEquals(1992, s.settings.profile.birthDate.year)
        assertEquals("female", s.settings.profile.sex.name.lowercase())
        assertTrue(!s.settings.features.fasting)
        assertTrue(s.settings.onboardingComplete)
        assertNull(s.onboarding)
    }

    @Test
    fun onboardingCanSkipAndBeRevisitedFromSettings() {
        val state = newOnboardingState()
        setApp(state)
        composeRule.onNodeWithTag("onboarding-skip").performClick()
        composeRule.onNodeWithTag("screen-onboarding").assertDoesNotExist()
        composeRule.onNodeWithTag("nav-home").assertIsDisplayed()
        assertTrue(state.state.value.settings.onboardingComplete)

        composeRule.onNodeWithTag("nav-settings").performClick()
        composeRule.onNodeWithTag("data-setup-wizard").performScrollTo().performClick()
        composeRule.onNodeWithTag("screen-onboarding").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding-cancel").performClick()
        composeRule.onNodeWithTag("screen-settings").assertIsDisplayed()
        assertNull(state.state.value.onboarding)
    }

    @Test
    fun dataResetRequiresTypedConfirmation() {
        val state = populatedState()
        setApp(state)
        composeRule.onNodeWithTag("nav-settings").performClick()
        composeRule.onNodeWithTag("data-reset").performScrollTo().performClick()
        composeRule.onNodeWithTag("data-status").performScrollTo()
            .assertTextContains("type RESET to confirm data reset")
        assertTrue(state.state.value.meals.isNotEmpty())

        composeRule.onNodeWithTag("reset-scope-records").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings-field-11").performScrollTo()
            .performTextInput("RESET")
        composeRule.onNodeWithTag("data-reset").performScrollTo().performClick()
        composeRule.onNodeWithTag("data-status").performScrollTo()
            .assertTextContains("records cleared")
        assertTrue(state.state.value.meals.isEmpty())
        assertTrue(state.state.value.weights.isEmpty())
        assertTrue(state.state.value.fasts.isEmpty())

        composeRule.onNodeWithTag("reset-scope-all").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings-field-11").performScrollTo()
            .performTextInput("RESET")
        composeRule.onNodeWithTag("data-reset").performScrollTo().performClick()
        composeRule.onNodeWithTag("screen-onboarding").assertIsDisplayed()
        assertTrue(!state.state.value.settings.onboardingComplete)
        assertNull(state.state.value.settingsForm)
    }

    @Test
    fun featureTogglesHideSectionsAcrossScreens() {
        val state = populatedState()
        setApp(state)
        composeRule.onNodeWithTag("nav-settings").performClick()
        composeRule.onNodeWithTag("settings-feature-fasting").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings-feature-weighing").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings-feature-calories").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings-save").performClick()
        composeRule.onNodeWithTag("screen-settings").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard-empty").assertIsDisplayed()
        composeRule.onNodeWithText("FASTING").assertDoesNotExist()
        composeRule.onNodeWithText("CALORIES").assertDoesNotExist()
        composeRule.onNodeWithText("WEIGHT").assertDoesNotExist()

        composeRule.onNodeWithTag("nav-history").performClick()
        composeRule.onNodeWithText("no features enabled").assertIsDisplayed()
        composeRule.onNodeWithTag("history-add-meal").assertDoesNotExist()
        composeRule.onNodeWithTag("history-tab-fasts").assertDoesNotExist()

        composeRule.onNodeWithTag("nav-stats").performClick()
        composeRule.onNodeWithTag("stats-empty").assertIsDisplayed()
        composeRule.onNodeWithTag("stats-weight-chart").assertDoesNotExist()
        composeRule.onNodeWithTag("stats-intake-bars").assertDoesNotExist()

        composeRule.onNodeWithTag("nav-settings").performClick()
        composeRule.onNodeWithText("GOAL").assertDoesNotExist()
        composeRule.onNodeWithText("HEALTH").assertDoesNotExist()
        composeRule.onNodeWithText("CALORIES").assertDoesNotExist()
        composeRule.onNodeWithText("FASTING").assertDoesNotExist()
        composeRule.onNodeWithText("VLM ANALYSIS").assertDoesNotExist()
        composeRule.onNodeWithText("DATA").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("settings-feature-calories").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings-feature-weighing").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings-save").performClick()
        composeRule.onNodeWithTag("log-meal").assertIsDisplayed()
        composeRule.onNodeWithTag("log-weigh-in").assertIsDisplayed()
        composeRule.onNodeWithText("FASTING").assertDoesNotExist()
    }

    @Test
    fun settingsFocusScrollsFocusedFieldWithKeyboard() {
        setApp(newState())
        composeRule.onNodeWithTag("nav-settings").performClick()
        composeRule.onNodeWithTag("settings-field-9").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings-field-9").assertIsDisplayed()
    }
}
