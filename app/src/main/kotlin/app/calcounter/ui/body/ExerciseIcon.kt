package app.calcounter.ui.body

import androidx.annotation.DrawableRes
import app.calcounter.R
import app.calcounter.domain.Exercise

@get:DrawableRes
val Exercise.icon: Int
    get() = when (this) {
        Exercise.Walking, Exercise.BriskWalking -> R.drawable.ic_directions_walk
        Exercise.Running -> R.drawable.ic_directions_run
        Exercise.Cycling -> R.drawable.ic_directions_bike
        Exercise.Swimming -> R.drawable.ic_pool
        Exercise.Yoga, Exercise.Pilates -> R.drawable.ic_self_improvement
        Exercise.Hiit, Exercise.Circuits -> R.drawable.ic_timer
        Exercise.Football -> R.drawable.ic_sports_soccer
        Exercise.Hiking -> R.drawable.ic_hiking
        Exercise.ExerciseBike -> R.drawable.ic_pedal_bike
        Exercise.RowingMachine -> R.drawable.ic_rowing
        Exercise.StairMachine, Exercise.Stairs -> R.drawable.ic_stairs
        Exercise.Bodyweight, Exercise.Aerobics -> R.drawable.ic_sports_gymnastics
        Exercise.Stretching -> R.drawable.ic_accessibility_new
        Exercise.Dancing -> R.drawable.ic_music_note
        Exercise.Badminton -> R.drawable.ic_badminton
        Exercise.Basketball -> R.drawable.ic_sports_basketball
        Exercise.Boxing -> R.drawable.ic_sports_mma
        Exercise.Climbing -> R.drawable.ic_landscape
        Exercise.Cricket -> R.drawable.ic_sports_cricket
        Exercise.Golf -> R.drawable.ic_golf_course
        Exercise.IceSkating -> R.drawable.ic_ice_skating
        Exercise.MartialArts -> R.drawable.ic_sports_martial_arts
        Exercise.Paddling -> R.drawable.ic_kayaking
        Exercise.Rugby -> R.drawable.ic_sports_rugby
        Exercise.Skiing -> R.drawable.ic_downhill_skiing
        Exercise.Surfing -> R.drawable.ic_surfing
        Exercise.Squash, Exercise.TableTennis, Exercise.Tennis -> R.drawable.ic_sports_tennis
        Exercise.Volleyball -> R.drawable.ic_sports_volleyball
        Exercise.Gardening -> R.drawable.ic_potted_plant
        Exercise.Housework -> R.drawable.ic_mop
        Exercise.Strength, Exercise.CrossTrainer, Exercise.HorseRiding, Exercise.Other -> R.drawable.ic_exercise
    }
