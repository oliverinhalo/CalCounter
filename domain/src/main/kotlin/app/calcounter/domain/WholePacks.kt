package app.calcounter.domain

/** What everyday food weighs the way UK supermarkets sell it, for "half a pack of digestives" or "a whole cheesecake". */
object WholePacks {
    private val packs: Map<String, Double> = buildMap {
        fun grams(grams: Int, slugs: String) = slugs.split(' ').forEach { put("cofid:$it", grams.toDouble()) }

        grams(800, "white-bread-sliced wholemeal-bread-sliced brown-bread seeded-bread")
        grams(500, "white-pasta spaghetti wholewheat-pasta gnocchi grapes-red grapes-green")
        grams(454, "pork-sausages pork-sausages-reduced-fat")
        grams(400, "strawberries vanilla-ice-cream digestive-biscuits")
        grams(350, "cheddar-cheese cheddar-reduced-fat chocolate-hazelnut-spread-nutella-type")
        grams(340, "peanut-butter")
        grams(330, "chicken-breast-skinless")
        grams(320, "vegetables-mixed-stir-fry-type-frozen")
        grams(300, "back-bacon back-bacon-fat-trimmed cream-crackers rich-tea-biscuits oat-biscuits fresh-egg-pasta quorn-pieces coleslaw mushrooms cherry-tomatoes double-cream single-cream")
        grams(270, "vegetarian-sausages chocolate-digestive")
        grams(250, "egg-noodles streaky-bacon ginger-nuts butter salmon-fillet cheese-mascarpone cheese-ricotta")
        grams(240, "spinach")
        grams(200, "custard-creams luncheon-meat-chinese parmesan prawns-small-cooked fig-rolls chocolate-chip-cookies cr-me-fra-che cr-me-fra-che-half-fat orange-juice apple-juice")
        grams(190, "pesto-green")
        grams(165, "soft-cheese-full-fat soft-cheese-light king-prawns")
        grams(160, "olives-green")
        grams(150, "raspberries blackberries shortbread")
        grams(130, "rice-cakes")
        grams(120, "ham")
        grams(110, "jaffa-cakes")
        grams(100, "smoked-salmon dark-chocolate")
        grams(90, "sardines-canned-in-sunflower-oil-drained")
        grams(80, "salami parma-ham")
        grams(50, "peanuts-roasted-and-salted peanuts-plain mixed-nuts cashew-nuts")
    }

    private val piecesInPacks: Map<String, Int> = buildMap {
        fun pieces(count: Int, slugs: String) = slugs.split(' ').forEach { put("cofid:$it", count) }

        pieces(10, "fish-fingers")
        pieces(6, "egg crumpets white-roll-soft pitta-bread-white scotch-pancakes mince-pie almond-slice angel-slice viennese-whirl")
        pieces(8, "french-fancy")
        pieces(5, "bagel doughnut-jam chocolate-mini-roll")
        pieces(4, "hot-cross-bun croissant beef-burger")
        pieces(2, "naan")
        pieces(8, "tortilla-wrap")
    }

    private val eatenInParts: Map<String, Double> = mapOf(
        "victoria-sponge" to 500.0, "chocolate-cake" to 500.0, "carrot-cake" to 500.0, "lemon-drizzle-cake" to 450.0, "fruit-cake" to 500.0,
        "cake-fruit-rich-iced-homemade" to 900.0, "cheesecake" to 600.0, "apple-pie" to 550.0, "watermelon" to 2_400.0,
        "whole-roast-chicken-with-skin" to 600.0, "roast-chicken-meat-only" to 500.0, "sea-bass-fillet" to 180.0,
    ).mapKeys { (slug, _) -> "cofid:$slug" }

    private val largePots = setOf("cofid:greek-yogurt", "cofid:natural-yogurt-whole-milk", "cofid:natural-yogurt-low-fat").associateWith { 500.0 } +
        setOf("cofid:skyr", "cofid:skyr-with-fruit", "cofid:protein-yogurt").associateWith { 450.0 }

    val keys: Set<String> get() = packs.keys + piecesInPacks.keys + eatenInParts.keys + largePots.keys

    fun grams(food: Food): Double? = packs[food.key]

    fun pieces(food: Food): Int? = piecesInPacks[food.key]

    fun gramsOfLargePot(food: Food): Double? = largePots[food.key]

    /** "Half a cheesecake" is half of all of it, not of a slice. */
    fun gramsOfAllOfIt(food: Food): Double? = eatenInParts[food.key]
}
