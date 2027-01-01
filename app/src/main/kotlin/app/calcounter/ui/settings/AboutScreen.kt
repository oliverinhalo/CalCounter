package app.calcounter.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.FoldedRow
import app.calcounter.ui.components.Note
import app.calcounter.ui.components.PageGutter
import app.calcounter.ui.components.RowLine
import app.calcounter.ui.components.Screen

private val sections = listOf(
    "What stays on your phone" to
        "Your diary, foods, meals, goals, weight, water and exercise are stored on this phone. There is no account, no advertising and no tracking. " +
        "Android may include them in your own Google backup if you have that switched on. With \"Back up every day\" on, a copy of all of it is kept in the file you chose, and whoever can open that file can read it.",
    "Health Connect" to
        "Nothing is exchanged until you switch it on in Settings, and each switch asks for its own permission. With them on, CalCounter writes the energy and " +
        "nutrients of each meal, your weight and your water to Health Connect, so that Samsung Health and other apps you choose can read them. " +
        "It reads weigh-ins and workouts from other apps, to show them in the diary and to work out what you burn. " +
        "What it reads stays on this phone. Switching one off stops it from then on.",
    "Suggestions and usual meals" to
        "Foods that go together, usual meals, how you cook and when to remind you are learned from your own diary. That happens on this phone and nothing is sent anywhere.",
    "When something goes wrong" to
        "What happened is written down on this phone, with the screens you had open and what you last searched for. You find it under Problem reports in Settings. Nobody gets it unless you share it.",
    "When it goes online" to
        "Barcodes and searches that aren't found on the phone are looked up at Open Food Facts. Shared links open the shop's own page. " +
        "Update checks ask GitHub for the latest version, and updates are downloaded from there, on Wi-Fi without asking unless you turn that off in Settings. Speaking uses the speech input that is set on your phone, which may send what it hears to its maker. An assistant that Android trusts with it, such as Gemini, can add to your diary and ask what you had today. If you choose Claude for photo estimates, the photo, the words on its packs and the foods you named are sent to Anthropic using your key. Anthropic keeps what is sent to some of its models for up to 30 days.",
    "Food composition" to
        "Staple foods come from McCance and Widdowson's The Composition of Foods Integrated Dataset 2021. Contains public sector information " +
        "licensed under the Open Government Licence v3.0. Café drinks, cocktails and some takeaway and Christmas dishes are worked out from typical recipes or packs, partly from " +
        "the Food and Nutrient Database for Dietary Studies by the US Department of Agriculture, and say so.",
    "Products" to
        "Packaged foods come from Open Food Facts (openfoodfacts.org), made available under the Open Database Licence. Anyone can add to it, " +
        "so check the pack if a value looks wrong. You can correct any food from its pencil button.",
    "Restaurant chains" to
        "Their food comes from \"Dataset to support 'Voluntary UK sugar, salt, and calorie reduction targets: Adherence within the highest-grossing restaurants'\" by A. O'Hagan, " +
        "University of Oxford 2025 (doi.org/10.5287/ora-6raddkrg9), licensed under CC BY 4.0. It holds what 20 chains published online in 2024. " +
        "For CalCounter, sizes of the same item were put together and some names shortened. Menus change, so look at the chain's own site if it has to be exact.",
    "Estimates" to
        "Cooked weights worked out from a label use typical yields, and photo weights are estimates. Both are marked as such wherever they appear. " +
        "CalCounter isn't medical advice.",
    "Energy for exercise" to
        "Without a measurement from a watch, exercise is worked out from the 2024 Adult Compendium of Physical Activities, your weight and the time.",
    "Typeface and icons" to "Archivo by Omnibus-Type, SIL Open Font Licence. Material Symbols by Google, Apache Licence 2.0.",
)

@Composable
fun AboutScreen(onBack: () -> Unit) = Screen("Privacy and data sources", onBack) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Note("Your diary stays on this phone unless you back it up or share it. No account, no advertising, no tracking.", Modifier.padding(horizontal = PageGutter))
        Card {
            sections.forEachIndexed { index, (title, body) ->
                if (index > 0) RowLine()
                FoldedRow(title) { Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}
