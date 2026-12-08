package app.huntersystem.domain

/** One logged set. Only fields that match the exercise's [TrackingMode] are used. */
data class SetLog(
    val reps: Int = 0,
    val weightKg: Double = 0.0,
    val durationSec: Int = 0,
    val distanceKm: Double = 0.0,
    val done: Boolean = false,
)

data class ExerciseLog(
    val exercise: Exercise,
    val sets: List<SetLog>,
) {
    val doneSets: List<SetLog> get() = sets.filter { it.done }
}

/** Totals for a workout, as shown on the session bar and finish summary. */
data class WorkoutTotals(
    val kcal: Double,
    val volumeKg: Double,
    val reps: Int,
    val holdSec: Int,
    val cardioSec: Int,
    val distanceKm: Double,
    val doneSets: Int,
)
