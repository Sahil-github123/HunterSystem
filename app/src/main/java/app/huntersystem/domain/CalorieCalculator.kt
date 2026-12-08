package app.huntersystem.domain

/** MET-based calorie estimates. See [Methods.calorieMethodText] for the plain-language version. */
object CalorieCalculator {

    fun kcal(met: Double, weightKg: Double, seconds: Int): Double =
        if (seconds <= 0 || weightKg <= 0.0) 0.0 else met * weightKg * seconds / 3600.0

    /** Rest counted after each set. Warm-up & stretching moves flow into each other, so they get none. */
    fun restSeconds(exercise: Exercise): Int =
        if (exercise.section == Section.WARMUP_STRETCH) 0 else Methods.REST_SECONDS_PER_SET

    /** Seconds a set is assumed to last, including rest, for calorie purposes. */
    fun setSeconds(exercise: Exercise, set: SetLog): Int = when (exercise.mode) {
        TrackingMode.REPS, TrackingMode.WEIGHT_REPS ->
            if (set.reps > 0) set.reps * Methods.SECONDS_PER_REP + restSeconds(exercise) else 0
        TrackingMode.HOLD ->
            if (set.durationSec > 0) set.durationSec + restSeconds(exercise) else 0
        TrackingMode.DURATION, TrackingMode.DURATION_DISTANCE -> set.durationSec.coerceAtLeast(0)
    }

    /** MET for one set: uses the speed table when both time and distance are known. */
    fun metFor(exercise: Exercise, set: SetLog): Double {
        if (exercise.mode == TrackingMode.DURATION_DISTANCE &&
            exercise.speedMets.isNotEmpty() && set.durationSec > 0 && set.distanceKm > 0.0
        ) {
            val kmh = set.distanceKm / (set.durationSec / 3600.0)
            return metForSpeed(exercise.speedMets, kmh) ?: exercise.met
        }
        return exercise.met
    }

    fun metForSpeed(table: List<SpeedMet>, kmh: Double): Double? =
        table.sortedBy { it.minKmh }.lastOrNull { kmh >= it.minKmh }?.met

    fun setKcal(exercise: Exercise, set: SetLog, weightKg: Double): Double =
        if (!set.done) 0.0 else kcal(metFor(exercise, set), weightKg, setSeconds(exercise, set))

    fun exerciseKcal(log: ExerciseLog, weightKg: Double): Double =
        log.sets.sumOf { setKcal(log.exercise, it, weightKg) }

    fun totals(logs: List<ExerciseLog>, weightKg: Double): WorkoutTotals {
        var kcal = 0.0
        var volume = 0.0
        var reps = 0
        var hold = 0
        var cardio = 0
        var dist = 0.0
        var doneSets = 0
        for (log in logs) {
            for (s in log.doneSets) {
                doneSets++
                kcal += setKcal(log.exercise, s, weightKg)
                when (log.exercise.mode) {
                    TrackingMode.REPS -> reps += s.reps
                    TrackingMode.WEIGHT_REPS -> {
                        reps += s.reps
                        volume += s.reps * s.weightKg
                    }
                    TrackingMode.HOLD -> hold += s.durationSec
                    TrackingMode.DURATION -> cardio += s.durationSec
                    TrackingMode.DURATION_DISTANCE -> {
                        cardio += s.durationSec
                        dist += s.distanceKm
                    }
                }
            }
        }
        return WorkoutTotals(kcal, volume, reps, hold, cardio, dist, doneSets)
    }
}
