package dev.openrokda

import dev.openrokda.util.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {
    @Test fun rupeesAreGroupedTheIndianWay() {
        assertEquals("₹0", money(0, currency = INR)); assertEquals("₹999", money(999_00, currency = INR)); assertEquals("₹1,000", money(1_000_00, currency = INR))
        assertEquals("₹3,67,289.05", money(367_289_05, true, INR)); assertEquals("₹-1,20,00,000", money(-12_000_000_00, currency = INR))
    }
    @Test fun otherCurrenciesAreGroupedInThousands() {
        assertEquals("$367,289.05", money(367_289_05, true, USD)); assertEquals("€12,000,000", money(12_000_000_00, currency = EUR)); assertEquals("$-999", money(-999_00, currency = USD))
    }
    @Test fun everyWordListPointsToACategory() {
        val names = Categories.map { it.name }
        assertEquals("a category is listed twice", names.distinct(), names)
        for ((_, cat) in keywordCats) assertTrue("no category called $cat", cat in names)
        assertTrue(names.containsAll(listOf("Udhaar", "Other", "Income", "Transfer", "Settle"))); assertTrue(names.containsAll(IncomeCats))
    }
    @Test fun aMonthHasItsOwnNumberOfDays() {
        val india = java.time.ZoneId.of("Asia/Kolkata"); val berlin = java.time.ZoneId.of("Europe/Berlin")
        fun days(m: Int, zone: java.time.ZoneId): Int {
            val first = java.time.LocalDate.of(2026, m, 1)
            return dev.openrokda.data.daysIn(first.atStartOfDay(zone).toInstant().toEpochMilli(), first.plusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli(), zone)
        }
        assertEquals(31, days(12, india)); assertEquals(28, days(2, india))
        assertEquals(31, days(3, berlin)); assertEquals(31, days(10, berlin))   // an hour shorter and an hour longer
    }
}
