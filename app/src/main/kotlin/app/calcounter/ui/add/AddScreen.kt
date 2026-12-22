package app.calcounter.ui.add

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.ui.draw.rotate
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.calcounter.R
import app.calcounter.data.Fits
import app.calcounter.data.MealOffer
import app.calcounter.data.Portion
import app.calcounter.data.SavedMealRepository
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
import app.calcounter.ui.components.Choice
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.FoodLine
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.LogButton
import app.calcounter.ui.components.Menu
import app.calcounter.ui.components.MenuItem
import app.calcounter.ui.components.PageGutter
import app.calcounter.ui.components.PanelScreen
import app.calcounter.ui.components.RollingFigure
import app.calcounter.ui.components.RowLine
import app.calcounter.ui.components.SectionTitle
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.components.pictureOf
import app.calcounter.ui.components.pressScale
import app.calcounter.ui.components.rememberTyping
import app.calcounter.ui.components.softShadow
import app.calcounter.ui.components.tags
import app.calcounter.ui.diary.OfferRow
import app.calcounter.ui.diary.PastMealRow
import app.calcounter.ui.diary.QuickCaloriesSheet
import app.calcounter.ui.energy
import app.calcounter.ui.food.FoodRow
import app.calcounter.ui.food.StartingAmount
import app.calcounter.ui.inWords
import app.calcounter.ui.label
import app.calcounter.ui.labelInside
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.shortName
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalLook
import app.calcounter.voice.rememberListening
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
    val offer by viewModel.offer.collectAsStateWithLifecycle()
    val fits by viewModel.fits.collectAsStateWithLifecycle()
    // Offline results come first; the network is only used by itself when they're nearly empty.
    LaunchedEffect(search.answered) {
        if (search.answered.length < 3 || search.answered != search.query || search.meal != null || search.results.size >= 3) return@LaunchedEffect
        // Open Food Facts allows ten searches a minute, so wait until the typing stops.
        delay(ONLINE_PAUSE_MS)
        viewModel.searchOnline()
    }
    AddContent(
        target, meals, search, shelves, suggestions, mealKcal, focusSearch, navigation,
        AddActions(
            query = viewModel::onQuery, hear = viewModel::hear, setMeal = viewModel::setMeal, online = viewModel::searchOnline, logAgain = viewModel::logAgain, log = viewModel::log,
            open = { food, portion -> viewModel.open(food, portion, navigation.portion) }, toggleKinds = viewModel::toggleKinds, logMeal = viewModel::logMeal, searchWhole = viewModel::searchWhole,
            logCalories = viewModel::logCalories, take = viewModel::take,
            items = viewModel.items,
        ),
        offer, fits,
    )
}

private const val ONLINE_PAUSE_MS = 700L

data class AddActions(
    val query: (String) -> Unit = {},
    val hear: (String) -> Unit = {},
    val setMeal: (MealSlotEntity) -> Unit = {},
    val online: () -> Unit = {},
    val logAgain: (DiaryEntryEntity) -> Unit = {},
    val log: (Portion) -> Unit = {},
    val open: (Food, Portion?) -> Unit = { _, _ -> },
    val toggleKinds: (Hit) -> Unit = {},
    val logMeal: () -> Unit = {},
    val searchWhole: () -> Unit = {},
    val logCalories: (String, Nutrients) -> Unit = { _, _ -> },
    val take: (MealOffer) -> Unit = {},
    val items: ReadActions = ReadActions(),
)

@Composable
fun AddContent(
    target: Target, meals: List<MealSlotEntity>, search: SearchState, shelves: ShelfState, suggestions: Suggestions?, mealKcal: Double,
    focusSearch: Boolean, navigation: AddNavigation, actions: AddActions, offer: MealOffer? = null, fits: Fits? = null, startOn: Shelf = Shelf.Usual,
) {
    var shelf by rememberSaveable { mutableStateOf(startOn) }
    var calories by remember { mutableStateOf<QuickStart?>(null) }
    val list = rememberLazyListState()
    LaunchedEffect(search.answered) { list.scrollToItem(0) }
    // Whoever looks through a list needs the room more than the keyboard.
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(list, keyboard) { list.interactionSource.interactions.filterIsInstance<DragInteraction.Start>().collect { keyboard?.hide() } }
    val meal = search.meal
    PanelScreen(
        panel = {
            TargetBar(target, meals, mealKcal, navigation.back, actions.setMeal)
            SearchField(search.query, actions.query, actions.hear, focusSearch)
        },
        Modifier.imePadding(),
        bottom = { if (meal != null) LogMealButton(meal, actions.logMeal) },
    ) {
        if (meal != null) {
            ReadMealList(meal, actions.items, below = { item { TextAction("Search for this as one food", actions.searchWhole, Modifier.padding(horizontal = CardMargin)) } })
            return@PanelScreen
        }
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp)) {
            if (search.isBlank) {
                item(key = "shortcuts") { Shortcuts(target, navigation) { calories = QuickStart() } }
                if (offer != null) usualMeal(offer, meals.find { it.id == offer.mealId }?.name.orEmpty(), actions.take)
                val open = { entry: DiaryEntryEntity -> if (entry.isQuick) calories = QuickStart(entry.name, entry.nutrients.toDomain()) else navigation.portion(target, entry.foodKey, StartingAmount.of(entry)) }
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
                } else if (shelves.ready) shelf(shelf, shelves, actions, open, target)
            } else {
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

/** What the quick calories sheet starts with. */
private data class QuickStart(val name: String = "", val nutrients: Nutrients? = null)

@Composable
internal fun TargetBar(target: Target, meals: List<MealSlotEntity>, mealKcal: Double, onBack: () -> Unit, onMeal: (MealSlotEntity) -> Unit, onDone: (() -> Unit)? = onBack) {
    val look = LocalLook.current
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 56.dp).padding(start = 4.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(R.drawable.ic_arrow_back, "Back", onBack)
        if (!target.isDiary) {
            Text("Add ingredients", Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleLarge)
            if (onDone != null) TextAction("Done", onDone, colour = look.onPanel)
            return@Row
        }
        Box(Modifier.weight(1f)) {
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
        if (mealKcal > 0) {
            RollingFigure(energy(mealKcal), Figures.Tiny)
            if (onDone != null) TextAction("Done", onDone, colour = look.onPanel)
        }
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, onHeard: (String) -> Unit, focus: Boolean) {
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
    val listen = rememberListening { heard -> heard.firstOrNull()?.let(onHeard) }
    val minimal = LocalLook.current.isMinimal
    CompositionLocalProvider(LocalContentColor provides colours.onSurface) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp).clip(RoundedCornerShape(18.dp)).background(if (minimal) colours.surfaceContainerHigh else colours.surface)
                .heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            AppIcon(R.drawable.ic_search, null, tint = colours.primary)
            BasicTextField(
                typing.box, Modifier.weight(1f).focusRequester(requester), inputTransformation = typing.filter, textStyle = MaterialTheme.typography.bodyLarge.copy(color = colours.onSurface),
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
                if (query.isNotEmpty()) IconAction(R.drawable.ic_close, "Clear", { onQuery(""); requester.requestFocus() })
                else if (listen != null) IconAction(R.drawable.ic_mic, "Say what you ate", listen)
            }
        }
    }
}

@Composable
private fun Shortcuts(target: Target, navigation: AddNavigation, onCalories: () -> Unit) {
    val shortcuts = listOfNotNull(
        Triple("Scan", R.drawable.ic_barcode_scanner) { navigation.scan(target) },
        Triple("Photo", R.drawable.ic_photo_camera) { navigation.photo(target) }.takeIf { target.isDiary },
        Triple("Quick calories", R.drawable.ic_bolt, onCalories).takeIf { target.isDiary },
        Triple("New food", R.drawable.ic_edit) { navigation.newFood(target, "") },
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = CardMargin), Arrangement.spacedBy(8.dp)) {
        shortcuts.forEach { (text, icon, onClick) -> Shortcut(text, icon, onClick, Modifier.weight(1f)) }
    }
}

@Composable
private fun Shortcut(text: String, @DrawableRes icon: Int, onClick: () -> Unit, modifier: Modifier) {
    val colours = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(18.dp)
    val minimal = LocalLook.current.isMinimal
    val surface = if (minimal) Modifier.border(1.dp, colours.outlineVariant, shape) else Modifier.background(colours.surface)
    Column(
        modifier.pressScale(interaction).softShadow(shape, if (minimal) 0f else 1f).clip(shape).then(surface)
            .clickable(interaction, LocalIndication.current, role = Role.Button, onClick = onClick).padding(horizontal = 4.dp, vertical = if (minimal) 12.dp else 11.dp),
        Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally,
    ) {
        if (!minimal) AppIcon(icon, null, tint = colours.primary)
        val style = MaterialTheme.typography.labelMedium
        Text(text, style = style, color = colours.onSurface, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize))
    }
}

private fun LazyListScope.usualMeal(offer: MealOffer, meal: String, onTake: (MealOffer) -> Unit) = item(key = "usual-meal") {
    Column(Modifier.padding(top = 12.dp)) { Card { OfferRow(offer, meal, LocalDate.now()) { onTake(offer) } } }
}

/** The likeliest next foods, one tap away. */
private fun LazyListScope.goesWith(suggestions: Suggestions, onOpen: (DiaryEntryEntity) -> Unit, onAdd: (DiaryEntryEntity) -> Unit) {
    item(key = "goes-with") { SectionTitle("Goes with ${suggestions.after.name.shortName()}", Modifier.padding(top = 4.dp)) }
    itemsIndexed(suggestions.foods, key = { _, food -> "with-${food.entry.foodKey}" }) { index, food ->
        CardPiece(index, suggestions.foods.size, Modifier.animateItem()) { UsualRow(food.entry, { onOpen(food.entry) }, { onAdd(food.entry) }) }
    }
}

private fun LazyListScope.shelf(shelf: Shelf, state: ShelfState, actions: AddActions, onOpen: (DiaryEntryEntity) -> Unit, target: Target) {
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
        } else {
            itemsIndexed(state.favourites, key = { _, food -> food.key }) { index, food -> CardPiece(index, state.favourites.size) { FoodRow(food, { actions.open(food, null) }) } }
        }
        Shelf.Mine -> {
            // A meal can't contain itself, so saved meals are left out while one is being put together.
            val mine = state.mine.filter { target.isDiary || !it.key.startsWith(SavedMealRepository.PREFIX) }
            if (mine.isEmpty()) item { EmptyState("No meals or foods of your own yet", "Save a meal from the diary, or add a food from its label or a link.") }
            itemsIndexed(mine, key = { _, food -> food.key }) { index, food -> CardPiece(index, mine.size) { FoodRow(food, { actions.open(food, null) }) } }
        }
    }
}

/** How much this meal can have, and what to have for it. */
private fun LazyListScope.whatFits(fits: Fits, actions: AddActions, onOpen: (DiaryEntryEntity) -> Unit) {
    item(key = "room") { Room(fits) }
    if (fits.meals.isNotEmpty()) {
        item(key = "fitting-meals") { SectionTitle("Meals you've had") }
        itemsIndexed(fits.meals, key = { _, offer -> "meal-${offer.date}" }) { index, offer ->
            CardPiece(index, fits.meals.size) { PastMealRow(offer, LocalDate.now()) { actions.take(offer) } }
        }
    }
    entries("Foods you have", fits.foods, actions, onOpen)
    entries("Ideas", fits.ideas, actions, onOpen)
    if (fits.meals.isEmpty() && fits.foods.isEmpty() && fits.ideas.isEmpty()) item(key = "nothing-fits") { EmptyState("Nothing you usually have fits", "Search for something smaller, or have a little less of it.") }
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
    val day = fits.day.labelInside()
    val meal = fits.meal.name.lowercaseFirst()
    val left = when {
        fits.isUsedUp -> "Nothing is left for $day, but these are small."
        fits.waiting.isEmpty() -> "That's all that is left for $day."
        else -> "${energy(fits.left)} left for $day, with some kept for ${fits.waiting.map { it.name.lowercaseFirst() }.inWords()}."
    }
    val protein = if (fits.protein >= 5 && !fits.isUsedUp) " ${Amounts.wholeNumber(fits.protein)} g of protein to go." else ""
    Column(Modifier.fillMaxWidth().padding(horizontal = if (LocalLook.current.isMinimal) Gutter else PageGutter).padding(top = 4.dp, bottom = 8.dp), Arrangement.spacedBy(2.dp)) {
        // Rounded down, because it's a limit.
        Text("Up to ${energy(floor(fits.budget / 10) * 10)} for $meal", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Text(left + protein, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A food logged before: tapping the row changes the amount, the plus logs the same again. */
@Composable
private fun UsualRow(entry: DiaryEntryEntity, onOpen: () -> Unit, onAdd: () -> Unit) =
    FoodLine(entry.name, pictureOf(entry.name), entry.amountText(), tags = entry.tags(), kcal = entry.nutrients.kcal, onClick = onOpen, clickLabel = "Change amount") {
        LogButton("Add ${entry.name}, ${entry.amountText()}", onAdd)
    }

/** @property isKind whether it's listed under the food that it is a kind of. */
private data class ResultRow(val hit: Hit, val isKind: Boolean = false)

private fun LazyListScope.results(search: SearchState, actions: AddActions, onNewFood: () -> Unit) {
    if (search.corrected != null) {
        item(key = "corrected") {
            Text("Showing results for “${search.corrected}”", Modifier.padding(horizontal = PageGutter).padding(bottom = 10.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val rows = search.results.flatMap { hit -> listOf(ResultRow(hit)) + hit.openKinds.map { ResultRow(it, isKind = true) } }.distinctBy { it.hit.food.key }
    itemsIndexed(rows, key = { _, row -> row.hit.food.key }, contentType = { _, _ -> "food" }) { index, (hit, isKind) ->
        CardPiece(index, rows.size) {
            FoodRow(hit.food, { actions.open(hit.food, hit.portion) }, if (isKind) Modifier.padding(start = Gutter) else Modifier, hit.portion, actions.log)
            if (hit.kinds.isNotEmpty()) KindsToggle(hit.food, isOpen = hit.openKinds.isNotEmpty()) { actions.toggleKinds(hit) }
        }
    }
    if (search.online.isNotEmpty()) {
        item(key = "online-title") { SectionTitle("Online", Modifier.padding(top = 8.dp)) }
        itemsIndexed(search.online, key = { _, food -> "online-${food.key}" }, contentType = { _, _ -> "food" }) { index, food ->
            CardPiece(index, search.online.size) { FoodRow(food, { actions.open(food, null) }) }
        }
    }
    item(key = "more") {
        Column(Modifier.padding(top = 12.dp)) {
            Card {
                OnlineRow(search, actions.online)
                RowLine()
                ActionRow("Create “${search.food}”", onNewFood, body = "Type in the values from its label", icon = R.drawable.ic_edit)
            }
        }
    }
}

/** Lies under a food whose brands and varieties hardly differ, for whoever wants to say which one it was. */
@Composable
private fun KindsToggle(food: Food, isOpen: Boolean, onToggle: () -> Unit) {
    val turn by animateFloatAsState(if (isOpen) 180f else 0f, label = "chevron")
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = if (isOpen) "Close" else "Open", role = Role.Button, onClick = onToggle)
            .semantics { contentDescription = if (isOpen) "Hide kinds of ${food.name}" else "Choose a brand or kind of ${food.name}" }
            .heightIn(min = 40.dp).padding(start = if (LocalLook.current.isMinimal) Gutter else PLATE_AND_GAP, end = Gutter),
        Arrangement.spacedBy(4.dp), Alignment.Top,
    ) {
        Text(if (isOpen) "Hide brands and kinds" else "Choose a brand or kind", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        AppIcon(R.drawable.ic_expand_more, null, Modifier.size(20.dp).rotate(turn), tint = MaterialTheme.colorScheme.primary)
    }
}

/** Lines text up with the names in [FoodLine]. */
private val PLATE_AND_GAP = 70.dp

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
