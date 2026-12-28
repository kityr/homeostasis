package dev.kityr.homeostasis.data.backup

import dev.kityr.homeostasis.data.store.BackupSummary
import dev.kityr.homeostasis.data.store.JdbcSqlDriverFactory
import dev.kityr.homeostasis.data.store.Store
import dev.kityr.homeostasis.data.store.StoreStatus
import dev.kityr.homeostasis.domain.model.ActivityLevel
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastMode
import dev.kityr.homeostasis.domain.model.FastOrigin
import dev.kityr.homeostasis.domain.model.FeatureToggles
import dev.kityr.homeostasis.domain.model.GoalBasis
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.MealSource
import dev.kityr.homeostasis.domain.model.MoodEntry
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.Sex
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BackupTest {
    private fun bts(ms: Long, offset: Int) = Timestamp(ms, offset)

    private fun sampleSettings(): Settings {
        val base = Settings.default()
        return base.copy(
            profile = base.profile.copy(
                birthDate = LocalDate.of(1995, 4, 10),
                heightCm = 180.0,
                healthConnect = true,
            ),
            goal = base.goal.copy(
                targetWeightKg = 78.0,
                rateKgPerWeek = -0.5,
                targetDate = LocalDate.of(2026, 9, 1),
            ),
            ai = base.ai.copy(apiKey = "secret", model = "test-model"),
            fast = base.fast.copy(targetMin = 18 * 60),
            features = FeatureToggles(fasting = false, weighing = true, calories = false),
            onboardingComplete = false,
        )
    }

    private fun sampleMeal() = Meal(
        at = bts(1770000000000L, 180),
        description = "oats",
        kcal = 420,
        proteinG = 15.5,
        carbsG = 60.0,
        fatG = 8.0,
        fiberG = 9.0,
        sugarG = 6.5,
        source = MealSource.AI,
    )

    private fun sampleWeight() = WeightEntry(at = bts(1770050000000L, -300), kg = 82.35)

    private fun sampleFast() = Fast(
        start = bts(1770000000000L, 180),
        end = bts(1770057600000L, 180),
        targetMin = 16 * 60,
        origin = FastOrigin.MANUAL,
        notes = "felt fine",
        mood = "calm",
    )

    private fun sampleMood() = MoodEntry(at = bts(1770020000000L, 180), emotion = 3, note = "good")

    private fun settingsEqual(a: Settings, b: Settings): Boolean {
        return a.profile.birthDate == b.profile.birthDate &&
            a.profile.sex == b.profile.sex &&
            a.profile.heightCm == b.profile.heightCm &&
            a.profile.activity == b.profile.activity &&
            a.profile.healthConnect == b.profile.healthConnect &&
            a.goal.targetWeightKg == b.goal.targetWeightKg &&
            a.goal.rateKgPerWeek == b.goal.rateKgPerWeek &&
            a.goal.targetDate == b.goal.targetDate &&
            a.goal.basis == b.goal.basis &&
            a.mode == b.mode && a.units == b.units &&
            a.fast.targetMin == b.fast.targetMin &&
            a.fast.thresholdMin == b.fast.thresholdMin &&
            a.ai.baseUrl == b.ai.baseUrl &&
            a.ai.apiKey == b.ai.apiKey &&
            a.ai.model == b.ai.model &&
            a.roundCaloriesUp == b.roundCaloriesUp &&
            a.features == b.features &&
            a.onboardingComplete == b.onboardingComplete
    }

    private fun memoryStore() = Store.openInMemory(JdbcSqlDriverFactory)

    @Test
    fun roundTripMerges() {
        val source = memoryStore()
        val settings = sampleSettings()
        assertEquals(StoreStatus.OK, source.saveSettings(settings))
        assertEquals(StoreStatus.OK, source.insertMeal(sampleMeal()).status)
        assertEquals(StoreStatus.OK, source.insertWeight(sampleWeight()).status)
        assertEquals(StoreStatus.OK, source.insertFast(sampleFast()).status)
        assertEquals(StoreStatus.OK, source.insertMood(sampleMood()).status)

        val export = source.exportBackup()
        assertEquals(StoreStatus.OK, export.first)
        val json = assertNotNull(export.second)
        assertTrue(json.contains("\"format\": \"homeostasis-backup\""))
        assertTrue(json.contains("\"version\": 1"))

        val parsed = backupFromJson(json)
        assertEquals(BackupStatus.OK, parsed.status)
        assertEquals(1, parsed.data.meals.size)
        assertTrue(parsed.data.hasSettings)
        assertTrue(settingsEqual(parsed.data.settings!!, settings))

        val target = memoryStore()
        val imported = target.importBackup(json)
        assertEquals(StoreStatus.OK, imported.status)
        assertEquals(1, imported.summary.mealsAdded)
        assertEquals(1, imported.summary.weightsAdded)
        assertEquals(1, imported.summary.fastsAdded)
        assertEquals(1, imported.summary.moodsAdded)
        assertEquals(0, imported.summary.duplicatesSkipped)

        val smeals = source.meals().items
        val tmeals = target.meals().items
        assertEquals(smeals.size, tmeals.size)
        assertEquals(smeals[0].id, tmeals[0].id)
        assertEquals(smeals[0].kcal, tmeals[0].kcal)
        assertEquals(smeals[0].description, tmeals[0].description)

        val sfasts = source.fasts().items
        val tfasts = target.fasts().items
        assertEquals(sfasts.size, tfasts.size)
        assertEquals(sfasts[0].notes, tfasts[0].notes)
        assertEquals(sfasts[0].mood, tfasts[0].mood)

        val loaded = target.loadSettings()
        assertTrue(loaded.found)
        assertTrue(settingsEqual(loaded.settings!!, settings))

        val again = target.importBackup(json)
        assertEquals(StoreStatus.OK, again.status)
        assertEquals(4, again.summary.duplicatesSkipped)
        assertEquals(0, again.summary.mealsAdded)
        assertEquals(1, target.meals().items.size)

        val other = memoryStore()
        other.insertWeight(WeightEntry(at = bts(1771050000000L, 0), kg = 81.0))
        val otherJson = assertNotNull(other.exportBackup().second)
        val merged = target.importBackup(otherJson)
        assertEquals(StoreStatus.OK, merged.status)
        assertEquals(1, merged.summary.weightsAdded)
        assertEquals(0, merged.summary.mealsAdded)
        assertEquals(2, target.weights().items.size)

        other.close()
        source.close()
        target.close()
    }

    @Test
    fun restorePreservesIds() {
        val source = memoryStore()
        val settings = sampleSettings()
        source.saveSettings(settings)
        source.insertMeal(sampleMeal())
        source.insertWeight(sampleWeight())
        source.insertFast(sampleFast())
        source.insertMood(sampleMood())
        val json = assertNotNull(source.exportBackup().second)

        val target = memoryStore()
        target.insertMeal(Meal.manual(bts(5000, 0), 999))
        target.saveSettings(settings)

        val restored = target.restoreBackup(json)
        assertEquals(StoreStatus.OK, restored.status)
        assertEquals(1, restored.summary.mealsAdded)
        assertEquals(1, restored.summary.weightsAdded)
        assertEquals(1, restored.summary.fastsAdded)
        assertEquals(1, restored.summary.moodsAdded)

        val smeals = source.meals().items
        val tmeals = target.meals().items
        assertEquals(smeals.size, tmeals.size)
        assertEquals(smeals[0].id, tmeals[0].id)
        assertEquals(smeals[0].kcal, tmeals[0].kcal)

        val sfasts = source.fasts().items
        val tfasts = target.fasts().items
        assertEquals(sfasts.size, tfasts.size)
        assertEquals(sfasts[0].id, tfasts[0].id)

        source.close()
        target.close()
    }

    @Test
    fun rejectsBadFormat() {
        val store = memoryStore()
        assertTrue(store.importBackup("not json").status != StoreStatus.OK)
        val wrongFormat =
            "{\"format\":\"something-else\",\"version\":1,\"settings\":null,\"meals\":[]," +
                "\"weights\":[],\"fasts\":[],\"moods\":[]}"
        assertEquals(StoreStatus.ERR_INVALID, store.importBackup(wrongFormat).status)
        val future =
            "{\"format\":\"homeostasis-backup\",\"version\":2,\"settings\":null,\"meals\":[]," +
                "\"weights\":[],\"fasts\":[],\"moods\":[]}"
        assertEquals(StoreStatus.ERR_INVALID, store.importBackup(future).status)
        assertEquals(BackupStatus.ERR_JSON, backupFromJson("[]").status)
        assertEquals(BackupStatus.ERR_FORMAT, backupFromJson(wrongFormat).status)
        assertEquals(BackupStatus.ERR_VERSION, backupFromJson(future).status)
        store.close()
    }

    @Test
    fun unusedImportsCompile() {
        assertEquals(FastMode.MEAL_LOG, Settings.default().mode)
        assertEquals(ActivityLevel.MODERATE, Settings.default().profile.activity)
        assertEquals(Sex.MALE, Settings.default().profile.sex)
        assertEquals(GoalBasis.RATE, Settings.default().goal.basis)
        val summary = BackupSummary()
        assertEquals(0, summary.mealsAdded)
    }
}
