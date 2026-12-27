package dev.kityr.homeostasis.data.store

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteStatement
import java.io.File

class AndroidSqlDriver private constructor(private val db: SQLiteDatabase) : SqlDriver {
    override fun exec(sql: String) {
        for (statement in splitStatements(sql)) {
            db.execSQL(statement)
        }
    }

    override fun query(sql: String, args: List<Any?>): List<Row> {
        val selectionArgs = Array(args.size) { index ->
            val value = args[index]
            if (value == null) "" else value.toString()
        }
        val rows = ArrayList<Row>()
        db.rawQuery(sql, selectionArgs).use { cursor ->
            while (cursor.moveToNext()) {
                val row = ArrayList<Any?>(cursor.columnCount)
                for (i in 0 until cursor.columnCount) {
                    row.add(readColumn(cursor, i))
                }
                rows.add(row)
            }
        }
        return rows
    }

    override fun update(sql: String, args: List<Any?>): Int {
        val statement = db.compileStatement(sql)
        try {
            bind(statement, args)
            return statement.executeUpdateDelete()
        } finally {
            statement.close()
        }
    }

    override fun insert(sql: String, args: List<Any?>): Long {
        val statement = db.compileStatement(sql)
        try {
            bind(statement, args)
            return statement.executeInsert()
        } finally {
            statement.close()
        }
    }

    override fun close() {
        db.close()
    }

    private fun bind(statement: SQLiteStatement, args: List<Any?>) {
        for ((index, value) in args.withIndex()) {
            val position = index + 1
            when (value) {
                null -> statement.bindNull(position)
                is Boolean -> statement.bindLong(position, if (value) 1L else 0L)
                is Int -> statement.bindLong(position, value.toLong())
                is Long -> statement.bindLong(position, value)
                is Double -> statement.bindDouble(position, value)
                is Float -> statement.bindDouble(position, value.toDouble())
                else -> statement.bindString(position, value.toString())
            }
        }
    }

    private fun readColumn(cursor: Cursor, index: Int): Any? = when (cursor.getType(index)) {
        Cursor.FIELD_TYPE_NULL -> null
        Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(index)
        Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(index)
        Cursor.FIELD_TYPE_STRING -> cursor.getString(index)
        Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(index)
        else -> cursor.getString(index)
    }

    companion object {
        fun open(path: String): SqlDriver {
            val parent = File(path).parentFile
            if (parent != null && !parent.exists()) parent.mkdirs()
            return AndroidSqlDriver(SQLiteDatabase.openOrCreateDatabase(File(path), null))
        }

        fun openMemory(): SqlDriver =
            AndroidSqlDriver(SQLiteDatabase.create(null))
    }
}

object AndroidSqlDriverFactory : SqlDriverFactory {
    override fun open(path: String): SqlDriver = AndroidSqlDriver.open(path)
    override fun openMemory(): SqlDriver = AndroidSqlDriver.openMemory()
}

internal fun splitStatements(sql: String): List<String> =
    sql.split(';').map { it.trim() }.filter { it.isNotEmpty() }
