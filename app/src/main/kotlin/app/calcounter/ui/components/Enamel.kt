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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.calcounter.R
import app.calcounter.domain.FoodPicture
import app.calcounter.ui.theme.LocalLook
import kotlin.math.sqrt
import kotlin.random.Random

private val PageReachOverPanel = 24.dp
private val RoomBesideTitle = 120.dp
private val RoomBesideBottom = 96.dp

val CardMargin = 12.dp

/**
 * The flecks thin out towards the start of the panel, where the words are. A fixed seed keeps the pattern the same from one
 * frame and one visit to the next.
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

/** @param endsInLip draws the page's rounded top edge over the bottom, for a panel that scrolls together with the page. */
@Composable
fun Panel(modifier: Modifier = Modifier, endsInLip: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val look = LocalLook.current
    val enamel = if (look.isMinimal) Modifier else Modifier.flecked(look.onPanel).then(if (endsInLip) Modifier.lip(MaterialTheme.colorScheme.background) else Modifier)
    CompositionLocalProvider(LocalContentColor provides look.onPanel) {
        Column(modifier.then(if (endsInLip && !look.isMinimal) Modifier.reachUnderNext(PageReachOverPanel) else Modifier).fillMaxWidth().background(look.panel).then(enamel)) {
            content()
            if (endsInLip && !look.isMinimal) Spacer(Modifier.height(PageReachOverPanel))
        }
    }
}

/** Lets what slides under a bar fade out, because half a line of text looks broken. */
fun Modifier.fadesBelow(edge: () -> Int): Modifier =
    graphicsLayer { compositingStrategy = if (edge() > 0) CompositingStrategy.Offscreen else CompositingStrategy.Auto }.drawWithContent {
        drawContent()
        val top = edge().toFloat()
        if (top > 0) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), top, top + 32.dp.toPx()), blendMode = BlendMode.DstIn)
    }

private fun Modifier.lip(page: Color): Modifier = drawBehind {
    val lip = PageReachOverPanel.toPx()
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
            title, Modifier.weight(1f).padding(start = if (onBack == null) 0.dp else 4.dp, top = 6.dp, bottom = 6.dp).semantics { heading() },
            style = if (onBack == null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
fun Screen(
    title: String, onBack: (() -> Unit)? = null, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {},
    header: (@Composable ColumnScope.() -> Unit)? = null, bottom: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit,
) = PanelScreen({ TitleBar(title, onBack, actions); header?.invoke(this) }, modifier, bottom, content = content)

/**
 * With the phone on its side or half of a split screen, a keyboard leaves room for little more than what's being typed. The
 * [panel] gives way first and [bottom] next, and both are back once there's room.
 *
 * @param staying the part of the panel that never gives way.
 * @param fillsUp the panel takes the height that a short page leaves, which brings the page within reach of a thumb.
 */
@Composable
fun PanelScreen(
    panel: @Composable ColumnScope.() -> Unit, modifier: Modifier = Modifier, bottom: @Composable () -> Unit = {}, staying: @Composable ColumnScope.() -> Unit = {},
    fillsUp: Boolean = false, content: @Composable ColumnScope.() -> Unit,
) {
    val look = LocalLook.current
    val background = MaterialTheme.colorScheme.background
    val overPanel = if (look.isMinimal) 0.dp else PageReachOverPanel
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Layout(
            contents = listOf(
                { Panel {} },
                { CompositionLocalProvider(LocalContentColor provides look.onPanel) { Column(content = panel) } },
                { CompositionLocalProvider(LocalContentColor provides look.onPanel) { Column(content = staying) } },
                { Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars)) },
                { Column(Modifier.clip(RoundedCornerShape(topStart = overPanel, topEnd = overPanel)).background(background), content = content) },
                { Column { bottom() } },
            ),
            modifier.fillMaxSize().background(background),
        ) { parts, constraints ->
            val (width, height) = constraints.maxWidth to constraints.maxHeight
            val asTallAsNeeded = Constraints(minWidth = width, maxWidth = width)
            val (enamel, title, kept, statusBar, page) = parts.map { it.single() }
            val asTitled = if (fillsUp) null else title.measure(asTallAsNeeded)
            val titleHeight = asTitled?.height ?: title.maxIntrinsicHeight(width)
            val stays = kept.measure(asTallAsNeeded)
            val below = parts.last().single().measure(asTallAsNeeded)
            val showsTitle = height - titleHeight - stays.height - below.height >= RoomBesideTitle.roundToPx()
            val highestTop = if (showsTitle) titleHeight else statusBar.measure(asTallAsNeeded).height + if (stays.height > 0) 8.dp.roundToPx() else 0
            val highestPageTop = highestTop + stays.height
            val showsBottom = height - highestPageTop - below.height >= RoomBesideBottom.roundToPx()
            val pageBottom = maxOf(highestPageTop, if (showsBottom) height - below.height else height)
            val roomForPage = pageBottom - highestPageTop
            val between = page.measure(Constraints(width, width, if (fillsUp && showsTitle) 0 else roomForPage, roomForPage))
            val pageTop = pageBottom - between.height
            val top = pageTop - stays.height
            val above = if (showsTitle) asTitled ?: title.measure(Constraints.fixed(width, top)) else null
            val behind = enamel.measure(Constraints.fixed(width, pageTop + overPanel.roundToPx()))
            layout(width, height) {
                behind.place(0, 0)
                above?.place(0, 0)
                stays.place(0, top)
                between.place(0, pageTop)
                if (showsBottom) below.place(0, pageBottom)
            }
        }
    }
}

/** For a screen that is on its side or shares the display with another app. */
@Composable
@ReadOnlyComposable
fun isWindowLow(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 480.dp

/** Keeps everything clear of the camera and of navigation buttons at the side. */
@Composable
fun BetweenTheSides(content: @Composable () -> Unit) =
    Box(Modifier.fillMaxSize().background(LocalLook.current.panel).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal))) { content() }

private fun Modifier.reachUnderNext(by: Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height - by.roundToPx()) { placeable.place(0, 0) }
}

@Composable
fun Modifier.softShadow(shape: Shape, strength: Float = 1f): Modifier {
    if (LocalLook.current.isDark) return this
    return dropShadow(shape, Shadow(18.dp, Color(0xFF1C3FAA).copy(alpha = 0.09f * strength), offset = DpOffset(0.dp, 5.dp)))
}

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

@Composable
fun FormCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Card(modifier) { Column(Modifier.padding(horizontal = if (LocalLook.current.isMinimal) Gutter else 14.dp, vertical = if (LocalLook.current.isMinimal) 4.dp else 14.dp), Arrangement.spacedBy(12.dp), content = content) }

/** For a card inside a lazy list, which lays its rows out one by one. */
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
@ReadOnlyComposable
fun usualPlateSize(): Dp = if (isRoomTight()) 36.dp else 46.dp

@Composable
fun FoodPlate(picture: FoodPicture, modifier: Modifier = Modifier, size: Dp = usualPlateSize()) = Plate(modifier, size) { Image(painterResource(picture.drawable), null, Modifier.fillMaxSize(0.7f)) }

@Composable
fun Plate(modifier: Modifier = Modifier, size: Dp = usualPlateSize(), content: @Composable BoxScope.() -> Unit) {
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
