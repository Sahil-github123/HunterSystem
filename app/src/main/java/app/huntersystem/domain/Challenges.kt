package app.huntersystem.domain

import kotlin.math.roundToInt

enum class ChallengePeriod { DAILY, WEEKLY }

enum class ChallengeKind {
    PROTEIN, WATER, SLEEP, MOBILITY, CARDIO,
    PROTEIN_DAYS, WATER_DAYS, SLEEP_NIGHTS, CARDIO_WEEK, STRENGTH_WEEK, MOBILITY_WEEK, KCAL_WEEK,
}

/** One System challenge. [start] is the day (daily) or the Monday (weekly) it belongs to. */
data class Challenge(
    val period: ChallengePeriod,
    val kind: ChallengeKind,
    val start: Long,
    val title: String,
    val target: Double,
    val unit: String,
    val xp: Int,
)

data class ChallengeStatus(val challenge: Challenge, val progress: Double) {
    val done: Boolean get() = progress >= challenge.target
    val fraction: Float get() = (progress / challenge.target).toFloat().coerceIn(0f, 1f)
    /** "1.2 / 3.0 L", "3 / 5 days", "12 / 20 min". */
    val progressText: String get() = "${fmt(progress.coerceAtMost(challenge.target))} / ${fmt(challenge.target)} ${challenge.unit}".trim()

    private fun fmt(v: Double) = if (challenge.unit == "L") "%.1f".format(v) else v.roundToInt().toString()
}

/** What the challenges need to know about your settings. */
data class ChallengeSetup(
    val on: TrackerFlags,
    val goal: Goal,
    val proteinTargetG: Int,
    val waterTargetMl: (workedOut: Boolean) -> Int,
)

/**
 * Daily and weekly System challenges. They're picked from the date, so the same day always has the same
 * challenge, and checked against what you logged, so there is nothing to claim and nothing extra to store.
 * Daily ones are doable on a rest day too; weekly ones are about training volume and habits.
 */
object Challenges {
    const val DAILY_XP = 25
    const val WEEKLY_XP = 100
    const val MOBILITY_DAY_MIN = 10
    const val MOBILITY_WEEK_MIN = 45
    const val GOOD_DAYS = 5
    const val GOOD_NIGHTS = 4

    private fun cardioDayMin(g: Goal) = if (g == Goal.LOSE_WEIGHT) 30 else 20
    private fun cardioWeekMin(g: Goal) = if (g == Goal.LOSE_WEIGHT) 150 else 90
    private fun strengthWeekSets(g: Goal) = if (g == Goal.BUILD_MUSCLE) 50 else 35
    private fun kcalWeek(g: Goal) = if (g == Goal.LOSE_WEIGHT) 2000 else 1500

    /** A stable pseudo-random pick for a number (day or week), so challenges vary but never change once shown. */
    private fun mix(n: Long): Int {
        var x = n * -0x61c8864680b583ebL + 0x2545F4914F6CDD1DL
        x = x xor (x ushr 31)
        x *= 0x7fb5d329728ea185L
        x = x xor (x ushr 27)
        return (x ushr 33).toInt()
    }

    /** A shuffled order of 0 until [n], fixed for each block of [n] days. */
    private fun order(block: Long, n: Int): List<Int> = (0 until n).sortedBy { mix(block * 31 + it) }

    /**
     * Every challenge once per block of pool-size days, in a shuffled order, so there's variety and
     * never the same challenge two days running (also across blocks).
     */
    private fun dailyIndex(day: Long, n: Int): Int {
        if (n <= 2) return Math.floorMod(day, n.toLong()).toInt()
        val block = Math.floorDiv(day, n.toLong())
        val p = order(block, n).toMutableList()
        if (p[0] == order(block - 1, n).last()) p[0] = p[1].also { p[1] = p[0] }
        return p[Math.floorMod(day, n.toLong()).toInt()]
    }

    private fun dailyPool(s: ChallengeSetup): List<ChallengeKind> = buildList {
        if (s.on.protein && s.proteinTargetG > 0) add(ChallengeKind.PROTEIN)
        if (s.on.water) add(ChallengeKind.WATER)
        if (s.on.sleep) add(ChallengeKind.SLEEP)
        add(ChallengeKind.MOBILITY)
        add(ChallengeKind.CARDIO)
    }

    private fun weeklyPool(s: ChallengeSetup): List<ChallengeKind> = buildList {
        if (s.on.protein && s.proteinTargetG > 0) add(ChallengeKind.PROTEIN_DAYS)
        if (s.on.water) add(ChallengeKind.WATER_DAYS)
        if (s.on.sleep) add(ChallengeKind.SLEEP_NIGHTS)
        add(ChallengeKind.CARDIO_WEEK)
        add(ChallengeKind.STRENGTH_WEEK)
        add(ChallengeKind.MOBILITY_WEEK)
        add(ChallengeKind.KCAL_WEEK)
    }

    fun daily(day: Long, s: ChallengeSetup, workedOut: Boolean = false): Challenge {
        val pool = dailyPool(s)
        val kind = pool[dailyIndex(day, pool.size)]
        return when (kind) {
            ChallengeKind.PROTEIN -> Challenge(ChallengePeriod.DAILY, kind, day, "Hit your protein target", s.proteinTargetG.toDouble(), "g", DAILY_XP)
            ChallengeKind.WATER -> Challenge(ChallengePeriod.DAILY, kind, day, "Drink your water target", s.waterTargetMl(workedOut) / 1000.0, "L", DAILY_XP)
            ChallengeKind.SLEEP -> Challenge(ChallengePeriod.DAILY, kind, day, "Get a good night's sleep (log it)", 1.0, "", DAILY_XP)
            ChallengeKind.MOBILITY -> Challenge(ChallengePeriod.DAILY, kind, day, "$MOBILITY_DAY_MIN min of warm-up or stretching", MOBILITY_DAY_MIN.toDouble(), "min", DAILY_XP)
            else -> Challenge(ChallengePeriod.DAILY, ChallengeKind.CARDIO, day, "${cardioDayMin(s.goal)} min of cardio, sport or a brisk walk", cardioDayMin(s.goal).toDouble(), "min", DAILY_XP)
        }
    }

    fun weekly(monday: Long, s: ChallengeSetup): Challenge {
        val pool = weeklyPool(s)
        val kind = pool[Math.floorMod(mix(monday / 7 + 7919), pool.size)]
        fun c(title: String, target: Int, unit: String) = Challenge(ChallengePeriod.WEEKLY, kind, monday, title, target.toDouble(), unit, WEEKLY_XP)
        return when (kind) {
            ChallengeKind.PROTEIN_DAYS -> c("Hit protein on $GOOD_DAYS days", GOOD_DAYS, "days")
            ChallengeKind.WATER_DAYS -> c("Hit water on $GOOD_DAYS days", GOOD_DAYS, "days")
            ChallengeKind.SLEEP_NIGHTS -> c("Sleep well on $GOOD_NIGHTS nights", GOOD_NIGHTS, "nights")
            ChallengeKind.CARDIO_WEEK -> c("${cardioWeekMin(s.goal)} min of cardio or sport", cardioWeekMin(s.goal), "min")
            ChallengeKind.STRENGTH_WEEK -> c("${strengthWeekSets(s.goal)} strength sets", strengthWeekSets(s.goal), "sets")
            ChallengeKind.MOBILITY_WEEK -> c("$MOBILITY_WEEK_MIN min of warm-ups and stretching", MOBILITY_WEEK_MIN, "min")
            else -> c("Burn ${kcalWeek(s.goal)} kcal in workouts", kcalWeek(s.goal), "kcal")
        }
    }

    fun dailyStatus(f: DayFacts?, day: Long, s: ChallengeSetup): ChallengeStatus {
        val c = daily(day, s, (f?.workouts ?: 0) > 0)
        val p = when (c.kind) {
            ChallengeKind.PROTEIN -> f?.proteinG ?: 0.0
            ChallengeKind.WATER -> (f?.waterMl ?: 0) / 1000.0
            ChallengeKind.SLEEP -> if (f?.sleep == Rating.GOOD) 1.0 else 0.0
            ChallengeKind.MOBILITY -> (f?.mobilityMin ?: 0).toDouble()
            else -> (f?.cardioMin ?: 0).toDouble()
        }
        return ChallengeStatus(c, p)
    }

    /** [week] = the facts of that Monday-to-Sunday week. */
    fun weeklyStatus(week: List<DayFacts>, monday: Long, s: ChallengeSetup): ChallengeStatus {
        val c = weekly(monday, s)
        val p = when (c.kind) {
            ChallengeKind.PROTEIN_DAYS -> week.count { it.proteinG >= s.proteinTargetG }.toDouble()
            ChallengeKind.WATER_DAYS -> week.count { it.waterMl >= s.waterTargetMl(it.workouts > 0) }.toDouble()
            ChallengeKind.SLEEP_NIGHTS -> week.count { it.sleep == Rating.GOOD }.toDouble()
            ChallengeKind.CARDIO_WEEK -> week.sumOf { it.cardioMin }.toDouble()
            ChallengeKind.STRENGTH_WEEK -> week.sumOf { it.strengthSets }.toDouble()
            ChallengeKind.MOBILITY_WEEK -> week.sumOf { it.mobilityMin }.toDouble()
            else -> week.sumOf { it.kcal }
        }
        return ChallengeStatus(c, p)
    }

    /** XP per day for completed daily challenges, and per Monday for completed weekly ones (up to [today]). */
    fun xp(days: List<DayFacts>, today: Long, s: ChallengeSetup): Pair<Map<Long, Int>, Map<Long, Int>> {
        val past = days.filter { it.epochDay <= today }
        val daily = past.associate { f -> f.epochDay to if (dailyStatus(f, f.epochDay, s).done) DAILY_XP else 0 }
        val weekly = past.groupBy { Retention.weekStart(it.epochDay) }
            .mapValues { (monday, list) -> if (weeklyStatus(list, monday, s).done) WEEKLY_XP else 0 }
        return daily to weekly
    }

    fun methodText(): String =
        "Every day brings one daily challenge (+$DAILY_XP XP) and every week one weekly challenge (+$WEEKLY_XP XP). " +
            "They're picked from the date, so they never change once shown, and they only use trackers you have on. " +
            "Daily ones can all be done on a rest day: protein, water, a good night's sleep, $MOBILITY_DAY_MIN min of stretching, " +
            "or a short cardio session (a brisk walk counts). Weekly ones cover protein, water or sleep on most days, " +
            "cardio minutes, strength sets, stretching or workout calories. There's nothing to claim: XP is added as soon as " +
            "your logs show it's done, and taken back if you delete the log."
}
