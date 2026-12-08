package app.huntersystem.domain

data class RoutineStep(val name: String, val amount: String, val cue: String)

/** Fixed warm-up and muscle-matched cool-down routines. */
object Routines {

    /** One crisp ~7 minute general warm-up, the same every session. */
    val warmUp: List<RoutineStep> = listOf(
        RoutineStep("March or jog in place", "60 s", "Easy pace, swing your arms."),
        RoutineStep("Arm circles", "30 s each way", "Small to big circles, forwards then backwards."),
        RoutineStep("Hip circles", "30 s", "Hands on hips, big slow circles both ways."),
        RoutineStep("Leg swings", "10 per leg", "Front-to-back, hold a wall for balance."),
        RoutineStep("Bodyweight squats", "10 reps", "Slow and controlled, full comfortable depth."),
        RoutineStep("Inchworm walk-outs", "5 reps", "Walk hands out to a plank, then back up."),
        RoutineStep("World's greatest stretch", "3 per side", "Lunge, elbow to instep, rotate arm to the sky."),
        RoutineStep("Jumping jacks", "30 s", "Light and bouncy to raise your heart rate."),
        RoutineStep("Glute bridges", "10 reps", "Squeeze at the top for a second."),
    )

    const val WARM_UP_MINUTES = 7

    private val opening = RoutineStep("Easy walk", "2 min", "Let your breathing and heart rate settle.")
    private val closing = RoutineStep("Deep breathing", "1 min", "In through the nose for 4, out through the mouth for 6.")

    private val stretches: Map<Muscle, List<RoutineStep>> = mapOf(
        Muscle.CHEST to listOf(RoutineStep("Doorway chest stretch", "30 s per side", "Forearm on the frame, step through gently.")),
        Muscle.BACK to listOf(
            RoutineStep("Child's pose", "45 s", "Sit back on your heels, reach your arms long."),
            RoutineStep("Cat-cow", "8 slow reps", "Round then arch your spine with your breath."),
        ),
        Muscle.SHOULDERS to listOf(RoutineStep("Cross-body shoulder stretch", "30 s per side", "Pull the arm across your chest, shoulder down.")),
        Muscle.TRICEPS to listOf(RoutineStep("Overhead triceps stretch", "30 s per side", "Hand down your back, gently press the elbow.")),
        Muscle.BICEPS to listOf(RoutineStep("Wall biceps stretch", "30 s per side", "Palm on a wall behind you, turn away slowly.")),
        Muscle.FOREARMS to listOf(RoutineStep("Wrist flexor stretch", "20 s per side", "Arm straight, gently pull fingers back.")),
        Muscle.CORE to listOf(RoutineStep("Cobra stretch", "30 s", "Hips down, lift the chest, relax the shoulders.")),
        Muscle.QUADS to listOf(RoutineStep("Standing quad stretch", "30 s per side", "Heel to glute, knees together, hips forward.")),
        Muscle.HAMSTRINGS to listOf(RoutineStep("Seated hamstring stretch", "30 s per side", "Leg straight, hinge from the hips, back long.")),
        Muscle.GLUTES to listOf(RoutineStep("Figure-4 stretch", "30 s per side", "Lying down, ankle over knee, pull the thigh in.")),
        Muscle.CALVES to listOf(RoutineStep("Wall calf stretch", "30 s per side", "Back leg straight, heel down, lean into the wall.")),
        Muscle.FULL_BODY to listOf(RoutineStep("Standing forward fold", "30 s", "Soft knees, let your head and arms hang.")),
        Muscle.CARDIO to listOf(RoutineStep("Standing forward fold", "30 s", "Soft knees, let your head and arms hang.")),
    )

    /** Cool-down built from the muscles actually worked, most-trained muscles first. */
    fun coolDownFor(worked: List<Muscle>, maxStretches: Int = 7): List<RoutineStep> {
        val ordered = worked.groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }
            .map { it.key }
        val picked = ordered.flatMap { stretches[it].orEmpty() }.distinctBy { it.name }.take(maxStretches)
        val body = picked.ifEmpty { stretches.getValue(Muscle.FULL_BODY) }
        return listOf(opening) + body + closing
    }
}
