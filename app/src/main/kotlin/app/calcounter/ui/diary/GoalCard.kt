package app.calcounter.ui.diary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.calcounter.data.GoalOffer
import app.calcounter.data.settings.Settings
import app.calcounter.domain.Activity
import app.calcounter.ui.components.Note
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.components.TextCard
import app.calcounter.ui.components.TextInset
import app.calcounter.ui.energy
import app.calcounter.ui.settings.label
import app.calcounter.ui.settings.paceSum

/** @param onAnswer gets null to keep the goal. */
@Composable
fun GoalCard(offer: GoalOffer, settings: Settings, onAnswer: (GoalOffer.Option?) -> Unit, onDetails: () -> Unit) = TextCard(offer.title()) {
    Note(offer.reason(settings))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        offer.options.forEach { option ->
            val goal = energy(option.goals.kcal.toDouble())
            SecondaryButton(if (offer.options.size > 1) "${option.activity.label(!settings.exerciseCounts)}: $goal" else "Change to $goal", { onAnswer(option) }, Modifier.fillMaxWidth())
        }
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            if (offer.options.none { it.goals.kcal == settings.goalKcal }) TextAction("Keep ${energy(settings.goalKcal.toDouble())}", { onAnswer(null) }, Modifier.offset(x = -TextInset))
            TextAction("How it's worked out", onDetails, Modifier.offset(x = TextInset), colour = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun GoalOffer.title(): String = when (why) {
    GoalOffer.Why.ActivityWasGuessed -> "How active are you?"
    is GoalOffer.Why.DiaryShows -> "Your diary shows what you really burn"
    is GoalOffer.Why.ReachedGoalWeight -> "You've reached your goal weight"
    is GoalOffer.Why.AtWeight -> "Your goal needs an update"
}

@Composable
private fun GoalOffer.reason(settings: Settings): String {
    val unit = settings.weightUnit
    val option = options.first()
    val burned = energy(option.burnedInADay)
    val sum = paceSum(option.burnedInADay, pace, option.goals, unit)
    return when (why) {
        GoalOffer.Why.ActivityWasGuessed -> "Your goal counts on you being on your feet for a good part of the day. CalCounter used to choose that for you, and if you mostly sit, it's too high. Both goals here go by what you weigh now."
        is GoalOffer.Why.DiaryShows -> "About $burned a day, give or take ${energy(why.need.margin.toDouble())}, measured from ${why.need.days} days of your food and weight. $sum"
        is GoalOffer.Why.ReachedGoalWeight -> "Your trend is at ${unit.text(why.trendKg)}. To stay there, eat what you burn, which is about $burned a day."
        is GoalOffer.Why.AtWeight -> "At ${unit.text(why.kg)} and ${option.activity.inSentence(!settings.exerciseCounts)}, you burn about $burned a day. $sum"
    }
}

private fun Activity.inSentence(withExercise: Boolean): String = when (this) {
    Activity.Sedentary -> "mostly sitting"
    Activity.Light -> "on your feet a bit"
    Activity.Moderate -> "with exercise 3 to 5 days a week"
    Activity.Active -> "with exercise most days"
    Activity.VeryActive -> if (withExercise) "with a physical job or exercise twice a day" else "with a physical job"
}
