package app.huntersystem.domain

import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Every number the recommender uses lives here. Change a value, rebuild, and the plan and the
 * "How your plan works" text both follow.
 */
object PlanRules {
    /** Target rep range for exercises with added weight. */
    fun weightedRange(goal: Goal): IntRange = if (goal == Goal.BUILD_MUSCLE) 8..12 else 12..15

    /** Target rep range for bodyweight exercises. */
    fun bodyweightRange(goal: Goal): IntRange = if (goal == Goal.BUILD_MUSCLE) 8..15 else 12..20

    const val START_SETS = 3
    const val MAX_SETS = 5

    /** Added when every set reached the top of the rep range. */
    const val WEIGHT_STEP_KG = 2.5

    /** If the best set was this many reps under the bottom of the range, the weight drops by [DELOAD_PERCENT]. */
    const val DELOAD_MARGIN_REPS = 3
    const val DELOAD_PERCENT = 10

    /** Holds (plank, wall sit). */
    const val HOLD_START_SEC = 20
    const val HOLD_STEP_SEC = 5
    const val HOLD_MAX_SEC = 60
    const val HOLD_MAX_SETS = 4

    /** Cardio finisher on "lose weight" days, and plain cardio sessions. */
    const val CARDIO_START_MIN = 20
    const val CARDIO_STEP_MIN = 2
    const val CARDIO_MAX_MIN = 40

    /** Default length of a sport session. */
    const val SPORT_MIN = 60

    /** A max-effort baseline is scaled by this to get a comfortable first working set. */
    const val BASELINE_PERCENT = 70

    /** Exercises you did within this many days are preferred over the default picks. */
    const val PREFER_RECENT_DAYS = 60

    /** At most this many strength exercises per session (lose-weight days also get a cardio finisher). */
    fun strengthSlots(goal: Goal): Int = if (goal == Goal.BUILD_MUSCLE) 6 else 5

    /** Which split to rotate through for a weekly session target. */
    fun splitFor(sessionsPerWeek: Int): List<DayType> = when {
        sessionsPerWeek <= 3 -> listOf(DayType.FULL_BODY)
        sessionsPerWeek == 4 -> listOf(DayType.UPPER, DayType.LOWER)
        else -> listOf(DayType.PUSH, DayType.PULL, DayType.LEGS)
    }
}

enum class Venue(val label: String) { GYM("Gym"), HOME("Home") }

/** A training day type. [keyMuscles] decide the rotation: the type whose key muscles rested longest goes next. */
enum class DayType(val label: String, val keyMuscles: Set<Muscle>, val focus: String) {
    FULL_BODY("Full body", setOf(Muscle.QUADS, Muscle.CHEST, Muscle.BACK), "legs, chest, back and core"),
    UPPER("Upper body", setOf(Muscle.CHEST, Muscle.BACK), "chest, back, shoulders and arms"),
    LOWER("Lower body", setOf(Muscle.QUADS, Muscle.HAMSTRINGS), "legs, glutes and core"),
    PUSH("Push", setOf(Muscle.CHEST, Muscle.SHOULDERS), "chest, shoulders and triceps"),
    PULL("Pull", setOf(Muscle.BACK, Muscle.BICEPS), "back, biceps and rear shoulders"),
    LEGS("Legs", setOf(Muscle.QUADS, Muscle.HAMSTRINGS), "legs, glutes and core"),
}

/** One exercise slot in a template. Candidates are tried in order; one you did recently wins. */
data class Slot(val name: String, val gym: List<String>, val home: List<String>) {
    fun candidates(venue: Venue): List<String> = if (venue == Venue.GYM) gym + home else home
}

object Templates {
    private val squat = Slot("Squat", listOf("back_squat_barbell", "goblet_squat", "leg_press"), listOf("bodyweight_squat", "jump_squat"))
    private val chestPress = Slot("Chest press", listOf("bench_press_barbell", "bench_press_dumbbell", "chest_press_machine"), listOf("push_up", "knee_push_up"))
    private val inclinePress = Slot("Upper chest", listOf("incline_bench_press_dumbbell", "incline_bench_press_barbell"), listOf("decline_push_up", "wide_push_up"))
    private val row = Slot("Row", listOf("seated_cable_row", "one_arm_dumbbell_row", "barbell_row"), listOf("inverted_row", "superman_hold"))
    private val verticalPull = Slot("Vertical pull", listOf("lat_pulldown", "assisted_pull_up", "pull_up"), listOf("pull_up", "chin_up", "inverted_row"))
    private val hinge = Slot("Hinge", listOf("romanian_deadlift_barbell", "romanian_deadlift_dumbbell", "deadlift_barbell"), listOf("glute_bridge", "single_leg_glute_bridge"))
    private val lunge = Slot("Single leg", listOf("bulgarian_split_squat_dumbbell", "forward_lunge_dumbbell", "leg_press"), listOf("reverse_lunge", "bulgarian_split_squat_bw", "forward_lunge"))
    private val legCurl = Slot("Hamstrings", listOf("lying_leg_curl", "seated_leg_curl"), listOf("single_leg_glute_bridge"))
    private val calves = Slot("Calves", listOf("standing_calf_raise_barbell", "seated_calf_raise"), listOf("calf_raise_bw"))
    private val shoulderPress = Slot("Shoulder press", listOf("seated_shoulder_press_dumbbell", "overhead_press_barbell", "shoulder_press_machine"), listOf("pike_push_up"))
    private val lateral = Slot("Side delts", listOf("lateral_raise"), emptyList())
    private val rearDelt = Slot("Rear delts", listOf("face_pull", "reverse_pec_deck", "incline_reverse_fly"), listOf("superman_hold"))
    private val biceps = Slot("Biceps", listOf("curl_dumbbell", "hammer_curl", "curl_ez_bar"), listOf("chin_up"))
    private val triceps = Slot("Triceps", listOf("triceps_pushdown", "overhead_triceps_extension_dumbbell", "skull_crusher"), listOf("diamond_push_up", "bench_dips"))
    private val core = Slot("Core", listOf("plank", "cable_crunch", "hanging_leg_raise"), listOf("plank", "leg_raise", "dead_bug"))

    val cardioFinisher = Slot(
        "Cardio",
        listOf("treadmill_running", "stationary_bike", "elliptical", "jogging"),
        listOf("brisk_walking", "jogging", "skipping_rope", "walking"),
    )

    fun slots(type: DayType): List<Slot> = when (type) {
        DayType.FULL_BODY -> listOf(squat, chestPress, row, hinge, shoulderPress, core)
        DayType.UPPER -> listOf(chestPress, row, verticalPull, shoulderPress, biceps, triceps)
        DayType.LOWER -> listOf(squat, hinge, lunge, legCurl, calves, core)
        DayType.PUSH -> listOf(chestPress, inclinePress, shoulderPress, lateral, triceps, core)
        DayType.PULL -> listOf(verticalPull, row, rearDelt, biceps, core)
        DayType.LEGS -> listOf(squat, hinge, lunge, legCurl, calves, core)
    }

    /** Every exercise id the templates can suggest. Used by tests and to prefetch history. */
    val allIds: Set<String> by lazy {
        DayType.entries.flatMap { slots(it) }.plus(cardioFinisher).flatMap { it.gym + it.home }.toSet()
    }
}

/** What to do for one exercise, with the reason in plain words. */
data class Prescription(val sets: List<SetLog>, val note: String)

/** Double progression: add reps inside a range, then add weight (or a set, for bodyweight). */
object Progression {
    /**
     * [last] = the done sets from the most recent workout with this exercise (empty if never done).
     * [baseline] = the onboarding test for this exercise, if any.
     */
    fun next(ex: Exercise, goal: Goal, last: List<SetLog>, baseline: Baseline?): Prescription = when (ex.mode) {
        TrackingMode.WEIGHT_REPS -> weighted(goal, last, baseline)
        TrackingMode.REPS -> bodyweight(goal, last, baseline)
        TrackingMode.HOLD -> hold(last, baseline)
        TrackingMode.DURATION, TrackingMode.DURATION_DISTANCE -> timed(ex, last)
    }

    private fun weighted(goal: Goal, last: List<SetLog>, baseline: Baseline?): Prescription {
        val range = PlanRules.weightedRange(goal)
        if (last.isEmpty()) {
            val w = baseline?.weightKg?.takeIf { it > 0 }
            return if (w != null) {
                Prescription(repeat(PlanRules.START_SETS, SetLog(reps = range.first, weightKg = w)), "From your baseline: $w kg for ${range.first} reps.")
            } else {
                Prescription(
                    repeat(PlanRules.START_SETS, SetLog(reps = range.first, weightKg = 0.0)),
                    "First time: pick a weight you could lift about ${range.last} times, then do ${range.first}.",
                )
            }
        }
        val weight = last.maxOf { it.weightKg }
        val atWeight = last.filter { it.weightKg == weight }
        val sets = last.size.coerceIn(PlanRules.START_SETS, PlanRules.MAX_SETS)
        val best = atWeight.maxOf { it.reps }
        val worst = atWeight.minOf { it.reps }
        return when {
            atWeight.size >= PlanRules.START_SETS && worst >= range.last -> {
                val up = weight + PlanRules.WEIGHT_STEP_KG
                Prescription(repeat(sets, SetLog(reps = range.first, weightKg = up)), "You hit ${range.last}+ on every set: +${fmt(PlanRules.WEIGHT_STEP_KG)} kg, back to ${range.first} reps.")
            }
            weight > 0 && best <= range.first - PlanRules.DELOAD_MARGIN_REPS -> {
                val down = roundToStep(weight * (100 - PlanRules.DELOAD_PERCENT) / 100.0)
                Prescription(repeat(sets, SetLog(reps = range.first, weightKg = down)), "Last time was well under ${range.first} reps: ${PlanRules.DELOAD_PERCENT}% lighter to rebuild.")
            }
            else -> {
                val reps = (worst + 1).coerceIn(range.first, range.last)
                Prescription(repeat(sets, SetLog(reps = reps, weightKg = weight)), "Same weight, aim for $reps reps on every set (last: $worst–$best).")
            }
        }
    }

    private fun bodyweight(goal: Goal, last: List<SetLog>, baseline: Baseline?): Prescription {
        val range = PlanRules.bodyweightRange(goal)
        if (last.isEmpty()) {
            val fromBase = baseline?.reps?.takeIf { it > 0 }?.let { (it * PlanRules.BASELINE_PERCENT / 100.0).roundToInt().coerceIn(1, range.last) }
            return if (fromBase != null) {
                Prescription(repeat(PlanRules.START_SETS, SetLog(reps = fromBase)), "From your baseline (${baseline.reps} max): $fromBase reps per set.")
            } else {
                Prescription(repeat(PlanRules.START_SETS, SetLog(reps = range.first)), "First time: ${range.first} clean reps per set. Fewer is fine.")
            }
        }
        val sets = last.size.coerceIn(PlanRules.START_SETS, PlanRules.MAX_SETS)
        val worst = last.minOf { it.reps }
        return when {
            worst >= range.last && sets < PlanRules.MAX_SETS ->
                Prescription(repeat(sets + 1, SetLog(reps = range.last)), "You hit ${range.last} on every set: one more set.")
            worst >= range.last ->
                Prescription(repeat(sets, SetLog(reps = worst + 1)), "Top of the range on ${PlanRules.MAX_SETS} sets. Time to try a harder variation.")
            else -> {
                val reps = (worst + 1).coerceAtMost(range.last)
                Prescription(repeat(sets, SetLog(reps = reps)), "Aim for $reps reps on every set (last lowest: $worst).")
            }
        }
    }

    private fun hold(last: List<SetLog>, baseline: Baseline?): Prescription {
        if (last.isEmpty()) {
            val sec = baseline?.holdSeconds?.takeIf { it > 0 }
                ?.let { (it * PlanRules.BASELINE_PERCENT / 100.0).roundToInt().coerceIn(10, PlanRules.HOLD_MAX_SEC) }
                ?: PlanRules.HOLD_START_SEC
            return Prescription(repeat(PlanRules.START_SETS, SetLog(durationSec = sec)), "Hold $sec s per set.")
        }
        val sets = last.size.coerceIn(PlanRules.START_SETS, PlanRules.HOLD_MAX_SETS)
        val worst = last.minOf { it.durationSec }
        return if (worst >= PlanRules.HOLD_MAX_SEC && sets < PlanRules.HOLD_MAX_SETS) {
            Prescription(repeat(sets + 1, SetLog(durationSec = PlanRules.HOLD_MAX_SEC)), "${PlanRules.HOLD_MAX_SEC} s on every set: one more set.")
        } else {
            val sec = (worst + PlanRules.HOLD_STEP_SEC).coerceAtMost(PlanRules.HOLD_MAX_SEC).coerceAtLeast(10)
            Prescription(repeat(sets, SetLog(durationSec = sec)), "+${PlanRules.HOLD_STEP_SEC} s: hold $sec s per set.")
        }
    }

    private fun timed(ex: Exercise, last: List<SetLog>): Prescription {
        val lastSec = last.sumOf { it.durationSec }
        if (ex.isSport) {
            val sec = if (lastSec > 0) lastSec else PlanRules.SPORT_MIN * 60
            return Prescription(listOf(SetLog(durationSec = sec)), "Play for about ${sec / 60} min.")
        }
        if (lastSec == 0) {
            return Prescription(listOf(SetLog(durationSec = PlanRules.CARDIO_START_MIN * 60)), "${PlanRules.CARDIO_START_MIN} min at a pace where you can still talk.")
        }
        val min = (lastSec / 60 + PlanRules.CARDIO_STEP_MIN).coerceAtMost(PlanRules.CARDIO_MAX_MIN).coerceAtLeast(lastSec / 60)
        val note = when {
            min > lastSec / 60 -> "+${PlanRules.CARDIO_STEP_MIN} min: $min min."
            min >= PlanRules.CARDIO_MAX_MIN -> "$min min. Past the ${PlanRules.CARDIO_MAX_MIN}-min cap, go a bit faster instead of longer."
            else -> "$min min, same as last time."
        }
        return Prescription(listOf(SetLog(durationSec = min * 60)), note)
    }

    private fun repeat(n: Int, set: SetLog) = List(n) { set }
    private fun roundToStep(kg: Double) = (kg / PlanRules.WEIGHT_STEP_KG).roundToInt() * PlanRules.WEIGHT_STEP_KG
    private fun fmt(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()
}

// ---------------------------------------------------------------- weekly schedule

enum class DayStatus { DONE, TRAIN, REST, SPORT, PAST }

data class DayPlan(val epochDay: Long, val status: DayStatus, val sportId: String? = null)

object Scheduler {
    /**
     * Plans the current Monday-to-Sunday week. Days before today are DONE or PAST from the log; days from
     * today on are filled with the frequency rule, assuming planned days get done. Because it starts from what
     * you actually logged, missing or adding days simply reshapes the rest of the week.
     */
    fun week(
        today: Long,
        frequency: FrequencyType,
        sessionsPerWeek: Int,
        trainedDays: Set<Long>,
        sportLoggedThisWeek: Boolean,
        favouriteSports: List<String>,
    ): List<DayPlan> {
        val monday = Retention.weekStart(today)
        val sim = trainedDays.toMutableSet()
        val plans = (monday..monday + 6).map { d ->
            when {
                d in trainedDays -> DayPlan(d, DayStatus.DONE)
                d < today -> DayPlan(d, DayStatus.PAST)
                isTrainingDay(d, monday, frequency, sessionsPerWeek, sim) -> {
                    sim += d
                    DayPlan(d, DayStatus.TRAIN)
                }
                else -> DayPlan(d, DayStatus.REST)
            }
        }.toMutableList()

        // Once a week, a favourite sport: on Saturday if possible, then Sunday, then the last planned day.
        if (favouriteSports.isNotEmpty() && !sportLoggedThisWeek) {
            val sport = favouriteSports[Math.floorMod(monday / 7, favouriteSports.size.toLong()).toInt()]
            val upcoming = plans.filter { it.epochDay >= today && it.status != DayStatus.DONE }
            // With 3+ sessions a week the sport takes a training slot; with fewer it's a bonus on a weekend rest day.
            val pool = if (sessionsPerWeek >= 3) upcoming.filter { it.status == DayStatus.TRAIN } else upcoming.filter { it.status == DayStatus.REST }
            val pick = pool.firstOrNull { it.epochDay == monday + 5 }
                ?: pool.firstOrNull { it.epochDay == monday + 6 }
                ?: if (sessionsPerWeek >= 3) pool.lastOrNull() else null
            if (pick != null) {
                val i = plans.indexOf(pick)
                plans[i] = pick.copy(status = DayStatus.SPORT, sportId = sport)
            }
        }
        return plans
    }

    fun isTrainingDay(d: Long, monday: Long, frequency: FrequencyType, perWeek: Int, done: Set<Long>): Boolean {
        val yesterday = (d - 1) in done
        return when (frequency) {
            FrequencyType.DAILY -> true
            FrequencyType.ALTERNATE -> !yesterday
            FrequencyType.DAYS_PER_WEEK -> {
                val doneThisWeek = done.count { it in monday until d }
                val needed = perWeek - doneThisWeek
                val daysLeft = (monday + 6 - d + 1).toInt()
                when {
                    needed <= 0 -> false
                    !yesterday -> true
                    // Rest after a training day unless the remaining sessions no longer fit with rest days between them.
                    else -> needed > ceil((daysLeft - 1) / 2.0).toInt()
                }
            }
        }
    }

    /** Why today is a rest day, in one sentence. */
    fun restReason(today: Long, frequency: FrequencyType, perWeek: Int, trainedDays: Set<Long>): String {
        val monday = Retention.weekStart(today)
        val doneThisWeek = trainedDays.count { it in monday until today }
        return when {
            frequency == FrequencyType.DAYS_PER_WEEK && doneThisWeek >= perWeek ->
                "Weekly target reached ($doneThisWeek of $perWeek). Recover and come back stronger."
            (today - 1) in trainedDays -> "You trained yesterday. Muscles grow while you recover."
            else -> "Rest is part of the plan this week."
        }
    }
}

// ---------------------------------------------------------------- building a session

data class PlannedExercise(val exercise: Exercise, val prescription: Prescription)

data class PlannedSession(val title: String, val focus: String, val items: List<PlannedExercise>, val minutes: Int, val kcal: Double)

object Recommender {
    /**
     * The day type whose key muscles were trained longest ago (never = longest). Ties go to the split's order.
     * [lastTrained] maps a muscle to the last epoch day a logged exercise worked it.
     */
    fun nextDayType(split: List<DayType>, lastTrained: Map<Muscle, Long>): DayType =
        split.minWith(compareBy<DayType> { t -> t.keyMuscles.maxOf { lastTrained[it] ?: Long.MIN_VALUE } }.thenBy { split.indexOf(it) })

    /** Muscle → last day trained, from (epochDay, exerciseId) pairs of logged workouts. */
    fun lastTrained(history: List<Pair<Long, String>>, lib: ExerciseLibrary): Map<Muscle, Long> {
        val out = mutableMapOf<Muscle, Long>()
        for ((day, id) in history) {
            val ex = lib[id] ?: continue
            for (m in ex.primaryMuscles) if (day > (out[m] ?: Long.MIN_VALUE)) out[m] = day
        }
        return out
    }

    /**
     * Picks one exercise per slot. A candidate you did within [PlanRules.PREFER_RECENT_DAYS] wins (most recent first),
     * so the plan follows the exercises you actually choose. A rep exercise whose baseline was 0 (e.g. no pull-ups yet)
     * is skipped until you log it.
     */
    fun pick(slot: Slot, venue: Venue, lib: ExerciseLibrary, recentUse: Map<String, Long>, baselines: Map<String, Baseline>, taken: Set<String>): Exercise? {
        val options = slot.candidates(venue).distinct()
            .filter { it !in taken }
            .mapNotNull { lib[it] }
            .filter { ex -> !(ex.mode == TrackingMode.REPS && baselines[ex.id]?.reps == 0 && ex.id !in recentUse) }
        return options.filter { it.id in recentUse }.maxByOrNull { recentUse.getValue(it.id) } ?: options.firstOrNull()
    }

    fun build(
        type: DayType,
        venue: Venue,
        goal: Goal,
        lib: ExerciseLibrary,
        recentUse: Map<String, Long>,
        lastSets: Map<String, List<SetLog>>,
        baselines: Map<String, Baseline>,
        weightKg: Double,
    ): PlannedSession {
        val taken = mutableSetOf<String>()
        val strength = Templates.slots(type).take(PlanRules.strengthSlots(goal)).mapNotNull { slot ->
            pick(slot, venue, lib, recentUse, baselines, taken)?.also { taken += it.id }
        }
        val cardio = if (goal == Goal.LOSE_WEIGHT) pick(Templates.cardioFinisher, venue, lib, recentUse, baselines, taken) else null
        val items = (strength + listOfNotNull(cardio)).map { ex ->
            PlannedExercise(ex, Progression.next(ex, goal, lastSets[ex.id].orEmpty(), baselines[ex.id]))
        }
        return session(type.label, type.focus, items, weightKg)
    }

    fun sport(ex: Exercise, last: List<SetLog>, goal: Goal, weightKg: Double): PlannedSession =
        session(ex.name, "your favourite sport this week", listOf(PlannedExercise(ex, Progression.next(ex, goal, last, null))), weightKg)

    private fun session(title: String, focus: String, items: List<PlannedExercise>, weightKg: Double): PlannedSession {
        val seconds = items.sumOf { p -> p.prescription.sets.sumOf { CalorieCalculator.setSeconds(p.exercise, it) } } + Routines.warmUpSeconds
        val kcal = items.sumOf { p -> p.prescription.sets.sumOf { CalorieCalculator.setKcal(p.exercise, it.copy(done = true), weightKg) } }
        return PlannedSession(title, focus, items, (seconds / 60.0).roundToInt(), kcal)
    }

    /** Plain-language rules for the info dialog, generated from [PlanRules] so it never drifts from the logic. */
    fun methodText(goal: Goal): String {
        val w = PlanRules.weightedRange(goal)
        val b = PlanRules.bodyweightRange(goal)
        return """
            Your plan is rule-based and runs on the phone. It always starts from what you actually logged, so if you skip it or train differently, the next suggestion adjusts.

            Weekly schedule
            • Every day: a session each day, with muscle groups rotating.
            • Alternate days: train if you didn't train yesterday.
            • X days a week: train today unless you trained yesterday; but if the sessions left this week no longer fit with rest days between them, train anyway. Once the target is met, the rest of the week is rest.
            • Split: up to 3 sessions a week = full body; 4 = upper / lower; 5 or more = push / pull / legs. The next day type is the one whose main muscles rested longest in your log.
            • Favourite sports: once a week (Saturday if possible). With 3+ sessions a week it replaces one; with fewer it's a bonus on a weekend rest day. It skips the week if you already logged a sport.

            Exercises
            • Each day type has slots (e.g. chest press, row, squat). For each slot, an exercise you did in the last ${PlanRules.PREFER_RECENT_DAYS} days is preferred; otherwise a default that fits Gym or Home.
            • ${PlanRules.strengthSlots(Goal.BUILD_MUSCLE)} exercises on build-muscle days; ${PlanRules.strengthSlots(Goal.LOSE_WEIGHT)} plus a cardio finisher on lose-weight days.

            Progression (double progression)
            • Weighted: ${w.first}–${w.last} reps${if (goal == Goal.BUILD_MUSCLE) " (build muscle)" else " (lose weight)"}. Same weight and +1 rep each time until every set reaches ${w.last}, then +${PlanRules.WEIGHT_STEP_KG} kg and back to ${w.first}. If your best set was ${PlanRules.DELOAD_MARGIN_REPS}+ reps under ${w.first}, the weight drops ${PlanRules.DELOAD_PERCENT}%.
            • Bodyweight: ${b.first}–${b.last} reps. +1 rep each time; when every set hits ${b.last}, add a set (up to ${PlanRules.MAX_SETS}).
            • Holds: +${PlanRules.HOLD_STEP_SEC} s each time up to ${PlanRules.HOLD_MAX_SEC} s, then add a set (up to ${PlanRules.HOLD_MAX_SETS}).
            • Cardio: starts at ${PlanRules.CARDIO_START_MIN} min, +${PlanRules.CARDIO_STEP_MIN} min each time up to ${PlanRules.CARDIO_MAX_MIN} min.
            • First time: from your baseline test (${PlanRules.BASELINE_PERCENT}% of your max reps or hold, or your ~10-rep weight), otherwise the bottom of the range.

            Time and calorie estimates use the same rules as logged workouts, plus the ${Routines.WARM_UP_MINUTES}-minute warm-up.
        """.trimIndent()
    }
}
