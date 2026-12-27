package dev.kityr.homeostasis.domain.energy

import dev.kityr.homeostasis.domain.model.ActivityLevel
import dev.kityr.homeostasis.domain.model.Profile
import dev.kityr.homeostasis.domain.model.Sex
import dev.kityr.homeostasis.domain.time.LocalDate

const val HC_MEAN_WINDOW_DAYS = 14
const val HC_MEDIAN_WINDOW_DAYS = 7
const val HC_MEAN_MIN_DAYS = 7

const val BMI_UNDERWEIGHT_MAX = 18.5
const val BMI_NORMAL_MAX = 25.0
const val BMI_OVERWEIGHT_MAX = 30.0
const val BMI_PRESET_LOW = 18.5
const val BMI_PRESET_TARGET = 22.0
const val BMI_PRESET_HIGH = 24.9

enum class BmiCategory { UNDERWEIGHT, NORMAL, OVERWEIGHT, OBESE }

enum class TdeeSource { MULTIPLIER, HEALTH_CONNECT_MEAN, HEALTH_CONNECT_MEDIAN }

data class Tdee(
    val bmrKcal: Double,
    val activeKcal: Double,
    val tdeeKcal: Double,
    val source: TdeeSource,
)

data class ActiveCalorieDay(val date: LocalDate, val kcal: Double)

data class GoalWeightPresets(
    val bmi18_5: Double,
    val bmi22: Double,
    val bmi24_9: Double,
)

private val ACTIVITY_MULTIPLIERS = doubleArrayOf(1.2, 1.375, 1.55, 1.725, 1.9)

fun activityMultiplier(activity: ActivityLevel): Double =
    ACTIVITY_MULTIPLIERS[activity.ordinal.coerceIn(0, 4)]

fun mifflinStJeor(sex: Sex, weightKg: Double, heightCm: Double, age: Int): Double {
    val base = 10.0 * weightKg + 6.25 * heightCm - 5.0 * age
    return if (sex == Sex.FEMALE) base - 161.0 else base + 5.0
}

fun profileAge(profile: Profile, today: LocalDate): Int = profile.birthDate.ageOn(today)

fun profileBmr(profile: Profile, weightKg: Double, today: LocalDate): Double =
    mifflinStJeor(profile.sex, weightKg, profile.heightCm, profileAge(profile, today))

fun bmi(weightKg: Double, heightCm: Double): Double {
    val m = heightCm / 100.0
    return weightKg / (m * m)
}

fun bmiCategory(bmiValue: Double): BmiCategory = when {
    bmiValue < BMI_UNDERWEIGHT_MAX -> BmiCategory.UNDERWEIGHT
    bmiValue < BMI_NORMAL_MAX -> BmiCategory.NORMAL
    bmiValue < BMI_OVERWEIGHT_MAX -> BmiCategory.OVERWEIGHT
    else -> BmiCategory.OBESE
}

fun healthyWeightRange(heightCm: Double): Pair<Double, Double> {
    val h = heightCm / 100.0
    val area = h * h
    return BMI_UNDERWEIGHT_MAX * area to BMI_PRESET_HIGH * area
}

fun goalWeightPresets(heightCm: Double): GoalWeightPresets {
    val h = heightCm / 100.0
    val area = h * h
    return GoalWeightPresets(
        bmi18_5 = BMI_PRESET_LOW * area,
        bmi22 = BMI_PRESET_TARGET * area,
        bmi24_9 = BMI_PRESET_HIGH * area,
    )
}

fun multiplierTdee(bmrKcal: Double, activity: ActivityLevel): Tdee {
    val multiplier = activityMultiplier(activity)
    return Tdee(
        bmrKcal = bmrKcal,
        activeKcal = bmrKcal * (multiplier - 1.0),
        tdeeKcal = bmrKcal * multiplier,
        source = TdeeSource.MULTIPLIER,
    )
}

fun healthConnectActiveKcal(
    samples: List<ActiveCalorieDay>,
    today: LocalDate,
): Pair<Double, TdeeSource>? {
    val start14 = today.addDays(-(HC_MEAN_WINDOW_DAYS - 1))
    val start7 = today.addDays(-(HC_MEDIAN_WINDOW_DAYS - 1))

    val daily = LinkedHashMap<LocalDate, Double>()
    for (sample in samples) {
        if (sample.date > today || sample.date < start14) continue
        if (!sample.kcal.isFinite() || sample.kcal < 0.0) continue
        daily[sample.date] = (daily[sample.date] ?: 0.0) + sample.kcal
    }

    if (daily.size >= HC_MEAN_MIN_DAYS) {
        val mean = daily.values.sum() / daily.size.toDouble()
        return mean to TdeeSource.HEALTH_CONNECT_MEAN
    }

    val weekValues = daily.entries
        .filter { it.key >= start7 }
        .map { it.value }
        .sorted()
    if (weekValues.isNotEmpty()) {
        val n = weekValues.size
        val median = if (n % 2 == 1) {
            weekValues[n / 2]
        } else {
            (weekValues[n / 2 - 1] + weekValues[n / 2]) / 2.0
        }
        return median to TdeeSource.HEALTH_CONNECT_MEDIAN
    }
    return null
}

fun profileTdee(
    profile: Profile,
    weightKg: Double,
    today: LocalDate,
    activeCalories: List<ActiveCalorieDay> = emptyList(),
): Tdee {
    val bmrKcal = profileBmr(profile, weightKg, today)
    if (profile.healthConnect && activeCalories.isNotEmpty()) {
        val result = healthConnectActiveKcal(activeCalories, today)
        if (result != null) {
            val (active, source) = result
            return Tdee(
                bmrKcal = bmrKcal,
                activeKcal = active,
                tdeeKcal = bmrKcal + active,
                source = source,
            )
        }
    }
    return multiplierTdee(bmrKcal, profile.activity)
}
