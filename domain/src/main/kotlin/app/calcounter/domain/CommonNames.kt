package app.calcounter.domain

/** Different spellings and names for the same thing. */
object Synonyms {
    private val groups = listOf(
        "yogurt yoghurt yoghourt", "houmous hummus humous humus", "chilli chili chile", "doughnut donut", "mayonnaise mayo", "prawn shrimp", "aubergine eggplant", "courgette zucchini",
        "omelette omelet", "ketchup catsup", "barbecue bbq barbeque", "vegetable veg", "poppadom papadum papadom poppadum", "lasagne lasagna", "pitta pita", "whisky whiskey",
        "potato spud", "wholemeal wholewheat", "gram gm", "dal dahl daal dhal", "chickpea garbanzo", "mangetout snowpea", "banger sausage", "margarine marg",
    ).map { it.split(' ') }

    private val canonical = groups.flatMap { group -> group.map { it to group.first() } }.toMap()
    private val others = groups.flatMap { group -> group.map { it to group } }.toMap()

    /** One form for all spellings, in the singular. */
    fun canonical(word: String): String = FoodRanker.singular(word).let { canonical[it] ?: it }

    /** The word as typed, then the other ways to write it. */
    fun of(word: String): List<String> = (listOf(word, FoodRanker.singular(word)) + others[FoodRanker.singular(word)].orEmpty()).distinct()
}

/**
 * What people mean by a plain word.
 *
 * Someone who types "steak" wants beef, not the tuna steak that matches just as well, and "chips" aren't tortilla chips.
 */
object CommonNames {
    private val slugs: Map<String, List<String>> = named {
        // Drinks
        name("tea, cup of tea, cuppa, brew, builders tea, white tea", "tea-with-semi-skimmed-milk tea-black green-tea")
        name("coffee, white coffee, instant coffee, cup of coffee, coffee with milk", "coffee-with-semi-skimmed-milk coffee-black latte-or-cappuccino")
        name("black coffee, americano, espresso", "coffee-black coffee-with-semi-skimmed-milk")
        name("flat white, latte, cappuccino, cortado, macchiato", "latte-or-cappuccino")
        name("beer", "lager bitter premium-lager stout-guinness")
        name("ale, pale ale", "bitter ale-strong")
        name("ipa, craft beer", "ale-strong bitter")
        name("guinness, stout", "stout-guinness")
        name("cider", "cider-dry cider-sweet")
        name("wine", "red-wine white-wine-dry sparkling-white-wine")
        name("prosecco, champagne, cava, fizz", "sparkling-white-wine")
        name("vodka, gin, rum, whisky, brandy, tequila, spirit, bourbon, shot", "spirits-40")
        name("juice, fruit juice", "orange-juice apple-juice")
        name("milk, cows milk", "milk-semi-skimmed milk-whole milk-skimmed")
        name("coke, cola, pepsi, coca cola", "cola cola-diet")
        name("diet coke, coke zero, diet cola, pepsi max, diet pepsi, coke zero sugar", "cola-diet cola")
        name("water, tap water, still water, sparkling water, mineral water", "water")
        name("squash, cordial", "squash-no-added-sugar squash butternut-squash")
        name("smoothie", "smoothie-fruit")
        name("red bull, monster", "energy-drink")
        // Bread and breakfast
        name("bread, slice of bread", "white-bread-sliced wholemeal-bread-sliced seeded-bread brown-bread")
        name("white bread", "white-bread-sliced")
        name("wholemeal bread", "wholemeal-bread-sliced")
        name("toast", "white-bread-sliced wholemeal-bread-sliced brown-bread")
        name("roll, bread roll, bap, barm, cob, burger bun, bun", "white-roll-soft")
        name("wrap, tortilla", "tortilla-wrap")
        name("cereal", "cornflakes wheat-biscuits-weetabix-type granola muesli bran-flakes")
        name("weetabix", "wheat-biscuits-weetabix-type")
        name("porridge, oats, oatmeal", "porridge-oats")
        name("spread, margarine, flora", "reduced-fat-spread butter-spreadable")
        name("jam", "jam")
        // Dairy
        name("cheese", "cheddar-cheese mozzarella feta soft-cheese-full-fat")
        name("cheddar", "cheddar-cheese cheddar-reduced-fat")
        name("cream cheese, philadelphia, soft cheese", "soft-cheese-full-fat soft-cheese-light")
        name("cream", "double-cream single-cream")
        name("yogurt, plain yogurt, natural yogurt", "natural-yogurt-whole-milk greek-yogurt natural-yogurt-low-fat fruit-yogurt-low-fat")
        name("greek yogurt", "greek-yogurt")
        name("butter", "butter butter-spreadable")
        name("ice cream", "vanilla-ice-cream chocolate-ice-cream-luxury")
        // Meat and fish
        name("chicken", "chicken-breast-skinless chicken-thighs-skinless roast-chicken-meat-only breaded-chicken")
        name("chicken breast", "chicken-breast-skinless chicken-breast-with-skin")
        name("chicken thigh", "chicken-thighs-skinless")
        name("roast chicken", "roast-chicken-meat-only whole-roast-chicken-with-skin")
        name("nugget, chicken nugget, goujon, chicken goujon, chicken strip, chicken tender, chicken dipper", "breaded-chicken")
        name("beef", "roast-beef-topside-lean beef-mince-lean-5-fat rump-steak-lean stewing-beef-lean")
        name("roast beef", "roast-beef-topside-lean")
        name("steak, beef steak", "sirloin-steak-lean rump-steak-lean fillet-steak-lean")
        name("mince, beef mince, minced beef, ground beef", "beef-mince-lean-5-fat beef-mince-standard")
        name("burger, beefburger", "beef-burger cheeseburger-takeaway hamburger-takeaway")
        name("pork", "pork-loin-steak-lean roast-pork-leg pork-fillet pork-belly")
        name("pork chop", "pork-loin-steak-lean")
        name("roast pork", "roast-pork-leg")
        name("lamb", "roast-lamb-leg lamb-chops-loin lamb-mince")
        name("lamb chop", "lamb-chops-loin")
        name("roast lamb", "roast-lamb-leg")
        name("turkey, roast turkey", "turkey-breast")
        name("bacon", "back-bacon streaky-bacon back-bacon-fat-trimmed")
        name("sausage", "pork-sausages pork-sausages-reduced-fat vegetarian-sausages")
        name("fish, white fish", "cod-fillet haddock-fillet salmon-fillet fish-fingers")
        name("cod", "cod-fillet cod-in-batter-chip-shop breaded-cod-baked")
        name("haddock", "haddock-fillet")
        name("salmon", "salmon-fillet smoked-salmon")
        name("chip shop chip", "chips-chip-shop")
        name("battered fish, chip shop fish, fish in batter, battered cod", "cod-in-batter-chip-shop")
        name("tuna", "tuna-in-brine-drained tuna-in-oil-drained tuna-steak")
        name("prawn", "king-prawns prawns-small-cooked")
        name("egg", "egg")
        // Vegetables, sides and sauces
        name("bean", "baked-beans kidney-beans green-beans")
        name("chip", "oven-chips chips-chip-shop fries-fast-food")
        name("fry, french fry", "fries-fast-food oven-chips")
        name("potato", "potatoes-white new-potatoes jacket-potato mashed-potato")
        name("baked potato", "jacket-potato")
        name("mash", "mashed-potato")
        name("pea", "peas-frozen peas-fresh mushy-peas")
        name("pepper", "red-pepper yellow-pepper green-pepper black-pepper")
        name("chilli", "chilli-con-carne red-chilli chilli-sauce")
        name("red onion, white onion, brown onion, yellow onion", "onions")
        name("white cabbage, green cabbage, savoy cabbage", "cabbage")
        name("lettuce, green lettuce, iceberg lettuce, romaine lettuce, little gem, little gem lettuce", "lettuce")
        name("red tomato, ripe tomato, salad tomato, vine tomato, beef tomato", "tomatoes")
        name("olive, black olive, green olive", "olives-green")
        name("salad, side salad, green salad", "mixed-side-salad-no-dressing")
        name("sprout", "brussels-sprouts")
        name("vegetable, mixed vegetable, stir fry vegetable, stir fried vegetable", "vegetables-mixed-stir-fry-type-frozen vegetables-takeaway")
        name("sweetcorn, corn", "sweetcorn-canned corn-on-the-cob")
        name("rice", "white-rice-basmati white-rice-long-grain brown-rice")
        name("white rice", "white-rice-basmati white-rice-long-grain")
        name("pasta", "white-pasta spaghetti wholewheat-pasta")
        name("noodle", "egg-noodles rice-noodles")
        name("oil, cooking oil", "olive-oil vegetable-oil sunflower-oil")
        name("mayonnaise", "mayonnaise mayonnaise-reduced-fat")
        name("ketchup, tomato sauce, red sauce", "tomato-ketchup")
        name("pasta sauce", "tomato-pasta-sauce")
        name("soup", "tomato-soup-cream-of vegetable-soup chicken-soup-cream-of")
        name("tomato soup", "tomato-soup-cream-of tomato-soup-fresh")
        // Fruit, sweets and snacks
        name("red apple, green apple, granny smith, granny smith apple, gala apple, pink lady, pink lady apple, braeburn, braeburn apple, eating apple", "apple")
        name("grape, red grape, black grape, purple grape, seedless grape", "grapes-red grapes-green")
        name("green grape, white grape", "grapes-green grapes-red")
        name("green pear, conference pear", "pear")
        name("ripe banana, green banana, yellow banana", "banana")
        name("red plum, purple plum", "plum")
        name("green kiwi, golden kiwi, kiwi fruit", "kiwi")
        name("berry", "strawberries blueberries raspberries")
        name("nut", "mixed-nuts almonds cashew-nuts")
        name("peanut", "peanuts-roasted-and-salted peanuts-plain")
        name("crisp", "potato-crisps tortilla-chips")
        name("popcorn", "popcorn-salted popcorn-sweet")
        name("biscuit", "digestive-biscuits chocolate-digestive rich-tea-biscuits shortbread")
        name("cookie", "chocolate-chip-cookies")
        name("cake, birthday cake", "victoria-sponge chocolate-cake carrot-cake fruit-cake")
        name("chocolate, chocolate bar", "milk-chocolate dark-chocolate white-chocolate")
        name("brownie", "chocolate-brownie")
        name("doughnut", "doughnut-jam doughnut-ring-iced")
        name("sugar", "white-sugar brown-sugar")
        // Meals
        name("pizza", "pizza-cheese-and-tomato pizza-pepperoni-or-meat pizza-vegetable")
        name("stew, beef stew, casserole, beef casserole", "stew-beef-homemade")
        name("irish stew, lamb stew", "stew-irish-homemade")
        name("curry, chicken curry", "chicken-curry chicken-tikka-masala chicken-korma vegetable-curry")
        name("tikka masala", "chicken-tikka-masala")
        name("korma", "chicken-korma")
        name("spag bol, spaghetti bolognese, spaghetti bolognaise", "spaghetti-bolognese")
        name("mac and cheese, mac n cheese", "macaroni-cheese")
        name("chow mein", "chicken-chow-mein")
        name("kebab", "doner-kebab-in-pitta-with-salad")
        name("sandwich", "ham-salad-sandwich cheese-and-pickle-sandwich chicken-salad-sandwich tuna-mayonnaise-sandwich")
        name("bacon sandwich, bacon butty, bacon roll, bacon bap, bacon sarnie", "bacon-sandwich-buttered-white-bread")
        name("ham sandwich", "ham-sandwich-buttered-white-bread ham-salad-sandwich")
        name("cheese sandwich", "cheese-sandwich-buttered-white-bread cheese-and-pickle-sandwich")
        name("ham and cheese sandwich, cheese and ham sandwich", "ham-and-cheese-sandwich-buttered-white-bread")
        name("chicken sandwich, chicken mayonnaise sandwich", "chicken-mayonnaise-sandwich-white-bread chicken-salad-sandwich")
        name("sausage sandwich, sausage butty", "sausage-sandwich-buttered-white-bread")
        name("tuna sandwich", "tuna-mayonnaise-sandwich")
        name("egg sandwich", "egg-mayonnaise-sandwich")
        name("omelette", "omelette-plain omelette-cheese spanish-omelette")
    }

    /** What the same words mean in a recipe, where a chilli isn't a bowl of it and lamb hasn't been roasted. */
    private val ingredients: Map<String, List<String>> = named {
        name("lamb, diced lamb, lamb shoulder, shoulder of lamb, lamb neck, stewing lamb, lamb leg, leg of lamb", "lamb-stewing-lean-and-fat lamb-shoulder-lean-and-fat lamb-mince")
        name("beef, diced beef, stewing beef, stewing steak, braising beef, braising steak, chuck steak, beef chuck, beef shin", "stewing-beef-lean beef-braising-steak-lean-and-fat")
        name("pork, diced pork", "pork-diced-lean-and-fat pork-fillet pork-loin-steak-lean")
        name("pork shoulder, shoulder of pork", "pork-shoulder-joint-collar-lean-and-fat")
        name("chicken, diced chicken, chicken fillet, chicken breast fillet", "chicken-breast-skinless chicken-thighs-skinless")
        name("chicken thigh fillet", "chicken-thighs-skinless")
        name("whole chicken", "roast-chicken-meat-only whole-roast-chicken-with-skin")
        name("white cabbage, green cabbage, savoy cabbage", "cabbage")
        name("turkey mince, minced turkey, turkey", "turkey-meat-average turkey-breast")
        name("lardon, bacon lardon, bacon", "streaky-bacon back-bacon")
        name("prawn, raw prawn, raw king prawn, tiger prawn", "king-prawns")
        name("chilli, red chilli, chilli pepper, birds eye chilli", "red-chilli")
        name("green chilli", "peppers-capsicum-chilli-green red-chilli")
        name("rice, white rice, long grain rice, jasmine rice, thai rice", "white-rice-long-grain white-rice-basmati")
        name("basmati, basmati rice, white basmati rice", "white-rice-basmati")
        name("risotto rice, paella rice", "arborio-rice")
        name("potato, floury potato, baking potato, maris piper potato, king edward potato", "potatoes-white new-potatoes")
        name("cheddar, mature cheddar, cheddar cheese, mature cheddar cheese, cheese, grated cheese", "cheddar-cheese")
        name("stock, chicken stock, vegetable stock, beef stock, lamb stock, fish stock, ham stock", "stock-chicken-ready-made-retail")
        name("puff pastry, puff pastry sheet, ready rolled puff pastry", "pastry-flaky-puff-retail")
        name("shortcrust pastry, ready rolled shortcrust pastry", "pastry-shortcrust-retail")
        name("filo, filo pastry", "pastry-filo-retail")
        name("chocolate, plain chocolate, cooking chocolate", "dark-chocolate milk-chocolate")
        name("yeast, dried yeast, dried active yeast, fast action dried yeast, fast action yeast, instant yeast", "yeast-dried")
        name("cocoa, cocoa powder", "cocoa-powder")
        name("ricotta", "cheese-ricotta")
        name("wine, white wine, dry white wine", "white-wine-dry red-wine")
        name("bun, burger bun", "white-roll-soft")
        name("breadcrumb, fresh breadcrumb, white breadcrumb", "white-bread-sliced")
        name("sugar, granulated sugar, caster sugar, golden caster sugar, icing sugar", "white-sugar")
        name("flour, white flour", "plain-flour")
        name("sultana, raisin", "sultanas raisins")
        name("noodle", "egg-noodles rice-noodles")
        name("bean", "kidney-beans")
    }

    private class Names(private val into: MutableMap<String, List<String>>) {
        fun name(names: String, slugs: String) = names.split(", ").forEach { into[key(SearchText.words(it))] = slugs.split(' ') }
    }

    private fun named(all: Names.() -> Unit): Map<String, List<String>> = buildMap { Names(this).all() }

    private fun key(words: List<String>): String = words.map(Synonyms::canonical).filterNot { it == "of" || it == "and" }.joinToString(" ")

    /** Keys of the staples meant by exactly these words, likeliest first. */
    fun of(words: List<String>): List<String> = slugs[key(words)].orEmpty().map { "cofid:$it" }

    /** What these words mean in a list of ingredients, where that differs from [of]. */
    fun inRecipes(words: List<String>): List<String> = ingredients[key(words)].orEmpty().map { "cofid:$it" }

    /** Things named after what they're made of. The last word says it's one food, however many others come before. */
    private val dishes = (
        "sandwich toastie wrap baguette panini roll bagel burger pizza pie pasty quiche tart soup salad curry stew casserole risotto lasagne omelette crisp cake pudding crumble " +
            "cheesecake trifle smoothie shake milkshake juice squash sauce dressing dip stuffing bar biscuit cookie muffin loaf gravy sausage kebab sub bap melt bake pancake"
        ).split(' ').toSet()

    fun isDish(word: String): Boolean = Synonyms.canonical(word) in dishes

    /** Meals whose two halves mean something else when they're together. */
    private val pairs = listOf(
        Regex("\\bfish (and|&|n|'n'?|with) chips\\b") to "chip shop fish, chip shop chips",
        Regex("\\bpie (and|&|n) mash\\b") to "steak and kidney pie, mash",
        Regex("\\bgin (and|&|n) tonic\\b|\\bg ?(&|and|n) ?t\\b") to "gin, 150ml tonic water",
        Regex("\\b(vodka|rum|whisky|bourbon) (and|&|n) (coke|cola|lemonade)\\b") to "$1, 150ml $3",
        Regex("\\bmac (and|&|n|'n'?) cheese\\b") to "macaroni cheese",
        Regex("\\bpb ?(&|and) ?j\\b") to "peanut butter, jam",
    )

    fun expand(text: String): String = pairs.fold(text.lowercase()) { all, (short, long) -> all.replace(short, long) }

    val keys: Set<String> get() = (slugs.values + ingredients.values).flatten().map { "cofid:$it" }.toSet()
}
