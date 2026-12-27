package dev.kityr.homeostasis.ui.state

import dev.kityr.homeostasis.data.store.JdbcSqlDriverFactory
import dev.kityr.homeostasis.data.store.Store
import dev.kityr.homeostasis.data.store.StoreStatus
import dev.kityr.homeostasis.domain.ai.aiParseEstimate
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastOrigin
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.MealSource
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.ui.form.EditMealField
import dev.kityr.homeostasis.ui.form.MealField
import dev.kityr.homeostasis.ui.form.SheetKind
import dev.kityr.homeostasis.ui.form.sheetFormOpenEditFast
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MainStateTest {
    private var now = Timestamp(1_770_000_000_000L, 0)
    private fun memoryStore() = Store.openInMemory(JdbcSqlDriverFactory)

    private fun setup(
        store: Store = memoryStore(),
        aiService: AiEstimateService = OfflineAiEstimateService,
    ): MainState {
        val state = MainState(store, { now }, aiService)
        state.load()
        return state
    }

    @Test
    fun initialLoadEmptyState() {
        val store = memoryStore()
        val state = setup(store)
        val s = state.state.value
        assertEquals(ScreenKind.DASHBOARD, s.screen)
        assertNotNull(s.fastView)
        assertNotNull(s.caloriesView)
        assertNotNull(s.weightView)
        assertEquals("no meals logged yet", s.fastView!!.status)
        assertEquals("0", s.caloriesView!!.todayIntake)
        assertEquals("log two weigh-ins to see your trend", s.weightView!!.detail)
        assertNull(s.sheet)
        assertFalse(s.storeVolatile)
    }

    @Test
    fun logMealThroughSheetAndValidation() {
        val store = memoryStore()
        val state = setup(store)
        state.openLogMeal()
        assertFalse(state.submitSheet())
        assertEquals("enter calories", state.state.value.sheet?.error)

        state.updateSheetField(MealField.KCAL, "65a0")
        state.updateSheetField(MealField.DESCRIPTION, "oats")
        assertEquals("650", state.state.value.sheet?.fieldText(MealField.KCAL))
        assertTrue(state.submitSheet())
        assertNull(state.state.value.sheet)
        assertEquals(1, state.mealsCount())
        assertEquals(1, store.meals().items.size)
        val meal = store.meals().items[0]
        assertEquals(650, meal.kcal)
        assertEquals("oats", meal.description)
        assertEquals("650", state.state.value.caloriesView!!.todayIntake)
    }

    private fun MainState.mealsCount(): Int = state.value.meals.size

    @Test
    fun weeklyBudgetLockPersists() {
        val store = memoryStore()
        val state = setup(store)
        state.openLogWeighIn()
        state.updateSheetField(0, "80")
        assertTrue(state.submitSheet())
        val s = state.state.value
        assertTrue(s.caloriesView!!.hasWeekBudget)
        assertTrue(s.settings.weekBudget.present)
        assertEquals(s.caloriesView!!.weekBudget!!.dailyBudgetKcal, s.settings.weekBudget.dailyBudgetKcal)
        val stored = store.loadSettings()
        assertEquals(StoreStatus.OK, stored.status)
        assertTrue(stored.settings!!.weekBudget.present)
    }

    @Test
    fun editBackfillUpdatesRecord() {
        val store = memoryStore()
        val yesterday = Timestamp(now.epochMs - 86_400_000L, 0)
        val inserted = store.insertMeal(Meal.manual(yesterday, 500).copy(description = "pasta"))
        assertEquals(StoreStatus.OK, inserted.status)
        val state = setup(store)
        val meal = state.state.value.meals[0]
        state.openEditMeal(meal)
        state.updateSheetField(EditMealField.KCAL, "620")
        assertTrue(state.submitSheet())
        val updated = store.meals().items[0]
        assertEquals(inserted.id, updated.id)
        assertEquals(620, updated.kcal)
        assertEquals("pasta", updated.description)
    }

    @Test
    fun editFastSheetSubmit() {
        val store = memoryStore()
        val start = Timestamp(now.epochMs - 10 * 3600_000L, 0)
        val fast = Fast(start = start, end = null, targetMin = 960, origin = FastOrigin.MANUAL)
        val inserted = store.insertFast(fast)
        assertEquals(StoreStatus.OK, inserted.status)
        val state = setup(store)
        val stored = state.state.value.fasts[0]
        state.openEditFast(stored)
        val form = assertNotNull(state.state.value.sheet)
        assertEquals(SheetKind.EDIT_FAST, form.kind)
        val hoursIndex = 4
        state.updateSheetField(hoursIndex, "18")
        assertTrue(state.submitSheet())
        assertEquals(1080, store.fasts().items[0].targetMin)
    }

    @Test
    fun aiEstimatePrefillsWithoutSaving() {
        val store = memoryStore()
        val estimate = assertNotNull(
            aiParseEstimate(
                "{\"items\":[{\"name\":\"a\",\"kcal\":300,\"protein_g\":10}," +
                    "{\"name\":\"b\",\"kcal\":150,\"protein_g\":5}],\"total_kcal\":450}",
            ),
        )
        val fakeAi = AiEstimateService { _, _, _ -> AiEstimateOutcome.Success(estimate) }
        val state = setup(store, fakeAi)
        state.openAiEstimate()
        state.updateSheetField(0, "lunch")
        assertTrue(state.submitSheet())
        val s = state.state.value
        val sheet = assertNotNull(s.sheet)
        assertEquals(SheetKind.LOG_MEAL, sheet.kind)
        assertEquals(MealSource.AI, sheet.source)
        assertEquals("450", sheet.fieldText(MealField.KCAL))
        assertEquals("a, b", sheet.fieldText(MealField.DESCRIPTION))
        assertEquals("15.0", sheet.fieldText(MealField.PROTEIN))
        assertEquals(0, store.meals().items.size)

        assertTrue(state.submitSheet())
        val saved = store.meals().items
        assertEquals(1, saved.size)
        assertEquals(MealSource.AI, saved[0].source)
        assertEquals(450, saved[0].kcal)
    }

    @Test
    fun offlineAiShowsError() {
        val state = setup(memoryStore())
        state.openAiEstimate()
        assertFalse(state.submitSheet())
        assertEquals("enter a description or image path", state.state.value.sheet?.error)
        state.updateSheetField(0, "lunch")
        assertFalse(state.submitSheet())
        assertTrue(state.state.value.sheet!!.error.startsWith("offline:"))
    }

    @Test
    fun tickUpdatesDerivedStateWithoutAccumulating() {
        val store = memoryStore()
        val mealAt = Timestamp(now.epochMs - 13 * 3_600_000L, 0)
        store.insertMeal(Meal.manual(mealAt, 500))
        val state = setup(store)
        assertEquals("13:00:00", state.state.value.fastView!!.elapsed)
        assertEquals(2, state.state.value.history.size)
        now = Timestamp(now.epochMs + 60_000L, 0)
        state.tick()
        assertEquals("13:01:00", state.state.value.fastView!!.elapsed)
        assertEquals(now, state.state.value.now)
    }

    @Test
    fun navigationUpdatesScreen() {
        val state = setup(memoryStore())
        state.openScreen(ScreenKind.STATS)
        assertEquals(ScreenKind.STATS, state.state.value.screen)
        state.openScreen(ScreenKind.SETTINGS)
        assertEquals(ScreenKind.SETTINGS, state.state.value.screen)
    }

    @Test
    fun unusedHelpersCompile() {
        val date = LocalDate.of(2026, 1, 1)
        assertEquals(2026, date.year)
        assertEquals(MealSource.MANUAL, Meal.manual(now, 1).source)
        assertEquals(1, WeightEntry(at = now, kg = 1.0).id.toInt() + 1)
        val form = sheetFormOpenEditFast(null, 960, now)
        assertEquals(SheetKind.EDIT_FAST, form.kind)
    }
}
