package app.calcounter

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.calcounter.data.MealOffer
import app.calcounter.data.Portion
import app.calcounter.data.ReadItem
import app.calcounter.data.SavedMeal
import app.calcounter.data.SavedMealRepository.Companion.toItems
import app.calcounter.data.SuggestedFood
import app.calcounter.data.Suggestions
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.DayTotal
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealKind
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.db.SavedMealEntity
import app.calcounter.data.health.HealthStatus
import app.calcounter.data.settings.EnergyUnit
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.ThemeMode
import app.calcounter.data.settings.ViewStyle
import app.calcounter.domain.AdditionRole
import app.calcounter.domain.CookedAs
import app.calcounter.domain.Cooking
import app.calcounter.domain.CookingGuide
import app.calcounter.domain.CookingGuide.asAddition
import app.calcounter.domain.CookingMethod
import app.calcounter.domain.Food
import app.calcounter.domain.Goals
import app.calcounter.domain.MeasureCatalog
import app.calcounter.domain.Nutrients
import app.calcounter.domain.PhotoItem
import app.calcounter.domain.SaidFood
import app.calcounter.domain.SearchText
import app.calcounter.domain.SharedLink
import app.calcounter.domain.StateKind
import app.calcounter.ui.TabBar
import app.calcounter.ui.Target
import app.calcounter.ui.add.AddActions
import app.calcounter.ui.add.AddContent
import app.calcounter.ui.add.AddNavigation
import app.calcounter.ui.add.Hit
import app.calcounter.ui.add.ReadActions
import app.calcounter.ui.add.ReadMeal
import app.calcounter.ui.add.SearchState
import app.calcounter.ui.add.ShelfState
import app.calcounter.ui.diary.DiaryActions
import app.calcounter.ui.diary.DiaryContent
import app.calcounter.ui.diary.DiaryMeal
import app.calcounter.ui.diary.DiaryNavigation
import app.calcounter.ui.diary.DiaryState
import app.calcounter.ui.diary.PlaceSheet
import app.calcounter.ui.diary.QuickCaloriesForm
import app.calcounter.ui.food.CookingActions
import app.calcounter.ui.food.CookingChoices
import app.calcounter.ui.food.CookingSection
import app.calcounter.ui.food.FoodDraft
import app.calcounter.ui.food.FoodEditorContent
import app.calcounter.ui.food.PortionActions
import app.calcounter.ui.food.PortionContent
import app.calcounter.ui.food.PortionNavigation
import app.calcounter.ui.food.PortionState
import app.calcounter.ui.link.LinkContent
import app.calcounter.ui.link.LinkState
import app.calcounter.ui.meals.LibraryContent
import app.calcounter.ui.meals.LibraryNavigation
import app.calcounter.ui.meals.LibraryState
import app.calcounter.ui.meals.RecipeActions
import app.calcounter.ui.meals.RecipeContent
import app.calcounter.ui.meals.RecipeInput
import app.calcounter.ui.meals.RecipeState
import app.calcounter.ui.meals.SavedMealActions
import app.calcounter.ui.meals.SavedMealContent
import app.calcounter.ui.photo.Guess
import app.calcounter.ui.photo.PhotoContent
import app.calcounter.ui.photo.PhotoState
import app.calcounter.ui.scan.BarcodeActions
import app.calcounter.ui.scan.BarcodePanel
import app.calcounter.ui.scan.BasketReview
import app.calcounter.ui.scan.ScanMode
import app.calcounter.ui.scan.ScanState
import app.calcounter.ui.settings.AboutScreen
import app.calcounter.ui.settings.FirstRun
import app.calcounter.ui.settings.GoalsScreen
import app.calcounter.ui.settings.SettingsActions
import app.calcounter.ui.settings.SettingsContent
import app.calcounter.ui.settings.SettingsState
import app.calcounter.ui.theme.CalCounterTheme
import app.calcounter.ui.theme.LocalLook
import app.calcounter.ui.trends.Span
import app.calcounter.ui.trends.TrendsContent
import app.calcounter.ui.trends.TrendsState
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.time.LocalDate
import kotlin.math.sin
import kotlin.test.Test
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Draws every screen with real catalogue data. Images are written when run through `recordRoborazziDebug`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val catalog = FoodCatalog { File("src/main/assets/foods.db") }
    private val today: LocalDate = LocalDate.now()
    private val slots = listOf(
        MealSlotEntity(1, "Breakfast", MealKind.Breakfast, 480), MealSlotEntity(2, "Lunch", MealKind.Lunch, 765),
        MealSlotEntity(4, "Snacks", MealKind.Snack, 930), MealSlotEntity(3, "Dinner", MealKind.Dinner, 1110),
    )

    private fun food(query: String): Food = runBlocking { catalog.search(SearchText.queryWords(query)).hits.map { it.food }.first { food -> query.split(' ').all { it in food.name.lowercase() } } }

    private var nextId = 1L

    private fun entry(query: String, meal: Long, quantity: Double, measure: String = "g", kind: StateKind? = null): DiaryEntryEntity {
        val food = food(query)
        val state = food.states.firstOrNull { it.kind == kind } ?: food.defaultState
        val measures = MeasureCatalog.forFood(food, state)
        return Portion(food, state, measures.first { it.isWeight && measure == "g" || it.label.contains(measure, true) && measure != "g" }, quantity).toEntry(today, meal).copy(id = nextId++)
    }

    private val entries by lazy {
        listOf(
            entry("porridge oats", 1, 50.0), entry("milk, semi", 1, 200.0), entry("banana", 1, 1.0, "medium"),
            entry("chicken breast", 2, 180.0, kind = StateKind.Uncooked), entry("white rice, basmati", 2, 210.0, kind = StateKind.Cooked), entry("broccoli", 2, 90.0),
            entry("almonds", 4, 1.0, "handful"),
        )
    }

    /** Each screen in both views and both themes. */
    private fun shoot(name: String, content: @Composable () -> Unit) {
        var theme by mutableStateOf(ThemeMode.Light)
        var view by mutableStateOf(ViewStyle.Full)
        compose.setContent { CalCounterTheme(theme, view = view) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() } } }
        for (style in ViewStyle.entries) for (mode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            view = style
            theme = mode
            val suffix = listOfNotNull("minimal".takeIf { style == ViewStyle.Minimal }, mode.name.lowercase()).joinToString("-")
            compose.onRoot().captureRoboImage("build/screens/$name-$suffix.png")
        }
    }

    private val week by lazy { (0L..6L).associate { today.minusDays(it) to listOf(1620.0, 2080.0, 1890.0, 2310.0, 0.0, 1750.0, 2010.0)[it.toInt()] } }

    @Test
    fun diary() = shoot("diary") {
        Column {
            Box(Modifier.weight(1f)) {
                DiaryContent(
                    DiaryState(today, today, slots.map { slot -> DiaryMeal(slot, entries.filter { it.mealId == slot.id }) }, Settings(goalKcal = 2150, goalProtein = 140), week),
                    DiaryActions(), DiaryNavigation({ _, _, _ -> }, {}, {}, {}),
                )
            }
            TabBar(0) {}
        }
    }

    @Test
    fun diaryOver() = shoot("diary-over") {
        DiaryContent(
            DiaryState(today.minusDays(1), today, slots.map { slot -> DiaryMeal(slot, entries.filter { it.mealId == slot.id }) }, Settings(goalKcal = 900), week),
            DiaryActions(), DiaryNavigation({ _, _, _ -> }, {}, {}, {}),
        )
    }

    @Test
    fun diaryEmpty() = shoot("diary-empty") {
        DiaryContent(
            DiaryState(today, today, slots.map { DiaryMeal(it, emptyList()) }, Settings(goalKcal = 2150), week), DiaryActions(), DiaryNavigation({ _, _, _ -> }, {}, {}, {}),
            offers = mapOf(1L to MealOffer(1, true, today.minusDays(1), entries.take(3)), 2L to MealOffer(2, false, today.minusDays(1), entries.subList(3, 6))),
        )
    }

    @Test
    fun quickCalories() = shoot("quick-calories") {
        Column(Modifier.padding(top = 24.dp)) { QuickCaloriesForm("Work canteen", Nutrients(640.0, 28.0, 0.0, 0.0), EnergyUnit.Kcal) { _, _ -> } }
    }

    private val addNavigation = AddNavigation({}, { _, _, _ -> }, {}, {}, { _, _ -> })

    @Test
    fun add() = shoot("add") {
        AddContent(
            Target(today.toEpochDay(), 2), slots, SearchState(), ShelfState(entries, listOf(food("banana")), ready = true), null, 0.0, false, addNavigation, AddActions(),
            MealOffer(2, true, today.minusDays(1), entries.subList(3, 6)),
        )
    }

    /** A whole meal in one line, with a word nobody knows and calories that were just stated. */
    @Test
    fun addMeal() {
        val items = listOf(entries[3], entries[4]).map { entry -> found(entry.name, entry.grams) } + ReadItem.Calories(SaidFood("dessert", kcal = 300.0), "Dessert", 300.0) + ReadItem.Unknown(SaidFood("gran's chutney"), emptyList())
        val text = "180g grilled chicken, 210g boiled rice, dessert 300 kcal, gran's chutney"
        shoot("add-meal") {
            AddContent(Target(today.toEpochDay(), 2), slots, SearchState(text, text, meal = ReadMeal(items)), ShelfState(ready = true), null, 0.0, false, addNavigation, AddActions())
        }
    }

    private fun found(name: String, grams: Double, kind: StateKind = StateKind.Cooked): ReadItem.Found {
        val food = food(name.lowercase())
        return ReadItem.Found(SaidFood(name.lowercase()), Portion(food, food.states.firstOrNull { it.kind == kind } ?: food.defaultState, MeasureCatalog.forFood(food, food.defaultState).first { it.isWeight }, grams), emptyList())
    }

    private fun suggestions(meal: Long, after: DiaryEntryEntity) = Suggestions(
        today, meal, after,
        listOf(entry("oven chips", meal, 150.0), entry("tortilla wrap", meal, 1.0, "medium"), entry("lettuce", meal, 40.0), entry("mayonnaise", meal, 15.0)).map { SuggestedFood(it, 3) },
    )

    @Test
    fun addNext() {
        val after = entry("breaded chicken", 3, 130.0)
        shoot("add-next") {
            AddContent(Target(today.toEpochDay(), 3), slots, SearchState(), ShelfState(entries, ready = true), suggestions(3, after), 304.0, false, addNavigation, AddActions())
        }
    }

    @Test
    fun diaryNext() {
        val cooked = cooking("chicken breast", CookingMethod.StainlessSteel, "180", CookedAs.Poultry) { cooking -> cooking.with(addition("butter", AdditionRole.Baste, 15.0)) }
        val chicken = cooked.portion!!.toEntry(today, 2).copy(id = nextId++)
        shoot("diary-next") {
            DiaryContent(
                DiaryState(today, today, slots.map { slot -> DiaryMeal(slot, if (slot.id == 2L) listOf(chicken) else entries.filter { it.mealId == slot.id && slot.id == 1L }) }, Settings(goalKcal = 2150)),
                DiaryActions(), DiaryNavigation({ _, _, _ -> }, {}, {}, {}), suggestions(2, chicken),
            )
        }
    }

    private val pantry by lazy { runBlocking { (CookingGuide.fats + CookingGuide.SALT + CookingGuide.PEPPER + CookingGuide.sauces).mapNotNull { catalog.get(it) }.associateBy { it.key } } }

    private fun addition(slug: String, role: AdditionRole, grams: Double) = pantry.getValue("cofid:$slug").asAddition(role, grams)

    private fun cooking(query: String, method: CookingMethod, amount: String, type: CookedAs, change: (Cooking) -> Cooking = { it }): PortionState {
        val portion = portion(query, StateKind.Uncooked, "g", amount)
        val plan = CookingGuide.plan(type, method, portion.state, amount.toDouble(), emptyList(), pantry)
        return portion.copy(cooking = CookingChoices(type, plan.copy(cooking = change(plan.cooking)), pantry = pantry))
    }

    private fun shootCooking(name: String, state: PortionState) = shoot(name) { Column(Modifier.padding(top = 24.dp)) { CookingSection(state, CookingActions()) } }

    @Test
    fun cookingChicken() = shootCooking("cooking-chicken", cooking("chicken breast", CookingMethod.StainlessSteel, "180", CookedAs.Poultry) { it.copy(splash = true) })

    @Test
    fun cookingSteak() = shootCooking(
        "cooking-steak",
        cooking("rump steak", CookingMethod.CastIron, "225", CookedAs.Steak) { it.with(addition("butter", AdditionRole.Baste, 15.0)).with(addition("mustard", AdditionRole.Sauce, 5.0)) },
    )

    @Test
    fun cookingNotSaid() = shootCooking("cooking-none", cooking("salmon fillet", CookingMethod.NonStick, "130", CookedAs.Fish).let { it.copy(cooking = it.cooking!!.copy(plan = null)) })

    @Test
    fun search() {
        val hits = runBlocking { catalog.search(SearchText.queryWords("chicken breast")).hits.sortedByDescending { it.prior }.map { it.food }.take(9) }
        shoot("search") {
            AddContent(Target(today.toEpochDay(), 2), slots, SearchState("180g chicken breast", "180g chicken breast", "chicken breast", hits.map { hit(it, 180.0) }), ShelfState(), null, 0.0, false, addNavigation, AddActions())
        }
    }

    private fun hit(food: Food, grams: Double) = Hit(food, Portion(food, food.defaultState, MeasureCatalog.forFood(food, food.defaultState).first { it.isWeight }, grams))

    private fun portion(query: String, kind: StateKind?, measure: String, amount: String): PortionState {
        val food = food(query)
        val state = food.states.firstOrNull { it.kind == kind } ?: food.defaultState
        val measures = MeasureCatalog.forFood(food, state)
        return PortionState(food, state, measures, measures.first { it.isWeight && measure == "g" || it.label.contains(measure, true) && measure != "g" }, amount, Target(today.toEpochDay(), 2), slots)
    }

    @Test
    fun portionRaw() = shoot("portion-raw") { PortionContent(portion("chicken breast", StateKind.Uncooked, "g", "180"), true, PortionNavigation({}, {}, {}), PortionActions()) }

    @Test
    fun portionSpoon() = shoot("portion-spoon") { PortionContent(portion("white rice, basmati", StateKind.Cooked, "large serving spoon", "2"), false, PortionNavigation({}, {}, {}), PortionActions()) }

    @Test
    fun editor() = shoot("editor") {
        FoodEditorContent(FoodDraft(name = "Overnight oats", brand = "Moma", kcal = "384", fat = "7.2", saturates = "1.1", carbs = "62", sugar = "16", fibre = "7.9", protein = "31", salt = "0.05", barcode = "5060123456789"), {}, {}, {}, {}, null)
    }

    @Test
    fun library() = shoot("library") {
        LibraryContent(LibraryState(listOf(SavedMeal(SavedMealEntity(1, "Chicken and rice", 2.0, 620.0, 0), entries.take(5).flatMap { it.toItems() })), listOf(food("banana"))), LibraryNavigation({}, {}, {}), {}) {}
    }

    @Test
    fun savedMeal() = shoot("saved-meal") {
        SavedMealContent(SavedMeal(SavedMealEntity(1, "Chicken and rice", 2.0, null, 0), entries.subList(3, 6).flatMap { it.toItems() }.mapIndexed { i, item -> item.copy(id = i.toLong()) }), SavedMealActions())
    }

    @Test
    fun trends() = shoot("trends") {
        val days = (0L..29L).filter { it != 11L }.map { DayTotal(today.toEpochDay() - it, 1950 + 320 * sin(it * 1.7), 120.0, 210.0, 65.0) }.reversed()
        TrendsContent(TrendsState(Span.Month, today, days, Settings(goalKcal = 2000)), {}, {})
    }

    @Test
    fun settings() = shoot("settings") { SettingsContent(SettingsState(Settings(healthSync = true), slots, HealthStatus.Ready, false), SettingsActions()) }

    @Test
    fun goals() = shoot("goals") { GoalsScreen(Goals.Default, null) {} }

    @Test
    fun firstRun() = shoot("first-run") { GoalsScreen(Goals.Default, null, FirstRun(if (LocalLook.current.isMinimal) ViewStyle.Minimal else ViewStyle.Full) {}) {} }

    @Test
    fun about() = shoot("about") { AboutScreen {} }

    @Test
    fun photo() = shoot("photo") {
        val chicken = food("chicken breast")
        val rice = PhotoItem("White rice", "white rice", true, 140.0, 180.0, 230.0, 130.0, 2.7, 28.0, 0.3)
        val meat = PhotoItem("Grilled chicken", "chicken breast", true, 110.0, 140.0, 175.0, 150.0, 31.0, 0.0, 2.5)
        PhotoContent(PhotoState(guesses = listOf(Guess(meat, chicken to chicken.states[1]), Guess(rice, null))), "", {}, {}, {}, { _, _ -> }, {}, {})
    }

    @Test
    fun recipe() {
        val raw = listOf("beef mince, lean" to 500.0, "chopped tomatoes" to 800.0, "onions" to 150.0, "red pepper" to 100.0).map { (name, grams) -> found(name, grams, StateKind.Uncooked) }
        val items = raw.dropLast(1) + found("kidney beans", 240.0) + raw.last().copy(isGuess = true) + ReadItem.Unknown(SaidFood("chipotle paste"))
        shoot("recipe") { RecipeContent(RecipeState("Chilli con carne", "4", listOf("salt", "boiling water", "parsley"), 312.0, ready = true), ReadMeal(items), RecipeActions()) }
    }

    @Test
    fun recipeInput() = shoot("recipe-input") { Column(Modifier.padding(top = 20.dp)) { RecipeInput({}, {}) } }

    @Test
    fun diarySelecting() = shoot("diary-selecting") {
        DiaryContent(
            DiaryState(today, today, slots.map { slot -> DiaryMeal(slot, entries.filter { it.mealId == slot.id }) }, Settings(goalKcal = 2150)),
            DiaryActions(), DiaryNavigation({ _, _, _ -> }, {}, {}, {}), initiallyChosen = listOf(entries[0].id, entries[1].id, entries[4].id),
        )
    }

    @Test
    fun place() = shoot("place") {
        Column(Modifier.padding(top = 20.dp)) { PlaceSheet(3, DiaryState(today.minusDays(4), today, slots.map { DiaryMeal(it, emptyList()) }, Settings())) {} }
    }

    @Test
    fun scanSeveral() {
        val basket = ReadMeal(listOf(found("natural yogurt, whole", 150.0), found("muesli", 45.0), found("orange juice", 200.0)))
        shoot("scan-several") {
            CalCounterTheme(ThemeMode.Dark) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    Column(Modifier.fillMaxSize().background(Color.Black).padding(20.dp), Arrangement.spacedBy(40.dp, Alignment.Bottom)) {
                        val gathering = ScanState(ScanMode.Barcode, isGathering = true)
                        BarcodePanel(ScanState(ScanMode.Barcode), ReadMeal(emptyList()), BarcodeActions(gather = {}))
                        BarcodePanel(gathering.copy(barcode = "5000000000001", outcome = ScanState.Outcome.NotFound), basket, BarcodeActions())
                        BarcodePanel(gathering.copy(latest = basket.items[1] as ReadItem.Found), basket, BarcodeActions())
                    }
                }
            }
        }
    }

    @Test
    fun scanReview() = shoot("scan-review") {
        BasketReview(Target(today.toEpochDay(), 1), slots, ReadMeal(listOf(found("natural yogurt, whole", 150.0), found("muesli", 45.0))), ReadActions(), {}, {}, {})
    }

    @Test
    fun link() = shoot("link") {
        LinkContent(LinkState(SharedLink("https://www.ocado.com/products/x", "Ocado", "Heinz Beanz"), listOf(food("baked beans")), gaveUp = true), {}, {}, {}, {}) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer))
        }
    }
}
