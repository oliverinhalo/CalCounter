package app.calcounter.domain

/** The same food before it was cooked, or cooked another way than usual. So the picture tells which of its weights is meant. */
enum class StatePicture : FoodPicture {
    RawChicken,
    RawChickenBreast,
    RawSteak,
    RawChop,
    RawMince,
    RawPatty,
    Patty,
    RawSausage,
    RawBacon,
    RawSalmon,
    RawPrawn,
    WholeEgg,
    BoiledPotatoes,
    DryRice,
    DryPasta,
    DryNoodles,
    DryOats,
    DryPulses,
    ;

    companion object {
        private val isUncooked = said("raw|uncooked|dry(?!-)|(?<!sun[- ]|semi[- ])dried")

        private val uncooked: Map<FoodPicture, FoodPicture> = mapOf(
            FoodKind.Chicken to RawChicken, OwnPicture.ChickenWings to RawChicken, OwnPicture.ChickenBreast to RawChickenBreast, FoodKind.Steak to RawSteak, OwnPicture.Roast to RawSteak, OwnPicture.Chop to RawChop,
            FoodKind.Mince to RawMince, FoodKind.Burger to RawPatty, FoodKind.Sausage to RawSausage, FoodKind.Bacon to RawBacon, FoodKind.Salmon to RawSalmon, OwnPicture.FishFillet to FoodKind.Fish, FoodKind.Prawn to RawPrawn,
            FoodKind.Egg to WholeEgg, FoodKind.Rice to DryRice, FoodKind.Pasta to DryPasta, FoodKind.Noodles to DryNoodles, FoodKind.Oats to DryOats, FoodKind.Lentils to DryPulses, FoodKind.Beans to DryPulses,
        )

        private val cookedOtherwise: Map<FoodPicture, Map<Regex, FoodPicture>> = mapOf(
            // A flame-grilled burger still comes in its bun, so only a state of the meat itself takes it out.
            FoodKind.Burger to mapOf(Regex("^(grilled|cooked|fried|baked)( in .*)?$", RegexOption.IGNORE_CASE) to Patty),
            FoodKind.Salmon to mapOf(said("smoked") to RawSalmon),
            FoodKind.Egg to mapOf(said("fried|poached") to FoodKind.Egg, said("scrambled") to OwnPicture.ScrambledEgg, said("boiled|pickled") to OwnPicture.BoiledEgg, said("free[- ]range") to WholeEgg),
            FoodKind.Potato to mapOf(said("roast|roasted|fried") to OwnPicture.RoastPotatoes, said("baked|microwaved") to OwnPicture.JacketPotato, said("boiled|steamed|cooked") to BoiledPotatoes),
            FoodKind.Bread to mapOf(said("toasted") to OwnPicture.Toast),
            FoodKind.Beans to mapOf(said("boiled") to FoodKind.Lentils),
        )

        private fun said(words: String) = Regex("\\b($words)\\b", RegexOption.IGNORE_CASE)

        internal fun of(usual: FoodPicture, state: String): FoodPicture =
            cookedOtherwise[usual]?.entries?.firstOrNull { (words, _) -> words.containsMatchIn(state) }?.value
                ?: uncooked[usual]?.takeIf { isUncooked.containsMatchIn(state) } ?: usual
    }
}
