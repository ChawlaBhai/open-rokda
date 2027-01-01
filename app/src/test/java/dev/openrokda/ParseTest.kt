package dev.openrokda

import dev.openrokda.util.guessCategory
import dev.openrokda.util.smartParse
import org.junit.Assert.assertEquals
import org.junit.Test

class ParseTest {
    /** "note|rupees|category|days ago", with + in front of the rupees for income. */
    private fun read(s: String) = smartParse(s).map { "${it.note}|${if (it.income) "+" else ""}${(it.amount / 100.0).toBigDecimal().stripTrailingZeros().toPlainString()}|${it.cat}|${it.daysAgo}" }
    private fun same(s: String, vararg want: String) = assertEquals(s, want.toList(), read(s))

    @Test fun commasInsideANumberDontCutIt() {
        same("rent 15,000", "Rent|15000|Rent|0")
        same("rent 15,000, chai 20", "Rent|15000|Rent|0", "Chai|20|Food|0")
        same("rent 15,000,chai 20", "Rent|15000|Rent|0", "Chai|20|Food|0")
        same("car 1,50,000", "Car|150000|Other|0")
        same("house 1,20,00,000", "House|12000000|Other|0")
        same("car 1,500,000", "Car|1500000|Other|0")
        same("Rs 1,299.50 amazon", "Amazon|1299.5|Shopping|0")
        same("₹2,000 shoes", "Shoes|2000|Shopping|0")
    }
    @Test fun otherCommasStillSeparate() {
        same("chai 40, auto 120 yesterday, rent 15k, salary 95k", "Chai|40|Food|0", "Auto|120|Travel|1", "Rent|15000|Rent|0", "Salary|+95000|Income|0")
        same("1,2,3", "Expense|1|Other|0", "Expense|2|Other|0", "Expense|3|Other|0")
        same("chai 20,auto 50", "Chai|20|Food|0", "Auto|50|Travel|0")
        same("chai 20, 500 petrol", "Chai|20|Food|0", "Petrol|500|Travel|0")
        same("chai 20,30", "Chai|20|Food|0", "Expense|30|Other|0")
    }
    @Test fun bigShortForms() {
        same("1.5k petrol", "Petrol|1500|Travel|0"); same("2 lakh car", "Car|200000|Other|0"); same("2 lakhs car", "Car|200000|Other|0")
        same("3 lac bike", "Bike|300000|Other|0"); same("1.2cr house", "House|12000000|Other|0"); same("1 crore house", "House|10000000|Other|0"); same("5 K rent", "Rent|5000|Rent|0")
        same("chai 5 kal", "Chai|5|Food|1")
    }
    @Test fun rupeesOnEitherSide() {
        same("10rs toffee", "Toffee|10|Other|0"); same("10 rs toffee", "Toffee|10|Other|0"); same("toffee 10rs.", "Toffee|10|Other|0"); same("toffee 10 rupees", "Toffee|10|Other|0")
        same("20/- chai", "Chai|20|Food|0"); same("chai ₹20", "Chai|20|Food|0"); same("rs. 99 recharge", "Recharge|99|Bills|0"); same("1.5k rs petrol", "Petrol|1500|Travel|0")
        same("chairs 500", "Chairs|500|Other|0"); same("flowers 200", "Flowers|200|Other|0")
        same("crocin 10mg 45", "Crocin 10mg|45|Other|0")
    }
    @Test fun askingWordsAreNotAName() {
        same("bhai 200 de de", "Bhai|200|Other|0"); same("bhai 200 dedo", "Bhai|200|Other|0"); same("200 de de bhai", "Bhai|200|Other|0"); same("200 de de", "Expense|200|Other|0")
        same("Kabir ko 50 diye", "Kabir|50|Other|0"); same("mummy ko 500 de diye", "Mummy|500|Other|0"); same("Kabir ko 50", "Kabir|50|Other|0")
        same("cafe de paris 300", "Cafe de paris|300|Food|0"); same("diya 50", "Diya|50|Other|0"); same("Diya udhaar 50", "Diya udhaar|50|Udhaar|0")
    }
    @Test fun keywordsAreWholeWords() {
        fun cat(want: String, vararg t: String) = t.forEach { assertEquals(it, want, guessCategory(it)) }
        cat("Other", "chocolate", "steak", "current", "business class", "cabbage", "public library", "automatic umbrella", "training", "teacher", "watermelon", "video", "talent show", "chocolate bar", "silent", "vibe")
        cat("Food", "Chai", "teas", "2 pizzas", "McDonald's", "Domino's", "lunches", "swiggystores@icici", "zomato-order@paytm", "business lunch")
        cat("Travel", "Ola", "ola cab", "buses", "Uber", "uberindia@axis", "autos", "olacabs@ybl")
        cat("Groceries", "groceries", "grocery", "vegetables", "Fruits", "blinkit.pay@hdfc"); cat("Shopping", "shoes", "amazonpay@apl")
        cat("Bills", "vi recharge", "vi", "electricity", "gas bill", "JioFiber"); cat("Rent", "pg rent", "PG", "house rent")
        cat("Fun", "movies", "bar", "bar tab", "party"); cat("Health", "medicines", "1mg", "apollopharmacy@ybl"); cat("Udhaar", "lent Bunty", "udhaar")
        cat("Subscriptions", "netflixupi@hdfcbank", "Google One")
    }
    @Test fun incomeWordsAreWholeToo() {
        same("refund 200 flipkart", "Refund flipkart|+200|Income|0"); same("+500 found in jeans", "Found in jeans|+500|Income|0"); same("freelance +5000", "Freelance|+5000|Income|0")
        same("income tax 5000", "Income tax|5000|Other|0"); same("chai + samosa 40", "Chai + samosa|40|Food|0")
    }
    @Test fun daysAreTakenOutWhole() {
        same("kal kalakand 50", "Kalakand|50|Other|1"); same("Uber 340.50 parso", "Uber|340.5|Travel|2"); same("today samosa 30", "Samosa|30|Other|0"); same("chai 20 kal kal", "Chai|20|Food|1")
    }
    @Test fun nothingToRead() { same("hello"); same("0 chai"); same("") }
}
