package app.calcounter.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import app.calcounter.CalCounterApp
import app.calcounter.MainActivity
import app.calcounter.R
import app.calcounter.data.settings.Settings
import app.calcounter.domain.Amounts
import app.calcounter.domain.Nutrients
import app.calcounter.domain.total
import app.calcounter.ui.number
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Energy left today, with one-tap search and scan. */
class TodayWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = (context.applicationContext as CalCounterApp).container
        val totals = app.diary.observeDay(LocalDate.now()).map { rows -> rows.map { it.nutrients.toDomain() }.total() }
        val firstTotal = totals.first()
        val firstSettings = app.settings.current()
        provideContent {
            // Collected here because an open widget session recomposes on update instead of starting over.
            val total by totals.collectAsState(firstTotal)
            val settings by app.settings.settings.collectAsState(firstSettings)
            GlanceTheme { Content(total, settings) }
        }
    }

    @Composable
    private fun Content(total: Nutrients, settings: Settings) {
        val left = settings.goalKcal - total.kcal
        val unit = settings.energyUnit
        Column(
            GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(24.dp).padding(16.dp).clickable(open(Intent.ACTION_MAIN)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(unit.number(abs(left)), style = TextStyle(GlanceTheme.colors.onSurface, 34.sp, FontWeight.Bold))
                    Text("${unit.label} ${if (left < 0) "over" else "left"}", style = TextStyle(GlanceTheme.colors.onSurfaceVariant, 14.sp))
                }
                Shortcut(R.drawable.ic_barcode_scanner, "Scan barcode", MainActivity.ACTION_SCAN)
                Spacer(GlanceModifier.width(8.dp))
                Shortcut(R.drawable.ic_add, "Add food", MainActivity.ACTION_ADD)
            }
            Spacer(GlanceModifier.height(10.dp))
            LinearProgressIndicator(
                (total.kcal / settings.goalKcal.coerceAtLeast(1)).toFloat().coerceIn(0f, 1f), GlanceModifier.fillMaxWidth().height(8.dp),
                color = if (left < 0) GlanceTheme.colors.error else GlanceTheme.colors.primary, backgroundColor = GlanceTheme.colors.secondaryContainer,
            )
            Spacer(GlanceModifier.height(8.dp))
            Text(
                "Protein ${Amounts.wholeNumber(total.protein)} / ${settings.goalProtein} g",
                style = TextStyle(GlanceTheme.colors.onSurfaceVariant, 13.sp), maxLines = 1,
            )
        }
    }

    @Composable
    private fun Shortcut(icon: Int, description: String, action: String) {
        Box(
            GlanceModifier.size(48.dp).cornerRadius(16.dp).background(GlanceTheme.colors.primary).clickable(open(action)),
            contentAlignment = Alignment.Center,
        ) {
            Image(ImageProvider(icon), description, GlanceModifier.size(24.dp), colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimary))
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
