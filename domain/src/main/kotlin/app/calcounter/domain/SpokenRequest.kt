package app.calcounter.domain

import app.calcounter.domain.WeightUnit.Companion.POUNDS_PER_STONE
import java.time.LocalDate
import kotlin.math.roundToInt

/** What a sentence asks for besides food to add. The day is null when none was said. */
sealed interface SpokenRequest {
    data class HowMuch(val day: LocalDate?) : SpokenRequest

    data class WhatIsIn(val foods: String) : SpokenRequest

    data object UndoLast : SpokenRequest

    data object SaidByMistake : SpokenRequest

    data class Water(val ml: Int, val day: LocalDate?) : SpokenRequest

    data class Weight(val kg: Double, val day: LocalDate?) : SpokenRequest

    data class Workout(val kind: Exercise, val minutes: Int?, val kcal: Double?, val day: LocalDate?) : SpokenRequest

    /** "The same as yesterday" has a day [copyOf], and "my usual breakfast" doesn't. */
    data class Repeat(val meal: String?, val copyOf: LocalDate?, val day: LocalDate?) : SpokenRequest

    companion object {
        fun of(spoken: SpokenMeal, ownMealNames: List<String> = emptyList(), usualUnit: WeightUnit = WeightUnit.Kilograms, glassMl: Int = 250): SpokenRequest? {
            val words = spoken.foods.trim(' ', '.', ',', '!', '?')
            return when {
                undo.matches(words) -> UndoLast
                nothing.matches(words) -> SaidByMistake
                else -> repeat(words, spoken, ownMealNames) ?: question(words, spoken) ?: SaidWeight.read(words, usualUnit)?.let { Weight(it, spoken.day) }
                    ?: SaidWorkout.read(words)?.copy(day = spoken.day) ?: water(words, glassMl)?.let { Water(it, spoken.day) }
            }
        }

        private const val LAST = "(?:that|it|this|the last (?:one|thing|food|entry)|last (?:one|thing|food|entry)|what i just said)"
        private val undo = Regex(
            "undo(?: $LAST)?|(?:please )?(?:take|get) $LAST (?:back|off|out|away)(?: again)?(?: of (?:my |the )?(?:food )?diary)?|(?:delete|remove|scratch|cancel) $LAST(?: from (?:my |the )?(?:food )?diary)?|" +
                "that(?:'s| is| was) (?:wrong|a mistake|not right)",
        )
        private val nothing = Regex("cancel|never ?mind|nothing|stop|close|forget (?:it|about it|that)|no")

        private const val ENERGY = "(?:calories|calorie|cals|kcal|energy|kilojoules|protein|carbs|fat|fibre|sugar|salt)"
        private val left = Regex("(?:how|what|what's|tell|show|do|have|is|are|$ENERGY|am)\\b.*\\b(?:left|remaining|over my goal|over my limit|to go)\\b.*")
        private val eaten = Regex("(?:how (?:much|many)|what|what've|tell me what|show me what)\\b.*\\bi(?:'ve)?\\b.*\\b(?:had|have|eat|eaten|ate|drink|drunk|drank|logged|got)\\b.*")
        private val status = Regex("how am i doing|how(?:'s| is) (?:my|the) day(?: going)?|(?:what(?:'s| is) )?my (?:total|day|calories)(?: so far)?|(?:show me )?(?:my |the )?(?:total|day|calories)(?: so far)?|how (?:much|many) $ENERGY|am i over")
        private val whatIsIn = listOf(
            Regex("(?:(?:how (?:much|many)|what(?:'s| is| are)(?: the)?) )?$ENERGY (?:(?:is|are|there|was|were) )*(?:in|for|of) (.+)"),
            Regex("how (?:much|many) $ENERGY (?:does|do|has|is|are|would) (.+?)(?: have| contain| got| be)?"),
        )

        private fun question(words: String, spoken: SpokenMeal): SpokenRequest? {
            if (left.matches(words) || eaten.matches(words) || status.matches(words)) return HowMuch(spoken.day)
            return whatIsIn.firstNotNullOfOrNull { it.matchEntire(words) }?.let { WhatIsIn(it.groupValues[1]) }
        }

        private val usual = Regex("(?:my |the )?usual(?: (.+))?|(?:the )?same(?: (.+?))? as (?:usual|always|ever|before|last time)")
        private val same = Regex("(?:the )?same(?: (?!as\\b|again\\b)(.+?))?(?: as| again)?|(?:my |the )?(.+?)(?: over)? again")

        private fun repeat(words: String, spoken: SpokenMeal, ownMealNames: List<String>): Repeat? {
            fun MatchResult.forTheMealSaid(repeat: (String?) -> Repeat): Repeat? {
                val said = groupValues.drop(1).firstOrNull { it.isNotEmpty() } ?: return repeat(spoken.meal)
                return SpokenMeal.mealCalled(said, ownMealNames)?.let(repeat)
            }
            usual.matchEntire(words)?.let { match -> return match.forTheMealSaid { Repeat(it, copyOf = null, day = spoken.day) } }
            return same.matchEntire(words)?.forTheMealSaid { Repeat(it, copyOf = spoken.day, day = null) }
        }

        private val waters = Regex("(?:(?:tap|still|sparkling|fizzy|mineral|cold|iced|ice|hot|plain|drinking|bottled|soda) )?water")
        private const val MOST_ML = 5_000

        private fun water(words: String, glassMl: Int): Int? {
            val onlyFood = MealText.read(words).singleOrNull()?.food() ?: return null
            if (!waters.matches(onlyFood.name) || onlyFood.kcal != null) return null
            val amount = onlyFood.amount
            val each = when (amount.unit) {
                "bottle" -> when (amount.size) { "large" -> 1_000; "small" -> 330; else -> 500 }
                "mug" -> 300
                "tin" -> 330
                null, "glass", "cup", "portion" -> when (amount.size) { "large" -> glassMl * 7 / 5; "small", "mini" -> glassMl * 4 / 5; else -> glassMl }
                else -> null
            }
            val ml = amount.grams ?: ((amount.number ?: 1.0) * (each ?: return null))
            return ml.roundToInt().takeIf { it in 1..MOST_ML }
        }
    }
}

private const val NUMBER = "\\d+(?:[.,]\\d+)?"

internal object SaidWeight {
    private val sentence = Regex(
        "(?:(?:i|my|body|today|now|just|this|morning|have|had)[ ,]+)*(?:weight|weighed|weighing|weigh|weigh-?in)(?:[ ,:]+(?:myself|in|is|was|now|today|at|as|of|to|about|around|exactly|just|came))*[ ,:]+(.+)",
    )
    private val iAm = Regex("i(?:'m| am)(?: now| at| about| exactly)* (.+(?:kg|kgs|kilos?|kilograms?|stones?|st|lbs?|pounds?).*)")
    private val kilograms = Regex("($NUMBER)( and a half)? ?(?:kg|kgs|kilos?|kilograms?)")
    private val stones = Regex("($NUMBER)( and a half)? ?(?:stones?|st)(?:,? (?:and )?($NUMBER)( and a half)?(?: ?(?:lbs?|pounds?))?)?")
    private val pounds = Regex("($NUMBER)( and a half)? ?(?:lbs?|pounds?)")
    private val bare = Regex("($NUMBER)( and a half)?(?:[ ,]+(?:and )?($NUMBER))?")

    private const val MOST_STONES_WITHOUT_UNIT = 45.0

    fun read(words: String, usualUnit: WeightUnit): Double? {
        val digits = SpokenNumbers.toDigits(words)
        val said = (sentence.matchEntire(digits) ?: iAm.matchEntire(digits))?.groupValues?.get(1) ?: return null
        return kg(said, usualUnit)?.takeIf { it in WeightUnit.KG_OF_A_GROWN_PERSON }
    }

    private fun kg(said: String, unit: WeightUnit): Double? {
        kilograms.matchEntire(said)?.let { return it.numberWithHalf(1) }
        stones.matchEntire(said)?.let { return stones(it.numberWithHalf(1), it.numberWithHalf(3)) }
        pounds.matchEntire(said)?.let { return WeightUnit.Pounds.toKg(it.numberWithHalf(1)) }
        val match = bare.matchEntire(said) ?: return null
        val first = match.numberWithHalf(1)
        if (unit == WeightUnit.Stones && first <= MOST_STONES_WITHOUT_UNIT) return stones(first, match.numberWithHalf(3))
        return if (match.groupValues[3].isEmpty()) unit.toKg(first) else null
    }

    private fun stones(whole: Double, rest: Double): Double? = if (rest >= POUNDS_PER_STONE) null else WeightUnit.Stones.toKg(whole * POUNDS_PER_STONE + rest)

    private fun MatchResult.numberWithHalf(group: Int): Double {
        val half = if (groupValues.getOrNull(group + 1) == " and a half") 0.5 else 0.0
        return (groupValues[group].ifEmpty { "0" }.replace(',', '.').toDouble()) + half
    }
}

object SaidWorkout {
    private val hours = Regex("\\b(half|quarter of|3 quarters of|an?|$NUMBER)(?: an?)?( and a half)?[ -]?(?:hours?|hrs?|h)\\b(?:(?: and)? (a half|half|a quarter|($NUMBER)(?: ?(?:minutes?|mins?|m))?\\b))?(?:[ -]long)?")
    private val minutes = Regex("\\b($NUMBER)[ -]?(?:minutes?|mins?|min)\\b(?:[ -]long)?")
    private val energy = Regex("\\b(?:burning |burned |burnt |used )?($NUMBER) ?(?:kcals?|cals?|calories)\\b(?: burned| burnt)?")
    private val distance = Regex("\\b$NUMBER ?(?:k|km|kms|kilomet(?:re|er)s?|miles?|met(?:re|er)s?|m|lengths?|laps?|steps?)\\b")
    private val filler = Regex("\\b(?:i|i've|just|went|go|out|for|on|did|done|do|had|have|been|was|a|an|the|some|my|of|in|at|with|about|around|to|and|session|class|lesson|long|played|playing|finished|gentle|quick|short|nice)\\b|'s?|[,.]")
    private val spaces = Regex("\\s+")

    private val kindsByName: Map<String, Exercise> = buildMap {
        Exercise.entries.forEach { put(it.label.lowercase(), it) }
        fun also(kind: Exercise, vararg names: String) = names.forEach { put(it, kind) }
        also(Exercise.Running, "run", "ran", "jog", "jogged", "jogging", "treadmill", "parkrun", "park run", "running treadmill", "ran treadmill", "run treadmill")
        also(Exercise.Walking, "walk", "walked", "stroll", "dog walk", "walked dog", "walking dog", "walk dog")
        also(Exercise.BriskWalking, "brisk walk", "walked briskly", "fast walk", "power walk", "power walking")
        also(Exercise.Hiking, "hike", "hiked", "hill walk", "hill walking")
        also(Exercise.Cycling, "cycle", "cycled", "bike", "biked", "biking", "bike ride", "cycle ride", "bicycle", "ride bike", "rode bike")
        also(Exercise.ExerciseBike, "spin", "spinning", "stationary bike", "peloton", "indoor cycling")
        also(Exercise.Swimming, "swim", "swam")
        also(Exercise.Strength, "weight training", "strength training", "strength", "weight lifting", "weightlifting", "lifting", "lifting weights", "lifted weights", "gym", "resistance training")
        also(Exercise.Hiit, "interval training", "intervals", "high intensity interval training", "crossfit")
        also(Exercise.Circuits, "circuits")
        also(Exercise.CrossTrainer, "elliptical", "crosstrainer")
        also(Exercise.RowingMachine, "row", "rowed", "rowing", "rower")
        also(Exercise.StairMachine, "stairmaster", "stair master", "stepper")
        also(Exercise.Stairs, "stairs", "climbed stairs")
        also(Exercise.Aerobics, "aerobics", "zumba", "step aerobics")
        also(Exercise.Dancing, "dance", "danced")
        also(Exercise.Boxing, "boxed", "kickboxing", "boxercise")
        also(Exercise.Climbing, "climb", "climbed", "bouldering", "rock climbing")
        also(Exercise.MartialArts, "karate", "judo", "jiu jitsu", "taekwondo", "tae kwon do")
        also(Exercise.Paddling, "kayak", "kayaked", "canoeing", "paddling", "paddle boarding", "paddleboarding")
        also(Exercise.HorseRiding, "horse ride", "riding horse")
        also(Exercise.IceSkating, "skating", "ice skate")
        also(Exercise.Skiing, "ski", "skied", "snowboarding")
        also(Exercise.Surfing, "surf", "surfed")
        also(Exercise.TableTennis, "ping pong")
        also(Exercise.Tennis, "padel")
        also(Exercise.Football, "soccer", "five side", "5 side", "5 side football")
        also(Exercise.Golf, "round golf")
        also(Exercise.Stretching, "stretch", "stretches", "stretched")
        also(Exercise.Bodyweight, "press ups", "push ups", "sit ups", "calisthenics")
        also(Exercise.Gardening, "gardened", "mowing lawn", "mowed lawn")
        also(Exercise.Housework, "cleaning", "cleaned", "hoovering", "hoovered")
        also(Exercise.Other, "exercise", "exercised", "exercising", "worked", "work", "training", "trained")
    }

    private val saysItWasPlayed = Regex("(?:i |just )*(?:played|playing|did|went)\\b.*")

    fun kind(name: String): Exercise? = kindsByName[name.lowercase().replace(filler, " ").replace(spaces, " ").trim()]

    internal fun read(words: String): SpokenRequest.Workout? {
        var rest = SpokenNumbers.toDigits(words)
        fun take(pattern: Regex): MatchResult? = pattern.find(rest)?.also { rest = rest.removeRange(it.range) }
        val kcal = take(energy)?.groupValues?.get(1)?.toDoubleOrNull()
        val time = take(hours)?.let(::minutesOf) ?: take(minutes)?.groupValues?.get(1)?.toDoubleOrNull()
        take(distance)
        val kind = kind(rest) ?: return null
        val couldBeTheDrink = kind == Exercise.Squash && time == null && !saysItWasPlayed.matches(words)
        if (couldBeTheDrink) return null
        return SpokenRequest.Workout(kind, time?.roundToInt()?.takeIf { it in 1..MINUTES_PER_DAY }, kcal, day = null)
    }

    private fun minutesOf(match: MatchResult): Double {
        val (whole, half, more, minutes) = match.destructured
        val hours = when (whole) { "half" -> 0.5; "quarter of" -> 0.25; "3 quarters of" -> 0.75; "a", "an" -> 1.0; else -> whole.replace(',', '.').toDouble() }
        val rest = when { more.isEmpty() -> 0.0; minutes.isNotEmpty() -> minutes.toDouble(); "half" in more -> 30.0; else -> 15.0 }
        return (hours + if (half.isEmpty()) 0.0 else 0.5) * 60 + rest
    }

    private const val MINUTES_PER_DAY = 1_440
}
