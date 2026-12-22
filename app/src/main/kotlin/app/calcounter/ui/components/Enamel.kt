package app.calcounter.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.calcounter.R
import app.calcounter.domain.FoodPicture
import app.calcounter.ui.theme.LocalLook
import kotlin.math.sqrt
import kotlin.random.Random

/** How far the page's rounded top reaches over the panel. */
private val Lip = 24.dp

/** Margin around cards, which have their own [Gutter] inside. */
val CardMargin = 12.dp

/**
 * The white flecks of enamelware. They thin out towards the start of the panel, where the words are.
 *
 * Drawn from a fixed seed, so the pattern stays the same from one frame and one visit to the next.
 */
private fun Modifier.flecked(colour: Color): Modifier = drawWithCache {
    val random = Random(11)
    val cell = 15.dp.toPx()
    val count = (size.width * size.height / (cell * cell)).toInt().coerceAtMost(1400)
    val sizes = listOf(0.8.dp, 1.4.dp, 2.4.dp)
    val points = List(sizes.size) { mutableListOf<Offset>() }
    repeat(count) {
        val x = random.nextFloat()
        val keep = random.nextFloat() < 0.18f + 0.82f * sqrt(x) * x
        val spot = Offset(x * size.width, random.nextFloat() * size.height)
        val kind = random.nextFloat()
        if (keep) points[if (kind < 0.62f) 0 else if (kind < 0.93f) 1 else 2] += spot
    }
    onDrawBehind {
        points.forEachIndexed { index, spots -> drawPoints(spots, PointMode.Points, colour.copy(alpha = 0.5f - index * 0.09f), sizes[index].toPx(), StrokeCap.Round) }
    }
}

/**
 * The cobalt panel along the top of a screen, reaching behind the clock. A plain header in the minimal view.
 *
 * @param endsInLip draws the page's rounded top edge over the bottom, for a panel that scrolls together with the page.
 */
@Composable
fun Panel(modifier: Modifier = Modifier, endsInLip: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val look = LocalLook.current
    val enamel = if (look.isMinimal) Modifier else Modifier.flecked(look.onPanel).then(if (endsInLip) Modifier.lip(MaterialTheme.colorScheme.background) else Modifier)
    CompositionLocalProvider(LocalContentColor provides look.onPanel) {
        Column(modifier.then(if (endsInLip && !look.isMinimal) Modifier.reachDown(Lip) else Modifier).fillMaxWidth().background(look.panel).then(enamel)) {
            content()
            if (endsInLip && !look.isMinimal) Spacer(Modifier.height(Lip))
        }
    }
}

private fun Modifier.lip(page: Color): Modifier = drawBehind {
    val lip = Lip.toPx()
    // Runs on below, where only the page is.
    drawRoundRect(page, Offset(0f, size.height - lip), Size(size.width, lip * 2), CornerRadius(lip))
}

@Composable
fun TitleBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 60.dp).padding(start = if (onBack == null) Gutter + 2.dp else 4.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) IconAction(R.drawable.ic_arrow_back, "Back", onBack)
        Text(
            title, Modifier.weight(1f).padding(start = if (onBack == null) 0.dp else 4.dp).semantics { heading() },
            style = if (onBack == null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

/**
 * A screen with its title on the enamel panel and the page below, whose rounded top edge lies over the panel.
 *
 * @param header goes on the panel under the title.
 * @param bottom stays in place under the page, for the screen's main button.
 */
@Composable
fun Screen(
    title: String, onBack: (() -> Unit)? = null, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {},
    header: (@Composable ColumnScope.() -> Unit)? = null, bottom: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit,
) = PanelScreen({ TitleBar(title, onBack, actions); header?.invoke(this) }, modifier, bottom, content)

@Composable
fun PanelScreen(panel: @Composable ColumnScope.() -> Unit, modifier: Modifier = Modifier, bottom: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val look = LocalLook.current
    val page = MaterialTheme.colorScheme.background
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Column(modifier.fillMaxSize().background(page)) {
            Panel {
                panel()
                if (!look.isMinimal) Box(Modifier.size(Lip))
            }
            val overlap = if (look.isMinimal) Modifier else Modifier.reachUp(Lip).clip(RoundedCornerShape(topStart = Lip, topEnd = Lip)).background(page)
            Column(Modifier.weight(1f).fillMaxWidth().then(overlap), content = content)
            bottom()
        }
    }
}

/** Lies partly under whatever comes next. */
private fun Modifier.reachDown(by: Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height - by.roundToPx()) { placeable.place(0, 0) }
}

/** Grows upwards over whatever is above. */
private fun Modifier.reachUp(by: Dp) = layout { measurable, constraints ->
    val extra = by.roundToPx()
    val placeable = measurable.measure(constraints.copy(minHeight = constraints.minHeight + extra, maxHeight = constraints.maxHeight + extra))
    layout(placeable.width, placeable.height - extra) { placeable.place(0, -extra) }
}

@Composable
fun Modifier.softShadow(shape: Shape, strength: Float = 1f): Modifier {
    if (LocalLook.current.isDark) return this
    return dropShadow(shape, Shadow(18.dp, Color(0xFF1C3FAA).copy(alpha = 0.09f * strength), offset = DpOffset(0.dp, 5.dp)))
}

/** A white surface on the worktop. In the minimal view only what's on it remains. */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    if (LocalLook.current.isMinimal) {
        Column(modifier.fillMaxWidth(), content = content)
        return
    }
    val shape = MaterialTheme.shapes.large
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(modifier.fillMaxWidth().padding(horizontal = CardMargin).softShadow(shape).clip(shape).background(MaterialTheme.colorScheme.surface), content = content)
    }
}

/** A card with form fields or text on it. */
@Composable
fun FormCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Card(modifier) { Column(Modifier.padding(horizontal = if (LocalLook.current.isMinimal) Gutter else 14.dp, vertical = if (LocalLook.current.isMinimal) 4.dp else 14.dp), Arrangement.spacedBy(12.dp), content = content) }

/** One row of a card inside a lazy list, where the rows are laid out one by one. */
@Composable
fun CardPiece(index: Int, count: Int, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    if (LocalLook.current.isMinimal) {
        Column(modifier.fillMaxWidth(), content = content)
        return
    }
    val top = if (index == 0) 22.dp else 0.dp
    val bottom = if (index == count - 1) 22.dp else 0.dp
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier.fillMaxWidth().padding(horizontal = CardMargin).clip(RoundedCornerShape(top, top, bottom, bottom)).background(MaterialTheme.colorScheme.surface),
        ) {
            if (index > 0) RowLine(Modifier.padding(start = 52.dp))
            content()
        }
    }
}

/** A food on its plate. Only decoration: the food's name is always next to it. */
@Composable
fun FoodPlate(picture: FoodPicture, modifier: Modifier = Modifier, size: Dp = 46.dp) = Plate(modifier, size) { Image(painterResource(picture.drawable), null, Modifier.size(size * 0.7f)) }

/** White enamel with a cobalt rim. */
@Composable
fun Plate(modifier: Modifier = Modifier, size: Dp = 46.dp, content: @Composable BoxScope.() -> Unit) {
    val look = LocalLook.current
    val rim = if (look.isDark) Color(0xFF5B7BEA) else MaterialTheme.colorScheme.primary
    val plate = if (look.isDark) Color(0xFFEEF2FB) else Color.White
    // Shaded, so that milk, rice and white bowls stand out from the plate.
    val well = if (look.isDark) Color(0xFFD5DFF5) else Color(0xFFE2EAFA)
    Box(modifier.size(size), Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val line = this.size.minDimension * 0.036f
            drawCircle(plate)
            drawCircle(well, radius = this.size.minDimension * 0.4f)
            drawCircle(rim, radius = (this.size.minDimension - line) / 2, style = Stroke(line))
        }
        content()
    }
}
