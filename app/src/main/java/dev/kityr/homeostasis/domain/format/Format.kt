package dev.kityr.homeostasis.domain.format

import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.time.monthShort
import dev.kityr.homeostasis.domain.time.shortName
import dev.kityr.homeostasis.domain.units.Units
import dev.kityr.homeostasis.domain.units.weightDisplay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

const val UNICODE_MINUS = "\u2212"
const val EM_DASH = "\u2014"
const val MIDDLE_DOT = "\u00B7"

fun cRound(value: Double): Long =
    if (value >= 0.0) floor(value + 0.5).toLong() else ceil(value - 0.5).toLong()

private fun withUnicodeMinus(text: String): String = text.replace('-', '\u2212')

fun fmtHms(ms: Long): String {
    val totalSeconds = (if (ms > 0) ms else 0) / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.ROOT, "%02d:%02d:%02d", hours, minutes, seconds)
}

fun fmtSpan(minutes: Long): String {
    val hours = minutes / 60
    val mins = minutes % 60
    return when {
        hours == 0L -> "$mins m"
        mins == 0L -> "$hours h"
        else -> "$hours h $mins m"
    }
}

fun fmtSignedSpan(minutes: Long): String {
    if (minutes == 0L) return "0 m"
    val sign = if (minutes > 0) "+" else UNICODE_MINUS
    return sign + fmtSpan(abs(minutes))
}

fun fmtRatioLabel(targetMin: Int): String {
    val target = targetMin.toLong()
    return if (target <= 24 * 60 && target % 60 == 0L) {
        "${target / 60}:${24 - target / 60}"
    } else {
        fmtSpan(target)
    }
}

fun fmtTimeOfDay(at: Timestamp): String {
    val minutes = at.localMinutes
    return String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)
}

fun fmtClock(now: Timestamp): String {
    val date = now.localDate
    return "${date.weekday().shortName} ${date.day} ${monthShort(date.month)} \u00B7 ${fmtTimeOfDay(now)}"
}

fun fmtGrouped(value: Long): String {
    val negative = value < 0
    val digits = abs(value).toString()
    val body = buildString {
        for (i in digits.indices) {
            if (i > 0 && (digits.length - i) % 3 == 0) append(',')
            append(digits[i])
        }
    }
    return if (negative) UNICODE_MINUS + body else body
}

fun fmtKcalRound(kcal: Double): String = fmtGrouped(cRound(kcal))

fun roundKcalUpTo100(kcal: Double): Double {
    if (!kcal.isFinite() || kcal <= 0.0) return 0.0
    return ceil(kcal / 100.0) * 100.0
}

fun fmtSignedKcal(kcal: Double): String {
    val rounded = cRound(kcal)
    return when {
        rounded == 0L -> "0 kcal"
        rounded > 0L -> "+${fmtGrouped(rounded)} kcal"
        else -> "${fmtGrouped(rounded)} kcal"
    }
}

fun fmtWeight(kg: Double, units: Units): String {
    val formatted = String.format(Locale.ROOT, "%.1f", units.weightDisplay(kg))
    return withUnicodeMinus(formatted)
}

fun fmtRate(rate: Double): String {
    val formatted = if (rate > 0.0) {
        String.format(Locale.ROOT, "+%.2f", rate)
    } else {
        String.format(Locale.ROOT, "%.2f", rate)
    }
    return withUnicodeMinus(formatted)
}

fun fmtDaysLeft(days: Int): String = when (days) {
    0 -> "last day"
    1 -> "1 day left"
    else -> "$days days left"
}

fun fmtClockForDate(date: LocalDate): String = "${date.weekday().shortName} ${date.day} ${monthShort(date.month)}"

fun backupExportName(now: Timestamp): String {
    val date = now.localDate
    val minutes = now.localMinutes
    return String.format(
        Locale.ROOT,
        "hs-%02d%02d%02d-%02d%02d.json",
        date.year % 100,
        date.month,
        date.day,
        minutes / 60,
        minutes % 60,
    )
}
