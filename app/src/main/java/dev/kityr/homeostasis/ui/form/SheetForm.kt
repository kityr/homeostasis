package dev.kityr.homeostasis.ui.form

import dev.kityr.homeostasis.domain.fasting.BackfillError
import dev.kityr.homeostasis.domain.fasting.startFast
import dev.kityr.homeostasis.domain.fasting.validateFastSpan
import dev.kityr.homeostasis.domain.fasting.validatePastTimestamp
import dev.kityr.homeostasis.domain.format.cRound
import dev.kityr.homeostasis.domain.format.fmtTimeOfDay
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastOrigin
import dev.kityr.homeostasis.domain.model.MEAL_DESCRIPTION_MAX
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.MealSource
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.units.Units
import dev.kityr.homeostasis.domain.units.weightDisplay
import dev.kityr.homeostasis.domain.validate.validateMealForm
import dev.kityr.homeostasis.domain.validate.validateWeightForm
import java.util.Locale

const val SHEET_MAX_FIELDS = 10
const val SHEET_FIELD_TEXT_MAX = MEAL_DESCRIPTION_MAX * 4 + 1
const val SHEET_NUMERIC_MAX = 16

enum class SheetKind { NONE, LOG_MEAL, LOG_WEIGH_IN, EDIT_MEAL, EDIT_WEIGHT, EDIT_FAST, AI_ESTIMATE }

object MealField {
    const val KCAL = 0
    const val DESCRIPTION = 1
    const val PROTEIN = 2
    const val CARBS = 3
    const val FAT = 4
    const val FIBER = 5
    const val SUGAR = 6
    const val COUNT = 7
}

object WeightField {
    const val WEIGHT = 0
    const val COUNT = 1
}

object EditMealField {
    const val DATE = 0
    const val TIME = 1
    const val KCAL = 2
    const val DESCRIPTION = 3
    const val PROTEIN = 4
    const val CARBS = 5
    const val FAT = 6
    const val FIBER = 7
    const val SUGAR = 8
    const val COUNT = 9
}

object EditWeightField {
    const val DATE = 0
    const val TIME = 1
    const val WEIGHT = 2
    const val COUNT = 3
}

object AiEstimateField {
    const val DESCRIPTION = 0
    const val COUNT = 1
}

object EditFastField {
    const val START_DATE = 0
    const val START_TIME = 1
    const val END_DATE = 2
    const val END_TIME = 3
    const val TARGET_HOURS = 4
    const val COUNT = 5
}

data class SheetSubmitResult(
    val meal: Meal? = null,
    val weight: WeightEntry? = null,
    val fast: Fast? = null,
)

data class SheetSubmission(
    val form: SheetForm,
    val result: SheetSubmitResult?,
)

data class SheetForm(
    val kind: SheetKind = SheetKind.NONE,
    val units: Units = Units.METRIC,
    val focus: Int = 0,
    val fields: List<String> = List(SHEET_MAX_FIELDS) { "" },
    val error: String = "",
    val recordId: Long = 0,
    val source: MealSource = MealSource.MANUAL,
    val editMeal: Meal? = null,
    val editWeight: WeightEntry? = null,
    val editFast: Fast? = null,
    val attachmentName: String = "",
) {
    val fieldCount: Int
        get() = when (kind) {
            SheetKind.LOG_MEAL -> MealField.COUNT
            SheetKind.LOG_WEIGH_IN -> WeightField.COUNT
            SheetKind.EDIT_MEAL -> EditMealField.COUNT
            SheetKind.EDIT_WEIGHT -> EditWeightField.COUNT
            SheetKind.EDIT_FAST -> EditFastField.COUNT
            SheetKind.AI_ESTIMATE -> AiEstimateField.COUNT
            SheetKind.NONE -> 0
        }

    fun fieldText(index: Int): String = fields.getOrElse(index) { "" }

    fun fieldIsNumeric(index: Int): Boolean = when (kind) {
        SheetKind.LOG_MEAL -> index in 0 until MealField.COUNT && index != MealField.DESCRIPTION
        SheetKind.LOG_WEIGH_IN -> index == WeightField.WEIGHT
        SheetKind.EDIT_MEAL -> index in EditMealField.KCAL..EditMealField.SUGAR &&
            index != EditMealField.DESCRIPTION
        SheetKind.EDIT_WEIGHT -> index == EditWeightField.WEIGHT
        SheetKind.EDIT_FAST -> index == EditFastField.TARGET_HOURS
        SheetKind.AI_ESTIMATE -> false
        SheetKind.NONE -> false
    }

    fun fieldIsMultiline(index: Int): Boolean =
        kind == SheetKind.AI_ESTIMATE && index == AiEstimateField.DESCRIPTION

    fun fieldLabel(index: Int): String = when (kind) {
        SheetKind.LOG_MEAL -> when (index) {
            MealField.KCAL -> "KCAL"
            MealField.DESCRIPTION -> "DESCRIPTION (OPTIONAL)"
            MealField.PROTEIN -> "PROTEIN G"
            MealField.CARBS -> "CARBS G"
            MealField.FAT -> "FAT G"
            MealField.FIBER -> "FIBER G"
            MealField.SUGAR -> "SUGAR G"
            else -> ""
        }
        SheetKind.LOG_WEIGH_IN -> if (index == WeightField.WEIGHT) {
            if (units == Units.IMPERIAL) "WEIGHT (LB)" else "WEIGHT (KG)"
        } else {
            ""
        }
        SheetKind.EDIT_MEAL -> when (index) {
            EditMealField.DATE -> "DATE"
            EditMealField.TIME -> "TIME"
            EditMealField.KCAL -> "KCAL"
            EditMealField.DESCRIPTION -> "DESCRIPTION (OPTIONAL)"
            EditMealField.PROTEIN -> "PROTEIN G"
            EditMealField.CARBS -> "CARBS G"
            EditMealField.FAT -> "FAT G"
            EditMealField.FIBER -> "FIBER G"
            EditMealField.SUGAR -> "SUGAR G"
            else -> ""
        }
        SheetKind.EDIT_WEIGHT -> when (index) {
            EditWeightField.DATE -> "DATE"
            EditWeightField.TIME -> "TIME"
            EditWeightField.WEIGHT -> if (units == Units.IMPERIAL) "WEIGHT (LB)" else "WEIGHT (KG)"
            else -> ""
        }
        SheetKind.EDIT_FAST -> when (index) {
            EditFastField.START_DATE -> "START DATE"
            EditFastField.START_TIME -> "START TIME"
            EditFastField.END_DATE -> "END DATE (OPTIONAL)"
            EditFastField.END_TIME -> "END TIME (OPTIONAL)"
            EditFastField.TARGET_HOURS -> "TARGET (H)"
            else -> ""
        }
        SheetKind.AI_ESTIMATE -> when (index) {
            AiEstimateField.DESCRIPTION -> "DESCRIBE THE MEAL"
            else -> ""
        }
        SheetKind.NONE -> ""
    }

    fun fieldPlaceholder(index: Int): String = when (kind) {
        SheetKind.LOG_MEAL -> when (index) {
            MealField.KCAL -> "500"
            MealField.DESCRIPTION -> "oats and coffee"
            in MealField.PROTEIN..MealField.SUGAR -> "0"
            else -> ""
        }
        SheetKind.LOG_WEIGH_IN -> if (index == WeightField.WEIGHT) {
            if (units == Units.IMPERIAL) "172.8" else "78.4"
        } else {
            ""
        }
        SheetKind.EDIT_MEAL -> when (index) {
            EditMealField.DATE -> "2026-03-02"
            EditMealField.TIME -> "18:30"
            EditMealField.KCAL -> "500"
            EditMealField.DESCRIPTION -> "oats and coffee"
            in EditMealField.PROTEIN..EditMealField.SUGAR -> "0"
            else -> ""
        }
        SheetKind.EDIT_WEIGHT -> when (index) {
            EditWeightField.DATE -> "2026-03-02"
            EditWeightField.TIME -> "08:00"
            EditWeightField.WEIGHT -> if (units == Units.IMPERIAL) "172.8" else "78.4"
            else -> ""
        }
        SheetKind.EDIT_FAST -> when (index) {
            EditFastField.START_DATE -> "2026-03-01"
            EditFastField.START_TIME -> "20:00"
            EditFastField.END_DATE -> "2026-03-02"
            EditFastField.END_TIME -> "12:00"
            EditFastField.TARGET_HOURS -> "16.0"
            else -> ""
        }
        SheetKind.AI_ESTIMATE -> when (index) {
            AiEstimateField.DESCRIPTION -> "chicken salad and coffee"
            else -> ""
        }
        SheetKind.NONE -> ""
    }

    val title: String
        get() = when (kind) {
            SheetKind.LOG_MEAL -> "LOG MEAL"
            SheetKind.LOG_WEIGH_IN -> "LOG WEIGH-IN"
            SheetKind.EDIT_MEAL -> if (recordId > 0) "EDIT MEAL" else "ADD MEAL"
            SheetKind.EDIT_WEIGHT -> if (recordId > 0) "EDIT WEIGH-IN" else "ADD WEIGH-IN"
            SheetKind.EDIT_FAST -> if (recordId > 0) "EDIT FAST" else "ADD FAST"
            SheetKind.AI_ESTIMATE -> "VLM ANALYSIS"
            SheetKind.NONE -> ""
        }

    val saveLabel: String
        get() = when (kind) {
            SheetKind.LOG_MEAL -> "save meal"
            SheetKind.LOG_WEIGH_IN -> "save weigh-in"
            SheetKind.EDIT_MEAL -> if (recordId > 0) "save meal" else "add meal"
            SheetKind.EDIT_WEIGHT -> if (recordId > 0) "save weigh-in" else "add weigh-in"
            SheetKind.EDIT_FAST -> if (recordId > 0) "save fast" else "add fast"
            SheetKind.AI_ESTIMATE -> "estimate"
            SheetKind.NONE -> "save"
        }

    fun setFocus(index: Int): SheetForm {
        val count = fieldCount
        if (count <= 0) return this
        val clamped = index.coerceIn(0, count - 1)
        return copy(focus = clamped)
    }

    fun focusNext(): SheetForm {
        val count = fieldCount
        if (count <= 0) return this
        return copy(focus = (focus + 1) % count)
    }

    fun focusPrev(): SheetForm {
        val count = fieldCount
        if (count <= 0) return this
        return copy(focus = (focus + count - 1) % count)
    }

    fun setError(message: String): SheetForm = copy(error = message)

    fun clearError(): SheetForm = copy(error = "")

    private fun isDateField(index: Int): Boolean = when (kind) {
        SheetKind.EDIT_MEAL -> index == EditMealField.DATE
        SheetKind.EDIT_WEIGHT -> index == EditWeightField.DATE
        SheetKind.EDIT_FAST -> index == EditFastField.START_DATE || index == EditFastField.END_DATE
        else -> false
    }

    private fun isTimeField(index: Int): Boolean = when (kind) {
        SheetKind.EDIT_MEAL -> index == EditMealField.TIME
        SheetKind.EDIT_WEIGHT -> index == EditWeightField.TIME
        SheetKind.EDIT_FAST -> index == EditFastField.START_TIME || index == EditFastField.END_TIME
        else -> false
    }

    private fun allowsDecimal(index: Int): Boolean = when (kind) {
        SheetKind.LOG_MEAL -> index in MealField.PROTEIN..MealField.SUGAR
        SheetKind.LOG_WEIGH_IN -> true
        SheetKind.EDIT_MEAL -> index in EditMealField.PROTEIN..EditMealField.SUGAR
        SheetKind.EDIT_WEIGHT -> index == EditWeightField.WEIGHT
        SheetKind.EDIT_FAST -> index == EditFastField.TARGET_HOURS
        else -> false
    }

    private fun filterText(index: Int, raw: String): String {
        if (isDateField(index) || isTimeField(index)) {
            val date = isDateField(index)
            val maxLen = if (date) 10 else 5
            val builder = StringBuilder()
            for (c in raw) {
                val allowed = (c in '0'..'9') || (if (date) c == '-' else c == ':')
                if (!allowed) continue
                if (builder.length >= maxLen) continue
                builder.append(c)
            }
            return builder.toString()
        }
        if (!fieldIsNumeric(index)) {
            val multiline = fieldIsMultiline(index)
            val cleaned = buildString {
                for (c in raw) {
                    if (c == '\r') continue
                    if (c == '\n') {
                        if (multiline) append(c)
                        continue
                    }
                    if (c.code < 0x20 || c.code == 0x7F) continue
                    append(c)
                }
            }
            val cpCount = cleaned.codePointCount(0, cleaned.length)
            var result = if (cpCount > MEAL_DESCRIPTION_MAX) {
                val end = cleaned.offsetByCodePoints(0, MEAL_DESCRIPTION_MAX)
                cleaned.substring(0, end)
            } else {
                cleaned
            }
            if (result.toByteArray(Charsets.UTF_8).size >= SHEET_FIELD_TEXT_MAX) {
                result = result.take(SHEET_FIELD_TEXT_MAX / 4)
            }
            return result
        }
        val decimalAllowed = allowsDecimal(index)
        val builder = StringBuilder()
        var hasDot = false
        for (c in raw) {
            if (builder.length >= SHEET_NUMERIC_MAX) break
            if (c in '0'..'9') {
                builder.append(c)
            } else if (c == '.' && decimalAllowed && !hasDot) {
                builder.append(c)
                hasDot = true
            }
        }
        return builder.toString()
    }

    fun insertText(text: String): SheetForm? {
        if (text.isEmpty() || kind == SheetKind.NONE) return null
        if (focus !in 0 until fieldCount) return null
        val current = fieldText(focus)
        val next = filterText(focus, current + text)
        if (next == current) return null
        return copy(fields = fields.toMutableList().also { it[focus] = next })
    }

    fun replaceFieldText(index: Int, text: String): SheetForm {
        if (index !in 0 until fieldCount) return this
        val next = filterText(index, text)
        if (next == fieldText(index)) return this
        return copy(fields = fields.toMutableList().also { it[index] = next })
    }

    fun backspace(): SheetForm? {
        if (kind == SheetKind.NONE) return null
        if (focus !in 0 until fieldCount) return null
        val current = fieldText(focus)
        if (current.isEmpty()) return null
        val next = if (fieldIsNumeric(focus) || isDateField(focus) || isTimeField(focus)) {
            current.dropLast(1)
        } else {
            val end = current.offsetByCodePoints(0, current.codePointCount(0, current.length) - 1)
            current.substring(0, end)
        }
        return copy(fields = fields.toMutableList().also { it[focus] = next })
    }

    fun submit(now: Timestamp): SheetSubmission {
        return when (kind) {
            SheetKind.LOG_MEAL -> {
                val res = validateMealForm(
                    fieldText(MealField.KCAL),
                    fieldText(MealField.DESCRIPTION),
                    fieldText(MealField.PROTEIN),
                    fieldText(MealField.CARBS),
                    fieldText(MealField.FAT),
                    fieldText(MealField.FIBER),
                    fieldText(MealField.SUGAR),
                    now,
                )
                if (!res.ok) {
                    SheetSubmission(setError(res.error), null)
                } else {
                    val meal = res.meal!!.copy(source = source)
                    SheetSubmission(clearError(), SheetSubmitResult(meal = meal))
                }
            }
            SheetKind.LOG_WEIGH_IN -> {
                val res = validateWeightForm(fieldText(WeightField.WEIGHT), units, now)
                if (!res.ok) {
                    SheetSubmission(setError(res.error), null)
                } else {
                    SheetSubmission(clearError(), SheetSubmitResult(weight = res.entry))
                }
            }
            SheetKind.EDIT_MEAL -> submitEditMeal(now)
            SheetKind.EDIT_WEIGHT -> submitEditWeight(now)
            SheetKind.EDIT_FAST -> submitEditFast(now)
            else -> SheetSubmission(this, null)
        }
    }

    private fun submitEditMeal(now: Timestamp): SheetSubmission {
        val at = Timestamp.parseLocalDateTime(
            fieldText(EditMealField.DATE),
            fieldText(EditMealField.TIME),
            now.offsetMin,
        ) ?: return SheetSubmission(setError("date and time must be YYYY-MM-DD HH:MM"), null)
        if (validatePastTimestamp(at, now) != BackfillError.OK) {
            return SheetSubmission(setError("entry cannot be in the future"), null)
        }
        val res = validateMealForm(
            fieldText(EditMealField.KCAL),
            fieldText(EditMealField.DESCRIPTION),
            fieldText(EditMealField.PROTEIN),
            fieldText(EditMealField.CARBS),
            fieldText(EditMealField.FAT),
            fieldText(EditMealField.FIBER),
            fieldText(EditMealField.SUGAR),
            at,
        )
        if (!res.ok) return SheetSubmission(setError(res.error), null)
        val meal = res.meal!!.copy(id = recordId, source = source, at = at)
        return SheetSubmission(clearError(), SheetSubmitResult(meal = meal))
    }

    private fun submitEditWeight(now: Timestamp): SheetSubmission {
        val at = Timestamp.parseLocalDateTime(
            fieldText(EditWeightField.DATE),
            fieldText(EditWeightField.TIME),
            now.offsetMin,
        ) ?: return SheetSubmission(setError("date and time must be YYYY-MM-DD HH:MM"), null)
        if (validatePastTimestamp(at, now) != BackfillError.OK) {
            return SheetSubmission(setError("entry cannot be in the future"), null)
        }
        val res = validateWeightForm(fieldText(EditWeightField.WEIGHT), units, at)
        if (!res.ok) return SheetSubmission(setError(res.error), null)
        val entry = res.entry!!.copy(id = recordId, at = at)
        return SheetSubmission(clearError(), SheetSubmitResult(weight = entry))
    }

    private fun submitEditFast(now: Timestamp): SheetSubmission {
        val start = Timestamp.parseLocalDateTime(
            fieldText(EditFastField.START_DATE),
            fieldText(EditFastField.START_TIME),
            now.offsetMin,
        ) ?: return SheetSubmission(
            setError("start date and time must be YYYY-MM-DD HH:MM"),
            null,
        )
        val endPresent = fieldText(EditFastField.END_DATE).isNotEmpty() ||
            fieldText(EditFastField.END_TIME).isNotEmpty()
        val end = if (endPresent) {
            Timestamp.parseLocalDateTime(
                fieldText(EditFastField.END_DATE),
                fieldText(EditFastField.END_TIME),
                now.offsetMin,
            ) ?: return SheetSubmission(
                setError("end date and time must be YYYY-MM-DD HH:MM"),
                null,
            )
        } else {
            null
        }
        when (validateFastSpan(start, end, now)) {
            BackfillError.FUTURE_TIMESTAMP -> return SheetSubmission(
                setError("fast cannot be in the future"),
                null,
            )
            BackfillError.END_BEFORE_START -> return SheetSubmission(
                setError("end must be after start"),
                null,
            )
            BackfillError.OK -> Unit
        }
        val hoursText = fieldText(EditFastField.TARGET_HOURS)
        val hours = hoursText.toDoubleOrNull()
        if (hours == null || !hours.isFinite() || hours <= 0.0 || hours > 48.0) {
            return SheetSubmission(setError("target must be between 0 and 48 h"), null)
        }
        val targetMin = cRound(hours * 60.0).toInt()
        if (targetMin == 0) {
            return SheetSubmission(setError("target must be between 0 and 48 h"), null)
        }
        val base = if (recordId == 0L) {
            startFast(start, targetMin)
        } else {
            editFast ?: startFast(start, targetMin)
        }
        val fast = base.copy(
            id = recordId,
            start = start,
            end = if (endPresent) end else null,
            targetMin = targetMin,
        )
        return SheetSubmission(clearError(), SheetSubmitResult(fast = fast))
    }
}

private fun formatGrams(value: Double): String = String.format(Locale.ROOT, "%.1f", value)

private fun formatHoursField(minutes: Int): String =
    if (minutes % 60 == 0) "${minutes / 60}.0" else String.format(Locale.ROOT, "%.1f", minutes / 60.0)

private fun formatDateTime(at: Timestamp): Pair<String, String> =
    at.localDate.format() to fmtTimeOfDay(at)

fun sheetFormClear(): SheetForm = SheetForm()

fun sheetFormOpen(kind: SheetKind, units: Units): SheetForm =
    SheetForm(kind = kind, units = units, focus = 0, source = MealSource.MANUAL)

fun sheetFormOpenEditMeal(meal: Meal?, units: Units, now: Timestamp): SheetForm {
    val base = sheetFormOpen(SheetKind.EDIT_MEAL, units)
    val at = meal?.at ?: now
    val source = meal?.source ?: MealSource.MANUAL
    val (date, time) = formatDateTime(at)
    val fields = MutableList(SHEET_MAX_FIELDS) { "" }
    fields[EditMealField.DATE] = date
    fields[EditMealField.TIME] = time
    if (meal != null) {
        fields[EditMealField.KCAL] = meal.kcal.toString()
        if (meal.description != null) fields[EditMealField.DESCRIPTION] = meal.description
        fields[EditMealField.PROTEIN] = formatGrams(meal.proteinG)
        fields[EditMealField.CARBS] = formatGrams(meal.carbsG)
        fields[EditMealField.FAT] = formatGrams(meal.fatG)
        fields[EditMealField.FIBER] = formatGrams(meal.fiberG)
        if (meal.sugarG != null) fields[EditMealField.SUGAR] = formatGrams(meal.sugarG!!)
    }
    return base.copy(
        fields = fields,
        recordId = meal?.id ?: 0L,
        source = source,
        editMeal = meal,
    )
}

fun sheetFormOpenEditWeight(entry: WeightEntry?, units: Units, now: Timestamp): SheetForm {
    val base = sheetFormOpen(SheetKind.EDIT_WEIGHT, units)
    val at = entry?.at ?: now
    val (date, time) = formatDateTime(at)
    val fields = MutableList(SHEET_MAX_FIELDS) { "" }
    fields[EditWeightField.DATE] = date
    fields[EditWeightField.TIME] = time
    if (entry != null) {
        fields[EditWeightField.WEIGHT] = String.format(
            Locale.ROOT,
            "%.1f",
            units.weightDisplay(entry.kg),
        )
    }
    return base.copy(
        fields = fields,
        recordId = entry?.id ?: 0L,
        editWeight = entry,
    )
}

fun sheetFormOpenEditFast(fast: Fast?, defaultTargetMin: Int, now: Timestamp): SheetForm {
    val base = sheetFormOpen(SheetKind.EDIT_FAST, Units.METRIC)
    val start = fast?.start ?: now
    val target = fast?.targetMin ?: defaultTargetMin
    val (startDate, startTime) = formatDateTime(start)
    val fields = MutableList(SHEET_MAX_FIELDS) { "" }
    fields[EditFastField.START_DATE] = startDate
    fields[EditFastField.START_TIME] = startTime
    if (fast?.end != null) {
        val (endDate, endTime) = formatDateTime(fast.end)
        fields[EditFastField.END_DATE] = endDate
        fields[EditFastField.END_TIME] = endTime
    }
    fields[EditFastField.TARGET_HOURS] = formatHoursField(target)
    return base.copy(
        fields = fields,
        recordId = fast?.id ?: 0L,
        editFast = fast ?: startFast(now, defaultTargetMin),
    )
}

