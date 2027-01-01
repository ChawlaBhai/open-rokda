package dev.openrokda.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * One file with everything the person put in: every table, row for row with its id, and the settings.
 * What the vault encrypts is left out. Its key never leaves the phone, so a copy would open nowhere else,
 * and what sits beside it in the vault (expiry, card notes) is not written in plain text either.
 *
 * The file says which tables it was made from ("schema"). Restoring builds the tables as they were then, fills them,
 * and walks them through the same steps an old database on the phone goes through. So an old file stays good.
 */
object Backup {
    /** The shape of the file itself. Raise it only when an older app could no longer read the file. */
    const val FORMAT = 1
    const val DAMAGED = "This isn't a Rokda backup, or the file is damaged."
    const val NEWER = "This backup was made by a newer Rokda. Update the app, then restore it."

    /** Why a file was turned away, in words for the person. */
    class Bad(message: String) : Exception(message)

    private val SECRET = mapOf("accounts" to setOf("acctno"), "cards" to setOf("number_enc", "cvv_enc", "pin_enc", "expiry", "notes"))

    /** The settings that travel, and what each one is: s text, i number, l big number, b yes/no, o and a are JSON kept as text. */
    val SETTINGS = mapOf("name" to 's', "theme" to 'i', "hide" to 'b', "budget" to 'l', "cycle" to 'i', "upiPkg" to 's', "linkStyle" to 'i',
        "catBudgets" to 'o', "quick" to 'a', "lastPayAcc" to 'l', "demoAccounts" to 's')

    class File(val format: Int, val schema: Int, val appVersion: String, val made: Long, val tables: Map<String, JSONArray>, val settings: Map<String, Any>) {
        fun count(table: String): Int = tables[table]?.length() ?: 0
    }

    private fun columns(d: Sql, table: String) = d.rows("PRAGMA table_info($table)").map { Triple(it[1] as String, (it[2] as String).uppercase(), it[3] != 0L || it[5] != 0L) }

    fun write(d: Sql, settings: Map<String, *>, appVersion: String, appCode: Int, made: Long): String {
        val tables = JSONObject()
        for (t in Schema.tables(d)) {
            val cols = columns(d, t).map { it.first }
            val hide = SECRET[t] ?: emptySet()
            val rows = JSONArray()
            for (r in d.rows("SELECT ${cols.joinToString(",")} FROM $t ORDER BY id")) {
                val o = JSONObject()
                cols.forEachIndexed { i, c -> o.put(c, if (c in hide) "" else r[i] ?: JSONObject.NULL) }
                rows.put(o)
            }
            tables.put(t, rows)
        }
        val set = JSONObject()
        for ((k, kind) in SETTINGS) {
            val v = settings[k] ?: continue
            try { when (kind) { 'o' -> set.put(k, JSONObject(v as String)); 'a' -> set.put(k, JSONArray(v as String)); else -> set.put(k, v) } } catch (_: Exception) {}
        }
        return JSONObject().put("app", "rokda").put("format", FORMAT).put("schema", Schema.VERSION).put("appVersion", appVersion).put("appVersionCode", appCode)
            .put("made", Instant.ofEpochMilli(made).toString()).put("left_out", "card numbers, expiry dates, CVVs, PINs, card notes and bank account numbers")
            .put("settings", set).put("tables", tables).toString()
    }

    private fun bad(): Nothing = throw Bad(DAMAGED)
    private fun whole(v: Any?): Long? = when (v) { is Int -> v.toLong(); is Long -> v; else -> null }

    /** Reads the file and checks its outline. Nothing is changed by this. */
    fun read(text: String): File {
        val o = try { JSONObject(text) } catch (e: Exception) { bad() }
        if (o.optString("app") != "rokda") bad()
        val format = whole(o.opt("format")) ?: bad(); val schema = whole(o.opt("schema")) ?: bad()
        if (format > FORMAT || schema > Schema.VERSION) throw Bad(NEWER)
        if (format < 1 || schema < 1) bad()
        val t = o.optJSONObject("tables") ?: bad()
        val tables = HashMap<String, JSONArray>()
        for (k in t.keys()) tables[k] = t.optJSONArray(k) ?: bad()
        val settings = HashMap<String, Any>()
        val s = o.opt("settings")
        if (s != null && s != JSONObject.NULL) {
            if (s !is JSONObject) bad()
            for ((k, kind) in SETTINGS) {
                val v = s.opt(k)?.takeIf { it != JSONObject.NULL } ?: continue
                settings[k] = when (kind) {
                    's' -> v as? String ?: bad()
                    'b' -> v as? Boolean ?: bad()
                    'i' -> (whole(v) ?: bad()).coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
                    'l' -> whole(v) ?: bad()
                    'o' -> { if (v !is JSONObject) bad(); for (n in v.keys()) if (whole(v.opt(n)) == null) bad(); v.toString() }
                    else -> { if (v !is JSONArray) bad(); for (i in 0 until v.length()) { val q = v.optJSONObject(i) ?: bad(); if (q.opt("l") !is String || whole(q.opt("a")) == null) bad() }; v.toString() }
                }
            }
        }
        val made = try { Instant.parse(o.optString("made")).toEpochMilli() } catch (e: Exception) { 0L }
        return File(format.toInt(), schema.toInt(), o.optString("appVersion"), made, tables, settings)
    }

    /**
     * Empties [d] and fills it from the file: the tables of the file's day, its rows, then the steps up to today.
     * Every value is checked against its column first. Throws [Bad] on the first thing that is wrong, so run it on a
     * scratch database before the real one, and on the real one inside a transaction.
     */
    fun load(d: Sql, f: File) {
        try {
            for (t in Schema.tables(d)) d.exec("DROP TABLE $t")
            Schema.create(d, f.schema)
            val have = Schema.tables(d)
            if (f.tables.keys != have.toSet()) bad()
            for (t in have) {
                val cols = columns(d, t).associate { it.first to (it.second to it.third) }
                val rows = f.tables.getValue(t)
                for (i in 0 until rows.length()) {
                    val row = rows.optJSONObject(i) ?: bad()
                    val names = row.keys().asSequence().toList()
                    if ("id" !in names) bad()
                    val vals = names.map { n ->
                        val (type, needed) = cols[n] ?: bad()
                        val v = row.opt(n)
                        when {
                            v == null || v == JSONObject.NULL -> if (needed) bad() else null
                            type == "INTEGER" -> whole(v) ?: bad()
                            else -> v as? String ?: bad()
                        }
                    }
                    d.insert("INSERT INTO $t(${names.joinToString(",")}) VALUES(${names.joinToString(",") { "?" }})", *vals.toTypedArray())
                }
            }
            Schema.upgrade(d, f.schema)
        } catch (e: Bad) { throw e } catch (e: Exception) { bad() }
    }

    /** Replaces everything in [d] with the file: all of it, or, when anything at all is wrong, none of it. */
    fun restore(d: Sql, f: File) = d.transaction { val kept = secrets(d); load(d, f); putBack(d, kept) }

    /** What the vault holds on this phone, taken before a restore. */
    class Kept(val cards: List<List<Any?>>, val accounts: List<List<Any?>>)

    fun secrets(d: Sql) = Kept(
        d.rows("SELECT id,last4,number_enc,expiry,cvv_enc,pin_enc,notes FROM cards"),
        d.rows("SELECT id,name,acctno FROM accounts WHERE acctno<>''"))

    /** A card or account that is in the file and was already on this phone keeps the numbers the phone had. Only the same one: same id, same last four digits or name. */
    fun putBack(d: Sql, k: Kept) {
        for (c in k.cards) d.exec("UPDATE cards SET number_enc=?,expiry=?,cvv_enc=?,pin_enc=?,notes=? WHERE id=? AND last4=? AND number_enc=''", c[2], c[3], c[4], c[5], c[6], c[0], c[1])
        for (a in k.accounts) d.exec("UPDATE accounts SET acctno=? WHERE id=? AND name=? AND acctno=''", a[2], a[0], a[1])
    }
}
