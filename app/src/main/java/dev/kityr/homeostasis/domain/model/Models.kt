package dev.kityr.homeostasis.domain.model

import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.units.Units

const val MEAL_DESCRIPTION_MAX = 200
const val FAST_NOTES_MAX = 1024
const val FAST_MOOD_MAX = 256
const val MOOD_NOTE_MAX = 1024
const val AI_BASE_URL_MAX = 256
const val AI_API_KEY_MAX = 256
const val AI_MODEL_MAX = 128

const val BACKUP_FORMAT = "homeostasis-backup"
const val BACKUP_VERSION = 1
const val SETTINGS_VERSION = 1

enum class MealSource { MANUAL, AI }

data class Meal(
    val id: Long = 0,
    val at: Timestamp,
    val description: String? = null,
    val kcal: Int,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fatG: Double = 0.0,
    val fiberG: Double = 0.0,
    val sugarG: Double? = null,
    val source: MealSource = MealSource.MANUAL,
) {
    companion object {
        fun manual(at: Timestamp, kcal: Int): Meal =
            Meal(at = at, kcal = kcal, source = MealSource.MANUAL)
    }
}

data class WeightEntry(
    val id: Long = 0,
    val at: Timestamp,
    val kg: Double,
)

enum class FastOrigin { MANUAL, ZERO, DERIVED }

data class Fast(
    val id: Long = 0,
    val start: Timestamp,
    val end: Timestamp? = null,
    val targetMin: Int = 16 * 60,
    val origin: FastOrigin = FastOrigin.MANUAL,
    val notes: String? = null,
    val mood: String? = null,
) {
    val isOpen: Boolean get() = end == null

    fun durationMs(now: Timestamp): Long {
        val endMs = end?.epochMs ?: now.epochMs
        val d = endMs - start.epochMs
        return if (d > 0) d else 0
    }

    fun durationMin(now: Timestamp): Int = (durationMs(now) / 60_000L).toInt()
}

data class MoodEntry(
    val id: Long = 0,
    val at: Timestamp,
    val emotion: Int,
    val note: String? = null,
)

enum class Sex { MALE, FEMALE }

enum class ActivityLevel { SEDENTARY, LIGHT, MODERATE, ACTIVE, VERY_ACTIVE }

data class Profile(
    val birthDate: LocalDate,
    val sex: Sex,
    val heightCm: Double,
    val activity: ActivityLevel,
    val healthConnect: Boolean,
) {
    companion object {
        fun default(): Profile = Profile(
            birthDate = LocalDate.of(1990, 1, 1),
            sex = Sex.MALE,
            heightCm = 175.0,
            activity = ActivityLevel.MODERATE,
            healthConnect = false,
        )
    }
}

data class HealthSettings(
    val readActiveCalories: Boolean,
    val readWeight: Boolean,
    val writeWeight: Boolean,
    val writeNutrition: Boolean,
) {
    companion object {
        fun default(): HealthSettings = HealthSettings(
            readActiveCalories = true,
            readWeight = true,
            writeWeight = false,
            writeNutrition = false,
        )
    }
}

enum class GoalBasis { RATE, DATE }

data class Goal(
    val targetWeightKg: Double,
    val rateKgPerWeek: Double,
    val targetDate: LocalDate,
    val basis: GoalBasis,
) {
    companion object {
        fun default(): Goal = Goal(
            targetWeightKg = 75.0,
            rateKgPerWeek = -0.5,
            targetDate = LocalDate.of(2026, 12, 31),
            basis = GoalBasis.RATE,
        )
    }
}

enum class FastMode { CLASSIC, MEAL_LOG }

data class FastSettings(
    val targetMin: Int,
    val thresholdMin: Int,
) {
    companion object {
        fun default(): FastSettings = FastSettings(targetMin = 16 * 60, thresholdMin = 12 * 60)
    }
}

data class AiSettings(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
) {
    companion object {
        fun default(): AiSettings = AiSettings(
            baseUrl = "https://api.openai.com/v1",
            apiKey = "",
            model = "gpt-4o-mini",
        )
    }
}

data class WeekBudget(
    val present: Boolean = false,
    val weekStart: LocalDate? = null,
    val dailyBudgetKcal: Double = 0.0,
)

data class FeatureToggles(
    val fasting: Boolean = true,
    val weighing: Boolean = true,
    val calories: Boolean = true,
) {
    companion object {
        fun default(): FeatureToggles = FeatureToggles()
    }
}

data class Settings(
    val profile: Profile,
    val health: HealthSettings,
    val goal: Goal,
    val mode: FastMode,
    val units: Units,
    val fast: FastSettings,
    val ai: AiSettings,
    val weekBudget: WeekBudget,
    val roundCaloriesUp: Boolean = true,
    val features: FeatureToggles = FeatureToggles(),
    val onboardingComplete: Boolean = true,
) {
    companion object {
        fun default(): Settings = Settings(
            profile = Profile.default(),
            health = HealthSettings.default(),
            goal = Goal.default(),
            mode = FastMode.MEAL_LOG,
            units = Units.METRIC,
            fast = FastSettings.default(),
            ai = AiSettings.default(),
            weekBudget = WeekBudget(),
            roundCaloriesUp = true,
            features = FeatureToggles.default(),
            onboardingComplete = true,
        )
    }
}
