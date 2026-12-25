package app.calcounter.domain

/** Hot drinks the way they are ordered: "a grande oat latte", "a skinny flat white from Costa" or "tea with whole milk". */
object CoffeeShop {
    private val flavours = listOf("vanilla", "caramel", "salted caramel", "hazelnut", "gingerbread", "pumpkin spice", "cinnamon", "toffee nut", "maple", "syrup")

    private val drinks = FoodsByName {
        name("tea, cup of tea, cuppa, brew, builders tea, white tea, tea with milk, milky tea, breakfast tea, english breakfast tea, earl grey, earl grey tea", "tea-with-semi-skimmed-milk tea-black green-tea")
        name("black tea", "tea-black")
        name("herbal tea, fruit tea, peppermint tea, mint tea, camomile tea, chamomile tea, ginger tea, lemon tea, lemon and ginger tea, rooibos tea, redbush tea, nettle tea, berry tea, detox tea", "tea-herbal-infusion green-tea")
        name("coffee, white coffee, instant coffee, cup of coffee, coffee with milk, white americano, americano with milk, filter coffee with milk", "coffee-with-semi-skimmed-milk coffee-black latte-or-cappuccino")
        name("black coffee, americano, black americano, long black, filter coffee, cold brew, cold brew coffee, iced americano, iced black coffee", "coffee-black coffee-with-semi-skimmed-milk")
        name("espresso, shot of espresso, espresso shot, ristretto", "espresso")
        name("latte, hot latte, coffee latte, latte coffee, latte macchiato", "latte-or-cappuccino cappuccino flat-white")
        name("cappuccino", "cappuccino latte-or-cappuccino flat-white")
        name("flat white", "flat-white latte-or-cappuccino cappuccino")
        name("cortado, piccolo, piccolo latte", "cortado flat-white")
        name("macchiato, espresso macchiato", "espresso-macchiato latte-with-syrup")
        name("mocha, chocolate mocha, mochaccino, iced mocha", "mocha white-mocha")
        name("white mocha, white chocolate mocha, iced white mocha, iced white chocolate mocha", "white-mocha mocha")
        name("iced latte, iced coffee, iced coffee with milk, iced cappuccino, iced flat white", "iced-latte iced-latte-with-syrup")
        name("chai latte, chai tea latte, chai tea, chai, iced chai latte, iced chai, spiced chai latte", "chai-latte")
        name("matcha latte, matcha, matcha tea latte, green tea latte", "matcha-latte iced-matcha-latte")
        name("iced matcha latte, iced matcha, iced green tea latte", "iced-matcha-latte matcha-latte")
        name("frappe, frappuccino, coffee frappe, coffee frappuccino", "frapp frapp-with-cream")
        name("frappe with cream, frappuccino with cream, chocolate frappe, chocolate frappuccino, mocha frappe, mocha frappuccino, java chip frappuccino, cookies and cream frappe, strawberry frappuccino", "frapp-with-cream frapp")
        name("hot chocolate, hot choc, chocolate milk hot, white hot chocolate", "hot-chocolate hot-chocolate-with-cream")
        name("hot chocolate with cream, hot chocolate with whipped cream, hot chocolate with cream and marshmallows, hot chocolate with marshmallows, luxury hot chocolate", "hot-chocolate-with-cream hot-chocolate")
        name("bubble tea, boba, boba tea, milk tea, bubble milk tea, brown sugar bubble tea", "bubble-tea")
        for (flavour in flavours) {
            name("$flavour latte, latte with $flavour, latte with $flavour syrup, $flavour syrup latte, $flavour cappuccino, $flavour flat white, $flavour macchiato", "latte-with-syrup")
            name("iced $flavour latte, $flavour iced latte, iced latte with $flavour, iced latte with $flavour syrup, iced $flavour macchiato, $flavour iced coffee, iced $flavour coffee", "iced-latte-with-syrup")
            name("$flavour frappe, $flavour frappuccino", "frapp-with-cream frapp")
            name("$flavour hot chocolate", "hot-chocolate-with-cream hot-chocolate")
        }
    }

    private val shops = "costa starbucks caffe nero pret manger greggs mcdonald gail esquires wetherspoon spoons".split(' ').toSet()
    private val wordsThatChangeNothing = setOf("decaf", "decaffeinated", "barista", "takeaway", "small", "medium", "large")

    private val milks = mapOf(
        "oat" to "Oat milk", "almond" to "Almond milk", "soya" to "Soya milk", "soy" to "Soya milk", "coconut" to "Coconut milk",
        "skinny" to "Skimmed milk", "skimmed" to "Skimmed milk", "skim" to "Skimmed milk", "semi" to "Semi-skimmed milk", "whole" to "Whole milk", "full" to "Whole milk",
    )
    private val restOfMilk = setOf("milk", "fat") + milks.keys

    private val cupSizes = mapOf(
        "short" to "small", "primo" to "small", "tall" to "medium", "regular" to "medium", "medio" to "medium", "grande" to "large", "massimo" to "large", "venti" to EXTRA_LARGE,
    )
    private val wordsForDrinks = "latte cappuccino mocha americano macchiato cortado espresso frappe frappuccino chai matcha coffee tea".split(' ').toSet()
    private val twoWordsForDrinks = setOf("flat" to "white", "hot" to "chocolate")

    val keys: Set<String> get() = drinks.keys

    fun isNameWithAnd(words: List<String>): Boolean = drinks.isNameWithAnd(words)

    /** @return the likeliest first, and nothing when it's no drink that a coffee shop makes. */
    fun likeliestKeys(words: List<String>): List<String> =
        drinks.called(words).ifEmpty { drinks.called(words.filterNot { isShop(it) || it in wordsThatChangeNothing }) }

    /** @return the milk in "oat latte" or "flat white with whole milk", and the drink without it. */
    fun splitMilk(words: List<String>): Pair<String, List<String>>? {
        val at = words.indexOfFirst { it in milks }.takeIf { it >= 0 } ?: return null
        val afterwards = words.drop(at).dropWhile { it in restOfMilk }
        val drink = words.take(at) + afterwards
        return if (likeliestKeys(drink).isEmpty()) null else milks.getValue(words[at]) to drink
    }

    /** Shops have their own words for cups, which mean something else in "tall plant" or "regular fries". */
    internal fun cupSize(word: String, drink: List<String>): String? = cupSizes[word]?.takeIf { isAbout(drink) }

    /** "Costa large latte" as "large costa latte". */
    internal fun withSizeFirst(words: List<String>, sizes: Set<String>): List<String> {
        val size = words.getOrNull(1) ?: return words
        val saysSizeSecond = isShop(words.first()) && isAbout(words) && (size in sizes || size in cupSizes || size == "extra")
        return if (!saysSizeSecond) words else if (size == "extra") words.slice(1..2) + words.first() + words.drop(3) else listOf(size, words.first()) + words.drop(2)
    }

    internal fun isShop(word: String): Boolean = Synonyms.canonical(word) in shops

    internal fun isAbout(words: List<String>): Boolean = words.any { it in wordsForDrinks } || words.zipWithNext().any { it in twoWordsForDrinks }
}
