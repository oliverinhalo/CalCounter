package app.calcounter.data

import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.SettingsStore
import app.calcounter.domain.Activity
import app.calcounter.domain.BodyProfile
import app.calcounter.domain.EnergyNeed
import app.calcounter.domain.GoalCalculator
import app.calcounter.domain.Goals
import app.calcounter.domain.Pace
import app.calcounter.domain.WeighIn
import app.calcounter.domain.WeightTrend
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** A goal that fits better than the one somebody has. It only changes when they say so. */
data class GoalOffer(val why: Why, val pace: Pace, val options: List<Option>) {
    sealed interface Why {
        /** Before 1.13.1 an activity was chosen in advance, and it's easy to overlook. */
        data object ActivityWasGuessed : Why
        data class DiaryShows(val need: EnergyNeed.Measured) : Why
        data class ReachedGoalWeight(val trendKg: Double) : Why
        data class AtWeight(val kg: Double) : Why
    }

    data class Option(val activity: Activity, val burnedInADay: Double, val goals: Goals)
}

class GoalCheck(private val settings: SettingsStore, private val body: BodyRepository) {
    fun observe(today: LocalDate): Flow<GoalOffer?> {
        val recently = today.minusDays(EnergyNeed.WINDOW_DAYS.toLong())
        return combine(settings.settings, body.observeDay(today), body.observeWeighIns(recently, today), body.observeNeed(today)) { now, day, weighIns, need ->
            day.latestWeight?.let { latest -> offer(now, latest.kg, weighIns.map { it.toDomain() }, need.forGoal(now), today) }
        }.distinctUntilChanged()
    }

    /** @return an undo. */
    suspend fun accept(offer: GoalOffer, option: GoalOffer.Option, today: LocalDate = LocalDate.now()): suspend () -> Unit =
        change { before ->
            before.withNewGoal(today) {
                workedOut(option.goals, option.activity, offer.pace, isMeasured = offer.why is GoalOffer.Why.DiaryShows)
                    .copy(otherDaysKcal = (otherDaysKcal + option.goals.kcal - goalKcal).coerceIn(Goals.KcalRange))
            }
        }

    /** @return an undo. */
    suspend fun keep(offer: GoalOffer, today: LocalDate = LocalDate.now()): suspend () -> Unit =
        change { it.copy(goalWorkedOut = true, goalDecidedOn = today.toEpochDay(), refusedGoalKcal = offer.options.last().goals.kcal) }

    private suspend fun change(change: (Settings) -> Settings): suspend () -> Unit {
        val before = settings.current()
        settings.update(change)
        return { settings.update { it.withGoalOf(before) } }
    }

    companion object {
        private const val DAYS_TO_LEAVE_A_GOAL_ALONE = 14
        private const val LEAST_KCAL_WORTH_ASKING = 50

        fun offer(settings: Settings, latestKg: Double, recentWeighIns: List<WeighIn>, need: EnergyNeed.Measured?, today: LocalDate): GoalOffer? {
            if (!settings.goalFollowsAnswers) return null
            fun option(activity: Activity, pace: Pace): GoalOffer.Option? {
                val fitting = activity.takeIf { !settings.exerciseCounts || it in Activity.BesidesExercise }
                val profile = BodyProfile.of(settings.sex, settings.birthYear?.let { today.year - it }, settings.heightCm, latestKg, fitting, pace)
                val burned = need?.kcal?.toDouble() ?: profile?.let(GoalCalculator::burnedInADay) ?: return null
                return GoalOffer.Option(activity, burned, GoalCalculator.suggest(burned, latestKg, pace, settings.sex))
            }
            val trend = recentWeighIns.lastOrNull()?.let { WeightTrend.at(it.day, recentWeighIns) }
            val hasReached = trend != null && settings.goalWeightKg != null && when {
                settings.pace.kgPerWeek < 0 -> trend <= settings.goalWeightKg
                settings.pace.kgPerWeek > 0 -> trend >= settings.goalWeightKg
                else -> false
            }
            if (!hasReached && today.toEpochDay() - settings.goalDecidedOn < DAYS_TO_LEAVE_A_GOAL_ALONE) return null
            if (settings.activityWasGuessed && need == null && !hasReached) {
                val options = listOfNotNull(option(Activity.Sedentary, settings.pace), option(settings.activity, settings.pace))
                return GoalOffer(GoalOffer.Why.ActivityWasGuessed, settings.pace, options).takeIf { options.size == 2 }
            }
            val pace = if (hasReached) Pace.Maintain else settings.pace
            val best = option(settings.activity, pace) ?: return null
            val worthAsking = maxOf(LEAST_KCAL_WORTH_ASKING, need?.margin ?: 0)
            fun isFarFrom(kcal: Int?) = kcal == null || abs(best.goals.kcal - kcal) >= worthAsking
            if (!isFarFrom(settings.goalKcal) || !isFarFrom(settings.refusedGoalKcal)) return null
            val why = when {
                hasReached -> GoalOffer.Why.ReachedGoalWeight(trend)
                need != null -> GoalOffer.Why.DiaryShows(need)
                else -> GoalOffer.Why.AtWeight(latestKg)
            }
            return GoalOffer(why, pace, listOf(best))
        }
    }
}
