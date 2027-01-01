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

    data class Workout(val kind: Exercise, val minutes: Int?, val kcal: Double?, val day: LocalDate?, val distance: Distance? = null) : SpokenRequest

    /** @property meal where to look, or null for the whole day. */
    data class Remove(val foods: List<String>, val meal: String?, val day: LocalDate?) : SpokenRequest {
        /** "Eggs and toast" are two foods where "fish and chips" are one. */
        val withoutDishes: Remove get() = copy(foods = foods.flatMap { it.split(" and ", " with ") })

        fun means(food: String, nameInDiary: String): Boolean = wordsOf(nameInDiary).containsAll(wordsOf(food))

        private fun wordsOf(name: String) = SearchText.queryWords(name).map(FoodRanker::singular)
    }

    /** "The same as yesterday" has a day [copyOf], and "my usual breakfast" doesn't. */
    data class Repeat(val meal: String?, val copyOf: LocalDate?, val day: LocalDate?) : SpokenRequest

    companion object {
        fun of(spoken: SpokenMeal, ownMealNames: List<String> = emptyList(), usualUnit: WeightUnit = WeightUnit.Kilograms, glassMl: Int = 250): SpokenRequest? {
            val words = spoken.foods.trim(' ', '.', ',', '!', '?')
            return when {
                undo.matches(words) -> UndoLast
                nothing.matches(words) -> SaidByMistake
                else -> repeat(words, spoken, ownMealNames) ?: question(words, spoken) ?: remove(words, spoken, ownMealNames) ?: SaidWeight.read(words, usualUnit)?.let { Weight(it, spoken.day) }
                    ?: SaidWorkout.read(words)?.copy(day = spoken.day) ?: water(words, glassMl)?.let { Water(it, spoken.day) }
            }
        }

        private const val LAST = "(?:that|it|this|the last (?:one|thing|food|entry)|last (?:one|thing|food|entry)|what i just said)"
        private val undo = Regex(
            "(?:(?:no|oops|whoops|sorry|wait)[ ,.]*)*(?:undo(?: $LAST)?|(?:please )?(?:take|get) $LAST (?:back|off|out|away)(?: again)?(?: of (?:my |the )?(?:food )?diary)?|(?:delete|remove|scratch|cancel) $LAST(?: from (?:my |the )?(?:food )?diary)?|" +
                "that(?:'s| is| was) (?:wrong|a mistake|not right))|(?:oops|whoops)",
        )
        private val nothing = Regex("cancel|never ?mind|nothing|stop|close|forget (?:it|about it|that)|no|hello|hi|hey|thanks|thank you|ok|okay|bye|goodbye")

        private const val ENERGY = "(?:calories|calorie|cals|kcal|energy|kilojoules|protein|carbs|fat|fibre|sugar|salt)"
        private val left = Regex("(?:how|what|what's|tell|show|do|have|is|are|$ENERGY|am)\\b.*\\b(?:left|remaining|over my goal|over my limit|to go)\\b.*")
        private val eaten = Regex("(?:how (?:much|many)|what|what've|tell me what|show me what)\\b.*\\bi(?:'ve)?\\b.*\\b(?:had|have|eat|eaten|ate|drink|drunk|drank|logged|got)\\b.*")
        private val status = Regex("how am i doing|how(?:'s| is) (?:my|the) day(?: going)?|(?:what(?:'s| is) )?my (?:total|day|calories)(?: so far)?|(?:show me )?(?:my |the )?(?:total|day|calories)(?: so far)?|how (?:much|many) $ENERGY|am i (?:over|under|on track)(?: .*)?|" +
                "how (?:much|many) (?:more )?(?:$ENERGY|water) (?:do|can|should|may|must) i (?:still )?(?:need|get|drink|aim for)(?: to .*)?")
        private val whatIsIn = listOf(
            Regex("(?:(?:how (?:much|many)|what(?:'s| is| are)(?: the)?) )?$ENERGY (?:(?:is|are|there|was|were) )*(?:in|for|of) (.+)"),
            Regex("how (?:much|many) $ENERGY (?:does|do|has|is|are|would) (.+?)(?: have| contain| got| be)?"),
        )

        private fun question(words: String, spoken: SpokenMeal): SpokenRequest? {
            if (left.matches(words) || eaten.matches(words) || status.matches(words)) return HowMuch(spoken.day)
            return whatIsIn.firstNotNullOfOrNull { it.matchEntire(words) }?.let { WhatIsIn(it.groupValues[1]) }
        }

        /** What was logged, in words, and perhaps the meal it is in. */
        private val removals = Regex(
            "(?:remove|delete|get rid of|take (?:out|off)) (.+?)(?: (?:from|out of|off) (?:my |the )?(.+))?|take (.+?) (?:out|off|away)(?: again)?(?: (?:of|from) (?:my |the )?(.+))?|" +
                "i (?:didn't|did not|haven't|never) (?:have|had|eat|eaten|ate|drink|drunk|drank) (.+?)(?: (?:after all|in the end))?",
        )
        private val whoseFood = Regex("(?:^|(?<=\\band |\\bwith |, ))(?:(?:the|my|that|those|any|last) )+")

        private val tooMuchToRemove = setOf("everything", "all", "it all", "all of it")

        private fun remove(words: String, spoken: SpokenMeal, ownMealNames: List<String>): Remove? {
            val (first, place, second, otherPlace, third) = removals.matchEntire(words)?.destructured ?: return null
            val foods = MealText.read((first + second + third).replace(whoseFood, "")).mapNotNull { it.food()?.name }.filter { it !in tooMuchToRemove }
            return Remove(foods.ifEmpty { return null }, SpokenMeal.mealCalled(place + otherPlace, ownMealNames) ?: spoken.meal, spoken.day)
        }

        private val usual = Regex("(?:my |the )?usual(?: (.+))?|(?:the )?same(?: (.+?))? as (?:usual|always|ever|before|last time)|(.+) as usual")
        private val copied = Regex("(?:repeat|copy|same as) (?:my |the )?(.+)")
        private val same = Regex("(?:the )?same(?: (?!as\\b|again\\b)(.+?))?(?: as| again)?|(?:my |the )?(.+?)(?: over)? again")

        private fun repeat(words: String, spoken: SpokenMeal, ownMealNames: List<String>): Repeat? {
            fun MatchResult.forTheMealSaid(repeat: (String?) -> Repeat): Repeat? {
                val said = groupValues.drop(1).firstOrNull { it.isNotEmpty() } ?: return repeat(spoken.meal)
                return SpokenMeal.mealCalled(said, ownMealNames)?.let(repeat)
            }
            usual.matchEntire(words)?.let { match -> return match.forTheMealSaid { Repeat(it, copyOf = null, day = spoken.day) } }
            copied.matchEntire(words)?.takeIf { spoken.day != null }?.let { match -> return match.forTheMealSaid { Repeat(it, copyOf = spoken.day, day = null) } }
            return same.matchEntire(words)?.forTheMealSaid { Repeat(it, copyOf = spoken.day, day = null) }
        }

        private val waters = Regex("(?:(?:tap|still|sparkling|fizzy|mineral|cold|iced|ice|hot|plain|drinking|bottled|soda) )?water")
        private const val MOST_ML = 5_000
        private val drunk = Regex("^(?:i(?:'ve)? )?(?:just )?(?:drank|drunk|drink|had|finished) (?:(?:all|the rest) of )?(?:my |the |another )?")

        private fun water(words: String, glassMl: Int): Int? {
            val onlyFood = MealText.read(words.replace(drunk, "").replace("water bottle", "bottle of water")).singleOrNull()?.food() ?: return null
            if (!waters.matches(onlyFood.name)) return null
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
        "(?:(?:i|my|the|body|today|now|just|this|morning|have|had|set|change|update)[ ,]+)*(?:weight|weighed|weighing|weigh|weigh-?in|scales? (?:says?|said|shows?|showed))(?:[ ,:]+(?:myself|in|is|was|now|today|at|as|of|to|about|around|exactly|just|came))*[ ,:]+(.+)",
    )
    private val iAm = Regex("i(?:'m| am)(?: now| at| about| exactly)* (.+(?:kg|kgs|kilos?|kilograms?|stones?|st|lbs?|pounds?).*)")
    private val kilograms = Regex("($NUMBER)( and a half)? ?(?:kg|kgs|kilos?|kilograms?)")
    private val stones = Regex("($NUMBER)( and a half)? ?(?:stones?|st)(?:,? (?:and )?($NUMBER)( and a half)?(?: ?(?:lbs?|pounds?))?)?")
    private val pounds = Regex("($NUMBER)( and a half)? ?(?:lbs?|pounds?)")
    private val bare = Regex("($NUMBER)( and a half)?(?:[ ,]+(?:and )?($NUMBER))?")

    private const val MOST_STONES_WITHOUT_UNIT = 45.0

    fun read(words: String, usualUnit: WeightUnit): Double? {
        val digits = SpokenNumbers.toDigits(words)
        val said = (sentence.matchEntire(digits) ?: iAm.matchEntire(digits))?.groupValues?.get(1) ?: digits.takeIf { kilograms.matches(it) || stones.matches(it) } ?: return null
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

/** @property said as it's to be read again, such as "3 miles". */
data class Distance(val said: String, val km: Double) {
    internal class Found(val distance: Distance, val isInSteps: Boolean)

    internal companion object {
        private val measured = Regex("\\b(?:($NUMBER)( and a half)?|(half )?an?(?= (?:mile|km|kilomet))) ?(k|kms?|kilomet(?:re|er)s?|miles?|m|met(?:re|er)s?|lengths?|steps?)\\b")
        val races = mapOf("half marathon" to 21.1, "marathon" to 42.2, "park run" to 5.0, "parkrun" to 5.0)
        private val race = Regex("\\b(?:${races.keys.joinToString("|")})\\b")
        val patterns = listOf(measured, race)

        private const val KM_PER_MILE = 1.609
        private const val METRES_PER_STEP = 0.72
        private const val METRES_PER_LENGTH = 25.0
        private val believableKm = 0.05..300.0

        fun of(match: MatchResult): Found? {
            races[match.value]?.let { return Found(Distance("${Amounts.format(it)} km", it), isInSteps = false) }
            val (number, half, halfOfOne, unit) = match.destructured
            val count = if (number.isEmpty()) (if (halfOfOne.isEmpty()) 1.0 else 0.5) else number.replace(',', '.').toDouble() + if (half.isEmpty()) 0.0 else 0.5
            val (km, name) = when {
                unit.startsWith("k") -> count to "km"
                unit.startsWith("mile") -> count * KM_PER_MILE to if (count == 1.0) "mile" else "miles"
                unit.startsWith("length") -> count * METRES_PER_LENGTH / 1000 to "lengths"
                unit.startsWith("step") -> count * METRES_PER_STEP / 1000 to "steps"
                else -> count / 1000 to "m"
            }
            val figure = if (count >= 1000) Amounts.wholeNumber(count) else Amounts.format(count)
            return Found(Distance("$figure $name", km), isInSteps = name == "steps").takeIf { km in believableKm }
        }
    }
}

object SaidWorkout {
    private val hours = Regex("\\b(half|quarter of|3 quarters of|(?:an? )?couple of|an?|$NUMBER)(?: an?)?( and a half)?[ -]?(?:hours?|hrs?|h)\\b(?:(?: and)? (a half|half|a quarter|($NUMBER)(?: ?(?:minutes?|mins?|m))?\\b))?(?:[ -]long)?")
    private val minutes = Regex("\\b($NUMBER)[ -]?(?:minutes?|mins?|min)\\b(?:[ -]long)?")
    private val energy = Regex("\\b(?:burning |burned |burnt |used )?($NUMBER) ?(?:kcals?|cals?|calories)\\b(?: burned| burnt)?")
    private val andAHalfBehind = Regex("\\b(?:an?|1) (mile|kilomet(?:re|er)) and a half\\b")
    private val leftBehind = Regex("(?: (?:for|in|on|about|around))+$")
    private val laps = Regex("\\b$NUMBER laps?\\b")
    private val company = Regex(" (?:with|in|at|along|around|round|to) (?:(?:the|my|a|some) )?[a-z]+(?: and (?:my )?[a-z]+)?$")
    private val filler = Regex("\\b(?:i|i've|just|went|go|out|for|on|did|done|do|had|have|been|was|a|an|the|some|my|of|in|at|with|about|around|to|and|session|class|lesson|long|played|playing|finished|gentle|quick|short|nice)\\b|'s?|[,.]")
    private val spaces = Regex("\\s+")

    private val kindsByName: Map<String, Exercise> = buildMap {
        Exercise.entries.forEach { put(it.label.lowercase(), it) }
        fun also(kind: Exercise, vararg names: String) = names.forEach { put(it, kind) }
        also(Exercise.Running, "run", "ran", "jog", "jogged", "jogging", "treadmill", "parkrun", "park run", "running treadmill", "ran treadmill", "run treadmill")
        also(Exercise.Walking, "walk", "walked", "stroll", "dog walk", "walked dog", "walking dog", "walk dog", "took dog walk")
        also(Exercise.BriskWalking, "brisk walk", "walked briskly", "fast walk", "power walk", "power walking")
        also(Exercise.Hiking, "hike", "hiked", "hill walk", "hill walking")
        also(Exercise.Cycling, "cycle", "cycled", "bike", "biked", "biking", "bike ride", "cycle ride", "bicycle", "ride bike", "rode bike")
        also(Exercise.ExerciseBike, "spin", "spinning", "stationary bike", "peloton", "indoor cycling")
        also(Exercise.Swimming, "swim", "swam")
        also(Exercise.Strength, "weight training", "strength training", "strength", "weight lifting", "weightlifting", "lifting", "lifting weights", "lifted weights", "gym", "resistance training", "training weights", "leg day", "leg day gym", "chest day", "arm day", "back day", "push day", "pull day", "upper body", "lower body")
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

    fun kind(name: String): Exercise? = kindsByName[essence(name)]

    private fun essence(words: String) = words.lowercase().replace(filler, " ").replace(spaces, " ").trim()

    /** "Badminton with Tom at the club" is badminton. */
    private fun kindAmong(words: String): Exercise? =
        generateSequence(words.replace(spaces, " ").trim().replace(leftBehind, "")) { longer -> longer.replace(company, "").takeIf { it != longer } }.firstNotNullOfOrNull(::kind)

    internal fun read(words: String): SpokenRequest.Workout? {
        var rest = SpokenNumbers.toDigits(words).replace("couch to 5k", "run").replace(andAHalfBehind, "1 and a half $1s")
        fun take(pattern: Regex): MatchResult? = pattern.find(rest)?.also { rest = rest.removeRange(it.range) }
        val kcal = take(energy)?.groupValues?.get(1)?.toDoubleOrNull()
        val time = take(hours)?.let(::minutesOf) ?: take(minutes)?.groupValues?.get(1)?.toDoubleOrNull()
        val covered = Distance.patterns.firstNotNullOfOrNull(::take)
        val distance = covered?.let(Distance::of)
        take(laps)
        val isOnlyFigures = essence(rest).isEmpty()
        val kind = kindAmong(rest) ?: when {
            !isOnlyFigures -> return null
            distance?.isInSteps == true -> Exercise.Walking
            covered != null && (covered.value in Distance.races || covered.value.endsWith("k")) -> Exercise.Running
            kcal != null && "burn" in words -> Exercise.Other
            else -> return null
        }
        val couldBeTheDrink = kind == Exercise.Squash && time == null && !saysItWasPlayed.matches(words)
        if (couldBeTheDrink) return null
        return SpokenRequest.Workout(kind, time?.roundToInt()?.takeIf { it in 1..MINUTES_PER_DAY }, kcal, day = null, distance?.distance?.takeIf { kind.kmPerHour != null })
    }

    private fun minutesOf(match: MatchResult): Double {
        val (whole, half, more, minutes) = match.destructured
        val hours = when (whole) { "half" -> 0.5; "quarter of" -> 0.25; "3 quarters of" -> 0.75; "a", "an" -> 1.0; "couple of", "a couple of" -> 2.0; else -> whole.replace(',', '.').toDouble() }
        val rest = when { more.isEmpty() -> 0.0; minutes.isNotEmpty() -> minutes.toDouble(); "half" in more -> 30.0; else -> 15.0 }
        return (hours + if (half.isEmpty()) 0.0 else 0.5) * 60 + rest
    }

    private const val MINUTES_PER_DAY = 1_440
}
