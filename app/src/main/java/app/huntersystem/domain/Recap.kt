package app.huntersystem.domain

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

/** Which stretch of time a Recap covers. */
enum class RecapPeriod(val label: String) {
    LAST_6_MONTHS("Last 6 months"),
    THIS_YEAR("This year"),
    LAST_YEAR("Last year");

    /** Inclusive epoch-day range. */
    fun range(today: Long): LongRange {
        val d = LocalDate.ofEpochDay(today)
        return when (this) {
            LAST_6_MONTHS -> d.minusMonths(6).plusDays(1).toEpochDay()..today
            THIS_YEAR -> d.withDayOfYear(1).toEpochDay()..today
            LAST_YEAR -> d.minusYears(1).withDayOfYear(1).toEpochDay()..d.withDayOfYear(1).minusDays(1).toEpochDay()
        }
    }

    fun title(today: Long): String {
        val d = LocalDate.ofEpochDay(today)
        return when (this) {
            LAST_6_MONTHS -> "Your last 6 months"
            THIS_YEAR -> "Your ${d.year} so far"
            LAST_YEAR -> "Your ${d.year - 1}"
        }
    }
}

data class RecapSession(val epochDay: Long, val minutes: Int, val kcal: Double, val volumeKg: Double)

data class RecapInput(
    val period: RecapPeriod,
    val today: Long,
    val sessions: List<RecapSession>,
    /** (day, exercise id) for each exercise in each workout, within the period. */
    val exerciseDays: List<Pair<Long, String>>,
    val distanceKm: Double,
    val protein: Map<Long, Double>,
    val water: Map<Long, Int>,
    val sleep: Map<Long, SleepResult>,
    /** Weekly summaries for weeks older than the detail window that fall in the period. */
    val summaries: List<WeekSummary>,
    val lib: ExerciseLibrary,
    val flags: TrackerFlags,
    val proteinTargetG: Int,
    val waterTarget: (Boolean) -> Int,
    val weeklyTarget: Int,
)

data class TopItem(val name: String, val count: Int)

data class RecapData(
    val title: String,
    val rangeText: String,
    val workouts: Int,
    val activeDays: Int,
    val minutes: Int,
    val kcal: Double,
    val volumeKg: Double,
    val distanceKm: Double,
    val topExercises: List<TopItem>,
    val topMuscles: List<TopItem>,
    val favouriteWeekday: String?,
    val longestStreak: Int,
    val activeWeeks: Int,
    val totalWeeks: Int,
    val targetWeeks: Int,
    val bestWeekWorkouts: Int,
    val sportsPlayed: List<TopItem>,
    val proteinGoalDays: Int?,
    val waterGoalDays: Int?,
    val avgSleepMin: Int?,
    val goodNights: Int?,
    val xp: Int,
    val hunterClass: String,
    val classLine: String,
) {
    val isEmpty: Boolean get() = workouts == 0 && (proteinGoalDays ?: 0) == 0 && (avgSleepMin ?: 0) == 0

    /** Playful comparisons, rounded. */
    val samosas: Int get() = (kcal / KCAL_PER_SAMOSA).roundToInt()
    val cars: Double get() = volumeKg / KG_PER_CAR

    companion object {
        const val KCAL_PER_SAMOSA = 250.0
        const val KG_PER_CAR = 1_200.0
    }
}

object Recap {
    fun build(i: RecapInput): RecapData {
        val range = i.period.range(i.today)
        val sessions = i.sessions.filter { it.epochDay in range }
        val exDays = i.exerciseDays.filter { it.first in range }
        val summaries = i.summaries.filter { it.weekStart + 6 >= range.first && it.weekStart <= range.last }

        val workouts = sessions.size + summaries.sumOf { it.workouts }
        val days = sessions.map { it.epochDay }.toSet()
        val activeDays = days.size + summaries.sumOf { it.workoutDays }
        val kcal = sessions.sumOf { it.kcal } + summaries.sumOf { it.kcal }
        val volume = sessions.sumOf { it.volumeKg } + summaries.sumOf { it.volumeKg }
        val minutes = sessions.sumOf { it.minutes } + summaries.sumOf { it.cardioSec / 60 }
        val distance = i.distanceKm + summaries.sumOf { it.distanceKm }

        val routineIds = setOf(Routines.WARM_UP_ID, Routines.COOL_DOWN_ID)
        val counts = (exDays.map { it.second }.filter { it !in routineIds }.groupingBy { it }.eachCount().entries.map { it.key to it.value } +
            summaries.flatMap { it.exerciseCounts.entries.map { e -> e.key to e.value } })
            .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
        val topExercises = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .mapNotNull { e -> i.lib[e.key]?.takeIf { !it.isSport }?.let { TopItem(it.name, e.value) } }
            .take(5)
        val muscles = counts.flatMap { (id, n) -> i.lib[id]?.primaryMuscles.orEmpty().filter { it != Muscle.CARDIO }.map { it to n } }
            .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
            .entries.sortedByDescending { it.value }.take(3).map { TopItem(it.key.label, it.value) }
        val sports = counts.mapNotNull { (id, n) -> i.lib[id]?.takeIf { it.isSport }?.let { TopItem(it.name, n) } }.sortedByDescending { it.count }

        val weekday = sessions.groupingBy { LocalDate.ofEpochDay(it.epochDay).dayOfWeek }.eachCount().maxByOrNull { it.value }?.key
        val weeks = sessions.groupBy { Retention.weekStart(it.epochDay) }.mapValues { it.value.size }
        val summaryWeeks = summaries.associate { it.weekStart to it.workouts }
        val allWeeks = weeks + summaryWeeks
        val totalWeeks = (((range.last - Retention.weekStart(range.first)) / 7) + 1).toInt()

        // Exercise mix decides the "Hunter class".
        val sectionCounts = counts.entries.groupBy { i.lib[it.key]?.let { ex -> if (ex.isSport) "SPORT" else ex.section.name } ?: "OTHER" }
            .mapValues { e -> e.value.sumOf { it.value } }
        val total = sectionCounts.values.sum().coerceAtLeast(1)
        fun share(k: String) = (sectionCounts[k] ?: 0).toDouble() / total
        val activeWeeks = allWeeks.count { it.value > 0 }
        val consistency = activeWeeks.toDouble() / totalWeeks.coerceAtLeast(1)
        val adjective = when {
            consistency >= 0.8 -> "Relentless"
            consistency >= 0.5 -> "Steady"
            else -> "Awakening"
        }
        val (cls, line) = when {
            workouts == 0 -> "Dormant Hunter" to "The gate is open. Your story starts with the next workout."
            share("SPORT") >= 0.3 -> "Arena Champion" to "You'd rather play than count reps, and it shows."
            share(Section.CARDIO_SPORTS.name) >= 0.4 -> "Shadow Runner" to "Lungs of steel. Distance doesn't scare you."
            share(Section.GYM.name) >= 0.5 -> "Iron Vanguard" to "Barbells, dumbbells, machines: you came to lift."
            share(Section.BODYWEIGHT.name) >= 0.5 -> "Calisthenics Ronin" to "No gym needed. Your body is the weapon."
            else -> "Balanced Hunter" to "Strength, cardio, a bit of everything. Hard to counter."
        }

        // Trackers (detail only: summaries keep totals, not goal days).
        val proteinDays = if (i.flags.protein) i.protein.filterKeys { it in range }.count { it.value >= i.proteinTargetG && i.proteinTargetG > 0 } else null
        val waterDays = if (i.flags.water) i.water.filterKeys { it in range }.count { (d, ml) -> ml >= i.waterTarget(d in days) } else null
        val nights = i.sleep.filterKeys { it in range }
        val avgSleep = if (i.flags.sleep && nights.isNotEmpty()) nights.values.sumOf { it.durationMin } / nights.size else if (i.flags.sleep) 0 else null
        val good = if (i.flags.sleep) nights.values.count { it.overall == Rating.GOOD } + summaries.sumOf { it.sleepGoodNights } else null

        val facts = (days + i.protein.keys.filter { it in range } + i.water.keys.filter { it in range } + nights.keys).map { d ->
            val s = sessions.filter { it.epochDay == d }
            DayFacts(d, s.size, s.sumOf { it.kcal }, i.protein[d] ?: 0.0, i.water[d] ?: 0, nights[d]?.overall)
        }
        val xp = Scoring.score(facts, range.last, i.flags, i.weeklyTarget, i.proteinTargetG, i.waterTarget).total + summaries.sumOf { it.xp }

        val from = LocalDate.ofEpochDay(range.first)
        val to = LocalDate.ofEpochDay(range.last)
        return RecapData(
            title = i.period.title(i.today),
            rangeText = "${from.dayOfMonth} ${month(from)} ${from.year} – ${to.dayOfMonth} ${month(to)} ${to.year}",
            workouts = workouts,
            activeDays = activeDays,
            minutes = minutes,
            kcal = kcal,
            volumeKg = volume,
            distanceKm = distance,
            topExercises = topExercises,
            topMuscles = muscles,
            favouriteWeekday = weekday?.let { dayName(it) },
            longestStreak = longestStreak(days),
            activeWeeks = activeWeeks,
            totalWeeks = totalWeeks,
            targetWeeks = allWeeks.count { it.value >= i.weeklyTarget },
            bestWeekWorkouts = allWeeks.values.maxOrNull() ?: 0,
            sportsPlayed = sports,
            proteinGoalDays = proteinDays,
            waterGoalDays = waterDays,
            avgSleepMin = avgSleep,
            goodNights = good,
            xp = xp,
            hunterClass = if (workouts == 0) cls else "$adjective $cls",
            classLine = line,
        )
    }

    fun longestStreak(days: Set<Long>): Int {
        var best = 0
        for (d in days) if ((d - 1) !in days) {
            var n = 0
            while ((d + n) in days) n++
            best = maxOf(best, n)
        }
        return best
    }

    private fun month(d: LocalDate) = d.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    private fun dayName(d: DayOfWeek) = d.name.lowercase().replaceFirstChar { it.uppercase() }
}
