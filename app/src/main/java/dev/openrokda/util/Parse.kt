package dev.openrokda.util

import android.net.Uri
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

// ---------------- smart entry: "chai 40, auto 120 yesterday, rent 15,000" ----------------

data class Draft(val amount: Long, val income: Boolean, val cat: String, val note: String, val daysAgo: Int)

/** 15,000 or 1,50,000 or 1,500,000: commas inside a number, which don't end an entry. 1,2,3 is still three entries. */
private val groupedRe = Regex("""(?<![\d.,])(?:\d{1,2}(?:,\d{2})+,\d{3}|\d{1,3}(?:,\d{3})+)(?!\d)""")
private val sign = Regex.escape(CURRENCY.sign)
private val amtRe = Regex("""(?:$sign|(?<![a-z])(?:${CURRENCY.words}))?\s*(\d+(?:[.,]\d+)*)\s*(k|l|lacs?|lakhs?|cr|crores?)?(?:\s*(?:$sign|/-|(?:${CURRENCY.words})(?![a-z0-9])))?(?![a-z0-9])""", RegexOption.IGNORE_CASE)
private val incomeWords = Regex("""(?<![a-z])(?:salary|received|got paid|credited|refund|refunded|cashback|payout|income(?! tax)|earned)(?![a-z])|^\+|\s\+(?=\S*$)""", RegexOption.IGNORE_CASE)
private val splitRe = Regex("""[,;\n]+|\band\b""", RegexOption.IGNORE_CASE)
private val pastRe = Regex("""\b(yesterday|kal|parso|day before)\b""", RegexOption.IGNORE_CASE)
private val todayRe = Regex("""\b(today|aaj)\b""", RegexOption.IGNORE_CASE)
/** The asking and giving around a name: "bhai 200 de de", "Kabir ko 50 diye". */
private val giveRe = Regex("""(?:^|\s+)(?:ko\s+)?(?:de\s?(?:de|do|dena|diya|diye)|dedo)(?=\s|$)|\s+ko(?:\s+(?:diya|diye|dena))?$""", RegexOption.IGNORE_CASE)

fun smartParse(input: String): List<Draft> {
    val out = ArrayList<Draft>()
    input.replace(groupedRe) { it.value.replace(",", "") }.split(splitRe).map { it.trim() }.filter { it.isNotEmpty() }.forEach { chunk ->
        val daysAgo = when (pastRe.find(chunk)?.value?.lowercase()) { null -> 0; "parso", "day before" -> 2; else -> 1 }
        val s = chunk.replace(pastRe, " ").replace(todayRe, " ")
        val m = amtRe.findAll(s).lastOrNull() ?: return@forEach
        var n = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return@forEach
        when (m.groupValues[2].lowercase().trimEnd('s')) { "k" -> n *= 1_000; "l", "lac", "lakh" -> n *= 100_000; "cr", "crore" -> n *= 10_000_000 }
        val paise = Math.round(n * 100)
        if (paise <= 0) return@forEach
        val note = s.replaceRange(m.range, " ").replace(Regex("""\s+"""), " ").trim().trim('-', ':', '+').trim().replace(giveRe, "").trim()
        val income = incomeWords.containsMatchIn(chunk)
        val label = note.ifBlank { if (income) "Income" else "Expense" }
        out += Draft(paise, income, if (income) "Income" else guessCategory(label), label.replaceFirstChar { it.uppercase() }, daysAgo)
    }
    return out
}

// ---------------- UPI QR ----------------

data class Upi(val raw: String, val vpa: String, val name: String, val amountPaise: Long?, val note: String)

fun parseUpi(raw: String): Upi? {
    if (!raw.startsWith("upi://", ignoreCase = true)) return null
    return try {
        val u = Uri.parse(raw)
        val pa = u.getQueryParameter("pa") ?: return null
        val am = u.getQueryParameter("am")?.toDoubleOrNull()?.takeIf { it > 0 }?.let { Math.round(it * 100) }
        Upi(raw, pa, u.getQueryParameter("pn") ?: "", am, u.getQueryParameter("tn") ?: "")
    } catch (e: Exception) { null }
}

fun daysAgoToTs(daysAgo: Int, hour: Int = 12): Long =
    LocalDate.now().minusDays(daysAgo.toLong()).atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli().let {
        if (daysAgo == 0) System.currentTimeMillis() else it
    }
