package app.huntersystem.data

import android.content.Context
import app.huntersystem.domain.Baseline
import app.huntersystem.domain.CalorieCalculator
import app.huntersystem.domain.Equipment
import app.huntersystem.domain.Exercise
import app.huntersystem.domain.ExerciseLibrary
import app.huntersystem.domain.ExerciseLog
import app.huntersystem.domain.FrequencyType
import app.huntersystem.domain.Goal
import app.huntersystem.domain.Muscle
import app.huntersystem.domain.PlannedSession
import app.huntersystem.domain.Profile
import app.huntersystem.domain.Progression
import app.huntersystem.domain.Routines
import app.huntersystem.domain.Section
import app.huntersystem.domain.SetDefaults
import app.huntersystem.domain.SetLog
import app.huntersystem.domain.Sex
import app.huntersystem.domain.TrackingMode
import app.huntersystem.domain.TrainingSetup
import app.huntersystem.domain.WorkoutStats
import app.huntersystem.domain.WorkoutTotals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

// ---------------------------------------------------------------- Profile

class ProfileRepository(private val dao: ProfileDao) {

    val profile: Flow<Profile?> = dao.observe().map { it?.toDomain() }

    val baselines: Flow<Map<String, Baseline>> = dao.observeBaselines().map { list ->
        list.associate { it.exerciseId to Baseline(it.exerciseId, it.reps, it.holdSeconds, it.weightKg) }
    }

    suspend fun current(): Profile? = dao.get()?.toDomain()

    suspend fun save(p: Profile) {
        val existing = dao.get()
        val createdAt = existing?.createdAt ?: System.currentTimeMillis()
        dao.upsert(
            ProfileEntity(
                name = p.name.trim(),
                sex = p.sex.name,
                age = p.age,
                heightCm = p.heightCm,
                weightKg = p.weightKg,
                goal = p.goal.name,
                frequencyType = p.frequencyType.name,
                daysPerWeek = p.daysPerWeek,
                trainingSetup = p.trainingSetup.name,
                favouriteSports = p.favouriteSports.joinToString(","),
                trackProtein = p.trackProtein,
                trackWater = p.trackWater,
                trackSleep = p.trackSleep,
                createdAt = createdAt,
                proteinTargetG = existing?.proteinTargetG ?: 0,
                waterTargetMl = existing?.waterTargetMl ?: 0,
            )
        )
    }

    suspend fun saveBaselines(items: List<Baseline>) {
        val now = System.currentTimeMillis()
        dao.upsertBaselines(items.map { BaselineEntity(it.exerciseId, it.reps, it.holdSeconds, it.weightKg, now) })
    }

    suspend fun baselinesNow(): Map<String, Baseline> =
        dao.getBaselines().associate { it.exerciseId to Baseline(it.exerciseId, it.reps, it.holdSeconds, it.weightKg) }

    private fun ProfileEntity.toDomain() = toDomain(this)

    companion object {
        fun toDomain(e: ProfileEntity) = with(e) { Profile(
        name = name,
        sex = enumOr(sex, Sex.MALE),
        age = age,
        heightCm = heightCm,
        weightKg = weightKg,
        goal = enumOr(goal, Goal.BUILD_MUSCLE),
        frequencyType = enumOr(frequencyType, FrequencyType.DAYS_PER_WEEK),
        daysPerWeek = daysPerWeek,
        trainingSetup = enumOr(trainingSetup, TrainingSetup.BOTH),
        favouriteSports = favouriteSports.split(",").filter { it.isNotBlank() },
        trackProtein = trackProtein,
        trackWater = trackWater,
        trackSleep = trackSleep,
    ) }
    }
}

inline fun <reified T : Enum<T>> enumOr(name: String, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: fallback

// ---------------------------------------------------------------- Exercises

class ExerciseRepository(
    private val context: Context,
    private val extras: ExerciseExtrasDao,
    private val workouts: WorkoutDao,
) {
    private val loadLock = Mutex()
    private var bundled: ExerciseLibrary? = null

    /** The bundled JSON library, parsed once on a background thread. */
    suspend fun bundledLibrary(): ExerciseLibrary = loadLock.withLock {
        bundled ?: withContext(Dispatchers.IO) {
            val text = context.assets.open("exercises.json").bufferedReader().use { it.readText() }
            ExerciseLibrary(ExerciseLibrary.parse(text).exercises)
        }.also { bundled = it }
    }

    /** Bundled exercises plus the user's custom ones. */
    val library: Flow<ExerciseLibrary> =
        combine(flow { emit(bundledLibrary()) }, extras.observeCustomExercises()) { lib, custom ->
            lib.plus(Routines.routineExercises(lib) + custom.map { it.toDomain() })
        }

    val favouriteIds: Flow<Set<String>> =
        extras.observeFavourites(FavouriteEntity.EXERCISE).map { list -> list.map { it.itemId }.toSet() }

    /** Exercises done in at least 2 sessions over the last 90 days, most frequent first. */
    val frequentIds: Flow<List<String>> =
        workouts.observeExerciseCounts(System.currentTimeMillis() - 90L * 24 * 3600 * 1000).map { counts ->
            WorkoutStats.frequentlyDone(counts.associate { it.exerciseId to it.sessions })
        }

    suspend fun setFavourite(exerciseId: String, favourite: Boolean) {
        if (favourite) extras.addFavourite(FavouriteEntity(FavouriteEntity.EXERCISE, exerciseId, System.currentTimeMillis()))
        else extras.removeFavourite(FavouriteEntity.EXERCISE, exerciseId)
    }

    suspend fun addCustom(name: String, section: Section, muscle: Muscle, met: Double): String {
        val mode = when (section) {
            Section.BODYWEIGHT -> TrackingMode.REPS
            Section.GYM -> TrackingMode.WEIGHT_REPS
            Section.CARDIO_SPORTS -> TrackingMode.DURATION_DISTANCE
            Section.WARMUP_STRETCH -> TrackingMode.HOLD
        }
        val equipment = when (section) {
            Section.BODYWEIGHT -> Equipment.BODYWEIGHT
            Section.GYM -> Equipment.MACHINE
            Section.CARDIO_SPORTS -> Equipment.NONE
            Section.WARMUP_STRETCH -> Equipment.BODYWEIGHT
        }
        val id = "custom_" + System.currentTimeMillis()
        extras.upsertCustomExercise(
            CustomExerciseEntity(id, name.trim(), section.name, muscle.name, equipment.name, mode.name, met, System.currentTimeMillis())
        )
        return id
    }

    private fun CustomExerciseEntity.toDomain() = Exercise(
        id = id,
        name = name,
        section = enumOr(section, Section.BODYWEIGHT),
        primaryMuscles = listOf(enumOr(primaryMuscle, Muscle.FULL_BODY)),
        equipment = enumOr(equipment, Equipment.NONE),
        mode = enumOr(mode, TrackingMode.REPS),
        met = met,
        metRef = "custom",
        custom = true,
    )

    companion object {
        fun defaultMetFor(section: Section): Double = when (section) {
            Section.BODYWEIGHT -> 3.8
            Section.GYM -> 3.5
            Section.CARDIO_SPORTS -> 6.0
            Section.WARMUP_STRETCH -> 2.3
        }

        /** Used if a logged exercise id is no longer in the library (e.g. renamed in the JSON). */
        fun unknown(id: String) = Exercise(
            id = id, name = "Unknown exercise ($id)", section = Section.BODYWEIGHT,
            primaryMuscles = listOf(Muscle.FULL_BODY), equipment = Equipment.NONE,
            mode = TrackingMode.REPS, met = 3.5, metRef = "02054",
        )
    }
}

// ---------------------------------------------------------------- Workouts

/** What happened on a day, for calendar dots. */
data class DayMark(val workout: Boolean = false, val protein: Boolean = false, val water: Boolean = false, val sleep: Boolean = false)

data class SetRow(val id: Long, val position: Int, val log: SetLog)

data class SessionItem(val itemId: Long, val exercise: Exercise, val sets: List<SetRow>) {
    fun toLog() = ExerciseLog(exercise, sets.map { it.log })
}

data class SessionDetail(val session: SessionEntity, val items: List<SessionItem>) {
    val totals: WorkoutTotals get() = CalorieCalculator.totals(items.map { it.toLog() }, session.bodyWeightKg)
    /** Muscles from ticked exercises, ignoring the warm-up/cool-down routines themselves. */
    val musclesWorked: List<Muscle>
        get() = items.filter { item -> item.exercise.id !in ROUTINE_IDS && item.sets.any { it.log.done } }
            .flatMap { it.exercise.allMuscles }

    fun has(exerciseId: String): Boolean = items.any { it.exercise.id == exerciseId }

    private companion object {
        val ROUTINE_IDS = setOf(Routines.WARM_UP_ID, Routines.COOL_DOWN_ID)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutRepository(
    private val dao: WorkoutDao,
    private val exercises: ExerciseRepository,
    private val profiles: ProfileRepository,
) {
    val activeSession: Flow<SessionEntity?> = dao.observeActive()

    val activeDetail: Flow<SessionDetail?> = dao.observeActive().flatMapLatest { s ->
        if (s == null) flowOf(null) else detailFlow(s.id)
    }

    fun detail(sessionId: Long): Flow<SessionDetail?> = detailFlow(sessionId)

    private fun detailFlow(sessionId: Long): Flow<SessionDetail?> =
        combine(dao.observeSession(sessionId), dao.observeItems(sessionId), exercises.library) { s, items, lib ->
            if (s == null) null else SessionDetail(
                s,
                items.map { w ->
                    SessionItem(
                        itemId = w.item.id,
                        exercise = lib[w.item.exerciseId] ?: ExerciseRepository.unknown(w.item.exerciseId),
                        sets = w.sets.sortedBy { it.position }.map { it.toRow() },
                    )
                },
            )
        }

    fun recent(limit: Int): Flow<List<SessionEntity>> = dao.observeFinished(limit)

    fun finishedSince(fromMillis: Long): Flow<List<SessionEntity>> = dao.observeFinishedSince(fromMillis)

    fun finishedOnDay(epochDay: Long): Flow<List<SessionEntity>> = dao.observeFinishedOnDay(epochDay)

    val workoutDays: Flow<Set<Long>> = dao.observeWorkoutDays().map { it.toSet() }

    /** Returns the active session id, creating a new session if none is running. */
    suspend fun startOrResume(): Long {
        dao.getActive()?.let { return it.id }
        val weight = profiles.current()?.weightKg ?: 70.0
        val now = System.currentTimeMillis()
        return dao.insertSession(
            SessionEntity(startedAt = now, status = SessionEntity.ACTIVE, bodyWeightKg = weight, epochDay = today())
        )
    }

    /**
     * Creates an already-finished, empty workout on a past (or today's) date, for logging a missed session.
     * It starts at 6 PM local time and lasts 45 minutes until edited.
     */
    suspend fun createBackfill(epochDay: Long): Long {
        val weight = profiles.current()?.weightKg ?: 70.0
        val start = LocalDate.ofEpochDay(epochDay).atTime(18, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return dao.insertSession(
            SessionEntity(
                startedAt = start,
                endedAt = start + 45 * 60_000L,
                status = SessionEntity.DONE,
                bodyWeightKg = weight,
                warmUpState = SessionEntity.WARM_UP_SKIPPED,
                epochDay = epochDay,
            )
        )
    }

    suspend fun setDurationMinutes(sessionId: Long, minutes: Int) {
        val s = dao.getSession(sessionId) ?: return
        dao.updateSession(s.copy(endedAt = s.startedAt + minutes.coerceIn(1, 24 * 60) * 60_000L))
    }

    suspend fun setWarmUp(sessionId: Long, state: String) {
        val s = dao.getSession(sessionId) ?: return
        dao.updateSession(s.copy(warmUpState = state))
    }

    /**
     * Logs the warm-up or cool-down routine as a done item, so its calories count like any exercise.
     * [routineId] is [Routines.WARM_UP_ID] or [Routines.COOL_DOWN_ID].
     */
    suspend fun logRoutine(sessionId: Long, routineId: String, seconds: Int) {
        val pos = dao.maxItemPosition(sessionId) + 1
        // Warm-up goes first in the list; cool-down goes last.
        val position = if (routineId == Routines.WARM_UP_ID) -1 else pos
        val itemId = dao.insertItem(SessionExerciseEntity(sessionId = sessionId, exerciseId = routineId, position = position))
        dao.insertSet(SetLog(durationSec = seconds, done = true).toEntity(itemId, 0))
        if (routineId == Routines.WARM_UP_ID) setWarmUp(sessionId, SessionEntity.WARM_UP_DONE)
        refreshTotals(sessionId)
    }

    /** Adds exercises with one pre-filled set each: last time's numbers, else the baseline, else defaults. */
    suspend fun addExercises(sessionId: Long, exerciseIds: List<String>) {
        val lib = exercises.library.first()
        val baselines = profiles.baselinesNow()
        val goal = profiles.current()?.goal ?: Goal.BUILD_MUSCLE
        val session = dao.getSession(sessionId)
        // In a finished workout, new sets start ticked: you are recording what you already did.
        val startDone = session?.status == SessionEntity.DONE
        var pos = dao.maxItemPosition(sessionId)
        for (id in exerciseIds) {
            val ex = lib[id] ?: continue
            pos++
            val itemId = dao.insertItem(SessionExerciseEntity(sessionId = sessionId, exerciseId = id, position = pos))
            // Pre-fill with the next step of the progression (from what you logged last time, or your baseline).
            val last = dao.lastDoneSets(id).map { it.toRow().log }
            val sets = Progression.next(ex, goal, last, baselines[id]).sets
            sets.forEachIndexed { i, set -> dao.insertSet(set.copy(done = startDone).toEntity(itemId, i)) }
            if (startDone) madeUp(sessionId, itemId, sets.size)
        }
        refreshTotals(sessionId)
    }

    /** Done sets from the most recent finished workout with each of [ids]. */
    suspend fun lastSetsFor(ids: Collection<String>): Map<String, List<SetLog>> =
        ids.associateWith { id -> dao.lastDoneSets(id).map { it.toRow().log } }

    /**
     * Starts a workout pre-filled with a recommended plan (sets not ticked yet). If a workout is already running,
     * returns it unchanged so nothing is lost.
     */
    suspend fun startPlanned(plan: PlannedSession): Long {
        dao.getActive()?.let { return it.id }
        val sessionId = startOrResume()
        plan.items.forEachIndexed { pos, p ->
            val itemId = dao.insertItem(SessionExerciseEntity(sessionId = sessionId, exerciseId = p.exercise.id, position = pos))
            p.prescription.sets.forEachIndexed { i, set -> dao.insertSet(set.copy(done = false).toEntity(itemId, i)) }
        }
        refreshTotals(sessionId)
        return sessionId
    }

    /** Adds a set copying the previous one, so repeating a set is a single tap. */
    suspend fun addSet(sessionId: Long, itemId: Long) {
        val sets = dao.getSets(itemId)
        val last = sets.lastOrNull()
        val startDone = dao.getSession(sessionId)?.status == SessionEntity.DONE
        val next = (last?.copy(id = 0) ?: SetEntity(sessionExerciseId = itemId, position = 0, reps = 10))
            .copy(position = (last?.position ?: -1) + 1, sessionExerciseId = itemId, done = startDone)
        dao.insertSet(next)
        if (startDone) madeUp(sessionId, itemId, 1)
        refreshTotals(sessionId)
    }

    suspend fun updateSet(sessionId: Long, itemId: Long, row: SetRow) {
        dao.updateSet(row.log.toEntity(itemId, row.position, row.id))
        refreshTotals(sessionId)
    }

    /** Sets added to a finished workout make up for ones left undone, so the day's quest can still be cleared. */
    private suspend fun madeUp(sessionId: Long, itemId: Long, count: Int) {
        val s = dao.getSession(sessionId) ?: return
        if (s.missedSets <= 0 || dao.isRoutineItem(itemId)) return
        dao.updateSession(s.copy(missedSets = (s.missedSets - count).coerceAtLeast(0)))
    }

    suspend fun deleteSet(sessionId: Long, setId: Long) {
        dao.deleteSet(setId)
        refreshTotals(sessionId)
    }

    suspend fun removeExercise(sessionId: Long, itemId: Long) {
        dao.deleteItem(itemId)
        refreshTotals(sessionId)
    }

    /** Recomputes the stored calorie and volume totals from the ticked sets. Daily totals and streaks read these. */
    suspend fun refreshTotals(sessionId: Long) {
        val s = dao.getSession(sessionId) ?: return
        val lib = exercises.library.first()
        val logs = dao.getItems(sessionId).map { w ->
            ExerciseLog(lib[w.item.exerciseId] ?: ExerciseRepository.unknown(w.item.exerciseId), w.sets.map { it.toRow().log })
        }
        val totals = CalorieCalculator.totals(logs, s.bodyWeightKg)
        if (totals.kcal != s.kcal || totals.volumeKg != s.volumeKg) {
            dao.updateSession(s.copy(kcal = totals.kcal, volumeKg = totals.volumeKg))
        }
    }

    /**
     * Drops unticked sets and empty exercises, stores totals and marks the session DONE.
     * Also used when you finish editing an old workout. Returns null (and deletes the session) if nothing was done.
     */
    /**
     * Ends a live workout (or saves an edited one). [minutes], if given, is how long the user says they trained:
     * the workout is stored as ending now and starting that many minutes earlier, so logging everything at the end
     * still records the real length. Calories don't depend on it (they come from the sets).
     */
    suspend fun finish(sessionId: Long, minutes: Int? = null): Long? {
        // Remember how many sets are being dropped as unticked, so the quest knows what was left undone.
        val undone = dao.countAllSets(sessionId) - dao.countDoneSets(sessionId)
        if (undone > 0) dao.getSession(sessionId)?.let { s -> dao.updateSession(s.copy(missedSets = s.missedSets + undone)) }
        dao.deleteUndoneSets(sessionId)
        dao.deleteEmptyItems(sessionId)
        val s = dao.getSession(sessionId) ?: return null
        if (dao.countItems(sessionId) == 0) {
            dao.deleteSession(sessionId)
            return null
        }
        if (s.status != SessionEntity.DONE) {
            val end = System.currentTimeMillis()
            val start = minutes?.let { end - it.coerceIn(1, 24 * 60) * 60_000L } ?: s.startedAt
            dao.updateSession(s.copy(status = SessionEntity.DONE, startedAt = start, endedAt = end))
        }
        refreshTotals(sessionId)
        return sessionId
    }

    suspend fun delete(sessionId: Long) = dao.deleteSession(sessionId)

    companion object {
        fun today(): Long = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
    }
}

internal fun SetEntity.toRow() = SetRow(id, position, SetLog(reps, weightKg, durationSec, distanceKm, done))

private fun SetLog.toEntity(itemId: Long, position: Int, id: Long = 0) =
    SetEntity(id, itemId, position, reps, weightKg, durationSec, distanceKm, done)

