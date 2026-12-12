package app.huntersystem.data

import app.huntersystem.domain.Bests
import app.huntersystem.domain.ChallengeSetup
import app.huntersystem.domain.DayActivity
import app.huntersystem.domain.DayExerciseSets
import app.huntersystem.domain.HunterStats
import app.huntersystem.domain.DayFacts
import app.huntersystem.domain.Progress
import app.huntersystem.domain.Retention
import app.huntersystem.domain.Scoring
import app.huntersystem.domain.Targets
import app.huntersystem.domain.TrackerFlags
import app.huntersystem.domain.Routines
import app.huntersystem.domain.SessionFacts
import app.huntersystem.domain.SleepResult
import app.huntersystem.domain.SleepRules
import app.huntersystem.domain.TrackingMode
import app.huntersystem.domain.WeekSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId

/** Everything in the database, as one JSON file. Unknown fields are ignored on import, so newer files stay readable. */
@Serializable
data class BackupFile(
    val app: String = APP_TAG,
    val format: Int = FORMAT,
    val dbVersion: Int,
    val exportedAt: Long,
    val profile: List<ProfileEntity> = emptyList(),
    val baselines: List<BaselineEntity> = emptyList(),
    val sessions: List<SessionEntity> = emptyList(),
    val sessionExercises: List<SessionExerciseEntity> = emptyList(),
    val sets: List<SetEntity> = emptyList(),
    val favourites: List<FavouriteEntity> = emptyList(),
    val customExercises: List<CustomExerciseEntity> = emptyList(),
    val foods: List<FoodEntity> = emptyList(),
    val foodLog: List<FoodLogEntity> = emptyList(),
    val water: List<WaterLogEntity> = emptyList(),
    val sleep: List<SleepLogEntity> = emptyList(),
    val weeklySummaries: List<WeeklySummaryEntity> = emptyList(),
    val customRivals: List<CustomRivalEntity> = emptyList(),
    /** Rank clock start and last-seen state, so rivals don't restart after a restore. */
    val meta: List<MetaEntity> = emptyList(),
    val bodyWeights: List<BodyWeightEntity> = emptyList(),
    val exerciseRecords: List<ExerciseRecordEntity> = emptyList(),
) {
    val workoutCount: Int get() = sessions.count { it.status == SessionEntity.DONE }

    /** Short description for the import confirmation. */
    fun describe(): String {
        val date = Instant.ofEpochMilli(exportedAt).atZone(ZoneId.systemDefault()).toLocalDate()
        val name = profile.firstOrNull()?.name?.takeIf { it.isNotBlank() } ?: "no profile"
        fun n(count: Int, word: String) = "$count $word" + if (count == 1) "" else "s"
        return "Backup from $date ($name): ${n(workoutCount, "workout")}, ${n(foodLog.size, "food entry").replace("entrys", "entries")}, " +
            "${n(water.size, "water entry").replace("entrys", "entries")}, ${n(sleep.size, "night")} of sleep, " +
            "${n(weeklySummaries.size, "weekly summary").replace("summarys", "summaries")}."
    }

    /** Null when the file is usable; otherwise why not. Checked before anything on the phone is touched. */
    fun problem(): String? {
        if (app != APP_TAG) return "This isn't a Hunter System backup."
        if (format > FORMAT) return "This backup comes from a newer app version. Update the app first."
        if (profile.isEmpty()) return "This backup has no profile in it."
        val sessionIds = sessions.map { it.id }.toSet()
        if (sessionExercises.any { it.sessionId !in sessionIds }) return "This backup is damaged (exercise without a workout)."
        val itemIds = sessionExercises.map { it.id }.toSet()
        if (sets.any { it.sessionExerciseId !in itemIds }) return "This backup is damaged (set without an exercise)."
        return null
    }

    companion object {
        const val APP_TAG = "HunterSystem"
        const val FORMAT = 1
    }
}

sealed interface ImportCheck {
    data class Ready(val backup: BackupFile) : ImportCheck
    data class Invalid(val reason: String) : ImportCheck
}

/** Backup export/import, delete-all and the yearly roll-up into weekly summaries. */
class DataRepository(
    private val dao: MaintenanceDao,
    private val profileDao: ProfileDao,
    private val exercises: ExerciseRepository,
) {
    private val lock = Mutex()
    private val _generation = MutableStateFlow(0)

    /** Goes up each time all data is replaced or deleted, so screens holding drafts can reload. */
    val generation: StateFlow<Int> = _generation.asStateFlow()

    val weeklySummaries: Flow<List<WeekSummary>> = dao.observeSummaries().map { list -> list.map { it.toDomain() } }

    /** Days before this one are only kept as weekly summaries. */
    fun detailCutoff(today: Long = WorkoutRepository.today()): Long = Retention.cutoffDay(today)

    // ---------------------------------------------------------------- backup

    suspend fun exportJson(): String = lock.withLock {
        val backup = dao.snapshot(System.currentTimeMillis(), HunterDatabase.VERSION)
        withContext(Dispatchers.Default) { json.encodeToString(BackupFile.serializer(), backup) }
    }

    fun check(text: String): ImportCheck {
        val backup = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: Exception) {
            return ImportCheck.Invalid("Couldn't read this file. Pick a .json backup exported from Hunter System.")
        }
        return backup.problem()?.let { ImportCheck.Invalid(it) } ?: ImportCheck.Ready(backup)
    }

    suspend fun replaceWith(backup: BackupFile) = lock.withLock {
        dao.replaceEverything(backup)
        _generation.value++
    }

    suspend fun deleteEverything() = lock.withLock {
        dao.deleteEverything()
        _generation.value++
    }

    // ---------------------------------------------------------------- roll-up

    /**
     * Moves detail older than the retention window into weekly summaries, then deletes that detail.
     * Safe to run on every app start: when nothing is old enough it reads a few empty lists and stops.
     * Returns the number of weeks written.
     */
    suspend fun rollUpOld(today: Long = WorkoutRepository.today()): Int = lock.withLock {
        val cutoff = Retention.cutoffDay(today)
        val sessions = dao.oldSessions(cutoff)
        val food = dao.oldFoodLog(cutoff)
        val water = dao.oldWater(cutoff)
        val sleep = dao.oldSleep(cutoff)
        if (sessions.isEmpty() && food.isEmpty() && water.isEmpty() && sleep.isEmpty()) return@withLock 0

        val lib = exercises.library.first()
        val routineIds = setOf(Routines.WARM_UP_ID, Routines.COOL_DOWN_ID)
        val itemsBySession = dao.oldItems(cutoff).groupBy { it.item.sessionId }
        val facts = sessions.map { s ->
            val items = itemsBySession[s.id].orEmpty()
            val doneSets = items.flatMap { it.sets }.filter { it.done }
            val timedItemIds = items.filter { w ->
                w.item.exerciseId !in routineIds &&
                    lib.get(w.item.exerciseId)?.mode.let { it == TrackingMode.DURATION || it == TrackingMode.DURATION_DISTANCE }
            }.map { it.item.id }.toSet()
            SessionFacts(
                epochDay = s.epochDay,
                kcal = s.kcal,
                volumeKg = s.volumeKg,
                reps = doneSets.sumOf { it.reps },
                cardioSec = doneSets.filter { it.sessionExerciseId in timedItemIds }.sumOf { it.durationSec },
                distanceKm = doneSets.sumOf { it.distanceKm },
                exerciseIds = items.map { it.item.exerciseId }.filter { it !in routineIds }.toSet(),
            )
        }
        val protein = food.groupBy { it.epochDay }.mapValues { (_, v) -> v.sumOf { it.proteinG } }
        val waterByDay = water.groupBy { it.epochDay }.mapValues { (_, v) -> v.sumOf { it.ml } }
        val sleepByDay: Map<Long, SleepResult> = sleep.groupBy { it.epochDay }
            .mapValues { (_, v) -> v.maxBy { it.loggedAt }.let { SleepRules.rate(it.bedMin, it.wakeMin) } }

        val dayOf = sessions.associate { it.id to it.epochDay }
        val activityRows = itemsBySession.values.flatten().mapNotNull { w ->
            val done = w.sets.filter { it.done }
            val day = dayOf[w.item.sessionId] ?: return@mapNotNull null
            if (done.isEmpty()) null else DayExerciseSets(day, w.item.exerciseId, done.size, done.sumOf { it.durationSec })
        }
        val activity = HunterStats.activityByDay(activityRows) { lib[it] }
        val xpByWeek = archiveXp(sessions, protein, waterByDay, sleepByDay, activity)
        val fresh = Retention.summarize(facts, protein, waterByDay, sleepByDay).map { it.copy(xp = xpByWeek[it.weekStart] ?: 0) }
        // A week can already have a summary if an old day was edited after an earlier roll-up: add to it.
        val existing = dao.summariesFor(fresh.map { it.weekStart }).associateBy { it.weekStart }
        val merged = fresh.map { w -> existing[w.weekStart]?.toDomain()?.merge(w) ?: w }
        // Keep each exercise's all-time bests, so records still compare against workouts older than 12 months.
        val oldBests = itemsBySession.values.flatten().groupBy { it.item.exerciseId }
            .mapValues { (_, items) -> Progress.bests(items.flatMap { it.sets }.filter { it.done }.map { it.toRow().log }) }
        val prevRecords = dao.recordsFor(oldBests.keys.toList()).associateBy { it.exerciseId }
        val records = oldBests.map { (id, b) -> (prevRecords[id]?.toBests()?.max(b) ?: b).toRecord(id) }
        dao.applyRollUp(cutoff, merged.map { it.toEntity() }, records)
        merged.size
    }

    /** Hunter Rank XP per week for days about to be rolled up, scored with today's settings. */
    private suspend fun archiveXp(
        sessions: List<SessionEntity>,
        protein: Map<Long, Double>,
        water: Map<Long, Int>,
        sleep: Map<Long, SleepResult>,
        activity: Map<Long, DayActivity>,
    ): Map<Long, Int> {
        val pe = profileDao.get() ?: return emptyMap()
        val p = ProfileRepository.toDomain(pe)
        val on = TrackerFlags(p.trackProtein, p.trackWater, p.trackSleep)
        val byDay = sessions.groupBy { it.epochDay }
        val days = (byDay.keys + protein.keys + water.keys + sleep.keys + activity.keys).map { d ->
            val a = activity[d]
            DayFacts(
                d, byDay[d]?.size ?: 0, byDay[d]?.sumOf { it.kcal } ?: 0.0, protein[d] ?: 0.0, water[d] ?: 0, sleep[d]?.overall,
                strengthSets = a?.strengthSets ?: 0, cardioMin = a?.cardioMin ?: 0, mobilityMin = a?.mobilityMin ?: 0,
            )
        }
        val proteinTarget = Targets.proteinG(p, pe.proteinTargetG)
        val waterTarget = { worked: Boolean -> Targets.waterMl(p, worked, pe.waterTargetMl) }
        return days.groupBy { Retention.weekStart(it.epochDay) }.mapValues { (week, list) ->
            Scoring.score(
                list, week + 6, on, p.sessionsPerWeekTarget, proteinTarget, waterTarget,
                challenges = ChallengeSetup(on, p.goal, proteinTarget, waterTarget),
            ).total
        }
    }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun ExerciseRecordEntity.toBests() = Bests(heaviestKg, e1rmKg, mostReps, longestHoldSec, longestDurationSec, longestDistanceKm)

        fun Bests.toRecord(id: String) = ExerciseRecordEntity(id, heaviestKg, e1rmKg, mostReps, longestHoldSec, longestDurationSec, longestDistanceKm)

        fun WeeklySummaryEntity.toDomain() = WeekSummary(
            weekStart = weekStart,
            workouts = workouts,
            workoutDays = workoutDays,
            kcal = kcal,
            volumeKg = volumeKg,
            reps = reps,
            cardioSec = cardioSec,
            distanceKm = distanceKm,
            exerciseCounts = runCatching { json.decodeFromString<Map<String, Int>>(exerciseCounts) }.getOrDefault(emptyMap()),
            proteinTotalG = proteinTotalG,
            proteinDays = proteinDays,
            waterTotalMl = waterTotalMl,
            waterDays = waterDays,
            sleepTotalMin = sleepTotalMin,
            sleepNights = sleepNights,
            sleepGoodNights = sleepGoodNights,
            xp = xp,
        )

        fun WeekSummary.toEntity() = WeeklySummaryEntity(
            weekStart = weekStart,
            workouts = workouts,
            workoutDays = workoutDays,
            kcal = kcal,
            volumeKg = volumeKg,
            reps = reps,
            cardioSec = cardioSec,
            distanceKm = distanceKm,
            exerciseCounts = json.encodeToString(exerciseCounts),
            proteinTotalG = proteinTotalG,
            proteinDays = proteinDays,
            waterTotalMl = waterTotalMl,
            waterDays = waterDays,
            sleepTotalMin = sleepTotalMin,
            sleepNights = sleepNights,
            sleepGoodNights = sleepGoodNights,
            xp = xp,
        )
    }
}
