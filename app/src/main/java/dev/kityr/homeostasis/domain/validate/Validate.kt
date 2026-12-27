package dev.kityr.homeostasis.domain.validate

import dev.kityr.homeostasis.domain.model.MEAL_DESCRIPTION_MAX
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.MealSource
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.units.Units
import dev.kityr.homeostasis.domain.units.weightToKg

data class MealFormResult(
    val ok: Boolean,
    val error: String = "",
    val meal: Meal? = null,
)

data class WeightFormResult(
    val ok: Boolean,
    val error: String = "",
    val entry: WeightEntry? = null,
)

private fun parseStrictU32(text: String): Int? {
    val s = if (text.startsWith("+")) text.substring(1) else text
    if (s.isEmpty()) return null
    if (s.any { it !in '0'..'9' }) return null
    var value = 0L
    for (ch in s) {
        value = value * 10 + (ch - '0')
        if (value > Int.MAX_VALUE.toLong()) return null
    }
    return value.toInt()
}

private fun parseNutrient(input: String, field: String): Pair<Double?, String?> {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return 0.0 to null
    val value = trimmed.toDoubleOrNull()
    if (value == null || !value.isFinite()) {
        return null to "$field must be a number"
    }
    if (value < 0.0 || value > 1000.0) {
        return null to "$field must be between 0 and 1000"
    }
    return value to null
}

private fun copyTrimmedChars(text: String, maxChars: Int): String {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return ""
    val iterator = trimmed.codePoints().limit(maxChars.toLong()).toArray()
    return String(iterator, 0, iterator.size)
}

fun validateMealForm(
    kcal: String,
    description: String,
    protein: String,
    carbs: String,
    fat: String,
    fiber: String,
    sugar: String,
    now: Timestamp,
): MealFormResult {
    val kcalText = kcal.trim()
    if (kcalText.isEmpty()) return MealFormResult(false, "enter calories")
    val kcalValue = parseStrictU32(kcalText)
        ?: return MealFormResult(false, "calories must be a whole number")
    if (kcalValue < 1 || kcalValue > 20000) {
        return MealFormResult(false, "calories must be between 1 and 20000")
    }

    val desc = copyTrimmedChars(description, MEAL_DESCRIPTION_MAX)
    var meal = Meal(
        at = now,
        kcal = kcalValue,
        description = desc.ifEmpty { null },
        source = MealSource.MANUAL,
    )

    val proteinResult = parseNutrient(protein, "protein")
    proteinResult.second?.let { return MealFormResult(false, it) }
    val carbsResult = parseNutrient(carbs, "carbs")
    carbsResult.second?.let { return MealFormResult(false, it) }
    val fatResult = parseNutrient(fat, "fat")
    fatResult.second?.let { return MealFormResult(false, it) }
    val fiberResult = parseNutrient(fiber, "fiber")
    fiberResult.second?.let { return MealFormResult(false, it) }

    val sugarText = sugar.trim()
    val sugarValue = if (sugarText.isNotEmpty()) {
        val result = parseNutrient(sugarText, "sugar")
        result.second?.let { return MealFormResult(false, it) }
        result.first
    } else {
        null
    }

    meal = meal.copy(
        proteinG = proteinResult.first ?: 0.0,
        carbsG = carbsResult.first ?: 0.0,
        fatG = fatResult.first ?: 0.0,
        fiberG = fiberResult.first ?: 0.0,
        sugarG = sugarValue,
    )
    return MealFormResult(true, "", meal)
}

fun validateWeightForm(weight: String, units: Units, now: Timestamp): WeightFormResult {
    val unit = units.weightUnit
    val text = weight.trim()
    if (text.isEmpty()) return WeightFormResult(false, "enter weight in $unit")
    val display = text.toDoubleOrNull()
    if (display == null || !display.isFinite()) {
        return WeightFormResult(false, "weight must be a number in $unit")
    }
    val converted = units.weightToKg(display)
    if (!(converted >= 20.0 && converted <= 400.0)) {
        return WeightFormResult(false, "weight looks out of range")
    }
    return WeightFormResult(
        true,
        "",
        WeightEntry(id = 0, at = now, kg = converted),
    )
}
