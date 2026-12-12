package app.huntersystem.domain

import kotlin.math.roundToInt

/** One done set with the day it happened, for progress charts and records. */
data class SetHistory(val sessionId: Long, val epochDay: Long, val set: SetLog)

/** The best numbers for one exercise, in one workout or across all time. */
data class Bests(
    val heaviestKg: Double = 0.0,
    val e1rmKg: Double = 0.0,
    val mostReps: Int = 0,
    val longestHoldSec: Int = 0,
    val longestDurationSec: Int = 0,
    val longestDistanceKm: Double = 0.0,
) {
    fun max(o: Bests) = Bests(
        maxOf(heaviestKg, o.heaviestKg), maxOf(e1rmKg, o.e1rmKg), maxOf(mostReps, o.mostReps),
        maxOf(longestHoldSec, o.longestHoldSec), maxOf(longestDurationSec, o.longestDurationSec), maxOf(longestDistanceKm, o.longestDistanceKm),
    )
}

enum class RecordKind(val label: String) {
    E1RM("Estimated 1-rep max"),
    HEAVIEST("Heaviest weight"),
    MOST_REPS("Most reps in a set"),
    LONGEST_HOLD("Longest hold"),
    LONGEST_TIME("Longest session"),
    LONGEST_DISTANCE("Longest distance"),
}

data class Record(val kind: RecordKind, val value: String, val previous: String)

/** One point on an exercise's progress chart: the workout's best value for the exercise's main metric. */
data class ProgressPoint(val epochDay: Long, val value: Double)

object Progress {
    /** Epley's formula is reliable up to about this many reps; above it the estimate is skipped. */
    const val E1RM_MAX_REPS = 12

    /** Estimated one-rep max (Epley, 1985): weight × (1 + reps / 30). One rep = the weight itself. */
    fun e1rm(weightKg: Double, reps: Int): Double = when {
        weightKg <= 0 || reps <= 0 || reps > E1RM_MAX_REPS -> 0.0
        reps == 1 -> weightKg
        else -> weightKg * (1 + reps / 30.0)
    }

    fun bests(sets: List<SetLog>): Bests = Bests(
        heaviestKg = sets.filter { it.reps > 0 }.maxOfOrNull { it.weightKg } ?: 0.0,
        e1rmKg = sets.maxOfOrNull { e1rm(it.weightKg, it.reps) } ?: 0.0,
        mostReps = sets.maxOfOrNull { it.reps } ?: 0,
        longestHoldSec = sets.maxOfOrNull { it.durationSec } ?: 0,
        longestDurationSec = sets.sumOf { it.durationSec },
        longestDistanceKm = sets.sumOf { it.distanceKm },
    )

    /** Which numbers count as records for this kind of exercise. */
    fun kindsFor(mode: TrackingMode): List<RecordKind> = when (mode) {
        TrackingMode.WEIGHT_REPS -> listOf(RecordKind.E1RM, RecordKind.HEAVIEST, RecordKind.MOST_REPS)
        TrackingMode.REPS -> listOf(RecordKind.MOST_REPS)
        TrackingMode.HOLD -> listOf(RecordKind.LONGEST_HOLD)
        TrackingMode.DURATION -> listOf(RecordKind.LONGEST_TIME)
        TrackingMode.DURATION_DISTANCE -> listOf(RecordKind.LONGEST_DISTANCE, RecordKind.LONGEST_TIME)
    }

    private fun value(b: Bests, k: RecordKind): Double = when (k) {
        RecordKind.E1RM -> b.e1rmKg
        RecordKind.HEAVIEST -> b.heaviestKg
        RecordKind.MOST_REPS -> b.mostReps.toDouble()
        RecordKind.LONGEST_HOLD -> b.longestHoldSec.toDouble()
        RecordKind.LONGEST_TIME -> b.longestDurationSec.toDouble()
        RecordKind.LONGEST_DISTANCE -> b.longestDistanceKm
    }

    fun format(k: RecordKind, v: Double): String = when (k) {
        RecordKind.E1RM, RecordKind.HEAVIEST -> "${trim(v)} kg"
        RecordKind.MOST_REPS -> "${v.roundToInt()} reps"
        RecordKind.LONGEST_HOLD -> "${v.roundToInt()} s"
        RecordKind.LONGEST_TIME -> "${(v / 60).roundToInt()} min"
        RecordKind.LONGEST_DISTANCE -> "${"%.2f".format(v)} km"
    }

    /**
     * Records set by [current] compared with everything before it. The first time you do an exercise sets no
     * records (there's nothing to beat), so a new exercise doesn't spam you with trophies.
     */
    fun records(mode: TrackingMode, current: Bests, previous: Bests?): List<Record> {
        if (previous == null) return emptyList()
        return kindsFor(mode).mapNotNull { k ->
            val now = value(current, k)
            val before = value(previous, k)
            if (now > before && before > 0) Record(k, format(k, now), format(k, before)) else null
        }
    }

    fun methodText(): String = buildString {
        appendLine("Weighted lifts are charted by estimated 1-rep max, using Epley's formula: weight × (1 + reps ÷ 30). Sets over $E1RM_MAX_REPS reps are left out because the estimate gets unreliable.")
        appendLine()
        appendLine("A workout sets a record when it beats every earlier workout of that exercise: estimated 1-rep max, heaviest weight or most reps for weighted lifts; most reps for bodyweight; longest hold; longest time or distance for cardio. The first time you do an exercise sets no record. All-time bests are kept when old workouts are rolled up after 12 months.")
        appendLine()
        append("Rest timer after a ticked set: weighted ${RestRules.seconds(TrackingMode.WEIGHT_REPS, Goal.BUILD_MUSCLE)} s when building muscle (${RestRules.seconds(TrackingMode.WEIGHT_REPS, Goal.LOSE_WEIGHT)} s otherwise), bodyweight ${RestRules.seconds(TrackingMode.REPS, Goal.BUILD_MUSCLE)} / ${RestRules.seconds(TrackingMode.REPS, Goal.LOSE_WEIGHT)} s, holds ${RestRules.seconds(TrackingMode.HOLD, Goal.BUILD_MUSCLE)} s, none for cardio. Adjust by ${RestRules.STEP_SEC} s or skip.")
    }

    /** The main chart metric: e1RM for weighted, reps for bodyweight, seconds for holds, km or minutes for cardio. */
    fun chartKind(mode: TrackingMode, history: List<SetHistory>): RecordKind = when (mode) {
        TrackingMode.WEIGHT_REPS -> if (history.any { e1rm(it.set.weightKg, it.set.reps) > 0 }) RecordKind.E1RM else RecordKind.HEAVIEST
        TrackingMode.REPS -> RecordKind.MOST_REPS
        TrackingMode.HOLD -> RecordKind.LONGEST_HOLD
        TrackingMode.DURATION -> RecordKind.LONGEST_TIME
        TrackingMode.DURATION_DISTANCE -> if (history.any { it.set.distanceKm > 0 }) RecordKind.LONGEST_DISTANCE else RecordKind.LONGEST_TIME
    }

    /** One point per workout, oldest first. */
    fun points(kind: RecordKind, history: List<SetHistory>): List<ProgressPoint> =
        history.groupBy { it.sessionId }.values
            .map { sets -> ProgressPoint(sets.first().epochDay, value(bests(sets.map { it.set }), kind)) }
            .filter { it.value > 0 }
            .sortedBy { it.epochDay }

    /** All-time bests from history plus anything archived after the 12-month roll-up. */
    fun allTime(history: List<SetHistory>, archived: Bests?): Bests =
        bests(history.map { it.set }).let { b -> archived?.let { b.max(it) } ?: b }

    fun valueOf(b: Bests, k: RecordKind): Double = value(b, k)

    private fun trim(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(v)
}

/** Rest between sets. Longer for heavy lifting, shorter for fat-loss circuits. */
object RestRules {
    fun seconds(mode: TrackingMode, goal: Goal): Int? = when (mode) {
        TrackingMode.WEIGHT_REPS -> if (goal == Goal.BUILD_MUSCLE) 90 else 60
        TrackingMode.REPS -> if (goal == Goal.BUILD_MUSCLE) 60 else 45
        TrackingMode.HOLD -> 45
        TrackingMode.DURATION, TrackingMode.DURATION_DISTANCE -> null
    }

    const val STEP_SEC = 15
}

data class WeightEntry(val epochDay: Long, val kg: Double)

/** Body-weight trend: a 7-day average smooths out daily water swings. */
object WeightTrend {
    const val AVERAGE_DAYS = 7

    /** For each entry, the average of entries in the [AVERAGE_DAYS] days ending that day. */
    fun smoothed(entries: List<WeightEntry>): List<WeightEntry> {
        val sorted = entries.sortedBy { it.epochDay }
        return sorted.map { e ->
            val window = sorted.filter { it.epochDay in (e.epochDay - AVERAGE_DAYS + 1)..e.epochDay }
            WeightEntry(e.epochDay, window.sumOf { it.kg } / window.size)
        }
    }

    /** Change in the smoothed weight over the last [days] days (null if not enough data). */
    fun change(entries: List<WeightEntry>, days: Int, today: Long): Double? {
        val s = smoothed(entries)
        val last = s.lastOrNull() ?: return null
        val before = s.lastOrNull { it.epochDay <= today - days } ?: s.firstOrNull()?.takeIf { it != last } ?: return null
        return last.kg - before.kg
    }
}
