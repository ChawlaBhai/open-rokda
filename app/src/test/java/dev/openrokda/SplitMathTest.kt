package dev.openrokda

import dev.openrokda.data.SplitSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitMathTest {
    @Test fun equalSplitKeepsTheRemainderWithMe() {
        val s = SplitSpec(total = 100_00, people = listOf(1, 2), n = 3).compute()   // 3 people, ₹100
        assertEquals(33_34, s.mine); assertEquals(33_33L, s.others[1]); assertEquals(33_33L, s.others[2])
        assertEquals(100_00, s.mine + s.others.values.sum() + s.untracked)
    }
    @Test fun unnamedPeopleAreOnlyDividedNotTracked() {
        val s = SplitSpec(total = 1200_00, n = 4).compute()
        assertEquals(300_00, s.mine); assertTrue(s.others.isEmpty()); assertEquals(900_00, s.untracked)
    }
    @Test fun namedPeopleRaiseTheCount() {
        val sp = SplitSpec(total = 900_00, people = listOf(1, 2, 3), n = 2)
        assertEquals(4, sp.count); assertEquals(225_00, sp.compute().mine)
    }
    @Test fun notIncludingMeGivesMeNothing() {
        val s = SplitSpec(total = 100_00, people = listOf(1, 2, 3), n = 3, includeMe = false).compute()
        assertEquals(0, s.mine); assertEquals(100_00, s.others.values.sum())
    }
    @Test fun customAmountsLeaveTheRestToMe() {
        val s = SplitSpec(total = 1000_00, people = listOf(1, 2), custom = mapOf(1L to 300_00, 2L to 250_00)).compute()
        assertTrue(s.valid); assertEquals(450_00, s.mine)
    }
    @Test fun customAmountsAboveTheBillAreRejected() {
        assertFalse(SplitSpec(total = 100_00, people = listOf(1), custom = mapOf(1L to 150_00)).compute().valid)
    }
    @Test fun someoneElsePaidMeansOnlyMyShare() {
        val s = SplitSpec(total = 2000_00, payer = 7, n = 4).compute()
        assertEquals(500_00, s.mine); assertTrue(s.others.isEmpty())
    }
    @Test fun zeroAmountIsInvalid() { assertFalse(SplitSpec(total = 0, n = 2).compute().valid) }
}
