package dev.kityr.homeostasis.ui.form

import dev.kityr.homeostasis.domain.format.cRound
import dev.kityr.homeostasis.domain.model.AI_API_KEY_MAX
import dev.kityr.homeostasis.domain.model.AI_BASE_URL_MAX
import dev.kityr.homeostasis.domain.model.AI_MODEL_MAX
import dev.kityr.homeostasis.domain.model.ActivityLevel
import dev.kityr.homeostasis.domain.model.AiSettings
import dev.kityr.homeostasis.domain.model.FastMode
import dev.kityr.homeostasis.domain.model.GoalBasis
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.Sex
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.units.Units
import dev.kityr.homeostasis.domain.units.heightDisplay
import dev.kityr.homeostasis.domain.units.heightToCm
import dev.kityr.homeostasis.domain.units.weightDisplay
import dev.kityr.homeostasis.domain.units.weightToKg
import java.util.Locale

const val SETTINGS_FIELD_TEXT_MAX = 257

object SettingsField {
    const val BIRTH_DATE = 0
    const val HEIGHT = 1
    const val TARGET_WEIGHT = 2
    const val RATE = 3
    const val TARGET_DATE = 4
    const val FAST_TARGET = 5
    const val FAST_THRESHOLD = 6
    const val AI_BASE_URL = 7
    const val AI_API_KEY = 8
    const val AI_MODEL = 9
    const val ZERO_PASSWORD = 10
    const val RESET_CONFIRM = 11
    const val COUNT = 12
}

data class SettingsSubmission(
    val form: SettingsForm,
    val settings: Settings?,
)

data class SettingsForm(
    val draft: Settings = Settings.default(),
    val focus: Int = 0,
    val focusActive: Boolean = false,
    val fields: List<String> = List(SettingsField.COUNT) { "" },
    val error: String = "",
    val status: String = "",
    val healthStatus: String = "",
    val dataStatus: String = "",
    val resetRecordsOnly: Boolean = false,
) {
    fun fieldText(index: Int): String = fields.getOrElse(index) { "" }

    fun fieldIsNumeric(index: Int): Boolean =
        index != SettingsField.BIRTH_DATE &&
            index != SettingsField.TARGET_DATE &&
            index <= SettingsField.FAST_THRESHOLD

    fun fieldLabel(index: Int): String {
        val imperial = draft.units == Units.IMPERIAL
        return when (index) {
            SettingsField.BIRTH_DATE -> "BIRTH DATE"
            SettingsField.HEIGHT -> if (imperial) "HEIGHT (IN)" else "HEIGHT (CM)"
            SettingsField.TARGET_WEIGHT ->
                if (imperial) "TARGET WEIGHT (LB)" else "TARGET WEIGHT (KG)"
            SettingsField.RATE -> if (imperial) "RATE (LB/WK)" else "RATE (KG/WK)"
            SettingsField.TARGET_DATE -> "TARGET DATE"
            SettingsField.FAST_TARGET -> "FAST TARGET (H)"
            SettingsField.FAST_THRESHOLD -> "FAST THRESHOLD (H)"
            SettingsField.AI_BASE_URL -> "VLM BASE URL"
            SettingsField.AI_API_KEY -> "VLM API KEY"
            SettingsField.AI_MODEL -> "VLM MODEL"
            SettingsField.ZERO_PASSWORD -> "ZERO PASSWORD"
            SettingsField.RESET_CONFIRM -> "TYPE RESET TO CONFIRM"
            else -> ""
        }
    }

    fun fieldPlaceholder(index: Int): String {
        val imperial = draft.units == Units.IMPERIAL
        return when (index) {
            SettingsField.BIRTH_DATE -> "1990-01-01"
            SettingsField.HEIGHT -> if (imperial) "68.9" else "175.0"
            SettingsField.TARGET_WEIGHT -> if (imperial) "165.3" else "75.0"
            SettingsField.RATE -> if (imperial) "-1.10" else "-0.50"
            SettingsField.TARGET_DATE -> "2026-12-31"
            SettingsField.FAST_TARGET -> "16.0"
            SettingsField.FAST_THRESHOLD -> "12.0"
            SettingsField.AI_BASE_URL -> "https://api.openai.com/v1"
            SettingsField.AI_API_KEY -> "sk-..."
            SettingsField.AI_MODEL -> "gpt-4o-mini"
            SettingsField.ZERO_PASSWORD -> "optional zip password"
            SettingsField.RESET_CONFIRM -> "RESET"
            else -> ""
        }
    }

    fun setError(message: String): SettingsForm = copy(error = message)

    fun setStatus(message: String): SettingsForm = copy(status = message)

    fun setHealthStatus(message: String): SettingsForm = copy(healthStatus = message)

    fun setDataStatus(message: String): SettingsForm = copy(dataStatus = message)

    fun setResetRecordsOnly(recordsOnly: Boolean): SettingsForm {
        if (resetRecordsOnly == recordsOnly) return this
        return copy(
            resetRecordsOnly = recordsOnly,
            fields = fields.toMutableList().also { it[SettingsField.RESET_CONFIRM] = "" },
        )
    }

    fun resetConfirmed(): Boolean =
        fieldText(SettingsField.RESET_CONFIRM).trim() == "RESET"

    fun clearFieldText(index: Int): SettingsForm {
        if (index !in 0 until SettingsField.COUNT || fieldText(index).isEmpty()) return this
        return copy(fields = fields.toMutableList().also { it[index] = "" })
    }

    fun setFocus(index: Int): SettingsForm {
        val clamped = index.coerceIn(0, SettingsField.COUNT - 1)
        return copy(focus = clamped, focusActive = true)
    }

    fun focusNext(): SettingsForm =
        copy(focus = (focus + 1) % SettingsField.COUNT, focusActive = true)

    fun focusPrev(): SettingsForm =
        copy(focus = (focus + SettingsField.COUNT - 1) % SettingsField.COUNT, focusActive = true)

    fun setSex(sex: Sex): SettingsForm = copy(draft = draft.copy(profile = draft.profile.copy(sex = sex)))

    fun setActivity(activity: ActivityLevel): SettingsForm =
        copy(draft = draft.copy(profile = draft.profile.copy(activity = activity)))

    fun toggleHealth(): SettingsForm =
        copy(
            draft = draft.copy(
                profile = draft.profile.copy(healthConnect = !draft.profile.healthConnect),
            ),
        )

    fun setBasis(basis: GoalBasis): SettingsForm =
        copy(draft = draft.copy(goal = draft.goal.copy(basis = basis)))

    fun setMode(mode: FastMode): SettingsForm = copy(draft = draft.copy(mode = mode))

    fun setCalorieRounding(roundUp: Boolean): SettingsForm =
        copy(draft = draft.copy(roundCaloriesUp = roundUp))

    fun setFastingEnabled(enabled: Boolean): SettingsForm =
        copy(draft = draft.copy(features = draft.features.copy(fasting = enabled)))

    fun setWeighingEnabled(enabled: Boolean): SettingsForm =
        copy(draft = draft.copy(features = draft.features.copy(weighing = enabled)))

    fun setCaloriesEnabled(enabled: Boolean): SettingsForm =
        copy(draft = draft.copy(features = draft.features.copy(calories = enabled)))

    fun toggleHealthReadActive(): SettingsForm =
        copy(
            draft = draft.copy(
                health = draft.health.copy(
                    readActiveCalories = !draft.health.readActiveCalories,
                ),
            ),
        )

    fun toggleHealthReadWeight(): SettingsForm =
        copy(
            draft = draft.copy(
                health = draft.health.copy(readWeight = !draft.health.readWeight),
            ),
        )

    fun toggleHealthWriteWeight(): SettingsForm =
        copy(
            draft = draft.copy(
                health = draft.health.copy(writeWeight = !draft.health.writeWeight),
            ),
        )

    fun toggleHealthWriteNutrition(): SettingsForm =
        copy(
            draft = draft.copy(
                health = draft.health.copy(writeNutrition = !draft.health.writeNutrition),
            ),
        )

    fun aiSettings(): AiSettings = AiSettings(
        baseUrl = fieldText(SettingsField.AI_BASE_URL).take(AI_BASE_URL_MAX),
        apiKey = fieldText(SettingsField.AI_API_KEY).take(AI_API_KEY_MAX),
        model = fieldText(SettingsField.AI_MODEL).take(AI_MODEL_MAX),
    )

    fun heightCm(): Double {
        val parsed = parseStrictDouble(fieldText(SettingsField.HEIGHT))
        if (parsed != null) {
            val candidate = draft.units.heightToCm(parsed)
            if (candidate >= 50.0 && candidate <= 300.0) return candidate
        }
        return draft.profile.heightCm
    }

    fun setUnits(units: Units): SettingsForm {
        if (draft.units == units) return this
        val old = draft.units
        var heightCm = draft.profile.heightCm
        var targetKg = draft.goal.targetWeightKg
        var rateKg = draft.goal.rateKgPerWeek
        parseStrictDouble(fieldText(SettingsField.HEIGHT))?.let { heightCm = old.heightToCm(it) }
        parseStrictDouble(fieldText(SettingsField.TARGET_WEIGHT))?.let {
            targetKg = old.weightToKg(it)
        }
        parseStrictDouble(fieldText(SettingsField.RATE))?.let {
            rateKg = old.weightToKg(it)
        }
        val nextDraft = draft.copy(
            profile = draft.profile.copy(heightCm = heightCm),
            goal = draft.goal.copy(targetWeightKg = targetKg, rateKgPerWeek = rateKg),
            units = units,
        )
        val nextFields = fields.toMutableList()
        nextFields[SettingsField.HEIGHT] =
            String.format(Locale.ROOT, "%.1f", units.heightDisplay(heightCm))
        nextFields[SettingsField.TARGET_WEIGHT] =
            String.format(Locale.ROOT, "%.1f", units.weightDisplay(targetKg))
        nextFields[SettingsField.RATE] =
            String.format(Locale.ROOT, "%.2f", units.weightDisplay(rateKg))
        return copy(draft = nextDraft, fields = nextFields)
    }

    fun setFastPreset(hours: Int): SettingsForm {
        if (hours == 0 || hours > 24) return this
        val targetMin = hours * 60
        val nextFields = fields.toMutableList()
        nextFields[SettingsField.FAST_TARGET] = formatHours(targetMin)
        return copy(
            draft = draft.copy(fast = draft.fast.copy(targetMin = targetMin)),
            fields = nextFields,
        )
    }

    fun applyBmiPreset(bmiPreset: Double): SettingsForm {
        val meters = heightCm() / 100.0
        val kg = bmiPreset * meters * meters
        val nextFields = fields.toMutableList()
        nextFields[SettingsField.TARGET_WEIGHT] =
            String.format(Locale.ROOT, "%.1f", draft.units.weightDisplay(kg))
        return copy(
            draft = draft.copy(goal = draft.goal.copy(targetWeightKg = kg)),
            fields = nextFields,
        )
    }

    fun insertText(text: String): SettingsForm? {
        if (text.isEmpty()) return null
        val index = focus
        if (index !in 0 until SettingsField.COUNT) return null
        val current = fieldText(index)
        val next = filterAppend(index, current, text)
        if (next == current) return null
        return copy(
            fields = fields.toMutableList().also { it[index] = next },
            error = "",
        )
    }

    fun replaceFieldText(index: Int, raw: String): SettingsForm {
        if (index !in 0 until SettingsField.COUNT) return this
        val next = filterWhole(index, raw)
        if (next == fieldText(index)) return this
        return copy(
            fields = fields.toMutableList().also { it[index] = next },
            error = "",
        )
    }

    fun backspace(): SettingsForm? {
        val index = focus
        if (index !in 0 until SettingsField.COUNT) return null
        val current = fieldText(index)
        if (current.isEmpty()) return null
        val body = if (fieldIsNumeric(index) ||
            index == SettingsField.BIRTH_DATE ||
            index == SettingsField.TARGET_DATE
        ) {
            current.dropLast(1)
        } else {
            val end = current.offsetByCodePoints(0, current.codePointCount(0, current.length) - 1)
            current.substring(0, end)
        }
        return copy(fields = fields.toMutableList().also { it[index] = body })
    }

    fun submit(now: Timestamp): SettingsSubmission {
        val next = draft
        val units = next.units
        var error = ""

        val birth = LocalDate.parse(fieldText(SettingsField.BIRTH_DATE))
        if (birth == null) {
            error = "birth date must be YYYY-MM-DD"
        } else {
            val today = now.localDate
            if (birth > today) {
                error = "birth date cannot be in the future"
            } else if (birth.ageOn(today) > 150) {
                error = "birth date looks out of range"
            }
        }
        if (error.isNotEmpty()) return SettingsSubmission(setError(error), null)

        val heightDisplay = parseStrictDouble(fieldText(SettingsField.HEIGHT))
            ?: return SettingsSubmission(setError("height must be a number"), null)
        val heightCm = units.heightToCm(heightDisplay)
        if (!(heightCm >= 50.0 && heightCm <= 300.0)) {
            return SettingsSubmission(setError("height looks out of range"), null)
        }

        var targetKg = next.goal.targetWeightKg
        var rateKg = next.goal.rateKgPerWeek
        var targetDate = next.goal.targetDate
        if (next.features.weighing) {
            val targetDisplay = parseStrictDouble(fieldText(SettingsField.TARGET_WEIGHT))
                ?: return SettingsSubmission(setError("target weight must be a number"), null)
            targetKg = units.weightToKg(targetDisplay)
            if (!(targetKg >= 20.0 && targetKg <= 400.0)) {
                return SettingsSubmission(setError("target weight looks out of range"), null)
            }

            val rateDisplay = parseStrictDouble(fieldText(SettingsField.RATE))
                ?: return SettingsSubmission(setError("rate must be a number"), null)
            rateKg = units.weightToKg(rateDisplay)
            if (!(rateKg >= -5.0 && rateKg <= 5.0)) {
                return SettingsSubmission(setError("rate must be between -5 and 5"), null)
            }

            targetDate = LocalDate.parse(fieldText(SettingsField.TARGET_DATE))
                ?: return SettingsSubmission(setError("target date must be YYYY-MM-DD"), null)
        }

        var targetMin = next.fast.targetMin
        var thresholdMin = next.fast.thresholdMin
        if (next.features.fasting) {
            val targetHours = parseStrictDouble(fieldText(SettingsField.FAST_TARGET))
                ?: return SettingsSubmission(setError("fast target must be a number"), null)
            val thresholdHours = parseStrictDouble(fieldText(SettingsField.FAST_THRESHOLD))
                ?: return SettingsSubmission(setError("fast threshold must be a number"), null)
            if (targetHours <= 0.0 || targetHours > 24.0) {
                return SettingsSubmission(setError("fast target must be between 0 and 24 h"), null)
            }
            if (thresholdHours <= 0.0 || thresholdHours > 24.0) {
                return SettingsSubmission(
                    setError("fast threshold must be between 0 and 24 h"),
                    null,
                )
            }
            if (thresholdHours > targetHours) {
                return SettingsSubmission(setError("threshold cannot exceed target"), null)
            }
            targetMin = cRound(targetHours * 60.0).toInt()
            thresholdMin = cRound(thresholdHours * 60.0).toInt()
            if (targetMin == 0 || thresholdMin == 0) {
                return SettingsSubmission(setError("fast durations must be at least 1 minute"), null)
            }
        }

        val updated = next.copy(
            profile = next.profile.copy(birthDate = birth!!, heightCm = heightCm),
            goal = next.goal.copy(
                targetWeightKg = targetKg,
                rateKgPerWeek = rateKg,
                targetDate = targetDate,
            ),
            fast = next.fast.copy(targetMin = targetMin, thresholdMin = thresholdMin),
            ai = AiSettings(
                baseUrl = fieldText(SettingsField.AI_BASE_URL).take(AI_BASE_URL_MAX),
                apiKey = fieldText(SettingsField.AI_API_KEY).take(AI_API_KEY_MAX),
                model = fieldText(SettingsField.AI_MODEL).take(AI_MODEL_MAX),
            ),
        )
        return SettingsSubmission(copy(draft = updated, error = ""), updated)
    }

    private fun filterAppend(index: Int, current: String, text: String): String {
        val builder = StringBuilder(current)
        val dateField = index == SettingsField.BIRTH_DATE || index == SettingsField.TARGET_DATE
        val numeric = fieldIsNumeric(index)
        val allowMinus = index == SettingsField.RATE
        var hasDot = current.contains('.')
        for (c in text) {
            when {
                dateField -> {
                    if ((c in '0'..'9' || c == '-') && builder.length + 1 < SETTINGS_FIELD_TEXT_MAX) {
                        builder.append(c)
                    }
                }
                numeric -> {
                    if (builder.length + 1 >= SETTINGS_FIELD_TEXT_MAX) continue
                    when {
                        c in '0'..'9' -> builder.append(c)
                        c == '.' && !hasDot -> {
                            builder.append(c)
                            hasDot = true
                        }
                        c == '-' && allowMinus && builder.isEmpty() -> builder.append(c)
                    }
                }
                else -> {
                    val maxLen = textFieldMax(index)
                    if (c.code >= 0x20 && c.code != 0x7F && builder.length < maxLen) {
                        builder.append(c)
                    }
                }
            }
        }
        return builder.toString()
    }

    private fun filterWhole(index: Int, raw: String): String {
        val dateField = index == SettingsField.BIRTH_DATE || index == SettingsField.TARGET_DATE
        val numeric = fieldIsNumeric(index)
        val allowMinus = index == SettingsField.RATE
        val builder = StringBuilder()
        var hasDot = false
        for (c in raw) {
            when {
                dateField -> {
                    if ((c in '0'..'9' || c == '-') && builder.length + 1 < SETTINGS_FIELD_TEXT_MAX) {
                        builder.append(c)
                    }
                }
                numeric -> {
                    if (builder.length + 1 >= SETTINGS_FIELD_TEXT_MAX) continue
                    when {
                        c in '0'..'9' -> builder.append(c)
                        c == '.' && !hasDot -> {
                            builder.append(c)
                            hasDot = true
                        }
                        c == '-' && allowMinus && builder.isEmpty() -> builder.append(c)
                    }
                }
                else -> {
                    val maxLen = textFieldMax(index)
                    if (c.code >= 0x20 && c.code != 0x7F && builder.length < maxLen) {
                        builder.append(c)
                    }
                }
            }
        }
        return builder.toString()
    }

    private fun textFieldMax(index: Int): Int = when (index) {
        SettingsField.AI_BASE_URL -> AI_BASE_URL_MAX
        SettingsField.AI_API_KEY -> AI_API_KEY_MAX
        SettingsField.AI_MODEL -> AI_MODEL_MAX
        SettingsField.ZERO_PASSWORD -> 128
        SettingsField.RESET_CONFIRM -> 32
        else -> SETTINGS_FIELD_TEXT_MAX - 1
    }

    companion object {
        fun open(current: Settings): SettingsForm = SettingsForm(draft = current).fillTextFields()
    }

    private fun fillTextFields(): SettingsForm {
        val next = fields.toMutableList()
        next[SettingsField.BIRTH_DATE] = draft.profile.birthDate.format()
        next[SettingsField.HEIGHT] =
            String.format(Locale.ROOT, "%.1f", draft.units.heightDisplay(draft.profile.heightCm))
        next[SettingsField.TARGET_WEIGHT] =
            String.format(Locale.ROOT, "%.1f", draft.units.weightDisplay(draft.goal.targetWeightKg))
        next[SettingsField.RATE] =
            String.format(Locale.ROOT, "%.2f", draft.units.weightDisplay(draft.goal.rateKgPerWeek))
        next[SettingsField.TARGET_DATE] = draft.goal.targetDate.format()
        next[SettingsField.FAST_TARGET] = formatHours(draft.fast.targetMin)
        next[SettingsField.FAST_THRESHOLD] = formatHours(draft.fast.thresholdMin)
        next[SettingsField.AI_BASE_URL] = draft.ai.baseUrl
        next[SettingsField.AI_API_KEY] = draft.ai.apiKey
        next[SettingsField.AI_MODEL] = draft.ai.model
        next[SettingsField.ZERO_PASSWORD] = ""
        next[SettingsField.RESET_CONFIRM] = ""
        return copy(fields = next)
    }
}

private fun parseStrictDouble(text: String): Double? {
    if (text.isEmpty()) return null
    val value = text.toDoubleOrNull() ?: return null
    return if (value.isFinite()) value else null
}

private fun formatHours(minutes: Int): String =
    if (minutes % 60 == 0) "${minutes / 60}.0" else String.format(Locale.ROOT, "%.1f", minutes / 60.0)
