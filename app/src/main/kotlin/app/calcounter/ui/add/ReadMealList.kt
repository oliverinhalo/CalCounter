package app.calcounter.ui.add

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.calcounter.AppContainer
import app.calcounter.R
import app.calcounter.data.KnownCalories
import app.calcounter.data.Portion
import app.calcounter.data.ReadItem
import app.calcounter.domain.Amounts
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasureCatalog
import app.calcounter.domain.SaidFood
import app.calcounter.domain.meantBy
import app.calcounter.ui.CALORIES_ONLY
import app.calcounter.ui.REST_GUESSED
import app.calcounter.ui.amountText
import app.calcounter.ui.components.AppField
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.BottomSheet
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.CardPiece
import app.calcounter.ui.components.ChoiceChip
import app.calcounter.ui.components.FoodLine
import app.calcounter.ui.components.FoodLinePadding
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.Note
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.SumField
import app.calcounter.ui.components.asTallAsPrimary
import app.calcounter.ui.components.pictureOf
import app.calcounter.ui.components.tags
import app.calcounter.ui.components.usualPlateSize
import app.calcounter.ui.diary.QuickCaloriesForm
import app.calcounter.ui.doubtText
import app.calcounter.ui.energy
import app.calcounter.ui.food.FoodRow
import app.calcounter.ui.foods
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.sizeText
import app.calcounter.ui.theme.LocalEnergyUnit
import app.calcounter.ui.theme.LocalLook
import app.calcounter.ui.title
import kotlinx.coroutines.launch

data class ReadActions(
    val correct: (ReadItem, ReadItem) -> Unit = { _, _ -> },
    val remove: (ReadItem) -> Unit = {},
    val choose: suspend (ReadItem, Food) -> ReadItem = { item, _ -> item },
    val measures: suspend (Food, FoodState) -> List<Measure> = { food, state -> MeasureCatalog.forFood(food, state) },
    val find: suspend (String) -> List<Food> = { emptyList() },
)

/** @param inRecipe foods that go into a dish are weighed raw, unless said otherwise. */
fun readActions(app: AppContainer, inRecipe: Boolean, correct: (ReadItem, ReadItem) -> Unit, remove: (ReadItem) -> Unit) = ReadActions(
    correct, remove,
    // Foods found online have to be kept, or they couldn't be opened later.
    choose = { item, food -> app.mealReader.choose(item, food, inRecipe).also { app.foods.keepOffline(food) } },
    measures = app.mealReader::measures,
    find = { app.mealReader.search(it).foods },
)

@Stable
class MealDraft(app: AppContainer, inRecipe: Boolean = false) {
    var meal by mutableStateOf(ReadMeal(emptyList()))
        private set

    private val corrections = mutableMapOf<SaidFood, ReadItem?>()

    val actions = readActions(
        app, inRecipe,
        correct = { item, correction ->
            corrections[item.said] = correction
            meal = ReadMeal(meal.items.map { if (it.said == item.said) correction else it })
        },
        remove = { item ->
            corrections[item.said] = null
            meal = ReadMeal(meal.items.filter { it.said != item.said })
        },
    )

    fun add(items: List<ReadItem>) {
        meal = ReadMeal(meal.items + items)
    }

    /** What somebody has changed or left out by hand stays that way, whatever is found out about it later. */
    fun showUnlessCorrected(items: List<ReadItem>) {
        meal = ReadMeal(items.mapNotNull { if (it.said in corrections) corrections[it.said] else it })
    }

    fun forgetWhatWasLeftOut() {
        corrections.values.removeAll { it == null }
    }
}

@Composable
fun ReadMealList(
    meal: ReadMeal, actions: ReadActions, modifier: Modifier = Modifier.fillMaxSize(), margin: Dp = CardMargin, above: LazyListScope.() -> Unit = {}, below: LazyListScope.() -> Unit = {},
) {
    var changing by remember { mutableStateOf<SaidFood?>(null) }
    LazyColumn(modifier, contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp)) {
        above()
        itemsIndexed(meal.items) { index, item ->
            CardPiece(index, meal.items.size, margin = margin) { ReadRow(item, { changing = item.said }) { actions.remove(item) } }
        }
        below()
    }
    meal.items.find { it.said == changing }?.let { item ->
        BottomSheet({ changing = null }, scrolls = false) { ReadItemEditor(item, actions) { changing = null } }
    }
}

@Composable
private fun ReadRow(item: ReadItem, onOpen: () -> Unit, onRemove: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val remove: @Composable RowScope.(String) -> Unit = { name ->
        CompositionLocalProvider(LocalContentColor provides muted) { IconAction(R.drawable.ic_close, "Leave out $name", onRemove) }
    }
    when (item) {
        is ReadItem.Found -> {
            val portion = item.portion
            FoodLine(portion.food.title(), pictureOf(portion), portion.amountText(), tags = portion.tags(), kcal = portion.nutrients.kcal, source = item.amountSource(), onClick = onOpen, clickLabel = "Change") { remove(portion.food.name) }
        }
        is ReadItem.Calories -> FoodLine(item.name, pictureOf(item.name), if (item.isRestGuessed) REST_GUESSED else CALORIES_ONLY, kcal = item.kcal, onClick = onOpen, clickLabel = "Change") { remove(item.name) }
        is ReadItem.Unknown -> Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).heightIn(min = 64.dp).padding(start = if (LocalLook.current.isMinimal) Gutter else FoodLinePadding, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!LocalLook.current.isMinimal) Box(Modifier.padding(end = FoodLinePadding).size(usualPlateSize()), Alignment.Center) { AppIcon(R.drawable.ic_search, null, tint = muted) }
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text("“${item.said.name}” wasn't found", style = MaterialTheme.typography.bodyLarge)
                Text("Tap to choose a food", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            remove(item.said.name)
        }
    }
}

private fun ReadItem.Found.amountSource(): String? = when {
    portion.food.kcalOfMostOthers != null -> "check your pack"
    isAmountGuessed -> "guessed"
    isSizeFromPack -> "from the pack"
    else -> null
}

@Composable
fun LogMealButton(meal: ReadMeal, onLog: () -> Unit, above: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        above()
        PrimaryButton("Add ${foods(meal.known.size)}, ${energy(meal.kcal)}", onLog, Modifier.fillMaxWidth().padding(horizontal = CardMargin, vertical = 10.dp), enabled = meal.known.isNotEmpty())
    }
}

@Composable
fun ColumnScope.ReadItemEditor(item: ReadItem, actions: ReadActions, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var looking by remember { mutableStateOf(item is ReadItem.Unknown) }
    val choose = { food: Food ->
        scope.launch {
            actions.correct(item, actions.choose(item, food))
            looking = false
        }
        Unit
    }
    when {
        item is ReadItem.Calories -> QuickCaloriesForm(KnownCalories(item.name, item.nutrients), LocalEnergyUnit.current, action = "Save calories", justEnergy = true) { known ->
            actions.correct(item, item.copy(name = known.name.ifEmpty { item.name }).having(known.nutrients.kcal))
            onDone()
        }
        item is ReadItem.Found && !looking -> AmountEditor(item, actions, { looking = true }, onDone)
        else -> FoodFinder(item, actions.find, choose)
    }
}

@Composable
private fun ColumnScope.AmountEditor(item: ReadItem.Found, actions: ReadActions, onOther: () -> Unit, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val portion = item.portion
    val change = { changed: Portion -> actions.correct(item, item.copy(portion = changed, isAmountGuessed = false, isSizeFromPack = false)) }
    val measures by produceState(listOf(portion.measure), portion.food, portion.state) { value = actions.measures(portion.food, portion.state) }
    var amount by remember(portion.food.key) { mutableStateOf(Amounts.format(portion.quantity)) }
    FoodLine(portion.food.title(), pictureOf(portion), portion.amountText(), tags = portion.tags(), kcal = portion.nutrients.kcal, onClick = onOther, clickLabel = "Choose another food")
    portion.food.doubtText()?.let { Note("$it Check yours.", Modifier.padding(start = Gutter, end = Gutter, bottom = 12.dp)) }
    Column(Modifier.padding(horizontal = Gutter), Arrangement.spacedBy(14.dp)) {
        if (portion.food.states.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                portion.food.states.forEach { state ->
                    ChoiceChip(state.label ?: "As eaten", state == portion.state, {
                        scope.launch {
                            val now = actions.measures(portion.food, state)
                            val same = now.find { it.id == portion.measure.id }
                            change(if (same != null) portion.copy(state = state, measure = same) else Portion(portion.food, state, now.first(), portion.grams))
                        }
                    })
                }
            }
        }
        SumField(
            amount, { typed ->
                amount = typed
                Amounts.sum(typed)?.let { change(portion.copy(measure = measures.meantBy(it, portion.measure), quantity = it)) }
            },
            "Amount", Modifier.fillMaxWidth(), suffix = if (portion.measure.isWeight) portion.measure.label else "× ${portion.measure.label.lowercaseFirst()}",
        )
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Gutter, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
        measures.forEach { measure ->
            ChoiceChip(measure.label, measure.id == portion.measure.id, {
                val quantity = if (measure.isWeight) Math.round(portion.grams).toDouble() else 1.0
                amount = Amounts.format(quantity)
                change(portion.copy(measure = measure, quantity = quantity))
            }, detail = portion.food.sizeText(measure))
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = Gutter), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        SecondaryButton("Another food", onOther, Modifier.weight(1f).asTallAsPrimary())
        PrimaryButton("Done", onDone, Modifier.weight(1f))
    }
}

@Composable
private fun ColumnScope.FoodFinder(item: ReadItem, find: suspend (String) -> List<Food>, onChoose: (Food) -> Unit) {
    var query by remember { mutableStateOf(item.said.name) }
    val likely = when (item) {
        is ReadItem.Found -> item.othersLikeliestFirst
        is ReadItem.Unknown -> item.nearest
        is ReadItem.Calories -> emptyList()
    }
    val foods by produceState(likely, query) { if (query != item.said.name || likely.isEmpty()) value = find(query) }
    AppField(query, { query = it }, "Search", Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 6.dp), keyboard = KeyboardOptions(imeAction = ImeAction.Search))
    LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 460.dp)) {
        items(foods.take(SHOWN), key = { it.key }) { food -> FoodRow(food, { onChoose(food) }) }
        if (foods.isEmpty()) item { Text("Nothing found for “${query.trim()}”.", Modifier.padding(Gutter), style = MaterialTheme.typography.bodyLarge) }
    }
}

private const val SHOWN = 20
