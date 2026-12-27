package dev.kityr.homeostasis.data.store

typealias Row = List<Any?>

interface SqlDriver {
    fun exec(sql: String)
    fun query(sql: String, args: List<Any?> = emptyList()): List<Row>
    fun update(sql: String, args: List<Any?> = emptyList()): Int
    fun insert(sql: String, args: List<Any?> = emptyList()): Long
    fun close()
}

interface SqlDriverFactory {
    fun open(path: String): SqlDriver?
    fun openMemory(): SqlDriver?
}

fun Row.raw(index: Int): Any? = getOrNull(index)

fun Row.asLong(index: Int): Long = when (val v = raw(index)) {
    null -> 0L
    is Number -> v.toLong()
    is String -> v.toLongOrNull() ?: 0L
    else -> 0L
}

fun Row.asInt(index: Int): Int = asLong(index).toInt()

fun Row.asDouble(index: Int): Double = when (val v = raw(index)) {
    null -> 0.0
    is Number -> v.toDouble()
    is String -> v.toDoubleOrNull() ?: 0.0
    else -> 0.0
}

fun Row.asString(index: Int): String? = raw(index)?.toString()

fun Row.isNull(index: Int): Boolean = raw(index) == null

fun truncateDbText(text: String?, maxChars: Int): String? =
    if (text == null || text.length <= maxChars) text else text.substring(0, maxChars)
