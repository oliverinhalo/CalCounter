package app.calcounter.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.unit.dp
import app.calcounter.R
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.FoldedRow
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.RowLine
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.SectionTitle
import app.calcounter.ui.components.TextCard

@Composable
fun VoiceHelpScreen(onBack: () -> Unit, onTry: () -> Unit) = Screen("Your diary by voice", onBack) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        TextCard("Say what you had") {
            Said("A red apple", "250 grams of sirloin steak in a frying pan with a large plate of chips", "How much have I got left?")
            PrimaryButton("Try it", onTry, Modifier.fillMaxWidth(), icon = R.drawable.ic_mic)
        }
        Card {
            FoldedRow("More to say") {
                Said(
                    "Chicken breast in the air fryer and rice for yesterday's dinner", "Lunch out, 650 calories", "My usual breakfast", "The same lunch as yesterday",
                    "How many calories are in a flat white?", "A pint of water", "I weigh 78.4 kilos", "I ran for half an hour", "I walked 3 miles", "How much protein do I still need?", "Remove the banana", "Undo that",
                )
            }
        }
        SectionTitle("Ways to start it")
        Card {
            FoldedRow("Cal Add", "A second icon that listens as soon as it opens") {
                Words("It does what you say and closes again. If anything isn't clear, it shows you first. The microphone in the diary, the widget and Quick Settings does the same.")
            }
            RowLine()
            FoldedRow("Side button", "Two presses, with no phrase to say first") {
                Words("In your phone's Settings, open Advanced features, Side button, Double press, and choose Cal Add.")
            }
            RowLine()
            FoldedRow("Hey Google", "“Hey Google, open Cal Add”") {
                Words("When it listens, say the rest.")
                Words(
                    "“Hey Google, cal add a red apple” in one go only works if Gemini passes your words on, which Google is still trying out with selected apps. " +
                        "CalCounter is ready for it on Android 16 and later.",
                )
            }
            RowLine()
            FoldedRow("Hi Bixby", "“Hi Bixby, cal add”, once you've set it up") {
                Steps(
                    "Open Bixby and tap Discover, then More options, then Quick commands.",
                    "Under My commands, tap Add and type the phrase: cal add.",
                    "Tap Add a command, type “open Cal Add” and save.",
                )
                Words("From then on, say “Hi Bixby, cal add”. When it listens, say the rest.")
            }
        }
    }
}

@Composable
private fun Said(vararg sentences: String) = sentences.forEach { Words("“$it”") }

@Composable
private fun Words(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Steps(vararg steps: String) = steps.forEachIndexed { index, step ->
    Row {
        Text("${index + 1}.", Modifier.width(26.dp), style = MaterialTheme.typography.bodyLarge)
        Words(step)
    }
}
