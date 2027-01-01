package dev.openrokda.util

import java.util.Locale

data class Cat(val name: String, val emoji: String, val colorHex: Long)

/**
 * Every category, in the order the screens show them. To add one: a line here, and a line in [keywordCats] with the words that mean it.
 * The name is what is saved with an entry, so renaming a category leaves older entries under "Other".
 * The app itself files entries under Udhaar (lent and borrowed), Other, Income, Transfer and Settle: those five have to stay.
 */
val Categories = listOf(
    Cat("Food", "🍜", 0xFFFF9F5A), Cat("Travel", "🛺", 0xFF5AC8FA), Cat("Groceries", "🛒", 0xFF4CC764),
    Cat("Shopping", "🛍️", 0xFFFF6FA8), Cat("Bills", "💡", 0xFFFFD24A), Cat("Rent", "🏠", 0xFFA79BFF),
    Cat("Subscriptions", "📺", 0xFFE5484D), Cat("Health", "💊", 0xFF3DD6C6), Cat("Fun", "🎬", 0xFFB57BFF),
    Cat("Udhaar", "🤝", 0xFFC9C9CF), Cat("Other", "✨", 0xFF8A8A90),
    Cat("Income", "💰", 0xFF4CC764), Cat("Transfer", "🔁", 0xFF8A8A90), Cat("Settle", "🧾", 0xFFC9C9CF),
)

/** What money coming in can be filed under. */
val IncomeCats = listOf("Income", "Udhaar", "Other")

fun catOf(name: String): Cat = Categories.firstOrNull { it.name.equals(name, true) } ?: Categories.first { it.name == "Other" }

/**
 * The words that put a typed entry into a category. The first line that fits wins. Lower case, separated by |.
 * They are matched as whole words (see [whole]), and a plural s or es is allowed after each.
 * "[a-z]*" is for names that turn up glued to others, like swiggystores@bank.
 */
val keywordCats: List<Pair<Regex, String>> = listOf(
    Regex("chai|tea|coffee|cafe|swiggy[a-z]*|zomato[a-z]*|lunch|dinner|breakfast|food|biryani|pizza|burger|snack|restaurant|domino|mcdonald|kfc|starbucks|eatsure") to "Food",
    Regex("auto|uber[a-z]*|ola|olacabs|rapido|metro|petrol|fuel|diesel|cab|taxi|bus|train|irctc|flight|toll|fastag|parking") to "Travel",
    Regex("grocer[a-z]*|blinkit[a-z]*|zepto[a-z]*|bigbasket[a-z]*|instamart|milk|vegetable|fruit|dmart|kirana|sabzi") to "Groceries",
    Regex("amazon[a-z]*|flipkart[a-z]*|myntra[a-z]*|ajio|meesho[a-z]*|shopping|clothes|shoe|nykaa[a-z]*") to "Shopping",
    Regex("recharge|jio[a-z]*|airtel[a-z]*|vodafone[a-z]*|vi|electric[a-z]*|bijli|water|gas|wifi|broadband|bill|dth|postpaid") to "Bills",
    Regex("rent|maintenance|society|pg") to "Rent",
    Regex("netflix[a-z]*|spotify[a-z]*|prime|hotstar|youtube[a-z]*|subscription|icloud|google one") to "Subscriptions",
    Regex("medicine|doctor|pharmacy|apollo[a-z]*|hospital|clinic|medplus|1mg|gym|health") to "Health",
    Regex("movie|pvr|inox|bookmyshow[a-z]*|game|party|pub|^bar|beer bar|concert") to "Fun",
    Regex("udhaar|lent|lend|lending|borrow|borrowed|loan to") to "Udhaar",
)

/** The words of a list, not glued to other letters: "chocolate" has no ola in it, "steak" no tea, "current" no rent. */
private fun whole(words: Regex) = Regex("(?<![a-z])(?:${words.pattern})(?:e?s)?(?![a-z])")
private val wordList = keywordCats.map { whole(it.first) to it.second }

fun guessCategory(text: String): String {
    val t = text.lowercase(Locale.ROOT)
    return wordList.firstOrNull { it.first.containsMatchIn(t) }?.second ?: "Other"
}
