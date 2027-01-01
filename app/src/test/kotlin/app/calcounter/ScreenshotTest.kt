package app.calcounter

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.view.children
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import app.calcounter.data.BodyDay
import app.calcounter.data.Fits
import app.calcounter.data.GoalCheck
import app.calcounter.data.GoalOffer
import app.calcounter.data.KnownCalories
import app.calcounter.data.MealContents
import app.calcounter.data.MealOffer
import app.calcounter.data.OfferKind
import app.calcounter.data.Portion
import app.calcounter.data.QuickCalories
import app.calcounter.data.ReadItem
import app.calcounter.data.SavedMeal
import app.calcounter.data.SavedMealRepository.Companion.toIngredients
import app.calcounter.data.SuggestedFood
import app.calcounter.data.Suggestions
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.DayTotal
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.ExerciseEntity
import app.calcounter.data.db.FoodTotal
import app.calcounter.data.db.MealKind
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.db.SavedMealEntity
import app.calcounter.data.db.WaterEntity
import app.calcounter.data.db.WeighInEntity
import app.calcounter.data.health.HealthLink
import app.calcounter.data.health.HealthState
import app.calcounter.data.photo.PhotoEstimator
import app.calcounter.data.photo.PhotoFoods
import app.calcounter.data.remote.AppUpdate
import app.calcounter.data.scaled
import app.calcounter.data.settings.EnergyUnit
import app.calcounter.data.settings.PhotoEngine
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.ThemeMode
import app.calcounter.data.settings.Tracker
import app.calcounter.data.settings.ViewStyle
import app.calcounter.domain.Activity
import app.calcounter.domain.AdditionRole
import app.calcounter.domain.CookedAs
import app.calcounter.domain.Cooking
import app.calcounter.domain.CookingGuide
import app.calcounter.domain.CookingGuide.asAddition
import app.calcounter.domain.CookingMethod
import app.calcounter.domain.Distance
import app.calcounter.domain.EnergyNeed
import app.calcounter.domain.Exercise
import app.calcounter.domain.Food
import app.calcounter.domain.MeasureCatalog
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Pace
import app.calcounter.domain.Recipe
import app.calcounter.domain.SaidAmount
import app.calcounter.domain.SaidFood
import app.calcounter.domain.SearchText
import app.calcounter.domain.SeenFood
import app.calcounter.domain.Sex
import app.calcounter.domain.SharedLink
import app.calcounter.domain.StateKind
import app.calcounter.domain.Tare
import app.calcounter.domain.TextBox
import app.calcounter.domain.WeightUnit
import app.calcounter.domain.total
import app.calcounter.problems.Problem
import app.calcounter.remind.LoggedMeal
import app.calcounter.ui.TabBar
import app.calcounter.ui.Target
import app.calcounter.ui.add.AddActions
import app.calcounter.ui.add.AddContent
import app.calcounter.ui.add.AddNavigation
import app.calcounter.ui.add.Hit
import app.calcounter.ui.add.MealDraft
import app.calcounter.ui.add.ReadActions
import app.calcounter.ui.add.ReadMeal
import app.calcounter.ui.add.SearchState
import app.calcounter.ui.add.Shelf
import app.calcounter.ui.add.ShelfState
import app.calcounter.ui.body.BodyActions
import app.calcounter.ui.body.ExerciseForm
import app.calcounter.ui.body.ExerciseList
import app.calcounter.ui.body.RecordedExercise
import app.calcounter.ui.body.TrackerCard
import app.calcounter.ui.body.WaterForm
import app.calcounter.ui.body.WaterPlan
import app.calcounter.ui.body.WeightForm
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.LocalTares
import app.calcounter.ui.components.Tares
import app.calcounter.ui.diary.DayEnergy
import app.calcounter.ui.diary.DayNutrient
import app.calcounter.ui.diary.DayNutrients
import app.calcounter.ui.diary.DiaryActions
import app.calcounter.ui.diary.DiaryContent
import app.calcounter.ui.diary.DiaryMeal
import app.calcounter.ui.diary.DiaryNavigation
import app.calcounter.ui.diary.DiaryState
import app.calcounter.ui.diary.MonthView
import app.calcounter.ui.diary.PlaceSheet
import app.calcounter.ui.diary.QuickCaloriesForm
import app.calcounter.ui.diary.ScaleSheet
import app.calcounter.ui.diary.Selection
import app.calcounter.ui.food.Basis
import app.calcounter.ui.food.CookingActions
import app.calcounter.ui.food.CookingChoices
import app.calcounter.ui.food.CookingSection
import app.calcounter.ui.food.CorrectionCard
import app.calcounter.ui.food.DiaryCorrection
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
import app.calcounter.ui.meals.RecipePhotoContent
import app.calcounter.ui.meals.RecipePhotoState
import app.calcounter.ui.meals.RecipeState
import app.calcounter.ui.meals.SavedMealActions
import app.calcounter.ui.meals.SavedMealContent
import app.calcounter.ui.meals.SavedMealState
import app.calcounter.ui.photo.PhotoActions
import app.calcounter.ui.photo.PhotoContent
import app.calcounter.ui.photo.PhotoState
import app.calcounter.ui.scan.BarcodeActions
import app.calcounter.ui.scan.BarcodePanel
import app.calcounter.ui.scan.BasketReview
import app.calcounter.ui.scan.ScanMode
import app.calcounter.ui.scan.ScanState
import app.calcounter.ui.settings.AboutScreen
import app.calcounter.ui.settings.AfterAProblem
import app.calcounter.ui.settings.FirstRun
import app.calcounter.ui.settings.GoalsScreen
import app.calcounter.ui.settings.GoalsStart
import app.calcounter.ui.settings.ProblemsContent
import app.calcounter.ui.settings.SettingsActions
import app.calcounter.ui.settings.SettingsList
import app.calcounter.ui.settings.SettingsNavigation
import app.calcounter.ui.settings.SettingsPage
import app.calcounter.ui.settings.SettingsPageContent
import app.calcounter.ui.settings.SettingsState
import app.calcounter.ui.settings.UpdateContent
import app.calcounter.ui.settings.VoiceHelpScreen
import app.calcounter.ui.theme.CalCounterTheme
import app.calcounter.ui.theme.LocalLook
import app.calcounter.ui.trends.NeedCard
import app.calcounter.ui.trends.Span
import app.calcounter.ui.trends.TopFoods
import app.calcounter.ui.trends.TrendsContent
import app.calcounter.ui.trends.TrendsState
import app.calcounter.ui.trends.WeightCard
import app.calcounter.update.UpdateStep
import app.calcounter.voice.Change
import app.calcounter.voice.DaySoFar
import app.calcounter.voice.Heard
import app.calcounter.voice.LoggedChange
import app.calcounter.voice.LoggedFood
import app.calcounter.voice.NothingToRemove
import app.calcounter.voice.VoiceActions
import app.calcounter.voice.VoiceCard
import app.calcounter.voice.VoiceState
import app.calcounter.widget.TodayWidget
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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

    private fun menu(slug: String): Food = runBlocking { catalog.get(Food.MENU + slug)!! }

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

    /** Each screen in both views and both themes, with its list scrolled as far as [scrollTo]. */
    private fun shoot(name: String, scrollTo: String? = null, typing: Boolean = false, first: () -> Unit = {}, content: @Composable () -> Unit) {
        var theme by mutableStateOf(ThemeMode.Light)
        var view by mutableStateOf(ViewStyle.Full)
        var textSize by mutableFloatStateOf(1f)
        var zoom by mutableFloatStateOf(1f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density * zoom, textSize)) {
                CalCounterTheme(theme, view = view) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() } }
            }
        }
        if (typing) compose.onNode(hasSetTextAction()).requestFocus()
        first()
        fun picture(suffix: String) {
            if (scrollTo != null) compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(scrollTo))
            compose.waitForIdle()
            // The handles of the text cursor are roots of their own.
            (if (typing) compose.onAllNodes(isRoot()).onFirst() else compose.onRoot()).captureRoboImage("build/screens/$name-$suffix.png")
            assertEquals(emptyList(), textsCutShort(), "$name-$suffix")
        }
        for (style in ViewStyle.entries) {
            val minimal = if (style == ViewStyle.Minimal) "minimal-" else ""
            view = style
            for (mode in listOf(ThemeMode.Dark, ThemeMode.Light)) {
                theme = mode
                picture(minimal + mode.name.lowercase())
            }
            textSize = 1.5f
            picture(minimal + "large")
            textSize = 1f
            zoom = LARGEST_SCREEN_ZOOM
            picture(minimal + "zoomed")
            zoom = 1f
        }
    }

    private fun textsCutShort(): List<String> = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { node ->
        val text = buildList { node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(this) }.firstOrNull()
        text?.layoutInput?.text?.text.takeIf { text != null && (text.multiParagraph.didExceedMaxLines || (0 until text.lineCount).any(text::isLineEllipsized)) }
    }

    private val week by lazy { (0L..6L).associate { today.minusDays(it) to DayEnergy(listOf(1620.0, 2080.0, 1890.0, 2310.0, 0.0, 1750.0, 2010.0)[it.toInt()]) } }

    private val run = ExerciseEntity(1, today.toEpochDay(), Exercise.Running, 32, 341.0, 1, "Samsung Health")
    private val weights = ExerciseEntity(2, today.toEpochDay(), Exercise.Strength, 45, 147.0, 2)
    private val weighIn = WeighInEntity(today.toEpochDay(), 78.4, 0)
    private val body = BodyDay(1250, listOf(run, weights), weighIn)

    @Test
    fun diary() = shoot("diary") { DiaryToday() }

    /** The numbers at the top are halfway under the bar. */
    @Test
    fun diaryScrolled() = shoot("diary-scrolled", first = { page().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 560f) } }) { DiaryToday() }

    private fun page() = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))

    @Composable
    private fun DiaryToday() {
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

    private fun diaryWith(offer: GoalOffer, settings: Settings): @Composable () -> Unit = {
        DiaryContent(
            DiaryState(today, today, slots.map { slot -> DiaryMeal(slot, entries.filter { it.mealId == slot.id }) }, settings, week, goalOffer = offer),
            DiaryActions(), DiaryNavigation({ _, _, _ -> }, {}, {}, {}),
        )
    }

    private val answers = Settings(goalKcal = 2040, sex = Sex.Male, birthYear = today.year - 34, heightCm = 178.0, pace = Pace.Lose, weightUnit = WeightUnit.Kilograms)

    @Test
    fun goalActivity() = shoot("goal-activity", content = diaryWith(GoalCheck.offer(answers, 78.4, emptyList(), null, today)!!, answers))

    @Test
    fun goalMeasured() = shoot("goal-measured", content = diaryWith(GoalCheck.offer(answers, 78.4, emptyList(), EnergyNeed.Measured(2380, 90, firstDay = 1, lastDay = 27), today)!!, answers))

    @Test
    fun diaryOver() = shoot("diary-over") {
        DiaryContent(
            DiaryState(today.minusDays(1), today, slots.map { slot -> DiaryMeal(slot, entries.filter { it.mealId == slot.id }) }, Settings(goalKcal = 900), week),
            DiaryActions(), DiaryNavigation({ _, _, _ -> }, {}, {}, {}),
        )
    }

    private val leftoverChilli by lazy {
        val dish = SavedMeal(SavedMealEntity(1, "Chilli", 4.0, 1650.0, 0), entries.subList(3, 6).flatMap { it.scaled(4.0).toIngredients() }).toFood()!!
        MealOffer(2, OfferKind.Leftover, today.minusDays(1), listOf(Portion.initial(dish, StateKind.AsEaten).toEntry(today, 2)))
    }

    @Test
    fun diaryEmpty() = shoot("diary-empty") {
        DiaryContent(
            DiaryState(today, today, slots.map { DiaryMeal(it, emptyList()) }, Settings(goalKcal = 2150), week), DiaryActions(), DiaryNavigation({ _, _, _ -> }, {}, {}, {}),
            offers = mapOf(1L to MealOffer(1, OfferKind.Usual, today.minusDays(1), entries.take(3)), 2L to leftoverChilli, 3L to MealOffer(3, OfferKind.Earlier, today.minusDays(1), entries.subList(3, 6))),
        )
    }

    private fun shootNutrients(name: String, opened: DayNutrient, day: List<DiaryEntryEntity>) = shoot(name) {
        InSheet { DayNutrients("Nutrients", day, Settings(goalProtein = 140).goalsOn(today), opened) }
    }

    @Test
    fun nutrients() = shootNutrients("nutrients", DayNutrient.Protein, entries)

    @Test
    fun nutrientsOver() = shootNutrients(
        "nutrients-over", DayNutrient.Salt,
        entries + QuickCalories.entry("Work canteen", Nutrients(640.0, 28.0, 0.0, 0.0), today, mealId = 2) + entry("bacon", 1, 1.0, "rasher").let { it.copy(nutrients = it.nutrients.copy(salt = 5.4)) },
    )

    @Test
    fun quickCaloriesGuessed() = shoot("quick-calories-guessed") {
        Column(Modifier.padding(top = 24.dp)) { QuickCaloriesForm(fishAndChips, EnergyUnit.Kcal, action = "Save calories") {} }
    }

    private val fishAndChips = KnownCalories("Fish and chips", Nutrients(1240.0, 37.0, 127.0, 62.0), isRestGuessed = true)

    @Test
    fun quickCalories() = shoot("quick-calories") {
        Column(Modifier.padding(top = 24.dp)) { QuickCaloriesForm(KnownCalories("Work canteen", Nutrients(640.0, 28.0, 0.0, 0.0)), EnergyUnit.Kcal) {} }
    }

    private val addNavigation = AddNavigation({}, { _, _, _ -> }, {}, {}, { _, _ -> })

    @Test
    fun add() = shoot("add") {
        AddContent(
            Target(today.toEpochDay(), 2), slots, SearchState(), ShelfState(entries, ready = true), null, 0.0, false, addNavigation, AddActions(),
            listOf(MealOffer(2, OfferKind.Usual, today.minusDays(1), entries.subList(3, 6)), leftoverChilli),
        )
    }

    @Test
    fun addFavourites() = shoot("add-favourites") {
        val favourites = listOf(hit(food("chicken breast"), 180.0), hit(food("banana"), 120.0), hit(food("greek yogurt"), 150.0))
        AddContent(Target(today.toEpochDay(), 2), slots, SearchState(), ShelfState(entries, favourites, ready = true), null, 0.0, false, addNavigation, AddActions(), startOn = Shelf.Favourites)
    }

    @Test
    fun addFits() = shoot("add-fits") {
        val foods = listOf(entry("greek yogurt", 3, 150.0), entry("king prawns", 3, 120.0), entry("banana", 3, 1.0, "medium"), entry("broccoli", 3, 80.0))
        AddContent(
            Target(today.toEpochDay(), 3), slots, SearchState(), ShelfState(entries, ready = true), null, 0.0, false, addNavigation, AddActions(),
            fits = Fits(today, slots.first { it.id == 3L }, 912.0, 744.0, 41.0, slots.filter { it.name == "Snacks" }, listOf(MealOffer(3, OfferKind.Earlier, today.minusDays(3), entries.subList(3, 6)), MealOffer(3, OfferKind.Earlier, today.minusDays(9), entries.subList(2, 5))), foods, emptyList()),
            startOn = Shelf.Fits,
        )
    }

    @Test
    fun addMeal() {
        val items = listOf(entries[3], entries[4]).map { entry -> found(entry.name, entry.grams) } + ReadItem.Calories(SaidFood("fish and chips", kcal = 1240.0), "Fish and chips", Nutrients(1240.0, 55.0, 118.0, 60.0)) + ReadItem.Unknown(SaidFood("gran's chutney"), emptyList())
        val text = "180g grilled chicken, 210g boiled rice, fish and chips 1240 kcal, gran's chutney"
        shoot("add-meal") {
            AddContent(Target(today.toEpochDay(), 2), slots, SearchState(text, text, meal = ReadMeal(items)), ShelfState(ready = true), null, 0.0, false, addNavigation, AddActions())
        }
    }

    @Test
    fun addFromPlace() = shoot("add-from-place") {
        val burgers = listOf(hit(food("cheeseburger homemade"), 205.0), hit(food("bacon cheeseburger"), 225.0))
        AddContent(Target(today.toEpochDay(), 2), slots, SearchState("five guys cheeseburger", "five guys cheeseburger", results = burgers, placeWithoutMenu = "Five Guys"), ShelfState(ready = true), null, 0.0, false, addNavigation, AddActions())
    }

    @Test
    fun addMealSides() {
        val items = listOf(found("Chicken breast, skinless", 180.0), found("Peas, frozen", 80.0), found("Oven chips", 150.0))
        val text = "180g grilled chicken, peas"
        shoot("add-meal-sides") {
            AddContent(
                Target(today.toEpochDay(), 3), slots, SearchState(text, text, meal = ReadMeal(items)), ShelfState(ready = true), null, 0.0, false, addNavigation, AddActions(),
                goesWithTyped = suggestions(3, entry("peas, frozen", 3, 80.0)),
            )
        }
    }

    private val doubtfulMars by lazy { runBlocking { catalog.get(FoodCatalog.PRODUCT + "5000159563574")!! } }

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
                DiaryState(today, today, slots.map { slot -> DiaryMeal(slot, if (slot.id == 2L) listOf(chicken) else entries.filter { it.mealId == slot.id && slot.id == 1L }) }, Settings(goalKcal = 2150, exerciseCounts = true), body = body),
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

    private val chickenFromThePan by lazy { cooking("chicken breast", CookingMethod.StainlessSteel, "180", CookedAs.Poultry) { it.copy(splash = true) } }

    private fun shootCooking(name: String, state: PortionState) = shoot(name) { Column(Modifier.padding(top = 24.dp)) { CookingSection(state, CookingActions()) } }

    @Test
    fun cookingChange() = shoot("cooking-change", first = { tap("Stainless steel pan") }) { PortionContent(chickenFromThePan, false, PortionNavigation({}, {}, {}, {}), PortionActions()) }

    @Test
    fun cookingSteak() = shootCooking(
        "cooking-steak",
        cooking("rump steak", CookingMethod.CastIron, "225", CookedAs.Steak) { it.with(addition("butter", AdditionRole.Baste, 15.0)).with(addition("mustard", AdditionRole.Sauce, 5.0)) },
    )

    @Test
    fun cookingSpray() = shootCooking(
        "cooking-spray",
        cooking("chicken breast", CookingMethod.NonStick, "180", CookedAs.Poultry) { it.with(addition("cooking-spray-1-cal", AdditionRole.Fat, 1.0)) },
    )

    @Test
    fun cookingNotSaid() = shootCooking("cooking-none", cooking("salmon fillet", CookingMethod.NonStick, "130", CookedAs.Fish).let { it.copy(cooking = it.cooking!!.copy(plan = null)) })

    @Test
    fun search() {
        val said = SaidFood("sausages")
        val hits = runBlocking {
            val found = app.mealReader.search(said.name)
            found.foods.take(12).map { Hit(it, app.mealReader.portion(it, said, asked = null), found.kindsByStaple[it.key].orEmpty()) }
        }
        shoot("search") {
            AddContent(Target(today.toEpochDay(), 2), slots, SearchState(said.name, said.name, results = hits), ShelfState(), null, 0.0, false, addNavigation, AddActions())
        }
    }

    @Test
    fun searchAmount() {
        val said = SaidFood("", SaidAmount(grams = 180.0))
        val hits = runBlocking {
            val found = app.typedMealReader.search(said.amount, entries)
            found.foods.map { Hit(it, app.mealReader.portion(it, said, asked = null)) }
        }
        shoot("search-amount") {
            AddContent(
                Target(today.toEpochDay(), 2), slots, SearchState("180", "180", said = said, results = hits, saysOnlyHowMuch = true), ShelfState(), null, 0.0, false, addNavigation, AddActions(),
            )
        }
    }

    @Test
    fun searchKinds() {
        val rows = listOf("apple", "apple pie", "apple juice", "apple crumble").map { hit(food(it), 120.0) }
        val apple = rows.first().food
        val kinds = runBlocking { catalog.kindsBestKnownFirst(apple, 60) }.filter { it.brand != null }.distinctBy { it.brand }.take(4)
        val results = rows.map { row -> if (row.food.name == "Apple pie") row else row.copy(kinds = kinds, openKinds = if (row.food == apple) kinds.map { hit(it, 120.0) } else emptyList()) }
        shoot("search-kinds") {
            AddContent(Target(today.toEpochDay(), 2), slots, SearchState("apple", "apple", results = results), ShelfState(), null, 0.0, false, addNavigation, AddActions())
        }
    }

    @Test
    fun portionOfAnyKind() = shoot("portion-any-kind") { PortionContent(portion("apple", null, "medium", "1"), false, PortionNavigation({}, {}, {}, {}), PortionActions()) }

    private fun hit(food: Food, grams: Double) = Hit(food, Portion(food, food.defaultState, MeasureCatalog.forFood(food, food.defaultState).first { it.isWeight }, grams))

    private fun portion(query: String, kind: StateKind?, measure: String, amount: String) = portion(food(query), kind, measure, amount)

    private fun portion(food: Food, kind: StateKind?, measure: String, amount: String): PortionState {
        val state = food.states.firstOrNull { it.kind == kind } ?: food.defaultState
        val measures = MeasureCatalog.forFood(food, state)
        return PortionState(food, state, measures, measures.first { it.isWeight && measure == "g" || it.label.contains(measure, true) && measure != "g" }, amount, Target(today.toEpochDay(), 2), slots, kcalLeftBefore = 1153.0)
    }

    @Test
    fun portionFromMenu() = shoot("portion-menu") { PortionContent(portion(menu("mcdonalds-chicken-mcnuggets"), null, "mcnugget", "6"), false, PortionNavigation({}, {}, {}, {}), PortionActions()) }

    @Test
    fun portionDoubtful() = shoot("portion-doubtful") { PortionContent(portion(doubtfulMars, null, "g", "45"), false, PortionNavigation({}, {}, {}, {}), PortionActions()) }

    @Test
    fun portionWithMilk() {
        val latte = runBlocking { catalog.get(FoodCatalog.STAPLE + "latte-or-cappuccino")!! }
        val withOatMilk = portion(latte, null, "large cup", "1").let { it.copy(state = latte.state("Oat milk")) }
        shoot("portion-milk") { PortionContent(withOatMilk, false, PortionNavigation({}, {}, {}, {}), PortionActions()) }
    }

    @Test
    fun searchMenus() {
        val results = listOf("greggs-sausage-roll", "greggs-steak-bake", "mcdonalds-big-mac", "mcdonalds-fries", "dominos-american-hot-pizza", "subway-meatball-marinara-pork-beef-sub")
            .map { slug -> menu(slug).let { Hit(it, Portion.initial(it, it.defaultState)) } }
        shoot("search-menu") {
            AddContent(Target(today.toEpochDay(), 2), slots, SearchState("lunch", "lunch", results = results), ShelfState(), null, 0.0, false, addNavigation, AddActions())
        }
    }

    @Test
    fun portionRaw() = shoot("portion-raw") { PortionContent(chickenFromThePan, true, PortionNavigation({}, {}, {}, {}), PortionActions()) }

    @Test
    fun portionOfSavedMeal() {
        val contents = MealContents(entries.subList(3, 6), chickenAndRice.finishedGrams)
        val meal = portion(chickenAndRice.toFood()!!, null, "Serving", "1").copy(contents = contents)
        shoot("portion-meal", first = { tap("What's in it") }) { PortionContent(meal, false, PortionNavigation({}, {}, {}, {}), PortionActions()) }
    }

    @Test
    fun portionSteakRaw() = shoot("portion-steak-raw") { PortionContent(portion("sirloin steak", StateKind.Uncooked, "g", "227"), false, PortionNavigation({}, {}, {}, {}), PortionActions()) }

    @Test
    fun portionSteakGrilled() = shoot("portion-steak-grilled") { PortionContent(portion("sirloin steak", StateKind.Cooked, "g", "170"), false, PortionNavigation({}, {}, {}, {}), PortionActions()) }

    @Test
    fun portionInThePan() = shoot("portion-pan", typing = true) {
        CompositionLocalProvider(LocalTares provides Tares(listOf(Tare(380.0, true), Tare(1120.0, true), Tare(212.0, true))) {}) {
            PortionContent(portion("white rice, basmati", StateKind.Cooked, "g", "1250"), false, PortionNavigation({}, {}, {}, {}), PortionActions())
        }
    }

    @Test
    fun portionSum() = shoot("portion-sum", typing = true) { PortionContent(portion("white rice, basmati", StateKind.Cooked, "g", "1250−380"), false, PortionNavigation({}, {}, {}, {}), PortionActions()) }

    /** Above the keyboard. */
    @Test
    fun portionToChange() = shoot("portion-change") {
        val change = portion("white rice, basmati", StateKind.Cooked, "g", "210").copy(entryToChange = entries.first { it.name.contains("rice") })
        Box(Modifier.padding(bottom = 310.dp)) { PortionContent(change, false, PortionNavigation({}, {}, {}, {}), PortionActions()) }
    }

    @Test
    fun portionSpoon() = shoot("portion-spoon") { PortionContent(portion("white rice, basmati", StateKind.Cooked, "large serving spoon", "2"), false, PortionNavigation({}, {}, {}, {}), PortionActions()) }

    @Test
    fun editor() = shoot("editor") {
        FoodEditorContent(FoodDraft(name = "Overnight oats", brand = "Moma", kcal = "384", fat = "7.2", saturates = "1.1", carbs = "62", sugar = "16", fibre = "7.9", protein = "31", salt = "0.05", barcode = "5060123456789"), {}, {}, {}, {}, null)
    }

    @Test
    fun editorNew() = shoot("editor-new") { FoodEditorContent(FoodDraft(name = "Overnight oats"), {}, {}, {}, {}, null) }

    @Test
    fun editorServing() = shoot("editor-serving") {
        FoodEditorContent(FoodDraft(name = "Protein shake", basis = Basis.PerServing, isLiquid = true, servingGrams = "330", kcal = "210", fat = "3.6", carbs = "18", protein = "25", packGrams = "330"), {}, {}, {}, {}, null)
    }

    @Test
    fun editorCorrection() = shoot("editor-correction") {
        Column(Modifier.padding(top = 24.dp), Arrangement.spacedBy(12.dp)) {
            CorrectionCard(DiaryCorrection(timesLogged = 12, isOn = true)) {}
            CorrectionCard(DiaryCorrection(timesLogged = 1, isOn = false)) {}
        }
    }

    @Test
    fun library() = shoot("library") {
        val meals = listOf("Chilli" to 6, "Fish and chips" to 2, "Sunday roast" to 5, "Work lunch" to 3)
            .mapIndexed { id, (name, foods) -> SavedMeal(SavedMealEntity(id + 1L, name, 2.0, 620.0, 0), entries.take(foods).flatMap { it.toIngredients() }) }
        LibraryContent(LibraryState(meals, listOf(food("banana"))), LibraryNavigation({}, {}, {}), {}) {}
    }

    @Test
    fun libraryEmpty() = shoot("library-empty") { LibraryContent(LibraryState(emptyList(), emptyList()), LibraryNavigation({}, {}, {}), {}) {} }

    @Test
    fun savedMeal() = shoot("saved-meal") {
        SavedMealContent(SavedMealState(chickenAndRice, entries.subList(3, 6)), SavedMealActions())
    }

    private val chickenAndRice = SavedMeal(
        SavedMealEntity(1, "Chicken and rice", 2.0, null, 0), entries.subList(3, 6).flatMap { it.toIngredients() }.mapIndexed { i, item -> item.copy(id = i.toLong()) },
    )

    @Test
    fun trackers() = shoot("trackers") {
        Column(Modifier.padding(top = 20.dp), Arrangement.spacedBy(16.dp)) {
            TrackerCard(today, today, body, Settings(exerciseCounts = true), BodyActions())
            TrackerCard(today, today, BodyDay(latestWeight = weighIn.copy(date = today.toEpochDay() - 3)), Settings(weightUnit = WeightUnit.Stones), BodyActions())
            TrackerCard(today.minusDays(1), today, BodyDay(2000), Settings(trackers = setOf(Tracker.Water)), BodyActions())
        }
    }

    @Test
    fun weight() = shoot("weight") {
        Column(Modifier.padding(top = 20.dp), Arrangement.spacedBy(30.dp)) {
            WeightForm("Weight", 78.4, WeightUnit.Kilograms, {}) {}
            WeightForm("Weight", 78.4, WeightUnit.Stones, {}, onDelete = {}) {}
            RecordedExercise(run)
        }
    }

    @Test
    fun waterAndExercise() = shoot("water-exercise") {
        Column(Modifier.padding(top = 20.dp), Arrangement.spacedBy(30.dp)) {
            WaterForm("Water", WaterPlan(1250, 2000, 250), {}) {}
            ExerciseForm(today, null, 78.4, listOf(run, weights).map { it.copy(source = null) }, null) {}
        }
    }

    @Test
    fun waterNumbers() = shoot("water-numbers", first = { tap("Change total or goal") }) {
        InSheet { Column(Modifier.verticalScroll(rememberScrollState())) { WaterForm("Water", WaterPlan(1250, 2000, 250), {}) {} } }
    }

    @Test
    fun exercise() = shoot("exercise") { InSheet { ExerciseForm(today, null, 78.4, emptyList(), null) {} } }

    @Test
    fun uncommonExercise() = shoot("exercise-uncommon") { InSheet { ExerciseForm(today, run.copy(kind = Exercise.Tennis, source = null), 78.4, emptyList(), {}) {} } }

    @Test
    fun allExercise() = shoot("exercise-all", first = { tap("More") }) { InSheet { ExerciseForm(today, null, 78.4, emptyList(), null) {} } }

    @Test
    fun exercises() = shoot("exercises") {
        Column(Modifier.padding(top = 20.dp)) { ExerciseList("Exercise", listOf(run, weights), Settings(exerciseCounts = true, goalIncludesExercise = true), {}, {}, {}) }
    }

    /** Four weeks of slowly losing weight, seen through a kilogram of noise. */
    private val topFoods = listOf(
        "Chicken breast, skinless" to 6900.0, "White rice, basmati" to 5200.0, "Porridge oats" to 4800.0, "Chilli" to 3500.0, "Oven chips" to 3100.0, "Milk, semi-skimmed" to 2600.0,
        "Almonds" to 2400.0, "Sausage sandwich, buttered white bread" to 2300.0, "Banana" to 1900.0, "Greek-style yogurt" to 1500.0, "Digestive biscuits, chocolate" to 1200.0,
    ).map { (name, kcal) -> FoodTotal(name, kcal) }

    private fun trendsState(span: Span, settings: Settings): TrendsState {
        val days = (0L until span.days).filter { it != 11L }.map { DayTotal(today.toEpochDay() - it, 1950 + 320 * sin(it * 1.7), 120.0, 210.0, 65.0) }.reversed()
        val weighIns = (0L until span.days + 20L).filter { it % 4 != 1L }.map { WeighInEntity(today.toEpochDay() - it, 78.2 + it * 0.06 + 0.7 * sin(it * 2.3), 0) }.reversed()
        val kcalByDay = days.associate { it.date to it.kcal }
        val need = EnergyNeed.measure(weighIns.map { it.toDomain() }, kcalByDay, today.toEpochDay())
        return TrendsState(span, today, days, settings, weighIns, days.map { WaterEntity(it.date, 1800) }, listOf(run, weights), need, EnergyNeed.settledFrom(kcalByDay), topFoods)
    }

    @Test
    fun trends() = shoot("trends") { TrendsContent(trendsState(Span.Month, Settings(goalKcal = 2000, otherDays = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), otherDaysKcal = 2500)), BodyActions(), {}, {}, {}) }

    @Test
    fun trendsFoods() = shoot("trends-foods", first = { tap("Most energy from") }) {
        Column(Modifier.padding(top = 20.dp).verticalScroll(rememberScrollState())) { Card { TopFoods(topFoods) } }
    }

    @Test
    fun trendsWithoutFood() = shoot("trends-empty") { TrendsContent(TrendsState(Span.Week, today, emptyList(), Settings()), BodyActions(), {}, {}, {}) }

    @Test
    fun trendsUnderGoal() = shoot("trends-under") { TrendsContent(trendsState(Span.Week, Settings(goalKcal = 2200)), BodyActions(), {}, {}, {}) }

    @Test
    fun trendsWeight() = shoot("trends-weight") {
        Column(Modifier.padding(top = 20.dp), Arrangement.spacedBy(12.dp)) {
            val month = trendsState(Span.Month, Settings(goalWeightKg = 76.0))
            WeightCard(month, BodyActions())
            NeedCard(month) {}
        }
    }

    @Test
    fun trendsWeek() = shoot("trends-week") {
        Column(Modifier.padding(top = 20.dp), Arrangement.spacedBy(12.dp)) {
            val week = trendsState(Span.Week, Settings(weightUnit = WeightUnit.Stones))
            WeightCard(week, BodyActions())
            NeedCard(week) {}
            WeightCard(week.copy(weighIns = emptyList()), BodyActions())
        }
    }

    @Test
    fun trendsNewDiary() = shoot("trends-new") {
        val losing = (0L..9).map { WeighInEntity(today.toEpochDay() - 9 + it, 82.4 - 0.25 * it + 0.2 * sin(it * 2.3), 0) }
        val begun = trendsState(Span.Month, Settings(goalWeightKg = 76.0)).copy(weighIns = losing, need = EnergyNeed.NotYet(0, 11), settledFrom = losing.first().date + EnergyNeed.SETTLING_DAYS)
        Column(Modifier.padding(top = 20.dp), Arrangement.spacedBy(12.dp)) {
            WeightCard(begun, BodyActions())
            NeedCard(begun.copy(need = EnergyNeed.NotYet(4, 17, isSettling = true))) {}
        }
    }

    @Test
    fun trendsQuarter() = shoot("trends-quarter") {
        Column(Modifier.padding(top = 20.dp), Arrangement.spacedBy(12.dp)) { WeightCard(trendsState(Span.Quarter, Settings(weightUnit = WeightUnit.Pounds, goalWeightKg = 60.0)), BodyActions()) }
    }

    private val health = HealthState(isAvailable = true, allowed = setOf(HealthLink.Meals, HealthLink.Body))

    private fun shootSettings(name: String, page: SettingsPage, settings: Settings = Settings(), hasClaudeKey: Boolean = false, first: () -> Unit = {}) = shoot("settings-$name", first = first) {
        SettingsPageContent(page, SettingsState(settings, slots, health, hasClaudeKey, canRemind = true, canInstallUpdates = true), SettingsActions(), SettingsNavigation())
    }

    @Test
    fun settings() = shoot("settings") {
        SettingsList(SettingsState(Settings(healthSync = true, healthBody = true, remindAbout = setOf(1, 2, 3)), slots, health, false, canRemind = true), {}, SettingsNavigation())
    }

    @Test
    fun settingsLooks() = shootSettings("looks", SettingsPage.Look)

    @Test
    fun settingsMeals() = shootSettings("meals", SettingsPage.Meals, Settings(remindAbout = setOf(1, 2, 3)))

    @Test
    fun settingsAdding() = shootSettings("adding", SettingsPage.Adding, Settings(photoEngine = PhotoEngine.Claude), hasClaudeKey = true)

    @Test
    fun settingsTrackers() = shootSettings("trackers", SettingsPage.Trackers)

    @Test
    fun settingsVoice() = shootSettings("voice", SettingsPage.Voice)

    @Test
    fun settingsHealth() = shootSettings("health", SettingsPage.Health, Settings(healthSync = true, healthBody = true))

    @Test
    fun settingsAddingOpen() = shootSettings("adding-open", SettingsPage.Adding, Settings(photoEngine = PhotoEngine.Claude), hasClaudeKey = true) { tap("Which Claude") }

    @Test
    fun settingsHealthOpen() = shootSettings("health-open", SettingsPage.Health, Settings(healthSync = true, healthBody = true)) { tap("To see it in Samsung Health") }

    @Test
    fun settingsBackup() = shootSettings("backup", SettingsPage.Backup, Settings(backupFile = CLOUD_FILE, lastBackup = System.currentTimeMillis()))

    @Test
    fun settingsBackupFailed() = shootSettings("backup-failed", SettingsPage.Backup, Settings(backupFile = CLOUD_FILE, lastBackup = System.currentTimeMillis() - 3 * 86_400_000L, backupFailed = true))

    @Test
    fun settingsAbout() = shootSettings("about", SettingsPage.About, Settings(installUpdates = true))

    @Test
    fun update() = shootUpdate("update", UpdateStep.Offered)

    @Test
    fun updateDownloading() = shootUpdate("update-downloading", UpdateStep.Downloading(17_300_000))

    @Test
    fun updateFailed() = shootUpdate("update-failed", UpdateStep.Failed)

    @Test
    fun updateInFull() = shootUpdate("update-in-full", UpdateStep.Offered) { compose.onNodeWithText("Read more").performClick() }

    private fun shootUpdate(name: String, step: UpdateStep, first: () -> Unit = {}) = shoot(name, first = first) {
        val notes = File("../CHANGELOG.md").readText().substringAfter("## 1.25.0").substringBefore("\n## ")
        InSheet { UpdateContent(AppUpdate("1.25.0", notes, "", "", 41_600_000, null), step, mayInstall = false) {} }
    }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    @Test
    fun widget() {
        val context = RuntimeEnvironment.getApplication()
        val usual = MealOffer(1, OfferKind.Usual, today.minusDays(1), entries.filter { it.mealId == 1L })
        val day = TodayWidget.Day(entries.take(2).map { it.nutrients.toDomain() }.total(), 0.0, slots[0], usual)
        val sizes = listOf("row" to TodayWidget.OneRow, "bar" to TodayWidget.Bar, "low" to TodayWidget.Low, "middle" to TodayWidget.Middle, "tall" to TodayWidget.Tall)
            .flatMap { (name, least) -> listOf(name to least.copy(width = 290.dp), "$name-narrow" to least.copy(width = 230.dp), "$name-narrowest" to least) }
        for (view in ViewStyle.entries) for (textSize in listOf(1f, 1.5f, 2f)) for ((name, size) in sizes) {
            RuntimeEnvironment.setFontScale(textSize)
            val last = LoggedMeal(slots[0], usual, today, listOf(1)).takeIf { name.startsWith("tall") }
            val views = runBlocking { GlanceRemoteViews().compose(context, size) { GlanceTheme { TodayWidget().Content(day, today, Settings(view = view), last) } } }.remoteViews
            val scale = context.resources.displayMetrics.density
            val (width, height) = (size.width.value * scale).toInt() to (size.height.value * scale).toInt()
            val drawn = views.apply(context, FrameLayout(context))
            drawn.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            drawn.layout(0, 0, width, height)
            createBitmap(width, height).also { drawn.draw(Canvas(it)) }.captureRoboImage("build/screens/widget-$name-${view.name.lowercase()}-$textSize.png")
            assertEquals(emptyList(), drawn.textsCutShort(), "$name, text size $textSize")
        }
    }

    private fun View.textsCutShort(): List<String> = when (this) {
        is ViewGroup -> children.flatMap { it.textsCutShort() }.toList()
        is TextView -> listOf(text.toString()).filter { layout.lineCount > maxLines || layout.getEllipsisCount(layout.lineCount - 1) > 0 || layout.height > height }
        else -> emptyList()
    }

    @Test
    fun goals() = shoot("goals") { GoalsScreen(GoalsStart(Settings(otherDays = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), otherDaysKcal = 2500)), null) {} }

    @Test
    fun goalsMeasured() = shoot("goals-measured") {
        GoalsScreen(GoalsStart(Settings(weightUnit = WeightUnit.Stones, pace = Pace.LoseSlowly), 78.4, EnergyNeed.Measured(2380, 140, firstDay = 1, lastDay = 27)), null, workOut = true) {}
    }

    @Test
    fun goalsFormula() = shoot("goals-formula") {
        GoalsScreen(GoalsStart(Settings(weightUnit = WeightUnit.Stones, sex = Sex.Male, birthYear = today.year - 34, heightCm = 178.0, pace = Pace.LoseFaster, activity = Activity.Sedentary), 78.4), null, workOut = true) {}
    }

    @Test
    fun firstRun() = shoot("first-run") { GoalsScreen(GoalsStart(Settings()), null, FirstRun(if (LocalLook.current.isMinimal) ViewStyle.Minimal else ViewStyle.Full) {}) {} }

    private val app by lazy { RuntimeEnvironment.getApplication().let { AppContainer(it, DiaryDatabase.create(it, fileOrNullForMemory = null), catalog) } }

    private fun shootVoice(name: String, state: VoiceState, settings: Settings = Settings()) = shoot(name) { InSheet { VoiceCard(state, slots, settings, VoiceActions()) } }

    /** A real one opens in a window of its own, which isn't in the picture. */
    @Composable
    private fun InSheet(behind: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        behind()
        Spacer(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(MaterialTheme.colorScheme.surface).padding(top = 21.dp, bottom = 24.dp),
            content = content,
        )
    }

    private fun heard(said: String) = runBlocking { app.voiceLog.understand(listOf(said)) as Heard }

    @Test
    fun voiceAdded() {
        val heard = heard("250 gram sirloin steak in frying pan with a large plate of chips")
        shootVoice("voice-added", VoiceState.Added(LoggedFood(heard.items, heard.items.mapNotNull { it.toEntry(today, 3, 0) }, listOf(1, 2), slots.last(), today, 512.0)))
    }

    @Test
    fun voiceChecking() {
        val heard = heard("a chicken wrap, a banana and a flurble for lunch yesterday")
        shootVoice("voice-checking", VoiceState.Checking(MealDraft(app).apply { add(heard.items) }, slots[1], heard.day, heard.said))
    }

    @Test
    fun voiceQuestion() {
        val heard = heard("how many calories are in a banana")
        shootVoice("voice-question", VoiceState.Checking(MealDraft(app).apply { add(heard.items) }, slots[1], heard.day, heard.said, onlyAsksWhatIsInIt = true))
    }

    @Test
    fun voiceWater() = shootVoice("voice-water", VoiceState.Added(LoggedChange(Change.Water(568, today), BodyDay(waterMl = 1318), 512.0) {}))

    @Test
    fun voiceWeight() =
        shootVoice("voice-weight", VoiceState.Asking(Change.Weight(87.4, today, WeighInEntity(today.toEpochDay() - 3, 78.9, 0)), "I weigh 87.4 kilos"))

    @Test
    fun voiceHowLong() = shootVoice("voice-how-long", VoiceState.Asking(Change.Workout(Exercise.Running, null, null, today, 78.4), "I went for a run"))

    @Test
    fun voiceSoFar() = shootVoice(
        "voice-so-far", VoiceState.SoFar(DaySoFar(today, 842.0, Nutrients(1158.0, 64.0, 120.0, 40.0), listOf("Breakfast" to 402.0, "Lunch" to 756.0), 1318)),
    )

    @Test
    fun voiceTookBack() = shootVoice("voice-took-back", VoiceState.TookBack(LoggedChange(Change.Water(568, today), BodyDay(), 512.0) {}))

    @Test
    fun voiceNotInDiary() = shootVoice("voice-not-in-diary", VoiceState.NotInDiary(NothingToRemove(listOf("banana"), today)))

    @Test
    fun voiceRan() = shootVoice(
        "voice-ran", VoiceState.Added(LoggedChange(Change.Workout(Exercise.Running, null, null, today, 78.4, Distance("5 km", 5.0)), BodyDay(), 512.0) {}),
    )

    @Test
    fun voiceNoFood() = shootVoice("voice-nothing", VoiceState.NotUnderstood("what is the weather like"))

    @Test
    fun voiceHelp() = shoot("voice-help") { VoiceHelpScreen({}, {}) }

    @Test
    fun voiceHelpOpen() = shoot("voice-help-open", first = { listOf("More to say", "Hi Bixby").forEach(::tap) }) { VoiceHelpScreen({}, {}) }

    @Test
    fun about() = shoot("about") { AboutScreen {} }

    @Test
    fun aboutOpen() = shoot("about-open", first = { tap("Health Connect") }) { AboutScreen {} }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    private val problem = Problem(
        today.minusDays(2).atTime(23, 4).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), Problem.Kind.Closed,
        """
        CalCounter closed by itself, Tue 22 Dec 2026 23:04:12
        CalCounter 1.10.0, Android 16, samsung SM-S948B

        What came before:
        23:04:02 Diary
        23:04:06 Add
        23:04:12 Search: w

        java.lang.IllegalArgumentException: Cannot round NaN value.
        	at kotlin.math.MathKt.roundToLong(MathJVM.kt:742)
        	at app.calcounter.domain.Amounts.wholeNumber(Amounts.kt:73)
        	at app.calcounter.ui.food.FoodRowKt.FoodRow(FoodRow.kt:34)
        """.trimIndent(),
    )

    @Test
    fun afterAProblem() = shoot("after-a-problem") { AfterAProblem(problem, AppUpdate("1.10.1", "", "", "", 41_600_000, null), {}, {}) }

    @Test
    fun problemReports() = shoot("problems", first = { compose.onNodeWithText("CalCounter closed by itself").performClick() }) {
        ProblemsContent(listOf(problem, problem.copy(at = problem.at - 100_000_000, kind = Problem.Kind.Failed))) {}
    }

    @Test
    fun noProblems() = shoot("problems-none") { ProblemsContent(emptyList()) {} }

    @Test
    fun voiceFailed() = shootVoice("voice-failed", VoiceState.Failed)

    private val snackNames = "crisps, chocolate, sausage roll"

    private val packs by lazy {
        Bitmap.createBitmap(1600, 1000, Bitmap.Config.ARGB_8888).apply {
            val canvas = Canvas(this).apply { drawColor(0xFFC9A27A.toInt()) }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
            fun draw(colour: Long, left: Float, top: Float, right: Float, bottom: Float, text: String = "") {
                canvas.drawRoundRect(left, top, right, bottom, 36f, 36f, paint.apply { color = colour.toInt() })
                canvas.drawText(text, (left + right) / 2, (top + bottom) / 2, paint.apply { color = 0xFFFFFFFF.toInt(); textSize = 84f })
            }
            draw(0xFF1B7A5A, 90f, 190f, 560f, 820f, "Crisps")
            draw(0xFF4B2A84, 640f, 330f, 1000f, 700f, "Milk")
            draw(0xFFD08A3E, 1080f, 360f, 1520f, 640f)
        }
    }

    private fun snacks(): ReadMeal {
        fun pack(x: Float, vararg lines: String) = lines.mapIndexed { index, text -> TextBox(text, x, index * 100f, x + 100f, index * 100f + 50 - 10 * index) }
        val printed = pack(0f, "Walkers", "Cheese & Onion", "25g") + pack(600f, "Cadbury", "Dairy Milk", "45g")
        val finder = PhotoFoods(app.mealReader, app.foods) { PhotoEstimator { _, _, _ -> listOf(SeenFood(number = 3, grams = 100.0)) } }
        return ReadMeal(runBlocking { finder.find(packs, { printed }, snackNames, 27).last() }.items)
    }

    @Test
    fun photo() = shoot("photo") { PhotoContent(PhotoState(packs, step = null, lookedFor = snackNames), snackNames, snacks(), PhotoActions(), ReadActions()) }

    @Test
    fun photoLooking() = shoot("photo-looking") { PhotoContent(PhotoState(packs, "Looking at the photo"), "", ReadMeal(emptyList()), PhotoActions(), ReadActions()) }

    @Test
    fun photoProblem() = shoot("photo-problem") {
        PhotoContent(PhotoState(packs, null, "The phone's model is busy right now.", "crisps"), "crisps, chocolate", snacks(), PhotoActions(), ReadActions())
    }

    @Test
    fun recipe() {
        val raw = listOf("beef mince, lean" to 500.0, "chopped tomatoes" to 800.0, "onions" to 150.0, "red pepper" to 100.0).map { (name, grams) -> found(name, grams, StateKind.Uncooked) }
        val items = raw.dropLast(1) + found("kidney beans", 240.0) + raw.last().copy(isAmountGuessed = true) + ReadItem.Unknown(SaidFood("chipotle paste"))
        shoot("recipe") { RecipeContent(RecipeState("Chilli con carne", "4", listOf("salt", "boiling water", "parsley"), 312.0, areIngredientsRead = true), ReadMeal(items), RecipeActions()) }
    }

    private val recipePage by lazy {
        Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888).apply {
            val canvas = Canvas(this).apply { drawColor(0xFFF6F1E7.toInt()) }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2B2723.toInt() }
            canvas.drawText("Chilli con carne", 90f, 190f, paint.apply { textSize = 104f })
            listOf("Serves 4", "2 tbsp olive oil", "1 large onion, chopped", "2 garlic cloves", "500g beef mince", "400g tin tomatoes", "400g tin kidney beans").forEachIndexed { index, line ->
                canvas.drawText(line, 90f, 330f + index * 74, paint.apply { textSize = 50f })
            }
        }
    }

    @Test
    fun recipePhoto() = shoot("recipe-photo") { RecipePhotoContent(RecipePhotoState(recipePage), {}, {}) }

    @Test
    fun recipePhotoWithoutList() = shoot("recipe-photo-none") { RecipePhotoContent(RecipePhotoState(recipePage, hasNoRecipe = true), {}, {}) }

    @Test
    fun recipePhotoShared() {
        val found = PhotoState(recipePage, step = null, recipe = Recipe("Chilli con carne", 4.0, List(6) { "" }, null))
        shoot("photo-recipe") { PhotoContent(found, "", ReadMeal(emptyList()), PhotoActions(), ReadActions()) }
    }

    @Test
    fun recipeInput() = shoot("recipe-input") { Column(Modifier.padding(top = 20.dp)) { RecipeInput({}, {}, {}) } }

    @Test
    fun diarySelecting() = shoot("diary-selecting") {
        DiaryContent(
            DiaryState(today, today, slots.map { slot -> DiaryMeal(slot, entries.filter { it.mealId == slot.id }) }, Settings(goalKcal = 2150)),
            DiaryActions(), DiaryNavigation({ _, _, _ -> }, {}, {}, {}), initiallyChosen = listOf(entries[0].id, entries[1].id, entries[4].id),
        )
    }

    @Test
    fun scale() = shoot("scale") { Column(Modifier.padding(top = 20.dp)) { ScaleSheet(Selection(entries.take(3)) {}) {} } }

    @Test
    fun place() = shoot("place") {
        Column(Modifier.padding(top = 20.dp)) { PlaceSheet(3, DiaryState(today.minusDays(4), today, slots.map { DiaryMeal(it, emptyList()) }, Settings()), { emptyFlow() }) {} }
    }

    @Test
    fun month() {
        val eaten = listOf(1620.0, 2080.0, 1890.0, 2310.0, 1750.0, 2010.0, 0.0, 1930.0, 1840.0)
        val days = (0L..40L).associate { today.minusDays(it) to DayEnergy(if (it == 0L) 1074.0 else eaten[(it % eaten.size).toInt()]) }
        shoot("month") {
            InSheet({ DiaryToday() }) { MonthView(today.minusDays(3), DiaryState(today, today, emptyList(), Settings()), { flowOf(days.filterKeys { day -> YearMonth.from(day) == it }) }) {} }
        }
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
                        BarcodePanel(gathering.copy(latest = ReadItem.Found(SaidFood("mars"), hit(doubtfulMars, 45.0).portion!!, emptyList())), basket, BarcodeActions())
                    }
                }
            }
        }
    }

    @Test
    fun scanReview() = shoot("scan-review") {
        BasketReview(Target(today.toEpochDay(), 1), slots, ReadMeal(listOf(found("natural yogurt, whole", 150.0), ReadItem.Found(SaidFood("mars"), hit(doubtfulMars, 45.0).portion!!, emptyList()))), ReadActions(), {}, {}, {})
    }

    @Test
    fun link() = shoot("link") {
        LinkContent(LinkState(SharedLink("https://www.ocado.com/products/x", "Ocado", "Heinz Beanz"), listOf(food("baked beans")), gaveUp = true), {}, {}, {}, {}) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer))
        }
    }
}

/** On a Galaxy S26 Ultra, where the window is then 320 dp wide. */
private const val LARGEST_SCREEN_ZOOM = 412f / 320

private const val CLOUD_FILE = "content://com.google.android.apps.docs.storage/1"
