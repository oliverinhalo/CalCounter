package app.calcounter.ui.food

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.calcounter.data.SavedMealRepository
import app.calcounter.domain.Food
import app.calcounter.domain.StateKind
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.StateTag
import app.calcounter.ui.energy
import app.calcounter.ui.per100Text
import app.calcounter.ui.title

/** One food in a list. States are shown as tags so it's clear before tapping that raw and cooked are both covered. */
@Composable
fun FoodRow(food: Food, onClick: () -> Unit, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp)
            .padding(start = Gutter, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(food.title(), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                val text = if (food.key.startsWith(SavedMealRepository.PREFIX)) {
                    val serving = food.pieces.first()
                    "Saved meal, ${energy(food.defaultState.per100.forGrams(serving.grams).kcal)} a serving"
                } else {
                    food.per100Text()
                }
                Text(
                    text, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (food.hasCookingChoice) {
                    StateTag(food.states.first { it.kind == StateKind.Uncooked }.label.orEmpty(), StateKind.Uncooked)
                    StateTag("Cooked", StateKind.Cooked)
                }
            }
        }
        trailing()
    }
}
