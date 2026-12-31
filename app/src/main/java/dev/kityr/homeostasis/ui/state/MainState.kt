package dev.kityr.homeostasis.ui.state

import dev.kityr.homeostasis.data.store.BackupSummary
import dev.kityr.homeostasis.data.store.Store
import dev.kityr.homeostasis.data.store.StoreStatus
import dev.kityr.homeostasis.data.zero.ZeroStatus
import dev.kityr.homeostasis.data.zero.zeroImportZip
import dev.kityr.homeostasis.domain.ai.AiEstimate
import dev.kityr.homeostasis.domain.ai.aiEstimateDescription
import dev.kityr.homeostasis.domain.ai.aiEstimateTotalKcal
import dev.kityr.homeostasis.domain.ai.aiEstimateTotals
import dev.kityr.homeostasis.domain.fasting.startFast
import dev.kityr.homeostasis.domain.format.backupExportName
import dev.kityr.homeostasis.domain.energy.ActiveCalorieDay
import dev.kityr.homeostasis.domain.history.HistoryItem
import dev.kityr.homeostasis.domain.history.HistoryItemKind
import dev.kityr.homeostasis.domain.history.historyBuild
import dev.kityr.homeostasis.domain.history.historyDayFilter
import dev.kityr.homeostasis.domain.model.ActivityLevel
import dev.kityr.homeostasis.domain.model.AiSettings
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastMode
import dev.kityr.homeostasis.domain.model.FeatureToggles
import dev.kityr.homeostasis.domain.model.GoalBasis
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.MealSource
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.Sex
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.stats.StatsView
import dev.kityr.homeostasis.domain.stats.statsComputeWithHealth
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.units.Units
import dev.kityr.homeostasis.domain.view.CaloriesView
import dev.kityr.homeostasis.domain.view.FastView
import dev.kityr.homeostasis.domain.view.WeightView
import dev.kityr.homeostasis.domain.view.viewCaloriesWithHealth
import dev.kityr.homeostasis.domain.view.viewClock
import dev.kityr.homeostasis.domain.view.viewFast
import dev.kityr.homeostasis.domain.view.viewWeight
import dev.kityr.homeostasis.ui.form.AiEstimateField
import dev.kityr.homeostasis.ui.form.DatePickerForm
import dev.kityr.homeostasis.ui.form.DatePickerTarget
import dev.kityr.homeostasis.ui.form.MealField
import dev.kityr.homeostasis.ui.form.OnboardingForm
import dev.kityr.homeostasis.ui.form.OnboardingStep
import dev.kityr.homeostasis.ui.form.SHEET_FIELD_TEXT_MAX
import dev.kityr.homeostasis.ui.form.SHEET_MAX_FIELDS
import dev.kityr.homeostasis.ui.form.SettingsField
import dev.kityr.homeostasis.ui.form.SettingsForm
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

enum class ScreenKind { DASHBOARD, HISTORY, STATS, SETTINGS, ONBOARDING }

enum class HistoryTab { MEALS, WEIGHTS, FASTS }

enum class SettingsPage { INDEX, PROFILE, FEATURES, HEALTH, GOAL, UNITS, CALORIES, FASTING, VLM, DATA }

const val HISTORY_MAX_VISIBLE = 100

fun historyMatchesTab(item: HistoryItem, tab: HistoryTab): Boolean = when (tab) {
    HistoryTab.MEALS -> item.kind == HistoryItemKind.MEAL
    HistoryTab.WEIGHTS -> item.kind == HistoryItemKind.WEIGHT
    HistoryTab.FASTS -> item.kind == HistoryItemKind.FAST_STORED ||
        item.kind == HistoryItemKind.FAST_DERIVED
}

fun historyVisible(
    items: List<HistoryItem>,
    tab: HistoryTab,
    day: LocalDate? = null,
): List<HistoryItem> =
    historyDayFilter(items, day)
        .asSequence()
        .filter { historyMatchesTab(it, tab) }
        .take(HISTORY_MAX_VISIBLE)
        .toList()

fun historyHasMore(
    items: List<HistoryItem>,
    tab: HistoryTab,
    day: LocalDate? = null,
): Boolean = historyDayFilter(items, day).count { historyMatchesTab(it, tab) } > HISTORY_MAX_VISIBLE

fun enabledHistoryTabs(features: FeatureToggles): List<HistoryTab> = buildList {
    if (features.calories) add(HistoryTab.MEALS)
    if (features.weighing) add(HistoryTab.WEIGHTS)
    if (features.fasting) add(HistoryTab.FASTS)
}

fun historyTabEnabled(features: FeatureToggles, tab: HistoryTab): Boolean =
    tab in enabledHistoryTabs(features)

private fun sameWeightDayAndKg(a: WeightEntry, b: WeightEntry): Boolean =
    a.at.localDate == b.at.localDate &&
        Math.round(a.kg * 100.0) == Math.round(b.kg * 100.0)

private fun mergeHealthWeight(
    local: List<WeightEntry>,
    health: WeightEntry?,
): List<WeightEntry> {
    if (health == null) return local
    if (local.any { sameWeightDayAndKg(it, health) }) return local
    val newestLocal = local.maxByOrNull { it.at.epochMs }
    if (newestLocal != null && health.at.epochMs <= newestLocal.at.epochMs) return local
    return local + health
}

sealed class AiEstimateOutcome {
    data class Success(val estimate: AiEstimate) : AiEstimateOutcome()
    data class Failure(val message: String) : AiEstimateOutcome()
}

fun interface AiEstimateService {
    fun estimate(settings: AiSettings, description: String, imagePath: String): AiEstimateOutcome

    fun estimateAsync(
        settings: AiSettings,
        description: String,
        imagePath: String,
        onResult: (AiEstimateOutcome) -> Unit,
    ) {
        onResult(estimate(settings, description, imagePath))
    }
}

object OfflineAiEstimateService : AiEstimateService {
    override fun estimate(
        settings: AiSettings,
        description: String,
        imagePath: String,
    ): AiEstimateOutcome = AiEstimateOutcome.Failure("offline: VLM requests are not available yet")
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
    val historyTab: HistoryTab = HistoryTab.MEALS,
    val historyDay: LocalDate? = null,
    val settingsPage: SettingsPage = SettingsPage.INDEX,
    val settingsForm: SettingsForm? = null,
    val datePicker: DatePickerForm? = null,
    val onboarding: OnboardingForm? = null,
    val sheet: SheetForm? = null,
    val storeVolatile: Boolean = false,
    val storeError: String = "",
    val aiBusy: Boolean = false,
    val aiStatus: String = "",
    val activeCalories: List<ActiveCalorieDay> = emptyList(),
    val healthWeight: WeightEntry? = null,
)

private enum class DataAction {
    IMPORT_ZERO,
    EXPORT_ZERO,
    EXPORT_BACKUP,
    IMPORT_BACKUP,
    RESTORE_BACKUP,
}

class MainState(
    private val store: Store,
    private val nowProvider: () -> Timestamp,
    private val aiService: AiEstimateService = OfflineAiEstimateService,
    private val aiTestService: AiTestService = OfflineAiTestService,
    private val healthService: HealthPlatformService = UnavailableHealthPlatformService,
    private val dataGateway: DataFileGateway = UnavailableDataFileGateway,
    private val imagePicker: ImagePickerGateway = UnavailableImagePickerGateway,
) {
    private val _state = MutableStateFlow(
        UiState(storeVolatile = store.isVolatile, storeError = store.lastError),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var restoreConfirm = false
    private var zeroRetryBytes: ByteArray? = null
    private var onboardingRestoreConfirm = false
    private var onboardingZeroBytes: ByteArray? = null
    private var pickedAiImageDataUrl: String? = null
    private var aiRequestId = 0

    init {
        healthService.setOnChanged { refresh() }
    }

    fun load() {
        val settings = loadSettings()
        val meals = store.meals()
        val weights = store.weights()
        val fasts = store.fasts()
        var error = ""
        if (meals.status != StoreStatus.OK) error = store.lastError
        if (weights.status != StoreStatus.OK) error = store.lastError
        if (fasts.status != StoreStatus.OK) error = store.lastError
        val onboarding = if (!settings.onboardingComplete) {
            OnboardingForm.open(settings)
        } else {
            null
        }
        _state.value = _state.value.copy(
            settings = settings,
            meals = meals.items,
            weights = weights.items,
            fasts = fasts.items,
            onboarding = onboarding,
            screen = if (onboarding != null) ScreenKind.ONBOARDING else _state.value.screen,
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
        return Settings.default().copy(onboardingComplete = false)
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
        val features = settings.features
        val readActiveCalories = features.calories && settings.profile.healthConnect &&
            settings.health.readActiveCalories
        val readWeight = features.weighing && settings.profile.healthConnect &&
            settings.health.readWeight
        if (readActiveCalories || readWeight) healthService.refresh()
        val activeCalories = if (readActiveCalories) {
            healthService.activeCalories()
        } else {
            emptyList()
        }
        val healthWeight = if (readWeight) {
            healthService.latestWeight()
        } else {
            null
        }
        val viewWeights = mergeHealthWeight(current.weights, healthWeight)
        val fastView = viewFast(settings, current.meals, current.fasts, now)
        val caloriesView = viewCaloriesWithHealth(settings, current.meals, viewWeights, activeCalories, now)
        val weightView = viewWeight(settings, viewWeights, now)
        val stats = statsComputeWithHealth(
            settings,
            current.meals,
            viewWeights,
            current.fasts,
            activeCalories,
            now,
        )
        val history = historyBuild(settings, current.meals, current.weights, current.fasts, now)

        var updatedSettings = settings
        val budget = caloriesView.weekBudget
        if (features.calories && caloriesView.hasWeekBudget && budget != null) {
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
            activeCalories = activeCalories,
            healthWeight = healthWeight,
        )
        val form = current.settingsForm
        if (current.screen == ScreenKind.SETTINGS && form != null &&
            form.healthStatus == "permission dialog opened"
        ) {
            val status = healthService.permissionStatus()
            if (status != HealthPermissionStatus.PENDING) {
                current = current.copy(
                    settingsForm = form.setHealthStatus(
                        when (status) {
                            HealthPermissionStatus.GRANTED -> "permission granted"
                            HealthPermissionStatus.DENIED -> "permission denied"
                            HealthPermissionStatus.UNAVAILABLE ->
                                "platform unavailable on this device"
                            else -> "request permission to read health data"
                        },
                    ),
                )
            }
        }
        _state.value = current
    }

    fun openScreen(screen: ScreenKind) {
        if (_state.value.onboarding != null && screen != ScreenKind.ONBOARDING) return
        val leavingSettings = _state.value.screen == ScreenKind.SETTINGS &&
            screen != ScreenKind.SETTINGS
        if (leavingSettings) {
            updateSettings { it.setError("") }
        }
        var next = _state.value.copy(screen = screen, datePicker = null)
        if (screen == ScreenKind.SETTINGS) {
            next = next.copy(
                settingsForm = SettingsForm.open(next.settings)
                    .setHealthStatus(initialHealthStatus()),
                settingsPage = SettingsPage.INDEX,
            )
        }
        if (screen == ScreenKind.HISTORY) {
            val tabs = enabledHistoryTabs(next.settings.features)
            if (tabs.isNotEmpty() && next.historyTab !in tabs) {
                next = next.copy(historyTab = tabs.first())
            }
        }
        _state.value = next
    }

    private fun initialHealthStatus(): String = when (healthService.permissionStatus()) {
        HealthPermissionStatus.GRANTED -> "permission granted"
        HealthPermissionStatus.UNAVAILABLE -> "platform unavailable on this device"
        else -> "request permission to read health data"
    }

    private fun updateSettings(transform: (SettingsForm) -> SettingsForm) {
        val form = _state.value.settingsForm ?: return
        _state.value = _state.value.copy(settingsForm = transform(form))
    }

    fun settingsSetFocus(index: Int) = updateSettings { it.setFocus(index) }

    fun settingsUpdateField(index: Int, text: String) =
        updateSettings { it.replaceFieldText(index, text) }

    fun settingsOpenPage(page: SettingsPage) {
        val current = _state.value
        if (current.screen != ScreenKind.SETTINGS) return
        _state.value = current.copy(settingsPage = page)
    }

    fun settingsBack() {
        val current = _state.value
        if (current.screen != ScreenKind.SETTINGS) return
        if (current.settingsPage != SettingsPage.INDEX) {
            _state.value = current.copy(settingsPage = SettingsPage.INDEX)
        } else {
            openScreen(ScreenKind.DASHBOARD)
        }
    }

    fun openSettingsDatePicker(index: Int) {
        val form = _state.value.settingsForm ?: return
        if (!form.fieldIsDate(index)) return
        val target = when (index) {
            SettingsField.BIRTH_DATE -> DatePickerTarget.BIRTH_DATE
            SettingsField.TARGET_DATE -> DatePickerTarget.TARGET_DATE
            else -> return
        }
        val fallback = if (target == DatePickerTarget.BIRTH_DATE) {
            form.draft.profile.birthDate
        } else {
            form.draft.goal.targetDate
        }
        val initial = LocalDate.parse(form.fieldText(index)) ?: fallback
        _state.value = _state.value.copy(
            datePicker = DatePickerForm(target = target, selected = initial),
        )
    }

    fun onboardingOpenBirthDatePicker() {
        val onboarding = _state.value.onboarding ?: return
        val form = onboarding.settingsForm
        val initial = LocalDate.parse(form.fieldText(SettingsField.BIRTH_DATE))
            ?: form.draft.profile.birthDate
        _state.value = _state.value.copy(
            datePicker = DatePickerForm(
                target = DatePickerTarget.ONBOARDING_BIRTH_DATE,
                selected = initial,
            ),
        )
    }

    fun openHistoryDatePicker() {
        val current = _state.value
        val initial = current.historyDay ?: (current.now?.localDate ?: nowProvider().localDate)
        _state.value = current.copy(
            datePicker = DatePickerForm(
                target = DatePickerTarget.HISTORY_DAY,
                selected = initial,
            ),
        )
    }

    fun datePickerSelectDay(day: Int) {
        val picker = _state.value.datePicker ?: return
        _state.value = _state.value.copy(datePicker = picker.selectDay(day))
    }

    fun datePickerShiftMonth(delta: Int) {
        val picker = _state.value.datePicker ?: return
        _state.value = _state.value.copy(datePicker = picker.shiftMonth(delta))
    }

    fun datePickerShiftYear(delta: Int) {
        val picker = _state.value.datePicker ?: return
        _state.value = _state.value.copy(datePicker = picker.shiftYear(delta))
    }

    fun datePickerCancel() {
        _state.value = _state.value.copy(datePicker = null)
    }

    fun datePickerConfirm() {
        val picker = _state.value.datePicker ?: return
        val selected = picker.selected
        when (picker.target) {
            DatePickerTarget.BIRTH_DATE, DatePickerTarget.TARGET_DATE -> {
                val form = _state.value.settingsForm ?: return
                val index = if (picker.target == DatePickerTarget.BIRTH_DATE) {
                    SettingsField.BIRTH_DATE
                } else {
                    SettingsField.TARGET_DATE
                }
                _state.value = _state.value.copy(
                    settingsForm = form.replaceFieldText(index, selected.format()),
                    datePicker = null,
                )
            }
            DatePickerTarget.ONBOARDING_BIRTH_DATE -> {
                val onboarding = _state.value.onboarding ?: return
                _state.value = _state.value.copy(
                    onboarding = onboarding.copy(
                        settingsForm = onboarding.settingsForm.replaceFieldText(
                            SettingsField.BIRTH_DATE,
                            selected.format(),
                        ),
                        error = "",
                    ),
                    datePicker = null,
                )
            }
            DatePickerTarget.HISTORY_DAY -> {
                _state.value = _state.value.copy(
                    historyDay = selected,
                    datePicker = null,
                )
            }
        }
    }

    fun datePickerAllDays() {
        val picker = _state.value.datePicker ?: return
        if (picker.target != DatePickerTarget.HISTORY_DAY) return
        _state.value = _state.value.copy(historyDay = null, datePicker = null)
    }

    fun settingsInsertText(text: String) = updateSettings { form ->
        form.insertText(text) ?: form
    }

    fun settingsBackspace() = updateSettings { form -> form.backspace() ?: form }

    fun settingsFocusNext() = updateSettings { it.focusNext() }

    fun settingsFocusPrev() = updateSettings { it.focusPrev() }

    fun settingsSetSex(sex: Sex) = updateSettings { it.setSex(sex) }

    fun settingsSetActivity(activity: ActivityLevel) = updateSettings { it.setActivity(activity) }

    fun settingsToggleHealth() = updateSettings { it.toggleHealth() }

    fun settingsSetBasis(basis: GoalBasis) = updateSettings { it.setBasis(basis) }

    fun settingsSetUnits(units: Units) = updateSettings { it.setUnits(units) }

    fun settingsSetMode(mode: FastMode) = updateSettings { it.setMode(mode) }

    fun settingsSetCalorieRounding(roundUp: Boolean) =
        updateSettings { it.setCalorieRounding(roundUp) }

    fun settingsSetFastingEnabled(enabled: Boolean) =
        updateSettings { it.setFastingEnabled(enabled) }

    fun settingsSetWeighingEnabled(enabled: Boolean) =
        updateSettings { it.setWeighingEnabled(enabled) }

    fun settingsSetCaloriesEnabled(enabled: Boolean) =
        updateSettings { it.setCaloriesEnabled(enabled) }

    fun settingsSetResetRecordsOnly(recordsOnly: Boolean) =
        updateSettings { it.setResetRecordsOnly(recordsOnly) }

    fun settingsSetFastPreset(hours: Int) = updateSettings { it.setFastPreset(hours) }

    fun settingsApplyBmiPreset(bmiPreset: Double) = updateSettings { it.applyBmiPreset(bmiPreset) }

    fun settingsToggleReadActive() = updateSettings { it.toggleHealthReadActive() }

    fun settingsToggleReadWeight() = updateSettings { it.toggleHealthReadWeight() }

    fun settingsToggleWriteWeight() = updateSettings { it.toggleHealthWriteWeight() }

    fun settingsToggleWriteNutrition() = updateSettings { it.toggleHealthWriteNutrition() }

    fun requestHealthPermission(): Boolean {
        val status = healthService.requestPermission()
        val text = when (status) {
            HealthPermissionStatus.PENDING -> "permission dialog opened"
            HealthPermissionStatus.GRANTED -> "permission granted"
            HealthPermissionStatus.DENIED -> "permission denied"
            HealthPermissionStatus.UNAVAILABLE -> "platform unavailable on this device"
            HealthPermissionStatus.NOT_REQUESTED -> "request permission to read health data"
        }
        updateSettings { it.setHealthStatus(text) }
        return status == HealthPermissionStatus.GRANTED
    }

    fun testAiConnection() {
        val form = _state.value.settingsForm ?: return
        if (!form.draft.features.calories) return
        val settings = form.aiSettings()
        updateSettings { it.setStatus("testing...") }
        aiTestService.testAsync(settings) { status ->
            updateSettings { it.setStatus(status) }
        }
    }

    fun submitSettings(): Boolean {
        val form = _state.value.settingsForm ?: return false
        val submission = form.submit(nowProvider())
        val updated = submission.settings
        if (updated == null) {
            _state.value = _state.value.copy(settingsForm = submission.form)
            return false
        }
        if (store.saveSettings(updated) != StoreStatus.OK) {
            _state.value = _state.value.copy(
                settingsForm = submission.form.setError("could not save settings"),
                storeError = store.lastError,
            )
            return false
        }
        _state.value = _state.value.copy(
            settings = updated,
            settingsForm = submission.form,
        )
        refresh()
        _state.value = _state.value.copy(screen = ScreenKind.DASHBOARD)
        return true
    }

    fun cancelSettings() {
        openScreen(ScreenKind.DASHBOARD)
    }

    private fun updateOnboarding(transform: (OnboardingForm) -> OnboardingForm) {
        val form = _state.value.onboarding ?: return
        _state.value = _state.value.copy(onboarding = transform(form))
    }

    fun openOnboarding() {
        val settings = _state.value.settings
        onboardingRestoreConfirm = false
        onboardingZeroBytes = null
        restoreConfirm = false
        zeroRetryBytes = null
        _state.value = _state.value.copy(
            screen = ScreenKind.ONBOARDING,
            onboarding = OnboardingForm.open(settings, fromSettings = true),
            settingsForm = null,
            datePicker = null,
        )
    }

    fun onboardingSetFocus(index: Int) =
        updateOnboarding { it.copy(settingsForm = it.settingsForm.setFocus(index), error = "") }

    fun onboardingUpdateField(index: Int, text: String) = updateOnboarding { form ->
        form.copy(
            settingsForm = form.settingsForm.replaceFieldText(index, text),
            error = "",
        )
    }

    fun onboardingSetSex(sex: Sex) = updateOnboarding { form ->
        form.copy(
            settingsForm = form.settingsForm.setSex(sex),
            error = "",
        )
    }

    fun onboardingSetActivity(activity: ActivityLevel) = updateOnboarding { form ->
        form.copy(
            settingsForm = form.settingsForm.setActivity(activity),
            error = "",
        )
    }

    fun onboardingSetUnits(units: Units) = updateOnboarding { form ->
        form.copy(
            settingsForm = form.settingsForm.setUnits(units),
            error = "",
        )
    }

    fun onboardingSetFastingEnabled(enabled: Boolean) = updateOnboarding { form ->
        form.copy(
            settingsForm = form.settingsForm.setFastingEnabled(enabled),
            error = "",
        )
    }

    fun onboardingSetWeighingEnabled(enabled: Boolean) = updateOnboarding { form ->
        form.copy(
            settingsForm = form.settingsForm.setWeighingEnabled(enabled),
            error = "",
        )
    }

    fun onboardingSetCaloriesEnabled(enabled: Boolean) = updateOnboarding { form ->
        form.copy(
            settingsForm = form.settingsForm.setCaloriesEnabled(enabled),
            error = "",
        )
    }

    fun onboardingSetMode(mode: FastMode) = updateOnboarding { form ->
        form.copy(
            settingsForm = form.settingsForm.setMode(mode),
            error = "",
        )
    }

    fun onboardingSetZeroPassword(text: String) =
        updateOnboarding { it.setZeroPassword(text) }

    fun onboardingNext() {
        val form = _state.value.onboarding ?: return
        onboardingRestoreConfirm = false
        when (form.step) {
            OnboardingStep.PROFILE -> {
                val submission = form.settingsForm.submit(nowProvider())
                val updated = submission.settings
                if (updated == null) {
                    updateOnboarding {
                        it.copy(settingsForm = submission.form, error = submission.form.error)
                    }
                    return
                }
                updateOnboarding {
                    it.setStep(OnboardingStep.FEATURES).copy(
                        settingsForm = submission.form.copy(draft = updated),
                    )
                }
            }
            OnboardingStep.FEATURES -> updateOnboarding {
                it.setStep(OnboardingStep.FASTING)
            }
            OnboardingStep.FASTING -> updateOnboarding {
                it.setStep(OnboardingStep.RESTORE)
            }
            OnboardingStep.RESTORE -> finishOnboarding()
        }
    }

    fun onboardingBack() {
        val form = _state.value.onboarding ?: return
        onboardingRestoreConfirm = false
        onboardingZeroBytes = null
        updateOnboarding { it.previousStep() }
    }

    fun onboardingSecondary() {
        val form = _state.value.onboarding ?: return
        if (form.step == OnboardingStep.PROFILE) {
            skipOnboarding()
        } else {
            onboardingBack()
        }
    }

    fun skipOnboarding() {
        val form = _state.value.onboarding ?: return
        onboardingRestoreConfirm = false
        onboardingZeroBytes = null
        if (form.fromSettings) {
            val current = _state.value.settings
            _state.value = _state.value.copy(
                onboarding = null,
                screen = ScreenKind.SETTINGS,
                settingsForm = SettingsForm.open(current)
                    .setHealthStatus(initialHealthStatus()),
            )
            return
        }
        val settings = form.settingsForm.draft.copy(onboardingComplete = true)
        if (store.saveSettings(settings) != StoreStatus.OK) {
            updateOnboarding { it.setError("could not save settings") }
            _state.value = _state.value.copy(storeError = store.lastError)
            return
        }
        _state.value = _state.value.copy(
            settings = settings,
            onboarding = null,
            settingsForm = null,
            screen = ScreenKind.DASHBOARD,
        )
        refresh()
    }

    fun finishOnboarding(): Boolean {
        val form = _state.value.onboarding ?: return false
        val submission = form.settingsForm.submit(nowProvider())
        val updated = submission.settings
        if (updated == null) {
            updateOnboarding {
                it.copy(settingsForm = submission.form, error = submission.form.error)
            }
            return false
        }
        val saved = updated.copy(onboardingComplete = true)
        if (store.saveSettings(saved) != StoreStatus.OK) {
            updateOnboarding {
                it.copy(settingsForm = submission.form, error = "could not save settings")
            }
            _state.value = _state.value.copy(storeError = store.lastError)
            return false
        }
        onboardingRestoreConfirm = false
        onboardingZeroBytes = null
        val nextScreen = if (form.fromSettings) ScreenKind.SETTINGS else ScreenKind.DASHBOARD
        val nextSettingsForm = if (form.fromSettings) {
            SettingsForm.open(saved).setHealthStatus(initialHealthStatus())
        } else {
            null
        }
        _state.value = _state.value.copy(
            settings = saved,
            onboarding = null,
            settingsForm = nextSettingsForm,
            screen = nextScreen,
        )
        refresh()
        return true
    }

    fun onboardingRestoreBackup() {
        val form = _state.value.onboarding ?: return
        onboardingZeroBytes = null
        if (!onboardingRestoreConfirm) {
            onboardingRestoreConfirm = true
            updateOnboarding {
                it.setStatus("tap restore backup again to replace records and settings")
            }
            return
        }
        onboardingRestoreConfirm = false
        dataGateway.read(DataFileKind.JSON_BACKUP) { result ->
            handleOnboardingBackupRead(result)
        }
    }

    private fun handleOnboardingBackupRead(result: DataReadResult) {
        when (result) {
            is DataReadResult.Cancelled -> updateOnboarding { it.setStatus("cancelled") }
            is DataReadResult.Error -> updateOnboarding {
                it.setStatus(result.message.ifEmpty { "could not read selected file" })
            }
            is DataReadResult.Data -> performOnboardingBackupRestore(result.bytes)
        }
    }

    private fun performOnboardingBackupRestore(bytes: ByteArray) {
        val result = store.restoreBackup(String(bytes, Charsets.UTF_8))
        if (result.status != StoreStatus.OK) {
            updateOnboarding { it.setStatus("backup restore failed (invalid backup)") }
            return
        }
        val loaded = store.loadSettings()
        val restored = if (loaded.status == StoreStatus.OK && loaded.found &&
            loaded.settings != null
        ) {
            loaded.settings
        } else {
            _state.value.onboarding?.settingsForm?.draft ?: Settings.default()
        }
        val next = restored.copy(onboardingComplete = false)
        val fromSettings = _state.value.onboarding?.fromSettings == true
        val summary = summarizeBackup("backup restored", result.summary)
        _state.value = _state.value.copy(
            settings = next,
            onboarding = OnboardingForm.open(next, fromSettings = fromSettings).copy(
                step = OnboardingStep.RESTORE,
                status = summary,
            ),
            meals = emptyList(),
            weights = emptyList(),
            fasts = emptyList(),
        )
        reloadData()
        refresh()
    }

    fun onboardingImportZero() {
        val form = _state.value.onboarding ?: return
        onboardingRestoreConfirm = false
        val retry = onboardingZeroBytes
        if (retry != null && form.zeroPassword.isNotEmpty()) {
            performOnboardingZeroImport(retry)
            return
        }
        onboardingZeroBytes = null
        dataGateway.read(DataFileKind.ZERO_ZIP) { result ->
            handleOnboardingZeroRead(result)
        }
    }

    private fun handleOnboardingZeroRead(result: DataReadResult) {
        when (result) {
            is DataReadResult.Cancelled -> updateOnboarding { it.setStatus("cancelled") }
            is DataReadResult.Error -> updateOnboarding {
                it.setStatus(result.message.ifEmpty { "could not read selected file" })
            }
            is DataReadResult.Data -> performOnboardingZeroImport(result.bytes)
        }
    }

    private fun performOnboardingZeroImport(bytes: ByteArray) {
        val form = _state.value.onboarding ?: return
        val password = form.zeroPassword.ifEmpty { null }
        val imported = zeroImportZip(bytes, password)
        if (imported.status != ZeroStatus.OK) {
            onboardingZeroBytes = if (imported.status == ZeroStatus.ERR_PASSWORD_REQUIRED ||
                imported.status == ZeroStatus.ERR_BAD_PASSWORD
            ) {
                bytes
            } else {
                null
            }
            updateOnboarding {
                it.setStatus(zeroErrorText(imported.status, imported.error))
            }
            return
        }
        onboardingZeroBytes = null
        val saved = store.importZero(imported.data)
        if (saved.status != StoreStatus.OK) {
            updateOnboarding { it.setStatus("could not save imported zero data") }
            return
        }
        val summary = saved.summary
        val message = "zero import: ${summary.fastsAdded} fasts, " +
            "${summary.weightsAdded} weights, ${summary.moodsAdded} moods added " +
            "(${summary.duplicatesSkipped} duplicates skipped)"
        updateOnboarding {
            it.copy(zeroPassword = "", status = message, error = "")
        }
        reloadData()
        refresh()
    }

    fun setHistoryTab(tab: HistoryTab) {
        if (!historyTabEnabled(_state.value.settings.features, tab)) return
        _state.value = _state.value.copy(historyTab = tab)
    }

    fun setHistoryDay(day: LocalDate?) {
        _state.value = _state.value.copy(historyDay = day)
    }

    fun historyStepDay(delta: Int) {
        val current = _state.value
        val base = current.historyDay ?: current.now?.localDate ?: nowProvider().localDate
        _state.value = current.copy(historyDay = base.addDays(delta))
    }

    fun openAddMeal() = openEditMeal(null)

    fun openAddWeight() = openEditWeight(null)

    fun openAddFast() = openEditFast(null)

    fun editHistoryItem(item: HistoryItem) {
        if (item.recordId <= 0) return
        val current = _state.value
        when (item.kind) {
            HistoryItemKind.MEAL -> {
                if (!current.settings.features.calories) return
                current.meals.firstOrNull { it.id == item.recordId }?.let(::openEditMeal)
            }
            HistoryItemKind.WEIGHT -> {
                if (!current.settings.features.weighing) return
                current.weights.firstOrNull { it.id == item.recordId }?.let(::openEditWeight)
            }
            HistoryItemKind.FAST_STORED -> {
                if (!current.settings.features.fasting) return
                current.fasts.firstOrNull { it.id == item.recordId }?.let(::openEditFast)
            }
            HistoryItemKind.FAST_DERIVED -> Unit
        }
    }

    fun deleteHistoryItem(item: HistoryItem) {
        if (item.recordId <= 0) return
        val status = when (item.kind) {
            HistoryItemKind.MEAL -> store.deleteMeal(item.recordId)
            HistoryItemKind.WEIGHT -> store.deleteWeight(item.recordId)
            HistoryItemKind.FAST_STORED -> store.deleteFast(item.recordId)
            HistoryItemKind.FAST_DERIVED -> return
        }
        if (status != StoreStatus.OK) {
            _state.value = _state.value.copy(storeError = store.lastError)
            return
        }
        reloadData()
        refresh()
    }

    private fun setDataStatus(message: String) = updateSettings { it.setDataStatus(message) }

    private fun handleDataRead(action: DataAction, result: DataReadResult) {
        when (result) {
            is DataReadResult.Cancelled -> setDataStatus("cancelled")
            is DataReadResult.Error -> setDataStatus(
                result.message.ifEmpty { "could not read selected file" },
            )
            is DataReadResult.Data -> when (action) {
                DataAction.IMPORT_ZERO -> performZeroImport(result.bytes)
                DataAction.IMPORT_BACKUP -> importBackupBytes(result.bytes)
                DataAction.RESTORE_BACKUP -> restoreBackupBytes(result.bytes)
                else -> Unit
            }
        }
    }

    private fun handleDataWrite(kind: DataFileKind, result: DataWriteResult) {
        val fallback = if (kind == DataFileKind.ZERO_ZIP) {
            "could not write zero export"
        } else {
            "could not write backup"
        }
        val message = when (result) {
            is DataWriteResult.Saved -> null
            is DataWriteResult.Cancelled -> "cancelled"
            is DataWriteResult.Error -> result.message.ifEmpty { fallback }
        }
        if (message != null) {
            setDataStatus(message)
        } else if (kind == DataFileKind.ZERO_ZIP) {
            setDataStatus("zero export saved")
        } else {
            setDataStatus("backup saved")
        }
    }

    private fun zeroErrorText(status: ZeroStatus, err: String): String = when (status) {
        ZeroStatus.ERR_PASSWORD_REQUIRED ->
            "zero export is password protected - enter the password and tap import zero again"
        ZeroStatus.ERR_BAD_PASSWORD -> "incorrect zero password"
        ZeroStatus.ERR_ZIP -> "selected file is not a valid zero zip export"
        ZeroStatus.ERR_JSON -> "zero export contains invalid data"
        ZeroStatus.ERR_IO -> "could not read the zero export"
        ZeroStatus.ERR_INVALID -> "zero export is missing expected biodata"
        ZeroStatus.OK -> err
    }

    private fun performZeroImport(bytes: ByteArray) {
        val form = _state.value.settingsForm ?: return
        val password = form.fieldText(SettingsField.ZERO_PASSWORD).ifEmpty { null }
        val imported = zeroImportZip(bytes, password)
        if (imported.status != ZeroStatus.OK) {
            zeroRetryBytes = if (imported.status == ZeroStatus.ERR_PASSWORD_REQUIRED ||
                imported.status == ZeroStatus.ERR_BAD_PASSWORD
            ) {
                bytes
            } else {
                null
            }
            setDataStatus(zeroErrorText(imported.status, imported.error))
            return
        }
        zeroRetryBytes = null
        val saved = store.importZero(imported.data)
        if (saved.status != StoreStatus.OK) {
            setDataStatus("could not save imported zero data")
            return
        }
        val summary = saved.summary
        val message = "zero import: ${summary.fastsAdded} fasts, " +
            "${summary.weightsAdded} weights, ${summary.moodsAdded} moods added " +
            "(${summary.duplicatesSkipped} duplicates skipped)"
        reloadAfterImport(message)
    }

    private fun summarizeBackup(prefix: String, summary: BackupSummary): String =
        "$prefix: ${summary.mealsAdded} meals, ${summary.weightsAdded} weights, " +
            "${summary.fastsAdded} fasts, ${summary.moodsAdded} moods added " +
            "(${summary.duplicatesSkipped} duplicates)"

    private fun importBackupBytes(bytes: ByteArray) {
        val result = store.importBackup(String(bytes, Charsets.UTF_8))
        if (result.status != StoreStatus.OK) {
            setDataStatus("backup import failed (invalid backup)")
            return
        }
        reloadAfterImport(summarizeBackup("backup imported", result.summary))
    }

    private fun restoreBackupBytes(bytes: ByteArray) {
        val result = store.restoreBackup(String(bytes, Charsets.UTF_8))
        if (result.status != StoreStatus.OK) {
            setDataStatus("backup restore failed (invalid backup)")
            return
        }
        reloadAfterImport(summarizeBackup("backup restored", result.summary))
    }

    private fun reloadAfterImport(message: String) {
        val settings = loadSettings()
        _state.value = _state.value.copy(
            settings = settings,
            settingsForm = SettingsForm.open(settings)
                .setHealthStatus(initialHealthStatus())
                .setDataStatus(message),
        )
        reloadData()
        refresh()
    }

    fun dataImportZero() {
        val form = _state.value.settingsForm ?: return
        restoreConfirm = false
        val retry = zeroRetryBytes
        if (retry != null && form.fieldText(SettingsField.ZERO_PASSWORD).isNotEmpty()) {
            performZeroImport(retry)
            return
        }
        zeroRetryBytes = null
        dataGateway.read(DataFileKind.ZERO_ZIP) { result ->
            handleDataRead(DataAction.IMPORT_ZERO, result)
        }
    }

    fun dataExportZero() {
        _state.value.settingsForm ?: return
        restoreConfirm = false
        zeroRetryBytes = null
        val exported = store.exportZero()
        val bytes = exported.bytes
        if (exported.status != StoreStatus.OK || bytes == null) {
            setDataStatus("could not build zero export")
            return
        }
        dataGateway.write(
            DataFileKind.ZERO_ZIP,
            DataFileKind.ZERO_ZIP.defaultName,
            bytes,
        ) { result -> handleDataWrite(DataFileKind.ZERO_ZIP, result) }
    }

    fun dataExportBackup() {
        _state.value.settingsForm ?: return
        restoreConfirm = false
        zeroRetryBytes = null
        val (status, json) = store.exportBackup()
        if (status != StoreStatus.OK || json == null) {
            setDataStatus("could not build backup")
            return
        }
        dataGateway.write(
            DataFileKind.JSON_BACKUP,
            backupExportName(nowProvider()),
            json.toByteArray(Charsets.UTF_8),
        ) { result -> handleDataWrite(DataFileKind.JSON_BACKUP, result) }
    }

    fun dataImportBackup() {
        _state.value.settingsForm ?: return
        restoreConfirm = false
        zeroRetryBytes = null
        dataGateway.read(DataFileKind.JSON_BACKUP) { result ->
            handleDataRead(DataAction.IMPORT_BACKUP, result)
        }
    }

    fun dataRestoreBackup() {
        _state.value.settingsForm ?: return
        if (!restoreConfirm) {
            restoreConfirm = true
            setDataStatus("tap restore backup again to replace all data")
            return
        }
        restoreConfirm = false
        zeroRetryBytes = null
        dataGateway.read(DataFileKind.JSON_BACKUP) { result ->
            handleDataRead(DataAction.RESTORE_BACKUP, result)
        }
    }

    fun dataReset() {
        val form = _state.value.settingsForm ?: return
        restoreConfirm = false
        zeroRetryBytes = null
        if (!form.resetConfirmed()) {
            updateSettings { it.setDataStatus("type RESET to confirm data reset") }
            return
        }
        val keepSettings = form.resetRecordsOnly
        val status = store.clearData(includeSettings = !keepSettings)
        if (status != StoreStatus.OK) {
            _state.value = _state.value.copy(storeError = store.lastError)
            updateSettings { it.setDataStatus("could not reset data") }
            return
        }
        pickedAiImageDataUrl = null
        aiRequestId++
        onboardingRestoreConfirm = false
        onboardingZeroBytes = null
        if (keepSettings) {
            val settings = loadSettings()
            _state.value = _state.value.copy(
                settings = settings,
                meals = emptyList(),
                weights = emptyList(),
                fasts = emptyList(),
                sheet = null,
                aiBusy = false,
                aiStatus = "",
                settingsForm = SettingsForm.open(settings)
                    .setHealthStatus(initialHealthStatus())
                    .setDataStatus("records cleared"),
                historyDay = null,
                settingsPage = SettingsPage.DATA,
            )
            refresh()
        } else {
            val fresh = Settings.default().copy(onboardingComplete = false)
            _state.value = _state.value.copy(
                settings = fresh,
                meals = emptyList(),
                weights = emptyList(),
                fasts = emptyList(),
                sheet = null,
                aiBusy = false,
                aiStatus = "",
                settingsForm = null,
                onboarding = OnboardingForm.open(fresh),
                screen = ScreenKind.ONBOARDING,
                historyTab = HistoryTab.MEALS,
                historyDay = null,
                settingsPage = SettingsPage.INDEX,
                datePicker = null,
            )
            refresh()
        }
    }

    private fun updateSheet(transform: (SheetForm) -> SheetForm) {
        val sheet = _state.value.sheet ?: return
        val next = transform(sheet)
        _state.value = _state.value.copy(sheet = next)
    }

    fun openLogMeal() {
        if (!_state.value.settings.features.calories) return
        val units = _state.value.settings.units
        _state.value = _state.value.copy(
            sheet = sheetFormOpen(SheetKind.LOG_MEAL, units),
        )
    }

    fun openLogWeighIn() {
        if (!_state.value.settings.features.weighing) return
        val units = _state.value.settings.units
        _state.value = _state.value.copy(
            sheet = sheetFormOpen(SheetKind.LOG_WEIGH_IN, units),
        )
    }

    fun openAiEstimate() {
        if (!_state.value.settings.features.calories) return
        val units = _state.value.settings.units
        pickedAiImageDataUrl = null
        aiRequestId++
        _state.value = _state.value.copy(
            sheet = sheetFormOpen(SheetKind.AI_ESTIMATE, units),
            aiBusy = false,
            aiStatus = "",
        )
    }

    fun pickAiImage() {
        val sheet = _state.value.sheet ?: return
        if (sheet.kind != SheetKind.AI_ESTIMATE) return
        imagePicker.pick { result ->
            val current = _state.value.sheet ?: return@pick
            if (current.kind != SheetKind.AI_ESTIMATE) return@pick
            when (result) {
                is ImagePickResult.Cancelled -> Unit
                is ImagePickResult.Error -> {
                    val message = result.message.ifEmpty { "could not read image" }
                    _state.value = _state.value.copy(
                        sheet = current.setError(message),
                        aiStatus = message,
                    )
                }
                is ImagePickResult.Picked -> {
                    pickedAiImageDataUrl = result.dataUrl
                    val updated = current
                        .clearError()
                        .copy(attachmentName = result.name)
                    _state.value = _state.value.copy(sheet = updated, aiStatus = "")
                }
            }
        }
    }

    fun openAiEstimateFromMealSheet() = openAiEstimate()

    fun openEditMeal(meal: Meal?) {
        val s = _state.value
        if (!s.settings.features.calories) return
        _state.value = s.copy(
            sheet = sheetFormOpenEditMeal(meal, s.settings.units, nowProvider()),
        )
    }

    fun openEditWeight(entry: WeightEntry?) {
        val s = _state.value
        if (!s.settings.features.weighing) return
        _state.value = s.copy(
            sheet = sheetFormOpenEditWeight(entry, s.settings.units, nowProvider()),
        )
    }

    fun openEditFast(fast: Fast?) {
        val s = _state.value
        if (!s.settings.features.fasting) return
        _state.value = s.copy(
            sheet = sheetFormOpenEditFast(
                fast,
                s.settings.fast.targetMin,
                nowProvider(),
            ),
        )
    }

    fun closeSheet() {
        pickedAiImageDataUrl = null
        aiRequestId++
        _state.value = _state.value.copy(sheet = null, aiBusy = false, aiStatus = "")
    }

    fun setSheetFocus(index: Int) = updateSheet { it.setFocus(index) }

    fun updateSheetField(index: Int, text: String) {
        val sheet = _state.value.sheet ?: return
        val next = sheet.replaceFieldText(index, text)
        _state.value = _state.value.copy(sheet = next)
    }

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
        val features = _state.value.settings.features
        val enabled = when (sheet.kind) {
            SheetKind.LOG_MEAL, SheetKind.EDIT_MEAL, SheetKind.AI_ESTIMATE -> features.calories
            SheetKind.LOG_WEIGH_IN, SheetKind.EDIT_WEIGHT -> features.weighing
            SheetKind.EDIT_FAST -> features.fasting
            SheetKind.NONE -> false
        }
        if (!enabled) return false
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
                status = if (sheet.kind == SheetKind.EDIT_MEAL && sheet.recordId > 0) {
                    store.updateMeal(result.meal)
                } else {
                    store.insertMeal(result.meal).status
                }
            }
            result.weight != null -> {
                errorMessage = "could not save weigh-in"
                status = if (sheet.kind == SheetKind.EDIT_WEIGHT && sheet.recordId > 0) {
                    store.updateWeight(result.weight)
                } else {
                    store.insertWeight(result.weight).status
                }
            }
            result.fast != null -> {
                errorMessage = "could not save fast"
                status = if (sheet.kind == SheetKind.EDIT_FAST && sheet.recordId > 0) {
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
        val settings = _state.value.settings
        if (settings.profile.healthConnect) {
            result.weight?.let { entry ->
                if (settings.features.weighing && settings.health.writeWeight) {
                    healthService.writeWeight(entry)
                }
            }
            result.meal?.let { meal ->
                if (settings.features.calories && settings.health.writeNutrition) {
                    healthService.writeNutrition(meal)
                }
            }
        }
        _state.value = _state.value.copy(sheet = null)
        reloadData()
        refresh()
        return true
    }

    private fun submitAiEstimate(sheet: SheetForm, now: Timestamp): Boolean {
        val description = sheet.fieldText(AiEstimateField.DESCRIPTION)
        val imageInput = pickedAiImageDataUrl ?: ""
        if (description.isEmpty() && imageInput.isEmpty()) {
            _state.value = _state.value.copy(
                sheet = sheet.setError("enter a description or pick an image"),
            )
            return false
        }
        if (_state.value.aiBusy) return false
        val aiSettings = _state.value.settings.ai
        val requestId = ++aiRequestId
        var sync = true
        var syncResult: Boolean? = null
        _state.value = _state.value.copy(aiBusy = true, aiStatus = "estimating...")
        aiService.estimateAsync(aiSettings, description, imageInput) { outcome ->
            if (requestId != aiRequestId) return@estimateAsync
            val ok = applyAiOutcome(outcome)
            if (sync) syncResult = ok
        }
        sync = false
        return syncResult ?: false
    }

    private fun applyAiOutcome(outcome: AiEstimateOutcome): Boolean {
        val current = _state.value
        val sheet = current.sheet
        if (sheet == null || sheet.kind != SheetKind.AI_ESTIMATE) {
            _state.value = current.copy(aiBusy = false, aiStatus = "")
            return false
        }
        when (outcome) {
            is AiEstimateOutcome.Failure -> {
                _state.value = current.copy(
                    sheet = sheet.setError(outcome.message),
                    aiStatus = outcome.message,
                    aiBusy = false,
                )
                return false
            }
            is AiEstimateOutcome.Success -> {
                val estimate = outcome.estimate
                val kcal = aiEstimateTotalKcal(estimate)
                if (kcal < 1L || kcal > 20000L) {
                    _state.value = current.copy(
                        sheet = sheet.setError("estimate calories out of range"),
                        aiBusy = false,
                    )
                    return false
                }
                val prefilled = prefillMealFromEstimate(estimate)
                pickedAiImageDataUrl = null
                _state.value = current.copy(
                    sheet = prefilled,
                    aiStatus = "",
                    aiBusy = false,
                )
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
