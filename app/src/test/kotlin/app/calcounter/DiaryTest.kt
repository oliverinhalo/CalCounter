package app.calcounter

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.calcounter.data.Backup
import app.calcounter.data.DiaryRepository
import app.calcounter.data.FoodPredictor
import app.calcounter.data.FoodRepository
import app.calcounter.data.KnownCalories
import app.calcounter.data.MealOffers
import app.calcounter.data.OfferKind
import app.calcounter.data.Portion
import app.calcounter.data.QuickCalories
import app.calcounter.data.SavedMealRepository
import app.calcounter.data.SavedMealRepository.Companion.toIngredients
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.FoodTotal
import app.calcounter.data.db.MealKind
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.db.SavedMealEntity
import app.calcounter.data.db.toColumns
import app.calcounter.data.health.HealthSync
import app.calcounter.data.photo.ClaudeEstimator
import app.calcounter.data.photo.EstimateException
import app.calcounter.data.remote.OpenFoodFacts
import app.calcounter.data.remote.Updates
import app.calcounter.data.settings.ClaudeModel
import app.calcounter.data.settings.EarlierGoal
import app.calcounter.data.settings.EnergyUnit
import app.calcounter.data.settings.ExtraNutrient
import app.calcounter.data.settings.PhotoEngine
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.SettingsStore
import app.calcounter.data.settings.ThemeMode
import app.calcounter.data.settings.Tracker
import app.calcounter.data.settings.ViewStyle
import app.calcounter.domain.Activity
import app.calcounter.domain.Addition
import app.calcounter.domain.AdditionRole
import app.calcounter.domain.CookedAs
import app.calcounter.domain.Cooking
import app.calcounter.domain.CookingMethod
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasureCatalog
import app.calcounter.domain.MeasurePrecision
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Pace
import app.calcounter.domain.Provenance
import app.calcounter.domain.Sex
import app.calcounter.domain.StateKind
import app.calcounter.domain.Tare
import app.calcounter.domain.WeightUnit
import app.calcounter.ui.cookingText
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DiaryTest {
    @get:Rule val folder = TemporaryFolder()

    private val context = RuntimeEnvironment.getApplication()
    private val database = DiaryDatabase.create(context, fileOrNullForMemory = null)
    private val settings by lazy { SettingsStore(PreferenceDataStoreFactory.create { File(folder.root, "test.preferences_pb") }) }
    private val diary by lazy { DiaryRepository(database, HealthSync(context, database, settings), asTheyAreNow = { foods.asTheyAreNow(it) }, onChanged = {}) }
    private val mealOffers by lazy { MealOffers(database, meals, asTheyAreNow = { foods.asTheyAreNow(it) }) }
    private val meals = SavedMealRepository(database.savedMeals())
    private val catalog = FoodCatalog { File("src/main/assets/foods.db") }
    private val foods = FoodRepository(database, catalog, OpenFoodFacts(OkHttpClient()), meals)

    private val chicken = Food(
        key = "cofid:chicken-breast", name = "Chicken breast",
        states = listOf(
            FoodState("Raw", StateKind.Uncooked, Nutrients(106.0, 24.0, 0.0, 1.1), 1.0),
            FoodState("Grilled", StateKind.Cooked, Nutrients(148.0, 32.0, 0.0, 2.2), 0.75),
        ),
    )
    private val grams = Measure(Measure.GRAMS, "g", 1.0, MeasurePrecision.Exact)
    private val today = LocalDate.of(2026, 12, 21)

    private fun portion(amount: Double, state: Int = 0) = Portion(chicken, chicken.states[state], grams, amount)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `an entry keeps what was logged and in which state`() = runBlocking {
        val id = diary.add(portion(200.0, state = 1).toEntry(today, mealId = 2))
        val entry = assertNotNull(diary.entry(id))
        assertEquals("Grilled", entry.stateLabel)
        assertEquals(296.0, entry.nutrients.kcal, 1e-6)
    }

    @Test
    fun `usual foods put this meal's regulars first and keep the latest amount`() = runBlocking {
        val now = System.currentTimeMillis()
        val rice = chicken.copy(key = "cofid:rice", name = "Rice")
        repeat(3) { diary.add(portion(100.0 + it).toEntry(today, mealId = 2, now = now - (3 - it) * 86_400_000L)) }
        diary.add(portion(50.0).copy(food = rice).toEntry(today, mealId = 1, now = now))
        val lunch = diary.observeUsual(mealId = 2).first()
        assertEquals(listOf("Chicken breast", "Rice"), lunch.map { it.name })
        assertEquals(102.0, lunch.first().grams)
    }

    private val flapjack = Food(
        key = "own:flapjack", name = "Flapjack", servingGrams = 30.0,
        states = listOf(FoodState(null, StateKind.AsEaten, Nutrients(400.0, 6.0, 59.0, 22.0), provenance = Provenance.Label)),
    )
    private val corrected = flapjack.copy(servingGrams = 40.0, states = flapjack.states.map { it.copy(per100 = it.per100.copy(kcal = 460.0)) })

    private fun servings(food: Food, amount: Double) = Portion(food, food.defaultState, MeasureCatalog.forFood(food, food.defaultState).first { it.id == Measure.SERVING }, amount)

    @Test
    fun `whatever is logged again has the corrected figures while past days keep theirs`() = runBlocking {
        foods.save(flapjack)
        val id = diary.add(servings(flapjack, 2.0).toEntry(today, mealId = 2))
        foods.save(corrected)

        val again = assertNotNull(diary.entry(diary.logAgain(diary.entry(id)!!, today, mealId = 1)))
        assertEquals(listOf(80.0, 368.0, 2.0), listOf(again.grams, again.nutrients.kcal, again.quantity))
        val copy = assertNotNull(diary.entry(diary.copyDay(today, today.plusDays(1), onlyMealId = 2).single()))
        assertEquals(368.0, copy.nutrients.kcal, 1e-6)
        assertEquals(368.0, mealOffers.usualOrYesterdays(2, today.plusDays(1))!!.kcal, 1e-6)
        assertEquals(368.0, mealOffers.mealOf(today, 2)!!.kcal, 1e-6)
        assertEquals(240.0, diary.entry(id)!!.nutrients.kcal, 1e-6)
    }

    @Test
    fun `past days are corrected when asked and can be put back`() = runBlocking {
        foods.save(flapjack)
        val entry = servings(flapjack, 1.0).toEntry(today.minusDays(9), mealId = 2)
        val id = diary.add(entry)
        foods.save(corrected)
        val before = diary.correctAllOf(flapjack.key)
        assertEquals(entry.copy(id = id, grams = 40.0, nutrients = corrected.defaultState.per100.forGrams(40.0).toColumns()), diary.entry(id))
        diary.updateAll(before)
        assertEquals(entry.copy(id = id), diary.entry(id))
    }

    @Test
    fun `logging again keeps the own weight of a measure, what it was cooked in, and foods that are gone`() = runBlocking {
        foods.save(flapjack)
        foods.calibrate(flapjack.key, Measure.SERVING, 50.0)
        val oil = Addition(AdditionRole.Fat, "cofid:olive-oil", "Olive oil", Nutrients(899.0, 0.0, 0.0, 99.9), 7.0)
        val fried = servings(flapjack, 1.0).copy(cooking = Cooking(CookingMethod.entries.first(), additions = listOf(oil)))
        val gone = portion(100.0).copy(food = chicken.copy(key = "own:gone")).toEntry(today, 2)
        val (now, stillGone) = foods.asTheyAreNow(listOf(fried.toEntry(today, 2), gone))
        assertEquals(50.0, now.grams)
        assertEquals(oil.key, now.cooking!!.additions.single().key)
        assertEquals(200.0, now.foodNutrients.kcal, 1e-6)
        assertEquals(now.nutrients.kcal, 200.0 + now.cooking.additions.single().grams * 8.99, 1e-6)
        assertEquals(gone, stillGone)
    }

    @Test
    fun `a saved meal takes over what is corrected in its ingredients`() = runBlocking {
        foods.save(flapjack)
        val meal = meals.saveFromDiary("Tea", listOf(servings(flapjack, 2.0).toEntry(today, 2), portion(100.0).toEntry(today, 2)))
        foods.save(corrected)
        val items = meals.get(meal)!!.items
        assertEquals(listOf(276.0, 106.0), items.map { it.nutrients.kcal })
        assertEquals(60.0, items.first().grams)
    }

    @Test
    fun `figures that were guessed are still called a guess in a saved meal`() = runBlocking {
        val known = listOf(KnownCalories("Fish and chips", Nutrients(1240.0, 40.0, 130.0, 60.0), isRestGuessed = true), KnownCalories("Sauce", Nutrients(80.0, 1.0, 9.0, 4.0)))
        val id = meals.saveFromDiary("Friday", known.map { QuickCalories.entry(it, today, 2) })
        assertEquals(known, foods.contentsOf(SavedMealRepository.PREFIX + id)!!.foods.map { QuickCalories.of(it) })
    }

    @Test
    fun `half a saved meal is made of half of everything in it`() = runBlocking {
        foods.save(flapjack)
        val sauce = QuickCalories.entry("Sauce", Nutrients(80.0, 1.0, 9.0, 4.0), today, 2)
        val eaten = listOf(servings(flapjack, 2.0).toEntry(today, 2), portion(100.0).toEntry(today, 2), portion(150.0, state = 1).toEntry(today, 2), sauce)
        val key = SavedMealRepository.PREFIX + meals.saveFromDiary("Tea", eaten)
        val halves = {
            val contents = runBlocking { foods.contentsOf(key)!! }
            contents.inPortion(contents.grams / 2)
        }

        val half = halves()
        assertEquals(eaten.map { it.nutrients.kcal / 2 }, half.map { it.nutrients.kcal })
        assertEquals(listOf(30.0, 50.0, 75.0, 0.0), half.map { it.grams })
        assertEquals(listOf(1.0, 50.0, 75.0, 1.0), half.map { it.quantity })
        assertEquals(listOf(Measure.SERVING, Measure.GRAMS, Measure.GRAMS, sauce.measureId), half.map { it.measureId })
        assertEquals(listOf(StateKind.AsEaten, StateKind.Uncooked, StateKind.Cooked, StateKind.AsEaten), half.map { it.stateKind })
        assertNull(foods.contentsOf(chicken.key))

        foods.deleteOwn(flapjack.key)
        val afterwards = halves().first()
        assertEquals(half.first().run { listOf(name, grams, quantity, nutrients) }, afterwards.run { listOf(name, grams, quantity, nutrients) })
    }

    @Test
    fun `an ingredient that is on the screen can still be removed after the meal was renamed`() = runBlocking {
        val id = meals.saveFromDiary("Tea", listOf(servings(flapjack, 2.0).toEntry(today, 2), portion(100.0).toEntry(today, 2)))
        val shown = assertNotNull(meals.get(id))
        meals.save(shown.entity.copy(name = "High tea"), shown.items)

        val renamed = assertNotNull(meals.get(id))
        assertEquals(shown.items, renamed.items)
        meals.save(renamed.entity, renamed.items.filter { it.id != shown.items[0].id })
        assertEquals(listOf(shown.items[1].name), meals.get(id)?.items?.map { it.name })

        meals.addItems(id, listOf(shown.items[0], shown.items[0]))
        assertEquals(3, meals.get(id)?.items?.size)
        val copy = meals.save(shown.entity.copy(id = 0), shown.items)
        assertEquals(listOf(3, 2), listOf(id, copy).map { meals.get(it)?.items?.size })
    }

    @Test
    fun `a deleted meal comes back as the one that was logged before`() = runBlocking {
        val id = meals.saveFromDiary("Tea", listOf(servings(flapjack, 2.0).toEntry(today, 2), portion(100.0).toEntry(today, 2)))
        val before = assertNotNull(meals.get(id))
        meals.delete(id)
        assertNull(meals.asFood(before.key))
        meals.save(before.entity, before.items)
        assertEquals(before.items, meals.get(id)?.items)

        meals.change(id) { meal -> meal.copy(items = meal.items.drop(1)) }
        meals.addItems(id, listOf(before.items[0]), before = before.items[0].position)
        assertEquals(before.items.map { it.name }, meals.get(id)?.items?.map { it.name })
    }

    @Test
    fun `finding a product online again keeps the user's correction`() = runBlocking {
        val online = flapjack.copy(key = "off:5000000000000", barcode = "5000000000000")
        foods.keepOffline(online)
        foods.save(corrected.copy(key = online.key, barcode = online.barcode))
        foods.keepOffline(online)
        assertEquals(460.0, foods.get(online.key)!!.defaultState.per100.kcal)
    }

    @Test
    fun `raw and cooked are remembered separately`() = runBlocking {
        diary.add(portion(200.0, state = 0).toEntry(today, 2))
        diary.add(portion(150.0, state = 1).toEntry(today, 2))
        assertEquals(setOf("Raw", "Grilled"), diary.observeUsual(2).first().map { it.stateLabel }.toSet())
    }

    @Test
    fun `deleting a meal moves its food to the nearest one`() = runBlocking {
        val snacks = diary.meals().first { it.kind == MealKind.Snack }
        diary.add(portion(100.0).toEntry(today, snacks.id))
        diary.deleteMealMovingItsEntries(snacks)
        val entry = diary.observeDay(today).first().single()
        assertEquals("Lunch", diary.meals().first { it.id == entry.mealId }.name)
    }

    @Test
    fun `every setting is still there the next time the app opens`() = runBlocking {
        val changed = Settings(
            setupDone = true, goalKcal = 1850, goalProtein = 120, goalCarbs = 200, goalFat = 60, otherDays = setOf(DayOfWeek.SATURDAY), otherDaysKcal = 2300,
            earlierGoals = listOf(EarlierGoal(20_000, 1700, 100, 180, 55, setOf(DayOfWeek.SUNDAY), 2100)), goalWorkedOut = true, goalDecidedOn = 20_001, refusedGoalKcal = 1650,
            energyUnit = EnergyUnit.Kj, theme = ThemeMode.Dark, view = ViewStyle.Minimal, wallpaperColours = true, showRemaining = false,
            extraNutrients = setOf(ExtraNutrient.Salt), preferredState = StateKind.Cooked, suggestFoods = false, remindAbout = setOf(2, 4), remindedUntil = 1,
            voiceReply = false, photoEngine = PhotoEngine.Claude, claudeModel = ClaudeModel.Haiku, plateCm = 25, tares = listOf(Tare(380.0, isSure = true)), trackers = setOf(Tracker.Water), waterGoalMl = 2500,
            glassMl = 300, weightUnit = WeightUnit.Stones, goalWeightKg = 70.5, exerciseCounts = true, goalIncludesExercise = true, sex = Sex.Female, birthYear = 1990, heightCm = 171.5,
            activity = Activity.entries.last(), pace = Pace.entries.first(), healthSync = true, healthBody = true, healthExercise = true, lastHealthRead = 2,
            checkUpdates = false, lastUpdateCheck = 3, installUpdates = false, triedToInstall = "1.1", openedVersion = "1.0", backupFile = "content://drive/1", lastBackup = 4, backupFailed = true,
        )
        val everything = Json { encodeDefaults = true }
        val untouched = everything.encodeToJsonElement(Settings()).jsonObject
        assertEquals(emptyList(), everything.encodeToJsonElement(changed).jsonObject.filter { (name, value) -> value == untouched[name] }.keys.toList(), "Not covered here yet")
        settings.update { changed }
        assertEquals(changed, settings.current())
    }

    @Test
    fun `copying a day leaves the original alone`() = runBlocking {
        diary.add(portion(100.0).toEntry(today, 1))
        diary.add(portion(200.0).toEntry(today, 2))
        assertEquals(1, diary.copyDay(today, today.plusDays(1), onlyMealId = 2).size)
        assertEquals(2, diary.observeDay(today).first().size)
        assertEquals(200.0, diary.observeDay(today.plusDays(1)).first().single().grams)
    }

    @Test
    fun `several foods are moved to another day and back`() = runBlocking {
        diary.addAll(listOf(portion(100.0).toEntry(today, 1), portion(200.0).toEntry(today, 2), portion(300.0).toEntry(today, 2)))
        val (first, second, third) = diary.observeDay(today).first()
        val tomorrow = today.plusDays(1)
        diary.updateAll(listOf(first, second).map { it.copy(date = tomorrow.toEpochDay(), mealId = 3) })
        assertEquals(listOf(third), diary.observeDay(today).first())
        assertEquals(listOf(100.0, 200.0), diary.observeDay(tomorrow).first().map { it.grams })
        assertEquals(setOf(3L), diary.observeDay(tomorrow).first().map { it.mealId }.toSet())
        diary.updateAll(listOf(first, second))
        assertEquals(listOf(first, second, third), diary.observeDay(today).first())
    }

    @Test
    fun `a weighed pot spreads its energy over the cooked weight`() = runBlocking {
        val items = portion(400.0).toEntry(today, 0).toIngredients()
        val id = meals.save(SavedMealEntity(name = "Curry", servings = 2.0, cookedGrams = 300.0, updatedAt = 0), items)
        val food = assertNotNull(meals.asFood("meal:$id"))
        assertEquals(424.0 / 3, food.defaultState.per100.kcal, 1e-6)
        assertEquals(150.0, food.pieces.single().grams)
    }

    @Test
    fun `leftovers are offered until the dish is finished`() = runBlocking {
        val (breakfast, lunch, dinner) = listOf(1L to MealKind.Breakfast, 2L to MealKind.Lunch, 3L to MealKind.Dinner).map { (id, kind) -> id.also { diary.saveMeal(MealSlotEntity(id, kind.name, kind, 720)) } }
        val id = meals.save(SavedMealEntity(name = "Chilli", servings = 3.0, cookedGrams = null, updatedAt = 0), portion(600.0).toEntry(today, 0).toIngredients())
        val chilli = assertNotNull(foods.get("meal:$id"))
        val serving = { amount: Double -> Portion.initial(chilli, StateKind.AsEaten).copy(quantity = amount) }
        val offered = { meal: Long, days: Long -> runBlocking { mealOffers.forEmptyMeal(meal, today.plusDays(days)) }.map { offer -> Triple(offer.kind, offer.date, offer.entries.map { it.quantity }) } }

        diary.add(serving(1.0).toEntry(today, dinner))
        assertEquals(emptyList(), offered(lunch, 0))
        assertEquals(listOf(Triple(OfferKind.Leftover, today, listOf(1.0))), offered(lunch, 1))
        assertEquals(listOf(Triple(OfferKind.Leftover, today, listOf(1.0))), offered(dinner, 1))
        assertEquals(emptyList(), offered(breakfast, 1))

        diary.add(serving(1.5).toEntry(today.plusDays(1), lunch))
        assertEquals(listOf(Triple(OfferKind.Leftover, today, listOf(0.5))), offered(dinner, 2))
        diary.add(serving(0.5).toEntry(today.plusDays(2), dinner))
        assertEquals(emptyList(), offered(lunch, 3))
    }

    @Test
    fun `the foods that gave the most energy come first`() = runBlocking {
        diary.addAll(listOf(portion(100.0).toEntry(today, 1), portion(100.0).toEntry(today, 2), portion(50.0).toEntry(today.minusDays(1), 2), fried.toEntry(today.minusDays(9), 2)))
        diary.add(QuickCalories.entry("Canteen", Nutrients(700.0, 0.0, 0.0, 0.0), today, mealId = 2))
        assertEquals(listOf(FoodTotal("Canteen", 700.0), FoodTotal("Chicken breast", 265.0)), diary.observeByFood(today.minusDays(6), today).first())
    }

    @Test
    fun `a backup restores everything it saved`() = runBlocking {
        diary.add(portion(123.0).toEntry(today, 2))
        meals.saveFromDiary("Lunch", diary.observeDay(today).first())
        settings.update { it.copy(goalKcal = 1850) }
        val backup = Backup(database, settings, context.contentResolver)
        diary.add(fried.toEntry(today.minusDays(1), 2))
        database.suggestions().record("a", listOf("b"), taken = setOf("b"))
        val saved = backup.export()
        database.suggestions().record("a", listOf("b"), taken = setOf("c"))
        diary.delete(diary.observeDay(today).first().single())
        settings.update { it.copy(goalKcal = 1000) }
        backup.import(saved)
        assertEquals(123.0, diary.observeDay(today).first().single().grams)
        assertEquals(fried.cooking, diary.observeDay(today.minusDays(1)).first().single().cooking?.toPlan()?.cooking)
        assertEquals(1, database.suggestions().after("a").single().shown)
        assertEquals("Lunch", meals.observe().first().single().entity.name)
        assertEquals(1850, settings.current().goalKcal)
        assertFailsWith<IllegalArgumentException> { backup.import("{\"hello\": 1}") }
        assertEquals(1, diary.observeDay(today).first().size, "a bad file must not clear the diary")
    }

    private val oil = Addition(AdditionRole.Fat, "cofid:olive-oil", "Olive oil", Nutrients(899.0, 0.0, 0.0, 99.9), 10.0)
    private val salt = Addition(AdditionRole.Salt, "cofid:salt", "Salt", Nutrients(0.0, 0.0, 0.0, 0.0, salt = 98.25), 1.0)
    private val fried = portion(200.0).copy(cooking = Cooking(CookingMethod.StainlessSteel, splash = true, listOf(oil, salt)))

    @Test
    fun `what a food was cooked in counts and is remembered`() = runBlocking {
        val entry = assertNotNull(diary.entry(diary.add(fried.toEntry(today, 2))))
        assertEquals(212.0 + 89.9, entry.nutrients.kcal, 1e-6)
        assertEquals(212.0, entry.foodNutrients.kcal, 1e-6)
        assertEquals("Stainless steel pan, olive oil 10 g", entry.cookingText())
        val plan = foods.cookedBeforeNewestFirst(CookedAs.Poultry).single()
        assertEquals(fried.cooking, plan.cooking)
        assertEquals(200.0, plan.rawGrams)
        assertTrue(foods.cookedBeforeNewestFirst(CookedAs.Fish).isEmpty())
        assertTrue("\"Stainless steel pan; Splash of water; Olive oil 10 g; Salt 1 g\"" in Backup.csv(listOf(entry), emptyMap()))
    }

    @Test
    fun `a saved meal keeps the oil as its own ingredient`() = runBlocking {
        val meal = assertNotNull(meals.get(meals.saveFromDiary("Chicken", listOf(fried.toEntry(today, 2)))))
        assertEquals(listOf("Chicken breast", "Olive oil", "Salt"), meal.items.map { it.name })
        assertEquals(212.0 + 89.9, meal.total.kcal, 1e-6)
        assertEquals(211.0, meal.ingredientGrams)
    }

    @Test
    fun `suggestions count how often they were shown and taken`() = runBlocking {
        database.suggestions().record("cofid:egg", listOf("a", "b"), taken = setOf("b"))
        database.suggestions().record("cofid:egg", listOf("b"), taken = setOf("c"))
        assertEquals(mapOf("a" to (1 to 0), "b" to (2 to 1)), database.suggestions().after("cofid:egg").associate { it.candidate to (it.shown to it.taken) })
    }

    @Test
    fun `suggestions learn from the diary and from being passed over`() = runBlocking {
        val predictor = FoodPredictor(database, foods, settings)
        val breaded = assertNotNull(catalog.get("cofid:breaded-chicken"))
        val slaw = assertNotNull(catalog.get("cofid:coleslaw"))
        suspend fun log(food: Food, day: LocalDate, grams: Double = 60.0) = diary.add(Portion(food, food.defaultState, this@DiaryTest.grams, grams).toEntry(day, 3))
        suspend fun suggest() = predictor.suggest(today, 3, diary.observeDay(today).first())

        assertNull(suggest(), "an empty meal has no last food")
        log(breaded, today, 130.0)
        val first = assertNotNull(suggest())
        assertEquals(listOf("Oven chips", "Tortilla wrap"), first.foods.take(2).map { it.entry.name })
        assertEquals(150.0, first.foods.first().entry.grams)
        assertEquals("Medium wrap", first.foods[1].entry.measureLabel)

        predictor.learnBeforeLogging(today, 3, listOf(slaw.key))
        assertEquals(4, database.suggestions().after(breaded.key).count { it.shown == 1 })
        predictor.learnBeforeLogging(today, 3, listOf(slaw.key))
        assertEquals(4, database.suggestions().after(breaded.key).sumOf { it.shown }, "nothing was on screen the second time")

        for (back in 1L..5L) {
            log(breaded, today.minusDays(back))
            log(slaw, today.minusDays(back), 75.0)
        }
        val learned = assertNotNull(suggest()).foods.first()
        assertEquals("Coleslaw" to 5, learned.entry.name to learned.mealsWithBoth)
        assertEquals(75.0, learned.entry.grams, "one tap adds the usual amount")

        settings.update { it.copy(suggestFoods = false) }
        assertNull(suggest())
    }

    @Test
    fun `spreadsheet cells can't be mistaken for formulas`() {
        val row = portion(100.0).toEntry(today, 1).copy(name = "=HYPERLINK(\"x\")")
        assertTrue("\"'=HYPERLINK(\"\"x\"\")\"" in Backup.csv(listOf(row), mapOf(1L to "Lunch")))
    }

    @Test
    fun `health records replace themselves and never end in the future`() {
        val slot = MealSlotEntity(3, "Dinner", MealKind.Dinner, 18 * 60 + 30)
        val london = ZoneId.of("Europe/London")
        val entries = listOf(portion(100.0).toEntry(today, 3), portion(100.0, 1).toEntry(today, 3))
        val evening = HealthSync.record(today.toEpochDay(), slot, entries, 5, london, now = Instant.parse("2026-12-21T22:00:00Z"))
        assertEquals("calcounter-${today.toEpochDay()}-3", evening.metadata.clientRecordId)
        assertEquals(5, evening.metadata.clientRecordVersion)
        assertEquals(254.0, evening.energy!!.inKilocalories, 1e-6)
        assertEquals(Instant.parse("2026-12-21T18:30:00Z"), evening.startTime)
        val early = Instant.parse("2026-12-21T09:00:00Z")
        val morning = HealthSync.record(today.toEpochDay(), slot, entries, 6, london, now = early)
        assertEquals(early, morning.endTime)
        assertTrue(morning.startTime < morning.endTime)
    }

    @Test
    fun `changed days wait for Health Connect only when sync is on`() = runBlocking {
        diary.add(portion(100.0).toEntry(today, 1))
        assertTrue(database.health().pending().isEmpty())
    }

    @Test
    fun `Claude requests and replies`() {
        val request = ClaudeEstimator.requestBody("claude-opus-5-6", "What is this?", "AAAA")
        assertEquals("default", request["fallbacks"].toString().trim('"'))
        assertFalse("fallbacks" in ClaudeEstimator.requestBody("claude-haiku-5-5", "", ""))
        assertTrue("json_schema" in request["output_config"]!!.jsonObject["format"].toString())
        val item = """{"name":"rice","on_pack":"","number":0,"cooked":true,"grams_low":120,"grams":150,"grams_high":190,"kcal_per_100g":130,"protein_per_100g":2.6,"carbs_per_100g":28,"fat_per_100g":0.3}"""
        fun reply(stop: String, text: String) = """{"stop_reason":"$stop","content":[{"type":"thinking","thinking":""},{"type":"text","text":${kotlinx.serialization.json.JsonPrimitive(text)}}]}"""
        assertEquals(150.0, ClaudeEstimator.readReply(reply("end_turn", """{"items":[$item]}""")).single().grams)
        assertFailsWith<EstimateException> { ClaudeEstimator.readReply(reply("refusal", "")) }
        assertFailsWith<EstimateException> { ClaudeEstimator.readReply(reply("end_turn", "sorry")) }
    }

    @Test
    fun `versions are compared as numbers`() {
        assertTrue(Updates.isNewer("1.10.0", "1.9.3"))
        assertFalse(Updates.isNewer("1.0.0", "1.0.0"))
        assertFalse(Updates.isNewer("1.0", "1.0.1"))
    }
}
