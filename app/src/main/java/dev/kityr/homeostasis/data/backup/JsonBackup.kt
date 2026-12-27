package dev.kityr.homeostasis.data.backup

import dev.kityr.homeostasis.data.settings.settingsFromJson
import dev.kityr.homeostasis.data.settings.settingsToJson
import dev.kityr.homeostasis.domain.format.cRound
import dev.kityr.homeostasis.domain.model.BACKUP_FORMAT
import dev.kityr.homeostasis.domain.model.BACKUP_VERSION
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastOrigin
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.MealSource
import dev.kityr.homeostasis.domain.model.MoodEntry
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.Timestamp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class BackupData(
    val hasSettings: Boolean = false,
    val settings: Settings? = null,
    val meals: List<Meal> = emptyList(),
    val weights: List<WeightEntry> = emptyList(),
    val fasts: List<Fast> = emptyList(),
    val moods: List<MoodEntry> = emptyList(),
)

enum class BackupStatus { OK, ERR_JSON, ERR_FORMAT, ERR_VERSION }

data class BackupParseResult(val status: BackupStatus, val data: BackupData = BackupData())

private val prettyJson = Json {
    prettyPrint = true
}

private val plainJson = Json {
    ignoreUnknownKeys = true
}

private fun timestampJson(ts: Timestamp): JsonObject = buildJsonObject {
    put("epoch_ms", ts.epochMs)
    put("offset_min", ts.offsetMin)
}

fun backupToJson(backup: BackupData): String {
    val root = buildJsonObject {
        put("format", BACKUP_FORMAT)
        put("version", BACKUP_VERSION)
        if (backup.hasSettings && backup.settings != null) {
            put(
                "settings",
                plainJson.parseToJsonElement(settingsToJson(backup.settings)) as JsonObject,
            )
        } else {
            put("settings", JsonNull)
        }
        put(
            "meals",
            buildJsonArray {
                for (meal in backup.meals) {
                    add(
                        buildJsonObject {
                            put("id", meal.id)
                            put("at", timestampJson(meal.at))
                            if (meal.description != null) put("description", meal.description)
                            else put("description", JsonNull)
                            put("kcal", meal.kcal.toLong())
                            put("protein_g", meal.proteinG)
                            put("carbs_g", meal.carbsG)
                            put("fat_g", meal.fatG)
                            put("fiber_g", meal.fiberG)
                            if (meal.sugarG != null) put("sugar_g", meal.sugarG)
                            else put("sugar_g", JsonNull)
                            put(
                                "source",
                                if (meal.source == MealSource.AI) "ai" else "manual",
                            )
                        },
                    )
                }
            },
        )
        put(
            "weights",
            buildJsonArray {
                for (weight in backup.weights) {
                    add(
                        buildJsonObject {
                            put("id", weight.id)
                            put("at", timestampJson(weight.at))
                            put("kg", weight.kg)
                        },
                    )
                }
            },
        )
        put(
            "fasts",
            buildJsonArray {
                for (fast in backup.fasts) {
                    add(
                        buildJsonObject {
                            put("id", fast.id)
                            put("start", timestampJson(fast.start))
                            if (fast.end != null) put("end", timestampJson(fast.end))
                            else put("end", JsonNull)
                            put("target_min", fast.targetMin.toLong())
                            val origin = when (fast.origin) {
                                FastOrigin.ZERO -> "zero"
                                FastOrigin.DERIVED -> "derived"
                                FastOrigin.MANUAL -> "manual"
                            }
                            put("origin", origin)
                            if (fast.notes != null) put("notes", fast.notes)
                            else put("notes", JsonNull)
                            if (fast.mood != null) put("mood", fast.mood)
                            else put("mood", JsonNull)
                        },
                    )
                }
            },
        )
        put(
            "moods",
            buildJsonArray {
                for (mood in backup.moods) {
                    add(
                        buildJsonObject {
                            put("id", mood.id)
                            put("at", timestampJson(mood.at))
                            put("emotion", mood.emotion)
                            if (mood.note != null) put("note", mood.note)
                            else put("note", JsonNull)
                        },
                    )
                }
            },
        )
    }
    return prettyJson.encodeToString(JsonObject.serializer(), root)
}

private fun isIntegerPrimitive(value: JsonElement?): Boolean {
    if (value !is JsonPrimitive || value.isString || value is JsonNull) return false
    return value.longOrNull != null
}

private fun readInt(value: JsonElement?): Long? {
    if (value !is JsonPrimitive || value.isString || value is JsonNull) return null
    return value.longOrNull
}

private fun readReal(value: JsonElement?): Double? {
    if (value !is JsonPrimitive || value.isString || value is JsonNull) return null
    val number = value.doubleOrNull ?: return null
    return if (number.isFinite()) number else null
}

private fun readStringOrNull(obj: JsonObject, key: String): Pair<Boolean, String?> {
    val value = obj[key]
    if (value == null || value is JsonNull) return true to null
    if (value is JsonPrimitive && value.isString) return true to value.content
    return false to null
}

private fun readTimestamp(value: JsonElement?): Timestamp? {
    if (value !is JsonObject) return null
    val ms = readInt(value["epoch_ms"]) ?: return null
    val offset = readInt(value["offset_min"]) ?: return null
    return Timestamp(ms, offset.toInt())
}

private fun truncate(text: String, maxChars: Int): String =
    if (text.length <= maxChars) text else text.substring(0, maxChars)

fun backupFromJson(text: String?): BackupParseResult {
    if (text == null) return BackupParseResult(BackupStatus.ERR_JSON)
    val root = try {
        plainJson.parseToJsonElement(text)
    } catch (_: Exception) {
        return BackupParseResult(BackupStatus.ERR_JSON)
    }
    if (root !is JsonObject) return BackupParseResult(BackupStatus.ERR_JSON)

    val formatElement = root["format"]
    if (formatElement !is JsonPrimitive || !formatElement.isString ||
        formatElement.content != BACKUP_FORMAT
    ) {
        return BackupParseResult(BackupStatus.ERR_FORMAT)
    }
    val version = readInt(root["version"]) ?: return BackupParseResult(BackupStatus.ERR_JSON)
    if (version > BACKUP_VERSION || version < 1) {
        return BackupParseResult(BackupStatus.ERR_VERSION)
    }

    var hasSettings = false
    var settings: Settings? = null
    val settingsElement = root["settings"]
    if (settingsElement is JsonObject) {
        val parsed = settingsFromJson(settingsElement.toString())
            ?: return BackupParseResult(BackupStatus.ERR_JSON)
        hasSettings = true
        settings = parsed
    }

    val meals = ArrayList<Meal>()
    val mealsElement = root["meals"]
    if (mealsElement is JsonArray) {
        for (element in mealsElement) {
            if (element !is JsonObject) return BackupParseResult(BackupStatus.ERR_JSON)
            val id = readInt(element["id"]) ?: 0L
            val at = readTimestamp(element["at"])
                ?: return BackupParseResult(BackupStatus.ERR_JSON)
            val descriptionPair = readStringOrNull(element, "description")
            if (!descriptionPair.first) return BackupParseResult(BackupStatus.ERR_JSON)
            val kcal = readInt(element["kcal"])
                ?: return BackupParseResult(BackupStatus.ERR_JSON)
            val protein = readReal(element["protein_g"]) ?: 0.0
            val carbs = readReal(element["carbs_g"]) ?: 0.0
            val fat = readReal(element["fat_g"]) ?: 0.0
            val fiber = readReal(element["fiber_g"]) ?: 0.0
            val sugar = readReal(element["sugar_g"])
            val source = (element["source"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            meals.add(
                Meal(
                    id = id,
                    at = at,
                    description = descriptionPair.second?.let { truncate(it, 200) },
                    kcal = kcal.toInt(),
                    proteinG = protein,
                    carbsG = carbs,
                    fatG = fat,
                    fiberG = fiber,
                    sugarG = sugar,
                    source = if (source == "ai") MealSource.AI else MealSource.MANUAL,
                ),
            )
        }
    }

    val weights = ArrayList<WeightEntry>()
    val weightsElement = root["weights"]
    if (weightsElement is JsonArray) {
        for (element in weightsElement) {
            if (element !is JsonObject) return BackupParseResult(BackupStatus.ERR_JSON)
            val id = readInt(element["id"]) ?: 0L
            val at = readTimestamp(element["at"])
                ?: return BackupParseResult(BackupStatus.ERR_JSON)
            val kg = readReal(element["kg"])
                ?: return BackupParseResult(BackupStatus.ERR_JSON)
            weights.add(WeightEntry(id = id, at = at, kg = kg))
        }
    }

    val fasts = ArrayList<Fast>()
    val fastsElement = root["fasts"]
    if (fastsElement is JsonArray) {
        for (element in fastsElement) {
            if (element !is JsonObject) return BackupParseResult(BackupStatus.ERR_JSON)
            val id = readInt(element["id"]) ?: 0L
            val start = readTimestamp(element["start"])
                ?: return BackupParseResult(BackupStatus.ERR_JSON)
            val notesPair = readStringOrNull(element, "notes")
            if (!notesPair.first) return BackupParseResult(BackupStatus.ERR_JSON)
            val moodPair = readStringOrNull(element, "mood")
            if (!moodPair.first) return BackupParseResult(BackupStatus.ERR_JSON)
            val endElement = element["end"]
            val end = if (endElement == null || endElement is JsonNull) {
                null
            } else {
                readTimestamp(endElement) ?: return BackupParseResult(BackupStatus.ERR_JSON)
            }
            val targetMin = readInt(element["target_min"])
                ?: return BackupParseResult(BackupStatus.ERR_JSON)
            val origin = (element["origin"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val parsedOrigin = when (origin) {
                "zero" -> FastOrigin.ZERO
                "derived" -> FastOrigin.DERIVED
                else -> FastOrigin.MANUAL
            }
            fasts.add(
                Fast(
                    id = id,
                    start = start,
                    end = end,
                    targetMin = targetMin.toInt(),
                    origin = parsedOrigin,
                    notes = notesPair.second?.let { truncate(it, 1024) },
                    mood = moodPair.second?.let { truncate(it, 256) },
                ),
            )
        }
    }

    val moods = ArrayList<MoodEntry>()
    val moodsElement = root["moods"]
    if (moodsElement is JsonArray) {
        for (element in moodsElement) {
            if (element !is JsonObject) return BackupParseResult(BackupStatus.ERR_JSON)
            val id = readInt(element["id"]) ?: 0L
            val at = readTimestamp(element["at"])
                ?: return BackupParseResult(BackupStatus.ERR_JSON)
            val notePair = readStringOrNull(element, "note")
            if (!notePair.first) return BackupParseResult(BackupStatus.ERR_JSON)
            val emotion = readInt(element["emotion"])
                ?: return BackupParseResult(BackupStatus.ERR_JSON)
            moods.add(
                MoodEntry(
                    id = id,
                    at = at,
                    emotion = emotion.toInt(),
                    note = notePair.second?.let { truncate(it, 1024) },
                ),
            )
        }
    }

    return BackupParseResult(
        BackupStatus.OK,
        BackupData(
            hasSettings = hasSettings,
            settings = settings,
            meals = meals,
            weights = weights,
            fasts = fasts,
            moods = moods,
        ),
    )
}

object BackupDedupe {
    fun mealDup(a: Meal, b: Meal): Boolean {
        if (a.at.epochMs != b.at.epochMs) return false
        if (a.kcal != b.kcal) return false
        if (a.description != b.description) return false
        if (cRound(a.proteinG * 1000.0) != cRound(b.proteinG * 1000.0) ||
            cRound(a.carbsG * 1000.0) != cRound(b.carbsG * 1000.0) ||
            cRound(a.fatG * 1000.0) != cRound(b.fatG * 1000.0) ||
            cRound(a.fiberG * 1000.0) != cRound(b.fiberG * 1000.0)
        ) {
            return false
        }
        if ((a.sugarG == null) != (b.sugarG == null)) return false
        if (a.sugarG != null && cRound(a.sugarG * 1000.0) != cRound(b.sugarG!! * 1000.0)) {
            return false
        }
        return (a.source == MealSource.AI) == (b.source == MealSource.AI)
    }

    fun weightDup(a: WeightEntry, b: WeightEntry): Boolean {
        if (a.at.localDay != b.at.localDay) return false
        return cRound(a.kg * 100.0) == cRound(b.kg * 100.0)
    }

    fun fastDup(a: Fast, b: Fast): Boolean {
        if (a.start.epochMs != b.start.epochMs) return false
        if ((a.end == null) != (b.end == null)) return false
        if (a.end != null && a.end.epochMs != b.end!!.epochMs) return false
        return a.targetMin == b.targetMin
    }

    fun moodDup(a: MoodEntry, b: MoodEntry): Boolean {
        if (a.at.epochMs != b.at.epochMs) return false
        if (a.emotion != b.emotion) return false
        return (a.note ?: "") == (b.note ?: "")
    }
}

@Suppress("unused")
private fun unusedIntegerCheck(value: JsonElement?): Boolean = isIntegerPrimitive(value)
