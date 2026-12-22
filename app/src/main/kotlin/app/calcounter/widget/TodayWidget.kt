package app.calcounter.widget

import android.content.Context
import android.content.Intent
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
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
import app.calcounter.data.goalKcalOn
import app.calcounter.data.settings.Settings
import app.calcounter.domain.Amounts
import app.calcounter.domain.Nutrients
import app.calcounter.domain.total
import app.calcounter.ui.number
import app.calcounter.ui.theme.Look
import app.calcounter.ui.theme.appColours
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** Energy left today, with one-tap search and scan. */
class TodayWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = (context.applicationContext as CalCounterApp).container
        val today = LocalDate.now()
        val totals = combine(app.diary.observeDay(today), app.body.observeDay(today)) { rows, body -> rows.map { it.nutrients.toDomain() }.total() to body.exerciseKcal }
        val firstTotal = totals.first()
        val firstSettings = app.settings.current()
        provideContent {
            // Collected here because an open widget session recomposes on update instead of starting over.
            val (total, exerciseKcal) = totals.collectAsState(firstTotal).value
            val settings by app.settings.settings.collectAsState(firstSettings)
            GlanceTheme { Content(total, settings, settings.goalKcalOn(exerciseKcal)) }
        }
    }

    @Composable
    private fun Content(total: Nutrients, settings: Settings, goal: Double) {
        val left = goal - total.kcal
        val unit = settings.energyUnit
        val colours = Colours.of(settings)
        Column(
            GlanceModifier.fillMaxSize().background(colours.panel).cornerRadius(24.dp).padding(16.dp).clickable(open(Intent.ACTION_MAIN)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(unit.number(abs(left)), style = TextStyle(if (left < 0) colours.over else colours.ink, 34.sp, FontWeight.Bold))
                    Text("${unit.label} ${if (left < 0) "over" else "left"}", style = TextStyle(colours.muted, 14.sp))
                }
                Shortcut(R.drawable.ic_barcode_scanner, "Scan barcode", MainActivity.ACTION_SCAN, colours)
                Spacer(GlanceModifier.width(8.dp))
                Shortcut(R.drawable.ic_add, "Add food", MainActivity.ACTION_ADD, colours)
            }
            Spacer(GlanceModifier.height(10.dp))
            LinearProgressIndicator(
                (total.kcal / goal.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f), GlanceModifier.fillMaxWidth().height(8.dp),
                color = if (left < 0) colours.over else colours.fill, backgroundColor = colours.track,
            )
            Spacer(GlanceModifier.height(8.dp))
            Text(
                "Protein ${Amounts.wholeNumber(total.protein)} / ${settings.goalProtein} g",
                style = TextStyle(colours.muted, 13.sp), maxLines = 1,
            )
        }
    }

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
    private fun Shortcut(icon: Int, description: String, action: String, colours: Colours) {
        Box(
            GlanceModifier.size(48.dp).cornerRadius(16.dp).background(colours.button).clickable(open(action)),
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
        suspend fun refresh(context: Context) = TodayWidget().updateAll(context)
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = TodayWidget()
}
