package app.calcounter.widget

import android.content.Context
import android.content.Intent
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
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

/** Energy left today, with voice, scan, search and the usual meal one tap away. */
class TodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(listOf(OneRow, Bar, Low, Middle, Tall).flatMap { listOf(it, it.wide()) }.toSet())

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = (context.applicationContext as CalCounterApp).container
        val today = LocalDate.now()
        val days = combine(app.diary.observeDay(today), app.body.observeDay(today), app.diary.observeMeals()) { entries, body, meals ->
            val meal = DiaryRepository.mealFor(meals, LocalTime.now())?.takeIf { meal -> entries.none { it.mealId == meal.id } }
            Day(entries.map { it.nutrients.toDomain() }.total(), body.exerciseKcal, meal, meal?.let { app.diary.offer(it.id, today) })
        }
        val firstDay = days.first()
        val firstSettings = app.settings.current()
        provideContent {
            // Collected here because an open widget session recomposes on update instead of starting over.
            val day by days.collectAsState(firstDay)
            val settings by app.settings.settings.collectAsState(firstSettings)
            val last by app.oneTapMeals.last.collectAsState()
            GlanceTheme { Content(day, today, settings, last) }
        }
    }

    /** @property offer what can be logged for [meal], the one around now, as long as it's empty. */
    internal class Day(val total: Nutrients, val exerciseKcal: Double, val meal: MealSlotEntity? = null, val offer: MealOffer? = null)

    @Composable
    internal fun Content(day: Day, today: LocalDate, settings: Settings, last: LoggedMeal?) {
        val total = day.total
        val goal = settings.goalKcalOn(today, day.exerciseKcal)
        val left = goal - total.kcal
        val unit = settings.energyUnit
        val colours = Colours.of(settings)
        val (width, height) = LocalSize.current
        Column(
            GlanceModifier.fillMaxSize().background(colours.panel).cornerRadius(24.dp).padding(horizontal = 16.dp, vertical = if (height < Bar.height) 8.dp else 16.dp).clickable(open(Intent.ACTION_MAIN)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(unit.number(abs(left)), style = TextStyle(if (left < 0) colours.over else colours.ink, 34.sp, FontWeight.Bold))
                    Text("${unit.label} ${if (left < 0) "over" else "left"}", style = TextStyle(colours.muted, 14.sp))
                }
                if (width >= WIDE) {
                    Shortcut(R.drawable.ic_mic, "Say it", actionStartActivity(Intent(LocalContext.current, VoiceActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)), colours)
                    Spacer(GlanceModifier.width(8.dp))
                }
                Shortcut(R.drawable.ic_barcode_scanner, "Scan barcode", open(MainActivity.ACTION_SCAN), colours)
                Spacer(GlanceModifier.width(8.dp))
                Shortcut(R.drawable.ic_add, "Add food", open(MainActivity.ACTION_ADD), colours)
            }
            if (height >= Bar.height) {
                Spacer(GlanceModifier.height(10.dp))
                LinearProgressIndicator(
                    (total.kcal / goal.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f), GlanceModifier.fillMaxWidth().height(8.dp),
                    color = if (left < 0) colours.over else colours.fill, backgroundColor = colours.track,
                )
            }
            val oneTap = height >= Middle.height && (last != null || day.offer != null)
            if (height >= if (oneTap) Tall.height else Low.height) {
                Spacer(GlanceModifier.height(8.dp))
                Text(
                    "Protein ${Amounts.wholeNumber(total.protein)} / ${settings.goalsOn(today).protein} g",
                    style = TextStyle(colours.muted, 13.sp), maxLines = 1,
                )
            }
            if (oneTap) {
                Spacer(GlanceModifier.height(10.dp))
                if (last != null) {
                    val undo = tap(ReminderReceiver.ACTION_UNDO, last.meal, last.day).putExtra(ReminderReceiver.EXTRA_IDS, last.ids.toLongArray())
                    MealRow("Added ${offerTitle(last.offer, last.meal.name, today).lowercaseFirst()}", "Undo", R.drawable.ic_undo, undo, colours)
                } else if (day.offer != null && day.meal != null) {
                    MealRow(offerTitle(day.offer, day.meal.name, today), unit.text(day.offer.kcal), R.drawable.ic_add, tap(ReminderReceiver.ACTION_LOG, day.meal, today), colours)
                }
            }
        }
    }

    /** A whole meal, logged or taken back with one tap. */
    @Composable
    private fun MealRow(title: String, detail: String, icon: Int, tap: Intent, colours: Colours) = Row(
        GlanceModifier.fillMaxWidth().height(44.dp).cornerRadius(14.dp).background(colours.track).clickable(actionSendBroadcast(tap)).padding(start = 14.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, GlanceModifier.defaultWeight(), TextStyle(colours.ink, 14.sp, FontWeight.Medium), maxLines = 1)
        Text(detail, GlanceModifier.padding(horizontal = 8.dp), TextStyle(colours.ink, 14.sp), maxLines = 1)
        Image(ImageProvider(icon), null, GlanceModifier.size(20.dp), colorFilter = ColorFilter.tint(colours.ink))
    }

    @Composable
    private fun tap(action: String, meal: MealSlotEntity, day: LocalDate): Intent = Intent(LocalContext.current, ReminderReceiver::class.java).setAction(action)
        .putExtra(MainActivity.EXTRA_MEAL, meal.id).putExtra(MainActivity.EXTRA_DAY, day.toEpochDay())

    /** The enamel panel of the diary, or the plain page of the minimal view. Follows the phone between light and dark. */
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
        Box(
            GlanceModifier.size(48.dp).cornerRadius(16.dp).background(colours.button).clickable(action),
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
        // What fits: the energy alone, with a bar, with the protein, with a meal instead of the protein, or with both.
        internal val OneRow = DpSize(160.dp, 90.dp)
        internal val Bar = DpSize(160.dp, 116.dp)
        internal val Low = DpSize(160.dp, 142.dp)
        internal val Middle = DpSize(160.dp, 170.dp)
        internal val Tall = DpSize(160.dp, 196.dp)

        /** From here on there is room for a microphone beside a four-figure number. */
        private val WIDE = 290.dp

        private fun DpSize.wide() = copy(width = WIDE)

        suspend fun refresh(context: Context) = TodayWidget().updateAll(context)
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = TodayWidget()
}
