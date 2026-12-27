package dev.kityr.homeostasis.data.store

import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet

class JdbcSqlDriver private constructor(private val connection: Connection) : SqlDriver {
    override fun exec(sql: String) {
        for (statement in splitStatements(sql)) {
            connection.createStatement().use { it.execute(statement) }
        }
    }

    override fun query(sql: String, args: List<Any?>): List<Row> {
        connection.prepareStatement(sql).use { statement ->
            bind(statement, args)
            statement.executeQuery().use { resultSet ->
                val columns = resultSet.metaData.columnCount
                val rows = ArrayList<Row>()
                while (resultSet.next()) {
                    val row = ArrayList<Any?>(columns)
                    for (i in 1..columns) row.add(readColumn(resultSet, i))
                    rows.add(row)
                }
                return rows
            }
        }
    }

    override fun update(sql: String, args: List<Any?>): Int =
        connection.prepareStatement(sql).use { statement ->
            bind(statement, args)
            statement.executeUpdate()
        }

    override fun insert(sql: String, args: List<Any?>): Long {
        val changes = update(sql, args)
        if (changes == 0) return 0
        query("SELECT last_insert_rowid()").firstOrNull()?.let { return it.asLong(0) }
        return 0
    }

    override fun close() {
        connection.close()
    }

    private fun bind(statement: PreparedStatement, args: List<Any?>) {
        for ((index, value) in args.withIndex()) {
            val position = index + 1
            when (value) {
                null -> statement.setObject(position, null)
                is Boolean -> statement.setInt(position, if (value) 1 else 0)
                is Int -> statement.setLong(position, value.toLong())
                is Long -> statement.setLong(position, value)
                is Double -> statement.setDouble(position, value)
                is Float -> statement.setDouble(position, value.toDouble())
                else -> statement.setString(position, value.toString())
            }
        }
    }

    private fun readColumn(resultSet: ResultSet, index: Int): Any? {
        val value = resultSet.getObject(index) ?: return null
        return when (value) {
            is Int -> value.toLong()
            is Long -> value
            is Double -> value
            is Float -> value.toDouble()
            else -> value
        }
    }

    companion object {
        fun open(path: String): JdbcSqlDriver {
            Class.forName("org.sqlite.JDBC")
            return JdbcSqlDriver(DriverManager.getConnection("jdbc:sqlite:$path"))
        }

        fun openMemory(): JdbcSqlDriver {
            Class.forName("org.sqlite.JDBC")
            return JdbcSqlDriver(DriverManager.getConnection("jdbc:sqlite::memory:"))
        }
    }
}

object JdbcSqlDriverFactory : SqlDriverFactory {
    override fun open(path: String): SqlDriver = JdbcSqlDriver.open(path)
    override fun openMemory(): SqlDriver = JdbcSqlDriver.openMemory()
}
