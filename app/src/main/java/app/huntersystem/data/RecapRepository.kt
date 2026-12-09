package app.huntersystem.data

import app.huntersystem.domain.Recap
import app.huntersystem.domain.RecapData
import app.huntersystem.domain.RecapInput
import app.huntersystem.domain.RecapPeriod
import app.huntersystem.domain.RecapSession
import app.huntersystem.domain.SleepRules
import app.huntersystem.domain.Targets
import app.huntersystem.domain.TrackerFlags
import app.huntersystem.data.DataRepository.Companion.toDomain
import kotlinx.coroutines.flow.first

/** Collects everything a Recap needs for one period. Read-only. */
class RecapRepository(
    private val workoutDao: WorkoutDao,
    private val trackerDao: TrackerDao,
    private val rankDao: RankDao,
    private val maintenance: MaintenanceDao,
    private val exercises: ExerciseRepository,
    private val trackers: TrackerRepository,
) {
    suspend fun build(period: RecapPeriod): RecapData? {
        val t = trackers.targets.first() ?: return null
        val p = t.profile
        val today = WorkoutRepository.today()
        val range = period.range(today)
        val sessions = workoutDao.finishedBetween(range.first, range.last).map {
            RecapSession(it.epochDay, (((it.endedAt ?: it.startedAt) - it.startedAt) / 60_000L).toInt(), it.kcal, it.volumeKg)
        }
        val input = RecapInput(
            period = period,
            today = today,
            sessions = sessions,
            exerciseDays = workoutDao.dayExercisesBetween(range.first, range.last).map { it.epochDay to it.exerciseId },
            distanceKm = workoutDao.distanceBetween(range.first, range.last),
            protein = trackerDao.observeProteinByDay().first().associate { it.epochDay to it.amount },
            water = trackerDao.observeWaterByDay().first().associate { it.epochDay to it.amount.toInt() },
            sleep = rankDao.observeAllSleep().first().groupBy { it.epochDay }
                .mapValues { (_, v) -> v.last().let { SleepRules.rate(it.bedMin, it.wakeMin) } },
            summaries = maintenance.allSummaries().map { it.toDomain() },
            lib = exercises.library.first(),
            flags = TrackerFlags(p.trackProtein, p.trackWater, p.trackSleep),
            proteinTargetG = Targets.proteinG(p, t.proteinOverrideG),
            waterTarget = { worked -> Targets.waterMl(p, worked, t.waterOverrideMl) },
            weeklyTarget = p.sessionsPerWeekTarget,
        )
        return Recap.build(input)
    }
}
