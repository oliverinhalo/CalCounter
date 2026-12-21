package app.calcounter.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.calcounter.ui.components.AppBar
import app.calcounter.ui.components.Gutter

private val sections = listOf(
    "What stays on your phone" to
        "Your diary, foods, meals and goals are stored on this phone. There is no account, no advertising and no tracking. " +
        "Android may include them in your own Google backup if you have that switched on.",
    "Health Connect" to
        "If you turn on sharing, CalCounter writes the energy and nutrients of each meal to Health Connect, so that Samsung Health and " +
        "other apps you choose can read them. It doesn't read any of your health data. Turning sharing off stops new writes.",
    "When it goes online" to
        "Barcodes and searches that aren't found on the phone are looked up at Open Food Facts. Shared links open the shop's own page. " +
        "Update checks ask GitHub for the latest version. If you choose Claude for photo estimates, the photo and your note are sent to Anthropic using your key.",
    "Food composition" to
        "Staple foods come from McCance and Widdowson's The Composition of Foods Integrated Dataset 2021. Contains public sector information " +
        "licensed under the Open Government Licence v3.0.",
    "Products" to
        "Packaged foods come from Open Food Facts (openfoodfacts.org), made available under the Open Database Licence. Anyone can add to it, " +
        "so check the pack if a value looks wrong. You can correct any food from its pencil button.",
    "Estimates" to
        "Cooked weights worked out from a label use typical yields, and photo weights are estimates. Both are marked as such wherever they appear. " +
        "CalCounter isn't medical advice.",
    "Typeface and icons" to "Archivo by Omnibus-Type, SIL Open Font Licence. Material Symbols by Google, Apache Licence 2.0.",
)

@Composable
fun AboutScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        AppBar("Privacy and data sources", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Gutter).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            sections.forEach { (title, body) ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
