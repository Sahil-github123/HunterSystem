package app.huntersystem.domain

import kotlinx.serialization.Serializable

/** The three library sections shown in the exercise picker. */
@Serializable
enum class Section(val label: String) {
    BODYWEIGHT("Bodyweight"),
    GYM("Gym / Equipment"),
    CARDIO_SPORTS("Cardio & Sports"),
    WARMUP_STRETCH("Warm-up & Stretching"),
}

@Serializable
enum class Muscle(val label: String) {
    CHEST("Chest"),
    BACK("Back"),
    SHOULDERS("Shoulders"),
    BICEPS("Biceps"),
    TRICEPS("Triceps"),
    FOREARMS("Forearms"),
    CORE("Core"),
    QUADS("Quads"),
    HAMSTRINGS("Hamstrings"),
    GLUTES("Glutes"),
    CALVES("Calves"),
    FULL_BODY("Full body"),
    CARDIO("Heart & lungs"),
}

@Serializable
enum class Equipment(val label: String) {
    BODYWEIGHT("Bodyweight"),
    PULL_UP_BAR("Pull-up bar"),
    BENCH("Bench"),
    BARBELL("Barbell"),
    EZ_BAR("EZ bar"),
    DUMBBELL("Dumbbells"),
    KETTLEBELL("Kettlebell"),
    MACHINE("Machine"),
    CABLE("Cable"),
    BAND("Resistance band"),
    ROPE("Skipping rope"),
    BIKE("Bicycle"),
    TREADMILL("Treadmill"),
    CARDIO_MACHINE("Cardio machine"),
    BALL("Ball / racket"),
    NONE("None"),
}

/** How an exercise is logged; decides which inputs a set row shows. */
@Serializable
enum class TrackingMode {
    /** Sets x reps, no external load (push-ups, squats). */
    REPS,
    /** Sets x reps x weight in kg (bench press). */
    WEIGHT_REPS,
    /** Sets x seconds held (plank). */
    HOLD,
    /** Duration in minutes only (football match, yoga). */
    DURATION,
    /** Duration plus optional distance in km (running, cycling). */
    DURATION_DISTANCE,
}

/** One row of a speed table: at or above [minKmh], use [met]. */
@Serializable
data class SpeedMet(val minKmh: Double, val met: Double)

@Serializable
data class Exercise(
    val id: String,
    val name: String,
    val section: Section,
    val primaryMuscles: List<Muscle>,
    val secondaryMuscles: List<Muscle> = emptyList(),
    val equipment: Equipment,
    val mode: TrackingMode,
    /** Metabolic equivalent used for calorie estimates. */
    val met: Double,
    /** Code in the 2024 Adult Compendium of Physical Activities, or "est" if estimated. */
    val metRef: String,
    /** Optional: when duration and distance are both logged, pick MET from this table by speed. */
    val speedMets: List<SpeedMet> = emptyList(),
    /** True for team/racket/combat sports, which the recommender can slot in. */
    val isSport: Boolean = false,
    val custom: Boolean = false,
) {
    val allMuscles: List<Muscle> get() = (primaryMuscles + secondaryMuscles).distinct()
    val musclesLabel: String get() = primaryMuscles.joinToString(", ") { it.label }
}

@Serializable
data class ExerciseLibraryFile(
    val version: Int,
    val source: String,
    val exercises: List<Exercise>,
)
