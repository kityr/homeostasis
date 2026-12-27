package dev.kityr.homeostasis.domain.units

const val KG_PER_LB = 0.45359237
const val CM_PER_INCH = 2.54

enum class Units(val weightUnit: String, val heightUnit: String) {
    METRIC("kg", "cm"),
    IMPERIAL("lb", "in"),
}

fun Units.weightDisplay(kg: Double): Double =
    if (this == Units.IMPERIAL) kg / KG_PER_LB else kg

fun Units.weightToKg(display: Double): Double =
    if (this == Units.IMPERIAL) display * KG_PER_LB else display

fun Units.heightDisplay(cm: Double): Double =
    if (this == Units.IMPERIAL) cm / CM_PER_INCH else cm

fun Units.heightToCm(display: Double): Double =
    if (this == Units.IMPERIAL) display * CM_PER_INCH else display
