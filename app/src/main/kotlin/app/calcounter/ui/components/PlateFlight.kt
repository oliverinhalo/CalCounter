package app.calcounter.ui.components

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.toSize
import app.calcounter.domain.FoodPicture
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Carries the plate of the food that was tapped from its row to the food's own screen. */
@Stable
class PlateFlight {
    private class Tapped(val picture: FoodPicture, val at: Rect, val time: Long = SystemClock.uptimeMillis())

    private var tapped: Tapped? = null
    private var inTheAir by mutableStateOf<Tapped?>(null)
    private var landingPlace by mutableStateOf<Rect?>(null)
    private val progress = Animatable(0f)

    val picture: FoodPicture? get() = inTheAir?.picture

    fun tapped(picture: FoodPicture, plate: LayoutCoordinates) {
        tapped = Tapped(picture, plate.placeInRoot())
        landingPlace = null
    }

    internal fun landOn(plate: LayoutCoordinates) {
        landingPlace = plate.placeInRoot()
    }

    /** For the food's screen as it opens. Nothing flies unless a tap on a row has just opened it. */
    suspend fun fly() {
        val from = tapped?.takeIf { SystemClock.uptimeMillis() - it.time < JUST_NOW } ?: return
        tapped = null
        progress.snapTo(0f)
        inTheAir = from
        try {
            withTimeoutOrNull(LONGEST_WAIT) { snapshotFlow { landingPlace }.filterNotNull().first() } ?: return
            progress.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 350f))
        } finally {
            inTheAir = null
        }
    }

    internal fun place(): Rect? = inTheAir?.let { lerp(it.at, landingPlace ?: it.at, progress.value) }

    private companion object {
        const val JUST_NOW = 500L
        const val LONGEST_WAIT = 400L
    }
}

/** Whole, even if the plate is partly scrolled out of sight. */
private fun LayoutCoordinates.placeInRoot() = Rect(positionInRoot(), size.toSize())

val LocalPlateFlight = staticCompositionLocalOf<PlateFlight?> { null }

/** For the plate on the food's screen, which shows once the one in the air has landed on it. */
@Composable
fun Modifier.landingPlace(): Modifier {
    val flight = LocalPlateFlight.current ?: return this
    return onGloballyPositioned(flight::landOn).graphicsLayer { alpha = if (flight.picture == null) 1f else 0f }
}

/** Goes over all screens. */
@Composable
fun PlateInTheAir(flight: PlateFlight) {
    val picture = flight.picture ?: return
    Layout({ FoodPlate(picture) }) { (plate), constraints ->
        layout(constraints.maxWidth, constraints.maxHeight) {
            val place = flight.place() ?: return@layout
            val size = place.width.toInt()
            val origin = coordinates?.positionInRoot() ?: return@layout
            plate.measure(Constraints.fixed(size, size)).place((place.topLeft - origin).round())
        }
    }
}
