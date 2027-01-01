package app.calcounter.domain

/** Food from a place whose menu the app doesn't have is looked up by its own name, without the place. */
object EatingOut {
    /** @property chain the name of the chain, unless it was only "the pub". */
    data class Order(val food: String, val chain: String?)

    private val chains = mapOf(
        "Five Guys" to "five guy'?s",
        "Wetherspoon" to "(?:j ?d )?wetherspoon'?s?|spoons(?= (?!of\\b)[a-z])",
        "Tim Hortons" to "tim horton'?s?",
        "Wimpy" to "wimpy",
        "Popeyes" to "popeye'?s",
        "Taco Bell" to "taco bell",
        "Wingstop" to "wing ?stop",
        "Slim Chickens" to "slim chickens",
        "Chicken Cottage" to "chicken cottage",
        "Dixy Chicken" to "dixy chicken|dixy'?s",
        "Morley's" to "morley'?s",
        "Pepe's" to "pepe'?s(?: piri piri)?",
        "Shake Shack" to "shake shack",
        "German Doner Kebab" to "german(?= doner)|gdk",
        "Gourmet Burger Kitchen" to "gourmet burger kitchen|gbk",
        "Byron" to "byron(?: burgers?)?",
        "Honest Burgers" to "honest burgers?",
        "Bella Italia" to "bella italia",
        "ASK Italian" to "ask italian",
        "Frankie & Benny's" to "frankie (?:and|&|n) benn(?:y|ie)'?s",
        "Café Rouge" to "caf[eé] rouge",
        "Beefeater" to "beefeater(?! (?:gin|and|&|n)\\b)",
        "Brewers Fayre" to "brewer'?s fayre",
        "Premier Inn" to "premier inn",
        "Miller & Carter" to "miller (?:and|&|n) carter",
        "Greene King" to "greene king(?! ipa)",
        "Sizzling Pubs" to "sizzling pubs?",
        "Stonehouse" to "stonehouse(?: pizza (?:and|&) carvery)?",
        "Crown Carvery" to "crown carvery",
        "Turtle Bay" to "turtle bay",
        "Dishoom" to "dishoom",
        "Mowgli" to "mowgli",
        "Barburrito" to "barburrito",
        "Tortilla" to "tortilla(?= (?:[a-z]+ ){0,3}burritos?\\b)",
        "Costco" to "costco(?: food court)?(?= (?:hot ?dogs?|pizza)\\b)",
        "Lola's" to "lola'?s(?: cupcakes)?(?= )|lola'?s cupcakes",
        "Millie's Cookies" to "millie'?s cookies|millie'?s(?= cookies?)",
        "Ben's Cookies" to "ben'?s cookies|ben'?s(?= cookies?)",
        "The Ivy" to "the ivy(?: brasserie| cafe)?",
        "Bill's" to "bill'?s(?= (?:breakfast|burger|pancakes)\\b)",
        "Gong Cha" to "gong cha",
        "Cineworld" to "cineworld",
        "Odeon" to "odeon",
    )

    /** Their names are food or everyday words too. */
    private val chainsOnlyAfterFrom = mapOf(
        "Tortilla" to "tortilla", "Chipotle" to "chipotle", "Bill's" to "bill'?s", "Côte" to "c[oô]te(?: brasserie)?", "Pho" to "pho", "Vue" to "vue", "ASK Italian" to "ask", "Wetherspoon" to "spoons",
    )

    private const val WHOSE = "(?:(?:the|an?|my|our|your|some|this|that|his|her|their) )"
    private const val WHICH = "(?:(?:local|nearby|posh|nice|cheap|work|school|staff|hospital|hotel|airport|motorway|country) )"
    private const val CUISINE = "(?:chinese|indian|thai|italian|turkish|greek|mexican|japanese|lebanese|korean|vietnamese|spanish|french|american)"
    private const val SERVES_MEALS =
        "(?:gastro ?)?pubs?|restaurants?|(?:motorway )?services|service station|hotels?|canteens?|cafeterias?|steak ?houses?|cinemas?|airports?|kebab shops?|kebab vans?|chicken shops?|burger vans?|" +
            "food trucks?|(?:street )?food stalls?|vending machines?|petrol stations?|garages?|hospitals?|work canteens?|school canteens?"
    private const val OTHER_PLACES =
        "bars?|bistros?|caf[eé]s?|caffs?|coffee shops?|sandwich shops?|take ?aways?|buffets?|carver(?:y|ies)|pictures|theatre|theme park|zoo|plane|train|train station|station|work|school|uni|university|college|" +
            "office|gym|church|part(?:y|ies)|wedding|picnic|festival|ice cream van|butcher'?s?|baker(?:'?s|y)?|deli|(?:farmers'? )?market|farm shop|corner shop|shops?|supermarket|home|" +
            "(?:mum|dad|nan|gran|grandma|granny|friend|mate|neighbour|sister|brother|auntie?)'?s?(?:'?s? (?:house|place|flat))?"

    private const val START = "(?<=^|[,;\\n]|[,;\\n] |\\b(?:and|with|plus|had|ate|an?|the|my|our|some|\\d) )"
    private const val END = "(?= *(?:$|[,;.\\n])| (?:and|with|for|yesterday|today|earlier|this|last)\\b)"
    private const val FROM = "(?: (?:from|at|in|by))"

    private val placeBehind = Regex("$FROM $WHOSE?$WHICH*(?:$CUISINE(?: (?:$SERVES_MEALS|$OTHER_PLACES))?|$SERVES_MEALS|$OTHER_PLACES)$END")
    private val placeInFront = Regex(
        "$START$WHICH?(?:$CUISINE (?:$SERVES_MEALS|buffet|take ?away)|$SERVES_MEALS|(?:[a-z'&]+ )?(?:caf[eé]|caff|greasy spoon)(?= $BREAKFAST_ONLY))(?:'s)? (?!(?:style|quality|chocolat|grub|classics?|lunch|dinner|meal|food|snacks?|and|with|of)\\b)(?=[a-z\\d])",
    )
    private val chipShopBehind = Regex("$FROM $WHOSE?(?:local |nearby )?(?:chippy|chip shop|chippie|fish (?:and|&|n) chip shop)$END")
    private val chipShopInFront = Regex("$START(?:local |my |our )?chipp(?:y|ie)(?:'s)? (?!tea\\b)")
    private val friedAtChipShops = Regex("(?<!chip shop )(?<=^|[,;\\n]|[,;\\n] |\\b(?:and|with|an?|the|some|of|small|medium|large|&|\\d) )(chips|fish|cod|haddock|plaice)\\b(?! (?:cakes?|bites?|fingers?|pie|goujons?)\\b)")
    private val friedInKitchens = Regex("(?<!chip shop |\\bfish (?:and|with|n|&) )(?<=^|[,;\\n]|[,;\\n] |\\b(?:and|with|some|of|small|medium|large|&|\\d) )chips\\b")

    private val cinema = Regex("\\b(?:cinema|pictures|cineworld|odeon|vue)\\b")
    private val popcorn = Regex("(?<!cinema )\\bpopcorn\\b")

    private const val BREAKFAST_ONLY = "(?:(?:large|big|small|traditional|cooked) )?breakfast(?= *(?:$|[,;.\\n]| and | with ))"
    private val breakfast = Regex("$START$BREAKFAST_ONLY")
    private val roast = Regex("$START(?:sunday )?roast(?= *(?:$|[,;.\\n]))")

    private val chain = chains.map { (name, spelling) -> name to Regex("(?:(?:^|(?<= ))(?:from|at|in) (?:the |a )?)?\\b(?:$spelling)(?![a-z'])(?: *[:–-](?= ))?") } +
        chainsOnlyAfterFrom.map { (name, spelling) -> name to Regex("(?:^|(?<= ))(?:from|at|in) (?:$spelling)$END") }

    private val gaps = Regex(" {2,}")
    private val gapBeforeBreak = Regex(" +(?=[,;\\n])")

    /** @return what was ordered, or null if [text] names no such place. */
    fun orderIn(text: String): Order? {
        val said = text.lowercase().replace('’', '\'')
        if (chipShopBehind.containsMatchIn(said) || chipShopInFront.containsMatchIn(said)) return Order(tidied(said.replace(chipShopBehind, "").replace(chipShopInFront, "").replace(friedAtChipShops, "chip shop $1")), chain = null)
        val from = chain.firstOrNull { (_, spelling) -> spelling.containsMatchIn(said) }
        val withoutChain = from?.let { (_, spelling) -> said.replace(spelling, "") } ?: said
        val food = tidied(withoutChain.replace(placeBehind, "").replace(placeInFront, "")).let { if (cinema.containsMatchIn(said)) it.replace(popcorn, "cinema popcorn") else it }
        if (food == tidied(said)) return null
        val isHomeMade = from == null && atHome.containsMatchIn(said)
        val withBreakfast = if (atWork.containsMatchIn(said)) food else food.replace(breakfast, "full english breakfast")
        return Order(if (isHomeMade) food else withBreakfast.replace(roast, "roast dinner").replace(friedInKitchens, "chip shop chips"), from?.first)
    }

    /** "Dinner at the pub" and "dessert" don't tell what was on the plate. */
    fun isJustACourse(food: String): Boolean = course.matches(food)

    private val course = Regex("(?:$WHOSE|big |small |light |late )?(?:breakfast|brunch|lunch|dinner|tea|supper|meal|main(?: course)?|starter|pudding|dessert|afters|snack|food|buffet|drinks?)(?: out)?")

    private val anyPlace = Regex("^(.+?) (?:from|at)(?: $WHOSE?(.+))?$")

    /** @return the food and the place that [name] ends with, whatever that is and as far as it's typed. */
    fun foodAndPlace(name: String): Pair<String, String>? = anyPlace.matchEntire(name)?.let { it.groupValues[1] to it.groupValues[2] }

    private val atHome = Regex("$FROM $WHOSE?(?:home|(?:mum|dad|nan|gran|grandma|granny|friend|mate|neighbour|sister|brother|auntie?)'?s?)\\b")

    /** Where breakfast is rarely a cooked one. */
    private val atWork = Regex("$FROM $WHOSE?(?:work|school|uni|university|college|office)\\b")

    private fun tidied(text: String) = text.replace(gaps, " ").replace(gapBeforeBreak, "").trim(' ', ',')
}
