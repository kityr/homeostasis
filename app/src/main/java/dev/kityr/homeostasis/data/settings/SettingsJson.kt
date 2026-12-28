package dev.kityr.homeostasis.data.settings

import dev.kityr.homeostasis.domain.model.AI_API_KEY_MAX
import dev.kityr.homeostasis.domain.model.AI_BASE_URL_MAX
import dev.kityr.homeostasis.domain.model.AI_MODEL_MAX
import dev.kityr.homeostasis.domain.model.ActivityLevel
import dev.kityr.homeostasis.domain.model.AiSettings
import dev.kityr.homeostasis.domain.model.FastMode
import dev.kityr.homeostasis.domain.model.FastSettings
import dev.kityr.homeostasis.domain.model.FeatureToggles
import dev.kityr.homeostasis.domain.model.Goal
import dev.kityr.homeostasis.domain.model.GoalBasis
import dev.kityr.homeostasis.domain.model.HealthSettings
import dev.kityr.homeostasis.domain.model.Profile
import dev.kityr.homeostasis.domain.model.SETTINGS_VERSION
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.Sex
import dev.kityr.homeostasis.domain.model.WeekBudget
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.units.Units
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

private val json = Json { encodeDefaults = true }

private fun sexString(sex: Sex) = if (sex == Sex.FEMALE) "female" else "male"

private fun activityString(activity: ActivityLevel): String = when (activity) {
    ActivityLevel.LIGHT -> "light"
    ActivityLevel.MODERATE -> "moderate"
    ActivityLevel.ACTIVE -> "active"
    ActivityLevel.VERY_ACTIVE -> "very_active"
    ActivityLevel.SEDENTARY -> "sedentary"
}

private fun basisString(basis: GoalBasis) = if (basis == GoalBasis.DATE) "date" else "rate"

private fun modeString(mode: FastMode) = if (mode == FastMode.CLASSIC) "classic" else "meal_log"

private fun unitsString(units: Units) = if (units == Units.IMPERIAL) "imperial" else "metric"

fun settingsJsonObject(settings: Settings): JsonObject = buildJsonObject {
        put("version", SETTINGS_VERSION)
        put("onboarding_complete", settings.onboardingComplete)
        put(
            "profile",
            buildJsonObject {
                put("birth_date", settings.profile.birthDate.format())
                put("sex", sexString(settings.profile.sex))
                put("height_cm", settings.profile.heightCm)
                put("activity", activityString(settings.profile.activity))
                put("health_connect", settings.profile.healthConnect)
            },
        )
        put(
            "health",
            buildJsonObject {
                put("read_active_calories", settings.health.readActiveCalories)
                put("read_weight", settings.health.readWeight)
                put("write_weight", settings.health.writeWeight)
                put("write_nutrition", settings.health.writeNutrition)
            },
        )
        put(
            "goal",
            buildJsonObject {
                put("target_weight_kg", settings.goal.targetWeightKg)
                put("rate_kg_per_week", settings.goal.rateKgPerWeek)
                put("target_date", settings.goal.targetDate.format())
                put("basis", basisString(settings.goal.basis))
            },
        )
        put("mode", modeString(settings.mode))
        put("units", unitsString(settings.units))
        put("round_calories_up", settings.roundCaloriesUp)
        put(
            "features",
            buildJsonObject {
                put("fasting", settings.features.fasting)
                put("weighing", settings.features.weighing)
                put("calories", settings.features.calories)
            },
        )
        put(
            "fast",
            buildJsonObject {
                put("target_min", settings.fast.targetMin)
                put("threshold_min", settings.fast.thresholdMin)
            },
        )
        put(
            "ai",
            buildJsonObject {
                put("base_url", settings.ai.baseUrl)
                put("api_key", settings.ai.apiKey)
                put("model", settings.ai.model)
            },
        )
        if (settings.weekBudget.present && settings.weekBudget.weekStart != null) {
            put(
                "week_budget",
                buildJsonObject {
                    put("week_start", settings.weekBudget.weekStart.format())
                    put("daily_budget_kcal", settings.weekBudget.dailyBudgetKcal)
                },
            )
        } else {
            put("week_budget", JsonNull)
        }
}

fun settingsToJson(settings: Settings): String =
    json.encodeToString(JsonObject.serializer(), settingsJsonObject(settings))

private fun getString(obj: JsonObject, key: String): String? {
    val value = obj[key]
    if (value is JsonPrimitive && value.isString) return value.content
    return null
}

private fun getReal(obj: JsonObject, key: String): Double? {
    val value = obj[key]
    if (value !is JsonPrimitive || value.isString) return null
    val number = value.doubleOrNull ?: return null
    return if (number.isFinite()) number else null
}

private fun getBool(obj: JsonObject, key: String): Boolean? {
    val value = obj[key]
    if (value !is JsonPrimitive || value.isString) return null
    return when (value.content) {
        "true" -> true
        "false" -> false
        else -> null
    }
}

private fun getDate(obj: JsonObject, key: String): LocalDate? =
    getString(obj, key)?.let { LocalDate.parse(it) }

private fun truncate(text: String, maxChars: Int): String =
    if (text.length <= maxChars) text else text.substring(0, maxChars)

fun settingsFromJson(text: String?): Settings? {
    if (text == null) return null
    val root = try {
        json.parseToJsonElement(text)
    } catch (_: Exception) {
        return null
    }
    if (root !is JsonObject) return null

    val versionElement = root["version"]
    if (versionElement != null) {
        val version = (versionElement as? JsonPrimitive)
            ?.takeIf { !it.isString }
            ?.content
            ?.toIntOrNull()
        if (version == null || version < 1 || version > SETTINGS_VERSION) return null
    }

    var s = Settings.default()

    val profile = root["profile"] as? JsonObject
    if (profile != null) {
        val birthDate = getDate(profile, "birth_date") ?: s.profile.birthDate
        val sex = getString(profile, "sex")?.let {
            if (it == "female") Sex.FEMALE else Sex.MALE
        } ?: s.profile.sex
        val height = getReal(profile, "height_cm") ?: s.profile.heightCm
        val activity = getString(profile, "activity")?.let { value ->
            when (value) {
                "light" -> ActivityLevel.LIGHT
                "moderate" -> ActivityLevel.MODERATE
                "active" -> ActivityLevel.ACTIVE
                "very_active" -> ActivityLevel.VERY_ACTIVE
                else -> ActivityLevel.SEDENTARY
            }
        } ?: s.profile.activity
        val healthConnect = getBool(profile, "health_connect") ?: s.profile.healthConnect
        s = s.copy(
            profile = Profile(
                birthDate = birthDate,
                sex = sex,
                heightCm = height,
                activity = activity,
                healthConnect = healthConnect,
            ),
        )
    }

    val health = root["health"] as? JsonObject
    if (health != null) {
        s = s.copy(
            health = HealthSettings(
                readActiveCalories = getBool(health, "read_active_calories")
                    ?: s.health.readActiveCalories,
                readWeight = getBool(health, "read_weight") ?: s.health.readWeight,
                writeWeight = getBool(health, "write_weight") ?: s.health.writeWeight,
                writeNutrition = getBool(health, "write_nutrition") ?: s.health.writeNutrition,
            ),
        )
    }

    val goal = root["goal"] as? JsonObject
    if (goal != null) {
        s = s.copy(
            goal = Goal(
                targetWeightKg = getReal(goal, "target_weight_kg") ?: s.goal.targetWeightKg,
                rateKgPerWeek = getReal(goal, "rate_kg_per_week") ?: s.goal.rateKgPerWeek,
                targetDate = getDate(goal, "target_date") ?: s.goal.targetDate,
                basis = getString(goal, "basis")?.let {
                    if (it == "date") GoalBasis.DATE else GoalBasis.RATE
                } ?: s.goal.basis,
            ),
        )
    }

    getBool(root, "onboarding_complete")?.let {
        s = s.copy(onboardingComplete = it)
    }

    getString(root, "mode")?.let {
        s = s.copy(mode = if (it == "classic") FastMode.CLASSIC else FastMode.MEAL_LOG)
    }
    getString(root, "units")?.let {
        s = s.copy(units = if (it == "imperial") Units.IMPERIAL else Units.METRIC)
    }

    getBool(root, "round_calories_up")?.let {
        s = s.copy(roundCaloriesUp = it)
    }

    val features = root["features"] as? JsonObject
    if (features != null) {
        s = s.copy(
            features = FeatureToggles(
                fasting = getBool(features, "fasting") ?: s.features.fasting,
                weighing = getBool(features, "weighing") ?: s.features.weighing,
                calories = getBool(features, "calories") ?: s.features.calories,
            ),
        )
    }

    val fast = root["fast"] as? JsonObject
    if (fast != null) {
        val target = getReal(fast, "target_min")?.let { if (it >= 0.0 && it <= 4294967295.0) it.toInt() else null }
            ?: s.fast.targetMin
        val threshold = getReal(fast, "threshold_min")?.let { if (it >= 0.0 && it <= 4294967295.0) it.toInt() else null }
            ?: s.fast.thresholdMin
        s = s.copy(fast = FastSettings(targetMin = target, thresholdMin = threshold))
    }

    val ai = root["ai"] as? JsonObject
    if (ai != null) {
        s = s.copy(
            ai = AiSettings(
                baseUrl = getString(ai, "base_url")?.let { truncate(it, AI_BASE_URL_MAX) } ?: s.ai.baseUrl,
                apiKey = getString(ai, "api_key")?.let { truncate(it, AI_API_KEY_MAX) } ?: s.ai.apiKey,
                model = getString(ai, "model")?.let { truncate(it, AI_MODEL_MAX) } ?: s.ai.model,
            ),
        )
    }

    val wb = root["week_budget"] as? JsonObject
    if (wb != null) {
        val weekStart = getDate(wb, "week_start")
        val budget = getReal(wb, "daily_budget_kcal")
        if (weekStart != null && budget != null) {
            s = s.copy(
                weekBudget = WeekBudget(
                    present = true,
                    weekStart = weekStart,
                    dailyBudgetKcal = budget,
                ),
            )
        }
    } else {
        s = s.copy(weekBudget = s.weekBudget.copy(present = false))
    }

    return s
}

@Suppress("unused")
private fun jsonElementType(element: JsonElement): String = element.javaClass.simpleName
