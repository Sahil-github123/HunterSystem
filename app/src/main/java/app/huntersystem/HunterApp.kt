package app.huntersystem

import android.app.Application
import android.content.Context
import app.huntersystem.data.DayMark
import app.huntersystem.data.ExerciseRepository
import app.huntersystem.data.HunterDatabase
import app.huntersystem.data.ProfileRepository
import app.huntersystem.data.WorkoutRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class HunterApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Simple manual dependency wiring: one database, one instance of each repository. */
class AppContainer(context: Context) {
    private val db = HunterDatabase.create(context)
    val profiles = ProfileRepository(db.profileDao())
    val exercises = ExerciseRepository(context, db.extrasDao(), db.workoutDao())
    val workouts = WorkoutRepository(db.workoutDao(), exercises, profiles)

    /** Per-day markers for the calendar. */
    val dayMarks: Flow<Map<Long, DayMark>> = workouts.workoutDays.map { days -> days.associateWith { DayMark(workout = true) } }
}
