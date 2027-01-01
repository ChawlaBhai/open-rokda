package dev.openrokda.data

import org.json.JSONArray
import org.json.JSONObject

data class Person(val id: Long, val name: String)

data class Group(val id: Long, val name: String, val members: List<Long>)

/**
 * How one bill is divided. Everything is in paise.
 *
 *  - payer == 0: I paid the bill (expense) or I received the money (income). Each tracked person in [people] owes me
 *    (expense) or is owed by me (income) their share.
 *  - payer != 0: someone else paid; only my own share is recorded and I owe the payer.
 *  - [custom] non-empty = fixed amounts per tracked person; my share is whatever is left.
 *  - otherwise equal split between [count] people; people beyond the named ones are untracked ("just dividing").
 */
data class SplitSpec(
    val total: Long = 0L,
    val payer: Long = 0L,
    val people: List<Long> = emptyList(),
    val n: Int = 2,
    val includeMe: Boolean = true,
    val custom: Map<Long, Long> = emptyMap(),
) {
    val isCustom: Boolean get() = payer == 0L && custom.isNotEmpty()

    /** People dividing the bill, me included when [includeMe]. */
    val count: Int
        get() = when {
            payer != 0L -> maxOf(n, 2)
            isCustom -> people.size + 1
            else -> maxOf(n, people.size + (if (includeMe) 1 else 0), 1)
        }

    fun compute(): Shares {
        if (total <= 0) return Shares(0, emptyMap(), 0, false, "Enter the amount first")
        if (payer != 0L) return Shares(total / count, emptyMap(), 0, true)
        if (isCustom) {
            val others = people.associateWith { custom[it] ?: 0L }
            val sum = others.values.sum()
            return if (sum > total) Shares(0, others, 0, false, "Shares add up to more than the bill")
            else Shares(total - sum, others, 0, true)
        }
        val c = count
        val each = total / c
        val rem = total - each * c
        val meCount = if (includeMe) 1 else 0
        val others = LinkedHashMap<Long, Long>(); people.forEach { others[it] = each }
        var untracked = (c - meCount - people.size).coerceAtLeast(0) * each
        var mine = if (includeMe) each + rem else 0L
        if (!includeMe && rem > 0) { if (people.isNotEmpty()) others[people.first()] = each + rem else untracked += rem }
        return Shares(mine, others, untracked, true)
    }

    fun toJson(): String = JSONObject().put("t", total).put("py", payer).put("pp", JSONArray(people)).put("n", n).put("me", includeMe)
        .put("cu", JSONObject().also { o -> custom.forEach { (k, v) -> o.put(k.toString(), v) } }).toString()

    companion object {
        fun fromJson(s: String): SplitSpec? {
            if (s.isBlank()) return null
            return try {
                val o = JSONObject(s)
                val pp = o.optJSONArray("pp") ?: JSONArray()
                val cu = o.optJSONObject("cu") ?: JSONObject()
                SplitSpec(o.optLong("t"), o.optLong("py"), List(pp.length()) { pp.getLong(it) }, o.optInt("n", 2), o.optBoolean("me", true),
                    cu.keys().asSequence().associate { it.toLong() to cu.getLong(it) })
            } catch (_: Exception) { null }
        }
    }
}

data class Shares(val mine: Long, val others: Map<Long, Long>, val untracked: Long, val valid: Boolean, val error: String = "")

data class LedgerEntry(
    val id: Long, val personId: Long, val person: String, val amount: Long, val paid: Long, val theyOweMe: Boolean,
    val note: String, val ts: Long, val bad: Boolean, val txnId: Long,
) {
    val remaining: Long get() = (amount - paid).coerceAtLeast(0)
    val settled: Boolean get() = paid >= amount
    val open: Boolean get() = !settled && !bad
}

data class PersonSummary(val person: Person, val owedToMe: Long, val iOwe: Long, val bad: Long, val openCount: Int, val lastTs: Long) {
    val net: Long get() = owedToMe - iOwe
}
