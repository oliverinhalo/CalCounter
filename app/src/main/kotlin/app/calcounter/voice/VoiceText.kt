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
import app.calcounter.ui.labelInside
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.offerTitle
import app.calcounter.ui.shortName
import app.calcounter.ui.text
import java.time.LocalDate
import kotlin.math.abs

/** More names than this are quicker to read than to listen to. */
private const val MOST_NAMES = 4

private fun names(foods: List<String>) = if (foods.size <= MOST_NAMES) foods.map { it.shortName() }.inWords() else "${foods.size} foods"

private fun Settings.left(kcal: Double, day: LocalDate) = "${energyUnit.text(abs(kcal))} ${if (kcal < 0) "over" else "left"} for ${day.labelInside()}"

/** ", yesterday", or nothing for today. */
internal fun LocalDate.unlessToday(): String = if (this == LocalDate.now()) "" else ", ${labelInside()}"

/** "500 ml of water", "78.4 kg", "30 minutes of running", "usual breakfast". */
fun Change.what(settings: Settings): String = when (this) {
    is Change.Water -> "${Amounts.wholeNumber(ml.toDouble())} ml of water"
    is Change.Weight -> settings.weightUnit.text(kg)
    is Change.Workout -> {
        val name = if (kind == Exercise.Hiit) kind.label else kind.label.lowercase()
        when {
            minutes == null -> name
            kind == Exercise.Other -> "$minutes minute $name"
            else -> "$minutes ${if (minutes == 1) "minute" else "minutes"} of $name"
        }
    }
    is Change.Meal -> offerTitle(offer, meal.name, day).lowercaseFirst()
}

/** What to do with it, on a button. */
fun Change.action(settings: Settings): String = when (this) {
    is Change.Water -> "Add ${what(settings)}"
    is Change.Weight -> "Save ${what(settings)}"
    is Change.Workout -> "Add ${what(settings)}, ${settings.energyUnit.text(kcal)}"
    is Change.Meal -> "Add ${what(settings)}, ${settings.energyUnit.text(offer.kcal)}"
}

/** What there is to know before saying yes. */
fun Change.context(settings: Settings): String? = when (this) {
    is Change.Water, is Change.Workout -> null
    is Change.Weight -> before?.let { "It was ${settings.weightUnit.text(it.kg)} ${then(it.date)}." }
    is Change.Meal -> names(offer.entries.map { it.name }).replaceFirstChar { it.uppercase() } + "." + if (isMore) " There's something in ${meal.name.lowercaseFirst()} already." else ""
}

/** "yesterday", "on Sat 19 Dec" */
private fun then(date: Long) = LocalDate.ofEpochDay(date).labelInside().let { if (it.first().isUpperCase()) "on $it" else it }

fun Logged.title(settings: Settings): String = when (this) {
    is LoggedWords -> "Added to ${meal.name.lowercaseFirst()}"
    is LoggedChange -> "${if (change is Change.Weight) "Logged" else "Added"} ${change.what(settings)}"
} + day.unlessToday()

/** What it comes to. */
fun Logged.result(settings: Settings): String = when (this) {
    is LoggedWords -> listOfNotNull("${settings.energyUnit.text(kcal)} added".takeIf { entries.size > 1 }, settings.left(left, day)).joinToString(", ")
    is LoggedChange -> when (val change = change) {
        is Change.Water -> "${water(body.waterMl, settings)} ${day.labelInside()}"
        is Change.Weight -> change.before?.let { before ->
            val more = change.kg - before.kg
            when {
                before.date == day.toEpochDay() -> "Instead of ${settings.weightUnit.text(before.kg)}"
                abs(more) < 0.05 -> "The same as ${then(before.date)}"
                else -> "${settings.weightUnit.change(more)} ${if (more > 0) "more" else "less"} than ${then(before.date)}"
            }
        }.orEmpty()
        is Change.Workout -> listOfNotNull("${settings.energyUnit.text(change.kcal)} burned", settings.left(left, day).takeIf { settings.exerciseCounts }).joinToString(", ")
        is Change.Meal -> ""
    }
}

private fun water(ml: Int, settings: Settings) = "${Amounts.wholeNumber(ml.toDouble())} of ${Amounts.wholeNumber(settings.waterGoalMl.toDouble())} ml"

fun DaySoFar.title(settings: Settings): String = settings.left(left, day)

fun DaySoFar.result(settings: Settings): String = listOfNotNull(
    "${settings.energyUnit.text(eaten.kcal)} eaten", "${Amounts.wholeNumber(eaten.protein)} of ${settings.goalsOn(day).protein} g protein",
    "${water(waterMl, settings)} water".takeIf { Tracker.Water in settings.trackers && waterMl > 0 },
).joinToString(", ")

/** "Took 500 ml of water out again" */
fun Logged?.takenBack(settings: Settings): String = when (this) {
    null -> "Nothing to take back"
    is LoggedWords -> "Took ${names(entries.map { it.name })} out again"
    is LoggedChange -> "Took ${change.what(settings)} out again"
}

fun NothingToRepeat.title(): String = "No ${meal.name.lowercaseFirst()} to repeat"

fun NothingToRepeat.reason(): String =
    if (from != null) "Nothing was logged for it ${then(from.toEpochDay())}." else "What's usual shows after you've had the same a few times."

private val ReadMeal.protein: Double get() = known.sumOf { (it as? ReadItem.Found)?.portion?.nutrients?.protein ?: 0.0 }

/** What foods that were only asked about come to: "105 kcal, 1 g protein". */
fun ReadMeal.total(settings: Settings): String = "${settings.energyUnit.text(kcal)}, ${Amounts.wholeNumber(protein)} g protein"

/** "Banana, 118 grams: 105 calories, 1 gram of protein." */
private fun ReadMeal.inWords(settings: Settings): String {
    val only = (known.singleOrNull() as? ReadItem.Found)?.portion
    val what = if (only != null) "${only.food.name.shortName()}, ${Amounts.grams(only.grams)} ${if (only.food.isLiquid) "ml" else "g"}" else names(known.map { it.name })
    return "${what.replaceFirstChar { it.uppercase() }}: ${total(settings)}.".forSpeech()
}

private val ReadItem.name: String get() = when (this) {
    is ReadItem.Found -> portion.food.name
    is ReadItem.Calories -> name
    is ReadItem.Unknown -> said.name
}

/** "Banana, 1 × medium (118 g), 105 kcal" */
fun ReadItem.inWords(unit: EnergyUnit): String? = when (this) {
    is ReadItem.Found -> "${portion.food.name}, ${portion.amountText()}, ${unit.text(kcal)}"
    is ReadItem.Calories -> "$name, ${unit.text(kcal)}"
    is ReadItem.Unknown -> null
}

/** What to say out loud. Null while it's the user's turn. */
fun VoiceState.reply(settings: Settings): String? = when (this) {
    is VoiceState.Added -> logged.inWords(settings)
    is VoiceState.SoFar -> day.inWords(settings)
    is VoiceState.TookBack -> "${logged.takenBack(settings)}.".forSpeech()
    is VoiceState.Checking -> if (isQuestion) draft.meal.inWords(settings) else null
    else -> null
}

/** "Added sirloin steak and oven chips to dinner. 840 calories added, 510 calories left for today." */
fun Logged.inWords(settings: Settings): String {
    val title = if (this is LoggedWords) "Added ${names(entries.map { it.name })} to ${meal.name.lowercaseFirst()}${day.unlessToday()}" else title(settings)
    return listOf(title, result(settings)).filter { it.isNotEmpty() }.joinToString(" ") { "$it." }.forSpeech()
}

fun DaySoFar.inWords(settings: Settings): String = "${title(settings)}. ${result(settings)}.".forSpeech()

private val spokenUnits = listOf(
    Regex("(?<=\\d )kcal\\b") to "calories", Regex("(?<=\\d )kJ\\b") to "kilojoules", Regex("(?<=\\d )ml\\b") to "millilitres", Regex("(?<=\\d )kg\\b") to "kilos", Regex("(?<=\\d )g\\b") to "grams of",
    Regex("(?<=\\d )st\\b") to "stone", Regex("(?<=\\d )lb\\b") to "pounds", Regex("grams of(?=[:.,)])") to "grams", Regex("\\b1 (gram|kilo|pound|calorie)s\\b") to "1 $1",
)

/** Units in full, because not every voice knows how to say them. */
internal fun String.forSpeech(): String = spokenUnits.fold(this) { text, (unit, word) -> unit.replace(text, word) }
