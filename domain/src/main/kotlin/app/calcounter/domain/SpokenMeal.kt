package app.calcounter.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * What to log and where, out of one spoken sentence such as "add two eggs on toast to yesterday's breakfast".
 *
 * @property foods what is left when the command, the meal and the day are taken out, for [MealText].
 * @property meal one of the meals that were asked for by name, or [BREAKFAST], [LUNCH], [DINNER] or [SNACK]. Null when none was said.
 * @property day null when none was said.
 */
data class SpokenMeal(val foods: String, val meal: String? = null, val day: LocalDate? = null) {
    companion object {
        const val BREAKFAST = "breakfast"
        const val LUNCH = "lunch"
        const val DINNER = "dinner"
        const val SNACK = "snack"

        private class Phrase(words: String, val meal: String? = null, val day: (LocalDate) -> LocalDate = { it }) {
            val pattern = Regex("(?<=^|[ ,])(?:$words)(?=$|[ ,.!?])")
        }

        private const val END = "(?:[ ,:]+|$)"

        /** Phone assistants hear "cal add" in many ways, and some pass their own name on. */
        private val command = Regex(
            "^(?:(?:hey|hi|ok|okay)[ ,]+)?(?:(?:google|bixby|gemini)[ ,]+)?" +
                "(?:(?:please|can you|could you|open|use|ask|tell)[ ,]+)*" +
                "(?:(?:(?:cal|call|kal|cow|carl|cell|calorie|calories)[- ]?(?:adds?|ad|at|counter|count)|callad|cal)$END(?:to[ ]+)?)?" +
                "(?:(?:please|and|can you|could you)[ ,]+)*(?:(?:add|log|track|record|enter|note|save|put|write)(?:[ ]+(?:down|in|on))?$END)*",
        )
        private val ending = Regex(
            "(?:[ ,]+(?:(?:to|in|into|on|with|using) (?:my |the )?(?:(?:food |calorie )?(?:diary|log|tracker)|cal ?counter|calorie counter|cal add)|please|thanks|thank you|for me))+[ .!]*$",
        )

        private val days = listOf(
            Phrase("(?:for |from |on )?the day before yesterday") { it.minusDays(2) },
            Phrase("(?:from )?last night", DINNER) { it.minusDays(1) },
            Phrase("(?:for |from )?yesterday(?:'s)? morning", BREAKFAST) { it.minusDays(1) },
            Phrase("(?:for |from )?yesterday(?:'s)? evening", DINNER) { it.minusDays(1) },
            Phrase("(?:for |from )?yesterday(?:'s)?(?: afternoon)?") { it.minusDays(1) },
            Phrase("(?:for )?tomorrow(?:'s)?") { it.plusDays(1) },
            Phrase("(?:from )?this morning", BREAKFAST),
            Phrase("(?:for )?(?:this evening|tonight)(?:'s)?", DINNER),
            Phrase("(?:(?:for|earlier) )?(?:this afternoon|today(?:'s)?)|earlier|just now|right now"),
        ) + DayOfWeek.entries.map { weekday ->
            val name = weekday.name.lowercase()
            Phrase("(?:for |from )?(?:on |last )$name(?:'s)?|(?:for|to|from) $name(?:'s)?") { it.with(TemporalAdjusters.previousOrSame(weekday)) }
        }

        private val spaces = Regex("\\s+")
        private val stray = Regex("^[ ,.:]+|[ ,.:]+$")

        /** @param meals names that the user's own meals go by. */
        fun read(text: String, today: LocalDate, meals: List<String> = emptyList()): SpokenMeal {
            var rest = SpokenNumbers.toDigits(MealText.tidy(text), from = 13).replace(spaces, " ").trim().replace(ending, "").replace(command, "")
            var day: LocalDate? = null
            var meal: String? = null
            for (phrase in days) {
                val match = phrase.pattern.find(rest) ?: continue
                day = phrase.day(today)
                meal = phrase.meal
                // "To yesterday's breakfast" is to breakfast.
                rest = rest.replaceRange(match.range, "").replace(spaces, " ")
                break
            }
            for (phrase in namedMeals(meals)) {
                val match = phrase.pattern.find(rest) ?: continue
                meal = phrase.meal
                rest = rest.replaceRange(match.range, "").replace(spaces, " ")
                break
            }
            return SpokenMeal(rest.replace(" ,", ",").replace(stray, ""), meal, day)
        }

        private fun names(own: List<String>) =
            own.map { it.lowercase() to it } + listOf(BREAKFAST to BREAKFAST, "brekkie" to BREAKFAST, "brunch" to BREAKFAST, LUNCH to LUNCH, DINNER to DINNER, SNACK to SNACK)

        /** The meal that goes by [name], as [read] would give it. */
        internal fun mealCalled(name: String, own: List<String>): String? =
            if (name in setOf("tea", "supper")) DINNER else names(own).firstOrNull { (word) -> word == name || word == "${name}s" || "${word}s" == name }?.second

        private fun namedMeals(own: List<String>): List<Phrase> {
            return names(own).sortedByDescending { it.first.length }.flatMap { (word, meal) ->
                val name = Regex.escape(word) + if (word == SNACK) "s?" else ""
                listOf(
                    Phrase("(?:for|to|at|as|into) (?:my |a |the |an )?$name(?: ?time)?", meal),
                    Phrase("(?:my )?$name (?:was|is|had)(?=$| )|^$name:", meal),
                )
            } + // Much of Britain has it for tea, but milk goes "to" the drink.
                Phrase("(?:for|at) (?:my )?(?:tea|supper)(?: ?time)?", DINNER)
        }
    }
}
