package app.calcounter.data

import app.calcounter.data.FoodRepository.Companion.asLoggedIn
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.settings.SettingsStore
import app.calcounter.domain.AdditionRole
import app.calcounter.domain.CaloriesInText
import app.calcounter.domain.CoffeeShop
import app.calcounter.domain.CommonNames
import app.calcounter.domain.Condition
import app.calcounter.domain.CookedAs
import app.calcounter.domain.Cooking
import app.calcounter.domain.CookingGuide
import app.calcounter.domain.CookingGuide.asAddition
import app.calcounter.domain.CookingMethod
import app.calcounter.domain.Counted
import app.calcounter.domain.CutsOfMeat
import app.calcounter.domain.EatingOut
import app.calcounter.domain.Food
import app.calcounter.domain.FoodKind
import app.calcounter.domain.FoodRanker
import app.calcounter.domain.FoodState
import app.calcounter.domain.Ingredient
import app.calcounter.domain.IngredientText
import app.calcounter.domain.MealOrder
import app.calcounter.domain.MealText
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasureCatalog
import app.calcounter.domain.Mention
import app.calcounter.domain.Nutrients
import app.calcounter.domain.SaidAmount
import app.calcounter.domain.SaidCalories
import app.calcounter.domain.SaidCooking
import app.calcounter.domain.SaidFood
import app.calcounter.domain.SaidMeasure
import app.calcounter.domain.SearchText
import app.calcounter.domain.StateKind
import app.calcounter.domain.Synonyms
import app.calcounter.domain.cookedAtHome
import app.calcounter.domain.weighing
import java.time.LocalDate
import java.util.Locale

sealed interface ReadItem {
    val said: SaidFood
    val nutrients: Nutrients?

    data class Found(
        override val said: SaidFood, val portion: Portion, val othersLikeliestFirst: List<Food>, val isAmountGuessed: Boolean = false, val isSafeToLogUnseen: Boolean = true,
        val isSizeFromPack: Boolean = false,
    ) : ReadItem {
        override val nutrients: Nutrients get() = portion.nutrients
    }

    /** From a menu, which says nothing about protein, carbs and fat. They're typical for such a dish, or zero if it isn't known. */
    data class Calories(override val said: SaidFood, val name: String, override val nutrients: Nutrients) : ReadItem {
        val isRestGuessed: Boolean get() = nutrients.protein + nutrients.carbs + nutrients.fat > 0

        fun having(kcal: Double): Calories = copy(nutrients = nutrients.having(kcal))
    }

    data class Unknown(override val said: SaidFood, val nearest: List<Food> = emptyList()) : ReadItem {
        override val nutrients: Nutrients? get() = null
    }

    fun toEntry(date: LocalDate, mealId: Long, now: Long): DiaryEntryEntity? = when (this) {
        is Found -> portion.toEntry(date, mealId, now)
        is Calories -> QuickCalories.entry(KnownCalories(name, nutrients, isRestGuessed), date, mealId, now)
        is Unknown -> null
    }
}

data class ReadIngredients(val items: List<ReadItem>, val withoutEnergyWorthCounting: List<String>)

/** Turns "2 eggs, 2 slices of toast with butter and a flat white" into foods with weights, ready to log. */
class MealReader(private val foods: FoodRepository, private val settings: SettingsStore) {
    private val resultsByWords = object : LinkedHashMap<String, SearchResults>(REMEMBERED, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, SearchResults>) = size > REMEMBERED
    }

    suspend fun read(text: String, inRecipe: Boolean = false): List<ReadItem> {
        if (CaloriesInText.areBurned(text) || MealText.saysNothingWasEaten(text)) return listOf(ReadItem.Unknown(SaidFood(text)))
        val line = CaloriesInText.read(text)
        val items = mutableListOf<ReadItem>()
        for (said in line.counted) {
            val (reading, typical) = likeliest(said)
            items += readFoods(reading.before, inRecipe)
            items += withCalories(said.kcal, SaidFood(reading.dish, kcal = said.kcal, timesSaidBefore = items.count { it.said.name == reading.dish && it.said.kcal == said.kcal }), typical)
        }
        return items + readFoods(line.after, inRecipe)
    }

    /** "Steak, chips and peas 950 kcal" is one dish, because chips and peas alone never have that many. */
    private suspend fun likeliest(said: SaidCalories): Pair<SaidCalories.Reading, Nutrients?> {
        fun timesTooMuch(typical: Nutrients) = maxOf(said.kcal / typical.kcal, typical.kcal / said.kcal)
        val last = said.readings.first()
        val typicalOfLast = typical(last.dish)
        if (typicalOfLast == null || said.readings.size == 1 || timesTooMuch(typicalOfLast) <= CLEARLY_TOO_MUCH) return last to typicalOfLast
        val longer = said.readings.drop(1).take(MOST_SIDES).mapNotNull { reading -> typical(reading.dish)?.let { reading to it } }.minByOrNull { (_, typical) -> timesTooMuch(typical) }
        return longer?.takeIf { (_, typical) -> timesTooMuch(typical) * CLEARLY_CLOSER < timesTooMuch(typicalOfLast) } ?: (last to typicalOfLast)
    }

    private suspend fun typical(dish: String): Nutrients? {
        if (EatingOut.isJustACourse(EatingOut.orderIn(dish)?.food ?: dish)) return null
        val foods = readFoods(dish, inRecipe = false)
        val found = foods.filterIsInstance<ReadItem.Found>()
        return if (found.size == foods.size) found.map { it.nutrients }.reduceOrNull(Nutrients::plus)?.takeIf { it.kcal > 0 } else null
    }

    private fun withCalories(kcal: Double, said: SaidFood, typical: Nutrients?): ReadItem.Calories {
        // A coffee with 300 kcal isn't the usual one.
        val alike = typical?.takeIf { kcal / it.kcal in 1 / MOST_TIMES_THE_TYPICAL..MOST_TIMES_THE_TYPICAL }
        val name = said.name.replaceFirstChar { it.uppercase(Locale.UK) }.ifEmpty { QuickCalories.DEFAULT_NAME }
        return ReadItem.Calories(said, name, alike ?: Nutrients(kcal, 0.0, 0.0, 0.0)).having(kcal)
    }

    private suspend fun readFoods(text: String, inRecipe: Boolean): List<ReadItem> {
        val order = if (inRecipe) null else EatingOut.orderIn(text)
        if (order == null) return readFoodsFromAnywhere(text, inRecipe)
        return readFoodsFromAnywhere(order.food, inRecipe).map { if (order.chain != null && it is ReadItem.Found) it.copy(isSafeToLogUnseen = false) else it }
    }

    private suspend fun readFoodsFromAnywhere(text: String, inRecipe: Boolean): List<ReadItem> {
        val items = mutableListOf<ReadItem>()
        val inFull = CommonNames.inFull(text)
        val foodsSaid = withBrandsInFrontOfAmounts(MealText.read(inFull.text)).flatMap { splitIntoFoods(it, inRecipe) }
        val asSaid = if (inFull.text.equals(text, ignoreCase = true)) oneIfNamedOnPack(MealText.readAsOneFood(text), foodsSaid) else foodsSaid
        val (eaten, guessedDrinks) = if (inRecipe) asSaid to emptySet() else withFriesAndDrinks(if (CommonNames.beginsWithPlaceAsFood(inFull.text)) asSaid else fromThePlaceSaidFirst(asSaid))
        for ((index, words) in eaten.withIndex()) {
            if (!inRecipe && addToCookingOfLastFood(items, words)) continue
            val said = words.copy(timesSaidBefore = items.count { it.said.copy(timesSaidBefore = 0) == words })
            val item = if (inRecipe) findAsIngredient(IngredientText.of(said)) else findAsEaten(said, items.lastOrNull())
            val isGuess = inFull.isGuess || index in guessedDrinks
            items += if (isGuess && item is ReadItem.Found) item.copy(isSafeToLogUnseen = false) else item
        }
        return items
    }

    /** "McDonald's, a cheeseburger and fries" are both from there, as far as their menu is known. */
    private suspend fun fromThePlaceSaidFirst(said: List<SaidFood>): List<SaidFood> {
        val place = said.firstOrNull()?.takeIf { said.size > 1 && it.amount.isEmpty && CommonNames.isPlace(it.name) }?.name ?: return said
        return said.drop(1).map { food ->
            val isFromTheBarista = CoffeeShop.likeliestKeys(SearchText.queryWords(food.name)).isNotEmpty()
            if (isFromTheBarista) return@map food
            val named = "$place ${food.name}"
            val isOnTheirMenu = isKnown(named) && search(named).foods.firstOrNull()?.let { isNamedAfterItsBrand(named, it) } == true
            if (isOnTheirMenu) food.copy(name = named) else food
        }
    }

    /** @return the foods with every "Big Mac meal" as what comes with it, and which of them are drinks that nobody named. */
    private suspend fun withFriesAndDrinks(said: List<SaidFood>): Pair<List<SaidFood>, Set<Int>> {
        val eaten = mutableListOf<SaidFood>()
        val guessedDrinks = mutableSetOf<Int>()
        var index = 0
        while (index < said.size) {
            val food = said[index++]
            val order = MealOrder.of(food)
            val fries = order?.let { search(it.main.name) }?.takeIf { !it.hasOnlyNearMatches }?.foods?.firstOrNull()?.let(MealOrder::friesWith)
            if (order == null || fries == null) {
                eaten += food
                continue
            }
            val drink = said.getOrNull(index)?.takeIf { search(it.name).foods.firstOrNull()?.let(MealOrder::isDrink) == true }
            if (drink != null) index++
            eaten += listOf(order.main, order.fries(fries), order.drink(drink))
            if (drink == null) guessedDrinks += eaten.lastIndex
        }
        return eaten to guessedDrinks
    }

    suspend fun find(said: SaidFood): ReadItem = findAsEaten(said, before = null)

    /** The butter in "steak in a pan with butter" belongs to the steak. */
    private suspend fun addToCookingOfLastFood(items: MutableList<ReadItem>, words: SaidFood): Boolean {
        val last = items.lastOrNull() as? ReadItem.Found ?: return false
        if (last.portion.cooking.isEmpty) return false
        val cooking = last.said.cooking?.with(words) ?: return false
        items[items.lastIndex] = last.copy(said = last.said.copy(cooking = cooking), portion = cook(last.portion, cooking))
        return true
    }

    suspend fun readIngredients(lines: List<String>): ReadIngredients {
        val (counted, uncounted) = lines.mapNotNull(IngredientText::read).partition { it.hasEnergyWorthCounting }
        val items = mutableListOf<ReadItem>()
        for (line in counted) items += findAsIngredient(line.copy(said = line.said.copy(timesSaidBefore = items.count { it.said.copy(timesSaidBefore = 0) == line.said })))
        return ReadIngredients(items, uncounted.map { it.said.name })
    }

    /** Raw, by itself and as much as was said, whatever is usual otherwise. */
    private suspend fun findAsIngredient(ingredient: Ingredient): ReadItem {
        val said = ingredient.said
        val results = ingredient.namesMostExactFirst.map { searchIngredient(it) }.filter { it.correctedQuery == null && it.foods.isNotEmpty() }
        val complete = results.filter { !it.hasOnlyNearMatches }
        // Plain butter by a shorter name is a better answer than one brand's "unsalted butter".
        val found = complete.firstOrNull { it.foods.first().key in it.everydayKeys } ?: complete.firstOrNull() ?: return ReadItem.Unknown(said, results.firstOrNull()?.foods.orEmpty().take(OTHERS))
        val food = found.foods.first()
        val asked = results.firstNotNullOfOrNull { it.askedStates[food.key] } ?: food.states.takeIf { ingredient.isReadyCooked && food.hasCookingChoice }?.firstOrNull { it.kind != StateKind.Uncooked }
        return measured(food, said, asked).copy(othersLikeliestFirst = found.foods.drop(1).take(OTHERS))
    }

    private suspend fun searchIngredient(name: String): SearchResults {
        val words = SearchText.queryWords(name)
        val meant = CommonNames.likeliestKeysInRecipes(words)
        val found = search(name)
        val matching = if (meant.isNotEmpty()) (foods.getAll(meant).values + found.foods).distinctBy { it.key } else found.foods.filter { !isOnlyFlavouredWith(words, it) }
        val notMadeYet = matching.filter { !it.key.startsWith(SavedMealRepository.PREFIX) && !it.isFromMenu }
        return if (meant.isNotEmpty()) SearchResults(notMadeYet, everydayKeys = meant.toSet()) else found.copy(foods = notMadeYet)
    }

    /** Ginger nuts are no ginger. */
    private fun isOnlyFlavouredWith(words: List<String>, food: Food): Boolean =
        words.size == 1 && food.key !in CommonNames.likeliestKeys(words) && !FoodRanker.isThatKind(words, food.name)

    private suspend fun measured(food: Food, said: SaidFood, asked: FoodState?): ReadItem.Found {
        val state = asked ?: food.usualState(StateKind.Uncooked)
        val measures = measures(food, state)
        if (said.amount.isEmpty) return ReadItem.Found(said, Portion.initial(food, state, said.name), emptyList())
        val counted = SaidMeasure.find(food, state, said.amount, said.name, measures)
        return ReadItem.Found(said, (counted ?: measures.weighing(100.0)).of(food, state), emptyList(), isAmountGuessed = counted == null)
    }

    suspend fun measures(food: Food, state: FoodState): List<Measure> = MeasureCatalog.forFood(food, state, foods.calibrations(food.key))

    /** Needed after logging, because habits decide what comes first. */
    fun forgetResults() = synchronized(resultsByWords) { resultsByWords.clear() }

    /** "McDonald's 6 nuggets" are six of McDonald's nuggets, while "Weetabix 2 eggs" are two foods. */
    private suspend fun withBrandsInFrontOfAmounts(mentions: List<Mention>): List<Mention> {
        val result = mutableListOf<Mention>()
        for (mention in mentions) {
            val withBrand = if (mention.isRunOn) result.lastOrNull()?.food()?.let { madeBy(it, mention) } else null
            if (withBrand != null) result[result.lastIndex] = withBrand else result += mention
        }
        return result
    }

    private suspend fun madeBy(said: SaidFood, mention: Mention): Mention? {
        if (!said.amount.isEmpty) return null
        val made = mention.madeBy(said.name) ?: return null
        val name = made.food(untilPart = 1)?.name ?: return null
        val words = SearchText.queryWords(name)
        if (CommonNames.likeliestKeys(words).isNotEmpty()) return made
        if (isEverydayName(said.name)) return null
        val found = search(name)
        val isMadeByThem = found.foods.take(CONSIDERED).any { isNamedAfterItsBrand(said.name, it) && FoodRanker.hasEveryWord(words, "${it.name} ${it.brand.orEmpty()}") }
        val isWhatWasSaid = found.foods.firstOrNull()?.let { it.key in found.everydayKeys || FoodRanker.isThatKind(words, it.name) } == true
        return when {
            isMadeByThem && isWhatWasSaid -> made
            CommonNames.isPlace(said.name) -> mention
            else -> made.takeIf { said.name in foods.brands() && foodNamedExactly(said.name.split(' ')) == null }
        }
    }

    /** "Tomato, aubergine & basil pasta sauce" is what a jar says. Shops sell "chicken and rice" too, but whoever says that has cooked both. */
    private suspend fun oneIfNamedOnPack(whole: SaidFood?, foods: List<SaidFood>): List<SaidFood> {
        if (whole == null || foods.size < 2) return foods
        val name = whole.nameWithCooking ?: whole.name
        val named = search(name).foods.take(CONSIDERED).filter { isFullName(name, it) }
        val isOne = named.any(::isOwn) || named.isNotEmpty() && foods.any { !isEverydayName(it.name) }
        return if (isOne) listOf(whole.copy(name = name, cooking = null, nameWithCooking = null)) else foods
    }

    /** Joins as many words as make one food: "macaroni and cheese", but "chicken" and "rice". */
    private suspend fun splitIntoFoods(mention: Mention, inRecipe: Boolean): List<SaidFood> {
        val result = mutableListOf<SaidFood>()
        var from = 0
        while (from < mention.partCount) {
            val joinedUntil = (mention.partCount downTo from + 2).firstOrNull { to -> mention.food(from, to)?.let { isOneFood(it.name) } == true }
            val to = joinedUntil ?: (from + 1)
            mention.food(from, to)?.let { said -> if (joinedUntil == null && !inRecipe) result += splitRunTogether(said) else result += said }
            from = to
        }
        return oneIfNamedOnPack(mention.food(), result)
    }

    /** Speech comes without commas: "crisps chocolate sausage roll". */
    private suspend fun splitRunTogether(said: SaidFood): List<SaidFood> {
        val words = said.name.split(' ')
        if (words.size !in 2..MOST_WORDS_RUN_TOGETHER || said.cooking != null || isNameOfOneFood(said.name)) return listOf(said)
        val foods = mutableListOf<SaidFood>()
        var from = 0
        while (from < words.size) {
            val ends = (words.size downTo from + 1).filterNot { it < words.size && CutsOfMeat.isCutOf(words[it - 1], words[it]) }
            val (food, until) = ends.firstNotNullOfOrNull { until -> foodNamedExactly(words.subList(from, until))?.let { it to until } } ?: return listOf(said)
            val saysWhatIsInIt = foods.isNotEmpty() && FoodKind.of(food.name) in namedByWhatIsInThem && ' ' !in food.name
            if (saysWhatIsInIt) return listOf(said)
            foods += food
            from = until
        }
        val first = foods.first()
        return listOf(if (first.amount.isEmpty) first.copy(amount = said.amount) else first) + foods.drop(1)
    }

    private suspend fun isNameOfOneFood(name: String): Boolean {
        val words = SearchText.queryWords(name)
        val found = search(name)
        if (isEverydayName(name)) return true
        if (found.hasOnlyNearMatches) return everydayNameWithoutBrand(name) != null
        val saysHowItWasCooked = found.foods.firstOrNull()?.key in found.askedStates
        return saysHowItWasCooked || found.foods.take(CONSIDERED).any { FoodRanker.hasEveryWord(words, "${it.name} ${it.brand.orEmpty()}") && FoodRanker.isThatKind(words, it.name) }
    }

    private suspend fun foodNamedExactly(words: List<String>): SaidFood? {
        if (words.all(MealText::isSize) || words.all(Condition::isNoFood) || CommonNames.isPlace(words.joinToString(" "))) return null
        val said = MealText.read(words.joinToString(" ")).singleOrNull()?.food() ?: return null
        val name = SearchText.words(said.name)
        return said.takeIf { name.isNotEmpty() && (isEverydayName(said.name) || isCookedEverydayFood(said.name) || search(said.name).foods.firstOrNull()?.let { SearchText.words(it.name) == name } == true) }
    }

    private suspend fun isCookedEverydayFood(name: String): Boolean =
        ' ' in name && Condition.isNoFood(name.substringBefore(' ')) && isEverydayName(name.substringAfter(' '))

    /** Shops sell "chicken and rice" too, but whoever says it has cooked both. A sandwich or pie is always one thing. */
    private suspend fun isOneFood(name: String): Boolean {
        val words = SearchText.queryWords(name)
        if (CommonNames.likeliestKeys(words).isNotEmpty()) return CommonNames.isNameWithAnd(words) || !joinsTwoFoods(name)
        val found = search(name)
        val isAskedWithMilk = found.foods.firstOrNull()?.let { found.askedStates[it.key] }?.kind == StateKind.WithMilk
        if (isAskedWithMilk) return true
        val covering = found.foods.take(CONSIDERED).filter { FoodRanker.hasEveryWord(words, "${it.name} ${it.brand.orEmpty()}") }
        // "Cheese and onion crisps" are one thing, while "beer and crisps" are two.
        val isNameOfADish = words.isNotEmpty() && CommonNames.isDish(words.last()) && SearchText.words(name).dropLast(1).lastOrNull() !in joiners
        val saysAnd = SearchText.words(name).any { it in joiners }
        return covering.any { food ->
            val isEveryday = food.key in found.everydayKeys && (!saysAnd || hasNoOtherWords(food, words))
            isEveryday || isNamedAfterItsBrand(name, food) && joinsTheSameWords(name, food) || isNameOfADish && FoodRanker.isThatKind(words, food.name)
        }
    }

    /** "Strawberries and ice cream" are two foods, although strawberry ice cream is one, and so are "milk and banana". "Macaroni and cheese" is no kind of cheese. */
    private suspend fun joinsTwoFoods(name: String): Boolean {
        val said = SearchText.words(name)
        val at = said.indexOfLast { it in joiners }.takeIf { it in 1 until said.lastIndex } ?: return false
        val (first, last) = said.take(at).joinToString(" ") to said.drop(at + 1).joinToString(" ")
        val isOnlyAKindOfOne = search(name).foods.firstOrNull()?.let { FoodKind.of(it.name) in setOf(FoodKind.of(first), FoodKind.of(last)) } == true
        return isOnlyAKindOfOne && isEverydayName(first) && isEverydayName(last)
    }

    /** "Macaroni and cheese" is macaroni cheese, while "chicken and rice" isn't chicken fried rice. */
    private fun hasNoOtherWords(food: Food, words: List<String>): Boolean = SearchText.queryWords(food.name).all { it in words }

    /** "Walkers cheese and onion" is one food, while a Twix and coffee are two. */
    private fun isNamedAfterItsBrand(name: String, food: Food): Boolean {
        val brand = SearchText.words(food.brand.orEmpty()).map(Synonyms::canonical)
        val said = SearchText.words(name).map(Synonyms::canonical)
        return brand.isNotEmpty() && said.take(brand.size) == brand && said.getOrNull(brand.size) !in joiners
    }

    /** A fish finger with a flavour of chip shop curry is no "fish fingers and chips". */
    private fun joinsTheSameWords(name: String, food: Food): Boolean {
        val said = SearchText.words(name).map(Synonyms::canonical)
        val named = SearchText.queryWords(food.name).map(Synonyms::canonical).zipWithNext()
        return (1 until said.lastIndex).filter { said[it] in joiners }.all { at -> said[at - 1] to said[at + 1] in named }
    }

    private fun isFullName(name: String, food: Food): Boolean {
        fun wordsWithoutCount(text: String) = SearchText.words(text).filterNot { it.all(Char::isDigit) }
        val said = wordsWithoutCount(name)
        val named = wordsWithoutCount(food.name)
        val brand = wordsWithoutCount(food.brand.orEmpty())
        return said == named || said == brand + named || said == named + brand
    }

    private fun isOwn(food: Food): Boolean = food.key.startsWith(Food.OWN) || food.key.startsWith(SavedMealRepository.PREFIX)

    /** "Fried salmon" is salmon from the pan, unless that is a food of its own, or sold like that. */
    private suspend fun cookedAtHome(words: SaidFood): SaidFood? {
        val said = words.cookedAtHome()?.takeIf { isEverydayName(it.name) } ?: return null
        val found = search(words.name)
        val best = found.foods.firstOrNull()?.takeUnless { found.hasOnlyNearMatches } ?: return said
        val isMeasuredLikeThat = best.key in found.askedStates && CommonNames.isMeantBy(SearchText.queryWords(said.name), best)
        return said.takeUnless { isMeasuredLikeThat || isEverydayName(words.name) || isSoldCooked(words.name, said.name, best) }
    }

    /** "Steamed bao buns" are bought like that. */
    private fun isSoldCooked(name: String, food: String, product: Food): Boolean {
        val words = SearchText.queryWords(name)
        val isNamedLikeThat = FoodRanker.isThatKind(words.take(1), product.name) || CookedAs.byName(food) == null && FoodRanker.isThatKind(words, product.name)
        return isNamedLikeThat && FoodRanker.hasEveryWord(words, product.name)
    }

    /** A doughnut from Krispy Kreme may be one of theirs. From a place that isn't known, any doughnut will do. */
    private suspend fun withoutPlace(said: SaidFood): SaidFood {
        val (food, place) = EatingOut.foodAndPlace(said.name)?.takeUnless { isKnown(said.name) } ?: return said
        return said.copy(name = "$place $food".takeIf { place in foods.brands() && isKnown(it) } ?: food)
    }

    /** "Black pudding slice" is a slice of it. */
    private suspend fun withUnitInFront(said: SaidFood): SaidFood =
        MealText.withUnitInFront(said)?.takeIf { !isEverydayName(said.name) && isEverydayName(it.name) } ?: said

    private suspend fun findAsEaten(words: SaidFood, before: ReadItem?): ReadItem {
        val (withIt, isAlike) = MealText.withWhatIsLeftOut(words.name)?.takeIf { (food, _) -> !isEverydayName(words.name) && isKnown(food) } ?: return findAnywhere(words, before)
        val found = findAnywhere(words.copy(name = withIt, nameWithCooking = null), before)
        return if (found is ReadItem.Found) found.copy(said = words, isSafeToLogUnseen = found.isSafeToLogUnseen && isAlike) else found
    }

    private suspend fun findAnywhere(said: SaidFood, before: ReadItem?): ReadItem {
        val item = findWithPlace(said, before)
        // A chain sells more than its menu in the database has, so that the same from anywhere is the next best.
        val elsewhere = if (item is ReadItem.Unknown) CommonNames.withoutPlace(said.name)?.let { findWithPlace(said.copy(name = it), before) } else null
        return (elsewhere as? ReadItem.Found)?.copy(said = said, isSafeToLogUnseen = false) ?: item
    }

    private suspend fun findWithPlace(wordsWithPlace: SaidFood, before: ReadItem?): ReadItem {
        val words = withUnitInFront(withoutPlace(wordsWithPlace))
        val said = words.nameWithCooking?.takeIf { isEverydayName(it) }?.let { words.copy(name = it, cooking = null) } ?: cookedAtHome(words) ?: words
        val nameWithoutBrand = if (isKnown(said.name)) null else everydayNameWithoutBrand(said.name)
        val name = nameWithoutBrand ?: said.name
        val found = search(name)
        val food = found.foods.firstOrNull()
        val saysOnlyWhere = CommonNames.isPlace(name) && !isEverydayName(name)
        if (food == null || found.hasOnlyNearMatches || saysOnlyWhere) return ReadItem.Unknown(said, found.foods.take(OTHERS))
        val portion = portion(food, said.copy(name = name), found.askedStates[food.key], before as? ReadItem.Found)
        return ReadItem.Found(said, portion, found.foods.drop(1).take(OTHERS), isSafeToLogUnseen = nameWithoutBrand == null && isSafeToLogUnseen(name, food, found))
    }

    /** Cashew nuts for "KP cashew nuts", if nobody knows those of KP. "Twix coffee" are two foods, because a Twix is one. */
    private suspend fun everydayNameWithoutBrand(name: String): String? {
        val rest = foods.brands().withoutBrandInFront(name)?.takeIf { isEverydayName(it) } ?: return null
        return rest.takeIf { foodNamedExactly(SearchText.words(name) - SearchText.words(rest).toSet()) == null }
    }

    private suspend fun isKnown(name: String): Boolean {
        val found = search(name)
        val food = found.foods.firstOrNull() ?: return false
        return !found.hasOnlyNearMatches && (food.key in found.everydayKeys || !FoodRanker.isOtherDish(SearchText.queryWords(name), food.name))
    }

    suspend fun isEverydayName(name: String): Boolean {
        val words = SearchText.queryWords(name)
        if (CommonNames.likeliestKeys(words).isNotEmpty()) return true
        val found = search(name)
        return found.foods.firstOrNull()?.let { it.key in found.everydayKeys && FoodRanker.hasEveryWord(words, it.name) && FoodRanker.isThatKind(words, it.name) } == true
    }

    private suspend fun isSafeToLogUnseen(name: String, food: Food, found: SearchResults): Boolean {
        val words = SearchText.queryWords(name)
        if (food.key in CommonNames.likeliestKeys(words) || found.askedStates[food.key] != null) return true
        if (food.key in found.kindsByStaple && found.correctedQuery == null) return true
        val isSaidWithItsBrand = food.brand?.let { FoodRanker.hasEveryWord(SearchText.queryWords(it), name) } == true
        if (isSaidWithItsBrand && isFullName(name, food)) return true
        val isNamed = FoodRanker.hasEveryWord(words, "${food.name} ${food.brand.orEmpty()}")
        return isNamed && (food.key in found.everydayKeys && FoodRanker.isThatKind(words, food.name) || foods.lastUse(food.key) != null)
    }

    /**
     * @param state the one that was meant, unless [item] says it itself.
     * @param before as in [portion].
     */
    suspend fun choose(item: ReadItem, food: Food, inRecipe: Boolean = false, state: FoodState? = null, before: ReadItem? = null): ReadItem.Found {
        val others = when (item) {
            is ReadItem.Found -> listOf(item.portion.food) + item.othersLikeliestFirst
            is ReadItem.Unknown -> item.nearest
            is ReadItem.Calories -> emptyList()
        }
        val asked = search(item.said.name).askedStates[food.key] ?: state
        val found = if (inRecipe) measured(food, item.said, asked) else ReadItem.Found(item.said, portion(food, item.said, asked, before as? ReadItem.Found), emptyList())
        return found.copy(othersLikeliestFirst = others.filter { it.key != food.key })
    }

    /** What it was cooked with changes in proportion. */
    suspend fun withAmount(item: ReadItem.Found, counted: Counted): ReadItem.Found {
        val portion = item.portion
        return item.copy(
            portion = if (portion.cooking.isEmpty) portion.copy(measure = counted.measure, quantity = counted.quantity)
            else portion(portion.food, item.said.copy(amount = SaidAmount(grams = counted.grams)), portion.state),
        )
    }

    /** @param before the food mentioned just before, because butter after two slices of toast is butter for two. */
    suspend fun portion(food: Food, said: SaidFood, asked: FoodState?, before: ReadItem.Found? = null, inRecipe: Boolean = false): Portion {
        if (inRecipe) return measured(food, said, asked).portion
        val portion = amount(food, said, asked, before)
        return said.cooking?.let { cook(portion, it) } ?: portion
    }

    private suspend fun amount(food: Food, said: SaidFood, asked: FoodState?, before: ReadItem.Found?): Portion {
        val amount = said.amount
        val last = foods.lastUse(food.key)
        val usual = last?.let { food.asLoggedIn(it, foods.calibrations(food.key)) }?.takeUnless { usually -> said.cooking != null && CookingGuide.includesFat(usually.state) }
        val state = asked ?: SaidMeasure.stateWhenServed(amount.unit, food) ?: usual?.state ?: foods.usualState(food, settings.current().preferredState)
        val measures = measures(food, state)
        SaidMeasure.find(food, state, amount, said.name, measures, last?.measureId)?.let { return it.of(food, state) }
        if (amount.isEmpty && before != null) {
            SaidMeasure.alongside(food, state, measures, before.portion.food, Counted(before.portion.measure, before.portion.quantity))?.let { return it.of(food, state) }
        }
        // "A large plate" is more than most people have, not more than the plate that was logged last time.
        val oneHelping = usual?.takeIf { it.state == state && amount.size == null } ?: Portion.initial(food, state, said.name)
        return oneHelping.copy(quantity = oneHelping.quantity * SaidMeasure.helpingsIn(amount))
    }

    private suspend fun cook(portion: Portion, said: SaidCooking): Portion {
        val type = CookedAs.of(portion.food) ?: return portion
        val past = foods.cookedBeforeNewestFirst(type)
        val method = said.methodFor(type, past) ?: return portion
        val pantry = foods.cookingIngredients()
        val plan = CookingGuide.plan(type, method, portion.state, portion.rawGrams, past, pantry)
        val cooking = when (val named = said.fat) {
            null -> if (said.withoutFat) plan.cooking.without(AdditionRole.Fat) else plan.cooking
            else -> plan.cooking.withFat(named, said.fatKey ?: plan.cooking.find(AdditionRole.Fat)?.key ?: method.usualFat, type, method, portion, pantry)
        }
        return portion.copy(cooking = plan.copy(cooking = cooking).at(portion.rawGrams))
    }

    private suspend fun Cooking.withFat(named: SaidFood, key: String, type: CookedAs, method: CookingMethod, portion: Portion, pantry: Map<String, Food>): Cooking {
        val fat = pantry[key] ?: foods.get(key) ?: return this
        val state = fat.defaultState
        val grams = SaidMeasure.find(fat, state, named.amount, named.name, measures(fat, state))?.grams
            ?: CookingGuide.gramsOfChosenFat(key, type, method, portion.state, portion.rawGrams, this)
        return with(fat.asAddition(AdditionRole.Fat, grams))
    }

    private fun Counted.of(food: Food, state: FoodState) = Portion(food, state, measure, quantity)

    suspend fun search(name: String): SearchResults =
        synchronized(resultsByWords) { resultsByWords[name] } ?: foods.search(name).also { synchronized(resultsByWords) { resultsByWords[name] = it } }

    private companion object {
        const val REMEMBERED = 60
        const val CONSIDERED = 12
        const val OTHERS = 12
        const val MOST_WORDS_RUN_TOGETHER = 10
        const val CLEARLY_TOO_MUCH = 1.5
        const val CLEARLY_CLOSER = 1.2
        const val MOST_TIMES_THE_TYPICAL = 6.0
        const val MOST_SIDES = 5
        val joiners = setOf("and", "with")
        val namedByWhatIsInThem = setOf(
            FoodKind.Sandwich, FoodKind.Wrap, FoodKind.Roll, FoodKind.Bagel, FoodKind.Burger, FoodKind.Pizza, FoodKind.Pie, FoodKind.Soup, FoodKind.Salad, FoodKind.Curry,
        )
    }
}
