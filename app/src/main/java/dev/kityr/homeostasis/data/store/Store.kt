package dev.kityr.homeostasis.data.store

import dev.kityr.homeostasis.data.backup.BackupDedupe
import dev.kityr.homeostasis.data.backup.BackupStatus
import dev.kityr.homeostasis.data.backup.backupFromJson
import dev.kityr.homeostasis.data.backup.backupToJson
import dev.kityr.homeostasis.data.settings.settingsFromJson
import dev.kityr.homeostasis.data.settings.settingsToJson
import dev.kityr.homeostasis.data.zero.ZeroData
import dev.kityr.homeostasis.data.zero.ZeroMergeSummary
import dev.kityr.homeostasis.data.zero.zeroDataMerge
import dev.kityr.homeostasis.data.zero.zeroExportZip
import dev.kityr.homeostasis.domain.model.ActivityLevel
import dev.kityr.homeostasis.domain.model.AiSettings
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastMode
import dev.kityr.homeostasis.domain.model.FastOrigin
import dev.kityr.homeostasis.domain.model.FastSettings
import dev.kityr.homeostasis.domain.model.Goal
import dev.kityr.homeostasis.domain.model.GoalBasis
import dev.kityr.homeostasis.domain.model.HealthSettings
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.MealSource
import dev.kityr.homeostasis.domain.model.MoodEntry
import dev.kityr.homeostasis.domain.model.Profile
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.Sex
import dev.kityr.homeostasis.domain.model.WeekBudget
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import java.io.File

const val SCHEMA_VERSION = 1L

enum class StoreStatus {
    OK,
    ERR_SQLITE,
    ERR_JSON,
    ERR_NOT_FOUND,
    ERR_INVALID,
    ERR_IO,
    ERR_NO_MEMORY,
}

data class InsertResult(val status: StoreStatus, val id: Long = 0)

data class ListResult<T>(val status: StoreStatus, val items: List<T> = emptyList())

data class BackupSummary(
    var mealsAdded: Int = 0,
    var weightsAdded: Int = 0,
    var fastsAdded: Int = 0,
    var moodsAdded: Int = 0,
    var duplicatesSkipped: Int = 0,
)

data class BackupImportResult(
    val status: StoreStatus,
    val summary: BackupSummary = BackupSummary(),
)

data class StoreZeroImportResult(
    val status: StoreStatus,
    val summary: ZeroMergeSummary = ZeroMergeSummary(),
)

data class StoreZeroExportResult(
    val status: StoreStatus,
    val bytes: ByteArray? = null,
    val error: String = "",
)

data class SettingsResult(
    val status: StoreStatus,
    val found: Boolean,
    val settings: Settings? = null,
)

private const val MIGRATION_1 =
    "CREATE TABLE IF NOT EXISTS schema_version (id INTEGER PRIMARY KEY CHECK (id = 1), version INTEGER NOT NULL);" +
        "CREATE TABLE IF NOT EXISTS meals (id INTEGER PRIMARY KEY AUTOINCREMENT, at_epoch_ms INTEGER NOT NULL, at_offset_min INTEGER NOT NULL, description TEXT, kcal INTEGER NOT NULL, protein_g REAL NOT NULL DEFAULT 0, carbs_g REAL NOT NULL DEFAULT 0, fat_g REAL NOT NULL DEFAULT 0, fiber_g REAL NOT NULL DEFAULT 0, sugar_g REAL, source TEXT NOT NULL);" +
        "CREATE INDEX IF NOT EXISTS idx_meals_at ON meals(at_epoch_ms);" +
        "CREATE TABLE IF NOT EXISTS weights (id INTEGER PRIMARY KEY AUTOINCREMENT, at_epoch_ms INTEGER NOT NULL, at_offset_min INTEGER NOT NULL, kg REAL NOT NULL);" +
        "CREATE INDEX IF NOT EXISTS idx_weights_at ON weights(at_epoch_ms);" +
        "CREATE TABLE IF NOT EXISTS fasts (id INTEGER PRIMARY KEY AUTOINCREMENT, start_epoch_ms INTEGER NOT NULL, start_offset_min INTEGER NOT NULL, end_epoch_ms INTEGER, end_offset_min INTEGER, target_min INTEGER NOT NULL, origin TEXT NOT NULL, notes TEXT, mood TEXT);" +
        "CREATE INDEX IF NOT EXISTS idx_fasts_start ON fasts(start_epoch_ms);" +
        "CREATE TABLE IF NOT EXISTS moods (id INTEGER PRIMARY KEY AUTOINCREMENT, at_epoch_ms INTEGER NOT NULL, at_offset_min INTEGER NOT NULL, emotion INTEGER NOT NULL, note TEXT);" +
        "CREATE INDEX IF NOT EXISTS idx_moods_at ON moods(at_epoch_ms);" +
        "CREATE TABLE IF NOT EXISTS settings (id INTEGER PRIMARY KEY CHECK (id = 1), json TEXT NOT NULL);" +
        "INSERT OR IGNORE INTO schema_version (id, version) VALUES (1, 1);"

val MIGRATIONS: List<String> = listOf(MIGRATION_1)

class Store private constructor(
    private val driver: SqlDriver,
    val isVolatile: Boolean,
) : AutoCloseable {
    var lastError: String = ""
        private set

    private fun setSqliteError(context: String, error: Throwable): StoreStatus {
        lastError = "$context: ${error.message ?: "no database"}"
        return StoreStatus.ERR_SQLITE
    }

    private fun migrate(): Boolean {
        try {
            driver.exec(
                "CREATE TABLE IF NOT EXISTS schema_version (" +
                    "id INTEGER PRIMARY KEY CHECK (id = 1), version INTEGER NOT NULL);",
            )
        } catch (e: Exception) {
            lastError = "migrate: ${e.message ?: "no database"}"
            return false
        }

        var current = 0L
        try {
            driver.query("SELECT version FROM schema_version WHERE id = 1").firstOrNull()?.let {
                current = it.asLong(0)
            }
        } catch (_: Exception) {
            current = 0L
        }
        if (current > MIGRATIONS.size) {
            lastError = "database schema version $current is newer than supported"
            return false
        }
        var index = current.toInt()
        while (index < MIGRATIONS.size) {
            val version = (index + 1).toLong()
            try {
                driver.exec("BEGIN")
                driver.exec(MIGRATIONS[index])
                driver.update(
                    "INSERT INTO schema_version (id, version) VALUES (1, ?1) " +
                        "ON CONFLICT(id) DO UPDATE SET version=excluded.version",
                    listOf(version),
                )
                driver.exec("COMMIT")
            } catch (e: Exception) {
                try {
                    driver.exec("ROLLBACK")
                } catch (_: Exception) {
                }
                lastError = "migrate: ${e.message ?: "no database"}"
                return false
            }
            index++
        }
        return true
    }

    fun schemaVersion(): Pair<StoreStatus, Long> {
        return try {
            val row = driver.query("SELECT version FROM schema_version WHERE id = 1").firstOrNull()
            StoreStatus.OK to (row?.asLong(0) ?: 0L)
        } catch (e: Exception) {
            setSqliteError("schema_version", e) to 0L
        }
    }

    private fun notFound(what: String): StoreStatus {
        lastError = "$what not found"
        return StoreStatus.ERR_NOT_FOUND
    }

    private fun requireChanged(changes: Int, what: String): StoreStatus =
        if (changes == 0) notFound(what) else StoreStatus.OK

    private fun idExists(table: String, id: Long): Boolean {
        if (table !in setOf("meals", "weights", "fasts", "moods")) return false
        return try {
            driver.query("SELECT 1 FROM $table WHERE id=?1", listOf(id)).isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    // ---- meals ----

    private fun insertMealInternal(meal: Meal, preserveId: Boolean): InsertResult {
        val withId = preserveId && meal.id > 0
        val sql = if (withId) {
            "INSERT INTO meals (id, at_epoch_ms, at_offset_min, description, kcal, protein_g, " +
                "carbs_g, fat_g, fiber_g, sugar_g, source) " +
                "VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11)"
        } else {
            "INSERT INTO meals (at_epoch_ms, at_offset_min, description, kcal, protein_g, carbs_g, " +
                "fat_g, fiber_g, sugar_g, source) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)"
        }
        val args = ArrayList<Any?>()
        if (withId) args.add(meal.id)
        args.add(meal.at.epochMs)
        args.add(meal.at.offsetMin)
        args.add(meal.description)
        args.add(meal.kcal.toLong())
        args.add(meal.proteinG)
        args.add(meal.carbsG)
        args.add(meal.fatG)
        args.add(meal.fiberG)
        args.add(meal.sugarG)
        args.add(if (meal.source == MealSource.AI) "ai" else "manual")
        return try {
            val rowid = driver.insert(sql, args)
            InsertResult(StoreStatus.OK, if (withId) meal.id else rowid)
        } catch (e: Exception) {
            InsertResult(setSqliteError("insert meal", e))
        }
    }

    fun insertMeal(meal: Meal): InsertResult = insertMealInternal(meal, preserveId = false)

    fun updateMeal(meal: Meal): StoreStatus {
        val sql = "UPDATE meals SET at_epoch_ms=?1, at_offset_min=?2, description=?3, kcal=?4, " +
            "protein_g=?5, carbs_g=?6, fat_g=?7, fiber_g=?8, sugar_g=?9, source=?10 WHERE id=?11"
        val args = listOf<Any?>(
            meal.at.epochMs,
            meal.at.offsetMin,
            meal.description,
            meal.kcal.toLong(),
            meal.proteinG,
            meal.carbsG,
            meal.fatG,
            meal.fiberG,
            meal.sugarG,
            if (meal.source == MealSource.AI) "ai" else "manual",
            meal.id,
        )
        return try {
            requireChanged(driver.update(sql, args), "meal ${meal.id}")
        } catch (e: Exception) {
            setSqliteError("update meal", e)
        }
    }

    fun deleteMeal(id: Long): StoreStatus = try {
        val changes = driver.update("DELETE FROM meals WHERE id=?1", listOf(id))
        requireChanged(changes, "meal $id")
    } catch (e: Exception) {
        setSqliteError("delete meal", e)
    }

    fun meals(): ListResult<Meal> {
        val sql = "SELECT id, at_epoch_ms, at_offset_min, description, kcal, protein_g, carbs_g, " +
            "fat_g, fiber_g, sugar_g, source FROM meals ORDER BY at_epoch_ms, id"
        return try {
            val items = driver.query(sql).map { row ->
                Meal(
                    id = row.asLong(0),
                    at = Timestamp(row.asLong(1), row.asInt(2)),
                    description = truncateDbText(row.asString(3), 200),
                    kcal = row.asLong(4).toInt(),
                    proteinG = row.asDouble(5),
                    carbsG = row.asDouble(6),
                    fatG = row.asDouble(7),
                    fiberG = row.asDouble(8),
                    sugarG = if (row.isNull(9)) null else row.asDouble(9),
                    source = if (row.asString(10) == "ai") MealSource.AI else MealSource.MANUAL,
                )
            }
            ListResult(StoreStatus.OK, items)
        } catch (e: Exception) {
            ListResult(setSqliteError("list meals", e))
        }
    }

    // ---- weights ----

    private fun insertWeightInternal(entry: WeightEntry, preserveId: Boolean): InsertResult {
        val withId = preserveId && entry.id > 0
        val sql = if (withId) {
            "INSERT INTO weights (id, at_epoch_ms, at_offset_min, kg) VALUES (?1, ?2, ?3, ?4)"
        } else {
            "INSERT INTO weights (at_epoch_ms, at_offset_min, kg) VALUES (?1, ?2, ?3)"
        }
        val args = ArrayList<Any?>()
        if (withId) args.add(entry.id)
        args.add(entry.at.epochMs)
        args.add(entry.at.offsetMin)
        args.add(entry.kg)
        return try {
            val rowid = driver.insert(sql, args)
            InsertResult(StoreStatus.OK, if (withId) entry.id else rowid)
        } catch (e: Exception) {
            InsertResult(setSqliteError("insert weight", e))
        }
    }

    fun insertWeight(entry: WeightEntry): InsertResult =
        insertWeightInternal(entry, preserveId = false)

    fun updateWeight(entry: WeightEntry): StoreStatus = try {
        val changes = driver.update(
            "UPDATE weights SET at_epoch_ms=?1, at_offset_min=?2, kg=?3 WHERE id=?4",
            listOf(entry.at.epochMs, entry.at.offsetMin, entry.kg, entry.id),
        )
        requireChanged(changes, "weight ${entry.id}")
    } catch (e: Exception) {
        setSqliteError("update weight", e)
    }

    fun deleteWeight(id: Long): StoreStatus = try {
        val changes = driver.update("DELETE FROM weights WHERE id=?1", listOf(id))
        requireChanged(changes, "weight $id")
    } catch (e: Exception) {
        setSqliteError("delete weight", e)
    }

    fun weights(): ListResult<WeightEntry> {
        val sql = "SELECT id, at_epoch_ms, at_offset_min, kg FROM weights ORDER BY at_epoch_ms, id"
        return try {
            val items = driver.query(sql).map { row ->
                WeightEntry(
                    id = row.asLong(0),
                    at = Timestamp(row.asLong(1), row.asInt(2)),
                    kg = row.asDouble(3),
                )
            }
            ListResult(StoreStatus.OK, items)
        } catch (e: Exception) {
            ListResult(setSqliteError("list weights", e))
        }
    }

    // ---- fasts ----

    private fun fastOriginString(origin: FastOrigin): String = when (origin) {
        FastOrigin.ZERO -> "zero"
        FastOrigin.DERIVED -> "derived"
        FastOrigin.MANUAL -> "manual"
    }

    private fun parseFastOrigin(value: String?): FastOrigin = when (value) {
        "zero" -> FastOrigin.ZERO
        "derived" -> FastOrigin.DERIVED
        else -> FastOrigin.MANUAL
    }

    private fun insertFastInternal(fast: Fast, preserveId: Boolean): InsertResult {
        val withId = preserveId && fast.id > 0
        val sql = if (withId) {
            "INSERT INTO fasts (id, start_epoch_ms, start_offset_min, " +
                "end_epoch_ms, end_offset_min, target_min, origin, notes, mood) " +
                "VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)"
        } else {
            "INSERT INTO fasts (start_epoch_ms, start_offset_min, end_epoch_ms, " +
                "end_offset_min, target_min, origin, notes, mood) " +
                "VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8)"
        }
        val args = ArrayList<Any?>()
        if (withId) args.add(fast.id)
        args.add(fast.start.epochMs)
        args.add(fast.start.offsetMin)
        args.add(fast.end?.epochMs)
        args.add(fast.end?.offsetMin)
        args.add(fast.targetMin.toLong())
        args.add(fastOriginString(fast.origin))
        args.add(fast.notes)
        args.add(fast.mood)
        return try {
            val rowid = driver.insert(sql, args)
            InsertResult(StoreStatus.OK, if (withId) fast.id else rowid)
        } catch (e: Exception) {
            InsertResult(setSqliteError("insert fast", e))
        }
    }

    fun insertFast(fast: Fast): InsertResult = insertFastInternal(fast, preserveId = false)

    fun updateFast(fast: Fast): StoreStatus = try {
        val changes = driver.update(
            "UPDATE fasts SET start_epoch_ms=?1, start_offset_min=?2, end_epoch_ms=?3, " +
                "end_offset_min=?4, target_min=?5, origin=?6, notes=?7, mood=?8 WHERE id=?9",
            listOf(
                fast.start.epochMs,
                fast.start.offsetMin,
                fast.end?.epochMs,
                fast.end?.offsetMin,
                fast.targetMin.toLong(),
                fastOriginString(fast.origin),
                fast.notes,
                fast.mood,
                fast.id,
            ),
        )
        requireChanged(changes, "fast ${fast.id}")
    } catch (e: Exception) {
        setSqliteError("update fast", e)
    }

    fun deleteFast(id: Long): StoreStatus = try {
        val changes = driver.update("DELETE FROM fasts WHERE id=?1", listOf(id))
        requireChanged(changes, "fast $id")
    } catch (e: Exception) {
        setSqliteError("delete fast", e)
    }

    fun fasts(): ListResult<Fast> {
        val sql = "SELECT id, start_epoch_ms, start_offset_min, end_epoch_ms, end_offset_min, " +
            "target_min, origin, notes, mood FROM fasts ORDER BY start_epoch_ms, id"
        return try {
            val items = driver.query(sql).map { row ->
                val end = if (row.isNull(3)) {
                    null
                } else {
                    Timestamp(row.asLong(3), if (row.isNull(4)) 0 else row.asInt(4))
                }
                Fast(
                    id = row.asLong(0),
                    start = Timestamp(row.asLong(1), row.asInt(2)),
                    end = end,
                    targetMin = row.asLong(5).toInt(),
                    origin = parseFastOrigin(row.asString(6)),
                    notes = truncateDbText(row.asString(7), 1024),
                    mood = truncateDbText(row.asString(8), 256),
                )
            }
            ListResult(StoreStatus.OK, items)
        } catch (e: Exception) {
            ListResult(setSqliteError("list fasts", e))
        }
    }

    // ---- moods ----

    private fun insertMoodInternal(entry: MoodEntry, preserveId: Boolean): InsertResult {
        val withId = preserveId && entry.id > 0
        val sql = if (withId) {
            "INSERT INTO moods (id, at_epoch_ms, at_offset_min, emotion, note) " +
                "VALUES (?1, ?2, ?3, ?4, ?5)"
        } else {
            "INSERT INTO moods (at_epoch_ms, at_offset_min, emotion, note) VALUES (?1, ?2, ?3, ?4)"
        }
        val args = ArrayList<Any?>()
        if (withId) args.add(entry.id)
        args.add(entry.at.epochMs)
        args.add(entry.at.offsetMin)
        args.add(entry.emotion.toLong())
        args.add(entry.note)
        return try {
            val rowid = driver.insert(sql, args)
            InsertResult(StoreStatus.OK, if (withId) entry.id else rowid)
        } catch (e: Exception) {
            InsertResult(setSqliteError("insert mood", e))
        }
    }

    fun insertMood(entry: MoodEntry): InsertResult = insertMoodInternal(entry, preserveId = false)

    fun updateMood(entry: MoodEntry): StoreStatus = try {
        val changes = driver.update(
            "UPDATE moods SET at_epoch_ms=?1, at_offset_min=?2, emotion=?3, note=?4 WHERE id=?5",
            listOf(
                entry.at.epochMs,
                entry.at.offsetMin,
                entry.emotion.toLong(),
                entry.note,
                entry.id,
            ),
        )
        requireChanged(changes, "mood ${entry.id}")
    } catch (e: Exception) {
        setSqliteError("update mood", e)
    }

    fun deleteMood(id: Long): StoreStatus = try {
        val changes = driver.update("DELETE FROM moods WHERE id=?1", listOf(id))
        requireChanged(changes, "mood $id")
    } catch (e: Exception) {
        setSqliteError("delete mood", e)
    }

    fun moods(): ListResult<MoodEntry> {
        val sql = "SELECT id, at_epoch_ms, at_offset_min, emotion, note FROM moods " +
            "ORDER BY at_epoch_ms, id"
        return try {
            val items = driver.query(sql).map { row ->
                MoodEntry(
                    id = row.asLong(0),
                    at = Timestamp(row.asLong(1), row.asInt(2)),
                    emotion = row.asInt(3),
                    note = truncateDbText(row.asString(4), 1024),
                )
            }
            ListResult(StoreStatus.OK, items)
        } catch (e: Exception) {
            ListResult(setSqliteError("list moods", e))
        }
    }

    // ---- settings ----

    fun saveSettings(settings: Settings): StoreStatus {
        val json = settingsToJson(settings)
        return try {
            val changes = driver.update(
                "INSERT INTO settings (id, json) VALUES (1, ?1) " +
                    "ON CONFLICT(id) DO UPDATE SET json=excluded.json",
                listOf(json),
            )
            if (changes == 0) StoreStatus.ERR_SQLITE else StoreStatus.OK
        } catch (e: Exception) {
            setSqliteError("save settings", e)
        }
    }

    fun loadSettings(): SettingsResult {
        return try {
            val rows = driver.query("SELECT json FROM settings WHERE id = 1")
            if (rows.isEmpty()) {
                SettingsResult(StoreStatus.OK, found = false)
            } else {
                val json = rows.first().asString(0)
                val parsed = settingsFromJson(json)
                if (parsed == null) {
                    lastError = "load settings: invalid JSON"
                    SettingsResult(StoreStatus.ERR_JSON, found = false)
                } else {
                    SettingsResult(StoreStatus.OK, found = true, settings = parsed)
                }
            }
        } catch (e: Exception) {
            SettingsResult(setSqliteError("load settings", e), found = false)
        }
    }

    // ---- data lifecycle ----

    fun clearData(includeSettings: Boolean = false): StoreStatus {
        return try {
            driver.exec("BEGIN")
            if (includeSettings) {
                driver.exec(
                    "DELETE FROM meals; DELETE FROM weights; DELETE FROM fasts; " +
                        "DELETE FROM moods; DELETE FROM settings;",
                )
            } else {
                driver.exec("DELETE FROM meals; DELETE FROM weights; DELETE FROM fasts; DELETE FROM moods;")
            }
            driver.exec("COMMIT")
            StoreStatus.OK
        } catch (e: Exception) {
            try {
                driver.exec("ROLLBACK")
            } catch (_: Exception) {
            }
            setSqliteError("clear data", e)
        }
    }

    // ---- JSON backup ----

    private fun mapBackupStatus(status: BackupStatus): StoreStatus = when (status) {
        BackupStatus.OK -> StoreStatus.OK
        BackupStatus.ERR_FORMAT, BackupStatus.ERR_VERSION -> StoreStatus.ERR_INVALID
        BackupStatus.ERR_JSON -> StoreStatus.ERR_JSON
    }

    fun exportBackup(): Pair<StoreStatus, String?> {
        val loadedSettings = loadSettings()
        if (loadedSettings.status != StoreStatus.OK) return loadedSettings.status to null
        val mealsResult = meals()
        if (mealsResult.status != StoreStatus.OK) return mealsResult.status to null
        val weightsResult = weights()
        if (weightsResult.status != StoreStatus.OK) return weightsResult.status to null
        val fastsResult = fasts()
        if (fastsResult.status != StoreStatus.OK) return fastsResult.status to null
        val moodsResult = moods()
        if (moodsResult.status != StoreStatus.OK) return moodsResult.status to null
        val data = dev.kityr.homeostasis.data.backup.BackupData(
            hasSettings = loadedSettings.found,
            settings = loadedSettings.settings,
            meals = mealsResult.items,
            weights = weightsResult.items,
            fasts = fastsResult.items,
            moods = moodsResult.items,
        )
        return try {
            StoreStatus.OK to backupToJson(data)
        } catch (e: Exception) {
            setSqliteError("export backup", e)
            StoreStatus.ERR_NO_MEMORY to null
        }
    }

    fun importBackup(json: String?): BackupImportResult {
        if (json == null) return BackupImportResult(StoreStatus.ERR_INVALID)
        val parsed = backupFromJson(json)
        if (parsed.status != BackupStatus.OK) {
            return BackupImportResult(mapBackupStatus(parsed.status))
        }
        val backup = parsed.data
        val summary = BackupSummary()
        var status = StoreStatus.OK

        val meals = ArrayList<Meal>()
        val weights = ArrayList<WeightEntry>()
        val fasts = ArrayList<Fast>()
        val moods = ArrayList<MoodEntry>()

        try {
            driver.exec("BEGIN")
            val existingMeals = meals()
            val existingWeights = weights()
            val existingFasts = fasts()
            val existingMoods = moods()
            if (existingMeals.status != StoreStatus.OK || existingWeights.status != StoreStatus.OK ||
                existingFasts.status != StoreStatus.OK || existingMoods.status != StoreStatus.OK
            ) {
                status = StoreStatus.ERR_SQLITE
            } else {
                meals.addAll(existingMeals.items)
                weights.addAll(existingWeights.items)
                fasts.addAll(existingFasts.items)
                moods.addAll(existingMoods.items)

                for (incoming in backup.meals) {
                    if (status != StoreStatus.OK) break
                    if (meals.any { BackupDedupe.mealDup(it, incoming) }) {
                        summary.duplicatesSkipped++
                        continue
                    }
                    val preserve = incoming.id > 0 && !idExists("meals", incoming.id)
                    val created = insertMealInternal(incoming, preserve)
                    status = created.status
                    if (status == StoreStatus.OK) {
                        meals.add(incoming.copy(id = created.id))
                        summary.mealsAdded++
                    }
                }
                for (incoming in backup.weights) {
                    if (status != StoreStatus.OK) break
                    if (weights.any { BackupDedupe.weightDup(it, incoming) }) {
                        summary.duplicatesSkipped++
                        continue
                    }
                    val preserve = incoming.id > 0 && !idExists("weights", incoming.id)
                    val created = insertWeightInternal(incoming, preserve)
                    status = created.status
                    if (status == StoreStatus.OK) {
                        weights.add(incoming.copy(id = created.id))
                        summary.weightsAdded++
                    }
                }
                for (incoming in backup.fasts) {
                    if (status != StoreStatus.OK) break
                    if (fasts.any { BackupDedupe.fastDup(it, incoming) }) {
                        summary.duplicatesSkipped++
                        continue
                    }
                    val preserve = incoming.id > 0 && !idExists("fasts", incoming.id)
                    val created = insertFastInternal(incoming, preserve)
                    status = created.status
                    if (status == StoreStatus.OK) {
                        fasts.add(incoming.copy(id = created.id))
                        summary.fastsAdded++
                    }
                }
                for (incoming in backup.moods) {
                    if (status != StoreStatus.OK) break
                    if (moods.any { BackupDedupe.moodDup(it, incoming) }) {
                        summary.duplicatesSkipped++
                        continue
                    }
                    val preserve = incoming.id > 0 && !idExists("moods", incoming.id)
                    val created = insertMoodInternal(incoming, preserve)
                    status = created.status
                    if (status == StoreStatus.OK) {
                        moods.add(incoming.copy(id = created.id))
                        summary.moodsAdded++
                    }
                }
                if (status == StoreStatus.OK && backup.hasSettings && backup.settings != null) {
                    status = saveSettings(backup.settings)
                }
            }
            if (status == StoreStatus.OK) {
                driver.exec("COMMIT")
            } else {
                try {
                    driver.exec("ROLLBACK")
                } catch (_: Exception) {
                }
            }
        } catch (e: Exception) {
            status = setSqliteError("import backup", e)
            try {
                driver.exec("ROLLBACK")
            } catch (_: Exception) {
            }
        }
        return BackupImportResult(status, if (status == StoreStatus.OK) summary else BackupSummary())
    }

    fun restoreBackup(json: String?): BackupImportResult {
        if (json == null) return BackupImportResult(StoreStatus.ERR_INVALID)
        val parsed = backupFromJson(json)
        if (parsed.status != BackupStatus.OK) {
            return BackupImportResult(mapBackupStatus(parsed.status))
        }
        val backup = parsed.data
        val summary = BackupSummary()
        var status = StoreStatus.OK
        try {
            driver.exec("BEGIN")
            driver.exec(
                "DELETE FROM meals; DELETE FROM weights; DELETE FROM fasts; " +
                    "DELETE FROM moods; DELETE FROM settings;",
            )
            if (backup.hasSettings && backup.settings != null) {
                status = saveSettings(backup.settings)
            }
            for (meal in backup.meals) {
                if (status != StoreStatus.OK) break
                status = insertMealInternal(meal, preserveId = true).status
                if (status == StoreStatus.OK) summary.mealsAdded++
            }
            for (weight in backup.weights) {
                if (status != StoreStatus.OK) break
                status = insertWeightInternal(weight, preserveId = true).status
                if (status == StoreStatus.OK) summary.weightsAdded++
            }
            for (fast in backup.fasts) {
                if (status != StoreStatus.OK) break
                status = insertFastInternal(fast, preserveId = true).status
                if (status == StoreStatus.OK) summary.fastsAdded++
            }
            for (mood in backup.moods) {
                if (status != StoreStatus.OK) break
                status = insertMoodInternal(mood, preserveId = true).status
                if (status == StoreStatus.OK) summary.moodsAdded++
            }
            if (status == StoreStatus.OK) {
                driver.exec("COMMIT")
            } else {
                try {
                    driver.exec("ROLLBACK")
                } catch (_: Exception) {
                }
            }
        } catch (e: Exception) {
            status = setSqliteError("restore backup", e)
            try {
                driver.exec("ROLLBACK")
            } catch (_: Exception) {
            }
        }
        return BackupImportResult(status, if (status == StoreStatus.OK) summary else BackupSummary())
    }

    // ---- Zero interchange ----

    fun exportZero(): StoreZeroExportResult {
        val fastsResult = fasts()
        if (fastsResult.status != StoreStatus.OK) {
            return StoreZeroExportResult(fastsResult.status, error = lastError)
        }
        val weightsResult = weights()
        if (weightsResult.status != StoreStatus.OK) {
            return StoreZeroExportResult(weightsResult.status, error = lastError)
        }
        val moodsResult = moods()
        if (moodsResult.status != StoreStatus.OK) {
            return StoreZeroExportResult(moodsResult.status, error = lastError)
        }
        val data = ZeroData(
            fasts = fastsResult.items.toMutableList(),
            weights = weightsResult.items.toMutableList(),
            moods = moodsResult.items.toMutableList(),
        )
        val exported = zeroExportZip(data)
        if (exported.status != dev.kityr.homeostasis.data.zero.ZeroStatus.OK) {
            lastError = "zero export failed"
            return StoreZeroExportResult(StoreStatus.ERR_IO, error = exported.error)
        }
        return StoreZeroExportResult(StoreStatus.OK, bytes = exported.bytes)
    }

    fun importZero(incoming: ZeroData): StoreZeroImportResult {
        val fastsResult = fasts()
        if (fastsResult.status != StoreStatus.OK) {
            return StoreZeroImportResult(fastsResult.status)
        }
        val weightsResult = weights()
        if (weightsResult.status != StoreStatus.OK) {
            return StoreZeroImportResult(weightsResult.status)
        }
        val moodsResult = moods()
        if (moodsResult.status != StoreStatus.OK) {
            return StoreZeroImportResult(moodsResult.status)
        }
        val existing = ZeroData(
            fasts = fastsResult.items.toMutableList(),
            weights = weightsResult.items.toMutableList(),
            moods = moodsResult.items.toMutableList(),
        )
        val fastStart = existing.fasts.size
        val weightStart = existing.weights.size
        val moodStart = existing.moods.size
        val summary = zeroDataMerge(existing, incoming)

        var status = StoreStatus.OK
        try {
            driver.exec("BEGIN")
            var i = fastStart
            while (i < existing.fasts.size) {
                status = insertFastInternal(existing.fasts[i], preserveId = false).status
                if (status != StoreStatus.OK) break
                i++
            }
            i = weightStart
            while (status == StoreStatus.OK && i < existing.weights.size) {
                status = insertWeightInternal(existing.weights[i], preserveId = false).status
                i++
            }
            i = moodStart
            while (status == StoreStatus.OK && i < existing.moods.size) {
                status = insertMoodInternal(existing.moods[i], preserveId = false).status
                i++
            }
            if (status == StoreStatus.OK) {
                driver.exec("COMMIT")
            } else {
                try {
                    driver.exec("ROLLBACK")
                } catch (_: Exception) {
                }
            }
        } catch (e: Exception) {
            status = setSqliteError("import zero", e)
            try {
                driver.exec("ROLLBACK")
            } catch (_: Exception) {
            }
        }
        return StoreZeroImportResult(
            status,
            if (status == StoreStatus.OK) summary else ZeroMergeSummary(),
        )
    }

    fun saveSettingsForBackup(settings: Settings): StoreStatus = saveSettings(settings)

    fun rawDbHandle(): SqlDriver = driver

    override fun close() {
        driver.close()
    }

    companion object {
        fun open(
            path: String?,
            factory: SqlDriverFactory = AndroidSqlDriverFactory,
        ): Store {
            var openError = ""
            if (!path.isNullOrEmpty()) {
                try {
                    val parent = File(path).parentFile
                    if (parent != null) parent.mkdirs()
                    val driver = factory.open(path)
                    if (driver == null) {
                        openError = "open: out of memory"
                    } else {
                        val store = Store(driver, isVolatile = false)
                        if (store.migrate()) return store
                        openError = store.lastError
                        driver.close()
                    }
                } catch (e: Exception) {
                    openError = "open: ${e.message ?: "out of memory"}"
                }
            } else {
                openError = "open: empty database path"
            }

            System.err.println(
                "homeostasis: storage open failed (${openError.ifEmpty { "unknown error" }}); " +
                    "using volatile in-memory store",
            )
            val memory = factory.openMemory()
                ?: throw IllegalStateException("unable to open in-memory database")
            val fallback = Store(memory, isVolatile = true)
            fallback.lastError = openError
            if (!fallback.migrate()) {
                memory.close()
                throw IllegalStateException(fallback.lastError)
            }
            return fallback
        }

        fun openInMemory(factory: SqlDriverFactory = AndroidSqlDriverFactory): Store {
            val driver = factory.openMemory()
                ?: throw IllegalStateException("unable to open in-memory database")
            val store = Store(driver, isVolatile = false)
            if (!store.migrate()) {
                driver.close()
                throw IllegalStateException(store.lastError)
            }
            return store
        }
    }
}

fun resolveDataDir(xdgDataHome: String?, home: String?): String = when {
    !xdgDataHome.isNullOrEmpty() -> "$xdgDataHome/homeostasis"
    !home.isNullOrEmpty() -> "$home/.local/share/homeostasis"
    else -> "homeostasis-data"
}

fun storeDataDir(env: (String) -> String? = { System.getenv(it) }): String {
    val override = env("HOMEOSTASIS_DATA_DIR")
    if (!override.isNullOrEmpty()) return override
    return resolveDataDir(env("XDG_DATA_HOME"), env("HOME"))
}

fun storeDatabasePath(env: (String) -> String? = { System.getenv(it) }): String =
    "${storeDataDir(env)}/homeostasis.db"
