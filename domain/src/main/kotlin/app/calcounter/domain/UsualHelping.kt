package app.calcounter.domain

import app.calcounter.domain.FoodKind.*

/** How much of a food people have when nobody said, leaning towards the larger of the usual helpings. */
object UsualHelping {
    data class Weighed(val grams: Double, val stateLabel: String? = null)

    /** @property label of the piece that is meant, where that isn't the first one. */
    private data class Pieces(val count: Int, val label: String?)

    /** Dried mango, dry pasta and chocolate mousse are eaten in other amounts than their lighter namesakes. */
    private data class OfItsKind(val light: Double, val dense: Double = light) {
        fun at(kcalPer100: Double) = if (kcalPer100 > DENSE) dense else light
    }

    private val weighed: Map<String, Weighed> = buildMap {
        fun grams(grams: Int, slugs: String, state: String? = null) = slugs.split(' ').forEach { put(it, Weighed(grams.toDouble(), state)) }

        grams(180, "white-rice-basmati white-rice-long-grain white-rice-easy-cook brown-rice brown-basmati-rice jasmine-rice wild-rice arborio-rice new-potatoes", "Boiled")
        grams(200, "white-pasta spaghetti wholewheat-pasta fresh-egg-pasta potatoes-white", "Boiled")
        grams(150, "egg-noodles rice-noodles green-lentils red-lentils", "Boiled")
        grams(150, "couscous", "Cooked")
        grams(120, "chickpeas kidney-beans butter-beans", "Canned, drained")
        grams(40, "porridge-oats", "Dry")
        grams(80, "peas-frozen peas-fresh broccoli cauliflower cabbage red-cabbage green-beans mangetout sugar-snap-peas brussels-sprouts baby-corn tenderstem-broccoli", "Boiled")
        grams(80, "asparagus", "Steamed")
        grams(100, "celeriac", "Boiled")
        grams(170, "gnocchi")
        grams(100, "swede-flesh-only turnip beans-broad-whole beans-runner curly-kale spring-greens pumpkin-flesh-only", "Boiled")
        grams(80, "carrots spinach mushrooms red-pepper green-pepper yellow-pepper onions beetroot", "Raw")
        grams(200, "butternut-squash", "Raw")
        grams(80, "cherry-tomatoes sweetcorn-canned mushy-peas quorn-pieces strawberries blueberries raspberries grapes-red grapes-green cherries-flesh-and-skin")
        grams(60, "cucumber")
        grams(40, "lettuce")
        grams(200, "mashed-potato cauliflower-cheese-retail")
        grams(150, "vegetables-mixed-stir-fry-type-frozen vegetables-takeaway")
        grams(140, "jelly-made-with-water")
        grams(150, "oven-chips potato-wedges")
        grams(240, "chips-chip-shop")
        grams(60, "garlic-bread")
        grams(125, "beef-mince-lean-5-fat beef-mince-standard", "Raw")
        grams(120, "roast-chicken-meat-only whole-roast-chicken-with-skin", "Roasted")
        grams(90, "cabbage-red sardines-canned-in-sunflower-oil-drained")
        grams(90, "roast-lamb-leg")
        grams(90, "roast-beef-topside-lean", "Roasted medium-rare")
        grams(90, "roast-pork-leg", "Roasted")
        grams(100, "king-prawns", "Raw")
        grams(80, "prawns-small-cooked")
        grams(50, "smoked-salmon gingerbread-homemade")
        grams(120, "scrambled-egg-with-milk custard")
        grams(100, "falafel curry-sauce pavlova-with-fruit-and-cream")
        grams(60, "luncheon-meat-chinese")
        grams(150, "milk-semi-skimmed milk-whole milk-skimmed soya-milk-sweetened soya-milk-unsweetened oat-milk almond-milk greek-yogurt")
        grams(50, "natural-yogurt-low-fat mozzarella")
        grams(40, "feta")
        grams(30, "cheddar-cheese cheddar-reduced-fat soft-cheese-full-fat soft-cheese-light double-cream single-cream cr-me-fra-che cr-me-fra-che-half-fat")
        grams(10, "butter parmesan")
        grams(45, "granola")
        grams(30, "sundried-tomatoes breadcrumbs-dried jelly-cubes raisins olives-green dark-chocolate tortilla-chips")
        grams(25, "almonds cashew-nuts walnuts mixed-nuts peanuts-roasted-and-salted peanuts-plain prawn-crackers pesto-green")
        grams(26, "poppadom-fried")
        grams(125, "korma-or-tikka-masala-sauce tomato-pasta-sauce")
        grams(70, "gravy")
        grams(20, "barbecue-sauce tartare-sauce")
        grams(15, "mayonnaise mayonnaise-reduced-fat salad-cream tomato-ketchup brown-sauce chilli-sauce honey jam plain-flour self-raising-flour")
        grams(10, "soy-sauce mint-sauce horseradish-sauce vegetable-oil sunflower-oil rapeseed-oil coconut-oil")
        grams(5, "olive-oil mustard")
        grams(4, "white-sugar brown-sugar")
        grams(350, "corned-beef-hash-homemade chicken-chasseur-homemade beef-bourguignon-homemade")
        grams(300, "chilli-bean-and-lentil-homemade chilli-vegetable-homemade chilli-quorn-homemade enchiladas-beef-homemade kedgeree-homemade sweet-and-sour-pork-battered-takeaway sweet-and-sour-pork-homemade szechuan-prawns-with-vegetables-takeaway lamb-stir-fried-with-vegetables-homemade")
        grams(250, "liver-and-onions-homemade", "Stewed")
        grams(200, "liver-and-bacon-homemade", "Fried")
        grams(200, "pasta-spaghetti-canned-in-tomato-sauce beef-wellington-homemade beef-olives-homemade beef-steak-pudding-homemade steak-and-kidney-pudding-homemade banana-split-homemade knickerbocker-glory-homemade")
        grams(180, "salmon-en-croute-retail")
        grams(170, "pudding-bread-and-butter-homemade pudding-eve-s-pudding-homemade pudding-queen-of-puddings-homemade")
        grams(150, "wiener-schnitzel-homemade peach-melba-homemade chocolate-nut-sundae")
        grams(100, "welsh-rarebit-homemade")
        grams(25, "pickle-sweet")
        grams(10, "lemon-juice-fresh lime-juice-fresh basil-fresh mint-fresh coriander-leaves-fresh")
        grams(125, "passata")
        grams(100, "pork-sausage-meat")
        grams(75, "black-bean-sauce")
        grams(50, "peppercorn-sauce pizza-sauce salsa pickled-red-cabbage")
        grams(90, "ham-hock")
        grams(40, "mozzarella-grated roasted-red-peppers")
        grams(30, "jelly-beans pretzels")
        grams(20, "cashew-butter pistachio-spread gochujang")
        grams(15, "chia-seeds croutons crispy-onions")
        grams(3, "garlic-granules onion-granules")
        grams(5, "sprinkles ginger-fresh")
        grams(75, "mushroom-sauce parsley-sauce")
        grams(15, "garlic-butter")
    }

    private val pieces: Map<String, Pieces> = buildMap {
        fun several(count: Int, slugs: String, label: String? = null) = slugs.split(' ').forEach { put(it, Pieces(count, label)) }
        fun one(label: String, slugs: String) = slugs.split(' ').forEach { put(it, Pieces(1, label)) }

        several(2, "egg pork-sausages pork-sausages-reduced-fat vegetarian-sausages back-bacon lamb-chops-loin chicken-thighs-skinless chicken-thighs-with-skin chicken-drumsticks corned-beef")
        several(2, "fish-cakes salmon-fish-cakes", "Large fish cake")
        several(2, "crumpets scotch-pancakes pancake-sweet shredded-wheat wheat-biscuits-weetabix-type yorkshire-pudding stuffing stuffing-sage-and-onion-homemade plum chicken-slices")
        several(2, "seekh-kebab brandy-butter chutney-mango-sweet")
        several(2, "digestive-biscuits chocolate-digestive custard-creams jam-sandwich-biscuits oat-biscuits shortbread jaffa-cakes fig-rolls crispbread-rye")
        several(2, "rice-cakes cheese-on-toast fajita-chicken-in-a-wrap")
        several(2, "chapatis-made-with-fat-retail chapatis-made-without-fat potato-scone faggots-in-gravy-retail idli")
        several(3, "egg-white onions-pickled-drained")
        several(3, "chocolate-chip-cookies rich-tea-biscuits ginger-nuts oatcakes dates-dried toffees")
        several(3, "streaky-bacon back-bacon-fat-trimmed ham fish-fingers halloumi vegetable-pakora sesame-prawn-toast")
        several(4, "cream-crackers breakfast-biscuit marshmallows breadsticks-plain radish-red-flesh-and-skin sushi-salmon-nigiri sushi-tuna-nigiri")
        several(4, "duck-pancake-filled cocktail-sausages")
        several(2, "dumplings-homemade chicken-sausages bacon-medallions chicken-skewers bourbon-creams malted-milk-biscuits nice-biscuits garibaldi-biscuits caramelised-biscuits shortcake-biscuits wafer-rolls potato-waffle corn-cakes")
        several(2, "strawberry-ice-cream mint-choc-chip-ice-cream honeycomb-ice-cream cookie-dough-ice-cream")
        several(3, "american-pancakes macarons coconut-rings sponge-fingers medjool-dates chocolate-truffles parma-ham pastrami mortadella sherbet-lemons mint-humbugs")
        several(4, "sea-salt-crackers chicken-pakora bresaola garlic-sausage dark-chocolate-brazil-nuts pickled-beetroot-sliced mint-imperials")
        several(5, "cooking-spray-1-cal tempura-prawns beef-meatballs pork-meatballs chocolate-honeycomb")
        several(6, "chicken-meatballs fruit-and-nut-chocolate hazelnut-chocolate kalamata-olives")
        several(8, "black-olives cola-bottles")
        several(2, "summer-roll")
        several(5, "vine-leaves-stuffed-with-rice")
        several(10, "mini-eggs")
        several(4, "dried-apricots prunes-pitted apricots-ready-to-eat-semi-dried prunes-ready-to-eat-semi-dried")
        several(5, "salami chorizo pepperoni chicken-wings-barbecued")
        several(6, "breaded-chicken fruit-gums-jellies fruit-pastilles")
        several(8, "sushi-vegetable")
        several(5, "gyoza mozzarella-sticks")
        several(6, "sushi-roll-salmon-or-tuna sushi-roll-vegetable-or-california")
        several(3, "taco fish-taco churros pigs-in-blankets devils-on-horseback vol-au-vent-filled blini-with-smoked-salmon cheese-straws-twists-retail")
        one("Half large pizza", "pizza-cheese-and-tomato pizza-ham-and-pineapple pizza-pepperoni-or-meat pizza-vegetable")
        one("Naan", "naan bread-naan-peshwari-naan-takeaway-and-retail garlic-naan keema-naan")
        one("Samosa", "vegetable-samosa")
        one("Roll", "spring-roll")
        one("Medium portion", "onion-rings profiteroles")
        one("Can", "cola cola-diet lemonade")
        one("Half pizza", "four-cheese-pizza")
        one("Individual pie", "pork-pie")
        one("Bar", "chocolate-caramel-bar-mars-type")
        one("Four fingers", "chocolate-wafer-biscuit-kit-kat-type")
        one("Bar", "chocolate-covered-caramel-and-biscuit-fingers")
        one("Slice", "apple-pie quiche-lorraine vegetable-quiche melon pineapple")
        one("Lolly", "lollies-with-real-fruit-juice lollies-containing-ice-cream")
        one("Pint", "bitter ale-strong stout-guinness cider-dry cider-sweet")
    }

    /** What one of them is, where a food has several sizes: "a coke" is a can. */
    internal fun labelOfOne(food: Food): String? = pieces[food.key.removePrefix(STAPLE)]?.label

    private val byName: List<Pair<Regex, OfItsKind>> = listOf(
        "\\bgarlic (bread|baguette|ciabatta|flatbread|slices)\\b" to OfItsKind(70.0),
        "\\b(burrito|baguette|panini)$|^(?!.*\\b(tortilla|flour|plain|white|wholemeal|seeded)\\b).*\\bwrap$" to OfItsKind(200.0),
        "\\b(salami|chorizo|pepperoni|pepperami|nduja|jerky|biltong)\\b" to OfItsKind(30.0),
        "\\bscotch eggs?\\b" to OfItsKind(113.0),
        "\\b(baked beans?|beanz|(heinz|branston) beans)\\b" to OfItsKind(207.0),
        "\\bprawn crackers\\b" to OfItsKind(25.0),
        "\\b(crispbreads?|crackers?|ryvita|rice cakes?|corn cakes?|breadsticks?)\\b" to OfItsKind(20.0),
        "\\bolives?\\b(?!.*\\boil\\b)" to OfItsKind(30.0),
        "\\b(pasta|curry|cooking|cook[- ]in|korma|masala|bolognese|jalfrezi|balti|madras|bhuna|tomato) sauce\\b" to OfItsKind(125.0, 30.0),
        "\\b(soy|soya|fish|oyster|worcester|worcestershire|teriyaki|hoisin|mint|horseradish|tartare?|cranberry|apple|burger|steak|peri peri) sauce\\b" to OfItsKind(20.0),
        "\\b(single|double|whipping|whipped|clotted|sour(ed)?|extra thick) cream\\b|\\bdressing\\b" to OfItsKind(30.0),
        "\\b(paste|puree)\\b|\\bglaze$|\\bbalsamic glaze\\b" to OfItsKind(20.0),
        "\\b(stock (cubes?|pots?)|granules|yeast extract)\\b|^marmite$" to OfItsKind(10.0),
        "\\b(instant|ground) coffee\\b|\\bcoffee (granules|beans)\\b" to OfItsKind(3.0),
        "\\b(cordial|double strength|high juice)\\b" to OfItsKind(40.0),
        "\\banchov(y|ies)\\b|\\bcorn ?flour\\b|\\bcapers\\b" to OfItsKind(15.0),
        "\\b(seaweed|nori|oxo|bovril|bouillon|baking powder|bicarbonate of soda|gelatine|yeast)\\b" to OfItsKind(5.0),
        "\\blemon drizzle\\b" to OfItsKind(70.0),
        "\\b(tuna|egg|chicken|turkey|prawn|seafood)( and \\w+| \\w+)? mayo(nnaise)?\\b" to OfItsKind(80.0),
        "\\b(sparkling|fizzy)\\b(?!.*\\b(wine|ros[eé])\\b)" to OfItsKind(330.0, 30.0),
        "\\bfrench fanc(y|ies)\\b" to OfItsKind(28.0),
        "\\b(ginger|turmeric|energy|gut health|wellness|vitality) shots?\\b" to OfItsKind(60.0),
        "\\byakult\\b" to OfItsKind(65.0),
        "\\bpetits? filous\\b" to OfItsKind(47.0),
        "\\bactimel\\b" to OfItsKind(100.0),
    ).map { (pattern, usual) -> Regex(pattern) to usual }

    /** Between the middle and the upper quarter of what the packs of each kind call a serving. */
    private fun ofKind(kind: FoodKind): OfItsKind = when (kind) {
        Chicken, Burger -> OfItsKind(150.0, 120.0)
        Steak -> OfItsKind(175.0, 100.0)
        Mince, Salmon, Fish, Breaded -> OfItsKind(125.0, 120.0)
        Prawn, Tofu, Sausage -> OfItsKind(100.0)
        Bacon, Egg -> OfItsKind(60.0, 50.0)
        Ham -> OfItsKind(40.0, 30.0)
        Milk -> OfItsKind(200.0, 30.0)
        Yogurt -> OfItsKind(150.0, 40.0)
        Cheese -> OfItsKind(60.0, 30.0)
        Butter -> OfItsKind(10.0)
        Bread -> OfItsKind(50.0)
        Wrap -> OfItsKind(150.0, 65.0)
        Roll, Bagel -> OfItsKind(80.0, 70.0)
        Croissant -> OfItsKind(60.0)
        Rice, Noodles -> OfItsKind(200.0, 75.0)
        Pasta -> OfItsKind(300.0, 80.0)
        Oats -> OfItsKind(200.0, 45.0)
        Cereal -> OfItsKind(45.0)
        Potato, SweetPotato -> OfItsKind(200.0, 100.0)
        Chips -> OfItsKind(165.0, 45.0)
        Crisps -> OfItsKind(30.0)
        Broccoli, Cauliflower, Vegetables, Carrot, Tomato, Pepper, Onion, Mushroom, Peas, GreenBeans, Asparagus, Sweetcorn, Aubergine -> OfItsKind(80.0, 30.0)
        Leaf -> OfItsKind(80.0, 10.0)
        Salad -> OfItsKind(150.0, 100.0)
        Chilli, Garlic -> OfItsKind(15.0, 10.0)
        Cucumber -> OfItsKind(50.0, 30.0)
        Avocado -> OfItsKind(75.0)
        Apple, Pear, Orange, Melon, Fruit -> OfItsKind(150.0, 30.0)
        Banana, Mango, Peach, Pineapple, Lemon -> OfItsKind(100.0, 30.0)
        Strawberry, Blueberry, Raspberry, Grapes -> OfItsKind(80.0, 30.0)
        Nuts -> OfItsKind(30.0)
        PeanutButter, Jam, Honey -> OfItsKind(20.0)
        Sugar, Seasoning -> OfItsKind(5.0)
        Oil, Ketchup -> OfItsKind(15.0)
        Sauce -> OfItsKind(75.0, 30.0)
        Mayo -> OfItsKind(30.0, 15.0)
        Soup -> OfItsKind(300.0, 25.0)
        Curry -> OfItsKind(350.0, 80.0)
        Pan -> OfItsKind(350.0, 150.0)
        Pizza -> OfItsKind(200.0, 175.0)
        Pie -> OfItsKind(200.0, 140.0)
        Sandwich -> OfItsKind(200.0, 180.0)
        Coffee, Tea, Water -> OfItsKind(250.0, 25.0)
        Cola, Shake -> OfItsKind(330.0, 30.0)
        Juice -> OfItsKind(250.0, 40.0)
        Beer -> OfItsKind(440.0, 30.0)
        Wine -> OfItsKind(175.0, 30.0)
        Spirits -> OfItsKind(50.0)
        Chocolate -> OfItsKind(100.0, 35.0)
        Biscuit, Sweets, Supplement -> OfItsKind(30.0)
        Cake -> OfItsKind(90.0, 60.0)
        IceCream -> OfItsKind(80.0, 75.0)
        Bar -> OfItsKind(45.0)
        Beans, Lentils -> OfItsKind(120.0, 50.0)
        Houmous -> OfItsKind(50.0)
        Sushi -> OfItsKind(200.0, 150.0)
        Pudding -> OfItsKind(110.0, 80.0)
        Plate -> OfItsKind(150.0, 50.0)
    }

    /** Their "Cookie Dough" is one of their flavours. */
    private val iceCreamMakers = Regex("^(ben (&|and) jerry|h[aä]agen)", RegexOption.IGNORE_CASE)

    /** "Pepperoni pizza" isn't pepperoni. */
    private val namedAfterTheirFilling = setOf(Pizza, Pasta, Rice, Salad, Soup, Curry, Pan, Pie, Sandwich, Noodles)

    /** With more energy than a meal can have, it only tastes like one: crisps, a powder or a snack. */
    private val meals = setOf(Chicken, Steak, Mince, Burger, Salmon, Fish, Prawn, Wrap, Salad, Curry, Pan, Pizza, Sandwich, Sushi, Chips)

    /** Names of drinks often end in what they taste of. */
    private val drunkByTheGlass = FoodKind.entries - setOf(
        Milk, Yogurt, IceCream, Butter, Oil, Ketchup, Sauce, Mayo, Honey, Jam, Sugar, Seasoning, Soup, Beer, Wine, Spirits, Cola, Juice, Water, Coffee, Tea, Shake, Supplement,
    )
    private const val GLASS = 250.0
    private const val RICHEST_DRINK = 120.0
    private const val RICHEST_MEAL = 400.0
    private const val SNACK = 30.0
    private const val LEANEST_FAT = 750.0
    private const val SPOONFUL = 15.0

    private const val STAPLE = "cofid:"
    private const val DENSE = 250.0
    private const val MOST_TIMES_THE_USUAL = 5
    private const val LEAST_SHARE_OF_THE_USUAL = 25
    private const val PACK_OF_ONE_HELPING = 1.6
    private const val LARGEST_HELPING = 700.0
    private const val MOST_KCAL_OF_A_SNACK = 600.0
    private val gramsOfASnack = 25.0..120.0

    /** Leaves out what doesn't tell pieces apart, unlike "mini" or "double". */
    private val wordsOnAnyPiece = setOf("small", "medium", "large", "thin", "thick", "whole", "boneless", "individual")

    val keys: Set<String> get() = (weighed.keys + pieces.keys).map { STAPLE + it }.toSet()

    fun weighed(key: String): Weighed? = weighed[key.removePrefix(STAPLE)]

    /** @param saidAs the words that the food was found by, if any: "an egg" is one, while "eggs" are two. */
    fun of(food: Food, state: FoodState, measures: List<Measure>, saidAs: String? = null): Counted {
        val said = saidAs ?: food.name
        if (food.comesInOwnSizes) return Counted(ownSize(food, measures, SearchText.words(said)), 1.0)
        val weight = measures.first()
        weighed(food.key)?.let { usual -> return Counted(weight, usual.gramsIn(food, state)) }
        if (food.pieces.isNotEmpty()) inPieces(food, measures, said, isSaid = saidAs != null)?.let { return it }

        val usual = ofItsKind(food, state)
        fun Measure.kcal() = grams * state.per100.kcal / 100
        val serving = measures.find { it.id == Measure.SERVING }?.takeIf { isBelievable(it.grams, it.kcal(), usual) }
        val smallPack = measures.find { it.id == Measure.PACK }?.takeIf { it.grams in usual / 2..usual * PACK_OF_ONE_HELPING && it.kcal() <= MOST_KCAL_AT_ONCE }
        return (serving ?: smallPack)?.let { Counted(it, 1.0) } ?: inNamedPieces(measures, SearchText.words(said), usual) ?: Counted(weight, usual)
    }

    /** About as much as is [usual], in the pieces that the food is called after: one slice of cake, but three Roses. */
    private fun inNamedPieces(measures: List<Measure>, said: List<String>, usual: Double): Counted? {
        val piece = measures.find { it.isPiece && it.isNamedIn(said) } ?: return null
        val isEnough = piece.grams >= usual / 2
        val count = if (isEnough && piece.isOneIn(said)) 1 else Math.round(usual / piece.grams).toInt().coerceAtLeast(1)
        return Counted(piece, count.toDouble()).takeIf { count <= MOST_COUNTED }
    }

    /** "Footlong meatball sub" says the size, but "mushroom arancini" isn't about one of them. */
    private fun ownSize(food: Food, measures: List<Measure>, said: List<String>): Measure {
        val name = SearchText.words(food.name).toSet()
        return measures.find { measure -> measure.isPiece && (SearchText.words(measure.label) - name).let { it.isNotEmpty() && said.containsAll(it) } }
            ?: MeasureCatalog.naturalPiece(food, measures) ?: measures.first()
    }

    private fun Weighed.gramsIn(food: Food, state: FoodState): Double =
        food.convertGrams(grams, food.state(stateLabel), state)?.let { if (it < 20) Math.round(it).toDouble() else Math.round(it / 5) * 5.0 } ?: grams

    private fun inPieces(food: Food, measures: List<Measure>, said: String, isSaid: Boolean): Counted? {
        val natural = MeasureCatalog.naturalPiece(food, measures)?.takeIf { it.isPiece } ?: return null
        val usual = pieces[food.key.removePrefix(STAPLE)] ?: Pieces(1, label = null)
        val words = SearchText.words(said)
        fun fewestOf(piece: Measure) = severalOf(piece, words).takeIf { isSaid && usual.count == 1 && piece.grams <= LARGEST_OF_SEVERAL } ?: 1
        measures.find { it.label == usual.label }?.let { return Counted(it, usual.count.coerceAtLeast(fewestOf(it)).toDouble()) }
        val named = measures.filter { it.isPiece && it.isNamedIn(words) }.let { all -> natural.takeIf { it in all } ?: all.firstOrNull() }
            ?: return Counted(natural, usual.count.toDouble())
        val count = if (named.isOneIn(words)) 1 else Math.round(usual.count * natural.grams / named.grams).toInt().coerceAtLeast(fewestOf(named))
        return if (count > MOST_COUNTED) Counted(natural, usual.count.toDouble()) else Counted(named, count.toDouble())
    }

    /** @return as many as make up a handful, but two at least, if [said] has them in the plural as in "mini sausage rolls". */
    internal fun severalOf(piece: Measure, said: List<String>): Int? {
        val name = piece.nameOfPiece.lastOrNull()?.takeUnless { isSeveral(piece) } ?: return null
        val isPlural = said.any { FoodRanker.singular(it) != it && Synonyms.canonical(FoodRanker.singular(it)) == name }
        return if (isPlural) Math.round(HANDFUL / piece.grams).toInt().coerceIn(2, MOST_IN_A_HANDFUL) else null
    }

    private const val HANDFUL = 50.0
    private const val MOST_IN_A_HANDFUL = 6

    /** Whoever types "bananas" may just be looking for them. */
    private const val LARGEST_OF_SEVERAL = 75.0

    /** Nobody thinks of a bag of Maltesers as 19 of them. */
    private const val MOST_COUNTED = 12

    private val Measure.nameOfPiece: List<String> get() = SearchText.words(label.substringBefore(',')).map(Synonyms::canonical) - wordsOnAnyPiece

    /** "A walnut" is one of the walnuts too, though its piece is a half. */
    internal fun isNamed(piece: Measure, food: Food, said: List<String>): Boolean =
        piece.isNamedIn(said) || SearchText.words(food.name).any { it != FoodRanker.singular(it) && FoodRanker.singular(it) in said }

    /** Such as "Large fries". */
    internal fun isSeveral(piece: Measure): Boolean = SearchText.words(piece.label.substringBefore(',')).last().let { it != FoodRanker.singular(it) }

    private fun Measure.isNamedIn(said: List<String>): Boolean = nameOfPiece.let { it.isNotEmpty() && said.map(Synonyms::canonical).containsAll(it) }

    private fun Measure.isOneIn(said: List<String>): Boolean = said.any { it == FoodRanker.singular(it) && Synonyms.canonical(it) == nameOfPiece.last() }

    /** Many packs give a serving of 100 g only because their nutrition is per 100 g, and some give the whole pack. */
    private fun isBelievable(serving: Double, kcal: Double, usual: Double): Boolean = when {
        serving > LARGEST_HELPING || serving < usual / LEAST_SHARE_OF_THE_USUAL -> false
        // "Curiously Cinnamon" is a cereal, not a spoon of cinnamon.
        serving > usual * MOST_TIMES_THE_USUAL -> usual <= SPOONFUL && serving in gramsOfASnack && serving != MANUFACTURERS_DEFAULT && kcal <= MOST_KCAL_OF_A_SNACK
        kcal > MOST_KCAL_AT_ONCE -> serving <= usual * PACK_OF_ONE_HELPING
        else -> serving != MANUFACTURERS_DEFAULT || usual in serving / 2..serving * 2
    }

    private fun ofItsKind(food: Food, state: FoodState): Double {
        val name = food.name.split(',', '(').first().lowercase().replace("&", "and").trim()
        val kcal = state.per100.kcal
        val kind = if (iceCreamMakers.containsMatchIn(food.brand.orEmpty())) IceCream else FoodKind.of(food.name, food.category)
        if (kcal > LEANEST_FAT) return SPOONFUL
        if (kcal > RICHEST_MEAL && kind in meals) return SNACK
        if (kind !in namedAfterTheirFilling) byName.firstOrNull { (pattern, _) -> pattern.containsMatchIn(name) }?.let { (_, usual) -> return usual.at(kcal) }
        val isDrink = kcal < RICHEST_DRINK && (kind == Spirits || food.isLiquid && kind in drunkByTheGlass)
        return if (isDrink) GLASS else ofKind(kind).at(kcal)
    }
}
