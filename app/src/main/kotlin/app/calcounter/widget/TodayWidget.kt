package app.calcounter.widget

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.text.TextPaint
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.calcounter.CalCounterApp
import app.calcounter.MainActivity
import app.calcounter.R
import app.calcounter.data.DiaryRepository
import app.calcounter.data.MealOffer
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.settings.Settings
import app.calcounter.domain.Amounts
import app.calcounter.domain.Nutrients
import app.calcounter.domain.total
import app.calcounter.remind.LoggedMeal
import app.calcounter.remind.ReminderReceiver
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.number
import app.calcounter.ui.offerTitle
import app.calcounter.ui.text
import app.calcounter.ui.theme.Look
import app.calcounter.ui.theme.appColours
import app.calcounter.voice.VoiceActivity
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

class TodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(listOf(OneRow, Bar, Low, Middle, Tall).flatMap { listOf(it, it.copy(width = TWO_SHORTCUTS), it.copy(width = THREE_SHORTCUTS)) }.toSet())

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = (context.applicationContext as CalCounterApp).container
        val today = LocalDate.now()
        val days = combine(app.diary.observeDay(today), app.body.observeDay(today), app.diary.observeMeals()) { entries, body, meals ->
            val emptyMeal = DiaryRepository.nearestMeal(meals, LocalTime.now())?.takeIf { meal -> entries.none { it.mealId == meal.id } }
            Day(entries.map { it.nutrients.toDomain() }.total(), body.exerciseKcal, emptyMeal, emptyMeal?.let { app.mealOffers.forEmptyMeal(it.id, today).firstOrNull() })
        }
        val firstDay = days.first()
        val firstSettings = app.settings.current()
        provideContent {
            // Collected here, because an open widget session recomposes on an update instead of starting over.
            val day by days.collectAsState(firstDay)
            val settings by app.settings.settings.collectAsState(firstSettings)
            val last by app.oneTapMeals.undoable.collectAsState()
            GlanceTheme { Content(day, today, settings, last) }
        }
    }

    internal class Day(val total: Nutrients, val exerciseKcal: Double, val emptyMealNow: MealSlotEntity? = null, val offer: MealOffer? = null)

    @Composable
    internal fun Content(day: Day, today: LocalDate, settings: Settings, last: LoggedMeal?) {
        val total = day.total
        val goal = settings.goalKcalOn(today, day.exerciseKcal)
        val left = goal - total.kcal
        val unit = settings.energyUnit
        val colours = Colours.of(settings)
        val (width, height) = LocalSize.current
        val context = LocalContext.current
        val energyAlone = height < heightOf(context)
        val showsMeal = (last != null || day.offer != null) && height >= heightOf(context, meal = true)
        val showsProtein = height >= heightOf(context, meal = showsMeal, protein = true)
        val shortcuts = if (width >= THREE_SHORTCUTS) 3 else if (width >= TWO_SHORTCUTS) 2 else 1
        val inside = width - MARGIN * 2
        val numberSize = (NUMBER_SIZE downTo TEXT_SIZE).firstOrNull { lineHeight(context, it) + lineHeight(context, TEXT_SIZE) <= height - LEAST_MARGIN * 2 } ?: TEXT_SIZE
        val besideShortcuts = inside - (SHORTCUT_SIZE + 8.dp) * shortcuts
        Column(
            GlanceModifier.fillMaxSize().background(colours.panel).cornerRadius(24.dp).padding(horizontal = MARGIN, vertical = if (energyAlone) LEAST_MARGIN else MARGIN).clickable(open(Intent.ACTION_MAIN)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    val energy = unit.number(abs(left))
                    Text(energy, style = TextStyle(if (left < 0) colours.over else colours.ink, sizeToFit(context, energy, numberSize, besideShortcuts), FontWeight.Bold), maxLines = 1)
                    val meaning = "${unit.label} ${if (left < 0) "over" else "left"}"
                    Text(meaning, style = TextStyle(colours.muted, sizeToFit(context, meaning, TEXT_SIZE, besideShortcuts)), maxLines = 1)
                }
                if (shortcuts > 2) Shortcut(R.drawable.ic_mic, "Say it", actionStartActivity(Intent(context, VoiceActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)), colours)
                if (shortcuts > 1) Shortcut(R.drawable.ic_barcode_scanner, "Scan barcode", open(MainActivity.ACTION_SCAN), colours)
                Shortcut(R.drawable.ic_add, "Add food", open(MainActivity.ACTION_ADD), colours)
            }
            if (!energyAlone) {
                Spacer(GlanceModifier.height(10.dp))
                LinearProgressIndicator(
                    (total.kcal / goal.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f), GlanceModifier.fillMaxWidth().height(BAR_HEIGHT),
                    color = if (left < 0) colours.over else colours.fill, backgroundColor = colours.track,
                )
            }
            if (showsProtein) {
                Spacer(GlanceModifier.height(8.dp))
                val protein = "Protein ${Amounts.wholeNumber(total.protein)} / ${settings.goalsOn(today).protein} g"
                Text(protein, style = TextStyle(colours.muted, sizeToFit(context, protein, PROTEIN_SIZE, inside)), maxLines = 1)
            }
            if (showsMeal) {
                Spacer(GlanceModifier.height(10.dp))
                if (last != null) {
                    val undo = tap(ReminderReceiver.ACTION_UNDO, last.meal, last.day).putExtra(ReminderReceiver.EXTRA_IDS, last.entryIds.toLongArray())
                    MealRow("Added ${offerTitle(last.offer, last.meal.name, today).lowercaseFirst()}", "Undo", R.drawable.ic_undo, undo, colours, inside)
                } else if (day.offer != null && day.emptyMealNow != null) {
                    MealRow(offerTitle(day.offer, day.emptyMealNow.name, today), unit.text(day.offer.kcal), R.drawable.ic_add, tap(ReminderReceiver.ACTION_LOG_FROM_WIDGET, day.emptyMealNow, today), colours, inside)
                }
            }
        }
    }

    @Composable
    private fun MealRow(title: String, detail: String, icon: Int, tap: Intent, colours: Colours, width: Dp) = Row(
        GlanceModifier.fillMaxWidth().height(MEAL_HEIGHT).cornerRadius(14.dp).background(colours.track).clickable(actionSendBroadcast(tap)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val context = LocalContext.current
        val room = width - 24.dp - 20.dp - 8.dp
        if (width >= TWO_SHORTCUTS - MARGIN * 2) {
            val size = sizeToFit(context, title + detail, TEXT_SIZE, room - 8.dp)
            Text(title, GlanceModifier.defaultWeight(), TextStyle(colours.ink, size, FontWeight.Medium), maxLines = 1)
            Text(detail, GlanceModifier.padding(horizontal = 8.dp), TextStyle(colours.ink, size), maxLines = 1)
            Image(ImageProvider(icon), null, GlanceModifier.size(20.dp), colorFilter = ColorFilter.tint(colours.ink))
        } else {
            val roomOnTwoLines = room * 1.6f
            Text(title, GlanceModifier.defaultWeight().padding(end = 8.dp), TextStyle(colours.ink, sizeToFit(context, title, TEXT_SIZE, roomOnTwoLines), FontWeight.Medium), maxLines = 2)
            Image(ImageProvider(icon), detail, GlanceModifier.size(20.dp), colorFilter = ColorFilter.tint(colours.ink))
        }
    }

    @Composable
    private fun tap(action: String, meal: MealSlotEntity, day: LocalDate): Intent = Intent(LocalContext.current, ReminderReceiver::class.java).setAction(action)
        .putExtra(MainActivity.EXTRA_MEAL, meal.id).putExtra(MainActivity.EXTRA_DAY, day.toEpochDay())

    private class Colours(
        val panel: ColorProvider, val ink: ColorProvider, val muted: ColorProvider, val track: ColorProvider, val fill: ColorProvider, val over: ColorProvider,
        val button: ColorProvider, val onButton: ColorProvider,
    ) {
        companion object {
            @Composable
            fun of(settings: Settings): Colours {
                if (settings.wallpaperColours) return with(GlanceTheme.colors) { Colours(widgetBackground, onSurface, onSurfaceVariant, secondaryContainer, primary, error, primary, onPrimary) }
                val (light, lightLook) = appColours(settings.view, dark = false)
                val (dark, darkLook) = appColours(settings.view, dark = true)
                fun both(pick: (ColorScheme, Look) -> Color) = ColorProvider(day = pick(light, lightLook), night = pick(dark, darkLook))
                return Colours(
                    both { _, look -> look.panel }, both { _, look -> look.onPanel }, both { _, look -> look.onPanelMuted },
                    both { _, look -> look.panelTrack }, both { _, look -> look.panelFill }, both { _, look -> look.panelOver },
                    button = both { colours, look -> if (look.isMinimal) colours.surfaceContainerHigh else look.onPanel },
                    onButton = both { colours, look -> if (look.isMinimal) colours.primary else look.panel },
                )
            }
        }
    }

    @Composable
    private fun Shortcut(icon: Int, description: String, action: Action, colours: Colours) {
        Spacer(GlanceModifier.width(8.dp))
        Box(
            GlanceModifier.size(SHORTCUT_SIZE).cornerRadius(16.dp).background(colours.button).clickable(action),
            contentAlignment = Alignment.Center,
        ) {
            Image(ImageProvider(icon), description, GlanceModifier.size(24.dp), colorFilter = ColorFilter.tint(colours.onButton))
        }
    }

    @Composable
    private fun open(action: String) = actionStartActivity(
        Intent(LocalContext.current, MainActivity::class.java).setAction(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    companion object {
        // With text at its normal size, the energy alone fits, a bar too, the protein too, a meal instead of the protein, or all of them.
        internal val OneRow = DpSize(160.dp, 90.dp)
        internal val Bar = DpSize(160.dp, 116.dp)
        internal val Low = DpSize(160.dp, 142.dp)
        internal val Middle = DpSize(160.dp, 170.dp)
        internal val Tall = DpSize(160.dp, 196.dp)

        private val TWO_SHORTCUTS = 230.dp
        private val THREE_SHORTCUTS = 290.dp
        private val MARGIN = 16.dp
        private val LEAST_MARGIN = 4.dp
        private val SHORTCUT_SIZE = 48.dp
        private val BAR_HEIGHT = 8.dp
        private val MEAL_HEIGHT = 44.dp
        private val SMALLEST_TEXT = 11.dp
        private const val NUMBER_SIZE = 34
        private const val TEXT_SIZE = 14
        private const val PROTEIN_SIZE = 13

        private fun heightOf(context: Context, meal: Boolean = false, protein: Boolean = false): Dp =
            MARGIN * 2 + lineHeight(context, NUMBER_SIZE) + lineHeight(context, TEXT_SIZE) + BAR_HEIGHT + 10.dp +
                (if (meal) MEAL_HEIGHT + 10.dp else 0.dp) + (if (protein) lineHeight(context, PROTEIN_SIZE) + 8.dp else 0.dp)

        /** With the space that a text view leaves above and below its text. */
        private fun lineHeight(context: Context, size: Int): Dp = with(Density(context)) { size.sp.toDp() } * 1.33f

        private fun sizeToFit(context: Context, text: String, size: Int, room: Dp): TextUnit = with(Density(context)) {
            val paint = TextPaint().apply { typeface = Typeface.DEFAULT_BOLD }
            fun fits(size: Int) = paint.apply { textSize = size.sp.toPx() }.measureText(text) <= room.toPx()
            generateSequence(size) { it - 1 }.first { fits(it) || it.sp.toDp() <= SMALLEST_TEXT }.sp
        }

        suspend fun refresh(context: Context) = TodayWidget().updateAll(context)
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = TodayWidget()
}
