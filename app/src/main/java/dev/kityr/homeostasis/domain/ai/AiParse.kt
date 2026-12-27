package dev.kityr.homeostasis.domain.ai

import dev.kityr.homeostasis.domain.format.cRound
import dev.kityr.homeostasis.domain.model.AiSettings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

const val AI_MAX_ITEMS = 16
const val AI_NAME_MAX = 128
const val AI_NOTES_MAX = 512

private const val AI_SYSTEM_PROMPT =
    "You are a nutrition estimator. Respond with ONLY a JSON object matching this schema: " +
        "{\"items\":[{\"name\":\"food\",\"kcal\":0,\"protein_g\":0,\"carbs_g\":0," +
        "\"fat_g\":0,\"fiber_g\":0,\"sugar_g\":0}],\"total_kcal\":0," +
        "\"confidence\":0.0,\"notes\":\"\"}. All nutrient fields are optional. " +
        "Do not include prose or markdown outside the JSON."

data class AiItem(
    val hasName: Boolean = false,
    val name: String = "",
    val hasKcal: Boolean = false,
    val kcal: Long = 0,
    val hasProteinG: Boolean = false,
    val proteinG: Double = 0.0,
    val hasCarbsG: Boolean = false,
    val carbsG: Double = 0.0,
    val hasFatG: Boolean = false,
    val fatG: Double = 0.0,
    val hasFiberG: Boolean = false,
    val fiberG: Double = 0.0,
    val hasSugarG: Boolean = false,
    val sugarG: Double = 0.0,
)

data class AiEstimate(
    val items: List<AiItem> = emptyList(),
    val hasTotalKcal: Boolean = false,
    val totalKcal: Long = 0,
    val hasConfidence: Boolean = false,
    val confidence: Double = 0.0,
    val notes: String = "",
)

data class AiTotals(
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fiberG: Double,
    val hasSugar: Boolean,
    val sugarG: Double,
)

private val lenientJson = Json {
    isLenient = true
    ignoreUnknownKeys = true
}

private fun truncate(text: String, maxChars: Int): String =
    if (text.length <= maxChars) text else text.substring(0, maxChars)

private fun readNumber(element: JsonElement?): Double? {
    if (element !is JsonPrimitive || element is JsonNull) return null
    if (element.isString) return null
    val value = element.doubleOrNull ?: return null
    return if (value.isFinite()) value else null
}

private fun readKcal(element: JsonElement?): Long? {
    val d = readNumber(element) ?: return null
    if (d < 0.0 || d > 4_000_000_000.0) return null
    return cRound(d)
}

private fun readOptionalFloat(
    obj: JsonObject,
    key: String,
): Pair<Boolean, Double> {
    val value = readNumber(obj[key]) ?: return false to 0.0
    if (value < 0.0) return false to 0.0
    return true to value
}

private fun parseItem(element: JsonElement?): AiItem? {
    if (element !is JsonObject) return null
    var item = AiItem()
    val nameElement = element["name"]
    if (nameElement is JsonPrimitive && !nameElement.isString) {
        // non-string name ignored
    } else if (nameElement is JsonPrimitive && nameElement.isString) {
        item = item.copy(
            hasName = true,
            name = truncate(nameElement.content, AI_NAME_MAX),
        )
    }
    readKcal(element["kcal"])?.let { item = item.copy(hasKcal = true, kcal = it) }
    val protein = readOptionalFloat(element, "protein_g")
    if (protein.first) item = item.copy(hasProteinG = true, proteinG = protein.second)
    val carbs = readOptionalFloat(element, "carbs_g")
    if (carbs.first) item = item.copy(hasCarbsG = true, carbsG = carbs.second)
    val fat = readOptionalFloat(element, "fat_g")
    if (fat.first) item = item.copy(hasFatG = true, fatG = fat.second)
    val fiber = readOptionalFloat(element, "fiber_g")
    if (fiber.first) item = item.copy(hasFiberG = true, fiberG = fiber.second)
    val sugar = readOptionalFloat(element, "sugar_g")
    if (sugar.first) item = item.copy(hasSugarG = true, sugarG = sugar.second)
    val valid = item.hasName || item.hasKcal || item.hasProteinG || item.hasCarbsG ||
        item.hasFatG || item.hasFiberG || item.hasSugarG
    return if (valid) item else null
}

private fun parseContractObject(root: JsonElement?): AiEstimate? {
    if (root !is JsonObject) return null
    val itemsElement = root["items"]
    val totalPresent = root.containsKey("total_kcal")
    val confidencePresent = root.containsKey("confidence")
    val notesPresent = root.containsKey("notes")
    val hasContract = itemsElement is JsonArray || totalPresent || confidencePresent || notesPresent
    if (!hasContract) return null

    val items = ArrayList<AiItem>()
    if (itemsElement is JsonArray) {
        for (element in itemsElement) {
            if (items.size >= AI_MAX_ITEMS) break
            parseItem(element)?.let { items.add(it) }
        }
    }

    var estimate = AiEstimate(items = items)
    readKcal(root["total_kcal"])?.let {
        estimate = estimate.copy(hasTotalKcal = true, totalKcal = it)
    }
    readNumber(root["confidence"])?.let { conf ->
        val clamped = conf.coerceIn(0.0, 1.0)
        estimate = estimate.copy(hasConfidence = true, confidence = clamped)
    }
    val notesElement = root["notes"]
    if (notesElement is JsonPrimitive && notesElement.isString) {
        estimate = estimate.copy(notes = truncate(notesElement.content, AI_NOTES_MAX))
    }
    if (!estimate.hasTotalKcal && estimate.items.isNotEmpty()) {
        val sum = estimate.items.filter { it.hasKcal }.sumOf { it.kcal }
        estimate = estimate.copy(totalKcal = sum, hasTotalKcal = true)
    }
    if (!estimate.hasTotalKcal && estimate.items.isEmpty()) return null
    return estimate
}

private fun parseCandidateJson(json: String): AiEstimate? {
    val root = try {
        lenientJson.parseToJsonElement(json)
    } catch (_: Exception) {
        return null
    }
    if (root !is JsonObject) return null
    val choices = root["choices"]
    if (choices is JsonArray && choices.isNotEmpty()) {
        val choice = choices[0]
        val message = (choice as? JsonObject)?.get("message")
        val content = (message as? JsonObject)?.get("content")
        if (content is JsonPrimitive && content.isString) {
            aiParseEstimate(content.content)?.let { return it }
        }
    }
    return parseContractObject(root)
}

private fun tryFencedBlock(text: String): AiEstimate? {
    var fenceIndex = text.indexOf("```")
    while (fenceIndex >= 0) {
        var start = fenceIndex + 3
        val lineEnd = text.indexOf('\n', start)
        if (lineEnd >= 0 && lineEnd - start < 24) start = lineEnd + 1
        val close = text.indexOf("```", start)
        if (close < 0) return null
        val block = text.substring(start, close)
        aiParseEstimate(block)?.let { return it }
        fenceIndex = text.indexOf("```", close + 3)
    }
    return null
}

private fun findMatchingBrace(text: String, start: Int): Int? {
    if (start >= text.length || text[start] != '{') return null
    var depth = 0
    var inString = false
    var escape = false
    for (i in start until text.length) {
        val c = text[i]
        if (inString) {
            if (escape) {
                escape = false
            } else if (c == '\\') {
                escape = true
            } else if (c == '"') {
                inString = false
            }
            continue
        }
        when (c) {
            '"' -> inString = true
            '{' -> depth++
            '}' -> {
                depth--
                if (depth == 0) return i
            }
        }
    }
    return null
}

private fun tryEmbeddedObjects(text: String): AiEstimate? {
    var p = text.indexOf('{')
    while (p >= 0) {
        val close = findMatchingBrace(text, p)
        if (close != null) {
            val candidate = text.substring(p, close + 1)
            parseCandidateJson(candidate)?.let { return it }
        }
        p = text.indexOf('{', p + 1)
    }
    return null
}

fun aiParseEstimate(text: String?): AiEstimate? {
    if (text == null) return null
    val trimmed = text.trimStart()
    if (trimmed.isEmpty()) return null
    parseCandidateJson(trimmed)?.let { return it }
    tryFencedBlock(trimmed)?.let { return it }
    tryEmbeddedObjects(trimmed)?.let { return it }
    return null
}

fun aiBuildChatRequest(
    settings: AiSettings,
    description: String?,
    imageDataUrl: String?,
): String {
    val root = buildJsonObject {
        put("model", settings.model)
        put(
            "messages",
            buildJsonArray {
                add(
                    buildJsonObject {
                        put("role", "system")
                        put("content", AI_SYSTEM_PROMPT)
                    },
                )
                add(
                    buildJsonObject {
                        put("role", "user")
                        if (!imageDataUrl.isNullOrEmpty()) {
                            put(
                                "content",
                                buildJsonArray {
                                    add(
                                        buildJsonObject {
                                            put("type", "text")
                                            put(
                                                "text",
                                                if (!description.isNullOrEmpty()) description
                                                else "Estimate this meal.",
                                            )
                                        },
                                    )
                                    add(
                                        buildJsonObject {
                                            put("type", "image_url")
                                            put(
                                                "image_url",
                                                buildJsonObject { put("url", imageDataUrl) },
                                            )
                                        },
                                    )
                                },
                            )
                        } else {
                            put(
                                "content",
                                if (!description.isNullOrEmpty()) description else "Describe the meal.",
                            )
                        }
                    },
                )
            },
        )
    }
    return lenientJson.encodeToString(JsonObject.serializer(), root)
}

fun aiBuildTestRequest(settings: AiSettings): String {
    val root = buildJsonObject {
        put("model", settings.model)
        put("max_tokens", 4)
        put(
            "messages",
            buildJsonArray {
                add(
                    buildJsonObject {
                        put("role", "user")
                        put("content", "Reply with OK.")
                    },
                )
            },
        )
    }
    return lenientJson.encodeToString(JsonObject.serializer(), root)
}

fun aiEstimateTotalKcal(estimate: AiEstimate?): Long {
    if (estimate == null) return 0
    if (estimate.hasTotalKcal) return estimate.totalKcal
    var sum = 0L
    for (item in estimate.items) {
        if (item.hasKcal) sum += item.kcal
    }
    return sum.coerceAtMost(0xFFFFFFFFL)
}

fun aiEstimateTotals(estimate: AiEstimate?): AiTotals {
    var protein = 0.0
    var carbs = 0.0
    var fat = 0.0
    var fiber = 0.0
    var sugar = 0.0
    var sugarPresent = false
    if (estimate != null) {
        for (item in estimate.items) {
            if (item.hasProteinG) protein += item.proteinG
            if (item.hasCarbsG) carbs += item.carbsG
            if (item.hasFatG) fat += item.fatG
            if (item.hasFiberG) fiber += item.fiberG
            if (item.hasSugarG) {
                sugarPresent = true
                sugar += item.sugarG
            }
        }
    }
    return AiTotals(protein, carbs, fat, fiber, sugarPresent, sugar)
}

fun aiEstimateDescription(estimate: AiEstimate?, maxLen: Int = 128): String {
    if (estimate == null || maxLen <= 0) return ""
    val limit = maxLen - 1
    val builder = StringBuilder()
    for (item in estimate.items.take(AI_MAX_ITEMS)) {
        if (!item.hasName || item.name.isEmpty()) continue
        val sep = if (builder.isNotEmpty()) ", " else ""
        val addition = sep + item.name
        if (builder.length + addition.length > limit) {
            builder.append(addition.take(limit - builder.length))
            break
        }
        builder.append(addition)
        if (builder.length >= limit) break
    }
    if (builder.isEmpty() && estimate.notes.isNotEmpty()) {
        return truncate(estimate.notes, maxLen - 1)
    }
    return builder.toString()
}
