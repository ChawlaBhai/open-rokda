package dev.openrokda

import dev.openrokda.data.Backup
import dev.openrokda.data.Schema
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupTest {
    private val settings = mapOf<String, Any>("name" to "Asha \"A\" ₹", "theme" to 1, "hide" to true, "budget" to 40000L, "cycle" to 5, "upiPkg" to "com.example.pay", "linkStyle" to 2,
        "catBudgets" to """{"Food":800000,"Travel":250000}""", "quick" to """[{"l":"Chai","e":"☕","a":2000,"c":"Food","n":"Chai","acc":2}]""",
        "lastPayAcc" to 2L, "demoAccounts" to "1,2", "lock" to true)

    /** At least two rows in every table, with the awkward values: nothing at all, quotes, commas, another script, a minus, a big number. */
    private fun full() = TestDb().apply {
        exec("INSERT INTO accounts(id,name,kind,last4,opening,color,holder,bank,ifsc,acctno,branch,upi,acct_type,linked_card) VALUES(1,'Savings, \"main\"','bank','4821',18450000,0,'Asha Rao','Sample Bank','ABCD0123456','ENC-ACCOUNT-NUMBER','Indiranagar','asha@bank','Savings',2)")
        exec("INSERT INTO accounts(id,name,kind,opening,color) VALUES(2,'नकद','cash',-1240000,3)")
        exec("INSERT INTO cards(id,label,bank,network,kind,holder,last4,number_enc,expiry,cvv_enc,account,notes,pin_enc) VALUES(2,'Millennia','Sample Bank','Visa','credit','ASHA RAO','3281','ENC-CARD-NUMBER','09/29','ENC-CVV',1,'ENC-ish note: locker 14','ENC-PIN')")
        exec("INSERT INTO cards(id,label) VALUES(5,'Spare')")
        exec("INSERT INTO txns(id,amount,income,cat,note,account,ts,source,ref,share,split) VALUES(1,120000,0,'Food','Pizza, with ''friends''',1,1766900000000,'manual',NULL,40000,'{\"t\":120000,\"py\":0,\"pp\":[1,2],\"n\":0,\"me\":true}')")
        exec("INSERT INTO txns(id,amount,income,cat,note,account,ts,source,ref) VALUES(2,9500000,1,'Income','Salary',1,1764500000000,'import','bank:8812')")
        exec("INSERT INTO txns(id,amount,income,cat,note,account,ts,source) VALUES(7,9223372036854775000,0,'Other','',2,1,'quick')")
        exec("INSERT INTO scans(id,payee,vpa,amount,ts,logged,account,cat,raw,split) VALUES(1,'Chai Point','chai@upi',NULL,1766900000001,0,0,'Other','upi://pay?pa=chai@upi&pn=Chai%20Point','')")
        exec("INSERT INTO scans(id,payee,vpa,amount,ts,logged,account,cat,raw,split) VALUES(2,'Auto','auto@upi',7500,1766900000002,1,2,'Travel','upi://pay?pa=auto@upi','{\"t\":7500}')")
        exec("INSERT INTO people(id,name,ts) VALUES(1,'Ravi',1766000000000)")
        exec("INSERT INTO people(id,name,ts) VALUES(2,'Meera',1766000000001)")
        exec("INSERT INTO pgroups(id,name,members) VALUES(1,'Flat 302','1,2')")
        exec("INSERT INTO pgroups(id,name,members) VALUES(2,'Empty','')")
        exec("INSERT INTO ledger(id,person,amount,they_owe,note,ts,settled,person_id,paid,bad,txn_id) VALUES(1,'Ravi',40000,1,'Pizza',1766900000000,0,1,15000,0,1)")
        exec("INSERT INTO ledger(id,person,amount,they_owe,note,ts,settled,person_id,paid,bad,txn_id) VALUES(2,'Meera',40000,1,'Pizza',1766900000000,0,2,0,1,1)")
        exec("INSERT INTO ledger(id,person,amount,they_owe,note,ts,person_id) VALUES(3,'Meera',250000,0,'Rent share',1766900000005,2)")
    }

    private fun file(d: TestDb = full(), with: Map<String, Any> = settings) = Backup.write(d, with, "1.3", 4, 1767052800000)

    @Test fun everyTableAndSettingComesBack() {
        val a = full()
        for (t in Schema.tables(a)) assertTrue("the test has no rows for $t", a.rows("SELECT COUNT(*) FROM $t")[0][0] as Long >= 2)
        val f = Backup.read(file(a))
        assertEquals(1, f.format); assertEquals(Schema.VERSION, f.schema); assertEquals("1.3", f.appVersion); assertEquals(1767052800000, f.made); assertEquals(3, f.count("txns"))
        val b = TestDb(); Backup.restore(b, f)
        // the same, but for what the vault keeps to itself
        val want = a.apply {
            exec("UPDATE accounts SET acctno=''"); exec("UPDATE cards SET number_enc='', cvv_enc='', pin_enc='', expiry='', notes=''")
        }.dump()
        assertEquals(want, b.dump())
        assertEquals(listOf("accounts", "cards", "ledger", "people", "pgroups", "scans", "txns"), b.dump().keys.toList())
        // the lock and the app's own markers stay on the phone they were set on
        assertEquals((settings - "lock").keys, f.settings.keys)
        for ((k, v) in f.settings) when (k) {
            "catBudgets" -> assertEquals(mapOf("Food" to 800000L, "Travel" to 250000L), JSONObject(v as String).let { o -> o.keys().asSequence().associateWith { o.getLong(it) } })
            "quick" -> assertEquals(listOf("Chai", "☕", 2000L, "Food", "Chai", 2L), JSONArray(v as String).also { assertEquals(1, it.length()) }.getJSONObject(0).let { q -> listOf(q.get("l"), q.get("e"), q.getLong("a"), q.get("c"), q.get("n"), q.getLong("acc")) })
            else -> assertEquals(k, settings[k], v)
        }
        // ids go on from where the file left them
        assertEquals(8L, b.insert("INSERT INTO txns(amount,income,cat,account,ts) VALUES(1,0,'Other',1,2)"))
    }

    @Test fun vaultSecretsAreNotInTheFile() {
        val text = file()
        for (s in listOf("ENC-ACCOUNT-NUMBER", "ENC-CARD-NUMBER", "ENC-CVV", "ENC-PIN", "09/29", "locker 14")) assertFalse(s, text.contains(s))
        assertTrue(text.contains("Millennia")); assertTrue(text.contains("ABCD0123456"))
    }

    @Test fun aCardThatWasAlreadyOnThePhoneKeepsItsNumber() {
        val phone = full()
        val f = Backup.read(file(phone))
        phone.exec("UPDATE cards SET last4='9999' WHERE id=5"); phone.exec("UPDATE cards SET number_enc='ENC-SPARE' WHERE id=5")   // another card took this slot since
        phone.exec("INSERT INTO txns(amount,income,cat,account,ts) VALUES(5,0,'Other',1,3)")
        Backup.restore(phone, f)
        assertEquals(listOf(listOf<Any?>("ENC-CARD-NUMBER", "09/29", "ENC-CVV", "ENC-PIN", "ENC-ish note: locker 14")), phone.rows("SELECT number_enc,expiry,cvv_enc,pin_enc,notes FROM cards WHERE id=2"))
        assertEquals(listOf(listOf<Any?>("", "")), phone.rows("SELECT number_enc,last4 FROM cards WHERE id=5"))
        assertEquals(listOf(listOf<Any?>("ENC-ACCOUNT-NUMBER")), phone.rows("SELECT acctno FROM accounts WHERE id=1"))
        assertEquals(3L, phone.rows("SELECT COUNT(*) FROM txns")[0][0])
    }

    private fun obj(vararg kv: Pair<String, Any?>) = JSONObject().apply { kv.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) } }
    private fun arr(vararg o: JSONObject) = JSONArray().apply { o.forEach { put(it) } }

    /** A file as the app would have written it before people and splits existed (tables as of version 3). */
    private fun oldFile() = obj("app" to "rokda", "format" to 1, "schema" to 3, "appVersion" to "0.9", "made" to "2026-12-01T10:00:00Z",
        "settings" to obj("name" to "Asha", "budget" to 30000),
        "tables" to obj(
            "accounts" to arr(obj("id" to 4, "name" to "Savings", "kind" to "bank", "last4" to "", "opening" to 500000, "color" to 1, "holder" to "", "bank" to "", "ifsc" to "", "acctno" to "", "branch" to "", "upi" to "", "acct_type" to "Savings", "linked_card" to 0)),
            "txns" to arr(obj("id" to 9, "amount" to 30000, "income" to 0, "cat" to "Food", "note" to "Lunch", "account" to 4, "ts" to 1764500000000, "source" to "manual", "ref" to null)),
            "scans" to arr(), "cards" to arr(),
            "ledger" to arr(
                obj("id" to 1, "person" to "Ravi", "amount" to 20000, "they_owe" to 1, "note" to "Cab", "ts" to 1764500000001, "settled" to 0),
                obj("id" to 2, "person" to " ravi ", "amount" to 5000, "they_owe" to 0, "note" to "", "ts" to 1764500000002, "settled" to 1),
                obj("id" to 3, "person" to "Meera", "amount" to 7000, "they_owe" to 1, "note" to "", "ts" to 1764500000003, "settled" to 0)))).toString()

    @Test fun aFileFromAnOlderVersionIsBroughtUpToToday() {
        val f = Backup.read(oldFile())
        assertEquals(3, f.schema); assertEquals("0.9", f.appVersion); assertEquals(mapOf<String, Any>("name" to "Asha", "budget" to 30000L), f.settings)
        val d = full(); Backup.restore(d, f)
        assertEquals(TestDb().dump().keys, d.dump().keys)                      // today's tables, all of them
        assertEquals(listOf(listOf<Any?>(9L, 30000L, -1L, "")), d.rows("SELECT id,amount,share,split FROM txns"))
        assertEquals(listOf("Meera", "Ravi"), d.rows("SELECT name FROM people ORDER BY name").map { it[0] })
        val ravi = d.rows("SELECT id FROM people WHERE name='Ravi'")[0][0]
        assertEquals(listOf(listOf(ravi, 0L), listOf(ravi, 5000L)), d.rows("SELECT person_id,paid FROM ledger WHERE id IN (1,2) ORDER BY id"))
        assertEquals(0L, d.rows("SELECT COUNT(*) FROM cards")[0][0]); assertEquals(1L, d.rows("SELECT COUNT(*) FROM accounts")[0][0])
    }

    @Test fun theFirstTablesOfAllStillRestore() {
        val f = Backup.read(obj("app" to "rokda", "format" to 1, "schema" to 1, "tables" to obj(
            "accounts" to arr(obj("id" to 1, "name" to "Cash", "kind" to "cash")), "scans" to arr(),
            "txns" to arr(obj("id" to 1, "amount" to 2000, "income" to 0, "cat" to "Food", "account" to 1, "ts" to 5)))).toString())
        val d = TestDb(); Backup.restore(d, f)
        assertEquals(listOf(listOf<Any?>("Cash", "Savings", 0L)), d.rows("SELECT name,acct_type,linked_card FROM accounts"))
        assertEquals(listOf(listOf<Any?>(2000L, "manual", -1L)), d.rows("SELECT amount,source,share FROM txns"))
        assertTrue(f.settings.isEmpty()); assertEquals(0L, f.made)
    }

    private fun edit(change: (JSONObject) -> Unit) = JSONObject(file()).also(change).toString()
    private fun row(o: JSONObject, table: String, i: Int = 0) = o.getJSONObject("tables").getJSONArray(table).getJSONObject(i)

    @Test fun aDamagedFileChangesNothing() {
        val good = file()
        val damaged = linkedMapOf(
            "cut short" to good.take(good.length * 2 / 3),
            "empty" to "",
            "not a backup" to "date,type,category\n2026-12-30,expense,Food",
            "another app's file" to edit { it.put("app", "notes") },
            "no tables" to edit { it.remove("tables") },
            "tables not a list" to edit { it.getJSONObject("tables").put("txns", "none") },
            "a table missing" to edit { it.getJSONObject("tables").remove("people") },
            "a table too many" to edit { it.getJSONObject("tables").put("sqlite_master", JSONArray()) },
            "a row that is not a row" to edit { it.getJSONObject("tables").getJSONArray("txns").put(7) },
            "words where an amount belongs" to edit { row(it, "txns").put("amount", "a lot") },
            "half a rupee where paise belong" to edit { row(it, "txns").put("amount", 10.5) },
            "a number where a name belongs" to edit { row(it, "people").put("name", 12) },
            "nothing where an amount must be" to edit { row(it, "ledger").put("amount", JSONObject.NULL) },
            "an amount left out" to edit { row(it, "txns", 1).remove("amount") },
            "a column that doesn't exist" to edit { row(it, "accounts").put("pin", "1234") },
            "a column that is really a command" to edit { row(it, "accounts").put("name) VALUES('x'); DROP TABLE txns; --", "x") },
            "a row without its id" to edit { row(it, "people").remove("id") },
            "the same id twice" to edit { row(it, "people", 1).put("id", 1) },
            "the same reference twice" to edit { row(it, "txns", 0).put("ref", "bank:8812") },
            "a setting of the wrong kind" to edit { it.getJSONObject("settings").put("budget", "lots") },
            "quick buttons of the wrong kind" to edit { it.getJSONObject("settings").put("quick", JSONArray().put(JSONObject().put("l", 5))) },
            "tables from before the first" to edit { it.put("schema", 0) },
        )
        val newer = listOf(edit { it.put("format", Backup.FORMAT + 1) }, edit { it.put("schema", Schema.VERSION + 1) })
        val d = full(); d.exec("INSERT INTO people(id,name,ts) VALUES(9,'Only on the phone',1)")
        val before = d.dump()
        for ((what, text) in damaged + newer.mapIndexed { i, t -> "newer $i" to t }) {
            try { Backup.restore(d, Backup.read(text)); fail("$what was taken") }
            catch (e: Backup.Bad) { assertEquals(what, if (what.startsWith("newer")) Backup.NEWER else Backup.DAMAGED, e.message) }
            assertEquals(what, before, d.dump())
        }
        // and the good file still goes in after all that
        Backup.restore(d, Backup.read(good)); assertEquals(0L, d.rows("SELECT COUNT(*) FROM people WHERE id=9")[0][0])
    }

    @Test fun anEmptyAppBacksUpAndRestores() {
        val f = Backup.read(Backup.write(TestDb(), emptyMap<String, Any>(), "1.3", 4, 0))
        val d = full(); Backup.restore(d, f)
        assertTrue(d.dump().values.all { it.isEmpty() }); assertTrue(f.settings.isEmpty())
    }
}
