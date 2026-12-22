package app.calcounter.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.calcounter.R
import app.calcounter.ui.components.FormCard
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.Screen

/** How to get from "Hey Google" or "Hi Bixby" to a food in the diary. */
@Composable
fun VoiceHelpScreen(onBack: () -> Unit, onTry: () -> Unit) = Screen("Your diary by voice", onBack) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Topic("Cal Add") {
            Words("CalCounter has a second icon, Cal Add. It listens as soon as it opens, does what you say and closes again. If anything isn't clear, it shows you first.")
            Words("The microphone in the diary, the widget and Quick Settings does the same.")
            PrimaryButton("Try it", onTry, Modifier.fillMaxWidth(), icon = R.drawable.ic_mic)
        }
        examples.forEach { (title, sentences) ->
            Topic(title) { sentences.forEach { Words("“$it”") } }
        }
        Topic("Hey Google") {
            Words("Say “Hey Google, open Cal Add”. When it listens, say the rest.")
        }
        Topic("Hi Bixby") {
            Words("Give Bixby a phrase of your own once:")
            Steps(
                "Open Bixby and tap Discover, then More options, then Quick commands.",
                "Under My commands, tap Add and type the phrase: cal add.",
                "Tap Add a command, type “open Cal Add” and save.",
            )
            Words("From then on, say “Hi Bixby, cal add”. When it listens, say the rest.")
        }
        Topic("Side button") {
            Words("In your phone's Settings, open Advanced features, Side button, Double press, and choose Cal Add. Then two presses are enough, with no phrase to say first.")
        }
        Topic("The whole sentence at once") {
            Words(
                "“Hey Google, cal add a red apple” only works if Gemini passes your words on, which Google is still trying out with selected apps. " +
                    "CalCounter is ready for it on Android 16 and later. Until then, and with Bixby, the phrase comes first and the rest after it.",
            )
        }
    }
}

private val examples = listOf(
    "What you had" to listOf(
        "A red apple",
        "250 grams of sirloin steak in a frying pan with a large plate of chips",
        "Chicken breast in the air fryer and rice for yesterday's dinner",
        "Lunch out, 650 calories",
        "My usual breakfast",
        "The same lunch as yesterday",
    ),
    "Everything else" to listOf("How much have I got left?", "How many calories are in a flat white?", "A pint of water", "I weigh 78.4 kilos", "I ran for half an hour", "Undo that"),
)

@Composable
private fun Topic(title: String, content: @Composable ColumnScope.() -> Unit) = FormCard {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    content()
}

@Composable
private fun Words(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Steps(vararg steps: String) = steps.forEachIndexed { index, step ->
    Row {
        Text("${index + 1}.", Modifier.width(26.dp), style = MaterialTheme.typography.bodyLarge)
        Words(step)
    }
}
