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
import app.calcounter.ui.energyText
import app.calcounter.ui.theme.LocalLook
import app.calcounter.ui.title

/** Without a [portion] it shows the energy and the states it can be weighed in, so it's clear that both raw and cooked are covered. */
@Composable
fun FoodRow(
    food: Food, onClick: () -> Unit, modifier: Modifier = Modifier, portion: Portion? = null, onLog: ((Portion) -> Unit)? = null,
    besideAmount: (@Composable () -> Unit)? = null, end: (@Composable RowScope.() -> Unit)? = null,
) {
    if (portion != null) {
        FoodLine(food.title(), pictureOf(portion), portion.amountText(), modifier, portion.tags(), portion.nutrients.kcal, besideAmount = besideAmount, onClick = onClick, clickLabel = "Change amount") {
            if (onLog != null) LogButton("Add ${food.name}, ${portion.amountText()}") { onLog(portion) }
            end?.invoke(this)
        }
        return
    }
    val detail = if (food.key.startsWith(SavedMealRepository.PREFIX)) {
        "Saved meal, ${energy(food.defaultState.per100.forGrams(food.pieces.first().grams).kcal)} a serving"
    } else {
        food.energyText()
    }
    val tags = if (food.hasCookingChoice && !LocalLook.current.isMinimal) {
        listOf(Tag(food.states.first { it.kind == StateKind.Uncooked }.label.orEmpty(), StateKind.Uncooked), Tag("Cooked", StateKind.Cooked))
    } else {
        emptyList()
    }
    FoodLine(food.title(), pictureOf(food), detail, modifier, tags, besideAmount = besideAmount, onClick = onClick, end = end)
}
