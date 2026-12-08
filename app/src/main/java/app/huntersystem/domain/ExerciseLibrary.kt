package app.huntersystem.domain

import kotlinx.serialization.json.Json

/** Parses the bundled exercise JSON and answers simple questions about it. */
class ExerciseLibrary(val exercises: List<Exercise>) {

    private val byId: Map<String, Exercise> = exercises.associateBy { it.id }

    operator fun get(id: String): Exercise? = byId[id]

    fun section(section: Section): List<Exercise> = exercises.filter { it.section == section }

    val sports: List<Exercise> get() = exercises.filter { it.isSport }

    fun search(query: String, section: Section? = null): List<Exercise> {
        val q = query.trim().lowercase()
        return exercises.filter { e ->
            (section == null || e.section == section) &&
                (q.isEmpty() || e.name.lowercase().contains(q) ||
                    e.primaryMuscles.any { it.label.lowercase().contains(q) } ||
                    e.equipment.label.lowercase().contains(q))
        }
    }

    fun plus(extra: List<Exercise>): ExerciseLibrary = ExerciseLibrary(exercises + extra)

    companion object {
        val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): ExerciseLibraryFile = json.decodeFromString(ExerciseLibraryFile.serializer(), text)

        /** Problems that would break the app; checked by unit tests. */
        fun validate(file: ExerciseLibraryFile): List<String> {
            val problems = mutableListOf<String>()
            val dupes = file.exercises.groupBy { it.id }.filter { it.value.size > 1 }.keys
            if (dupes.isNotEmpty()) problems += "Duplicate ids: $dupes"
            file.exercises.forEach { e ->
                if (e.met !in 1.0..25.0) problems += "${e.id}: MET ${e.met} out of range"
                if (e.primaryMuscles.isEmpty()) problems += "${e.id}: no primary muscle"
                if (e.name.isBlank()) problems += "${e.id}: blank name"
                if (e.speedMets.isNotEmpty() && e.mode != TrackingMode.DURATION_DISTANCE) problems += "${e.id}: speed table needs DURATION_DISTANCE"
            }
            Routines.allStepIds.forEach { id ->
                if (file.exercises.none { it.id == id }) problems += "Routine step missing from library: $id"
            }
            BaselineTests.tests.forEach { t ->
                if (file.exercises.none { it.id == t.exerciseId }) problems += "Baseline exercise missing: ${t.exerciseId}"
            }
            return problems
        }
    }
}

/** Defaults used to pre-fill a new set when there is no history or baseline. */
object SetDefaults {
    fun forMode(mode: TrackingMode): SetLog = when (mode) {
        TrackingMode.REPS -> SetLog(reps = 10)
        TrackingMode.WEIGHT_REPS -> SetLog(reps = 10, weightKg = 10.0)
        TrackingMode.HOLD -> SetLog(durationSec = 30)
        TrackingMode.DURATION -> SetLog(durationSec = 30 * 60)
        TrackingMode.DURATION_DISTANCE -> SetLog(durationSec = 20 * 60)
    }

    /** Pre-fill from the baseline test: roughly 70% of a max-effort rep count, as a comfortable working set. */
    fun fromBaseline(mode: TrackingMode, b: Baseline): SetLog? = when (mode) {
        TrackingMode.REPS -> if (b.reps > 0) SetLog(reps = (b.reps * 0.7).toInt().coerceAtLeast(1)) else null
        TrackingMode.HOLD -> if (b.holdSeconds > 0) SetLog(durationSec = (b.holdSeconds * 0.7).toInt().coerceAtLeast(10)) else null
        TrackingMode.WEIGHT_REPS -> if (b.weightKg > 0) SetLog(reps = BaselineTests.BASELINE_WEIGHT_REPS, weightKg = b.weightKg) else null
        else -> null
    }
}

/** History-based helpers. */
object WorkoutStats {
    /** Most frequently done exercise ids, most used first. [counts] maps id to number of sessions it appeared in. */
    fun frequentlyDone(counts: Map<String, Int>, limit: Int = 8, minCount: Int = 2): List<String> =
        counts.entries.filter { it.value >= minCount }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(limit)
            .map { it.key }

    /** Consecutive days with a workout, counting back from today (or yesterday if today has none yet). Days are epoch-day numbers. */
    fun dayStreak(workoutDays: Set<Long>, today: Long): Int {
        var day = if (today in workoutDays) today else today - 1
        var streak = 0
        while (day in workoutDays) {
            streak++
            day--
        }
        return streak
    }
}
