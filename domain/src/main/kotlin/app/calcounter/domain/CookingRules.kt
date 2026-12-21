package app.calcounter.domain

/**
 * Works out whether a packaged food is sold uncooked and, if so, adds a cooked state.
 *
 * Packets of pasta, rice and raw meat print values for the food as sold. People often weigh it after cooking, which
 * is the biggest single source of error in calorie tracking. The yields are typical values derived from the water and
 * protein content of the raw and cooked rows in the UK composition tables, and the added state is marked
 * [Provenance.Converted].
 */
object CookingRules {
    private class Rule(
        val name: Regex,
        val uncookedLabel: String,
        val cookedLabel: String,
        val yieldFactor: Double,
        val applies: (Nutrients) -> Boolean,
    )

    private val alreadyCooked = Regex(
        "\\b(cooked|ready|microwave|pouch|smoked|roast(ed)?|sauce|soup|salad|sandwich|wrap|kit|meal|canned|tinned|" +
            "in brine|in oil|in water|spring water|slices?|wafer|ham|pate|paste|jerky|biltong|cured|crisps?|cake|cakes|" +
            "pudding|flour|bread|crackers?|snacks?|milk|drink|krispies|puffed|pops|bake|pie|curry|stew|flavou?red?|" +
            "vinegar|noodle pot|instant)\\b",
    )

    private val rules = listOf(
        Rule(Regex("\\b(rice|basmati|arborio|jasmine)\\b"), "Dry", "Boiled", 2.8) { it.kcal in 310.0..390.0 },
        Rule(Regex("\\bnoodles?\\b"), "Dry", "Boiled", 2.3) { it.kcal in 310.0..390.0 },
        Rule(
            Regex(
                "\\b(pasta|spaghetti|penne|fusilli|macaroni|linguine|tagliatelle|rigatoni|farfalle|conchiglie|" +
                    "orzo|lasagne sheets|fettuccine|bucatini|orecchiette)\\b",
            ),
            "Dry", "Boiled", 2.1,
        ) { it.kcal in 310.0..390.0 },
        Rule(
            Regex("\\b(fresh (egg )?(pasta|spaghetti|penne|fusilli|linguine|tagliatelle))\\b"),
            "Uncooked", "Boiled", 1.8,
        ) { it.kcal in 240.0..310.0 },
        Rule(Regex("\\b(cous ?cous)\\b"), "Dry", "Cooked", 2.1) { it.kcal in 310.0..390.0 },
        Rule(Regex("\\b(quinoa|bulg[ha]?ur( wheat)?|bulgar( wheat)?)\\b"), "Dry", "Boiled", 2.7) {
            it.kcal in 300.0..390.0
        },
        Rule(Regex("\\b(lentils?|split peas|chick ?peas|kidney beans|black beans|butter beans)\\b"), "Dry", "Boiled", 2.6) {
            it.kcal in 250.0..390.0
        },
        Rule(Regex("\\b(chicken|turkey)\\b.*\\b(breasts?|fillets?|steaks?|mince|thighs?|diced)\\b"), "Raw", "Cooked", 0.76, ::isPlainMeat),
        Rule(Regex("\\b(beef|steak|lamb|pork|venison)\\b.*\\bmince\\b|\\bmince\\b.*\\b(beef|lamb|pork)\\b"), "Raw", "Cooked", 0.78, ::isPlainMeat),
        Rule(Regex("\\b(rump|sirloin|fillet|ribeye|rib eye|frying|flat iron|minute)\\b.*\\bsteaks?\\b"), "Raw", "Grilled", 0.75, ::isPlainMeat),
        Rule(Regex("\\b(pork|lamb)\\b.*\\b(chops?|steaks?|loin|medallions?)\\b"), "Raw", "Grilled", 0.72, ::isPlainMeat),
        Rule(Regex("\\bbacon\\b"), "Raw", "Grilled", 0.68) { it.protein in 12.0..21.5 },
        Rule(Regex("\\b(sausages?|chipolatas?)\\b"), "Raw", "Grilled", 0.82) { it.protein in 8.0..19.0 && it.carbs < 15 },
        Rule(Regex("\\b(beef|steak|quarter pounder)\\b.*\\bburgers?\\b"), "Raw", "Grilled", 0.75) { it.protein in 12.0..22.0 },
        Rule(Regex("\\b(salmon|cod|haddock|sea ?bass|tuna steaks?|basa|pollock|trout)\\b"), "Raw", "Cooked", 0.83, ::isPlainMeat),
    )

    private fun isPlainMeat(n: Nutrients) = n.carbs < 3 && n.protein in 13.0..25.5

    fun withCookedState(food: Food): Food {
        val only = food.states.singleOrNull() ?: return food
        if (only.kind != StateKind.AsEaten || only.provenance != Provenance.Label) return food
        val text = food.name.lowercase()
        if (alreadyCooked.containsMatchIn(text)) return food
        val rule = rules.firstOrNull { it.name.containsMatchIn(text) && it.applies(only.per100) } ?: return food
        return food.copy(
            states = listOf(
                only.copy(label = rule.uncookedLabel, kind = StateKind.Uncooked, yieldFactor = 1.0),
                FoodState(
                    label = rule.cookedLabel,
                    kind = StateKind.Cooked,
                    per100 = only.per100 * (1 / rule.yieldFactor),
                    yieldFactor = rule.yieldFactor,
                    provenance = Provenance.Converted,
                ),
            ),
        )
    }
}
