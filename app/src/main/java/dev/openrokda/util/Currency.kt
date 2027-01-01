package dev.openrokda.util

import java.util.Locale

/** 1,50,000 or 150,000. */
enum class Grouping { INDIAN, THOUSANDS }

/** How money looks, and what people type for it. Amounts are always stored in hundredths, so this fits currencies with two decimals. */
data class Currency(
    /** ISO code, used in the name of the CSV column. */
    val code: String,
    val sign: String,
    /** What may stand before or after a typed amount, as a regular expression in lower case: "20 rs", "usd 15". */
    val words: String,
    val grouping: Grouping,
)

val INR = Currency("INR", "₹", """rs\.?|inr|rupees?|rupaye""", Grouping.INDIAN)
val USD = Currency("USD", "$", "usd|dollars?|bucks?", Grouping.THOUSANDS)
val EUR = Currency("EUR", "€", "eur|euros?", Grouping.THOUSANDS)

/** The currency of the whole app: every screen, widget, reminder and export. Change it here. */
val CURRENCY = INR

/** 36728900 -> ("3,67,289", "00") in Indian grouping, ("367,289", "00") in thousands. */
fun moneyParts(amount: Long, grouping: Grouping = CURRENCY.grouping): Pair<String, String> {
    val neg = amount < 0
    val p = kotlin.math.abs(amount)
    val whole = (p / 100).toString()
    val dec = "%02d".format(Locale.US, p % 100)
    val step = if (grouping == Grouping.INDIAN) 2 else 3
    val grouped = if (whole.length <= 3) whole else whole.dropLast(3).reversed().chunked(step).joinToString(",").reversed() + "," + whole.takeLast(3)
    return (if (neg) "-$grouped" else grouped) to dec
}

fun money(amount: Long, decimals: Boolean = false, currency: Currency = CURRENCY): String {
    val (w, d) = moneyParts(amount, currency.grouping)
    return if (decimals) "${currency.sign}$w.$d" else "${currency.sign}$w"
}
