package app.calcounter.domain

/** What is drawn for a food: its kind, or a drawing of its own where it looks nothing like the rest of that kind. */
sealed interface FoodPicture {
    companion object {
        /** @param state the label of the condition it is weighed in. Without one, its name may still say that it's raw or how it was cooked. */
        fun of(name: String, category: String = "X", state: String? = null): FoodPicture {
            val food = FoodKind.recognise(name, category)
            return DishPicture.of(name, food.kind) ?: StatePicture.of(OwnPicture.of(food) ?: food.kind, state ?: name)
        }
    }
}

/** The names only count within the kind they belong to: a "waffle" is no potato waffle. */
enum class OwnPicture(internal val names: String) : FoodPicture {
    ChickenBreast("chicken breast|chicken fillet|turkey breast"),
    ChickenWings("wing|chicken wing"),
    Hamburger("hamburger|burger in a bun"),
    RoastChicken("roast chicken|roast turkey|roast duck|whole chicken|whole turkey|turkey crown"),
    Roast("roast beef|roast lamb|roast pork|roast gammon|pot roast|beef joint|lamb joint|pork joint|gammon joint|brisket"),
    Chop("chop"),
    Ribs("spare rib|back rib|short rib|pork rib|bbq rib|barbecue rib|rack of rib"),
    Meatballs("meatball|kofta"),
    NutRoast("nut roast"),
    HotDog("hot dog|hotdog"),
    Salami("salami|pepperoni|chorizo|salchichon|nduja"),
    BlackPudding("black pudding"),
    Skewer("seekh kebab|shish kebab|kofta kebab|chicken skewer|chicken satay|chicken shish|beef skewer|lamb skewer|lamb kofta|beef kofta|prawn skewer"),
    OnionRings("onion ring"),
    FishFillet("fish fillet|cod|haddock|sea bass|seabass|plaice|pollock|halibut|basa|tilapia|hake|sea bream|monkfish|coley"),
    BatteredFish(
        "cod in batter|haddock in batter|fish in batter|fish in breadcrumb|battered cod|battered haddock|battered fish|breaded cod|breaded haddock|breaded plaice|breaded fish",
    ),
    FishFingers("fish finger"),
    FishCake("fish cake|fishcake"),
    TinnedFish("tuna in|tuna chunk|tuna flake|tinned tuna|canned tuna|mackerel in|mackerel fillet in|sardine in|pilchard in|anchovy in"),
    ScrambledEgg("scrambled egg"),
    BoiledEgg("boiled egg|pickled egg"),
    Omelette("omelette|frittata"),
    ScotchEgg("scotch egg"),
    EggsOnToast("egg on toast"),
    CheeseOnToast("cheese on toast|welsh rarebit"),
    BeansOnToast("bean on toast"),
    AvocadoOnToast("avocado on toast|avocado toast"),
    Toast("toast"),
    Baguette("baguette|garlic bread|dough ball"),
    Crumpet("crumpet"),
    Teacake("teacake"),
    HotCrossBun("hot cross bun"),
    Naan("naan|chapati|roti|paratha|dosa|flatbread|poppadom|pitta|pitta bread|potato scone"),
    Yorkshire("yorkshire pudding"),
    Stuffing("stuffing"),
    Scone("scone"),
    CinnamonSwirl("cinnamon swirl|cinnamon bun|cinnamon roll|chelsea bun|danish|danish pastry"),
    Doughnut("doughnut"),
    Taco("taco"),
    Samosa("samosa"),
    SpringRoll("spring roll"),
    Dumpling("dumpling|gyoza|wonton|dim sum|pierogi|bao|bao bun"),
    Maki("sushi roll|california roll|maki"),
    Lasagne("lasagne|moussaka"),
    MacaroniCheese("macaroni cheese|mac and cheese|mac n cheese|mac cheese"),
    CottagePie("cottage pie|shepherds pie|fish pie|fishermans pie|cumberland pie"),
    WheatBiscuits("weetabix|wheat biscuit|oatibix"),
    Flour("flour|cornflour|cornstarch"),
    Mash("mash|mashed potato"),
    JacketPotato("jacket potato"),
    RoastPotatoes("roast potato|roasted potato|roastie"),
    Parsnip("parsnip"),
    Butternut("butternut squash"),
    Popcorn("popcorn"),
    Nachos("nacho|tortilla chip|dorito"),
    Sprout("sprout|brussels sprout|cabbage"),
    Leek("leek|spring onion"),
    Celery("celery"),
    Courgette("courgette"),
    CherryTomatoes("cherry tomato|baby plum tomato"),
    YellowPepper("yellow pepper|orange pepper"),
    GreenPepper("green pepper"),
    Beetroot("beetroot"),
    Plum("plum|fig"),
    DriedFruit("raisin|sultana|currant|date|prune"),
    Cherry("cherry"),
    Olive("olive"),
    GreenGrapes("green grape|white grape|grape green|grape white"),
    Kiwi("kiwi"),
    Lime("lime"),
    Coconut("coconut"),
    Peanut("peanut"),
    Mozzarella("mozzarella|burrata"),
    Halloumi("halloumi"),
    Feta("feta"),
    Brie("brie|camembert"),
    SoftCheese("soft cheese|cream cheese|cottage cheese|ricotta|mascarpone|quark"),
    Cream("cream|single cream|double cream|whipping cream"),
    Gravy("gravy"),
    Pesto("pesto"),
    Quiche("quiche"),
    CustardTart("tart"),
    Pasty("pasty|steak bake|steak slice|chicken bake|onion bake|beef bake"),
    SausageRoll("sausage roll"),
    MincePie("mince pie"),
    Crumble("crumble|apple crumble"),
    ChristmasPudding("christmas pudding"),
    RicePudding("rice pudding"),
    Jelly("jelly"),
    Pancakes("pancake"),
    Waffle("waffle"),
    Muffin("muffin|cruffin"),
    Cupcake("cupcake"),
    Cheesecake("cheesecake"),
    Eclair("eclair"),
    Profiteroles("profiterole"),
    Brownie("brownie|rocky road"),
    Millionaires("millionaires shortbread|caramel shortbread|caramel shortcake|caramel slice"),
    SwissRoll("swiss roll|yule log|chocolate log|chocolate mini roll"),
    Trifle("trifle|eton mess|sundae"),
    Caterpillar("caterpillar"),
    Flapjack("flapjack"),
    Gingerbread("gingerbread|lebkuchen"),
    Digestive("digestive|rich tea|hobnob|ginger nut|shortbread|oat biscuit"),
    CustardCream("custard cream|bourbon"),
    Cracker("cracker"),
    RiceCake("rice cake|corn cake|oatcake"),
    GummyBears("gummy|gummy bear|jelly baby|jelly tot|haribo|wine gum|pastille|fruit pastille|fizzy|sour|bear|worm"),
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
            allWords.windowed(name.size).withIndex().any { (start, said) -> said == name && start <= namedBy.last && namedBy.first < start + name.size }
    }
}
