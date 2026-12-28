package dev.kityr.homeostasis.data.store

import dev.kityr.homeostasis.data.settings.settingsFromJson
import dev.kityr.homeostasis.data.settings.settingsToJson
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
import dev.kityr.homeostasis.domain.units.Units
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StoreTest {
    private fun sts(ms: Long, offset: Int) = Timestamp(ms, offset)

    private fun sampleSettings(): Settings {
        val base = Settings.default()
        return base.copy(
            profile = base.profile.copy(
                birthDate = LocalDate.of(1995, 4, 10),
                sex = Sex.MALE,
                heightCm = 180.0,
                activity = ActivityLevel.MODERATE,
                healthConnect = true,
            ),
            goal = base.goal.copy(
                targetWeightKg = 78.0,
                rateKgPerWeek = -0.5,
                targetDate = LocalDate.of(2026, 9, 1),
                basis = GoalBasis.RATE,
            ),
            ai = base.ai.copy(apiKey = "secret", model = "test-model"),
            fast = base.fast.copy(targetMin = 18 * 60),
            features = FeatureToggles(fasting = false, weighing = true, calories = false),
            onboardingComplete = false,
        )
    }

    private fun sampleMeal() = Meal(
        at = sts(1770000000000L, 180),
        description = "oats",
        kcal = 420,
        proteinG = 15.5,
        carbsG = 60.0,
        fatG = 8.0,
        fiberG = 9.0,
        sugarG = 6.5,
        source = MealSource.AI,
    )

    private fun sampleWeight() = WeightEntry(at = sts(1770050000000L, -300), kg = 82.35)

    private fun sampleFast() = Fast(
        start = sts(1770000000000L, 180),
        end = sts(1770057600000L, 180),
        targetMin = 16 * 60,
        origin = FastOrigin.MANUAL,
        notes = "felt fine",
        mood = "calm",
    )

    private fun sampleMood() = MoodEntry(
        at = sts(1770020000000L, 180),
        emotion = 3,
        note = "good",
    )

    private fun memoryStore(): Store = Store.openInMemory(JdbcSqlDriverFactory)

    @Test
    fun schemaReopenPersist() {
        val dir = Files.createTempDirectory("homeostasis-store-")
        val path = dir.resolve("nested/homeostasis.db")
        var store = Store.open(path.toString(), JdbcSqlDriverFactory)
        assertFalse(store.isVolatile)
        assertEquals(StoreStatus.OK to SCHEMA_VERSION, store.schemaVersion())
        assertEquals(StoreStatus.OK, store.insertMeal(sampleMeal()).status)
        store.close()

        assertTrue(Files.exists(path))
        store = Store.open(path.toString(), JdbcSqlDriverFactory)
        assertEquals(StoreStatus.OK to 1L, store.schemaVersion())
        val meals = store.meals()
        assertEquals(StoreStatus.OK, meals.status)
        assertEquals(1, meals.items.size)
        store.close()
        dir.toFile().deleteRecursively()
    }

    @Test
    fun mealsCrud() {
        val store = memoryStore()
        val inserted = store.insertMeal(sampleMeal())
        assertEquals(StoreStatus.OK, inserted.status)
        assertTrue(inserted.id > 0)

        var meals = store.meals()
        assertEquals(1, meals.items.size)
        var stored = meals.items[0]
        assertEquals(inserted.id, stored.id)
        assertEquals(1770000000000L, stored.at.epochMs)
        assertEquals(180, stored.at.offsetMin)
        assertEquals("oats", stored.description)
        assertEquals(420, stored.kcal)
        assertEquals(MealSource.AI, stored.source)
        assertEquals(6.5, stored.sugarG!!, 1e-5)

        stored = stored.copy(
            kcal = 500,
            description = null,
            source = MealSource.MANUAL,
            sugarG = null,
        )
        assertEquals(StoreStatus.OK, store.updateMeal(stored))
        meals = store.meals()
        assertEquals(500, meals.items[0].kcal)
        assertNull(meals.items[0].description)
        assertNull(meals.items[0].sugarG)
        assertEquals(MealSource.MANUAL, meals.items[0].source)

        assertEquals(StoreStatus.OK, store.deleteMeal(stored.id))
        assertEquals(0, store.meals().items.size)
        assertEquals(StoreStatus.ERR_NOT_FOUND, store.deleteMeal(stored.id))
        assertEquals(StoreStatus.ERR_NOT_FOUND, store.updateMeal(stored))
        store.close()
    }

    @Test
    fun weightsFastsMoodsCrud() {
        val store = memoryStore()

        val weightInsert = store.insertWeight(sampleWeight())
        assertEquals(StoreStatus.OK, weightInsert.status)
        var weights = store.weights()
        assertEquals(1, weights.items.size)
        var weight = weights.items[0]
        assertEquals(weightInsert.id, weight.id)
        assertEquals(-300, weight.at.offsetMin)
        assertEquals(82.35, weight.kg, 1e-4)
        weight = weight.copy(kg = 81.9)
        assertEquals(StoreStatus.OK, store.updateWeight(weight))
        weights = store.weights()
        assertEquals(81.9, weights.items[0].kg, 1e-4)
        assertEquals(StoreStatus.OK, store.deleteWeight(weightInsert.id))
        assertEquals(0, store.weights().items.size)

        val fastInsert = store.insertFast(sampleFast())
        assertEquals(StoreStatus.OK, fastInsert.status)
        var fasts = store.fasts()
        assertEquals(1, fasts.items.size)
        var fast = fasts.items[0]
        assertEquals(fastInsert.id, fast.id)
        assertEquals(FastOrigin.MANUAL, fast.origin)
        assertEquals("felt fine", fast.notes)
        assertEquals("calm", fast.mood)
        assertEquals(180, fast.end!!.offsetMin)
        fast = fast.copy(end = null, origin = FastOrigin.ZERO)
        assertEquals(StoreStatus.OK, store.updateFast(fast))
        fasts = store.fasts()
        assertNull(fasts.items[0].end)
        assertTrue(fasts.items[0].isOpen)
        assertEquals(FastOrigin.ZERO, fasts.items[0].origin)
        assertEquals(StoreStatus.OK, store.deleteFast(fastInsert.id))
        assertEquals(0, store.fasts().items.size)

        val moodInsert = store.insertMood(sampleMood())
        assertEquals(StoreStatus.OK, moodInsert.status)
        var moods = store.moods()
        assertEquals(1, moods.items.size)
        var mood = moods.items[0]
        assertEquals(moodInsert.id, mood.id)
        assertEquals(3, mood.emotion)
        mood = mood.copy(emotion = 1, note = null)
        assertEquals(StoreStatus.OK, store.updateMood(mood))
        moods = store.moods()
        assertEquals(1, moods.items[0].emotion)
        assertNull(moods.items[0].note)
        assertEquals(StoreStatus.OK, store.deleteMood(moodInsert.id))
        assertEquals(0, store.moods().items.size)
        store.close()
    }

    @Test
    fun listsOrderedByTimestamp() {
        val store = memoryStore()
        store.insertMeal(Meal.manual(sts(2000, 0), 600))
        store.insertMeal(Meal.manual(sts(1000, 0), 300))
        val meals = store.meals().items
        assertEquals(2, meals.size)
        assertEquals(300, meals[0].kcal)
        assertEquals(600, meals[1].kcal)
        store.close()
    }

    @Test
    fun settingsRoundTrip() {
        val store = memoryStore()
        var loaded = store.loadSettings()
        assertEquals(StoreStatus.OK, loaded.status)
        assertFalse(loaded.found)

        val settings = sampleSettings()
        assertEquals(StoreStatus.OK, store.saveSettings(settings))
        loaded = store.loadSettings()
        assertEquals(StoreStatus.OK, loaded.status)
        assertTrue(loaded.found)
        val out = assertNotNull(loaded.settings)
        assertEquals(LocalDate.of(1995, 4, 10), out.profile.birthDate)
        assertEquals(Sex.MALE, out.profile.sex)
        assertEquals(180.0, out.profile.heightCm, 1e-6)
        assertEquals(ActivityLevel.MODERATE, out.profile.activity)
        assertTrue(out.profile.healthConnect)
        assertEquals(78.0, out.goal.targetWeightKg, 1e-6)
        assertEquals(-0.5, out.goal.rateKgPerWeek, 1e-6)
        assertEquals(LocalDate.of(2026, 9, 1), out.goal.targetDate)
        assertEquals(GoalBasis.RATE, out.goal.basis)
        assertEquals("secret", out.ai.apiKey)
        assertEquals("test-model", out.ai.model)
        assertEquals("https://api.openai.com/v1", out.ai.baseUrl)
        assertEquals(18 * 60, out.fast.targetMin)
        assertEquals(12 * 60, out.fast.thresholdMin)
        assertEquals(FastMode.MEAL_LOG, out.mode)
        assertEquals(Units.METRIC, out.units)
        assertFalse(out.features.fasting)
        assertTrue(out.features.weighing)
        assertFalse(out.features.calories)
        assertFalse(out.onboardingComplete)
        assertFalse(out.weekBudget.present)

        val updated = settings.copy(
            units = Units.IMPERIAL,
            fast = settings.fast.copy(targetMin = 14 * 60),
            weekBudget = settings.weekBudget.copy(
                present = true,
                weekStart = LocalDate.of(2026, 3, 2),
                dailyBudgetKcal = 2050.0,
            ),
        )
        assertEquals(StoreStatus.OK, store.saveSettings(updated))
        val out2 = assertNotNull(store.loadSettings().settings)
        assertEquals(Units.IMPERIAL, out2.units)
        assertEquals(14 * 60, out2.fast.targetMin)
        assertTrue(out2.weekBudget.present)
        assertEquals(LocalDate.of(2026, 3, 2), out2.weekBudget.weekStart)
        assertEquals(2050.0, out2.weekBudget.dailyBudgetKcal, 1e-6)
        store.close()
    }

    @Test
    fun settingsJsonShape() {
        val s = sampleSettings().copy(
            weekBudget = sampleSettings().weekBudget.copy(
                present = true,
                weekStart = LocalDate.of(2026, 3, 2),
                dailyBudgetKcal = 2050.0,
            ),
        )
        val json = settingsToJson(s)
        assertTrue(json.contains("\"version\":1"))
        assertTrue(json.contains("\"onboarding_complete\":false"))
        assertTrue(json.contains("\"birth_date\":\"1995-04-10\""))
        assertTrue(json.contains("\"sex\":\"male\""))
        assertTrue(json.contains("\"activity\":\"moderate\""))
        assertTrue(json.contains("\"basis\":\"rate\""))
        assertTrue(json.contains("\"mode\":\"meal_log\""))
        assertTrue(json.contains("\"units\":\"metric\""))
        assertTrue(json.contains("\"target_min\":1080"))
        assertTrue(json.contains("\"week_start\":\"2026-03-02\""))
        assertTrue(json.contains("\"daily_budget_kcal\":2050.0"))
        assertTrue(json.contains("\"round_calories_up\":true"))
        assertTrue(
            json.contains("\"features\":{\"fasting\":false,\"weighing\":true,\"calories\":false}"),
        )

        val parsed = assertNotNull(settingsFromJson(json))
        assertEquals(18 * 60, parsed.fast.targetMin)
        assertTrue(parsed.weekBudget.present)
        assertTrue(parsed.roundCaloriesUp)
        assertFalse(parsed.features.fasting)
        assertTrue(parsed.features.weighing)
        assertFalse(parsed.features.calories)
        assertFalse(parsed.onboardingComplete)
        val exact = assertNotNull(settingsFromJson("{\"round_calories_up\":false}"))
        assertFalse(exact.roundCaloriesUp)
        val defaults = assertNotNull(settingsFromJson("{}"))
        assertEquals(FastMode.MEAL_LOG, defaults.mode)
        assertEquals(175.0, defaults.profile.heightCm, 1e-6)
        assertTrue(defaults.roundCaloriesUp)
        assertTrue(defaults.features.fasting)
        assertTrue(defaults.features.weighing)
        assertTrue(defaults.features.calories)
        assertTrue(defaults.onboardingComplete)
        val legacy = assertNotNull(
            settingsFromJson("{\"version\":1,\"round_calories_up\":false}"),
        )
        assertTrue(legacy.features.fasting)
        assertTrue(legacy.features.weighing)
        assertTrue(legacy.features.calories)
        assertTrue(legacy.onboardingComplete)
        assertFalse(
            assertNotNull(settingsFromJson("{\"onboarding_complete\":false}")).onboardingComplete,
        )
        val partial = assertNotNull(
            settingsFromJson("{\"features\":{\"fasting\":false}}"),
        )
        assertFalse(partial.features.fasting)
        assertTrue(partial.features.weighing)
        assertTrue(partial.features.calories)
        val allOff = assertNotNull(
            settingsFromJson(
                "{\"features\":{\"fasting\":false,\"weighing\":false,\"calories\":false}}",
            ),
        )
        assertFalse(allOff.features.fasting)
        assertFalse(allOff.features.weighing)
        assertFalse(allOff.features.calories)
        assertNotNull(settingsFromJson("{\"profile\":{\"height_cm\":180.0}}"))
        assertNull(settingsFromJson("{\"version\":2}"))
        assertNull(settingsFromJson("{\"version\":\"1\"}"))
        assertNull(settingsFromJson("not json"))
        assertNull(settingsFromJson("[]"))
    }

    @Test
    fun clearDataScopes() {
        val store = memoryStore()
        store.saveSettings(sampleSettings())
        store.insertMeal(sampleMeal())
        store.insertWeight(sampleWeight())
        store.insertFast(sampleFast())
        store.insertMood(sampleMood())

        assertEquals(StoreStatus.OK, store.clearData(includeSettings = false))
        assertTrue(store.meals().items.isEmpty())
        assertTrue(store.weights().items.isEmpty())
        assertTrue(store.fasts().items.isEmpty())
        assertTrue(store.moods().items.isEmpty())
        val kept = store.loadSettings()
        assertEquals(StoreStatus.OK, kept.status)
        assertTrue(kept.found)
        assertEquals(18 * 60, kept.settings!!.fast.targetMin)

        store.insertMeal(sampleMeal())
        assertEquals(StoreStatus.OK, store.clearData(includeSettings = true))
        assertTrue(store.meals().items.isEmpty())
        val gone = store.loadSettings()
        assertEquals(StoreStatus.OK, gone.status)
        assertFalse(gone.found)
        assertNull(gone.settings)
        store.close()
    }

    @Test
    fun openFailureFallsBackVolatile() {
        val store = Store.open("/proc/nonexistent-homeostasis/homeostasis.db", JdbcSqlDriverFactory)
        assertTrue(store.isVolatile)
        assertEquals(StoreStatus.OK, store.insertMeal(sampleMeal()).status)
        assertEquals(1, store.meals().items.size)
        store.close()
    }

    @Test
    fun dataDirResolution() {
        assertEquals("/tmp/xdg/homeostasis", resolveDataDir("/tmp/xdg", "/home/u"))
        assertEquals("/home/u/.local/share/homeostasis", resolveDataDir(null, "/home/u"))
        assertEquals("homeostasis-data", resolveDataDir("", null))
    }

    @Test
    fun upgradesExistingCShapedDatabase() {
        val dir = Files.createTempDirectory("homeostasis-cdb-")
        val path = dir.resolve("homeostasis.db").toString()
        val raw = JdbcSqlDriverFactory.open(path)!!
        raw.exec(
            "CREATE TABLE schema_version (id INTEGER PRIMARY KEY CHECK (id = 1), version INTEGER NOT NULL);" +
                "CREATE TABLE meals (id INTEGER PRIMARY KEY AUTOINCREMENT, at_epoch_ms INTEGER NOT NULL, at_offset_min INTEGER NOT NULL, description TEXT, kcal INTEGER NOT NULL, protein_g REAL NOT NULL DEFAULT 0, carbs_g REAL NOT NULL DEFAULT 0, fat_g REAL NOT NULL DEFAULT 0, fiber_g REAL NOT NULL DEFAULT 0, sugar_g REAL, source TEXT NOT NULL);" +
                "CREATE INDEX idx_meals_at ON meals(at_epoch_ms);" +
                "CREATE TABLE weights (id INTEGER PRIMARY KEY AUTOINCREMENT, at_epoch_ms INTEGER NOT NULL, at_offset_min INTEGER NOT NULL, kg REAL NOT NULL);" +
                "CREATE INDEX idx_weights_at ON weights(at_epoch_ms);" +
                "CREATE TABLE fasts (id INTEGER PRIMARY KEY AUTOINCREMENT, start_epoch_ms INTEGER NOT NULL, start_offset_min INTEGER NOT NULL, end_epoch_ms INTEGER, end_offset_min INTEGER, target_min INTEGER NOT NULL, origin TEXT NOT NULL, notes TEXT, mood TEXT);" +
                "CREATE INDEX idx_fasts_start ON fasts(start_epoch_ms);" +
                "CREATE TABLE moods (id INTEGER PRIMARY KEY AUTOINCREMENT, at_epoch_ms INTEGER NOT NULL, at_offset_min INTEGER NOT NULL, emotion INTEGER NOT NULL, note TEXT);" +
                "CREATE INDEX idx_moods_at ON moods(at_epoch_ms);" +
                "CREATE TABLE settings (id INTEGER PRIMARY KEY CHECK (id = 1), json TEXT NOT NULL);" +
                "INSERT INTO schema_version (id, version) VALUES (1, 1);",
        )
        raw.update(
            "INSERT INTO meals (id, at_epoch_ms, at_offset_min, description, kcal, protein_g, carbs_g, fat_g, fiber_g, sugar_g, source) VALUES (7, 1770000000000, 180, 'legacy meal', 650, 20.0, 50.0, 10.0, 5.0, NULL, 'manual')",
        )
        raw.update(
            "INSERT INTO weights (id, at_epoch_ms, at_offset_min, kg) VALUES (3, 1770050000000, -300, 82.5)",
        )
        raw.update(
            "INSERT INTO fasts (id, start_epoch_ms, start_offset_min, end_epoch_ms, end_offset_min, target_min, origin, notes, mood) VALUES (4, 1770000000000, 180, 1770057600000, 180, 960, 'zero', 'imported', NULL)",
        )
        raw.update(
            "INSERT INTO moods (id, at_epoch_ms, at_offset_min, emotion, note) VALUES (2, 1770020000000, 180, 4, 'ok')",
        )
        raw.update(
            "INSERT INTO settings (id, json) VALUES (1, ?1)",
            listOf(settingsToJson(sampleSettings())),
        )
        raw.close()

        val store = Store.open(path, JdbcSqlDriverFactory)
        assertFalse(store.isVolatile)
        val meals = store.meals().items
        assertEquals(1, meals.size)
        assertEquals(7L, meals[0].id)
        assertEquals("legacy meal", meals[0].description)
        assertEquals(650, meals[0].kcal)
        assertEquals(3L, store.weights().items[0].id)
        assertEquals(4L, store.fasts().items[0].id)
        assertEquals(FastOrigin.ZERO, store.fasts().items[0].origin)
        assertEquals(4, store.moods().items[0].emotion)
        val loaded = store.loadSettings()
        assertTrue(loaded.found)
        assertEquals("test-model", loaded.settings!!.ai.model)

        val added = store.insertMeal(sampleMeal())
        assertEquals(StoreStatus.OK, added.status)
        assertEquals(2, store.meals().items.size)
        store.close()
        dir.toFile().deleteRecursively()
    }
}
