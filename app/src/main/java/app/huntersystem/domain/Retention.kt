package app.huntersystem.domain

import java.time.LocalDate

/** What a finished workout contributes to a weekly summary. */
data class SessionFacts(
    val epochDay: Long,
    val kcal: Double,
    val volumeKg: Double,
    val reps: Int,
    val cardioSec: Int,
    val distanceKm: Double,
    val exerciseIds: Set<String>,
)

/** A week's roll-up. Keeps everything the Recap screen needs once detailed logs are gone. */
data class WeekSummary(
    val weekStart: Long,
    val workouts: Int = 0,
    val workoutDays: Int = 0,
    val kcal: Double = 0.0,
    val volumeKg: Double = 0.0,
    val reps: Int = 0,
    val cardioSec: Int = 0,
    val distanceKm: Double = 0.0,
    /** exercise id -> number of workouts it appeared in */
    val exerciseCounts: Map<String, Int> = emptyMap(),
    val proteinTotalG: Double = 0.0,
    val proteinDays: Int = 0,
    val waterTotalMl: Int = 0,
    val waterDays: Int = 0,
    val sleepTotalMin: Int = 0,
    val sleepNights: Int = 0,
    val sleepGoodNights: Int = 0,
    /** Hunter Rank XP earned that week. */
    val xp: Int = 0,
) {
    /** Adds a later roll-up of the same week (e.g. a workout backfilled into an already-summarised week). */
    fun merge(o: WeekSummary): WeekSummary = copy(
        workouts = workouts + o.workouts,
        workoutDays = workoutDays + o.workoutDays,
        kcal = kcal + o.kcal,
        volumeKg = volumeKg + o.volumeKg,
        reps = reps + o.reps,
        cardioSec = cardioSec + o.cardioSec,
        distanceKm = distanceKm + o.distanceKm,
        exerciseCounts = (exerciseCounts.keys + o.exerciseCounts.keys).associateWith { (exerciseCounts[it] ?: 0) + (o.exerciseCounts[it] ?: 0) },
        proteinTotalG = proteinTotalG + o.proteinTotalG,
        proteinDays = proteinDays + o.proteinDays,
        waterTotalMl = waterTotalMl + o.waterTotalMl,
        waterDays = waterDays + o.waterDays,
        sleepTotalMin = sleepTotalMin + o.sleepTotalMin,
        sleepNights = sleepNights + o.sleepNights,
        sleepGoodNights = sleepGoodNights + o.sleepGoodNights,
        xp = xp + o.xp,
    )
}

/**
 * Storage strategy: full detail for the last [KEEP_DETAIL_MONTHS] months; anything older is rolled up into
 * one [WeekSummary] per Monday-to-Sunday week and the detailed rows are deleted. This keeps the database small
 * (a few KB per year of summaries) while Recap and long-term stats still work.
 */
object Retention {
    const val KEEP_DETAIL_MONTHS = 12L

    /** Monday of the week containing [epochDay]. 1970-01-01 (epoch day 0) was a Thursday. */
    fun weekStart(epochDay: Long): Long = epochDay - Math.floorMod(epochDay + 3, 7L)

    /** Weeks starting before this day are rolled up: the Monday of the week that is 12 months ago. */
    fun cutoffDay(today: Long): Long = weekStart(LocalDate.ofEpochDay(today).minusMonths(KEEP_DETAIL_MONTHS).toEpochDay())

    fun summarize(
        sessions: List<SessionFacts>,
        proteinByDay: Map<Long, Double>,
        waterByDay: Map<Long, Int>,
        sleepByDay: Map<Long, SleepResult>,
    ): List<WeekSummary> {
        val weeks = (sessions.map { it.epochDay } + proteinByDay.keys + waterByDay.keys + sleepByDay.keys)
            .map { weekStart(it) }.toSortedSet()
        return weeks.map { w ->
            val inWeek = { d: Long -> weekStart(d) == w }
            val s = sessions.filter { inWeek(it.epochDay) }
            val counts = s.flatMap { it.exerciseIds }.groupingBy { it }.eachCount()
            val protein = proteinByDay.filterKeys(inWeek).filterValues { it > 0 }
            val water = waterByDay.filterKeys(inWeek).filterValues { it > 0 }
            val sleep = sleepByDay.filterKeys(inWeek)
            WeekSummary(
                weekStart = w,
                workouts = s.size,
                workoutDays = s.map { it.epochDay }.distinct().size,
                kcal = s.sumOf { it.kcal },
                volumeKg = s.sumOf { it.volumeKg },
                reps = s.sumOf { it.reps },
                cardioSec = s.sumOf { it.cardioSec },
                distanceKm = s.sumOf { it.distanceKm },
                exerciseCounts = counts,
                proteinTotalG = protein.values.sum(),
                proteinDays = protein.size,
                waterTotalMl = water.values.sum(),
                waterDays = water.size,
                sleepTotalMin = sleep.values.sumOf { it.durationMin },
                sleepNights = sleep.size,
                sleepGoodNights = sleep.values.count { it.overall == Rating.GOOD },
            )
        }
    }
}
