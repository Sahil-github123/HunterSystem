package app.huntersystem

import android.app.Application
import android.content.Context
import app.huntersystem.data.ExerciseRepository
import app.huntersystem.data.HunterDatabase
import app.huntersystem.data.ProfileRepository
import app.huntersystem.data.WorkoutRepository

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
}
