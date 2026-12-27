package dev.kityr.homeostasis.ui.state

import dev.kityr.homeostasis.data.store.Store
import dev.kityr.homeostasis.data.store.StoreStatus
import dev.kityr.homeostasis.domain.ai.AiEstimate
import dev.kityr.homeostasis.domain.ai.aiEstimateDescription
import dev.kityr.homeostasis.domain.ai.aiEstimateTotalKcal
import dev.kityr.homeostasis.domain.ai.aiEstimateTotals
import dev.kityr.homeostasis.domain.fasting.startFast
import dev.kityr.homeostasis.domain.history.HistoryItem
import dev.kityr.homeostasis.domain.history.historyBuild
import dev.kityr.homeostasis.domain.model.AiSettings
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.MealSource
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.stats.StatsView
import dev.kityr.homeostasis.domain.stats.statsCompute
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.units.Units
import dev.kityr.homeostasis.domain.view.CaloriesView
import dev.kityr.homeostasis.domain.view.FastView
import dev.kityr.homeostasis.domain.view.WeightView
import dev.kityr.homeostasis.domain.view.viewCalories
import dev.kityr.homeostasis.domain.view.viewClock
import dev.kityr.homeostasis.domain.view.viewFast
import dev.kityr.homeostasis.domain.view.viewWeight
import dev.kityr.homeostasis.ui.form.AiEstimateField
import dev.kityr.homeostasis.ui.form.MealField
import dev.kityr.homeostasis.ui.form.SHEET_FIELD_TEXT_MAX
import dev.kityr.homeostasis.ui.form.SHEET_MAX_FIELDS
import dev.kityr.homeostasis.ui.form.SheetForm
import dev.kityr.homeostasis.ui.form.SheetKind
import dev.kityr.homeostasis.ui.form.sheetFormOpen
import dev.kityr.homeostasis.ui.form.sheetFormOpenEditFast
import dev.kityr.homeostasis.ui.form.sheetFormOpenEditMeal
import dev.kityr.homeostasis.ui.form.sheetFormOpenEditWeight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class ScreenKind { DASHBOARD, HISTORY, STATS, SETTINGS }

sealed class AiEstimateOutcome {
    data class Success(val estimate: AiEstimate) : AiEstimateOutcome()
    data class Failure(val message: String) : AiEstimateOutcome()
}

fun interface AiEstimateService {
    fun estimate(settings: AiSettings, description: String, imagePath: String): AiEstimateOutcome
}

object OfflineAiEstimateService : AiEstimateService {
    override fun estimate(
        settings: AiSettings,
        description: String,
        imagePath: String,
    ): AiEstimateOutcome = AiEstimateOutcome.Failure("offline: AI requests are not available yet")
}

data class UiState(
    val screen: ScreenKind = ScreenKind.DASHBOARD,
    val settings: Settings = Settings.default(),
    val meals: List<Meal> = emptyList(),
    val weights: List<WeightEntry> = emptyList(),
    val fasts: List<Fast> = emptyList(),
    val now: Timestamp? = null,
    val clock: String = "",
    val fastView: FastView? = null,
    val caloriesView: CaloriesView? = null,
    val weightView: WeightView? = null,
    val stats: StatsView? = null,
    val history: List<HistoryItem> = emptyList(),
    val sheet: SheetForm? = null,
    val storeVolatile: Boolean = false,
    val storeError: String = "",
    val aiBusy: Boolean = false,
    val aiStatus: String = "",
)

class MainState(
    private val store: Store,
    private val nowProvider: () -> Timestamp,
    private val aiService: AiEstimateService = OfflineAiEstimateService,
) {
    private val _state = MutableStateFlow(
        UiState(storeVolatile = store.isVolatile, storeError = store.lastError),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun load() {
        val settings = loadSettings()
        val meals = store.meals()
        val weights = store.weights()
        val fasts = store.fasts()
        var error = ""
        if (meals.status != StoreStatus.OK) error = store.lastError
        if (weights.status != StoreStatus.OK) error = store.lastError
        if (fasts.status != StoreStatus.OK) error = store.lastError
        _state.value = _state.value.copy(
            settings = settings,
            meals = meals.items,
            weights = weights.items,
            fasts = fasts.items,
            storeError = error,
            storeVolatile = store.isVolatile,
        )
        refresh()
    }

    private fun loadSettings(): Settings {
        val loaded = store.loadSettings()
        if (loaded.status == StoreStatus.OK && loaded.found && loaded.settings != null) {
            return loaded.settings
        }
        return Settings.default()
    }

    private fun reloadData(): Boolean {
        val meals = store.meals()
        val weights = store.weights()
        val fasts = store.fasts()
        if (meals.status != StoreStatus.OK || weights.status != StoreStatus.OK ||
            fasts.status != StoreStatus.OK
        ) {
            _state.value = _state.value.copy(storeError = store.lastError)
            return false
        }
        _state.value = _state.value.copy(
            meals = meals.items,
            weights = weights.items,
            fasts = fasts.items,
        )
        return true
    }

    fun tick() = refresh()

    fun refresh() {
        val now = nowProvider()
        var current = _state.value
        val settings = current.settings
        val fastView = viewFast(settings, current.meals, current.fasts, now)
        val caloriesView = viewCalories(settings, current.meals, current.weights, now)
        val weightView = viewWeight(settings, current.weights, now)
        val stats = statsCompute(settings, current.meals, current.weights, current.fasts, now)
        val history = historyBuild(settings, current.meals, current.weights, current.fasts, now)

        var updatedSettings = settings
        val budget = caloriesView.weekBudget
        if (caloriesView.hasWeekBudget && budget != null) {
            val same = settings.weekBudget.present &&
                settings.weekBudget.weekStart == budget.weekStart &&
                settings.weekBudget.dailyBudgetKcal == budget.dailyBudgetKcal
            if (!same) {
                updatedSettings = settings.copy(weekBudget = budget)
                if (store.saveSettings(updatedSettings) != StoreStatus.OK) {
                    _state.value = current.copy(storeError = store.lastError)
                }
            }
        }
        current = _state.value.copy(
            settings = updatedSettings,
            now = now,
            clock = viewClock(now),
            fastView = fastView,
            caloriesView = caloriesView,
            weightView = weightView,
            stats = stats,
            history = history,
        )
        _state.value = current
    }

    fun openScreen(screen: ScreenKind) {
        _state.value = _state.value.copy(screen = screen)
    }

    private fun updateSheet(transform: (SheetForm) -> SheetForm) {
        val sheet = _state.value.sheet ?: return
        val next = transform(sheet)
        _state.value = _state.value.copy(sheet = next)
    }

    fun openLogMeal() {
        val units = _state.value.settings.units
        _state.value = _state.value.copy(
            sheet = sheetFormOpen(SheetKind.LOG_MEAL, units),
        )
    }

    fun openLogWeighIn() {
        val units = _state.value.settings.units
        _state.value = _state.value.copy(
            sheet = sheetFormOpen(SheetKind.LOG_WEIGH_IN, units),
        )
    }

    fun openAiEstimate() {
        val units = _state.value.settings.units
        _state.value = _state.value.copy(
            sheet = sheetFormOpen(SheetKind.AI_ESTIMATE, units),
            aiStatus = "",
        )
    }

    fun openAiEstimateFromMealSheet() = openAiEstimate()

    fun openEditMeal(meal: Meal?) {
        val s = _state.value
        _state.value = s.copy(
            sheet = sheetFormOpenEditMeal(meal, s.settings.units, nowProvider()),
        )
    }

    fun openEditWeight(entry: WeightEntry?) {
        val s = _state.value
        _state.value = s.copy(
            sheet = sheetFormOpenEditWeight(entry, s.settings.units, nowProvider()),
        )
    }

    fun openEditFast(fast: Fast?) {
        val s = _state.value
        _state.value = s.copy(
            sheet = sheetFormOpenEditFast(
                fast,
                s.settings.fast.targetMin,
                nowProvider(),
            ),
        )
    }

    fun closeSheet() {
        _state.value = _state.value.copy(sheet = null)
    }

    fun setSheetFocus(index: Int) = updateSheet { it.setFocus(index) }

    fun updateSheetField(index: Int, text: String) =
        updateSheet { it.replaceFieldText(index, text) }

    fun insertSheetText(text: String) = updateSheet { form ->
        form.insertText(text) ?: form
    }

    fun backspaceSheet() = updateSheet { form -> form.backspace() ?: form }

    fun sheetFocusNext() = updateSheet { it.focusNext() }

    fun sheetFocusPrev() = updateSheet { it.focusPrev() }

    fun setSheetError(message: String) = updateSheet { it.setError(message) }

    fun submitSheet(): Boolean {
        val sheet = _state.value.sheet ?: return false
        if (sheet.kind == SheetKind.NONE) return false
        val now = nowProvider()
        if (sheet.kind == SheetKind.AI_ESTIMATE) return submitAiEstimate(sheet, now)
        val outcome = sheet.submit(now)
        val result = outcome.result
        if (result == null) {
            _state.value = _state.value.copy(sheet = outcome.form)
            return false
        }
        val status: StoreStatus
        val errorMessage: String
        when {
            result.meal != null -> {
                errorMessage = "could not save meal"
                status = if (sheet.kind == SheetKind.EDIT_MEAL) {
                    store.updateMeal(result.meal)
                } else {
                    store.insertMeal(result.meal).status
                }
            }
            result.weight != null -> {
                errorMessage = "could not save weigh-in"
                status = if (sheet.kind == SheetKind.EDIT_WEIGHT) {
                    store.updateWeight(result.weight)
                } else {
                    store.insertWeight(result.weight).status
                }
            }
            result.fast != null -> {
                errorMessage = "could not save fast"
                status = if (sheet.kind == SheetKind.EDIT_FAST) {
                    store.updateFast(result.fast)
                } else {
                    store.insertFast(result.fast).status
                }
            }
            else -> return false
        }
        if (status != StoreStatus.OK) {
            _state.value = _state.value.copy(
                sheet = outcome.form.setError(errorMessage),
                storeError = store.lastError,
            )
            return false
        }
        _state.value = _state.value.copy(sheet = null)
        reloadData()
        refresh()
        return true
    }

    private fun submitAiEstimate(sheet: SheetForm, now: Timestamp): Boolean {
        val description = sheet.fieldText(AiEstimateField.DESCRIPTION)
        val imagePath = sheet.fieldText(AiEstimateField.IMAGE_PATH)
        if (description.isEmpty() && imagePath.isEmpty()) {
            _state.value = _state.value.copy(
                sheet = sheet.setError("enter a description or image path"),
            )
            return false
        }
        val outcome = aiService.estimate(_state.value.settings.ai, description, imagePath)
        when (outcome) {
            is AiEstimateOutcome.Failure -> {
                _state.value = _state.value.copy(
                    sheet = sheet.setError(outcome.message),
                    aiStatus = outcome.message,
                )
                return false
            }
            is AiEstimateOutcome.Success -> {
                val estimate = outcome.estimate
                val kcal = aiEstimateTotalKcal(estimate)
                if (kcal < 1L || kcal > 20000L) {
                    _state.value = _state.value.copy(
                        sheet = sheet.setError("estimate calories out of range"),
                    )
                    return false
                }
                val prefilled = prefillMealFromEstimate(estimate)
                _state.value = _state.value.copy(sheet = prefilled, aiStatus = "")
                return true
            }
        }
    }

    fun prefillMealFromEstimate(estimate: AiEstimate): SheetForm {
        val units = _state.value.settings.units
        val base = sheetFormOpen(SheetKind.LOG_MEAL, units)
        val fields = MutableList(SHEET_MAX_FIELDS) { "" }
        fields[MealField.KCAL] = aiEstimateTotalKcal(estimate).toString()
        val description = aiEstimateDescription(estimate, SHEET_FIELD_TEXT_MAX)
        if (description.isNotEmpty()) fields[MealField.DESCRIPTION] = description
        val totals = aiEstimateTotals(estimate)
        fields[MealField.PROTEIN] = String.format(Locale.ROOT, "%.1f", totals.proteinG)
        fields[MealField.CARBS] = String.format(Locale.ROOT, "%.1f", totals.carbsG)
        fields[MealField.FAT] = String.format(Locale.ROOT, "%.1f", totals.fatG)
        fields[MealField.FIBER] = String.format(Locale.ROOT, "%.1f", totals.fiberG)
        if (totals.hasSugar) {
            fields[MealField.SUGAR] = String.format(Locale.ROOT, "%.1f", totals.sugarG)
        }
        return base.copy(fields = fields, source = MealSource.AI)
    }

    @Suppress("unused")
    private fun defaultUnits(): Units = Units.METRIC

    @Suppress("unused")
    private fun defaultFast(now: Timestamp): Fast = startFast(now, 16 * 60)
}

fun currentTimestamp(epochMs: Long = System.currentTimeMillis()): Timestamp {
    val offsetMin = java.util.TimeZone.getDefault().getOffset(epochMs) / 60_000
    return Timestamp(epochMs, offsetMin)
}
