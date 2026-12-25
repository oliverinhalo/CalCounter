package app.calcounter.domain

enum class StateKind {
    AsEaten, Uncooked, Cooked, WithMilk;

    companion object {
        /** For a food that is gone, of which only the [label] is left. */
        fun ofLabel(label: String?): StateKind = when (label) {
            null -> AsEaten
            "Raw", "Dry" -> Uncooked
            else -> Cooked
        }
    }
}

/** Shown to the user, so an estimate is never mistaken for a fact. */
enum class Provenance { Measured, Label, Converted, Estimated, Personal, Menu, TypicalRecipe }

/** A condition such as "Dry" or "Grilled" that a food is weighed in. One gram of it uncooked becomes [yieldFactor] grams. */
data class FoodState(
    val label: String?,
    val kind: StateKind,
    val per100: Nutrients,
    val yieldFactor: Double? = null,
    val provenance: Provenance = Provenance.Measured,
)

data class Piece(val name: String, val grams: Double)

/** Many packs name a serving of 100 g only because their nutrition is per 100 g. */
internal const val MANUFACTURERS_DEFAULT = 100.0
internal const val MOST_KCAL_AT_ONCE = 900.0

/**
 * @property isWeightKnown false for much of what restaurants sell. Then the grams of its [pieces] only tell their sizes apart.
 * @property kcalOfMostOthers what 100 g have on most packs with this brand and name, if this one says something else.
 */
data class Food(
    /** `cofid:<slug>`, `off:<barcode>`, `menu:<slug>`, `own:<uuid>` or `meal:<id>`. */
    val key: String,
    val name: String,
    val brand: String? = null,
    val barcode: String? = null,
    val category: String = "X",
    val isLiquid: Boolean = false,
    val states: List<FoodState>,
    val pieces: List<Piece> = emptyList(),
    val servingGrams: Double? = null,
    val servingLabel: String? = null,
    val packGrams: Double? = null,
    val kcalOfLightAndRichKinds: ClosedFloatingPointRange<Double>? = null,
    val isWeightKnown: Boolean = true,
    val kcalOfMostOthers: Double? = null,
) {
    init {
        require(states.isNotEmpty()) { "A food needs at least one state" }
    }

    val defaultState: FoodState get() = states.first()

    val isFromMenu: Boolean get() = key.startsWith(MENU)

    /** A typical slice or bowl says nothing about these. */
    val comesInOwnSizes: Boolean get() = isFromMenu || !isWeightKnown

    val hasCookingChoice: Boolean
        get() = states.any { it.kind == StateKind.Uncooked } && states.any { it.kind == StateKind.Cooked }

    /** Whoever weighs meat raw still opens a tin of beans. */
    fun usualState(preferred: StateKind): FoodState =
        states.takeIf { hasCookingChoice && defaultState.kind != StateKind.AsEaten }?.firstOrNull { it.kind == preferred } ?: defaultState

    fun state(label: String?): FoodState = states.firstOrNull { it.label == label } ?: defaultState

    /** Nobody says which apple they had, and guessing low hides calories. */
    fun withEnergyOfRichKinds(kcalOfLightAndRich: ClosedFloatingPointRange<Double>): Food {
        val kcal = defaultState.per100.kcal
        if (kcal <= 0) return this
        val richer = kcalOfLightAndRich.endInclusive / kcal
        return copy(states = states.map { it.copy(per100 = it.per100 * richer) }, kcalOfLightAndRichKinds = kcalOfLightAndRich)
    }

    fun convertGrams(grams: Double, from: FoodState, to: FoodState): Double? {
        val fromYield = from.yieldFactor ?: return null
        val toYield = to.yieldFactor ?: return null
        return grams / fromYield * toYield
    }

    companion object {
        const val MENU = "menu:"
        const val OWN = "own:"
    }
}
