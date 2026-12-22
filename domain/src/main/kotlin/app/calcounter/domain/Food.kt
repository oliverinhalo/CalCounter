package app.calcounter.domain

enum class StateKind { AsEaten, Uncooked, Cooked }

/** Where a set of nutrition values came from. Shown to the user so an estimate is never mistaken for a fact. */
enum class Provenance {
    /** Laboratory analysis published in the UK composition tables. */
    Measured,

    /** Printed on the pack. */
    Label,

    /** Calculated from another state of the same food using a typical cooking yield. */
    Converted,

    /** Estimated from a photo. */
    Estimated,

    /** Typed in by the user, or added up from their own ingredients. */
    Personal,
}

/**
 * One condition in which a food can be weighed, with values per 100 g in that condition.
 *
 * @property label how the state reads in the UI ("Dry", "Grilled"); null when the food has no cooking question.
 * @property yieldFactor grams in this state produced by one gram of the uncooked state, when known.
 */
data class FoodState(
    val label: String?,
    val kind: StateKind,
    val per100: Nutrients,
    val yieldFactor: Double? = null,
    val provenance: Provenance = Provenance.Measured,
)

/** A countable portion with a known typical weight, such as "Medium egg". */
data class Piece(val name: String, val grams: Double)

data class Food(
    /** Stable identity: `cofid:<slug>`, `off:<barcode>`, `own:<uuid>` or `meal:<id>`. */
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
    /** Energy per 100 g of a light and a rich kind of this food, when its brands and varieties differ. */
    val kindsKcal: ClosedFloatingPointRange<Double>? = null,
) {
    init {
        require(states.isNotEmpty()) { "A food needs at least one state" }
    }

    val defaultState: FoodState get() = states.first()

    /** True when the user has to say which state they weighed. */
    val hasCookingChoice: Boolean
        get() = states.any { it.kind == StateKind.Uncooked } && states.any { it.kind == StateKind.Cooked }

    fun state(label: String?): FoodState = states.firstOrNull { it.label == label } ?: defaultState

    /** This food with the energy of its richer kinds: nobody says which apple they had, and guessing low hides calories. */
    fun asHighKind(kinds: ClosedFloatingPointRange<Double>): Food {
        val richer = kinds.endInclusive / defaultState.per100.kcal
        return copy(states = states.map { it.copy(per100 = it.per100 * richer) }, kindsKcal = kinds)
    }

    /** What [grams] of this food in state [from] would weigh in state [to], or null if the yield isn't known. */
    fun convertGrams(grams: Double, from: FoodState, to: FoodState): Double? {
        val fromYield = from.yieldFactor ?: return null
        val toYield = to.yieldFactor ?: return null
        return grams / fromYield * toYield
    }
}
