package dev.kityr.homeostasis.domain.time

const val MS_PER_MINUTE: Long = 60_000L
const val MS_PER_DAY: Long = 86_400_000L
const val MINUTES_PER_DAY: Int = 1440

data class Timestamp(
    val epochMs: Long,
    val offsetMin: Int,
) {
    val localMs: Long
        get() = epochMs + offsetMin.toLong() * MS_PER_MINUTE

    val localDay: Int
        get() = Math.floorDiv(localMs, MS_PER_DAY).toInt()

    val localDate: LocalDate
        get() = LocalDate.fromDays(localDay)

    val localMinutes: Int
        get() = (Math.floorMod(localMs, MS_PER_DAY) / MS_PER_MINUTE).toInt()

    fun isoWeekStart(): LocalDate = localDate.isoWeekStart()

    fun isoWeek(): IsoWeek = localDate.isoWeek()

    fun elapsedMsSince(earlier: Timestamp): Long = epochMs - earlier.epochMs

    companion object {
        fun fromLocalDateMinutes(
            date: LocalDate,
            minutes: Long,
            offsetMin: Int,
        ): Timestamp {
            val localMs =
                date.dayNumber.toLong() * MS_PER_DAY + minutes * MS_PER_MINUTE
            return Timestamp(
                epochMs = localMs - offsetMin.toLong() * MS_PER_MINUTE,
                offsetMin = offsetMin,
            )
        }

        fun fromLocalDate(
            date: LocalDate,
            hour: Int,
            minute: Int,
            offsetMin: Int,
        ): Timestamp = fromLocalDateMinutes(date, hour.toLong() * 60 + minute, offsetMin)

        fun parseLocalDateTime(
            dateText: String?,
            timeText: String?,
            offsetMin: Int,
        ): Timestamp? {
            if (dateText == null || timeText == null) return null
            val date = LocalDate.parse(dateText) ?: return null
            val p = LocalTimeParser(timeText)
            p.skipSpaces()
            val hour = p.readTwoDigits() ?: return null
            if (p.current() != ':') return null
            p.advance()
            val minute = p.readTwoDigits() ?: return null
            p.skipSpaces()
            if (!p.atEnd()) return null
            if (hour > 23 || minute > 59) return null
            return fromLocalDate(date, hour, minute, offsetMin)
        }
    }
}

private class LocalTimeParser(private val text: String) {
    private var index = 0

    fun current(): Char? = text.getOrNull(index)

    fun advance() {
        index++
    }

    fun atEnd(): Boolean = index >= text.length

    fun skipSpaces() {
        while (current() == ' ') index++
    }

    fun readTwoDigits(): Int? {
        if (current()?.isDigit() != true) return null
        var value = 0
        var digits = 0
        while (current()?.isDigit() == true && digits < 2) {
            value = value * 10 + (current()!! - '0')
            index++
            digits++
        }
        return if (digits > 0) value else null
    }
}

enum class Weekday {
    MON,
    TUE,
    WED,
    THU,
    FRI,
    SAT,
    SUN,
}

data class IsoWeek(val year: Int, val week: Int)

data class LocalDate(
    val year: Int,
    val month: Int,
    val day: Int,
) : Comparable<LocalDate> {
    val dayNumber: Int
        get() = daysFromCivil(year, month, day)

    fun weekday(): Weekday {
        val idx = Math.floorMod(dayNumber.toLong() + 3, 7L).toInt()
        return Weekday.entries[idx]
    }

    fun isoWeekStart(): LocalDate = addDays(-weekday().ordinal)

    fun isoWeekEnd(): LocalDate = isoWeekStart().addDays(6)

    fun isoWeek(): IsoWeek {
        val thursday = addDays(3 - weekday().ordinal)
        val jan1 = LocalDate(thursday.year, 1, 1)
        return IsoWeek(
            year = thursday.year,
            week = (thursday.dayNumber - jan1.dayNumber) / 7 + 1,
        )
    }

    fun addDays(days: Int): LocalDate = fromDays(dayNumber + days)

    fun daysSince(earlier: LocalDate): Int = dayNumber - earlier.dayNumber

    fun ageOn(today: LocalDate): Int {
        var age = today.year - year
        if (today.month < month || (today.month == month && today.day < day)) age--
        return age
    }

    fun format(): String =
        "%04d-%02d-%02d".format(year, month, day)

    override fun compareTo(other: LocalDate): Int = when {
        year != other.year -> year.compareTo(other.year)
        month != other.month -> month.compareTo(other.month)
        else -> day.compareTo(other.day)
    }

    companion object {
        fun of(year: Int, month: Int, day: Int): LocalDate = LocalDate(year, month, day)

        fun fromDays(days: Int): LocalDate {
            var z = days + 719468
            val era = (if (z >= 0) z else z - 146096) / 146097
            val doe = (z - era * 146097).toLong()
            val yoe = ((doe - doe / 1460 + doe / 36524 - doe / 146096) / 365).toInt()
            val y = yoe + era * 400
            val doy = (doe - (365L * yoe + yoe / 4 - yoe / 100)).toInt()
            val mp = (5 * doy + 2) / 153
            val d = doy - (153 * mp + 2) / 5 + 1
            val m = if (mp < 10) mp + 3 else mp - 9
            return LocalDate(y + if (m <= 2) 1 else 0, m, d)
        }

        fun isoWeekStartDate(week: IsoWeek): LocalDate =
            LocalDate(week.year, 1, 4).isoWeekStart().addDays((week.week - 1) * 7)

        fun parse(input: String?): LocalDate? {
            if (input == null) return null
            var i = 0
            fun skipSpaces() {
                while (i < input.length && input[i] == ' ') i++
            }
            fun readInt(): Int? {
                skipSpaces()
                val start = i
                if (i < input.length && (input[i] == '+' || input[i] == '-')) i++
                val digitsStart = i
                while (i < input.length && input[i] in '0'..'9') i++
                if (i == digitsStart) return null
                return input.substring(start, i).toIntOrNull()
            }
            val year = readInt() ?: return null
            if (i >= input.length || input[i] != '-') return null
            i++
            val month = readInt() ?: return null
            if (i >= input.length || input[i] != '-') return null
            i++
            val day = readInt() ?: return null
            if (i != input.length) return null
            if (month !in 1..12 || day !in 1..31) return null
            val date = LocalDate(year, month, day)
            return if (fromDays(date.dayNumber) == date) date else null
        }
    }
}

val Weekday.shortName: String
    get() = when (this) {
        Weekday.MON -> "mon"
        Weekday.TUE -> "tue"
        Weekday.WED -> "wed"
        Weekday.THU -> "thu"
        Weekday.FRI -> "fri"
        Weekday.SAT -> "sat"
        Weekday.SUN -> "sun"
    }

fun monthShort(month: Int): String = when (month) {
    1 -> "jan"
    2 -> "feb"
    3 -> "mar"
    4 -> "apr"
    5 -> "may"
    6 -> "jun"
    7 -> "jul"
    8 -> "aug"
    9 -> "sep"
    10 -> "oct"
    11 -> "nov"
    12 -> "dec"
    else -> "???"
}

private fun daysFromCivil(year: Int, month: Int, day: Int): Int {
    val y = year - if (month <= 2) 1 else 0
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val m = month.toUInt()
    val doy = (153u * (if (m > 2u) m - 3u else m + 9u) + 2u) / 5u + day.toUInt() - 1u
    val doe = yoe.toUInt() * 365u + yoe.toUInt() / 4u - yoe.toUInt() / 100u + doy
    return era * 146097 + doe.toInt() - 719468
}

