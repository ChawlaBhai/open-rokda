package dev.openrokda.data

import dev.openrokda.util.CURRENCY

/**
 * The search box over the entries, as a WHERE on txns and its arguments. Words look in the note, the category and the people an entry
 * was split with or lent to. A number looks for that amount too: "250" finds ₹250 with any paise, "250.50" only that, and the comma
 * and the ₹ of "₹1,250" are ignored. On a split, your own share counts as well as the bill.
 */
fun searchWhere(query: String): Pair<String, List<String>> {
    val q = query.trim()
    if (q.isEmpty()) return "1=1" to emptyList()
    val like = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
    val sql = StringBuilder("(note LIKE ? ESCAPE '\\' OR cat LIKE ? ESCAPE '\\' OR id IN (SELECT l.txn_id FROM ledger l LEFT JOIN people p ON p.id=l.person_id WHERE COALESCE(p.name,l.person) LIKE ? ESCAPE '\\')")
    val args = mutableListOf(like, like, like)
    val m = Regex("""^(?:${Regex.escape(CURRENCY.sign)}|${CURRENCY.words})?\s*(\d{1,12})(?:\.(\d{1,2}))?\.?$""", RegexOption.IGNORE_CASE).find(q.replace(",", ""))
    if (m != null) {
        val rupees = m.groupValues[1].toLong(); val dec = m.groupValues[2]
        if (dec.isEmpty()) { sql.append(" OR amount/100=CAST(? AS INTEGER) OR (share>=0 AND share/100=CAST(? AS INTEGER))"); args += rupees.toString(); args += rupees.toString() }
        else { val paise = (rupees * 100 + dec.padEnd(2, '0').toLong()).toString(); sql.append(" OR amount=CAST(? AS INTEGER) OR share=CAST(? AS INTEGER)"); args += paise; args += paise }
    }
    return sql.append(")").toString() to args
}
