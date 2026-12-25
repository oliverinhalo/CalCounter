package app.calcounter.domain

/** What a whole meal looks like, also when its name lists what's on the plate: "fish and chips" are no bag of chips. */
enum class DishPicture(internal val names: String) : FoodPicture {
    ChilliConCarne("chilli|chilli con carne|chilli sin carne|chilli non carne|chilli and rice|chilli bowl"),
    Bolognese("bolognese|bolognaise|spag bol|bolognese pasta"),
    RoastDinner(
        "roast dinner|sunday roast|sunday dinner|sunday lunch|christmas dinner|christmas lunch|carvery|turkey dinner|" +
            "roast chicken dinner|roast beef dinner|roast lamb dinner|roast pork dinner|roast turkey dinner",
    ),
    Breakfast("fried breakfast|cooked breakfast|full breakfast|full english|full english breakfast|full scottish|full scottish breakfast|full irish|full irish breakfast|fry up|breakfast fry up"),
    FishAndChips("fish and chip|cod and chip|haddock and chip|plaice and chip"),
    SteakAndChips("steak and chip|steak and fries"),
    SausageAndMash("sausage and mash|sausage and mashed potato|banger and mash"),
    Stew("stew|stew and dumpling|casserole|hotpot|hot pot|goulash|tagine|ratatouille|bourguignon|cassoulet|coq au vin"),
    RiceBowl("rice bowl|burrito bowl|poke bowl|buddha bowl|grain bowl|bibimbap"),
    ;

    companion object {
        private val byWords by lazy {
            entries.flatMap { dish -> dish.names.split('|').map { FoodKind.plain(it) to dish } }.sortedByDescending { (words, _) -> words.size }
        }

        private val onlyTasteOfIt = setOf(FoodKind.Sauce, FoodKind.Seasoning, FoodKind.Crisps, FoodKind.Nuts, FoodKind.Sandwich, FoodKind.Pizza, FoodKind.Pie, FoodKind.Soup, FoodKind.Noodles, FoodKind.Tomato)
        private val peppers = FoodKind.plain("red green yellow fresh dried crushed chopped pickled sweet hot thai serrano bird eye crispy creamy finger").toSet()

        /** English says last what a thing is, so a "casserole mix" is no casserole. */
        internal fun of(name: String, kind: FoodKind): DishPicture? {
            if (kind in onlyTasteOfIt) return null
            val words = FoodKind.plain(FoodKind.mainPart(name))
            return byWords.firstOrNull { (dish, _) -> words.takeLast(dish.size) == dish }?.second?.takeUnless { it == ChilliConCarne && words.any(peppers::contains) }
        }
    }
}
