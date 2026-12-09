package app.huntersystem.domain

import kotlin.math.roundToInt

/**
 * Every constant the calculations use lives here, and the plain-language explanations
 * shown in the app are built from these same values, so the text can never drift from the maths.
 * Phase 5 turns these into the full About & Methods screen.
 */
object Methods {
    /** Seconds we assume one repetition takes (lifting plus lowering). */
    const val SECONDS_PER_REP = 3

    /** Rest we assume after each set. Compendium resistance-training METs were measured on whole sessions including rest. */
    const val REST_SECONDS_PER_SET = 60

    const val MET_SOURCE =
        "2024 Adult Compendium of Physical Activities (Herrmann et al., Journal of Sport and Health Science, 2024; pacompendium.com)"

    fun calorieMethodText(weightKg: Double): String {
        val w = weightKg.roundToInt()
        return """
            Calories are estimated with the MET method:
            kcal = MET × body weight (kg) × hours.

            • Each exercise has a MET value (how many times harder than resting it is) from the $MET_SOURCE.
            • Body weight used: $w kg. Each workout keeps your weight from that day, so old numbers don't change when your weight does.
            • Rep exercises: each set counts as (reps × $SECONDS_PER_REP s) + $REST_SECONDS_PER_SET s rest.
            • Holds (plank): seconds held + $REST_SECONDS_PER_SET s rest per set.
            • Warm-up & stretching moves: just the time they take, with no rest added.
            • Warm-up and cool-down routines: their minutes × the time-weighted average MET of their steps.
            • Cardio and sports: the minutes you log. If you also log distance for walking, running or cycling, the MET is picked from the Compendium's speed table.
            • Only sets you tick as done are counted. Lifted weight doesn't change the estimate, because the MET method is based on time and body weight.
            • The workout's length is shown for your records; calories come from the sets above, so logging late doesn't change them.
            • Volume = kg × reps, summed over weighted sets.

            Example: 3 sets of 10 push-ups (MET 3.8) at $w kg ≈ ${
            CalorieCalculator.kcal(3.8, weightKg, 3 * (10 * SECONDS_PER_REP + REST_SECONDS_PER_SET)).roundToInt()
        } kcal.

            These are estimates. Real burn varies with effort, fitness and body composition, often by 20% or more.
        """.trimIndent()
    }
}
