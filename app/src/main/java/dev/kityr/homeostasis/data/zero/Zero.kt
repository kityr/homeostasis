package dev.kityr.homeostasis.data.zero

import dev.kityr.homeostasis.domain.format.cRound
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastOrigin
import dev.kityr.homeostasis.domain.model.MoodEntry
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.MS_PER_DAY
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.time.tzOffsetMinForZone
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
import java.util.Locale

private const val ZERO_DEFAULT_TARGET_MIN = 16 * 60

enum class ZeroStatus {
    OK,
    ERR_ZIP,
    ERR_IO,
    ERR_JSON,
    ERR_PASSWORD_REQUIRED,
    ERR_BAD_PASSWORD,
    ERR_INVALID,
}

data class ZeroData(
    val fasts: MutableList<Fast> = mutableListOf(),
    val weights: MutableList<WeightEntry> = mutableListOf(),
    val moods: MutableList<MoodEntry> = mutableListOf(),
)

data class ZeroMergeSummary(
    var fastsAdded: Int = 0,
    var weightsAdded: Int = 0,
    var moodsAdded: Int = 0,
    var duplicatesSkipped: Int = 0,
)

data class ZeroImportResult(
    val status: ZeroStatus,
    val data: ZeroData = ZeroData(),
    val error: String = "",
)

data class ZeroExportResult(
    val status: ZeroStatus,
    val bytes: ByteArray? = null,
    val error: String = "",
)

private val zeroJson = Json {
    ignoreUnknownKeys = true
}

// ---- ISO-8601 timestamps ----

private fun parseDigits(text: String): Long? {
    if (text.isEmpty()) return null
    var value = 0L
    for (ch in text) {
        if (ch !in '0'..'9') return null
        value = value * 10 + (ch - '0')
        if (value > 100_000_000L) return null
    }
    return value
}

fun zeroParseIsoMs(input: String?): Long? {
    if (input == null) return null
    val text = input.trim()
    val tSep = text.indexOfFirst { it == 'T' || it == 't' }
    if (tSep < 0) return null
    val date = LocalDate.parse(text.substring(0, tSep)) ?: return null

    val timePart = text.substring(tSep + 1)
    if (timePart.isEmpty()) return null
    val bodyEnd: Int
    var offsetSeconds = 0L
    if (timePart.last() == 'Z' || timePart.last() == 'z') {
        bodyEnd = timePart.length - 1
    } else {
        var zoneStart = -1
        for (i in timePart.length - 1 downTo 0) {
            if (timePart[i] == '+' || timePart[i] == '-') {
                zoneStart = i
                break
            }
        }
        if (zoneStart < 0) return null
        bodyEnd = zoneStart
        val sign = if (timePart[zoneStart] == '-') -1L else 1L
        val zone = timePart.substring(zoneStart + 1)
        val colon = zone.indexOf(':')
        val zh: Long
        val zm: Long
        if (colon >= 0) {
            zh = parseDigits(zone.substring(0, colon)) ?: return null
            zm = parseDigits(zone.substring(colon + 1)) ?: return null
        } else if (zone.length == 4) {
            zh = parseDigits(zone.substring(0, 2)) ?: return null
            zm = parseDigits(zone.substring(2, 4)) ?: return null
        } else {
            return null
        }
        offsetSeconds = sign * (zh * 3600 + zm * 60)
    }

    val body = timePart.substring(0, bodyEnd)
    val dot = body.indexOf('.')
    val clock = if (dot >= 0) body.substring(0, dot) else body
    val c1 = clock.indexOf(':')
    if (c1 < 0) return null
    val c2 = clock.indexOf(':', c1 + 1)
    if (c2 < 0) return null
    val hour = parseDigits(clock.substring(0, c1)) ?: return null
    val minute = parseDigits(clock.substring(c1 + 1, c2)) ?: return null
    val second = parseDigits(clock.substring(c2 + 1)) ?: return null
    if (hour > 23 || minute > 59 || second > 60) return null

    var millis = 0L
    if (dot >= 0) {
        val frac = body.substring(dot + 1)
        if (frac.isEmpty()) return null
        if (frac.any { it !in '0'..'9' }) return null
        val digits = IntArray(3)
        for (i in 0 until 3) {
            digits[i] = if (i < frac.length) frac[i] - '0' else 0
        }
        millis = (digits[0] * 100 + digits[1] * 10 + digits[2]).toLong()
    }

    val seconds = date.dayNumber.toLong() * 86400 + hour * 3600 + minute * 60 + second - offsetSeconds
    return seconds * 1000 + millis
}

fun zeroFormatIsoMs(epochMs: Long): String {
    var days = Math.floorDiv(epochMs, MS_PER_DAY)
    val dayMs = Math.floorMod(epochMs, MS_PER_DAY)
    val date = LocalDate.fromDays(days.toInt())
    val hour = dayMs / 3_600_000
    val minute = (dayMs / 60_000) % 60
    val second = (dayMs / 1000) % 60
    val millis = dayMs % 1000
    return if (millis == 0L) {
        String.format(
            Locale.ROOT,
            "%04d-%02d-%02dT%02d:%02d:%02dZ",
            date.year,
            date.month,
            date.day,
            hour,
            minute,
            second,
        )
    } else {
        String.format(
            Locale.ROOT,
            "%04d-%02d-%02dT%02d:%02d:%02d.%03dZ",
            date.year,
            date.month,
            date.day,
            hour,
            minute,
            second,
            millis,
        )
    }
}

// ---- hashing helpers ----

private fun fnv1a(text: String): ULong {
    var hash = 0xcbf29ce484222325UL
    for (byte in text.toByteArray(Charsets.UTF_8)) {
        hash = hash xor byte.toUByte().toULong()
        hash *= 0x00000100000001b3UL
    }
    return hash
}

private fun stableId(text: String): Long {
    val hash = fnv1a(text) and 0x7fffffffffffffffUL
    val id = hash.toLong()
    return if (id == 0L) 1L else id
}

private fun uuidLike(seed: String): String {
    val a = fnv1a(seed)
    val b = fnv1a("$seed#salt")
    val hex = a.toString(16).padStart(16, '0') + b.toString(16).padStart(16, '0')
    return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-" +
        "${hex.substring(16, 20)}-${hex.substring(20, 32)}"
}

// ---- dedupe / merge ----

private fun fastKeyEqual(a: Fast, b: Fast): Boolean {
    if (a.start.epochMs != b.start.epochMs) return false
    if ((a.end == null) != (b.end == null)) return false
    if (a.end != null && a.end.epochMs != b.end!!.epochMs) return false
    return true
}

private fun weightKeyEqual(a: WeightEntry, b: WeightEntry): Boolean {
    if (a.at.localDate.dayNumber != b.at.localDate.dayNumber) return false
    return cRound(a.kg * 100.0) == cRound(b.kg * 100.0)
}

private fun moodKeyEqual(a: MoodEntry, b: MoodEntry): Boolean {
    if (a.at.epochMs != b.at.epochMs) return false
    if (a.emotion != b.emotion) return false
    return (a.note ?: "") == (b.note ?: "")
}

fun zeroDataMerge(dst: ZeroData, incoming: ZeroData): ZeroMergeSummary {
    val summary = ZeroMergeSummary()
    for (fast in incoming.fasts.toList()) {
        if (dst.fasts.any { fastKeyEqual(it, fast) }) {
            summary.duplicatesSkipped++
        } else {
            dst.fasts.add(fast)
            summary.fastsAdded++
        }
    }
    for (entry in incoming.weights.toList()) {
        if (dst.weights.any { weightKeyEqual(it, entry) }) {
            summary.duplicatesSkipped++
        } else {
            dst.weights.add(entry)
            summary.weightsAdded++
        }
    }
    for (entry in incoming.moods.toList()) {
        if (dst.moods.any { moodKeyEqual(it, entry) }) {
            summary.duplicatesSkipped++
        } else {
            dst.moods.add(entry)
            summary.moodsAdded++
        }
    }
    return summary
}

// ---- JSON parsing helpers ----

private fun objStr(obj: JsonObject, key: String): String? {
    val value = obj[key]
    if (value !is JsonPrimitive || !value.isString) return null
    return value.content.ifEmpty { null }
}

private fun objNum(obj: JsonObject, key: String): Double? {
    val value = obj[key]
    if (value !is JsonPrimitive || value.isString || value is JsonNull) return null
    return value.doubleOrNull
}

private fun objInt(obj: JsonObject, key: String): Long? {
    val value = obj[key]
    if (value !is JsonPrimitive || value.isString || value is JsonNull) return null
    return value.longOrNull
}

private fun objBool(obj: JsonObject, key: String): Boolean? {
    val value = obj[key]
    if (value !is JsonPrimitive || value.isString) return null
    return when (value.content) {
        "true" -> true
        "false" -> false
        else -> null
    }
}

private fun jsonValueToString(value: JsonElement?): String {
    if (value == null || value is JsonNull) return ""
    if (value is JsonPrimitive && value.isString) return value.content
    return value.toString()
}

private fun trunc(text: String, maxChars: Int): String =
    if (text.length <= maxChars) text else text.substring(0, maxChars)

// ---- firestore overlay ----

private data class FsFast(
    val id: String,
    val startTz: String? = null,
    val endTz: String? = null,
    val notes: String? = null,
    val mood: String? = null,
    val start: String? = null,
    val end: String? = null,
    val goalHours: Double? = null,
)

private data class FirestoreInfo(
    val fasts: List<FsFast> = emptyList(),
    val userTz: String? = null,
) {
    fun findFast(id: String): FsFast? = fasts.firstOrNull { it.id == id }
}

private fun readFirestore(root: JsonElement?): FirestoreInfo {
    if (root !is JsonObject) return FirestoreInfo()
    var userTz: String? = null
    val user = root["user"] as? JsonObject
    if (user != null) userTz = objStr(user, "timeZone")
    val fasts = ArrayList<FsFast>()
    val fastsElement = root["fasts"]
    if (fastsElement is JsonArray) {
        for (item in fastsElement) {
            val itemObj = item as? JsonObject ?: continue
            val data = itemObj["data"] as? JsonObject ?: continue
            val id = objStr(data, "id") ?: continue
            var goalHours: Double? = null
            val goal = data["goal"] as? JsonObject
            if (goal != null) {
                val hours = objNum(goal, "hours")
                if (hours != null) {
                    goalHours = hours
                } else {
                    val adjusted = objNum(goal, "adjustedGoalHours")
                    if (adjusted != null) goalHours = adjusted
                }
            }
            val startTz = objStr(data, "startTimeZone")
            val endTz = objStr(data, "endTimeZone")
            val notes = objStr(data, "notes")
            val mood = jsonValueToString(data["mood"]).ifEmpty { null }
            val start = objStr(data, "start")
            val end = objStr(data, "endWithSeconds") ?: objStr(data, "end")
            fasts.add(
                FsFast(
                    id = id,
                    startTz = startTz,
                    endTz = endTz,
                    notes = notes,
                    mood = mood,
                    start = start,
                    end = end,
                    goalHours = goalHours,
                ),
            )
        }
    }
    return FirestoreInfo(fasts = fasts, userTz = userTz)
}

private class ParseFailure(val status: ZeroStatus, val errorMessage: String) : Exception(errorMessage)

private fun parseBiodata(
    root: JsonElement?,
    firestoreRoot: JsonElement?,
    out: ZeroData,
): ParseFailure? {
    if (root !is JsonObject) {
        return ParseFailure(ZeroStatus.ERR_INVALID, "biodata root is not an object")
    }
    val info = readFirestore(firestoreRoot)
    val userTz = info.userTz

    val fdata = root["fast_data"]
    if (fdata is JsonArray) {
        for (item in fdata) {
            val obj = item as? JsonObject ?: continue
            val fastId = objStr(obj, "FastID")
                ?: return ParseFailure(ZeroStatus.ERR_INVALID, "fast missing FastID")
            val fs = info.findFast(fastId)
            val startText = objStr(obj, "StartDTM") ?: fs?.start
                ?: return ParseFailure(ZeroStatus.ERR_INVALID, "fast missing StartDTM")
            val startMs = zeroParseIsoMs(startText)
                ?: return ParseFailure(ZeroStatus.ERR_INVALID, "invalid fast StartDTM")

            val isEnded: Boolean
            val endedBool = objBool(obj, "IsEnded")
            if (endedBool != null) {
                isEnded = endedBool
            } else {
                val endVal = obj["EndDTM"]
                isEnded = endVal != null && endVal !is JsonNull
            }
            var endMs: Long? = null
            if (isEnded) {
                val endText = objStr(obj, "EndDTM") ?: fs?.end
                if (endText != null) {
                    endMs = zeroParseIsoMs(endText)
                        ?: return ParseFailure(ZeroStatus.ERR_INVALID, "invalid fast EndDTM")
                }
            }

            var goalHours: Double? = null
            val itemGoal = objNum(obj, "GoalHours")
            if (itemGoal != null && itemGoal > 0.0) {
                goalHours = itemGoal
            } else if (fs?.goalHours != null) {
                goalHours = fs.goalHours
            }
            var targetMin = ZERO_DEFAULT_TARGET_MIN
            if (goalHours != null && goalHours > 0.0) {
                val minutes = cRound(goalHours * 60.0)
                if (minutes > 0) targetMin = minutes.toInt()
            }

            val startTz = fs?.startTz ?: userTz
            val endTz = fs?.endTz ?: startTz
            val start = Timestamp(startMs, tzOffsetMinForZone(startTz, startMs))
            val end = endMs?.let { Timestamp(it, tzOffsetMinForZone(endTz, it)) }
            out.fasts.add(
                Fast(
                    id = stableId(fastId),
                    start = start,
                    end = end,
                    targetMin = targetMin,
                    origin = FastOrigin.ZERO,
                    notes = fs?.notes?.let { trunc(it, 1024) },
                    mood = fs?.mood?.let { trunc(it, 256) },
                ),
            )
        }
    }

    val wdata = root["weight_data"]
    if (wdata is JsonArray) {
        for (item in wdata) {
            val obj = item as? JsonObject ?: continue
            val tsText = objStr(obj, "log_dtm")
                ?: return ParseFailure(ZeroStatus.ERR_INVALID, "weight missing log_dtm")
            val ms = zeroParseIsoMs(tsText)
                ?: return ParseFailure(ZeroStatus.ERR_INVALID, "invalid weight log_dtm")
            val kg = objNum(obj, "weightKG")
                ?: return ParseFailure(ZeroStatus.ERR_INVALID, "weight missing weightKG")
            val id = objInt(obj, "id") ?: 0L
            out.weights.add(
                WeightEntry(
                    id = id,
                    at = Timestamp(ms, tzOffsetMinForZone(userTz, ms)),
                    kg = kg,
                ),
            )
        }
    }

    val mdata = root["mood_data"]
    if (mdata is JsonArray) {
        for (item in mdata) {
            val obj = item as? JsonObject ?: continue
            val tsText = objStr(obj, "Timestamp")
                ?: return ParseFailure(ZeroStatus.ERR_INVALID, "mood missing Timestamp")
            val ms = zeroParseIsoMs(tsText)
                ?: return ParseFailure(ZeroStatus.ERR_INVALID, "invalid mood Timestamp")
            val emotion = objInt(obj, "Emotion")
                ?: return ParseFailure(ZeroStatus.ERR_INVALID, "mood missing Emotion")
            val id = objInt(obj, "ID") ?: 0L
            val note = objStr(obj, "Note")
            out.moods.add(
                MoodEntry(
                    id = id,
                    at = Timestamp(ms, tzOffsetMinForZone(userTz, ms)),
                    emotion = emotion.toInt(),
                    note = note?.let { trunc(it, 1024) },
                ),
            )
        }
    }
    return null
}

fun zeroImportJson(biodata: String?, firestore: String?): ZeroImportResult {
    val bioElement = try {
        zeroJson.parseToJsonElement(biodata ?: "")
    } catch (_: Exception) {
        return ZeroImportResult(ZeroStatus.ERR_JSON, error = "invalid biodata JSON")
    }
    val fsElement = if (firestore != null) {
        try {
            zeroJson.parseToJsonElement(firestore)
        } catch (_: Exception) {
            return ZeroImportResult(ZeroStatus.ERR_JSON, error = "invalid firestore JSON")
        }
    } else {
        null
    }
    val data = ZeroData()
    val failure = parseBiodata(bioElement, fsElement, data)
    if (failure != null) {
        return ZeroImportResult(failure.status, error = failure.errorMessage)
    }
    return ZeroImportResult(ZeroStatus.OK, data)
}

// ---- export ----

private fun goalIdFor(targetMin: Int): String = when (targetMin) {
    960 -> "sixteen-intermittent"
    1080 -> "eighteen-intermittent"
    else -> "custom-fast"
}

private fun fastUuid(fast: Fast): String {
    val seed = "${fast.id}:${fast.start.epochMs}:${fast.end?.epochMs ?: 0}:${fast.targetMin}"
    return uuidLike(seed)
}

private fun buildBiodata(data: ZeroData): JsonObject = buildJsonObject {
    put(
        "fast_data",
        buildJsonArray {
            for (fast in data.fasts) {
                add(
                    buildJsonObject {
                        put("FastID", fastUuid(fast))
                        put("StartDTM", zeroFormatIsoMs(fast.start.epochMs))
                        if (fast.end != null) put("EndDTM", zeroFormatIsoMs(fast.end.epochMs))
                        else put("EndDTM", JsonNull)
                        put("GoalHours", fast.targetMin / 60.0)
                        put("IsEnded", fast.end != null)
                        put("GoalID", goalIdFor(fast.targetMin))
                    },
                )
            }
        },
    )
    put(
        "weight_data",
        buildJsonArray {
            for ((index, entry) in data.weights.withIndex()) {
                add(
                    buildJsonObject {
                        put("id", if (entry.id > 0) entry.id else (index + 1).toLong())
                        put("userID", "")
                        put("log_dtm", zeroFormatIsoMs(entry.at.epochMs))
                        put("weightKG", entry.kg)
                    },
                )
            }
        },
    )
    put(
        "mood_data",
        buildJsonArray {
            for ((index, entry) in data.moods.withIndex()) {
                add(
                    buildJsonObject {
                        put("ID", if (entry.id > 0) entry.id else (index + 1).toLong())
                        put("Timestamp", zeroFormatIsoMs(entry.at.epochMs))
                        put("Emotion", entry.emotion)
                        put("Note", entry.note ?: "")
                    },
                )
            }
        },
    )
    val emptyKeys = listOf(
        "rhr_data", "glucose_data", "sleep_data", "caloric_intake_data",
        "active_minutes_data", "meal_data", "fbz_data", "fbz_preview_data",
        "fbz_event_data", "water_log_data", "water_goal_data", "protein_goal_data",
        "protein_score_data", "sleep_goal_data", "activity_goal_data",
        "user_attributes_data", "mindful_minutes_data",
    )
    for (key in emptyKeys) put(key, buildJsonArray {})
}

private fun buildFirestore(data: ZeroData): JsonObject = buildJsonObject {
    put(
        "fasts",
        buildJsonArray {
            for (fast in data.fasts) {
                val uuid = fastUuid(fast)
                add(
                    buildJsonObject {
                        put(
                            "data",
                            buildJsonObject {
                                put("id", uuid)
                                put("start", zeroFormatIsoMs(fast.start.epochMs))
                                if (fast.end != null) {
                                    put("end", zeroFormatIsoMs(fast.end.epochMs))
                                } else {
                                    put("end", JsonNull)
                                }
                                put("isEnded", fast.end != null)
                                put("notes", fast.notes ?: "")
                                if (fast.mood != null) put("mood", fast.mood)
                                else put("mood", JsonNull)
                                put(
                                    "goal",
                                    buildJsonObject {
                                        put("goalId", goalIdFor(fast.targetMin))
                                        val hours = fast.targetMin / 60.0
                                        put("hours", hours)
                                        put("adjustedGoalHours", hours)
                                        put("name", "")
                                    },
                                )
                            },
                        )
                    },
                )
            }
        },
    )
}

fun zeroExportZip(data: ZeroData): ZeroExportResult {
    val biodataText = zeroJson.encodeToString(
        JsonObject.serializer(),
        buildBiodata(data),
    )
    val firestoreText = zeroJson.encodeToString(
        JsonObject.serializer(),
        buildFirestore(data),
    )
    val seed = "${data.fasts.size}:${data.weights.size}:${data.moods.size}:" +
        (data.fasts.firstOrNull()?.start?.epochMs ?: 0L)
    val datasetId = uuidLike(seed)
    return writeZeroZip(
        "data/zero-fasting-data_$datasetId/biodata.json",
        biodataText,
        "data/zero-fasting-data_$datasetId/firestore.json",
        firestoreText,
    )
}
