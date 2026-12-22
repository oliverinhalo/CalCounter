package app.calcounter.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.calcounter.data.settings.ViewStyle

private val ViewStyle.title
    get() = when (this) {
        ViewStyle.Full -> "With pictures"
        ViewStyle.Minimal -> "Just numbers"
    }

private val ViewStyle.description
    get() = when (this) {
        ViewStyle.Full -> "Food pictures, your week at a glance and suggestions."
        ViewStyle.Minimal -> "One plain line for each food, and nothing else."
    }

/** The two ways the app can look, each with a small drawing of the diary in it. */
@Composable
fun ViewChoice(chosen: ViewStyle, onChange: (ViewStyle) -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(), Arrangement.spacedBy(10.dp)) {
        ViewStyle.entries.forEach { view -> ViewCard(view, view == chosen, { onChange(view) }, Modifier.weight(1f).fillMaxHeight()) }
    }

@Composable
private fun ViewCard(view: ViewStyle, isChosen: Boolean, onChoose: () -> Unit, modifier: Modifier) {
    val colours = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).border(if (isChosen) 2.dp else 1.dp, if (isChosen) colours.primary else colours.outlineVariant, shape)
            .selectable(isChosen, role = Role.RadioButton, onClick = onChoose).padding(12.dp),
        Arrangement.spacedBy(4.dp),
    ) {
        Drawing(view, Modifier.fillMaxWidth().height(84.dp).padding(bottom = 8.dp))
        Text(view.title, style = MaterialTheme.typography.titleSmall, color = if (isChosen) colours.primary else colours.onSurface)
        Text(view.description, style = MaterialTheme.typography.bodySmall, color = colours.onSurfaceVariant)
    }
}

@Composable
private fun Drawing(view: ViewStyle, modifier: Modifier) {
    val colours = MaterialTheme.colorScheme
    val foods = listOf(Color(0xFFC94A5C), Color(0xFFE0A030), Color(0xFF3F9A72))
    Canvas(modifier) {
        if (view == ViewStyle.Full) {
            block(Offset.Zero, Size(size.width, 26.dp.toPx()), colours.primary, 8.dp.toPx())
            block(Offset(10.dp.toPx(), 9.dp.toPx()), Size(size.width * 0.35f, 8.dp.toPx()), colours.onPrimary)
        } else {
            block(Offset(0f, 7.dp.toPx()), Size(size.width * 0.45f, 12.dp.toPx()), colours.onSurface)
        }
        foods.forEachIndexed { index, food ->
            val middle = (36 + 17 * index).dp.toPx()
            val textStart = if (view == ViewStyle.Full) 18.dp.toPx() else 0f
            if (view == ViewStyle.Full) drawCircle(food, 6.dp.toPx(), Offset(6.dp.toPx(), middle))
            block(Offset(textStart, middle - 2.dp.toPx()), Size(size.width * (0.5f - 0.08f * index), 4.dp.toPx()), colours.outline)
            block(Offset(size.width - 20.dp.toPx(), middle - 2.dp.toPx()), Size(20.dp.toPx(), 4.dp.toPx()), colours.onSurface)
        }
    }
}

private fun DrawScope.block(at: Offset, size: Size, colour: Color, corner: Float = size.height / 2) = drawRoundRect(colour, at, size, CornerRadius(corner))
