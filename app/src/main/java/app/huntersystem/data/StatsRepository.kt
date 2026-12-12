package app.huntersystem.data

import app.huntersystem.data.DataRepository.Companion.toBests
import app.huntersystem.domain.DoneSet
import app.huntersystem.domain.HunterStats
import app.huntersystem.domain.Rating
import app.huntersystem.domain.SetLog
import app.huntersystem.domain.SleepRules
import app.huntersystem.domain.StatSheet
import app.huntersystem.domain.Targets
import app.huntersystem.domain.TrackerFlags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

/** The Hunter stats radar: six 0–100 scores for the last 28 days, and the 28 days before for comparison. */
class StatsRepository(
    private val progressDao: ProgressDao,
    private val trackerDao: TrackerDao,
    private val rankDao: RankDao,
    private val exercises: ExerciseRepository,
    private val trackers: TrackerRepository,
) {
    private data class Logs(
        val sets: List<DoneSetRow>,
        val records: List<ExerciseRecordEntity>,
        val protein: List<DayAmount>,
        val water: List<DayAmount>,
        val sleep: List<SleepLogEntity>,
    )

    private val logs: Flow<Logs> = combine(
        progressDao.observeAllDoneSets(), progressDao.observeRecords(), trackerDao.observeProteinByDay(),
        trackerDao.observeWaterByDay(), rankDao.observeAllSleep(),
    ) { s, r, p, w, sl -> Logs(s, r, p, w, sl) }

    val sheet: Flow<StatSheet?> = combine(logs, exercises.library, trackers.targets) { l, lib, t ->
        val p = t?.profile ?: return@combine null
        val today = WorkoutRepository.today()
        val sets = l.sets.map { DoneSet(it.exerciseId, it.sessionId, it.epochDay, it.startedAt, SetLog(it.reps, it.weightKg, it.durationSec, it.distanceKm, true)) }
        val protein = l.protein.associate { it.epochDay to it.amount }
        val water = l.water.associate { it.epochDay to it.amount.toInt() }
        val goodSleep = l.sleep.groupBy { it.epochDay }
            .filterValues { v -> v.last().let { SleepRules.rate(it.bedMin, it.wakeMin).overall } == Rating.GOOD }.keys
        val firstDay = listOfNotNull(
            sets.minOfOrNull { it.epochDay }, protein.keys.minOrNull(), water.keys.minOrNull(), l.sleep.minOfOrNull { it.epochDay },
        ).minOrNull()

        val flags = TrackerFlags(p.trackProtein, p.trackWater, p.trackSleep)
        val proteinTarget = Targets.proteinG(p, t.proteinOverrideG)
        val workoutDays = sets.filter { !it.exerciseId.startsWith("routine") }.map { it.epochDay }.toSet()
        val waterTarget = { day: Long -> Targets.waterMl(p, day in workoutDays, t.waterOverrideMl) }
        val recordDays = HunterStats.recordDays(sets, { lib[it] }, l.records.associate { it.exerciseId to it.toBests() })

        val (cur, prev) = HunterStats.windows(today, firstDay)
        fun score(w: HunterStats.Window) = HunterStats.scores(
            HunterStats.totals(
                sets, { lib[it] }, w,
                HunterStats.vitality(w, flags, protein, proteinTarget, water, waterTarget, goodSleep),
                recordDays,
            ),
            p.sessionsPerWeekTarget,
        )
        StatSheet(score(cur), prev?.let { score(it) }, cur.days)
    }.flowOn(Dispatchers.Default)
}
