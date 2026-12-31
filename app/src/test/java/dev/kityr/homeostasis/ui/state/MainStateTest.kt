package dev.kityr.homeostasis.ui.state

import dev.kityr.homeostasis.data.store.JdbcSqlDriverFactory
import dev.kityr.homeostasis.data.store.Store
import dev.kityr.homeostasis.data.store.StoreStatus
import dev.kityr.homeostasis.domain.ai.aiParseEstimate
import dev.kityr.homeostasis.domain.energy.ActiveCalorieDay
import dev.kityr.homeostasis.domain.format.EM_DASH
import dev.kityr.homeostasis.domain.history.HistoryItem
import dev.kityr.homeostasis.domain.history.HistoryItemKind
import dev.kityr.homeostasis.domain.model.AiSettings
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastMode
import dev.kityr.homeostasis.domain.model.FastOrigin
import dev.kityr.homeostasis.domain.model.FeatureToggles
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.MealSource
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.Sex
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.units.Units
import dev.kityr.homeostasis.domain.view.viewCaloriesWithHealth
import dev.kityr.homeostasis.ui.form.AiEstimateField
import dev.kityr.homeostasis.ui.form.DatePickerTarget
import dev.kityr.homeostasis.ui.form.EditMealField
import dev.kityr.homeostasis.ui.form.MealField
import dev.kityr.homeostasis.ui.form.OnboardingStep
import dev.kityr.homeostasis.ui.form.SettingsField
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
        aiTestService: AiTestService = OfflineAiTestService,
        healthService: HealthPlatformService = UnavailableHealthPlatformService,
        gateway: DataFileGateway = UnavailableDataFileGateway,
        imagePicker: ImagePickerGateway = UnavailableImagePickerGateway,
        saveDefaultSettings: Boolean = true,
    ): MainState {
        if (saveDefaultSettings) {
            val loaded = store.loadSettings()
            if (loaded.status == StoreStatus.OK && !loaded.found) {
                store.saveSettings(Settings.default())
            }
        }
        val state = MainState(
            store,
            { now },
            aiService,
            aiTestService,
            healthService,
            gateway,
            imagePicker,
        )
        state.load()
        return state
    }

    private class FakeGateway : DataFileGateway {
        var nextRead: DataReadResult = DataReadResult.Cancelled
        var nextWrite: DataWriteResult = DataWriteResult.Cancelled
        var readCount = 0
        var readKind: DataFileKind? = null
        var writeKind: DataFileKind? = null
        var suggestedName = ""
        var written: ByteArray? = null

        override fun read(kind: DataFileKind, onResult: (DataReadResult) -> Unit) {
            readCount++
            readKind = kind
            onResult(nextRead)
        }

        override fun write(
            kind: DataFileKind,
            suggestedName: String,
            bytes: ByteArray,
            onResult: (DataWriteResult) -> Unit,
        ) {
            writeKind = kind
            this.suggestedName = suggestedName
            written = bytes
            onResult(nextWrite)
        }
    }

    private class FakeHealthService(
        var status: HealthPermissionStatus = HealthPermissionStatus.NOT_REQUESTED,
        var requestResult: HealthPermissionStatus? = null,
    ) : HealthPlatformService {
        var active: List<ActiveCalorieDay> = emptyList()
        var weight: WeightEntry? = null
        val writtenWeights = mutableListOf<WeightEntry>()
        val writtenMeals = mutableListOf<Meal>()
        var refreshCount = 0
        var listener: (() -> Unit)? = null

        override fun permissionStatus(): HealthPermissionStatus = status
        override fun requestPermission(): HealthPermissionStatus {
            val result = requestResult ?: status
            status = result
            return result
        }

        override fun refresh() {
            refreshCount++
        }

        override fun activeCalories(): List<ActiveCalorieDay> = active
        override fun latestWeight(): WeightEntry? = weight
        override fun writeWeight(entry: WeightEntry) {
            writtenWeights.add(entry)
        }
        override fun writeNutrition(meal: Meal) {
            writtenMeals.add(meal)
        }
        override fun setOnChanged(listener: (() -> Unit)?) {
            this.listener = listener
        }
    }

    private fun fixtureZeroZip(): ByteArray {
        val resource = "/fixtures/zero/zero-fasting-data_045d8dc7-0c6f-4d8d-a4f7-559b03ff57e1.zip"
        val stream = javaClass.getResourceAsStream(resource)
        assertNotNull(stream, "fixture missing: $resource")
        return stream.use { it.readBytes() }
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
        assertEquals("700", state.state.value.caloriesView!!.todayIntake)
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
        assertEquals("enter a description or pick an image", state.state.value.sheet?.error)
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
    fun settingsOpenValidationSaveAndCancel() {
        val store = memoryStore()
        val state = setup(store)
        state.openScreen(ScreenKind.SETTINGS)
        val opened = assertNotNull(state.state.value.settingsForm)
        assertEquals("platform unavailable on this device", opened.healthStatus)
        assertEquals("1990-01-01", opened.fieldText(SettingsField.BIRTH_DATE))

        state.settingsUpdateField(SettingsField.BIRTH_DATE, "not-a-date")
        assertFalse(state.submitSettings())
        assertEquals(ScreenKind.SETTINGS, state.state.value.screen)
        assertEquals("birth date must be YYYY-MM-DD", state.state.value.settingsForm!!.error)

        state.settingsUpdateField(SettingsField.BIRTH_DATE, "1992-05-06")
        state.settingsSetSex(Sex.FEMALE)
        state.settingsSetUnits(Units.IMPERIAL)
        state.settingsSetMode(FastMode.CLASSIC)
        state.settingsSetFastPreset(18)
        assertTrue(state.submitSettings())
        val s = state.state.value
        assertEquals(ScreenKind.DASHBOARD, s.screen)
        assertEquals(Sex.FEMALE, s.settings.profile.sex)
        assertEquals(Units.IMPERIAL, s.settings.units)
        assertEquals(FastMode.CLASSIC, s.settings.mode)
        assertEquals(18 * 60, s.settings.fast.targetMin)
        assertEquals(LocalDate.of(1992, 5, 6), s.settings.profile.birthDate)
        val loaded = store.loadSettings()
        assertEquals(StoreStatus.OK, loaded.status)
        assertEquals(Sex.FEMALE, loaded.settings!!.profile.sex)
        assertEquals(Units.IMPERIAL, loaded.settings!!.units)

        state.openScreen(ScreenKind.SETTINGS)
        state.settingsSetSex(Sex.MALE)
        state.cancelSettings()
        assertEquals(ScreenKind.DASHBOARD, state.state.value.screen)
        assertEquals(Sex.FEMALE, state.state.value.settings.profile.sex)
    }

    @Test
    fun historyTabsEditDeleteAndAdd() {
        val store = memoryStore()
        val yesterday = Timestamp(now.epochMs - 86_400_000L, 0)
        val mealId = store.insertMeal(Meal.manual(yesterday, 500).copy(description = "pasta")).id
        val weightId = store.insertWeight(WeightEntry(at = now, kg = 80.0)).id
        val fastId = store.insertFast(
            Fast(
                start = Timestamp(yesterday.epochMs, 0),
                end = now,
                targetMin = 16 * 60,
                origin = FastOrigin.MANUAL,
            ),
        ).id
        val state = setup(store)
        state.openScreen(ScreenKind.HISTORY)
        assertEquals(HistoryTab.MEALS, state.state.value.historyTab)
        assertEquals(1, historyVisible(state.state.value.history, HistoryTab.MEALS).size)
        assertEquals(1, historyVisible(state.state.value.history, HistoryTab.WEIGHTS).size)
        assertTrue(historyVisible(state.state.value.history, HistoryTab.FASTS).isNotEmpty())

        val mealItem = state.state.value.history.first {
            it.kind == HistoryItemKind.MEAL && it.recordId == mealId
        }
        state.editHistoryItem(mealItem)
        assertEquals(SheetKind.EDIT_MEAL, state.state.value.sheet?.kind)
        state.updateSheetField(EditMealField.KCAL, "620")
        assertTrue(state.submitSheet())
        assertEquals(620, store.meals().items[0].kcal)

        val weightItem = state.state.value.history.first {
            it.kind == HistoryItemKind.WEIGHT && it.recordId == weightId
        }
        state.deleteHistoryItem(weightItem)
        assertTrue(store.weights().items.isEmpty())
        assertTrue(state.state.value.history.none { it.kind == HistoryItemKind.WEIGHT })
        assertEquals("$EM_DASH", state.state.value.weightView!!.current)
        assertEquals("", state.state.value.weightView!!.chart.trend)
        assertFalse(state.state.value.stats!!.weight.hasWeight)
        assertFalse(state.state.value.stats!!.weight.hasChart)

        state.openAddMeal()
        val addMeal = assertNotNull(state.state.value.sheet)
        assertEquals("ADD MEAL", addMeal.title)
        state.updateSheetField(EditMealField.DATE, "2026-01-02")
        state.updateSheetField(EditMealField.TIME, "09:15")
        state.updateSheetField(EditMealField.KCAL, "300")
        assertTrue(state.submitSheet(), state.state.value.sheet?.error ?: "no sheet error")
        assertEquals(2, store.meals().items.size)

        state.openAddFast()
        val addFast = assertNotNull(state.state.value.sheet)
        assertEquals("ADD FAST", addFast.title)
        assertTrue(state.submitSheet())
        assertEquals(2, store.fasts().items.size)
        assertEquals(fastId > 0, true)
    }

    @Test
    fun historyVisibleCapsAtHundred() {
        val items = (0 until 105).map { i ->
            HistoryItem(
                kind = HistoryItemKind.MEAL,
                recordId = (i + 1).toLong(),
                at = Timestamp(now.epochMs - i * 60_000L, 0),
                whenText = "2026-03-02",
                summary = "100 kcal",
            )
        } + (0 until 5).map { i ->
            HistoryItem(
                kind = HistoryItemKind.WEIGHT,
                recordId = 500L + i,
                at = Timestamp(now.epochMs - i * 60_000L, 0),
                whenText = "2026-03-02",
                summary = "80.0 kg",
            )
        }
        assertEquals(HISTORY_MAX_VISIBLE, historyVisible(items, HistoryTab.MEALS).size)
        assertTrue(historyHasMore(items, HistoryTab.MEALS))
        assertEquals(5, historyVisible(items, HistoryTab.WEIGHTS).size)
        assertFalse(historyHasMore(items, HistoryTab.WEIGHTS))
    }

    @Test
    fun dataBackupActionsAndTwoTapRestore() {
        val source = memoryStore()
        source.saveSettings(Settings.default().copy(units = Units.IMPERIAL))
        source.insertMeal(Meal.manual(now, 410).copy(description = "soup"))
        source.insertWeight(WeightEntry(at = now, kg = 79.0))
        val backupJson = assertNotNull(source.exportBackup().second)
        source.close()

        val gateway = FakeGateway()
        val store = memoryStore()
        store.insertMeal(Meal.manual(now, 900).copy(description = "existing"))
        val state = setup(store, gateway = gateway)
        state.openScreen(ScreenKind.SETTINGS)

        gateway.nextWrite = DataWriteResult.Saved
        state.dataExportBackup()
        assertEquals(DataFileKind.JSON_BACKUP, gateway.writeKind)
        assertEquals("hs-260202-0240.json", gateway.suggestedName)
        assertNotNull(gateway.written)
        assertEquals("backup saved", state.state.value.settingsForm!!.dataStatus)

        gateway.nextRead = DataReadResult.Data("backup.json", backupJson.toByteArray())
        state.dataImportBackup()
        assertEquals(DataFileKind.JSON_BACKUP, gateway.readKind)
        assertTrue(state.state.value.settingsForm!!.dataStatus.startsWith("backup imported: 1 meals"))
        assertEquals(2, store.meals().items.size)
        assertEquals(1, store.weights().items.size)
        assertEquals(Units.IMPERIAL, state.state.value.settings.units)

        val readsBefore = gateway.readCount
        state.dataRestoreBackup()
        assertEquals(readsBefore, gateway.readCount)
        assertEquals(
            "tap restore backup again to replace all data",
            state.state.value.settingsForm!!.dataStatus,
        )
        state.dataRestoreBackup()
        assertEquals(readsBefore + 1, gateway.readCount)
        assertTrue(state.state.value.settingsForm!!.dataStatus.startsWith("backup restored: 1 meals"))
        assertEquals(1, store.meals().items.size)
        assertEquals("soup", store.meals().items[0].description)
        assertEquals(79.0, state.state.value.weightView!!.currentKg, 1e-9)
        assertTrue(state.state.value.stats!!.weight.hasWeight)
        assertEquals("500", state.state.value.caloriesView!!.todayIntake)

        gateway.nextWrite = DataWriteResult.Cancelled
        state.dataExportZero()
        assertEquals("cancelled", state.state.value.settingsForm!!.dataStatus)

        gateway.nextRead = DataReadResult.Error("could not read selected file")
        state.dataImportBackup()
        assertEquals(
            "could not read selected file",
            state.state.value.settingsForm!!.dataStatus,
        )

        gateway.nextRead = DataReadResult.Data("bad.json", "nope".toByteArray())
        state.dataRestoreBackup()
        state.dataRestoreBackup()
        assertEquals(
            "backup restore failed (invalid backup)",
            state.state.value.settingsForm!!.dataStatus,
        )
    }

    @Test
    fun dataZeroImportPasswordRetryAndExport() {
        val bytes = fixtureZeroZip()
        val gateway = FakeGateway()
        val store = memoryStore()
        val state = setup(store, gateway = gateway)
        state.openScreen(ScreenKind.SETTINGS)

        gateway.nextRead = DataReadResult.Data("zero.zip", bytes)
        state.dataImportZero()
        assertEquals(1, gateway.readCount)
        assertEquals(
            "zero export is password protected - enter the password and tap import zero again",
            state.state.value.settingsForm!!.dataStatus,
        )
        assertEquals(0, store.fasts().items.size)

        state.settingsUpdateField(SettingsField.ZERO_PASSWORD, "wrong")
        state.dataImportZero()
        assertEquals(1, gateway.readCount)
        assertEquals("incorrect zero password", state.state.value.settingsForm!!.dataStatus)

        state.settingsUpdateField(
            SettingsField.ZERO_PASSWORD,
            "2adec0fb-bdb4-464f-a035-4890f358bf9c",
        )
        state.dataImportZero()
        assertEquals(1, gateway.readCount)
        val status = state.state.value.settingsForm!!.dataStatus
        assertEquals(
            "zero import: 1052 fasts, 3 weights, 3 moods added (2 duplicates skipped)",
            status,
        )
        assertEquals(1052, store.fasts().items.size)
        assertEquals(3, store.weights().items.size)
        assertEquals(3, store.moods().items.size)
        assertEquals("", state.state.value.settingsForm!!.fieldText(SettingsField.ZERO_PASSWORD))

        gateway.nextWrite = DataWriteResult.Saved
        state.dataExportZero()
        assertEquals(DataFileKind.ZERO_ZIP, gateway.writeKind)
        assertEquals("zero-fasting-data.zip", gateway.suggestedName)
        assertEquals("zero export saved", state.state.value.settingsForm!!.dataStatus)
        val exported = assertNotNull(gateway.written)
        assertTrue(exported.isNotEmpty())
    }

    @Test
    fun aiConnectionAndHealthStates() {
        val store = memoryStore()
        val state = setup(store)
        state.openScreen(ScreenKind.SETTINGS)
        state.testAiConnection()
        assertEquals(
            "offline: HTTP transport is not configured for this Android build",
            state.state.value.settingsForm!!.status,
        )
        state.settingsUpdateField(SettingsField.AI_BASE_URL, "")
        state.testAiConnection()
        assertEquals(
            "config: base URL and model are required",
            state.state.value.settingsForm!!.status,
        )

        val httpState = setup(
            memoryStore(),
            aiTestService = AiTestService { _: AiSettings -> "HTTP 500: nope" },
        )
        httpState.openScreen(ScreenKind.SETTINGS)
        httpState.testAiConnection()
        assertEquals("HTTP 500: nope", httpState.state.value.settingsForm!!.status)

        val health = FakeHealthService(
            status = HealthPermissionStatus.NOT_REQUESTED,
            requestResult = HealthPermissionStatus.PENDING,
        )
        val healthState = setup(memoryStore(), healthService = health)
        healthState.openScreen(ScreenKind.SETTINGS)
        assertEquals(
            "request permission to read health data",
            healthState.state.value.settingsForm!!.healthStatus,
        )
        assertFalse(healthState.requestHealthPermission())
        assertEquals(
            "permission dialog opened",
            healthState.state.value.settingsForm!!.healthStatus,
        )
        health.status = HealthPermissionStatus.GRANTED
        healthState.tick()
        assertEquals(
            "permission granted",
            healthState.state.value.settingsForm!!.healthStatus,
        )
        healthState.openScreen(ScreenKind.SETTINGS)
        assertEquals(
            "permission granted",
            healthState.state.value.settingsForm!!.healthStatus,
        )
    }

    @Test
    fun healthActiveCaloriesAndWeightFeedViews() {
        val store = memoryStore()
        val base = Settings.default()
        val healthSettings = base.copy(
            profile = base.profile.copy(healthConnect = true),
            health = base.health.copy(readActiveCalories = true, readWeight = true),
        )
        store.saveSettings(healthSettings)
        val today = now.localDate
        val active = (0 until 7).map { offset ->
            ActiveCalorieDay(today.addDays(-offset), 300.0)
        }
        val healthWeight = WeightEntry(at = now, kg = 78.0)
        val health = FakeHealthService(status = HealthPermissionStatus.GRANTED).apply {
            this.active = active
            this.weight = healthWeight
        }
        val state = setup(store, healthService = health)
        val s = state.state.value
        assertEquals(active, s.activeCalories)
        assertEquals(healthWeight, s.healthWeight)
        assertTrue(s.weightView!!.hasCurrent)
        assertEquals(78.0, s.weightView!!.currentKg, 1e-9)
        val expected = viewCaloriesWithHealth(
            healthSettings,
            emptyList(),
            listOf(healthWeight),
            active,
            now,
        )
        assertEquals(expected.todayBudgetKcal, s.caloriesView!!.todayBudgetKcal, 1e-6)
        assertTrue(health.refreshCount > 0)
    }

    @Test
    fun healthReadTogglesGateActiveCaloriesAndWeight() {
        val store = memoryStore()
        val base = Settings.default()
        val disabled = base.copy(
            profile = base.profile.copy(healthConnect = true),
            health = base.health.copy(readActiveCalories = false, readWeight = false),
        )
        store.saveSettings(disabled)
        val health = FakeHealthService(status = HealthPermissionStatus.GRANTED).apply {
            active = listOf(ActiveCalorieDay(now.localDate, 500.0))
            weight = WeightEntry(at = now, kg = 78.0)
        }
        val state = setup(store, healthService = health)
        val s = state.state.value
        assertTrue(s.activeCalories.isEmpty())
        assertNull(s.healthWeight)
        assertTrue(!s.weightView!!.hasCurrent)
        assertEquals(0.0, s.caloriesView!!.todayBudgetKcal, 1e-9)
    }

    @Test
    fun healthWritesRequireProfileAndWriteToggles() {
        val base = Settings.default()
        val enabled = base.copy(
            profile = base.profile.copy(healthConnect = true),
            health = base.health.copy(writeWeight = true, writeNutrition = true),
        )
        val store = memoryStore()
        store.saveSettings(enabled)
        val health = FakeHealthService(status = HealthPermissionStatus.GRANTED)
        val state = setup(store, healthService = health)
        state.openLogWeighIn()
        state.updateSheetField(0, "80")
        assertTrue(state.submitSheet())
        state.openLogMeal()
        state.updateSheetField(MealField.KCAL, "500")
        assertTrue(state.submitSheet())
        assertEquals(1, health.writtenWeights.size)
        assertEquals(80.0, health.writtenWeights[0].kg, 1e-9)
        assertEquals(1, health.writtenMeals.size)
        assertEquals(500, health.writtenMeals[0].kcal)

        val defaultStore = memoryStore()
        defaultStore.saveSettings(
            base.copy(profile = base.profile.copy(healthConnect = true)),
        )
        val noToggles = FakeHealthService(status = HealthPermissionStatus.GRANTED)
        val noToggleState = setup(defaultStore, healthService = noToggles)
        noToggleState.openLogMeal()
        noToggleState.updateSheetField(MealField.KCAL, "300")
        assertTrue(noToggleState.submitSheet())
        assertTrue(noToggles.writtenMeals.isEmpty())
        assertTrue(noToggles.writtenWeights.isEmpty())

        val offStore = memoryStore()
        offStore.saveSettings(
            base.copy(
                profile = base.profile.copy(healthConnect = false),
                health = base.health.copy(writeWeight = true, writeNutrition = true),
            ),
        )
        val off = FakeHealthService(status = HealthPermissionStatus.GRANTED)
        val offState = setup(offStore, healthService = off)
        offState.openLogMeal()
        offState.updateSheetField(MealField.KCAL, "300")
        assertTrue(offState.submitSheet())
        assertTrue(off.writtenMeals.isEmpty())
    }

    @Test
    fun deletingOldWeightDoesNotResurrectHealthWeightInTrend() {
        val store = memoryStore()
        val base = Settings.default()
        val healthSettings = base.copy(
            profile = base.profile.copy(healthConnect = true),
            health = base.health.copy(readWeight = true),
        )
        store.saveSettings(healthSettings)
        val oldAt = Timestamp(now.epochMs - 30L * 86_400_000L, now.offsetMin)
        val old = WeightEntry(at = oldAt, kg = 85.0)
        val fresh = WeightEntry(at = now, kg = 79.0)
        store.insertWeight(old)
        store.insertWeight(fresh)
        val health = FakeHealthService(status = HealthPermissionStatus.GRANTED).apply {
            weight = old
        }
        val state = setup(store, healthService = health)
        val oldItem = assertNotNull(
            state.state.value.history.firstOrNull {
                it.kind == HistoryItemKind.WEIGHT && it.summary.startsWith("85.0")
            },
        )
        state.deleteHistoryItem(oldItem)
        val s = state.state.value
        assertEquals(1, s.weights.size)
        assertEquals("79.0", s.weightView!!.current)
        assertEquals("one more weigh-in for a trend", s.weightView!!.detail)
        assertEquals("", s.weightView!!.chart.trend)
        assertFalse(s.weightView!!.hasRate)
    }

    @Test
    fun healthWeightOlderThanNewestLocalIsIgnored() {
        val store = memoryStore()
        val base = Settings.default()
        store.saveSettings(
            base.copy(
                profile = base.profile.copy(healthConnect = true),
                health = base.health.copy(readWeight = true),
            ),
        )
        store.insertWeight(WeightEntry(at = now, kg = 79.0))
        val oldAt = Timestamp(now.epochMs - 35L * 86_400_000L, now.offsetMin)
        val health = FakeHealthService(status = HealthPermissionStatus.GRANTED).apply {
            weight = WeightEntry(at = oldAt, kg = 84.5)
        }
        val state = setup(store, healthService = health)
        val s = state.state.value
        assertEquals("79.0", s.weightView!!.current)
        assertEquals("one more weigh-in for a trend", s.weightView!!.detail)
        assertEquals("", s.weightView!!.chart.trend)
    }

    @Test
    fun healthWeightNewerThanLatestLocalIsStillUsed() {
        val store = memoryStore()
        val base = Settings.default()
        store.saveSettings(
            base.copy(
                profile = base.profile.copy(healthConnect = true),
                health = base.health.copy(readWeight = true),
            ),
        )
        val oldAt = Timestamp(now.epochMs - 10L * 86_400_000L, now.offsetMin)
        store.insertWeight(WeightEntry(at = oldAt, kg = 81.0))
        val latestHealth = WeightEntry(at = now, kg = 79.5)
        val health = FakeHealthService(status = HealthPermissionStatus.GRANTED).apply {
            weight = latestHealth
        }
        val state = setup(store, healthService = health)
        val s = state.state.value
        assertEquals(latestHealth, s.healthWeight)
        assertTrue(s.weightView!!.detail.contains("kg/wk"))
        assertTrue(s.weightView!!.chart.trend.startsWith("M"))
    }

    @Test
    fun deletingMealRefreshesCaloriesAndHistory() {
        val store = memoryStore()
        val lunch = store.insertMeal(Meal.manual(now, 500).copy(description = "lunch"))
        store.insertMeal(Meal.manual(now, 300).copy(description = "snack"))
        val state = setup(store)
        assertEquals("800", state.state.value.caloriesView!!.todayIntake)
        val item = state.state.value.history.first {
            it.kind == HistoryItemKind.MEAL && it.recordId == lunch.id
        }
        state.deleteHistoryItem(item)
        assertEquals("300", state.state.value.caloriesView!!.todayIntake)
        assertTrue(state.state.value.history.none { it.recordId == lunch.id })
        assertEquals(1, store.meals().items.size)
    }

    @Test
    fun asyncAiEstimateUpdatesSheetAfterCompletion() {
        val store = memoryStore()
        var pending: ((AiEstimateOutcome) -> Unit)? = null
        val service = object : AiEstimateService {
            override fun estimate(
                settings: AiSettings,
                description: String,
                imagePath: String,
            ): AiEstimateOutcome = error("synchronous estimate should not be used")

            override fun estimateAsync(
                settings: AiSettings,
                description: String,
                imagePath: String,
                onResult: (AiEstimateOutcome) -> Unit,
            ) {
                pending = onResult
            }
        }
        val estimate = assertNotNull(
            aiParseEstimate("{\"items\":[{\"name\":\"a\",\"kcal\":300}],\"total_kcal\":300}"),
        )
        val state = setup(store, aiService = service)
        state.openAiEstimate()
        state.updateSheetField(AiEstimateField.DESCRIPTION, "lunch")
        assertFalse(state.submitSheet())
        assertTrue(state.state.value.aiBusy)
        assertEquals("estimating...", state.state.value.aiStatus)
        pending?.invoke(AiEstimateOutcome.Success(estimate))
        val sheet = assertNotNull(state.state.value.sheet)
        assertEquals(SheetKind.LOG_MEAL, sheet.kind)
        assertEquals("300", sheet.fieldText(MealField.KCAL))
        assertFalse(state.state.value.aiBusy)
        assertEquals(0, store.meals().items.size)
    }

    @Test
    fun asyncAiTestConnectionUpdatesStatusLater() {
        var pending: ((String) -> Unit)? = null
        val service = object : AiTestService {
            override fun test(settings: AiSettings): String = "unused"
            override fun testAsync(settings: AiSettings, onResult: (String) -> Unit) {
                pending = onResult
            }
        }
        val state = setup(memoryStore(), aiTestService = service)
        state.openScreen(ScreenKind.SETTINGS)
        state.testAiConnection()
        assertEquals("testing...", state.state.value.settingsForm!!.status)
        pending?.invoke("connection ok")
        assertEquals("connection ok", state.state.value.settingsForm!!.status)
    }

    @Test
    fun aiImagePickFeedsDataUrlAndUnavailableShowsError() {
        var pickedImage = ""
        val estimate = assertNotNull(
            aiParseEstimate("{\"items\":[{\"name\":\"a\",\"kcal\":200}],\"total_kcal\":200}"),
        )
        val service = AiEstimateService { _, _, imagePath ->
            pickedImage = imagePath
            AiEstimateOutcome.Success(estimate)
        }
        val picker = ImagePickerGateway {
            it(ImagePickResult.Picked("photo.jpg", "data:image/jpeg;base64,AAAA"))
        }
        val state = setup(memoryStore(), aiService = service, imagePicker = picker)
        state.openAiEstimate()
        state.pickAiImage()
        val sheet = assertNotNull(state.state.value.sheet)
        assertEquals(1, sheet.fieldCount)
        assertEquals("photo.jpg", sheet.attachmentName)
        assertTrue(state.submitSheet())
        assertEquals("data:image/jpeg;base64,AAAA", pickedImage)
        assertEquals(SheetKind.LOG_MEAL, state.state.value.sheet?.kind)

        val unavailable = setup(memoryStore())
        unavailable.openAiEstimate()
        unavailable.pickAiImage()
        assertEquals("image picker unavailable", unavailable.state.value.sheet?.error)
    }

    @Test
    fun featureTogglesPersistAndGateActions() {
        val store = memoryStore()
        val state = setup(store)
        state.openScreen(ScreenKind.SETTINGS)
        state.settingsSetFastingEnabled(false)
        state.settingsSetWeighingEnabled(false)
        state.settingsSetCaloriesEnabled(false)
        assertTrue(state.submitSettings())

        val s = state.state.value
        assertFalse(s.settings.features.fasting)
        assertFalse(s.settings.features.weighing)
        assertFalse(s.settings.features.calories)
        val loaded = assertNotNull(store.loadSettings().settings)
        assertFalse(loaded.features.fasting)
        assertFalse(loaded.features.weighing)
        assertFalse(loaded.features.calories)

        state.openLogMeal()
        assertNull(state.state.value.sheet)
        state.openLogWeighIn()
        assertNull(state.state.value.sheet)
        state.openAiEstimate()
        assertNull(state.state.value.sheet)
        state.openAddMeal()
        assertNull(state.state.value.sheet)
        state.openAddWeight()
        assertNull(state.state.value.sheet)
        state.openAddFast()
        assertNull(state.state.value.sheet)

        state.setHistoryTab(HistoryTab.FASTS)
        assertEquals(HistoryTab.MEALS, state.state.value.historyTab)
        state.openScreen(ScreenKind.HISTORY)
        assertEquals(HistoryTab.MEALS, state.state.value.historyTab)
    }

    @Test
    fun featureTogglesGateHealthAndPreserveData() {
        val store = memoryStore()
        val base = Settings.default()
        val settings = base.copy(
            profile = base.profile.copy(healthConnect = true),
            health = base.health.copy(
                readActiveCalories = true,
                readWeight = true,
                writeWeight = true,
                writeNutrition = true,
            ),
            features = FeatureToggles(fasting = true, weighing = false, calories = false),
        )
        store.saveSettings(settings)
        val mealId = store.insertMeal(Meal.manual(now, 500).copy(description = "kept")).id
        val weightId = store.insertWeight(WeightEntry(at = now, kg = 80.0)).id
        val fastId = store.insertFast(
            Fast(
                start = Timestamp(now.epochMs - 8 * 3_600_000L, 0),
                end = now,
                targetMin = 16 * 60,
                origin = FastOrigin.MANUAL,
            ),
        ).id
        val health = FakeHealthService(status = HealthPermissionStatus.GRANTED).apply {
            active = listOf(ActiveCalorieDay(now.localDate, 400.0))
            weight = WeightEntry(at = now, kg = 78.0)
        }
        val state = setup(store, healthService = health)
        val s = state.state.value
        assertTrue(s.activeCalories.isEmpty())
        assertNull(s.healthWeight)
        assertEquals(0, health.refreshCount)
        assertFalse(s.settings.weekBudget.present)
        assertFalse(assertNotNull(store.loadSettings().settings).weekBudget.present)

        assertEquals(listOf(mealId), state.state.value.meals.map { it.id })
        assertEquals(listOf(weightId), state.state.value.weights.map { it.id })
        assertEquals(listOf(fastId), state.state.value.fasts.map { it.id })
        assertEquals(1, store.meals().items.size)
        assertEquals(1, store.weights().items.size)
        assertEquals(1, store.fasts().items.size)

        state.openScreen(ScreenKind.HISTORY)
        assertEquals(HistoryTab.FASTS, state.state.value.historyTab)
        state.setHistoryTab(HistoryTab.MEALS)
        assertEquals(HistoryTab.FASTS, state.state.value.historyTab)
    }

    @Test
    fun dataResetRequiresTypedConfirmationAndSupportsScopes() {
        val store = memoryStore()
        val custom = Settings.default().copy(
            profile = Settings.default().profile.copy(heightCm = 182.0),
            onboardingComplete = true,
        )
        store.saveSettings(custom)
        store.insertMeal(Meal.manual(now, 500))
        store.insertWeight(WeightEntry(at = now, kg = 80.0))
        val state = setup(store)
        state.openScreen(ScreenKind.SETTINGS)

        state.dataReset()
        assertEquals("type RESET to confirm data reset", state.state.value.settingsForm!!.dataStatus)
        assertEquals(1, store.meals().items.size)
        assertEquals(1, store.weights().items.size)

        state.settingsSetResetRecordsOnly(true)
        state.settingsUpdateField(SettingsField.RESET_CONFIRM, "RESET")
        state.dataReset()
        val afterRecords = state.state.value
        assertEquals("records cleared", afterRecords.settingsForm!!.dataStatus)
        assertTrue(afterRecords.meals.isEmpty())
        assertTrue(afterRecords.weights.isEmpty())
        assertTrue(afterRecords.fasts.isEmpty())
        assertEquals(182.0, afterRecords.settings.profile.heightCm, 1e-6)
        assertEquals(true, store.loadSettings().settings!!.onboardingComplete)

        store.insertMeal(Meal.manual(now, 700))
        state.settingsSetResetRecordsOnly(false)
        state.settingsUpdateField(SettingsField.RESET_CONFIRM, "RESET")
        state.dataReset()
        val afterAll = state.state.value
        assertTrue(afterAll.meals.isEmpty())
        assertFalse(afterAll.settings.onboardingComplete)
        assertEquals(ScreenKind.ONBOARDING, afterAll.screen)
        assertNotNull(afterAll.onboarding)
        val loaded = store.loadSettings()
        assertEquals(StoreStatus.OK, loaded.status)
        assertFalse(loaded.found)
    }

    @Test
    fun freshInstallStartsOnboardingAndFinishes() {
        val store = memoryStore()
        val state = setup(store, saveDefaultSettings = false)
        val initial = state.state.value
        assertEquals(ScreenKind.ONBOARDING, initial.screen)
        val onboarding = assertNotNull(initial.onboarding)
        assertEquals(OnboardingStep.PROFILE, onboarding.step)
        assertFalse(initial.settings.onboardingComplete)

        state.onboardingUpdateField(SettingsField.BIRTH_DATE, "bad")
        state.onboardingNext()
        assertEquals(OnboardingStep.PROFILE, state.state.value.onboarding!!.step)
        assertTrue(state.state.value.onboarding!!.error.contains("birth date"))

        state.onboardingUpdateField(SettingsField.BIRTH_DATE, "1992-05-06")
        state.onboardingSetSex(Sex.FEMALE)
        state.onboardingSetUnits(Units.IMPERIAL)
        state.onboardingNext()
        assertEquals(OnboardingStep.FEATURES, state.state.value.onboarding!!.step)
        state.onboardingSetFastingEnabled(false)
        state.onboardingNext()
        assertEquals(OnboardingStep.FASTING, state.state.value.onboarding!!.step)
        state.onboardingNext()
        assertEquals(OnboardingStep.RESTORE, state.state.value.onboarding!!.step)
        assertTrue(state.finishOnboarding())

        val done = state.state.value
        assertEquals(ScreenKind.DASHBOARD, done.screen)
        assertNull(done.onboarding)
        assertTrue(done.settings.onboardingComplete)
        assertFalse(done.settings.features.fasting)
        assertEquals(Sex.FEMALE, done.settings.profile.sex)
        assertEquals(Units.IMPERIAL, done.settings.units)
        assertEquals(LocalDate.of(1992, 5, 6), done.settings.profile.birthDate)
        val loaded = store.loadSettings()
        assertEquals(StoreStatus.OK, loaded.status)
        assertTrue(loaded.found)
        assertTrue(loaded.settings!!.onboardingComplete)
        assertEquals(1992, loaded.settings!!.profile.birthDate.year)
    }

    @Test
    fun skipOnboardingSavesCompletion() {
        val store = memoryStore()
        val state = setup(store, saveDefaultSettings = false)
        assertEquals(ScreenKind.ONBOARDING, state.state.value.screen)
        state.onboardingSecondary()
        val done = state.state.value
        assertEquals(ScreenKind.DASHBOARD, done.screen)
        assertNull(done.onboarding)
        assertTrue(done.settings.onboardingComplete)
        val loaded = store.loadSettings()
        assertTrue(loaded.found)
        assertTrue(loaded.settings!!.onboardingComplete)
    }

    @Test
    fun onboardingRestoreBackupPrefillsAndConfirms() {
        val source = memoryStore()
        val base = Settings.default()
        source.saveSettings(
            base.copy(
                profile = base.profile.copy(heightCm = 180.0),
                features = base.features.copy(fasting = false),
            ),
        )
        source.insertMeal(Meal.manual(now, 410).copy(description = "soup"))
        val backup = assertNotNull(source.exportBackup().second)
        source.close()

        val gateway = FakeGateway()
        gateway.nextRead = DataReadResult.Data("backup.json", backup.toByteArray())
        val store = memoryStore()
        val state = setup(store, gateway = gateway, saveDefaultSettings = false)
        state.onboardingNext()
        state.onboardingNext()
        state.onboardingNext()
        assertEquals(OnboardingStep.RESTORE, state.state.value.onboarding!!.step)

        state.onboardingRestoreBackup()
        assertEquals(0, gateway.readCount)
        assertTrue(state.state.value.onboarding!!.status.startsWith("tap restore backup again"))
        state.onboardingRestoreBackup()
        assertEquals(1, gateway.readCount)
        val restored = state.state.value
        assertTrue(restored.onboarding!!.status.startsWith("backup restored: 1 meals"))
        assertEquals(180.0, restored.onboarding!!.settingsForm.draft.profile.heightCm, 1e-6)
        assertFalse(restored.onboarding!!.settingsForm.draft.features.fasting)
        assertEquals(1, restored.meals.size)
        assertTrue(state.finishOnboarding())
        val done = state.state.value
        assertEquals(ScreenKind.DASHBOARD, done.screen)
        assertEquals(180.0, done.settings.profile.heightCm, 1e-6)
        assertTrue(done.settings.onboardingComplete)
        assertEquals(1, store.meals().items.size)
        assertTrue(store.loadSettings().settings!!.onboardingComplete)
    }

    @Test
    fun onboardingZeroImportPasswordRetry() {
        val bytes = fixtureZeroZip()
        val gateway = FakeGateway()
        gateway.nextRead = DataReadResult.Data("zero.zip", bytes)
        val store = memoryStore()
        val state = setup(store, gateway = gateway, saveDefaultSettings = false)
        state.onboardingNext()
        state.onboardingNext()
        state.onboardingNext()
        state.onboardingImportZero()
        assertEquals(1, gateway.readCount)
        assertTrue(state.state.value.onboarding!!.status.contains("password protected"))
        state.onboardingSetZeroPassword("wrong")
        state.onboardingImportZero()
        assertEquals(1, gateway.readCount)
        assertEquals("incorrect zero password", state.state.value.onboarding!!.status)
        state.onboardingSetZeroPassword("2adec0fb-bdb4-464f-a035-4890f358bf9c")
        state.onboardingImportZero()
        assertEquals(1, gateway.readCount)
        assertTrue(state.state.value.onboarding!!.status.startsWith("zero import: 1052 fasts"))
        assertEquals(1052, state.state.value.fasts.size)
        assertTrue(state.finishOnboarding())
        assertEquals(1052, store.fasts().items.size)
        assertTrue(store.loadSettings().settings!!.onboardingComplete)
    }

    @Test
    fun setupWizardCanBeRevisitedFromSettingsAndCancelled() {
        val store = memoryStore()
        val state = setup(store)
        state.openScreen(ScreenKind.SETTINGS)
        state.settingsSetSex(Sex.FEMALE)
        state.openOnboarding()
        assertEquals(ScreenKind.ONBOARDING, state.state.value.screen)
        assertTrue(state.state.value.onboarding!!.fromSettings)
        state.onboardingSetSex(Sex.MALE)
        state.onboardingSecondary()
        assertEquals(ScreenKind.SETTINGS, state.state.value.screen)
        assertNull(state.state.value.onboarding)
        assertNotNull(state.state.value.settingsForm)
        assertEquals(Sex.MALE, state.state.value.settings.profile.sex)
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
    @Test
    fun settingsPagesAndDatePickers() {
        val store = memoryStore()
        val state = setup(store)
        state.openScreen(ScreenKind.SETTINGS)
        assertEquals(SettingsPage.INDEX, state.state.value.settingsPage)
        state.settingsOpenPage(SettingsPage.PROFILE)
        assertEquals(SettingsPage.PROFILE, state.state.value.settingsPage)

        state.openSettingsDatePicker(SettingsField.BIRTH_DATE)
        val birthPicker = assertNotNull(state.state.value.datePicker)
        assertEquals(DatePickerTarget.BIRTH_DATE, birthPicker.target)
        assertEquals(LocalDate.of(1990, 1, 1), birthPicker.selected)
        state.datePickerShiftYear(2)
        state.datePickerShiftMonth(4)
        state.datePickerSelectDay(6)
        assertEquals(LocalDate.of(1992, 5, 6), state.state.value.datePicker!!.selected)
        state.datePickerConfirm()
        assertNull(state.state.value.datePicker)
        assertEquals("1992-05-06", state.state.value.settingsForm!!.fieldText(SettingsField.BIRTH_DATE))

        state.openSettingsDatePicker(SettingsField.TARGET_DATE)
        val targetPicker = assertNotNull(state.state.value.datePicker)
        assertEquals(DatePickerTarget.TARGET_DATE, targetPicker.target)
        assertEquals(LocalDate.of(2026, 12, 31), targetPicker.selected)
        state.datePickerShiftYear(1)
        state.datePickerCancel()
        assertNull(state.state.value.datePicker)
        assertEquals("2026-12-31", state.state.value.settingsForm!!.fieldText(SettingsField.TARGET_DATE))

        state.openSettingsDatePicker(SettingsField.TARGET_DATE)
        state.datePickerShiftYear(1)
        state.datePickerConfirm()
        assertEquals("2027-12-31", state.state.value.settingsForm!!.fieldText(SettingsField.TARGET_DATE))

        state.openSettingsDatePicker(SettingsField.HEIGHT)
        assertNull(state.state.value.datePicker)

        state.settingsBack()
        assertEquals(SettingsPage.INDEX, state.state.value.settingsPage)
        state.settingsBack()
        assertEquals(ScreenKind.DASHBOARD, state.state.value.screen)
    }

    @Test
    fun onboardingBirthDatePickerUpdatesDraft() {
        val store = memoryStore()
        val state = setup(store, saveDefaultSettings = false)
        assertNotNull(state.state.value.onboarding)
        state.onboardingOpenBirthDatePicker()
        val picker = assertNotNull(state.state.value.datePicker)
        assertEquals(DatePickerTarget.ONBOARDING_BIRTH_DATE, picker.target)
        state.datePickerShiftYear(2)
        state.datePickerShiftMonth(4)
        state.datePickerSelectDay(6)
        state.datePickerConfirm()
        assertNull(state.state.value.datePicker)
        assertEquals(
            "1992-05-06",
            state.state.value.onboarding!!.settingsForm.fieldText(SettingsField.BIRTH_DATE),
        )
    }

    @Test
    fun historyDayNavigationAndFiltering() {
        val store = memoryStore()
        val today = now.localDate
        val yesterday = Timestamp.fromLocalDate(today.addDays(-1), 12, 0, 0)
        store.insertMeal(Meal.manual(now, 400))
        store.insertMeal(Meal.manual(yesterday, 500))
        val state = setup(store)
        state.openScreen(ScreenKind.HISTORY)
        assertNull(state.state.value.historyDay)
        assertEquals(1, historyVisible(state.state.value.history, HistoryTab.MEALS, today).size)
        assertEquals(
            1,
            historyVisible(state.state.value.history, HistoryTab.MEALS, today.addDays(-1)).size,
        )
        assertEquals(
            "all days",
            state.state.value.historyDay?.format() ?: "all days",
        )

        state.historyStepDay(-1)
        assertEquals(today.addDays(-1), state.state.value.historyDay)
        assertEquals(
            1,
            historyVisible(
                state.state.value.history,
                HistoryTab.MEALS,
                state.state.value.historyDay,
            ).size,
        )
        state.historyStepDay(1)
        assertEquals(today, state.state.value.historyDay)

        state.openHistoryDatePicker()
        val picker = assertNotNull(state.state.value.datePicker)
        assertEquals(DatePickerTarget.HISTORY_DAY, picker.target)
        assertEquals(today, picker.selected)
        state.datePickerShiftYear(1)
        state.datePickerConfirm()
        assertEquals(today.addDays(365), state.state.value.historyDay)
        assertNull(state.state.value.datePicker)

        state.openHistoryDatePicker()
        state.datePickerAllDays()
        assertNull(state.state.value.historyDay)
        assertNull(state.state.value.datePicker)

        state.setHistoryDay(null)
        state.historyStepDay(1)
        assertEquals(today.addDays(1), state.state.value.historyDay)
    }

    @Test
    fun historyVisibleDayFilterCapsAfterFiltering() {
        val today = now.localDate
        val items = (0 until 105).map { i ->
            HistoryItem(
                kind = HistoryItemKind.MEAL,
                recordId = (i + 1).toLong(),
                at = Timestamp(
                    Timestamp.fromLocalDate(today, 12, 0, 0).epochMs - i * 60_000L,
                    0,
                ),
                whenText = "2026-03-02",
                summary = "100 kcal",
            )
        }
        assertEquals(HISTORY_MAX_VISIBLE, historyVisible(items, HistoryTab.MEALS, today).size)
        assertTrue(historyHasMore(items, HistoryTab.MEALS, today))
        assertTrue(historyVisible(items, HistoryTab.MEALS, today.addDays(1)).isEmpty())
    }

}
