package app.calcounter.domain

/** What people say around a food that says nothing about the food itself: "one more", "a second helping of", "on ice". */
internal object SmallTalk {
    private const val START = "(?<=^|[,;\\n]|[,;\\n] |\\b(?:and|with|plus|then|had|ate|drank) |& )"
    private const val END = "(?= *(?:$|[,;.\\n]))"
    private const val WHOSE = "(?:(?:the|my|our|a|an|that|those) )"
    private const val COUNT = "\\d+|an?|one|two|three|four|five|six|(?:a )?few|(?:a )?couple(?: of)?|a little|(?:an? )?(?:handful|glass|cup|slice|piece|spoonful)"
    private const val HOLDS_SEVERAL = "(?:tin|can|tub|pot|jar|bottle|pack|packet|bag|box|bar|loaf|pint|pizza|cake|pie|trifle)\\b"

    /** "Third" would otherwise be a third of one. */
    private const val WHICH = "(?:first|second|third|fourth|fifth|sixth|2nd|3rd|4th|5th|6th|last|final|next|other|additional)"
    private const val WHICH_WITHOUT_ARTICLE = "(?:second|fourth|fifth|sixth|2nd|3rd|4th|5th|6th|last|final)"
    private const val PART = "(?:half|quarter|third)"
    private const val STARTS_PRODUCT_NAMES = "(?:virgin|matured?|large|small|special|lean|strong|thick|thin|fine|dark|hot|cold|smooth|fruity|creamy|crunchy|crispy|spicy|tasty|firm|long|trimmed|light|mild|dry|juicy|tender|buttery|cheesy|chewy|sweet|sharp)"
    private const val WITH = "(?:,? (?:and|with|on|over|in|without|no|plus|some|lots of|&))"
    private const val LEMON = "(?:lemon|lime|orange|cucumber)"

    private val replacements = listOf(
        "(?:$WITH+|,) ice(?: cubes?)?(?:,? (?:and|&) (?:a )?(?:slice(?: of $LEMON)?|$LEMON)$END|(?= *(?:$|[,;.\\n]|(?:and|with|in|plus|then|&) )))" to "",
        "(?<=tonic|coke|water|soda|lemonade|gin|vodka)$WITH (?:a )?slice(?: of $LEMON)?$END" to "",
        " (?:on the rocks|neat)$END" to "",
        "$START(?:the )?(?:rest|remainder|remains|last) of $WHOSE?(?=$HOLDS_SEVERAL)" to "half a ",
        "$START(?:the )?(?:rest|remainder|remains|last) of $WHOSE?" to "",
        "$START(?:seconds|thirds) of $WHOSE?" to "",
        "$START$WHOSE?(?:last night'?s|yesterday'?s|today'?s|left ?-?over) (?!breakfast|lunch|dinner|tea|snack|supper)(?=\\w)" to "",
        "$START$WHOSE?(?:$WHICH|extra) (?=(?!of\\b)\\w+ of )" to "a ",
        "$START(?:$WHOSE$WHICH|$WHICH_WITHOUT_ARTICLE) (?!(?:of|an?|the|my|course|$PART)\\b)(?=\\w)" to "a ",
        "${START}an extra (?!$STARTS_PRODUCT_NAMES\\b)(?=\\w)" to "a ",
        "$START(?:some )?extra (?!$STARTS_PRODUCT_NAMES\\b)(?=\\w)" to "",
        "$START($COUNT) more (?:of )?$WHOSE?(?=\\w)" to "$1 ",
        "$START(?:(?:some|a bit|a little bit|lots|loads|a lot|even|any) )?more (?:of )?$WHOSE?(?=\\w)" to "",
        "$START(?:lots|loads|a lot|a load|plenty|tons|masses) of (?=\\w)" to "a large portion of ",
        "${START}an? (?:tiny|little|small|wee) bit of (?=\\w)" to "a small portion of ",
    ).map { (pattern, instead) -> Regex(pattern) to instead }

    fun removedFrom(text: String): String = replacements.fold(text) { said, (pattern, instead) -> said.replace(pattern, instead) }
}
