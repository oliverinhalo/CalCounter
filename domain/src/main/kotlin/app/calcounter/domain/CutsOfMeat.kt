package app.calcounter.domain

/** "Roast lamb shank" is one food, although "roast lamb" is a food too. */
object CutsOfMeat {
    private val animals = setOf("chicken", "turkey", "duck", "beef", "lamb", "pork", "gammon", "venison")
    private val cuts = setOf("breast", "thigh", "leg", "wing", "drumstick", "fillet", "steak", "chop", "cutlet", "shank", "shoulder", "belly", "loin", "neck", "joint", "mince", "rib", "nugget", "skewer", "liver")

    fun isCutOf(animal: String, cut: String): Boolean = animal in animals && FoodRanker.singular(cut) in cuts
}
