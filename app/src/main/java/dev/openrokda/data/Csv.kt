package dev.openrokda.data

import dev.openrokda.util.CURRENCY
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** The entries as a spreadsheet: one line each, newest first. Text is quoted, so a comma or a line break in a note stays in its own cell. */
fun csvOf(txns: List<Txn>, accountNames: Map<Long, String>, zone: ZoneId): String {
    fun cell(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
    return buildString(64 + txns.size * 64) {
        append("date,type,category,note,amount_${CURRENCY.code.lowercase(Locale.ROOT)},account\n")
        for (t in txns) {
            append(Instant.ofEpochMilli(t.ts).atZone(zone).toLocalDate()).append(',').append(if (t.income) "income" else "expense").append(',')
            append(cell(t.cat)).append(',').append(cell(t.note)).append(',').append("%.2f".format(Locale.US, t.amount / 100.0)).append(',').append(cell(accountNames[t.account] ?: "")).append('\n')
        }
    }
}
