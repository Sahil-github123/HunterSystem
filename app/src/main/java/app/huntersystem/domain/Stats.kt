package app.huntersystem.domain

import kotlin.math.roundToInt

/** The six Hunter stats on the radar. Each is scored 0–100 for the last 28 days. */
enum class StatKind(val tag: String, val label: String, val measures: String) {
    STR("STR", "Strength", "sets of strength work (weights, bodyweight, planks)"),
    STA("STA", "Stamina", "minutes of cardio and sport"),
    FLX("FLX", "Flexibility", "minutes of warm-ups, cool-downs and stretches"),
    DIS("DIS", "Discipline", "workout days against your weekly target"),
    VIT("VIT", "Vitality", "days you hit your protein and water targets and slept well"),
    GRW("GRW", "Growth", "personal records set"),
}

/** Every number behind the stats, in one place (the About page and the ⓘ text read these too). */
object StatRules {
    const val WINDOW_DAYS = 28
    /** A brand-new Hunter is judged on at least a week, so one good day doesn't max everything out. */
    const val MIN_WINDOW_DAYS = 7
    const val STR_SETS_PER_WEEK = 16
    /** WHO guideline: 150 minutes of moderate activity a week. */
    const val STA_MIN_PER_WEEK = 150
    const val FLX_MIN_PER_WEEK = 30
    const val GRW_RECORDS_PER_WEEK = 1.5
    /** Stretches logged as reps count this long per set. */
    const val STRETCH_SEC_PER_REP_SET = 30

    /** Grades reuse the Hunter Rank letters. */
    fun grade(score: Int): String = when {
        score >= 90 -> "S"
        score >= 75 -> "A"
        score >= 60 -> "B"
        score >= 40 -> "C"
        score >= 20 -> "D"
        else -> "E"
    }
}

/** One finished, ticked set, with what the stats need to know about it. */
data class DoneSet(val exerciseId: String, val sessionId: Long, val epochDay: Long, val startedAt: Long, val set: SetLog)

/** What one stats period added up to. [vitality] is 0–1, or null when every tracker is switched off. */
data class StatTotals(
    val days: Int,
    val strengthSets: Int,
    val cardioMin: Double,
    val mobilityMin: Double,
    val workoutDays: Int,
    val vitality: Double?,
    val records: Int,
)

data class StatScore(val kind: StatKind, val score: Int, val detail: String) {
    val grade: String get() = StatRules.grade(score)
}

data class StatSheet(val current: List<StatScore>, val previous: List<StatScore>?, val days: Int) {
    val overall: Int get() = if (current.isEmpty()) 0 else current.sumOf { it.score } / current.size
    fun previousOf(kind: StatKind): Int? = previous?.firstOrNull { it.kind == kind }?.score
}

/** Ticked sets of one exercise on one day, and their total seconds. */
data class DayExerciseSets(val epochDay: Long, val exerciseId: String, val sets: Int, val seconds: Int)

/** A day's training split the way the stats and challenges see it. */
data class DayActivity(val strengthSets: Int, val cardioMin: Int, val mobilityMin: Int)

object HunterStats {
    enum class Bucket { STRENGTH, CARDIO, MOBILITY }

    /** Warm-up/cool-down routines and stretches are mobility, timed cardio and sport are cardio, everything else is strength. */
    fun bucket(id: String, ex: Exercise?): Bucket? = when {
        id.startsWith("routine") -> Bucket.MOBILITY
        ex == null -> null
        ex.section == Section.WARMUP_STRETCH -> Bucket.MOBILITY
        ex.mode == TrackingMode.DURATION || ex.mode == TrackingMode.DURATION_DISTANCE -> Bucket.CARDIO
        else -> Bucket.STRENGTH
    }

    /** Per-day strength sets, cardio minutes and mobility minutes. */
    fun activityByDay(rows: List<DayExerciseSets>, lib: (String) -> Exercise?): Map<Long, DayActivity> =
        rows.groupBy { it.epochDay }.mapValues { (_, list) ->
            var strength = 0
            var cardioSec = 0
            var mobilitySec = 0
            list.forEach { r ->
                when (bucket(r.exerciseId, lib(r.exerciseId))) {
                    Bucket.STRENGTH -> strength += r.sets
                    Bucket.CARDIO -> cardioSec += r.seconds
                    Bucket.MOBILITY -> mobilitySec += if (r.seconds > 0) r.seconds else r.sets * StatRules.STRETCH_SEC_PER_REP_SET
                    null -> Unit
                }
            }
            DayActivity(strength, cardioSec / 60, mobilitySec / 60)
        }

    /** The days a stats period covers: up to 28 ending [end], never before your first log, judged on at least 7 days. */
    data class Window(val range: LongRange, val days: Int)

    fun windows(today: Long, firstDay: Long?): Pair<Window, Window?> {
        val first = firstDay ?: today
        fun make(end: Long): Window? {
            if (first > end) return null
            val start = maxOf(end - StatRules.WINDOW_DAYS + 1, first)
            return Window(start..end, (end - start + 1).toInt().coerceIn(StatRules.MIN_WINDOW_DAYS, StatRules.WINDOW_DAYS))
        }
        return make(today)!!.let { cur -> cur to make(today - StatRules.WINDOW_DAYS) }
    }

    /**
     * Days on which a workout set a personal record, one entry per exercise per workout.
     * Each workout is compared with every earlier one (and with bests archived by the 12-month roll-up);
     * the first time you do an exercise sets no record, same as the workout summary.
     */
    fun recordDays(sets: List<DoneSet>, lib: (String) -> Exercise?, archived: Map<String, Bests>): List<Long> =
        sets.filter { !it.exerciseId.startsWith("routine") }.groupBy { it.exerciseId }.flatMap { (id, rows) ->
            val ex = lib(id) ?: return@flatMap emptyList()
            var best: Bests? = archived[id]
            rows.groupBy { it.sessionId }.values.sortedBy { it.first().startedAt }.mapNotNull { session ->
                val now = Progress.bests(session.map { it.set })
                val hit = Progress.records(ex.mode, now, best).isNotEmpty()
                best = best?.max(now) ?: now
                if (hit) session.first().epochDay else null
            }
        }

    /** 0–1: the share of days in the window where each switched-on tracker hit its goal, averaged across trackers. */
    fun vitality(
        window: Window,
        flags: TrackerFlags,
        proteinG: Map<Long, Double>,
        proteinTargetG: Int,
        waterMl: Map<Long, Int>,
        waterTargetMl: (Long) -> Int,
        goodSleepDays: Set<Long>,
    ): Double? {
        val parts = buildList {
            if (flags.protein) add(window.range.count { (proteinG[it] ?: 0.0) >= proteinTargetG })
            if (flags.water) add(window.range.count { (waterMl[it] ?: 0) >= waterTargetMl(it) })
            if (flags.sleep) add(window.range.count { it in goodSleepDays })
        }
        if (parts.isEmpty()) return null
        return parts.map { (it.toDouble() / window.days).coerceAtMost(1.0) }.average()
    }

    fun totals(sets: List<DoneSet>, lib: (String) -> Exercise?, window: Window, vitality: Double?, recordDays: List<Long>): StatTotals {
        val inside = sets.filter { it.epochDay in window.range }
        var strength = 0
        var cardioSec = 0.0
        var mobilitySec = 0.0
        inside.forEach { d ->
            when (bucket(d.exerciseId, lib(d.exerciseId))) {
                Bucket.STRENGTH -> strength++
                Bucket.CARDIO -> cardioSec += d.set.durationSec
                Bucket.MOBILITY -> mobilitySec += if (d.set.durationSec > 0) d.set.durationSec else StatRules.STRETCH_SEC_PER_REP_SET
                null -> Unit
            }
        }
        val workoutDays = inside.filter { !it.exerciseId.startsWith("routine") }.map { it.epochDay }.distinct().size
        return StatTotals(
            days = window.days,
            strengthSets = strength,
            cardioMin = cardioSec / 60.0,
            mobilityMin = mobilitySec / 60.0,
            workoutDays = workoutDays,
            vitality = vitality,
            records = recordDays.count { it in window.range },
        )
    }

    private fun pct(actual: Double, target: Double): Int =
        if (target <= 0) 0 else (100 * actual / target).roundToInt().coerceIn(0, 100)

    /** Scores each stat against its target scaled to the window length. Vitality is left out when no tracker is on. */
    fun scores(t: StatTotals, weeklyTarget: Int): List<StatScore> {
        val weeks = t.days / 7.0
        return buildList {
            add(StatScore(StatKind.STR, pct(t.strengthSets.toDouble(), StatRules.STR_SETS_PER_WEEK * weeks), "${t.strengthSets} strength sets"))
            add(StatScore(StatKind.STA, pct(t.cardioMin, StatRules.STA_MIN_PER_WEEK * weeks), "${t.cardioMin.roundToInt()} min cardio & sport"))
            add(StatScore(StatKind.FLX, pct(t.mobilityMin, StatRules.FLX_MIN_PER_WEEK * weeks), "${t.mobilityMin.roundToInt()} min mobility"))
            add(StatScore(StatKind.DIS, pct(t.workoutDays.toDouble(), weeklyTarget.coerceAtLeast(1) * weeks), "${t.workoutDays} workout days"))
            t.vitality?.let { add(StatScore(StatKind.VIT, (it * 100).roundToInt().coerceIn(0, 100), "${(it * 100).roundToInt()}% of goals hit")) }
            add(StatScore(StatKind.GRW, pct(t.records.toDouble(), StatRules.GRW_RECORDS_PER_WEEK * weeks), "${t.records} records"))
        }
    }

    fun methodText(weeklyTarget: Int): String = buildString {
        appendLine("Your six stats score the last ${StatRules.WINDOW_DAYS} days from 0 to 100 (if you started less than 4 weeks ago, the days since you started, judged on at least ${StatRules.MIN_WINDOW_DAYS}). 100 means you met the target for the whole period.")
        appendLine()
        appendLine("• STR Strength: ${StatRules.STR_SETS_PER_WEEK} strength sets a week (weights, bodyweight, planks).")
        appendLine("• STA Stamina: ${StatRules.STA_MIN_PER_WEEK} minutes of cardio or sport a week (the WHO guideline).")
        appendLine("• FLX Flexibility: ${StatRules.FLX_MIN_PER_WEEK} minutes of warm-ups, cool-downs and stretches a week. Stretches logged as reps count ${StatRules.STRETCH_SEC_PER_REP_SET} s a set.")
        appendLine("• DIS Discipline: $weeklyTarget workout days a week (your target).")
        appendLine("• VIT Vitality: the share of days you hit protein, hit water and slept well, averaged over the trackers you have on. Hidden if all are off.")
        appendLine("• GRW Growth: ${"%.1f".format(StatRules.GRW_RECORDS_PER_WEEK)} personal records a week (one per exercise per workout).")
        appendLine()
        appendLine("Grades: S 90+, A 75+, B 60+, C 40+, D 20+, E below 20. The faint outline is the 28 days before, so you can see what changed.")
        append("Stats are separate from Hunter Rank XP: XP adds up forever, stats show your current form.")
    }
}
