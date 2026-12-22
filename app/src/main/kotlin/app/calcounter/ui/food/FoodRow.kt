package app.calcounter.ui.food

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.calcounter.data.Portion
import app.calcounter.data.SavedMealRepository
import app.calcounter.domain.Food
import app.calcounter.domain.StateKind
import app.calcounter.ui.amountText
import app.calcounter.ui.components.FoodLine
import app.calcounter.ui.components.LogButton
import app.calcounter.ui.components.Tag
import app.calcounter.ui.components.pictureOf
import app.calcounter.ui.components.tags
import app.calcounter.ui.energy
import app.calcounter.ui.per100Text
import app.calcounter.ui.theme.LocalLook
import app.calcounter.ui.title

/**
 * One food from a search or a list.
 *
 * @param portion the amount to show and to log with the plus. Without one, the row shows the values per 100 g and tags for
 * the states it can be weighed in, so it's clear before tapping that raw and cooked are both covered.
 */
@Composable
fun FoodRow(food: Food, onClick: () -> Unit, modifier: Modifier = Modifier, portion: Portion? = null, onLog: ((Portion) -> Unit)? = null, end: (@Composable RowScope.() -> Unit)? = null) {
    if (portion != null) {
        FoodLine(food.title(), pictureOf(food), portion.amountText(), modifier, portion.tags(), portion.nutrients.kcal, onClick = onClick, clickLabel = "Change amount") {
            if (onLog != null) LogButton("Add ${food.name}, ${portion.amountText()}") { onLog(portion) }
            end?.invoke(this)
        }
        return
    }
    val detail = if (food.key.startsWith(SavedMealRepository.PREFIX)) {
        "Saved meal, ${energy(food.defaultState.per100.forGrams(food.pieces.first().grams).kcal)} a serving"
    } else {
        food.per100Text()
    }
    val tags = if (food.hasCookingChoice && !LocalLook.current.isMinimal) {
        listOf(Tag(food.states.first { it.kind == StateKind.Uncooked }.label.orEmpty(), StateKind.Uncooked), Tag("Cooked", StateKind.Cooked))
    } else {
        emptyList()
    }
    FoodLine(food.title(), pictureOf(food), detail, modifier, tags, onClick = onClick, end = end)
}
