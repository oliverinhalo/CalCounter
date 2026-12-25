package app.calcounter.ui.add

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.calcounter.R
import app.calcounter.data.Fits
import app.calcounter.data.MealOffer
import app.calcounter.data.Portion
import app.calcounter.data.Suggestions
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.isQuick
import app.calcounter.domain.Amounts
import app.calcounter.domain.Food
import app.calcounter.domain.Nutrients
import app.calcounter.ui.Target
import app.calcounter.ui.amountText
import app.calcounter.ui.components.ActionRow
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.CardPiece
import app.calcounter.ui.components.Chevron
import app.calcounter.ui.components.ChipRow
import app.calcounter.ui.components.Choice
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.FoodLine
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.LogButton
import app.calcounter.ui.components.Menu
import app.calcounter.ui.components.MenuItem
import app.calcounter.ui.components.OfferChip
import app.calcounter.ui.components.PageGutter
import app.calcounter.ui.components.PanelScreen
import app.calcounter.ui.components.RollingFigure
import app.calcounter.ui.components.RowLine
import app.calcounter.ui.components.SectionTitle
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.components.isWindowLow
import app.calcounter.ui.components.pictureOf
import app.calcounter.ui.components.rememberTyping
import app.calcounter.ui.components.tags
import app.calcounter.ui.diary.OfferRow
import app.calcounter.ui.diary.PastMealRow
import app.calcounter.ui.diary.QuickCaloriesSheet
import app.calcounter.ui.energy
import app.calcounter.ui.food.FoodRow
import app.calcounter.ui.food.StartingAmount
import app.calcounter.ui.inWords
import app.calcounter.ui.label
import app.calcounter.ui.labelInSentence
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.shortName
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalEnergyUnit
import app.calcounter.ui.theme.LocalLook
import app.calcounter.ui.value
import app.calcounter.voice.rememberSpeechInputOrNull
import java.time.LocalDate
import kotlin.math.floor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterIsInstance

data class AddNavigation(
    val back: () -> Unit,
    val portion: (Target, String, StartingAmount?) -> Unit,
    val scan: (Target) -> Unit,
    val photo: (Target) -> Unit,
    val newFood: (Target, String) -> Unit,
)

@Composable
fun AddScreen(viewModel: AddViewModel, focusSearch: Boolean, navigation: AddNavigation) {
    val target by viewModel.target.collectAsStateWithLifecycle()
    val meals by viewModel.meals.collectAsStateWithLifecycle()
    val search = viewModel.search
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    val mealKcal by viewModel.mealKcal.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val goesWithTyped by viewModel.goesWithTyped.collectAsStateWithLifecycle()
    val offers by viewModel.offers.collectAsStateWithLifecycle()
    val fits by viewModel.fits.collectAsStateWithLifecycle()
    // The network is only used by itself when there is next to nothing on the phone.
    LaunchedEffect(search.answeredQuery) {
        if (search.answeredQuery.length < 3 || search.answeredQuery != search.query || search.meal != null || search.results.size >= 3 || search.placeWithoutMenu != null) return@LaunchedEffect
        // Open Food Facts allows ten searches a minute, so wait until the typing stops.
        delay(ONLINE_PAUSE_MS)
        viewModel.searchOnline()
    }
    AddContent(
        target, meals, search, shelves, suggestions, mealKcal, focusSearch, navigation,
        AddActions(
            query = viewModel::onQuery, hear = viewModel::hear, setMeal = viewModel::setMeal, online = viewModel::searchOnline, logAgain = viewModel::logAgain, logFromShelf = viewModel::logFromShelf, log = viewModel::log,
            open = { food, portion -> viewModel.open(food, portion, navigation.portion) }, toggleKinds = viewModel::toggleKinds, logMeal = viewModel::logMeal, searchAsOneFood = viewModel::searchAsOneFood,
            logCalories = viewModel::logCalories, take = viewModel::take,
            items = viewModel.items, addToTyped = viewModel::addToTyped,
        ),
        offers, fits, goesWithTyped = goesWithTyped,
    )
}

private const val ONLINE_PAUSE_MS = 700L

data class AddActions(
    val query: (String) -> Unit = {},
    val hear: (String) -> Unit = {},
    val setMeal: (MealSlotEntity) -> Unit = {},
    val online: () -> Unit = {},
    val logAgain: (DiaryEntryEntity) -> Unit = {},
    val logFromShelf: (Portion) -> Unit = {},
    val log: (Portion) -> Unit = {},
    val open: (Food, Portion?) -> Unit = { _, _ -> },
    val toggleKinds: (Hit) -> Unit = {},
    val logMeal: () -> Unit = {},
    val searchAsOneFood: () -> Unit = {},
    val logCalories: (String, Nutrients) -> Unit = { _, _ -> },
    val take: (MealOffer) -> Unit = {},
    val items: ReadActions = ReadActions(),
    val addToTyped: (DiaryEntryEntity, Boolean) -> Unit = { _, _ -> },
)

@Composable
fun AddContent(
    target: Target, meals: List<MealSlotEntity>, search: SearchState, shelves: ShelfState, suggestions: Suggestions?, mealKcal: Double,
    focusSearch: Boolean, navigation: AddNavigation, actions: AddActions, offers: List<MealOffer> = emptyList(), fits: Fits? = null, startOn: Shelf = Shelf.Usual,
    goesWithTyped: Suggestions? = null,
) {
    var shelf by rememberSaveable { mutableStateOf(startOn) }
    var calories by remember { mutableStateOf<QuickCaloriesStart?>(null) }
    val energyUnit = LocalEnergyUnit.current
    val list = rememberLazyListState()
    LaunchedEffect(search.answeredQuery) { list.scrollToItem(0) }
    // Whoever looks through a list needs the room more than the keyboard.
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(list, keyboard) { list.interactionSource.interactions.filterIsInstance<DragInteraction.Start>().collect { keyboard?.hide() } }
    val meal = search.meal
    PanelScreen(
        panel = {
            TargetBar(target, meals, navigation.back, actions.setMeal) {
                if (mealKcal > 0) RollingFigure(energy(mealKcal), Figures.Tiny)
                MoreWays(target, onCalories = { calories = QuickCaloriesStart() }, onNewFood = { navigation.newFood(target, "") })
            }
        },
        Modifier.imePadding(),
        bottom = {
            if (meal != null) LogMealButton(meal, actions.logMeal) {
                if (goesWithTyped != null && !isWindowLow()) GoesWithTyped(goesWithTyped, meal, actions.addToTyped)
            }
        },
        staying = { SearchField(search.query, actions.query, actions.hear, focusSearch, onScan = { navigation.scan(target) }, onPhoto = { navigation.photo(target) }.takeIf { target.isDiary }) },
    ) {
        if (meal != null) {
            ReadMealList(meal, actions.items, above = { remark(search) }, below = { item { TextAction("Search for this as one food", actions.searchAsOneFood, Modifier.padding(horizontal = CardMargin)) } })
            return@PanelScreen
        }
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp)) {
            if (search.isBlank) {
                mealOffers(offers, meals.find { it.id == target.mealId }?.name.orEmpty(), actions.take)
                val open = { entry: DiaryEntryEntity -> if (entry.isQuick) calories = QuickCaloriesStart(entry.name, entry.nutrients.toDomain()) else navigation.portion(target, entry.foodKey, StartingAmount.of(entry)) }
                if (suggestions != null) goesWith(suggestions, open, actions.logAgain)
                item(key = "shelves") {
                    // An ingredient doesn't have to fit a day.
                    val shown = Shelf.entries.filter { it != Shelf.Fits || target.isDiary }
                    Choice(shown.map { it.label }, shown.indexOf(shelf), Modifier.padding(horizontal = CardMargin, vertical = 12.dp)) {
                        shelf = shown[it]
                        keyboard?.hide()
                    }
                }
                if (shelf == Shelf.Fits) {
                    if (fits != null) whatFits(fits, actions, open)
                } else if (shelves.ready) shelf(shelf, shelves, actions, open)
            } else {
                val number = search.food.toIntOrNull()?.takeIf { target.isDiary && it in LIKELY_CALORIES }
                if (number != null) justCalories("$number ${energyUnit.label}") {
                    actions.logCalories("", Nutrients(number / energyUnit.value(1.0), 0.0, 0.0, 0.0))
                    actions.query("")
                }
                results(search, actions) { navigation.newFood(target, search.food) }
            }
        }
    }
    calories?.let { start ->
        QuickCaloriesSheet({ calories = null }, start.name, start.nutrients) { name, nutrients ->
            calories = null
            actions.logCalories(name, nutrients)
        }
    }
}

@Composable
private fun GoesWithTyped(suggestions: Suggestions, meal: ReadMeal, onChange: (DiaryEntryEntity, Boolean) -> Unit) {
    val there = meal.found.map { it.portion.food.key }.toSet()
    // What goes with the food before this one is still shown until it's known what goes with both.
    if (suggestions.goesWith.foodKey !in there) return
    ChipRow(suggestions.foods.map { it.entry }, null, Modifier.padding(top = 10.dp), sides = CardMargin) { food ->
        OfferChip(food.name.substringBefore(','), food.foodKey in there, { isWanted -> onChange(food, isWanted) })
    }
}

private data class QuickCaloriesStart(val name: String = "", val nutrients: Nutrients? = null)

private val LIKELY_CALORIES = 20..5000

@Composable
internal fun TargetBar(target: Target, meals: List<MealSlotEntity>, onBack: () -> Unit, onMeal: (MealSlotEntity) -> Unit, end: @Composable () -> Unit = {}) {
    val look = LocalLook.current
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(R.drawable.ic_arrow_back, "Back", onBack)
        if (!target.isDiary) {
            Text("Add ingredients", Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleLarge)
        } else Box(Modifier.weight(1f)) {
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Change meal", role = Role.Button) { menu = true }.heightIn(min = 48.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(meals.find { it.id == target.mealId }?.name.orEmpty(), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                AppIcon(R.drawable.ic_expand_more, null)
                if (target.day != LocalDate.now()) Text(target.day.label(), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium, color = look.onPanelMuted)
            }
            Menu(menu, { menu = false }) { meals.forEach { meal -> MenuItem(meal.name, { menu = false; onMeal(meal) }) } }
        }
        end()
    }
}

@Composable
private fun MoreWays(target: Target, onCalories: () -> Unit, onNewFood: () -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    IconAction(R.drawable.ic_more_vert, "More", { open = true })
    Menu(open, { open = false }) {
        if (target.isDiary) MenuItem("Quick calories", { open = false; onCalories() }, R.drawable.ic_bolt)
        MenuItem("New food", { open = false; onNewFood() }, R.drawable.ic_edit)
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, onHeard: (String) -> Unit, focus: Boolean, onScan: () -> Unit, onPhoto: (() -> Unit)?) {
    val requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (focus && !focused) {
            focused = true
            requester.requestFocus()
        }
    }
    val colours = MaterialTheme.colorScheme
    val typing = rememberTyping(query, onQuery)
    val listen = rememberSpeechInputOrNull("Say what you had") { heard -> heard.firstOrNull()?.let(onHeard) }
    val minimal = LocalLook.current.isMinimal
    CompositionLocalProvider(LocalContentColor provides colours.onSurface) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp).clip(RoundedCornerShape(18.dp)).background(if (minimal) colours.surfaceContainerHigh else colours.surface)
                .heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(R.drawable.ic_search, null, tint = colours.primary)
            BasicTextField(
                typing.box, Modifier.weight(1f).padding(start = 10.dp).focusRequester(requester), inputTransformation = typing.filter, textStyle = MaterialTheme.typography.bodyLarge.copy(color = colours.onSurface),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Search), onKeyboardAction = { keyboard?.hide() },
                lineLimits = TextFieldLineLimits.MultiLine(1, 4), cursorBrush = SolidColor(colours.primary),
                decorator = { inner ->
                    Box(Modifier.padding(vertical = 14.dp)) {
                        if (query.isEmpty()) Text("Food, brand or meal", style = MaterialTheme.typography.bodyLarge, color = colours.onSurfaceVariant)
                        inner()
                    }
                },
            )
            CompositionLocalProvider(LocalContentColor provides colours.onSurfaceVariant) {
                if (query.isNotEmpty()) {
                    IconAction(R.drawable.ic_close, "Clear", { onQuery(""); requester.requestFocus() })
                } else {
                    if (listen != null) IconAction(R.drawable.ic_mic, "Say what you ate", listen)
                    IconAction(R.drawable.ic_barcode_scanner, "Scan a barcode or label", onScan)
                    if (onPhoto != null) IconAction(R.drawable.ic_photo_camera, "Estimate from a photo", onPhoto)
                }
            }
        }
    }
}

/** For somebody who types just a number. */
private fun LazyListScope.justCalories(energy: String, onAdd: () -> Unit) = item(key = "just-calories") {
    Column(Modifier.padding(bottom = 12.dp)) { Card { ActionRow("Add $energy", onAdd, body = "Just the calories, without a food", icon = R.drawable.ic_bolt) } }
}

private fun LazyListScope.mealOffers(offers: List<MealOffer>, meal: String, onTake: (MealOffer) -> Unit) =
    itemsIndexed(offers, key = { _, offer -> "${offer.kind} ${offer.entries.first().foodKey}" }) { index, offer ->
        CardPiece(index, offers.size) { OfferRow(offer, meal, LocalDate.now()) { onTake(offer) } }
    }

private fun LazyListScope.goesWith(suggestions: Suggestions, onOpen: (DiaryEntryEntity) -> Unit, onAdd: (DiaryEntryEntity) -> Unit) {
    item(key = "goes-with") { SectionTitle("Goes with ${suggestions.goesWith.name.shortName()}", Modifier.padding(top = 4.dp)) }
    itemsIndexed(suggestions.foods, key = { _, food -> "with-${food.entry.foodKey}" }) { index, food ->
        CardPiece(index, suggestions.foods.size, Modifier.animateItem()) { UsualRow(food.entry, { onOpen(food.entry) }, { onAdd(food.entry) }) }
    }
}

private fun LazyListScope.shelf(shelf: Shelf, state: ShelfState, actions: AddActions, onOpen: (DiaryEntryEntity) -> Unit) {
    when (shelf) {
        Shelf.Usual -> if (state.usual.isEmpty()) {
            item { EmptyState("Nothing here yet", "Foods you log appear here with the same amount, ready to add again in one tap.") }
        } else {
            itemsIndexed(state.usual, key = { _, entry -> entry.usualKey }) { index, entry ->
                CardPiece(index, state.usual.size) { UsualRow(entry, { onOpen(entry) }, { actions.logAgain(entry) }) }
            }
        }
        Shelf.Fits -> Unit
        Shelf.Favourites -> if (state.favourites.isEmpty()) {
            item { EmptyState("No favourites yet", "Tap the star on any food to keep it here.") }
        } else foods(state.favourites, actions)
        Shelf.Mine -> if (state.mine.isEmpty()) {
            item { EmptyState("No meals or foods of your own yet", "Save a meal from the diary, or add a food from its label or a link.") }
        } else foods(state.mine, actions)
    }
}

private fun LazyListScope.foods(foods: List<Hit>, actions: AddActions) = itemsIndexed(foods, key = { _, hit -> hit.food.key }) { index, (food, portion) ->
    CardPiece(index, foods.size) { FoodRow(food, { actions.open(food, portion) }, portion = portion, onLog = actions.logFromShelf) }
}

private fun LazyListScope.whatFits(fits: Fits, actions: AddActions, onOpen: (DiaryEntryEntity) -> Unit) {
    item(key = "room") { Room(fits) }
    if (fits.sameMealBefore.isNotEmpty()) {
        item(key = "fitting-meals") { SectionTitle("Meals you've had") }
        itemsIndexed(fits.sameMealBefore, key = { _, offer -> "meal-${offer.date}" }) { index, offer ->
            CardPiece(index, fits.sameMealBefore.size) { PastMealRow(offer, LocalDate.now()) { actions.take(offer) } }
        }
    }
    entries("Foods you have", fits.usualFoods, actions, onOpen)
    entries("Ideas", fits.ideas, actions, onOpen)
    if (fits.sameMealBefore.isEmpty() && fits.usualFoods.isEmpty() && fits.ideas.isEmpty()) item(key = "nothing-fits") { EmptyState("Nothing you usually have fits", "Search for something smaller, or have a little less of it.") }
}

private fun LazyListScope.entries(title: String, entries: List<DiaryEntryEntity>, actions: AddActions, onOpen: (DiaryEntryEntity) -> Unit) {
    if (entries.isEmpty()) return
    item(key = title) { SectionTitle(title) }
    itemsIndexed(entries, key = { _, entry -> "$title ${entry.usualKey}" }) { index, entry ->
        CardPiece(index, entries.size) { UsualRow(entry, { onOpen(entry) }, { actions.logAgain(entry) }) }
    }
}

@Composable
private fun Room(fits: Fits) {
    val day = fits.day.labelInSentence()
    val meal = fits.meal.name.lowercaseFirst()
    val left = when {
        fits.isUsedUp -> "Nothing is left for $day, but these are small."
        fits.mealsToCome.isEmpty() -> "That's all that is left for $day."
        else -> "The rest is kept for ${fits.mealsToCome.map { it.name.lowercaseFirst() }.inWords()}."
    }
    val protein = if (fits.missingProtein >= 5 && !fits.isUsedUp) " ${Amounts.wholeNumber(fits.missingProtein)} g of protein to go." else ""
    Column(Modifier.fillMaxWidth().padding(horizontal = if (LocalLook.current.isMinimal) Gutter else PageGutter).padding(top = 4.dp, bottom = 8.dp), Arrangement.spacedBy(2.dp)) {
        // Rounded down, as it's a limit.
        Text("Up to ${energy(floor(fits.budget / 10) * 10)} for $meal", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Text(left + protein, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun UsualRow(entry: DiaryEntryEntity, onOpen: () -> Unit, onAdd: () -> Unit) =
    FoodLine(entry.name, pictureOf(entry.name, entry.stateLabel), entry.amountText(), tags = entry.tags(), kcal = entry.nutrients.kcal, onClick = onOpen, clickLabel = "Change amount") {
        LogButton("Add ${entry.name}, ${entry.amountText()}", onAdd)
    }

private data class ResultRow(val hit: Hit, val isListedUnderItsFood: Boolean = false)

private fun LazyListScope.remark(search: SearchState) {
    val place = search.placeWithoutMenu
    val text = when {
        place != null && search.results.isEmpty() && search.meal == null -> "No $place menu here. Type what you had, like “burger”."
        place != null -> "No $place menu here, so this is typical. Know the calories? Type “burger 840 kcal”."
        search.corrected != null -> "Showing results for “${search.corrected}”"
        else -> return
    }
    item(key = "remark") {
        Text(text, Modifier.padding(horizontal = PageGutter).padding(bottom = 10.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun LazyListScope.results(search: SearchState, actions: AddActions, onNewFood: () -> Unit) {
    remark(search)
    val rows = search.results.flatMap { hit -> listOf(ResultRow(hit)) + hit.openKinds.map { ResultRow(it, isListedUnderItsFood = true) } }.distinctBy { it.hit.food.key }
    itemsIndexed(rows, key = { _, row -> row.hit.food.key }, contentType = { _, _ -> "food" }) { index, (hit, isListedUnderItsFood) ->
        CardPiece(index, rows.size) {
            val brands: (@Composable () -> Unit)? = if (hit.kinds.isEmpty()) null else ({ BrandsToggle(hit.food, isOpen = hit.openKinds.isNotEmpty()) { actions.toggleKinds(hit) } })
            FoodRow(hit.food, { actions.open(hit.food, hit.portion) }, if (isListedUnderItsFood) Modifier.padding(start = Gutter) else Modifier, hit.portion, actions.log, besideAmount = brands)
        }
    }
    if (search.online.isNotEmpty()) {
        item(key = "online-title") { SectionTitle("Online", Modifier.padding(top = 8.dp)) }
        itemsIndexed(search.online, key = { _, food -> "online-${food.key}" }, contentType = { _, _ -> "food" }) { index, food ->
            CardPiece(index, search.online.size) { FoodRow(food, { actions.open(food, null) }) }
        }
    }
    if (!search.saysOnlyHowMuch) item(key = "more") {
        Column(Modifier.padding(top = 12.dp)) {
            Card {
                OnlineRow(search, actions.online)
                RowLine()
                ActionRow("Create “${search.food}”", onNewFood, body = "Type in the values from its label", icon = R.drawable.ic_edit)
            }
        }
    }
}

@Composable
private fun BrandsToggle(food: Food, isOpen: Boolean, onToggle: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = if (isOpen) "Close" else "Open", role = Role.Button, onClick = onToggle)
        .semantics { contentDescription = if (isOpen) "Hide kinds of ${food.name}" else "Choose a brand or kind of ${food.name}" },
    verticalAlignment = Alignment.CenterVertically,
) {
    Text("Brands", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    Chevron(isOpen, tint = MaterialTheme.colorScheme.primary)
}

@Composable
private fun OnlineRow(search: SearchState, onSearch: () -> Unit) = when (search.onlineStatus) {
    OnlineStatus.Idle -> ActionRow("Search online too", onSearch, icon = R.drawable.ic_search)
    OnlineStatus.Failed -> ActionRow("Online search didn't work", onSearch, body = "Check your connection, then tap to try again.", icon = R.drawable.ic_cloud_off)
    OnlineStatus.Searching -> Row(Modifier.heightIn(min = 60.dp).padding(horizontal = Gutter), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
        Text("Searching online", style = MaterialTheme.typography.bodyLarge)
    }
    OnlineStatus.Done -> Text(
        if (search.online.isEmpty()) "Nothing more found online." else "That's everything found online.",
        Modifier.padding(horizontal = Gutter, vertical = 18.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
