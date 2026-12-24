package app.calcounter.domain

/** What is drawn for a food: its kind, or a drawing of its own where it looks nothing like the rest of that kind. */
sealed interface FoodPicture {
    companion object {
        fun of(name: String, category: String = "X"): FoodPicture = FoodKind.recognise(name, category).let { food -> OwnPicture.of(food) ?: food.kind }
    }
}

/** The names only count within the kind they belong to: a "waffle" is no potato waffle. */
enum class OwnPicture(internal val names: String) : FoodPicture {
    ChickenBreast("chicken breast|chicken fillet|turkey breast"),
    RoastChicken("roast chicken|roast turkey|roast duck|whole chicken|whole turkey|turkey crown"),
    Roast("roast beef|roast lamb|roast pork|roast gammon|pot roast|beef joint|lamb joint|pork joint|gammon joint|brisket"),
    Chop("chop"),
    HotDog("hot dog|hotdog"),
    Skewer("seekh kebab|shish kebab|kofta kebab|chicken skewer|chicken satay|chicken shish|beef skewer|lamb skewer|lamb kofta|beef kofta|prawn skewer"),
    FishFingers("fish finger"),
    ScotchEgg("scotch egg"),
    Baguette("baguette|garlic bread"),
    Crumpet("crumpet"),
    Naan("naan|chapati|roti|paratha|dosa|flatbread|poppadom|pitta|pitta bread|potato scone"),
    Yorkshire("yorkshire pudding"),
    Scone("scone"),
    CinnamonSwirl("cinnamon swirl|cinnamon bun|cinnamon roll|chelsea bun|danish|danish pastry"),
    Doughnut("doughnut"),
    Taco("taco"),
    Samosa("samosa"),
    SpringRoll("spring roll"),
    Dumpling("dumpling|gyoza|wonton|dim sum|pierogi|bao|bao bun"),
    Lasagne("lasagne|moussaka"),
    Flour("flour|cornflour|cornstarch"),
    Mash("mash|mashed potato"),
    Parsnip("parsnip"),
    Popcorn("popcorn"),
    Nachos("nacho|tortilla chip|dorito"),
    Sprout("sprout|brussels sprout|cabbage"),
    Leek("leek|spring onion"),
    Beetroot("beetroot"),
    Plum("plum|fig"),
    DriedFruit("raisin|sultana|currant|date|prune"),
    Cherry("cherry"),
    Olive("olive"),
    Kiwi("kiwi"),
    Lime("lime"),
    Peanut("peanut"),
    Cream("cream|single cream|double cream|whipping cream"),
    Gravy("gravy"),
    Quiche("quiche"),
    CustardTart("tart"),
    Pasty("pasty|steak bake|chicken bake|onion bake|beef bake"),
    SausageRoll("sausage roll"),
    MincePie("mince pie"),
    ChristmasPudding("christmas pudding"),
    Pancakes("pancake"),
    Waffle("waffle"),
    Muffin("muffin|cruffin"),
    Cupcake("cupcake"),
    Brownie("brownie|rocky road"),
    SwissRoll("swiss roll|yule log|chocolate log|chocolate mini roll"),
    Trifle("trifle|eton mess|sundae"),
    Caterpillar("caterpillar"),
    Flapjack("flapjack"),
    Gingerbread("gingerbread|lebkuchen"),
    Digestive("digestive|rich tea|hobnob|ginger nut|shortbread|oat biscuit"),
    CustardCream("custard cream|bourbon"),
    Cracker("cracker"),
    RiceCake("rice cake|corn cake|oatcake"),
    GummyBears("gummy|gummy bear|jelly baby|haribo|wine gum|pastille|fruit pastille|fizzy|sour|bear|worm"),
    Lolly("ice lolly|lolly|ice pop|freeze pop"),
    ChocIce("magnum|ice cream bar"),
    Latte("latte|cappuccino|flat white|mocha|macchiato|cortado"),
    IcedCoffee("iced coffee|iced latte|iced americano|iced mocha|iced macchiato|iced matcha latte|frappe"),
    HotChocolate("hot chocolate|cocoa|cacao powder|horlicks|ovaltine"),
    GreenTea("green tea|mint tea|peppermint tea|matcha|matcha latte"),
    BubbleTea("bubble tea"),
    Lemonade("lemonade|sprite|7up"),
    Orangeade("fanta|tango|irn bru|lucozade"),
    EnergyDrink("energy drink|energy|red bull|monster"),
    Smoothie("smoothie|innocent"),
    Milkshake("milkshake|eggnog"),
    ProteinPowder("protein powder|protein|protein isolate|isolate|mass gainer|gainer|casein|whey|creatine|collagen"),
    WhiteWine("white wine"),
    Fizz("prosecco|champagne|cava|sparkling wine|sparkling white wine|bucks fizz|bellini"),
    Cocktail("cocktail|martini|daiquiri|margarita|cosmopolitan|spritz|mojito|pina colada|mai tai|tequila sunrise|sex on the beach|woo woo|long island iced tea|bloody mary"),
    Breakfast("fried breakfast|full english"),
    ;

    companion object {
        private class Name(val words: List<String>, val picture: OwnPicture)

        private val byKind: Map<FoodKind, List<Name>> by lazy {
            val names = entries.flatMap { picture -> picture.names.split('|').map { Name(FoodKind.plain(it), picture) } }
            names.sortedByDescending { it.words.size }.groupBy { FoodKind.of(it.words.joinToString(" ")) }
        }

        internal fun of(food: Recognised): OwnPicture? = byKind[food.kind]?.firstOrNull { food.isCalled(it.words) }?.picture

        /** The name has to take in the words that told the kind: "peppercorn cream sauce" is a sauce, not cream. */
        private fun Recognised.isCalled(name: List<String>): Boolean =
            words.windowed(name.size).withIndex().any { (start, said) -> said == name && start <= namedBy.last && namedBy.first < start + name.size }
    }
}
