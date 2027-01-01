package app.calcounter.domain

/** What people say around a food that says nothing about the food itself: "one more", "a second helping of", "on ice". */
internal object SmallTalk {
    private const val START = "(?<=^|[,;\\n]|[,;\\n] |\\b(?:and|with|plus|then|had|ate|drank) |& )"
    private const val END = "(?= *(?:$|[,;.\\n]))"
    private const val NUMBER = "(?:\\d|(?:an?|half|quarter|one|two|three|four|five|six|eight|ten|twelve)\\b)"
    private const val ROUGHLY = "\\b(?:approx\\.?|approximately|circa|about|around|roughly|nearly|almost|like|maybe|perhaps|probably|only|a good|at least|just (?:over|under)|" +
        "(?:a (?:bit|little) )?(?:over|under|more than|less than)|up to)"
    private const val WHOSE = "(?:(?:the|my|our|a|an|that|those) )"
    private const val COUNT = "\\d+|an?|one|two|three|four|five|six|(?:a )?few|(?:a )?couple(?: of)?|a little|(?:an? )?(?:handful|glass|cup|slice|piece|spoonful)"
    private const val HOLDS_SEVERAL = "(?:tin|can|tub|pot|jar|bottle|pack|packet|bag|box|bar|loaf|pint|pizza|cake|pie|trifle)\\b"

    /** "Third" would otherwise be a third of one. */
    private const val WHICH = "(?:first|second|third|fourth|fifth|sixth|2nd|3rd|4th|5th|6th|last|final|next|other|additional)"
    private const val WHICH_WITHOUT_ARTICLE = "(?:second|fourth|fifth|sixth|2nd|3rd|4th|5th|6th|last|final)"
    private const val PART = "(?:half|quarter|third)"
    private const val STARTS_PRODUCT_NAMES = "(?:virgin|matured?|large|small|special|lean|strong|thick|thin|fine|dark|hot|cold|smooth|fruity|creamy|crunchy|crispy|spicy|tasty|firm|long|trimmed|light|mild|dry|juicy|tender|buttery|cheesy|chewy|sweet|sharp)"
    private const val WITH = "(?:,? (?:and|with|on|over|in|without|no|plus|some|lots of|&))"
    private const val CHOCOLATE = "(?:[a-z]+ ){0,2}(?:chocolate|dairy milk|galaxy|green & black|lindt|milka|toblerone)\\b"
    private const val LEMON = "(?:lemon|lime|orange|cucumber)"

    private const val MEALS = "(?:breakfast|brekkie|brunch|lunch|dinner|tea|supper|pudding|dessert|afters|starters?|(?:a |my )?snack)"
    /** Without yesterday, because what is typed is added to the day that is open. */
    private const val WHEN = "(?:today|tonight|earlier|just now|this (?:morning|afternoon|evening)|(?:for|at) (?:my |our )?$MEALS(?: ?time)?)"

    /** "Tea, toast" is a drink too, and a dessert may be all there is to know about it. */
    private const val MEAL_BEFORE_ITS_FOODS = "(?:(?:my|our) )?(?:breakfast|brekkie|brunch|lunch|dinner)(?: (?:at|in) (?:home|work|school|uni|college|(?:the|my) (?:office|desk|canteen)|bed))?"

    private val replacements = listOf(
        "(?<=^|[,;\\n]|[,;\\n] )$MEAL_BEFORE_ITS_FOODS(?: ?[:,]| was| is) (?=\\w)" to "",
        "\\b(?:um+|uh+|erm*)\\b,? ?" to "",
        "(?:,? (?:i think|i guess|i reckon|i suppose|or so|or something(?: like that)?|or thereabouts|give or take|if that|at most|at the most))+(?= of\\b|$END)" to "",
        "$START(?:(?:i think|i guess|i reckon|probably|maybe) )?(?:it|that|there) was (?=\\w)|$START(?:i think|i guess|i reckon) (?=\\w)" to "",
        "$START(?:something like|(?:some|an?) (?:kind|sort|type) of|(?:some|an?) random|random) (?=\\w)" to "",
        "$ROUGHLY (?=$NUMBER)|~ ?(?=\\d)" to "",
        "(?<=^|[;\\n])(?:(?:so|ok|okay|hi|hey),? )?(?:$WHEN,? )+(?=(?:i|we)\\b)" to "",
        "(?<=^|[;\\n])(?:(?:so|ok|okay|well|yeah|yes|right|hi|hey),? )+(?=(?:i|we|i'm|i've|we've|just|for|this|today)\\b)" to "",
        "$START(?:it's|it is|that's|that is) (?=\\w)" to "",
        "$START(?:just|only|nothing but) (?=\\w)(?!eat\\b)" to "",
        ",? but (?=(?:with|without|no)\\b)" to " ",
        ",? but (?=\\w)" to ", ",
        " (?:off|from) (?:(?:my|our|his|her|their) )?(?:[a-z]+ )?[a-z]+(?:'s|s') plate\\b" to "",
        "\\b(?:my|our|his|her|their|the) (?:(?:best|little|older|younger|other) )?(?:wife|husband|partner|girlfriend|boyfriend|son|daughter|kid|child|friend|mate|mum|dad|brother|sister|flatmate|colleague)(?:'s|s'|s) (?=\\w)" to "",
        "(?<=\\w)(?:,? (?:please|thanks|thank you|$WHEN))+$END" to "",
        "(?<=\\w) (?:on|in)(?: (?:it|them|top|the side))?$END" to "",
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
        "\\b(small|medium|large|big|normal|average)[- ]sized?\\b" to "$1",
        "\\b(?:good|decent)[- ]sized?\\b|\\b(?:good|decent|hearty|hefty)(?= (?:portion|helping|serving|bowl|plate|plateful|slice|chunk|glass|handful)\\b)" to "large",
        "\\b(?:normal|average|regular|standard) (?=(?:portion|helping|serving|bowl|plate|slice|glass|mug|cup)\\b)" to "medium ",
        "$START(?:an? )?double (?=(?:portion|helping|serving)\\b)" to "2 ",
        "$START$WHOSE?entire (?=\\w)" to "a whole ",
        "$START(?:most|nearly all|almost all) of (?:an?|the|my|our|his|her|their) (?=\\w)" to "three quarters of a ",
        "$START(?:an? )?(?:thin )?sliver of (?=\\w)" to "a small slice of ",
        "$START(?:an? |one )?(?:row|strip) of (?=$CHOCOLATE)" to "4 squares of ",
        "$START(?:2|two|a couple of) (?:row|strip)s of (?=$CHOCOLATE)" to "8 squares of ",
        "$START(?:3|three) (?:row|strip)s of (?=$CHOCOLATE)" to "12 squares of ",
        "\\bstrip(s?) of (?=(?:[a-z]+ )?bacon\\b)" to "rasher$1 of ",
        "$START(?:an? |one )?sleeve of (?=\\w)" to "half a pack of ",
        "$START(?:lots|loads|a lot|a load|plenty|tons|masses) of (?=\\w)" to "a large portion of ",
        "$START(?:an? )?(?:(?:tiny|little|small|wee) )?bit of (?=\\w)" to "a small portion of ",
    ).map { (pattern, instead) -> Regex(pattern) to instead }

    fun removedFrom(text: String): String = replacements.fold(text) { said, (pattern, instead) -> said.replace(pattern, instead) }
}
