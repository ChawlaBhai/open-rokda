package dev.openrokda

import dev.openrokda.data.Txn
import dev.openrokda.data.csvOf
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class CsvTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    @Test fun oneLineEachWithCommasAndQuotesKeptInTheirCell() {
        val csv = csvOf(listOf(
            Txn(2, 123456, false, "Food", "Pizza, \"large\"\nwith friends", 1, 1798482600000, "manual"),   // 29 Dec 2026, 00:00 in India
            Txn(1, 9500000, true, "Income", "Salary", 9, 1798482599999, "import")), mapOf(1L to "Savings, main"), ist)
        assertEquals("date,type,category,note,amount_inr,account\n" +
            "2026-12-29,expense,\"Food\",\"Pizza, \"\"large\"\"\nwith friends\",1234.56,\"Savings, main\"\n" +
            "2026-12-28,income,\"Income\",\"Salary\",95000.00,\"\"\n", csv)
    }
    @Test fun aLongHistoryIsOnlyAsLongAsItsLines() {
        val many = List(50_000) { Txn(it.toLong(), 100L * it, false, "Other", "Entry $it", 1, 1798482600000, "manual") }
        assertEquals(50_001, csvOf(many, emptyMap(), ist).lineSequence().count { it.isNotEmpty() })
    }
}
