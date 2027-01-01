package app.calcounter.domain

import app.calcounter.domain.FoodKind.*

internal val Food.wordsOnThePack: Set<String> get() = SearchText.words("${brand.orEmpty()} $name").map(Synonyms::canonical).toSet()

/** What one of something weighs, for foods that come without that piece. */
object KnownPieces {
    private val byStaple: Map<String, List<Piece>> = buildMap {
        fun one(slug: String, vararg pieces: Pair<String, Double>) = put("cofid:$slug", pieces.map { (name, grams) -> Piece(name, grams) })

        one("potatoes-white", "Roast potato" to 85.0)
        one("oven-chips", "Chip" to 8.0)
        one("microwave-chips", "Chip" to 8.0)
        one("dumplings-homemade", "Dumpling" to 50.0)
        one("chips-chip-shop", "Chip" to 12.0)
        one("potato-wedges", "Wedge" to 25.0)
        one("nectarines-flesh-and-skin", "Nectarine" to 130.0)
        one("apricots-flesh-and-skin", "Apricot" to 40.0)
        one("apricots-ready-to-eat-semi-dried", "Apricot" to 8.0)
        one("prunes-ready-to-eat-semi-dried", "Prune" to 9.0)
        one("figs-whole-green-fruit", "Fig" to 50.0)
        one("cherries-flesh-and-skin", "Cherry" to 8.0)
        one("lemons-peeled-flesh-only", "Lemon" to 60.0, "Slice" to 8.0)
        one("limes-flesh-only", "Lime" to 45.0, "Slice" to 6.0)
        one("passion-fruit-flesh-and-pips", "Passion fruit" to 18.0)
        one("pomegranate-flesh-and-pips", "Half pomegranate" to 80.0, "Whole pomegranate" to 160.0)
        one("radish-red-flesh-and-skin", "Radish" to 8.0)
        one("spring-onions-bulbs-and-tops", "Spring onion" to 15.0)

        one("swede-flesh-only", "Whole swede" to 500.0)
        one("turnip", "Medium turnip" to 110.0)
        one("turnip-flesh-only", "Medium turnip" to 110.0)
        one("celeriac", "Whole celeriac" to 600.0)
        one("fennel-florence", "Bulb" to 235.0)
        one("shallots", "Shallot" to 25.0, "Banana shallot" to 50.0)
        one("grapefruit-flesh-only", "Half grapefruit" to 110.0, "Whole grapefruit" to 220.0)
        one("apples-cooking-flesh-only-peeled", "Apple" to 200.0)
        one("peppers-capsicum-chilli-green", "Chilli" to 13.0)
        one("pak-choi", "Pak choi" to 110.0)
        one("rhubarb-stems-only", "Stick, raw" to 100.0)

        one("chicken-leg-quarter-meat-and-skin", "Leg, raw, no bone" to 170.0, "Leg, cooked, no bone" to 125.0)
        one("chicken-wing-quarter-meat-and-skin", "Wing, no bone" to 45.0)
        one("poussin-meat-and-skin", "Poussin, no bone" to 300.0)
        one("duck-meat-fat-and-skin", "Whole duck, raw, no bone" to 1270.0, "Whole duck, cooked, no bone" to 765.0)
        one("pork-fillet", "Whole fillet" to 450.0)
        one("venison-meat-only", "Steak, raw" to 150.0)
        one("lamb-best-end-neck-cutlets-lean-and-fat", "Cutlet, no bone" to 50.0)
        one("anchovies-canned-in-oil-drained", "Fillet" to 4.0, "Tin" to 30.0)
        one("sardines-canned-in-sunflower-oil-drained", "Sardine" to 25.0)
        one("kippers-flesh-only", "Kipper" to 130.0)
        one("plaice-flesh-only", "Fillet" to 130.0)
        one("scotch-eggs-retail", "Scotch egg" to 113.0, "Mini scotch egg" to 20.0)
        one("frankfurter", "Frankfurter" to 45.0)
        one("frankfurter-with-bun", "Hot dog" to 125.0)
        one("burger-whopper-takeaway", "Whopper" to 275.0)
        one("sushi-vegetable", "Piece" to 22.0)
        one("sushi-salmon-nigiri", "Nigiri" to 32.0)
        one("sushi-tuna-nigiri", "Nigiri" to 32.0)

        one("baguette", "Half baguette" to 125.0, "Whole baguette" to 250.0)
        one("breadsticks-plain", "Breadstick" to 6.0)
        one("pizza-base", "Pizza base" to 170.0, "Ball of dough" to 250.0)
        one("pastry-filo-retail", "Sheet" to 45.0, "Pack" to 270.0)
        one("pastry-flaky-puff-retail", "Ready-rolled sheet" to 320.0, "Block" to 500.0)
        one("pastry-shortcrust-retail", "Ready-rolled sheet" to 320.0, "Block" to 500.0)
        one("crispbread-rye", "Crispbread" to 10.0)
        one("jaffa-cakes", "Jaffa cake" to 12.0)
        one("fig-rolls", "Fig roll" to 18.0)
        one("tarts-bakewell-iced-retail", "Cherry bakewell" to 45.0)
        one("jam-tarts-retail", "Tart" to 35.0)
        one("treacle-tart-homemade", "Slice" to 90.0)
        one("bread-pudding-homemade", "Slice" to 120.0)
        one("meringue-homemade", "Meringue nest" to 15.0)

        one("creme-egg", "Egg" to 40.0)
        one("maltesers-and-similar-products", "Bag" to 37.0, "Malteser" to 2.0)
        one("bounty-bar-and-own-brand-equivalents", "Twin bar" to 57.0)
        one("topic-snickers-and-own-brand-equivalents", "Bar" to 48.0)
        one("milky-way-and-own-brand-equivalents", "Bar" to 21.5)
        one("smartie-type-sweets", "Tube" to 38.0, "Smartie" to 1.0)
        one("fruit-gums-jellies", "Sweet" to 5.0)
        one("fruit-pastilles", "Sweet" to 5.0)
        one("cornetto-type-ice-cream-cone", "Cone" to 70.0)
    }

    val keys: Set<String> get() = byStaple.keys

    fun of(key: String): List<Piece> = byStaple[key].orEmpty()

    private class Typical(val words: Set<String>, val piece: Piece)

    private fun one(name: String, grams: Double) = Typical(SearchText.words(name).map(Synonyms::canonical).toSet() - "in", Piece(name.replaceFirstChar(Char::uppercase), grams))

    private fun anyOther(name: String, grams: Double) = Typical(emptySet(), Piece(name, grams))

    private val assorted = listOf(
        one("quality street", 9.5), one("celebration", 9.0), one("hero", 9.0), one("rose", 10.5), one("ferrero rocher", 12.5), one("lindor", 12.5), one("truffle", 12.0),
        one("mini egg", 3.0), one("malteser", 2.0), one("after eight", 8.0), one("fudge", 12.0), one("marshmallow", 5.0), one("rolo", 5.0), one("skittle", 1.0), one("smartie", 1.0),
    )

    /** About the middle of what the packs say that count their pieces. By kind, because a cookie in ice cream isn't one to count. */
    private val byKind: Map<FoodKind, List<Typical>> = mapOf(
        Breaded to listOf(
            one("hash brown", 40.0), one("nugget", 18.0), one("dipper", 18.0), one("goujon", 28.0), one("onion ring", 14.0), one("falafel", 20.0), one("croquette", 33.0),
            one("bhaji", 45.0), one("pakora", 20.0), one("scampi", 12.0), one("kiev", 130.0), one("tender", 40.0), one("arancini", 25.0), one("mozzarella stick", 20.0),
        ),
        Chicken to listOf(one("wing", 45.0), one("tender", 40.0), one("skewer", 60.0)),
        Mince to listOf(one("meatball", 22.0), one("kofta", 60.0)),
        Fish to listOf(one("fish finger", 28.0), one("fishcake", 90.0)),
        Prawn to listOf(one("oyster", 12.0), one("scallop", 25.0), one("mussel", 6.0)),
        Sausage to listOf(one("cocktail sausage", 12.0), one("pig in blanket", 21.0), one("chipolata", 28.0), one("pepperami", 22.0), one("frankfurter", 45.0), one("sausage", 55.0), anyOther("Slice", 5.0)),
        Bacon to listOf(anyOther("Rasher", 25.0)),
        Ham to listOf(anyOther("Slice", 20.0)),
        Cheese to listOf(one("babybel", 20.0), one("triangle", 17.0), one("cheese string", 20.0), anyOther("Slice", 25.0)),
        Bread to listOf(one("crumpet", 55.0), anyOther("Slice", 44.0)),
        Wrap to listOf(one("naan", 120.0), one("pitta", 60.0), one("taco", 30.0), one("samosa", 40.0), one("spring roll", 40.0), one("poppadom", 8.0), one("tortilla", 61.0)),
        Roll to listOf(one("hot cross bun", 65.0), one("bun", 64.0), one("bap", 76.0), one("scone", 70.0), one("roll", 60.0)),
        Bagel to listOf(one("bagel thin", 45.0), one("bagel", 85.0), one("doughnut", 70.0)),
        Croissant to listOf(one("croissant", 60.0)),
        Fruit to listOf(one("lychee", 10.0), one("kumquat", 15.0), one("gooseberry", 5.0), one("damson", 10.0), one("greengage", 40.0), one("sharon fruit", 150.0), one("persimmon", 150.0), one("star fruit", 90.0)),
        Nuts to listOf(
            one("almond", 1.2), one("cashew", 1.5), one("pistachio", 0.6), one("hazelnut", 1.4), one("brazil nut", 5.0), one("pecan", 1.5), one("macadamia", 2.5), one("walnut", 3.0),
            one("chestnut", 10.0), one("peanut", 1.0),
        ),
        Pasta to listOf(one("lasagne sheet", 18.0)),
        Biscuit to listOf(
            one("custard cream", 13.0), one("bourbon", 14.0), one("digestive", 15.0), one("rich tea", 8.0), one("hobnob", 17.0), one("ginger nut", 10.0), one("party ring", 6.0),
            one("oreo", 11.0), one("jammie dodger", 18.0), one("jaffa cake", 12.0), one("shortbread", 18.0), one("cookie", 25.0), one("breadstick", 7.0), one("oatcake", 10.0),
            one("cream cracker", 8.0), one("cracker", 6.0), one("rice cake", 8.0), one("flapjack", 80.0), one("macaron", 12.0), one("macaroon", 30.0), one("madeleine", 25.0), one("brandy snap", 12.5), one("amaretti", 6.0), anyOther("Biscuit", 15.0),
        ),
        Cake to listOf(one("cupcake", 50.0), one("brownie", 45.0), one("muffin", 66.0), one("mini roll", 26.0), one("profiterole", 20.0), one("eclair", 45.0), one("yum yum", 65.0), one("welsh cake", 35.0), one("blondie", 45.0),
            one("almond slice", 33.0), one("angel slice", 33.0), one("lemon slice", 33.0), one("french fancy", 27.0), one("fondant fancy", 27.0), one("custard slice", 90.0), anyOther("Slice", 60.0)),
        Pudding to listOf(one("pancake", 60.0), one("waffle", 55.0), one("mince pie", 55.0), one("yorkshire pudding", 22.0)),
        Chips to listOf(one("waffle", 55.0)),
        Pie to listOf(one("sausage roll", 60.0), one("pasty", 180.0), one("pork pie", 140.0)),
        Chocolate to assorted,
        Sweets to assorted + listOf(one("haribo", 5.0), one("turkish delight", 15.0), anyOther("Sweet", 5.0)),
        Crisps to listOf(one("pringle", 2.0), one("tortilla chip", 3.0), one("dorito", 3.0)),
        IceCream to listOf(one("lolly", 70.0)),
        Sushi to listOf(one("nigiri", 32.0)),
        Plate to listOf(one("gyoza", 20.0), one("dumpling", 25.0), one("dough ball", 12.0), one("bao", 38.0), one("skewer", 60.0)),
    )

    private val neverSliced = setOf("grated", "cottage", "soft", "cream", "spreadable", "spread", "ricotta", "mascarpone", "breadcrumb", "crumb", "twist", "stick")
    private const val SMALL_ANYWAY = 20.0
    internal const val MINI = 0.4

    fun typicalOf(food: Food): Piece? {
        val words = food.wordsOnThePack
        val piece = byKind[FoodKind.of(food.name, food.category)]?.firstOrNull { words.containsAll(it.words) }?.piece
        return when {
            piece == null || piece.name == "Slice" && words.any { it in neverSliced } || piece.name == "Cookie" && "dough" in words -> null
            "mini" in words && piece.grams > SMALL_ANYWAY -> Piece("Mini ${piece.name.lowercase()}", Math.round(piece.grams * MINI).toDouble())
            else -> piece
        }
    }

    private val counted = Regex("(\\d+/\\d+|\\d+(?:[.,]\\d+)?|one|two|three|four|five|six|half|½|¼) ?(?:(?:x|an?|of|typical|average|level) )*([a-z][a-z' -]*[a-z])")
    private val inWords = mapOf("one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0, "five" to 5.0, "six" to 6.0, "half" to 0.5, "½" to 0.5, "¼" to 0.25)
    private val notPieces = (
        "g l gr gram grams grammes gm gms ml mls cl litre litres kg oz onz oza ounce ounces fl serving servings portion portions pack packs packet packets package packages container containers " +
            "per as each approx about recommended energy kcal cal calories mg lb inch half quarter third tsp tbsp teaspoon teaspoons tablespoon tablespoons cup cups glass glasses mug spoon spoons handful prepared st nd rd th"
        ).split(' ').toSet()
    private val containers = setOf("bag", "pot", "box", "can", "tin", "tub", "jar", "bottle", "sachet", "pouch", "carton", "tray", "tube", "bowl", "punnet")
    private val believableCounts = 0.05..40.0
    private const val MOST_WORDS = 3
    private const val SHORTEST_NAME = 3

    /** "4 meatballs (70 g)" on a pack says what one of them weighs. */
    fun printedOn(food: Food): Piece? {
        val serving = food.servingGrams ?: return null
        return counted.findAll(food.servingLabel.orEmpty().lowercase()).firstNotNullOfOrNull { match ->
            val words = match.groupValues[2].substringBefore(" of ").split(' ')
            val count = countOf(match.groupValues[1])?.takeIf { it in believableCounts }
            val name = (words.dropLast(1) + FoodRanker.singular(words.last())).joinToString(" ").replaceFirstChar(Char::uppercase)
            when {
                count == null || words.size > MOST_WORDS || name.length < SHORTEST_NAME || words.any { it in notPieces } -> null
                count == 1.0 -> Piece(name, serving).takeIf { serving != MANUFACTURERS_DEFAULT }
                else -> Piece(name, Math.round(serving / count * 10) / 10.0).takeIf { it.grams >= 1 }
            }
        }
    }

    private val countInName = Regex("(\\d{1,2}) ?x? ([A-Za-z].*)")
    private val afterTheName = Regex("[,(]| with | in | - ")
    private val countedInside = setOf("grain", "seed", "bean", "cheese", "minute", "min", "step", "pack", "calorie", "layer", "way")
    private val believableGramsOfOne = 4.0..400.0

    /** "6 Almond Slices" in a pack of 210 g are 35 g each. */
    fun oneOfPack(food: Food): Piece? {
        val packGrams = food.packGrams ?: return null
        val (count, name) = countInName.matchEntire(food.name)?.destructured ?: return null
        val words = SearchText.words(name.split(afterTheName).first())
        val one = FoodRanker.singular(words.lastOrNull() ?: return null)
        val isCount = one != words.last() && FoodRanker.singular(words.first()) !in countedInside && count.toInt() > 1
        return Piece(one.replaceFirstChar(Char::uppercase), Math.round(packGrams / count.toInt() * 10) / 10.0).takeIf { isCount && it.grams in believableGramsOfOne }
    }

    fun isContainer(piece: Piece): Boolean = piece.name.lowercase().substringAfterLast(' ') in containers

    private fun countOf(said: String): Double? = inWords[said] ?: when {
        '/' in said -> said.split('/').map { it.toDouble() }.let { (part, whole) -> if (whole > 0) part / whole else null }
        else -> said.replace(',', '.').toDoubleOrNull()
    }
}
