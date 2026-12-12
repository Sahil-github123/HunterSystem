package app.huntersystem.data

import app.huntersystem.data.DataRepository.Companion.toBests
import app.huntersystem.domain.Bests
import app.huntersystem.domain.Exercise
import app.huntersystem.domain.Progress
import app.huntersystem.domain.ProgressPoint
import app.huntersystem.domain.Record
import app.huntersystem.domain.RecordKind
import app.huntersystem.domain.SetHistory
import app.huntersystem.domain.SetLog
import app.huntersystem.domain.WeightEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class ExerciseProgress(
    val exercise: Exercise,
    val sessions: Int,
    val lastDay: Long,
    val kind: RecordKind,
    val points: List<ProgressPoint>,
    val allTime: Bests,
    /** Newest workout first: day + its done sets. */
    val history: List<Pair<Long, List<SetLog>>>,
)

data class ExerciseRow(val exercise: Exercise, val sessions: Int, val lastDay: Long)

class ProgressRepository(
    private val dao: ProgressDao,
    private val profileDao: ProfileDao,
    private val exercises: ExerciseRepository,
) {
    val weights: Flow<List<BodyWeightEntity>> = dao.observeWeights()

    val weightEntries: Flow<List<WeightEntry>> = weights.map { list ->
        // One value per day: the last one logged that day.
        list.groupBy { it.epochDay }.map { (d, v) -> WeightEntry(d, v.maxBy { it.loggedAt }.kg) }.sortedBy { it.epochDay }
    }

    /** Exercises you've logged, most recent first (warm-up / cool-down routines left out). */
    val exercisesDone: Flow<List<ExerciseRow>> = combine(dao.observeExercisesDone(), exercises.library) { rows, lib ->
        rows.filter { !it.exerciseId.startsWith("routine_") }.mapNotNull { r -> lib[r.exerciseId]?.let { ExerciseRow(it, r.sessions, r.lastDay) } }
    }

    fun progress(exerciseId: String): Flow<ExerciseProgress?> =
        combine(dao.observeSets(exerciseId), exercises.library, dao.observeRecords()) { rows, lib, records ->
            val ex = lib[exerciseId] ?: return@combine null
            val history = rows.map { SetHistory(it.sessionId, it.epochDay, SetLog(it.reps, it.weightKg, it.durationSec, it.distanceKm, true)) }
            val kind = Progress.chartKind(ex.mode, history)
            ExerciseProgress(
                exercise = ex,
                sessions = rows.map { it.sessionId }.distinct().size,
                lastDay = rows.maxOfOrNull { it.epochDay } ?: 0,
                kind = kind,
                points = Progress.points(kind, history),
                allTime = Progress.allTime(history, records.firstOrNull { it.exerciseId == exerciseId }?.toBests()),
                history = history.groupBy { it.sessionId }.values.map { s -> s.first().epochDay to s.map { it.set } }.reversed(),
            )
        }

    /** Records set in one workout, per exercise name, compared with every earlier workout (and archived bests). */
    suspend fun recordsIn(sessionId: Long, startedAt: Long, exerciseIds: List<String>): List<Pair<String, Record>> {
        val lib = exercises.library.first()
        val archived = dao.observeRecords().first().associateBy { it.exerciseId }
        return exerciseIds.distinct().filter { !it.startsWith("routine_") }.flatMap { id ->
            val ex = lib[id] ?: return@flatMap emptyList()
            val rows = dao.observeSets(id).first()
            val mine = rows.filter { it.sessionId == sessionId }.map { SetLog(it.reps, it.weightKg, it.durationSec, it.distanceKm, true) }
            if (mine.isEmpty()) return@flatMap emptyList()
            val earlierRows = rows.filter { it.sessionId != sessionId && it.startedAt < startedAt }
            val earlier = earlierRows.takeIf { it.isNotEmpty() }?.let { r -> Progress.bests(r.map { SetLog(it.reps, it.weightKg, it.durationSec, it.distanceKm, true) }) }
            val previous = listOfNotNull(earlier, archived[id]?.toBests()).reduceOrNull { a, b -> a.max(b) }
            Progress.records(ex.mode, Progress.bests(mine), previous).map { ex.name to it }
        }
    }

    /** Logs today's (or another day's) weight. If it's the newest entry, it also becomes your profile weight for calories and targets. */
    suspend fun logWeight(epochDay: Long, kg: Double) {
        dao.deleteWeightOn(epochDay)
        dao.insertWeight(BodyWeightEntity(epochDay = epochDay, kg = kg, loggedAt = System.currentTimeMillis()))
        val newest = dao.observeWeights().first().maxByOrNull { it.epochDay }
        if (newest?.epochDay == epochDay) {
            profileDao.get()?.let { profileDao.upsert(it.copy(weightKg = kg)) }
        }
    }

    suspend fun deleteWeight(id: Long) = dao.deleteWeight(id)
}
