package app.calcounter.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import app.calcounter.data.MealOffer
import app.calcounter.data.Portion
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.isQuick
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
import app.calcounter.ui.theme.LocalEnergyUnit
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs

fun EnergyUnit.value(kcal: Double): Double = if (this == EnergyUnit.Kj) kcal * Nutrients.KJ_PER_KCAL else kcal

fun EnergyUnit.number(kcal: Double): String = Amounts.wholeNumber(value(kcal))

fun EnergyUnit.text(kcal: Double): String = "${number(kcal)} $label"

@Composable
@ReadOnlyComposable
fun energy(kcal: Double): String = LocalEnergyUnit.current.text(kcal)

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

/** [label] for the middle of a sentence: "today", "yesterday", "Sat 19 Dec". */
fun LocalDate.labelInside(today: LocalDate = LocalDate.now()): String = label(today).let { if (abs(toEpochDay() - today.toEpochDay()) <= 1) it.lowercaseFirst() else it }

/** "27 Jan", or with the year when it is far off. For dates that are only roughly known. */
fun LocalDate.aboutThen(today: LocalDate = LocalDate.now()): String = if (abs(toEpochDay() - today.toEpochDay()) < 300) format(dayWithoutName) else label(today)

/** "150 g", "330 ml", "2 × Medium egg (116 g)", "½ × Large spoon (≈ 22 g)". */
fun amountText(quantity: Double, measureId: String, measureLabel: String, grams: Double, isLiquid: Boolean): String {
    val unit = if (isLiquid) "ml" else "g"
    if (measureId == Measure.GRAMS || measureId == Measure.MILLILITRES) return "${Amounts.grams(grams)} $unit"
    val count = if (abs(quantity - 1) < 1e-6) measureLabel else "${Amounts.format(quantity)} × ${measureLabel.lowercaseFirst()}"
    return "$count (${Amounts.grams(grams)} $unit)"
}

fun DiaryEntryEntity.amountText() = if (isQuick) "Calories only" else amountText(quantity, measureId, measureLabel, grams, isLiquid)

fun Portion.amountText() = amountText(quantity, measure.id, measure.label, grams, food.isLiquid)

/** The state worth showing beside a portion's weight; null when nobody could confuse it. */
fun Portion.stateTag(): String? = state.label?.takeIf { state.kind != StateKind.AsEaten }

/** "Stainless steel pan, olive oil 6 g, butter 15 g". Salt and pepper go without saying. */
fun DiaryEntryEntity.cookingText(): String? {
    val cooking = cooking?.toPlan()?.cooking ?: return null
    val added = cooking.additions.filter { it.role != AdditionRole.Salt && it.role != AdditionRole.Pepper }.map { "${it.name} ${Amounts.format(it.grams)} g" }
    return (listOfNotNull(cooking.method?.label) + added).joinToString(", ") { it.lowercaseFirst() }.replaceFirstChar { it.uppercase(Locale.UK) }.ifEmpty { null }
}

/** The state worth showing beside a weight; null when nobody could confuse it. */
fun DiaryEntryEntity.stateTag(): String? = stateLabel?.takeIf { stateKind != StateKind.AsEaten }

/** "115 kcal per 100 g raw". */
@Composable
@ReadOnlyComposable
fun Food.per100Text(state: FoodState = defaultState): String {
    val basis = if (isLiquid) "100 ml" else "100 g"
    val condition = state.label?.takeIf { hasCookingChoice }?.let { " " + it.lowercaseFirst() }.orEmpty()
    return "${energy(state.per100.kcal)} per $basis$condition"
}

fun Provenance.describe(): String = when (this) {
    Provenance.Measured -> "Lab measured, UK food composition tables"
    Provenance.Label -> "From the pack label"
    Provenance.Converted -> "Worked out from the label using a typical cooking yield"
    Provenance.Estimated -> "Estimated from a photo"
    Provenance.Personal -> "Your own values"
}

/** Where the values come from, and which of its brands and kinds they stand for. */
@Composable
@ReadOnlyComposable
fun Food.source(state: FoodState): String {
    val source = state.provenance.describe()
    val kinds = kindsKcal ?: return source
    val inThisState = state.per100.kcal / defaultState.per100.kcal
    val lowest = LocalEnergyUnit.current.number(kinds.start * inThisState)
    val highest = energy(kinds.endInclusive * inThisState)
    return "$source. Brands and kinds have $lowest to $highest per ${if (isLiquid) "100 ml" else "100 g"}, and this counts the higher end."
}

fun Food.title(): String {
    val maker = brand?.takeIf { it.isNotBlank() } ?: return name
    val first = SearchText.words(maker).firstOrNull() ?: return name
    return if (first in SearchText.words(name)) name else "$maker $name"
}

/** "Usual breakfast", or "Breakfast from yesterday". */
fun offerTitle(offer: MealOffer, meal: String, today: LocalDate): String =
    if (offer.isUsual) "Usual ${meal.lowercaseFirst()}" else "$meal from ${offer.date.labelInside(today)}"

/** "Porridge, banana, coffee" */
fun MealOffer.foodNames(): String = entries.joinToString(", ") { it.name.shortName() }.replaceFirstChar { it.uppercase(Locale.UK) }

/** "chicken breast" for "Chicken breast, skinless": enough to say which food is meant in a title. */
fun String.shortName() = substringBefore(',').lowercaseFirst()

fun String.lowercaseFirst() = replaceFirstChar { it.lowercase(Locale.UK) }

fun LocalDate.startOfWeek(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** "lunch", "lunch and dinner", "lunch, snacks and dinner". */
fun List<String>.inWords(): String = if (size < 2) firstOrNull().orEmpty() else "${dropLast(1).joinToString(", ")} and ${last()}"

/** "1 food", "3 foods". */
fun foods(count: Int): String = if (count == 1) "1 food" else "$count foods"
