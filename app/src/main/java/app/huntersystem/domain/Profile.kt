package app.huntersystem.domain

enum class Sex(val label: String) { MALE("Male"), FEMALE("Female") }

/** Kept as an enum so more goals can be added later without a data migration. */
enum class Goal(val label: String, val blurb: String) {
    LOSE_WEIGHT("Lose weight", "Burn fat while keeping muscle. More cardio, steady strength work."),
    BUILD_MUSCLE("Build muscle", "Get stronger and bigger. Progressive strength training first."),
}

enum class FrequencyType(val label: String) {
    DAILY("Every day"),
    ALTERNATE("Alternate days"),
    DAYS_PER_WEEK("X days per week"),
}

enum class TrainingSetup(val label: String, val blurb: String) {
    GYM("Gym", "Barbells, dumbbells, machines and cables."),
    HOME("Home", "Bodyweight and simple equipment."),
    BOTH("Both", "Mix of gym and home sessions."),
}

data class Profile(
    val name: String = "",
    val sex: Sex = Sex.MALE,
    val age: Int = 25,
    val heightCm: Double = 170.0,
    val weightKg: Double = 70.0,
    val goal: Goal = Goal.BUILD_MUSCLE,
    val frequencyType: FrequencyType = FrequencyType.DAYS_PER_WEEK,
    val daysPerWeek: Int = 4,
    val trainingSetup: TrainingSetup = TrainingSetup.BOTH,
    val favouriteSports: List<String> = emptyList(),
    val trackProtein: Boolean = true,
    val trackWater: Boolean = true,
    val trackSleep: Boolean = true,
) {
    /** Planned sessions per week implied by the chosen frequency. */
    val sessionsPerWeekTarget: Int
        get() = when (frequencyType) {
            FrequencyType.DAILY -> 7
            FrequencyType.ALTERNATE -> 4
            FrequencyType.DAYS_PER_WEEK -> daysPerWeek.coerceIn(1, 7)
        }

    val displayName: String get() = name.ifBlank { "Hunter" }

    companion object {
        const val MAX_FAVOURITE_SPORTS = 3
        val AGE_RANGE = 13..90
        val HEIGHT_RANGE = 120.0..230.0
        val WEIGHT_RANGE = 30.0..250.0

        /** Parses typed text like "72.5" or "72,5". Returns null if it isn't a number. */
        fun parseNumber(text: String): Double? = text.replace(',', '.').trim().toDoubleOrNull()

        /** Error message for the age field, or null when the value is fine. */
        fun ageError(text: String): String? {
            val v = parseNumber(text) ?: return "Required"
            return if (kotlin.math.round(v).toInt() in AGE_RANGE) null else "13–90"
        }

        fun heightError(text: String): String? {
            val v = parseNumber(text) ?: return "Required"
            return if (v in HEIGHT_RANGE) null else "120–230 cm"
        }

        fun weightError(text: String): String? {
            val v = parseNumber(text) ?: return "Required"
            return if (v in WEIGHT_RANGE) null else "30–250 kg"
        }
    }
}

/** A baseline test result: what the user can do comfortably, used to seed suggestions. */
data class Baseline(
    val exerciseId: String,
    val reps: Int = 0,
    val holdSeconds: Int = 0,
    val weightKg: Double = 0.0,
)

/** The key exercises asked about during onboarding. Gym items only appear for Gym/Both. */
object BaselineTests {
    data class Test(val exerciseId: String, val label: String, val mode: TrackingMode, val hint: String, val gymOnly: Boolean)

    val tests = listOf(
        Test("push_up", "Push-ups", TrackingMode.REPS, "Reps in one go with good form", false),
        Test("bodyweight_squat", "Bodyweight squats", TrackingMode.REPS, "Reps in one go", false),
        Test("plank", "Plank", TrackingMode.HOLD, "Seconds you can hold", false),
        Test("pull_up", "Pull-ups", TrackingMode.REPS, "Reps in one go (0 if none yet)", false),
        Test("bench_press_barbell", "Bench press", TrackingMode.WEIGHT_REPS, "Weight (kg) you can lift ~10 times", true),
        Test("back_squat_barbell", "Barbell squat", TrackingMode.WEIGHT_REPS, "Weight (kg) you can lift ~10 times", true),
        Test("lat_pulldown", "Lat pulldown", TrackingMode.WEIGHT_REPS, "Weight (kg) you can pull ~10 times", true),
    )

    fun forSetup(setup: TrainingSetup): List<Test> =
        if (setup == TrainingSetup.HOME) tests.filterNot { it.gymOnly } else tests

    /** Baseline weight tests assume about this many reps. */
    const val BASELINE_WEIGHT_REPS = 10
}
