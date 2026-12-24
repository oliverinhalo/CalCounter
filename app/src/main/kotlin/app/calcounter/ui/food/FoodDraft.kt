package app.calcounter.ui.food

import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.domain.Amounts
import app.calcounter.domain.CookingRules
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.LabelReading
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Provenance
import app.calcounter.domain.StateKind
import java.util.UUID
import kotlinx.serialization.Serializable

enum class Basis { Per100, PerServing }

/** Fields hold the text exactly as typed, so that nothing is lost while editing. */
@Serializable
data class FoodDraft(
    val key: String? = null,
    val name: String = "",
    val brand: String = "",
    val barcode: String = "",
    val isLiquid: Boolean = false,
    val basis: Basis = Basis.Per100,
    val kcal: String = "",
    val fat: String = "",
    val saturates: String = "",
    val carbs: String = "",
    val sugar: String = "",
    val fibre: String = "",
    val protein: String = "",
    val salt: String = "",
    val servingGrams: String = "",
    val packGrams: String = "",
    val fromLabel: Boolean = false,
) {
    private val typed: Nutrients?
        get() = Nutrients(
            kcal = number(kcal) ?: return null, protein = number(protein) ?: return null,
            carbs = number(carbs) ?: return null, fat = number(fat) ?: return null,
            sugar = number(sugar), saturates = number(saturates), fibre = number(fibre), salt = number(salt),
        )

    val per100: Nutrients?
        get() = when (basis) {
            Basis.Per100 -> typed
            Basis.PerServing -> Amounts.parse(servingGrams)?.let { serving -> typed?.times(100 / serving) }
        }

    val hasDetails: Boolean get() = listOf(saturates, sugar, fibre, salt).any { it.isNotEmpty() }

    val hasSizes: Boolean get() = packGrams.isNotEmpty() || (basis == Basis.Per100 && servingGrams.isNotEmpty())

    val firstProblem: String?
        get() {
            if (name.isBlank()) return "Give it a name"
            if (basis == Basis.PerServing && Amounts.parse(servingGrams) == null) return "Enter how much a serving weighs"
            val values = per100 ?: return "Fill in energy, fat, carbs and protein"
            if (values.kcal > 905) return "Energy can't be more than 900 kcal per 100 g. Check it isn't the kJ value."
            if (values.protein + values.carbs + values.fat > 105) return "Fat, carbs and protein add up to more than 100 g"
            return null
        }

    /** May be right after all, as with alcohol or sweeteners. */
    val warning: String?
        get() {
            val values = per100 ?: return null
            if (values.energyMatchesMacros()) return null
            return "Fat, carbs and protein suggest about ${Amounts.wholeNumber(values.energyFromMacros)} kcal per 100 g, not " +
                "${Amounts.wholeNumber(values.kcal)}. Check for a misread number."
        }

    fun toFood(newId: () -> String = { UUID.randomUUID().toString() }): Food? {
        if (firstProblem != null) return null
        val serving = Amounts.parse(servingGrams)
        return CookingRules.withCookedState(
            Food(
                key = key ?: (Food.OWN + barcode.ifBlank(newId)),
                name = name.trim(), brand = brand.trim().ifEmpty { null }, barcode = barcode.ifEmpty { null }, isLiquid = isLiquid,
                states = listOf(FoodState(null, StateKind.AsEaten, per100!!, provenance = if (fromLabel) Provenance.Label else Provenance.Personal)),
                servingGrams = serving, servingLabel = null, packGrams = Amounts.parse(packGrams),
            ),
        )
    }

    companion object {
        /** Unlike an amount, a nutrient may be zero. "<0.5" on a label counts as 0.5. */
        private fun number(text: String): Double? = text.trim().removePrefix("<").replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 && it.isFinite() }

        private fun show(value: Double?) = value?.let(Amounts::format).orEmpty()

        /** Shipped lab data and photo estimates stay as they are; changing one makes a separate food of the user's own. */
        fun of(food: Food): FoodDraft {
            val n = if (food.isWeightKnown) food.defaultState.per100 else food.defaultState.per100.forGrams(food.pieces.first().grams)
            return FoodDraft(
                key = food.key.takeIf { it.startsWith(Food.OWN) || it.startsWith(FoodCatalog.PRODUCT) }, name = food.name, brand = food.brand.orEmpty(), barcode = food.barcode.orEmpty(), isLiquid = food.isLiquid,
                basis = if (food.isWeightKnown) Basis.Per100 else Basis.PerServing,
                kcal = show(n.kcal), fat = show(n.fat), saturates = show(n.saturates), carbs = show(n.carbs), sugar = show(n.sugar),
                fibre = show(n.fibre), protein = show(n.protein), salt = show(n.salt),
                servingGrams = show(food.servingGrams), packGrams = show(food.packGrams), fromLabel = food.defaultState.provenance == Provenance.Label,
            )
        }
    }

    fun filledInFrom(reading: LabelReading) = copy(
        isLiquid = reading.isLiquid || isLiquid,
        kcal = show(reading.kcal).ifEmpty { kcal }, fat = show(reading.fat).ifEmpty { fat }, saturates = show(reading.saturates).ifEmpty { saturates },
        carbs = show(reading.carbs).ifEmpty { carbs }, sugar = show(reading.sugar).ifEmpty { sugar }, fibre = show(reading.fibre).ifEmpty { fibre },
        protein = show(reading.protein).ifEmpty { protein }, salt = show(reading.salt).ifEmpty { salt },
        servingGrams = show(reading.servingGrams).ifEmpty { servingGrams }, basis = Basis.Per100, fromLabel = true,
    )
}
