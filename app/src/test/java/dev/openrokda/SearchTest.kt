package dev.openrokda

import dev.openrokda.data.searchWhere
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTest {
    private val d = TestDb().apply {
        exec("INSERT INTO people(id,name,ts) VALUES(1,'Ravi',1),(2,'Meera',1)")
        exec("INSERT INTO txns(id,amount,income,cat,note,account,ts,share) VALUES(1,25000,0,'Food','Swiggy',1,1,-1)")
        exec("INSERT INTO txns(id,amount,income,cat,note,account,ts,share) VALUES(2,25050,0,'Travel','Uber to airport',1,2,-1)")
        exec("INSERT INTO txns(id,amount,income,cat,note,account,ts,share) VALUES(3,185000,0,'Food','Pizza night',1,3,61668)")      // split with Ravi and Meera
        exec("INSERT INTO txns(id,amount,income,cat,note,account,ts,share) VALUES(4,9500000,1,'Income','Salary',1,4,-1)")
        exec("INSERT INTO txns(id,amount,income,cat,note,account,ts,share) VALUES(5,125000,0,'Shopping','100% cotton_shirt',1,5,-1)")
        exec("INSERT INTO txns(id,amount,income,cat,note,account,ts,share) VALUES(6,20000,1,'Settle','Ravi paid you back',1,6,-1)")
        exec("INSERT INTO txns(id,amount,income,cat,note,account,ts,share) VALUES(7,50000,0,'Fun','Movie',0,7,-1)")                 // Meera paid, I owe her
        exec("INSERT INTO ledger(id,person,amount,they_owe,ts,person_id,txn_id) VALUES(1,'Ravi',61666,1,3,1,3),(2,'Meera',61666,1,3,2,3),(3,'Meera',50000,0,7,2,7)")
        exec("INSERT INTO ledger(id,person,amount,they_owe,ts,person_id,txn_id) VALUES(4,'Old name',100,1,1,2,0)")                  // a loan, not tied to an entry
    }
    private fun find(q: String): List<Long> { val (w, a) = searchWhere(q); return d.rows("SELECT id FROM txns WHERE $w ORDER BY id", *a.toTypedArray()).map { it[0] as Long } }

    @Test fun noteAndCategory() {
        assertEquals(listOf(1L), find("swig")); assertEquals(listOf(1L, 3L), find("food")); assertEquals(listOf(2L), find("  AIRPORT ")); assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L), find(""))
        assertEquals(emptyList<Long>(), find("zzz"))
    }
    @Test fun person() {
        assertEquals(listOf(3L, 6L), find("ravi"))        // the split with him, and the entry that names him
        assertEquals(listOf(3L, 7L), find("Meera")); assertEquals(emptyList<Long>(), find("Old name"))
    }
    @Test fun amount() {
        assertEquals(listOf(1L, 2L), find("250")); assertEquals(listOf(2L), find("250.50")); assertEquals(listOf(2L), find("250.5")); assertEquals(listOf(1L), find("250.00"))
        assertEquals(listOf(5L), find("₹1,250")); assertEquals(listOf(5L), find("rs 1250")); assertEquals(listOf(4L), find("95,000"))
        assertEquals(listOf(3L), find("616")); assertEquals(listOf(3L), find("616.68")); assertEquals(listOf(3L), find("1850"))     // my share of the pizza, and the bill
        assertEquals(emptyList<Long>(), find("25")); assertEquals(listOf(5L), find("100"))                                          // "100" is in a note, no entry is ₹100
    }
    @Test fun signsThatMeanSomethingToTheDatabaseAreOnlyLetters() {
        assertEquals(listOf(5L), find("100%")); assertEquals(listOf(5L), find("cotton_s")); assertEquals(emptyList<Long>(), find("c_tton")); assertEquals(listOf(5L), find("%")); assertEquals(listOf(5L), find("_"))
        assertEquals(emptyList<Long>(), find("'; DROP TABLE txns; --")); assertEquals(7, find("").size)
    }
}
