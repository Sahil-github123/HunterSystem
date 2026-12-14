package app.huntersystem.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hunter Rank scoring. Every number lives here; the "How scoring works" text is generated from it.
 *
 * Daily XP = workout XP + tracker XP. Weekly bonus when the weekly session target is met.
 */
object ScoreRules {
    /** Any day with at least one finished workout. */
    const val WORKOUT_DAY_XP = 50

    /** Effort: 1 XP per this many estimated kcal from workouts that day, capped. kcal works for gym, home and cardio alike. */
    const val KCAL_PER_XP = 5
    const val EFFORT_CAP_XP = 100

    /** Split equally across the trackers you have on, so turning one off never lowers what a day can earn. */
    const val TRACKER_POOL_XP = 60

    /** Meeting your weekly session target. Multiplied by consecutive weeks met, up to [WEEK_STREAK_MAX]. */
    const val WEEK_TARGET_XP = 150
    const val WEEK_STREAK_MAX = 3

    /** Your pace = XP over this many recent days, per week. */
    const val PACE_DAYS = 28

    fun workoutXp(workouts: Int, kcal: Double): Int =
        if (workouts <= 0) 0 else WORKOUT_DAY_XP + (kcal / KCAL_PER_XP).toInt().coerceAtMost(EFFORT_CAP_XP)

    /**
     * Tracker XP for one day. Each enabled tracker gets an equal share of the pool when its goal is met
     * (protein ≥ target, water ≥ target, sleep rated good). With no trackers on, the pool is earned on workout days.
     */
    fun trackerXp(f: DayFacts, on: TrackerFlags, proteinTargetG: Int, waterTargetMl: Int): Int {
        val enabled = listOf(on.protein, on.water, on.sleep).count { it }
        if (enabled == 0) return if (f.workouts > 0) TRACKER_POOL_XP else 0
        val share = TRACKER_POOL_XP.toDouble() / enabled
        var met = 0
        if (on.protein && proteinTargetG > 0 && f.proteinG >= proteinTargetG) met++
        if (on.water && waterTargetMl > 0 && f.waterMl >= waterTargetMl) met++
        if (on.sleep && f.sleep == Rating.GOOD) met++
        return (share * met).roundToInt()
    }

    fun methodText(target: Int, on: TrackerFlags): String {
        val enabled = listOf(on.protein, on.water, on.sleep).count { it }
        val share = if (enabled == 0) TRACKER_POOL_XP else TRACKER_POOL_XP / enabled
        val tiers = Ranks.tiers.joinToString("\n") { "• ${it.code}: ${"%,d".format(it.minXp)} XP · ${it.title}" }
        return """
            You earn XP every day. Rivals earn XP at a fixed pace, so the board moves even on your rest days.

            Each day
            • Workout day: $WORKOUT_DAY_XP XP, plus 1 XP per $KCAL_PER_XP kcal burned (estimated), up to $EFFORT_CAP_XP. Max ${WORKOUT_DAY_XP + EFFORT_CAP_XP} XP from workouts per day.
            • Trackers: a pool of $TRACKER_POOL_XP XP a day, shared by the trackers you have on ($share XP each now). Protein counts when you reach your target, water when you reach yours, sleep when the night is rated good. Turning a tracker off moves its share to the others, so it never costs you XP. With all trackers off, the pool is earned on workout days.

            Each week (Monday to Sunday)
            • Meet your target ($target sessions): +$WEEK_TARGET_XP XP, times the number of weeks in a row you've met it (up to ×$WEEK_STREAK_MAX).

            System challenges (on the Today screen)
            • One daily challenge (+${Challenges.DAILY_XP} XP) and one weekly challenge (+${Challenges.WEEKLY_XP} XP). Added automatically when your logs show it's done.

            Ranks (total XP; E to S each have three levels, I to III)
            $tiers

            Rivals: XP = head start + their XP per week × weeks since you started, with a small daily wobble. "Catch in" = gap ÷ (your pace − their pace), where your pace is your XP over the last $PACE_DAYS days.

            Older than 12 months: each week's XP is kept in its weekly summary, so your total never shrinks.
        """.trimIndent()
    }
}

data class TrackerFlags(val protein: Boolean, val water: Boolean, val sleep: Boolean)

/** One day's facts for scoring. Zero / null when nothing was logged. */
data class DayFacts(
    val epochDay: Long,
    val workouts: Int = 0,
    val kcal: Double = 0.0,
    val proteinG: Double = 0.0,
    val waterMl: Int = 0,
    val sleep: Rating? = null,
    /** For System challenges: ticked strength sets, cardio/sport minutes and warm-up/stretch minutes that day. */
    val strengthSets: Int = 0,
    val cardioMin: Int = 0,
    val mobilityMin: Int = 0,
)

data class ScoreBreakdown(
    val total: Int,
    val workoutXp: Int,
    val trackerXp: Int,
    val weekXp: Int,
    val archivedXp: Int,
    /** XP from completed daily and weekly System challenges. */
    val challengeXp: Int = 0,
    val thisWeekXp: Int,
    val todayXp: Int,
    /** XP per week over the last [ScoreRules.PACE_DAYS] days. */
    val pacePerWeek: Int,
    /** Consecutive weeks (ending with the last full week or this one) with the target met. */
    val weekStreak: Int,
    val bestWeekStreak: Int,
)

object Scoring {
    /**
     * [days] = detailed days (last 12 months). [archivedXp] = XP stored in weekly summaries.
     * [proteinTarget] / [waterTarget] give the target for a day (water depends on whether you trained).
     */
    fun score(
        days: List<DayFacts>,
        today: Long,
        on: TrackerFlags,
        weeklyTarget: Int,
        proteinTarget: Int,
        waterTarget: (workedOut: Boolean) -> Int,
        archivedXp: Int = 0,
        /** Pass to include System challenge XP. */
        challenges: ChallengeSetup? = null,
    ): ScoreBreakdown {
        val (dailyChallenge, weeklyChallenge) = challenges?.let { Challenges.xp(days, today, it) } ?: (emptyMap<Long, Int>() to emptyMap())
        val dayXp = days.associate { f ->
            val w = ScoreRules.workoutXp(f.workouts, f.kcal)
            // Daily challenge XP rides with tracker XP for the day's totals; it's reported separately below.
            val t = ScoreRules.trackerXp(f, on, proteinTarget, waterTarget(f.workouts > 0)) + (dailyChallenge[f.epochDay] ?: 0)
            f.epochDay to (w to t)
        }
        val challengeXp = dailyChallenge.values.sum() + weeklyChallenge.values.sum()
        val workoutXp = dayXp.values.sumOf { it.first }
        val trackerXp = dayXp.values.sumOf { it.second } - dailyChallenge.values.sum()

        // Weekly bonus, oldest week first, so the streak multiplier builds up.
        val weeks = days.filter { it.workouts > 0 }.groupBy { Retention.weekStart(it.epochDay) }.mapValues { it.value.size }
        val thisWeek = Retention.weekStart(today)
        var weekXp = 0
        var streak = 0
        var best = 0
        var thisWeekBonus = 0
        val first = weeks.keys.minOrNull()
        if (first != null) {
            var w = first
            while (w <= thisWeek) {
                val met = (weeks[w] ?: 0) >= weeklyTarget
                if (met) {
                    streak++
                    best = maxOf(best, streak)
                    val bonus = ScoreRules.WEEK_TARGET_XP * streak.coerceAtMost(ScoreRules.WEEK_STREAK_MAX)
                    weekXp += bonus
                    if (w == thisWeek) thisWeekBonus = bonus
                } else if (w != thisWeek) {
                    streak = 0 // the current week can still be met, so it doesn't break the streak yet
                }
                w += 7
            }
        }
        val thisWeekXp = dayXp.filterKeys { it >= thisWeek && it <= today }.values.sumOf { it.first + it.second } + thisWeekBonus +
            (weeklyChallenge[thisWeek] ?: 0)
        val paceFrom = today - ScoreRules.PACE_DAYS + 1
        val recent = dayXp.filterKeys { it in paceFrom..today }.values.sumOf { it.first + it.second }
        val recentBonus = weeks.keys.filter { it + 6 >= paceFrom && (weeks[it] ?: 0) >= weeklyTarget }.size * ScoreRules.WEEK_TARGET_XP +
            weeklyChallenge.filterKeys { it + 6 >= paceFrom }.values.sum()
        val pace = ((recent + recentBonus) * 7.0 / ScoreRules.PACE_DAYS).roundToInt()
        return ScoreBreakdown(
            total = workoutXp + trackerXp + weekXp + archivedXp + challengeXp,
            workoutXp = workoutXp,
            trackerXp = trackerXp,
            weekXp = weekXp,
            archivedXp = archivedXp,
            challengeXp = challengeXp,
            thisWeekXp = thisWeekXp,
            todayXp = dayXp[today]?.let { it.first + it.second } ?: 0,
            pacePerWeek = pace,
            weekStreak = streak,
            bestWeekStreak = best,
        )
    }
}

// ---------------------------------------------------------------- ranks

data class RankTier(val code: String, val title: String, val minXp: Int, val color: Long, val subLevels: Boolean)

data class RankInfo(val tier: RankTier, val level: Int, val label: String, val xp: Int, val levelStart: Int, val nextAt: Int?) {
    /** 0..1 progress to the next level (1 at the top). */
    val progress: Float get() = nextAt?.let { ((xp - levelStart).toFloat() / (it - levelStart)).coerceIn(0f, 1f) } ?: 1f
}

object Ranks {
    val tiers = listOf(
        RankTier("E", "Weakest Hunter", 0, 0xFF9CA3AF, true),
        RankTier("D", "Rookie Hunter", 1_500, 0xFF60A5FA, true),
        RankTier("C", "Gate Breaker", 5_000, 0xFF34D399, true),
        RankTier("B", "Raid Veteran", 11_000, 0xFFFBBF24, true),
        RankTier("A", "Elite Hunter", 19_000, 0xFFF97316, true),
        RankTier("S", "S-Rank Hunter", 30_000, 0xFFEF4444, true),
        RankTier("National", "National Level Hunter", 45_000, 0xFFA78BFA, false),
        RankTier("Monarch", "Monarch", 65_000, 0xFF7C3AED, false),
    )

    private val roman = listOf("I", "II", "III")

    fun of(xp: Int): RankInfo {
        val i = tiers.indexOfLast { xp >= it.minXp }.coerceAtLeast(0)
        val tier = tiers[i]
        val tierEnd = tiers.getOrNull(i + 1)?.minXp
        if (!tier.subLevels || tierEnd == null) {
            return RankInfo(tier, 0, tier.code, xp, tier.minXp, tierEnd)
        }
        val size = (tierEnd - tier.minXp) / 3.0
        val level = floor((xp - tier.minXp) / size).toInt().coerceIn(0, 2)
        val start = (tier.minXp + size * level).roundToInt()
        val next = if (level < 2) (tier.minXp + size * (level + 1)).roundToInt() else tierEnd
        return RankInfo(tier, level + 1, "${tier.code}-${roman[level]}", xp, start, next)
    }
}

// ---------------------------------------------------------------- rivals

@Serializable
data class Rival(
    val id: String,
    val name: String,
    val series: String = "",
    /** "#RRGGBB" */
    val color: String = "#8B5CF6",
    val startXp: Int,
    val xpPerWeek: Int,
    val blurb: String = "",
    /** Shown when you pass them. */
    val onPassed: String = "",
    /** Shown when they pass you. */
    val onPassing: String = "",
    val custom: Boolean = false,
    /** Character stat profile for the radar, 0–100 by stat tag (STR, STA, FLX, DIS, VIT, GRW). */
    val stats: Map<String, Int> = emptyMap(),
)

@Serializable
data class RivalFile(val version: Int = 1, val rivals: List<Rival>)

object Rivals {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): RivalFile = json.decodeFromString(RivalFile.serializer(), text)

    /** Problems in the roster file; empty when fine. */
    fun validate(file: RivalFile): List<String> = buildList {
        val dupes = file.rivals.groupBy { it.id }.filter { it.value.size > 1 }.keys
        if (dupes.isNotEmpty()) add("duplicate ids: $dupes")
        file.rivals.forEach { r ->
            if (r.xpPerWeek < 0 || r.startXp < 0) add("${r.id}: negative XP")
            if (!Regex("#[0-9A-Fa-f]{6}").matches(r.color)) add("${r.id}: bad colour ${r.color}")
            val missing = StatKind.entries.map { it.tag } - r.stats.keys
            if (missing.isNotEmpty()) add("${r.id}: missing stats $missing")
            if (r.stats.values.any { it !in 0..100 }) add("${r.id}: stat outside 0–100")
        }
    }

    /**
     * A rival's XP [days] after you started: head start + pace, plus a small wobble so the board isn't a
     * straight line. The wobble's slope is always smaller than the pace, so a rival's XP never goes down.
     */
    /**
     * A rival's radar profile. Built-in characters have one in rivals.json; custom rivals get an even
     * profile from their pace (700 XP a week ≈ 78 on every stat).
     */
    fun statsOf(r: Rival): Map<StatKind, Int> {
        val even = (r.xpPerWeek / 9).coerceIn(15, 95)
        return StatKind.entries.associateWith { k -> (r.stats[k.tag] ?: even).coerceIn(0, 100) }
    }

    fun xpAt(r: Rival, days: Long): Int = xpAt(r, days.toDouble())

    /** Same, for a fractional number of days, so the board can move minute by minute. */
    fun xpAt(r: Rival, days: Double): Int {
        if (days <= 0) return r.startXp
        val seed = Math.floorMod(r.id.hashCode(), 100) / 10.0
        val wobble = r.xpPerWeek * 0.1 * (sin(days / 3.0 + seed) - sin(seed))
        return (r.startXp + r.xpPerWeek * days / 7.0 + wobble).roundToInt().coerceAtLeast(r.startXp)
    }

    /** Weeks until you pass a rival ahead of you at current paces; null if you're not gaining on them. */
    fun weeksToCatch(myXp: Int, myPace: Int, rivalXp: Int, rivalPace: Int): Int? {
        if (myXp > rivalXp) return 0
        val gain = myPace - rivalPace
        if (gain <= 0) return null
        return kotlin.math.ceil((rivalXp - myXp + 1).toDouble() / gain).toInt()
    }
}

// ---------------------------------------------------------------- badges

data class Badge(val id: String, val name: String, val description: String, val earned: Boolean, val progress: String)

data class BadgeStats(
    val workouts: Int,
    val bestDayStreak: Int,
    val bestWeekStreak: Int,
    val totalKcal: Double,
    val proteinGoalDays: Int,
    val waterGoalDays: Int,
    val goodSleepNights: Int,
    val rivalsPassed: Int,
    val on: TrackerFlags,
)

object Badges {
    private fun b(id: String, name: String, desc: String, have: Number, need: Number) =
        Badge(id, name, desc, have.toDouble() >= need.toDouble(), "${minOf(have.toDouble(), need.toDouble()).toInt()}/${need.toInt()}")

    fun all(s: BadgeStats): List<Badge> = buildList {
        add(b("first_gate", "First Gate", "Finish your first workout", s.workouts, 1))
        add(b("ten_gates", "Regular", "Finish 10 workouts", s.workouts, 10))
        add(b("fifty_gates", "Dungeon Regular", "Finish 50 workouts", s.workouts, 50))
        add(b("hundred_gates", "Centurion", "Finish 100 workouts", s.workouts, 100))
        add(b("streak_3", "Warming Up", "Train 3 days in a row", s.bestDayStreak, 3))
        add(b("streak_7", "Relentless", "Train 7 days in a row", s.bestDayStreak, 7))
        add(b("weeks_4", "Disciplined", "Meet your weekly target 4 weeks in a row", s.bestWeekStreak, 4))
        add(b("weeks_12", "Unbreakable", "Meet your weekly target 12 weeks in a row", s.bestWeekStreak, 12))
        add(b("kcal_10k", "Furnace", "Burn 10,000 kcal in workouts (est.)", s.totalKcal, 10_000))
        add(b("rivals_5", "Rising Star", "Pass 5 rivals", s.rivalsPassed, 5))
        add(b("rivals_15", "Giant Slayer", "Pass 15 rivals", s.rivalsPassed, 15))
        if (s.on.protein) add(b("protein_7", "Fuelled", "Hit your protein target on 7 days", s.proteinGoalDays, 7))
        if (s.on.water) add(b("water_7", "Hydrated", "Hit your water target on 7 days", s.waterGoalDays, 7))
        if (s.on.sleep) add(b("sleep_7", "Well Rested", "7 nights rated good", s.goodSleepNights, 7))
    }
}

/** Something to announce in a "system message". */
sealed interface SystemEvent {
    data class RankUp(val from: String, val to: RankInfo) : SystemEvent
    data class Passed(val rival: Rival) : SystemEvent
    data class PassedBy(val rival: Rival) : SystemEvent
}
