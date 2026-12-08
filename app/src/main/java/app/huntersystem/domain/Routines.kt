package app.huntersystem.domain

/**
 * One step of a routine. [exerciseId] points at an exercise in the library (Warm-up & Stretching section
 * or elsewhere), so names, muscles and MET values come from the same place as everything else.
 * [seconds] is how long the step takes and is used for the calorie estimate.
 */
data class RoutineStep(val exerciseId: String, val seconds: Int, val amount: String, val cue: String)

/** A routine step joined with its library exercise, ready to display. */
data class ResolvedStep(val step: RoutineStep, val exercise: Exercise) {
    val name: String get() = exercise.name
}

/** Fixed warm-up and muscle-matched cool-down routines, built from library exercises. */
object Routines {
    const val WARM_UP_ID = "routine_warmup"
    const val COOL_DOWN_ID = "routine_cooldown"

    /** One crisp ~7 minute general warm-up, the same every session. */
    val warmUp: List<RoutineStep> = listOf(
        RoutineStep("march_in_place", 60, "60 s", "Easy pace, swing your arms."),
        RoutineStep("arm_circles", 60, "30 s each way", "Small to big circles, forwards then backwards."),
        RoutineStep("hip_circles", 30, "30 s", "Hands on hips, big slow circles both ways."),
        RoutineStep("leg_swings", 60, "10 per leg", "Front-to-back, hold a wall for balance."),
        RoutineStep("bodyweight_squat", 40, "10 reps", "Slow and controlled, full comfortable depth."),
        RoutineStep("inchworm", 50, "5 reps", "Walk hands out to a plank, then back up."),
        RoutineStep("worlds_greatest_stretch", 60, "3 per side", "Lunge, elbow to instep, rotate arm to the sky."),
        RoutineStep("jumping_jack", 30, "30 s", "Light and bouncy to raise your heart rate."),
        RoutineStep("glute_bridge", 40, "10 reps", "Squeeze at the top for a second."),
    )

    val warmUpSeconds: Int get() = warmUp.sumOf { it.seconds }
    val WARM_UP_MINUTES: Int get() = (warmUpSeconds + 30) / 60

    private val opening = RoutineStep("cooldown_walk", 120, "2 min", "Let your breathing and heart rate settle.")
    private val closing = RoutineStep("deep_breathing", 60, "1 min", "In through the nose for 4, out through the mouth for 6.")

    private fun perSide(id: String, cue: String) = RoutineStep(id, 60, "30 s per side", cue)

    private val stretches: Map<Muscle, List<RoutineStep>> = mapOf(
        Muscle.CHEST to listOf(perSide("doorway_chest_stretch", "Forearm on the frame, step through gently.")),
        Muscle.BACK to listOf(
            RoutineStep("childs_pose", 45, "45 s", "Sit back on your heels, reach your arms long."),
            RoutineStep("cat_cow", 40, "8 slow reps", "Round then arch your spine with your breath."),
        ),
        Muscle.SHOULDERS to listOf(perSide("cross_body_shoulder_stretch", "Pull the arm across your chest, shoulder down.")),
        Muscle.TRICEPS to listOf(perSide("overhead_triceps_stretch", "Hand down your back, gently press the elbow.")),
        Muscle.BICEPS to listOf(perSide("wall_biceps_stretch", "Palm on a wall behind you, turn away slowly.")),
        Muscle.FOREARMS to listOf(RoutineStep("wrist_flexor_stretch", 40, "20 s per side", "Arm straight, gently pull fingers back.")),
        Muscle.CORE to listOf(RoutineStep("cobra_stretch", 30, "30 s", "Hips down, lift the chest, relax the shoulders.")),
        Muscle.QUADS to listOf(
            perSide("standing_quad_stretch", "Heel to glute, knees together, hips forward."),
            perSide("kneeling_hip_flexor_stretch", "Back knee down, tuck the hips, lean forward gently."),
        ),
        Muscle.HAMSTRINGS to listOf(perSide("seated_hamstring_stretch", "Leg straight, hinge from the hips, back long.")),
        Muscle.GLUTES to listOf(perSide("figure_four_stretch", "Lying down, ankle over knee, pull the thigh in.")),
        Muscle.CALVES to listOf(perSide("wall_calf_stretch", "Back leg straight, heel down, lean into the wall.")),
        Muscle.FULL_BODY to listOf(RoutineStep("standing_forward_fold", 30, "30 s", "Soft knees, let your head and arms hang.")),
        Muscle.CARDIO to listOf(RoutineStep("standing_forward_fold", 30, "30 s", "Soft knees, let your head and arms hang.")),
    )

    /** Every exercise id the routines use; the unit tests check they all exist in the library. */
    val allStepIds: Set<String>
        get() = (warmUp + opening + closing + stretches.values.flatten()).map { it.exerciseId }.toSet()

    /** Cool-down built from the muscles actually worked, most-trained muscles first. */
    fun coolDownFor(worked: List<Muscle>, maxStretches: Int = 7): List<RoutineStep> {
        val ordered = worked.groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }
            .map { it.key }
        val picked = ordered.flatMap { stretches[it].orEmpty() }.distinctBy { it.exerciseId }.take(maxStretches)
        val body = picked.ifEmpty { stretches.getValue(Muscle.FULL_BODY) }
        return listOf(opening) + body + closing
    }

    /** Typical cool-down used to set the cool-down routine's MET: walk, six stretches, breathing. */
    private val coolDownTemplate: List<RoutineStep>
        get() = listOf(opening) +
            listOf(Muscle.CHEST, Muscle.BACK, Muscle.QUADS, Muscle.HAMSTRINGS, Muscle.GLUTES, Muscle.SHOULDERS)
                .map { stretches.getValue(it).first() } + closing

    fun resolve(steps: List<RoutineStep>, lib: ExerciseLibrary): List<ResolvedStep> =
        steps.mapNotNull { s -> lib[s.exerciseId]?.let { ResolvedStep(s, it) } }

    /** Time-weighted average MET of the steps: Σ(MET × seconds) / Σ seconds. */
    fun averageMet(steps: List<RoutineStep>, lib: ExerciseLibrary): Double {
        val resolved = resolve(steps, lib)
        val total = resolved.sumOf { it.step.seconds }
        if (total == 0) return 2.3
        return resolved.sumOf { it.exercise.met * it.step.seconds } / total
    }

    /**
     * The two routines as loggable library entries ("Warm-up routine", "Cool-down routine"), logged in minutes.
     * Their MET is the time-weighted average of their steps, so they use the same MET method as everything else.
     */
    fun routineExercises(lib: ExerciseLibrary): List<Exercise> = listOf(
        Exercise(
            id = WARM_UP_ID,
            name = "Warm-up routine",
            section = Section.WARMUP_STRETCH,
            primaryMuscles = listOf(Muscle.FULL_BODY),
            equipment = Equipment.BODYWEIGHT,
            mode = TrackingMode.DURATION,
            met = round1(averageMet(warmUp, lib)),
            metRef = "routine",
        ),
        Exercise(
            id = COOL_DOWN_ID,
            name = "Cool-down routine",
            section = Section.WARMUP_STRETCH,
            primaryMuscles = listOf(Muscle.FULL_BODY),
            equipment = Equipment.BODYWEIGHT,
            mode = TrackingMode.DURATION,
            met = round1(averageMet(coolDownTemplate, lib)),
            metRef = "routine",
        ),
    )

    private fun round1(v: Double) = kotlin.math.round(v * 10) / 10.0
}
