package dev.openrokda.data

/** The little of a database that the tables and the backup need. On the phone it is Android's SQLite; in the tests, SQLite on the computer. */
interface Sql {
    fun exec(sql: String, vararg args: Any?)
    /** Runs an INSERT and returns the new row's id. */
    fun insert(sql: String, vararg args: Any?): Long
    /** Every row of a SELECT. A value is a Long, a String or null. */
    fun rows(sql: String, vararg args: Any?): List<List<Any?>>
    /** All of [block] or none of it. */
    fun transaction(block: () -> Unit)
}

/** The tables, version by version. A new phone gets them all in order; an old database, or an old backup, gets only the steps it lacks. */
object Schema {
    const val VERSION = 4

    fun create(d: Sql, version: Int = VERSION) {
        d.exec("CREATE TABLE accounts(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, kind TEXT NOT NULL, last4 TEXT NOT NULL DEFAULT '', opening INTEGER NOT NULL DEFAULT 0, color INTEGER NOT NULL DEFAULT 0)")
        d.exec("CREATE TABLE txns(id INTEGER PRIMARY KEY AUTOINCREMENT, amount INTEGER NOT NULL, income INTEGER NOT NULL, cat TEXT NOT NULL, note TEXT NOT NULL DEFAULT '', account INTEGER NOT NULL, ts INTEGER NOT NULL, source TEXT NOT NULL DEFAULT 'manual', ref TEXT UNIQUE)")
        d.exec("CREATE INDEX txns_ts ON txns(ts)")
        d.exec("CREATE TABLE scans(id INTEGER PRIMARY KEY AUTOINCREMENT, payee TEXT NOT NULL DEFAULT '', vpa TEXT NOT NULL DEFAULT '', amount INTEGER, ts INTEGER NOT NULL, logged INTEGER NOT NULL DEFAULT 0)")
        upgrade(d, 1, version)
    }

    fun upgrade(d: Sql, from: Int, to: Int = VERSION) {
        if (from < 2 && to >= 2) v2(d)
        if (from < 3 && to >= 3) v3(d)
        if (from < 4 && to >= 4) v4(d)
    }

    private fun v2(d: Sql) {
        for (col in listOf("holder", "bank", "ifsc", "acctno", "branch", "upi")) d.exec("ALTER TABLE accounts ADD COLUMN $col TEXT NOT NULL DEFAULT ''")
        d.exec("ALTER TABLE accounts ADD COLUMN acct_type TEXT NOT NULL DEFAULT 'Savings'")
        d.exec("ALTER TABLE accounts ADD COLUMN linked_card INTEGER NOT NULL DEFAULT 0")
        d.exec("ALTER TABLE scans ADD COLUMN account INTEGER NOT NULL DEFAULT 0")
        d.exec("ALTER TABLE scans ADD COLUMN cat TEXT NOT NULL DEFAULT 'Other'")
        d.exec("CREATE TABLE cards(id INTEGER PRIMARY KEY AUTOINCREMENT, label TEXT NOT NULL, bank TEXT NOT NULL DEFAULT '', network TEXT NOT NULL DEFAULT '', kind TEXT NOT NULL DEFAULT 'debit', holder TEXT NOT NULL DEFAULT '', last4 TEXT NOT NULL DEFAULT '', number_enc TEXT NOT NULL DEFAULT '', expiry TEXT NOT NULL DEFAULT '', cvv_enc TEXT NOT NULL DEFAULT '', account INTEGER NOT NULL DEFAULT 0, notes TEXT NOT NULL DEFAULT '')")
    }

    private fun v3(d: Sql) {
        d.exec("ALTER TABLE scans ADD COLUMN raw TEXT NOT NULL DEFAULT ''")
        d.exec("ALTER TABLE cards ADD COLUMN pin_enc TEXT NOT NULL DEFAULT ''")
        d.exec("CREATE TABLE ledger(id INTEGER PRIMARY KEY AUTOINCREMENT, person TEXT NOT NULL, amount INTEGER NOT NULL, they_owe INTEGER NOT NULL, note TEXT NOT NULL DEFAULT '', ts INTEGER NOT NULL, settled INTEGER NOT NULL DEFAULT 0)")
    }

    private fun v4(d: Sql) {
        d.exec("ALTER TABLE txns ADD COLUMN share INTEGER NOT NULL DEFAULT -1")
        d.exec("ALTER TABLE txns ADD COLUMN split TEXT NOT NULL DEFAULT ''")
        d.exec("ALTER TABLE scans ADD COLUMN split TEXT NOT NULL DEFAULT ''")
        d.exec("CREATE TABLE people(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, ts INTEGER NOT NULL)")
        d.exec("CREATE TABLE pgroups(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, members TEXT NOT NULL DEFAULT '')")
        for (col in listOf("person_id", "paid", "bad", "txn_id")) d.exec("ALTER TABLE ledger ADD COLUMN $col INTEGER NOT NULL DEFAULT 0")
        // older udhaar rows only had a name: turn each distinct name into a saved person
        val ids = HashMap<String, Long>()
        for (r in d.rows("SELECT id,person FROM ledger")) {
            val name = (r[1] as String).trim()
            if (name.isEmpty()) continue
            val pid = ids.getOrPut(name.lowercase()) { d.insert("INSERT INTO people(name,ts) VALUES(?,?)", name, System.currentTimeMillis()) }
            d.exec("UPDATE ledger SET person_id=? WHERE id=?", pid, r[0])
        }
        d.exec("UPDATE ledger SET paid=amount WHERE settled=1")
    }

    /** The person's own tables, as they stand in [d]. */
    fun tables(d: Sql): List<String> = d.rows("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name<>'android_metadata' ORDER BY name").map { it[0] as String }
}
