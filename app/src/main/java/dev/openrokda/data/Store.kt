package dev.openrokda.data

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import dev.openrokda.BuildConfig
import kotlin.random.Random

/** Calendar days from one moment up to, and not counting, another that falls on midnight. */
fun daysIn(from: Long, to: Long, zone: ZoneId): Int {
    fun day(t: Long) = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
    return java.time.temporal.ChronoUnit.DAYS.between(day(from), day(to)).toInt()
}

/** All money is stored as a whole number of hundredths (1 rupee = 100 paise), so nothing is ever rounded. */
data class Account(
    val id: Long, val name: String, val kind: String, val last4: String, val opening: Long, val color: Int,
    val holder: String = "", val bank: String = "", val ifsc: String = "", val acctNoEnc: String = "", val branch: String = "",
    val upi: String = "", val acctType: String = "Savings", val linkedCard: Long = 0,
)

data class Card(
    val id: Long, val label: String, val bank: String, val network: String, val kind: String, val holder: String,
    val last4: String, val numberEnc: String, val expiry: String, val cvvEnc: String, val account: Long, val notes: String, val pinEnc: String = "",
)

data class QuickItem(val label: String, val emoji: String, val amount: Long, val cat: String, val note: String, val account: Long = 0L)

data class Pending(val id: Long, val payee: String, val vpa: String, val amount: Long, val account: Long, val cat: String, val ts: Long, val raw: String = "", val split: String = "")

data class Recurring(val name: String, val amount: Long, val count: Int, val lastTs: Long, val everyDays: Int)

data class Txn(
    val id: Long, val amount: Long, val income: Boolean, val cat: String, val note: String,
    val account: Long, val ts: Long, val source: String, val share: Long = -1L, val split: String = "",
) {
    /** What this transaction really cost (or earned) me: my share when it was split. */
    val mine: Long get() = if (share >= 0) share else amount
}

data class Stats(val income: Long, val spend: Long, val byCat: List<Pair<String, Long>>)

object Store {
    private lateinit var helper: Helper
    private lateinit var app: Context
    lateinit var prefs: SharedPreferences
        private set

    /** Bumped on every write so Compose screens re-query. */
    var rev by mutableIntStateOf(0)
        private set

    @Synchronized
    fun init(ctx: Context) {
        if (::helper.isInitialized) return
        app = ctx.applicationContext
        helper = Helper(app)
        prefs = app.getSharedPreferences("rokda", Context.MODE_PRIVATE)
        (app as? android.app.Application)?.let { AppLock.watch(it) }
    }

    private val db: SQLiteDatabase get() = helper.writableDatabase
    private fun bump() { rev++ }
    /** the settings, read so that a screen showing one redraws the moment it changes */
    private val seen: SharedPreferences get() { rev; return prefs }

    private class Helper(c: Context) : SQLiteOpenHelper(c, "rokda.db", null, Schema.VERSION) {
        override fun onCreate(d: SQLiteDatabase) = Schema.create(AndroidSql(d))
        override fun onUpgrade(d: SQLiteDatabase, o: Int, n: Int) = Schema.upgrade(AndroidSql(d), o)
    }

    /** Android's SQLite, for the tables and the backup. */
    private class AndroidSql(val d: SQLiteDatabase) : Sql {
        override fun transaction(block: () -> Unit) { d.beginTransaction(); try { block(); d.setTransactionSuccessful() } finally { d.endTransaction() } }
        override fun exec(sql: String, vararg args: Any?) = d.execSQL(sql, args)
        override fun insert(sql: String, vararg args: Any?): Long = d.compileStatement(sql).use { st ->
            args.forEachIndexed { i, a -> when (a) { null -> st.bindNull(i + 1); is Long -> st.bindLong(i + 1, a); is Int -> st.bindLong(i + 1, a.toLong()); else -> st.bindString(i + 1, a.toString()) } }
            st.executeInsert()
        }
        override fun rows(sql: String, vararg args: Any?): List<List<Any?>> = d.rawQuery(sql, Array(args.size) { args[it].toString() }).use { c ->
            buildList { while (c.moveToNext()) add(List(c.columnCount) { i -> when (c.getType(i)) { android.database.Cursor.FIELD_TYPE_NULL -> null; android.database.Cursor.FIELD_TYPE_INTEGER -> c.getLong(i); else -> c.getString(i) } }) }
        }
    }

    // ---------- backup: one file with everything, and back again ----------
    /** The whole app as one text. Slow with a long history: call it off the main thread. */
    fun backupJson(): String = Backup.write(AndroidSql(db), prefs.all, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, System.currentTimeMillis())

    /** Reads a backup and tries it out on a scratch database in memory. Nothing in the app changes. Throws [Backup.Bad] with the reason. */
    fun checkBackup(text: String): Backup.File {
        val f = Backup.read(text)
        val scratch = SQLiteDatabase.create(null)
        try { Backup.load(AndroidSql(scratch), f) } finally { scratch.close() }
        return f
    }

    /** Replaces everything with the file, all of it or none of it. Cards and accounts that were already here keep their numbers. */
    fun restore(f: Backup.File) {
        Backup.restore(AndroidSql(db), f)
        val e = prefs.edit()
        for ((k, _) in Backup.SETTINGS) when (val v = f.settings[k]) {
            null -> e.remove(k); is String -> e.putString(k, v); is Boolean -> e.putBoolean(k, v); is Int -> e.putInt(k, v); is Long -> e.putLong(k, v)
        }
        // a payment app that isn't on this phone can't be the one that opens
        (f.settings["upiPkg"] as? String)?.let { p -> if (p != "ask") try { app.packageManager.getApplicationInfo(p, 0) } catch (_: Exception) { e.remove("upiPkg") } }
        (f.settings["theme"] as? Int)?.let { e.putInt("theme", it.coerceIn(0, 2)) }
        (f.settings["cycle"] as? Int)?.let { e.putInt("cycle", it.coerceIn(1, 28)) }
        e.commit()
        bump()
    }

    // ---------- preferences ----------
    var userName: String
        get() = seen.getString("name", "") ?: ""
        set(v) { prefs.edit().putString("name", v).apply(); bump() }
    var themeMode: Int // 0 system, 1 light, 2 dark
        get() = seen.getInt("theme", 2)
        set(v) { prefs.edit().putInt("theme", v).apply(); bump() }
    var hideBalance: Boolean
        get() = seen.getBoolean("hide", false)
        set(v) { prefs.edit().putBoolean("hide", v).apply(); bump() }
    var monthlyBudget: Long
        get() = seen.getLong("budget", 0L)
        set(v) { prefs.edit().putLong("budget", v).apply(); bump() }
    var cycleStartDay: Int
        get() = seen.getInt("cycle", 1)
        set(v) { prefs.edit().putInt("cycle", v.coerceIn(1, 28)).apply(); bump() }
    var upiPackage: String // "ask" = chooser every time
        get() = seen.getString("upiPkg", null) ?: "ask"
        set(v) { prefs.edit().putString("upiPkg", v).apply(); bump() }

    /** Ask for the fingerprint or screen lock when the app opens. Stays on this phone: a backup never switches it on somewhere else. */
    var appLock: Boolean
        get() = seen.getBoolean("lock", false)
        set(v) { prefs.edit().putBoolean("lock", v).apply(); bump() }

    var linkStyle: Int
        get() = prefs.getInt("linkStyle", 0)
        set(v) { prefs.edit().putInt("linkStyle", v).apply() }

    // ---------- accounts ----------
    fun accounts(): List<Account> = db.rawQuery("SELECT id,name,kind,last4,opening,color,holder,bank,ifsc,acctno,branch,upi,acct_type,linked_card FROM accounts ORDER BY id", null).use { c ->
        buildList { while (c.moveToNext()) add(Account(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4), c.getInt(5),
            c.getString(6), c.getString(7), c.getString(8), c.getString(9), c.getString(10), c.getString(11), c.getString(12), c.getLong(13))) }
    }

    fun account(id: Long): Account? = accounts().firstOrNull { it.id == id }

    fun updateAccount(a: Account) {
        db.update("accounts", ContentValues().apply {
            put("name", a.name); put("kind", a.kind); put("last4", a.last4); put("holder", a.holder); put("bank", a.bank); put("ifsc", a.ifsc)
            put("acctno", a.acctNoEnc); put("branch", a.branch); put("upi", a.upi); put("acct_type", a.acctType); put("linked_card", a.linkedCard)
        }, "id=?", arrayOf(a.id.toString()))
        bump()
    }

    /** Make the account show exactly [targetPaise] by shifting its opening balance. */
    fun setBalance(id: Long, targetPaise: Long) {
        val delta = targetPaise - balance(id)
        db.execSQL("UPDATE accounts SET opening = opening + $delta WHERE id=$id"); bump()
    }

    // ---------- cards (sensitive fields arrive already encrypted) ----------
    fun cards(): List<Card> = db.rawQuery("SELECT id,label,bank,network,kind,holder,last4,number_enc,expiry,cvv_enc,account,notes,pin_enc FROM cards ORDER BY id", null).use { c ->
        buildList { while (c.moveToNext()) add(Card(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getString(5), c.getString(6), c.getString(7), c.getString(8), c.getString(9), c.getLong(10), c.getString(11), c.getString(12))) }
    }

    fun saveCard(c: Card): Long {
        val cv = ContentValues().apply {
            put("label", c.label); put("bank", c.bank); put("network", c.network); put("kind", c.kind); put("holder", c.holder); put("last4", c.last4)
            put("number_enc", c.numberEnc); put("expiry", c.expiry); put("cvv_enc", c.cvvEnc); put("account", c.account); put("notes", c.notes); put("pin_enc", c.pinEnc)
        }
        val id = if (c.id == 0L) db.insert("cards", null, cv) else { db.update("cards", cv, "id=?", arrayOf(c.id.toString())); c.id }
        bump(); return id
    }

    fun deleteCard(id: Long) { db.delete("cards", "id=?", arrayOf(id.toString())); db.execSQL("UPDATE accounts SET linked_card=0 WHERE linked_card=$id"); bump() }

    // ---------- quick-add items (editable) ----------
    fun quickItems(): List<QuickItem> {
        val raw = prefs.getString("quick", null)
        if (raw != null) try {
            val a = org.json.JSONArray(raw)
            return List(a.length()) { i -> a.getJSONObject(i).let { QuickItem(it.getString("l"), it.optString("e", "💸"), it.getLong("a"), it.optString("c", "Other"), it.optString("n", it.getString("l")), it.optLong("acc", 0L)) } }
        } catch (_: Exception) {}
        return listOf(QuickItem("Chai", "☕", 2000, "Food", "Chai"), QuickItem("Auto", "🛺", 10000, "Travel", "Auto"),
            QuickItem("Food", "🍜", 25000, "Food", "Food"), QuickItem("Groceries", "🛒", 50000, "Groceries", "Groceries"))
    }

    fun saveQuickItems(list: List<QuickItem>) {
        val a = org.json.JSONArray()
        list.forEach { a.put(org.json.JSONObject().put("l", it.label).put("e", it.emoji).put("a", it.amount).put("c", it.cat).put("n", it.note).put("acc", it.account)) }
        prefs.edit().putString("quick", a.toString()).apply(); bump()
    }

    var lastPayAccount: Long
        get() = prefs.getLong("lastPayAcc", 0L)
        set(v) { prefs.edit().putLong("lastPayAcc", v).apply() }

    // ---------- payments handed to a UPI app: confirm or dismiss with one tap ----------
    fun addPending(payee: String, vpa: String, amountPaise: Long, account: Long, cat: String, raw: String = "", split: String = ""): Long {
        val id = db.insert("scans", null, ContentValues().apply {
            put("payee", payee); put("vpa", vpa); put("amount", amountPaise); put("ts", System.currentTimeMillis()); put("account", account); put("cat", cat); put("raw", raw); put("split", split)
        }); bump(); return id
    }

    fun lastPending(): Pending? = db.rawQuery("SELECT id,payee,vpa,amount,account,cat,ts,raw,split FROM scans WHERE logged=0 AND amount IS NOT NULL AND ts>? ORDER BY ts DESC LIMIT 1",
        arrayOf((System.currentTimeMillis() - 86_400_000L).toString())).use { c ->
        if (c.moveToFirst()) Pending(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3), c.getLong(4), c.getString(5), c.getLong(6), c.getString(7), c.getString(8)) else null
    }

    fun setPendingSplit(id: Long, split: String) { db.execSQL("UPDATE scans SET split=? WHERE id=?", arrayOf(split, id)); bump() }

    fun confirmPending(p: Pending) {
        val acc = if (p.account > 0) p.account else defaultAccountId()
        val spec = SplitSpec.fromJson(p.split)?.copy(total = p.amount)
        if (spec != null && spec.compute().valid) saveSplitTxn(0, spec, false, p.cat, p.payee.ifBlank { p.vpa }, acc, System.currentTimeMillis(), "upi")
        else addTxn(p.amount, false, p.cat, p.payee.ifBlank { p.vpa }, acc, System.currentTimeMillis(), "upi")
        db.execSQL("UPDATE scans SET logged=1 WHERE id=${p.id}"); bump()
    }

    fun dismissPending(id: Long) { db.execSQL("UPDATE scans SET logged=1 WHERE id=$id"); bump() }

    // ---------- recurring payments (monthly / weekly patterns in your own history) ----------
    fun recurring(): List<Recurring> {
        val since = System.currentTimeMillis() - 220L * 86_400_000L
        val by = HashMap<String, MutableList<Pair<Long, Long>>>()
        db.rawQuery("SELECT note,amount,ts FROM txns WHERE income=0 AND ts>? AND note<>''", arrayOf(since.toString())).use { c ->
            while (c.moveToNext()) by.getOrPut(c.getString(0).trim().lowercase()) { mutableListOf() }.add(c.getLong(2) to c.getLong(1))
        }
        val out = ArrayList<Recurring>()
        for ((name, l) in by) {
            if (l.size < 2) continue
            l.sortBy { it.first }
            val gaps = l.zipWithNext { a, b -> ((b.first - a.first) / 86_400_000L).toInt() }.sorted()
            val med = gaps[gaps.size / 2]
            val amts = l.map { it.second }
            val avg = amts.average()
            val steady = amts.all { kotlin.math.abs(it - avg) <= avg * 0.15 }
            if (steady && (med in 26..35 || med in 6..8) && gaps.count { kotlin.math.abs(it - med) <= 3 } >= gaps.size - 1)
                out += Recurring(name.replaceFirstChar { it.uppercase() }, avg.toLong(), l.size, l.last().first, med)
        }
        return out.sortedByDescending { it.amount }
    }

    fun addAccount(name: String, kind: String, last4: String, openingPaise: Long): Long {
        val color = accounts().size % 4
        val id = db.insert("accounts", null, ContentValues().apply {
            put("name", name); put("kind", kind); put("last4", last4); put("opening", openingPaise); put("color", color)
        })
        bump(); return id
    }

    fun deleteAccount(id: Long) {
        db.delete("txns", "account=?", arrayOf(id.toString())); db.delete("accounts", "id=?", arrayOf(id.toString())); bump()
    }

    fun defaultAccountId(): Long {
        val a = accounts()
        if (a.isNotEmpty()) return a.first().id
        return addAccount("Cash", "cash", "", 0)
    }

    fun balance(accountId: Long): Long {
        val open = db.rawQuery("SELECT opening FROM accounts WHERE id=?", arrayOf(accountId.toString())).use { if (it.moveToFirst()) it.getLong(0) else 0L }
        val net = db.rawQuery("SELECT COALESCE(SUM(CASE WHEN income=1 THEN amount ELSE -amount END),0) FROM txns WHERE account=?", arrayOf(accountId.toString())).use { it.moveToFirst(); it.getLong(0) }
        return open + net
    }

    fun totalBalance(): Long = accounts().sumOf { balance(it.id) }

    // ---------- transactions ----------
    fun addTxn(amount: Long, income: Boolean, cat: String, note: String, account: Long, ts: Long, source: String = "manual", ref: String? = null, share: Long = -1L, split: String = ""): Long {
        val source = if (demoLoading) "demo" else source
        val id = db.insertWithOnConflict("txns", null, ContentValues().apply {
            put("amount", amount); put("income", if (income) 1 else 0); put("cat", cat); put("note", note)
            put("account", account); put("ts", ts); put("source", source); if (ref != null) put("ref", ref); put("share", share); put("split", split)
        }, SQLiteDatabase.CONFLICT_IGNORE)
        if (id != -1L) bump()
        return id
    }

    fun txn(id: Long): Txn? = db.rawQuery("SELECT id,amount,income,cat,note,account,ts,source,share,split FROM txns WHERE id=?", arrayOf(id.toString())).use { c ->
        if (c.moveToFirst()) Txn(c.getLong(0), c.getLong(1), c.getInt(2) == 1, c.getString(3), c.getString(4), c.getLong(5), c.getLong(6), c.getString(7), c.getLong(8), c.getString(9)) else null
    }

    fun updateTxn(t: Txn) {
        db.update("txns", ContentValues().apply { put("amount", t.amount); put("income", if (t.income) 1 else 0); put("cat", t.cat); put("note", t.note); put("account", t.account); put("ts", t.ts); put("share", t.share); put("split", t.split) }, "id=?", arrayOf(t.id.toString()))
        bump()
    }

    /** Moves money between two of your accounts. Both legs are marked Transfer so they never count as spending or income. */
    fun addTransfer(from: Long, to: Long, amount: Long, ts: Long, note: String) {
        val fn = account(from)?.name ?: "account"; val tn = account(to)?.name ?: "account"
        addTxn(amount, false, "Transfer", note.ifBlank { "To $tn" }, from, ts, "transfer")
        addTxn(amount, true, "Transfer", note.ifBlank { "From $fn" }, to, ts, "transfer")
    }

    fun txnCountFor(accountId: Long): Int = db.rawQuery("SELECT COUNT(*) FROM txns WHERE account=?", arrayOf(accountId.toString())).use { it.moveToFirst(); it.getInt(0) }

    /** Deleting a split also removes the udhaar entries it created. */
    fun deleteTxn(id: Long) { db.delete("ledger", "txn_id=?", arrayOf(id.toString())); db.delete("txns", "id=?", arrayOf(id.toString())); bump() }

    /** Edit only the plain fields of a transaction (used when its split already has payments and must stay as is). */
    fun updateTxnMeta(id: Long, cat: String, note: String, account: Long, ts: Long) {
        val t = txn(id) ?: return
        db.update("txns", ContentValues().apply { put("cat", cat); put("note", note); put("ts", ts); if (t.account != 0L) put("account", account) }, "id=?", arrayOf(id.toString())); bump()
    }

    fun txns(limit: Int = 500, query: String = "", filter: Int = 0 /*0 all 1 income 2 expense*/): List<Txn> {
        val where = StringBuilder("1=1"); val args = ArrayList<String>()
        when (filter) { 1 -> where.append(" AND income=1"); 2 -> where.append(" AND income=0") }
        searchWhere(query).let { (w, a) -> where.append(" AND ").append(w); args += a }
        return db.rawQuery("SELECT id,amount,income,cat,note,account,ts,source,share,split FROM txns WHERE $where ORDER BY ts DESC, id DESC LIMIT $limit", args.toTypedArray()).use { c ->
            buildList { while (c.moveToNext()) add(Txn(c.getLong(0), c.getLong(1), c.getInt(2) == 1, c.getString(3), c.getString(4), c.getLong(5), c.getLong(6), c.getString(7), c.getLong(8), c.getString(9))) }
        }
    }

    fun txnCount(): Int = db.rawQuery("SELECT COUNT(*) FROM txns", null).use { it.moveToFirst(); it.getInt(0) }

    fun stats(from: Long, to: Long): Stats {
        var inc = 0L; var sp = 0L; val cats = HashMap<String, Long>()
        db.rawQuery("SELECT income,cat,SUM(CASE WHEN share>=0 THEN share ELSE amount END) FROM txns WHERE ts>=? AND ts<? AND cat NOT IN ('Transfer','Settle') GROUP BY income,cat", arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                val s = c.getLong(2)
                if (c.getInt(0) == 1) inc += s else { sp += s; cats[c.getString(1)] = (cats[c.getString(1)] ?: 0) + s }
            }
        }
        return Stats(inc, sp, cats.entries.sortedByDescending { it.value }.map { it.key to it.value })
    }

    /** Per-day (income, spend) in paise between from..to (exclusive), one entry per day. */
    fun daily(from: Long, to: Long): List<Pair<Long, Long>> {
        val zone = ZoneId.systemDefault()
        val start = Instant.ofEpochMilli(from).atZone(zone).toLocalDate()
        val n = daysIn(from, to, zone).coerceIn(1, 62)
        val inc = LongArray(n); val sp = LongArray(n)
        db.rawQuery("SELECT income,CASE WHEN share>=0 THEN share ELSE amount END,ts FROM txns WHERE ts>=? AND ts<? AND cat NOT IN ('Transfer','Settle')", arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                val d = java.time.temporal.ChronoUnit.DAYS.between(start, Instant.ofEpochMilli(c.getLong(2)).atZone(zone).toLocalDate()).toInt()
                if (d in 0 until n) { if (c.getInt(0) == 1) inc[d] += c.getLong(1) else sp[d] += c.getLong(1) }
            }
        }
        return List(n) { inc[it] to sp[it] }
    }

    // ---------- billing cycle ----------
    fun cycleBounds(offsetMonths: Int = 0, today: LocalDate = LocalDate.now()): Pair<Long, Long> {
        val sd = cycleStartDay
        fun startOf(d: LocalDate): LocalDate {
            val day = minOf(sd, d.lengthOfMonth())
            return if (d.dayOfMonth >= day) d.withDayOfMonth(day)
            else { val pm = d.minusMonths(1); pm.withDayOfMonth(minOf(sd, pm.lengthOfMonth())) }
        }
        val s0 = startOf(today).let { it.minusMonths(-offsetMonths.toLong()).let { m -> m.withDayOfMonth(minOf(sd, m.lengthOfMonth())) } }
        val e0 = s0.plusMonths(1).let { it.withDayOfMonth(minOf(sd, it.lengthOfMonth())) }
        val z = ZoneId.systemDefault()
        return s0.atStartOfDay(z).toInstant().toEpochMilli() to e0.atStartOfDay(z).toInstant().toEpochMilli()
    }

    /** (safe-per-day paise, days left, budgetPaise) or null if no budget basis. */
    fun safeToSpend(): Triple<Long, Int, Long>? {
        val (s, e) = cycleBounds()
        val spent = stats(s, e).spend
        var budget = monthlyBudget * 100
        if (budget <= 0) { val (ps, pe) = cycleBounds(-1); budget = stats(ps, pe).spend }
        if (budget <= 0) return null
        val now = System.currentTimeMillis()
        val daysLeft = (((e - now) / 86_400_000L).toInt() + 1).coerceAtLeast(1)
        return Triple(((budget - spent) / daysLeft).coerceAtLeast(0), daysLeft, budget)
    }

    // ---------- people and groups (kept so the same flatmates are one tap away) ----------
    fun people(): List<Person> = db.rawQuery("SELECT id,name FROM people ORDER BY name COLLATE NOCASE", null).use { c ->
        buildList { while (c.moveToNext()) add(Person(c.getLong(0), c.getString(1))) }
    }

    fun person(id: Long): Person? = people().firstOrNull { it.id == id }

    /** Returns the existing person with that name (any case) or saves a new one. */
    fun addPerson(name: String): Long {
        val n = name.trim().replace(Regex("\\s+"), " ")
        if (n.isEmpty()) return 0L
        people().firstOrNull { it.name.equals(n, true) }?.let { return it.id }
        val id = db.insert("people", null, ContentValues().apply { put("name", n); put("ts", System.currentTimeMillis()) }); bump(); return id
    }

    fun renamePerson(id: Long, name: String) {
        val n = name.trim(); if (n.isEmpty()) return
        db.execSQL("UPDATE people SET name=? WHERE id=?", arrayOf(n, id)); db.execSQL("UPDATE ledger SET person=? WHERE person_id=?", arrayOf(n, id)); bump()
    }

    fun deletePerson(id: Long) {
        db.delete("people", "id=?", arrayOf(id.toString())); db.delete("ledger", "person_id=?", arrayOf(id.toString()))
        groups().forEach { g -> if (id in g.members) saveGroup(g.id, g.name, g.members - id) }
        bump()
    }

    fun groups(): List<Group> = db.rawQuery("SELECT id,name,members FROM pgroups ORDER BY id", null).use { c ->
        buildList { while (c.moveToNext()) add(Group(c.getLong(0), c.getString(1), c.getString(2).split(',').mapNotNull { it.toLongOrNull() })) }
    }

    fun saveGroup(id: Long, name: String, members: List<Long>): Long {
        val cv = ContentValues().apply { put("name", name.trim()); put("members", members.joinToString(",")) }
        val gid = if (id == 0L) db.insert("pgroups", null, cv) else { db.update("pgroups", cv, "id=?", arrayOf(id.toString())); id }
        bump(); return gid
    }

    fun deleteGroup(id: Long) { db.delete("pgroups", "id=?", arrayOf(id.toString())); bump() }

    // ---------- udhaar ledger ----------
    fun ledger(): List<LedgerEntry> = db.rawQuery(
        "SELECT l.id,l.person_id,COALESCE(p.name,l.person),l.amount,l.paid,l.they_owe,l.note,l.ts,l.bad,l.txn_id FROM ledger l LEFT JOIN people p ON p.id=l.person_id ORDER BY l.ts DESC, l.id DESC", null).use { c ->
        buildList { while (c.moveToNext()) add(LedgerEntry(c.getLong(0), c.getLong(1), c.getString(2), c.getLong(3), c.getLong(4), c.getInt(5) == 1, c.getString(6), c.getLong(7), c.getInt(8) == 1, c.getLong(9))) }
    }

    fun addLedger(personId: Long, amount: Long, theyOweMe: Boolean, note: String, txnId: Long = 0L, ts: Long = System.currentTimeMillis()) {
        val name = person(personId)?.name ?: return
        insertLedger(personId, name, amount, theyOweMe, note, txnId, ts); bump()
    }

    private fun insertLedger(personId: Long, name: String, amount: Long, theyOweMe: Boolean, note: String, txnId: Long, ts: Long) {
        db.insert("ledger", null, ContentValues().apply {
            put("person", name); put("person_id", personId); put("amount", amount); put("they_owe", if (theyOweMe) 1 else 0)
            put("note", note); put("ts", ts); put("txn_id", txnId)
        })
    }

    fun deleteLedger(id: Long) { db.delete("ledger", "id=?", arrayOf(id.toString())); bump() }

    /** Back to fully open (undo a settle or a bad-debt mark). */
    fun reopenLedger(id: Long) { db.execSQL("UPDATE ledger SET paid=0, bad=0 WHERE id=$id"); bump() }

    fun setBad(id: Long, bad: Boolean) { db.execSQL("UPDATE ledger SET bad=${if (bad) 1 else 0} WHERE id=$id"); bump() }

    /** Everything this person owes me that is still open becomes a bad debt: still on record, no longer counted as owed. */
    fun setPersonBad(personId: Long, bad: Boolean) {
        if (bad) db.execSQL("UPDATE ledger SET bad=1 WHERE person_id=$personId AND they_owe=1 AND paid<amount")
        else db.execSQL("UPDATE ledger SET bad=0 WHERE person_id=$personId AND they_owe=1")
        bump()
    }

    fun personSummaries(): List<PersonSummary> {
        val all = ledger()
        return people().mapNotNull { p ->
            val es = all.filter { it.personId == p.id }
            if (es.isEmpty()) null else PersonSummary(p,
                es.filter { it.open && it.theyOweMe }.sumOf { it.remaining }, es.filter { it.open && !it.theyOweMe }.sumOf { it.remaining },
                es.filter { it.bad && it.theyOweMe && !it.settled }.sumOf { it.remaining }, es.count { it.open }, es.maxOf { it.ts })
        }
    }

    /** Spread [amount] over this person's open entries in one direction, oldest first. Returns what was applied. */
    private fun applyPayment(personId: Long, theyOweMe: Boolean, amount: Long, first: Long = 0L): Long {
        var left = amount
        for (e in ledger().filter { it.personId == personId && it.theyOweMe == theyOweMe && it.open }.sortedWith(compareBy<LedgerEntry>({ if (it.id == first) 0 else 1 }, { it.ts }))) {
            if (left <= 0) break
            val x = minOf(left, e.remaining)
            db.execSQL("UPDATE ledger SET paid=paid+$x WHERE id=${e.id}"); left -= x
        }
        return amount - left
    }

    /** [theyOweMe]: they paid me back. Otherwise I paid them. Moves the money in [account] too when one is given. */
    fun recordPayment(personId: Long, theyOweMe: Boolean, amount: Long, account: Long, firstEntry: Long = 0L): Long {
        val name = person(personId)?.name ?: return 0L
        val applied = applyPayment(personId, theyOweMe, amount, firstEntry)
        if (applied > 0 && account > 0) addTxn(applied, theyOweMe, "Settle", if (theyOweMe) "$name paid you back" else "Paid $name", account, System.currentTimeMillis(), "settle")
        bump(); return applied
    }

    /** Clear everything open between us in both directions. The difference is the only real money that moves. Returns the net (+ they paid me, - I paid them). */
    fun settleNet(personId: Long, account: Long): Long {
        val name = person(personId)?.name ?: return 0L
        val open = ledger().filter { it.personId == personId && it.open }
        val net = open.sumOf { if (it.theyOweMe) it.remaining else -it.remaining }
        open.forEach { db.execSQL("UPDATE ledger SET paid=amount WHERE id=${it.id}") }
        if (net != 0L && account > 0) addTxn(kotlin.math.abs(net), net > 0, "Settle", if (net > 0) "$name settled up" else "Settled up with $name", account, System.currentTimeMillis(), "settle")
        bump(); return net
    }

    fun splitLocked(txnId: Long): Boolean =
        db.rawQuery("SELECT COUNT(*) FROM ledger WHERE txn_id=? AND (paid>0 OR bad=1)", arrayOf(txnId.toString())).use { it.moveToFirst(); it.getInt(0) > 0 }

    fun clearSplitEntries(txnId: Long) { db.delete("ledger", "txn_id=?", arrayOf(txnId.toString())); bump() }

    fun splitEntries(txnId: Long): List<LedgerEntry> = ledger().filter { it.txnId == txnId }

    /**
     * Save a bill that is divided between people, in one go. When I paid (or received), the full amount hits the account
     * and each named person gets a udhaar entry for their share. When someone else paid, only my share is recorded and
     * I owe the payer. Spending stats only ever count my own share.
     */
    fun saveSplitTxn(existingId: Long, spec: SplitSpec, income: Boolean, cat: String, note: String, account: Long, ts: Long, source: String = "manual"): Long {
        val sh = spec.compute()
        if (!sh.valid) return -1L
        val someoneElsePaid = spec.payer != 0L
        val cv = ContentValues().apply {
            put("amount", if (someoneElsePaid) sh.mine else spec.total); put("income", if (income && !someoneElsePaid) 1 else 0)
            put("cat", cat); put("note", note); put("account", if (someoneElsePaid) 0L else account); put("ts", ts)
            put("share", if (someoneElsePaid) -1L else sh.mine); put("split", spec.toJson())
        }
        var id = existingId
        db.beginTransaction()
        try {
            if (existingId > 0) { db.update("txns", cv, "id=?", arrayOf(existingId.toString())); db.delete("ledger", "txn_id=?", arrayOf(existingId.toString())) }
            else { cv.put("source", if (demoLoading) "demo" else source); id = db.insert("txns", null, cv) }
            if (someoneElsePaid) {
                person(spec.payer)?.let { if (sh.mine > 0) insertLedger(it.id, it.name, sh.mine, false, note, id, ts) }
            } else {
                for ((pid, amt) in sh.others) { if (amt <= 0) continue; val p = person(pid) ?: continue; insertLedger(p.id, p.name, amt, !income, note, id, ts) }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        bump(); return id
    }

    // ---------- category budgets (paise per cycle) ----------
    fun budgets(): Map<String, Long> {
        val raw = prefs.getString("catBudgets", null) ?: return emptyMap()
        return try { val o = org.json.JSONObject(raw); o.keys().asSequence().associateWith { o.getLong(it) } } catch (_: Exception) { emptyMap() }
    }
    fun saveBudgets(m: Map<String, Long>) {
        val o = org.json.JSONObject(); m.filter { it.value > 0 }.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString("catBudgets", o.toString()).apply(); bump()
    }

    // ---------- scans ----------
    fun markScanLogged(id: Long) { db.execSQL("UPDATE scans SET logged=1 WHERE id=$id"); bump() }

    // ---------- erase ----------
    /** Everything the person put in, the vault and its key included. Only the look, the hidden balance and the payment app stay as they were set. */
    fun eraseAll() {
        db.beginTransaction()
        try {
            for (t in listOf("txns", "accounts", "scans", "cards", "ledger", "people", "pgroups")) db.delete(t, null, null)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        prefs.edit().apply { for (k in listOf("name", "budget", "cycle", "catBudgets", "quick", "lastPayAcc", "demoAccounts")) remove(k) }.apply()
        Vault.destroy()
        bump()
    }

    // ---------- sample data ----------
    private var demoLoading = false
    private fun count(sql: String): Int = db.rawQuery(sql, null).use { it.moveToFirst(); it.getInt(0) }
    private fun demoAccounts(): List<Long> = (prefs.getString("demoAccounts", "") ?: "").split(',').mapNotNull { it.toLongOrNull() }

    /** Nothing of the person's own here yet, so sample data can't get mixed up with it. */
    fun isEmpty(): Boolean = count("SELECT (SELECT COUNT(*) FROM txns)+(SELECT COUNT(*) FROM accounts)+(SELECT COUNT(*) FROM ledger)") == 0

    fun hasDemo(): Boolean = demoAccounts().isNotEmpty() || count("SELECT COUNT(*) FROM txns WHERE source='demo'") > 0

    private val demoSet = listOf(Triple("Savings", "4821", 184_500_00L), Triple("Credit card", "3281", -12_400_00L), Triple("Cash", "", 3_200_00L))

    /** Takes out the made-up entries and accounts. A sample account the person made their own stays: with the balance they typed,
     *  or, when they only renamed it or added entries to it, without its made-up opening balance. */
    fun clearDemo() {
        val all = accounts()
        val made = demoAccounts().mapIndexedNotNull { i, id -> val s = demoSet.getOrNull(i); val a = all.firstOrNull { it.id == id }; if (s != null && a != null) s to a else null }
        val typed = made.filter { (s, a) -> a.opening != s.third }.associate { (_, a) -> a.id to balance(a.id) }
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM ledger WHERE txn_id IN (SELECT id FROM txns WHERE source='demo')")
            db.execSQL("DELETE FROM txns WHERE source='demo'")
            for ((s, a) in made) {
                val bal = typed[a.id]
                val touched = a.name != s.first || a.last4 != s.second || a.linkedCard != 0L || listOf(a.holder, a.bank, a.ifsc, a.acctNoEnc, a.branch, a.upi).any { it.isNotBlank() }
                if (bal != null) setBalance(a.id, bal)
                else if (touched || txnCountFor(a.id) > 0) db.execSQL("UPDATE accounts SET opening=0 WHERE id=${a.id}")
                else db.delete("accounts", "id=?", arrayOf(a.id.toString()))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        prefs.edit().remove("demoAccounts").apply()
        bump()
    }

    /** Only ever adds, and only to an empty app. */
    fun loadDemo() {
        if (!isEmpty()) return
        demoLoading = true
        db.beginTransaction()
        try { addDemo(); db.setTransactionSuccessful() } finally { db.endTransaction(); demoLoading = false }
        bump()
    }

    private fun addDemo() {
        val (bank, card, cash) = demoSet.zip(listOf("bank", "card", "cash")).map { (s, kind) -> addAccount(s.first, kind, s.second, s.third) }
        prefs.edit().putString("demoAccounts", "$bank,$card,$cash").apply()
        val rnd = Random(7)
        val z = ZoneId.systemDefault(); val today = LocalDate.now()
        fun ts(daysAgo: Int, hour: Int = 13) = today.minusDays(daysAgo.toLong()).atTime(hour, rnd.nextInt(60)).atZone(z).toInstant().toEpochMilli()
        val items = listOf(
            Triple("Lunch", "Food", 349..899), Triple("Dinner", "Food", 249..799), Triple("Chai", "Food", 20..60),
            Triple("Cab", "Travel", 120..480), Triple("Auto", "Travel", 40..160), Triple("Groceries", "Groceries", 220..900),
            Triple("Online order", "Shopping", 399..2999), Triple("Phone recharge", "Bills", 299..299), Triple("Streaming", "Subscriptions", 199..199),
            Triple("Metro card", "Travel", 200..500), Triple("Pharmacy", "Health", 90..640),
        )
        for (d in 0..70) {
            repeat(rnd.nextInt(0, 4)) {
                val (n, c, r) = items[rnd.nextInt(items.size)]
                val small = r.last <= 160
                val acc = if (small) cash else listOf(bank, card, bank)[rnd.nextInt(3)]
                addTxn(rnd.nextLong(r.first.toLong(), r.last.toLong() + 1) * 100, false, c, n, acc, ts(d, rnd.nextInt(8, 22)))
            }
        }
        for (m in 0..2) {
            val d0 = today.minusMonths(m.toLong()).withDayOfMonth(1)
            val dd = (today.toEpochDay() - d0.toEpochDay()).toInt()
            addTxn(95_000_00, true, "Income", "Salary", bank, ts(dd.coerceAtLeast(0), 10), "demo")
            addTxn(24_000_00, false, "Rent", "Rent", bank, ts((dd + 4).coerceAtLeast(0), 11), "demo")
        }
        addTxn(2_500_00, true, "Income", "Freelance payout", bank, ts(6), "demo")
    }
}
