package dev.openrokda

import dev.openrokda.data.Schema
import dev.openrokda.data.Sql
import java.sql.Connection
import java.sql.DriverManager

/** SQLite in memory, for the tests: the same engine the phone has. */
class TestDb(version: Int = Schema.VERSION) : Sql {
    private val c: Connection = DriverManager.getConnection("jdbc:sqlite::memory:")
    init { Schema.create(this, version) }

    private fun prep(sql: String, args: Array<out Any?>) = c.prepareStatement(sql).also { st -> args.forEachIndexed { i, a -> st.setObject(i + 1, a) } }
    override fun exec(sql: String, vararg args: Any?) { prep(sql, args).use { it.execute() } }
    override fun insert(sql: String, vararg args: Any?): Long { exec(sql, *args); return rows("SELECT last_insert_rowid()")[0][0] as Long }
    override fun rows(sql: String, vararg args: Any?): List<List<Any?>> = prep(sql, args).use { st ->
        st.executeQuery().use { r -> buildList { while (r.next()) add(List(r.metaData.columnCount) { i -> when (val v = r.getObject(i + 1)) { is Int -> v.toLong(); else -> v } }) } }
    }
    override fun transaction(block: () -> Unit) {
        c.autoCommit = false
        try { block(); c.commit() } catch (e: Throwable) { c.rollback(); throw e } finally { c.autoCommit = true }
    }

    /** Every table with every row, to compare two databases. */
    fun dump(): Map<String, List<List<Any?>>> = Schema.tables(this).associateWith { rows("SELECT * FROM $it ORDER BY id") }
}
