package app.huntersystem

import android.app.Application
import android.content.Context
import app.huntersystem.data.DataRepository
import app.huntersystem.data.DayMark
import app.huntersystem.data.ExerciseRepository
import app.huntersystem.data.HunterDatabase
import app.huntersystem.data.PlanRepository
import app.huntersystem.data.ProgressRepository
import app.huntersystem.data.RankRepository
import app.huntersystem.data.RecapRepository
import app.huntersystem.data.ProfileRepository
import app.huntersystem.data.StatsRepository
import app.huntersystem.reminders.Reminders
import app.huntersystem.data.TrackerRepository
import app.huntersystem.data.WorkoutRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine

class HunterApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Roll detail older than 12 months into weekly summaries. Cheap when there is nothing to do.
        appScope.launch { runCatching { container.data.rollUpOld() } }
        // Keep reminder alarms in step with their settings (also after a restore or "delete all data").
        container.reminders.createChannel()
        appScope.launch { container.reminders.settings.collect { runCatching { container.reminders.scheduleAll(it) } } }
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}

/** Simple manual dependency wiring: one database, one instance of each repository. */
class AppContainer(context: Context) {
    private val db = HunterDatabase.create(context)
    val profiles = ProfileRepository(db.profileDao())
    val exercises = ExerciseRepository(context, db.extrasDao(), db.workoutDao())
    val workouts = WorkoutRepository(db.workoutDao(), exercises, profiles)

    val trackers = TrackerRepository(context, db.trackerDao(), db.extrasDao(), db.profileDao(), workouts)
    val data = DataRepository(db.maintenanceDao(), db.profileDao(), exercises)
    val plans = PlanRepository(db.workoutDao(), exercises, profiles, workouts)
    val ranks = RankRepository(context, db.rankDao(), db.trackerDao(), trackers, exercises)
    val progress = ProgressRepository(db.progressDao(), db.profileDao(), exercises)
    val restTimer = RestTimer(context)
    val settings = AppSettings(context)
    val reminders = Reminders(context, db.rankDao(), profiles, plans, workouts, trackers, db.progressDao())
    val stats = StatsRepository(db.progressDao(), db.trackerDao(), db.rankDao(), exercises, trackers)
    val recaps = RecapRepository(db.workoutDao(), db.trackerDao(), db.rankDao(), db.maintenanceDao(), exercises, trackers)

    /** Per-day markers for the calendar: workouts plus any tracker entries. */
    val dayMarks: Flow<Map<Long, DayMark>> = combine(
        workouts.workoutDays, trackers.proteinDays, trackers.waterDays, trackers.sleepDays,
    ) { w, p, wa, s ->
        (w + p + wa + s).associateWith { d -> DayMark(workout = d in w, protein = d in p, water = d in wa, sleep = d in s) }
    }
}
