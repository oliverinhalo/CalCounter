package app.calcounter.voice

import app.calcounter.data.ReadItem
import app.calcounter.data.settings.EnergyUnit
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.Tracker
import app.calcounter.domain.Amounts
import app.calcounter.domain.Exercise
import app.calcounter.ui.add.ReadMeal
import app.calcounter.ui.add.kcal
import app.calcounter.ui.amountText
import app.calcounter.ui.inWords
import app.calcounter.ui.labelInSentence
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.offerTitle
import app.calcounter.ui.shortName
import app.calcounter.ui.text
import app.calcounter.ui.weightText
import java.time.LocalDate
import kotlin.math.abs

private const val MOST_NAMES_TO_LISTEN_TO = 4

private fun names(foods: List<String>) = if (foods.size <= MOST_NAMES_TO_LISTEN_TO) foods.map { it.shortName() }.inWords() else "${foods.size} foods"

private fun Settings.left(kcal: Double, day: LocalDate) = "${energyUnit.text(abs(kcal))} ${if (kcal < 0) "over" else "left"} for ${day.labelInSentence()}"

internal fun LocalDate.afterCommaUnlessToday(): String = if (this == LocalDate.now()) "" else ", ${labelInSentence()}"

fun Change.asWords(settings: Settings): String = when (this) {
    is Change.Water -> "${Amounts.wholeNumber(ml.toDouble())} ml of water"
    is Change.Weight -> settings.weightUnit.text(kg)
    is Change.Workout -> {
        val name = kind.inSentence
        when {
            distance != null -> "${distance.said} of $name"
            minutes == null -> name
            kind == Exercise.Other -> "$minutes minute $name"
            else -> "$minutes ${if (minutes == 1) "minute" else "minutes"} of $name"
        }
    }
    is Change.Meal -> offerTitle(offer, meal.name, day).lowercaseFirst()
}

fun Change.buttonText(settings: Settings): String = when (this) {
    is Change.Water -> "Add ${asWords(settings)}"
    is Change.Weight -> "Save ${asWords(settings)}"
    is Change.Workout -> "Add ${asWords(settings)}, ${settings.energyUnit.text(kcal)}"
    is Change.Meal -> "Add ${asWords(settings)}, ${settings.energyUnit.text(offer.kcal)}"
}

fun Change.worthKnowingFirst(settings: Settings): String? = when (this) {
    is Change.Water, is Change.Workout -> null
    is Change.Weight -> lastKnown?.let { "It was ${settings.weightUnit.text(it.kg)} ${onDay(it.date)}." }
    is Change.Meal -> names(offer.entries.map { it.name }).replaceFirstChar { it.uppercase() } + "." + if (mealHasFood) " There's something in ${meal.name.lowercaseFirst()} already." else ""
}

private fun onDay(date: Long) = LocalDate.ofEpochDay(date).labelInSentence().let { if (it.first().isUpperCase()) "on $it" else it }

fun Logged.title(settings: Settings): String = when (this) {
    is LoggedFood -> "Added to ${meal.name.lowercaseFirst()}"
    is LoggedChange -> "${if (change is Change.Weight) "Logged" else "Added"} ${change.asWords(settings)}"
} + day.afterCommaUnlessToday()

fun Logged.result(settings: Settings): String = when (this) {
    is LoggedFood -> listOfNotNull("${settings.energyUnit.text(kcal)} added".takeIf { entries.size > 1 }, settings.left(kcalLeft, day)).joinToString(", ")
    is LoggedChange -> when (val change = change) {
        is Change.Water -> "${water(bodyAfterwards.waterMl, settings)} ${day.labelInSentence()}"
        is Change.Weight -> change.lastKnown?.let { before ->
            val more = change.kg - before.kg
            when {
                before.date == day.toEpochDay() -> "Instead of ${settings.weightUnit.text(before.kg)}"
                abs(more) < 0.05 -> "The same as ${onDay(before.date)}"
                else -> "${settings.weightUnit.changeWithoutSign(more)} ${if (more > 0) "more" else "less"} than ${onDay(before.date)}"
            }
        }.orEmpty()
        is Change.Workout -> listOfNotNull("${settings.energyUnit.text(change.kcal)} burned" + if (change.minutes == null) " in about ${change.likelyMinutes} ${if (change.likelyMinutes == 1) "minute" else "minutes"}" else "", settings.left(kcalLeft, day).takeIf { settings.exerciseCounts }).joinToString(", ")
        is Change.Meal -> ""
    }
}

private fun water(ml: Int, settings: Settings) = "${Amounts.wholeNumber(ml.toDouble())} of ${Amounts.wholeNumber(settings.waterGoalMl.toDouble())} ml"

fun DaySoFar.title(settings: Settings): String = settings.left(kcalLeft, day)

fun DaySoFar.result(settings: Settings): String = listOfNotNull(
    "${settings.energyUnit.text(eaten.kcal)} eaten", "${Amounts.wholeNumber(eaten.protein)} of ${settings.goalsOn(day).protein} g protein",
    "${water(waterMl, settings)} water".takeIf { Tracker.Water in settings.trackers && waterMl > 0 },
).joinToString(", ")

fun Logged?.takenBack(settings: Settings): String = when (this) {
    null -> "Nothing to take back"
    is LoggedFood -> "Took ${names(entries.map { it.name })} out again"
    is LoggedChange -> "Took ${change.asWords(settings)} out again"
}

fun NotThere.title(): String = when (this) {
    is NothingToRepeat -> "No ${meal.name.lowercaseFirst()} to repeat"
    is NothingToRemove -> "No ${foods.inWords()} to take out"
}

fun NotThere.reason(): String = when (this) {
    is NothingToRepeat -> if (from != null) "Nothing was logged for it ${onDay(from.toEpochDay())}." else "What's usual shows after you've had the same a few times."
    is NothingToRemove -> "${if (foods.size == 1) "It isn't" else "They aren't all"} in the diary ${onDay(day.toEpochDay())}."
}

private val ReadMeal.protein: Double get() = known.sumOf { it.nutrients?.protein ?: 0.0 }

fun ReadMeal.energyAndProtein(settings: Settings): String = "${settings.energyUnit.text(kcal)}, ${Amounts.wholeNumber(protein)} g protein"

private fun ReadMeal.spoken(settings: Settings): String {
    val only = (known.singleOrNull() as? ReadItem.Found)?.portion
    val howMuch = only?.run { knownGrams?.let { weightText(it, food.isLiquid) } ?: amountText() }
    val what = if (only != null) "${only.food.name.shortName()}, $howMuch" else names(known.map { it.name })
    return "${what.replaceFirstChar { it.uppercase() }}: ${energyAndProtein(settings)}.".forSpeech()
}

private val ReadItem.name: String get() = when (this) {
    is ReadItem.Found -> portion.food.name
    is ReadItem.Calories -> name
    is ReadItem.Unknown -> said.name
}

fun ReadItem.asLine(unit: EnergyUnit): String? = when (this) {
    is ReadItem.Found -> "${portion.food.name}, ${portion.amountText()}, ${unit.text(kcal)}"
    is ReadItem.Calories -> "$name, ${unit.text(kcal)}"
    is ReadItem.Unknown -> null
}

fun VoiceState.spokenOrNull(settings: Settings): String? = when (this) {
    is VoiceState.Added -> logged.spoken(settings)
    is VoiceState.SoFar -> day.spoken(settings)
    is VoiceState.TookBack -> "${logged.takenBack(settings)}.".forSpeech()
    is VoiceState.Checking -> if (onlyAsksWhatIsInIt) draft.meal.spoken(settings) else null
    else -> null
}

fun Logged.spoken(settings: Settings): String {
    val title = if (this is LoggedFood) "Added ${names(entries.map { it.name })} to ${meal.name.lowercaseFirst()}${day.afterCommaUnlessToday()}" else title(settings)
    return listOf(title, result(settings)).filter { it.isNotEmpty() }.joinToString(" ") { "$it." }.forSpeech()
}

fun DaySoFar.spoken(settings: Settings): String = "${title(settings)}. ${result(settings)}.".forSpeech()

private val spokenUnits = listOf(
    Regex("(?<=\\d )kcal\\b") to "calories", Regex("(?<=\\d )kJ\\b") to "kilojoules", Regex("(?<=\\d )ml\\b") to "millilitres", Regex("(?<=\\d )kg\\b") to "kilos", Regex("(?<=\\d )g\\b") to "grams of",
    Regex("(?<=\\d )st\\b") to "stone", Regex("(?<=\\d )lb\\b") to "pounds", Regex("grams of(?=[:.,)])") to "grams", Regex("\\b1 (gram|kilo|pound|calorie)s\\b") to "1 $1", Regex(" × ") to " ",
)

/** Not every voice knows how to say units. */
internal fun String.forSpeech(): String = spokenUnits.fold(this) { text, (unit, word) -> unit.replace(text, word) }
