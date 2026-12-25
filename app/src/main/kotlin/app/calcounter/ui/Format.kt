package app.calcounter.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import app.calcounter.data.MealOffer
import app.calcounter.data.OfferKind
import app.calcounter.data.Portion
import app.calcounter.data.QuickCalories
import app.calcounter.data.SavedMeal
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.isQuick
import app.calcounter.data.knownGrams
import app.calcounter.data.settings.EnergyUnit
import app.calcounter.domain.AdditionRole
import app.calcounter.domain.Amounts
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Measure
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Provenance
import app.calcounter.domain.SearchText
import app.calcounter.domain.StateKind
import app.calcounter.domain.WhatFits
import app.calcounter.ui.theme.LocalEnergyUnit
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

fun EnergyUnit.value(kcal: Double): Double = if (this == EnergyUnit.Kj) kcal * Nutrients.KJ_PER_KCAL else kcal

fun EnergyUnit.number(kcal: Double): String = Amounts.wholeNumber(value(kcal))

fun EnergyUnit.text(kcal: Double): String = "${number(kcal)} $label"

@Composable
@ReadOnlyComposable
fun energy(kcal: Double): String = LocalEnergyUnit.current.text(kcal)

/** For what somebody burns, which nobody knows to the calorie. */
@Composable
@ReadOnlyComposable
fun roughEnergy(kcal: Double): String = energy((kcal / 10).roundToInt() * 10.0)

private val dayAndMonth = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)
private val dayWithoutName = DateTimeFormatter.ofPattern("d MMM", Locale.UK)
private val withYear = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)

fun LocalDate.label(today: LocalDate = LocalDate.now()): String = when {
    this == today -> "Today"
    this == today.minusDays(1) -> "Yesterday"
    this == today.plusDays(1) -> "Tomorrow"
    abs(toEpochDay() - today.toEpochDay()) < 300 -> format(dayAndMonth)
    else -> format(withYear)
}

fun LocalDate.labelInSentence(today: LocalDate = LocalDate.now()): String = label(today).let { if (abs(toEpochDay() - today.toEpochDay()) <= 1) it.lowercaseFirst() else it }

fun LocalDate.labelWithoutWeekday(today: LocalDate = LocalDate.now()): String = if (abs(toEpochDay() - today.toEpochDay()) < 300) format(dayWithoutName) else label(today)

fun weightText(grams: Double, isLiquid: Boolean): String = "${Amounts.grams(grams)} ${if (isLiquid) "ml" else "g"}"

fun amountText(quantity: Double, measureId: String, measureLabel: String, knownGrams: Double?, isLiquid: Boolean): String {
    val weight = knownGrams?.let { weightText(it, isLiquid) }
    if (weight != null && (measureId == Measure.GRAMS || measureId == Measure.MILLILITRES)) return weight
    val count = countText(quantity, measureLabel)
    return if (weight == null) count else "$count ($weight)"
}

fun countText(quantity: Double, measureLabel: String): String = if (abs(quantity - 1) < 1e-6) measureLabel else "${Amounts.format(quantity)} × ${measureLabel.lowercaseFirst()}"

const val CALORIES_ONLY = "Calories only"
const val REST_GUESSED = "Protein, carbs and fat guessed"

private fun DiaryEntryEntity.whatIsKnown() = when {
    nutrients.protein + nutrients.carbs + nutrients.fat <= 0 -> CALORIES_ONLY
    QuickCalories.of(this).isRestGuessed -> REST_GUESSED
    else -> "Your own figures"
}

fun DiaryEntryEntity.amountText() = if (isQuick) whatIsKnown() else amountText(quantity, measureId, measureLabel.withoutState(stateKind), knownGrams, isLiquid)

fun Portion.amountText() = amountText(quantity, measure.id, measure.label.withoutState(state.kind), knownGrams, food.isLiquid)

/** "Sausage, raw" is a measure, but the state is shown next to every amount anyway. */
private fun String.withoutState(kind: StateKind): String = when (kind) {
    StateKind.Uncooked -> removeSuffix(", raw").removeSuffix(", dry")
    StateKind.Cooked -> removeSuffix(", cooked")
    else -> this
}

fun Portion.stateIfItMatters(): String? = state.label?.takeIf { state.kind != StateKind.AsEaten }

fun DiaryEntryEntity.cookingText(): String? {
    val cooking = cooking?.toPlan()?.cooking ?: return null
    val withoutSeasoning = cooking.additions.filter { it.role != AdditionRole.Salt && it.role != AdditionRole.Pepper }.map { "${it.name} ${it.amount}" }
    return (listOfNotNull(cooking.method?.label) + withoutSeasoning).joinToString(", ") { it.lowercaseFirst() }.replaceFirstChar { it.uppercase(Locale.UK) }.ifEmpty { null }
}

fun DiaryEntryEntity.stateIfItMatters(): String? = stateLabel?.takeIf { stateKind != StateKind.AsEaten }

@Composable
@ReadOnlyComposable
fun Food.energyText(state: FoodState = defaultState): String {
    if (comesInOwnSizes) return energyOfUsualSizeText()
    val condition = state.label?.takeIf { hasCookingChoice }?.let { " " + it.lowercaseFirst() }.orEmpty()
    return "${energy(state.per100.kcal)} per $per100$condition"
}

@Composable
@ReadOnlyComposable
private fun Food.energyOfUsualSizeText(): String {
    val usual = pieces.first()
    val energy = energy(defaultState.per100.forGrams(usual.grams).kcal)
    return if (usual.name in setOf("Portion", SavedMeal.SERVING)) "$energy per ${usual.name.lowercaseFirst()}" else "$energy, ${usual.name.lowercaseFirst()}"
}

/** How large a measure is, in energy where nobody knows its weight. */
@Composable
@ReadOnlyComposable
fun Food.sizeText(measure: Measure): String? = when {
    measure.isWeight -> null
    isWeightKnown -> weightText(measure.grams, isLiquid)
    else -> energy(defaultState.per100.forGrams(measure.grams).kcal)
}

fun Provenance.describe(): String = when (this) {
    Provenance.Measured -> "Lab measured, UK food composition tables"
    Provenance.Label -> "From the pack label"
    Provenance.Converted -> "Worked out from the label using a typical cooking yield"
    Provenance.Estimated -> "Estimated from a photo"
    Provenance.Personal -> "Your own values"
    Provenance.Menu -> "From the chain's own menu of 2024"
    Provenance.TypicalRecipe -> "Worked out from typical recipes or packs"
}

fun Provenance.inShort(): String = when (this) {
    Provenance.Measured -> "Lab measured"
    Provenance.Converted -> "Worked out from the label"
    Provenance.Menu -> "From the chain's own menu"
    Provenance.TypicalRecipe -> "Typical recipe or pack"
    else -> describe()
}

@Composable
@ReadOnlyComposable
fun Food.sourceText(state: FoodState): String {
    val source = state.provenance.describe() + if (!isFromMenu || isWeightKnown) "" else ", which doesn't say what it weighs"
    val kinds = kcalOfLightAndRichKinds ?: return source
    val inThisState = state.per100.kcal / defaultState.per100.kcal
    val lowest = LocalEnergyUnit.current.number(kinds.start * inThisState)
    val highest = energy(kinds.endInclusive * inThisState)
    return "$source. Brands and kinds have $lowest to $highest per $per100, and this counts the higher end."
}

/** Null if this pack agrees with the others. */
@Composable
@ReadOnlyComposable
fun Food.doubtText(): String? = kcalOfMostOthers?.let { "Most other packs of this say ${energy(it)} per $per100." }

private val Food.per100: String get() = if (isLiquid) "100 ml" else "100 g"

fun Food.title(): String {
    val maker = brand?.takeIf { it.isNotBlank() } ?: return name
    val first = SearchText.words(maker).firstOrNull() ?: return name
    return if (first in SearchText.words(name)) name else "$maker $name"
}

fun offerTitle(offer: MealOffer, meal: String, today: LocalDate): String = when (offer.kind) {
    OfferKind.Usual -> "Usual ${meal.lowercaseFirst()}"
    OfferKind.Leftover -> "${offer.foodNames()} from ${offer.date.labelInSentence(today)}"
    OfferKind.Earlier -> "$meal from ${offer.date.labelInSentence(today)}"
}

/** What an [offerTitle] doesn't say yet. */
fun MealOffer.detail(): String = if (kind == OfferKind.Leftover) entries.joinToString(", ") { it.amountText() } else foodNames()

fun MealOffer.foodNames(): String = entries.foodNames()

fun List<DiaryEntryEntity>.foodNames(): String = joinToString(", ") { it.name.shortName() }.replaceFirstChar { it.uppercase(Locale.UK) }

/** After the foods that say most about it, in the order they were added: "Chicken breast, white rice and broccoli". */
fun nameForMealOf(kcalByFood: List<Pair<String, Double>>): String {
    val main = kcalByFood.filter { (name, _) -> WhatFits.isEatenByItself(name) }.ifEmpty { kcalByFood }.sortedByDescending { (_, kcal) -> kcal }.distinctBy { (name, _) -> name }.take(3)
    return kcalByFood.filter { it in main }.map { (name, _) -> name.shortName() }.distinct().inWords().replaceFirstChar { it.uppercase(Locale.UK) }
}

fun String.shortName() = substringBefore(',').lowercaseFirst()

/** For the middle of a sentence. "McNugget" and "BBQ" stay as they are. */
fun String.lowercaseFirst() = if (substringBefore(' ').drop(1).any { it.isUpperCase() }) this else replaceFirstChar { it.lowercase(Locale.UK) }

fun LocalDate.startOfWeek(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

fun List<String>.inWords(): String = if (size < 2) firstOrNull().orEmpty() else "${dropLast(1).joinToString(", ")} and ${last()}"

fun foods(count: Int): String = if (count == 1) "1 food" else "$count foods"
